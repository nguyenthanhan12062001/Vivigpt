package com.nexo.vivigpt.feature.chat.impl

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.components.ViviAmbientBackground
import com.nexo.vivigpt.core.designsystem.components.ViviSwipeSnackbarHost
import com.nexo.vivigpt.core.model.ChatMessage
import com.nexo.vivigpt.core.model.MessageRole
import com.nexo.vivigpt.core.model.SearchDepth
import com.nexo.vivigpt.core.model.VoiceEngine
import com.nexo.vivigpt.core.model.WebCitation
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

@Composable
fun ChatScreen(
    viewModel: ChatViewModel,
    onOpenDrawer: () -> Unit,
    onNavigateToLocalModels: () -> Unit,
    onNavigateToProviders: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    var selectedUserMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var viewingImage by remember { mutableStateOf<Pair<String, String>?>(null) }

    val copiedText = stringResource(R.string.msg_copied)
    val tsvCopiedText = stringResource(R.string.chat_tsv_copied)
    val savedText = stringResource(R.string.msg_saved_toast)
    val micDeniedText = stringResource(R.string.composer_mic_permission_denied)
    val speechUnavailableText = stringResource(R.string.composer_speech_unavailable)
    val groqMissingKeyText = stringResource(R.string.voice_groq_missing_key)
    val groqTranscribingText = stringResource(R.string.voice_groq_transcribing)
    val groqFailedTemplate = stringResource(R.string.voice_groq_failed)
    val attachmentFailedTemplate = stringResource(R.string.attachment_load_failed)

    var voiceAmplitude by remember { mutableFloatStateOf(0f) }
    var pendingVoiceLocked by remember { mutableStateOf(true) }

    val groqRecorder = rememberGroqAudioRecorder(context = context)
    val speechReader = rememberViviSpeechReader(context = context) {
        viewModel.onEvent(ChatUiEvent.SetSpeakingMessage(null))
    }
    val voiceBridge = rememberViviVoiceBridge(
        context = context,
        onTranscript = { viewModel.onEvent(ChatUiEvent.ComposerTextChanged(it)) },
        onActiveChange = { active -> viewModel.onEvent(ChatUiEvent.SetVoiceListening(active, locked = active)) },
        onUnavailable = {
            scope.launch { snackbarHostState.showSnackbar(speechUnavailableText) }
        },
        onRmsNormalized = { rms -> voiceAmplitude = rms },
    )

    LaunchedEffect(state.isListeningVoice, state.settings.voiceEngine) {
        if (!state.isListeningVoice) {
            voiceAmplitude = 0f
        } else if (state.settings.voiceEngine == VoiceEngine.GROQ_WHISPER) {
            while (state.isListeningVoice) {
                voiceAmplitude = groqRecorder.amplitudeNormalized()
                kotlinx.coroutines.delay(75L)
            }
        }
    }

    fun startVoiceCapture(locked: Boolean) {
        if (state.settings.voiceEngine == VoiceEngine.GROQ_WHISPER) {
            if (state.settings.groqApiKey.isBlank()) {
                scope.launch { snackbarHostState.showSnackbar(groqMissingKeyText) }
                return
            }
            groqRecorder.start().onSuccess {
                viewModel.onEvent(ChatUiEvent.SetVoiceListening(true, locked = locked))
            }.onFailure { err ->
                scope.launch { snackbarHostState.showSnackbar(String.format(groqFailedTemplate, err.message ?: "mic error")) }
            }
        } else {
            voiceBridge.begin()
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) startVoiceCapture(locked = pendingVoiceLocked)
        else scope.launch { snackbarHostState.showSnackbar(micDeniedText) }
    }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                AttachmentLoader.loadImage(context, uri).fold(
                    onSuccess = { viewModel.onEvent(ChatUiEvent.AddPendingAttachment(it)) },
                    onFailure = { err ->
                        snackbarHostState.showSnackbar(String.format(attachmentFailedTemplate, err.message ?: "image"))
                    },
                )
            }
        }
    }

    val docPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                AttachmentLoader.loadDocument(context, uri).fold(
                    onSuccess = { viewModel.onEvent(ChatUiEvent.AddPendingAttachment(it)) },
                    onFailure = { err ->
                        snackbarHostState.showSnackbar(String.format(attachmentFailedTemplate, err.message ?: "document"))
                    },
                )
            }
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is ChatEffect.ShowMessage -> snackbarHostState.showSnackbar(effect.message)
                is ChatEffect.SpeakText -> {
                    viewModel.onEvent(ChatUiEvent.SetSpeakingMessage(effect.messageId))
                    speechReader.read(effect.messageId, effect.text, effect.rate)
                }
                ChatEffect.StopSpeaking -> {
                    speechReader.stop()
                    viewModel.onEvent(ChatUiEvent.SetSpeakingMessage(null))
                }
                ChatEffect.NavigateToLocalModels -> onNavigateToLocalModels()
                ChatEffect.NavigateToProviders -> onNavigateToProviders()
            }
        }
    }

    val findNeedle = state.findQuery.trim()
    val matchedMessageIndices by remember(state.messages, findNeedle) {
        derivedStateOf {
            if (findNeedle.isEmpty()) emptyList()
            else state.messages.indices.filter {
                stripMarkdownForSearch(state.messages[it].text).contains(findNeedle, ignoreCase = true)
            }
        }
    }

    LaunchedEffect(findNeedle, state.findMatchIndex, matchedMessageIndices) {
        val targetListIndex = matchedMessageIndices.getOrNull(state.findMatchIndex)
        if (targetListIndex != null) {
            listState.animateScrollToItem(targetListIndex)
        }
    }

    val showJumpToBottom by remember {
        derivedStateOf { state.messages.isNotEmpty() && listState.canScrollForward }
    }

    var autoFollowBottom by remember { mutableStateOf(true) }
    val userScrollDetector = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y > 0f) {
                    autoFollowBottom = false
                }
                return Offset.Zero
            }
        }
    }

    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress to listState.canScrollForward }
            .distinctUntilChanged()
            .collect { (scrolling, canScrollForward) ->
                if (!scrolling && !canScrollForward) autoFollowBottom = true
            }
    }

    LaunchedEffect(state.messages.size) {
        if (state.messages.isNotEmpty()) {
            if (state.messages.lastOrNull()?.role == MessageRole.USER) autoFollowBottom = true
            if (autoFollowBottom && !listState.isScrollInProgress) {
                listState.scrollToBottom(state.messages.lastIndex)
            }
        }
    }

    val lastMessageTailLength = state.messages.lastOrNull()?.text?.length ?: 0
    LaunchedEffect(lastMessageTailLength) {
        if (state.isGenerating && autoFollowBottom && !listState.isScrollInProgress && state.messages.isNotEmpty()) {
            listState.scrollToBottom(state.messages.lastIndex)
        }
    }

    val finishVoiceCapture: () -> Unit = {
        if (state.isListeningVoice) {
            if (state.settings.voiceEngine == VoiceEngine.GROQ_WHISPER) {
                viewModel.onEvent(ChatUiEvent.SetVoiceListening(false))
                val audioFile = groqRecorder.stop()
                if (audioFile != null) {
                    scope.launch {
                        snackbarHostState.showSnackbar(groqTranscribingText)
                        val lang = java.util.Locale.getDefault().language
                        com.nexo.vivigpt.core.llm.GroqWhisperClient.transcribe(
                            apiKey = state.settings.groqApiKey,
                            audioFile = audioFile,
                            languageHint = lang,
                        ).fold(
                            onSuccess = { text -> viewModel.onEvent(ChatUiEvent.ComposerTextChanged(text)) },
                            onFailure = { err ->
                                snackbarHostState.showSnackbar(String.format(groqFailedTemplate, err.message ?: "error"))
                            },
                        )
                        runCatching { audioFile.delete() }
                    }
                }
            } else {
                voiceBridge.halt()
                viewModel.onEvent(ChatUiEvent.SetVoiceListening(false))
            }
        }
    }

    val triggerVoiceCapture: (Boolean) -> Unit = { locked ->
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            startVoiceCapture(locked = locked)
        } else {
            pendingVoiceLocked = locked
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val onTapVoice: () -> Unit = {
        if (state.isListeningVoice) {
            finishVoiceCapture()
        } else {
            triggerVoiceCapture(true)
        }
    }

    val onStartVoiceHold: () -> Unit = {
        if (!state.isListeningVoice) {
            triggerVoiceCapture(false)
        }
    }

    val onCancelVoice: () -> Unit = {
        viewModel.onEvent(ChatUiEvent.SetVoiceListening(false))
        if (state.settings.voiceEngine == VoiceEngine.GROQ_WHISPER) {
            groqRecorder.stop()?.let { runCatching { it.delete() } }
        } else {
            voiceBridge.halt()
        }
    }

    ViviAmbientBackground {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0),
            snackbarHost = { ViviSwipeSnackbarHost(snackbarHostState) },
            topBar = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    ViviChatHeader(
                        state = state,
                        onOpenDrawer = onOpenDrawer,
                        onEvent = viewModel::onEvent,
                    )
                    AnimatedVisibility(visible = state.isFindBarOpen) {
                        FindInChatBar(
                            query = state.findQuery,
                            matchCount = matchedMessageIndices.size,
                            activeMatchIndex = state.findMatchIndex,
                            onQueryChange = { viewModel.onEvent(ChatUiEvent.FindQueryChanged(it)) },
                            onPrevMatch = { viewModel.onEvent(ChatUiEvent.NavigateFindMatch(-1)) },
                            onNextMatch = { viewModel.onEvent(ChatUiEvent.NavigateFindMatch(1)) },
                            onClose = { viewModel.onEvent(ChatUiEvent.ToggleFindBar(false)) },
                        )
                    }
                    if (state.compactionSummary.isNotBlank()) {
                        CompactionBanner(onClick = { viewModel.onEvent(ChatUiEvent.ToggleContextDialog(true)) })
                    }
                }
            },
            bottomBar = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    FloatingTaskDock(
                        sessionKey = state.sessionId,
                        todos = state.todos,
                        onToggleTodo = { viewModel.onEvent(ChatUiEvent.ToggleTodoStatus(it)) },
                        onDismissAll = { viewModel.onEvent(ChatUiEvent.ClearTodos) },
                    )
                    ChatComposerDock(
                        state = state,
                        onEvent = viewModel::onEvent,
                        onPickImage = {
                            imagePickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        onPickDocument = { docPickerLauncher.launch(arrayOf("*/*")) },
                        onPasteImageUri = { uri ->
                            scope.launch {
                                AttachmentLoader.loadImage(context, uri).fold(
                                    onSuccess = { viewModel.onEvent(ChatUiEvent.AddPendingAttachment(it)) },
                                    onFailure = { err ->
                                        snackbarHostState.showSnackbar(String.format(attachmentFailedTemplate, err.message ?: "image"))
                                    },
                                )
                            }
                        },
                        onTapVoice = onTapVoice,
                        onStartVoiceHold = onStartVoiceHold,
                        onFinishVoice = finishVoiceCapture,
                        onCancelVoice = onCancelVoice,
                        voiceAmplitude = voiceAmplitude,
                    )
                }
            },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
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
                            .widthIn(max = 820.dp)
                            .nestedScroll(userScrollDetector)
                            .testTag("chat_messages_list"),
                        contentPadding = PaddingValues(top = 8.dp, bottom = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        items(items = state.messages, key = { it.id }) { msg ->
                            val highlighted = findNeedle.isNotEmpty() && msg.text.contains(findNeedle, ignoreCase = true)
                            if (msg.role == MessageRole.USER) {
                                UserMessageRow(
                                    message = msg,
                                    highlighted = highlighted,
                                    findQuery = findNeedle,
                                    onLongPress = { selectedUserMessage = msg },
                                    onOpenImage = { path, name -> viewingImage = path to name },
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
                                                com.nexo.vivigpt.core.common.stripFollowUpsBlock(target.text),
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
                                    autoFollowBottom = true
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
        }
    }

    if (state.isModelPickerOpen) {
        ModelPickerSheet(
            state = state,
            onDismiss = { viewModel.onEvent(ChatUiEvent.SetModelPickerOpen(false)) },
            onSelectModel = { provider, modelId -> viewModel.onEvent(ChatUiEvent.SelectModel(provider, modelId)) },
            onEvent = viewModel::onEvent,
            onManageLocalModels = onNavigateToLocalModels,
        )
    }

    if (state.isSideQuestionOpen) {
        SideQuestionSheet(
            state = state,
            onEvent = viewModel::onEvent,
            onCopied = { scope.launch { snackbarHostState.showSnackbar(copiedText) } },
        )
    }

    if (state.isPromptImproveOpen) {
        PromptImproveSheet(state = state, onEvent = viewModel::onEvent)
    }

    selectedUserMessage?.let { target ->
        UserMessageOptionsSheet(
            text = target.text,
            isGenerating = state.isGenerating,
            onCopy = {
                val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                cm.setPrimaryClip(android.content.ClipData.newPlainText("ViviGpt", target.text))
                scope.launch { snackbarHostState.showSnackbar(copiedText) }
            },
            onQuote = { viewModel.onEvent(ChatUiEvent.SetQuoteSnippet(target.text.take(140))) },
            onRetry = { viewModel.onEvent(ChatUiEvent.RetryUserMessage(target)) },
            onEditInComposer = { viewModel.onEvent(ChatUiEvent.PrefillPrompt(target.text)) },
            onEditAndResend = { viewModel.onEvent(ChatUiEvent.OpenEditMessage(target)) },
            onDelete = { viewModel.onEvent(ChatUiEvent.DeleteMessage(target.id)) },
            onDismiss = { selectedUserMessage = null },
        )
    }

    state.editingMessage?.let { target ->
        EditMessageSheet(
            message = target,
            onDismiss = { viewModel.onEvent(ChatUiEvent.DismissEditMessage) },
            onSubmit = { edited, keepAtt ->
                viewModel.onEvent(ChatUiEvent.SubmitEditedMessage(edited, keepAtt))
            },
        )
    }

    if (state.retryTargetMessageId != null) {
        ChatRetryDialog(
            state = state,
            onDismiss = { viewModel.onEvent(ChatUiEvent.DismissRetryWithModel) },
            onRetryWith = { provider, modelId ->
                viewModel.onEvent(ChatUiEvent.ExecuteRetryWithModel(provider, modelId))
            },
        )
    }

    state.harnessLimitDialog?.let { info ->
        HarnessFreeLimitDialog(
            info = info,
            onDismiss = { viewModel.onEvent(ChatUiEvent.DismissHarnessLimit) },
            onSwitchModel = { viewModel.onEvent(ChatUiEvent.SetModelPickerOpen(true)) },
        )
    }

    if (state.isAgentsSheetOpen) {
        ChatAgentsSheet(state = state, onEvent = viewModel::onEvent)
    }

    if (state.isSourcesLibraryOpen) {
        ChatSourcesLibrarySheet(
            citations = state.allSessionCitations,
            onOpenCitation = { citation -> viewModel.onEvent(ChatUiEvent.SetPreviewCitation(citation)) },
            onDismiss = { viewModel.onEvent(ChatUiEvent.SetSourcesLibraryOpen(false)) },
        )
    }

    if (state.isPersonalizationDialogOpen) {
        PersonalizationPickerDialog(
            selectedId = state.settings.personalizationId,
            onSelect = { presetId -> viewModel.onEvent(ChatUiEvent.SetPersonalization(presetId)) },
            onDismiss = { viewModel.onEvent(ChatUiEvent.SetPersonalizationOpen(false)) },
        )
    }

    viewingImage?.let { (imagePath, imageTitle) ->
        FullscreenImageViewerDialog(
            imagePath = imagePath,
            title = imageTitle,
            onDismiss = { viewingImage = null },
            onShowMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
        )
    }

    state.previewCitation?.let { citation ->
        WebPreviewSheet(
            citation = citation,
            fetchPage = { url -> viewModel.fetchPreviewPage(url) },
            onDismiss = { viewModel.onEvent(ChatUiEvent.SetPreviewCitation(null)) },
        )
    }

    if (state.isContextDialogOpen) {
        ContextPanelSheet(
            state = state,
            onCompactNow = { viewModel.onEvent(ChatUiEvent.CompactCurrentSession) },
            onSelectAutoCompact = { tokens ->
                viewModel.onEvent(ChatUiEvent.SendMessage(overrideText = "/autocompact $tokens"))
            },
            onDismiss = { viewModel.onEvent(ChatUiEvent.ToggleContextDialog(false)) },
        )
    }
}

private suspend fun LazyListState.scrollToBottom(lastIndex: Int) {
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

private fun stripMarkdownForSearch(raw: String): String {
    if (raw.isEmpty()) return raw
    return raw
        .replace(MarkdownFenceRegex, "")
        .replace(MarkdownLinkRegex, "$1")
        .replace(MarkdownHeadingRegex, "")
        .replace(MarkdownBlockquoteRegex, "")
        .replace(MarkdownEmphasisRegex, "")
}
