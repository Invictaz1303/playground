package th.lotto.scan.data

import java.io.File
import java.io.IOException
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import th.lotto.core.DrawCodec
import th.lotto.core.DrawDate
import th.lotto.core.DrawDates
import th.lotto.core.DrawResult
import th.lotto.core.GloParser
import th.lotto.core.LotteryEndpoints
import th.lotto.core.LotteryParseException
import th.lotto.core.RayriffyParser
import th.lotto.scan.util.todayInBangkok

/**
 * [LotteryRepository] backed by the GLO API (LotteryEndpoints + GloParser), the rayriffy fallback
 * (RayriffyParser) and one JSON file per draw in [cacheDir] ("<iso-date>.json", encoded with DrawCodec).
 *
 * Caching rules:
 *  - every draw fetched in this process is kept in memory;
 *  - the "latest draw" answer is reused only for [LATEST_MEMO_MILLIS], only on the day it was fetched and only
 *    when it is complete, so a long-lived process notices a new draw and a half-published draw keeps updating;
 *  - a draw is written to disk only once it is "settled": complete, or older than [SETTLE_DAYS] days
 *    (so a half-published draw fetched on draw day is never frozen on disk);
 *  - past dates for which the sources answered "no result" are remembered in memory for this process.
 *
 * @param cacheDir directory for cached draws; created on demand.
 * @param http blocking HTTP client; always invoked on [io].
 * @param today supplies "today" in Thailand; injectable for tests.
 * @param io dispatcher for disk and network work.
 */
class DefaultLotteryRepository(
    private val cacheDir: File,
    private val http: HttpFetcher = UrlConnectionHttpFetcher(),
    private val today: () -> DrawDate = ::todayInBangkok,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val nowMillis: () -> Long = { System.currentTimeMillis() },
) : LotteryRepository {

    /** The answer of the last successful "latest" fetch, with when it was fetched. */
    private class LatestMemo(val draw: DrawResult, val fetchedAtMillis: Long, val fetchedOn: DrawDate)

    /** Outcome of asking the remote sources for one draw. */
    private sealed class Fetch {
        class Found(val draw: DrawResult) : Fetch()

        /** At least one source answered, none had a usable result. */
        class Missing(val cause: Throwable?) : Fetch()

        /** No source could be reached. */
        class Failed(val cause: Throwable?) : Fetch()
    }

    /** Shared between the parallel downloads of one [history] call: stop hitting the network once it looks down. */
    private class NetworkTracker {
        private val consecutiveFailures = AtomicInteger(0)

        @Volatile
        var lastFailure: Throwable? = null
            private set

        @Volatile
        var failed: Boolean = false
            private set

        val offline: Boolean get() = consecutiveFailures.get() >= OFFLINE_AFTER_FAILURES

        fun onReached() {
            consecutiveFailures.set(0)
        }

        fun onFailure(cause: Throwable?) {
            failed = true
            lastFailure = cause
            consecutiveFailures.incrementAndGet()
        }
    }

    private val memory = ConcurrentHashMap<DrawDate, DrawResult>()
    private val knownMissing: MutableSet<DrawDate> = Collections.newSetFromMap(ConcurrentHashMap<DrawDate, Boolean>())
    private val diskMutex = Mutex()

    @Volatile
    private var diskLoaded = false

    @Volatile
    private var latestMemo: LatestMemo? = null

    // ------------------------------------------------------------------ LotteryRepository

    override suspend fun latest(forceRefresh: Boolean): Result<DrawResult> = guarded {
        if (!forceRefresh) {
            freshLatestMemo()?.let { return Result.success(it) }
        }
        ensureDiskLoaded()
        val fetched = withContext(io) {
            val result = fetchLatestRemote()
            if (result is Fetch.Found) store(result.draw)
            result
        }
        val newestKnown = memory.values.maxByOrNull { it.date }
        when (fetched) {
            is Fetch.Found -> {
                // A lagging fallback source may answer with an older draw than one we already hold.
                val best = if (newestKnown != null && newestKnown.date > fetched.draw.date) newestKnown else fetched.draw
                // Never memoise a half-published draw: the next call must look for the missing prizes.
                latestMemo = if (best.isComplete) LatestMemo(best, nowMillis(), today()) else null
                Result.success(best)
            }
            // Offline / unreadable answer: serve the newest cached draw, but do not memoise it so that the
            // next call tries the network again.
            is Fetch.Missing ->
                if (newestKnown != null) Result.success(newestKnown) else Result.failure(LotteryError.Parse(fetched.cause))
            is Fetch.Failed ->
                if (newestKnown != null) Result.success(newestKnown) else Result.failure(LotteryError.Network(fetched.cause))
        }
    }

    override suspend fun draw(date: DrawDate): Result<DrawResult> = guarded {
        ensureDiskLoaded()
        val held = memory[date]
        if (held != null && isSettled(held)) return Result.success(held)
        if (date > today()) return Result.failure(LotteryError.NotFound(date))
        if (date in knownMissing) return Result.failure(LotteryError.NotFound(date))
        when (val fetched = fetchAndStore(date)) {
            is Fetch.Found -> Result.success(fetched.draw)
            is Fetch.Missing -> {
                rememberMissing(date)
                if (held != null) Result.success(held) else Result.failure(LotteryError.NotFound(date))
            }
            is Fetch.Failed ->
                if (held != null) Result.success(held) else Result.failure(LotteryError.Network(fetched.cause))
        }
    }

    /**
     * Runs in the caller's context (only disk/network work hops to [io]), so [onProgress] is delivered on the
     * caller's dispatcher: the main thread when called from a ViewModel.
     */
    override suspend fun history(
        count: Int,
        onProgress: ((loaded: Int, total: Int) -> Unit)?,
    ): Result<List<DrawResult>> = guarded {
        if (count <= 0) return Result.success(emptyList())
        ensureDiskLoaded()
        // A few spare candidates make up for nominal dates without a result (e.g. today's draw not out yet).
        // The next nominal date comes first: its draw may have been held early (1 Jan -> 30 Dec). resolveCandidate
        // never asks for dates in the future, so only its alternates that are already past are tried.
        val todayDate = today()
        val candidates = listOf(DrawDates.nextNominal(todayDate)) +
            DrawDates.candidates(todayDate, count + SPARE_CANDIDATES)
        val tracker = NetworkTracker()
        val permits = Semaphore(PARALLEL_DOWNLOADS)
        val loaded = AtomicInteger(0)
        val resolved = coroutineScope {
            candidates.map { nominal ->
                async {
                    val draw = permits.withPermit { resolveCandidate(nominal, tracker) }
                    if (draw != null) {
                        val now = loaded.incrementAndGet()
                        if (now <= count) onProgress?.invoke(now, count)
                    }
                    draw
                }
            }.awaitAll()
        }
        val draws = resolved.filterNotNull()
            .distinctBy { it.date }
            .sortedByDescending { it.date }
            .take(count)
        when {
            draws.isNotEmpty() -> Result.success(draws)
            tracker.failed -> Result.failure(LotteryError.Network(tracker.lastFailure))
            else -> Result.failure(LotteryError.NotFound())
        }
    }

    override suspend fun cachedDraws(): List<DrawResult> = try {
        ensureDiskLoaded()
        memory.values.sortedByDescending { it.date }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        emptyList()
    }

    override suspend fun selectableDates(count: Int): List<DrawDate> = try {
        if (count <= 0) {
            emptyList()
        } else {
            ensureDiskLoaded()
            val todayDate = today()
            // A draw held before its nominal date (1 Jan -> 30 Dec) is offered only once it is known.
            val next = DrawDates.nextNominal(todayDate)
            val early = (listOf(next) + DrawDates.alternates(next))
                .firstOrNull { it <= todayDate && memory.containsKey(it) }
            val regular = DrawDates.candidates(todayDate, count)
                .map { nominal ->
                    if (memory.containsKey(nominal)) {
                        nominal
                    } else {
                        DrawDates.alternates(nominal).firstOrNull { memory.containsKey(it) } ?: nominal
                    }
                }
            (listOfNotNull(early) + regular)
                .distinct()
                .sortedDescending()
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        emptyList()
    }

    /** The memoised latest draw while it can still be trusted, else null. */
    private fun freshLatestMemo(): DrawResult? {
        val memo = latestMemo ?: return null
        val age = nowMillis() - memo.fetchedAtMillis
        val fresh = memo.draw.isComplete && age in 0 until LATEST_MEMO_MILLIS && memo.fetchedOn == today()
        return if (fresh) memo.draw else null
    }

    // ------------------------------------------------------------------ history helpers

    /**
     * The draw for the nominal date [nominal]: from the cache (nominal or one of its shifted dates), else from
     * the network, trying the nominal date first and then DrawDates.alternates. Null when there is none or the
     * network is unavailable.
     */
    private suspend fun resolveCandidate(nominal: DrawDate, tracker: NetworkTracker): DrawResult? {
        val dates = listOf(nominal) + DrawDates.alternates(nominal)
        // A settled cached draw wins; an unsettled one (draw day, still incomplete) is only a fallback.
        var unsettled: DrawResult? = null
        for (date in dates) {
            val held = memory[date] ?: continue
            if (isSettled(held)) return held
            if (unsettled == null) unsettled = held
        }
        val todayDate = today()
        for (date in dates) {
            if (date > todayDate || date in knownMissing) continue
            if (tracker.offline) break
            when (val fetched = fetchAndStore(date)) {
                is Fetch.Found -> {
                    tracker.onReached()
                    return fetched.draw
                }
                is Fetch.Missing -> {
                    tracker.onReached()
                    rememberMissing(date)
                }
                is Fetch.Failed -> {
                    tracker.onFailure(fetched.cause)
                    return unsettled
                }
            }
        }
        return unsettled
    }

    // ------------------------------------------------------------------ network

    private suspend fun fetchAndStore(date: DrawDate): Fetch = withContext(io) {
        val result = fetchRemote(date)
        if (result is Fetch.Found) store(result.draw)
        result
    }

    /** Blocking. GLO first, then rayriffy; a source only counts when it returns exactly [date]. */
    private fun fetchRemote(date: DrawDate): Fetch = firstUsable(
        accept = { it.date == date },
        sources = listOf(
            {
                GloParser.parse(
                    http.postJson(LotteryEndpoints.GLO_RESULT_URL, LotteryEndpoints.gloResultBody(date)),
                    date,
                )
            },
            { RayriffyParser.parse(http.get(LotteryEndpoints.rayriffyDrawUrl(date)), date) },
        ),
    )

    /** Blocking. GLO getLatestLottery first, then rayriffy /latest. */
    private fun fetchLatestRemote(): Fetch {
        // One day of slack for clock / time-zone differences; anything later is a misparsed date.
        val limit = today().plusDays(1)
        return firstUsable(
            accept = { it.date <= limit },
            sources = listOf(
                { GloParser.parse(http.postJson(LotteryEndpoints.GLO_LATEST_URL, LotteryEndpoints.GLO_LATEST_BODY)) },
                { RayriffyParser.parse(http.get(LotteryEndpoints.RAYRIFFY_LATEST_URL)) },
            ),
        )
    }

    private fun firstUsable(accept: (DrawResult) -> Boolean, sources: List<() -> DrawResult>): Fetch {
        var answered = false
        var answerProblem: Throwable? = null
        var networkProblem: Throwable? = null
        for (source in sources) {
            try {
                val draw = source()
                if (isUsable(draw) && accept(draw)) return Fetch.Found(draw)
                answered = true
            } catch (e: HttpStatusException) {
                // Only "no such resource" style answers count as an answer; 403/429/5xx mean the source is unusable.
                if (e.statusCode == 400 || e.statusCode == 404 || e.statusCode == 410) {
                    answered = true
                } else {
                    networkProblem = e
                }
            } catch (e: IOException) {
                networkProblem = e
            } catch (e: LotteryParseException) {
                answered = true
                answerProblem = e
            } catch (e: RuntimeException) {
                // A parser tripping over an unexpected shape must not take the app down.
                answered = true
                answerProblem = e
            }
        }
        return if (answered) Fetch.Missing(answerProblem) else Fetch.Failed(networkProblem)
    }

    // ------------------------------------------------------------------ cache

    private fun isUsable(draw: DrawResult): Boolean =
        draw.first.length == 6 && draw.first.all { it in '0'..'9' } &&
            draw.last2.length == 2 && draw.last2.all { it in '0'..'9' }

    /** Settled draws can no longer change: safe to keep forever. */
    private fun isSettled(draw: DrawResult): Boolean =
        draw.isComplete || draw.date.plusDays(SETTLE_DAYS) < today()

    /** Only long-past dates are remembered as missing: a recent date may still get its result published. */
    private fun rememberMissing(date: DrawDate) {
        if (date.plusDays(SETTLE_DAYS) < today()) knownMissing.add(date)
    }

    /** Blocking (may write a file). */
    private fun store(draw: DrawResult) {
        memory[draw.date] = draw
        knownMissing.remove(draw.date)
        if (!isSettled(draw)) return
        try {
            if (!cacheDir.isDirectory && !cacheDir.mkdirs() && !cacheDir.isDirectory) return
            val target = File(cacheDir, draw.date.iso + FILE_SUFFIX)
            val temp = File(cacheDir, draw.date.iso + TEMP_SUFFIX)
            temp.writeText(DrawCodec.encode(draw), Charsets.UTF_8)
            if (!temp.renameTo(target)) {
                // Some file systems refuse to rename over an existing file.
                target.delete()
                if (!temp.renameTo(target)) temp.delete()
            }
        } catch (e: IOException) {
            // The disk cache is an optimisation only.
        } catch (e: SecurityException) {
            // Same.
        }
    }

    private suspend fun ensureDiskLoaded() {
        if (diskLoaded) return
        diskMutex.withLock {
            if (diskLoaded) return
            withContext(io) { readDisk() }
            diskLoaded = true
        }
    }

    /** Blocking. Corrupt or foreign files are deleted so they are fetched again. */
    private fun readDisk() {
        try {
            val files = cacheDir.listFiles() ?: return
            for (file in files) {
                if (!file.isFile) continue
                if (file.name.endsWith(TEMP_SUFFIX)) {
                    file.delete()
                    continue
                }
                if (!file.name.endsWith(FILE_SUFFIX)) continue
                val draw = try {
                    DrawCodec.decodeOrNull(file.readText(Charsets.UTF_8))
                } catch (e: IOException) {
                    null
                }
                if (draw == null || !isUsable(draw) || draw.date.iso + FILE_SUFFIX != file.name) {
                    file.delete()
                } else {
                    memory.putIfAbsent(draw.date, draw)
                }
            }
        } catch (e: SecurityException) {
            // Treat an unreadable cache directory as an empty cache.
        }
    }

    // ------------------------------------------------------------------ misc

    /** The interface promises "never throws": anything unexpected becomes a failed Result. */
    private inline fun <T> guarded(block: () -> Result<T>): Result<T> = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: LotteryError) {
        Result.failure(e)
    } catch (e: IOException) {
        Result.failure(LotteryError.Network(e))
    } catch (e: Exception) {
        Result.failure(LotteryError.Parse(e))
    }

    private companion object {
        const val FILE_SUFFIX: String = ".json"
        const val TEMP_SUFFIX: String = ".tmp"
        const val SETTLE_DAYS: Int = 2
        const val LATEST_MEMO_MILLIS: Long = 10L * 60L * 1000L
        const val SPARE_CANDIDATES: Int = 2
        const val PARALLEL_DOWNLOADS: Int = 4
        const val OFFLINE_AFTER_FAILURES: Int = 2
    }
}
