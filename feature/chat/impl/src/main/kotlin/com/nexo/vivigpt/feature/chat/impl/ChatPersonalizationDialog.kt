package com.nexo.vivigpt.feature.chat.impl

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nexo.vivigpt.core.designsystem.R

@Composable
internal fun localizedPersonalizeName(id: String): String = when (id) {
    "concise" -> stringResource(R.string.chat_personalize_concise)
    "tutor" -> stringResource(R.string.chat_personalize_tutor)
    "coder" -> stringResource(R.string.chat_personalize_coder)
    else -> stringResource(R.string.chat_personalize_default)
}

@Composable
internal fun localizedPersonalizeDesc(id: String): String = when (id) {
    "concise" -> stringResource(R.string.chat_personalize_concise_desc)
    "tutor" -> stringResource(R.string.chat_personalize_tutor_desc)
    "coder" -> stringResource(R.string.chat_personalize_coder_desc)
    else -> stringResource(R.string.chat_personalize_default_desc)
}

@Composable
internal fun PersonalizationPickerDialog(
    selectedId: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.chat_personalize)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                PersonalizationPresets.all.forEach { preset ->
                    val selected = preset.id == selectedId
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (selected) scheme.secondaryContainer else scheme.surfaceContainerHigh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable {
                                onSelect(preset.id)
                                onDismiss()
                            },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = localizedPersonalizeName(preset.id),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = localizedPersonalizeDesc(preset.id),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                            if (selected) {
                                Icon(Icons.Filled.Check, contentDescription = null, tint = scheme.primary)
                            }
                        }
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
