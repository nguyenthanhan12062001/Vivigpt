package com.nexo.vivigpt.feature.chat.impl

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.CallSplit
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.theme.LocalViviGlass
import com.nexo.vivigpt.core.designsystem.theme.ViviCyan
import com.nexo.vivigpt.core.designsystem.theme.ViviViolet
import com.nexo.vivigpt.core.model.MessageRole

@Composable
internal fun ResearchPlanDialog(
    plan: ResearchPlanState,
    onEvent: (ChatUiEvent) -> Unit,
) {
    var newQueryDraft by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = { onEvent(ChatUiEvent.DismissResearchPlan) },
        icon = { Icon(Icons.Outlined.TravelExplore, contentDescription = null, tint = ViviViolet) },
        title = { Text(stringResource(R.string.research_plan_title), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                plan.subQueries.forEachIndexed { idx, q ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        OutlinedTextField(
                            value = q,
                            onValueChange = { updated ->
                                val next = plan.subQueries.toMutableList()
                                next[idx] = updated
                                onEvent(ChatUiEvent.UpdateResearchPlanQueries(next))
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                        )
                        if (plan.subQueries.size > 1) {
                            IconButton(
                                onClick = {
                                    val next = plan.subQueries.toMutableList().apply { removeAt(idx) }
                                    onEvent(ChatUiEvent.UpdateResearchPlanQueries(next))
                                },
                            ) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = stringResource(R.string.msg_delete_saved))
                            }
                        }
                    }
                }
                if (plan.subQueries.size < 6) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        OutlinedTextField(
                            value = newQueryDraft,
                            onValueChange = { newQueryDraft = it },
                            placeholder = { Text(stringResource(R.string.research_plan_add_query)) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = {
                                val clean = newQueryDraft.trim()
                                if (clean.isNotEmpty()) {
                                    onEvent(ChatUiEvent.UpdateResearchPlanQueries(plan.subQueries + clean))
                                    newQueryDraft = ""
                                }
                            },
                            enabled = newQueryDraft.isNotBlank(),
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = stringResource(R.string.research_plan_add_query))
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onEvent(ChatUiEvent.ApproveResearchPlan) },
                enabled = plan.subQueries.any { it.isNotBlank() },
                modifier = Modifier.testTag("research_plan_approve_button"),
            ) {
                Text(stringResource(R.string.research_plan_approve))
            }
        },
        dismissButton = {
            TextButton(onClick = { onEvent(ChatUiEvent.DismissResearchPlan) }) {
                Text(stringResource(R.string.providers_custom_cancel))
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BranchTreeSheet(
    state: ChatUiState,
    onEvent: (ChatUiEvent) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val glass = LocalViviGlass.current
    val scheme = MaterialTheme.colorScheme

    ModalBottomSheet(
        onDismissRequest = { onEvent(ChatUiEvent.SetBranchTreeOpen(false)) },
        sheetState = sheetState,
        containerColor = scheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        BackHandler { onEvent(ChatUiEvent.SetBranchTreeOpen(false)) }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.AccountTree, contentDescription = null, tint = ViviCyan)
                    Text(
                        text = stringResource(R.string.branch_tree_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                }
                IconButton(onClick = { onEvent(ChatUiEvent.SetBranchTreeOpen(false)) }) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.nav_back))
                }
            }

            if (state.messages.isEmpty()) {
                Text(
                    text = stringResource(R.string.branch_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 20.dp),
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 480.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(state.messages, key = { _, m -> m.id }) { idx, msg ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = glass.glassSurfaceElevated,
                            border = BorderStroke(0.5.dp, glass.glassBorder),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = if (msg.role == MessageRole.USER) "#${idx + 1} User" else "#${idx + 1} ${msg.modelDisplayName.ifBlank { "ViviGPT" }}",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = if (msg.role == MessageRole.USER) scheme.primary else ViviViolet,
                                    )
                                    if (msg.versions.size > 1) {
                                        Text(
                                            text = stringResource(R.string.branch_versions_label, msg.versions.size),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ViviCyan,
                                        )
                                    }
                                }
                                Text(
                                    text = msg.text.replace('\n', ' ').take(120),
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (msg.role != MessageRole.USER) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        msg.versions.forEachIndexed { vIdx, ver ->
                                            FilterChip(
                                                selected = vIdx == msg.activeVersionIndex,
                                                onClick = { onEvent(ChatUiEvent.SwitchAnswerVersion(msg.id, vIdx)) },
                                                label = { Text("v${vIdx + 1} · ${ver.modelDisplayName.take(12)}") },
                                                modifier = Modifier.heightIn(min = 48.dp),
                                            )
                                        }
                                        OutlinedButton(
                                            onClick = { onEvent(ChatUiEvent.ForkFromMessage(msg.id)) },
                                            enabled = !state.isTemporaryChat,
                                            modifier = Modifier.heightIn(min = 48.dp),
                                        ) {
                                            Icon(Icons.AutoMirrored.Outlined.CallSplit, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(stringResource(R.string.branch_fork_action))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
