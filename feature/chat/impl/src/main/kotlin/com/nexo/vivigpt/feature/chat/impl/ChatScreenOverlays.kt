package com.nexo.vivigpt.feature.chat.impl

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.runtime.Composable
import com.nexo.vivigpt.core.model.ChatMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
internal fun ChatScreenOverlays(
    state: ChatUiState,
    viewModel: ChatViewModel,
    context: Context,
    scope: CoroutineScope,
    snackbarHostState: androidx.compose.material3.SnackbarHostState,
    copiedText: String,
    isWideCanvasPane: Boolean,
    selectedUserMessage: ChatMessage?,
    onClearSelectedUserMessage: () -> Unit,
    viewingImage: Pair<String, String>?,
    onClearViewingImage: () -> Unit,
    speechReader: ViviSpeechReader,
    voiceBridge: ViviVoiceBridge,
    onNavigateToLocalModels: () -> Unit,
) {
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
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("ViviGPT", target.text))
                scope.launch { snackbarHostState.showSnackbar(copiedText) }
            },
            onQuote = { viewModel.onEvent(ChatUiEvent.SetQuoteSnippet(target.text.take(140))) },
            onRetry = { viewModel.onEvent(ChatUiEvent.RetryUserMessage(target)) },
            onEditInComposer = { viewModel.onEvent(ChatUiEvent.PrefillPrompt(target.text)) },
            onEditAndResend = { viewModel.onEvent(ChatUiEvent.OpenEditMessage(target)) },
            onDelete = { viewModel.onEvent(ChatUiEvent.DeleteMessage(target.id)) },
            onDismiss = onClearSelectedUserMessage,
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
            onDismiss = onClearViewingImage,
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

    if (state.canvas.isOpen && !isWideCanvasPane) {
        CanvasWorkspaceSheet(
            canvas = state.canvas,
            onEvent = viewModel::onEvent,
            onCopied = { scope.launch { snackbarHostState.showSnackbar(copiedText) } },
        )
    }

    if (state.arena.isOpen) {
        ChatArenaSheet(
            state = state,
            onEvent = viewModel::onEvent,
        )
    }

    state.researchPlan?.let { plan ->
        ResearchPlanDialog(
            plan = plan,
            onEvent = viewModel::onEvent,
        )
    }

    if (state.isBranchTreeOpen) {
        BranchTreeSheet(
            state = state,
            onEvent = viewModel::onEvent,
        )
    }

    if (state.realtimeVoice.isOpen) {
        RealtimeVoiceOverlay(
            voiceState = state.realtimeVoice,
            onInterruptOrToggleMute = {
                if (state.realtimeVoice.phase == RealtimeVoicePhase.SPEAKING) {
                    speechReader.stop()
                    viewModel.onEvent(ChatUiEvent.InterruptRealtimeVoiceTts)
                } else {
                    viewModel.onEvent(ChatUiEvent.ToggleRealtimeVoiceMute)
                }
            },
            onEndSession = {
                voiceBridge.halt()
                speechReader.stop()
                viewModel.onEvent(ChatUiEvent.SetRealtimeVoiceOpen(false))
            },
        )
    }
}
