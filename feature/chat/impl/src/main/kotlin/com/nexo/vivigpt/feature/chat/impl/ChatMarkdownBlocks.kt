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
