package com.nexo.vivigpt.feature.chat.impl

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nexo.vivigpt.core.common.RichNode
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.theme.JetBrainsMonoFontFamily
import com.nexo.vivigpt.core.designsystem.theme.ViviViolet
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow

@Composable
internal fun RenderCartesianChart(
    chart: RichNode.Chart,
    activeIndices: List<Int>,
    seriesColors: List<Color>,
    pointCount: Int,
    safeIdx: Int,
    inkColor: Color,
    onSelectIdx: (Int) -> Unit,
) {
    if (pointCount < 2) return
    val isStacked = chart.stacked || chart.kind == "stacked_bar"
    val allVals = if (isStacked) {
        (0 until pointCount).flatMap { pi ->
            listOf(
                activeIndices.sumOf { si -> chart.series[si].points[pi].value.coerceAtLeast(0.0) },
                activeIndices.sumOf { si -> chart.series[si].points[pi].value.coerceAtMost(0.0) },
            )
        }
    } else {
        activeIndices.flatMap { si -> chart.series[si].points.take(pointCount).map { it.value } }
    }
    val rawMin = chart.minY ?: minOf(0.0, allVals.minOrNull() ?: 0.0)
    val rawMax = chart.maxY ?: maxOf(0.0, allVals.maxOrNull() ?: 1.0)
    val ticks = remember(rawMin, rawMax) { computeNiceTicks(rawMin, rawMax, 4) }
    val minV = ticks.first()
    val maxV = ticks.last()
    val span = (maxV - minV).takeIf { it > 0.0 } ?: 1.0

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Column(
            modifier = Modifier.height(172.dp).padding(vertical = 8.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.End,
        ) {
            ticks.reversed().forEach { t ->
                Text(
                    text = formatRichNumber(t),
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = inkColor.copy(alpha = 0.52f),
                )
            }
        }
        Canvas(
            modifier = Modifier
                .weight(1f)
                .height(172.dp)
                .pointerInput(pointCount) {
                    detectTapGestures { offset ->
                        val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 0.999f)
                        onSelectIdx((frac * pointCount).toInt().coerceIn(0, pointCount - 1))
                    }
                }
                .pointerInput(pointCount) {
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        val frac = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 0.999f)
                        onSelectIdx((frac * pointCount).toInt().coerceIn(0, pointCount - 1))
                    }
                },
        ) {
            val pad = 10.dp.toPx()
            val cell = size.width / pointCount
            fun yFor(v: Double): Float = (size.height - pad * 2) * (1f - ((v - minV) / span).toFloat()) + pad
            val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
            ticks.forEach { t ->
                val y = yFor(t)
                drawLine(inkColor.copy(alpha = 0.08f), Offset(0f, y), Offset(size.width, y), 1.dp.toPx(), pathEffect = dash)
            }
            val zeroY = yFor(0.0).coerceIn(pad, size.height - pad)
            drawLine(inkColor.copy(alpha = 0.22f), Offset(0f, zeroY), Offset(size.width, zeroY), 1.dp.toPx())
            val scrubX = cell * (safeIdx + 0.5f)
            drawLine(ViviViolet.copy(alpha = 0.28f), Offset(scrubX, pad), Offset(scrubX, size.height - pad), 1.dp.toPx(), pathEffect = dash)

            if (isStacked) {
                val barW = (cell * 0.62f).coerceAtLeast(4.dp.toPx())
                for (i in 0 until pointCount) {
                    var posAcc = 0.0
                    var negAcc = 0.0
                    activeIndices.forEach { si ->
                        val v = chart.series[si].points[i].value
                        val color = seriesColors[si]
                        val (startV, endV) = if (v >= 0.0) {
                            val s = posAcc; posAcc += v; s to posAcc
                        } else {
                            val s = negAcc; negAcc += v; s to negAcc
                        }
                        val y1 = yFor(startV)
                        val y2 = yFor(endV)
                        drawRoundRect(
                            color = if (i == safeIdx) color else color.copy(alpha = 0.68f),
                            topLeft = Offset(cell * i + (cell - barW) / 2f, minOf(y1, y2)),
                            size = Size(barW, abs(y2 - y1).coerceAtLeast(2.dp.toPx())),
                            cornerRadius = CornerRadius(3.dp.toPx()),
                        )
                    }
                }
            } else {
                val barIndices = if (chart.kind == "composed") {
                    activeIndices.filter { it != (chart.lineSeriesIndex ?: activeIndices.lastOrNull()) }
                        .ifEmpty { listOf(activeIndices.first()) }
                } else activeIndices
                activeIndices.forEach { si ->
                    val pts = chart.series[si].points.take(pointCount)
                    val color = seriesColors[si]
                    val drawAsLine = chart.kind == "line" || chart.kind == "area" ||
                        (chart.kind == "composed" && si == (chart.lineSeriesIndex ?: activeIndices.lastOrNull()))
                    if (drawAsLine) {
                        val linePath = Path()
                        val areaPath = Path()
                        pts.forEachIndexed { i, p ->
                            val x = cell * (i + 0.5f)
                            val y = yFor(p.value)
                            if (i == 0) {
                                linePath.moveTo(x, y)
                                areaPath.moveTo(x, zeroY)
                                areaPath.lineTo(x, y)
                            } else {
                                linePath.lineTo(x, y)
                                areaPath.lineTo(x, y)
                            }
                        }
                        if (chart.kind == "area") {
                            areaPath.lineTo(cell * (pts.size - 0.5f), zeroY)
                            areaPath.close()
                            drawPath(areaPath, color = color.copy(alpha = 0.2f))
                        }
                        drawPath(linePath, color = color, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
                        pts.forEachIndexed { i, p ->
                            drawCircle(
                                color = color,
                                radius = if (i == safeIdx) 5.5.dp.toPx() else 3.dp.toPx(),
                                center = Offset(cell * (i + 0.5f), yFor(p.value)),
                            )
                        }
                    } else {
                        val group = barIndices.indexOf(si).coerceAtLeast(0)
                        val barSlot = (cell * 0.72f) / barIndices.size.coerceAtLeast(1)
                        pts.forEachIndexed { i, p ->
                            val py = yFor(p.value)
                            drawRoundRect(
                                color = if (i == safeIdx) color else color.copy(alpha = 0.56f),
                                topLeft = Offset(cell * i + cell * 0.14f + group * barSlot, minOf(py, zeroY)),
                                size = Size((barSlot * 0.88f).coerceAtLeast(2.dp.toPx()), abs(py - zeroY).coerceAtLeast(2.dp.toPx())),
                                cornerRadius = CornerRadius(4.dp.toPx()),
                            )
                        }
                    }
                }
            }
        }
    }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(chart.series.first().points.first().label, style = MaterialTheme.typography.labelSmall, color = inkColor.copy(alpha = 0.65f))
        Text(stringResource(R.string.rich_chart_tap_hint), style = MaterialTheme.typography.labelSmall, color = inkColor.copy(alpha = 0.45f))
        Text(chart.series.first().points[pointCount - 1].label, style = MaterialTheme.typography.labelSmall, color = inkColor.copy(alpha = 0.65f))
    }
}

private fun computeNiceTicks(minVal: Double, maxVal: Double, count: Int): List<Double> {
    val range = max(maxVal - minVal, 1e-6)
    val roughStep = range / max(count - 1, 1)
    val mag = 10.0.pow(floor(log10(roughStep)))
    val residual = roughStep / mag
    val niceStep = when {
        residual <= 1.5 -> 1.0 * mag
        residual <= 3.0 -> 2.0 * mag
        residual <= 7.0 -> 5.0 * mag
        else -> 10.0 * mag
    }
    val niceMin = floor(minVal / niceStep) * niceStep
    val niceMax = ceil(maxVal / niceStep) * niceStep
    val out = mutableListOf<Double>()
    var cur = niceMin
    var guard = 0
    while (cur <= niceMax + niceStep * 0.01 && guard < 12) {
        out += cur
        cur += niceStep
        guard++
    }
    return if (out.size >= 2) out else listOf(minVal, maxVal)
}
