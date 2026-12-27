package com.nexo.vivigpt.feature.chat.impl

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.LinkInteractionListener
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexo.vivigpt.core.common.MdBlock
import com.nexo.vivigpt.core.common.RichNode
import com.nexo.vivigpt.core.common.parseMarkdownBlocks as coreParseMarkdownBlocks
import com.nexo.vivigpt.core.designsystem.theme.JetBrainsMonoFontFamily
import com.nexo.vivigpt.core.model.WebCitation

internal fun parseMarkdownBlocks(raw: String): List<MdBlock> = coreParseMarkdownBlocks(raw)

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MarkdownResponseBody(
    markdown: String,
    textColor: Color,
    headerTint: Color,
    headingRequesters: List<BringIntoViewRequester> = emptyList(),
    headingStartIndex: Int = 0,
    isStreaming: Boolean = false,
    citations: List<WebCitation> = emptyList(),
    findQuery: String = "",
    onOpenUrl: (String) -> Unit = {},
    onOpenCitation: (WebCitation) -> Unit = {},
    onCopyCode: (String) -> Unit,
    onCopyTsv: (String) -> Unit = {},
    onOpenCanvas: ((language: String, source: String) -> Unit)? = null,
    onPinBlock: ((title: String, markdown: String) -> Unit)? = null,
) {
    val blocks = remember(markdown, isStreaming) { coreParseMarkdownBlocks(markdown, isStreaming = isStreaming) }
    val linkColor = MaterialTheme.colorScheme.primary
    val findHighlightBg = MaterialTheme.colorScheme.tertiaryContainer
    val quoteBarColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
    val quoteBgColor = textColor.copy(alpha = 0.04f)
    val cursorAlpha = if (isStreaming) {
        val transition = rememberInfiniteTransition(label = "stream_cursor")
        val a by transition.animateFloat(
            initialValue = 1f,
            targetValue = 0.15f,
            animationSpec = infiniteRepeatable(animation = tween(520), repeatMode = RepeatMode.Reverse),
            label = "cursor_blink",
        )
        a
    } else {
        0f
    }

    var headingCursor = headingStartIndex
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        blocks.forEachIndexed { blockIdx, block ->
            val isLastBlock = blockIdx == blocks.lastIndex
            when (block) {
                is MdBlock.Heading -> {
                    val req = headingRequesters.getOrNull(headingCursor++)
                    val style = when (block.level) {
                        1 -> MaterialTheme.typography.titleLarge
                        2 -> MaterialTheme.typography.titleMedium
                        else -> MaterialTheme.typography.titleSmall
                    }
                    RichInlineText(
                        text = block.text,
                        textColor = textColor,
                        linkColor = linkColor,
                        style = style,
                        fontWeight = FontWeight.Bold,
                        isStreaming = isStreaming && isLastBlock,
                        citations = citations,
                        findQuery = findQuery,
                        findHighlightBg = findHighlightBg,
                        onOpenUrl = onOpenUrl,
                        onOpenCitation = onOpenCitation,
                        modifier = if (req != null) Modifier.bringIntoViewRequester(req) else Modifier,
                    )
                }

                is MdBlock.Paragraph -> {
                    RichInlineText(
                        text = block.text,
                        textColor = textColor,
                        linkColor = linkColor,
                        style = MaterialTheme.typography.bodyLarge,
                        isStreaming = isStreaming && isLastBlock,
                        trailingCursorColor = if (isStreaming && isLastBlock) linkColor.copy(alpha = cursorAlpha) else null,
                        citations = citations,
                        findQuery = findQuery,
                        findHighlightBg = findHighlightBg,
                        onOpenUrl = onOpenUrl,
                        onOpenCitation = onOpenCitation,
                    )
                }

                is MdBlock.ListBlock -> {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        block.items.forEachIndexed { itemIdx, item ->
                            val isLastItem = isLastBlock && itemIdx == block.items.lastIndex
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = if (item.nested) 16.dp else 0.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = item.marker,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = textColor.copy(alpha = 0.72f),
                                    modifier = Modifier.widthIn(min = 16.dp),
                                )
                                RichInlineText(
                                    text = item.text,
                                    textColor = textColor,
                                    linkColor = linkColor,
                                    style = MaterialTheme.typography.bodyLarge,
                                    isStreaming = isStreaming && isLastItem,
                                    trailingCursorColor = if (isStreaming && isLastItem) linkColor.copy(alpha = cursorAlpha) else null,
                                    citations = citations,
                                    findQuery = findQuery,
                                    findHighlightBg = findHighlightBg,
                                    onOpenUrl = onOpenUrl,
                                    onOpenCitation = onOpenCitation,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }

                is MdBlock.QuoteBlock -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                            .clip(RoundedCornerShape(8.dp))
                            .background(quoteBgColor)
                            .padding(end = 10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .fillMaxHeight()
                                .background(quoteBarColor),
                        )
                        RichInlineText(
                            text = block.text,
                            textColor = textColor.copy(alpha = 0.88f),
                            linkColor = linkColor,
                            style = MaterialTheme.typography.bodyMedium,
                            isStreaming = isStreaming && isLastBlock,
                            citations = citations,
                            findQuery = findQuery,
                            findHighlightBg = findHighlightBg,
                            onOpenUrl = onOpenUrl,
                            onOpenCitation = onOpenCitation,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        )
                    }
                }

                is MdBlock.MathBlock -> {
                    if (block.isComplete) {
                        ViviLatexDisplayView(
                            latex = block.latex,
                            inkColor = textColor,
                            showCardSurface = true,
                            modifier = Modifier.padding(vertical = 2.dp),
                        )
                    }
                }

                is MdBlock.HorizontalRule -> HorizontalDivider(
                    modifier = Modifier.padding(vertical = 4.dp),
                    color = textColor.copy(alpha = 0.14f),
                )
                is MdBlock.CodeBlock -> {
                    if (isPreviewableArtifactLanguage(block.language)) {
                        ArtifactPreviewCard(
                            language = block.language,
                            source = block.code,
                            inkColor = textColor,
                            onCopy = onCopyCode,
                            onOpenCanvas = onOpenCanvas,
                        )
                    } else {
                        HighlightedCodeCard(
                            language = block.language,
                            code = block.code,
                            textColor = textColor,
                            onCopy = onCopyCode,
                            onOpenCanvas = onOpenCanvas,
                        )
                    }
                }

                is MdBlock.TableBlock -> {
                    ComparisonTableCard(
                        headers = block.headers,
                        rows = block.rows,
                        textColor = textColor,
                        headerTint = headerTint,
                        alignments = block.alignments,
                        citations = citations,
                        findQuery = findQuery,
                        onOpenUrl = onOpenUrl,
                        onOpenCitation = onOpenCitation,
                        onCopyTsv = onCopyTsv,
                        onPinBlock = onPinBlock,
                    )
                }

                is MdBlock.ImageBlock -> {
                    RichImageNode(
                        node = RichNode.Image(
                            url = block.url,
                            alt = block.alt,
                            caption = block.alt,
                        ),
                        inkColor = textColor,
                    )
                }
            }
        }
    }
}

private val INLINE_TOKEN_REGEX = Regex(
    """(`[^`\n]+`)|(\[([^\]\n]+)\]\((https?://[^\s)\n]+)\))|(\[(\d{1,2})\])|(https?://[^\s<>()\n]+)|(\*\*[^*\n]+\*\*)|(__[^_\n]+__)|(~~[^~\n]+~~)|(\*[^*\n]+\*)|(_[^_\n]+_)""",
)

internal fun parseInlineMarkdownWithMath(
    text: String,
    textColor: Color,
    linkColor: Color = Color(0xFF6B7CFF),
    citations: List<WebCitation> = emptyList(),
    onOpenUrl: (String) -> Unit = {},
    onOpenCitation: (WebCitation) -> Unit = {},
    findQuery: String = "",
    findHighlightBg: Color = Color(0x44FFD54F),
    isStreaming: Boolean = false,
): InlineMarkdownResult {
    val (maskedText, mathFormulas) = maskInlineMathForMarkdown(text, isStreaming = isStreaming)
    val parsed = buildAnnotatedString {
        appendFormattedSpan(
            text = maskedText,
            textColor = textColor,
            linkColor = linkColor,
            citations = citations,
            onOpenUrl = onOpenUrl,
            onOpenCitation = onOpenCitation,
            mathFormulas = mathFormulas,
        )
    }
    val needle = findQuery.trim()
    val finalText = if (needle.isEmpty()) parsed else applyFindHighlight(parsed, needle, findHighlightBg, textColor)
    return InlineMarkdownResult(annotated = finalText, mathFormulas = mathFormulas)
}

internal fun parseInlineMarkdown(
    text: String,
    textColor: Color,
    linkColor: Color = Color(0xFF6B7CFF),
    citations: List<WebCitation> = emptyList(),
    onOpenUrl: (String) -> Unit = {},
    onOpenCitation: (WebCitation) -> Unit = {},
    findQuery: String = "",
    findHighlightBg: Color = Color(0x44FFD54F),
): AnnotatedString {
    val parsed = buildAnnotatedString {
        appendFormattedSpan(
            text = text,
            textColor = textColor,
            linkColor = linkColor,
            citations = citations,
            onOpenUrl = onOpenUrl,
            onOpenCitation = onOpenCitation,
        )
    }
    val needle = findQuery.trim()
    return if (needle.isEmpty()) parsed else applyFindHighlight(parsed, needle, findHighlightBg, textColor)
}

private fun AnnotatedString.Builder.appendFormattedSpan(
    text: String,
    textColor: Color,
    linkColor: Color,
    citations: List<WebCitation>,
    onOpenUrl: (String) -> Unit,
    onOpenCitation: (WebCitation) -> Unit,
    mathFormulas: List<String> = emptyList(),
) {
    var cursor = 0
    for (match in INLINE_TOKEN_REGEX.findAll(text)) {
        if (match.range.first > cursor) {
            appendTextWithMathSentinels(text.substring(cursor, match.range.first), mathFormulas)
        }
        val token = match.value
        when {
            token.startsWith("`") && token.endsWith("`") && token.length >= 2 -> {
                withStyle(
                    SpanStyle(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 13.sp,
                        background = textColor.copy(alpha = 0.09f),
                    ),
                ) {
                    append(" ${token.substring(1, token.length - 1)} ")
                }
            }
            match.groups[2] != null -> {
                val label = match.groupValues[3]
                val url = match.groupValues[4]
                val matchedCitation = citations.firstOrNull { it.url == url }
                withLink(
                    LinkAnnotation.Clickable(
                        tag = "md_link_$url",
                        styles = TextLinkStyles(
                            style = SpanStyle(
                                color = linkColor,
                                textDecoration = TextDecoration.Underline,
                                fontWeight = FontWeight.Medium,
                            ),
                        ),
                        linkInteractionListener = LinkInteractionListener {
                            if (matchedCitation != null) onOpenCitation(matchedCitation) else onOpenUrl(url)
                        },
                    ),
                ) {
                    appendFormattedSpan(label, linkColor, linkColor, citations, onOpenUrl, onOpenCitation, mathFormulas)
                }
            }
            match.groups[5] != null -> {
                val index = match.groupValues[6].toIntOrNull()?.minus(1)
                val cit = if (index != null) citations.getOrNull(index) else null
                val oneBased = (index ?: 0) + 1
                if (cit != null) {
                    withLink(
                        LinkAnnotation.Clickable(
                            tag = "citation_$oneBased",
                            styles = TextLinkStyles(
                                style = SpanStyle(
                                    color = linkColor,
                                    background = linkColor.copy(alpha = 0.14f),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                ),
                            ),
                            linkInteractionListener = LinkInteractionListener { onOpenCitation(cit) },
                        ),
                    ) {
                        append(" [$oneBased] ")
                    }
                } else {
                    append(token)
                }
            }
            match.groups[7] != null -> {
                val trimmedUrl = token.trimEnd('.', ',', ';', ')', ']')
                val trailing = token.removePrefix(trimmedUrl)
                withLink(
                    LinkAnnotation.Clickable(
                        tag = "bare_url_$trimmedUrl",
                        styles = TextLinkStyles(
                            style = SpanStyle(
                                color = linkColor,
                                textDecoration = TextDecoration.Underline,
                            ),
                        ),
                        linkInteractionListener = LinkInteractionListener { onOpenUrl(trimmedUrl) },
                    ),
                ) {
                    append(trimmedUrl)
                }
                if (trailing.isNotEmpty()) append(trailing)
            }
            (token.startsWith("**") && token.endsWith("**")) ||
                (token.startsWith("__") && token.endsWith("__")) -> {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                    appendFormattedSpan(
                        token.substring(2, token.length - 2),
                        textColor,
                        linkColor,
                        citations,
                        onOpenUrl,
                        onOpenCitation,
                        mathFormulas,
                    )
                }
            }
            token.startsWith("~~") && token.endsWith("~~") -> {
                withStyle(
                    SpanStyle(
                        textDecoration = TextDecoration.LineThrough,
                        color = textColor.copy(alpha = 0.65f),
                    ),
                ) {
                    appendFormattedSpan(
                        token.substring(2, token.length - 2),
                        textColor,
                        linkColor,
                        citations,
                        onOpenUrl,
                        onOpenCitation,
                        mathFormulas,
                    )
                }
            }
            (token.startsWith("*") && token.endsWith("*")) ||
                (token.startsWith("_") && token.endsWith("_")) -> {
                withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                    appendFormattedSpan(
                        token.substring(1, token.length - 1),
                        textColor,
                        linkColor,
                        citations,
                        onOpenUrl,
                        onOpenCitation,
                        mathFormulas,
                    )
                }
            }
            else -> appendTextWithMathSentinels(token, mathFormulas)
        }
        cursor = match.range.last + 1
    }
    if (cursor < text.length) {
        appendTextWithMathSentinels(text.substring(cursor), mathFormulas)
    }
}

private fun applyFindHighlight(
    source: AnnotatedString,
    needle: String,
    bgColor: Color,
    fgColor: Color,
): AnnotatedString {
    val lowerText = source.text.lowercase()
    val lowerNeedle = needle.lowercase()
    if (!lowerText.contains(lowerNeedle)) return source
    return buildAnnotatedString {
        append(source)
        var start = 0
        while (true) {
            val idx = lowerText.indexOf(lowerNeedle, start)
            if (idx < 0) break
            addStyle(
                style = SpanStyle(
                    background = bgColor,
                    color = fgColor,
                    fontWeight = FontWeight.SemiBold,
                ),
                start = idx,
                end = idx + needle.length,
            )
            start = idx + needle.length
        }
    }
}
