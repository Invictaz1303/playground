package com.toytao.dice.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.toytao.dice.R
import com.toytao.dice.core.DieType

/**
 * One die drawn on a Canvas: a d6 with pips, a fudge die with its mark, and every other die as
 * its silhouette with the value written inside. Purely visual; callers supply the semantics.
 *
 * @param value the face to show, or null for a blank die.
 */
@Composable
fun DieView(
    type: DieType,
    value: Int?,
    palette: DiePalette,
    modifier: Modifier = Modifier,
    size: Dp = 64.dp,
) {
    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.matchParentSize()) {
            drawDie(type, value, palette)
        }
        val text = if (value == null) null else writtenFace(type, value)
        if (text != null) {
            val scale = when (glyphColumns(text)) {
                0, 1 -> 0.42f
                2 -> 0.34f
                3 -> 0.26f
                else -> 0.2f
            } * when (type) {
                DieType.D4 -> 0.8f
                // The number sits in the upper face of the kite, which is narrower than the box.
                DieType.D10 -> 0.88f
                else -> 1f
            }
            // The text is part of the drawing, so it scales with the die, not with the font setting.
            val fontSize = with(LocalDensity.current) { (size * scale).toSp() }
            Text(
                text = text,
                color = palette.ink,
                fontSize = fontSize,
                lineHeight = fontSize,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.offset(y = size * verticalNudge(type)),
            )
        }
    }
}

/** Text written on the die, or null when the face is drawn (d6 pips, fudge marks). */
@Composable
private fun writtenFace(type: DieType, value: Int): String? = when (type) {
    DieType.D6, DieType.Fudge -> null
    DieType.Coin -> stringResource(
        if (value == DieType.Coin.HEADS) R.string.coin_heads_short else R.string.coin_tails_short,
    )
    else -> value.toString()
}

/** Characters that take up width: Thai vowel and tone marks sit above or below their consonant. */
private fun glyphColumns(text: String): Int = text.count { char ->
    val category = Character.getType(char)
    category != Character.NON_SPACING_MARK.toInt() && category != Character.ENCLOSING_MARK.toInt()
}

/** Moves the number to the visual centre of shapes whose centroid is not the box centre. */
private fun verticalNudge(type: DieType): Float = when (type) {
    DieType.D4 -> 0.13f
    DieType.D10 -> -0.05f
    DieType.D12 -> 0.02f
    else -> 0f
}
