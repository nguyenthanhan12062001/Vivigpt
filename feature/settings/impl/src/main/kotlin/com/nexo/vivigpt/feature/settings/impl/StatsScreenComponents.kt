package com.nexo.vivigpt.feature.settings.impl

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nexo.vivigpt.core.common.ModelPricing
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.components.ViviGlassCard
import com.nexo.vivigpt.core.designsystem.theme.JetBrainsMonoFontFamily
import com.nexo.vivigpt.core.designsystem.theme.ViviCyan
import com.nexo.vivigpt.core.designsystem.theme.ViviIndigo
import com.nexo.vivigpt.core.designsystem.theme.ViviViolet
import com.nexo.vivigpt.core.model.CatalogModelInfo
import com.nexo.vivigpt.core.model.ProviderUsageMetric
import com.nexo.vivigpt.core.model.StatsPeriod
import java.util.Locale

internal enum class UsageSortMode { TOKENS, REQUESTS, COST }

@Composable
internal fun SmallMetricTile(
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
internal fun ProviderUsageRow(
    metric: ProviderUsageMetric,
    sortMode: UsageSortMode,
    maxValue: Long,
    maxCostUsd: Double,
    modelsDevMap: Map<String, CatalogModelInfo>,
) {
    val total = metric.inputTokens + metric.outputTokens
    val rowCost = ModelPricing.estimateTurnCostUsd(
        modelId = metric.modelId,
        provider = metric.provider,
        inputTokens = metric.inputTokens,
        outputTokens = metric.outputTokens,
        cachedTokens = metric.cachedTokens,
        cacheWriteTokens = metric.cacheWriteTokens,
        dynamicOverrides = modelsDevMap,
    )
    val ratio = when (sortMode) {
        UsageSortMode.TOKENS -> total.toFloat() / maxValue.toFloat()
        UsageSortMode.REQUESTS -> metric.requests.toFloat() / maxValue.toFloat()
        UsageSortMode.COST -> ((rowCost ?: 0.0) / maxCostUsd).toFloat()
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
                val costLabel = rowCost?.let { " · ${ModelPricing.formatUsd(it)}" }.orEmpty()
                Text(
                    text = "${metric.requests} req • ${formatCompactCount(metric.inputTokens)} in / ${formatCompactCount(metric.outputTokens)} out$costLabel",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

internal fun formatCompactCount(value: Long): String = when {
    value >= 1_000_000L -> String.format(Locale.getDefault(), "%.1fM", value / 1_000_000.0)
    value >= 1_000L -> String.format(Locale.getDefault(), "%.1fK", value / 1_000.0)
    else -> value.toString()
}

@Composable
internal fun periodLabel(period: StatsPeriod): String = when (period) {
    StatsPeriod.TODAY -> stringResource(R.string.stats_range_today)
    StatsPeriod.WEEK -> stringResource(R.string.stats_range_week)
    StatsPeriod.MONTH -> stringResource(R.string.stats_range_month)
    StatsPeriod.ALL -> stringResource(R.string.stats_range_all)
}
