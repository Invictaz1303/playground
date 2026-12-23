package com.toytao.dice.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.toytao.dice.R
import com.toytao.dice.core.GameEvaluator
import com.toytao.dice.data.HistoryEntry
import com.toytao.dice.ui.components.ConfirmDialog
import com.toytao.dice.ui.components.DiePalette
import com.toytao.dice.ui.components.DieView
import com.toytao.dice.ui.components.ScreenTitle
import com.toytao.dice.ui.components.SectionHeader
import com.toytao.dice.ui.components.coinSummary
import com.toytao.dice.ui.components.dieName
import com.toytao.dice.ui.components.dieResultDescription
import com.toytao.dice.ui.components.isCoinsOnly
import com.toytao.dice.ui.games.GameInfo
import com.toytao.dice.ui.games.OutcomeFormatter
import com.toytao.dice.ui.games.resolveLine
import com.toytao.dice.ui.roll.Breakdown
import com.toytao.dice.ui.roll.formatOneDecimal
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

private const val MAX_DICE_SHOWN = 12

/** Past rolls, newest first, under a summary of everything rolled so far. */
@Composable
fun HistoryScreen(
    state: HistoryUiState,
    palette: DiePalette,
    onClear: () -> Unit,
    contentPadding: PaddingValues,
) {
    var confirmClear by rememberSaveable { mutableStateOf(false) }
    val locale = LocalConfiguration.current.locales[0]
    val timeFormat = remember(locale) {
        DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, locale)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "title") {
            ScreenTitle(stringResource(R.string.history_title)) {
                IconButton(onClick = { confirmClear = true }, enabled = state.entries.isNotEmpty()) {
                    Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.action_clear_history))
                }
            }
        }
        if (state.entries.isEmpty()) {
            item(key = "empty") {
                Text(
                    text = stringResource(R.string.history_empty),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 24.dp),
                )
            }
        } else {
            item(key = "stats") { StatsCard(state) }
            item(key = "list_header") {
                SectionHeader(
                    text = stringResource(R.string.history_list_header),
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            itemsIndexed(
                items = state.entries,
                key = { index, entry -> "${entry.result.timestamp}_${entry.result.rollNumber}_$index" },
            ) { _, entry ->
                HistoryRow(entry = entry, time = timeFormat.format(Date(entry.result.timestamp)), palette = palette)
            }
        }
    }

    if (confirmClear) {
        ConfirmDialog(
            title = stringResource(R.string.dialog_clear_history_title),
            message = stringResource(R.string.dialog_clear_history_message),
            confirmLabel = stringResource(R.string.action_clear_history),
            onConfirm = {
                onClear()
                confirmClear = false
            },
            onDismiss = { confirmClear = false },
        )
    }
}

@Composable
private fun StatsCard(state: HistoryUiState) {
    val stats = state.stats
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionHeader(stringResource(R.string.history_stats_header))
            // Two tiles per row, so long values and large fonts are not clipped on narrow screens.
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                maxItemsInEachRow = 2,
            ) {
                StatTile(
                    label = stringResource(R.string.stats_rolls),
                    value = stats.count.toString(),
                    modifier = Modifier.weight(1f),
                )
                StatTile(
                    label = stringResource(R.string.stats_dice),
                    value = stats.totalDice.toString(),
                    modifier = Modifier.weight(1f),
                )
                StatTile(
                    label = stringResource(R.string.stats_average),
                    value = formatOneDecimal(stats.averageTotal),
                    modifier = Modifier.weight(1f),
                )
                state.averageLuck?.let { luck ->
                    StatTile(
                        label = stringResource(R.string.stats_luck),
                        value = stringResource(R.string.percent_value, (luck * 100).roundToInt()),
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            val chartType = state.chartType
            if (chartType != null) {
                val name = dieName(chartType)
                val rolled = stats.diceCount(chartType)
                Text(
                    text = pluralStringResource(R.plurals.stats_chart_title, rolled, name, rolled),
                    style = MaterialTheme.typography.titleSmall,
                )
                FaceFrequencyChart(
                    type = chartType,
                    frequency = state.chartData,
                    description = stringResource(R.string.cd_frequency_chart, name),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.semantics(mergeDescendants = true) { },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
        )
    }
}

@Composable
private fun HistoryRow(entry: HistoryEntry, time: String, palette: DiePalette) {
    val result = entry.result
    val rule = entry.rule
    val outcome = if (rule != null) GameEvaluator.evaluate(rule, result) else null
    val coinText = if (result.isCoinsOnly) coinSummary(result) else null
    val totalText = coinText ?: Breakdown.signed(result.total, parenthesise = false)
    val totalDescription = coinText ?: stringResource(R.string.cd_total, totalText)

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = if (rule != null) {
                        stringResource(GameInfo.titleRes(rule)) + " · " + result.notation
                    } else {
                        result.notation
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontFamily = FontFamily.Monospace,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    for (die in result.dice.take(MAX_DICE_SHOWN)) {
                        val description = dieResultDescription(die.type, die.value)
                        DieView(
                            type = die.type,
                            value = die.value,
                            palette = palette,
                            size = 32.dp,
                            modifier = Modifier
                                .alpha(if (die.dropped) 0.38f else 1f)
                                .clearAndSetSemantics { contentDescription = description },
                        )
                    }
                    val hidden = result.dice.size - MAX_DICE_SHOWN
                    if (hidden > 0) {
                        Text(
                            text = stringResource(R.string.history_more_dice, hidden),
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.align(Alignment.CenterVertically),
                        )
                    }
                }
                if (outcome != null) {
                    Text(
                        text = OutcomeFormatter.format(outcome).resolveLine(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Text(
                    text = time,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = totalText,
                style = if (coinText != null) {
                    MaterialTheme.typography.titleLarge
                } else {
                    MaterialTheme.typography.headlineMedium
                },
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { contentDescription = totalDescription },
            )
        }
    }
}
