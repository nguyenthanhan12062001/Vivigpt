package com.nexo.vivigpt.feature.chat.impl

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nexo.vivigpt.core.common.ContextHygiene
import com.nexo.vivigpt.core.common.PausedReasonParser
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.components.ViviDotLoading
import com.nexo.vivigpt.core.designsystem.theme.LocalViviGlass
import com.nexo.vivigpt.core.designsystem.theme.ViviCyan
import com.nexo.vivigpt.core.model.ChatMessage
import com.nexo.vivigpt.core.model.TurnActivityStep
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
internal fun AgentStatusBar(
    statusText: String?,
    isGenerating: Boolean,
) {
    val scheme = MaterialTheme.colorScheme
    val glass = LocalViviGlass.current
    AnimatedVisibility(
        visible = isGenerating && !statusText.isNullOrBlank(),
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .testTag("agent_status_bar"),
            shape = RoundedCornerShape(14.dp),
            color = glass.glassSurfaceElevated,
            border = BorderStroke(1.dp, glass.glassBorder),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ViviDotLoading(color = ViviCyan)
                Text(
                    text = statusText.orEmpty(),
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
internal fun ChatThinkingAndActivityPill(
    message: ChatMessage,
    liveSteps: List<TurnActivityStep>,
    activeTurnStartedAtMs: Long,
) {
    val glass = LocalViviGlass.current
    val scheme = MaterialTheme.colorScheme
    var expanded by remember(message.id) { mutableStateOf(false) }

    var liveElapsedMs by remember(message.id, message.isStreaming, activeTurnStartedAtMs) {
        mutableLongStateOf(
            if (message.isStreaming && activeTurnStartedAtMs > 0L) {
                (System.currentTimeMillis() - activeTurnStartedAtMs).coerceAtLeast(0L)
            } else {
                message.reasoningDurationMs
            },
        )
    }

    LaunchedEffect(message.isStreaming, activeTurnStartedAtMs) {
        if (message.isStreaming) {
            val base = if (activeTurnStartedAtMs > 0L) activeTurnStartedAtMs else System.currentTimeMillis()
            while (true) {
                liveElapsedMs = (System.currentTimeMillis() - base).coerceAtLeast(100L)
                delay(200L)
            }
        } else {
            liveElapsedMs = message.reasoningDurationMs
        }
    }

    val effectiveElapsed = if (message.isStreaming) liveElapsedMs else message.reasoningDurationMs
    val durationSec = String.format(
        Locale.getDefault(),
        "%.1fs",
        effectiveElapsed.coerceAtLeast(200L) / 1000.0,
    )
    val stoppedByUser = !message.isStreaming && (
        message.turnMetrics?.stoppedByUser == true ||
            (message.text.isBlank() && !message.isError)
        )
    val steps = if (message.isStreaming && liveSteps.isNotEmpty()) {
        liveSteps
    } else {
        message.turnMetrics?.activitySteps.orEmpty()
    }
    val reasoningTokens = remember(message.reasoningText, message.turnMetrics) {
        val recorded = message.turnMetrics?.reasoningTokens ?: 0L
        if (recorded > 0L) recorded else ContextHygiene.estimateTokenCount(message.reasoningText, 0)
    }

    val pillLabel = when {
        message.isStreaming -> {
            if (reasoningTokens > 0L) {
                stringResource(R.string.msg_thinking_live_metrics, durationSec, reasoningTokens)
            } else {
                stringResource(R.string.msg_thinking_live_elapsed, durationSec)
            }
        }
        stoppedByUser -> stringResource(R.string.msg_generation_stopped)
        message.citations.isNotEmpty() -> stringResource(
            R.string.msg_reasoning_summary,
            message.citations.size,
            durationSec,
        )
        else -> stringResource(R.string.msg_reasoning_only, durationSec)
    }

    val cornerRadius by androidx.compose.animation.core.animateDpAsState(
        targetValue = if (expanded) 14.dp else 18.dp,
        label = "thinking_card_corner",
    )

    Box(
        modifier = Modifier
            .then(if (expanded) Modifier.fillMaxWidth() else Modifier)
            .minimumInteractiveComponentSize()
            .clickable { expanded = !expanded }
            .testTag("thinking_activity_pill"),
        contentAlignment = Alignment.CenterStart,
    ) {
        Surface(
            shape = RoundedCornerShape(cornerRadius),
            color = glass.glassSurfaceElevated,
            border = BorderStroke(0.75.dp, glass.glassBorder),
            modifier = Modifier
                .animateContentSize()
                .then(if (expanded) Modifier.fillMaxWidth() else Modifier),
        ) {
            Column(modifier = if (expanded) Modifier.fillMaxWidth() else Modifier) {
                Row(
                    modifier = Modifier
                        .then(if (expanded) Modifier.fillMaxWidth() else Modifier)
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    when {
                        message.isStreaming -> ViviDotLoading(
                            color = scheme.primary,
                            modifier = Modifier.scale(0.72f),
                        )
                        stoppedByUser -> Icon(
                            imageVector = Icons.Outlined.StopCircle,
                            contentDescription = null,
                            tint = scheme.onSurfaceVariant,
                            modifier = Modifier.size(12.dp),
                        )
                        message.isError -> Icon(
                            imageVector = Icons.Outlined.ErrorOutline,
                            contentDescription = null,
                            tint = scheme.error,
                            modifier = Modifier.size(12.dp),
                        )
                        else -> Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            tint = glass.success,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                    Text(
                        text = pillLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = if (expanded) Modifier.weight(1f) else Modifier,
                    )
                    Icon(
                        imageVector = if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                        contentDescription = null,
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp),
                    )
                }

            AnimatedVisibility(visible = expanded) {
                val reasoningScroll = rememberScrollState()
                val railColor = scheme.outlineVariant.copy(alpha = 0.7f)
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(thickness = 0.5.dp, color = glass.glassBorder)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp)
                            .containChatDetailScroll()
                            .verticalScroll(reasoningScroll)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (steps.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                steps.forEach { step ->
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(
                                            imageVector = when {
                                                step.isError -> Icons.Outlined.ErrorOutline
                                                step.done -> Icons.Filled.Check
                                                else -> Icons.Outlined.SmartToy
                                            },
                                            contentDescription = null,
                                            tint = when {
                                                step.isError -> scheme.error
                                                step.done -> glass.success
                                                else -> scheme.primary
                                            },
                                            modifier = Modifier.size(13.dp),
                                        )
                                        Text(
                                            text = if (step.detail.isNotBlank()) "${step.label} · ${step.detail}" else step.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = scheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }

                        val hasReasoning = message.reasoningText.isNotBlank()
                        val modelLabel = message.modelDisplayName.ifBlank { "ViviGpt" }
                        if (hasReasoning) {
                            if (steps.isNotEmpty()) {
                                HorizontalDivider(thickness = 0.5.dp, color = glass.glassBorder)
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .drawBehind {
                                        drawLine(
                                            color = railColor,
                                            start = Offset(2.dp.toPx(), 2.dp.toPx()),
                                            end = Offset(2.dp.toPx(), size.height - 2.dp.toPx()),
                                            strokeWidth = 2.dp.toPx(),
                                        )
                                    }
                                    .padding(start = 10.dp),
                            ) {
                                Text(
                                    text = message.reasoningText,
                                    style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                        } else if (steps.isEmpty() || steps.none { it.label.contains(modelLabel, ignoreCase = true) }) {
                            val metaLabel = if (reasoningTokens > 0L) {
                                "$modelLabel • $durationSec • $reasoningTokens tok"
                            } else {
                                "$modelLabel • $durationSec"
                            }
                            Text(
                                text = metaLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontStyle = FontStyle.Italic),
                                color = scheme.onSurfaceVariant.copy(alpha = 0.72f),
                                modifier = Modifier.padding(start = 19.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
}

@Composable
internal fun ErrorPausedCardContent(
    message: ChatMessage,
    isGenerating: Boolean,
    onRetry: () -> Unit,
    onSwitchModel: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val rawCandidate = message.turnMetrics?.rawErrorDetail?.takeIf { it.isNotBlank() } ?: message.text
    val summary = remember(message.text, rawCandidate) {
        PausedReasonParser.parse(rawCandidate)
    }
    var detailsExpanded by remember(message.id) { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.ErrorOutline,
                contentDescription = null,
                tint = scheme.onErrorContainer,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = message.text.ifBlank { summary.headline },
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = scheme.onErrorContainer,
            )
        }

        if (summary.hasMore && summary.detail != message.text) {
            TextButton(
                onClick = { detailsExpanded = !detailsExpanded },
                modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
                Text(
                    text = stringResource(
                        if (detailsExpanded) R.string.chat_hide_error_details else R.string.chat_show_error_details,
                    ),
                    color = scheme.onErrorContainer,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
            AnimatedVisibility(visible = detailsExpanded) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = scheme.onErrorContainer.copy(alpha = 0.08f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    SelectionContainer {
                        Text(
                            text = summary.detail,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = scheme.onErrorContainer.copy(alpha = 0.9f),
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(
                onClick = onRetry,
                enabled = !isGenerating,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("retry_error_button"),
            ) {
                Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(text = stringResource(R.string.chat_retry_reply))
            }
            FilledTonalButton(
                onClick = onSwitchModel,
                enabled = !isGenerating,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Icon(Icons.Outlined.SmartToy, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(text = stringResource(R.string.chat_limit_switch))
            }
        }
    }
}
