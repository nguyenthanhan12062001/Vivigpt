package com.nexo.vivigpt.feature.chat.impl

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FormatQuote
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.components.ViviBrandLogo
import com.nexo.vivigpt.core.designsystem.components.ViviDotLoading
import com.nexo.vivigpt.core.designsystem.theme.JetBrainsMonoFontFamily
import com.nexo.vivigpt.core.designsystem.theme.LocalViviGlass
import com.nexo.vivigpt.core.designsystem.theme.ViviViolet
import com.nexo.vivigpt.core.common.RichSegment
import com.nexo.vivigpt.core.common.SmartContextBudget
import com.nexo.vivigpt.core.common.parseRichMessage
import com.nexo.vivigpt.core.model.ChatMessage
import com.nexo.vivigpt.core.model.WebCitation
import java.util.Locale

@Composable
internal fun FindInChatBar(
    query: String,
    matchCount: Int,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val glass = LocalViviGlass.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        shape = RoundedCornerShape(18.dp),
        color = glass.glassSurfaceElevated,
        border = BorderStroke(1.dp, glass.glassBorder),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = null,
                tint = scheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = scheme.onSurface),
                cursorBrush = SolidColor(scheme.primary),
                modifier = Modifier
                    .weight(1f)
                    .testTag("find_in_chat_input"),
                decorationBox = { inner ->
                    if (query.isEmpty()) {
                        Text(
                            text = stringResource(R.string.chat_find_in_chat),
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                    inner()
                },
            )
            if (query.isNotBlank()) {
                Text(
                    text = matchCount.toString(),
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.primary,
                )
            }
            IconButton(
                onClick = onClose,
                modifier = Modifier.testTag("close_find_bar_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.nav_back),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun UserMessageRow(
    message: ChatMessage,
    highlighted: Boolean,
    onLongPress: () -> Unit = {},
) {
    val glass = LocalViviGlass.current
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.Top,
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 320.dp)
                .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 22.dp, bottomEnd = 6.dp))
                .combinedClickable(
                    onClick = {},
                    onLongClick = onLongPress,
                ),
            shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 22.dp, bottomEnd = 6.dp),
            color = glass.userBubbleContainer,
            border = if (highlighted) BorderStroke(2.dp, scheme.primary) else null,
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (message.attachments.isNotEmpty()) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        message.attachments.forEach { name ->
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = glass.userBubbleContent.copy(alpha = 0.14f),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Description,
                                        contentDescription = null,
                                        tint = glass.userBubbleContent.copy(alpha = 0.85f),
                                        modifier = Modifier.size(12.dp),
                                    )
                                    Text(
                                        text = name,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = glass.userBubbleContent.copy(alpha = 0.9f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
                val quote = message.quotedText
                val displayUserText = if (!quote.isNullOrBlank()) {
                    message.text.lines()
                        .dropWhile { it.startsWith(">") || it.isBlank() }
                        .joinToString("\n")
                        .ifBlank { message.text }
                } else {
                    message.text
                }
                if (!quote.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                            .background(glass.userBubbleContent.copy(alpha = 0.1f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .width(2.5.dp)
                                .fillMaxHeight()
                                .background(glass.userBubbleContent.copy(alpha = 0.7f), RoundedCornerShape(50)),
                        )
                        Text(
                            text = quote,
                            style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                            color = glass.userBubbleContent.copy(alpha = 0.82f),
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Text(
                    text = displayUserText,
                    style = MaterialTheme.typography.bodyLarge,
                    color = glass.userBubbleContent,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Surface(
            modifier = Modifier.size(32.dp),
            shape = CircleShape,
            color = glass.glassSurfaceElevated,
            border = BorderStroke(1.dp, glass.glassBorder),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Outlined.PersonOutline,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AssistantMessageRow(
    message: ChatMessage,
    highlighted: Boolean,
    isLatestAssistant: Boolean = false,
    isSpeaking: Boolean,
    isGenerating: Boolean,
    onCopy: (String) -> Unit,
    onToggleSpeak: (ChatMessage) -> Unit,
    onToggleSave: (ChatMessage) -> Unit,
    onRegenerate: (String) -> Unit,
    onSwitchVersion: (String, Int) -> Unit,
    onDigDeeper: (String) -> Unit = {},
    onQuote: (String) -> Unit = {},
    onSendFollowUp: (String) -> Unit = {},
) {
    val glass = LocalViviGlass.current
    val scheme = MaterialTheme.colorScheme
    val uriHandler = LocalUriHandler.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var reasoningExpanded by remember { mutableStateOf(false) }
    var versionMenuOpen by remember { mutableStateOf(false) }
    val displayText = rememberPacedResponseText(target = message.text, live = message.isStreaming)
    val parsed = remember(displayText, message.isStreaming) {
        parseRichMessage(displayText, live = message.isStreaming)
    }
    val headingTitles = remember(parsed.segments) {
        parsed.segments.filterIsInstance<RichSegment.Markdown>()
            .flatMap { parseMarkdownBlocks(it.text).filterIsInstance<MdBlock.Heading>() }
            .map { it.text }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Surface(
            modifier = Modifier.size(34.dp),
            shape = CircleShape,
            color = glass.glassSurfaceElevated,
            border = BorderStroke(1.dp, glass.glassBorder),
        ) {
            Box(contentAlignment = Alignment.Center) {
                ViviBrandLogo(size = 22.dp, showOrbit = false)
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Collapsible reasoning / source pill
            if (message.isStreaming || message.reasoningDurationMs > 0L || message.citations.isNotEmpty()) {
                val durationSec = String.format(
                    Locale.getDefault(),
                    "%.1fs",
                    (message.reasoningDurationMs.coerceAtLeast(300L)) / 1000.0,
                )
                val pillLabel = when {
                    message.isStreaming -> stringResource(R.string.msg_thinking_live)
                    message.citations.isNotEmpty() -> stringResource(
                        R.string.msg_reasoning_summary,
                        message.citations.size,
                        durationSec,
                    )
                    else -> stringResource(R.string.msg_reasoning_only, durationSec)
                }

                Surface(
                    shape = RoundedCornerShape(50),
                    color = glass.glassSurfaceElevated,
                    border = BorderStroke(1.dp, glass.glassBorder),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(50))
                        .clickable { reasoningExpanded = !reasoningExpanded },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (message.isStreaming) {
                            ViviDotLoading(color = scheme.primary)
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                tint = glass.success,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                        Text(
                            text = pillLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val metrics = message.turnMetrics
                        if (!message.isStreaming && metrics != null && (metrics.inputTokens + metrics.outputTokens) > 0L) {
                            val totalTurn = SmartContextBudget.formatCompactTokens(metrics.inputTokens + metrics.outputTokens)
                            val cachedTag = if (metrics.cachedTokens > 0L && metrics.inputTokens > 0L) {
                                val pct = ((metrics.cachedTokens * 100L) / metrics.inputTokens).coerceIn(0L, 100L)
                                " · $pct%"
                            } else {
                                ""
                            }
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = scheme.primaryContainer.copy(alpha = 0.55f),
                            ) {
                                Text(
                                    text = "$totalTurn$cachedTag",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = scheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                )
                            }
                        }
                        Icon(
                            imageVector = if (reasoningExpanded) {
                                Icons.Filled.KeyboardArrowUp
                            } else {
                                Icons.Filled.KeyboardArrowDown
                            },
                            contentDescription = null,
                            tint = scheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }

                AnimatedVisibility(visible = reasoningExpanded) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                            .padding(start = 10.dp, top = 2.dp, bottom = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .width(2.dp)
                                .fillMaxHeight()
                                .background(scheme.outlineVariant.copy(alpha = 0.7f), RoundedCornerShape(50)),
                        )
                        Text(
                            text = message.reasoningText.ifBlank {
                                "${message.modelDisplayName.ifBlank { "ViviGpt" }} • $durationSec"
                            },
                            style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                            color = scheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 4.dp),
                        )
                    }
                }
            }

            // Frosted Assistant Response Card
            val cardColor = if (message.isError) scheme.errorContainer else glass.assistantCardContainer
            val inkColor = if (message.isError) scheme.onErrorContainer else glass.assistantCardContent
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = cardColor,
                border = BorderStroke(
                    width = if (highlighted) 2.dp else 1.dp,
                    color = if (highlighted) scheme.primary else glass.glassBorder,
                ),
            ) {
                Column(
                    modifier = Modifier
                        .padding(16.dp)
                        .keepLiveAnswerHeight(live = message.isStreaming, textLength = displayText.length),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (displayText.isBlank() && message.isStreaming) {
                        ViviDotLoading(color = ViviViolet)
                    } else {
                        AnswerOutlineDropdown(headings = headingTitles, inkColor = inkColor)
                        parsed.segments.forEach { segment ->
                            when (segment) {
                                is RichSegment.Markdown -> {
                                    SelectionContainer {
                                        MarkdownResponseBody(
                                            markdown = segment.text,
                                            textColor = inkColor,
                                            headerTint = glass.tableHeaderContainer,
                                            onCopyCode = { code ->
                                                clipboard.setText(AnnotatedString(code))
                                                onCopy(code)
                                            },
                                        )
                                    }
                                }
                                is RichSegment.UiBlock -> {
                                    RichNodeBlock(
                                        nodes = segment.nodes,
                                        inkColor = inkColor,
                                        headerTint = glass.tableHeaderContainer,
                                        onSelectPrompt = onSendFollowUp,
                                    )
                                }
                            }
                        }
                    }

                    if (message.isError && !message.isStreaming) {
                        FilledTonalButton(
                            onClick = { onRegenerate(message.id) },
                            enabled = !isGenerating,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("retry_error_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(text = stringResource(R.string.chat_retry_reply))
                        }
                    }

                    if (message.citations.isNotEmpty()) {
                        val citationsScroll = rememberScrollState()
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Link,
                                    contentDescription = null,
                                    tint = ViviViolet,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = stringResource(R.string.msg_citations_title),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = inkColor,
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .horizontalScroll(citationsScroll),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    message.citations.forEachIndexed { idx, citation ->
                                        CitationChip(
                                            citation = citation,
                                            index = idx,
                                            inkColor = inkColor,
                                            onClick = {
                                                runCatching { uriHandler.openUri(citation.url) }
                                            },
                                        )
                                    }
                                }
                                if (citationsScroll.maxValue > 0) {
                                    Surface(
                                        shape = CircleShape,
                                        color = inkColor.copy(alpha = 0.08f),
                                        modifier = Modifier
                                            .size(34.dp)
                                            .minimumInteractiveComponentSize()
                                            .clip(CircleShape)
                                            .clickable {
                                                scope.launch {
                                                    citationsScroll.animateScrollTo(
                                                        (citationsScroll.value + 220).coerceAtMost(citationsScroll.maxValue),
                                                    )
                                                }
                                            },
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Outlined.ChevronRight,
                                                contentDescription = null,
                                                tint = inkColor,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (!message.isStreaming && message.text.isNotBlank()) {
                        HorizontalDivider(color = inkColor.copy(alpha = 0.08f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            ActionPillButton(
                                icon = Icons.Outlined.ContentCopy,
                                contentDescription = stringResource(R.string.msg_copy),
                                inkColor = inkColor,
                                onClick = {
                                    clipboard.setText(AnnotatedString(parsed.cleanMarkdown))
                                    onCopy(parsed.cleanMarkdown)
                                },
                            )
                            ActionPillButton(
                                icon = if (isSpeaking) Icons.Outlined.StopCircle else Icons.AutoMirrored.Outlined.VolumeUp,
                                contentDescription = stringResource(
                                    if (isSpeaking) R.string.msg_stop_reading else R.string.msg_read_aloud,
                                ),
                                inkColor = inkColor,
                                active = isSpeaking,
                                onClick = { onToggleSpeak(message) },
                            )
                            ActionPillButton(
                                icon = if (message.isSaved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                                contentDescription = stringResource(R.string.msg_save_answer),
                                inkColor = inkColor,
                                active = message.isSaved,
                                onClick = { onToggleSave(message) },
                            )

                            Spacer(Modifier.weight(1f))

                            if (message.versions.size > 1) {
                                VerticalDivider(
                                    modifier = Modifier.height(22.dp),
                                    color = inkColor.copy(alpha = 0.14f),
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    ActionPillButton(
                                        icon = Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                                        contentDescription = stringResource(R.string.msg_prev_version),
                                        inkColor = inkColor,
                                        enabled = !isGenerating && message.activeVersionIndex > 0,
                                        onClick = {
                                            onSwitchVersion(message.id, message.activeVersionIndex - 1)
                                        },
                                    )
                                    Text(
                                        text = stringResource(
                                            R.string.msg_version_counter,
                                            message.activeVersionIndex + 1,
                                            message.versions.size,
                                        ),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = inkColor,
                                        modifier = Modifier.padding(horizontal = 2.dp),
                                    )
                                    ActionPillButton(
                                        icon = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                        contentDescription = stringResource(R.string.msg_next_version),
                                        inkColor = inkColor,
                                        enabled = !isGenerating && message.activeVersionIndex < message.versions.lastIndex,
                                        onClick = {
                                            onSwitchVersion(message.id, message.activeVersionIndex + 1)
                                        },
                                    )
                                }
                            }

                            VerticalDivider(
                                modifier = Modifier.height(22.dp),
                                color = inkColor.copy(alpha = 0.14f),
                            )

                            ActionPillButton(
                                icon = Icons.Outlined.Refresh,
                                contentDescription = stringResource(R.string.msg_regenerate),
                                inkColor = inkColor,
                                enabled = !isGenerating,
                                onClick = { onRegenerate(message.id) },
                            )
                        }
                    }
                }
            }

            if (isLatestAssistant && !message.isStreaming && !isGenerating && message.text.isNotBlank()) {
                FollowUpActionStrip(
                    messageKey = message.id,
                    followUps = parsed.followUps,
                    onSendFollowUp = onSendFollowUp,
                    onDigDeeper = { onDigDeeper(message.id) },
                    onQuickQuote = { onQuote(parsed.cleanMarkdown.take(140)) },
                )
            }
        }
    }
}

@Composable
private fun ActionPillButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    inkColor: Color,
    active: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (active) ViviViolet.copy(alpha = 0.16f) else inkColor.copy(alpha = 0.06f),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(width = 40.dp, height = 38.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = when {
                    !enabled -> inkColor.copy(alpha = 0.3f)
                    active -> ViviViolet
                    else -> inkColor.copy(alpha = 0.78f)
                },
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun CitationChip(
    citation: WebCitation,
    index: Int,
    inkColor: Color,
    onClick: () -> Unit,
) {
    val badgeColor = when (index % 4) {
        0 -> Color(0xFF4285F4)
        1 -> Color(0xFFFFB020)
        2 -> Color(0xFF6B7280)
        else -> ViviViolet
    }
    val initial = citation.domain.ifBlank { citation.title }.firstOrNull()?.uppercaseChar()?.toString() ?: "W"
    Surface(
        shape = RoundedCornerShape(50),
        color = inkColor.copy(alpha = 0.06f),
        border = BorderStroke(1.dp, inkColor.copy(alpha = 0.12f)),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(start = 6.dp, end = 10.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .background(badgeColor.copy(alpha = 0.2f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = initial,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = badgeColor,
                )
            }
            Text(
                text = citation.domain.ifBlank { citation.title },
                style = MaterialTheme.typography.labelMedium,
                color = inkColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                contentDescription = stringResource(R.string.msg_open_source),
                tint = ViviViolet,
                modifier = Modifier.size(12.dp),
            )
        }
    }
}

private sealed interface MdBlock {
    data class Paragraph(val text: String) : MdBlock
    data class Heading(val level: Int, val text: String) : MdBlock
    data class CodeBlock(val language: String, val code: String) : MdBlock
    data class TableBlock(val headers: List<String>, val rows: List<List<String>>) : MdBlock
}

@Composable
private fun MarkdownResponseBody(
    markdown: String,
    textColor: Color,
    headerTint: Color,
    onCopyCode: (String) -> Unit,
) {
    val blocks = remember(markdown) { parseMarkdownBlocks(markdown) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        blocks.forEach { block ->
            when (block) {
                is MdBlock.Heading -> {
                    val style = when (block.level) {
                        1 -> MaterialTheme.typography.titleLarge
                        2 -> MaterialTheme.typography.titleMedium
                        else -> MaterialTheme.typography.titleSmall
                    }
                    Text(
                        text = parseInlineMarkdown(block.text, textColor),
                        style = style.copy(fontWeight = FontWeight.Bold),
                        color = textColor,
                    )
                }

                is MdBlock.Paragraph -> {
                    Text(
                        text = parseInlineMarkdown(block.text, textColor),
                        style = MaterialTheme.typography.bodyLarge,
                        color = textColor,
                    )
                }

                is MdBlock.CodeBlock -> {
                    var justCopied by remember(block.code) { mutableStateOf(false) }
                    LaunchedEffect(justCopied) {
                        if (justCopied) {
                            delay(1_600L)
                            justCopied = false
                        }
                    }
                    val lineCount = remember(block.code) { block.code.lines().size }
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFF141628),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = block.language.ifBlank { "code" }.uppercase(),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFFA7B0D6),
                                    )
                                    Text(
                                        text = stringResource(R.string.code_lines_count, lineCount),
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = Color(0xFF6B7399),
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = if (justCopied) Color(0xFF22C55E).copy(alpha = 0.2f) else Color.White.copy(alpha = 0.08f),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .clickable {
                                            onCopyCode(block.code)
                                            justCopied = true
                                        },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            imageVector = if (justCopied) Icons.Filled.Check else Icons.Outlined.ContentCopy,
                                            contentDescription = stringResource(R.string.msg_copy),
                                            tint = if (justCopied) Color(0xFF4ADE80) else Color(0xFFA7B0D6),
                                            modifier = Modifier.size(13.dp),
                                        )
                                        if (justCopied) {
                                            Text(
                                                text = stringResource(R.string.code_copied_short),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color(0xFF4ADE80),
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = block.code,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = Color(0xFFF3F5FF),
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                            )
                        }
                    }
                }

                is MdBlock.TableBlock -> {
                    ComparisonTableCard(
                        headers = block.headers,
                        rows = block.rows,
                        textColor = textColor,
                        headerTint = headerTint,
                    )
                }
            }
        }
    }
}

@Composable
internal fun ComparisonTableCard(
    headers: List<String>,
    rows: List<List<String>>,
    textColor: Color,
    headerTint: Color,
    titleOverride: String? = null,
) {
    val hScroll = rememberScrollState()
    val borderTint = textColor.copy(alpha = 0.12f)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, borderTint),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(headerTint)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.BarChart,
                    contentDescription = null,
                    tint = ViviViolet,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = titleOverride ?: stringResource(R.string.msg_table_header_default),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = textColor,
                )
            }
            Column(modifier = Modifier.horizontalScroll(hScroll)) {
                Row(
                    modifier = Modifier
                        .background(textColor.copy(alpha = 0.04f))
                        .height(IntrinsicSize.Min),
                ) {
                    headers.forEachIndexed { colIdx, header ->
                        if (colIdx > 0) VerticalDivider(color = borderTint)
                        Text(
                            text = header,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = textColor,
                            modifier = Modifier
                                .width(136.dp)
                                .fillMaxHeight()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                        )
                    }
                }
                rows.forEach { row ->
                    HorizontalDivider(color = borderTint)
                    Row(modifier = Modifier.height(IntrinsicSize.Min)) {
                        headers.indices.forEach { colIdx ->
                            if (colIdx > 0) VerticalDivider(color = borderTint)
                            Text(
                                text = parseInlineMarkdown(row.getOrElse(colIdx) { "" }, textColor),
                                style = MaterialTheme.typography.bodySmall,
                                color = textColor,
                                modifier = Modifier
                                    .width(136.dp)
                                    .fillMaxHeight()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
            }
            TableScrollIndicator(scroll = hScroll, inkColor = textColor)
        }
    }
}

private fun parseMarkdownBlocks(raw: String): List<MdBlock> {
    val lines = raw.lines()
    val result = mutableListOf<MdBlock>()
    val paragraphBuffer = mutableListOf<String>()
    var i = 0

    fun flushParagraph() {
        if (paragraphBuffer.isNotEmpty()) {
            result += MdBlock.Paragraph(paragraphBuffer.joinToString("\n"))
            paragraphBuffer.clear()
        }
    }

    while (i < lines.size) {
        val line = lines[i]
        val trimmed = line.trim()

        if (trimmed.startsWith("```")) {
            flushParagraph()
            val lang = trimmed.removePrefix("```").trim()
            val codeLines = mutableListOf<String>()
            i++
            while (i < lines.size && !lines[i].trim().startsWith("```")) {
                codeLines += lines[i]
                i++
            }
            result += MdBlock.CodeBlock(lang, codeLines.joinToString("\n"))
            i++
            continue
        }

        if (trimmed.startsWith("|") && i + 1 < lines.size && isTableSeparator(lines[i + 1])) {
            flushParagraph()
            val headers = splitTableRow(trimmed)
            i += 2
            val rows = mutableListOf<List<String>>()
            while (i < lines.size && lines[i].trim().startsWith("|")) {
                rows += splitTableRow(lines[i].trim())
                i++
            }
            result += MdBlock.TableBlock(headers, rows)
            continue
        }

        if (trimmed.startsWith("#")) {
            val level = trimmed.takeWhile { it == '#' }.length.coerceIn(1, 3)
            val headingText = trimmed.drop(level).trim()
            if (headingText.isNotEmpty()) {
                flushParagraph()
                result += MdBlock.Heading(level, headingText)
                i++
                continue
            }
        }

        if (trimmed.isEmpty()) {
            flushParagraph()
        } else {
            paragraphBuffer += line
        }
        i++
    }
    flushParagraph()
    return result
}

private fun isTableSeparator(line: String): Boolean {
    val trimmed = line.trim()
    return trimmed.startsWith("|") && trimmed.contains("---")
}

private fun splitTableRow(row: String): List<String> = row
    .trim()
    .removePrefix("|")
    .removeSuffix("|")
    .split("|")
    .map { it.trim() }

private fun parseInlineMarkdown(text: String, textColor: Color): AnnotatedString = buildAnnotatedString {
    var i = 0
    while (i < text.length) {
        when {
            text.startsWith("**", i) -> {
                val end = text.indexOf("**", i + 2)
                if (end > i + 2) {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                        append(text.substring(i + 2, end))
                    }
                    i = end + 2
                } else {
                    append(text[i])
                    i++
                }
            }
            text[i] == '`' -> {
                val end = text.indexOf('`', i + 1)
                if (end > i + 1) {
                    withStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            background = textColor.copy(alpha = 0.09f),
                        ),
                    ) {
                        append(" ${text.substring(i + 1, end)} ")
                    }
                    i = end + 1
                } else {
                    append(text[i])
                    i++
                }
            }
            text[i] == '*' && !text.startsWith("**", i) -> {
                val end = text.indexOf('*', i + 1)
                if (end > i + 1) {
                    withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                        append(text.substring(i + 1, end))
                    }
                    i = end + 1
                } else {
                    append(text[i])
                    i++
                }
            }
            else -> {
                append(text[i])
                i++
            }
        }
    }
}
