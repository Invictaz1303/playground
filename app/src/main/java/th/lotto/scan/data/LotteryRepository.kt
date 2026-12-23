package th.lotto.scan.data

import th.lotto.core.DrawDate
import th.lotto.core.DrawResult

/**
 * Failures surfaced by [LotteryRepository] inside kotlin.Result. FINAL.
 * Map to Thai text with th.lotto.scan.ui.common.errorMessage().
 */
sealed class LotteryError(message: String, cause: Throwable? = null) : Exception(message, cause) {
    /** No connectivity / timeout / HTTP error from every source, and nothing usable in the cache. */
    class Network(cause: Throwable? = null) : LotteryError("Network error", cause)

    /** The sources answered but have no result for [date] (not a draw date, or not drawn yet). */
    class NotFound(val date: DrawDate? = null) : LotteryError("No result for " + (date?.iso ?: "latest"))

    /** A source answered with a payload no parser understood. */
    class Parse(cause: Throwable? = null) : LotteryError("Unreadable result payload", cause)
}

/**
 * SHARED CONTRACT - draw results with a JSON file cache. FINAL interface.
 *
 * All functions are main-safe (they switch to an IO dispatcher internally) and never throw:
 * failures are returned as Result.failure(LotteryError).
 */
interface LotteryRepository {

    /**
     * The most recent published draw.
     * Network first (GLO getLatestLottery, then the rayriffy /latest fallback); on network failure falls back to
     * the newest cached draw. With [forceRefresh] = false a COMPLETE draw fetched in the last few
     * minutes (same day) may be reused; an incomplete draw is never reused without asking the network again.
     */
    suspend fun latest(forceRefresh: Boolean = false): Result<DrawResult>

    /**
     * The draw held on [date] (exact date, no automatic shifting). Cache first; on a miss GLO getLotteryResult,
     * then rayriffy /lotto/{id}. Successful results are cached forever (past draws never change).
     * Fails with [LotteryError.NotFound] when no source has a result for that date.
     */
    suspend fun draw(date: DrawDate): Result<DrawResult>

    /**
     * Up to [count] most recent draws, newest first, for statistics.
     * Walks DrawDates.candidates(today, ...) and, for a nominal date without a result, DrawDates.alternates(...);
     * dates that still have no result are skipped silently. Cached draws are not re-downloaded.
     * [onProgress] (loaded, total) is invoked on the main thread as draws become available.
     * Succeeds with a possibly shorter list when at least one draw is available; fails only when none is.
     */
    suspend fun history(
        count: Int,
        onProgress: ((loaded: Int, total: Int) -> Unit)? = null,
    ): Result<List<DrawResult>>

    /** Everything currently in the cache, newest first. Never touches the network. */
    suspend fun cachedDraws(): List<DrawResult>

    /**
     * Dates to offer in a "pick a past draw" list: the [count] most recent nominal draw dates on or before today
     * (DrawDates.candidates), with dates replaced by the actual date of a cached draw where known, plus a cached
     * draw that was held before its upcoming nominal date (e.g. 30 Dec for 1 Jan). Newest first.
     * Pure/cheap: no network.
     */
    suspend fun selectableDates(count: Int = 48): List<DrawDate>
}
