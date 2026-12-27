package com.nexo.vivigpt.feature.chat.impl

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nexo.vivigpt.core.common.RichNode
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.theme.JetBrainsMonoFontFamily
import com.nexo.vivigpt.core.designsystem.theme.ViviCyan
import com.nexo.vivigpt.core.designsystem.theme.ViviIndigo
import com.nexo.vivigpt.core.designsystem.theme.ViviViolet
import com.nexo.vivigpt.core.model.WebCitation

// --- Specialized Components ---

@Composable
internal fun RichCitationNode(
    node: RichNode.Citation,
    inkColor: Color,
    onOpenCitation: (WebCitation) -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable {
                onOpenCitation(
                    WebCitation(
                        title = node.title,
                        url = node.url,
                        domain = node.domain,
                        snippet = node.snippet,
                    ),
                )
            }
            .padding(horizontal = 6.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(Icons.Outlined.Link, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = if (node.index > 0) "[${node.index}] ${node.title}" else node.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = accent,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = listOf(node.domain, node.snippet.takeIf { it.isNotBlank() }).filterNotNull().joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(15.dp),
        )
    }
}

@Composable
internal fun RichEntityLinkNode(
    node: RichNode.EntityLink,
    inkColor: Color,
    callbacks: RichUiActionCallbacks,
) {
    val accent = when (node.entityType) {
        "person" -> ViviViolet
        "place" -> Color(0xFF10B981)
        "org", "product" -> ViviCyan
        else -> MaterialTheme.colorScheme.primary
    }
    Surface(
        shape = RoundedCornerShape(50),
        color = accent.copy(alpha = 0.11f),
        border = BorderStroke(0.5.dp, accent.copy(alpha = 0.3f)),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(50))
            .clickable {
                when {
                    node.prompt.isNotBlank() -> callbacks.onSendPrompt(node.prompt)
                    node.url.isNotBlank() -> callbacks.onOpenUrl(node.url)
                    else -> callbacks.onSendPrompt(node.label)
                }
            },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(Icons.Outlined.Tag, contentDescription = null, tint = accent, modifier = Modifier.size(15.dp))
            Text(node.label, style = MaterialTheme.typography.labelLarge, color = inkColor)
        }
    }
}

@Composable
internal fun RichFileReferenceNode(
    node: RichNode.FileReference,
    inkColor: Color,
    onCopy: (String) -> Unit,
) {
    var expanded by remember(node.path, node.name) { mutableStateOf(false) }
    val displayPath = node.path.ifBlank { node.name }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = inkColor.copy(alpha = 0.04f),
        border = BorderStroke(0.5.dp, inkColor.copy(alpha = 0.12f)),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable(enabled = node.snippet.isNotBlank()) { expanded = !expanded }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Outlined.Description, contentDescription = null, tint = ViviIndigo, modifier = Modifier.size(18.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = node.name,
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = inkColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val meta = listOfNotNull(
                        displayPath.takeIf { it != node.name },
                        node.line?.let { stringResource(R.string.rich_file_line, it) },
                    ).joinToString(" · ")
                    if (meta.isNotBlank()) {
                        Text(meta, style = MaterialTheme.typography.labelSmall, color = inkColor.copy(alpha = 0.62f))
                    }
                }
                if (node.snippet.isNotBlank()) {
                    Icon(
                        imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                        contentDescription = null,
                        tint = inkColor.copy(alpha = 0.65f),
                    )
                }
            }
            AnimatedVisibility(visible = expanded && node.snippet.isNotBlank()) {
                Column(modifier = Modifier.padding(start = 10.dp, end = 10.dp, bottom = 10.dp)) {
                    HighlightedCodeCard(
                        language = node.language,
                        code = node.snippet,
                        textColor = inkColor,
                        onCopy = onCopy,
                    )
                }
            }
        }
    }
}
