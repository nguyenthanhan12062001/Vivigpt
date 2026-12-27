package com.nexo.vivigpt.feature.chat.impl

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nexo.vivigpt.core.common.IncrementalRichUiSession
import com.nexo.vivigpt.core.common.MdBlock
import com.nexo.vivigpt.core.common.ParsedRichMessage
import com.nexo.vivigpt.core.common.RichSegment
import com.nexo.vivigpt.core.common.parseMarkdownBlocks
import com.nexo.vivigpt.core.common.parseRichMessage
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.theme.LocalViviGlass
import com.nexo.vivigpt.core.model.ChatMessage
import com.nexo.vivigpt.core.model.TurnActivityStep
import com.nexo.vivigpt.core.model.WebCitation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    var sourcesExpanded by remember(message.id) { mutableStateOf(false) }

    fun copyPlain(value: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("ViviGPT", value))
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
                        AssistantCitationsSection(
                            citations = message.citations,
                            sourcesExpanded = sourcesExpanded,
                            inkColor = inkColor,
                            onToggleExpanded = { sourcesExpanded = !sourcesExpanded },
                            onOpenCitation = { cit ->
                                if (onOpenCitation != null) onOpenCitation(cit)
                                else runCatching { uriHandler.openUri(cit.url) }
                            },
                        )
                    }

                    if (showFooter) {
                        AssistantMessageFooter(
                            message = message,
                            cleanMarkdown = parsed.cleanMarkdown,
                            inkColor = inkColor,
                            isSpeaking = isSpeaking,
                            isGenerating = isGenerating,
                            showDeveloperMetrics = showDeveloperMetrics,
                            onCopyPlain = ::copyPlain,
                            onCopy = onCopy,
                            onToggleSpeak = onToggleSpeak,
                            onToggleSave = onToggleSave,
                            onRegenerate = onRegenerate,
                            onSwitchVersion = onSwitchVersion,
                            onOpenTurnDetails = { turnDetailsOpen = true },
                            onQuote = onQuote,
                            onRetryWithModel = onRetryWithModel,
                            onRequestDelete = { confirmDeleteDialog = true },
                        )
                    }
                }
            }
        }

        if (turnDetailsOpen) {
            AssistantTurnDetailsDialog(
                message = message,
                onDismiss = { turnDetailsOpen = false },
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
