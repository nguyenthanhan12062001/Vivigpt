package com.nexo.vivigpt.feature.chat.impl

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FormatQuote
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nexo.vivigpt.core.common.ModelPricing
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.theme.LocalViviGlass
import com.nexo.vivigpt.core.designsystem.theme.ViviCyan
import com.nexo.vivigpt.core.designsystem.theme.ViviIndigo
import com.nexo.vivigpt.core.designsystem.theme.ViviViolet
import com.nexo.vivigpt.core.model.TodoItem
import com.nexo.vivigpt.core.model.TodoStatus

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun UserMessageOptionsSheet(
    text: String,
    isGenerating: Boolean = false,
    onCopy: () -> Unit,
    onQuote: () -> Unit,
    onRetry: () -> Unit = {},
    onEditInComposer: () -> Unit,
    onEditAndResend: () -> Unit,
    onDelete: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var confirmDelete by remember { mutableStateOf(false) }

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
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.msg_actions_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            if (text.isNotBlank()) {
                Text(
                    text = text.take(180),
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                )
            }
            SheetActionRow(Icons.Outlined.ContentCopy, stringResource(R.string.msg_copy)) {
                onDismiss(); onCopy()
            }
            SheetActionRow(Icons.Outlined.FormatQuote, stringResource(R.string.msg_quote_reply)) {
                onDismiss(); onQuote()
            }
            if (!isGenerating) {
                SheetActionRow(Icons.Outlined.Refresh, stringResource(R.string.chat_retry_prompt)) {
                    onDismiss(); onRetry()
                }
            }
            SheetActionRow(Icons.AutoMirrored.Rounded.Send, stringResource(R.string.chat_edit_message_title)) {
                onDismiss(); onEditAndResend()
            }
            SheetActionRow(Icons.Outlined.Edit, stringResource(R.string.msg_edit_and_resend)) {
                onDismiss(); onEditInComposer()
            }
            SheetActionRow(Icons.Outlined.DeleteOutline, stringResource(R.string.chat_delete_message)) {
                confirmDelete = true
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.chat_delete_message)) },
            text = { Text(stringResource(R.string.chat_delete_message_confirm)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        onDismiss()
                        onDelete()
                    },
                ) {
                    Text(stringResource(R.string.chat_delete_confirm_btn), color = scheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) {
                    Text(stringResource(R.string.providers_custom_cancel))
                }
            },
        )
    }
}

@Composable
private fun SheetActionRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    val glass = LocalViviGlass.current
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = glass.glassSurfaceElevated,
        border = BorderStroke(1.dp, glass.glassBorder),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .background(ViviIndigo.copy(alpha = 0.16f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = ViviViolet, modifier = Modifier.size(18.dp))
            }
            Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
internal fun TaskPlanBanner(
    todos: List<TodoItem>,
    onToggleTodo: (String) -> Unit,
    onClearTodos: () -> Unit,
) {
    if (todos.isEmpty()) return
    val scheme = MaterialTheme.colorScheme
    val glass = LocalViviGlass.current
    val doneCount = todos.count { it.status == TodoStatus.COMPLETED }
    var expanded by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable { expanded = !expanded }
            .testTag("task_plan_banner"),
        shape = RoundedCornerShape(18.dp),
        color = glass.glassSurfaceElevated,
        border = BorderStroke(1.dp, ViviViolet.copy(alpha = 0.28f)),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Checklist,
                    contentDescription = null,
                    tint = ViviViolet,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = if (doneCount == todos.size) {
                        stringResource(R.string.chat_todos_all_done)
                    } else {
                        "${stringResource(R.string.chat_todos_title)} ($doneCount/${todos.size})"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onClearTodos) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.chat_queue_clear),
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    todos.forEach { item ->
                        val isDone = item.status == TodoStatus.COMPLETED
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onToggleTodo(item.id) }
                                .padding(horizontal = 6.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = if (isDone) Icons.Filled.CheckCircle else Icons.Outlined.CheckBoxOutlineBlank,
                                contentDescription = null,
                                tint = if (isDone) glass.success else scheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = item.content,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isDone) scheme.onSurfaceVariant else scheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun CompactionBanner(onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = scheme.secondaryContainer.copy(alpha = 0.45f),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("compaction_banner"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Info,
                contentDescription = null,
                tint = scheme.secondary,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = stringResource(R.string.chat_compacted_banner),
                style = MaterialTheme.typography.labelMedium,
                color = scheme.onSurface,
            )
        }
    }
}

@Composable
internal fun ContextAndCostDialog(
    state: ChatUiState,
    onCompactNow: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.chat_context_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val estCost = remember(
                    state.activeModelLabel,
                    state.settings.activeProvider,
                    state.settings.activeModelId,
                    state.sessionInputTokens,
                    state.sessionOutputTokens,
                    state.sessionCachedTokens,
                ) {
                    ModelPricing.estimateTurnCostUsd(
                        modelId = state.settings.activeModelId.ifBlank { state.activeModelLabel },
                        provider = state.settings.activeProvider,
                        inputTokens = state.sessionInputTokens,
                        outputTokens = state.sessionOutputTokens,
                        cachedTokens = state.sessionCachedTokens,
                    )
                }
                Text(
                    text = stringResource(
                        R.string.chat_cost_summary,
                        state.sessionInputTokens,
                        state.sessionOutputTokens,
                        state.sessionCachedTokens,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                estCost?.let { usd ->
                    Text(
                        text = stringResource(R.string.chat_turn_cost, ModelPricing.formatUsd(usd)),
                        style = MaterialTheme.typography.labelLarge,
                        color = ViviCyan,
                        fontWeight = FontWeight.Bold,
                    )
                }
                HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.5f))
                val fillPct = (state.estimatedContextFill * 100f).toInt().coerceIn(0, 100)
                Text(
                    text = "${state.messages.size} messages · ${state.activeModelLabel} · Context ~$fillPct% of ${state.activeContextWindow / 1000}K (auto-compact: ${state.settings.autoCompactTokens})",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
                if (state.compactionSummary.isNotBlank()) {
                    Text(
                        text = state.compactionSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurface,
                        maxLines = 8,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
        dismissButton = {
            if (state.messages.size >= 4) {
                TextButton(
                    onClick = {
                        onCompactNow()
                        onDismiss()
                    },
                    modifier = Modifier.testTag("context_compact_button"),
                ) {
                    Text("/compact")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.msg_compaction_close))
            }
        },
    )
}
