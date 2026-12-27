package com.nexo.vivigpt.feature.chat.impl

import android.annotation.SuppressLint
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material.icons.outlined.Preview
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.theme.LocalViviGlass
import com.nexo.vivigpt.core.designsystem.theme.ViviViolet

/**
 * Sandboxed inline & fullscreen preview for HTML, SVG, Mermaid-style flow
 * specs, and LaTeX math snippets returned in assistant code blocks.
 * Runs completely offline (CSP default-src 'none', no file/content access,
 * all external navigation blocked).
 */
@Composable
internal fun ArtifactPreviewCard(
    language: String,
    source: String,
    inkColor: Color,
    onCopy: (String) -> Unit,
    onOpenCanvas: ((language: String, source: String) -> Unit)? = null,
) {
    val normLang = language.lowercase().trim()
    val isDark = LocalViviGlass.current.isDark
    var fullscreenOpen by remember { mutableStateOf(false) }
    var measuredHeightDp by remember(normLang, source) {
        mutableIntStateOf(if (normLang in setOf("latex", "math", "tex")) 108 else 210)
    }

    val badgeLabel = when (normLang) {
        "svg" -> "SVG"
        "html", "htm" -> "HTML"
        "mermaid" -> "DIAGRAM"
        "latex", "math", "tex" -> "MATH"
        else -> normLang.uppercase()
    }

    val htmlPayload = remember(normLang, source, isDark) {
        buildSandboxedArtifactHtml(normLang, source, isDark)
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("artifact_preview_card"),
        shape = RoundedCornerShape(16.dp),
        color = inkColor.copy(alpha = 0.04f),
        border = BorderStroke(1.dp, ViviViolet.copy(alpha = 0.28f)),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Preview,
                    contentDescription = null,
                    tint = ViviViolet,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = stringResource(R.string.artifact_preview_label, badgeLabel),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = inkColor,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = { onCopy(source) },
                    modifier = Modifier.testTag("artifact_copy_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ContentCopy,
                        contentDescription = stringResource(R.string.msg_copy),
                        tint = inkColor.copy(alpha = 0.72f),
                        modifier = Modifier.size(18.dp),
                    )
                }
                IconButton(
                    onClick = { fullscreenOpen = true },
                    modifier = Modifier.testTag("artifact_expand_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.OpenInFull,
                        contentDescription = stringResource(R.string.artifact_fullscreen),
                        tint = ViviViolet,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            SandboxedArtifactWebView(
                html = htmlPayload,
                allowInlineScript = normLang in setOf("html", "htm"),
                onMeasuredHeightDp = { h -> measuredHeightDp = h.coerceIn(96, 460) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(measuredHeightDp.dp),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onOpenCanvas != null) {
                    OutlinedButton(
                        onClick = { onOpenCanvas(language, source) },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("artifact_open_canvas_button"),
                    ) {
                        Icon(Icons.Outlined.EditNote, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.rich_open_canvas))
                    }
                }
                FilledTonalButton(
                    onClick = { fullscreenOpen = true },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("artifact_open_sheet_button"),
                ) {
                    Icon(Icons.Outlined.OpenInFull, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.artifact_fullscreen))
                }
            }
        }
    }

    if (fullscreenOpen) {
        ArtifactFullscreenSheet(
            badgeLabel = badgeLabel,
            html = htmlPayload,
            allowInlineScript = normLang in setOf("html", "htm"),
            onCopy = { onCopy(source) },
            onDismiss = { fullscreenOpen = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ArtifactFullscreenSheet(
    badgeLabel: String,
    html: String,
    allowInlineScript: Boolean,
    onCopy: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.artifact_preview_label, badgeLabel),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onCopy) {
                    Icon(Icons.Outlined.ContentCopy, contentDescription = stringResource(R.string.msg_copy))
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.nav_back))
                }
            }
            SandboxedArtifactWebView(
                html = html,
                allowInlineScript = allowInlineScript,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(440.dp),
            )
        }
    }
}

private class ViviHeightBridge(
    private val onHeightDp: (Int) -> Unit,
) {
    @JavascriptInterface
    fun reportHeight(heightPx: Int) {
        if (heightPx > 0) onHeightDp(heightPx)
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun SandboxedArtifactWebView(
    html: String,
    allowInlineScript: Boolean,
    onMeasuredHeightDp: ((Int) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            WebView(ctx).apply {
                settings.apply {
                    javaScriptEnabled = allowInlineScript || onMeasuredHeightDp != null
                    allowFileAccess = false
                    allowContentAccess = false
                    domStorageEnabled = false
                    javaScriptCanOpenWindowsAutomatically = false
                    setSupportMultipleWindows(false)
                    builtInZoomControls = true
                    displayZoomControls = false
                    loadWithOverviewMode = true
                    useWideViewPort = true
                    blockNetworkLoads = true
                    blockNetworkImage = true
                }
                if (onMeasuredHeightDp != null) {
                    addJavascriptInterface(ViviHeightBridge { px -> post { onMeasuredHeightDp(px) } }, "ViviArtifact")
                }
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?,
                    ): Boolean = true

                    override fun onPageFinished(view: WebView?, url: String?) {
                        super.onPageFinished(view, url)
                        if (onMeasuredHeightDp != null) {
                            view?.evaluateJavascript(
                                "(function(){var h=Math.max(document.body?document.body.scrollHeight:0,document.documentElement?document.documentElement.scrollHeight:0);if(window.ViviArtifact&&h>0){window.ViviArtifact.reportHeight(Math.ceil(h));}})();",
                                null,
                            )
                        }
                    }
                }
                loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
            }
        },
        update = { webView ->
            webView.loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
        },
    )
}

internal fun isPreviewableArtifactLanguage(language: String): Boolean =
    language.lowercase().trim() in setOf("svg", "html", "htm", "mermaid", "latex", "math", "tex")

internal fun buildSandboxedArtifactHtmlPublic(normLang: String, source: String, isDark: Boolean): String =
    buildSandboxedArtifactHtml(normLang, source, isDark)

internal fun buildSandboxedArtifactHtml(normLang: String, source: String, isDark: Boolean): String {
    val bg = if (isDark) "#111322" else "#F7F8FC"
    val fg = if (isDark) "#F1F3FF" else "#16192C"
    val card = if (isDark) "#1B1E35" else "#FFFFFF"
    val border = if (isDark) "#2E3356" else "#D9DFEE"
    val accent = "#7C5CFF"
    val csp = if (normLang in setOf("html", "htm")) {
        "default-src 'none'; style-src 'unsafe-inline'; script-src 'unsafe-inline'; img-src data:;"
    } else {
        "default-src 'none'; style-src 'unsafe-inline'; img-src data:;"
    }

    val body = when (normLang) {
        "svg" -> "<div class=\"svg-wrap\">$source</div>"
        "html", "htm" -> source
        "mermaid" -> renderMermaidFlowFallbackHtml(source, card, fg, border, accent)
        "latex", "math", "tex" -> renderMathReadableHtml(source, fg, card, border)
        else -> "<pre>${escapeHtml(source)}</pre>"
    }

    return """
        <!doctype html>
        <html>
        <head>
        <meta charset="utf-8" />
        <meta name="viewport" content="width=device-width,initial-scale=1" />
        <meta http-equiv="Content-Security-Policy" content="$csp" />
        <style>
          body { margin:0; padding:12px; background:$bg; color:$fg; font-family: sans-serif; line-height:1.45; }
          .svg-wrap { display:flex; justify-content:center; align-items:center; width:100%; }
          .svg-wrap svg { max-width:100%; height:auto; }
          .math-box { background:$card; border:1px solid $border; border-radius:12px; padding:14px 16px; font-family: Georgia, serif; font-size:18px; text-align:center; overflow-x:auto; }
          .flow { display:flex; flex-direction:column; gap:8px; align-items:stretch; }
          .edge { display:flex; align-items:center; gap:8px; flex-wrap:wrap; background:$card; border:1px solid $border; border-radius:12px; padding:8px 12px; }
          .node { font-weight:600; color:$fg; }
          .arrow { color:$accent; font-weight:700; }
          .edge-label { font-size:12px; opacity:0.72; }
          pre { margin:0; white-space:pre-wrap; word-break:break-word; font-size:13px; }
        </style>
        </head>
        <body>$body</body>
        </html>
    """.trimIndent()
}

private fun renderMathReadableHtml(raw: String, fg: String, card: String, border: String): String {
    var formatted = escapeHtml(raw.trim().removeSurrounding("$$").removeSurrounding("$"))
    val replacements = listOf(
        "\\alpha" to "α", "\\beta" to "β", "\\gamma" to "γ", "\\delta" to "δ",
        "\\epsilon" to "ε", "\\theta" to "θ", "\\lambda" to "λ", "\\mu" to "μ",
        "\\pi" to "π", "\\sigma" to "σ", "\\phi" to "φ", "\\omega" to "ω",
        "\\Delta" to "Δ", "\\Sigma" to "Σ", "\\Omega" to "Ω",
        "\\infty" to "∞", "\\leq" to "≤", "\\geq" to "≥", "\\neq" to "≠",
        "\\approx" to "≈", "\\times" to "×", "\\cdot" to "·", "\\div" to "÷",
        "\\pm" to "±", "\\rightarrow" to "→", "\\Rightarrow" to "⇒",
        "\\sum" to "∑", "\\prod" to "∏", "\\int" to "∫", "\\partial" to "∂",
        "\\nabla" to "∇", "\\in" to "∈", "\\forall" to "∀", "\\exists" to "∃",
        "\\sqrt" to "√",
    )
    replacements.forEach { (tex, glyph) -> formatted = formatted.replace(tex, glyph) }
    formatted = formatted.replace(Regex("""\\frac\{([^}]+)\}\{([^}]+)\}""")) { m ->
        "<span style=\"display:inline-flex;flex-direction:column;vertical-align:middle;text-align:center;margin:0 4px;\">" +
            "<span style=\"border-bottom:1px solid $fg;padding:0 4px;\">${m.groupValues[1]}</span>" +
            "<span style=\"padding:0 4px;\">${m.groupValues[2]}</span></span>"
    }
    formatted = formatted.replace(Regex("""\^\{([^}]+)\}"""), "<sup>$1</sup>")
    formatted = formatted.replace(Regex("""\^([A-Za-z0-9+\-])"""), "<sup>$1</sup>")
    formatted = formatted.replace(Regex("""_\{([^}]+)\}"""), "<sub>$1</sub>")
    formatted = formatted.replace(Regex("""_([A-Za-z0-9])"""), "<sub>$1</sub>")
    return "<div class=\"math-box\" style=\"background:$card;border-color:$border;color:$fg\">$formatted</div>"
}

private fun renderMermaidFlowFallbackHtml(
    raw: String,
    card: String,
    fg: String,
    border: String,
    accent: String,
): String {
    val lines = raw.lines()
        .map { it.trim() }
        .filter { it.isNotEmpty() && !it.startsWith("%%") && !it.startsWith("graph ") && !it.startsWith("flowchart ") }
    val edgeRegex = Regex("""([A-Za-z0-9_.\-\s\[\](){}]+?)\s*(-->|==>|-\\.->|->)\s*(?:\|([^|]+)\|)?\s*(.+)""")
    val rows = lines.mapNotNull { line ->
        val m = edgeRegex.find(line) ?: return@mapNotNull null
        val from = escapeHtml(cleanMermaidNode(m.groupValues[1]))
        val label = escapeHtml(m.groupValues[3].trim())
        val to = escapeHtml(cleanMermaidNode(m.groupValues[4]))
        val labelHtml = if (label.isNotEmpty()) " <span class=\"edge-label\">($label)</span>" else ""
        "<div class=\"edge\" style=\"background:$card;border-color:$border;color:$fg\">" +
            "<span class=\"node\">$from</span><span class=\"arrow\" style=\"color:$accent\">→</span>$labelHtml" +
            "<span class=\"node\">$to</span></div>"
    }
    return if (rows.isNotEmpty()) {
        "<div class=\"flow\">${rows.joinToString("")}</div>"
    } else {
        "<pre>${escapeHtml(raw)}</pre>"
    }
}

private fun cleanMermaidNode(raw: String): String = raw
    .trim()
    .replace(Regex("""^[A-Za-z0-9_]+\[(.+)\]$"""), "$1")
    .replace(Regex("""^[A-Za-z0-9_]+\((.+)\)$"""), "$1")
    .replace(Regex("""^[A-Za-z0-9_]+\{(.+)\}$"""), "$1")
    .replace("\"", "")

private fun escapeHtml(text: String): String = text
    .replace("&", "&amp;")
    .replace("<", "&lt;")
    .replace(">", "&gt;")
    .replace("\"", "&quot;")
