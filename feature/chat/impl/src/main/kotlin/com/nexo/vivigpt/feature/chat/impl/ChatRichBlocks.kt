package com.nexo.vivigpt.feature.chat.impl

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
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
    onPinBlock: ((title: String, markdown: String) -> Unit)? = null,
    onOpenCanvas: ((language: String, source: String) -> Unit)? = null,
    interactionState: RichUiInteractionState = rememberRichUiInteractionState("default"),
    blockKey: String = "default",
    isLive: Boolean = false,
) {
    val callbacks = remember(onSelectPrompt, onOpenUrl, onCopy, onOpenCitation) {
        RichUiActionCallbacks(
            onSendPrompt = onSelectPrompt,
            onOpenUrl = onOpenUrl,
            onCopyText = onCopy,
            onOpenCitation = onOpenCitation,
        )
    }
    val seenCount = remember(blockKey) { IntArray(1) { if (isLive) 0 else nodes.size } }
    val animateFrom = seenCount[0]
    SideEffect {
        if (nodes.size > seenCount[0]) {
            seenCount[0] = nodes.size
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        nodes.forEachIndexed { idx, node ->
            key("${blockKey}_$idx") {
                val shouldFadeIn = isLive && idx >= animateFrom
                val alphaAnim = remember { Animatable(if (shouldFadeIn) 0f else 1f) }
                LaunchedEffect(Unit) {
                    if (shouldFadeIn && alphaAnim.value < 1f) {
                        alphaAnim.animateTo(1f, animationSpec = tween(durationMillis = 150))
                    }
                }
                val topExtra = if (idx > 0 && node is RichNode.Heading && node.level <= 2) 10.dp else 0.dp
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = topExtra)
                        .graphicsLayer { alpha = alphaAnim.value },
                ) {
                    RenderRichNode(
                        node = node,
                        inkColor = inkColor,
                        headerTint = headerTint,
                        state = interactionState,
                        callbacks = callbacks,
                        onPinBlock = onPinBlock,
                        onOpenCanvas = onOpenCanvas,
                    )
                }
            }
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
    onPinBlock: ((title: String, markdown: String) -> Unit)? = null,
    onOpenCanvas: ((language: String, source: String) -> Unit)? = null,
) {
    val renderChild: @Composable (RichNode) -> Unit = { child ->
        RenderRichNode(child, inkColor, headerTint, state, callbacks, onPinBlock, onOpenCanvas)
    }
    when (node) {
        // Existing Core
        is RichNode.Callout -> RichCalloutCard(node, inkColor)
        is RichNode.Metrics -> RichMetricsRow(node, inkColor)
        is RichNode.Chart -> RichChartV2Card(node, inkColor, onPinBlock)
        is RichNode.Steps -> RichStepsCard(node, inkColor)
        is RichNode.Details -> RichDetailsCard(node, inkColor)
        is RichNode.Choices -> RichChoicesCard(node, inkColor, callbacks.onSendPrompt)
        is RichNode.Table -> ComparisonTableCard(
            headers = node.columns,
            rows = node.rows,
            textColor = inkColor,
            headerTint = headerTint,
            titleOverride = node.title.ifBlank { null },
            onPinBlock = onPinBlock,
        )
        RichNode.Divider -> HorizontalDivider(
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant,
            modifier = Modifier.padding(vertical = 4.dp),
        )

        // Text
        is RichNode.Heading -> {
            val (style, weight) = when (node.level) {
                1 -> MaterialTheme.typography.headlineMedium to FontWeight.Bold
                2 -> MaterialTheme.typography.headlineSmall to FontWeight.SemiBold
                3 -> MaterialTheme.typography.titleMedium to FontWeight.SemiBold
                else -> MaterialTheme.typography.titleSmall to FontWeight.SemiBold
            }
            Text(
                text = node.text,
                style = style.copy(fontWeight = weight),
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
                onOpenCanvas = onOpenCanvas,
                onPinBlock = onPinBlock,
            )
        }
        is RichNode.Badge -> RichBadgeNode(node, inkColor)
        is RichNode.Caption -> RichCaptionNode(node, inkColor)
        is RichNode.Math -> ArtifactPreviewCard(
            language = "latex",
            source = node.expression,
            inkColor = inkColor,
            onCopy = callbacks.onCopyText,
            onOpenCanvas = onOpenCanvas,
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
                onOpenCanvas = onOpenCanvas,
            )
        }
        is RichNode.Citation -> RichCitationNode(node, inkColor, callbacks.onOpenCitation)
        is RichNode.EntityLink -> RichEntityLinkNode(node, inkColor, callbacks)
        is RichNode.FileReference -> RichFileReferenceNode(node, inkColor, callbacks.onCopyText)

        // GenUI v2 Learning, Interactive, Calculation & Editorial
        is RichNode.Quiz -> RichQuizCard(node, inkColor, state)
        is RichNode.FlashcardDeck -> RichFlashcardDeckCard(node, inkColor, state)
        is RichNode.Timeline -> RichTimelineCard(node, inkColor)
        is RichNode.Tabs -> RichTabsCard(node, renderChild)
        is RichNode.DiffView -> RichDiffViewCard(node, inkColor, callbacks.onCopyText)
        is RichNode.Checklist -> RichChecklistCard(node, inkColor, state)
        is RichNode.QuoteCard -> RichQuoteCard(node, inkColor)
        is RichNode.BentoGrid -> RichBentoGridCard(node, inkColor, renderChild)
        is RichNode.EntityCard -> RichEntityCard(node, inkColor, state, callbacks)
        is RichNode.ReactiveCalc -> RichReactiveCalcCard(node, inkColor, state, callbacks, renderChild)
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
        else -> scheme.primary to Icons.Outlined.Info
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = accent.copy(alpha = 0.08f),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .fillMaxHeight()
                    .background(accent),
            )
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.padding(top = 1.dp).size(18.dp),
                )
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
}

@Composable
private fun RichMetricsRow(node: RichNode.Metrics, inkColor: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (node.title.isNotBlank()) {
            Text(
                text = node.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = inkColor,
            )
        }
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val cols = if (maxWidth < 260.dp || node.items.size == 1) 1 else 2
            val rows = remember(node.items, cols) { node.items.chunked(cols) }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                rows.forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        rowItems.forEach { item ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        text = item.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = item.value,
                                        style = MaterialTheme.typography.headlineSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        fontWeight = FontWeight.Bold,
                                        color = inkColor,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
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
                                    if (item.sparkline.size >= 2) {
                                        MetricSparkline(
                                            values = item.sparkline,
                                            color = if (item.delta.trimStart().startsWith("-")) ViviCyan else ViviViolet,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(22.dp)
                                                .padding(top = 4.dp),
                                        )
                                    }
                                }
                            }
                        }
                        if (rowItems.size < cols) {
                            Spacer(modifier = Modifier.weight(1f))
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
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(0.5.dp, inkColor.copy(alpha = 0.08f)),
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
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(durationMillis = 180),
        label = "details_chevron",
    )
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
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
                    imageVector = Icons.Filled.KeyboardArrowDown,
                    contentDescription = null,
                    tint = inkColor.copy(alpha = 0.7f),
                    modifier = Modifier.graphicsLayer { rotationZ = rotation },
                )
            }
            AnimatedVisibility(visible = expanded) {
                Text(
                    text = node.body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = inkColor.copy(alpha = 0.85f),
                    modifier = Modifier.padding(start = 22.dp, end = 14.dp, bottom = 14.dp),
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
