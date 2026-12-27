package com.nexo.vivigpt.feature.chat.impl

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nexo.vivigpt.core.common.RichNode
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.theme.ViviCyan
import com.nexo.vivigpt.core.designsystem.theme.ViviIndigo
import com.nexo.vivigpt.core.designsystem.theme.ViviViolet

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

private fun RichNode.prefersExpandedWidth(): Boolean = when (this) {
    is RichNode.Badge, is RichNode.Button, is RichNode.EntityLink, is RichNode.Popover -> false
    else -> true
}
