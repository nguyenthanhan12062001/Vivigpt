package com.nexo.vivigpt.feature.chat.impl

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.theme.LocalViviGlass
import com.nexo.vivigpt.core.model.SearchDepth
import com.nexo.vivigpt.core.model.ThinkingLevelOption

internal fun handleComposerSlashCommand(
    cmd: QuickSlashCommand,
    onEvent: (ChatUiEvent) -> Unit,
) {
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
}

@Composable
internal fun ComposerToolbarRow(
    state: ChatUiState,
    typingPaused: Boolean,
    improveShown: Float,
    canSend: Boolean,
    showStopOnly: Boolean,
    showQueueSend: Boolean,
    cancelArmed: Boolean,
    dragX: Float,
    dragY: Float,
    onEvent: (ChatUiEvent) -> Unit,
    onPickImage: () -> Unit,
    onPickDocument: () -> Unit,
    onTapVoice: () -> Unit,
    onStartVoiceHold: () -> Unit,
    onFinishVoice: () -> Unit,
    onCancelVoice: () -> Unit,
    onCancelArmedChange: (Boolean) -> Unit,
    onDrag: (Float, Float) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val glass = LocalViviGlass.current
    var webMenuOpen by remember { mutableStateOf(false) }
    var thinkMenuOpen by remember { mutableStateOf(false) }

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
                onCancelArmedChange = onCancelArmedChange,
                onDrag = onDrag,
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
