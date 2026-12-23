package th.lotto.scan.ui.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import th.lotto.core.FrequencyEntry
import th.lotto.core.StatKind
import th.lotto.core.ThaiDate
import th.lotto.scan.R
import th.lotto.scan.ui.common.EmptyState
import th.lotto.scan.ui.common.ErrorState
import th.lotto.scan.ui.common.HonestyNote
import th.lotto.scan.ui.common.LoadingState
import th.lotto.scan.ui.common.NoticeCard
import th.lotto.scan.ui.common.ResponsiblePlayNote
import th.lotto.scan.ui.common.SectionCard
import th.lotto.scan.ui.common.StatsDisclaimer
import th.lotto.scan.ui.common.TicketNumberText
import th.lotto.scan.ui.common.errorMessage
import th.lotto.scan.ui.theme.DigitStyles

/**
 * Tab 4 "สถิติ": historical frequency of last-2 / last-3 / first-3 digits (entertainment only).
 *
 * HONESTY: everything here describes past draws only. The disclaimer is shown above the data and again
 * next to the lists; no wording may suggest that a number is "due" or "hot".
 *
 * The app shell provides the top bar and bottom navigation; this composable only scrolls its own content.
 */
@Composable
fun StatsScreen(
    modifier: Modifier = Modifier,
    viewModel: StatsViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsState()

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        StatsDisclaimer()

        SourceCard(
            state = state,
            onSelectCount = viewModel::selectDrawCount,
            onRefresh = viewModel::refresh,
        )

        val current = state.current
        when {
            state.hasData && current != null -> {
                val error = state.error
                if (error != null && !state.isLoading) {
                    NoticeCard(
                        text = stringResource(R.string.stats_refresh_failed, errorMessage(error)),
                        title = stringResource(R.string.stats_refresh_failed_title),
                        icon = Icons.Filled.Warning,
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
                KindSelector(selected = state.kind, onSelect = viewModel::selectKind)
                TopCard(kind = state.kind, stats = current)
                DigitCard(stats = current)
                BottomCard(kind = state.kind, stats = current)
                NeverSeenCard(stats = current)
                StatsDisclaimer()
            }
            state.isLoading -> LoadingState(
                message = if (state.progressTotal > 0 && state.progressLoaded > 0) {
                    stringResource(R.string.stats_loading_progress, state.progressLoaded, state.progressTotal)
                } else {
                    stringResource(R.string.stats_loading)
                },
            )
            state.error != null -> ErrorState(
                message = errorMessage(state.error),
                onRetry = viewModel::refresh,
            )
            else -> EmptyState(message = stringResource(R.string.stats_empty))
        }

        HonestyNote()
        ResponsiblePlayNote()
    }
}

/** Which draws the statistics use, how many to use, and the refresh button. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SourceCard(
    state: StatsUiState,
    onSelectCount: (Int) -> Unit,
    onRefresh: () -> Unit,
) {
    SectionCard(title = stringResource(R.string.stats_source_title)) {
        Text(
            text = stringResource(R.string.stats_count_label),
            style = MaterialTheme.typography.labelLarge,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (option in StatsViewModel.DRAW_COUNT_OPTIONS) {
                FilterChip(
                    selected = option == state.requestedCount,
                    onClick = { onSelectCount(option) },
                    label = { Text(text = stringResource(R.string.stats_count_option, option)) },
                )
            }
        }

        val newest = state.newest
        val oldest = state.oldest
        if (state.hasData && newest != null && oldest != null) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(
                    R.string.stats_range,
                    state.drawCount,
                    ThaiDate.formatShort(oldest),
                    ThaiDate.formatShort(newest),
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
            if (!state.isLoading && state.drawCount < state.requestedCount) {
                Text(
                    text = stringResource(R.string.stats_partial, state.drawCount, state.requestedCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (state.isLoading) {
            Spacer(modifier = Modifier.height(8.dp))
            if (state.progressTotal > 0 && state.progressLoaded > 0) {
                val fraction = (state.progressLoaded.toFloat() / state.progressTotal.toFloat()).coerceIn(0f, 1f)
                LinearProgressIndicator(
                    progress = { fraction },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(
                        R.string.stats_loading_progress,
                        state.progressLoaded,
                        state.progressTotal,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        FilledTonalButton(
            onClick = onRefresh,
            enabled = !state.isLoading,
        ) {
            Icon(
                imageVector = Icons.Filled.Refresh,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = stringResource(R.string.action_refresh))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun KindSelector(
    selected: StatKind,
    onSelect: (StatKind) -> Unit,
) {
    Column {
        Text(
            text = stringResource(R.string.stats_kind_label),
            style = MaterialTheme.typography.labelLarge,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (kind in StatKind.values()) {
                FilterChip(
                    selected = kind == selected,
                    onClick = { onSelect(kind) },
                    label = { Text(text = kind.labelTh) },
                )
            }
        }
    }
}

@Composable
private fun TopCard(kind: StatKind, stats: KindStats) {
    SectionCard(title = stringResource(R.string.stats_top_title, kind.labelTh)) {
        Text(
            text = stringResource(R.string.stats_samples, stats.table.totalSamples, stats.table.drawCount),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(8.dp))
        FrequencyList(entries = stats.top, barColor = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun BottomCard(kind: StatKind, stats: KindStats) {
    SectionCard(title = stringResource(R.string.stats_bottom_title, kind.labelTh)) {
        FrequencyList(entries = stats.bottom, barColor = MaterialTheme.colorScheme.tertiary)
    }
}

/** Rows of "number | bar | count", bars scaled to the largest count in [entries]. */
@Composable
private fun FrequencyList(entries: List<FrequencyEntry>, barColor: Color) {
    if (entries.isEmpty()) {
        Text(
            text = stringResource(R.string.state_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    val maxCount = entries.maxOf { it.count }.coerceAtLeast(1)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (entry in entries) {
            FrequencyRow(entry = entry, maxCount = maxCount, barColor = barColor)
        }
    }
}

@Composable
private fun FrequencyRow(entry: FrequencyEntry, maxCount: Int, barColor: Color) {
    val fraction = (entry.count.toFloat() / maxCount.toFloat()).coerceIn(0.03f, 1f)
    val lastSeen = entry.lastSeen
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TicketNumberText(
                number = entry.number,
                modifier = Modifier.widthIn(min = 72.dp),
                style = DigitStyles.Medium,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(18.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(fraction)
                        .background(barColor),
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.stats_count_times, entry.count),
                modifier = Modifier.widthIn(min = 56.dp),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.End,
            )
        }
        if (lastSeen != null) {
            Text(
                text = stringResource(R.string.stats_last_seen, ThaiDate.formatShort(lastSeen)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** One small column chart (digits 0-9) per position of the drawn numbers. */
@Composable
private fun DigitCard(stats: KindStats) {
    SectionCard(title = stringResource(R.string.stats_digit_title)) {
        val positions = stats.digitFrequency
        if (positions.isEmpty()) {
            Text(
                text = stringResource(R.string.state_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            val maxCount = positions.maxOf { row -> row.maxOrNull() ?: 0 }.coerceAtLeast(1)
            positions.forEachIndexed { index, counts ->
                if (index > 0) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                }
                Text(
                    text = stringResource(R.string.stats_digit_position, index + 1),
                    style = MaterialTheme.typography.labelLarge,
                )
                Spacer(modifier = Modifier.height(4.dp))
                DigitBars(counts = counts, maxCount = maxCount)
            }
        }
    }
}

@Composable
private fun DigitBars(counts: List<Int>, maxCount: Int) {
    val barColor = MaterialTheme.colorScheme.secondary
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Bottom,
    ) {
        counts.forEachIndexed { digit, count ->
            val description = stringResource(R.string.stats_bar_description, digit.toString(), count)
            val barHeight = (DIGIT_BAR_MAX_HEIGHT_DP * count.toFloat() / maxCount.toFloat()).coerceAtLeast(2f)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clearAndSetSemantics { contentDescription = description },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = count.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.6f)
                        .height(barHeight.dp)
                        .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                        .background(barColor),
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = digit.toString(),
                    style = DigitStyles.Small,
                )
            }
        }
    }
}

@Composable
private fun NeverSeenCard(stats: KindStats) {
    SectionCard(title = stringResource(R.string.stats_never_title)) {
        Text(
            text = stringResource(R.string.stats_never_count, stats.neverSeenCount, stats.possibleCount),
            style = MaterialTheme.typography.bodyMedium,
        )
        if (stats.neverSeen.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stats.neverSeen.joinToString(separator = "  "),
                style = DigitStyles.Small,
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.stats_never_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private const val DIGIT_BAR_MAX_HEIGHT_DP: Float = 72f
