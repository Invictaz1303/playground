package th.lotto.scan.ui.random

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import th.lotto.core.PickKind
import th.lotto.core.RandomPick
import th.lotto.scan.AppContainer
import th.lotto.scan.appContainer

/** UI state of the "สุ่มเลข" tab. */
data class RandomUiState(
    val kind: PickKind = PickKind.SIX,
    val count: Int = 1,
    /** The numbers of the latest generation, in generation order. */
    val current: List<RandomPick> = emptyList(),
    /** Everything generated in this session, newest first. */
    val history: List<RandomPick> = emptyList(),
    /** Increases with every generation; the screen keys the roll animation on it. */
    val generation: Int = 0,
)

/**
 * State holder for [RandomScreen]: random 6/3/2-digit numbers from the SecureRandom-backed
 * [th.lotto.core.RandomPicker], with an in-memory (session only) history.
 */
class RandomViewModel(application: Application) : AndroidViewModel(application) {
    private val container: AppContainer = application.appContainer

    private val _state = MutableStateFlow(RandomUiState())
    val state: StateFlow<RandomUiState> = _state.asStateFlow()

    /** Total numbers generated in this session (keeps indices stable when the history is trimmed). */
    private var generatedTotal: Int = 0

    fun setKind(kind: PickKind) {
        _state.update { it.copy(kind = kind) }
    }

    fun setCount(count: Int) {
        _state.update { it.copy(count = count.coerceIn(MIN_COUNT, MAX_COUNT)) }
    }

    fun generate() {
        val snapshot = _state.value
        val numbers = container.randomPicker.pickMany(snapshot.kind, snapshot.count, distinct = true)
        if (numbers.isEmpty()) return
        val picks = numbers.map { number ->
            generatedTotal += 1
            RandomPick(kind = snapshot.kind, number = number, index = generatedTotal)
        }
        _state.update { state ->
            state.copy(
                current = picks,
                history = (picks.asReversed() + state.history).take(MAX_HISTORY),
                generation = state.generation + 1,
            )
        }
    }

    fun clearHistory() {
        _state.update { it.copy(history = emptyList()) }
    }

    companion object {
        const val MIN_COUNT: Int = 1
        const val MAX_COUNT: Int = 10
        const val MAX_HISTORY: Int = 200
    }
}
