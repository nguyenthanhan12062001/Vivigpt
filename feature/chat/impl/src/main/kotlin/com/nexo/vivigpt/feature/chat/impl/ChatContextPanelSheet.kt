package com.nexo.vivigpt.feature.chat.impl

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nexo.vivigpt.core.common.ContextBreakdownCalculator
import com.nexo.vivigpt.core.common.ModelPricing
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.theme.LocalViviGlass
import com.nexo.vivigpt.core.designsystem.theme.ViviCyan
import com.nexo.vivigpt.core.designsystem.theme.ViviIndigo
import com.nexo.vivigpt.core.designsystem.theme.ViviViolet
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun ContextPanelSheet(
    state: ChatUiState,
    onCompactNow: () -> Unit,
    onSelectAutoCompact: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val glass = LocalViviGlass.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showSummaryText by remember { mutableStateOf(false) }

    val breakdown = remember(
        state.messages,
        state.compactionSummary,
        state.composerText,
        state.pendingAttachments.size,
        state.activeContextWindow,
    ) {
        ContextBreakdownCalculator.compute(
            messages = state.messages,
            compactionSummary = state.compactionSummary,
            draftText = state.composerText,
            pendingAttachmentCount = state.pendingAttachments.size,
            systemBaselineChars = 900,
            contextWindow = state.activeContextWindow,
        )
    }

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

    val animatedProgress by animateFloatAsState(
        targetValue = breakdown.usedRatio,
        animationSpec = tween(550),
        label = "contextDial",
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = scheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .testTag("context_panel_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.chat_context_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "${state.activeModelLabel} · ${state.messages.size} msgs",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.msg_compaction_close))
                }
            }

            // Circular gauge + window headroom
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = glass.glassSurfaceElevated,
                border = BorderStroke(1.dp, glass.glassBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(72.dp)) {
                        CircularProgressIndicator(
                            progress = { animatedProgress },
                            modifier = Modifier.size(72.dp),
                            strokeWidth = 7.dp,
                            strokeCap = StrokeCap.Round,
                            color = when {
                                breakdown.usedRatio >= 0.85f -> scheme.error
                                breakdown.usedRatio >= 0.65f -> ViviViolet
                                else -> ViviCyan
                            },
                            trackColor = scheme.outlineVariant.copy(alpha = 0.28f),
                        )
                        Text(
                            text = "${(breakdown.usedRatio * 100f).toInt()}%",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = scheme.onSurface,
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = stringResource(
                                R.string.chat_context_used_of,
                                formatCompactTokens(breakdown.totalUsedTokens),
                                formatCompactTokens(breakdown.contextWindow),
                            ),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = stringResource(
                                R.string.chat_context_free_tokens,
                                formatCompactTokens(breakdown.freeTokens),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Segmented context bar + category legend
            val segments = listOf(
                Triple(stringResource(R.string.chat_ctx_seg_user), breakdown.userMessagesTokens, ViviViolet),
                Triple(stringResource(R.string.chat_ctx_seg_assistant), breakdown.assistantMessagesTokens, ViviCyan),
                Triple(stringResource(R.string.chat_ctx_seg_media), breakdown.mediaAndDocsTokens, Color(0xFFFFB020)),
                Triple(stringResource(R.string.chat_ctx_seg_web), breakdown.webGroundingTokens, Color(0xFF4CE0B3)),
                Triple(
                    stringResource(R.string.chat_ctx_seg_system),
                    breakdown.systemAndAgentTokens + breakdown.compactionSummaryTokens + breakdown.draftTokens,
                    ViviIndigo,
                ),
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(50))
                        .background(scheme.surfaceVariant.copy(alpha = 0.5f)),
                ) {
                    val windowF = breakdown.contextWindow.toFloat().coerceAtLeast(1f)
                    segments.forEach { (_, tokens, color) ->
                        val frac = (tokens.toFloat() / windowF).coerceIn(0f, 1f)
                        if (frac > 0.005f) {
                            Box(
                                modifier = Modifier
                                    .weight(frac)
                                    .fillMaxHeight()
                                    .background(color),
                            )
                        }
                    }
                    val freeFrac = (breakdown.freeTokens.toFloat() / windowF).coerceIn(0f, 1f)
                    if (freeFrac > 0.005f) {
                        Spacer(modifier = Modifier.weight(freeFrac))
                    }
                }

                segments.filter { it.second > 0L }.forEach { (label, tokens, color) ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(color),
                            )
                            Text(label, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                        }
                        Text(
                            text = formatCompactTokens(tokens),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }

            if (breakdown.usedRatio >= 0.65f && state.messages.size >= 4) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = scheme.secondaryContainer.copy(alpha = 0.45f),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.Info, contentDescription = null, tint = scheme.secondary, modifier = Modifier.size(18.dp))
                        Text(
                            text = stringResource(R.string.chat_context_hint_compact),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurface,
                        )
                    }
                }
            }

            HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.45f))

            // Session token totals & cost
            Text(
                text = stringResource(R.string.chat_session_usage_heading),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            val cachePct = if (state.sessionInputTokens > 0L) {
                ((state.sessionCachedTokens * 100.0) / state.sessionInputTokens).toInt().coerceIn(0, 100)
            } else {
                0
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ContextStatTile(
                    label = stringResource(R.string.chat_stat_input),
                    value = formatCompactTokens(state.sessionInputTokens),
                    modifier = Modifier.weight(1f),
                )
                ContextStatTile(
                    label = stringResource(R.string.chat_stat_output),
                    value = formatCompactTokens(state.sessionOutputTokens),
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ContextStatTile(
                    label = stringResource(R.string.chat_stat_cached),
                    value = "${formatCompactTokens(state.sessionCachedTokens)} ($cachePct%)",
                    modifier = Modifier.weight(1f),
                )
                ContextStatTile(
                    label = stringResource(R.string.chat_stat_cost),
                    value = estCost?.let { ModelPricing.formatUsd(it) } ?: "$0.00",
                    accentColor = ViviCyan,
                    modifier = Modifier.weight(1f),
                )
            }

            // Auto-compact threshold chips
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.chat_autocompact_label),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                val thresholds = listOf(0, 16_000, 24_000, 48_000)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    thresholds.forEach { t ->
                        FilterChip(
                            selected = state.settings.autoCompactTokens == t,
                            onClick = { onSelectAutoCompact(t) },
                            label = { Text(if (t == 0) stringResource(R.string.chat_autocompact_off) else "${t / 1000}K") },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }
            }

            if (state.compactionSummary.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = glass.glassSurfaceElevated,
                    border = BorderStroke(1.dp, glass.glassBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { showSummaryText = !showSummaryText },
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = ViviViolet, modifier = Modifier.size(16.dp))
                                Text(
                                    text = stringResource(R.string.chat_compaction_summary_title),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            Text(
                                text = stringResource(if (showSummaryText) R.string.chat_hide_error_details else R.string.chat_show_error_details),
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.primary,
                            )
                        }
                        AnimatedVisibility(visible = showSummaryText) {
                            Text(
                                text = state.compactionSummary,
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                                maxLines = 12,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            if (state.messages.size >= 4) {
                FilledTonalButton(
                    onClick = {
                        onCompactNow()
                        onDismiss()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("context_compact_button"),
                ) {
                    Icon(Icons.Outlined.Compress, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.chat_compact_now))
                }
            }
        }
    }
}

@Composable
private fun ContextStatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    accentColor: Color? = null,
) {
    val glass = LocalViviGlass.current
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = glass.glassSurfaceElevated,
        border = BorderStroke(1.dp, glass.glassBorder),
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = accentColor ?: scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun formatCompactTokens(tokens: Long): String = when {
    tokens >= 1_000_000L -> String.format(Locale.getDefault(), "%.2fM", tokens / 1_000_000.0)
    tokens >= 1_000L -> String.format(Locale.getDefault(), "%.1fK", tokens / 1_000.0)
    else -> tokens.toString()
}
