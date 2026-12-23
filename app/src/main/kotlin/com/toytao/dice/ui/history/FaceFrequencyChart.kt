package com.toytao.dice.ui.history

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.toytao.dice.core.DieType
import com.toytao.dice.ui.components.faceName

/**
 * A bar per face of [type], as tall as the face was frequent, with the count above each bar's
 * column and the face below. Screen readers get [description] instead of the drawing.
 */
@Composable
fun FaceFrequencyChart(
    type: DieType,
    frequency: Map<Int, Int>,
    description: String,
    modifier: Modifier = Modifier,
) {
    val faces = frequency.keys.sorted()
    if (faces.isEmpty()) return
    val counts = faces.map { frequency[it] ?: 0 }
    val highest = (counts.maxOrNull() ?: 0).coerceAtLeast(1)
    val barColor = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val compact = faces.size > 12

    Column(modifier = modifier.clearAndSetSemantics { contentDescription = description }) {
        if (!compact) {
            Row(modifier = Modifier.fillMaxWidth()) {
                for (count in counts) {
                    Text(
                        text = count.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(96.dp),
        ) {
            val slot = size.width / faces.size
            val barWidth = slot * 0.6f
            val radius = CornerRadius(barWidth * 0.2f, barWidth * 0.2f)
            counts.forEachIndexed { index, count ->
                val left = slot * index + (slot - barWidth) / 2f
                drawRoundRect(trackColor, Offset(left, 0f), Size(barWidth, size.height), radius)
                val barHeight = size.height * count / highest
                if (barHeight > 0f) {
                    drawRoundRect(
                        color = barColor,
                        topLeft = Offset(left, size.height - barHeight),
                        size = Size(barWidth, barHeight),
                        cornerRadius = radius,
                    )
                }
            }
        }
        Row(modifier = Modifier.fillMaxWidth()) {
            faces.forEachIndexed { index, face ->
                // Twenty labels do not fit a phone, so a crowded chart names every second face.
                val label = when {
                    compact && index % 2 == 0 -> ""
                    type == DieType.Coin || type == DieType.Fudge -> faceName(type, face)
                    else -> face.toString()
                }
                Text(
                    text = label,
                    style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
