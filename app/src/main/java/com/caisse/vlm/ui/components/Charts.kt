package com.caisse.vlm.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.caisse.vlm.i18n.L10n
import java.text.NumberFormat
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

/** Number of intervals of every chart scale (graduations at 0, ¼, ½, ¾ and the top). */
const val SCALE_STEPS = 4

/** Fractions of the scale where a graduation is drawn: 0, 0.25, 0.5, 0.75, 1. */
val SCALE_FRACTIONS: List<Float> = (0..SCALE_STEPS).map { it.toFloat() / SCALE_STEPS }

/**
 * Top of a chart scale: the smallest round value ≥ [max] that splits into [SCALE_STEPS] round steps
 * (1 200 000 -> 1 200 000, 1 350 000 -> 1 600 000).
 */
fun niceScaleMax(max: Long): Long {
    if (max <= 0) return SCALE_STEPS.toLong()
    val rawStep = max.toDouble() / SCALE_STEPS
    val magnitude = 10.0.pow(floor(log10(rawStep)))
    val step = listOf(1.0, 1.5, 2.0, 2.5, 3.0, 4.0, 5.0, 6.0, 8.0, 10.0)
        .map { it * magnitude }.first { it >= rawStep - 1e-9 }
    return (step * SCALE_STEPS).roundToLong().coerceAtLeast(max)
}

private fun Double.roundToLong(): Long = kotlin.math.round(this).toLong()

/** Short amount for an axis: "250 k", "1,5 M", "2 Md". */
fun formatCompact(amount: Long): String {
    val nf = NumberFormat.getNumberInstance(L10n.locale).apply { maximumFractionDigits = 1 }
    val abs = kotlin.math.abs(amount)
    return when {
        abs >= 1_000_000_000 -> nf.format(amount / 1e9) + " Md"
        abs >= 1_000_000 -> nf.format(amount / 1e6) + " M"
        abs >= 1_000 -> nf.format(amount / 1e3) + " k"
        else -> amount.toString()
    }
}

/** Labels of a scale: amounts ("250 k"), or percentages when the amounts are hidden. */
fun scaleLabels(scaleMax: Long, hidden: Boolean): List<String> = SCALE_FRACTIONS.map { f ->
    if (hidden) formatPercent(f) else formatCompact((scaleMax * f.toDouble()).roundToLong())
}

/** Labels of a 0 – 100 % scale. */
fun percentScaleLabels(): List<String> = SCALE_FRACTIONS.map(::formatPercent)

/**
 * Horizontal scale above graduated bars: each label is centred on its graduation (the first and the last
 * stay inside the row).
 */
@Composable
fun HorizontalScale(labels: List<String>, modifier: Modifier = Modifier) {
    val style = MaterialTheme.typography.labelSmall
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Layout(
        content = { labels.forEach { Text(it, style = style, color = color, maxLines = 1) } },
        modifier = modifier.fillMaxWidth(),
    ) { measurables, constraints ->
        val placeables = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
        val width = constraints.maxWidth
        val height = placeables.maxOfOrNull { it.height } ?: 0
        layout(width, height) {
            val n = (placeables.size - 1).coerceAtLeast(1)
            placeables.forEachIndexed { i, p ->
                val x = (width * i / n - p.width / 2).coerceIn(0, (width - p.width).coerceAtLeast(0))
                p.place(x, 0)
            }
        }
    }
}

/**
 * Vertical scale beside a column chart: labels centred on the graduations of a plot area that starts
 * [top] below the top of the box and is [plotHeight] high (bottom label = 0).
 */
@Composable
fun VerticalScale(labels: List<String>, top: Dp, plotHeight: Dp, modifier: Modifier = Modifier) {
    val style = MaterialTheme.typography.labelSmall
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Layout(
        content = { labels.forEach { Text(it, style = style, color = color, maxLines = 1) } },
        modifier = modifier,
    ) { measurables, constraints ->
        val placeables = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val topPx = top.roundToPx()
        val plotPx = plotHeight.roundToPx()
        layout(width, height) {
            val n = (placeables.size - 1).coerceAtLeast(1)
            placeables.forEachIndexed { i, p ->
                val y = topPx + plotPx - plotPx * i / n - p.height / 2
                p.place(width - p.width, y.coerceIn(0, (height - p.height).coerceAtLeast(0)))
            }
        }
    }
}

/** Dashed horizontal grid lines of a column chart, at the graduations of the plot area. */
@Composable
fun ChartGrid(top: Dp, plotHeight: Dp, modifier: Modifier = Modifier) {
    val line = MaterialTheme.colorScheme.outlineVariant
    Canvas(modifier) {
        val t = top.toPx()
        val h = plotHeight.toPx()
        val dash = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))
        SCALE_FRACTIONS.forEachIndexed { i, f ->
            val y = t + h * (1 - f)
            drawLine(
                line.copy(alpha = if (i == 0) 0.9f else 0.55f), Offset(0f, y), Offset(size.width, y),
                strokeWidth = if (i == 0) 1.5.dp.toPx() else 1.dp.toPx(),
                pathEffect = if (i == 0) null else dash,
            )
        }
    }
}

/** [ShareBar] with graduation marks at ¼, ½ and ¾ of its length. */
@Composable
fun GraduatedBar(share: Float, color: Color, modifier: Modifier = Modifier, height: Dp = 8.dp) {
    val track = MaterialTheme.colorScheme.surfaceContainerHigh
    val tick = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    Box(modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(50)).background(track)) {
        if (share > 0f) {
            Box(
                Modifier.fillMaxWidth(share.coerceIn(0.02f, 1f)).height(height).clip(RoundedCornerShape(50))
                    .background(Brush.horizontalGradient(listOf(color.copy(alpha = 0.75f), color)))
            )
        }
        Canvas(Modifier.fillMaxWidth().height(height)) {
            SCALE_FRACTIONS.drop(1).dropLast(1).forEach { f ->
                val x = size.width * f
                drawLine(tick, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.dp.toPx())
            }
        }
    }
}
