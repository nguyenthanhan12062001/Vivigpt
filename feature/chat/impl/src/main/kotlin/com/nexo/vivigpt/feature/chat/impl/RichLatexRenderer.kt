package com.nexo.vivigpt.feature.chat.impl

import android.util.LruCache
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexo.vivigpt.core.common.InlineMathPart
import com.nexo.vivigpt.core.common.splitInlineMath
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.theme.JetBrainsMonoFontFamily
import com.nexo.vivigpt.core.model.WebCitation
import ru.noties.jlatexmath.JLatexMathDrawable

/**
 * Single offline LaTeX rendering engine backed by bundled JLaTeXMath fonts.
 * Shared across Markdown inline math, Markdown display math, table cells,
 * fenced latex/math/tex blocks, and [com.nexo.vivigpt.core.common.RichNode.Math].
 */
internal sealed interface CachedLatexResult {
    data class Ready(
        val drawable: JLatexMathDrawable,
        val widthPx: Int,
        val heightPx: Int,
    ) : CachedLatexResult

    data object Failed : CachedLatexResult
}

internal object ViviLatexEngine {
    private const val MAX_CACHE_ENTRIES = 160
    private val cache = object : LruCache<String, CachedLatexResult>(MAX_CACHE_ENTRIES) {}

    fun render(
        rawLatex: String,
        textSizePx: Float,
        colorArgb: Int,
        displayMode: Boolean,
        paddingPx: Int = 0,
    ): CachedLatexResult {
        val prepared = prepareLatexExpression(rawLatex, displayMode)
        if (prepared.isEmpty()) return CachedLatexResult.Failed
        val roundedSize = textSizePx.coerceIn(10f, 160f).toInt()
        val key = "$displayMode|$roundedSize|$colorArgb|$paddingPx|$prepared"
        synchronized(cache) {
            cache.get(key)?.let { return it }
        }
        val result = try {
            val drawable = JLatexMathDrawable.builder(prepared)
                .textSize(roundedSize.toFloat())
                .color(colorArgb)
                .padding(paddingPx)
                .background(android.graphics.Color.TRANSPARENT)
                .align(JLatexMathDrawable.ALIGN_CENTER)
                .build()
            val w = drawable.intrinsicWidth.coerceAtLeast(1)
            val h = drawable.intrinsicHeight.coerceAtLeast(1)
            drawable.setBounds(0, 0, w, h)
            CachedLatexResult.Ready(drawable = drawable, widthPx = w, heightPx = h)
        } catch (_: Throwable) {
            CachedLatexResult.Failed
        }
        synchronized(cache) {
            cache.put(key, result)
        }
        return result
    }

    /**
     * Unwraps outer math delimiters and wraps bare multiline `\\` formulas
     * in an array environment so TeX line breaks render correctly without
     * altering any LaTeX commands.
     */
    internal fun prepareLatexExpression(raw: String, displayMode: Boolean): String {
        val unwrapped = stripOuterLatexDelimiters(raw).trim()
        if (unwrapped.isEmpty()) return ""
        val hasEnv = unwrapped.contains("\\begin{")
        val hasBareLineBreak = unwrapped.contains("\\\\")
        return if (displayMode && !hasEnv && hasBareLineBreak) {
            "\\begin{array}{c}$unwrapped\\end{array}"
        } else {
            unwrapped
        }
    }

    private fun stripOuterLatexDelimiters(raw: String): String {
        var s = raw.trim()
        var changed = true
        while (changed && s.length >= 2) {
            changed = false
            when {
                s.startsWith("\\[") && s.endsWith("\\]") && s.length >= 4 -> {
                    s = s.substring(2, s.length - 2).trim()
                    changed = true
                }
                s.startsWith("$$") && s.endsWith("$$") && s.length >= 4 -> {
                    s = s.substring(2, s.length - 2).trim()
                    changed = true
                }
                s.startsWith("\\(") && s.endsWith("\\)") && s.length >= 4 -> {
                    s = s.substring(2, s.length - 2).trim()
                    changed = true
                }
                s.startsWith("$") && s.endsWith("$") && !s.startsWith("$$") && s.length >= 2 -> {
                    s = s.substring(1, s.length - 1).trim()
                    changed = true
                }
            }
        }
        return s
    }
}

@Composable
internal fun rememberInlineLatexContent(
    formulas: List<String>,
    inkColor: Color,
    fontSize: TextUnit,
): Map<String, InlineTextContent> {
    if (formulas.isEmpty()) return emptyMap()
    val density = LocalDensity.current
    val resolvedSp = if (fontSize == TextUnit.Unspecified) 15.sp else fontSize
    val textSizePx = with(density) { (resolvedSp * 1.04f).toPx() }
    val colorArgb = inkColor.toArgb()
    val padPx = with(density) { 1.dp.roundToPx() }

    return remember(formulas, colorArgb, textSizePx.toInt()) {
        val map = LinkedHashMap<String, InlineTextContent>(formulas.size)
        formulas.forEachIndexed { idx, latex ->
            val key = inlineMathKey(idx)
            when (val rendered = ViviLatexEngine.render(latex, textSizePx, colorArgb, displayMode = false, paddingPx = padPx)) {
                is CachedLatexResult.Ready -> {
                    val widthSp = with(density) { rendered.widthPx.toSp() }
                    val heightSp = with(density) { rendered.heightPx.toSp() }
                    map[key] = InlineTextContent(
                        placeholder = Placeholder(
                            width = widthSp,
                            height = heightSp,
                            placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter,
                        ),
                    ) {
                        Canvas(
                            modifier = Modifier
                                .width(with(density) { rendered.widthPx.toDp() })
                                .height(with(density) { rendered.heightPx.toDp() }),
                        ) {
                            rendered.drawable.setBounds(0, 0, size.width.toInt(), size.height.toInt())
                            rendered.drawable.draw(drawContext.canvas.nativeCanvas)
                        }
                    }
                }
                CachedLatexResult.Failed -> Unit
            }
        }
        map
    }
}

internal fun inlineMathKey(index: Int): String = "vivi_math_$index"

@Composable
internal fun ViviLatexDisplayView(
    latex: String,
    inkColor: Color,
    modifier: Modifier = Modifier,
    textSize: TextUnit = 18.sp,
    horizontalPadding: Dp = 12.dp,
    verticalPadding: Dp = 10.dp,
    showCardSurface: Boolean = true,
) {
    val density = LocalDensity.current
    val textSizePx = with(density) { textSize.toPx() }
    val colorArgb = inkColor.toArgb()
    val padPx = with(density) { 4.dp.roundToPx() }

    val rendered = remember(latex, textSizePx.toInt(), colorArgb) {
        ViviLatexEngine.render(
            rawLatex = latex,
            textSizePx = textSizePx,
            colorArgb = colorArgb,
            displayMode = true,
            paddingPx = padPx,
        )
    }

    when (rendered) {
        is CachedLatexResult.Ready -> {
            val widthDp = with(density) { rendered.widthPx.toDp() }
            val heightDp = with(density) { rendered.heightPx.toDp() }
            val content: @Composable () -> Unit = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .containChatDetailScroll()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = horizontalPadding, vertical = verticalPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(
                        modifier = Modifier
                            .width(widthDp)
                            .height(heightDp)
                            .testTag("latex_rendered_canvas"),
                    ) {
                        rendered.drawable.setBounds(0, 0, rendered.widthPx, rendered.heightPx)
                        rendered.drawable.draw(drawContext.canvas.nativeCanvas)
                    }
                }
            }
            if (showCardSurface) {
                Surface(
                    modifier = modifier
                        .fillMaxWidth()
                        .testTag("latex_display_block"),
                    shape = RoundedCornerShape(14.dp),
                    color = inkColor.copy(alpha = 0.04f),
                    border = BorderStroke(0.5.dp, inkColor.copy(alpha = 0.12f)),
                ) {
                    content()
                }
            } else {
                Box(
                    modifier = modifier
                        .fillMaxWidth()
                        .testTag("latex_display_block"),
                ) {
                    content()
                }
            }
        }
        CachedLatexResult.Failed -> {
            LatexFallbackBox(
                rawLatex = latex,
                inkColor = inkColor,
                modifier = modifier,
            )
        }
    }
}

@Composable
private fun LatexFallbackBox(
    rawLatex: String,
    inkColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("latex_fallback_block"),
        shape = RoundedCornerShape(12.dp),
        color = inkColor.copy(alpha = 0.05f),
        border = BorderStroke(1.dp, inkColor.copy(alpha = 0.18f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(R.string.artifact_preview_label, "MATH"),
                style = MaterialTheme.typography.labelSmall,
                color = inkColor.copy(alpha = 0.65f),
            )
            SelectionContainer {
                Text(
                    text = rawLatex,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = inkColor,
                    modifier = Modifier
                        .fillMaxWidth()
                        .containChatDetailScroll()
                        .horizontalScroll(rememberScrollState()),
                )
            }
        }
    }
}

private const val MATH_SENTINEL_PREFIX = "\uE000VM"
private const val MATH_SENTINEL_SUFFIX = "\uE001"
private val MATH_SENTINEL_REGEX = Regex("""\uE000VM(\d+)\uE001""")

internal data class InlineMarkdownResult(
    val annotated: AnnotatedString,
    val mathFormulas: List<String> = emptyList(),
)

internal fun maskInlineMathForMarkdown(
    text: String,
    isStreaming: Boolean,
): Pair<String, List<String>> {
    if (text.isEmpty() || ('$' !in text && "\\(" !in text)) {
        return text to emptyList()
    }
    val parts = splitInlineMath(text, isStreaming = isStreaming)
    if (parts.size == 1 && parts[0] is InlineMathPart.Text) {
        return text to emptyList()
    }
    val formulas = mutableListOf<String>()
    val masked = buildString(text.length) {
        parts.forEach { part ->
            when (part) {
                is InlineMathPart.Text -> append(part.value)
                is InlineMathPart.Math -> {
                    val idx = formulas.size
                    formulas += part.latex
                    append(MATH_SENTINEL_PREFIX)
                    append(idx)
                    append(MATH_SENTINEL_SUFFIX)
                }
                InlineMathPart.IncompleteMath -> Unit
            }
        }
    }
    return masked to formulas
}

internal fun AnnotatedString.Builder.appendTextWithMathSentinels(
    segment: String,
    mathFormulas: List<String>,
) {
    if (mathFormulas.isEmpty() || MATH_SENTINEL_PREFIX !in segment) {
        append(segment)
        return
    }
    var cursor = 0
    for (match in MATH_SENTINEL_REGEX.findAll(segment)) {
        if (match.range.first > cursor) {
            append(segment.substring(cursor, match.range.first))
        }
        val idx = match.groupValues[1].toIntOrNull()
        val latex = if (idx != null) mathFormulas.getOrNull(idx) else null
        if (idx != null && latex != null) {
            appendInlineContent(id = inlineMathKey(idx), alternateText = latex)
        }
        cursor = match.range.last + 1
    }
    if (cursor < segment.length) {
        append(segment.substring(cursor))
    }
}

@Composable
internal fun RichInlineText(
    text: String,
    textColor: Color,
    linkColor: Color,
    style: TextStyle,
    modifier: Modifier = Modifier,
    fontWeight: FontWeight? = null,
    textAlign: TextAlign = TextAlign.Unspecified,
    isStreaming: Boolean = false,
    trailingCursorColor: Color? = null,
    citations: List<WebCitation> = emptyList(),
    findQuery: String = "",
    findHighlightBg: Color = Color(0x44FFD54F),
    onOpenUrl: (String) -> Unit = {},
    onOpenCitation: (WebCitation) -> Unit = {},
) {
    val parsed = remember(text, textColor, linkColor, citations, findQuery, findHighlightBg, isStreaming) {
        parseInlineMarkdownWithMath(
            text = text,
            textColor = textColor,
            linkColor = linkColor,
            citations = citations,
            onOpenUrl = onOpenUrl,
            onOpenCitation = onOpenCitation,
            findQuery = findQuery,
            findHighlightBg = findHighlightBg,
            isStreaming = isStreaming,
        )
    }
    val inlineContent = rememberInlineLatexContent(
        formulas = parsed.mathFormulas,
        inkColor = textColor,
        fontSize = style.fontSize,
    )
    val displayText = if (trailingCursorColor != null) {
        buildAnnotatedString {
            append(parsed.annotated)
            withStyle(SpanStyle(color = trailingCursorColor, fontWeight = FontWeight.Bold)) {
                append(" ▏")
            }
        }
    } else {
        parsed.annotated
    }
    Text(
        text = displayText,
        inlineContent = inlineContent,
        style = if (fontWeight != null) style.copy(fontWeight = fontWeight) else style,
        color = textColor,
        textAlign = textAlign,
        modifier = modifier,
    )
}

