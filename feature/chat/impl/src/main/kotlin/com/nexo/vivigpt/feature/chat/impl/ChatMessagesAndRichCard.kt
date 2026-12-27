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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FormatQuote
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nexo.vivigpt.core.common.MdBlock
import com.nexo.vivigpt.core.common.ModelPricing
import com.nexo.vivigpt.core.common.RichSegment
import com.nexo.vivigpt.core.common.UserQuoteFormatter
import com.nexo.vivigpt.core.common.parseMarkdownBlocks
import com.nexo.vivigpt.core.common.parseRichMessage
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.theme.LocalViviGlass
import com.nexo.vivigpt.core.designsystem.theme.ViviCyan
import com.nexo.vivigpt.core.designsystem.theme.ViviViolet
import com.nexo.vivigpt.core.model.ChatMessage
import com.nexo.vivigpt.core.model.TurnActivityStep
import com.nexo.vivigpt.core.model.WebCitation
import kotlinx.coroutines.launch

@Composable
internal fun FindInChatBar(
    query: String,
    matchCount: Int,
    activeMatchIndex: Int,
    onQueryChange: (String) -> Unit,
    onPrevMatch: () -> Unit,
    onNextMatch: () -> Unit,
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
            horizontalArrangement = Arrangement.spacedBy(4.dp),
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
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { if (matchCount > 0) onNextMatch() }),
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 6.dp)
                    .testTag("find_in_chat_input"),
                decorationBox = { inner ->
                    if (query.isEmpty()) {
                        Text(
                            text = stringResource(R.string.chat_find_placeholder),
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                    inner()
                },
            )
            if (query.isNotBlank()) {
                Text(
                    text = if (matchCount == 0) {
                        stringResource(R.string.chat_find_none)
                    } else {
                        stringResource(
                            R.string.chat_find_counter,
                            (activeMatchIndex + 1).coerceIn(1, matchCount),
                            matchCount,
                        )
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = if (matchCount == 0) scheme.error else scheme.primary,
                )
                IconButton(
                    onClick = { onQueryChange("") },
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.chat_find_clear),
                        modifier = Modifier.size(16.dp),
                    )
                }
                IconButton(
                    onClick = onPrevMatch,
                    enabled = matchCount > 0,
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Icon(Icons.Filled.KeyboardArrowUp, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                IconButton(
                    onClick = onNextMatch,
                    enabled = matchCount > 0,
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            } else {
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
            if (query.isNotBlank()) {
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
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun UserMessageRow(
    message: ChatMessage,
    highlighted: Boolean,
    findQuery: String = "",
    onLongPress: () -> Unit = {},
    onOpenImage: (String, String) -> Unit = { _, _ -> },
    onUndoMemoryReceipt: (String, String) -> Unit = { _, _ -> },
) {
    val glass = LocalViviGlass.current
    val scheme = MaterialTheme.colorScheme
    val displayBody = remember(message.text, message.quotedText) {
        UserQuoteFormatter.displayBody(message.text, message.quotedText)
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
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
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    UserMessageAttachmentRow(
                        attachmentNames = message.attachments,
                        localImagePaths = message.turnMetrics?.attachmentLocalFiles.orEmpty(),
                        bubbleContentColor = glass.userBubbleContent,
                        onOpenImage = onOpenImage,
                    )
                    if (!message.quotedText.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = glass.userBubbleContent.copy(alpha = 0.1f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 6.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.FormatQuote,
                                    contentDescription = null,
                                    tint = glass.userBubbleContent.copy(alpha = 0.78f),
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = message.quotedText.orEmpty().trim(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = glass.userBubbleContent.copy(alpha = 0.82f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    Text(
                        text = parseInlineMarkdown(
                            text = displayBody.ifEmpty { message.text },
                            textColor = glass.userBubbleContent,
                            linkColor = glass.userBubbleContent,
                            findQuery = findQuery,
                            findHighlightBg = scheme.tertiaryContainer,
                        ),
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
        val memId = message.memoryReceiptId
        val memText = message.memoryReceiptText
        if (!memId.isNullOrBlank() && !memText.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(50),
                color = ViviViolet.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, ViviViolet.copy(alpha = 0.28f)),
                modifier = Modifier.testTag("memory_receipt_chip"),
            ) {
                Row(
                    modifier = Modifier.padding(start = 10.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        tint = ViviCyan,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = stringResource(R.string.memory_receipt_saved, memText.take(36)),
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 200.dp),
                    )
                    TextButton(
                        onClick = { onUndoMemoryReceipt(message.id, memId) },
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                        Text(
                            text = stringResource(R.string.memory_receipt_undo),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
internal fun AssistantMessageRow(
    message: ChatMessage,
    highlighted: Boolean,
    isLatestAssistant: Boolean = false,
    isSpeaking: Boolean,
    isGenerating: Boolean,
    findQuery: String = "",
    liveActivitySteps: List<TurnActivityStep> = emptyList(),
    activeTurnStartedAtMs: Long = 0L,
    onCopy: (String) -> Unit,
    onCopyTsv: (String) -> Unit = {},
    onToggleSpeak: (ChatMessage) -> Unit,
    onToggleSave: (ChatMessage) -> Unit,
    onRegenerate: (String) -> Unit,
    onRetryWithModel: (String) -> Unit = {},
    onDeleteMessage: (String) -> Unit = {},
    onSwitchVersion: (String, Int) -> Unit,
    onDigDeeper: (String) -> Unit = {},
    onQuote: (String) -> Unit = {},
    onSendFollowUp: (String) -> Unit = {},
    onOpenUrl: (String) -> Unit = {},
    onOpenCitation: ((WebCitation) -> Unit)? = null,
) {
    val glass = LocalViviGlass.current
    val scheme = MaterialTheme.colorScheme
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var confirmDeleteDialog by remember { mutableStateOf(false) }
    var moreActionsOpen by remember { mutableStateOf(false) }

    fun copyPlain(value: String) {
        val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        cm.setPrimaryClip(android.content.ClipData.newPlainText("ViviGPT", value))
    }
    val displayText = rememberPacedResponseText(
        target = message.text,
        live = message.isStreaming,
        messageKey = message.id,
    )
    val parsed = remember(displayText, message.isStreaming) {
        parseRichMessage(displayText, live = message.isStreaming)
    }
    val richUiState = rememberRichUiInteractionState(message.id)
    val segmentHeadings = remember(parsed.segments) {
        parsed.segments.map { seg ->
            if (seg is RichSegment.Markdown) {
                parseMarkdownBlocks(seg.text).filterIsInstance<MdBlock.Heading>().map { it.text }
            } else {
                emptyList()
            }
        }
    }
    val headingTitles = remember(segmentHeadings) { segmentHeadings.flatten() }
    val headingRequesters = remember(headingTitles.size) { List(headingTitles.size) { BringIntoViewRequester() } }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (message.isStreaming || message.reasoningDurationMs > 0L || message.citations.isNotEmpty() || message.turnMetrics?.stoppedByUser == true) {
            ChatThinkingAndActivityPill(
                message = message,
                liveSteps = liveActivitySteps,
                activeTurnStartedAtMs = activeTurnStartedAtMs,
                isSessionGenerating = isGenerating && isLatestAssistant,
            )
        }

        val showAnswerCard = displayText.isNotBlank() || message.isError || (!message.isStreaming && message.text.isNotBlank())
        if (showAnswerCard) {
            val cardColor = if (message.isError) scheme.errorContainer else glass.assistantCardContainer
            val inkColor = if (message.isError) scheme.onErrorContainer else glass.assistantCardContent
            val showFooter = !message.isStreaming && message.text.isNotBlank()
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
                        .padding(
                            start = 16.dp,
                            end = 16.dp,
                            top = 14.dp,
                            bottom = if (showFooter) 2.dp else 14.dp,
                        )
                        .keepLiveAnswerHeight(live = message.isStreaming, textLength = displayText.length),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (message.isError && !message.isStreaming) {
                        ErrorPausedCardContent(
                            message = message,
                            isGenerating = isGenerating,
                            onRetry = { onRegenerate(message.id) },
                            onSwitchModel = { onRetryWithModel(message.id) },
                        )
                    } else if (displayText.isNotBlank()) {
                        AnswerOutlineDropdown(
                            headings = headingTitles,
                            inkColor = inkColor,
                            onJumpToHeading = { idx ->
                                scope.launch { headingRequesters.getOrNull(idx)?.bringIntoView() }
                            },
                        )
                        var headingOffset = 0
                        parsed.segments.forEachIndexed { segIdx, segment ->
                            when (segment) {
                                is RichSegment.Markdown -> {
                                    QuoteReplySelection(onQuote = onQuote) {
                                        SelectionContainer {
                                            MarkdownResponseBody(
                                                markdown = segment.text,
                                                textColor = inkColor,
                                                headerTint = glass.tableHeaderContainer,
                                                headingRequesters = headingRequesters,
                                                headingStartIndex = headingOffset,
                                                isStreaming = message.isStreaming && segIdx == parsed.segments.lastIndex,
                                                citations = message.citations,
                                                findQuery = findQuery,
                                                onOpenUrl = onOpenUrl,
                                                onOpenCitation = { cit ->
                                                    if (onOpenCitation != null) onOpenCitation(cit)
                                                    else runCatching { uriHandler.openUri(cit.url) }
                                                },
                                                onCopyCode = { code ->
                                                    copyPlain(code)
                                                    onCopy(code)
                                                },
                                                onCopyTsv = { tsv ->
                                                    copyPlain(tsv)
                                                    onCopyTsv(tsv)
                                                },
                                            )
                                        }
                                    }
                                    headingOffset += segmentHeadings.getOrElse(segIdx) { emptyList() }.size
                                }
                                is RichSegment.UiBlock -> {
                                    RichNodeBlock(
                                        nodes = segment.nodes,
                                        inkColor = inkColor,
                                        headerTint = glass.tableHeaderContainer,
                                        onSelectPrompt = onSendFollowUp,
                                        onOpenUrl = onOpenUrl,
                                        onCopy = { text ->
                                            copyPlain(text)
                                            onCopy(text)
                                        },
                                        onOpenCitation = { cit ->
                                            if (onOpenCitation != null) onOpenCitation(cit)
                                            else runCatching { uriHandler.openUri(cit.url) }
                                        },
                                        interactionState = richUiState,
                                    )
                                }
                            }
                        }
                    }

                    if (message.citations.isNotEmpty() && !message.isStreaming && message.text.isNotBlank()) {
                        val citationsScroll = rememberScrollState()
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(Icons.Outlined.Link, contentDescription = null, tint = ViviViolet, modifier = Modifier.size(16.dp))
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
                                                if (onOpenCitation != null) onOpenCitation(citation)
                                                else runCatching { uriHandler.openUri(citation.url) }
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
                                            Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = inkColor, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (showFooter) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(0.dp),
                        ) {
                            message.turnMetrics?.let { tm ->
                                if (tm.inputTokens > 0L || tm.outputTokens > 0L) {
                                    val cachedSuffix = if (tm.cachedTokens > 0L) {
                                        " · " + stringResource(R.string.chat_turn_cached, tm.cachedTokens)
                                    } else ""
                                    val costSuffix = tm.estimatedCostUsd?.takeIf { it > 0.0 }?.let { usd ->
                                        " · " + stringResource(R.string.chat_turn_cost, ModelPricing.formatUsd(usd))
                                    }.orEmpty()
                                    val offPeakSuffix = if (tm.isDeepSeekOffPeak) " · Off-Peak -50%" else ""
                                    val fallbackSuffix = tm.fallbackModelUsed?.let { " · Fallback: $it" }.orEmpty()
                                    Text(
                                        text = stringResource(R.string.chat_turn_tokens, tm.inputTokens, tm.outputTokens) +
                                            cachedSuffix + costSuffix + offPeakSuffix + fallbackSuffix,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = inkColor.copy(alpha = 0.48f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(bottom = 5.dp),
                                    )
                                }
                            }
                            HorizontalDivider(thickness = 0.5.dp, color = inkColor.copy(alpha = 0.08f))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Start,
                            ) {
                                ActionPillButton(
                                    icon = Icons.Outlined.ContentCopy,
                                    contentDescription = stringResource(R.string.msg_copy),
                                    inkColor = inkColor,
                                    onClick = {
                                        copyPlain(parsed.cleanMarkdown)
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
                                AnimatedSaveAnswerButton(
                                    saved = message.isSaved,
                                    onToggle = { onToggleSave(message) },
                                )

                                if (message.versions.size > 1) {
                                    VerticalDivider(
                                        modifier = Modifier
                                            .padding(horizontal = 4.dp)
                                            .height(14.dp),
                                        color = inkColor.copy(alpha = 0.14f),
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        ActionPillButton(
                                            icon = Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                                            contentDescription = stringResource(R.string.msg_prev_version),
                                            inkColor = inkColor,
                                            enabled = !isGenerating && message.activeVersionIndex > 0,
                                            onClick = { onSwitchVersion(message.id, message.activeVersionIndex - 1) },
                                        )
                                        Text(
                                            text = stringResource(
                                                R.string.msg_version_counter,
                                                message.activeVersionIndex + 1,
                                                message.versions.size,
                                            ),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = inkColor.copy(alpha = 0.72f),
                                        )
                                        ActionPillButton(
                                            icon = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                            contentDescription = stringResource(R.string.msg_next_version),
                                            inkColor = inkColor,
                                            enabled = !isGenerating && message.activeVersionIndex < message.versions.lastIndex,
                                            onClick = { onSwitchVersion(message.id, message.activeVersionIndex + 1) },
                                        )
                                    }
                                }

                                VerticalDivider(
                                    modifier = Modifier
                                        .padding(horizontal = 4.dp)
                                        .height(14.dp),
                                    color = inkColor.copy(alpha = 0.14f),
                                )

                                ActionPillButton(
                                    icon = Icons.Outlined.SmartToy,
                                    contentDescription = stringResource(R.string.chat_retry_with_title),
                                    inkColor = inkColor,
                                    enabled = !isGenerating,
                                    onClick = { onRetryWithModel(message.id) },
                                )
                                ActionPillButton(
                                    icon = Icons.Outlined.Refresh,
                                    contentDescription = stringResource(R.string.msg_regenerate),
                                    inkColor = inkColor,
                                    enabled = !isGenerating,
                                    onClick = { onRegenerate(message.id) },
                                )
                                Box {
                                    ActionPillButton(
                                        icon = Icons.Filled.MoreVert,
                                        contentDescription = stringResource(R.string.chat_more_options),
                                        inkColor = inkColor,
                                        enabled = !isGenerating,
                                        onClick = { moreActionsOpen = true },
                                    )
                                    DropdownMenu(
                                        expanded = moreActionsOpen,
                                        onDismissRequest = { moreActionsOpen = false },
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.msg_quote_reply)) },
                                            leadingIcon = { Icon(Icons.Outlined.FormatQuote, contentDescription = null) },
                                            onClick = {
                                                moreActionsOpen = false
                                                onQuote(parsed.cleanMarkdown.take(160))
                                            },
                                        )
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.chat_retry_with_title)) },
                                            leadingIcon = { Icon(Icons.Outlined.SmartToy, contentDescription = null) },
                                            onClick = {
                                                moreActionsOpen = false
                                                onRetryWithModel(message.id)
                                            },
                                        )
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.chat_delete_message), color = scheme.error) },
                                            leadingIcon = { Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = scheme.error) },
                                            onClick = {
                                                moreActionsOpen = false
                                                confirmDeleteDialog = true
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (confirmDeleteDialog) {
            AlertDialog(
                onDismissRequest = { confirmDeleteDialog = false },
                title = { Text(stringResource(R.string.chat_delete_message)) },
                text = { Text(stringResource(R.string.chat_delete_message_confirm)) },
                confirmButton = {
                    TextButton(
                        onClick = {
                            confirmDeleteDialog = false
                            onDeleteMessage(message.id)
                        },
                    ) {
                        Text(stringResource(R.string.chat_delete_confirm_btn), color = scheme.error)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { confirmDeleteDialog = false }) {
                        Text(stringResource(R.string.providers_custom_cancel))
                    }
                },
            )
        }

        if (isLatestAssistant && !message.isStreaming && !isGenerating && !message.isError && message.text.isNotBlank()) {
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

@Composable
private fun ActionPillButton(
    icon: ImageVector,
    contentDescription: String,
    inkColor: Color,
    active: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(30.dp)
            .clip(CircleShape)
            .background(if (active) ViviViolet.copy(alpha = 0.16f) else Color.Transparent)
            .clickable(enabled = enabled, onClick = onClick),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = when {
                !enabled -> inkColor.copy(alpha = 0.28f)
                active -> ViviViolet
                else -> inkColor.copy(alpha = 0.62f)
            },
            modifier = Modifier.size(16.dp),
        )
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
