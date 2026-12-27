package com.nexo.vivigpt.core.common

/**
 * Chart/pie decoders, option parsers, and strict scalar helpers shared across
 * Rich UI node decoders. Zero Android dependencies.
 */
internal fun decodeChartNode(map: Map<*, *>, defaultKind: String = "bar"): RichNode.Chart? {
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

internal fun decodePieChartNode(map: Map<*, *>, defaultDonut: Boolean): RichNode.PieChart? {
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

internal fun parseFlexibleNumber(raw: Any?): Double? = when (raw) {
    is Number -> raw.toDouble()
    is String -> raw.trim().replace(",", "").removeSuffix("%").toDoubleOrNull()
    else -> null
}

internal fun parseSelectionOptions(raw: Any?): List<SelectionOption> =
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

internal inline fun <T, R : Any> List<T>.mapNotNullIndexed(transform: (index: Int, T) -> R?): List<R> {
    val result = ArrayList<R>()
    for (i in indices) {
        transform(i, this[i])?.let { result += it }
    }
    return result
}

internal fun scalarToString(raw: Any?): String = when (raw) {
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

internal fun Map<*, *>.str(key: String): String = scalarToString(this[key])
internal fun Map<*, *>.bool(key: String, default: Boolean): Boolean = when (val v = this[key]) {
    is Boolean -> v
    is String -> when (v.trim().lowercase()) {
        "true" -> true
        "false" -> false
        else -> default
    }
    else -> default
}
internal fun Map<*, *>.int(key: String, default: Int): Int = when (val v = this[key]) {
    is Number -> v.toInt()
    is String -> v.trim().toDoubleOrNull()?.toInt() ?: default
    else -> default
}
internal fun Map<*, *>.double(key: String, default: Double): Double = when (val v = this[key]) {
    is Number -> v.toDouble()
    is String -> v.trim().toDoubleOrNull() ?: default
    else -> default
}
