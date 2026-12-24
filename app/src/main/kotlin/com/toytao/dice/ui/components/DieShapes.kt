package com.toytao.dice.ui.components

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.toytao.dice.core.DieType
import com.toytao.dice.data.DiceColor
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Colours of one die: [body] fill, [ink] for pips and numbers, [edge] for the outline. */
@Immutable
data class DiePalette(val body: Color, val ink: Color, val edge: Color)

fun DiceColor.toPalette(): DiePalette = DiePalette(Color(body), Color(ink), Color(edge))

/**
 * Draws the silhouette of [type] filling the canvas, plus the marks that are drawn rather than
 * written: pips for a d6 and the plus / minus of a fudge die. Pass null as [value] for a blank die.
 */
internal fun DrawScope.drawDie(type: DieType, value: Int?, palette: DiePalette) {
    val side = size.minDimension
    val origin = Offset((size.width - side) / 2f, (size.height - side) / 2f)
    val strokeWidth = side * 0.05f
    val outline = Stroke(width = strokeWidth, join = StrokeJoin.Round)

    when (type) {
        DieType.D6, DieType.Fudge -> {
            val inset = side * 0.07f
            val topLeft = Offset(origin.x + inset, origin.y + inset)
            val square = Size(side - 2 * inset, side - 2 * inset)
            val radius = CornerRadius(side * 0.16f, side * 0.16f)
            drawRoundRect(palette.body, topLeft, square, radius)
            drawRoundRect(palette.edge, topLeft, square, radius, style = outline)
        }
        DieType.Coin -> {
            val centre = Offset(origin.x + side / 2f, origin.y + side / 2f)
            drawCircle(palette.body, side * 0.45f, centre)
            drawCircle(palette.edge, side * 0.45f, centre, style = outline)
            drawCircle(palette.edge, side * 0.36f, centre, style = Stroke(width = strokeWidth * 0.5f))
        }
        else -> {
            val path = silhouette(type, origin, side)
            drawPath(path, palette.body)
            drawPath(path, palette.edge, style = outline)
            if (type == DieType.D10) drawD10Facets(origin, side, palette.edge, strokeWidth * 0.5f)
        }
    }

    if (value == null) return
    when (type) {
        DieType.D6 -> drawPips(value, origin, side, palette.ink)
        DieType.Fudge -> drawFudgeMark(value, origin, side, palette.ink)
        else -> Unit
    }
}

/** Outline of the polygonal dice inside a square of [side] pixels at [origin]. */
private fun silhouette(type: DieType, origin: Offset, side: Float): Path {
    fun at(x: Float, y: Float) = Offset(origin.x + x * side, origin.y + y * side)
    return when (type) {
        DieType.D4 -> pathOf(listOf(at(0.5f, 0.08f), at(0.95f, 0.88f), at(0.05f, 0.88f)))
        DieType.D8 -> pathOf(listOf(at(0.5f, 0.04f), at(0.96f, 0.5f), at(0.5f, 0.96f), at(0.04f, 0.5f)))
        // A kite, widest well below the middle, so it cannot be mistaken for the square d8.
        DieType.D10 -> pathOf(
            listOf(at(0.5f, 0.02f), at(D10_RIGHT, D10_WAIST), at(0.5f, 0.98f), at(D10_LEFT, D10_WAIST)),
        )
        DieType.D12 -> regularPolygon(at(0.5f, 0.52f), side * 0.48f, 5, -90f)
        DieType.D20 -> regularPolygon(at(0.5f, 0.5f), side * 0.48f, 6, -90f)
        DieType.D100 -> regularPolygon(at(0.5f, 0.5f), side * 0.47f, 10, -90f)
        else -> regularPolygon(at(0.5f, 0.5f), side * 0.48f, 8, -67.5f)
    }
}

private const val D10_LEFT = 0.12f
private const val D10_RIGHT = 0.88f
private const val D10_WAIST = 0.68f

/** The two lower faces of a d10, hinted at under the face that carries the number. */
private fun DrawScope.drawD10Facets(origin: Offset, side: Float, color: Color, width: Float) {
    fun at(x: Float, y: Float) = Offset(origin.x + x * side, origin.y + y * side)
    val faint = color.copy(alpha = 0.7f)
    val meet = at(0.5f, 0.8f)
    drawLine(faint, at(D10_LEFT, D10_WAIST), meet, width, StrokeCap.Round)
    drawLine(faint, at(D10_RIGHT, D10_WAIST), meet, width, StrokeCap.Round)
    drawLine(faint, meet, at(0.5f, 0.98f), width, StrokeCap.Round)
}

private fun pathOf(points: List<Offset>): Path = Path().apply {
    points.forEachIndexed { index, point ->
        if (index == 0) moveTo(point.x, point.y) else lineTo(point.x, point.y)
    }
    close()
}

private fun regularPolygon(centre: Offset, radius: Float, corners: Int, startDegrees: Float): Path {
    val points = List(corners) { index ->
        val angle = (startDegrees + 360f * index / corners) * PI / 180.0
        Offset(centre.x + radius * cos(angle).toFloat(), centre.y + radius * sin(angle).toFloat())
    }
    return pathOf(points)
}

/** Classic pip layout for 1..6; other values draw nothing. */
private fun DrawScope.drawPips(value: Int, origin: Offset, side: Float, color: Color) {
    val low = 0.29f
    val mid = 0.5f
    val high = 0.71f
    val spots: List<Pair<Float, Float>> = when (value) {
        1 -> listOf(mid to mid)
        2 -> listOf(low to low, high to high)
        3 -> listOf(low to low, mid to mid, high to high)
        4 -> listOf(low to low, high to low, low to high, high to high)
        5 -> listOf(low to low, high to low, mid to mid, low to high, high to high)
        6 -> listOf(low to low, high to low, low to mid, high to mid, low to high, high to high)
        else -> emptyList()
    }
    for ((x, y) in spots) {
        drawCircle(color, side * 0.075f, Offset(origin.x + x * side, origin.y + y * side))
    }
}

/** A plus for +1, a minus for -1 and nothing for the blank face. */
private fun DrawScope.drawFudgeMark(value: Int, origin: Offset, side: Float, color: Color) {
    if (value == 0) return
    val centre = Offset(origin.x + side / 2f, origin.y + side / 2f)
    val arm = side * 0.2f
    val width = side * 0.09f
    drawLine(color, Offset(centre.x - arm, centre.y), Offset(centre.x + arm, centre.y), width, StrokeCap.Round)
    if (value > 0) {
        drawLine(color, Offset(centre.x, centre.y - arm), Offset(centre.x, centre.y + arm), width, StrokeCap.Round)
    }
}
