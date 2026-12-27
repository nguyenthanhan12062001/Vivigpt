package com.nexo.vivigpt.feature.chat.impl

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.DataSaverOn
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nexo.vivigpt.core.common.SmartContextBudget
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.theme.JetBrainsMonoFontFamily
import com.nexo.vivigpt.core.designsystem.theme.LocalViviGlass
import com.nexo.vivigpt.core.designsystem.theme.ViviCyan
import com.nexo.vivigpt.core.designsystem.theme.ViviIndigo
import com.nexo.vivigpt.core.designsystem.theme.ViviViolet

/**
 * Slim glassmorphic status pill under the chat header displaying session tokens,
 * cache hit rate, and context compression status.
 */
@Composable
internal fun ContextQuotaStrip(
    state: ChatUiState,
    onOpenSheet: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val visible = state.messages.isNotEmpty() && (state.sessionTotalTokens > 0L || state.compactionSummary.isNotBlank())
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
        modifier = modifier,
    ) {
        val glass = LocalViviGlass.current
        val scheme = MaterialTheme.colorScheme
        val totalText = SmartContextBudget.formatCompactTokens(state.sessionTotalTokens)
        val cachePct = state.cacheHitPercent

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.Center,
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = glass.glassSurfaceElevated.copy(alpha = 0.88f),
                border = BorderStroke(1.dp, glass.glassBorder),
                modifier = Modifier
                    .heightIn(min = 34.dp)
                    .clip(RoundedCornerShape(50))
                    .clickable(onClick = onOpenSheet)
                    .testTag("context_quota_strip"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = if (state.smartQuotaMode) Icons.Outlined.DataSaverOn else Icons.Outlined.Insights,
                        contentDescription = null,
                        tint = if (state.smartQuotaMode) ViviCyan else scheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = stringResource(R.string.quota_chip_tokens, totalText),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface,
                    )
                    if (cachePct > 0) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = glass.success.copy(alpha = 0.16f),
                        ) {
                            Text(
                                text = stringResource(R.string.quota_chip_cache, cachePct),
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                fontWeight = FontWeight.SemiBold,
                                color = glass.success,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                    if (state.compactionSummary.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = ViviViolet.copy(alpha = 0.16f),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Compress,
                                    contentDescription = null,
                                    tint = ViviViolet,
                                    modifier = Modifier.size(11.dp),
                                )
                                Text(
                                    text = stringResource(R.string.quota_chip_compacted),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = ViviViolet,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Detailed bottom sheet for inspecting session token breakdown, cache hit rate,
 * adaptive quota saver toggle, and one-tap extractive context compaction.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SessionQuotaSheet(
    state: ChatUiState,
    onDismiss: () -> Unit,
    onToggleSmartQuota: (Boolean) -> Unit,
    onCompactNow: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val glass = LocalViviGlass.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val savedTotal = state.sessionCachedTokens + state.lastSavedContextTokens
    val denominator = (state.sessionTotalTokens + state.lastSavedContextTokens).coerceAtLeast(1L)
    val savingsRatio = (savedTotal.toFloat() / denominator.toFloat()).coerceIn(0f, 1f)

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
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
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
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .background(
                                brush = Brush.linearGradient(listOf(ViviViolet.copy(alpha = 0.22f), ViviCyan.copy(alpha = 0.22f))),
                                shape = CircleShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Bolt,
                            contentDescription = null,
                            tint = ViviCyan,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Text(
                        text = stringResource(R.string.quota_sheet_title),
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

            // 3 Metric Tiles
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                QuotaMetricTile(
                    label = stringResource(R.string.quota_sheet_input),
                    value = SmartContextBudget.formatCompactTokens(state.sessionInputTokens),
                    accent = ViviViolet,
                    modifier = Modifier.weight(1f),
                )
                QuotaMetricTile(
                    label = stringResource(R.string.quota_sheet_output),
                    value = SmartContextBudget.formatCompactTokens(state.sessionOutputTokens),
                    accent = ViviCyan,
                    modifier = Modifier.weight(1f),
                )
                QuotaMetricTile(
                    label = stringResource(R.string.quota_sheet_cached),
                    value = SmartContextBudget.formatCompactTokens(state.sessionCachedTokens),
                    accent = glass.success,
                    modifier = Modifier.weight(1f),
                )
            }

            // Savings Progress Card
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = glass.glassSurfaceElevated,
                border = BorderStroke(1.dp, glass.glassBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.quota_sheet_savings),
                            style = MaterialTheme.typography.labelLarge,
                            color = scheme.onSurfaceVariant,
                        )
                        Text(
                            text = "~${SmartContextBudget.formatCompactTokens(savedTotal)} tok",
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                            fontWeight = FontWeight.Bold,
                            color = glass.success,
                        )
                    }
                    LinearProgressIndicator(
                        progress = { savingsRatio },
                        color = glass.success,
                        trackColor = scheme.outlineVariant.copy(alpha = 0.28f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(50)),
                    )
                }
            }

            // Adaptive Quota Saver Toggle Card
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = glass.glassSurfaceElevated,
                border = BorderStroke(1.dp, if (state.smartQuotaMode) ViviCyan.copy(alpha = 0.35f) else glass.glassBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .clickable { onToggleSmartQuota(!state.smartQuotaMode) }
                    .testTag("smart_quota_toggle_card"),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        tint = if (state.smartQuotaMode) ViviCyan else scheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp),
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = stringResource(R.string.quota_saver_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = stringResource(R.string.quota_saver_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = state.smartQuotaMode,
                        onCheckedChange = onToggleSmartQuota,
                    )
                }
            }

            if (state.compactionSummary.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = scheme.surfaceContainerHigh.copy(alpha = 0.7f),
                    border = BorderStroke(1.dp, glass.glassBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.quota_sheet_summary_title),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = ViviViolet,
                        )
                        Text(
                            text = state.compactionSummary,
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            maxLines = 5,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Button(
                onClick = {
                    onCompactNow()
                    onDismiss()
                },
                enabled = state.messages.size >= 4 && !state.isGenerating,
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ViviIndigo,
                    contentColor = Color.White,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("compact_context_button"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Compress,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.quota_sheet_compact_btn),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun QuotaMetricTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val glass = LocalViviGlass.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = glass.glassSurfaceElevated,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.24f)),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                fontWeight = FontWeight.Bold,
                color = accent,
            )
        }
    }
}
