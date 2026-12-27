@file:Suppress("DEPRECATION")

package com.nexo.vivigpt.feature.chat.impl

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.contextmenu.data.TextContextMenuItem
import androidx.compose.foundation.text.contextmenu.data.TextContextMenuKeys
import androidx.compose.foundation.text.contextmenu.data.TextContextMenuSession
import androidx.compose.foundation.text.contextmenu.provider.LocalTextContextMenuDropdownProvider
import androidx.compose.foundation.text.contextmenu.provider.LocalTextContextMenuToolbarProvider
import androidx.compose.foundation.text.contextmenu.provider.TextContextMenuDataProvider
import androidx.compose.foundation.text.contextmenu.provider.TextContextMenuProvider
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.core.content.FileProvider
import com.nexo.vivigpt.core.designsystem.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume

private class QuoteClipboard(
    private val clipboard: Clipboard,
    val onQuote: (String) -> Unit,
) : Clipboard by clipboard {
    var quoting = false
    override suspend fun setClipEntry(clipEntry: ClipEntry?) {
        if (quoting) {
            quoting = false
            clipEntry?.clipData?.let { clip ->
                (0 until clip.itemCount)
                    .mapNotNull { clip.getItemAt(it).text?.toString() }
                    .joinToString("\n")
                    .takeIf(String::isNotBlank)
                    ?.let(onQuote)
            }
        } else {
            clipboard.setClipEntry(clipEntry)
        }
    }
}

private class QuoteMenuSession(
    val dataProvider: TextContextMenuDataProvider,
    val finish: () -> Unit,
) : TextContextMenuSession {
    override fun close() = finish()
}

private class QuoteMenuProvider : TextContextMenuProvider {
    var menu by mutableStateOf<QuoteMenuSession?>(null)
    var coordinates: LayoutCoordinates? = null

    override suspend fun showTextContextMenu(dataProvider: TextContextMenuDataProvider) {
        suspendCancellableCoroutine<Unit> { continuation ->
            menu?.close()
            lateinit var session: QuoteMenuSession
            session = QuoteMenuSession(dataProvider) {
                if (menu === session) menu = null
                if (continuation.isActive) continuation.resume(Unit)
            }
            menu = session
            continuation.invokeOnCancellation { session.close() }
        }
    }
}

/**
 * Adds a "Quote reply" action to the floating text-selection popup around assistant answers.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun QuoteReplySelection(
    onQuote: (String) -> Unit,
    content: @Composable () -> Unit,
) {
    val currentQuote by rememberUpdatedState(onQuote)
    val clipboard = LocalClipboard.current
    val selectionClipboard = remember(clipboard) { QuoteClipboard(clipboard) { currentQuote(it) } }
    val provider = remember { QuoteMenuProvider() }
    DisposableEffect(provider) { onDispose { provider.menu?.close() } }

    CompositionLocalProvider(
        LocalClipboard provides selectionClipboard,
        LocalTextContextMenuToolbarProvider provides provider,
        LocalTextContextMenuDropdownProvider provides provider,
    ) {
        Box(
            modifier = Modifier.onGloballyPositioned { provider.coordinates = it },
            propagateMinConstraints = true,
        ) {
            content()
        }
        provider.menu?.let { session ->
            val dataProvider = session.dataProvider
            val data = dataProvider.data()
            val copyItem = data.components.filterIsInstance<TextContextMenuItem>()
                .firstOrNull { it.key == TextContextMenuKeys.CopyKey }
            val selectAllItem = data.components.filterIsInstance<TextContextMenuItem>()
                .firstOrNull { it.key == TextContextMenuKeys.SelectAllKey }
            val layout = provider.coordinates?.takeIf { it.isAttached } ?: return@let
            val bounds = dataProvider.contentBounds(layout)
            val rect = Rect(layout.localToWindow(bounds.topLeft), bounds.size)
            val position = remember(rect) {
                object : PopupPositionProvider {
                    override fun calculatePosition(
                        anchorBounds: IntRect,
                        windowSize: IntSize,
                        layoutDirection: LayoutDirection,
                        popupContentSize: IntSize,
                    ): IntOffset = IntOffset(
                        (rect.center.x.toInt() - popupContentSize.width / 2)
                            .coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0)),
                        (rect.top.toInt() - popupContentSize.height - 12)
                            .coerceIn(0, (windowSize.height - popupContentSize.height).coerceAtLeast(0)),
                    )
                }
            }
            Popup(
                popupPositionProvider = position,
                onDismissRequest = session::close,
                properties = PopupProperties(focusable = false),
            ) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    tonalElevation = 6.dp,
                    shadowElevation = 6.dp,
                ) {
                    Row {
                        copyItem?.let { item ->
                            TextButton(
                                onClick = {
                                    selectionClipboard.quoting = true
                                    try {
                                        item.onClick(session)
                                    } finally {
                                        selectionClipboard.quoting = false
                                    }
                                    session.close()
                                },
                            ) {
                                Text(stringResource(R.string.chat_quote_reply))
                            }
                            TextButton(onClick = { item.onClick(session); session.close() }) {
                                Text(item.label)
                            }
                        }
                        selectAllItem?.let { item ->
                            TextButton(onClick = { item.onClick(session) }) {
                                Text(item.label)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun UserMessageAttachmentRow(
    attachmentNames: List<String>,
    localImagePaths: Map<String, String>,
    bubbleContentColor: Color,
    onOpenImage: (String, String) -> Unit,
) {
    if (attachmentNames.isEmpty()) return
    val imageEntries = remember(attachmentNames, localImagePaths) {
        attachmentNames.mapNotNull { name ->
            val path = localImagePaths[name]
            val bitmap = path?.takeIf { File(it).isFile }?.let {
                runCatching { BitmapFactory.decodeFile(it) }.getOrNull()
            }
            if (bitmap != null && path != null) Triple(name, path, bitmap) else null
        }
    }
    val docNames = remember(attachmentNames, imageEntries) {
        val imageSet = imageEntries.mapTo(hashSetOf()) { it.first }
        attachmentNames.filterNot { it in imageSet }
    }

    Column(
        modifier = Modifier.padding(bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (imageEntries.size == 1 && docNames.isEmpty()) {
            val (name, path, bitmap) = imageEntries.first()
            Surface(
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(0.5.dp, bubbleContentColor.copy(alpha = 0.18f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .size(width = 216.dp, height = 148.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onOpenImage(path, name) }
                    .testTag("user_image_thumb"),
            ) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        } else if (imageEntries.isNotEmpty()) {
            val cols = if (imageEntries.size == 2) 2 else 3
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                imageEntries.chunked(cols).forEach { rowItems ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        rowItems.forEach { (name, path, bitmap) ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(0.5.dp, bubbleContentColor.copy(alpha = 0.18f)),
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onOpenImage(path, name) }
                                    .testTag("user_image_thumb"),
                            ) {
                                Image(
                                    bitmap = bitmap.asImageBitmap(),
                                    contentDescription = name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                    }
                }
            }
        }

        if (docNames.isNotEmpty()) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                docNames.forEach { name ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = bubbleContentColor.copy(alpha = 0.12f),
                        border = BorderStroke(0.5.dp, bubbleContentColor.copy(alpha = 0.18f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Description,
                                contentDescription = null,
                                tint = bubbleContentColor.copy(alpha = 0.85f),
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = name,
                                style = MaterialTheme.typography.labelSmall,
                                color = bubbleContentColor.copy(alpha = 0.9f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun FullscreenImageViewerDialog(
    imagePath: String,
    title: String,
    onDismiss: () -> Unit,
    onShowMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val savedMsg = stringResource(R.string.chat_image_saved)
    val saveFailedMsg = stringResource(R.string.chat_image_save_failed)
    val bitmap = remember(imagePath) {
        runCatching { BitmapFactory.decodeFile(imagePath) }.getOrNull()
    }
    var scale by remember(imagePath) { mutableFloatStateOf(1f) }
    var offset by remember(imagePath) { mutableStateOf(Offset.Zero) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.94f))
                .systemBarsPadding(),
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = title,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(imagePath) {
                            detectTapGestures(
                                onDoubleTap = {
                                    scale = if (scale > 1.2f) 1f else 2.5f
                                    offset = Offset.Zero
                                },
                            )
                        }
                        .pointerInput(imagePath) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val nextScale = (scale * zoom).coerceIn(1f, 4f)
                                scale = nextScale
                                offset = if (nextScale <= 1.01f) Offset.Zero else offset + pan
                            }
                        }
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.x
                            translationY = offset.y
                        },
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.55f),
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.nav_back),
                            tint = Color.White,
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.55f),
                ) {
                    Row {
                        IconButton(
                            onClick = {
                                scope.launch {
                                    val ok = ChatImageStorageActions.saveLocalImage(context, imagePath)
                                    onShowMessage(if (ok) savedMsg else saveFailedMsg)
                                }
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Download,
                                contentDescription = stringResource(R.string.chat_save_image),
                                tint = Color.White,
                            )
                        }
                        IconButton(
                            onClick = {
                                scope.launch {
                                    val ok = ChatImageStorageActions.shareLocalImage(context, imagePath)
                                    if (!ok) onShowMessage(saveFailedMsg)
                                }
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Share,
                                contentDescription = stringResource(R.string.chat_share_image),
                                tint = Color.White,
                            )
                        }
                    }
                }
            }
        }
    }
}

internal object ChatImageStorageActions {
    suspend fun saveLocalImage(context: Context, imagePath: String): Boolean = withContext(Dispatchers.IO) {
        val file = File(imagePath).takeIf { it.isFile } ?: return@withContext false
        val bytes = runCatching { file.readBytes() }.getOrNull() ?: return@withContext false
        val name = "vivigpt-${System.currentTimeMillis()}.jpg"
        runCatching {
            if (Build.VERSION.SDK_INT >= 29) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, name)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/ViviGPT")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return@runCatching false
                resolver.openOutputStream(uri)?.use { it.write(bytes) } ?: return@runCatching false
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                true
            } else {
                val parent = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES)
                    ?: File(context.filesDir, "images")
                val dir = File(parent, "ViviGPT").apply { mkdirs() }
                val target = File(dir, name)
                target.writeBytes(bytes)
                MediaScannerConnection.scanFile(context, arrayOf(target.absolutePath), arrayOf("image/jpeg"), null)
                true
            }
        }.getOrDefault(false)
    }

    suspend fun shareLocalImage(context: Context, imagePath: String): Boolean = withContext(Dispatchers.IO) {
        val src = File(imagePath).takeIf { it.isFile } ?: return@withContext false
        runCatching {
            val sharedDir = File(context.cacheDir, "shared").apply { mkdirs() }
            val cutoff = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
            sharedDir.listFiles()?.forEach { if (it.lastModified() < cutoff) it.delete() }
            val copy = File(sharedDir, "vivigpt-${System.currentTimeMillis()}.jpg")
            copy.writeBytes(src.readBytes())
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", copy)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/jpeg"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        }.getOrDefault(false)
    }
}
