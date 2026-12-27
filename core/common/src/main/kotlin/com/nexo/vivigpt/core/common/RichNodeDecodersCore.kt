package com.nexo.vivigpt.core.common

/**
 * Decoders for core, text, layout, data (progress), and media [RichNode]s.
 * Pure Kotlin (zero `android.*` imports).
 */
internal fun decodeCoreLayoutOrMediaNode(
    canonical: String,
    rawType: String,
    map: Map<*, *>,
    fallbackId: String,
    parseChildren: () -> List<RichNode>,
): RichNode? = when (canonical) {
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
    "pie_chart", "pie", "donut" -> decodePieChartNode(map, defaultDonut = rawType != "pie")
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
        val rawUrl = map.str("url").ifBlank { map.str("src") }
        val url = PublicHttpAddresses.normalizeDisplayImageUrl(rawUrl).takeIf { it.isNotBlank() } ?: return null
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
                is String -> {
                    val norm = PublicHttpAddresses.normalizeDisplayImageUrl(entry)
                    if (norm.isNotBlank()) GalleryImageItem(url = norm) else null
                }
                is Map<*, *> -> {
                    val rawUrl = entry.str("url").ifBlank { entry.str("src") }
                    val url = PublicHttpAddresses.normalizeDisplayImageUrl(rawUrl).takeIf { it.isNotBlank() } ?: return@mapNotNull null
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
    else -> null
}
