package com.nexo.vivigpt.feature.settings.impl

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.theme.LocalViviGlass
import com.nexo.vivigpt.core.llm.GeminiByokProtocol
import com.nexo.vivigpt.core.model.GeminiKeyHealthStatus
import com.nexo.vivigpt.core.model.GeminiVerificationReport

@Composable
internal fun ByokVerificationReportSection(
    report: GeminiVerificationReport,
) {
    val glass = LocalViviGlass.current
    val scheme = MaterialTheme.colorScheme
    if (report.validKeyCount > 0 && !report.selectedModelFound) {
        Text(
            text = stringResource(R.string.providers_byok_model_missing_warn),
            style = MaterialTheme.typography.labelSmall,
            color = glass.warning,
        )
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        report.keyResults.forEach { item ->
            val statusColor = when (item.status) {
                GeminiKeyHealthStatus.VALID -> glass.success
                GeminiKeyHealthStatus.QUOTA_EXCEEDED -> glass.warning
                else -> scheme.error
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = item.maskedKey,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                )
                Text(
                    text = "${item.status.name} · ${item.message}",
                    style = MaterialTheme.typography.labelSmall,
                    color = statusColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
internal fun ByokDiagnosticsCard(
    modelId: String,
    apiKey: String,
    pingResult: String?,
    pingIsError: Boolean,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
) {
    val glass = LocalViviGlass.current
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = glass.glassSurfaceElevated,
        border = BorderStroke(1.dp, glass.glassBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onToggleExpanded)
            .testTag("byok_diagnostics_toggle"),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    Icons.Outlined.BugReport,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = stringResource(R.string.providers_byok_diagnostics),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    contentDescription = null,
                )
            }
            if (expanded || pingResult != null) {
                val maskedKey = GeminiByokProtocol.maskApiKey(apiKey)
                Text(
                    text = "Endpoint: v1beta/models/$modelId:streamGenerateContent?alt=sse\nKey: $maskedKey",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = scheme.onSurfaceVariant,
                )
                pingResult?.let { ping ->
                    Text(
                        text = ping,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = if (pingIsError) scheme.error else glass.success,
                        modifier = Modifier.testTag("byok_ping_result"),
                    )
                }
            }
        }
    }
}
