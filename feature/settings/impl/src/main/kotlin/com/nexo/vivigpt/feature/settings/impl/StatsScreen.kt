package com.nexo.vivigpt.feature.settings.impl

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.components.ViviAmbientBackground
import com.nexo.vivigpt.core.designsystem.components.ViviGlassCard
import com.nexo.vivigpt.core.designsystem.components.ViviSubScreenTopBar
import com.nexo.vivigpt.core.designsystem.theme.JetBrainsMonoFontFamily
import com.nexo.vivigpt.core.designsystem.theme.ViviCyan
import com.nexo.vivigpt.core.designsystem.theme.ViviIndigo
import com.nexo.vivigpt.core.designsystem.theme.ViviViolet
import com.nexo.vivigpt.core.model.ProviderUsageMetric
import com.nexo.vivigpt.core.model.StatsPeriod
import java.util.Locale

private enum class UsageSortMode { TOKENS, REQUESTS }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var sortMode by rememberSaveable { mutableStateOf(UsageSortMode.TOKENS) }

    val metrics = remember(state.usageMetrics, sortMode) {
        when (sortMode) {
            UsageSortMode.TOKENS -> state.usageMetrics.sortedByDescending { it.inputTokens + it.outputTokens }
            UsageSortMode.REQUESTS -> state.usageMetrics.sortedByDescending { it.requests }
        }
    }
    val totalInput = metrics.sumOf { it.inputTokens }
    val totalOutput = metrics.sumOf { it.outputTokens }
    val totalCached = metrics.sumOf { it.cachedTokens }
    val totalRequests = metrics.sumOf { it.requests }
    val totalTokens = totalInput + totalOutput
    val cacheHitRate = if (totalInput > 0L) {
        String.format(Locale.getDefault(), "%.1f%%", (totalCached.toDouble() / totalInput.toDouble()) * 100.0)
    } else {
        "—"
    }
    val maxMetricVal = when (sortMode) {
        UsageSortMode.TOKENS -> metrics.maxOfOrNull { it.inputTokens + it.outputTokens }?.coerceAtLeast(1L) ?: 1L
        UsageSortMode.REQUESTS -> metrics.maxOfOrNull { it.requests.toLong() }?.coerceAtLeast(1L) ?: 1L
    }

    ViviAmbientBackground {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0),
            topBar = {
                ViviSubScreenTopBar(
                    title = stringResource(R.string.stats_title),
                    onBack = onBack,
                )
            },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .navigationBarsPadding()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
                contentAlignment = Alignment.TopCenter,
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 820.dp)
                        .testTag("stats_list"),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item {
                        if (LocalDensity.current.fontScale > 1.2f) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                StatsPeriod.entries.chunked(2).forEach { pair ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        pair.forEach { period ->
                                            FilterChip(
                                                selected = state.statsPeriod == period,
                                                onClick = { viewModel.onEvent(SettingsUiEvent.SelectStatsPeriod(period)) },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 48.dp),
                                                label = {
                                                    Text(
                                                        text = periodLabel(period),
                                                        modifier = Modifier.fillMaxWidth(),
                                                        textAlign = TextAlign.Center,
                                                    )
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                StatsPeriod.entries.forEachIndexed { idx, period ->
                                    SegmentedButton(
                                        selected = state.statsPeriod == period,
                                        onClick = { viewModel.onEvent(SettingsUiEvent.SelectStatsPeriod(period)) },
                                        icon = {},
                                        shape = SegmentedButtonDefaults.itemShape(idx, StatsPeriod.entries.size),
                                    ) {
                                        Text(
                                            text = periodLabel(period),
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item {
                        ViviGlassCard(shape = RoundedCornerShape(24.dp)) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.stats_total_tokens),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = formatCompactCount(totalTokens),
                                    style = MaterialTheme.typography.displayMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = stringResource(R.string.stats_requests_count, totalRequests),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                HorizontalDivider(
                                    modifier = Modifier.padding(vertical = 4.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = stringResource(R.string.stats_cache_hit_rate),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = cacheHitRate,
                                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                        fontWeight = FontWeight.Bold,
                                        color = ViviCyan,
                                    )
                                }
                            }
                        }
                    }

                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            SmallMetricTile(
                                label = stringResource(R.string.stats_input_tokens),
                                value = formatCompactCount(totalInput),
                                modifier = Modifier.weight(1f),
                            )
                            SmallMetricTile(
                                label = stringResource(R.string.stats_output_tokens),
                                value = formatCompactCount(totalOutput),
                                modifier = Modifier.weight(1f),
                            )
                            SmallMetricTile(
                                label = stringResource(R.string.stats_cache_hit),
                                value = formatCompactCount(totalCached),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(R.string.stats_by_provider),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilterChip(
                                    selected = sortMode == UsageSortMode.TOKENS,
                                    onClick = { sortMode = UsageSortMode.TOKENS },
                                    label = { Text(stringResource(R.string.stats_sort_tokens)) },
                                )
                                FilterChip(
                                    selected = sortMode == UsageSortMode.REQUESTS,
                                    onClick = { sortMode = UsageSortMode.REQUESTS },
                                    label = { Text(stringResource(R.string.stats_sort_requests)) },
                                )
                            }
                        }
                    }

                    if (metrics.isEmpty()) {
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 32.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Icon(
                                    Icons.Outlined.BarChart,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                    modifier = Modifier.size(48.dp),
                                )
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = stringResource(R.string.stats_empty),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    } else {
                        items(metrics, key = { "${it.provider.name}_${it.modelId}" }) { row ->
                            ProviderUsageRow(
                                metric = row,
                                sortMode = sortMode,
                                maxValue = maxMetricVal,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SmallMetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    ViviGlassCard(modifier = modifier, shape = RoundedCornerShape(18.dp)) {
        Column(
            modifier = Modifier.padding(12.dp),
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
            )
        }
    }
}

@Composable
private fun ProviderUsageRow(
    metric: ProviderUsageMetric,
    sortMode: UsageSortMode,
    maxValue: Long,
) {
    val total = metric.inputTokens + metric.outputTokens
    val ratio = when (sortMode) {
        UsageSortMode.TOKENS -> total.toFloat() / maxValue.toFloat()
        UsageSortMode.REQUESTS -> metric.requests.toFloat() / maxValue.toFloat()
    }.coerceIn(0f, 1f)

    ViviGlassCard(shape = RoundedCornerShape(20.dp)) {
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
                    text = metric.modelId,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${formatCompactCount(total)} tok",
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.6f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(ratio.coerceAtLeast(0.03f))
                        .height(8.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Brush.horizontalGradient(listOf(ViviIndigo, ViviViolet, ViviCyan))),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = metric.provider.name,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "${metric.requests} req • ${formatCompactCount(metric.inputTokens)} in / ${formatCompactCount(metric.outputTokens)} out",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun formatCompactCount(value: Long): String = when {
    value >= 1_000_000L -> String.format(Locale.getDefault(), "%.1fM", value / 1_000_000.0)
    value >= 1_000L -> String.format(Locale.getDefault(), "%.1fK", value / 1_000.0)
    else -> value.toString()
}

@Composable
private fun periodLabel(period: StatsPeriod): String = when (period) {
    StatsPeriod.TODAY -> stringResource(R.string.stats_range_today)
    StatsPeriod.WEEK -> stringResource(R.string.stats_range_week)
    StatsPeriod.MONTH -> stringResource(R.string.stats_range_month)
    StatsPeriod.ALL -> stringResource(R.string.stats_range_all)
}
