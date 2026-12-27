package com.nexo.vivigpt.feature.chat.impl

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.theme.LocalViviGlass
import com.nexo.vivigpt.core.designsystem.theme.ViviViolet
import com.nexo.vivigpt.core.model.AiProviderKind
import com.nexo.vivigpt.core.model.ChatAgentProfile
import com.nexo.vivigpt.core.model.ChatMessage
import com.nexo.vivigpt.core.model.HarnessRateLimitInfo

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EditMessageSheet(
    message: ChatMessage,
    onDismiss: () -> Unit,
    onSubmit: (String, Boolean) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var draft by remember(message.id) { mutableStateOf(message.text) }
    var keepAttachments by remember(message.id) { mutableStateOf(true) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = scheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 18.dp)
                .padding(bottom = 18.dp)
                .testTag("edit_message_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.chat_edit_message_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                maxLines = 8,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("edit_message_input"),
            )
            if (message.attachments.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = message.attachments.joinToString(", "),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Switch(checked = keepAttachments, onCheckedChange = { keepAttachments = it })
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            ) {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.providers_custom_cancel))
                }
                Button(
                    onClick = { onSubmit(draft, keepAttachments) },
                    enabled = draft.isNotBlank(),
                    modifier = Modifier.testTag("edit_message_submit"),
                ) {
                    Text(stringResource(R.string.chat_edit_message_save))
                }
            }
        }
    }
}

@Composable
internal fun ChatRetryDialog(
    state: ChatUiState,
    onDismiss: () -> Unit,
    onRetryWith: (AiProviderKind, String) -> Unit,
) {
    val candidates = remember(
        state.firebaseBuildEnabled,
        state.settings.geminiByokModelId,
        state.kiloCatalogModels,
        state.settings.customEndpoints,
    ) {
        buildList {
            if (state.firebaseBuildEnabled) {
                add(Triple(AiProviderKind.GEMINI_FREE_FIREBASE, "gemini-4-hydrogen", "Gemini 4 Hydrogen (Free)"))
            }
            val activeByok = com.nexo.vivigpt.core.model.DefaultModelCatalog.geminiByokModels.firstOrNull {
                it.id == state.settings.geminiByokModelId
            }
            if (activeByok != null) {
                add(Triple(AiProviderKind.GEMINI_BYOK, activeByok.id, "${activeByok.displayName} (BYOK)"))
            }
            com.nexo.vivigpt.core.model.DefaultModelCatalog.geminiByokModels.forEach { option ->
                add(Triple(AiProviderKind.GEMINI_BYOK, option.id, "${option.displayName} (BYOK)"))
            }
            state.kiloCatalogModels.take(12).forEach { model ->
                add(Triple(model.provider, model.id, "${model.displayName} (Kilo Free)"))
            }
            state.settings.customEndpoints.forEach { ep ->
                val kind = if (ep.isAnthropic) AiProviderKind.ANTHROPIC_COMPAT else AiProviderKind.OPENAI_COMPAT
                add(Triple(kind, ep.modelId, "${ep.name} (${ep.modelId})"))
            }
        }.distinctBy { "${it.first.name}_${it.second}" }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(stringResource(R.string.chat_retry_with_title))
                Text(
                    text = stringResource(R.string.chat_retry_with_sub),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 340.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                itemsIndexed(candidates, key = { idx, it -> "${idx}_${it.first.name}_${it.second}" }) { _, (provider, modelId, label) ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = LocalViviGlass.current.glassSurfaceElevated,
                        border = BorderStroke(1.dp, LocalViviGlass.current.glassBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onRetryWith(provider, modelId) },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(Icons.Outlined.SmartToy, contentDescription = null, tint = ViviViolet, modifier = Modifier.size(18.dp))
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.providers_custom_cancel))
            }
        },
    )
}

@Composable
internal fun HarnessFreeLimitDialog(
    info: HarnessRateLimitInfo,
    onDismiss: () -> Unit,
    onSwitchModel: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
        title = { Text(stringResource(R.string.chat_limit_title)) },
        text = {
            val waitText = info.retryAfterSeconds?.let { "${it}s" } ?: "soon"
            val msg = if (info.isQuotaExhausted) {
                stringResource(R.string.chat_limit_quota_msg, info.modelId)
            } else {
                stringResource(R.string.chat_limit_rate_msg, info.modelId, waitText)
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(msg, style = MaterialTheme.typography.bodyMedium)
                if (info.detail.isNotBlank()) {
                    Text(info.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.msg_compaction_close))
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onDismiss()
                    onSwitchModel()
                },
                modifier = Modifier.testTag("harness_switch_model_button"),
            ) {
                Text(stringResource(R.string.chat_limit_switch))
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ChatAgentsSheet(
    state: ChatUiState,
    onEvent: (ChatUiEvent) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val glass = LocalViviGlass.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var createOpen by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = { onEvent(ChatUiEvent.SetAgentsSheetOpen(false)) },
        sheetState = sheetState,
        containerColor = scheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(bottom = 18.dp)
                .testTag("chat_agents_sheet"),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.chat_agents_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                IconButton(onClick = { onEvent(ChatUiEvent.SetAgentsSheetOpen(false)) }) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.nav_back))
                }
            }

            AgentRow(
                name = stringResource(R.string.chat_agents_none),
                subtitle = "Standard balanced persona",
                selected = state.settings.activeAgentId.isBlank(),
                onSelect = { onEvent(ChatUiEvent.SelectAgent("")) },
                onDelete = null,
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 260.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(state.chatAgents, key = { it.id }) { agent ->
                    AgentRow(
                        name = agent.name,
                        subtitle = agent.instructions.ifBlank { agent.description },
                        selected = state.settings.activeAgentId == agent.id,
                        onSelect = { onEvent(ChatUiEvent.SelectAgent(agent.id)) },
                        onDelete = { onEvent(ChatUiEvent.DeleteAgent(agent.id)) },
                    )
                }
            }

            OutlinedButton(
                onClick = { createOpen = true },
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("create_agent_button"),
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(6.dp))
                Text(stringResource(R.string.chat_agents_create))
            }
        }
    }

    if (createOpen) {
        var name by remember { mutableStateOf("") }
        var instructions by remember { mutableStateOf("") }
        var knowledge by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { createOpen = false },
            title = { Text(stringResource(R.string.chat_agents_create)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(stringResource(R.string.chat_agents_name)) },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = instructions,
                        onValueChange = { instructions = it },
                        label = { Text(stringResource(R.string.chat_agents_instructions)) },
                        maxLines = 4,
                    )
                    OutlinedTextField(
                        value = knowledge,
                        onValueChange = { knowledge = it },
                        label = { Text(stringResource(R.string.chat_agents_knowledge)) },
                        maxLines = 3,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onEvent(
                            ChatUiEvent.SaveAgent(
                                ChatAgentProfile(
                                    id = "",
                                    name = name,
                                    instructions = instructions,
                                    knowledgeNote = knowledge,
                                ),
                            ),
                        )
                        createOpen = false
                    },
                    enabled = name.isNotBlank() && instructions.isNotBlank(),
                ) {
                    Text(stringResource(R.string.providers_custom_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { createOpen = false }) {
                    Text(stringResource(R.string.providers_custom_cancel))
                }
            },
        )
    }
}

@Composable
private fun AgentRow(
    name: String,
    subtitle: String,
    selected: Boolean,
    onSelect: () -> Unit,
    onDelete: (() -> Unit)?,
) {
    val glass = LocalViviGlass.current
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (selected) scheme.primaryContainer.copy(alpha = 0.25f) else glass.glassSurfaceElevated,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) scheme.primary else glass.glassBorder),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onSelect),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(Icons.Outlined.PersonOutline, contentDescription = null, tint = ViviViolet, modifier = Modifier.size(20.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (selected) {
                Icon(Icons.Filled.Check, contentDescription = null, tint = scheme.primary)
            }
            if (onDelete != null) {
                IconButton(onClick = onDelete) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = scheme.error, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}
