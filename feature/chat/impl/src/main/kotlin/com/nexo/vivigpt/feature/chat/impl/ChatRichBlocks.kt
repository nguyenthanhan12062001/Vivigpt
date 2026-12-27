package com.nexo.vivigpt.feature.chat.impl

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.nexo.vivigpt.core.common.RichNode
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.theme.JetBrainsMonoFontFamily
import com.nexo.vivigpt.core.designsystem.theme.ViviCyan
import com.nexo.vivigpt.core.designsystem.theme.ViviIndigo
import com.nexo.vivigpt.core.designsystem.theme.ViviViolet
import com.nexo.vivigpt.core.model.WebCitation
import java.util.Locale
import kotlin.math.abs

@Composable
internal fun RichNodeBlock(
    nodes: List<RichNode>,
    inkColor: Color,
    headerTint: Color,
    onSelectPrompt: (String) -> Unit,
    onOpenUrl: (String) -> Unit = {},
    onCopy: (String) -> Unit = {},
    onOpenCitation: (WebCitation) -> Unit = { cit -> onOpenUrl(cit.url) },
    interactionState: RichUiInteractionState = rememberRichUiInteractionState("default"),
) {
    val callbacks = remember(onSelectPrompt, onOpenUrl, onCopy, onOpenCitation) {
        RichUiActionCallbacks(
            onSendPrompt = onSelectPrompt,
            onOpenUrl = onOpenUrl,
            onCopyText = onCopy,
            onOpenCitation = onOpenCitation,
        )
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        nodes.forEach { node ->
            RenderRichNode(
                node = node,
                inkColor = inkColor,
                headerTint = headerTint,
                state = interactionState,
                callbacks = callbacks,
            )
        }
    }
}

@Composable
private fun RenderRichNode(
    node: RichNode,
    inkColor: Color,
    headerTint: Color,
    state: RichUiInteractionState,
    callbacks: RichUiActionCallbacks,
) {
    val renderChild: @Composable (RichNode) -> Unit = { child ->
        RenderRichNode(child, inkColor, headerTint, state, callbacks)
    }
    when (node) {
        // Existing Core
        is RichNode.Callout -> RichCalloutCard(node, inkColor)
        is RichNode.Metrics -> RichMetricsRow(node, inkColor)
        is RichNode.Chart -> RichChartCard(node, inkColor)
        is RichNode.Steps -> RichStepsCard(node, inkColor)
        is RichNode.Details -> RichDetailsCard(node, inkColor)
        is RichNode.Choices -> RichChoicesCard(node, inkColor, callbacks.onSendPrompt)
        is RichNode.Table -> ComparisonTableCard(
            headers = node.columns,
            rows = node.rows,
            textColor = inkColor,
            headerTint = headerTint,
            titleOverride = node.title.ifBlank { null },
        )
        RichNode.Divider -> HorizontalDivider(color = inkColor.copy(alpha = 0.1f))

        // Text
        is RichNode.Heading -> {
            val style = when (node.level) {
                1 -> MaterialTheme.typography.titleLarge
                2 -> MaterialTheme.typography.titleMedium
                else -> MaterialTheme.typography.titleSmall
            }
            Text(
                text = node.text,
                style = style.copy(fontWeight = FontWeight.Bold),
                color = inkColor,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        is RichNode.RichText -> {
            val resolvedInk = if (node.tone.equals("neutral", ignoreCase = true)) {
                inkColor
            } else {
                toneColor(node.tone, inkColor)
            }
            MarkdownResponseBody(
                markdown = node.text,
                textColor = resolvedInk,
                headerTint = headerTint,
                onOpenUrl = callbacks.onOpenUrl,
                onOpenCitation = callbacks.onOpenCitation,
                onCopyCode = callbacks.onCopyText,
            )
        }
        is RichNode.Badge -> RichBadgeNode(node, inkColor)
        is RichNode.Caption -> RichCaptionNode(node, inkColor)
        is RichNode.Math -> ArtifactPreviewCard(
            language = "latex",
            source = node.expression,
            inkColor = inkColor,
            onCopy = callbacks.onCopyText,
        )

        // Layout
        is RichNode.Box -> RichBoxNode(node, inkColor, renderChild)
        is RichNode.Row -> RichRowNode(node, renderChild)
        is RichNode.Column -> RichColumnNode(node, renderChild)
        is RichNode.Grid -> RichGridNode(node, renderChild)
        is RichNode.Stack -> RichStackNode(node, renderChild)
        is RichNode.Card -> RichCardNode(node, inkColor, state, callbacks, renderChild)
        is RichNode.Carousel -> RichCarouselNode(node, inkColor, renderChild)
        is RichNode.Popover -> RichPopoverNode(node, inkColor, renderChild)
        is RichNode.Reveal -> RichRevealNode(node, inkColor, renderChild)

        // Data
        is RichNode.PieChart -> RichPieChartNode(node, inkColor)
        is RichNode.Progress -> RichProgressNode(node, inkColor)

        // Media
        is RichNode.Image -> RichImageNode(node, inkColor)
        is RichNode.ImageGallery -> RichImageGalleryNode(node, inkColor)
        is RichNode.Video -> RichVideoNode(node, inkColor, callbacks.onOpenUrl)

        // Interactive
        is RichNode.Button -> RichButtonNode(node, state, callbacks)
        is RichNode.TextInput -> RichTextInputNode(node, state)
        is RichNode.Textarea -> RichTextareaNode(node, state)
        is RichNode.Checkbox -> RichCheckboxNode(node, inkColor, state)
        is RichNode.RadioGroup -> RichRadioGroupNode(node, inkColor, state)
        is RichNode.Select -> RichSelectNode(node, state)
        is RichNode.Slider -> RichSliderNode(node, inkColor, state)
        is RichNode.DatePicker -> RichDatePickerNode(node, state)
        is RichNode.Form -> RichFormNode(node, inkColor, headerTint, state, callbacks, renderChild)

        // Specialized
        is RichNode.CodeBlock -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (node.title.isNotBlank()) {
                Text(
                    text = node.title,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = inkColor.copy(alpha = 0.78f),
                )
            }
            HighlightedCodeCard(
                language = node.language,
                code = node.code,
                textColor = inkColor,
                onCopy = callbacks.onCopyText,
            )
        }
        is RichNode.Citation -> RichCitationNode(node, inkColor, callbacks.onOpenCitation)
        is RichNode.EntityLink -> RichEntityLinkNode(node, inkColor, callbacks)
        is RichNode.FileReference -> RichFileReferenceNode(node, inkColor, callbacks.onCopyText)
    }
}

@Composable
private fun RichCalloutCard(node: RichNode.Callout, inkColor: Color) {
    val scheme = MaterialTheme.colorScheme
    val (accent, icon) = when (node.tone.lowercase()) {
        "tip" -> ViviCyan to Icons.Outlined.Lightbulb
        "success" -> Color(0xFF10B981) to Icons.Outlined.CheckCircle
        "warning", "warn" -> Color(0xFFF59E0B) to Icons.Outlined.WarningAmber
        "error", "danger" -> scheme.error to Icons.Outlined.ErrorOutline
        else -> ViviViolet to Icons.Outlined.Info
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = accent.copy(alpha = 0.1f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.28f)),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                if (node.title.isNotBlank()) {
                    Text(
                        text = node.title,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = inkColor,
                    )
                }
                if (node.body.isNotBlank()) {
                    Text(
                        text = node.body,
                        style = MaterialTheme.typography.bodyMedium,
                        color = inkColor.copy(alpha = 0.88f),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RichMetricsRow(node: RichNode.Metrics, inkColor: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (node.title.isNotBlank()) {
            Text(
                text = node.title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = inkColor,
            )
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            node.items.forEach { item ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = inkColor.copy(alpha = 0.05f),
                    border = BorderStroke(1.dp, inkColor.copy(alpha = 0.1f)),
                    modifier = Modifier.widthIn(min = 112.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = inkColor.copy(alpha = 0.65f),
                        )
                        Text(
                            text = item.value,
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                            fontWeight = FontWeight.Bold,
                            color = inkColor,
                        )
                        if (item.delta.isNotBlank()) {
                            val positive = item.delta.trimStart().startsWith("+")
                            val badgeColor = if (positive) Color(0xFF10B981) else ViviCyan
                            Text(
                                text = item.delta,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = badgeColor,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RichChartCard(chart: RichNode.Chart, inkColor: Color) {
    val seriesColors = remember(chart.series) {
        chart.series.mapIndexed { idx, s ->
            parseOptionalHexColor(s.colorHex, RichChartPalette[idx % RichChartPalette.size])
        }
    }
    val pointCount = chart.series.minOfOrNull { it.points.size } ?: return
    if (pointCount < 2) return

    var visibleFlags by remember(chart) { mutableStateOf(List(chart.series.size) { true }) }
    var selectedIdx by rememberSaveable(chart.title, pointCount) { mutableIntStateOf(pointCount - 1) }
    var showData by rememberSaveable(chart.title) { mutableStateOf(false) }

    val activeIndices = chart.series.indices.filter { visibleFlags.getOrElse(it) { true } }
        .ifEmpty { listOf(0) }
    val safeIdx = selectedIdx.coerceIn(0, pointCount - 1)
    val isStacked = chart.stacked || chart.kind == "stacked_bar"
    val allVals = if (isStacked) {
        (0 until pointCount).flatMap { pi ->
            val posSum = activeIndices.sumOf { si -> chart.series[si].points[pi].value.coerceAtLeast(0.0) }
            val negSum = activeIndices.sumOf { si -> chart.series[si].points[pi].value.coerceAtMost(0.0) }
            listOf(posSum, negSum)
        }
    } else {
        activeIndices.flatMap { si -> chart.series[si].points.take(pointCount).map { it.value } }
    }
    val minV = chart.minY ?: minOf(0.0, allVals.minOrNull() ?: 0.0)
    val maxV = chart.maxY ?: maxOf(0.0, allVals.maxOrNull() ?: 1.0)
    val span = (maxV - minV).takeIf { it > 0.0 } ?: 1.0

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("rich_chart_card"),
        shape = RoundedCornerShape(18.dp),
        color = inkColor.copy(alpha = 0.04f),
        border = BorderStroke(1.dp, inkColor.copy(alpha = 0.12f)),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (chart.title.isNotBlank()) {
                Text(
                    text = chart.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = inkColor,
                )
            }
            // Selected point readout
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = chart.series[0].points[safeIdx].label,
                    style = MaterialTheme.typography.labelLarge,
                    color = inkColor,
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    activeIndices.forEach { si ->
                        val s = chart.series[si]
                        val v = s.points[safeIdx].value
                        Text(
                            text = "${s.name}: ${formatChartNumber(v)} ${chart.unit}".trim(),
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = seriesColors[si],
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            if (chart.showLegend && chart.series.size > 1) {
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

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(164.dp)
                    .pointerInput(pointCount) {
                        detectTapGestures { offset ->
                            val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 0.999f)
                            selectedIdx = (frac * pointCount).toInt().coerceIn(0, pointCount - 1)
                        }
                    },
            ) {
                val pad = 10.dp.toPx()
                val cell = size.width / pointCount
                fun yFor(v: Double): Float = (size.height - pad * 2) * (1f - ((v - minV) / span).toFloat()) + pad
                val zeroY = yFor(0.0)
                drawLine(inkColor.copy(alpha = 0.2f), Offset(0f, zeroY), Offset(size.width, zeroY), 1.dp.toPx())

                if (isStacked) {
                    val barW = (cell * 0.62f).coerceAtLeast(4.dp.toPx())
                    for (i in 0 until pointCount) {
                        var posAcc = 0.0
                        var negAcc = 0.0
                        activeIndices.forEach { si ->
                            val v = chart.series[si].points[i].value
                            val color = seriesColors[si]
                            val startV: Double
                            val endV: Double
                            if (v >= 0.0) {
                                startV = posAcc
                                endV = posAcc + v
                                posAcc = endV
                            } else {
                                startV = negAcc
                                endV = negAcc + v
                                negAcc = endV
                            }
                            val y1 = yFor(startV)
                            val y2 = yFor(endV)
                            val top = minOf(y1, y2)
                            val h = abs(y2 - y1).coerceAtLeast(2.dp.toPx())
                            drawRoundRect(
                                color = if (i == safeIdx) color else color.copy(alpha = 0.68f),
                                topLeft = Offset(cell * i + (cell - barW) / 2f, top),
                                size = Size(barW, h),
                                cornerRadius = CornerRadius(3.dp.toPx()),
                            )
                        }
                    }
                } else {
                    activeIndices.forEachIndexed { group, si ->
                        val pts = chart.series[si].points.take(pointCount)
                        val color = seriesColors[si]
                        if (chart.kind == "line" || chart.kind == "area") {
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
                            drawPath(linePath, color = color, style = Stroke(2.5.dp.toPx()))
                            pts.forEachIndexed { i, p ->
                                drawCircle(
                                    color = color,
                                    radius = if (i == safeIdx) 5.5.dp.toPx() else 3.dp.toPx(),
                                    center = Offset(cell * (i + 0.5f), yFor(p.value)),
                                )
                            }
                        } else {
                            val barSlot = (cell * 0.72f) / activeIndices.size
                            pts.forEachIndexed { i, p ->
                                val py = yFor(p.value)
                                val top = minOf(py, zeroY)
                                val barH = abs(py - zeroY).coerceAtLeast(2.dp.toPx())
                                drawRoundRect(
                                    color = if (i == safeIdx) color else color.copy(alpha = 0.55f),
                                    topLeft = Offset(cell * i + cell * 0.14f + group * barSlot, top),
                                    size = Size((barSlot * 0.88f).coerceAtLeast(2.dp.toPx()), barH),
                                    cornerRadius = CornerRadius(4.dp.toPx()),
                                )
                            }
                        }
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    text = chart.series[0].points.first().label,
                    style = MaterialTheme.typography.labelSmall,
                    color = inkColor.copy(alpha = 0.65f),
                )
                Text(
                    text = stringResource(R.string.rich_chart_tap_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = inkColor.copy(alpha = 0.45f),
                )
                Text(
                    text = chart.series[0].points[pointCount - 1].label,
                    style = MaterialTheme.typography.labelSmall,
                    color = inkColor.copy(alpha = 0.65f),
                )
            }

            if (chart.caption.isNotBlank()) {
                Text(
                    text = chart.caption,
                    style = MaterialTheme.typography.bodySmall,
                    color = inkColor.copy(alpha = 0.72f),
                )
            }

            TextButton(onClick = { showData = !showData }) {
                Text(stringResource(if (showData) R.string.rich_hide_data else R.string.rich_show_data))
            }
            AnimatedVisibility(visible = showData) {
                Column(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    Row(modifier = Modifier.padding(bottom = 4.dp)) {
                        Text(
                            text = "—",
                            style = MaterialTheme.typography.labelSmall,
                            color = inkColor.copy(alpha = 0.6f),
                            modifier = Modifier.width(104.dp),
                        )
                        activeIndices.forEach { si ->
                            Text(
                                text = chart.series[si].name,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = seriesColors[si],
                                modifier = Modifier.width(96.dp),
                            )
                        }
                    }
                    for (i in 0 until pointCount) {
                        HorizontalDivider(color = inkColor.copy(alpha = 0.08f))
                        Row(
                            modifier = Modifier
                                .clickable { selectedIdx = i }
                                .padding(vertical = 6.dp),
                        ) {
                            Text(
                                text = chart.series[0].points[i].label,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = if (i == safeIdx) FontWeight.Bold else FontWeight.Normal,
                                color = inkColor,
                                modifier = Modifier.width(104.dp),
                            )
                            activeIndices.forEach { si ->
                                Text(
                                    text = "${formatChartNumber(chart.series[si].points[i].value)} ${chart.unit}".trim(),
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = inkColor.copy(alpha = 0.85f),
                                    modifier = Modifier.width(96.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RichStepsCard(node: RichNode.Steps, inkColor: Color) {
    val checked = remember(node) { mutableStateListOf(*node.items.map { it.done }.toTypedArray()) }
    val doneCount = checked.count { it }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = inkColor.copy(alpha = 0.04f),
        border = BorderStroke(1.dp, inkColor.copy(alpha = 0.1f)),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (node.title.isNotBlank()) {
                    Text(
                        text = node.title,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = inkColor,
                    )
                }
                Text(
                    text = stringResource(R.string.rich_steps_progress, doneCount, node.items.size),
                    style = MaterialTheme.typography.labelSmall,
                    color = ViviViolet,
                )
            }
            LinearProgressIndicator(
                progress = { if (node.items.isEmpty()) 0f else doneCount.toFloat() / node.items.size },
                modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(50)),
                color = ViviViolet,
                trackColor = inkColor.copy(alpha = 0.1f),
            )
            node.items.forEachIndexed { idx, step ->
                val isDone = checked[idx]
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { checked[idx] = !isDone }
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .background(
                                if (isDone) ViviViolet else inkColor.copy(alpha = 0.1f),
                                CircleShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isDone) {
                            Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                        } else {
                            Text(
                                text = "${idx + 1}",
                                style = MaterialTheme.typography.labelSmall,
                                color = inkColor,
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = step.title,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = inkColor.copy(alpha = if (isDone) 0.6f else 1f),
                            textDecoration = if (isDone) TextDecoration.LineThrough else TextDecoration.None,
                        )
                        if (step.detail.isNotBlank()) {
                            Text(
                                text = step.detail,
                                style = MaterialTheme.typography.bodySmall,
                                color = inkColor.copy(alpha = 0.68f),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RichDetailsCard(node: RichNode.Details, inkColor: Color) {
    var expanded by rememberSaveable(node.title) { mutableStateOf(node.open) }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = inkColor.copy(alpha = 0.04f),
        border = BorderStroke(1.dp, inkColor.copy(alpha = 0.1f)),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = node.title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = inkColor,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    contentDescription = null,
                    tint = inkColor.copy(alpha = 0.7f),
                )
            }
            AnimatedVisibility(visible = expanded) {
                Text(
                    text = node.body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = inkColor.copy(alpha = 0.85f),
                    modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RichChoicesCard(
    node: RichNode.Choices,
    inkColor: Color,
    onSelectPrompt: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = node.title.ifBlank { stringResource(R.string.rich_options_title) },
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = inkColor.copy(alpha = 0.75f),
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            node.options.forEach { option ->
                Surface(
                    shape = RoundedCornerShape(50),
                    color = ViviViolet.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, ViviViolet.copy(alpha = 0.3f)),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(50))
                        .clickable { onSelectPrompt(option.prompt) },
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = option.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = inkColor,
                        )
                    }
                }
            }
        }
    }
}

private fun formatChartNumber(value: Double): String =
    if (value % 1.0 == 0.0) String.format(Locale.getDefault(), "%.0f", value)
    else String.format(Locale.getDefault(), "%.1f", value)
