package com.nexo.vivigpt.core.common

import java.net.URI

/**
 * Extended Generative UI component schema and action contracts for ViviGPT.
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
