package com.toytao.dice.ui.history

import com.toytao.dice.core.DieType
import com.toytao.dice.core.HistoryStats
import com.toytao.dice.data.HistoryEntry

/** The history list (newest first) with its summary statistics. */
data class HistoryUiState(
    val entries: List<HistoryEntry> = emptyList(),
    val stats: HistoryStats = HistoryStats.EMPTY,
    /** Mean luck (0.0..1.0) of the entries that have one. */
    val averageLuck: Double? = null,
    /** The die whose face frequencies are charted, or null when nothing suitable was rolled. */
    val chartType: DieType? = null,
) {
    /** Face -> times shown for [chartType], every face present. */
    val chartData: Map<Int, Int>
        get() = chartType?.let { stats.faceFrequency[it] } ?: emptyMap()

    companion object {
        /** Dice with more faces than this make an unreadable bar chart. */
        const val MAX_CHART_FACES = 20

        fun from(entries: List<HistoryEntry>): HistoryUiState {
            if (entries.isEmpty()) return HistoryUiState()
            // Luck is stored with each entry, so the (expensive) distributions are not recomputed.
            val stats = HistoryStats.from(entries.map { it.result }, includeLuck = false)
            val lucks = entries.mapNotNull { it.luck }
            return HistoryUiState(
                entries = entries,
                stats = stats,
                averageLuck = if (lucks.isEmpty()) null else lucks.average(),
                chartType = pickChartType(stats),
            )
        }

        /** The d6 when it was rolled, otherwise the most rolled die that is small enough to chart. */
        fun pickChartType(stats: HistoryStats): DieType? {
            val candidates = stats.faceFrequency.keys.filter { it.sides <= MAX_CHART_FACES }
            if (DieType.D6 in candidates) return DieType.D6
            return candidates.maxByOrNull { stats.diceCount(it) }
        }
    }
}
