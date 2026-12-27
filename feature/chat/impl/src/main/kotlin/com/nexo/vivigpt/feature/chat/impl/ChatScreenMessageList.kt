package com.nexo.vivigpt.feature.chat.impl

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nexo.vivigpt.core.common.stripFollowUpsBlock
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.model.ChatMessage
import com.nexo.vivigpt.core.model.MessageRole
import com.nexo.vivigpt.core.model.SearchDepth
import com.nexo.vivigpt.core.model.WebCitation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
internal fun ChatMessageListPane(
    state: ChatUiState,
    widePane: Boolean,
    findNeedle: String,
    listState: LazyListState,
    userScrollDetector: NestedScrollConnection,
    showJumpToBottom: Boolean,
    autoFollowBottom: Boolean,
    onSetAutoFollowBottom: (Boolean) -> Unit,
    viewModel: ChatViewModel,
    speechReader: ViviSpeechReader,
    scope: CoroutineScope,
    snackbarHostState: SnackbarHostState,
    copiedText: String,
    tsvCopiedText: String,
    savedText: String,
    onSelectUserMessage: (ChatMessage) -> Unit,
    onViewImage: (String, String) -> Unit,
    onNavigateToProviders: () -> Unit,
) {
    Row(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .then(if (widePane) Modifier.weight(0.54f).fillMaxHeight() else Modifier.fillMaxSize()),
            contentAlignment = Alignment.TopCenter,
        ) {
            if (state.messages.isEmpty()) {
                ViviChatEmptyState(
                    state = state,
                    onEvent = viewModel::onEvent,
                    onNavigateToProviders = onNavigateToProviders,
                )
            } else {
                val lastAssistantId = remember(state.messages) {
                    state.messages.lastOrNull { it.role != MessageRole.USER }?.id
                }
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 760.dp)
                        .nestedScroll(userScrollDetector)
                        .testTag("chat_messages_list"),
                    contentPadding = PaddingValues(top = 8.dp, bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    items(items = state.messages, key = { it.id }) { msg ->
                        val highlighted = findNeedle.isNotEmpty() && msg.text.contains(findNeedle, ignoreCase = true)
                        if (msg.role == MessageRole.USER) {
                            UserMessageRow(
                                message = msg,
                                highlighted = highlighted,
                                findQuery = findNeedle,
                                onLongPress = { onSelectUserMessage(msg) },
                                onOpenImage = onViewImage,
                                onUndoMemoryReceipt = { msgId, memId ->
                                    viewModel.onEvent(ChatUiEvent.UndoMemoryReceipt(msgId, memId))
                                },
                            )
                        } else {
                            AssistantMessageRow(
                                message = msg,
                                highlighted = highlighted,
                                isLatestAssistant = msg.id == lastAssistantId,
                                isSpeaking = state.speakingMessageId == msg.id,
                                isGenerating = state.isGenerating,
                                showDeveloperMetrics = state.settings.showDeveloperMetrics,
                                findQuery = findNeedle,
                                liveActivitySteps = if (msg.isStreaming) state.turnActivitySteps else emptyList(),
                                activeTurnStartedAtMs = state.activeTurnStartedAtMs,
                                onCopy = { scope.launch { snackbarHostState.showSnackbar(copiedText) } },
                                onCopyTsv = { scope.launch { snackbarHostState.showSnackbar(tsvCopiedText) } },
                                onToggleSpeak = { target ->
                                    if (state.speakingMessageId == target.id) {
                                        speechReader.stop()
                                    } else {
                                        viewModel.onEvent(ChatUiEvent.SetSpeakingMessage(target.id))
                                        speechReader.read(
                                            target.id,
                                            stripFollowUpsBlock(target.text),
                                            state.settings.ttsRate,
                                        )
                                    }
                                },
                                onToggleSave = { target ->
                                    viewModel.onEvent(ChatUiEvent.ToggleSaveAnswer(target))
                                    if (!target.isSaved) scope.launch { snackbarHostState.showSnackbar(savedText) }
                                },
                                onRegenerate = { id -> viewModel.onEvent(ChatUiEvent.RegenerateMessage(id)) },
                                onRetryWithModel = { id -> viewModel.onEvent(ChatUiEvent.OpenRetryWithModel(id)) },
                                onDeleteMessage = { id -> viewModel.onEvent(ChatUiEvent.DeleteMessage(id)) },
                                onSwitchVersion = { id, idx -> viewModel.onEvent(ChatUiEvent.SwitchAnswerVersion(id, idx)) },
                                onDigDeeper = { id ->
                                    viewModel.onEvent(ChatUiEvent.SetSearchDepth(SearchDepth.DEEP))
                                    viewModel.onEvent(ChatUiEvent.RegenerateMessage(id))
                                },
                                onQuote = { snippet -> viewModel.onEvent(ChatUiEvent.SetQuoteSnippet(snippet)) },
                                onSendFollowUp = { prompt -> viewModel.onEvent(ChatUiEvent.SendMessage(overrideText = prompt)) },
                                onOpenUrl = { url ->
                                    val domain = url.substringAfter("://", url).substringBefore('/')
                                    viewModel.onEvent(
                                        ChatUiEvent.SetPreviewCitation(
                                            WebCitation(title = domain, url = url, domain = domain),
                                        ),
                                    )
                                },
                                onOpenCitation = { citation -> viewModel.onEvent(ChatUiEvent.SetPreviewCitation(citation)) },
                                initialRichStateJson = state.richUiStatesByMessage[msg.id]?.get("__message__"),
                                onSaveRichUiState = { msgId, json ->
                                    viewModel.onEvent(ChatUiEvent.SaveRichUiState(msgId, json))
                                },
                                onPinBlock = { title, md ->
                                    viewModel.onEvent(ChatUiEvent.PinBlock(title, md))
                                },
                                onOpenCanvas = { lang, src ->
                                    viewModel.onEvent(ChatUiEvent.OpenCanvas(lang, src))
                                },
                                onOpenImage = onViewImage,
                            )
                        }
                    }
                }

                androidx.compose.animation.AnimatedVisibility(
                    visible = showJumpToBottom,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 16.dp, bottom = 12.dp),
                ) {
                    Box {
                        SmallFloatingActionButton(
                            onClick = {
                                onSetAutoFollowBottom(true)
                                scope.launch { listState.animateScrollToItem(state.messages.lastIndex) }
                            },
                            shape = CircleShape,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("jump_to_bottom_button"),
                        ) {
                            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = stringResource(R.string.nav_recent))
                        }
                        if (state.isGenerating && !autoFollowBottom) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .align(Alignment.TopEnd)
                                    .padding(1.dp)
                                    .background(MaterialTheme.colorScheme.primary, CircleShape),
                            )
                        }
                    }
                }
            }
        }

        if (widePane) {
            CanvasWorkspacePane(
                canvas = state.canvas,
                onEvent = viewModel::onEvent,
                onCopied = { scope.launch { snackbarHostState.showSnackbar(copiedText) } },
                modifier = Modifier
                    .weight(0.46f)
                    .fillMaxHeight()
                    .padding(start = 6.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
            )
        }
    }
}

internal suspend fun LazyListState.scrollToBottom(lastIndex: Int) {
    if (lastIndex < 0) return
    scrollToItem(lastIndex)
    val lastVisible = layoutInfo.visibleItemsInfo.firstOrNull { it.index == lastIndex } ?: return
    val overflow = (lastVisible.offset + lastVisible.size) - layoutInfo.viewportEndOffset
    if (overflow > 0) {
        scrollBy(overflow.toFloat())
    }
}

private val MarkdownLinkRegex = Regex("\\[([^]]+)]\\([^)]+\\)")
private val MarkdownHeadingRegex = Regex("(?m)^#{1,6}\\s+")
private val MarkdownBlockquoteRegex = Regex("(?m)^>\\s?")
private val MarkdownFenceRegex = Regex("```[^\\n]*")
private val MarkdownEmphasisRegex = Regex("[*_~`]+")

internal fun stripMarkdownForSearch(raw: String): String {
    if (raw.isEmpty()) return raw
    return raw
        .replace(MarkdownFenceRegex, "")
        .replace(MarkdownLinkRegex, "$1")
        .replace(MarkdownHeadingRegex, "")
        .replace(MarkdownBlockquoteRegex, "")
        .replace(MarkdownEmphasisRegex, "")
}
