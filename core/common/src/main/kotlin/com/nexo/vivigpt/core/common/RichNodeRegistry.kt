package com.nexo.vivigpt.core.common

internal const val MAX_TOP_LEVEL_NODES = 16
internal const val MAX_CHILDREN_PER_NODE = 16
internal const val MAX_NESTING_DEPTH = 4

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

private val LAYOUT_LIST_KEYS: Set<String> = setOf(
    "box", "container", "row", "hstack", "column", "vstack", "grid",
    "stack", "zstack", "overlay", "carousel", "slider_cards", "form",
)
private val DIVIDER_KEYS: Set<String> = setOf("divider", "separator", "hr")
private val WRAPPER_META_KEYS: Set<String> = setOf("id", "key", "name")

private fun normalizeNodeKey(raw: Any?): String =
    (raw as? String)?.trim()?.lowercase()?.replace('-', '_').orEmpty()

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

private fun unwrapKeyedNode(rawMap: Map<*, *>): Pair<String, Map<*, *>>? {
    if (rawMap.isEmpty()) return null
    val componentEntries = rawMap.entries.filter { normalizeNodeKey(it.key) in RichNodeRegistry.supportedKeys }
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

internal fun mapToRichNode(rawMap: Map<*, *>, depth: Int, autoKeyPrefix: String): RichNode? {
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

    return decodeCoreLayoutOrMediaNode(canonical, type, map, fallbackId, ::parseChildren)
        ?: decodeInteractiveOrV2Node(canonical, map, depth, fallbackId, ::parseChildren)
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
