package com.toytao.dice

import com.toytao.dice.core.DicePool
import com.toytao.dice.core.DiceRandom
import com.toytao.dice.core.DiceRoller
import com.toytao.dice.core.DieType
import com.toytao.dice.core.GameRule
import com.toytao.dice.core.Keep
import com.toytao.dice.core.KeepMode
import com.toytao.dice.data.DiceRepository
import com.toytao.dice.data.HistoryEntry
import com.toytao.dice.data.LastSession
import com.toytao.dice.data.SavedPreset
import com.toytao.dice.feedback.DiceSoundSynth
import com.toytao.dice.feedback.ShakeGate
import com.toytao.dice.ui.history.HistoryTimeDetail
import com.toytao.dice.ui.history.HistoryUiState
import com.toytao.dice.ui.history.historyTimeDetail
import java.io.File
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DataAndFeedbackTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val roller = DiceRoller(DiceRandom.seeded(3))

    @Test
    fun repositoryRoundTripsHistoryPresetsAndPool() = runBlocking {
        val repository = DiceRepository(File(folder.root, "dice"))
        val pool = DicePool.of(DieType.D20, 2, modifier = 3, keep = Keep(KeepMode.HIGHEST, 1))
            .add(DieType.Custom(7), 2)
            .add(DieType.Fudge, 1)
        val entries = listOf(
            HistoryEntry(roller.roll(pool, 10L), GameRule.D20_ADVANTAGE, 0.25),
            HistoryEntry(roller.roll(DicePool.of(DieType.Coin, 3), 11L)),
        )
        val presets = listOf(SavedPreset("id-1", "ชุดโปรด", pool))

        repository.saveHistory(entries)
        repository.savePresets(presets)
        repository.saveLastSession(LastSession(pool, "d20_advantage"))

        val reopened = DiceRepository(File(folder.root, "dice"))
        assertEquals(entries, reopened.loadHistory())
        assertEquals(presets, reopened.loadPresets())
        assertEquals(LastSession(pool, "d20_advantage"), reopened.loadLastSession())
    }

    @Test
    fun repositoryTreatsMissingAndCorruptFilesAsEmpty() = runBlocking {
        val directory = File(folder.root, "dice")
        val repository = DiceRepository(directory)
        assertTrue(repository.loadHistory().isEmpty())
        assertNull(repository.loadLastSession())

        directory.mkdirs()
        File(directory, "history.json").writeText("{ not json")
        File(directory, "last_pool.json").writeText("""{"groups":[{"type":"d6","count":99}]}""")
        File(directory, "presets.json").writeText("""[{"id":"x","name":"n","pool":{"groups":[{"type":"d0","count":1}]}}]""")
        assertTrue(repository.loadHistory().isEmpty())
        assertNull(repository.loadLastSession())
        assertTrue(repository.loadPresets().isEmpty())
    }

    @Test
    fun lastSessionReadsTheBarePoolWrittenByEarlierVersions() = runBlocking {
        val directory = File(folder.root, "dice")
        directory.mkdirs()
        File(directory, "last_pool.json").writeText("""{"groups":[{"type":"d6","count":3}],"modifier":2}""")
        val session = DiceRepository(directory).loadLastSession()
        assertEquals(LastSession(DicePool.of(DieType.D6, 3, modifier = 2), null), session)
    }

    @Test
    fun historyIsCappedAtTheNewestEntries() = runBlocking {
        val repository = DiceRepository(File(folder.root, "dice"))
        val entries = List(DiceRepository.MAX_HISTORY + 20) { HistoryEntry(roller.roll(DicePool.of(DieType.D6), it.toLong())) }
        repository.saveHistory(entries)
        val loaded = repository.loadHistory()
        assertEquals(DiceRepository.MAX_HISTORY, loaded.size)
        assertEquals(entries.first(), loaded.first())
    }

    @Test
    fun historyStatsPreferTheD6ChartAndAverageStoredLuck() {
        val entries = listOf(
            HistoryEntry(roller.roll(DicePool.of(DieType.D20, 5), 1L), luck = 0.2),
            HistoryEntry(roller.roll(DicePool.of(DieType.D6, 1), 2L), luck = 0.6),
            HistoryEntry(roller.roll(DicePool.of(DieType.D100, 1), 3L)),
        )
        val state = HistoryUiState.from(entries)
        assertEquals(3, state.stats.count)
        assertEquals(DieType.D6, state.chartType)
        assertEquals(6, state.chartData.size)
        assertEquals(0.4, state.averageLuck!!, 1e-9)

        val onlyBig = HistoryUiState.from(listOf(HistoryEntry(roller.roll(DicePool.of(DieType.D100, 2), 1L))))
        assertNull(onlyBig.chartType)
        assertTrue(HistoryUiState.from(emptyList()).entries.isEmpty())
    }

    @Test
    fun clatterIsAudibleShortAndDeterministic() {
        val samples = DiceSoundSynth.clatter()
        assertTrue(samples.size in DiceSoundSynth.SAMPLE_RATE / 4..DiceSoundSynth.SAMPLE_RATE)
        val peak = samples.maxOf { abs(it.toInt()) }
        assertTrue(peak in 20_000..Short.MAX_VALUE)
        assertTrue(samples.contentEquals(DiceSoundSynth.clatter()))
        // The tail has died away, so the sound does not end in a click.
        assertTrue(samples.takeLast(200).all { abs(it.toInt()) < 2_000 })
    }

    @Test
    fun shakeGateNeedsForceAndDebounces() {
        val gate = ShakeGate(thresholdG = 2f, debounceNanos = 1_000L)
        assertFalse(gate.onSample(1.0f, 0L))
        assertTrue(gate.onSample(2.5f, 10L))
        assertFalse(gate.onSample(3.0f, 500L))
        assertTrue(gate.onSample(3.0f, 1_200L))
    }

    @Test
    fun historyTimesAreWrittenAsBrieflyAsIsUnambiguous() {
        val zone = TimeZone.getTimeZone("Asia/Bangkok")
        fun at(year: Int, month: Int, day: Int, hour: Int): Long =
            Calendar.getInstance(zone).apply {
                clear()
                set(year, month - 1, day, hour, 0)
            }.timeInMillis
        val now = at(2026, 12, 24, 15)
        assertEquals(HistoryTimeDetail.TIME, historyTimeDetail(at(2026, 12, 24, 0), now, zone))
        assertEquals(HistoryTimeDetail.DAY_AND_TIME, historyTimeDetail(at(2026, 12, 23, 23), now, zone))
        assertEquals(HistoryTimeDetail.DAY_AND_TIME, historyTimeDetail(at(2026, 1, 1, 0), now, zone))
        assertEquals(HistoryTimeDetail.FULL_DATE, historyTimeDetail(at(2025, 12, 24, 15), now, zone))
        // The same instant is still "yesterday" for a reader further west.
        assertEquals(
            HistoryTimeDetail.DAY_AND_TIME,
            historyTimeDetail(at(2026, 12, 24, 0), now, TimeZone.getTimeZone("UTC")),
        )
    }

    @Test
    fun repositoryLeavesNoTemporaryFilesBehind() = runBlocking {
        val directory = File(folder.root, "dice")
        val repository = DiceRepository(directory)
        repeat(3) { repository.saveLastSession(LastSession(DicePool.of(DieType.D6, it + 1), null)) }
        assertEquals(listOf("last_pool.json"), directory.list()!!.toList())
        assertEquals(LastSession(DicePool.of(DieType.D6, 3), null), repository.loadLastSession())
    }
}
