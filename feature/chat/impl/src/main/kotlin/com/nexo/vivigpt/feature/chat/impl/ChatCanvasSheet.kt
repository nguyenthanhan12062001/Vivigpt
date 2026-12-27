package com.nexo.vivigpt.feature.chat.impl

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.theme.JetBrainsMonoFontFamily
import com.nexo.vivigpt.core.designsystem.theme.LocalViviGlass
import com.nexo.vivigpt.core.designsystem.theme.ViviViolet
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CanvasWorkspaceSheet(
    canvas: CanvasState,
    onEvent: (ChatUiEvent) -> Unit,
    onCopied: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = { onEvent(ChatUiEvent.CloseCanvas) },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        BackHandler { onEvent(ChatUiEvent.CloseCanvas) }
        CanvasWorkspacePane(
            canvas = canvas,
            onEvent = onEvent,
            onCopied = onCopied,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 420.dp, max = 660.dp)
                .navigationBarsPadding(),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CanvasWorkspacePane(
    canvas: CanvasState,
    onEvent: (ChatUiEvent) -> Unit,
    onCopied: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val glass = LocalViviGlass.current
    val context = LocalContext.current
    var customInstruction by remember { mutableStateOf("") }

    Surface(
        modifier = modifier.testTag("canvas_workspace_pane"),
        color = scheme.surfaceContainerLow,
        border = BorderStroke(0.5.dp, glass.glassBorder),
        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = ViviViolet, modifier = Modifier.size(20.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = canvas.title.ifBlank { stringResource(R.string.canvas_title) },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = canvas.language.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("ViviGPT Canvas", canvas.source))
                        onCopied()
                    },
                    modifier = Modifier.testTag("canvas_copy_button"),
                ) {
                    Icon(Icons.Outlined.ContentCopy, contentDescription = stringResource(R.string.msg_copy))
                }
                IconButton(
                    onClick = { exportCanvasText(context, canvas.language, canvas.source) },
                    modifier = Modifier.testTag("canvas_export_button"),
                ) {
                    Icon(Icons.Outlined.Share, contentDescription = stringResource(R.string.canvas_export_share))
                }
                IconButton(
                    onClick = { onEvent(ChatUiEvent.CloseCanvas) },
                    modifier = Modifier.testTag("canvas_close_button"),
                ) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.nav_back))
                }
            }

            if (canvas.isAiUpdating) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            PrimaryTabRow(selectedTabIndex = canvas.activeTab.ordinal) {
                Tab(
                    selected = canvas.activeTab == CanvasTab.PREVIEW,
                    onClick = { onEvent(ChatUiEvent.SetCanvasTab(CanvasTab.PREVIEW)) },
                    text = { Text(stringResource(R.string.canvas_tab_preview)) },
                )
                Tab(
                    selected = canvas.activeTab == CanvasTab.SOURCE,
                    onClick = { onEvent(ChatUiEvent.SetCanvasTab(CanvasTab.SOURCE)) },
                    text = { Text(stringResource(R.string.canvas_tab_source)) },
                )
                Tab(
                    selected = canvas.activeTab == CanvasTab.DIFF,
                    onClick = { onEvent(ChatUiEvent.SetCanvasTab(CanvasTab.DIFF)) },
                    text = { Text(stringResource(R.string.canvas_tab_diff)) },
                )
            }

            if (canvas.versions.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    canvas.versions.forEachIndexed { idx, ver ->
                        FilterChip(
                            selected = idx == canvas.activeVersionIndex,
                            onClick = { onEvent(ChatUiEvent.SelectCanvasVersion(idx)) },
                            label = {
                                Text(
                                    text = "v${idx + 1} · ${ver.instruction.take(18)}",
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                when (canvas.activeTab) {
                    CanvasTab.PREVIEW -> {
                        val lang = canvas.language.lowercase().trim()
                        if (lang in setOf("html", "htm", "svg", "mermaid", "latex", "math", "tex")) {
                            val html = remember(lang, canvas.source, glass.isDark) {
                                buildSandboxedArtifactHtml(lang, canvas.source, glass.isDark)
                            }
                            SandboxedArtifactWebView(
                                html = html,
                                allowInlineScript = lang in setOf("html", "htm"),
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .padding(4.dp),
                            ) {
                                MarkdownResponseBody(
                                    markdown = canvas.source,
                                    textColor = scheme.onSurface,
                                    headerTint = glass.tableHeaderContainer,
                                    onCopyCode = { code ->
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText("Code", code))
                                        onCopied()
                                    },
                                )
                            }
                        }
                    }
                    CanvasTab.SOURCE -> {
                        OutlinedTextField(
                            value = canvas.source,
                            onValueChange = { onEvent(ChatUiEvent.UpdateCanvasSource(it)) },
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("canvas_source_editor"),
                            shape = RoundedCornerShape(14.dp),
                        )
                    }
                    CanvasTab.DIFF -> {
                        val prevIdx = (canvas.activeVersionIndex - 1).coerceAtLeast(0)
                        val prevSource = canvas.versions.getOrNull(prevIdx)?.source.orEmpty()
                        val diffLines = remember(prevSource, canvas.source) {
                            computeLineDiff(prevSource, canvas.source)
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .background(scheme.surfaceContainer, RoundedCornerShape(14.dp))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            diffLines.forEach { (prefix, lineText) ->
                                val bg = when (prefix) {
                                    '+' -> scheme.primaryContainer.copy(alpha = 0.45f)
                                    '-' -> scheme.errorContainer.copy(alpha = 0.45f)
                                    else -> Color.Transparent
                                }
                                Text(
                                    text = "$prefix $lineText",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = when (prefix) {
                                        '+' -> scheme.onPrimaryContainer
                                        '-' -> scheme.onErrorContainer
                                        else -> scheme.onSurfaceVariant
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(bg, RoundedCornerShape(4.dp))
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = glass.glassBorder)

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                listOf(
                    R.string.canvas_ai_shorter to "Make it shorter and tighter without losing core meaning",
                    R.string.canvas_ai_fix to "Fix any bugs, syntax errors, or logical flaws",
                    R.string.canvas_ai_pro to "Polish clarity, formatting, and edge cases",
                    R.string.canvas_ai_translate to "Translate or localize comments/copy cleanly while keeping structure",
                ).forEach { (labelRes, prompt) ->
                    AssistChip(
                        onClick = { onEvent(ChatUiEvent.ApplyCanvasAiAction(prompt)) },
                        enabled = !canvas.isAiUpdating && canvas.source.isNotBlank(),
                        label = { Text(stringResource(labelRes), style = MaterialTheme.typography.labelMedium) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = customInstruction,
                    onValueChange = { customInstruction = it },
                    placeholder = { Text(stringResource(R.string.canvas_custom_edit_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.weight(1f),
                )
                AssistChip(
                    onClick = {
                        val inst = customInstruction.trim()
                        if (inst.isNotEmpty()) {
                            customInstruction = ""
                            onEvent(ChatUiEvent.ApplyCanvasAiAction(inst))
                        }
                    },
                    enabled = customInstruction.isNotBlank() && !canvas.isAiUpdating,
                    label = { Text(stringResource(R.string.canvas_apply_btn)) },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
        }
    }
}

private fun computeLineDiff(before: String, after: String): List<Pair<Char, String>> {
    if (before == after) return after.lines().map { ' ' to it }
    val oldLines = before.lines()
    val newLines = after.lines()
    val oldSet = oldLines.toHashSet()
    val newSet = newLines.toHashSet()
    val out = mutableListOf<Pair<Char, String>>()
    oldLines.forEach { line ->
        if (line !in newSet) out.add('-' to line)
    }
    newLines.forEach { line ->
        if (line !in oldSet) out.add('+' to line) else out.add(' ' to line)
    }
    return out.take(240)
}

private fun exportCanvasText(context: Context, language: String, source: String) {
    runCatching {
        val ext = when (language.lowercase().trim()) {
            "html", "htm" -> "html"
            "svg" -> "svg"
            "kotlin", "kt" -> "kt"
            "python", "py" -> "py"
            "json" -> "json"
            else -> "md"
        }
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        val file = File(dir, "vivigpt-canvas-${System.currentTimeMillis()}.$ext")
        file.writeText(source)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/*"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
