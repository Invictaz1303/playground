package th.lotto.scan.ui.check

import android.app.Application
import android.graphics.Bitmap
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import th.lotto.core.CheckResult
import th.lotto.core.DrawDate
import th.lotto.core.DrawDates
import th.lotto.core.DrawResult
import th.lotto.core.OcrBlock
import th.lotto.core.PrizeChecker
import th.lotto.core.TicketNumberExtractor
import th.lotto.scan.AppContainer
import th.lotto.scan.appContainer
import th.lotto.scan.data.LotteryError

/** Why the single-ticket scan produced no number. */
enum class ScanProblem {
    /** OCR worked but no 6-digit ticket number was found. */
    NOT_FOUND,

    /** Camera, decoding or OCR failure. */
    FAILED,
}

/** UI state of the "ตรวจหวย" tab. */
data class CheckUiState(
    /** Draw chosen in the picker; null = the latest draw. */
    val selectedDate: DrawDate? = null,
    /** Dates offered by the past-draw picker, newest first. */
    val dates: List<DrawDate> = emptyList(),
    val loadingDraw: Boolean = true,
    val draw: DrawResult? = null,
    val drawError: Throwable? = null,
    /** Up to 6 ASCII digits typed or scanned by the user. */
    val input: String = "",
    val inputError: Boolean = false,
    /** True when [input] was filled from a scan (the user should double-check it). */
    val inputFromScan: Boolean = false,
    val result: CheckResult? = null,
    val showScanner: Boolean = false,
    val scanning: Boolean = false,
    val scanProblem: ScanProblem? = null,
    /** More than one number was found in the photo: the user picks one. */
    val scanCandidates: List<String> = emptyList(),
)

/**
 * State holder for [CheckScreen]: loads the latest or a chosen past draw and checks a typed or
 * camera-scanned 6-digit number against it.
 */
class CheckViewModel(application: Application) : AndroidViewModel(application) {
    private val container: AppContainer = application.appContainer

    private val _state = MutableStateFlow(CheckUiState())
    val state: StateFlow<CheckUiState> = _state.asStateFlow()

    private var loadJob: Job? = null

    /** SystemClock.elapsedRealtime() of the last draw load that was started; throttles automatic reloads. */
    private var lastLoadStartedAt: Long = 0L

    init {
        loadDraw(date = null, forceRefresh = false)
        refreshDates()
    }

    // ---- Draw loading -------------------------------------------------------------------------

    /** Picks a draw; null = the latest one. */
    fun selectDate(date: DrawDate?) {
        val current = _state.value
        if (date == current.selectedDate && current.draw != null && current.drawError == null) return
        loadDraw(date = date, forceRefresh = false)
    }

    /** Reloads the currently selected draw (retry button / refresh icon). */
    fun refresh() {
        loadDraw(date = _state.value.selectedDate, forceRefresh = true)
    }

    /**
     * Called when the screen comes back to the foreground. Android keeps the process alive for days, so the
     * "latest" draw on screen may be an old one, and a draw that was incomplete may have been completed.
     */
    fun onResume() {
        val state = _state.value
        val showsLatest = state.selectedDate == null
        val incomplete = state.draw?.isComplete == false
        if (!showsLatest && !incomplete) return
        // The repository answers from memory while its copy of the latest draw is still fresh.
        autoReload(forceRefresh = incomplete)
    }

    /** Reloads the selected draw unless a load is running or one was started a moment ago. */
    private fun autoReload(forceRefresh: Boolean) {
        if (_state.value.loadingDraw) return
        if (SystemClock.elapsedRealtime() - lastLoadStartedAt < AUTO_RELOAD_MIN_INTERVAL_MS) return
        loadDraw(date = _state.value.selectedDate, forceRefresh = forceRefresh)
    }

    private fun loadDraw(date: DrawDate?, forceRefresh: Boolean) {
        loadJob?.cancel()
        lastLoadStartedAt = SystemClock.elapsedRealtime()
        _state.update { state ->
            val sameSelection = state.selectedDate == date
            state.copy(
                selectedDate = date,
                loadingDraw = true,
                drawError = null,
                // Keep showing the current draw while the same selection is being refreshed.
                draw = if (sameSelection) state.draw else null,
                result = if (sameSelection) state.result else null,
            )
        }
        loadJob = viewModelScope.launch {
            val loaded: Result<DrawResult> = try {
                if (date == null) container.repository.latest(forceRefresh) else loadPastDraw(date)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                Result.failure(error)
            }
            val draw = loaded.getOrNull()
            if (draw != null) {
                _state.update { state ->
                    state.copy(
                        loadingDraw = false,
                        draw = draw,
                        drawError = null,
                        // Re-check the number already on screen against the newly loaded draw.
                        result = state.result?.let { previous -> checkOrNull(previous.number, draw) },
                    )
                }
                refreshDates()
            } else {
                _state.update { state ->
                    state.copy(loadingDraw = false, drawError = loaded.exceptionOrNull())
                }
            }
        }
    }

    /**
     * The repository only answers for exact dates, and the picker offers nominal dates (1st/16th).
     * When a nominal date has no result, the known shifted dates are tried before giving up.
     */
    private suspend fun loadPastDraw(date: DrawDate): Result<DrawResult> {
        val first = container.repository.draw(date)
        if (first.isSuccess || first.exceptionOrNull() !is LotteryError.NotFound) return first
        val alternates = try {
            DrawDates.alternates(date)
        } catch (error: Exception) {
            emptyList()
        }
        for (alternate in alternates) {
            val attempt = container.repository.draw(alternate)
            if (attempt.isSuccess) return attempt
            if (attempt.exceptionOrNull() !is LotteryError.NotFound) return attempt
        }
        return first
    }

    private fun refreshDates() {
        viewModelScope.launch {
            val dates = try {
                container.repository.selectableDates()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                emptyList()
            }
            if (dates.isNotEmpty()) {
                _state.update { it.copy(dates = dates.distinct()) }
            }
        }
    }

    // ---- Manual input -------------------------------------------------------------------------

    fun onInputChange(text: String) {
        val digits = toAsciiDigits(text).take(TICKET_DIGITS)
        _state.update { state ->
            if (digits == state.input) {
                state
            } else {
                state.copy(input = digits, inputError = false, inputFromScan = false, result = null)
            }
        }
    }

    fun clearInput() {
        _state.update { it.copy(input = "", inputError = false, inputFromScan = false, result = null) }
    }

    /** Checks the typed number against the loaded draw. */
    fun check() {
        val state = _state.value
        if (state.input.length != TICKET_DIGITS) {
            _state.update { it.copy(inputError = true, result = null) }
            return
        }
        val draw = state.draw ?: return
        val result = checkOrNull(state.input, draw)
        _state.update { it.copy(inputError = result == null, result = result) }
        // An incomplete draw cannot give a final verdict: look for the prizes published since the last load.
        // loadDraw re-checks the number on screen when the draw arrives.
        if (!draw.isComplete) autoReload(forceRefresh = true)
    }

    private fun checkOrNull(number: String, draw: DrawResult): CheckResult? = try {
        PrizeChecker.check(number, draw)
    } catch (error: Exception) {
        null
    }

    // ---- Single-ticket scan -------------------------------------------------------------------

    fun openScanner() {
        _state.update { it.copy(showScanner = true, scanProblem = null, scanCandidates = emptyList()) }
    }

    fun closeScanner() {
        _state.update { it.copy(showScanner = false, scanProblem = null) }
    }

    /** Camera / gallery failure reported by CameraCapture. */
    fun onScanError(@Suppress("UNUSED_PARAMETER") error: Throwable) {
        _state.update { it.copy(scanning = false, scanProblem = ScanProblem.FAILED) }
    }

    /** OCR runs on-device; the bitmap is never stored or uploaded. */
    fun onImageCaptured(bitmap: Bitmap) {
        if (_state.value.scanning) return
        _state.update { it.copy(scanning = true, scanProblem = null) }
        viewModelScope.launch {
            val numbers: List<String>? = try {
                val blocks = container.textScanner.scan(bitmap).getOrNull()
                if (blocks == null) null else candidateNumbers(blocks)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                null
            }
            when {
                numbers == null ->
                    _state.update { it.copy(scanning = false, scanProblem = ScanProblem.FAILED) }

                numbers.isEmpty() ->
                    _state.update { it.copy(scanning = false, scanProblem = ScanProblem.NOT_FOUND) }

                numbers.size == 1 -> {
                    _state.update { it.copy(scanning = false) }
                    useScannedNumber(numbers.first())
                }

                else ->
                    _state.update {
                        it.copy(
                            scanning = false,
                            showScanner = false,
                            scanProblem = null,
                            scanCandidates = numbers,
                        )
                    }
            }
        }
    }

    /** Every 6-digit number found in the photo, the extractor's best guess first. */
    private fun candidateNumbers(blocks: List<OcrBlock>): List<String> {
        val all = TicketNumberExtractor.extract(blocks).map { it.number }
        val best = TicketNumberExtractor.extractSingle(blocks)?.number
        val ordered = if (best != null) listOf(best) + all else all
        return ordered
            .filter { it.length == TICKET_DIGITS && it.all { c -> c in '0'..'9' } }
            .distinct()
            .take(MAX_SCAN_CANDIDATES)
    }

    /** The user picked one of several scanned numbers (or the scan found exactly one). */
    fun useScannedNumber(number: String) {
        _state.update {
            it.copy(
                input = number,
                inputError = false,
                inputFromScan = true,
                result = null,
                showScanner = false,
                scanProblem = null,
                scanCandidates = emptyList(),
            )
        }
        check()
    }

    fun dismissCandidates() {
        _state.update { it.copy(scanCandidates = emptyList()) }
    }

    private fun toAsciiDigits(text: String): String {
        val builder = StringBuilder(text.length)
        for (c in text) {
            when (c) {
                in '0'..'9' -> builder.append(c)
                in '\u0E50'..'\u0E59' -> builder.append('0' + (c - '\u0E50'))
            }
        }
        return builder.toString()
    }

    companion object {
        const val TICKET_DIGITS: Int = 6
        const val MAX_SCAN_CANDIDATES: Int = 12
        private const val AUTO_RELOAD_MIN_INTERVAL_MS: Long = 20_000L
    }
}
