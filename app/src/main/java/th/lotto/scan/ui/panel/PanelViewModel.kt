package th.lotto.scan.ui.panel

import android.app.Application
import android.graphics.Bitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import th.lotto.core.CoverageBreakdown
import th.lotto.core.CoverageOptimizer
import th.lotto.core.DrawResult
import th.lotto.core.HistoryStats
import th.lotto.core.Odds
import th.lotto.core.OddsSummary
import th.lotto.core.PanelTicket
import th.lotto.core.SetRecommendation
import th.lotto.core.TicketHistory
import th.lotto.core.TicketNumberExtractor
import th.lotto.scan.AppContainer
import th.lotto.scan.appContainer
import th.lotto.scan.data.UserPrefs
import th.lotto.scan.ocr.MlKitTextScanner

/** Which part of the scan flow is on screen. */
enum class PanelStep {
    /** Ticket list + analysis (or the intro when the list is empty). */
    REVIEW,

    /** Camera viewfinder / gallery picker. */
    CAPTURE,

    /** OCR is running on the photo. */
    SCANNING,
}

/** Outcome of the last scan, shown once above the list. */
sealed class ScanNotice {
    /** [added] new numbers were read; [duplicates] were already in the list. */
    data class Found(val added: Int, val duplicates: Int) : ScanNotice()

    /** The photo was read but contained no 6-digit ticket number. */
    data object NothingFound : ScanNotice()

    /** OCR itself failed. */
    data object Failed : ScanNotice()
}

/** Why a typed number was rejected. */
enum class NumberProblem { NOT_SIX_DIGITS, DUPLICATE }

/** The coverage maths for one value of k, with the breakdown of both sets. */
data class SetAnalysis(
    val recommendation: SetRecommendation,
    val bestBreakdown: CoverageBreakdown?,
    val worstBreakdown: CoverageBreakdown?,
)

data class PanelUiState(
    val step: PanelStep = PanelStep.REVIEW,
    val tickets: List<PanelTicket> = emptyList(),
    val scanNotice: ScanNotice? = null,
    /** Exact single-ticket odds; identical for every ticket. Null only if the odds could not be computed. */
    val odds: OddsSummary? = null,
    /** Index i holds the analysis for k = i + 1. Empty until computed / when there are no tickets. */
    val setAnalyses: List<SetAnalysis> = emptyList(),
    val analysisRunning: Boolean = false,
    /** Number of tickets the user plans to buy (slider), 1..setAnalyses.size. */
    val k: Int = 1,
    val historyLoading: Boolean = false,
    val historyLoaded: Int = 0,
    val historyTotal: Int = 0,
    val historyError: Throwable? = null,
    /** How many past draws the historical counts are based on (0 = not loaded). */
    val historyDrawCount: Int = 0,
    /** Past-draw counts of each ticket's endings, keyed by ticket number. Entertainment only. */
    val histories: Map<String, TicketHistory> = emptyMap(),
) {
    val maxK: Int get() = setAnalyses.size
    val currentAnalysis: SetAnalysis? get() = setAnalyses.getOrNull(k - 1)
    val lowConfidenceCount: Int get() = tickets.count { it.isLowConfidence && !it.edited }
}

/**
 * State holder for [PanelScreen]: photo -> OCR -> editable ticket list -> honest analysis.
 *
 * HONESTY: nothing here ranks tickets. Odds are the same for every ticket (core [Odds]); past-draw counts are
 * labelled entertainment; the only real optimisation is which SET of k tickets covers the most outcomes
 * (core [CoverageOptimizer]), with the expected value unchanged.
 */
class PanelViewModel(application: Application) : AndroidViewModel(application) {
    private val container: AppContainer = application.appContainer

    private val _state = MutableStateFlow(PanelUiState(odds = safely { Odds.summary() }))
    val state: StateFlow<PanelUiState> = _state.asStateFlow()

    private var draws: List<DrawResult> = emptyList()
    private var scanJob: Job? = null
    private var analysisJob: Job? = null
    private var historyJob: Job? = null

    // ---- navigation between steps -------------------------------------------------------------

    fun openCamera() {
        _state.update { it.copy(step = PanelStep.CAPTURE, scanNotice = null) }
    }

    fun backToReview() {
        scanJob?.cancel()
        _state.update { it.copy(step = PanelStep.REVIEW) }
    }

    fun dismissNotice() {
        _state.update { it.copy(scanNotice = null) }
    }

    // ---- scanning -----------------------------------------------------------------------------

    /** Takes ownership of [bitmap] (it is recycled once OCR has finished). */
    fun onImageCaptured(bitmap: Bitmap) {
        scanJob?.cancel()
        _state.update { it.copy(step = PanelStep.SCANNING, scanNotice = null) }
        scanJob = viewModelScope.launch {
            val found: List<PanelTicket>? = try {
                val scanner = container.textScanner
                val result = if (scanner is MlKitTextScanner) scanner.scanPanel(bitmap) else scanner.scan(bitmap)
                val blocks = result.getOrNull()
                if (blocks == null) {
                    null
                } else {
                    withContext(Dispatchers.Default) { TicketNumberExtractor.extract(blocks) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                null
            }
            // Only reached when the scan was not cancelled, so nothing is still reading the bitmap.
            bitmap.recycle()

            if (found == null) {
                _state.update { it.copy(step = PanelStep.REVIEW, scanNotice = ScanNotice.Failed) }
                return@launch
            }
            val valid = found.filter { isSixDigits(it.number) }
            var added = 0
            _state.update { current ->
                val known = current.tickets.map { it.number }.toHashSet()
                val fresh = valid.filter { known.add(it.number) }
                added = fresh.size
                current.copy(
                    step = PanelStep.REVIEW,
                    tickets = current.tickets + fresh,
                    scanNotice = if (valid.isEmpty()) {
                        ScanNotice.NothingFound
                    } else {
                        ScanNotice.Found(added = fresh.size, duplicates = valid.size - fresh.size)
                    },
                )
            }
            if (added > 0) onTicketsChanged()
        }
    }

    /** OCR could not even start (camera / decoding failure is reported by CameraCapture itself). */
    fun onCaptureError(@Suppress("UNUSED_PARAMETER") error: Throwable) {
        // CameraCapture already shows a Thai message next to the shutter; stay on the camera step.
    }

    // ---- editing ------------------------------------------------------------------------------

    /** Adds a manually typed number. Returns null on success, or why it was rejected. */
    fun addNumber(input: String): NumberProblem? {
        val number = normalizeNumber(input) ?: return NumberProblem.NOT_SIX_DIGITS
        if (_state.value.tickets.any { it.number == number }) return NumberProblem.DUPLICATE
        _state.update {
            it.copy(
                tickets = it.tickets + PanelTicket(number = number, confidence = 1f, edited = true),
                scanNotice = null,
            )
        }
        onTicketsChanged()
        return null
    }

    /** Replaces the ticket [oldNumber] with the corrected [input]. Returns null on success. */
    fun editNumber(oldNumber: String, input: String): NumberProblem? {
        val number = normalizeNumber(input) ?: return NumberProblem.NOT_SIX_DIGITS
        val tickets = _state.value.tickets
        if (number != oldNumber && tickets.any { it.number == number }) return NumberProblem.DUPLICATE
        _state.update { current ->
            current.copy(
                tickets = current.tickets.map { ticket ->
                    if (ticket.number == oldNumber) {
                        // A manual confirmation makes the number trusted, even when it was left unchanged.
                        ticket.copy(number = number, confidence = 1f, edited = true)
                    } else {
                        ticket
                    }
                },
            )
        }
        onTicketsChanged()
        return null
    }

    fun deleteNumber(number: String) {
        _state.update { current -> current.copy(tickets = current.tickets.filterNot { it.number == number }) }
        onTicketsChanged()
    }

    fun clearAll() {
        _state.update { it.copy(tickets = emptyList(), scanNotice = null) }
        onTicketsChanged()
    }

    fun setK(k: Int) {
        _state.update { it.copy(k = k.coerceIn(1, maxOf(1, it.maxK))) }
    }

    // ---- analysis -----------------------------------------------------------------------------

    private fun onTicketsChanged() {
        val numbers = _state.value.tickets.map { it.number }
        analysisJob?.cancel()
        if (numbers.isEmpty()) {
            _state.update { it.copy(setAnalyses = emptyList(), analysisRunning = false, k = 1, histories = emptyMap()) }
            return
        }
        _state.update { it.copy(analysisRunning = true) }
        val drawsSnapshot = draws
        analysisJob = viewModelScope.launch {
            val (analyses, histories) = withContext(Dispatchers.Default) {
                val sets = safely { CoverageOptimizer.recommendAll(numbers) }.orEmpty().map { rec ->
                    SetAnalysis(
                        recommendation = rec,
                        bestBreakdown = safely { CoverageOptimizer.breakdown(rec.best) },
                        worstBreakdown = safely { CoverageOptimizer.breakdown(rec.worst) },
                    )
                }
                sets to computeHistories(numbers, drawsSnapshot)
            }
            _state.update { current ->
                val hadSets = current.setAnalyses.isNotEmpty()
                val wanted = if (hadSets) current.k else DEFAULT_K
                current.copy(
                    setAnalyses = analyses,
                    analysisRunning = false,
                    k = wanted.coerceIn(1, maxOf(1, analyses.size)),
                    histories = histories,
                )
            }
        }
        loadHistory()
    }

    /** Loads the past draws used for the entertainment-only counts (once; [force] retries after an error). */
    fun loadHistory(force: Boolean = false) {
        if (historyJob?.isActive == true) return
        if (!force && (draws.isNotEmpty() || _state.value.historyError != null)) return
        _state.update { it.copy(historyLoading = true, historyError = null, historyLoaded = 0, historyTotal = 0) }
        historyJob = viewModelScope.launch {
            val result: Result<List<DrawResult>> = try {
                container.repository.history(HISTORY_DRAWS) { loaded, total ->
                    _state.update { it.copy(historyLoaded = loaded, historyTotal = total) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                Result.failure(e)
            }
            val loaded = result.getOrNull()
            if (loaded.isNullOrEmpty()) {
                _state.update { it.copy(historyLoading = false, historyError = result.exceptionOrNull() ?: IllegalStateException("No draws")) }
                return@launch
            }
            draws = loaded
            _state.update { it.copy(historyLoading = false, historyError = null, historyDrawCount = loaded.size) }
            // Recompute with the fresh draws (also supersedes an analysis started before they arrived).
            onTicketsChanged()
        }
    }

    private fun computeHistories(numbers: List<String>, draws: List<DrawResult>): Map<String, TicketHistory> {
        if (draws.isEmpty()) return emptyMap()
        val map = LinkedHashMap<String, TicketHistory>()
        for (number in numbers) {
            val history = safely { HistoryStats.ticketHistory(number, draws) } ?: continue
            map[number] = history
        }
        return map
    }

    private companion object {
        /** Same window as the statistics tab's default, so both tabs share the cached draws. */
        const val HISTORY_DRAWS: Int = UserPrefs.DEFAULT_STATS_DRAW_COUNT

        /** Initial slider position once enough tickets are known. */
        const val DEFAULT_K: Int = 5
    }
}

/** Thai or ASCII digits -> exactly six ASCII digits, ignoring spaces and separators; null otherwise. */
internal fun normalizeNumber(input: String): String? {
    val digits = toAsciiDigits(input)
    return if (digits.length == 6) digits else null
}

/** Keeps only digits, converting Thai digits to ASCII. */
internal fun toAsciiDigits(input: String): String {
    val sb = StringBuilder()
    for (c in input) {
        when (c) {
            in '0'..'9' -> sb.append(c)
            in '\u0E50'..'\u0E59' -> sb.append('0' + (c - '\u0E50'))
            else -> Unit
        }
    }
    return sb.toString()
}

private fun isSixDigits(number: String): Boolean = number.length == 6 && number.all { it in '0'..'9' }

/** Runs a pure core computation; a failure yields null instead of crashing the screen. */
private inline fun <T> safely(block: () -> T): T? =
    try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        null
    }
