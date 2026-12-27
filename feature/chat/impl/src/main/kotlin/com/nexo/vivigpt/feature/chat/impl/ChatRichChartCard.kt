package com.nexo.vivigpt.feature.chat.impl

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nexo.vivigpt.core.common.RichNode
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.theme.JetBrainsMonoFontFamily
import com.nexo.vivigpt.core.designsystem.theme.ViviViolet
import kotlinx.coroutines.launch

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
internal fun RenderChartDataTable(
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
