package com.nexo.vivigpt.feature.chat.impl

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nexo.vivigpt.core.common.RichNode
import com.nexo.vivigpt.core.designsystem.theme.JetBrainsMonoFontFamily
import com.nexo.vivigpt.core.designsystem.theme.ViviViolet
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

@Composable
internal fun RenderHorizontalBarChart(
    chart: RichNode.Chart,
    activeIndices: List<Int>,
    seriesColors: List<Color>,
    safeIdx: Int,
    inkColor: Color,
    onSelectIdx: (Int) -> Unit,
) {
    val first = chart.series.getOrNull(activeIndices.first()) ?: return
    val maxV = chart.maxY ?: (first.points.maxOfOrNull { abs(it.value) }?.takeIf { it > 0.0 } ?: 1.0)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        first.points.forEachIndexed { idx, pt ->
            val ratio = (abs(pt.value) / maxV).toFloat().coerceIn(0.03f, 1f)
            val color = seriesColors[activeIndices.first()]
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onSelectIdx(idx) }
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(pt.label, style = MaterialTheme.typography.bodySmall, fontWeight = if (idx == safeIdx) FontWeight.Bold else FontWeight.Normal, color = inkColor)
                    Text("${formatRichNumber(pt.value)} ${chart.unit}".trim(), style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily), color = color)
                }
                Box(modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(50)).background(inkColor.copy(alpha = 0.08f))) {
                    Box(modifier = Modifier.fillMaxWidth(ratio).height(10.dp).clip(RoundedCornerShape(50)).background(if (idx == safeIdx) color else color.copy(alpha = 0.72f)))
                }
            }
        }
    }
}

@Composable
internal fun RenderRadarChart(
    chart: RichNode.Chart,
    activeIndices: List<Int>,
    seriesColors: List<Color>,
    safeIdx: Int,
    inkColor: Color,
    onSelectIdx: (Int) -> Unit,
) {
    val axes = chart.series.firstOrNull()?.points ?: return
    if (axes.size < 3) return
    val maxV = chart.maxY ?: (activeIndices.flatMap { chart.series[it].points }.maxOfOrNull { it.value }?.takeIf { it > 0.0 } ?: 10.0)
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(190.dp)
            .pointerInput(axes.size) {
                detectTapGestures { offset ->
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val angle = (kotlin.math.atan2((offset.y - cy).toDouble(), (offset.x - cx).toDouble()) + PI / 2.0)
                    val norm = if (angle < 0) angle + 2 * PI else angle
                    val idx = ((norm / (2 * PI)) * axes.size).toInt().coerceIn(0, axes.lastIndex)
                    onSelectIdx(idx)
                }
            },
    ) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val radius = min(cx, cy) * 0.78f
        val n = axes.size
        listOf(0.33f, 0.66f, 1f).forEach { ring ->
            val p = Path()
            for (i in 0 until n) {
                val theta = -PI / 2.0 + (2 * PI * i / n)
                val x = cx + radius * ring * cos(theta).toFloat()
                val y = cy + radius * ring * sin(theta).toFloat()
                if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
            }
            p.close()
            drawPath(p, color = inkColor.copy(alpha = 0.14f), style = Stroke(1.dp.toPx()))
        }
        for (i in 0 until n) {
            val theta = -PI / 2.0 + (2 * PI * i / n)
            drawLine(inkColor.copy(alpha = 0.14f), Offset(cx, cy), Offset(cx + radius * cos(theta).toFloat(), cy + radius * sin(theta).toFloat()), 1.dp.toPx())
        }
        activeIndices.forEach { si ->
            val pts = chart.series[si].points
            val c = seriesColors[si]
            val p = Path()
            for (i in 0 until min(n, pts.size)) {
                val frac = (pts[i].value / maxV).toFloat().coerceIn(0f, 1f)
                val theta = -PI / 2.0 + (2 * PI * i / n)
                val x = cx + radius * frac * cos(theta).toFloat()
                val y = cy + radius * frac * sin(theta).toFloat()
                if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
            }
            p.close()
            drawPath(p, color = c.copy(alpha = 0.22f))
            drawPath(p, color = c, style = Stroke(2.dp.toPx()))
        }
    }
    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        axes.forEachIndexed { i, pt ->
            FilterChip(selected = i == safeIdx, onClick = { onSelectIdx(i) }, label = { Text(pt.label) })
        }
    }
}

@Composable
internal fun RenderScatterChart(
    chart: RichNode.Chart,
    safeIdx: Int,
    inkColor: Color,
    onSelectIdx: (Int) -> Unit,
) {
    val pts = chart.points2d
    if (pts.isEmpty()) return
    val minX = pts.minOf { it.x }
    val maxX = pts.maxOf { it.x }.let { if (it <= minX) minX + 1.0 else it }
    val minY = pts.minOf { it.y }
    val maxY = pts.maxOf { it.y }.let { if (it <= minY) minY + 1.0 else it }
    val groups = pts.map { it.series.ifBlank { "data" } }.distinct()
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(172.dp)
            .pointerInput(pts) {
                detectTapGestures { offset ->
                    val pad = 14.dp.toPx()
                    val best = pts.indices.minByOrNull { i ->
                        val px = pad + (size.width - pad * 2) * ((pts[i].x - minX) / (maxX - minX)).toFloat()
                        val py = pad + (size.height - pad * 2) * (1f - ((pts[i].y - minY) / (maxY - minY)).toFloat())
                        (offset.x - px) * (offset.x - px) + (offset.y - py) * (offset.y - py)
                    } ?: 0
                    onSelectIdx(best)
                }
            },
    ) {
        val pad = 14.dp.toPx()
        drawLine(inkColor.copy(alpha = 0.2f), Offset(pad, size.height - pad), Offset(size.width - pad, size.height - pad), 1.dp.toPx())
        drawLine(inkColor.copy(alpha = 0.2f), Offset(pad, pad), Offset(pad, size.height - pad), 1.dp.toPx())
        pts.forEachIndexed { idx, pt ->
            val px = pad + (size.width - pad * 2) * ((pt.x - minX) / (maxX - minX)).toFloat()
            val py = pad + (size.height - pad * 2) * (1f - ((pt.y - minY) / (maxY - minY)).toFloat())
            val color = RichChartPalette[groups.indexOf(pt.series.ifBlank { "data" }).coerceAtLeast(0) % RichChartPalette.size]
            val r = (4f + (pt.size.toFloat().coerceIn(0.5f, 4f) * 2.5f)).dp.toPx()
            drawCircle(color = if (idx == safeIdx) color else color.copy(alpha = 0.7f), radius = r, center = Offset(px, py))
        }
    }
}

@Composable
internal fun RenderHeatmapChart(
    chart: RichNode.Chart,
    safeIdx: Int,
    inkColor: Color,
    onSelectIdx: (Int) -> Unit,
) {
    val rows = chart.heatmapRows
    if (rows.isEmpty()) return
    val all = rows.flatMap { it.values }
    val minV = all.minOrNull() ?: 0.0
    val maxV = (all.maxOrNull() ?: 1.0).let { if (it <= minV) minV + 1.0 else it }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        rows.forEachIndexed { rIdx, row ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onSelectIdx(rIdx) }
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = row.label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (rIdx == safeIdx) FontWeight.Bold else FontWeight.Normal,
                    color = inkColor,
                    modifier = Modifier.width(64.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                row.values.forEach { v ->
                    val frac = ((v - minV) / (maxV - minV)).toFloat().coerceIn(0.08f, 1f)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(26.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(ViviViolet.copy(alpha = frac)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = formatRichNumber(v),
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = if (frac > 0.55f) Color.White else inkColor,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun RenderGaugeChart(chart: RichNode.Chart, inkColor: Color, accent: Color) {
    val pt = chart.series.firstOrNull()?.points?.firstOrNull() ?: return
    val minV = chart.minY ?: 0.0
    val maxV = chart.maxY ?: (chart.gaugeTarget?.let { max(it, pt.value) * 1.25 } ?: 100.0)
    val frac = ((pt.value - minV) / (maxV - minV).coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f)
    Box(modifier = Modifier.fillMaxWidth().height(150.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(180.dp, 120.dp)) {
            val strokeW = 16.dp.toPx()
            val arcSize = Size(size.width - strokeW, (size.width - strokeW))
            val topLeft = Offset(strokeW / 2f, strokeW / 2f)
            drawArc(inkColor.copy(alpha = 0.12f), 180f, 180f, false, topLeft, arcSize, style = Stroke(strokeW, cap = StrokeCap.Round))
            drawArc(accent, 180f, 180f * frac, false, topLeft, arcSize, style = Stroke(strokeW, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(top = 34.dp)) {
            Text(
                text = "${formatRichNumber(pt.value)} ${chart.unit}".trim(),
                style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                fontWeight = FontWeight.Bold,
                color = accent,
            )
            if (pt.label.isNotBlank()) {
                Text(pt.label, style = MaterialTheme.typography.labelSmall, color = inkColor.copy(alpha = 0.7f))
            }
        }
    }
}
