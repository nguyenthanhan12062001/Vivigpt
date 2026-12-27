package com.nexo.vivigpt.feature.chat.impl

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nexo.vivigpt.core.common.RichNode
import com.nexo.vivigpt.core.model.WebCitation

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
            titleOverride = node.label.takeIf { it.isNotBlank() },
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
