package com.toytao.dice.ui.roll

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.toytao.dice.R
import com.toytao.dice.core.GameOutcome
import com.toytao.dice.core.RollResult
import com.toytao.dice.data.AnimationSpeed
import com.toytao.dice.ui.components.DiePalette
import com.toytao.dice.ui.components.coinSummary
import com.toytao.dice.ui.components.isCoinsOnly
import com.toytao.dice.ui.games.OutcomeFormatter
import com.toytao.dice.ui.games.OutcomeTone
import com.toytao.dice.ui.games.resolve
import kotlin.math.roundToInt

/** The table: the rolled dice, the total and how it came about, then the rule outcome. */
@Composable
fun ResultPanel(
    state: RollUiState,
    speed: AnimationSpeed,
    palette: DiePalette,
    shakeEnabled: Boolean,
    onToggleLock: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val result = state.result
            if (result == null) {
                EmptyTable(hasDice = !state.pool.isEmpty, shakeEnabled = shakeEnabled)
            } else {
                DiceTray(
                    result = result,
                    rollSerial = state.rollSerial,
                    isRolling = state.isRolling,
                    speed = speed,
                    palette = palette,
                    lockEnabled = state.canLock,
                    onToggleLock = onToggleLock,
                )
                TotalBlock(result = result, isRolling = state.isRolling)
                if (!state.isRolling) {
                    // Below the dice, so the tray does not jump when the verdict appears.
                    state.outcome?.let { OutcomeBanner(it) }
                    // "Better than 50%" says nothing about heads or tails.
                    if (!result.isCoinsOnly) state.luck?.let { LuckMeter(it) }
                    if (state.canLock) {
                        Text(
                            text = stringResource(R.string.roll_lock_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyTable(hasDice: Boolean, shakeEnabled: Boolean) {
    val message = when {
        !hasDice -> R.string.roll_empty_pool_hint
        shakeEnabled -> R.string.roll_ready_shake_hint
        else -> R.string.roll_ready_hint
    }
    Text(
        text = stringResource(message),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(vertical = 24.dp),
    )
}

/** The rule verdict, e.g. "สูง (12)" or "ฟูลเฮาส์". Announced politely by screen readers. */
@Composable
private fun OutcomeBanner(outcome: GameOutcome) {
    val text = OutcomeFormatter.format(outcome)
    val (container, content) = when (text.tone) {
        OutcomeTone.GOOD -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
        OutcomeTone.BAD -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        OutcomeTone.NEUTRAL ->
            MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
    }
    Surface(
        color = container,
        contentColor = content,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = text.headline.resolve(),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            if (text.details.isNotEmpty()) {
                val details = ArrayList<String>(text.details.size)
                for (detail in text.details) details.add(detail.resolve())
                Text(
                    text = details.joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun TotalBlock(result: RollResult, isRolling: Boolean) {
    // Coins are named (heads / tails) instead of being added up as 1 and 0.
    val coinText = if (result.isCoinsOnly) coinSummary(result) else null
    val totalText = coinText ?: Breakdown.signed(result.total, parenthesise = false)
    val announcement = when {
        isRolling -> stringResource(R.string.roll_in_progress)
        coinText != null -> coinText
        else -> stringResource(R.string.cd_total, totalText)
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = if (coinText != null) result.notation else stringResource(R.string.roll_total_label, result.notation),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Text(
            text = if (isRolling) "…" else totalText,
            style = if (coinText != null) {
                MaterialTheme.typography.displaySmall
            } else {
                MaterialTheme.typography.displayLarge
            },
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics {
                liveRegion = LiveRegionMode.Polite
                contentDescription = announcement
            },
        )
        if (!isRolling) {
            val breakdown = if (coinText != null) null else Breakdown.build(result)
            breakdown?.let { line ->
                Text(
                    text = line,
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                )
            }
            val dropped = Breakdown.dropped(result)
            if (dropped.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.roll_dropped, dropped.joinToString(", ")),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** How lucky the roll was: the share of possible outcomes it beats. */
@Composable
private fun LuckMeter(luck: Double) {
    val percent = (luck * 100).roundToInt().coerceIn(0, 100)
    val label = stringResource(R.string.roll_luck, percent)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clearAndSetSemantics { contentDescription = label },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        LinearProgressIndicator(
            progress = { luck.toFloat().coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth(0.6f),
        )
    }
}
