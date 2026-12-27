package com.nexo.vivigpt.feature.chat.impl

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FormatQuote
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import com.nexo.vivigpt.core.designsystem.theme.ViviViolet
import com.nexo.vivigpt.core.model.ChatMessage
import com.nexo.vivigpt.core.model.WebCitation

@Composable
internal fun AssistantCitationsSection(
    citations: List<WebCitation>,
    sourcesExpanded: Boolean,
    inkColor: Color,
    onToggleExpanded: () -> Unit,
    onOpenCitation: (WebCitation) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val glass = LocalViviGlass.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(
            shape = RoundedCornerShape(50),
            color = scheme.surfaceContainerLow,
            border = BorderStroke(0.5.dp, glass.glassBorder),
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(50))
                .clickable(onClick = onToggleExpanded)
                .testTag("sources_summary_pill"),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy((-4).dp)) {
                    citations.take(3).forEachIndexed { idx, cit ->
                        val badgeColor = when (idx % 4) {
                            0 -> Color(0xFF4285F4)
                            1 -> Color(0xFFFFB020)
                            2 -> Color(0xFF22C55E)
                            else -> ViviViolet
                        }
                        val initial = cit.domain.ifBlank { cit.title }.firstOrNull()?.uppercaseChar()?.toString() ?: "W"
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .background(badgeColor.copy(alpha = 0.22f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = initial,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = badgeColor,
                            )
                        }
                    }
                }
                Text(
                    text = stringResource(R.string.chat_sources_pill_count, citations.size),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = inkColor,
                )
                Icon(
                    imageVector = if (sourcesExpanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    contentDescription = null,
                    tint = inkColor.copy(alpha = 0.7f),
                    modifier = Modifier.size(15.dp),
                )
            }
        }

        AnimatedVisibility(visible = sourcesExpanded) {
            val citationsScroll = rememberScrollState()
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(citationsScroll),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    citations.forEachIndexed { idx, citation ->
                        CitationChip(
                            citation = citation,
                            index = idx,
                            inkColor = inkColor,
                            onClick = { onOpenCitation(citation) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun AssistantMessageFooter(
    message: ChatMessage,
    cleanMarkdown: String,
    inkColor: Color,
    isSpeaking: Boolean,
    isGenerating: Boolean,
    showDeveloperMetrics: Boolean,
    onCopyPlain: (String) -> Unit,
    onCopy: (String) -> Unit,
    onToggleSpeak: (ChatMessage) -> Unit,
    onToggleSave: (ChatMessage) -> Unit,
    onRegenerate: (String) -> Unit,
    onSwitchVersion: (String, Int) -> Unit,
    onOpenTurnDetails: () -> Unit,
    onQuote: (String) -> Unit,
    onRetryWithModel: (String) -> Unit,
    onRequestDelete: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var moreActionsOpen by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (showDeveloperMetrics) {
            message.turnMetrics?.let { tm ->
                if (tm.inputTokens > 0L || tm.outputTokens > 0L) {
                    val cachedSuffix = if (tm.cachedTokens > 0L) {
                        " · " + stringResource(R.string.chat_turn_cached, tm.cachedTokens)
                    } else ""
                    val costSuffix = tm.estimatedCostUsd?.takeIf { it > 0.0 }?.let { usd ->
                        " · " + stringResource(R.string.chat_turn_cost, ModelPricing.formatUsd(usd))
                    }.orEmpty()
                    val offPeakSuffix = if (tm.isDeepSeekOffPeak) " · Off-Peak -50%" else ""
                    val fallbackSuffix = tm.fallbackModelUsed?.let { " · Fallback: $it" }.orEmpty()
                    Text(
                        text = stringResource(R.string.chat_turn_tokens, tm.inputTokens, tm.outputTokens) +
                            cachedSuffix + costSuffix + offPeakSuffix + fallbackSuffix,
                        style = MaterialTheme.typography.labelSmall,
                        color = inkColor.copy(alpha = 0.52f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                ActionPillButton(
                    icon = Icons.Outlined.ContentCopy,
                    contentDescription = stringResource(R.string.msg_copy),
                    inkColor = inkColor,
                    onClick = {
                        onCopyPlain(cleanMarkdown)
                        onCopy(cleanMarkdown)
                    },
                )
                ActionPillButton(
                    icon = if (isSpeaking) Icons.Outlined.StopCircle else Icons.AutoMirrored.Outlined.VolumeUp,
                    contentDescription = stringResource(
                        if (isSpeaking) R.string.msg_stop_reading else R.string.msg_read_aloud,
                    ),
                    inkColor = inkColor,
                    active = isSpeaking,
                    onClick = { onToggleSpeak(message) },
                )
                AnimatedSaveAnswerButton(
                    saved = message.isSaved,
                    onToggle = { onToggleSave(message) },
                )
                ActionPillButton(
                    icon = Icons.Outlined.Refresh,
                    contentDescription = stringResource(R.string.msg_regenerate),
                    inkColor = inkColor,
                    enabled = !isGenerating,
                    onClick = { onRegenerate(message.id) },
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (message.versions.size > 1) {
                    ActionPillButton(
                        icon = Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                        contentDescription = stringResource(R.string.msg_prev_version),
                        inkColor = inkColor,
                        enabled = !isGenerating && message.activeVersionIndex > 0,
                        onClick = { onSwitchVersion(message.id, message.activeVersionIndex - 1) },
                    )
                    Text(
                        text = stringResource(
                            R.string.msg_version_counter,
                            message.activeVersionIndex + 1,
                            message.versions.size,
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = inkColor.copy(alpha = 0.72f),
                    )
                    ActionPillButton(
                        icon = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                        contentDescription = stringResource(R.string.msg_next_version),
                        inkColor = inkColor,
                        enabled = !isGenerating && message.activeVersionIndex < message.versions.lastIndex,
                        onClick = { onSwitchVersion(message.id, message.activeVersionIndex + 1) },
                    )
                }

                Box {
                    ActionPillButton(
                        icon = Icons.Filled.MoreVert,
                        contentDescription = stringResource(R.string.chat_more_options),
                        inkColor = inkColor,
                        enabled = !isGenerating,
                        onClick = { moreActionsOpen = true },
                    )
                    DropdownMenu(
                        expanded = moreActionsOpen,
                        onDismissRequest = { moreActionsOpen = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.chat_turn_details_menu)) },
                            leadingIcon = { Icon(Icons.Outlined.Info, contentDescription = null) },
                            onClick = {
                                moreActionsOpen = false
                                onOpenTurnDetails()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.msg_quote_reply)) },
                            leadingIcon = { Icon(Icons.Outlined.FormatQuote, contentDescription = null) },
                            onClick = {
                                moreActionsOpen = false
                                onQuote(cleanMarkdown.take(160))
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.chat_retry_with_title)) },
                            leadingIcon = { Icon(Icons.Outlined.SmartToy, contentDescription = null) },
                            onClick = {
                                moreActionsOpen = false
                                onRetryWithModel(message.id)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.chat_delete_message), color = scheme.error) },
                            leadingIcon = { Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = scheme.error) },
                            onClick = {
                                moreActionsOpen = false
                                onRequestDelete()
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun AssistantTurnDetailsDialog(
    message: ChatMessage,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val tm = message.turnMetrics
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.chat_turn_details_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.chat_turn_details_model, message.modelDisplayName.ifBlank { "ViviGPT" }),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = stringResource(
                        R.string.chat_turn_details_provider,
                        message.turnMetrics?.provider?.name ?: "—",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
                if (tm != null && (tm.inputTokens > 0L || tm.outputTokens > 0L)) {
                    Text(
                        text = stringResource(
                            R.string.chat_turn_details_tokens,
                            tm.inputTokens,
                            tm.outputTokens,
                            tm.cachedTokens,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    tm.estimatedCostUsd?.takeIf { it > 0.0 }?.let { usd ->
                        Text(
                            text = stringResource(R.string.chat_turn_details_cost, ModelPricing.formatUsd(usd)),
                            style = MaterialTheme.typography.labelLarge,
                            color = ViviCyan,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    if (tm.isDeepSeekOffPeak) {
                        Text("Off-Peak -50%", style = MaterialTheme.typography.labelSmall, color = scheme.primary)
                    }
                    tm.fallbackModelUsed?.let { fb ->
                        Text("Fallback: $fb", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                    }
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

@Composable
private fun ActionPillButton(
    icon: ImageVector,
    contentDescription: String,
    inkColor: Color,
    active: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(36.dp)
            .clip(CircleShape)
            .background(if (active) ViviViolet.copy(alpha = 0.14f) else Color.Transparent)
            .clickable(enabled = enabled, onClick = onClick),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = when {
                !enabled -> inkColor.copy(alpha = 0.28f)
                active -> ViviViolet
                else -> inkColor.copy(alpha = 0.65f)
            },
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun CitationChip(
    citation: WebCitation,
    index: Int,
    inkColor: Color,
    onClick: () -> Unit,
) {
    val badgeColor = when (index % 4) {
        0 -> Color(0xFF4285F4)
        1 -> Color(0xFFFFB020)
        2 -> Color(0xFF6B7280)
        else -> ViviViolet
    }
    val initial = citation.domain.ifBlank { citation.title }.firstOrNull()?.uppercaseChar()?.toString() ?: "W"
    Surface(
        shape = RoundedCornerShape(50),
        color = inkColor.copy(alpha = 0.06f),
        border = BorderStroke(1.dp, inkColor.copy(alpha = 0.12f)),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(start = 6.dp, end = 10.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .background(badgeColor.copy(alpha = 0.2f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = initial,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = badgeColor,
                )
            }
            Text(
                text = citation.domain.ifBlank { citation.title },
                style = MaterialTheme.typography.labelMedium,
                color = inkColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                contentDescription = stringResource(R.string.msg_open_source),
                tint = ViviViolet,
                modifier = Modifier.size(12.dp),
            )
        }
    }
}
