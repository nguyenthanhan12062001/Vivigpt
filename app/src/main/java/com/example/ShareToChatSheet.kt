package com.example

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.theme.LocalViviGlass

data class SharedPayload(
    val text: String,
    val imageUri: Uri? = null,
    val extraImageCount: Int = 0,
)

private enum class ShareQuickAction {
    NONE,
    SUMMARIZE,
    EXPLAIN,
    TRANSLATE,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareToChatSheet(
    payload: SharedPayload,
    onDismiss: () -> Unit,
    onConfirm: (promptPrefix: String, startNewChat: Boolean) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var startNewChat by rememberSaveable { mutableStateOf(true) }
    var quickAction by rememberSaveable { mutableStateOf(ShareQuickAction.NONE) }
    val glass = LocalViviGlass.current

    val summarizePrefix = stringResource(R.string.share_sheet_summarize) + ":"
    val explainPrefix = stringResource(R.string.share_sheet_explain) + ":"
    val translatePrefix = stringResource(R.string.share_sheet_translate) + ":"

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = glass.glassSurfaceElevated,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Share,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = stringResource(R.string.share_sheet_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (payload.imageUri != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Image,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = if (payload.extraImageCount > 0) {
                                    stringResource(R.string.share_sheet_multi_images, payload.extraImageCount + 1)
                                } else {
                                    payload.imageUri.lastPathSegment ?: "image"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (payload.text.isNotBlank()) {
                        Text(
                            text = payload.text,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = startNewChat,
                    onClick = { startNewChat = true },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("share_new_chat_chip"),
                    label = {
                        Text(
                            text = stringResource(R.string.share_sheet_new_chat),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                )
                FilterChip(
                    selected = !startNewChat,
                    onClick = { startNewChat = false },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("share_append_session_chip"),
                    label = {
                        Text(
                            text = stringResource(R.string.share_sheet_append_session),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = quickAction == ShareQuickAction.SUMMARIZE,
                    onClick = {
                        quickAction = if (quickAction == ShareQuickAction.SUMMARIZE) ShareQuickAction.NONE else ShareQuickAction.SUMMARIZE
                    },
                    modifier = Modifier.testTag("share_action_summarize_chip"),
                    label = { Text(stringResource(R.string.share_sheet_summarize)) },
                )
                FilterChip(
                    selected = quickAction == ShareQuickAction.EXPLAIN,
                    onClick = {
                        quickAction = if (quickAction == ShareQuickAction.EXPLAIN) ShareQuickAction.NONE else ShareQuickAction.EXPLAIN
                    },
                    modifier = Modifier.testTag("share_action_explain_chip"),
                    label = { Text(stringResource(R.string.share_sheet_explain)) },
                )
                FilterChip(
                    selected = quickAction == ShareQuickAction.TRANSLATE,
                    onClick = {
                        quickAction = if (quickAction == ShareQuickAction.TRANSLATE) ShareQuickAction.NONE else ShareQuickAction.TRANSLATE
                    },
                    modifier = Modifier.testTag("share_action_translate_chip"),
                    label = { Text(stringResource(R.string.share_sheet_translate)) },
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("share_cancel_button"),
                ) {
                    Text(stringResource(R.string.providers_custom_cancel))
                }
                Spacer(Modifier.size(8.dp))
                Button(
                    onClick = {
                        val prefix = when (quickAction) {
                            ShareQuickAction.NONE -> ""
                            ShareQuickAction.SUMMARIZE -> summarizePrefix
                            ShareQuickAction.EXPLAIN -> explainPrefix
                            ShareQuickAction.TRANSLATE -> translatePrefix
                        }
                        onConfirm(prefix, startNewChat)
                    },
                    modifier = Modifier.testTag("share_confirm_button"),
                ) {
                    Text(stringResource(R.string.composer_send))
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}
