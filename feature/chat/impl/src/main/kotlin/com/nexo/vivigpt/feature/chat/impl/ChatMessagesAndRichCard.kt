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
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Link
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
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
import com.nexo.vivigpt.core.common.IncrementalRichUiSession
import com.nexo.vivigpt.core.common.MdBlock
import com.nexo.vivigpt.core.common.ModelPricing
import com.nexo.vivigpt.core.common.ParsedRichMessage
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
            .padding(horizontal = 16.dp, vertical = 2.dp),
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
                    .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 20.dp, bottomEnd = 6.dp))
                    .combinedClickable(
                        onClick = {},
                        onLongClick = onLongPress,
                    ),
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 20.dp, bottomEnd = 6.dp),
                color = glass.userBubbleContainer,
                border = if (highlighted) BorderStroke(1.5.dp, scheme.primary) else null,
            ) {
                Column(modifier = Modifier.padding(horizontal = 15.dp, vertical = 11.dp)) {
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
        }
        val memId = message.memoryReceiptId
        val memText = message.memoryReceiptText
        if (!memId.isNullOrBlank() && !memText.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(50),
                color = ViviViolet.copy(alpha = 0.12f),
                border = BorderStroke(0.5.dp, ViviViolet.copy(alpha = 0.28f)),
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
    showDeveloperMetrics: Boolean = false,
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
    initialRichStateJson: String? = null,
    onSaveRichUiState: ((messageId: String, stateJson: String) -> Unit)? = null,
    onPinBlock: ((title: String, markdown: String) -> Unit)? = null,
    onOpenCanvas: ((language: String, source: String) -> Unit)? = null,
    onOpenImage: (String, String) -> Unit = { _, _ -> },
) {
    val glass = LocalViviGlass.current
    val scheme = MaterialTheme.colorScheme
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var confirmDeleteDialog by remember { mutableStateOf(false) }
    var turnDetailsOpen by remember { mutableStateOf(false) }
    var moreActionsOpen by remember { mutableStateOf(false) }
    var sourcesExpanded by remember(message.id) { mutableStateOf(false) }

    fun copyPlain(value: String) {
        val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        cm.setPrimaryClip(android.content.ClipData.newPlainText("ViviGPT", value))
    }
    val displayText = rememberPacedResponseText(
        target = message.text,
        live = message.isStreaming,
        messageKey = message.id,
    )
    val richSession = remember(message.id) { IncrementalRichUiSession() }
    var liveParsed by remember(message.id) {
        mutableStateOf(
            if (message.isStreaming && displayText.isNotEmpty()) {
                parseRichMessage(displayText, live = true, session = richSession)
            } else {
                ParsedRichMessage(cleanMarkdown = "", segments = emptyList(), followUps = emptyList())
            },
        )
    }
    LaunchedEffect(message.id, message.isStreaming) {
        if (!message.isStreaming) return@LaunchedEffect
        snapshotFlow { displayText }
            .distinctUntilChanged()
            .collectLatest { text ->
                val result = withContext(Dispatchers.Default) {
                    parseRichMessage(text, live = true, session = richSession)
                }
                liveParsed = result
            }
    }
    val finalParsed = remember(message.id, message.isStreaming, displayText) {
        if (message.isStreaming) {
            null
        } else {
            parseRichMessage(displayText, live = false, session = richSession)
        }
    }
    val parsed = finalParsed ?: liveParsed
    val richUiState = rememberRichUiInteractionState(
        messageKey = message.id,
        persistedJson = initialRichStateJson,
        onPersist = onSaveRichUiState?.let { saveFn -> { json -> saveFn(message.id, json) } },
    )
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
            .padding(horizontal = 16.dp, vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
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
            val useFramedBox = message.isError || highlighted
            val cardColor = when {
                message.isError -> scheme.errorContainer
                highlighted -> scheme.primaryContainer.copy(alpha = 0.22f)
                else -> Color.Transparent
            }
            val inkColor = if (message.isError) scheme.onErrorContainer else glass.assistantCardContent
            val showFooter = !message.isStreaming && message.text.isNotBlank()
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = if (useFramedBox) RoundedCornerShape(18.dp) else RoundedCornerShape(0.dp),
                color = cardColor,
                border = when {
                    highlighted -> BorderStroke(1.5.dp, scheme.primary)
                    message.isError -> BorderStroke(0.5.dp, scheme.error.copy(alpha = 0.35f))
                    else -> null
                },
            ) {
                Column(
                    modifier = Modifier
                        .padding(
                            horizontal = if (useFramedBox) 14.dp else 0.dp,
                            vertical = if (useFramedBox) 12.dp else 2.dp,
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
                                                onOpenCanvas = onOpenCanvas,
                                                onPinBlock = onPinBlock,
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
                                        onPinBlock = onPinBlock,
                                        onOpenCanvas = onOpenCanvas,
                                        interactionState = richUiState,
                                        blockKey = segment.blockId.ifBlank { "seg_$segIdx" },
                                        isLive = segment.isLive,
                                    )
                                }
                                is RichSegment.UiSkeleton -> {
                                    RichSkeletonCard(
                                        typeHint = segment.typeHint,
                                        titleHint = segment.titleHint,
                                        inkColor = inkColor,
                                    )
                                }
                            }
                        }
                        val localFiles = message.turnMetrics?.attachmentLocalFiles.orEmpty()
                        if (localFiles.isNotEmpty()) {
                            UserMessageAttachmentRow(
                                attachmentNames = message.attachments.ifEmpty { localFiles.keys.toList() },
                                localImagePaths = localFiles,
                                bubbleContentColor = inkColor,
                                onOpenImage = onOpenImage,
                            )
                        }
                    }

                    if (message.citations.isNotEmpty() && !message.isStreaming && message.text.isNotBlank()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = scheme.surfaceContainerLow,
                                border = BorderStroke(0.5.dp, glass.glassBorder),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(50))
                                    .clickable { sourcesExpanded = !sourcesExpanded }
                                    .testTag("sources_summary_pill"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy((-4).dp)) {
                                        message.citations.take(3).forEachIndexed { idx, cit ->
                                            val badgeColor = when (idx % 4) {
                                                0 -> Color(0xFF4285F4)
                                                1 -> Color(0xFFFFB020)
                                                2 -> Color(0xFF22C55E)
                                                else -> ViviViolet
                                            }
                                            val initial = cit.domain.ifBlank { cit.title }.firstOrNull()?.uppercaseChar()?.toString() ?: "W"
                                            Box(
                                                modifier = Modifier
                                                    .size(18.dp)
                                                    .background(badgeColor.copy(alpha = 0.22f), CircleShape),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Text(
                                                    text = initial,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = badgeColor,
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = stringResource(R.string.chat_sources_pill_count, message.citations.size),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = inkColor,
                                    )
                                    Icon(
                                        imageVector = if (sourcesExpanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                                        contentDescription = null,
                                        tint = inkColor.copy(alpha = 0.7f),
                                        modifier = Modifier.size(15.dp),
                                    )
                                }
                            }

                            AnimatedVisibility(visible = sourcesExpanded) {
                                val citationsScroll = rememberScrollState()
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
                                }
                            }
                        }
                    }

                    if (showFooter) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            if (showDeveloperMetrics) {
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
                                            color = inkColor.copy(alpha = 0.52f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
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
                                    ActionPillButton(
                                        icon = Icons.Outlined.Refresh,
                                        contentDescription = stringResource(R.string.msg_regenerate),
                                        inkColor = inkColor,
                                        enabled = !isGenerating,
                                        onClick = { onRegenerate(message.id) },
                                    )
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (message.versions.size > 1) {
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
                                                text = { Text(stringResource(R.string.chat_turn_details_menu)) },
                                                leadingIcon = { Icon(Icons.Outlined.Info, contentDescription = null) },
                                                onClick = {
                                                    moreActionsOpen = false
                                                    turnDetailsOpen = true
                                                },
                                            )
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
        }

        if (turnDetailsOpen) {
            val tm = message.turnMetrics
            AlertDialog(
                onDismissRequest = { turnDetailsOpen = false },
                title = { Text(stringResource(R.string.chat_turn_details_title)) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = stringResource(R.string.chat_turn_details_model, message.modelDisplayName.ifBlank { "ViviGPT" }),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = stringResource(
                                R.string.chat_turn_details_provider,
                                message.turnMetrics?.provider?.name ?: "—",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                        if (tm != null && (tm.inputTokens > 0L || tm.outputTokens > 0L)) {
                            Text(
                                text = stringResource(
                                    R.string.chat_turn_details_tokens,
                                    tm.inputTokens,
                                    tm.outputTokens,
                                    tm.cachedTokens,
                                ),
                                style = MaterialTheme.typography.bodySmall,
                            )
                            tm.estimatedCostUsd?.takeIf { it > 0.0 }?.let { usd ->
                                Text(
                                    text = stringResource(R.string.chat_turn_details_cost, ModelPricing.formatUsd(usd)),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = ViviCyan,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            if (tm.isDeepSeekOffPeak) {
                                Text("Off-Peak -50%", style = MaterialTheme.typography.labelSmall, color = scheme.primary)
                            }
                            tm.fallbackModelUsed?.let { fb ->
                                Text("Fallback: $fb", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { turnDetailsOpen = false }) {
                        Text(stringResource(R.string.msg_compaction_close))
                    }
                },
            )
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
            .size(36.dp)
            .clip(CircleShape)
            .background(if (active) ViviViolet.copy(alpha = 0.14f) else Color.Transparent)
            .clickable(enabled = enabled, onClick = onClick),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = when {
                !enabled -> inkColor.copy(alpha = 0.28f)
                active -> ViviViolet
                else -> inkColor.copy(alpha = 0.65f)
            },
            modifier = Modifier.size(18.dp),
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
