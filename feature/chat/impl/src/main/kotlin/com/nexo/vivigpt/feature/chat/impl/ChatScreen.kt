package com.nexo.vivigpt.feature.chat.impl

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.components.ViviAmbientBackground
import com.nexo.vivigpt.core.designsystem.components.ViviSwipeSnackbarHost
import com.nexo.vivigpt.core.model.ChatMessage
import com.nexo.vivigpt.core.model.MessageRole
import com.nexo.vivigpt.core.model.VoiceEngine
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

    val currentRealtimeVoice by rememberUpdatedState(state.realtimeVoice)
    var wasRealtimeOpen by remember { mutableStateOf(false) }

    val groqRecorder = rememberGroqAudioRecorder(context = context)
    val speechReader = rememberViviSpeechReader(context = context) {
        viewModel.onEvent(ChatUiEvent.SetSpeakingMessage(null))
        if (currentRealtimeVoice.isOpen && currentRealtimeVoice.phase == RealtimeVoicePhase.SPEAKING) {
            viewModel.onEvent(ChatUiEvent.InterruptRealtimeVoiceTts)
        }
    }
    val voiceBridge = rememberViviVoiceBridge(
        context = context,
        onTranscript = { text ->
            if (currentRealtimeVoice.isOpen) {
                viewModel.onEvent(ChatUiEvent.UpdateRealtimeVoiceTranscript(text, isFinal = false))
            } else {
                viewModel.onEvent(ChatUiEvent.ComposerTextChanged(text))
            }
        },
        onActiveChange = { active ->
            if (!currentRealtimeVoice.isOpen) {
                viewModel.onEvent(ChatUiEvent.SetVoiceListening(active, locked = active))
            }
        },
        onUnavailable = {
            scope.launch { snackbarHostState.showSnackbar(speechUnavailableText) }
        },
        onRmsNormalized = { rms ->
            voiceAmplitude = rms
            if (currentRealtimeVoice.isOpen) {
                viewModel.onEvent(ChatUiEvent.UpdateRealtimeVoiceAmplitude(rms))
            }
        },
    )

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
        if (granted) {
            if (currentRealtimeVoice.isOpen) {
                if (currentRealtimeVoice.phase == RealtimeVoicePhase.LISTENING && !currentRealtimeVoice.isMuted) {
                    voiceBridge.begin()
                }
            } else {
                startVoiceCapture(locked = pendingVoiceLocked)
            }
        } else {
            if (currentRealtimeVoice.isOpen) {
                viewModel.onEvent(ChatUiEvent.SetRealtimeVoiceOpen(false))
            }
            scope.launch { snackbarHostState.showSnackbar(micDeniedText) }
        }
    }

    LaunchedEffect(
        state.realtimeVoice.isOpen,
        state.realtimeVoice.phase,
        state.realtimeVoice.isMuted,
    ) {
        val rt = state.realtimeVoice
        if (rt.isOpen) {
            wasRealtimeOpen = true
            if (rt.phase == RealtimeVoicePhase.LISTENING && !rt.isMuted) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO,
                ) == PackageManager.PERMISSION_GRANTED
                if (granted) {
                    voiceBridge.begin()
                } else {
                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            } else {
                voiceBridge.halt()
            }
        } else if (wasRealtimeOpen) {
            wasRealtimeOpen = false
            voiceBridge.halt()
            speechReader.stop()
        }
    }

    LaunchedEffect(
        state.realtimeVoice.isOpen,
        state.realtimeVoice.phase,
        state.realtimeVoice.liveTranscript,
    ) {
        val rt = state.realtimeVoice
        if (rt.isOpen && rt.phase == RealtimeVoicePhase.LISTENING && rt.liveTranscript.isNotBlank()) {
            kotlinx.coroutines.delay(1350L)
            voiceBridge.halt()
            viewModel.onEvent(ChatUiEvent.SendRealtimeVoiceTurn(rt.liveTranscript))
        }
    }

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

    val isScrolled by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 12 }
    }
    var isWideCanvasPane by remember { mutableStateOf(false) }

    ViviAmbientBackground {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0),
            snackbarHost = { ViviSwipeSnackbarHost(snackbarHostState) },
            topBar = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    ViviChatHeader(
                        state = state,
                        isScrolled = isScrolled,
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
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
            ) {
                val widePane = maxWidth >= 840.dp && state.canvas.isOpen
                LaunchedEffect(widePane) { isWideCanvasPane = widePane }

                ChatMessageListPane(
                    state = state,
                    widePane = widePane,
                    findNeedle = findNeedle,
                    listState = listState,
                    userScrollDetector = userScrollDetector,
                    showJumpToBottom = showJumpToBottom,
                    autoFollowBottom = autoFollowBottom,
                    onSetAutoFollowBottom = { autoFollowBottom = it },
                    viewModel = viewModel,
                    speechReader = speechReader,
                    scope = scope,
                    snackbarHostState = snackbarHostState,
                    copiedText = copiedText,
                    tsvCopiedText = tsvCopiedText,
                    savedText = savedText,
                    onSelectUserMessage = { selectedUserMessage = it },
                    onViewImage = { path, name -> viewingImage = path to name },
                    onNavigateToProviders = onNavigateToProviders,
                )
            }
        }
    }

    ChatScreenOverlays(
        state = state,
        viewModel = viewModel,
        context = context,
        scope = scope,
        snackbarHostState = snackbarHostState,
        copiedText = copiedText,
        isWideCanvasPane = isWideCanvasPane,
        selectedUserMessage = selectedUserMessage,
        onClearSelectedUserMessage = { selectedUserMessage = null },
        viewingImage = viewingImage,
        onClearViewingImage = { viewingImage = null },
        speechReader = speechReader,
        voiceBridge = voiceBridge,
        onNavigateToLocalModels = onNavigateToLocalModels,
    )
}

