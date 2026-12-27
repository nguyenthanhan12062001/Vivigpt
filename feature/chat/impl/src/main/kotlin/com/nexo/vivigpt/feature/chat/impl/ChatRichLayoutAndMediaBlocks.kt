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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.SubcomposeAsyncImage
import com.nexo.vivigpt.core.common.GalleryImageItem
import com.nexo.vivigpt.core.common.RichNode
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.theme.JetBrainsMonoFontFamily
import com.nexo.vivigpt.core.designsystem.theme.ViviCyan
import com.nexo.vivigpt.core.designsystem.theme.ViviIndigo
import com.nexo.vivigpt.core.designsystem.theme.ViviViolet
import com.nexo.vivigpt.core.model.WebCitation
import java.util.Locale
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.roundToInt
import kotlin.math.sqrt

internal val RichChartPalette = listOf(
    ViviViolet,
    ViviCyan,
    ViviIndigo,
    Color(0xFF10B981),
    Color(0xFFF59E0B),
    Color(0xFFEC4899),
)

internal fun parseOptionalHexColor(hex: String, fallback: Color): Color {
    val clean = hex.trim().removePrefix("#")
    if (clean.length != 6 && clean.length != 8) return fallback
    val value = clean.toLongOrNull(16) ?: return fallback
    return if (clean.length == 6) Color(0xFF000000L or value) else Color(value)
}

@Composable
internal fun toneColor(tone: String, inkColor: Color): Color = when (tone.lowercase()) {
    "tip" -> ViviCyan
    "success" -> Color(0xFF10B981)
    "warning", "warn" -> Color(0xFFF59E0B)
    "error", "danger" -> MaterialTheme.colorScheme.error
    "info", "primary" -> ViviViolet
    "secondary" -> MaterialTheme.colorScheme.secondary
    else -> inkColor
}

// --- Text Components ---

@Composable
internal fun RichBadgeNode(node: RichNode.Badge, inkColor: Color) {
    val accent = toneColor(node.tone, inkColor)
    val bgAlpha = if (node.tone.lowercase() == "neutral") 0.08f else 0.14f
    Surface(
        shape = RoundedCornerShape(50),
        color = accent.copy(alpha = bgAlpha),
        border = BorderStroke(0.5.dp, accent.copy(alpha = 0.28f)),
    ) {
        Text(
            text = node.text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = if (node.tone.lowercase() == "neutral") inkColor else accent,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Composable
internal fun RichCaptionNode(node: RichNode.Caption, inkColor: Color) {
    val align = when (node.align.lowercase()) {
        "center" -> TextAlign.Center
        "end", "right" -> TextAlign.End
        else -> TextAlign.Start
    }
    Text(
        text = node.text,
        style = MaterialTheme.typography.bodySmall,
        color = inkColor.copy(alpha = 0.68f),
        textAlign = align,
        modifier = Modifier.fillMaxWidth(),
    )
}

// --- Layout Components ---

@Composable
internal fun RichBoxNode(
    node: RichNode.Box,
    inkColor: Color,
    renderChild: @Composable (RichNode) -> Unit,
) {
    val hasTone = node.tone.lowercase() != "none" && node.tone.isNotBlank()
    val accent = toneColor(node.tone, inkColor)
    val alignment = when (node.align.lowercase()) {
        "center" -> Alignment.CenterHorizontally
        "end" -> Alignment.End
        else -> Alignment.Start
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = if (hasTone) accent.copy(alpha = 0.07f) else Color.Transparent,
        border = if (hasTone) BorderStroke(0.5.dp, accent.copy(alpha = 0.2f)) else null,
    ) {
        Column(
            modifier = Modifier.padding(node.paddingDp.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = alignment,
        ) {
            node.children.forEach { renderChild(it) }
        }
    }
}

@Composable
internal fun RichRowNode(
    node: RichNode.Row,
    renderChild: @Composable (RichNode) -> Unit,
) {
    val vAlign = when (node.align.lowercase()) {
        "top" -> Alignment.Top
        "bottom" -> Alignment.Bottom
        else -> Alignment.CenterVertically
    }
    if (node.scrollable) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .containChatDetailScroll()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(node.gapDp.dp),
            verticalAlignment = vAlign,
        ) {
            node.children.forEach { child ->
                Box(modifier = if (child.prefersExpandedWidth()) Modifier.width(240.dp) else Modifier) {
                    renderChild(child)
                }
            }
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(node.gapDp.dp),
            verticalAlignment = vAlign,
        ) {
            node.children.forEach { child ->
                Box(modifier = if (child.prefersExpandedWidth()) Modifier.weight(1f) else Modifier) {
                    renderChild(child)
                }
            }
        }
    }
}

@Composable
internal fun RichColumnNode(
    node: RichNode.Column,
    renderChild: @Composable (RichNode) -> Unit,
) {
    val hAlign = when (node.align.lowercase()) {
        "center" -> Alignment.CenterHorizontally
        "end" -> Alignment.End
        else -> Alignment.Start
    }
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(node.gapDp.dp),
        horizontalAlignment = hAlign,
    ) {
        node.children.forEach { renderChild(it) }
    }
}

@Composable
internal fun RichGridNode(
    node: RichNode.Grid,
    renderChild: @Composable (RichNode) -> Unit,
) {
    val cols = node.columns.coerceIn(1, 3)
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(node.gapDp.dp),
    ) {
        node.children.chunked(cols).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(node.gapDp.dp),
            ) {
                rowItems.forEach { child ->
                    Box(modifier = Modifier.weight(1f)) { renderChild(child) }
                }
                repeat(cols - rowItems.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
internal fun RichStackNode(
    node: RichNode.Stack,
    renderChild: @Composable (RichNode) -> Unit,
) {
    val align = when (node.align.lowercase()) {
        "center" -> Alignment.Center
        "top_end" -> Alignment.TopEnd
        "bottom_start" -> Alignment.BottomStart
        "bottom_end" -> Alignment.BottomEnd
        else -> Alignment.TopStart
    }
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = align,
    ) {
        node.children.forEach { renderChild(it) }
    }
}

@Composable
internal fun RichCardNode(
    node: RichNode.Card,
    inkColor: Color,
    state: RichUiInteractionState,
    callbacks: RichUiActionCallbacks,
    renderChild: @Composable (RichNode) -> Unit,
) {
    val hasTone = node.tone.lowercase() != "neutral" && node.tone.isNotBlank()
    val accent = toneColor(node.tone, inkColor)
    val clickableMod = if (node.action != null) {
        Modifier.clickable { dispatchUiAction(node.action, state, callbacks) }
    } else Modifier

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .then(clickableMod),
        shape = RoundedCornerShape(16.dp),
        color = if (hasTone) accent.copy(alpha = 0.08f) else inkColor.copy(alpha = 0.04f),
        border = BorderStroke(0.5.dp, if (hasTone) accent.copy(alpha = 0.28f) else inkColor.copy(alpha = 0.1f)),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (node.title.isNotBlank()) {
                Text(
                    text = node.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = inkColor,
                )
            }
            if (node.subtitle.isNotBlank()) {
                Text(
                    text = node.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = inkColor.copy(alpha = 0.72f),
                )
            }
            node.children.forEach { renderChild(it) }
        }
    }
}

@Composable
internal fun RichCarouselNode(
    node: RichNode.Carousel,
    inkColor: Color,
    renderChild: @Composable (RichNode) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (node.title.isNotBlank()) {
            Text(
                text = node.title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = inkColor,
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .containChatDetailScroll()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            node.children.forEach { child ->
                Box(modifier = Modifier.width(260.dp)) {
                    renderChild(child)
                }
            }
        }
    }
}

@Composable
internal fun RichPopoverNode(
    node: RichNode.Popover,
    inkColor: Color,
    renderChild: @Composable (RichNode) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(50),
        color = ViviViolet.copy(alpha = 0.1f),
        border = BorderStroke(0.5.dp, ViviViolet.copy(alpha = 0.3f)),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(50))
            .clickable { open = true },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(Icons.Outlined.Info, contentDescription = null, tint = ViviViolet, modifier = Modifier.size(16.dp))
            Text(
                text = node.triggerLabel,
                style = MaterialTheme.typography.labelLarge,
                color = inkColor,
            )
        }
    }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(node.title.ifBlank { node.triggerLabel }) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (node.body.isNotBlank()) {
                        Text(node.body, style = MaterialTheme.typography.bodyMedium)
                    }
                    node.children.forEach { renderChild(it) }
                }
            },
            confirmButton = {
                TextButton(onClick = { open = false }) {
                    Text(stringResource(R.string.rich_popover_close))
                }
            },
        )
    }
}

@Composable
internal fun RichRevealNode(
    node: RichNode.Reveal,
    inkColor: Color,
    renderChild: @Composable (RichNode) -> Unit,
) {
    var revealed by rememberSaveable(node.title, node.buttonLabel) { mutableStateOf(node.revealed) }
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(14.dp))
                .clickable { revealed = !revealed },
            shape = RoundedCornerShape(14.dp),
            color = inkColor.copy(alpha = 0.05f),
            border = BorderStroke(0.5.dp, inkColor.copy(alpha = 0.12f)),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = node.title.ifBlank {
                        stringResource(if (revealed) R.string.rich_reveal_hide else R.string.rich_reveal_show)
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = inkColor,
                    modifier = Modifier.weight(1f),
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (node.buttonLabel.isNotBlank() && node.title.isNotBlank()) {
                        Text(
                            text = node.buttonLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = ViviViolet,
                        )
                    }
                    Icon(
                        imageVector = if (revealed) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                        contentDescription = null,
                        tint = inkColor.copy(alpha = 0.7f),
                    )
                }
            }
        }
        AnimatedVisibility(visible = revealed) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                node.children.forEach { renderChild(it) }
            }
        }
    }
}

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

// --- Media Components ---

@Composable
internal fun RichImageNode(node: RichNode.Image, inkColor: Color) {
    var openViewer by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(node.aspectRatio.coerceIn(0.5f, 3.0f))
                .clip(RoundedCornerShape(14.dp))
                .clickable { openViewer = true },
            shape = RoundedCornerShape(14.dp),
            color = inkColor.copy(alpha = 0.06f),
        ) {
            SubcomposeAsyncImage(
                model = node.url,
                contentDescription = node.alt.ifBlank { node.caption.ifBlank { stringResource(R.string.rich_image_open_fullscreen) } },
                contentScale = ContentScale.Crop,
                loading = {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                    }
                },
                error = {
                    Column(
                        Modifier.fillMaxSize().padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(Icons.Outlined.BrokenImage, contentDescription = null, tint = inkColor.copy(alpha = 0.5f))
                        Spacer(Modifier.height(4.dp))
                        Text(
                            stringResource(R.string.rich_image_load_error),
                            style = MaterialTheme.typography.labelSmall,
                            color = inkColor.copy(alpha = 0.6f),
                        )
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
        val cap = node.caption.ifBlank { node.alt }
        if (cap.isNotBlank()) {
            Text(cap, style = MaterialTheme.typography.bodySmall, color = inkColor.copy(alpha = 0.68f))
        }
    }
    if (openViewer) {
        RichGalleryLightboxDialog(
            items = listOf(GalleryImageItem(url = node.url, alt = node.alt, caption = node.caption)),
            initialIndex = 0,
            onDismiss = { openViewer = false },
        )
    }
}

@Composable
internal fun RichImageGalleryNode(node: RichNode.ImageGallery, inkColor: Color) {
    var viewingIndex by remember { mutableStateOf<Int?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (node.title.isNotBlank()) {
            Text(
                text = node.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = inkColor,
            )
        }
        val items = node.items
        if (items.size == 1) {
            val item = items.first()
            GalleryTile(
                item = item,
                inkColor = inkColor,
                modifier = Modifier.fillMaxWidth(),
                aspect = 1.6f,
                onClick = { viewingIndex = 0 },
            )
        } else {
            val rows = remember(items) { items.chunked(2) }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                rows.forEachIndexed { rowIdx, rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        rowItems.forEachIndexed { colIdx, item ->
                            val itemIdx = rowIdx * 2 + colIdx
                            GalleryTile(
                                item = item,
                                inkColor = inkColor,
                                modifier = Modifier.weight(1f),
                                aspect = 1.25f,
                                onClick = { viewingIndex = itemIdx },
                            )
                        }
                        if (rowItems.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
    viewingIndex?.let { start ->
        RichGalleryLightboxDialog(
            items = node.items,
            initialIndex = start,
            onDismiss = { viewingIndex = null },
        )
    }
}

@Composable
private fun GalleryTile(
    item: GalleryImageItem,
    inkColor: Color,
    modifier: Modifier,
    aspect: Float,
    onClick: () -> Unit,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(aspect)
                .clip(RoundedCornerShape(14.dp))
                .clickable(onClick = onClick),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            SubcomposeAsyncImage(
                model = item.url,
                contentDescription = item.alt.ifBlank { item.caption },
                contentScale = ContentScale.Crop,
                loading = {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    }
                },
                error = {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.BrokenImage, contentDescription = null, tint = inkColor.copy(alpha = 0.5f))
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
        val label = item.caption.ifBlank { item.alt }
        if (label.isNotBlank()) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun RichGalleryLightboxDialog(
    items: List<GalleryImageItem>,
    initialIndex: Int,
    onDismiss: () -> Unit,
) {
    var index by remember(initialIndex) { mutableIntStateOf(initialIndex.coerceIn(0, items.lastIndex)) }
    val item = items[index]
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.94f))
                .padding(16.dp),
        ) {
            SubcomposeAsyncImage(
                model = item.url,
                contentDescription = item.alt.ifBlank { item.caption },
                contentScale = ContentScale.Fit,
                loading = {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Color.White)
                    }
                },
                error = {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(stringResource(R.string.rich_image_load_error), color = Color.White)
                    }
                },
                modifier = Modifier.fillMaxSize().align(Alignment.Center),
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.align(Alignment.TopEnd),
            ) {
                Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.rich_popover_close), tint = Color.White)
            }
            Column(
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val cap = item.caption.ifBlank { item.alt }
                if (cap.isNotBlank()) {
                    Text(cap, color = Color.White, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                }
                if (items.size > 1) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        IconButton(onClick = { index = (index - 1 + items.size) % items.size }) {
                            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = null, tint = Color.White)
                        }
                        Text(
                            stringResource(R.string.rich_gallery_counter, index + 1, items.size),
                            color = Color.White.copy(alpha = 0.85f),
                            style = MaterialTheme.typography.labelLarge,
                        )
                        IconButton(onClick = { index = (index + 1) % items.size }) {
                            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = Color.White)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun RichVideoNode(
    node: RichNode.Video,
    inkColor: Color,
    onOpenUrl: (String) -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable { onOpenUrl(node.url) },
        shape = RoundedCornerShape(16.dp),
        color = inkColor.copy(alpha = 0.05f),
        border = BorderStroke(0.5.dp, inkColor.copy(alpha = 0.14f)),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp)
                    .background(Color(0xFF141726)),
                contentAlignment = Alignment.Center,
            ) {
                if (node.thumbnailUrl.isNotBlank()) {
                    SubcomposeAsyncImage(
                        model = node.thumbnailUrl,
                        contentDescription = node.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.25f)))
                }
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.65f),
                    modifier = Modifier.size(52.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.PlayArrow,
                            contentDescription = stringResource(R.string.rich_video_open),
                            tint = Color.White,
                            modifier = Modifier.size(30.dp),
                        )
                    }
                }
                if (node.duration.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color.Black.copy(alpha = 0.72f),
                        modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp),
                    ) {
                        Text(
                            text = node.duration,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(node.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = inkColor)
                if (node.caption.isNotBlank()) {
                    Text(node.caption, style = MaterialTheme.typography.bodySmall, color = inkColor.copy(alpha = 0.68f))
                }
                Text(
                    text = node.url.substringAfter("://", node.url).substringBefore('/'),
                    style = MaterialTheme.typography.labelSmall,
                    color = ViviCyan,
                )
            }
        }
    }
}

// --- Specialized Components ---

@Composable
internal fun RichCitationNode(
    node: RichNode.Citation,
    inkColor: Color,
    onOpenCitation: (WebCitation) -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable {
                onOpenCitation(
                    WebCitation(
                        title = node.title,
                        url = node.url,
                        domain = node.domain,
                        snippet = node.snippet,
                    ),
                )
            }
            .padding(horizontal = 6.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(Icons.Outlined.Link, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = if (node.index > 0) "[${node.index}] ${node.title}" else node.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = accent,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = listOf(node.domain, node.snippet.takeIf { it.isNotBlank() }).filterNotNull().joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(15.dp),
        )
    }
}

@Composable
internal fun RichEntityLinkNode(
    node: RichNode.EntityLink,
    inkColor: Color,
    callbacks: RichUiActionCallbacks,
) {
    val accent = when (node.entityType) {
        "person" -> ViviViolet
        "place" -> Color(0xFF10B981)
        "org", "product" -> ViviCyan
        else -> MaterialTheme.colorScheme.primary
    }
    Surface(
        shape = RoundedCornerShape(50),
        color = accent.copy(alpha = 0.11f),
        border = BorderStroke(0.5.dp, accent.copy(alpha = 0.3f)),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(50))
            .clickable {
                when {
                    node.prompt.isNotBlank() -> callbacks.onSendPrompt(node.prompt)
                    node.url.isNotBlank() -> callbacks.onOpenUrl(node.url)
                    else -> callbacks.onSendPrompt(node.label)
                }
            },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(Icons.Outlined.Tag, contentDescription = null, tint = accent, modifier = Modifier.size(15.dp))
            Text(node.label, style = MaterialTheme.typography.labelLarge, color = inkColor)
        }
    }
}

@Composable
internal fun RichFileReferenceNode(
    node: RichNode.FileReference,
    inkColor: Color,
    onCopy: (String) -> Unit,
) {
    var expanded by remember(node.path, node.name) { mutableStateOf(false) }
    val displayPath = node.path.ifBlank { node.name }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = inkColor.copy(alpha = 0.04f),
        border = BorderStroke(0.5.dp, inkColor.copy(alpha = 0.12f)),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable(enabled = node.snippet.isNotBlank()) { expanded = !expanded }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Outlined.Description, contentDescription = null, tint = ViviIndigo, modifier = Modifier.size(18.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = node.name,
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = inkColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val meta = listOfNotNull(
                        displayPath.takeIf { it != node.name },
                        node.line?.let { stringResource(R.string.rich_file_line, it) },
                    ).joinToString(" · ")
                    if (meta.isNotBlank()) {
                        Text(meta, style = MaterialTheme.typography.labelSmall, color = inkColor.copy(alpha = 0.62f))
                    }
                }
                if (node.snippet.isNotBlank()) {
                    Icon(
                        imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                        contentDescription = null,
                        tint = inkColor.copy(alpha = 0.65f),
                    )
                }
            }
            AnimatedVisibility(visible = expanded && node.snippet.isNotBlank()) {
                Column(modifier = Modifier.padding(start = 10.dp, end = 10.dp, bottom = 10.dp)) {
                    HighlightedCodeCard(
                        language = node.language,
                        code = node.snippet,
                        textColor = inkColor,
                        onCopy = onCopy,
                    )
                }
            }
        }
    }
}

private fun RichNode.prefersExpandedWidth(): Boolean = when (this) {
    is RichNode.Badge, is RichNode.Button, is RichNode.EntityLink, is RichNode.Popover -> false
    else -> true
}

internal fun formatRichNumber(value: Double): String =
    if (value % 1.0 == 0.0) String.format(Locale.getDefault(), "%.0f", value)
    else String.format(Locale.getDefault(), "%.1f", value)
