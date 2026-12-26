package com.nexo.vivigpt.feature.chat.impl

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.components.ViviDotLoading
import com.nexo.vivigpt.core.designsystem.theme.LocalViviGlass
import com.nexo.vivigpt.core.designsystem.theme.ViviCyan
import com.nexo.vivigpt.core.designsystem.theme.ViviIndigo
import com.nexo.vivigpt.core.designsystem.theme.ViviViolet
import com.nexo.vivigpt.core.model.AiProviderKind

@Composable
internal fun ChatComposerDock(
    state: ChatUiState,
    onEvent: (ChatUiEvent) -> Unit,
    onPickImage: () -> Unit,
    onPickDocument: () -> Unit,
    onVoiceClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val glass = LocalViviGlass.current
    var plusMenuOpen by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (state.showOfflineWebSearchToggle) {
            val enabled = state.settings.offlineWebSearchToggleInChat
            Surface(
                shape = RoundedCornerShape(50),
                color = glass.glassSurfaceElevated,
                border = BorderStroke(1.dp, glass.glassBorder),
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

        if (state.attachedFileNames.isNotEmpty() || !state.quotedSnippet.isNullOrBlank()) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp),
                shape = RoundedCornerShape(16.dp),
                color = glass.glassSurface,
                border = BorderStroke(1.dp, glass.glassBorder),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = state.quotedSnippet ?: state.attachedFileNames.joinToString(", "),
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = {
                            onEvent(ChatUiEvent.SetQuoteSnippet(null))
                            state.attachedFileNames.forEach {
                                onEvent(ChatUiEvent.RemoveAttachmentName(it))
                            }
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.nav_back),
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 720.dp),
            shape = RoundedCornerShape(28.dp),
            color = glass.glassSurfaceElevated,
            border = BorderStroke(1.dp, glass.glassBorder),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box {
                    IconButton(
                        onClick = { plusMenuOpen = true },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("composer_plus_button"),
                        colors = IconButtonDefaults.iconButtonColors(
                            containerColor = scheme.surfaceContainerHigh.copy(alpha = 0.7f),
                            contentColor = scheme.onSurface,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = stringResource(R.string.composer_add_attachment),
                        )
                    }
                    DropdownMenu(
                        expanded = plusMenuOpen,
                        onDismissRequest = { plusMenuOpen = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.composer_attach_image)) },
                            leadingIcon = { Icon(Icons.Outlined.Image, contentDescription = null) },
                            onClick = {
                                plusMenuOpen = false
                                onPickImage()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.composer_attach_file)) },
                            leadingIcon = { Icon(Icons.Outlined.Description, contentDescription = null) },
                            onClick = {
                                plusMenuOpen = false
                                onPickDocument()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.composer_slash_btw)) },
                            leadingIcon = { Icon(Icons.Outlined.Forum, contentDescription = null) },
                            onClick = {
                                plusMenuOpen = false
                                onEvent(ChatUiEvent.SetSideQuestionOpen(true))
                            },
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp, max = 140.dp)
                        .padding(horizontal = 6.dp, vertical = 12.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    BasicTextField(
                        value = state.composerText,
                        onValueChange = { onEvent(ChatUiEvent.ComposerTextChanged(it)) },
                        maxLines = 5,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = scheme.onSurface),
                        cursorBrush = SolidColor(scheme.primary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("composer_text_input"),
                        decorationBox = { inner ->
                            if (state.composerText.isEmpty()) {
                                Text(
                                    text = stringResource(
                                        if (state.isListeningVoice) R.string.composer_listening
                                        else R.string.composer_hint,
                                    ),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                            inner()
                        },
                    )
                }

                VerticalDivider(
                    modifier = Modifier
                        .height(24.dp)
                        .align(Alignment.CenterVertically),
                    color = glass.glassBorder,
                )

                IconButton(
                    onClick = { onEvent(ChatUiEvent.RequestImprovePrompt) },
                    enabled = state.composerText.isNotBlank() && !state.isGenerating,
                    modifier = Modifier.testTag("composer_improve_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = stringResource(R.string.composer_improve_prompt),
                        tint = if (state.composerText.isNotBlank()) ViviCyan else scheme.onSurfaceVariant,
                    )
                }

                IconButton(
                    onClick = onVoiceClick,
                    modifier = Modifier.testTag("composer_mic_button"),
                ) {
                    Icon(
                        imageVector = if (state.isListeningVoice) Icons.Outlined.StopCircle else Icons.Outlined.Mic,
                        contentDescription = stringResource(
                            if (state.isListeningVoice) R.string.composer_stop_voice
                            else R.string.composer_voice_input,
                        ),
                        tint = if (state.isListeningVoice) scheme.error else scheme.onSurface,
                    )
                }

                val canSend = state.composerText.isNotBlank() || state.isGenerating
                IconButton(
                    onClick = {
                        if (state.isGenerating) {
                            onEvent(ChatUiEvent.StopGeneration)
                        } else {
                            onEvent(ChatUiEvent.SendMessage())
                        }
                    },
                    enabled = canSend,
                    modifier = Modifier
                        .size(48.dp)
                        .background(
                            brush = Brush.linearGradient(
                                if (state.isGenerating) {
                                    listOf(scheme.error, scheme.error)
                                } else if (canSend) {
                                    listOf(ViviViolet, ViviIndigo)
                                } else {
                                    listOf(scheme.surfaceContainerHigh, scheme.surfaceContainerHigh)
                                },
                            ),
                            shape = CircleShape,
                        )
                        .testTag("composer_send_button"),
                ) {
                    Icon(
                        imageVector = if (state.isGenerating) Icons.Filled.Stop else Icons.AutoMirrored.Rounded.Send,
                        contentDescription = stringResource(
                            if (state.isGenerating) R.string.composer_stop_generation else R.string.composer_send,
                        ),
                        tint = if (canSend) Color.White else scheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ModelPickerSheet(
    state: ChatUiState,
    onDismiss: () -> Unit,
    onSelectModel: (AiProviderKind, String) -> Unit,
    onManageLocalModels: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val glass = LocalViviGlass.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = scheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.SmartToy,
                        contentDescription = null,
                        tint = ViviViolet,
                    )
                    Text(
                        text = stringResource(R.string.model_picker_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.model_picker_close),
                    )
                }
            }

            val firebaseEnabled = state.firebaseBuildEnabled && state.settings.firebaseFreeEnabled
            PathwayPickerRow(
                title = stringResource(R.string.model_gemini_free_title),
                subtitle = "gemini-4-hydrogen",
                badgeText = stringResource(
                    if (firebaseEnabled) R.string.model_gemini_free_badge else R.string.model_firebase_disabled_badge,
                ),
                badgeColor = if (firebaseEnabled) glass.success else scheme.error,
                selected = state.settings.activeProvider == AiProviderKind.GEMINI_FREE_FIREBASE,
                icon = Icons.Outlined.AutoAwesome,
                iconTint = ViviCyan,
                testTag = "pathway_gemini_free",
                onClick = { onSelectModel(AiProviderKind.GEMINI_FREE_FIREBASE, "gemini-4-hydrogen") },
            )

            val hasKey = state.settings.geminiByokKey.isNotBlank()
            PathwayPickerRow(
                title = stringResource(R.string.model_gemini_byok_title),
                subtitle = "${state.settings.geminiByokModelId} • ${
                    stringResource(if (hasKey) R.string.model_gemini_byok_ready else R.string.model_gemini_byok_missing)
                }",
                badgeText = "BYOK",
                badgeColor = if (hasKey) glass.success else glass.warning,
                selected = state.settings.activeProvider == AiProviderKind.GEMINI_BYOK,
                icon = Icons.Outlined.Settings,
                iconTint = ViviViolet,
                testTag = "pathway_gemini_byok",
                onClick = { onSelectModel(AiProviderKind.GEMINI_BYOK, state.settings.geminiByokModelId) },
            )

            PathwayPickerRow(
                title = stringResource(R.string.model_kilo_title),
                subtitle = "kilo-auto/free",
                badgeText = stringResource(R.string.model_kilo_badge),
                badgeColor = ViviIndigo,
                selected = state.settings.activeProvider == AiProviderKind.KILO_GATEWAY,
                icon = Icons.Outlined.Public,
                iconTint = ViviIndigo,
                testTag = "pathway_kilo_gateway",
                onClick = { onSelectModel(AiProviderKind.KILO_GATEWAY, "kilo-auto/free") },
            )

            val activeLocal = state.localModels.firstOrNull { it.id == state.settings.activeModelId }
                ?: state.localModels.firstOrNull()
            PathwayPickerRow(
                title = stringResource(R.string.model_offline_title),
                subtitle = activeLocal?.quantId ?: "Qwen3-4B-Q4_K_M",
                badgeText = activeLocal?.sizeLabel ?: "~2.4 GB",
                badgeColor = ViviViolet,
                selected = state.settings.activeProvider == AiProviderKind.LOCAL_GGUF,
                icon = Icons.Outlined.Memory,
                iconTint = scheme.onSurface,
                testTag = "pathway_offline_gguf",
                onClick = {
                    onSelectModel(
                        AiProviderKind.LOCAL_GGUF,
                        activeLocal?.id ?: "qwen3-4b-q4_k_m",
                    )
                },
            )

            Spacer(Modifier.height(4.dp))

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = glass.glassSurfaceElevated,
                border = BorderStroke(1.dp, glass.glassBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .clickable {
                        onDismiss()
                        onManageLocalModels()
                    }
                    .testTag("manage_local_models_button"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Outlined.Settings, contentDescription = null, tint = scheme.primary)
                    Text(
                        text = stringResource(R.string.model_manage_local),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(Icons.Outlined.ChevronRight, contentDescription = null)
                }
            }
        }
    }
}

@Composable
private fun PathwayPickerRow(
    title: String,
    subtitle: String,
    badgeText: String,
    badgeColor: Color,
    selected: Boolean,
    icon: ImageVector,
    iconTint: Color,
    testTag: String,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val glass = LocalViviGlass.current
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (selected) scheme.primaryContainer.copy(alpha = 0.25f) else glass.glassSurface,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) scheme.primary else glass.glassBorder),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .background(iconTint.copy(alpha = 0.14f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Surface(
                shape = RoundedCornerShape(50),
                color = badgeColor.copy(alpha = 0.16f),
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = badgeColor,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
            RadioButton(selected = selected, onClick = onClick)
        }
    }
}

@Composable
internal fun SideQuestionDialog(
    state: ChatUiState,
    onEvent: (ChatUiEvent) -> Unit,
) {
    AlertDialog(
        onDismissRequest = { onEvent(ChatUiEvent.SetSideQuestionOpen(false)) },
        title = { Text(stringResource(R.string.btw_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.btw_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = state.sideQuestionInput,
                    onValueChange = { onEvent(ChatUiEvent.SideQuestionInputChanged(it)) },
                    placeholder = { Text(stringResource(R.string.btw_input_hint)) },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 3,
                )
                if (state.isSideQuestionLoading) {
                    ViviDotLoading()
                }
                if (state.sideQuestionAnswer.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        Text(
                            text = state.sideQuestionAnswer,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onEvent(ChatUiEvent.SubmitSideQuestion) },
                enabled = state.sideQuestionInput.isNotBlank() && !state.isSideQuestionLoading,
            ) {
                Text(stringResource(R.string.btw_ask))
            }
        },
        dismissButton = {
            TextButton(onClick = { onEvent(ChatUiEvent.SetSideQuestionOpen(false)) }) {
                Text(stringResource(R.string.nav_back))
            }
        },
    )
}

@Composable
internal fun PromptImproveDialog(
    state: ChatUiState,
    onEvent: (ChatUiEvent) -> Unit,
) {
    AlertDialog(
        onDismissRequest = { onEvent(ChatUiEvent.DismissImprovedPrompt) },
        title = { Text(stringResource(R.string.improve_title)) },
        text = {
            if (state.isPromptImproving && state.improvedPromptDraft.isBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ViviDotLoading()
                    Text(stringResource(R.string.msg_thinking_live))
                }
            } else {
                Text(
                    text = state.improvedPromptDraft,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onEvent(ChatUiEvent.ApplyImprovedPrompt) },
                enabled = state.improvedPromptDraft.isNotBlank(),
            ) {
                Text(stringResource(R.string.improve_apply))
            }
        },
        dismissButton = {
            OutlinedButton(onClick = { onEvent(ChatUiEvent.DismissImprovedPrompt) }) {
                Text(stringResource(R.string.improve_cancel))
            }
        },
    )
}
