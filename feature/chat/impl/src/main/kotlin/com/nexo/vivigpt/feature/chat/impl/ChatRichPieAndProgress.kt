package com.nexo.vivigpt.feature.chat.impl

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nexo.vivigpt.core.common.RichNode
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.theme.JetBrainsMonoFontFamily
import java.util.Locale
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.roundToInt
import kotlin.math.sqrt

// --- Data Components ---

@Composable
internal fun RichPieChartNode(node: RichNode.PieChart, inkColor: Color) {
    val total = node.slices.sumOf { it.value }.takeIf { it > 0.0 } ?: return
    var selectedIdx by rememberSaveable(node.title, node.slices.size) { mutableIntStateOf(0) }
    val safeIdx = selectedIdx.coerceIn(0, node.slices.lastIndex)
    val selected = node.slices[safeIdx]
    val sliceColors = remember(node.slices) {
        node.slices.mapIndexed { idx, s ->
            parseOptionalHexColor(s.colorHex, RichChartPalette[idx % RichChartPalette.size])
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("rich_pie_chart_card"),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (node.title.isNotBlank()) {
                Text(
                    text = node.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = inkColor,
                )
            }
            val chartCanvas: @Composable () -> Unit = {
                Box(
                    modifier = Modifier.size(144.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(node.slices, total) {
                                detectTapGestures { offset ->
                                    val cx = size.width / 2f
                                    val cy = size.height / 2f
                                    val dx = offset.x - cx
                                    val dy = offset.y - cy
                                    val dist = sqrt(dx * dx + dy * dy)
                                    if (dist <= minOf(cx, cy)) {
                                        var angle = (atan2(dy, dx) * 180.0 / PI + 90.0)
                                        if (angle < 0) angle += 360.0
                                        var acc = 0.0
                                        node.slices.forEachIndexed { idx, slice ->
                                            val sweep = (slice.value / total) * 360.0
                                            if (angle in acc..(acc + sweep)) {
                                                selectedIdx = idx
                                                return@detectTapGestures
                                            }
                                            acc += sweep
                                        }
                                    }
                                }
                            },
                    ) {
                        var startAngle = -90f
                        val diameter = minOf(size.width, size.height) - if (node.donut) 26.dp.toPx() else 8.dp.toPx()
                        val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
                        val arcSize = Size(diameter, diameter)
                        node.slices.forEachIndexed { idx, slice ->
                            val sweep = ((slice.value / total) * 360.0).toFloat()
                            val color = sliceColors[idx]
                            val alpha = if (idx == safeIdx) 1f else 0.72f
                            if (node.donut) {
                                drawArc(
                                    color = color.copy(alpha = alpha),
                                    startAngle = startAngle,
                                    sweepAngle = sweep.coerceAtLeast(1f),
                                    useCenter = false,
                                    topLeft = topLeft,
                                    size = arcSize,
                                    style = Stroke(width = if (idx == safeIdx) 24.dp.toPx() else 20.dp.toPx(), cap = StrokeCap.Butt),
                                )
                            } else {
                                drawArc(
                                    color = color.copy(alpha = alpha),
                                    startAngle = startAngle,
                                    sweepAngle = sweep.coerceAtLeast(1f),
                                    useCenter = true,
                                    topLeft = topLeft,
                                    size = arcSize,
                                )
                            }
                            startAngle += sweep
                        }
                    }
                    if (node.donut) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "${((selected.value / total) * 100.0).roundToInt()}%",
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                fontWeight = FontWeight.Bold,
                                color = sliceColors[safeIdx],
                            )
                            Text(
                                text = selected.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = inkColor.copy(alpha = 0.72f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 10.dp),
                            )
                        }
                    }
                }
            }
            val legendList: @Composable (Modifier) -> Unit = { mod ->
                Column(
                    modifier = mod,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    node.slices.forEachIndexed { idx, slice ->
                        val pct = ((slice.value / total) * 100.0).roundToInt()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { selectedIdx = idx }
                                .padding(horizontal = 4.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .background(sliceColors[idx], CircleShape),
                            )
                            Text(
                                text = slice.label,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = if (idx == safeIdx) FontWeight.Bold else FontWeight.Normal,
                                color = inkColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "${formatRichNumber(slice.value)}${node.unit} ($pct%)",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                if (maxWidth < 340.dp) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        chartCanvas()
                        legendList(Modifier.fillMaxWidth())
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        chartCanvas()
                        legendList(Modifier.weight(1f))
                    }
                }
            }
            val totalStr = "${formatRichNumber(total)}${node.unit}"
            Text(
                text = listOf(stringResource(R.string.rich_pie_total, totalStr), node.caption)
                    .filter { it.isNotBlank() }
                    .joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun RichProgressNode(node: RichNode.Progress, inkColor: Color) {
    val accent = toneColor(node.tone, MaterialTheme.colorScheme.primary)
    val fraction = if (node.max > 0.0) (node.value / node.max).toFloat().coerceIn(0f, 1f) else 0f
    val valueText = if (node.indeterminate) {
        ""
    } else if (node.unit == "%") {
        "${(fraction * 100f).roundToInt()}%"
    } else {
        "${formatRichNumber(node.value)} / ${formatRichNumber(node.max)} ${node.unit}".trim()
    }

    if (node.kind == "circular") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (node.indeterminate) {
                CircularProgressIndicator(
                    color = accent,
                    strokeWidth = 4.dp,
                    modifier = Modifier.size(36.dp),
                )
            } else {
                CircularProgressIndicator(
                    progress = { fraction },
                    color = accent,
                    trackColor = inkColor.copy(alpha = 0.1f),
                    strokeWidth = 4.dp,
                    modifier = Modifier.size(36.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(node.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = inkColor)
                val sub = listOf(valueText, node.caption).filter { it.isNotBlank() }.joinToString(" · ")
                if (sub.isNotBlank()) {
                    Text(sub, style = MaterialTheme.typography.labelSmall, color = inkColor.copy(alpha = 0.68f))
                }
            }
        }
    } else {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = node.label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium,
                    color = inkColor,
                )
                if (valueText.isNotBlank()) {
                    Text(
                        text = valueText,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = accent,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            if (node.indeterminate) {
                LinearProgressIndicator(
                    color = accent,
                    trackColor = inkColor.copy(alpha = 0.1f),
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
                )
            } else {
                LinearProgressIndicator(
                    progress = { fraction },
                    color = accent,
                    trackColor = inkColor.copy(alpha = 0.1f),
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
                )
            }
            if (node.caption.isNotBlank()) {
                Text(node.caption, style = MaterialTheme.typography.bodySmall, color = inkColor.copy(alpha = 0.65f))
            }
        }
    }
}

internal fun formatRichNumber(value: Double): String =
    if (value % 1.0 == 0.0) String.format(Locale.getDefault(), "%.0f", value)
    else String.format(Locale.getDefault(), "%.1f", value)
