package com.nexo.vivigpt.feature.chat.impl

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.nexo.vivigpt.core.common.MdTableAlign
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.theme.JetBrainsMonoFontFamily
import com.nexo.vivigpt.core.designsystem.theme.LocalViviGlass
import com.nexo.vivigpt.core.designsystem.theme.ViviViolet
import com.nexo.vivigpt.core.model.WebCitation
import kotlinx.coroutines.delay

/**
 * Keeps vertical/horizontal flings inside detail scrollers (reasoning panes, code blocks,
 * expanded tables) from accidentally yanking the outer chat transcript.
 */
@Composable
internal fun rememberContainChatDetailScroll(): NestedScrollConnection = remember {
    object : NestedScrollConnection {
        override fun onPostScroll(
            consumed: Offset,
            available: Offset,
            source: NestedScrollSource,
        ): Offset = available

        override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity = available
    }
}

@Composable
internal fun Modifier.containChatDetailScroll(): Modifier =
    this.nestedScroll(rememberContainChatDetailScroll())

private const val CODE_FOLD_THRESHOLD_LINES = 40
private const val CODE_FOLD_PREVIEW_LINES = 24

@Composable
internal fun HighlightedCodeCard(
    language: String,
    code: String,
    textColor: Color,
    onCopy: (String) -> Unit,
    onOpenCanvas: ((language: String, source: String) -> Unit)? = null,
) {
    val isDark = LocalViviGlass.current.isDark
    val lines = remember(code) { code.lines() }
    val isLong = lines.size > CODE_FOLD_THRESHOLD_LINES
    var expanded by remember(code) { mutableStateOf(!isLong) }
    var justCopied by remember { mutableStateOf(false) }

    LaunchedEffect(justCopied) {
        if (justCopied) {
            delay(1_500L)
            justCopied = false
        }
    }

    val displayedCode = remember(code, expanded) {
        if (expanded || !isLong) code else lines.take(CODE_FOLD_PREVIEW_LINES).joinToString("\n")
    }
    val displayedLinesCount = if (expanded || !isLong) lines.size else CODE_FOLD_PREVIEW_LINES
    val highlighted = remember(displayedCode, language) { highlightCodeAnnotated(displayedCode) }
    val lineNumbers = remember(displayedLinesCount) { (1..displayedLinesCount).joinToString("\n") }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = if (isDark) Color(0xFF0C0E1B) else Color(0xFF141628),
        border = if (isDark) BorderStroke(1.dp, textColor.copy(alpha = 0.14f)) else null,
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${language.ifBlank { "code" }.uppercase()} · ${lines.size}L",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFA7B0D6),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (onOpenCanvas != null) {
                        IconButton(onClick = { onOpenCanvas(language.ifBlank { "text" }, code) }) {
                            Icon(
                                imageVector = Icons.Outlined.EditNote,
                                contentDescription = stringResource(R.string.rich_open_canvas),
                                tint = Color(0xFFA7B0D6),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            onCopy(code)
                            justCopied = true
                        },
                    ) {
                        Icon(
                            imageVector = if (justCopied) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                            contentDescription = stringResource(if (justCopied) R.string.chat_copied else R.string.msg_copy),
                            tint = if (justCopied) Color(0xFF80CBC4) else Color(0xFFA7B0D6),
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = lineNumbers,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = Color(0xFF636B8A),
                )
                Text(
                    text = highlighted,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = Color(0xFFF3F5FF),
                    modifier = Modifier
                        .weight(1f)
                        .containChatDetailScroll()
                        .horizontalScroll(rememberScrollState()),
                )
            }
            if (isLong) {
                Spacer(Modifier.height(6.dp))
                TextButton(
                    onClick = { expanded = !expanded },
                    modifier = Modifier.align(Alignment.End),
                ) {
                    Icon(
                        imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                        contentDescription = null,
                        tint = Color(0xFFA7B0D6),
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (expanded) {
                            stringResource(R.string.chat_collapse_code)
                        } else {
                            stringResource(R.string.chat_show_more_lines, lines.size - CODE_FOLD_PREVIEW_LINES)
                        },
                        color = Color(0xFFA7B0D6),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }
    }
}

@Composable
internal fun ComparisonTableCard(
    headers: List<String>,
    rows: List<List<String>>,
    textColor: Color,
    headerTint: Color,
    titleOverride: String? = null,
    alignments: List<MdTableAlign> = emptyList(),
    citations: List<WebCitation> = emptyList(),
    findQuery: String = "",
    onOpenUrl: (String) -> Unit = {},
    onOpenCitation: (WebCitation) -> Unit = {},
    onCopyTsv: (String) -> Unit = {},
    onPinBlock: ((title: String, markdown: String) -> Unit)? = null,
) {
    val hScroll = rememberScrollState()
    val borderTint = textColor.copy(alpha = 0.12f)
    var inspectorOpen by remember { mutableStateOf(false) }
    var justCopiedTsv by remember { mutableStateOf(false) }

    LaunchedEffect(justCopiedTsv) {
        if (justCopiedTsv) {
            delay(1_500L)
            justCopiedTsv = false
        }
    }

    fun toTsv(): String = buildString {
        appendLine(headers.joinToString("\t"))
        rows.forEach { r -> appendLine(r.joinToString("\t")) }
    }.trimEnd()

    val colWidths = rememberMeasuredColumnWidths(
        headers = headers,
        rows = rows,
        headerStyle = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
        cellStyle = MaterialTheme.typography.bodySmall,
        minWidth = 92.dp,
        maxWidth = 240.dp,
    )

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.55f),
        border = BorderStroke(0.5.dp, borderTint),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(headerTint)
                    .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.BarChart,
                    contentDescription = null,
                    tint = ViviViolet,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = titleOverride ?: stringResource(R.string.msg_table_header_default),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = textColor,
                    modifier = Modifier.weight(1f),
                )
                if (onPinBlock != null) {
                    IconButton(
                        onClick = {
                            val md = buildString {
                                appendLine("| " + headers.joinToString(" | ") + " |")
                                appendLine("| " + headers.joinToString(" | ") { "---" } + " |")
                                rows.forEach { r -> appendLine("| " + headers.indices.joinToString(" | ") { idx -> r.getOrElse(idx) { "" } } + " |") }
                            }
                            onPinBlock(titleOverride ?: "Table", md.trim())
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.BookmarkAdd,
                            contentDescription = stringResource(R.string.rich_pin_block),
                            tint = ViviViolet,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                IconButton(
                    onClick = {
                        onCopyTsv(toTsv())
                        justCopiedTsv = true
                    },
                ) {
                    Icon(
                        imageVector = if (justCopiedTsv) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                        contentDescription = stringResource(R.string.chat_copy_tsv),
                        tint = if (justCopiedTsv) ViviViolet else textColor.copy(alpha = 0.78f),
                        modifier = Modifier.size(16.dp),
                    )
                }
                IconButton(onClick = { inspectorOpen = true }) {
                    Icon(
                        imageVector = Icons.Outlined.OpenInFull,
                        contentDescription = stringResource(R.string.chat_table_expand),
                        tint = textColor.copy(alpha = 0.78f),
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            TableGridBody(
                headers = headers,
                rows = rows,
                textColor = textColor,
                borderTint = borderTint,
                hScroll = hScroll,
                colWidths = colWidths,
                alignments = alignments,
                citations = citations,
                findQuery = findQuery,
                onOpenUrl = onOpenUrl,
                onOpenCitation = onOpenCitation,
            )
            TableScrollIndicator(scroll = hScroll, inkColor = textColor)
        }
    }

    if (inspectorOpen) {
        Dialog(
            onDismissRequest = { inspectorOpen = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            val scheme = MaterialTheme.colorScheme
            val fullHScroll = rememberScrollState()
            val fullVScroll = rememberScrollState()
            val expandedColWidths = rememberMeasuredColumnWidths(
                headers = headers,
                rows = rows,
                headerStyle = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                cellStyle = MaterialTheme.typography.bodySmall,
                minWidth = 112.dp,
                maxWidth = 300.dp,
            )
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                shape = RoundedCornerShape(24.dp),
                color = scheme.surfaceContainerLow,
            ) {
                Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = titleOverride ?: stringResource(R.string.chat_table_expand),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            onClick = {
                                onCopyTsv(toTsv())
                                justCopiedTsv = true
                            },
                        ) {
                            Text(stringResource(if (justCopiedTsv) R.string.chat_copied else R.string.chat_copy_tsv))
                        }
                        IconButton(onClick = { inspectorOpen = false }) {
                            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.nav_back))
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .containChatDetailScroll()
                            .verticalScroll(fullVScroll),
                    ) {
                        TableGridBody(
                            headers = headers,
                            rows = rows,
                            textColor = scheme.onSurface,
                            borderTint = scheme.outlineVariant,
                            hScroll = fullHScroll,
                            colWidths = expandedColWidths,
                            alignments = alignments,
                            citations = citations,
                            findQuery = findQuery,
                            onOpenUrl = onOpenUrl,
                            onOpenCitation = onOpenCitation,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun rememberMeasuredColumnWidths(
    headers: List<String>,
    rows: List<List<String>>,
    headerStyle: TextStyle,
    cellStyle: TextStyle,
    minWidth: Dp,
    maxWidth: Dp,
): List<Dp> {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(headers, rows, minWidth, maxWidth) {
        val horizontalPaddingPx = with(density) { 24.dp.toPx() }
        val minPx = with(density) { minWidth.toPx() }
        val maxPx = with(density) { maxWidth.toPx() }
        headers.mapIndexed { colIdx, header ->
            var widest = measurer.measure(text = header, style = headerStyle).size.width + horizontalPaddingPx
            rows.take(40).forEach { row ->
                val raw = row.getOrNull(colIdx).orEmpty()
                if (raw.isNotEmpty()) {
                    val sample = raw.replace("**", "").replace("`", "").take(48)
                    val w = measurer.measure(text = sample, style = cellStyle).size.width + horizontalPaddingPx
                    if (w > widest) widest = w
                }
            }
            val clampedPx = widest.coerceIn(minPx, maxPx)
            with(density) { clampedPx.toDp() }
        }
    }
}

@Composable
private fun TableGridBody(
    headers: List<String>,
    rows: List<List<String>>,
    textColor: Color,
    borderTint: Color,
    hScroll: androidx.compose.foundation.ScrollState,
    colWidths: List<Dp>,
    alignments: List<MdTableAlign>,
    citations: List<WebCitation>,
    findQuery: String,
    onOpenUrl: (String) -> Unit,
    onOpenCitation: (WebCitation) -> Unit,
) {
    val linkColor = MaterialTheme.colorScheme.primary
    val findHighlightBg = MaterialTheme.colorScheme.tertiaryContainer
    Column(
        modifier = Modifier
            .containChatDetailScroll()
            .horizontalScroll(hScroll),
    ) {
        Row(
            modifier = Modifier
                .background(textColor.copy(alpha = 0.04f))
                .height(IntrinsicSize.Min),
        ) {
            headers.forEachIndexed { colIdx, header ->
                if (colIdx > 0) VerticalDivider(color = borderTint)
                val align = alignments.getOrNull(colIdx).toTextAlign()
                Text(
                    text = parseInlineMarkdown(
                        text = header,
                        textColor = textColor,
                        linkColor = linkColor,
                        citations = citations,
                        onOpenUrl = onOpenUrl,
                        onOpenCitation = onOpenCitation,
                        findQuery = findQuery,
                        findHighlightBg = findHighlightBg,
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = textColor,
                    textAlign = align,
                    modifier = Modifier
                        .width(colWidths.getOrElse(colIdx) { 136.dp })
                        .fillMaxHeight()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                )
            }
        }
        rows.forEach { row ->
            HorizontalDivider(color = borderTint)
            Row(modifier = Modifier.height(IntrinsicSize.Min)) {
                headers.indices.forEach { colIdx ->
                    if (colIdx > 0) VerticalDivider(color = borderTint)
                    val align = alignments.getOrNull(colIdx).toTextAlign()
                    Text(
                        text = parseInlineMarkdown(
                            text = row.getOrElse(colIdx) { "" },
                            textColor = textColor,
                            linkColor = linkColor,
                            citations = citations,
                            onOpenUrl = onOpenUrl,
                            onOpenCitation = onOpenCitation,
                            findQuery = findQuery,
                            findHighlightBg = findHighlightBg,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = textColor,
                        textAlign = align,
                        modifier = Modifier
                            .width(colWidths.getOrElse(colIdx) { 136.dp })
                            .fillMaxHeight()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                    )
                }
            }
        }
    }
}

private fun MdTableAlign?.toTextAlign(): TextAlign = when (this) {
    MdTableAlign.CENTER -> TextAlign.Center
    MdTableAlign.RIGHT -> TextAlign.End
    MdTableAlign.LEFT, null -> TextAlign.Start
}

private val CODE_KEYWORDS = setOf(
    "fun", "val", "var", "class", "object", "interface", "enum", "sealed", "data",
    "if", "else", "when", "for", "while", "return", "import", "package", "private",
    "internal", "public", "suspend", "override", "def", "async", "await", "const",
    "let", "function", "export", "from", "try", "catch", "throw", "true", "false",
    "null", "None", "SELECT", "FROM", "WHERE", "INSERT", "UPDATE", "JOIN",
)

private fun highlightCodeAnnotated(code: String): AnnotatedString = buildAnnotatedString {
    val lines = code.lines()
    lines.forEachIndexed { idx, line ->
        val trimmed = line.trimStart()
        when {
            trimmed.startsWith("//") || trimmed.startsWith("#") -> {
                withStyle(SpanStyle(color = Color(0xFF7F85A3), fontStyle = FontStyle.Italic)) {
                    append(line)
                }
            }
            else -> highlightLineTokens(line)
        }
        if (idx < lines.lastIndex) append('\n')
    }
}

private fun AnnotatedString.Builder.highlightLineTokens(line: String) {
    var i = 0
    while (i < line.length) {
        val ch = line[i]
        when {
            ch == '"' || ch == '\'' -> {
                val end = line.indexOf(ch, i + 1).let { if (it == -1) line.length else it + 1 }
                withStyle(SpanStyle(color = Color(0xFFC3E88D))) {
                    append(line.substring(i, end))
                }
                i = end
            }
            ch.isDigit() -> {
                var end = i + 1
                while (end < line.length && (line[end].isDigit() || line[end] == '.' || line[end] == '_')) end++
                withStyle(SpanStyle(color = Color(0xFFF78C6C))) {
                    append(line.substring(i, end))
                }
                i = end
            }
            ch.isLetter() || ch == '_' -> {
                var end = i + 1
                while (end < line.length && (line[end].isLetterOrDigit() || line[end] == '_')) end++
                val word = line.substring(i, end)
                val color = when {
                    word in CODE_KEYWORDS -> Color(0xFF82AAFF)
                    word.first().isUpperCase() -> Color(0xFFFFCB6B)
                    else -> Color(0xFFF3F5FF)
                }
                withStyle(SpanStyle(color = color)) { append(word) }
                i = end
            }
            else -> {
                append(ch)
                i++
            }
        }
    }
}
