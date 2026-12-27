package com.nexo.vivigpt.feature.settings.impl

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nexo.vivigpt.core.common.MemoryTopicGroup
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.components.ViviGlassCard
import com.nexo.vivigpt.core.designsystem.components.ViviScallopShape
import com.nexo.vivigpt.core.model.MemoryCategory
import com.nexo.vivigpt.core.model.MemoryEntry

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MemoryAddNoteCard(
    noteDraft: String,
    selectedCategory: MemoryCategory,
    onDraftChange: (String) -> Unit,
    onCategoryChange: (MemoryCategory) -> Unit,
    onAdd: () -> Unit,
) {
    ViviGlassCard(shape = RoundedCornerShape(22.dp)) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedTextField(
                value = noteDraft,
                onValueChange = onDraftChange,
                placeholder = { Text(stringResource(R.string.memory_add_hint)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("memory_input_field"),
                maxLines = 3,
                shape = RoundedCornerShape(16.dp),
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                MemoryCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { onCategoryChange(cat) },
                        label = { Text(cat.name) },
                    )
                }
            }
            Button(
                onClick = onAdd,
                enabled = noteDraft.isNotBlank(),
                modifier = Modifier
                    .align(Alignment.End)
                    .testTag("memory_add_button"),
            ) {
                Text(stringResource(R.string.memory_add_button))
            }
        }
    }
}

@Composable
internal fun MemoryMapBanner(onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        color = scheme.primaryContainer,
        contentColor = scheme.onPrimaryContainer,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .testTag("memory_map_banner"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .background(scheme.primary, ViviScallopShape()),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Hub,
                    contentDescription = null,
                    tint = scheme.onPrimary,
                    modifier = Modifier.size(22.dp),
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.memory_map_open),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = stringResource(R.string.memory_map_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onPrimaryContainer.copy(alpha = 0.82f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null)
        }
    }
}

@Composable
internal fun MemoryCategoryHeader(
    category: MemoryCategory,
    count: Int,
    accent: Color,
    open: Boolean,
    onToggle: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val rotation by animateFloatAsState(if (open) 0f else -90f, label = "groupChevron")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onToggle)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .background(accent.copy(alpha = 0.2f), ViviScallopShape()),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.Folder,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(18.dp),
            )
        }
        Text(
            text = category.name,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = scheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Surface(
            shape = CircleShape,
            color = scheme.surfaceContainerHighest,
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelMedium,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 2.dp),
            )
        }
        Icon(
            imageVector = Icons.Outlined.ExpandMore,
            contentDescription = null,
            tint = scheme.onSurfaceVariant,
            modifier = Modifier.rotate(rotation),
        )
    }
}

@Composable
internal fun MemoryRowCard(
    entry: MemoryEntry,
    accent: Color,
    onTogglePin: () -> Unit,
    onDelete: () -> Unit,
    onOpenSession: (String) -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    ViviGlassCard(shape = RoundedCornerShape(20.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(accent, CircleShape),
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = entry.content,
                    style = MaterialTheme.typography.bodyMedium,
                )
                val sourceId = entry.sourceSessionId?.takeIf { it.isNotBlank() }
                if (entry.section.isNotBlank() || entry.useCount > 0 || entry.isSummary || sourceId != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (entry.section.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = accent.copy(alpha = 0.14f),
                            ) {
                                Text(
                                    text = entry.section,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accent,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                )
                            }
                        }
                        if (entry.useCount > 0) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = scheme.surfaceContainerHighest,
                            ) {
                                Text(
                                    text = stringResource(R.string.memory_use_count, entry.useCount),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = scheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                )
                            }
                        }
                        if (sourceId != null) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = scheme.primaryContainer.copy(alpha = 0.65f),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(50))
                                    .clickable { onOpenSession(sourceId) }
                                    .testTag("memory_source_link_${entry.id}"),
                            ) {
                                Text(
                                    text = stringResource(R.string.memory_open_source),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = scheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                        }
                    }
                }
            }
            IconButton(onClick = onTogglePin) {
                Icon(
                    imageVector = if (entry.isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                    contentDescription = stringResource(R.string.memory_pin),
                    tint = if (entry.isPinned) scheme.primary else scheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = stringResource(R.string.memory_delete),
                    tint = scheme.error,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

/**
 * Generates distinct category hues spaced by the golden angle from the active
 * Material 3 primary color so neighboring groups stay visually distinct.
 */
@Composable
internal fun categoryWheelColor(category: MemoryCategory): Color {
    val scheme = MaterialTheme.colorScheme
    val isDark = (0.299f * scheme.surface.red + 0.587f * scheme.surface.green + 0.114f * scheme.surface.blue) < 0.5f
    val idx = category.ordinal
    return remember(scheme.primary, isDark, idx) {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(scheme.primary.toArgb(), hsv)
        val hue = (hsv[0] + idx * 137.508f) % 360f
        Color(
            android.graphics.Color.HSVToColor(
                floatArrayOf(hue, if (isDark) 0.48f else 0.64f, if (isDark) 0.94f else 0.72f),
            ),
        )
    }
}

@Composable
internal fun MemoryViewToggleRow(
    topicsSelected: Boolean,
    categoriesLabel: String,
    topicsLabel: String,
    onSelectTopics: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterChip(
            selected = !topicsSelected,
            onClick = { onSelectTopics(false) },
            label = { Text(categoriesLabel) },
            modifier = Modifier.testTag("memory_view_categories_chip"),
        )
        FilterChip(
            selected = topicsSelected,
            onClick = { onSelectTopics(true) },
            label = { Text(topicsLabel) },
            modifier = Modifier.testTag("memory_view_topics_chip"),
        )
    }
}

@Composable
internal fun MemoryTopicGroupCard(topicGroup: MemoryTopicGroup) {
    ViviGlassCard(shape = RoundedCornerShape(20.dp)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = topicGroup.topic,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = categoryWheelColor(topicGroup.category),
                )
                Text(
                    text = "${topicGroup.entries.size}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (topicGroup.relatedTopics.isNotEmpty()) {
                Text(
                    text = stringResource(
                        R.string.memory_related_topics,
                        topicGroup.relatedTopics.joinToString(", "),
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            topicGroup.entries.forEach { entry ->
                Text(
                    text = "• ${entry.content}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
internal fun DeleteMemoryConfirmDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.memory_delete_confirm_title)) },
        text = {
            Text(
                text = stringResource(R.string.memory_delete_confirm_msg),
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
                modifier = Modifier.testTag("confirm_delete_memory_button"),
            ) {
                Text(stringResource(R.string.chat_delete_confirm_btn))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.providers_custom_cancel))
            }
        },
    )
}
