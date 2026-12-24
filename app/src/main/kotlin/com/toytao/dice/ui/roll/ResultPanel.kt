package com.toytao.dice.ui.roll

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.toytao.dice.R
import com.toytao.dice.core.DieType
import com.toytao.dice.core.GameOutcome
import com.toytao.dice.core.RollResult
import com.toytao.dice.data.AnimationSpeed
import com.toytao.dice.ui.components.DiePalette
import com.toytao.dice.ui.components.DieView
import com.toytao.dice.ui.components.coinSummary
import com.toytao.dice.ui.components.isCoinsOnly
import com.toytao.dice.ui.games.OutcomeFormatter
import com.toytao.dice.ui.games.OutcomeTone
import com.toytao.dice.ui.games.resolve
import kotlin.math.roundToInt

/**
 * The table. The answer comes first, so it is on screen right after a roll however many dice
 * there are: the total (or the verdict of the game), then the dice that produced it.
 */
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
                EmptyTable(hasDice = !state.pool.isEmpty, shakeEnabled = shakeEnabled, palette = palette)
            } else {
                val outcome = state.outcome
                TotalBlock(
                    result = result,
                    isRolling = state.isRolling,
                    // The pool is written right below the table; repeat it only when it differs.
                    showNotation = !state.resultMatchesPool,
                    hasOutcome = outcome != null,
                )
                // Everything above the dice keeps its height while they tumble, so the tray
                // does not jump when the answer appears.
                if (outcome != null) OutcomeBanner(outcome, pending = state.isRolling)
                DiceTray(
                    result = result,
                    rollSerial = state.rollSerial,
                    isRolling = state.isRolling,
                    speed = speed,
                    palette = palette,
                    lockEnabled = state.canLock,
                    onToggleLock = onToggleLock,
                )
                if (!state.isRolling) {
                    // Once a die is locked the user knows how it works.
                    if (state.canLock && result.lockedCount == 0) {
                        Text(
                            text = stringResource(
                                if (state.isHoldRound) R.string.roll_hold_hint else R.string.roll_lock_hint,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                    // "Better than 50%" says nothing about heads or tails, nor about a hand
                    // that is still being built.
                    if (!result.isCoinsOnly && !state.isHoldRound) state.luck?.let { LuckMeter(it) }
                }
            }
        }
    }
}

@Composable
private fun EmptyTable(hasDice: Boolean, shakeEnabled: Boolean, palette: DiePalette) {
    val message = when {
        !hasDice -> R.string.roll_empty_pool_hint
        shakeEnabled -> R.string.roll_ready_shake_hint
        else -> R.string.roll_ready_hint
    }
    Column(
        modifier = Modifier.padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Blank dice waiting on the table: decoration only.
        Row(
            modifier = Modifier
                .alpha(if (hasDice) 0.85f else 0.45f)
                .clearAndSetSemantics { },
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (type in listOf(DieType.D20, DieType.D6, DieType.D8)) {
                DieView(type = type, value = null, palette = palette, size = 36.dp)
            }
        }
        Text(
            text = stringResource(message),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * The rule verdict, e.g. "สูง (12)" or "ฟูลเฮาส์". Announced politely by screen readers.
 * While the dice tumble ([pending]) it is an empty box of the same size.
 */
@Composable
private fun OutcomeBanner(outcome: GameOutcome, pending: Boolean) {
    val text = OutcomeFormatter.format(outcome)
    val (container, content) = when {
        pending -> MaterialTheme.colorScheme.surfaceContainerHighest to MaterialTheme.colorScheme.onSurface
        text.tone == OutcomeTone.GOOD ->
            MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
        text.tone == OutcomeTone.BAD ->
            MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        else -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
    }
    Surface(
        color = container,
        contentColor = content,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (pending) {
                    Modifier.clearAndSetSemantics { }
                } else {
                    Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
                },
            ),
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .alpha(if (pending) 0f else 1f),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = text.headline.resolve(),
                style = MaterialTheme.typography.headlineMedium,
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

/**
 * The total and how it came about. With a game verdict next to it ([hasOutcome]) the total is
 * the small print: the verdict is what the players look at.
 */
@Composable
private fun TotalBlock(result: RollResult, isRolling: Boolean, showNotation: Boolean, hasOutcome: Boolean) {
    // Coins are named (heads / tails) instead of being added up as 1 and 0.
    val coinText = if (result.isCoinsOnly) coinSummary(result) else null
    val totalText = coinText ?: Breakdown.signed(result.total, parenthesise = false)
    val announcement = when {
        isRolling -> stringResource(R.string.roll_in_progress)
        coinText != null -> coinText
        else -> stringResource(R.string.cd_total, totalText)
    }
    val notation = wrappableNotation(result.notation)
    val label = when {
        coinText != null -> if (showNotation) notation else null
        showNotation -> stringResource(R.string.roll_total_label, notation)
        else -> stringResource(R.string.roll_total_label_plain)
    }
    // Lines that appear when the dice settle take up their room from the start.
    val settledOnly = if (isRolling) Modifier.alpha(0f).clearAndSetSemantics { } else Modifier
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (label != null) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = if (isRolling) "…" else totalText,
            style = when {
                hasOutcome -> MaterialTheme.typography.headlineMedium
                coinText != null -> MaterialTheme.typography.displaySmall
                else -> MaterialTheme.typography.displayLarge
            },
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics {
                liveRegion = LiveRegionMode.Polite
                contentDescription = announcement
            },
        )
        // In a game the dice and the verdict say it all; the sum is spelled out only when a
        // modifier makes it differ from the dice.
        val breakdown = when {
            coinText != null -> null
            hasOutcome && result.modifier == 0 -> null
            else -> Breakdown.build(result)
        }
        if (breakdown != null) {
            Text(
                text = breakdown,
                style = MaterialTheme.typography.bodyLarge.copy(lineBreak = LineBreak.Heading),
                textAlign = TextAlign.Center,
                modifier = settledOnly,
            )
        }
        val dropped = Breakdown.dropped(result)
        if (dropped.isNotEmpty()) {
            Text(
                text = stringResource(R.string.roll_dropped, dropped.joinToString(", ")),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = settledOnly,
            )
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
            textAlign = TextAlign.Center,
        )
        LinearProgressIndicator(
            progress = { luck.toFloat().coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth(),
            gapSize = 0.dp,
            drawStopIndicator = {},
        )
    }
}
