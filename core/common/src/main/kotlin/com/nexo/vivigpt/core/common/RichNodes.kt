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
        val points2d: List<ScatterPoint> = emptyList(),
        val heatmapRows: List<HeatmapRow> = emptyList(),
        val gaugeTarget: Double? = null,
        val lineSeriesIndex: Int? = null,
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

    // --- GenUI v2 Learning, Interactive, Calculation & Editorial Components ---
    data class Quiz(
        val id: String,
        val title: String,
        val questions: List<QuizQuestion>,
    ) : RichNode

    data class FlashcardDeck(
        val id: String,
        val title: String,
        val cards: List<FlashcardItem>,
    ) : RichNode

    data class Timeline(
        val title: String,
        val orientation: String = "vertical",
        val items: List<TimelineItem>,
    ) : RichNode

    data class Tabs(
        val id: String,
        val tabs: List<TabSection>,
    ) : RichNode

    data class DiffView(
        val title: String = "",
        val filename: String = "",
        val before: String,
        val after: String,
    ) : RichNode

    data class Checklist(
        val id: String,
        val title: String,
        val items: List<ChecklistItem>,
    ) : RichNode

    data class QuoteCard(
        val quote: String,
        val author: String = "",
        val source: String = "",
        val tone: String = "neutral",
    ) : RichNode

    data class BentoGrid(
        val title: String = "",
        val items: List<BentoItem>,
    ) : RichNode

    data class EntityCard(
        val name: String,
        val subtitle: String = "",
        val badge: String = "",
        val rating: String = "",
        val imageUrl: String = "",
        val tags: List<String> = emptyList(),
        val specs: List<Pair<String, String>> = emptyList(),
        val actions: List<Button> = emptyList(),
    ) : RichNode

    data class ReactiveCalc(
        val id: String,
        val title: String,
        val description: String = "",
        val inputs: List<RichNode>,
        val outputs: List<ReactiveOutput>,
        val chartKind: String = "bar",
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

data class MetricItem(
    val label: String,
    val value: String,
    val delta: String = "",
    val sparkline: List<Double> = emptyList(),
)
data class ChartPoint(val label: String, val value: Double)
data class ChartSeries(val name: String, val points: List<ChartPoint>, val colorHex: String = "")
data class ScatterPoint(val label: String, val x: Double, val y: Double, val size: Double = 1.0, val series: String = "")
data class HeatmapRow(val label: String, val values: List<Double>)
data class PieSlice(val label: String, val value: Double, val colorHex: String = "")
data class StepEntry(val title: String, val detail: String = "", val done: Boolean = false)
data class ChoiceOption(val label: String, val prompt: String)
data class GalleryImageItem(val url: String, val alt: String = "", val caption: String = "")
data class SelectionOption(val label: String, val value: String, val description: String = "")

data class QuizQuestion(
    val id: String,
    val prompt: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String = "",
)

data class FlashcardItem(
    val id: String,
    val front: String,
    val back: String,
    val hint: String = "",
)

data class TimelineItem(
    val date: String,
    val title: String,
    val subtitle: String = "",
    val detail: String = "",
    val status: String = "upcoming",
)

data class TabSection(
    val label: String,
    val children: List<RichNode>,
)

data class ChecklistItem(
    val id: String,
    val text: String,
    val done: Boolean = false,
    val note: String = "",
)

data class BentoItem(
    val colSpan: Int = 1,
    val rowSpan: Int = 1,
    val node: RichNode,
)

data class ReactiveOutput(
    val id: String,
    val label: String,
    val formula: String,
    val unit: String = "",
    val format: String = "number",
    val max: Double? = null,
)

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

internal fun decodeSingleRichNode(jsonText: String, autoKeyPrefix: String = "n0"): RichNode? {
    val parsed = runCatching { MiniJsonReader(jsonText).parseValue() }.getOrNull()
        ?: runCatching { MiniJsonReader(repairLenientJson(jsonText)).parseValue() }.getOrNull()
        ?: return null
    val map = parsed as? Map<*, *> ?: return null
    return mapToRichNode(map, depth = 0, autoKeyPrefix = autoKeyPrefix)
}

internal fun decodeUiBlockNodes(jsonText: String): List<RichNode> {
    val parsed = runCatching { MiniJsonReader(jsonText).parseValue() }.getOrNull()
        ?: runCatching { MiniJsonReader(repairLenientJson(jsonText)).parseValue() }.getOrNull()
        ?: return emptyList()
    val rawNodes = when (parsed) {
        is Map<*, *> -> {
            val items = parsed["items"] as? List<*>
            val nodes = parsed["nodes"] as? List<*>
            val children = parsed["children"] as? List<*>
            val hasType = parsed.str("type").isNotBlank()
            val isKeyed = unwrapKeyedNode(parsed) != null
            when {
                hasType -> listOf(parsed)
                nodes != null -> nodes
                isKeyed -> listOf(parsed)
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
    is RichNode.Chart -> {
        val summaryPts = node.series.firstOrNull()?.points?.take(4)
            ?.joinToString(", ") { "${it.label}: ${it.value}${node.unit}" }
            ?: node.points2d.take(4).joinToString(", ") { "${it.label}(${it.x},${it.y})" }
        listOf(node.title, summaryPts).filter { it.isNotBlank() }.joinToString(": ")
    }
    is RichNode.PieChart -> {
        val sliceText = node.slices.take(4).joinToString(", ") { "${it.label}: ${it.value}${node.unit}" }
        listOf(node.title, sliceText).filter { it.isNotBlank() }.joinToString(": ")
    }
    is RichNode.Progress -> "${node.label}: ${node.value}"
    is RichNode.Steps -> node.items.joinToString("\n") { "- ${it.title}" }
    is RichNode.Details -> listOf(node.title, node.body).filter { it.isNotBlank() }.joinToString("\n")
    is RichNode.Choices -> node.title
    is RichNode.Table -> {
        val headerLine = node.columns.joinToString(" | ")
        val rowLines = node.rows.take(4).joinToString("\n") { it.joinToString(" | ") }
        listOf(node.title, headerLine, rowLines).filter { it.isNotBlank() }.joinToString("\n")
    }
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
    is RichNode.Quiz -> listOf(node.title, "${node.questions.size} questions").filter { it.isNotBlank() }.joinToString(": ")
    is RichNode.FlashcardDeck -> listOf(node.title, "${node.cards.size} cards").filter { it.isNotBlank() }.joinToString(": ")
    is RichNode.Timeline -> node.items.joinToString("\n") { "${it.date}: ${it.title}" }
    is RichNode.Tabs -> node.tabs.joinToString(" | ") { it.label }
    is RichNode.DiffView -> listOf(node.title.ifBlank { node.filename }, "diff").filter { it.isNotBlank() }.joinToString(" ")
    is RichNode.Checklist -> node.items.joinToString("\n") { "[${if (it.done) "x" else " "}] ${it.text}" }
    is RichNode.QuoteCard -> "\"${node.quote}\" — ${node.author.ifBlank { node.source }}".trimEnd(' ', '—')
    is RichNode.BentoGrid -> node.items.joinToString("\n") { summarizeRichNode(it.node) }
    is RichNode.EntityCard -> listOf(node.name, node.subtitle, node.rating).filter { it.isNotBlank() }.joinToString(" · ")
    is RichNode.ReactiveCalc -> listOf(node.title, node.description).filter { it.isNotBlank() }.joinToString(": ")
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

/**
 * Canonical component registry mapping normalized component keys/aliases
 * (both type-based and keyed-node formats) to their canonical decoder family.
 * Single source of truth used by both [unwrapKeyedNode] and [IncrementalRichUiStream].
 */
internal object RichNodeRegistry {
    private val keyToCanonical: Map<String, String> = buildMap {
        fun register(canonical: String, vararg aliases: String) {
            put(canonical, canonical)
            aliases.forEach { put(it, canonical) }
        }
        register("callout", "note", "alert")
        register("metrics", "stats", "kpi")
        register("chart", "graph")
        register("bar_chart")
        register("horizontal_bar", "horizontal_bar_chart")
        register("line_chart")
        register("area_chart")
        register("stacked_bar", "stacked_bar_chart")
        register("radar", "radar_chart", "spider_chart")
        register("scatter", "scatter_chart", "bubble")
        register("heatmap", "heatmap_chart")
        register("composed", "composed_chart")
        register("gauge", "radial")
        register("steps")
        register("checklist", "todo_list")
        register("details", "accordion")
        register("expandable_list", "expandable", "collapsible")
        register("choices", "options")
        register("table")
        register("divider", "separator", "hr")
        register("heading", "title")
        register("text", "paragraph", "markdown", "rich_text")
        register("badge", "tag", "pill")
        register("caption", "footnote", "subtext")
        register("math", "latex", "tex", "equation")
        register("box", "container")
        register("row", "hstack")
        register("column", "vstack")
        register("grid")
        register("stack", "zstack", "overlay")
        register("card", "panel")
        register("carousel", "slider_cards")
        register("popover", "tooltip")
        register("reveal", "spoiler", "expand")
        register("pie_chart", "pie", "donut")
        register("progress", "progress_bar", "meter")
        register("image", "img")
        register("image_gallery", "gallery")
        register("video", "media")
        register("button", "btn", "cta")
        register("text_input", "input", "textfield")
        register("textarea", "multiline_input")
        register("checkbox", "toggle")
        register("radio_group", "radio")
        register("select", "dropdown")
        register("slider", "range")
        register("date_picker", "date")
        register("form")
        register("code_block", "code")
        register("citation", "source", "link")
        register("links", "link_list")
        register("entity_link", "entity")
        register("file_reference", "file", "file_ref")
        register("quiz", "mcq")
        register("flashcard_deck", "flashcards")
        register("timeline", "gantt")
        register("tabs", "segmented_panel")
        register("diff_view", "diff")
        register("quote_card", "callout_source")
        register("bento_grid", "bento")
        register("entity_card", "place_card", "product_card")
        register("reactive_calc", "calculator")
    }

    val supportedKeys: Set<String> get() = keyToCanonical.keys

    fun resolveCanonical(rawType: String): String? {
        val norm = rawType.trim().lowercase().replace('-', '_')
        return keyToCanonical[norm]
    }
}

private val KNOWN_RICH_NODE_KEYS: Set<String> get() = RichNodeRegistry.supportedKeys

private val LAYOUT_LIST_KEYS: Set<String> = setOf(
    "box", "container", "row", "hstack", "column", "vstack", "grid",
    "stack", "zstack", "overlay", "carousel", "slider_cards", "form",
)

private val DIVIDER_KEYS: Set<String> = setOf("divider", "separator", "hr")
private val WRAPPER_META_KEYS: Set<String> = setOf("id", "key", "name")

private fun normalizeNodeKey(raw: Any?): String =
    (raw as? String)?.trim()?.lowercase()?.replace('-', '_').orEmpty()

private fun unwrapKeyedNode(rawMap: Map<*, *>): Pair<String, Map<*, *>>? {
    if (rawMap.isEmpty()) return null
    val componentEntries = rawMap.entries.filter { normalizeNodeKey(it.key) in KNOWN_RICH_NODE_KEYS }
    if (componentEntries.size != 1) return null

    val entry = componentEntries.single()
    val normKey = normalizeNodeKey(entry.key)
    val otherKeysValid = rawMap.entries.all {
        it === entry || normalizeNodeKey(it.key) in WRAPPER_META_KEYS
    }
    if (!otherKeysValid) return null

    val payload: Map<*, *> = when (val v = entry.value) {
        is Map<*, *> -> {
            if (rawMap.size == 1) {
                v
            } else {
                val merged = LinkedHashMap<Any?, Any?>()
                rawMap.forEach { (k, mv) ->
                    if (k != entry.key && mv != null) merged[k] = mv
                }
                v.forEach { (k, iv) -> merged[k] = iv }
                merged
            }
        }
        null, is Boolean -> if (normKey in DIVIDER_KEYS) emptyMap<Any?, Any?>() else return null
        is List<*> -> {
            val targetField = if (normKey in LAYOUT_LIST_KEYS) "children" else "items"
            val wrapped = LinkedHashMap<Any?, Any?>()
            rawMap.forEach { (k, mv) ->
                if (k != entry.key && mv != null) wrapped[k] = mv
            }
            wrapped[targetField] = v
            wrapped
        }
        else -> return null
    }
    return normKey to payload
}

private fun mapToRichNode(rawMap: Map<*, *>, depth: Int, autoKeyPrefix: String): RichNode? {
    if (depth > MAX_NESTING_DEPTH) return null
    val explicitType = rawMap.str("type").lowercase().replace('-', '_')
    val (type, effectiveRawMap) = if (explicitType.isNotBlank()) {
        explicitType to rawMap
    } else {
        unwrapKeyedNode(rawMap) ?: return null
    }
    val canonical = RichNodeRegistry.resolveCanonical(type) ?: return null
    val map = mergePropsAndData(effectiveRawMap)
    val fallbackId = map.str("id").ifBlank { map.str("name") }.ifBlank { autoKeyPrefix }

    fun parseChildren(): List<RichNode> {
        if (depth >= MAX_NESTING_DEPTH) return emptyList()
        val rawKids = (map["children"] as? List<*>) ?: (map["items"] as? List<*>) ?: return emptyList()
        return rawKids.mapNotNullIndexed { idx, child ->
            val childMap = child as? Map<*, *> ?: return@mapNotNullIndexed null
            mapToRichNode(childMap, depth = depth + 1, autoKeyPrefix = "${fallbackId}_$idx")
        }.take(MAX_CHILDREN_PER_NODE)
    }

    return when (canonical) {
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
                else {
                    val spark = (item["sparkline"] as? List<*>).orEmpty().mapNotNull { parseFlexibleNumber(it) }.take(24)
                    MetricItem(label = label, value = value, delta = item.str("delta"), sparkline = spark)
                }
            }.take(8)
            if (list.isEmpty()) null else RichNode.Metrics(title = map.str("title"), items = list)
        }
        "chart", "graph" -> decodeChartNode(map)
        "bar_chart" -> decodeChartNode(map, defaultKind = "bar")
        "horizontal_bar", "horizontal_bar_chart" -> decodeChartNode(map, defaultKind = "horizontal_bar")
        "line_chart" -> decodeChartNode(map, defaultKind = "line")
        "area_chart" -> decodeChartNode(map, defaultKind = "area")
        "stacked_bar", "stacked_bar_chart" -> decodeChartNode(map, defaultKind = "stacked_bar")
        "radar", "radar_chart", "spider_chart" -> decodeChartNode(map, defaultKind = "radar")
        "scatter", "scatter_chart", "bubble" -> decodeChartNode(map, defaultKind = "scatter")
        "heatmap", "heatmap_chart" -> decodeChartNode(map, defaultKind = "heatmap")
        "composed", "composed_chart" -> decodeChartNode(map, defaultKind = "composed")
        "gauge", "radial" -> decodeChartNode(map, defaultKind = "gauge")
        "steps" -> {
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
        "checklist", "todo_list" -> {
            val list = (map["items"] as? List<*>).orEmpty().mapNotNullIndexed { idx, raw ->
                when (raw) {
                    is String -> raw.takeIf { it.isNotBlank() }?.let {
                        ChecklistItem(id = "${fallbackId}_$idx", text = it)
                    }
                    is Map<*, *> -> {
                        val text = raw.str("text").ifBlank { raw.str("title") }.ifBlank { raw.str("label") }
                        if (text.isBlank()) null
                        else ChecklistItem(
                            id = raw.str("id").ifBlank { "${fallbackId}_$idx" },
                            text = text,
                            done = raw.bool("done", raw.bool("checked", false)),
                            note = raw.str("note").ifBlank { raw.str("detail") },
                        )
                    }
                    else -> null
                }
            }.take(24)
            if (list.isEmpty()) null else RichNode.Checklist(id = fallbackId, title = map.str("title"), items = list)
        }
        "details", "accordion" -> {
            val title = map.str("title").ifBlank { map.str("label") }
            val body = map.str("body").ifBlank { map.str("text") }.ifBlank { map.str("detail") }
            if (title.isBlank() || body.isBlank()) null
            else RichNode.Details(title = title, body = body, open = map.bool("open", false))
        }
        "expandable_list", "expandable", "collapsible" -> {
            val rawItems = (map["items"] as? List<*> ?: map["children"] as? List<*>)
            if (rawItems != null) {
                val details = rawItems.mapNotNull { raw ->
                    val item = raw as? Map<*, *> ?: return@mapNotNull null
                    val itemTitle = item.str("title").ifBlank { item.str("label") }
                    val itemBody = item.str("body")
                        .ifBlank { item.str("text") }
                        .ifBlank { item.str("detail") }
                        .ifBlank { item.str("content") }
                    if (itemTitle.isBlank() || itemBody.isBlank()) null
                    else RichNode.Details(
                        title = itemTitle,
                        body = itemBody,
                        open = item.bool("open", false),
                    )
                }.take(16)
                if (details.isEmpty()) null
                else {
                    val containerTitle = map.str("title")
                    if (containerTitle.isNotBlank()) {
                        RichNode.Card(title = containerTitle, children = details)
                    } else {
                        RichNode.Column(children = details, gapDp = 6)
                    }
                }
            } else {
                val title = map.str("title").ifBlank { map.str("label") }
                val body = map.str("body").ifBlank { map.str("text") }.ifBlank { map.str("content") }
                if (title.isBlank() || body.isBlank()) null
                else RichNode.Details(title = title, body = body, open = map.bool("open", false))
            }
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
            val cols = (map["columns"] as? List<*> ?: map["headers"] as? List<*>).orEmpty()
                .map { scalarToString(it) }.take(8)
            val rows = (map["rows"] as? List<*>).orEmpty().mapNotNull { row ->
                (row as? List<*>)?.map { scalarToString(it) }
            }.take(30)
            if (cols.isEmpty() || rows.isEmpty()) null
            else RichNode.Table(title = map.str("title"), columns = cols, rows = rows)
        }
        "divider", "separator", "hr" -> RichNode.Divider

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
        "citation", "source", "link" -> {
            val url = sanitizeHttpUrl(map.str("url").ifBlank { map.str("href") }) ?: return null
            val domain = map.str("domain").ifBlank {
                runCatching { URI(url).host.orEmpty().removePrefix("www.") }.getOrDefault(url)
            }
            RichNode.Citation(
                title = map.str("title").ifBlank { map.str("label") }.ifBlank { domain },
                url = url,
                domain = domain,
                snippet = map.str("snippet").ifBlank { map.str("body") }.ifBlank { map.str("description") },
                index = map.int("index", 0).coerceAtLeast(0),
            )
        }
        "links", "link_list" -> {
            val rawLinks = (map["items"] as? List<*> ?: map["links"] as? List<*>).orEmpty()
            val citations = rawLinks.mapNotNullIndexed { idx, raw ->
                val item = raw as? Map<*, *> ?: return@mapNotNullIndexed null
                val url = sanitizeHttpUrl(item.str("url").ifBlank { item.str("href") }) ?: return@mapNotNullIndexed null
                val domain = item.str("domain").ifBlank {
                    runCatching { URI(url).host.orEmpty().removePrefix("www.") }.getOrDefault(url)
                }
                RichNode.Citation(
                    title = item.str("title").ifBlank { item.str("label") }.ifBlank { domain },
                    url = url,
                    domain = domain,
                    snippet = item.str("snippet").ifBlank { item.str("body") }.ifBlank { item.str("description") },
                    index = item.int("index", idx + 1).coerceAtLeast(0),
                )
            }.take(16)
            if (citations.isEmpty()) null
            else {
                val containerTitle = map.str("title")
                if (containerTitle.isNotBlank()) {
                    RichNode.Card(title = containerTitle, children = citations)
                } else {
                    RichNode.Column(children = citations, gapDp = 6)
                }
            }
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

        // --- GenUI v2 Components ---
        "quiz", "mcq" -> {
            val qs = (map["questions"] as? List<*> ?: map["items"] as? List<*>).orEmpty().mapNotNullIndexed { idx, raw ->
                val q = raw as? Map<*, *> ?: return@mapNotNullIndexed null
                val prompt = q.str("prompt").ifBlank { q.str("question") }.ifBlank { q.str("text") }
                val opts = (q["options"] as? List<*>).orEmpty().mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }.take(6)
                if (prompt.isBlank() || opts.size < 2) null
                else QuizQuestion(
                    id = q.str("id").ifBlank { "${fallbackId}_q$idx" },
                    prompt = prompt,
                    options = opts,
                    correctIndex = q.int("correctIndex", q.int("correct_index", 0)).coerceIn(0, opts.lastIndex),
                    explanation = q.str("explanation").ifBlank { q.str("reason") },
                )
            }.take(12)
            if (qs.isEmpty()) null else RichNode.Quiz(id = fallbackId, title = map.str("title"), questions = qs)
        }
        "flashcard_deck", "flashcards" -> {
            val cards = (map["cards"] as? List<*> ?: map["items"] as? List<*>).orEmpty().mapNotNullIndexed { idx, raw ->
                val c = raw as? Map<*, *> ?: return@mapNotNullIndexed null
                val front = c.str("front").ifBlank { c.str("term") }.ifBlank { c.str("question") }
                val back = c.str("back").ifBlank { c.str("definition") }.ifBlank { c.str("answer") }
                if (front.isBlank() || back.isBlank()) null
                else FlashcardItem(
                    id = c.str("id").ifBlank { "${fallbackId}_c$idx" },
                    front = front,
                    back = back,
                    hint = c.str("hint"),
                )
            }.take(24)
            if (cards.isEmpty()) null else RichNode.FlashcardDeck(id = fallbackId, title = map.str("title"), cards = cards)
        }
        "timeline", "gantt" -> {
            val items = (map["items"] as? List<*> ?: map["events"] as? List<*>).orEmpty().mapNotNull { raw ->
                val item = raw as? Map<*, *> ?: return@mapNotNull null
                val title = item.str("title").ifBlank { item.str("label") }
                if (title.isBlank()) null
                else TimelineItem(
                    date = item.str("date").ifBlank { item.str("time") }.ifBlank { item.str("day") },
                    title = title,
                    subtitle = item.str("subtitle"),
                    detail = item.str("detail").ifBlank { item.str("body") },
                    status = item.str("status").ifBlank { "upcoming" }.lowercase(),
                )
            }.take(20)
            if (items.isEmpty()) null else RichNode.Timeline(
                title = map.str("title"),
                orientation = map.str("orientation").ifBlank { "vertical" }.lowercase(),
                items = items,
            )
        }
        "tabs", "segmented_panel" -> {
            val rawTabs = (map["tabs"] as? List<*> ?: map["items"] as? List<*>).orEmpty()
            val sections = rawTabs.mapNotNullIndexed { idx, raw ->
                val t = raw as? Map<*, *> ?: return@mapNotNullIndexed null
                val label = t.str("label").ifBlank { t.str("title") }
                val rawKids = (t["children"] as? List<*>) ?: (t["nodes"] as? List<*>)
                val kids = if (rawKids != null) {
                    rawKids.mapNotNullIndexed { ci, child ->
                        (child as? Map<*, *>)?.let { mapToRichNode(it, depth + 1, "${fallbackId}_t${idx}_$ci") }
                    }.take(MAX_CHILDREN_PER_NODE)
                } else {
                    val body = t.str("body").ifBlank { t.str("text") }.ifBlank { t.str("content") }
                    if (body.isNotBlank()) listOf(RichNode.RichText(body)) else emptyList()
                }
                if (label.isBlank() || kids.isEmpty()) null else TabSection(label = label, children = kids)
            }.take(8)
            if (sections.isEmpty()) null else RichNode.Tabs(id = fallbackId, tabs = sections)
        }
        "diff_view", "diff" -> {
            val before = map.str("before").ifBlank { map.str("old") }
            val after = map.str("after").ifBlank { map.str("new") }
            if (before.isBlank() && after.isBlank()) null
            else RichNode.DiffView(
                title = map.str("title"),
                filename = map.str("filename").ifBlank { map.str("file") },
                before = before,
                after = after,
            )
        }
        "quote_card", "callout_source" -> {
            val quote = map.str("quote").ifBlank { map.str("text") }.ifBlank { map.str("body") }
            if (quote.isBlank()) null
            else RichNode.QuoteCard(
                quote = quote,
                author = map.str("author"),
                source = map.str("source"),
                tone = map.str("tone").ifBlank { "neutral" },
            )
        }
        "bento_grid", "bento" -> {
            val rawItems = (map["items"] as? List<*> ?: map["children"] as? List<*>).orEmpty()
            val items = rawItems.mapNotNullIndexed { idx, raw ->
                val obj = raw as? Map<*, *> ?: return@mapNotNullIndexed null
                val innerMap = (obj["node"] as? Map<*, *>) ?: obj
                val node = mapToRichNode(innerMap, depth + 1, "${fallbackId}_b$idx") ?: run {
                    val title = obj.str("title").ifBlank { obj.str("label") }
                    val value = obj.str("value").ifBlank { obj.str("subtitle") }.ifBlank { obj.str("body") }
                    if (title.isBlank() && value.isBlank()) null
                    else RichNode.Card(
                        title = title,
                        subtitle = value,
                        tone = obj.str("tone").ifBlank { "neutral" },
                        children = emptyList(),
                    )
                } ?: return@mapNotNullIndexed null
                BentoItem(
                    colSpan = obj.int("colSpan", obj.int("col_span", obj.int("span", 1))).coerceIn(1, 2),
                    rowSpan = obj.int("rowSpan", obj.int("row_span", 1)).coerceIn(1, 2),
                    node = node,
                )
            }.take(12)
            if (items.isEmpty()) null else RichNode.BentoGrid(title = map.str("title"), items = items)
        }
        "entity_card", "place_card", "product_card" -> {
            val name = map.str("name").ifBlank { map.str("title") }
            if (name.isBlank()) null
            else {
                val img = sanitizeHttpUrl(map.str("imageUrl").ifBlank { map.str("image_url") }.ifBlank { map.str("image") }).orEmpty()
                val tags = (map["tags"] as? List<*>).orEmpty().mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }.take(6)
                val specs = when (val rawSpecs = map["specs"]) {
                    is Map<*, *> -> rawSpecs.entries.mapNotNull { (k, v) ->
                        val ks = k?.toString()?.trim().orEmpty()
                        val vs = v?.toString()?.trim().orEmpty()
                        if (ks.isBlank() || vs.isBlank()) null else ks to vs
                    }.take(8)
                    is List<*> -> rawSpecs.mapNotNull { entry ->
                        when (entry) {
                            is Map<*, *> -> {
                                val k = entry.str("label").ifBlank { entry.str("key") }
                                val v = entry.str("value")
                                if (k.isBlank() || v.isBlank()) null else k to v
                            }
                            is List<*> -> {
                                val k = entry.getOrNull(0)?.toString()?.trim().orEmpty()
                                val v = entry.getOrNull(1)?.toString()?.trim().orEmpty()
                                if (k.isBlank() || v.isBlank()) null else k to v
                            }
                            else -> null
                        }
                    }.take(8)
                    else -> emptyList()
                }
                val actions = (map["actions"] as? List<*>).orEmpty().mapNotNullIndexed { idx, raw ->
                    val am = raw as? Map<*, *> ?: return@mapNotNullIndexed null
                    val lbl = am.str("label").ifBlank { am.str("title") }
                    if (lbl.isBlank()) null
                    else {
                        val act = decodeUiAction(am["action"] ?: am, "${fallbackId}_a$idx")
                            ?: am.str("prompt").takeIf { it.isNotBlank() }?.let { UiAction.SendPrompt(it, lbl) }
                            ?: sanitizeHttpUrl(am.str("url"))?.let { UiAction.OpenUrl(it) }
                        RichNode.Button(id = "${fallbackId}_a$idx", label = lbl, variant = "tonal", action = act)
                    }
                }.take(3)
                RichNode.EntityCard(
                    name = name,
                    subtitle = map.str("subtitle").ifBlank { map.str("description") },
                    badge = map.str("badge"),
                    rating = map.str("rating"),
                    imageUrl = img,
                    tags = tags,
                    specs = specs,
                    actions = actions,
                )
            }
        }
        "reactive_calc", "calculator" -> {
            val rawInputs = (map["inputs"] as? List<*> ?: map["controls"] as? List<*>).orEmpty()
            val inputs = rawInputs.mapNotNullIndexed { idx, raw ->
                val im = raw as? Map<*, *> ?: return@mapNotNullIndexed null
                mapToRichNode(im, depth + 1, "${fallbackId}_in$idx")
            }.take(8)
            val rawOutputs = (map["outputs"] as? List<*> ?: map["metrics"] as? List<*>).orEmpty()
            val outputs = rawOutputs.mapNotNullIndexed { idx, raw ->
                val om = raw as? Map<*, *> ?: return@mapNotNullIndexed null
                val lbl = om.str("label").ifBlank { om.str("title") }
                val formula = om.str("formula").ifBlank { om.str("expression") }
                if (lbl.isBlank() || formula.isBlank()) null
                else ReactiveOutput(
                    id = om.str("id").ifBlank { "${fallbackId}_out$idx" },
                    label = lbl,
                    formula = formula,
                    unit = om.str("unit"),
                    format = om.str("format").ifBlank { "number" }.lowercase(),
                    max = parseFlexibleNumber(om["max"]),
                )
            }.take(8)
            if (inputs.isEmpty() || outputs.isEmpty()) null
            else RichNode.ReactiveCalc(
                id = fallbackId,
                title = map.str("title"),
                description = map.str("description").ifBlank { map.str("subtitle") },
                inputs = inputs,
                outputs = outputs,
                chartKind = map.str("chartKind").ifBlank { map.str("chart_kind") }.ifBlank { "bar" }.lowercase(),
            )
        }

        // Unsupported component types are safely ignored.
        else -> null
    }
}

private fun decodeChartNode(map: Map<*, *>, defaultKind: String = "bar"): RichNode.Chart? {
    val title = map.str("title")
    val rawKind = map.str("kind").ifBlank { defaultKind }.lowercase().replace('-', '_')
    val kind = when (rawKind) {
        "line" -> "line"
        "area" -> "area"
        "stacked_bar", "stacked" -> "stacked_bar"
        "horizontal_bar", "hbar" -> "horizontal_bar"
        "radar", "spider" -> "radar"
        "scatter", "bubble" -> "scatter"
        "heatmap" -> "heatmap"
        "composed" -> "composed"
        "gauge", "radial" -> "gauge"
        else -> "bar"
    }
    val unit = map.str("unit")
    val caption = map.str("caption")

    // Scatter / bubble 2D points
    val points2d = (
        map["points2d"] as? List<*>
            ?: map["scatterPoints"] as? List<*>
            ?: map["scatter_points"] as? List<*>
            ?: if (kind == "scatter") map["points"] as? List<*> else null
        )
        .orEmpty()
        .mapNotNull { raw ->
            val p = raw as? Map<*, *> ?: return@mapNotNull null
            val x = parseFlexibleNumber(p["x"]) ?: return@mapNotNull null
            val y = parseFlexibleNumber(p["y"] ?: p["value"]) ?: return@mapNotNull null
            val lbl = p.str("label").ifBlank { "(${x.toInt()}, ${y.toInt()})" }
            ScatterPoint(
                label = lbl,
                x = x,
                y = y,
                size = parseFlexibleNumber(p["size"] ?: p["r"])?.coerceAtLeast(0.5) ?: 1.0,
                series = p.str("series"),
            )
        }.take(48)

    // Heatmap matrix rows
    val heatmapRows = (
        map["rows"] as? List<*>
            ?: map["heatmapRows"] as? List<*>
            ?: map["heatmap_rows"] as? List<*>
            ?: map["matrix"] as? List<*>
        )
        .orEmpty()
        .mapNotNull { raw ->
            val r = raw as? Map<*, *> ?: return@mapNotNull null
            val lbl = r.str("label").ifBlank { r.str("name") }
            val vals = (r["values"] as? List<*>).orEmpty().mapNotNull { parseFlexibleNumber(it) }.take(24)
            if (lbl.isBlank() || vals.isEmpty()) null else HeatmapRow(label = lbl, values = vals)
        }.take(12)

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
            when {
                points.size >= 2 -> listOf(ChartSeries(name = title.ifBlank { "Series" }, points = points))
                kind == "gauge" -> {
                    val v = parseFlexibleNumber(map["value"] ?: map["gaugeValue"] ?: map["gauge_value"])
                        ?: points.firstOrNull()?.value
                    if (v != null) {
                        val maxG = parseFlexibleNumber(map["maxY"] ?: map["max"] ?: map["target"]) ?: 100.0
                        listOf(ChartSeries(name = title.ifBlank { "Score" }, points = listOf(ChartPoint(title.ifBlank { "Value" }, v), ChartPoint("Max", maxG))))
                    } else emptyList()
                }
                else -> emptyList()
            }
        }
    }

    if (series.isEmpty() && points2d.isEmpty() && heatmapRows.isEmpty()) return null

    val minY = parseFlexibleNumber(map["minY"] ?: map["min_y"])
    val maxY = parseFlexibleNumber(map["maxY"] ?: map["max_y"] ?: map["max"])
    val stacked = map.bool("stacked", kind == "stacked_bar")
    val showLegend = map.bool("showLegend", map.bool("show_legend", series.size > 1))
    val gaugeTarget = parseFlexibleNumber(map["target"] ?: map["gaugeTarget"])
    val lineSeriesIndex = (map["lineSeriesIndex"] as? Number)?.toInt()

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
        points2d = points2d,
        heatmapRows = heatmapRows,
        gaugeTarget = gaugeTarget?.takeIf { it.isFinite() },
        lineSeriesIndex = lineSeriesIndex,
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

private fun scalarToString(raw: Any?): String = when (raw) {
    is String -> raw.trim()
    is Number -> {
        val d = raw.toDouble()
        if (d.isFinite() && d % 1.0 == 0.0 && d in Long.MIN_VALUE.toDouble()..Long.MAX_VALUE.toDouble()) {
            d.toLong().toString()
        } else {
            raw.toString()
        }
    }
    is Boolean -> raw.toString()
    else -> ""
}

private fun Map<*, *>.str(key: String): String = scalarToString(this[key])
private fun Map<*, *>.bool(key: String, default: Boolean): Boolean = when (val v = this[key]) {
    is Boolean -> v
    is String -> when (v.trim().lowercase()) {
        "true" -> true
        "false" -> false
        else -> default
    }
    else -> default
}
private fun Map<*, *>.int(key: String, default: Int): Int = when (val v = this[key]) {
    is Number -> v.toInt()
    is String -> v.trim().toDoubleOrNull()?.toInt() ?: default
    else -> default
}
private fun Map<*, *>.double(key: String, default: Double): Double = when (val v = this[key]) {
    is Number -> v.toDouble()
    is String -> v.trim().toDoubleOrNull() ?: default
    else -> default
}
