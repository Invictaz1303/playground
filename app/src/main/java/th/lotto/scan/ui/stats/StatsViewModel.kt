package th.lotto.scan.ui.stats

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import th.lotto.core.DrawDate
import th.lotto.core.DrawResult
import th.lotto.core.FrequencyEntry
import th.lotto.core.FrequencyTable
import th.lotto.core.HistoryStats
import th.lotto.core.StatKind
import th.lotto.scan.AppContainer
import th.lotto.scan.appContainer
import th.lotto.scan.data.UserPrefs

/** Everything the screen shows for one [StatKind]. Purely descriptive: past draws do not predict future ones. */
data class KindStats(
    val table: FrequencyTable,
    /** Most frequent numbers (count desc, number asc). */
    val top: List<FrequencyEntry>,
    /** Least frequent numbers among those that appeared at least once (count asc, number asc). */
    val bottom: List<FrequencyEntry>,
    /** How many of the possible numbers never appeared in the period. */
    val neverSeenCount: Int,
    /** 10^digits. */
    val possibleCount: Int,
    /** The numbers that never appeared; only listed for 2-digit numbers (100 possible values). */
    val neverSeen: List<String>,
    /** [position][digit] counts, see HistoryStats.digitFrequency. */
    val digitFrequency: List<List<Int>>,
)

data class StatsUiState(
    val requestedCount: Int = UserPrefs.DEFAULT_STATS_DRAW_COUNT,
    val kind: StatKind = StatKind.LAST2,
    val isLoading: Boolean = true,
    val progressLoaded: Int = 0,
    val progressTotal: Int = 0,
    /** Failure of the last load; data from the cache may still be shown. */
    val error: Throwable? = null,
    val drawCount: Int = 0,
    val newest: DrawDate? = null,
    val oldest: DrawDate? = null,
    val stats: Map<StatKind, KindStats> = emptyMap(),
) {
    val hasData: Boolean get() = drawCount > 0 && stats.isNotEmpty()
    val current: KindStats? get() = stats[kind]
}

/** State holder for [StatsScreen]. */
class StatsViewModel(application: Application) : AndroidViewModel(application) {
    private val container: AppContainer = application.appContainer

    private val _state = MutableStateFlow(StatsUiState())
    val state: StateFlow<StatsUiState> = _state.asStateFlow()

    private var loadJob: Job? = null

    init {
        loadJob = viewModelScope.launch {
            val saved = try {
                container.userPrefs.statsDrawCount.first()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                UserPrefs.DEFAULT_STATS_DRAW_COUNT
            }
            val count = if (saved in DRAW_COUNT_OPTIONS) saved else UserPrefs.DEFAULT_STATS_DRAW_COUNT
            _state.update { it.copy(requestedCount = count) }
            loadInto(count)
        }
    }

    fun selectKind(kind: StatKind) {
        _state.update { it.copy(kind = kind) }
    }

    fun selectDrawCount(count: Int) {
        if (count == _state.value.requestedCount || count !in DRAW_COUNT_OPTIONS) return
        _state.update { it.copy(requestedCount = count) }
        viewModelScope.launch {
            try {
                container.userPrefs.setStatsDrawCount(count)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Not persisting the choice is harmless.
            }
        }
        reload()
    }

    /** Re-walks the draw dates: cached draws are reused, missing ones are downloaded. */
    fun refresh() {
        reload()
    }

    private fun reload() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch { loadInto(_state.value.requestedCount) }
    }

    private suspend fun loadInto(count: Int) {
        _state.update { it.copy(isLoading = true, error = null, progressLoaded = 0, progressTotal = count) }
        try {
            // Show what is already on the device straight away, then top it up from the network.
            val cached = container.repository.cachedDraws().take(count)
            if (cached.isNotEmpty()) publish(cached) else clearData()

            val result = container.repository.history(count) { loaded, total ->
                _state.update { it.copy(progressLoaded = loaded, progressTotal = total) }
            }
            val draws = result.getOrNull()
            if (draws != null) {
                if (draws.isNotEmpty()) publish(draws) else clearData()
                _state.update { it.copy(isLoading = false, error = null) }
            } else {
                _state.update { it.copy(isLoading = false, error = result.exceptionOrNull()) }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.update { it.copy(isLoading = false, error = e) }
        }
    }

    private fun clearData() {
        _state.update { it.copy(drawCount = 0, newest = null, oldest = null, stats = emptyMap()) }
    }

    private suspend fun publish(draws: List<DrawResult>) {
        val stats = withContext(Dispatchers.Default) {
            StatKind.values().associate { kind -> kind to computeStats(draws, kind) }
        }
        val drawCount = stats.values.firstOrNull()?.table?.drawCount ?: draws.size
        _state.update { state ->
            state.copy(
                drawCount = drawCount,
                newest = draws.maxOfOrNull { it.date },
                oldest = draws.minOfOrNull { it.date },
                stats = stats,
            )
        }
    }

    private fun computeStats(draws: List<DrawResult>, kind: StatKind): KindStats {
        val table = HistoryStats.frequency(draws, kind)
        var possible = 1
        repeat(kind.digits) { possible *= 10 }
        val seen = table.entries.map { it.number }.toSet()
        val neverSeen = if (kind.digits <= 2) {
            (0 until possible).map { it.toString().padStart(kind.digits, '0') }.filter { it !in seen }
        } else {
            emptyList()
        }
        return KindStats(
            table = table,
            top = table.entries.take(LIST_SIZE),
            bottom = table.entries
                .sortedWith(compareBy<FrequencyEntry> { it.count }.thenBy { it.number })
                .take(LIST_SIZE),
            neverSeenCount = (possible - seen.size).coerceAtLeast(0),
            possibleCount = possible,
            neverSeen = neverSeen,
            digitFrequency = HistoryStats.digitFrequency(draws, kind),
        )
    }

    companion object {
        /** Choices offered for "how many past draws". Must contain UserPrefs.DEFAULT_STATS_DRAW_COUNT. */
        val DRAW_COUNT_OPTIONS: List<Int> = listOf(12, 24, 48, 96)
        private const val LIST_SIZE: Int = 10
    }
}
