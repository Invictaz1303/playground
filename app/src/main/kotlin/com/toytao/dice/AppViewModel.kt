package com.toytao.dice

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.toytao.dice.core.DicePool
import com.toytao.dice.core.DiceRoller
import com.toytao.dice.core.DieType
import com.toytao.dice.core.Distribution
import com.toytao.dice.core.GamePreset
import com.toytao.dice.core.GamePresets
import com.toytao.dice.core.Probability
import com.toytao.dice.data.AnimationSpeed
import com.toytao.dice.data.AppSettings
import com.toytao.dice.data.DiceColor
import com.toytao.dice.data.DiceRepository
import com.toytao.dice.data.HistoryEntry
import com.toytao.dice.data.LastSession
import com.toytao.dice.data.SavedPreset
import com.toytao.dice.data.SettingsRepository
import com.toytao.dice.data.ThemeMode
import com.toytao.dice.data.settingsDataStore
import com.toytao.dice.feedback.DiceSoundPlayer
import com.toytao.dice.feedback.Haptics
import com.toytao.dice.ui.history.HistoryUiState
import com.toytao.dice.ui.roll.RollAction
import com.toytao.dice.ui.roll.RollReducer
import com.toytao.dice.ui.roll.RollTiming
import com.toytao.dice.ui.roll.RollUiState
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One-off notices shown as a snackbar. */
enum class UiMessage { PRESET_SAVED, PRESET_DELETED, HISTORY_CLEARED, DICE_LIMIT_REACHED, POOL_CLEARED }

/**
 * The single view model of the app. It owns the roll state, the history, the saved presets and
 * the settings, and triggers sound and haptics. UI state is exposed as [StateFlow]s.
 */
class AppViewModel(application: Application) : AndroidViewModel(application) {

    private val settingsRepository = SettingsRepository(application.settingsDataStore)
    private val diceRepository = DiceRepository(File(application.filesDir, "dice"))
    private val roller = DiceRoller()
    private val soundPlayer = DiceSoundPlayer()
    private val haptics = Haptics(application)

    /**
     * Runs the file writes. Unlike [viewModelScope] it is not cancelled when the view model is
     * cleared, so a save requested just before the activity finishes still reaches the disk.
     * Each write is short and ends on its own.
     */
    private val saveScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** Null until the stored settings have been read, so the first frame uses the right theme. */
    val settings: StateFlow<AppSettings?> =
        settingsRepository.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _roll = MutableStateFlow(RollUiState())
    val roll: StateFlow<RollUiState> = _roll.asStateFlow()

    private val _presets = MutableStateFlow<List<SavedPreset>>(emptyList())
    val presets: StateFlow<List<SavedPreset>> = _presets.asStateFlow()

    private val _historyEntries = MutableStateFlow<List<HistoryEntry>>(emptyList())
    val history: StateFlow<HistoryUiState> = _historyEntries
        .map { entries -> HistoryUiState.from(entries) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, HistoryUiState())

    private val _messages = MutableSharedFlow<UiMessage>(extraBufferCapacity = 4)
    val messages: SharedFlow<UiMessage> = _messages.asSharedFlow()

    /** The most recently computed distribution, reused while the pool stays the same. */
    @Volatile
    private var cachedDistribution: Pair<DicePool, Distribution?>? = null

    init {
        viewModelScope.launch { restore() }
        viewModelScope.launch { trackExpectedValue() }
    }

    // ---- Pool editing -------------------------------------------------------------------

    fun addDie(type: DieType) {
        if (!_roll.value.pool.canAdd(1)) {
            _messages.tryEmit(UiMessage.DICE_LIMIT_REACHED)
            return
        }
        _roll.update { RollReducer.addDie(it, type) }
    }

    fun removeDie(type: DieType) = _roll.update { RollReducer.removeDie(it, type) }

    /** Adds one die with [sides] faces; false when [sides] is not a valid die. */
    fun addCustomDie(sides: Int): Boolean {
        val type = DieType.ofSides(sides) ?: return false
        addDie(type)
        return true
    }

    fun changeModifier(delta: Int) = _roll.update { RollReducer.changeModifier(it, delta) }

    /** Live input from the notation field. */
    fun onNotationChanged(text: String) = _roll.update { RollReducer.applyNotation(it, text) }

    /** The table as it was just before the last [clearPool], until it is restored or outdated. */
    private var beforeClear: RollUiState? = null

    /** Empties the pool and the table. The snackbar it triggers offers [undoClear]. */
    fun clearPool() {
        val before = _roll.value
        if (before.pool.isEmpty && before.result == null) return
        beforeClear = before
        _roll.update { RollReducer.clear(it) }
        _messages.tryEmit(UiMessage.POOL_CLEARED)
    }

    /** Puts back what [clearPool] removed, unless the user has started something new since. */
    fun undoClear() {
        val before = beforeClear ?: return
        beforeClear = null
        _roll.update { RollReducer.undoClear(it, before) }
    }

    // ---- Games and presets --------------------------------------------------------------

    fun selectGame(game: GamePreset) = _roll.update { RollReducer.selectGame(it, game) }

    fun exitGame() = _roll.update { RollReducer.exitGame(it) }

    fun loadPreset(preset: SavedPreset) = _roll.update { RollReducer.loadPool(it, preset.pool) }

    /** Saves the current pool under [name]; ignored when the pool or the name is empty. */
    fun saveCurrentPoolAsPreset(name: String) {
        val pool = _roll.value.pool
        val cleanName = name.trim().take(MAX_PRESET_NAME_LENGTH)
        if (pool.isEmpty || cleanName.isEmpty()) return
        val preset = SavedPreset(UUID.randomUUID().toString(), cleanName, pool)
        _presets.update { (it + preset).takeLast(MAX_PRESETS) }
        persistPresets()
        _messages.tryEmit(UiMessage.PRESET_SAVED)
    }

    fun deletePreset(id: String) {
        _presets.update { list -> list.filterNot { it.id == id } }
        persistPresets()
        _messages.tryEmit(UiMessage.PRESET_DELETED)
    }

    // ---- Rolling ------------------------------------------------------------------------

    /** The big button: a fresh roll, or the next roll of a hold round in poker dice. */
    fun roll() {
        val state = _roll.value
        performRoll(reroll = state.primaryAction == RollAction.REROLL_UNLOCKED)
    }

    /** Free play: rerolls every die that is not locked. */
    fun rerollUnlocked() {
        if (_roll.value.showRerollUnlocked) performRoll(reroll = true)
    }

    /** Starts a new round of a multi-roll game with all dice released. */
    fun newRound() = performRoll(reroll = false)

    fun toggleLock(index: Int) = _roll.update { RollReducer.toggleLock(it, index) }

    private fun performRoll(reroll: Boolean) {
        val state = _roll.value
        if (!state.canRoll) return
        val current = settings.value ?: AppSettings()
        val now = System.currentTimeMillis()
        val previous = state.result
        val result = if (reroll && previous != null && state.resultMatchesPool) {
            roller.reroll(previous, now, keepLocked = true)
        } else {
            roller.roll(state.pool, now)
        }
        val movingDice = result.dice.count { !it.locked }
        val animationMillis = RollTiming.totalMillis(current.animationSpeed, movingDice)
        val rule = state.activeGame?.rule

        _roll.update { RollReducer.applyRoll(it, result, animate = animationMillis > 0) }
        if (current.soundEnabled) soundPlayer.play()
        if (current.hapticsEnabled) haptics.rollStart()
        // Recorded at once, so leaving the app during the animation does not lose the roll.
        val entry = HistoryEntry(result, rule, luck = null)
        addToHistory(entry)

        viewModelScope.launch {
            val luck = async(Dispatchers.Default) { distributionFor(result.pool)?.luck(result.total) }
            delay(animationMillis.toLong())
            if (current.hapticsEnabled && animationMillis > 0) haptics.result()
            // Show the total as soon as the dice settle; the luck figure follows when it is ready.
            _roll.update { RollReducer.finishRoll(it, result, luck = null) }
            val luckValue = luck.await()
            _roll.update { RollReducer.finishRoll(it, result, luckValue) }
            if (luckValue != null) setHistoryLuck(entry, luckValue)
        }
    }

    private fun distributionFor(pool: DicePool): Distribution? {
        cachedDistribution?.let { (cachedPool, distribution) ->
            if (cachedPool == pool) return distribution
        }
        val distribution = if (pool.isEmpty) null else Probability.distribution(pool)
        cachedDistribution = pool to distribution
        return distribution
    }

    /** Keeps [RollUiState.expected] in step with the pool without blocking the main thread. */
    private suspend fun trackExpectedValue() {
        _roll.map { it.pool }.distinctUntilChanged().collectLatest { pool ->
            val expected = if (pool.isEmpty) {
                null
            } else {
                withContext(Dispatchers.Default) { Probability.expectedValue(pool) }
            }
            _roll.update { if (it.pool == pool) it.copy(expected = expected) else it }
        }
    }

    // ---- History ------------------------------------------------------------------------

    fun clearHistory() {
        _historyEntries.value = emptyList()
        if (!restored) historyClearedBeforeRestore = true
        persistHistory()
        _messages.tryEmit(UiMessage.HISTORY_CLEARED)
    }

    private fun addToHistory(entry: HistoryEntry) {
        _historyEntries.update { (listOf(entry) + it).take(DiceRepository.MAX_HISTORY) }
        persistHistory()
    }

    /** Adds the luck figure to [entry] once it is known; a no-op when the entry is gone. */
    private fun setHistoryLuck(entry: HistoryEntry, luck: Double) {
        var changed = false
        _historyEntries.update { entries ->
            val index = entries.indexOfFirst { it === entry }
            changed = index >= 0
            if (index < 0) entries else entries.toMutableList().also { it[index] = entry.copy(luck = luck) }
        }
        if (changed) persistHistory()
    }

    // ---- Settings -----------------------------------------------------------------------

    fun setThemeMode(mode: ThemeMode) = updateSettings { it.copy(themeMode = mode) }
    fun setDynamicColor(enabled: Boolean) = updateSettings { it.copy(dynamicColor = enabled) }
    fun setDiceColor(color: DiceColor) = updateSettings { it.copy(diceColor = color) }
    fun setSoundEnabled(enabled: Boolean) = updateSettings { it.copy(soundEnabled = enabled) }
    fun setHapticsEnabled(enabled: Boolean) = updateSettings { it.copy(hapticsEnabled = enabled) }
    fun setShakeToRoll(enabled: Boolean) = updateSettings { it.copy(shakeToRoll = enabled) }
    fun setKeepScreenOn(enabled: Boolean) = updateSettings { it.copy(keepScreenOn = enabled) }
    fun setAnimationSpeed(speed: AnimationSpeed) = updateSettings { it.copy(animationSpeed = speed) }

    private fun updateSettings(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch {
            try {
                settingsRepository.update(transform)
            } catch (e: IOException) {
                // The settings file could not be written (disk full, unreadable file). The
                // setting keeps its old value; that must not crash the app.
            }
        }
    }

    // ---- Persistence --------------------------------------------------------------------

    private var restored = false

    /** True when the history was cleared while the stored one was still loading. */
    private var historyClearedBeforeRestore = false

    private suspend fun restore() {
        val storedHistory = diceRepository.loadHistory()
        val storedPresets = diceRepository.loadPresets()
        val storedSession = diceRepository.loadLastSession()

        // Anything the user did while the files were loading comes first, and must be written
        // back because nothing could be saved until now.
        val historyChanged = _historyEntries.value.isNotEmpty() || historyClearedBeforeRestore
        val presetsChanged = _presets.value.isNotEmpty()
        if (!historyClearedBeforeRestore) {
            _historyEntries.update { (it + storedHistory).take(DiceRepository.MAX_HISTORY) }
        }
        _presets.update { (storedPresets + it).takeLast(MAX_PRESETS) }
        if (storedSession != null) {
            val game = storedSession.gameId?.let(GamePresets::byId)
            _roll.update { state ->
                val untouched = state.pool == DicePool.EMPTY && state.result == null && state.activeGame == null
                if (untouched) RollReducer.restoreSession(state, storedSession.pool, game) else state
            }
        }
        restored = true
        if (historyChanged) persistHistory()
        if (presetsChanged) persistPresets()

        // From here on every change of the pool or the game is written back (latest value wins).
        _roll.map { it.session() }.distinctUntilChanged().collectLatest { session ->
            delay(SAVE_POOL_DELAY_MS)
            diceRepository.saveLastSession(session)
        }
    }

    private fun RollUiState.session() = LastSession(pool, activeGame?.id)

    private fun persistHistory() {
        if (!restored) return
        val snapshot = _historyEntries.value
        saveScope.launch { diceRepository.saveHistory(snapshot) }
    }

    private fun persistPresets() {
        if (!restored) return
        val snapshot = _presets.value
        saveScope.launch { diceRepository.savePresets(snapshot) }
    }

    override fun onCleared() {
        soundPlayer.release()
        // The debounced save above dies with viewModelScope; write the final state now.
        if (restored) {
            val session = _roll.value.session()
            saveScope.launch { diceRepository.saveLastSession(session) }
        }
        super.onCleared()
    }

    companion object {
        const val MAX_PRESETS = 50
        const val MAX_PRESET_NAME_LENGTH = 40
        private const val SAVE_POOL_DELAY_MS = 400L
    }
}
