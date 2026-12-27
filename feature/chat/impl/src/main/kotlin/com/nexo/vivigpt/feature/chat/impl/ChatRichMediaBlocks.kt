package com.nexo.vivigpt.feature.chat.impl

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.SubcomposeAsyncImage
import com.nexo.vivigpt.core.common.GalleryImageItem
import com.nexo.vivigpt.core.common.RichNode
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.theme.JetBrainsMonoFontFamily
import com.nexo.vivigpt.core.designsystem.theme.ViviCyan

// --- Media Components ---

@Composable
internal fun RichImageNode(node: RichNode.Image, inkColor: Color) {
    var openViewer by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(node.aspectRatio.coerceIn(0.5f, 3.0f))
                .clip(RoundedCornerShape(14.dp))
                .clickable { openViewer = true },
            shape = RoundedCornerShape(14.dp),
            color = inkColor.copy(alpha = 0.06f),
        ) {
            SubcomposeAsyncImage(
                model = node.url,
                contentDescription = node.alt.ifBlank { node.caption.ifBlank { stringResource(R.string.rich_image_open_fullscreen) } },
                contentScale = ContentScale.Crop,
                loading = {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                    }
                },
                error = {
                    Column(
                        Modifier.fillMaxSize().padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(Icons.Outlined.BrokenImage, contentDescription = null, tint = inkColor.copy(alpha = 0.5f))
                        Spacer(Modifier.height(4.dp))
                        Text(
                            stringResource(R.string.rich_image_load_error),
                            style = MaterialTheme.typography.labelSmall,
                            color = inkColor.copy(alpha = 0.6f),
                        )
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
        val cap = node.caption.ifBlank { node.alt }
        if (cap.isNotBlank()) {
            Text(cap, style = MaterialTheme.typography.bodySmall, color = inkColor.copy(alpha = 0.68f))
        }
    }
    if (openViewer) {
        RichGalleryLightboxDialog(
            items = listOf(GalleryImageItem(url = node.url, alt = node.alt, caption = node.caption)),
            initialIndex = 0,
            onDismiss = { openViewer = false },
        )
    }
}

@Composable
internal fun RichImageGalleryNode(node: RichNode.ImageGallery, inkColor: Color) {
    var viewingIndex by remember { mutableStateOf<Int?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (node.title.isNotBlank()) {
            Text(
                text = node.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = inkColor,
            )
        }
        val items = node.items
        if (items.size == 1) {
            val item = items.first()
            GalleryTile(
                item = item,
                inkColor = inkColor,
                modifier = Modifier.fillMaxWidth(),
                aspect = 1.6f,
                onClick = { viewingIndex = 0 },
            )
        } else {
            val rows = remember(items) { items.chunked(2) }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                rows.forEachIndexed { rowIdx, rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        rowItems.forEachIndexed { colIdx, item ->
                            val itemIdx = rowIdx * 2 + colIdx
                            GalleryTile(
                                item = item,
                                inkColor = inkColor,
                                modifier = Modifier.weight(1f),
                                aspect = 1.25f,
                                onClick = { viewingIndex = itemIdx },
                            )
                        }
                        if (rowItems.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
    viewingIndex?.let { start ->
        RichGalleryLightboxDialog(
            items = node.items,
            initialIndex = start,
            onDismiss = { viewingIndex = null },
        )
    }
}

@Composable
private fun GalleryTile(
    item: GalleryImageItem,
    inkColor: Color,
    modifier: Modifier,
    aspect: Float,
    onClick: () -> Unit,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(aspect)
                .clip(RoundedCornerShape(14.dp))
                .clickable(onClick = onClick),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            SubcomposeAsyncImage(
                model = item.url,
                contentDescription = item.alt.ifBlank { item.caption },
                contentScale = ContentScale.Crop,
                loading = {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    }
                },
                error = {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.BrokenImage, contentDescription = null, tint = inkColor.copy(alpha = 0.5f))
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
        val label = item.caption.ifBlank { item.alt }
        if (label.isNotBlank()) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun RichGalleryLightboxDialog(
    items: List<GalleryImageItem>,
    initialIndex: Int,
    onDismiss: () -> Unit,
) {
    var index by remember(initialIndex) { mutableIntStateOf(initialIndex.coerceIn(0, items.lastIndex)) }
    val item = items[index]
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.94f))
                .padding(16.dp),
        ) {
            SubcomposeAsyncImage(
                model = item.url,
                contentDescription = item.alt.ifBlank { item.caption },
                contentScale = ContentScale.Fit,
                loading = {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Color.White)
                    }
                },
                error = {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(stringResource(R.string.rich_image_load_error), color = Color.White)
                    }
                },
                modifier = Modifier.fillMaxSize().align(Alignment.Center),
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.align(Alignment.TopEnd),
            ) {
                Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.rich_popover_close), tint = Color.White)
            }
            Column(
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val cap = item.caption.ifBlank { item.alt }
                if (cap.isNotBlank()) {
                    Text(cap, color = Color.White, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                }
                if (items.size > 1) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        IconButton(onClick = { index = (index - 1 + items.size) % items.size }) {
                            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = null, tint = Color.White)
                        }
                        Text(
                            stringResource(R.string.rich_gallery_counter, index + 1, items.size),
                            color = Color.White.copy(alpha = 0.85f),
                            style = MaterialTheme.typography.labelLarge,
                        )
                        IconButton(onClick = { index = (index + 1) % items.size }) {
                            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = Color.White)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun RichVideoNode(
    node: RichNode.Video,
    inkColor: Color,
    onOpenUrl: (String) -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable { onOpenUrl(node.url) },
        shape = RoundedCornerShape(16.dp),
        color = inkColor.copy(alpha = 0.05f),
        border = BorderStroke(0.5.dp, inkColor.copy(alpha = 0.14f)),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp)
                    .background(Color(0xFF141726)),
                contentAlignment = Alignment.Center,
            ) {
                if (node.thumbnailUrl.isNotBlank()) {
                    SubcomposeAsyncImage(
                        model = com.nexo.vivigpt.core.common.PublicHttpAddresses.normalizeDisplayImageUrl(node.thumbnailUrl),
                        contentDescription = node.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.25f)))
                }
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.65f),
                    modifier = Modifier.size(52.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.PlayArrow,
                            contentDescription = stringResource(R.string.rich_video_open),
                            tint = Color.White,
                            modifier = Modifier.size(30.dp),
                        )
                    }
                }
                if (node.duration.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color.Black.copy(alpha = 0.72f),
                        modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp),
                    ) {
                        Text(
                            text = node.duration,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(node.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = inkColor)
                if (node.caption.isNotBlank()) {
                    Text(node.caption, style = MaterialTheme.typography.bodySmall, color = inkColor.copy(alpha = 0.68f))
                }
                Text(
                    text = node.url.substringAfter("://", node.url).substringBefore('/'),
                    style = MaterialTheme.typography.labelSmall,
                    color = ViviCyan,
                )
            }
        }
    }
}
