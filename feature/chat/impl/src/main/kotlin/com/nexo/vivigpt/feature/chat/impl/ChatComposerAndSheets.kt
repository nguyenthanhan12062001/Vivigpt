package com.nexo.vivigpt.feature.chat.impl

import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.content.MediaType
import androidx.compose.foundation.content.ReceiveContentListener
import androidx.compose.foundation.content.contentReceiver
import androidx.compose.foundation.content.hasMediaType
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.theme.LocalViviGlass
import com.nexo.vivigpt.core.model.SearchDepth
import com.nexo.vivigpt.core.model.SteeringMode
import com.nexo.vivigpt.core.model.ThinkingLevelOption
import kotlinx.coroutines.delay

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ChatComposerDock(
    state: ChatUiState,
    onEvent: (ChatUiEvent) -> Unit,
    onPickImage: () -> Unit,
    onPickDocument: () -> Unit,
    onPasteImageUri: (Uri) -> Unit = {},
    onTapVoice: () -> Unit,
    onStartVoiceHold: () -> Unit = onTapVoice,
    onFinishVoice: () -> Unit = onTapVoice,
    onCancelVoice: () -> Unit = {},
    voiceAmplitude: Float = 0f,
) {
    val scheme = MaterialTheme.colorScheme
    val glass = LocalViviGlass.current
    val density = LocalDensity.current

    var focused by remember { mutableStateOf(false) }
    var settledText by remember { mutableStateOf(state.composerText) }
    var dragX by remember { mutableFloatStateOf(0f) }
    var dragY by remember { mutableFloatStateOf(0f) }
    var cancelArmed by remember { mutableStateOf(false) }
    var webMenuOpen by remember { mutableStateOf(false) }
    var thinkMenuOpen by remember { mutableStateOf(false) }

    LaunchedEffect(state.composerText) {
        delay(650L)
        settledText = state.composerText
    }
    val typingPaused = settledText == state.composerText
    val canShowImprove = state.composerText.trim().length >= 15 &&
        !state.isGenerating &&
        !state.composerText.trimStart().startsWith("/")
    val improveShown by animateFloatAsState(
        targetValue = if (typingPaused && canShowImprove) 1f else 0f,
        animationSpec = if (typingPaused && canShowImprove) {
            spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow)
        } else {
            tween(120)
        },
        label = "improveShown",
    )

    val lockDistancePx = with(density) { ComposerLockDistance.toPx() }
    val lockProgress = (-dragY / lockDistancePx).coerceIn(0f, 1f)

    val hasAttachments = state.pendingAttachments.isNotEmpty() || state.attachedFileNames.isNotEmpty()
    val hasDraft = state.composerText.isNotBlank() || hasAttachments
    val canSend = hasDraft
    val showQueueSend = state.isGenerating && canSend
    val showStopOnly = state.isGenerating && !canSend
    val isVoiceActive = state.isListeningVoice
    val isVoiceLocked = isVoiceActive && state.isVoiceLocked

    val receiveContentListener = remember {
        ReceiveContentListener { transferableContent ->
            if (!transferableContent.hasMediaType(MediaType.Image)) {
                return@ReceiveContentListener transferableContent
            }
            val clipData = transferableContent.clipEntry.clipData
            var handled = false
            for (i in 0 until clipData.itemCount) {
                val uri = clipData.getItemAt(i).uri
                if (uri != null) {
                    onPasteImageUri(uri)
                    handled = true
                }
            }
            if (handled) null else transferableContent
        }
    }

    val voiceTransition = updateTransition(targetState = isVoiceLocked, label = "voiceSlot")
    val voiceSlotWidth by voiceTransition.animateDp(
        transitionSpec = { spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow) },
        label = "voiceSlotWidth",
    ) { collapsed -> if (collapsed) 0.dp else 48.dp }

    val expanded = focused && !isVoiceActive
    val outerHorizontalPadding by animateDpAsState(
        targetValue = if (expanded) 10.dp else 14.dp,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
        label = "composerInset",
    )
    val pillCorner by animateDpAsState(
        targetValue = if (isVoiceActive) 28.dp else 26.dp,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
        label = "composerCorner",
    )
    val pillElevation by animateDpAsState(
        targetValue = if (expanded) 3.dp else 0.dp,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMedium),
        label = "composerElevation",
    )
    val outlineColor by animateColorAsState(
        targetValue = when {
            isVoiceActive && cancelArmed -> scheme.error.copy(alpha = 0.70f)
            isVoiceActive -> scheme.primary.copy(alpha = 0.55f)
            expanded -> scheme.primary.copy(alpha = 0.45f)
            else -> glass.glassBorder
        },
        animationSpec = tween(180),
        label = "composerOutline",
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))
            .padding(top = 2.dp, bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (state.queuedEntries.isNotEmpty()) {
            Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)) {
                MessageQueueCard(
                    queuedEntries = state.queuedEntries,
                    steeringMode = state.settings.steeringMode,
                    isGenerating = state.isGenerating,
                    onToggleSteeringMode = {
                        val next = if (state.settings.steeringMode == SteeringMode.AH_AUTO) {
                            SteeringMode.AFTER_TASK
                        } else {
                            SteeringMode.AH_AUTO
                        }
                        onEvent(ChatUiEvent.SetSteeringMode(next))
                    },
                    onSendNow = { onEvent(ChatUiEvent.SendNowQueued(it)) },
                    onEdit = { onEvent(ChatUiEvent.EditQueuedEntry(it)) },
                    onReorder = { id, delta -> onEvent(ChatUiEvent.ReorderQueueEntry(id, delta)) },
                    onRemove = { onEvent(ChatUiEvent.RemoveQueuedPrompt(it)) },
                    onClear = { onEvent(ChatUiEvent.ClearQueue) },
                )
            }
        }

        ChatRunTipHost(
            isGenerating = state.isGenerating,
            settings = state.settings,
        )

        val showSlashMenu = state.composerText.let { raw ->
            val lastToken = raw.substringAfterLast(' ').substringAfterLast('\n')
            (raw.startsWith("/") && !raw.contains(' ')) || lastToken.startsWith("/")
        }
        if (showSlashMenu) {
            Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)) {
                ComposerSlashMenu(
                    rawInput = state.composerText,
                    onSelect = { cmd ->
                        when (cmd) {
                            QuickSlashCommand.BTW -> {
                                onEvent(ChatUiEvent.ComposerTextChanged(""))
                                onEvent(ChatUiEvent.SetSideQuestionOpen(true))
                            }
                            QuickSlashCommand.DEEP -> {
                                onEvent(ChatUiEvent.ComposerTextChanged(""))
                                onEvent(ChatUiEvent.SetSearchDepth(SearchDepth.DEEP))
                            }
                            QuickSlashCommand.PLAN -> onEvent(ChatUiEvent.ComposerTextChanged("/plan "))
                            QuickSlashCommand.GOAL -> onEvent(ChatUiEvent.ComposerTextChanged("/goal "))
                            QuickSlashCommand.REMIND -> onEvent(ChatUiEvent.ComposerTextChanged("/remind "))
                            QuickSlashCommand.ALARM -> onEvent(ChatUiEvent.ComposerTextChanged("/alarm "))
                            QuickSlashCommand.TIMER -> onEvent(ChatUiEvent.ComposerTextChanged("/timer "))
                            QuickSlashCommand.RECALL -> onEvent(ChatUiEvent.ComposerTextChanged("/recall "))
                            QuickSlashCommand.TOOLS -> {
                                onEvent(ChatUiEvent.ComposerTextChanged(""))
                                onEvent(ChatUiEvent.SendMessage("/tools"))
                            }
                            QuickSlashCommand.IMPROVE -> {
                                onEvent(ChatUiEvent.ComposerTextChanged(""))
                                onEvent(ChatUiEvent.RequestImprovePrompt)
                            }
                            QuickSlashCommand.COMPACT -> {
                                onEvent(ChatUiEvent.ComposerTextChanged(""))
                                onEvent(ChatUiEvent.CompactCurrentSession)
                            }
                            QuickSlashCommand.AUTOCOMPACT -> onEvent(ChatUiEvent.ComposerTextChanged("/autocompact 24000"))
                            QuickSlashCommand.CONTEXT, QuickSlashCommand.COST -> {
                                onEvent(ChatUiEvent.ComposerTextChanged(""))
                                onEvent(ChatUiEvent.ToggleContextDialog(true))
                            }
                            QuickSlashCommand.MODELS -> {
                                onEvent(ChatUiEvent.ComposerTextChanged(""))
                                onEvent(ChatUiEvent.SetModelPickerOpen(true))
                            }
                            QuickSlashCommand.AGENTS -> {
                                onEvent(ChatUiEvent.ComposerTextChanged(""))
                                onEvent(ChatUiEvent.SetAgentsSheetOpen(true))
                            }
                            QuickSlashCommand.ENV -> {
                                onEvent(ChatUiEvent.ComposerTextChanged(""))
                                onEvent(ChatUiEvent.SendMessage("/env"))
                            }
                            QuickSlashCommand.DOCTOR -> {
                                onEvent(ChatUiEvent.ComposerTextChanged(""))
                                onEvent(ChatUiEvent.SendMessage("/doctor"))
                            }
                            QuickSlashCommand.ARENA -> {
                                onEvent(ChatUiEvent.ComposerTextChanged(""))
                                onEvent(ChatUiEvent.OpenArena())
                            }
                            QuickSlashCommand.IMAGINE -> {
                                onEvent(ChatUiEvent.ComposerTextChanged("/imagine "))
                            }
                            QuickSlashCommand.VOICE -> {
                                onEvent(ChatUiEvent.ComposerTextChanged(""))
                                onEvent(ChatUiEvent.SetRealtimeVoiceOpen(true))
                            }
                            QuickSlashCommand.CLEAR -> {
                                onEvent(ChatUiEvent.ComposerTextChanged(""))
                                onEvent(ChatUiEvent.ClearCurrentSession)
                            }
                        }
                    },
                )
            }
        }

        if (state.showOfflineWebSearchToggle) {
            val enabled = state.settings.offlineWebSearchToggleInChat
            Surface(
                shape = RoundedCornerShape(50),
                color = glass.glassSurfaceElevated,
                border = BorderStroke(0.5.dp, glass.glassBorder),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(50))
                    .clickable { onEvent(ChatUiEvent.ToggleOfflineWebSearch(!enabled)) }
                    .testTag("offline_web_search_toggle"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Public,
                        contentDescription = null,
                        tint = if (enabled) scheme.primary else scheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "${stringResource(R.string.composer_offline_web_search)}: ${
                            stringResource(if (enabled) R.string.composer_on else R.string.composer_off)
                        }",
                        style = MaterialTheme.typography.labelLarge,
                        color = scheme.onSurface,
                    )
                    Switch(
                        checked = enabled,
                        onCheckedChange = { onEvent(ChatUiEvent.ToggleOfflineWebSearch(it)) },
                    )
                }
            }
        }

        val pillShape = RoundedCornerShape(pillCorner)
        val pillFill = if (isVoiceActive) scheme.surfaceContainerHigh else glass.glassSurfaceElevated

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 740.dp)
                .padding(horizontal = outerHorizontalPadding)
                .shadow(pillElevation, pillShape, clip = false)
                .background(pillFill, pillShape)
                .border(0.5.dp, outlineColor, pillShape)
                .then(
                    if (isVoiceActive) {
                        Modifier
                    } else {
                        Modifier.animateContentSize(
                            animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow),
                            alignment = Alignment.BottomCenter,
                        )
                    },
                )
                .testTag("message_composer"),
        ) {
            if (isVoiceActive) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 58.dp)
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DiscardRecordingButton(onClick = onCancelVoice)
                    Box(modifier = Modifier.weight(1f)) {
                        VoiceRecorderCapsule(
                            locked = isVoiceLocked,
                            cancelArmed = cancelArmed,
                            amplitude = voiceAmplitude,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Box(
                        modifier = Modifier.width(voiceSlotWidth.coerceAtLeast(0.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (!voiceTransition.currentState && !voiceTransition.targetState) {
                            Box(contentAlignment = Alignment.Center) {
                                VoiceLockRail(
                                    visible = !isVoiceLocked && !cancelArmed,
                                    progress = lockProgress,
                                )
                                ComposerMicButton(
                                    recording = true,
                                    cancelArmed = cancelArmed,
                                    dragX = dragX,
                                    dragY = dragY,
                                    onTapLock = onTapVoice,
                                    onStartHold = onStartVoiceHold,
                                    onFinish = onFinishVoice,
                                    onCancel = onCancelVoice,
                                    onLock = { onEvent(ChatUiEvent.SetVoiceListening(true, locked = true)) },
                                    onCancelArmedChange = { cancelArmed = it },
                                    onDrag = { x, y ->
                                        dragX = x
                                        dragY = y
                                    },
                                )
                            }
                        }
                    }
                    if (!isVoiceLocked) {
                        Spacer(Modifier.size(48.dp))
                    } else {
                        ComposerPrimaryActionButton(
                            canSend = canSend,
                            showStopOnly = showStopOnly,
                            showQueueSend = showQueueSend,
                            isVoiceLocked = true,
                            onSend = { onEvent(ChatUiEvent.SendMessage()) },
                            onSendWithSteering = { mode ->
                                onEvent(ChatUiEvent.SetSteeringMode(mode))
                                onEvent(ChatUiEvent.SendMessage())
                            },
                            onStopGeneration = { onEvent(ChatUiEvent.StopGeneration) },
                            onStopVoice = onFinishVoice,
                        )
                    }
                }
            } else {
                ComposerAttachmentTray(
                    pendingAttachments = state.pendingAttachments,
                    fallbackFileNames = state.attachedFileNames,
                    quotedSnippet = state.quotedSnippet,
                    onRemoveAttachment = { name -> onEvent(ChatUiEvent.RemoveAttachmentName(name)) },
                    onClearQuote = { onEvent(ChatUiEvent.SetQuoteSnippet(null)) },
                )

                val inputTextStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = scheme.onSurface,
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                    lineHeightStyle = LineHeightStyle(
                        LineHeightStyle.Alignment.Center,
                        LineHeightStyle.Trim.None,
                    ),
                )
                val inputDescription = stringResource(R.string.composer_hint)

                BasicTextField(
                    value = state.composerText,
                    onValueChange = { onEvent(ChatUiEvent.ComposerTextChanged(it)) },
                    maxLines = 6,
                    textStyle = inputTextStyle,
                    cursorBrush = SolidColor(scheme.primary),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Default,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp, max = 148.dp)
                        .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp)
                        .onFocusChanged { focused = it.isFocused }
                        .semantics { contentDescription = inputDescription }
                        .contentReceiver(receiveContentListener)
                        .onPreviewKeyEvent { event ->
                            if (event.isCtrlPressed &&
                                (event.key == Key.Enter || event.key == Key.NumPadEnter)
                            ) {
                                if (event.type == KeyEventType.KeyUp && canSend) {
                                    onEvent(ChatUiEvent.SendMessage())
                                }
                                true
                            } else {
                                false
                            }
                        }
                        .testTag("composer_text_input"),
                    decorationBox = { innerTextField ->
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (state.composerText.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.composer_hint),
                                    style = inputTextStyle,
                                    color = scheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Layout(
                                content = { innerTextField() },
                                modifier = Modifier.fillMaxWidth(),
                            ) { measurables, constraints ->
                                val width = if (constraints.hasBoundedWidth) {
                                    constraints.maxWidth
                                } else {
                                    constraints.minWidth
                                }
                                val placeable = measurables.firstOrNull()?.measure(
                                    constraints.copy(minWidth = width, maxWidth = width),
                                )
                                layout(width, placeable?.height ?: 0) {
                                    placeable?.place(0, 0)
                                }
                            }
                        }
                    },
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 6.dp, end = 6.dp, top = 2.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.weight(1f, fill = false),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        ComposerContextPlusButton(
                            contextFill = state.estimatedContextFill,
                            showVoiceInMenu = false,
                            onPickImage = onPickImage,
                            onPickDocument = onPickDocument,
                            onOpenSideQuestion = { onEvent(ChatUiEvent.SetSideQuestionOpen(true)) },
                            onOpenContextDialog = { onEvent(ChatUiEvent.ToggleContextDialog(true)) },
                            onVoiceFromMenu = onTapVoice,
                            onOpenRealtimeVoice = { onEvent(ChatUiEvent.SetRealtimeVoiceOpen(true)) },
                        )

                        Box {
                            val webActive = state.settings.searchDepth != SearchDepth.OFF
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (webActive) scheme.secondaryContainer else scheme.surfaceContainerLow,
                                border = BorderStroke(
                                    0.5.dp,
                                    if (webActive) scheme.primary.copy(alpha = 0.45f) else glass.glassBorder,
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(50))
                                    .clickable { webMenuOpen = true }
                                    .testTag("search_depth_button"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Public,
                                        contentDescription = stringResource(R.string.chat_search_depth),
                                        tint = if (webActive) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Text(
                                        text = when (state.settings.searchDepth) {
                                            SearchDepth.OFF -> stringResource(R.string.composer_chip_web)
                                            else -> localizedSearchDepthTitle(state.settings.searchDepth)
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (webActive) FontWeight.SemiBold else FontWeight.Medium,
                                        color = if (webActive) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            DropdownMenu(
                                expanded = webMenuOpen,
                                onDismissRequest = { webMenuOpen = false },
                            ) {
                                SearchDepth.entries.forEach { depth ->
                                    DropdownMenuItem(
                                        text = { Text(localizedSearchDepthTitle(depth)) },
                                        trailingIcon = {
                                            if (state.settings.searchDepth == depth) {
                                                Text("✓", color = scheme.primary, fontWeight = FontWeight.Bold)
                                            }
                                        },
                                        onClick = {
                                            webMenuOpen = false
                                            onEvent(ChatUiEvent.SetSearchDepth(depth))
                                        },
                                    )
                                }
                            }
                        }

                        if (state.activeModelSupportsThinking && state.activeSupportedThinkingLevels.isNotEmpty()) {
                            Box {
                                val effectiveLevel = state.effectiveThinkingLevel
                                val thinkActive = effectiveLevel != ThinkingLevelOption.OFF
                                val levelText = localizedThinkingLabel(effectiveLevel)
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = if (thinkActive) scheme.primaryContainer.copy(alpha = 0.72f) else scheme.surfaceContainerLow,
                                    border = BorderStroke(
                                        0.5.dp,
                                        if (thinkActive) scheme.primary.copy(alpha = 0.45f) else glass.glassBorder,
                                    ),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(50))
                                        .clickable { thinkMenuOpen = true }
                                        .testTag("thinking_level_chip"),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Psychology,
                                            contentDescription = stringResource(R.string.composer_chip_think),
                                            tint = if (thinkActive) scheme.primary else scheme.onSurfaceVariant,
                                            modifier = Modifier.size(15.dp),
                                        )
                                        Text(
                                            text = if (thinkActive) {
                                                "${stringResource(R.string.composer_chip_think)} · $levelText"
                                            } else {
                                                stringResource(R.string.composer_chip_think)
                                            },
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (thinkActive) FontWeight.SemiBold else FontWeight.Medium,
                                            color = if (thinkActive) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                DropdownMenu(
                                    expanded = thinkMenuOpen,
                                    onDismissRequest = { thinkMenuOpen = false },
                                ) {
                                    state.activeSupportedThinkingLevels.forEach { level ->
                                        DropdownMenuItem(
                                            text = { Text(localizedThinkingLabel(level)) },
                                            trailingIcon = {
                                                if (effectiveLevel == level) {
                                                    Text("✓", color = scheme.primary, fontWeight = FontWeight.Bold)
                                                }
                                            },
                                            onClick = {
                                                thinkMenuOpen = false
                                                onEvent(ChatUiEvent.SetThinkingLevel(level))
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (improveShown > 0.01f) {
                            ComposerImproveButton(
                                onClick = {
                                    if (typingPaused) {
                                        onEvent(ChatUiEvent.RequestImprovePrompt)
                                    }
                                },
                                modifier = Modifier.graphicsLayer {
                                    alpha = improveShown.coerceIn(0f, 1f)
                                    scaleX = 0.4f + 0.6f * improveShown
                                    scaleY = 0.4f + 0.6f * improveShown
                                    rotationZ = (1f - improveShown) * -90f
                                },
                            )
                        }

                        ComposerMicButton(
                            recording = false,
                            cancelArmed = cancelArmed,
                            dragX = dragX,
                            dragY = dragY,
                            onTapLock = onTapVoice,
                            onStartHold = onStartVoiceHold,
                            onFinish = onFinishVoice,
                            onCancel = onCancelVoice,
                            onLock = { onEvent(ChatUiEvent.SetVoiceListening(true, locked = true)) },
                            onCancelArmedChange = { cancelArmed = it },
                            onDrag = { x, y ->
                                dragX = x
                                dragY = y
                            },
                        )

                        ComposerPrimaryActionButton(
                            canSend = canSend,
                            showStopOnly = showStopOnly,
                            showQueueSend = showQueueSend,
                            isVoiceLocked = false,
                            onSend = { onEvent(ChatUiEvent.SendMessage()) },
                            onSendWithSteering = { mode ->
                                onEvent(ChatUiEvent.SetSteeringMode(mode))
                                onEvent(ChatUiEvent.SendMessage())
                            },
                            onStopGeneration = { onEvent(ChatUiEvent.StopGeneration) },
                            onStopVoice = onFinishVoice,
                        )
                    }
                }
            }
        }
    }
}

