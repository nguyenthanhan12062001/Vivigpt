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

