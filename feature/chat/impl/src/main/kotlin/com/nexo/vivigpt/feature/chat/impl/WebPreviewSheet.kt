package com.nexo.vivigpt.feature.chat.impl

import android.annotation.SuppressLint
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.nexo.vivigpt.core.common.PublicHttpAddresses
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.model.WebCitation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun WebPreviewSheet(
    citation: WebCitation,
    fetchPage: suspend (String) -> Result<String>,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val uriHandler = LocalUriHandler.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var readerMode by remember(citation.url) { mutableStateOf(true) }
    var readerText by remember(citation.url) { mutableStateOf<String?>(null) }
    var readerLoading by remember(citation.url) { mutableStateOf(true) }
    var readerError by remember(citation.url) { mutableStateOf<String?>(null) }
    var isSafeUrl by remember(citation.url) { mutableStateOf(false) }

    LaunchedEffect(citation.url) {
        readerLoading = true
        readerError = null
        isSafeUrl = withContext(Dispatchers.IO) {
            PublicHttpAddresses.validatePublicHttpUrl(citation.url).isSuccess
        }
        if (!isSafeUrl) {
            readerLoading = false
            readerError = "Blocked non-public URL"
            return@LaunchedEffect
        }
        fetchPage(citation.url).fold(
            onSuccess = { text ->
                readerText = text
                readerLoading = false
            },
            onFailure = { err ->
                readerError = err.message ?: citation.snippet
                readerLoading = false
            },
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = scheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.86f)
                .padding(horizontal = 16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = citation.title.ifBlank { stringResource(R.string.web_preview_title) },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = citation.domain.ifBlank { citation.url },
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(
                    onClick = { runCatching { uriHandler.openUri(citation.url) } },
                    modifier = Modifier.testTag("web_preview_open_external"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = stringResource(R.string.web_preview_open_external),
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("web_preview_close"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.msg_compaction_close),
                    )
                }
            }

            Row(
                modifier = Modifier.padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = readerMode,
                    onClick = { readerMode = true },
                    label = { Text(stringResource(R.string.web_preview_reader_mode)) },
                    modifier = Modifier.testTag("web_preview_reader_chip"),
                )
                FilterChip(
                    selected = !readerMode,
                    onClick = { readerMode = false },
                    label = { Text(stringResource(R.string.web_preview_web_mode)) },
                    modifier = Modifier.testTag("web_preview_web_chip"),
                )
            }

            HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.45f))

            if (readerMode) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(vertical = 12.dp),
                ) {
                    when {
                        readerLoading -> {
                            Column(
                                modifier = Modifier.align(Alignment.Center),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(28.dp))
                                Text(
                                    text = stringResource(R.string.web_preview_loading),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                        }
                        else -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                val display = readerText?.takeIf { it.isNotBlank() }
                                    ?: citation.snippet.ifBlank { readerError.orEmpty() }
                                SelectionContainer {
                                    Text(
                                        text = display,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = scheme.onSurface,
                                    )
                                }
                                Spacer(Modifier.height(24.dp))
                            }
                        }
                    }
                }
            } else if (isSafeUrl) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = false
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            settings.domStorageEnabled = false
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                ): Boolean {
                                    val target = request?.url?.toString().orEmpty()
                                    return target.isBlank() ||
                                        !(target.startsWith("https://") || target.startsWith("http://"))
                                }
                            }
                            loadUrl(citation.url)
                        }
                    },
                    update = { webView ->
                        if (webView.url != citation.url) {
                            webView.loadUrl(citation.url)
                        }
                    },
                )
            } else {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = readerError ?: citation.url,
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.error,
                    )
                }
            }
        }
    }
}
