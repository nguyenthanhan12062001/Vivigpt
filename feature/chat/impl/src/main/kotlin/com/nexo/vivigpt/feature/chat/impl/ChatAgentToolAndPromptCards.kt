package com.nexo.vivigpt.feature.chat.impl

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.components.AnimatedAgentIcon
import com.nexo.vivigpt.core.designsystem.components.LeftToRightContent
import com.nexo.vivigpt.core.designsystem.components.shimmerOutline
import com.nexo.vivigpt.core.designsystem.theme.JetBrainsMonoFontFamily
import com.nexo.vivigpt.core.designsystem.theme.LocalViviGlass
import com.nexo.vivigpt.core.designsystem.theme.ViviCyan
import com.nexo.vivigpt.core.designsystem.theme.ViviIndigo
import com.nexo.vivigpt.core.designsystem.theme.ViviViolet
import com.nexo.vivigpt.core.model.AgentQuestionPrompt
import com.nexo.vivigpt.core.model.ToolCallRecord
import com.nexo.vivigpt.core.model.ToolCallStatus

/** Compact verified claim/source/receipt badge (ported from ClaimCheckMarker.kt). */
@Composable
internal fun ClaimCheckMarker(
    label: String,
    tint: Color = ViviCyan,
    onClick: (() -> Unit)? = null,
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = tint.copy(alpha = 0.14f),
        border = BorderStroke(0.75.dp, tint.copy(alpha = 0.45f)),
        modifier = Modifier
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .testTag("claim_check_marker"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(Icons.Outlined.Verified, contentDescription = null, tint = tint, modifier = Modifier.size(13.dp))
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = tint, maxLines = 1)
        }
    }
}

/** Collapsible Neo-Glass card showing a tool call's status, args, and output (ported from ToolCallCard.kt). */
@Composable
internal fun ToolCallCard(
    record: ToolCallRecord,
    onApprove: (() -> Unit)? = null,
    onDeny: (() -> Unit)? = null,
) {
    val glass = LocalViviGlass.current
    var expanded by rememberSaveable(record.id) {
        mutableStateOf(record.status == ToolCallStatus.PENDING_APPROVAL)
    }
    val statusColor by animateColorAsState(
        targetValue = when (record.status) {
            ToolCallStatus.SUCCEEDED -> ViviCyan
            ToolCallStatus.RUNNING -> ViviIndigo
            ToolCallStatus.PENDING_APPROVAL -> ViviViolet
            ToolCallStatus.FAILED -> MaterialTheme.colorScheme.error
            ToolCallStatus.CANCELLED -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        label = "toolStatusColor",
    )
    val statusLabel = when (record.status) {
        ToolCallStatus.PENDING_APPROVAL -> stringResource(R.string.tool_status_pending)
        ToolCallStatus.RUNNING -> stringResource(R.string.tool_status_running)
        ToolCallStatus.SUCCEEDED -> stringResource(R.string.tool_status_ok)
        ToolCallStatus.FAILED -> stringResource(R.string.tool_status_failed)
        ToolCallStatus.CANCELLED -> stringResource(R.string.tool_status_cancelled)
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = glass.glassSurface,
        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .shimmerOutline(enabled = record.status == ToolCallStatus.RUNNING, cornerRadius = 16.dp)
            .testTag("tool_call_card_${record.toolName}"),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (record.status == ToolCallStatus.RUNNING) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = statusColor)
                } else {
                    Icon(
                        imageVector = when (record.status) {
                            ToolCallStatus.FAILED -> Icons.Outlined.ErrorOutline
                            ToolCallStatus.CANCELLED -> Icons.Outlined.Cancel
                            else -> Icons.Outlined.Build
                        },
                        contentDescription = null,
                        tint = statusColor,
                        modifier = Modifier.size(16.dp),
                    )
                }
                Text(
                    text = record.toolName,
                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = statusColor,
                )
            }
            if (record.summary.isNotBlank()) {
                Text(
                    text = record.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            PreviewReveal(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (record.argsPreview.isNotBlank()) {
                        LeftToRightContent {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = record.argsPreview,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    modifier = Modifier.padding(8.dp),
                                )
                            }
                        }
                    }
                    if (record.output.isNotBlank()) {
                        LeftToRightContent {
                            Text(
                                text = record.output.take(1_200),
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
            if (record.status == ToolCallStatus.PENDING_APPROVAL && onApprove != null && onDeny != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(onClick = onDeny, modifier = Modifier.testTag("tool_deny_button")) {
                        Text(stringResource(R.string.tool_approval_deny))
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = onApprove, modifier = Modifier.testTag("tool_approve_button")) {
                        Text(stringResource(R.string.tool_approval_approve))
                    }
                }
            }
        }
    }
}

/** Interactive prompt card for structured agent questions (ported from QuestionCard.kt). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun QuestionCard(
    prompt: AgentQuestionPrompt,
    onAnswer: (String) -> Unit,
) {
    val glass = LocalViviGlass.current
    var customDraft by remember(prompt.id) { mutableStateOf("") }
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = glass.glassSurfaceElevated,
        border = BorderStroke(1.dp, ViviViolet.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("agent_question_card"),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.HelpOutline, contentDescription = null, tint = ViviViolet, modifier = Modifier.size(18.dp))
                Text(prompt.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
            if (prompt.body.isNotBlank()) {
                Text(prompt.body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (prompt.options.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    prompt.options.forEach { opt ->
                        FilterChip(
                            selected = false,
                            onClick = { onAnswer(opt.value.ifBlank { opt.label }) },
                            label = { Text(opt.label) },
                        )
                    }
                }
            }
            if (prompt.allowCustomInput) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = customDraft,
                        onValueChange = { customDraft = it },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                    )
                    Button(
                        onClick = {
                            if (customDraft.isNotBlank()) onAnswer(customDraft.trim())
                        },
                        enabled = customDraft.isNotBlank(),
                    ) {
                        Text(stringResource(R.string.rich_form_submit))
                    }
                }
            }
        }
    }
}

/** Compact live step ticker (ported from InlineActivity / InlineResponsePreview / ActivityReader). */
@Composable
internal fun InlineActivityBanner(
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier,
) {
    val glass = LocalViviGlass.current
    Surface(
        shape = RoundedCornerShape(50),
        color = glass.glassSurface,
        border = BorderStroke(1.dp, glass.glassBorder),
        modifier = modifier.testTag("inline_activity_banner"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AnimatedAgentIcon(active = active, size = 18.dp, tint = ViviCyan)
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
