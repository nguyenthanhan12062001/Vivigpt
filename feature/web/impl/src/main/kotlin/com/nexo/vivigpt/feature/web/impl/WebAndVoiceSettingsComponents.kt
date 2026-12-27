package com.nexo.vivigpt.feature.web.impl

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.model.SearchDepth
import com.nexo.vivigpt.core.model.SearchProviderKind

@Composable
internal fun searchProviderLabel(provider: SearchProviderKind): String = when (provider) {
    SearchProviderKind.KEYLESS -> stringResource(R.string.web_provider_keyless)
    SearchProviderKind.TAVILY -> stringResource(R.string.web_provider_tavily)
    SearchProviderKind.EXA -> stringResource(R.string.web_provider_exa)
    SearchProviderKind.BRAVE -> stringResource(R.string.web_provider_brave)
    SearchProviderKind.SERPER -> stringResource(R.string.web_provider_serper)
    SearchProviderKind.SERPAPI -> stringResource(R.string.web_provider_serpapi)
    SearchProviderKind.JINA -> stringResource(R.string.web_provider_jina)
    SearchProviderKind.FIRECRAWL -> stringResource(R.string.web_provider_firecrawl)
    SearchProviderKind.PERPLEXITY -> stringResource(R.string.web_provider_perplexity)
}

@Composable
internal fun SectionHeader(
    icon: ImageVector,
    title: String,
    subtitle: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp),
        )
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag),
        )
    }
}

@Composable
internal fun depthLabel(depth: SearchDepth): String = when (depth) {
    SearchDepth.OFF -> stringResource(R.string.chat_search_depth_off)
    SearchDepth.INSTANT -> stringResource(R.string.chat_search_depth_instant)
    SearchDepth.AUTO -> stringResource(R.string.chat_search_depth_auto)
    SearchDepth.DEEP -> stringResource(R.string.chat_search_depth_deep)
    SearchDepth.DEEP_RESEARCH -> stringResource(R.string.chat_search_depth_research)
    SearchDepth.MAX_RESEARCH -> stringResource(R.string.chat_search_depth_max)
}
