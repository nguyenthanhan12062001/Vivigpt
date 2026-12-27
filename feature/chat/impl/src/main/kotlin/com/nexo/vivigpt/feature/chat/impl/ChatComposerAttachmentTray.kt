package com.nexo.vivigpt.feature.chat.impl

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FormatQuote
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.theme.LocalViviGlass
import com.nexo.vivigpt.core.model.PendingAttachment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val TrayTileHeight = 64.dp
private val TrayTileShape = RoundedCornerShape(14.dp)

/**
 * Horizontal attachment & quote tray hosted inside the top of the composer pill.
 * Uses a fixed-height scrollable strip so multiple photos or files never crowd the input.
 */
@Composable
internal fun ComposerAttachmentTray(
    pendingAttachments: List<PendingAttachment>,
    fallbackFileNames: List<String>,
    quotedSnippet: String?,
    onRemoveAttachment: (String) -> Unit,
    onClearQuote: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val resolvedAttachments = remember(pendingAttachments, fallbackFileNames) {
        val knownNames = pendingAttachments.mapTo(hashSetOf()) { it.displayName }
        val extras = fallbackFileNames
            .filter { it.isNotBlank() && it !in knownNames }
            .map { name ->
                PendingAttachment(
                    id = "name:$name",
                    displayName = name,
                    mimeType = "application/octet-stream",
                    isImage = false,
                )
            }
        pendingAttachments + extras
    }

    if (resolvedAttachments.isEmpty() && quotedSnippet.isNullOrBlank()) return

    var previewImage by remember { mutableStateOf<Pair<PendingAttachment, ImageBitmap>?>(null) }
    val listState = rememberLazyListState()
    LaunchedEffect(resolvedAttachments.size) {
        if (resolvedAttachments.isNotEmpty()) {
            listState.animateScrollToItem(resolvedAttachments.lastIndex)
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 2.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (!quotedSnippet.isNullOrBlank()) {
            ComposerQuoteBar(
                snippet = quotedSnippet,
                onClear = onClearQuote,
                modifier = Modifier.padding(horizontal = 10.dp),
            )
        }

        if (resolvedAttachments.isNotEmpty()) {
            LazyRow(
                state = listState,
                contentPadding = PaddingValues(horizontal = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Bottom,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(TrayTileHeight + 10.dp)
                    .testTag("composer_attachment_tray"),
            ) {
                items(resolvedAttachments, key = { it.id.ifBlank { it.displayName } }) { attachment ->
                    if (attachment.isImage) {
                        PhotoAttachmentTile(
                            attachment = attachment,
                            onPreview = { bitmap -> previewImage = attachment to bitmap },
                            onRemove = { onRemoveAttachment(attachment.displayName) },
                        )
                    } else {
                        DocumentAttachmentTile(
                            attachment = attachment,
                            onRemove = { onRemoveAttachment(attachment.displayName) },
                        )
                    }
                }
            }
        }
    }

    previewImage?.let { (att, bitmap) ->
        Dialog(onDismissRequest = { previewImage = null }) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, LocalViviGlass.current.glassBorder),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = att.displayName,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.MiddleEllipsis,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { previewImage = null }) {
                            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.msg_compaction_close))
                        }
                    }
                    Image(
                        bitmap = bitmap,
                        contentDescription = att.displayName,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(320.dp)
                            .clip(RoundedCornerShape(16.dp)),
                    )
                }
            }
        }
    }
}

@Composable
private fun ComposerQuoteBar(
    snippet: String,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val glass = LocalViviGlass.current
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("composer_quote_chip"),
        shape = RoundedCornerShape(14.dp),
        color = scheme.surfaceContainerHighest.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, glass.glassBorder.copy(alpha = 0.7f)),
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.FormatQuote,
                contentDescription = null,
                tint = scheme.primary,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = snippet,
                style = MaterialTheme.typography.labelMedium,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = onClear,
                modifier = Modifier.testTag("composer_clear_quote"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.composer_clear_quote),
                    modifier = Modifier.size(16.dp),
                    tint = scheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun PhotoAttachmentTile(
    attachment: PendingAttachment,
    onPreview: (ImageBitmap) -> Unit,
    onRemove: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val glass = LocalViviGlass.current
    val bitmap by produceState<ImageBitmap?>(null, attachment.id, attachment.base64Data) {
        if (attachment.base64Data.isBlank()) {
            value = null
            return@produceState
        }
        value = withContext(Dispatchers.IO) {
            runCatching {
                val bytes = Base64.decode(attachment.base64Data, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }.getOrNull()
        }
    }

    Box(
        modifier = Modifier.size(TrayTileHeight + 10.dp),
        contentAlignment = Alignment.BottomStart,
    ) {
        Box(
            modifier = Modifier
                .size(TrayTileHeight)
                .clip(TrayTileShape)
                .background(scheme.surfaceContainerHigh)
                .border(1.dp, glass.glassBorder, TrayTileShape)
                .then(
                    if (bitmap != null) {
                        Modifier.clickable { bitmap?.let(onPreview) }
                    } else {
                        Modifier
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            val loaded = bitmap
            if (loaded != null) {
                Image(
                    bitmap = loaded,
                    contentDescription = attachment.displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    imageVector = Icons.Outlined.Image,
                    contentDescription = attachment.displayName,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        TileRemoveBadge(
            onRemove = onRemove,
            modifier = Modifier.align(Alignment.TopEnd),
        )
    }
}

@Composable
private fun DocumentAttachmentTile(
    attachment: PendingAttachment,
    onRemove: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val glass = LocalViviGlass.current
    val detail = remember(attachment.sizeBytes, attachment.mimeType, attachment.displayName) {
        val ext = attachment.displayName.substringAfterLast('.', "").uppercase().take(6)
        val sizeText = formatAttachmentBytes(attachment.sizeBytes)
        listOfNotNull(sizeText.takeIf { it.isNotEmpty() }, ext.takeIf { it.isNotEmpty() })
            .joinToString(" · ")
            .ifBlank { attachment.mimeType }
    }

    Box(
        modifier = Modifier
            .width(194.dp)
            .height(TrayTileHeight + 10.dp),
        contentAlignment = Alignment.BottomStart,
    ) {
        Surface(
            shape = TrayTileShape,
            color = scheme.surfaceContainerHigh.copy(alpha = 0.85f),
            border = BorderStroke(1.dp, glass.glassBorder),
            modifier = Modifier
                .width(184.dp)
                .height(TrayTileHeight),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 10.dp, end = 12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(scheme.primary.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Description,
                        contentDescription = null,
                        tint = scheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = attachment.displayName,
                        style = MaterialTheme.typography.labelLarge,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.MiddleEllipsis,
                    )
                    Text(
                        text = detail,
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        TileRemoveBadge(
            onRemove = onRemove,
            modifier = Modifier.align(Alignment.TopEnd),
        )
    }
}

@Composable
private fun TileRemoveBadge(
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val label = stringResource(R.string.composer_remove_attachment)
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(28.dp)
            .clip(CircleShape)
            .clickable(
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = ripple(bounded = false, radius = 18.dp),
                onClickLabel = label,
                onClick = onRemove,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.68f))
                .border(1.dp, Color.White.copy(alpha = 0.85f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = label,
                tint = Color.White,
                modifier = Modifier.size(12.dp),
            )
        }
    }
}

private fun formatAttachmentBytes(sizeBytes: Long): String {
    if (sizeBytes <= 0L) return ""
    return when {
        sizeBytes < 1024L -> "$sizeBytes B"
        sizeBytes < 1024L * 1024L -> "${(sizeBytes / 1024.0).toInt().coerceAtLeast(1)} KB"
        else -> String.format("%.1f MB", sizeBytes / (1024.0 * 1024.0))
    }
}
