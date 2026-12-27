package com.nexo.vivigpt.feature.chat.impl

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.nexo.vivigpt.core.common.RichNode
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.theme.JetBrainsMonoFontFamily
import com.nexo.vivigpt.core.designsystem.theme.ViviViolet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

@Composable
internal fun RichSkeletonCard(
    typeHint: String,
    titleHint: String,
    inkColor: Color,
) {
    val transition = rememberInfiniteTransition(label = "genui_skeleton")
    val alpha by transition.animateFloat(
        initialValue = 0.08f,
        targetValue = 0.20f,
        animationSpec = infiniteRepeatable(animation = tween(750), repeatMode = RepeatMode.Reverse),
        label = "skeleton_alpha",
    )
    val kind = typeHint.trim().lowercase().replace('-', '_')
    val shimmer = inkColor.copy(alpha = alpha)
    val shimmerSoft = inkColor.copy(alpha = alpha * 0.72f)
    val label = titleHint.ifBlank { typeHint.ifBlank { "view" } }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("rich_skeleton_card"),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.rich_skeleton_building, label),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Medium,
            )
            when (kind) {
                "heading", "title" -> {
                    Box(Modifier.fillMaxWidth(0.68f).height(24.dp).clip(RoundedCornerShape(6.dp)).background(shimmer))
                }
                "metrics", "stats", "kpi" -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        repeat(2) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(74.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(shimmerSoft),
                            )
                        }
                    }
                }
                "table" -> {
                    Box(Modifier.fillMaxWidth().height(28.dp).clip(RoundedCornerShape(6.dp)).background(shimmer))
                    repeat(3) {
                        Box(Modifier.fillMaxWidth().height(18.dp).clip(RoundedCornerShape(5.dp)).background(shimmerSoft))
                    }
                }
                "chart", "graph", "bar_chart", "horizontal_bar", "line_chart", "area_chart", "stacked_bar" -> {
                    Row(
                        modifier = Modifier.fillMaxWidth().height(88.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        listOf(0.45f, 0.78f, 0.6f, 0.95f, 0.72f).forEach { frac ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height((84f * frac).dp)
                                    .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                                    .background(shimmer),
                            )
                        }
                    }
                }
                "pie_chart", "pie", "donut" -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(92.dp).clip(CircleShape).background(shimmer))
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            repeat(3) { idx ->
                                Box(
                                    Modifier
                                        .fillMaxWidth(0.95f - idx * 0.14f)
                                        .height(14.dp)
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(shimmerSoft),
                                )
                            }
                        }
                    }
                }
                "image_gallery", "gallery", "image", "img" -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        repeat(2) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(104.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(shimmerSoft),
                            )
                        }
                    }
                }
                else -> {
                    Box(Modifier.fillMaxWidth(0.55f).height(14.dp).clip(RoundedCornerShape(6.dp)).background(shimmer))
                    Box(Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(12.dp)).background(shimmerSoft))
                }
            }
        }
    }
}

@Composable
internal fun MetricSparkline(
    values: List<Double>,
    color: Color,
    modifier: Modifier = Modifier,
) {
    if (values.size < 2) return
    val minV = values.minOrNull() ?: 0.0
    val maxV = values.maxOrNull() ?: 1.0
    val span = (maxV - minV).takeIf { it > 0.0 } ?: 1.0
    Canvas(modifier = modifier) {
        val stepX = size.width / (values.size - 1).coerceAtLeast(1)
        val pad = 2.dp.toPx()
        val usableH = (size.height - pad * 2).coerceAtLeast(1f)
        val linePath = Path()
        values.forEachIndexed { idx, v ->
            val x = stepX * idx
            val y = pad + usableH * (1f - ((v - minV) / span).toFloat())
            if (idx == 0) linePath.moveTo(x, y) else linePath.lineTo(x, y)
        }
        drawPath(linePath, color = color, style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round))
    }
}

@Composable
internal fun RichChartV2Card(
    chart: RichNode.Chart,
    inkColor: Color,
    onPinBlock: ((title: String, markdown: String) -> Unit)? = null,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val seriesColors = remember(chart.series) {
        chart.series.mapIndexed { idx, s ->
            parseOptionalHexColor(s.colorHex, RichChartPalette[idx % RichChartPalette.size])
        }
    }

    var visibleFlags by remember(chart) { mutableStateOf(List(chart.series.size.coerceAtLeast(1)) { true }) }
    var viewTab by rememberSaveable(chart.title) { mutableIntStateOf(0) } // 0 = Chart, 1 = Table
    val activeIndices = chart.series.indices.filter { visibleFlags.getOrElse(it) { true } }.ifEmpty { listOf(0) }
    val pointCount = chart.series.minOfOrNull { it.points.size } ?: 0
    val effectiveCount = when (chart.kind) {
        "scatter" -> chart.points2d.size
        "heatmap" -> chart.heatmapRows.size
        else -> pointCount
    }
    var selectedIdx by rememberSaveable(chart.title, effectiveCount) {
        mutableIntStateOf((effectiveCount - 1).coerceAtLeast(0))
    }
    val safeIdx = selectedIdx.coerceIn(0, (effectiveCount - 1).coerceAtLeast(0))

    val isDark = com.nexo.vivigpt.core.designsystem.theme.LocalViviGlass.current.isDark
    val savedMsg = stringResource(R.string.rich_chart_exported)
    val failedMsg = stringResource(R.string.rich_chart_export_failed)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("rich_chart_card"),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = chart.title.ifBlank { stringResource(R.string.rich_chart_tab_chart) },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = inkColor,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                IconButton(
                    onClick = {
                        scope.launch {
                            val ok = exportChartBitmap(context, chart, seriesColors, isDark)
                            Toast.makeText(context, if (ok) savedMsg else failedMsg, Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("chart_export_png"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Download,
                        contentDescription = stringResource(R.string.rich_chart_export_png),
                        tint = inkColor.copy(alpha = 0.72f),
                        modifier = Modifier.size(18.dp),
                    )
                }
                if (onPinBlock != null) {
                    IconButton(
                        onClick = {
                            val md = buildChartMarkdownSummary(chart)
                            onPinBlock(chart.title.ifBlank { "Chart" }, md)
                        },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("chart_pin_block"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.BookmarkAdd,
                            contentDescription = stringResource(R.string.rich_pin_block),
                            tint = ViviViolet,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            if (effectiveCount > 0 && chart.kind != "gauge") {
                val readoutTitle = when (chart.kind) {
                    "scatter" -> chart.points2d.getOrNull(safeIdx)?.label.orEmpty()
                    "heatmap" -> chart.heatmapRows.getOrNull(safeIdx)?.label.orEmpty()
                    else -> chart.series.firstOrNull()?.points?.getOrNull(safeIdx)?.label.orEmpty()
                }
                if (readoutTitle.isNotBlank()) {
                    Text(readoutTitle, style = MaterialTheme.typography.labelLarge, color = inkColor)
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    when (chart.kind) {
                        "scatter" -> chart.points2d.getOrNull(safeIdx)?.let { pt ->
                            Text(
                                text = "x=${formatRichNumber(pt.x)} · y=${formatRichNumber(pt.y)} ${chart.unit}".trim(),
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = ViviViolet,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        "heatmap" -> chart.heatmapRows.getOrNull(safeIdx)?.let { row ->
                            Text(
                                text = row.values.joinToString(" · ") { formatRichNumber(it) },
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = ViviViolet,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        else -> activeIndices.forEach { si ->
                            val s = chart.series.getOrNull(si) ?: return@forEach
                            val v = s.points.getOrNull(safeIdx)?.value ?: return@forEach
                            Text(
                                text = "${s.name}: ${formatRichNumber(v)} ${chart.unit}".trim(),
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = seriesColors.getOrElse(si) { ViviViolet },
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }

            if (chart.kind != "gauge") {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = viewTab == 0,
                        onClick = { viewTab = 0 },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    ) { Text(stringResource(R.string.rich_chart_tab_chart)) }
                    SegmentedButton(
                        selected = viewTab == 1,
                        onClick = { viewTab = 1 },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    ) { Text(stringResource(R.string.rich_chart_tab_table)) }
                }
            }

            if (viewTab == 0 || chart.kind == "gauge") {
                when (chart.kind) {
                    "gauge" -> RenderGaugeChart(chart, inkColor, seriesColors.firstOrNull() ?: ViviViolet)
                    "horizontal_bar" -> RenderHorizontalBarChart(chart, activeIndices, seriesColors, safeIdx, inkColor) { idx ->
                        if (idx != safeIdx) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            selectedIdx = idx
                        }
                    }
                    "radar" -> RenderRadarChart(chart, activeIndices, seriesColors, safeIdx, inkColor) { idx ->
                        if (idx != safeIdx) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            selectedIdx = idx
                        }
                    }
                    "scatter" -> RenderScatterChart(chart, safeIdx, inkColor) { idx ->
                        if (idx != safeIdx) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            selectedIdx = idx
                        }
                    }
                    "heatmap" -> RenderHeatmapChart(chart, safeIdx, inkColor) { idx ->
                        if (idx != safeIdx) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            selectedIdx = idx
                        }
                    }
                    else -> RenderCartesianChart(
                        chart = chart,
                        activeIndices = activeIndices,
                        seriesColors = seriesColors,
                        pointCount = pointCount,
                        safeIdx = safeIdx,
                        inkColor = inkColor,
                        onSelectIdx = { idx ->
                            if (idx != safeIdx) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedIdx = idx
                            }
                        },
                    )
                }
            } else {
                RenderChartDataTable(chart, activeIndices, seriesColors, safeIdx, inkColor) { idx ->
                    selectedIdx = idx
                }
            }

            if (chart.showLegend && chart.series.size > 1 && chart.kind != "scatter" && chart.kind != "heatmap" && chart.kind != "gauge") {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    chart.series.forEachIndexed { si, s ->
                        FilterChip(
                            selected = visibleFlags.getOrElse(si) { true },
                            onClick = {
                                val next = visibleFlags.toMutableList()
                                if (!next[si] || next.count { it } > 1) {
                                    next[si] = !next[si]
                                    visibleFlags = next
                                }
                            },
                            label = { Text(s.name) },
                        )
                    }
                }
            }

            if (chart.caption.isNotBlank()) {
                Text(
                    text = chart.caption,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun RenderCartesianChart(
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

@Composable
private fun RenderHorizontalBarChart(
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
private fun RenderRadarChart(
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
private fun RenderScatterChart(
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
private fun RenderHeatmapChart(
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
private fun RenderGaugeChart(chart: RichNode.Chart, inkColor: Color, accent: Color) {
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

@Composable
private fun RenderChartDataTable(
    chart: RichNode.Chart,
    activeIndices: List<Int>,
    seriesColors: List<Color>,
    safeIdx: Int,
    inkColor: Color,
    onSelectIdx: (Int) -> Unit,
) {
    val pointCount = chart.series.minOfOrNull { it.points.size } ?: return
    Column(modifier = Modifier.horizontalScroll(rememberScrollState())) {
        Row(modifier = Modifier.padding(bottom = 4.dp)) {
            Text("—", style = MaterialTheme.typography.labelSmall, color = inkColor.copy(alpha = 0.6f), modifier = Modifier.width(104.dp))
            activeIndices.forEach { si ->
                Text(chart.series[si].name, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = seriesColors[si], modifier = Modifier.width(96.dp))
            }
        }
        for (i in 0 until pointCount) {
            HorizontalDivider(color = inkColor.copy(alpha = 0.08f))
            Row(modifier = Modifier.clickable { onSelectIdx(i) }.padding(vertical = 6.dp)) {
                Text(chart.series[0].points[i].label, style = MaterialTheme.typography.bodySmall, fontWeight = if (i == safeIdx) FontWeight.Bold else FontWeight.Normal, color = inkColor, modifier = Modifier.width(104.dp))
                activeIndices.forEach { si ->
                    Text("${formatRichNumber(chart.series[si].points[i].value)} ${chart.unit}".trim(), style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily), color = inkColor.copy(alpha = 0.85f), modifier = Modifier.width(96.dp))
                }
            }
        }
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

private fun buildChartMarkdownSummary(chart: RichNode.Chart): String = buildString {
    appendLine("### ${chart.title.ifBlank { "Chart" }}")
    chart.series.forEach { s ->
        appendLine("**${s.name}**: " + s.points.joinToString(", ") { "${it.label}=${formatRichNumber(it.value)} ${chart.unit}".trim() })
    }
    if (chart.caption.isNotBlank()) appendLine("\n_${chart.caption}_")
}

private suspend fun exportChartBitmap(
    context: Context,
    chart: RichNode.Chart,
    seriesColors: List<Color>,
    isDark: Boolean,
): Boolean = withContext(Dispatchers.IO) {
    runCatching {
        val w = 1080
        val h = 640
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bmp)
        c.drawColor(if (isDark) 0xFF131626.toInt() else 0xFFFFFFFF.toInt())
        val ink = if (isDark) 0xFFF2F4FF.toInt() else 0xFF11131A.toInt()
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ink
            textSize = 42f
            typeface = Typeface.DEFAULT_BOLD
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ink
            alpha = 180
            textSize = 26f
        }
        c.drawText(chart.title.ifBlank { "ViviGPT Chart" }, 48f, 72f, titlePaint)
        val pts = chart.series.firstOrNull()?.points.orEmpty()
        if (pts.isNotEmpty()) {
            val minV = chart.minY ?: minOf(0.0, pts.minOf { it.value })
            val maxV = chart.maxY ?: maxOf(1.0, pts.maxOf { it.value })
            val span = (maxV - minV).takeIf { it > 0.0 } ?: 1.0
            val padL = 72f; val padR = 48f; val padT = 130f; val padB = 540f
            val cell = (w - padL - padR) / pts.size.coerceAtLeast(1)
            val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = (seriesColors.firstOrNull() ?: ViviViolet).toArgb()
            }
            pts.forEachIndexed { idx, pt ->
                val frac = ((pt.value - minV) / span).toFloat().coerceIn(0.02f, 1f)
                val barH = (padB - padT) * frac
                val x = padL + idx * cell + cell * 0.2f
                c.drawRoundRect(x, padB - barH, x + cell * 0.6f, padB, 10f, 10f, barPaint)
                c.drawText(pt.label.take(10), x, padB + 38f, labelPaint)
            }
        }
        val fileName = "vivigpt_chart_${System.currentTimeMillis()}.png"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val cv = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/ViviGPT")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv)
                ?: error("MediaStore insert failed")
            context.contentResolver.openOutputStream(uri)?.use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 95, out)
            }
            cv.clear()
            cv.put(MediaStore.Images.Media.IS_PENDING, 0)
            context.contentResolver.update(uri, cv, null, null)
        } else {
            val dir = File(context.cacheDir, "shared").apply { mkdirs() }
            val outFile = File(dir, fileName)
            FileOutputStream(outFile).use { bmp.compress(Bitmap.CompressFormat.PNG, 95, it) }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
            withContext(Dispatchers.Main) {
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(intent, chart.title.ifBlank { "Share Chart" }))
            }
        }
        bmp.recycle()
        true
    }.getOrDefault(false)
}
