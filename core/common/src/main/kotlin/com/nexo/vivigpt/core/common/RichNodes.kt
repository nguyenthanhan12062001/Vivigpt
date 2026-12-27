package com.nexo.vivigpt.core.common

import java.net.URI

/**
 * Extended Generative UI component schema and strict decoder for ViviGpt.
 * Shares the single `parseRichMessage` / `MiniJsonReader` pipeline in `core:common`
 * with full backwards compatibility for existing `vivigpt-ui` / `harness-ui` blocks.
 */
sealed interface RichNode {
    // --- Existing Core Components (preserved) ---
    data class Callout(
        val title: String,
        val body: String,
        val tone: String,
    ) : RichNode

    data class Metrics(
        val title: String,
        val items: List<MetricItem>,
    ) : RichNode

    data class Chart(
        val title: String,
        val kind: String,
        val unit: String,
        val caption: String,
        val series: List<ChartSeries>,
        val showLegend: Boolean = series.size > 1,
        val minY: Double? = null,
        val maxY: Double? = null,
        val stacked: Boolean = false,
    ) : RichNode

    data class Steps(
        val title: String,
        val items: List<StepEntry>,
    ) : RichNode

    data class Details(
        val title: String,
        val body: String,
        val open: Boolean,
    ) : RichNode

    data class Choices(
        val title: String,
        val options: List<ChoiceOption>,
    ) : RichNode

    data class Table(
        val title: String,
        val columns: List<String>,
        val rows: List<List<String>>,
    ) : RichNode

    data object Divider : RichNode

    // --- Text Components ---
    data class Heading(
        val text: String,
        val level: Int = 2,
    ) : RichNode

    data class RichText(
        val text: String,
        val tone: String = "neutral",
    ) : RichNode

    data class Badge(
        val text: String,
        val tone: String = "neutral",
        val icon: String = "",
    ) : RichNode

    data class Caption(
        val text: String,
        val align: String = "start",
    ) : RichNode

    data class Math(
        val expression: String,
        val label: String = "",
    ) : RichNode

    // --- Layout Components (nested children) ---
    data class Box(
        val children: List<RichNode>,
        val tone: String = "none",
        val align: String = "start",
        val paddingDp: Int = 12,
    ) : RichNode

    data class Row(
        val children: List<RichNode>,
        val gapDp: Int = 8,
        val align: String = "center",
        val scrollable: Boolean = true,
    ) : RichNode

    data class Column(
        val children: List<RichNode>,
        val gapDp: Int = 8,
        val align: String = "start",
    ) : RichNode

    data class Grid(
        val columns: Int,
        val children: List<RichNode>,
        val gapDp: Int = 8,
    ) : RichNode

    data class Stack(
        val children: List<RichNode>,
        val align: String = "top_start",
    ) : RichNode

    data class Card(
        val title: String,
        val subtitle: String = "",
        val tone: String = "neutral",
        val children: List<RichNode>,
        val action: UiAction? = null,
    ) : RichNode

    data class Carousel(
        val title: String = "",
        val children: List<RichNode>,
    ) : RichNode

    data class Popover(
        val triggerLabel: String,
        val title: String = "",
        val body: String = "",
        val children: List<RichNode> = emptyList(),
    ) : RichNode

    data class Reveal(
        val title: String,
        val buttonLabel: String = "",
        val revealed: Boolean = false,
        val children: List<RichNode>,
    ) : RichNode

    // --- Data Components ---
    data class PieChart(
        val title: String,
        val slices: List<PieSlice>,
        val unit: String = "",
        val caption: String = "",
        val donut: Boolean = true,
    ) : RichNode

    data class Progress(
        val label: String,
        val value: Double,
        val max: Double = 100.0,
        val indeterminate: Boolean = false,
        val unit: String = "%",
        val kind: String = "linear",
        val caption: String = "",
        val tone: String = "primary",
    ) : RichNode

    // --- Media Components ---
    data class Image(
        val url: String,
        val alt: String = "",
        val caption: String = "",
        val aspectRatio: Float = 1.6f,
    ) : RichNode

    data class ImageGallery(
        val title: String = "",
        val items: List<GalleryImageItem>,
    ) : RichNode

    data class Video(
        val url: String,
        val title: String,
        val thumbnailUrl: String = "",
        val duration: String = "",
        val caption: String = "",
    ) : RichNode

    // --- Interactive Components ---
    data class Button(
        val id: String,
        val label: String,
        val variant: String = "filled",
        val tone: String = "primary",
        val disabled: Boolean = false,
        val action: UiAction? = null,
    ) : RichNode

    data class TextInput(
        val id: String,
        val label: String,
        val placeholder: String = "",
        val defaultValue: String = "",
        val inputType: String = "text",
        val helper: String = "",
        val required: Boolean = false,
    ) : RichNode

    data class Textarea(
        val id: String,
        val label: String,
        val placeholder: String = "",
        val defaultValue: String = "",
        val minLines: Int = 3,
        val maxLines: Int = 6,
        val helper: String = "",
        val required: Boolean = false,
    ) : RichNode

    data class Checkbox(
        val id: String,
        val label: String,
        val defaultChecked: Boolean = false,
        val description: String = "",
    ) : RichNode

    data class RadioGroup(
        val id: String,
        val label: String,
        val options: List<SelectionOption>,
        val defaultSelected: String = "",
    ) : RichNode

    data class Select(
        val id: String,
        val label: String,
        val placeholder: String = "",
        val options: List<SelectionOption>,
        val defaultSelected: String = "",
    ) : RichNode

    data class Slider(
        val id: String,
        val label: String,
        val min: Double = 0.0,
        val max: Double = 100.0,
        val step: Double = 1.0,
        val defaultValue: Double = min,
        val unit: String = "",
    ) : RichNode

    data class DatePicker(
        val id: String,
        val label: String,
        val placeholder: String = "",
        val defaultValue: String = "",
    ) : RichNode

    data class Form(
        val id: String,
        val title: String = "",
        val description: String = "",
        val submitLabel: String = "",
        val promptPrefix: String = "",
        val action: UiAction? = null,
        val children: List<RichNode>,
    ) : RichNode

    // --- Specialized Components ---
    data class CodeBlock(
        val language: String,
        val code: String,
        val title: String = "",
    ) : RichNode

    data class Citation(
        val title: String,
        val url: String,
        val domain: String,
        val snippet: String = "",
        val index: Int = 0,
    ) : RichNode

    data class EntityLink(
        val label: String,
        val entityType: String = "topic",
        val prompt: String = "",
        val url: String = "",
    ) : RichNode

    data class FileReference(
        val name: String,
        val path: String = "",
        val line: Int? = null,
        val language: String = "",
        val snippet: String = "",
    ) : RichNode
}

/**
 * Strictly whitelisted actions that Generative UI components may trigger.
 * Arbitrary code execution, shell commands, intents, or non-HTTP schemes are rejected.
 */
sealed interface UiAction {
    data class SendPrompt(val prompt: String, val label: String = "") : UiAction
    data class SubmitForm(
        val formId: String,
        val title: String = "",
        val promptPrefix: String = "",
    ) : UiAction
    data class OpenUrl(val url: String) : UiAction
    data class CopyText(val text: String) : UiAction
    data class ToggleState(val targetId: String) : UiAction
    data class OpenCitation(
        val title: String,
        val url: String,
        val domain: String,
        val snippet: String = "",
    ) : UiAction
}

data class MetricItem(val label: String, val value: String, val delta: String = "")
data class ChartPoint(val label: String, val value: Double)
data class ChartSeries(val name: String, val points: List<ChartPoint>, val colorHex: String = "")
data class PieSlice(val label: String, val value: Double, val colorHex: String = "")
data class StepEntry(val title: String, val detail: String = "", val done: Boolean = false)
data class ChoiceOption(val label: String, val prompt: String)
data class GalleryImageItem(val url: String, val alt: String = "", val caption: String = "")
data class SelectionOption(val label: String, val value: String, val description: String = "")

private const val MAX_TOP_LEVEL_NODES = 16
private const val MAX_CHILDREN_PER_NODE = 16
private const val MAX_NESTING_DEPTH = 4

fun sanitizeHttpUrl(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() || it.code < 0x20 }) return null
    val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
    val scheme = uri.scheme?.lowercase() ?: return null
    if (scheme != "https" && scheme != "http") return null
    if (uri.host.isNullOrBlank()) return null
    if (uri.userInfo != null) return null
    return trimmed
}

internal fun decodeUiBlockNodes(jsonText: String): List<RichNode> {
    val parsed = runCatching { MiniJsonReader(jsonText).parseValue() }.getOrNull() ?: return emptyList()
    val rawNodes = when (parsed) {
        is Map<*, *> -> {
            val items = parsed["items"] as? List<*>
            val nodes = parsed["nodes"] as? List<*>
            val children = parsed["children"] as? List<*>
            val hasType = parsed.str("type").isNotBlank()
            when {
                hasType -> listOf(parsed)
                nodes != null -> nodes
                items != null -> items
                children != null -> children
                else -> listOf(parsed)
            }
        }
        is List<*> -> parsed
        else -> emptyList()
    }
    return rawNodes.mapNotNullIndexed { idx, raw ->
        val map = raw as? Map<*, *> ?: return@mapNotNullIndexed null
        mapToRichNode(map, depth = 0, autoKeyPrefix = "n$idx")
    }.take(MAX_TOP_LEVEL_NODES)
}

internal fun summarizeRichNode(node: RichNode): String = when (node) {
    is RichNode.Callout -> listOf(node.title, node.body).filter { it.isNotBlank() }.joinToString(": ")
    is RichNode.Metrics -> node.items.joinToString(" | ") { "${it.label}: ${it.value}" }
    is RichNode.Chart -> node.title
    is RichNode.PieChart -> node.title
    is RichNode.Progress -> "${node.label}: ${node.value}"
    is RichNode.Steps -> node.items.joinToString("\n") { "- ${it.title}" }
    is RichNode.Details -> listOf(node.title, node.body).filter { it.isNotBlank() }.joinToString("\n")
    is RichNode.Choices -> node.title
    is RichNode.Table -> node.title
    is RichNode.Heading -> node.text
    is RichNode.RichText -> node.text
    is RichNode.Badge -> node.text
    is RichNode.Caption -> node.text
    is RichNode.Math -> listOf(node.label, node.expression).filter { it.isNotBlank() }.joinToString(": ")
    is RichNode.Box -> node.children.joinToString("\n") { summarizeRichNode(it) }
    is RichNode.Row -> node.children.joinToString(" | ") { summarizeRichNode(it) }
    is RichNode.Column -> node.children.joinToString("\n") { summarizeRichNode(it) }
    is RichNode.Grid -> node.children.joinToString("\n") { summarizeRichNode(it) }
    is RichNode.Stack -> node.children.joinToString("\n") { summarizeRichNode(it) }
    is RichNode.Card -> listOf(node.title, node.subtitle).filter { it.isNotBlank() }.joinToString(" — ")
    is RichNode.Carousel -> node.title
    is RichNode.Popover -> listOf(node.triggerLabel, node.body).filter { it.isNotBlank() }.joinToString(": ")
    is RichNode.Reveal -> node.title
    is RichNode.Image -> node.caption.ifBlank { node.alt }
    is RichNode.ImageGallery -> node.title
    is RichNode.Video -> node.title
    is RichNode.Button -> node.label
    is RichNode.TextInput -> node.label
    is RichNode.Textarea -> node.label
    is RichNode.Checkbox -> node.label
    is RichNode.RadioGroup -> node.label
    is RichNode.Select -> node.label
    is RichNode.Slider -> "${node.label}: ${node.defaultValue}"
    is RichNode.DatePicker -> node.label
    is RichNode.Form -> listOf(node.title, node.description).filter { it.isNotBlank() }.joinToString(": ")
    is RichNode.CodeBlock -> node.title.ifBlank { node.code }
    is RichNode.Citation -> listOf(node.title, node.url).filter { it.isNotBlank() }.joinToString(" - ")
    is RichNode.EntityLink -> node.label
    is RichNode.FileReference -> node.path.ifBlank { node.name }
    RichNode.Divider -> ""
}

private fun mergePropsAndData(raw: Map<*, *>): Map<*, *> {
    val props = raw["props"] as? Map<*, *> ?: raw["config"] as? Map<*, *>
    val data = raw["data"] as? Map<*, *>
    if (props == null && data == null) return raw
    val merged = LinkedHashMap<Any?, Any?>()
    props?.forEach { (k, v) -> merged[k] = v }
    data?.forEach { (k, v) -> merged[k] = v }
    raw.forEach { (k, v) ->
        if (k != "props" && k != "config") {
            merged[k] = v
        }
    }
    return merged
}

private fun mapToRichNode(rawMap: Map<*, *>, depth: Int, autoKeyPrefix: String): RichNode? {
    if (depth > MAX_NESTING_DEPTH) return null
    val map = mergePropsAndData(rawMap)
    val type = map.str("type").lowercase().replace('-', '_')
    val fallbackId = map.str("id").ifBlank { map.str("name") }.ifBlank { autoKeyPrefix }

    fun parseChildren(): List<RichNode> {
        if (depth >= MAX_NESTING_DEPTH) return emptyList()
        val rawKids = (map["children"] as? List<*>) ?: (map["items"] as? List<*>) ?: return emptyList()
        return rawKids.mapNotNullIndexed { idx, child ->
            val childMap = child as? Map<*, *> ?: return@mapNotNullIndexed null
            mapToRichNode(childMap, depth = depth + 1, autoKeyPrefix = "${fallbackId}_$idx")
        }.take(MAX_CHILDREN_PER_NODE)
    }

    return when (type) {
        // --- Existing Core Components ---
        "callout", "note", "alert" -> {
            val body = map.str("body").ifBlank { map.str("text") }
            val title = map.str("title")
            if (body.isBlank() && title.isBlank()) null
            else RichNode.Callout(title = title, body = body, tone = map.str("tone").ifBlank { "info" })
        }
        "metrics", "stats", "kpi" -> {
            val list = (map["items"] as? List<*> ?: map["data"] as? List<*>).orEmpty().mapNotNull { raw ->
                val item = raw as? Map<*, *> ?: return@mapNotNull null
                val label = item.str("label")
                val value = item.str("value")
                if (label.isBlank() || value.isBlank()) null
                else MetricItem(label = label, value = value, delta = item.str("delta"))
            }.take(8)
            if (list.isEmpty()) null else RichNode.Metrics(title = map.str("title"), items = list)
        }
        "chart", "graph" -> decodeChartNode(map)
        "bar_chart" -> decodeChartNode(map, defaultKind = "bar")
        "line_chart" -> decodeChartNode(map, defaultKind = "line")
        "area_chart" -> decodeChartNode(map, defaultKind = "area")
        "stacked_bar", "stacked_bar_chart" -> decodeChartNode(map, defaultKind = "stacked_bar")
        "steps", "checklist" -> {
            val list = (map["items"] as? List<*>).orEmpty().mapNotNull { raw ->
                when (raw) {
                    is String -> raw.takeIf { it.isNotBlank() }?.let { StepEntry(title = it) }
                    is Map<*, *> -> {
                        val title = raw.str("title").ifBlank { raw.str("label") }
                        if (title.isBlank()) null
                        else StepEntry(
                            title = title,
                            detail = raw.str("detail").ifBlank { raw.str("body") },
                            done = raw.bool("done", false),
                        )
                    }
                    else -> null
                }
            }.take(12)
            if (list.isEmpty()) null else RichNode.Steps(title = map.str("title"), items = list)
        }
        "details", "accordion" -> {
            val title = map.str("title")
            val body = map.str("body").ifBlank { map.str("text") }
            if (title.isBlank() || body.isBlank()) null
            else RichNode.Details(title = title, body = body, open = map.bool("open", false))
        }
        "choices", "options" -> {
            val list = (map["options"] as? List<*> ?: map["items"] as? List<*>).orEmpty().mapNotNull { raw ->
                when (raw) {
                    is String -> raw.takeIf { it.isNotBlank() }?.let { ChoiceOption(it, it) }
                    is Map<*, *> -> {
                        val label = raw.str("label").ifBlank { raw.str("title") }
                        if (label.isBlank()) null
                        else ChoiceOption(label = label, prompt = raw.str("prompt").ifBlank { label })
                    }
                    else -> null
                }
            }.take(8)
            if (list.isEmpty()) null else RichNode.Choices(title = map.str("title"), options = list)
        }
        "table" -> {
            val cols = (map["columns"] as? List<*>).orEmpty().map { it?.toString().orEmpty() }.take(8)
            val rows = (map["rows"] as? List<*>).orEmpty().mapNotNull { row ->
                (row as? List<*>)?.map { it?.toString().orEmpty() }
            }.take(30)
            if (cols.isEmpty() || rows.isEmpty()) null
            else RichNode.Table(title = map.str("title"), columns = cols, rows = rows)
        }
        "divider" -> RichNode.Divider

        // --- Text Components ---
        "heading", "title" -> {
            val text = map.str("text").ifBlank { map.str("title") }.ifBlank { map.str("label") }
            if (text.isBlank()) null
            else RichNode.Heading(
                text = text,
                level = map.int("level", 2).coerceIn(1, 4),
            )
        }
        "text", "paragraph", "markdown", "rich_text" -> {
            val text = map.str("text").ifBlank { map.str("body") }.ifBlank { map.str("markdown") }.ifBlank { map.str("content") }
            if (text.isBlank()) null
            else RichNode.RichText(
                text = text,
                tone = map.str("tone").ifBlank { "neutral" },
            )
        }
        "badge", "tag", "pill" -> {
            val text = map.str("text").ifBlank { map.str("label") }
            if (text.isBlank()) null
            else RichNode.Badge(
                text = text,
                tone = map.str("tone").ifBlank { "neutral" },
                icon = map.str("icon"),
            )
        }
        "caption", "footnote", "subtext" -> {
            val text = map.str("text").ifBlank { map.str("body") }
            if (text.isBlank()) null
            else RichNode.Caption(
                text = text,
                align = map.str("align").ifBlank { "start" },
            )
        }
        "math", "latex", "tex", "equation" -> {
            val expr = map.str("expression")
                .ifBlank { map.str("latex") }
                .ifBlank { map.str("code") }
                .ifBlank { map.str("body") }
            if (expr.isBlank()) null
            else RichNode.Math(
                expression = expr,
                label = map.str("label").ifBlank { map.str("caption") }.ifBlank { map.str("title") },
            )
        }

        // --- Layout Components ---
        "box", "container" -> {
            val kids = parseChildren()
            if (kids.isEmpty()) null
            else RichNode.Box(
                children = kids,
                tone = map.str("tone").ifBlank { map.str("background") }.ifBlank { "none" },
                align = map.str("align").ifBlank { "start" },
                paddingDp = map.int("padding", 12).coerceIn(0, 28),
            )
        }
        "row", "hstack" -> {
            val kids = parseChildren()
            if (kids.isEmpty()) null
            else RichNode.Row(
                children = kids,
                gapDp = map.int("gap", 8).coerceIn(0, 24),
                align = map.str("align").ifBlank { "center" },
                scrollable = map.bool("scrollable", kids.size > 2),
            )
        }
        "column", "vstack" -> {
            val kids = parseChildren()
            if (kids.isEmpty()) null
            else RichNode.Column(
                children = kids,
                gapDp = map.int("gap", 8).coerceIn(0, 24),
                align = map.str("align").ifBlank { "start" },
            )
        }
        "grid" -> {
            val kids = parseChildren()
            if (kids.isEmpty()) null
            else RichNode.Grid(
                columns = map.int("columns", 2).coerceIn(1, 3),
                children = kids,
                gapDp = map.int("gap", 8).coerceIn(0, 20),
            )
        }
        "stack", "zstack", "overlay" -> {
            val kids = parseChildren()
            if (kids.isEmpty()) null
            else RichNode.Stack(
                children = kids,
                align = map.str("align").ifBlank { "top_start" },
            )
        }
        "card", "panel" -> {
            val title = map.str("title")
            val subtitle = map.str("subtitle").ifBlank { map.str("body") }
            val kids = parseChildren()
            if (title.isBlank() && subtitle.isBlank() && kids.isEmpty()) null
            else RichNode.Card(
                title = title,
                subtitle = subtitle,
                tone = map.str("tone").ifBlank { "neutral" },
                children = kids,
                action = decodeUiAction(map["action"], fallbackId = fallbackId),
            )
        }
        "carousel", "slider_cards" -> {
            val kids = parseChildren()
            if (kids.isEmpty()) null
            else RichNode.Carousel(title = map.str("title"), children = kids)
        }
        "popover", "tooltip" -> {
            val trigger = map.str("trigger").ifBlank { map.str("label") }.ifBlank { map.str("title") }
            val body = map.str("body").ifBlank { map.str("text") }
            val kids = parseChildren()
            if (trigger.isBlank() || (body.isBlank() && kids.isEmpty())) null
            else RichNode.Popover(
                triggerLabel = trigger,
                title = map.str("title"),
                body = body,
                children = kids,
            )
        }
        "reveal", "spoiler", "expand" -> {
            val title = map.str("title").ifBlank { map.str("label") }
            val kids = parseChildren()
            val bodyFallback = map.str("body")
            val resolvedKids = if (kids.isNotEmpty()) kids else if (bodyFallback.isNotBlank()) {
                listOf(RichNode.Caption(bodyFallback))
            } else emptyList()
            if (resolvedKids.isEmpty()) null
            else RichNode.Reveal(
                title = title,
                buttonLabel = map.str("buttonLabel").ifBlank { map.str("button_label") },
                revealed = map.bool("revealed", map.bool("open", false)),
                children = resolvedKids,
            )
        }

        // --- Data Components ---
        "pie_chart", "pie", "donut" -> decodePieChartNode(map, defaultDonut = type != "pie")
        "progress", "progress_bar", "meter" -> {
            val label = map.str("label").ifBlank { map.str("title") }
            val max = map.double("max", 100.0).takeIf { it.isFinite() && it > 0.0 } ?: 100.0
            val value = map.double("value", 0.0).takeIf { it.isFinite() }?.coerceIn(0.0, max) ?: 0.0
            val indeterminate = map.bool("indeterminate", false)
            if (label.isBlank() && !indeterminate) null
            else RichNode.Progress(
                label = label,
                value = value,
                max = max,
                indeterminate = indeterminate,
                unit = map.str("unit").ifBlank { "%" },
                kind = if (map.str("kind").equals("circular", ignoreCase = true)) "circular" else "linear",
                caption = map.str("caption"),
                tone = map.str("tone").ifBlank { "primary" },
            )
        }

        // --- Media Components ---
        "image", "img" -> {
            val url = sanitizeHttpUrl(map.str("url").ifBlank { map.str("src") }) ?: return null
            val ratio = map.double("aspectRatio", map.double("aspect_ratio", 1.6))
                .toFloat()
                .takeIf { it.isFinite() }
                ?.coerceIn(0.5f, 3.0f) ?: 1.6f
            RichNode.Image(
                url = url,
                alt = map.str("alt").ifBlank { map.str("title") },
                caption = map.str("caption"),
                aspectRatio = ratio,
            )
        }
        "image_gallery", "gallery" -> {
            val rawList = (map["items"] as? List<*> ?: map["images"] as? List<*>).orEmpty()
            val items = rawList.mapNotNull { entry ->
                when (entry) {
                    is String -> sanitizeHttpUrl(entry)?.let { GalleryImageItem(url = it) }
                    is Map<*, *> -> {
                        val url = sanitizeHttpUrl(entry.str("url").ifBlank { entry.str("src") }) ?: return@mapNotNull null
                        GalleryImageItem(
                            url = url,
                            alt = entry.str("alt").ifBlank { entry.str("title") },
                            caption = entry.str("caption"),
                        )
                    }
                    else -> null
                }
            }.take(12)
            if (items.isEmpty()) null
            else RichNode.ImageGallery(title = map.str("title"), items = items)
        }
        "video", "media" -> {
            val url = sanitizeHttpUrl(map.str("url").ifBlank { map.str("src") }) ?: return null
            val thumb = sanitizeHttpUrl(map.str("thumbnail").ifBlank { map.str("thumbnailUrl") }).orEmpty()
            RichNode.Video(
                url = url,
                title = map.str("title").ifBlank { url.substringAfter("://", url).substringBefore('/') },
                thumbnailUrl = thumb,
                duration = map.str("duration"),
                caption = map.str("caption"),
            )
        }

        // --- Interactive Components ---
        "button", "btn", "cta" -> {
            val label = map.str("label").ifBlank { map.str("title") }.ifBlank { map.str("text") }
            if (label.isBlank()) null
            else {
                val parsedAction = decodeUiAction(map["action"], fallbackId = fallbackId)
                    ?: map.str("prompt").takeIf { it.isNotBlank() }?.let { UiAction.SendPrompt(it, label) }
                    ?: sanitizeHttpUrl(map.str("url"))?.let { UiAction.OpenUrl(it) }
                RichNode.Button(
                    id = fallbackId,
                    label = label,
                    variant = map.str("variant").ifBlank { "filled" }.lowercase(),
                    tone = map.str("tone").ifBlank { "primary" }.lowercase(),
                    disabled = map.bool("disabled", false),
                    action = parsedAction,
                )
            }
        }
        "text_input", "input", "textfield" -> {
            val label = map.str("label").ifBlank { map.str("title") }.ifBlank { fallbackId }
            RichNode.TextInput(
                id = fallbackId,
                label = label,
                placeholder = map.str("placeholder"),
                defaultValue = map.str("defaultValue").ifBlank { map.str("value") },
                inputType = map.str("inputType").ifBlank { map.str("input_type") }.ifBlank { "text" }.lowercase(),
                helper = map.str("helper").ifBlank { map.str("description") },
                required = map.bool("required", false),
            )
        }
        "textarea", "multiline_input" -> {
            val label = map.str("label").ifBlank { map.str("title") }.ifBlank { fallbackId }
            val minLines = map.int("minLines", map.int("min_lines", 3)).coerceIn(2, 8)
            val maxLines = map.int("maxLines", map.int("max_lines", 6)).coerceIn(minLines, 12)
            RichNode.Textarea(
                id = fallbackId,
                label = label,
                placeholder = map.str("placeholder"),
                defaultValue = map.str("defaultValue").ifBlank { map.str("value") },
                minLines = minLines,
                maxLines = maxLines,
                helper = map.str("helper").ifBlank { map.str("description") },
                required = map.bool("required", false),
            )
        }
        "checkbox", "toggle" -> {
            val label = map.str("label").ifBlank { map.str("title") }
            if (label.isBlank()) null
            else RichNode.Checkbox(
                id = fallbackId,
                label = label,
                defaultChecked = map.bool("checked", map.bool("defaultValue", false)),
                description = map.str("description").ifBlank { map.str("helper") },
            )
        }
        "radio_group", "radio" -> {
            val options = parseSelectionOptions(map["options"] ?: map["items"])
            if (options.isEmpty()) null
            else RichNode.RadioGroup(
                id = fallbackId,
                label = map.str("label").ifBlank { map.str("title") },
                options = options,
                defaultSelected = map.str("selected").ifBlank { map.str("defaultValue") }.ifBlank { options.first().value },
            )
        }
        "select", "dropdown" -> {
            val options = parseSelectionOptions(map["options"] ?: map["items"])
            if (options.isEmpty()) null
            else RichNode.Select(
                id = fallbackId,
                label = map.str("label").ifBlank { map.str("title") },
                placeholder = map.str("placeholder"),
                options = options,
                defaultSelected = map.str("selected").ifBlank { map.str("defaultValue") },
            )
        }
        "slider", "range" -> {
            val min = map.double("min", 0.0).takeIf { it.isFinite() } ?: 0.0
            val rawMax = map.double("max", 100.0).takeIf { it.isFinite() } ?: 100.0
            val max = if (rawMax > min) rawMax else min + 100.0
            val step = map.double("step", 1.0).takeIf { it.isFinite() && it > 0.0 } ?: 1.0
            val defaultVal = map.double("value", map.double("defaultValue", min)).coerceIn(min, max)
            RichNode.Slider(
                id = fallbackId,
                label = map.str("label").ifBlank { map.str("title") },
                min = min,
                max = max,
                step = step,
                defaultValue = defaultVal,
                unit = map.str("unit"),
            )
        }
        "date_picker", "date" -> {
            val label = map.str("label").ifBlank { map.str("title") }.ifBlank { fallbackId }
            RichNode.DatePicker(
                id = fallbackId,
                label = label,
                placeholder = map.str("placeholder"),
                defaultValue = map.str("defaultValue").ifBlank { map.str("value") },
            )
        }
        "form" -> {
            val kids = parseChildren()
            if (kids.isEmpty()) null
            else RichNode.Form(
                id = fallbackId,
                title = map.str("title"),
                description = map.str("description").ifBlank { map.str("subtitle") },
                submitLabel = map.str("submitLabel").ifBlank { map.str("submit_label") },
                promptPrefix = map.str("promptPrefix").ifBlank { map.str("prompt_prefix") },
                action = decodeUiAction(map["action"], fallbackId = fallbackId),
                children = kids,
            )
        }

        // --- Specialized Components ---
        "code_block", "code" -> {
            val code = map.str("code").ifBlank { map.str("body") }.ifBlank { map.str("text") }
            if (code.isBlank()) null
            else RichNode.CodeBlock(
                language = map.str("language").ifBlank { map.str("lang") },
                code = code,
                title = map.str("title").ifBlank { map.str("filename") },
            )
        }
        "citation", "source" -> {
            val url = sanitizeHttpUrl(map.str("url")) ?: return null
            val domain = map.str("domain").ifBlank {
                runCatching { URI(url).host.orEmpty().removePrefix("www.") }.getOrDefault(url)
            }
            RichNode.Citation(
                title = map.str("title").ifBlank { domain },
                url = url,
                domain = domain,
                snippet = map.str("snippet").ifBlank { map.str("body") },
                index = map.int("index", 0).coerceAtLeast(0),
            )
        }
        "entity_link", "entity" -> {
            val label = map.str("label").ifBlank { map.str("name") }.ifBlank { map.str("title") }
            if (label.isBlank()) null
            else RichNode.EntityLink(
                label = label,
                entityType = map.str("entityType").ifBlank { map.str("entity_type") }.ifBlank { "topic" }.lowercase(),
                prompt = map.str("prompt"),
                url = sanitizeHttpUrl(map.str("url")).orEmpty(),
            )
        }
        "file_reference", "file", "file_ref" -> {
            val name = map.str("name").ifBlank { map.str("filename") }.ifBlank { map.str("path").substringAfterLast('/') }
            if (name.isBlank()) null
            else RichNode.FileReference(
                name = name,
                path = map.str("path"),
                line = (map["line"] as? Number)?.toInt()?.takeIf { it > 0 },
                language = map.str("language").ifBlank { map.str("lang") },
                snippet = map.str("snippet").ifBlank { map.str("code") },
            )
        }

        // Unsupported component types are safely ignored.
        else -> null
    }
}

private fun decodeChartNode(map: Map<*, *>, defaultKind: String = "bar"): RichNode.Chart? {
    val title = map.str("title")
    val rawKind = map.str("kind").ifBlank { defaultKind }.lowercase()
    val kind = when (rawKind) {
        "line" -> "line"
        "area" -> "area"
        "stacked_bar", "stacked" -> "stacked_bar"
        else -> "bar"
    }
    val unit = map.str("unit")
    val caption = map.str("caption")

    val explicitSeries = (map["series"] as? List<*>).orEmpty().mapNotNull { raw ->
        val obj = raw as? Map<*, *> ?: return@mapNotNull null
        val points = decodeChartPoints(obj["points"] ?: obj["data"])
        if (points.size < 2) null
        else ChartSeries(
            name = obj.str("name").ifBlank { obj.str("label") }.ifBlank { title },
            points = points,
            colorHex = obj.str("color"),
        )
    }.take(6)

    // Also accept Chart.js-style { labels: [...], datasets: [{ label, data: [...] }] }.
    val chartJsSeries = if (explicitSeries.isEmpty()) {
        val labels = (map["labels"] as? List<*>).orEmpty().map { it?.toString().orEmpty() }
        val datasets = (map["datasets"] as? List<*>).orEmpty()
        if (labels.size >= 2 && datasets.isNotEmpty()) {
            datasets.mapNotNull { dsRaw ->
                val ds = dsRaw as? Map<*, *> ?: return@mapNotNull null
                val vals = (ds["data"] as? List<*>).orEmpty()
                val pts = labels.indices.mapNotNull { i ->
                    val lbl = labels.getOrNull(i)?.trim().orEmpty()
                    val v = parseFlexibleNumber(vals.getOrNull(i)) ?: return@mapNotNull null
                    if (lbl.isBlank() || !v.isFinite()) null else ChartPoint(lbl, v)
                }.take(24)
                if (pts.size < 2) null
                else ChartSeries(
                    name = ds.str("label").ifBlank { ds.str("name") }.ifBlank { title },
                    points = pts,
                    colorHex = ds.str("color").ifBlank { ds.str("backgroundColor") },
                )
            }.take(6)
        } else emptyList()
    } else emptyList()

    val series = when {
        explicitSeries.isNotEmpty() -> explicitSeries
        chartJsSeries.isNotEmpty() -> chartJsSeries
        else -> {
            val points = decodeChartPoints(map["points"] ?: map["data"])
            if (points.size < 2) return null
            listOf(ChartSeries(name = title.ifBlank { "Series" }, points = points))
        }
    }

    val minY = parseFlexibleNumber(map["minY"] ?: map["min_y"])
    val maxY = parseFlexibleNumber(map["maxY"] ?: map["max_y"])
    val stacked = map.bool("stacked", kind == "stacked_bar")
    val showLegend = map.bool("showLegend", map.bool("show_legend", series.size > 1))

    return RichNode.Chart(
        title = title,
        kind = kind,
        unit = unit,
        caption = caption,
        series = series,
        showLegend = showLegend,
        minY = minY?.takeIf { it.isFinite() },
        maxY = maxY?.takeIf { it.isFinite() },
        stacked = stacked,
    )
}

private fun decodePieChartNode(map: Map<*, *>, defaultDonut: Boolean): RichNode.PieChart? {
    val rawSlices = (map["slices"] as? List<*> ?: map["items"] as? List<*> ?: map["data"] as? List<*>).orEmpty()
    val slices = rawSlices.mapNotNull { entry ->
        val obj = entry as? Map<*, *> ?: return@mapNotNull null
        val label = obj.str("label").ifBlank { obj.str("name") }.ifBlank { obj.str("category") }
        val value = parseFlexibleNumber(obj["value"] ?: obj["y"] ?: obj["score"]) ?: return@mapNotNull null
        if (label.isBlank() || !value.isFinite() || value <= 0.0) null
        else PieSlice(label = label, value = value, colorHex = obj.str("color"))
    }.take(10)
    if (slices.isEmpty()) return null
    return RichNode.PieChart(
        title = map.str("title"),
        slices = slices,
        unit = map.str("unit"),
        caption = map.str("caption"),
        donut = map.bool("donut", defaultDonut),
    )
}

private fun decodeChartPoints(raw: Any?): List<ChartPoint> =
    (raw as? List<*>).orEmpty().mapNotNull { entry ->
        val map = entry as? Map<*, *> ?: return@mapNotNull null
        val label = map.str("label").ifBlank { map.str("x") }.ifBlank { map.str("name") }.ifBlank { map.str("category") }
        val num = parseFlexibleNumber(map["value"] ?: map["y"] ?: map["score"]) ?: return@mapNotNull null
        if (label.isBlank() || !num.isFinite()) null
        else ChartPoint(label = label, value = num)
    }.take(24)

private fun parseFlexibleNumber(raw: Any?): Double? = when (raw) {
    is Number -> raw.toDouble()
    is String -> raw.trim().replace(",", "").removeSuffix("%").toDoubleOrNull()
    else -> null
}

private fun parseSelectionOptions(raw: Any?): List<SelectionOption> =
    (raw as? List<*>).orEmpty().mapNotNull { entry ->
        when (entry) {
            is String -> entry.takeIf { it.isNotBlank() }?.let { SelectionOption(label = it, value = it) }
            is Map<*, *> -> {
                val label = entry.str("label").ifBlank { entry.str("title") }.ifBlank { entry.str("value") }
                val value = entry.str("value").ifBlank { label }
                if (label.isBlank()) null
                else SelectionOption(
                    label = label,
                    value = value,
                    description = entry.str("description"),
                )
            }
            else -> null
        }
    }.take(16)

private fun decodeUiAction(raw: Any?, fallbackId: String): UiAction? {
    val map = raw as? Map<*, *> ?: return null
    val type = map.str("type").lowercase().replace('-', '_')
    return when (type) {
        "send_prompt", "prompt", "ask" -> {
            val prompt = map.str("prompt").ifBlank { map.str("text") }.ifBlank { map.str("value") }
            if (prompt.isBlank()) null else UiAction.SendPrompt(prompt = prompt, label = map.str("label"))
        }
        "submit_form", "submit" -> {
            UiAction.SubmitForm(
                formId = map.str("formId").ifBlank { map.str("form_id") }.ifBlank { fallbackId },
                title = map.str("title"),
                promptPrefix = map.str("promptPrefix").ifBlank { map.str("prompt_prefix") },
            )
        }
        "open_url", "url", "link" -> {
            sanitizeHttpUrl(map.str("url").ifBlank { map.str("href") })?.let { UiAction.OpenUrl(it) }
        }
        "copy", "copy_text" -> {
            val text = map.str("text").ifBlank { map.str("value") }
            if (text.isBlank()) null else UiAction.CopyText(text)
        }
        "toggle", "toggle_state" -> {
            val target = map.str("targetId").ifBlank { map.str("target_id") }.ifBlank { fallbackId }
            if (target.isBlank()) null else UiAction.ToggleState(target)
        }
        "open_citation", "citation" -> {
            val url = sanitizeHttpUrl(map.str("url")) ?: return null
            val domain = map.str("domain").ifBlank {
                runCatching { URI(url).host.orEmpty().removePrefix("www.") }.getOrDefault(url)
            }
            UiAction.OpenCitation(
                title = map.str("title").ifBlank { domain },
                url = url,
                domain = domain,
                snippet = map.str("snippet"),
            )
        }
        // Any unknown action type is strictly rejected for security.
        else -> null
    }
}

private inline fun <T, R : Any> List<T>.mapNotNullIndexed(transform: (index: Int, T) -> R?): List<R> {
    val result = ArrayList<R>()
    for (i in indices) {
        transform(i, this[i])?.let { result += it }
    }
    return result
}

private fun Map<*, *>.str(key: String): String = this[key]?.toString()?.trim().orEmpty()
private fun Map<*, *>.bool(key: String, default: Boolean): Boolean = (this[key] as? Boolean) ?: default
private fun Map<*, *>.int(key: String, default: Int): Int = (this[key] as? Number)?.toInt() ?: default
private fun Map<*, *>.double(key: String, default: Double): Double = (this[key] as? Number)?.toDouble() ?: default
