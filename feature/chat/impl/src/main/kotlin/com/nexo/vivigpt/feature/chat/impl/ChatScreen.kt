package com.nexo.vivigpt.feature.chat.impl

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.components.ViviAmbientBackground
import com.nexo.vivigpt.core.designsystem.components.ViviSwipeSnackbarHost
import com.nexo.vivigpt.core.model.ChatMessage
import com.nexo.vivigpt.core.model.MessageRole
import com.nexo.vivigpt.core.model.SearchDepth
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
    val clipboard = LocalClipboardManager.current
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    var selectedUserMessage by remember { mutableStateOf<ChatMessage?>(null) }

    val copiedText = stringResource(R.string.msg_copied)
    val chatCopiedText = stringResource(R.string.quota_chat_copied)
    val savedText = stringResource(R.string.msg_saved_toast)
    val micDeniedText = stringResource(R.string.composer_mic_permission_denied)
    val speechUnavailableText = stringResource(R.string.composer_speech_unavailable)

    val speechReader = rememberViviSpeechReader(context = context) {
        viewModel.onEvent(ChatUiEvent.SetSpeakingMessage(null))
    }

    val voiceBridge = rememberViviVoiceBridge(
        context = context,
        onTranscript = { viewModel.onEvent(ChatUiEvent.ComposerTextChanged(it)) },
        onActiveChange = { viewModel.onEvent(ChatUiEvent.SetVoiceListening(it)) },
        onUnavailable = {
            scope.launch { snackbarHostState.showSnackbar(speechUnavailableText) }
        },
    )

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            voiceBridge.begin()
        } else {
            scope.launch { snackbarHostState.showSnackbar(micDeniedText) }
        }
    }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            val label = resolveUriLabel(context, uri, "image.jpg")
            viewModel.onEvent(ChatUiEvent.AddAttachmentName(label))
        }
    }

    val docPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            val label = resolveUriLabel(context, uri, "document")
            viewModel.onEvent(ChatUiEvent.AddAttachmentName(label))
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
    val matchCount by remember(state.messages, findNeedle) {
        derivedStateOf {
            if (findNeedle.isEmpty()) 0
            else state.messages.count { it.text.contains(findNeedle, ignoreCase = true) }
        }
    }

    val showJumpToBottom by remember {
        derivedStateOf {
            state.messages.isNotEmpty() && listState.canScrollForward
        }
    }

    val lastMessageTailLength = state.messages.lastOrNull()?.text?.length ?: 0
    LaunchedEffect(state.messages.size, lastMessageTailLength) {
        if (state.messages.isNotEmpty() && !listState.isScrollInProgress) {
            val targetIdx = state.messages.lastIndex
            if (state.isGenerating || listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index == targetIdx - 1) {
                listState.animateScrollToItem(targetIdx)
            }
        }
    }

    val onVoiceClick = {
        if (state.isListeningVoice) {
            voiceBridge.halt()
        } else {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO,
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                voiceBridge.begin()
            } else {
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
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
                            matchCount = matchCount,
                            onQueryChange = { viewModel.onEvent(ChatUiEvent.FindQueryChanged(it)) },
                            onClose = { viewModel.onEvent(ChatUiEvent.ToggleFindBar(false)) },
                        )
                    }
                }
            },
            bottomBar = {
                ChatComposerDock(
                    state = state,
                    onEvent = viewModel::onEvent,
                    onPickImage = {
                        imagePickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                        )
                    },
                    onPickDocument = {
                        docPickerLauncher.launch(arrayOf("*/*"))
                    },
                    onVoiceClick = onVoiceClick,
                )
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
                            .testTag("chat_messages_list"),
                        contentPadding = PaddingValues(top = 8.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        items(
                            items = state.messages,
                            key = { it.id },
                        ) { msg ->
                            val highlighted = findNeedle.isNotEmpty() &&
                                msg.text.contains(findNeedle, ignoreCase = true)
                            if (msg.role == MessageRole.USER) {
                                UserMessageRow(
                                    message = msg,
                                    highlighted = highlighted,
                                    onLongPress = { selectedUserMessage = msg },
                                )
                            } else {
                                AssistantMessageRow(
                                    message = msg,
                                    highlighted = highlighted,
                                    isLatestAssistant = msg.id == lastAssistantId,
                                    isSpeaking = state.speakingMessageId == msg.id,
                                    isGenerating = state.isGenerating,
                                    onCopy = {
                                        scope.launch { snackbarHostState.showSnackbar(copiedText) }
                                    },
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
                                        if (!target.isSaved) {
                                            scope.launch { snackbarHostState.showSnackbar(savedText) }
                                        }
                                    },
                                    onRegenerate = { id ->
                                        viewModel.onEvent(ChatUiEvent.RegenerateMessage(id))
                                    },
                                    onSwitchVersion = { id, idx ->
                                        viewModel.onEvent(ChatUiEvent.SwitchAnswerVersion(id, idx))
                                    },
                                    onDigDeeper = { id ->
                                        viewModel.onEvent(ChatUiEvent.SetSearchDepth(SearchDepth.DEEP))
                                        viewModel.onEvent(ChatUiEvent.RegenerateMessage(id))
                                    },
                                    onQuote = { snippet ->
                                        viewModel.onEvent(ChatUiEvent.SetQuoteSnippet(snippet))
                                    },
                                    onSendFollowUp = { prompt ->
                                        viewModel.onEvent(ChatUiEvent.SendMessage(overrideText = prompt))
                                    },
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
                        SmallFloatingActionButton(
                            onClick = {
                                scope.launch {
                                    listState.animateScrollToItem(state.messages.lastIndex)
                                }
                            },
                            shape = CircleShape,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("jump_to_bottom_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.KeyboardArrowDown,
                                contentDescription = stringResource(R.string.nav_recent),
                            )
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
            onSelectModel = { provider, modelId ->
                viewModel.onEvent(ChatUiEvent.SelectModel(provider, modelId))
            },
            onManageLocalModels = onNavigateToLocalModels,
        )
    }

    if (state.isSideQuestionOpen) {
        SideQuestionSheet(
            state = state,
            onEvent = viewModel::onEvent,
            onCopied = {
                scope.launch { snackbarHostState.showSnackbar(copiedText) }
            },
        )
    }

    if (state.isPromptImproveOpen) {
        PromptImproveSheet(
            state = state,
            onEvent = viewModel::onEvent,
        )
    }

    if (state.isQuotaSheetOpen) {
        SessionQuotaSheet(
            state = state,
            onDismiss = { viewModel.onEvent(ChatUiEvent.SetQuotaSheetOpen(false)) },
            onToggleSmartQuota = { enabled ->
                viewModel.onEvent(ChatUiEvent.ToggleSmartQuotaMode(enabled))
            },
            onCompactNow = {
                viewModel.onEvent(ChatUiEvent.CompactContextNow)
            },
        )
    }

    selectedUserMessage?.let { target ->
        UserMessageOptionsSheet(
            text = target.text,
            onCopy = {
                clipboard.setText(AnnotatedString(target.text))
                scope.launch { snackbarHostState.showSnackbar(copiedText) }
            },
            onQuote = {
                viewModel.onEvent(ChatUiEvent.SetQuoteSnippet(target.text.take(140)))
            },
            onEditInComposer = {
                viewModel.onEvent(ChatUiEvent.PrefillPrompt(target.text))
            },
            onDismiss = { selectedUserMessage = null },
        )
    }
}
