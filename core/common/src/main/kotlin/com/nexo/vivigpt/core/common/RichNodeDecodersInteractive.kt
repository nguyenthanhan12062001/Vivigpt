package com.nexo.vivigpt.core.common

import java.net.URI

/**
 * Decoders for interactive, specialized, GenUI v2 components, and whitelisted [UiAction]s.
 * Pure Kotlin (zero `android.*` imports).
 */
internal fun decodeInteractiveOrV2Node(
    canonical: String,
    map: Map<*, *>,
    depth: Int,
    fallbackId: String,
    parseChildren: () -> List<RichNode>,
): RichNode? = when (canonical) {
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
    else -> null
}

internal fun decodeUiAction(raw: Any?, fallbackId: String): UiAction? {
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
