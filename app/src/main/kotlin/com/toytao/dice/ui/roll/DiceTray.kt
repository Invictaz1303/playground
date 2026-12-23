package com.toytao.dice.ui.roll

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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

/**
 * The rolled dice. Each roll ([rollSerial] changes) makes every unlocked die tumble: it spins,
 * swells and flickers through random faces before settling, one die slightly after the other.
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
    // The serial whose animation has finished. Saved, so a rotation does not replay old rolls.
    // The tray first appears after the first roll has already started ([isRolling]), and that
    // roll must tumble too; a tray that reappears with settled dice (tab switch) must not.
    var settledSerial by rememberSaveable {
        mutableIntStateOf(if (isRolling) rollSerial - 1 else rollSerial)
    }
    val movingCount = result.dice.count { !it.locked }
    LaunchedEffect(rollSerial) {
        if (rollSerial != settledSerial) {
            delay(RollTiming.totalMillis(speed, movingCount).toLong())
            settledSerial = rollSerial
        }
    }

    val dieSize = when {
        result.dice.size <= 6 -> 72.dp
        result.dice.size <= 15 -> 60.dp
        else -> 52.dp
    }
    val stagger = RollTiming.staggerMillis(speed, movingCount)
    val duration = RollTiming.dieMillis(speed)

    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        var movingIndex = 0
        result.dice.forEachIndexed { index, die ->
            val order = if (die.locked) 0 else movingIndex++
            val tumbles = !die.locked && duration > 0 && rollSerial != settledSerial
            TrayDie(
                die = die,
                index = index,
                rollSerial = rollSerial,
                tumbles = tumbles,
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

    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(12.dp))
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
            size = size,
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
                    .size(22.dp)
                    .background(MaterialTheme.colorScheme.secondary, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondary,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}
