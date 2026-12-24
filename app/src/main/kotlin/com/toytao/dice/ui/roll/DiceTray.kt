package com.toytao.dice.ui.roll

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.toytao.dice.R
import com.toytao.dice.core.DieResult
import com.toytao.dice.core.RollResult
import com.toytao.dice.data.AnimationSpeed
import com.toytao.dice.ui.components.DiePalette
import com.toytao.dice.ui.components.DieView
import com.toytao.dice.ui.components.dieResultDescription
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.delay

private const val DROPPED_ALPHA = 0.38f
private const val FACE_CHANGES = 12
private const val LOCKED_SCALE = 0.8f

/**
 * The rolled dice. While [isRolling] every unlocked die tumbles: it spins, swells and flickers
 * through random faces before settling, one die slightly after the other. The view model decides
 * when a roll is over; the moment it says so every die shows its real face, also when the
 * animation was restarted by a rotation and has not caught up yet.
 * Tapping a die locks or unlocks it when [lockEnabled] is true; otherwise the dice are not buttons.
 */
@Composable
fun DiceTray(
    result: RollResult,
    rollSerial: Int,
    isRolling: Boolean,
    speed: AnimationSpeed,
    palette: DiePalette,
    lockEnabled: Boolean,
    onToggleLock: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val movingCount = result.dice.count { !it.locked }
    val count = result.dice.size
    val dieSize = when {
        count <= 6 -> 72.dp
        count <= 15 -> 60.dp
        count <= 24 -> 52.dp
        else -> 44.dp
    }
    // A full tray is packed a little tighter, so 40 dice stay on one screen.
    val gap = if (count > 24) 6.dp else 8.dp
    val stagger = RollTiming.staggerMillis(speed, movingCount)
    val duration = RollTiming.dieMillis(speed)

    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(gap, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(gap),
    ) {
        var movingIndex = 0
        result.dice.forEachIndexed { index, die ->
            val order = if (die.locked) 0 else movingIndex++
            TrayDie(
                die = die,
                index = index,
                rollSerial = rollSerial,
                tumbles = isRolling && !die.locked && duration > 0,
                startDelayMillis = order * stagger,
                durationMillis = duration,
                size = dieSize,
                palette = palette,
                lockEnabled = lockEnabled,
                onToggleLock = onToggleLock,
            )
        }
    }
}

@Composable
private fun TrayDie(
    die: DieResult,
    index: Int,
    rollSerial: Int,
    tumbles: Boolean,
    startDelayMillis: Int,
    durationMillis: Int,
    size: Dp,
    palette: DiePalette,
    lockEnabled: Boolean,
    onToggleLock: (Int) -> Unit,
) {
    // Starts at 0 in the same frame the new result arrives, so the outcome never flashes early.
    val progress = remember(rollSerial) { Animatable(if (tumbles) 0f else 1f) }
    LaunchedEffect(rollSerial) {
        if (progress.value < 1f) {
            delay(startDelayMillis.toLong())
            progress.animateTo(1f, tween(durationMillis, easing = LinearOutSlowInEasing))
        }
    }
    // The roll is over (or this die was never part of it): show the real face at once.
    LaunchedEffect(rollSerial, tumbles) {
        if (!tumbles) progress.snapTo(1f)
    }

    val fraction = progress.value
    val rolling = fraction < 1f
    val shownValue = if (rolling) {
        val tick = (fraction * FACE_CHANGES).toInt()
        Random(rollSerial * 100_003 + index * 101 + tick).nextInt(die.type.minValue, die.type.maxValue + 1)
    } else {
        die.value
    }

    val description = dieResultDescription(die.type, die.value)
    val lockedText = stringResource(R.string.state_locked)
    val droppedText = stringResource(R.string.state_dropped)
    val lockLabel = stringResource(if (die.locked) R.string.action_unlock_die else R.string.action_lock_die)
    val state = when {
        die.locked -> lockedText
        die.dropped -> droppedText
        else -> null
    }
    val slot = RoundedCornerShape(12.dp)

    Box(
        modifier = Modifier
            .size(size)
            .clip(slot)
            .then(
                // A held die sits in a framed slot, so it stands out from the ones still in play.
                if (die.locked) {
                    Modifier
                        .background(MaterialTheme.colorScheme.secondaryContainer)
                        .border(2.dp, MaterialTheme.colorScheme.secondary, slot)
                } else {
                    Modifier
                },
            )
            .then(
                if (lockEnabled) {
                    Modifier.clickable(
                        enabled = !rolling,
                        onClickLabel = lockLabel,
                        role = Role.Button,
                        onClick = { onToggleLock(index) },
                    )
                } else {
                    Modifier
                },
            )
            .semantics(mergeDescendants = true) {
                contentDescription = description
                if (state != null) stateDescription = state
            },
        contentAlignment = Alignment.Center,
    ) {
        val direction = if (index % 2 == 0) 1f else -1f
        DieView(
            type = die.type,
            value = shownValue,
            palette = palette,
            size = if (die.locked) size * LOCKED_SCALE else size,
            modifier = Modifier
                .clearAndSetSemantics { }
                .graphicsLayer {
                    val scale = 0.72f + 0.28f * fraction + 0.18f * sin(fraction * PI).toFloat()
                    rotationZ = (1f - fraction) * 540f * direction
                    scaleX = scale
                    scaleY = scale
                    alpha = if (die.dropped && !rolling) DROPPED_ALPHA else 1f
                },
        )
        if (die.locked) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(2.dp)
                    .size(20.dp)
                    .background(MaterialTheme.colorScheme.secondary, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondary,
                    modifier = Modifier.size(13.dp),
                )
            }
        }
    }
}
