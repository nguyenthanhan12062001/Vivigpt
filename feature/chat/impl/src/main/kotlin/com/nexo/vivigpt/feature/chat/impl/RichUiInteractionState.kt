package com.nexo.vivigpt.feature.chat.impl

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import com.nexo.vivigpt.core.common.RichNode
import com.nexo.vivigpt.core.common.UiAction
import com.nexo.vivigpt.core.common.sanitizeHttpUrl
import com.nexo.vivigpt.core.model.WebCitation
import org.json.JSONObject
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Holds interactive state for a single message's Generative UI tree across recompositions.
 * Keyed per component `id` so inputs, checkboxes, radios, selects, sliders, and dates stay stable.
 */
@Stable
internal class RichUiInteractionState(
    private val onPersist: ((String) -> Unit)? = null,
) {
    val textValues = mutableStateMapOf<String, String>()
    val boolValues = mutableStateMapOf<String, Boolean>()
    val numberValues = mutableStateMapOf<String, Double>()
    val fieldLabels = mutableStateMapOf<String, String>()
    val formErrors = mutableStateMapOf<String, String>()

    fun setPersistedText(id: String, value: String) {
        textValues[id] = value
        notifyChanged()
    }

    fun removePersistedText(id: String) {
        textValues.remove(id)
        notifyChanged()
    }

    fun setPersistedBool(id: String, value: Boolean) {
        boolValues[id] = value
        notifyChanged()
    }

    fun setPersistedNumber(id: String, value: Double) {
        numberValues[id] = value
        notifyChanged()
    }

    fun toPersistedJson(): String {
        val root = JSONObject()
        val textsObj = JSONObject()
        textValues.forEach { (k, v) -> textsObj.put(k, v) }
        val boolsObj = JSONObject()
        boolValues.forEach { (k, v) -> boolsObj.put(k, v) }
        val numsObj = JSONObject()
        numberValues.forEach { (k, v) -> if (v.isFinite()) numsObj.put(k, v) }
        root.put("texts", textsObj)
        root.put("bools", boolsObj)
        root.put("numbers", numsObj)
        return root.toString()
    }

    fun hydrateFromJson(raw: String) {
        if (raw.isBlank()) return
        runCatching {
            val root = JSONObject(raw)
            root.optJSONObject("texts")?.let { obj ->
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    textValues.putIfAbsent(k, obj.optString(k))
                }
            }
            root.optJSONObject("bools")?.let { obj ->
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    boolValues.putIfAbsent(k, obj.optBoolean(k))
                }
            }
            root.optJSONObject("numbers")?.let { obj ->
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = obj.optDouble(k, Double.NaN)
                    if (v.isFinite()) numberValues.putIfAbsent(k, v)
                }
            }
        }
    }

    private fun notifyChanged() {
        onPersist?.invoke(toPersistedJson())
    }

    fun ensureText(id: String, label: String, initial: String): String {
        fieldLabels[id] = label
        return textValues.getOrPut(id) { initial }
    }

    fun ensureBool(id: String, label: String, initial: Boolean): Boolean {
        fieldLabels[id] = label
        return boolValues.getOrPut(id) { initial }
    }

    fun ensureNumber(id: String, label: String, initial: Double): Double {
        fieldLabels[id] = label
        return numberValues.getOrPut(id) { initial }
    }

    fun collectFields(node: RichNode, out: MutableList<Pair<String, String>>) {
        when (node) {
            is RichNode.TextInput -> {
                val value = textValues[node.id] ?: node.defaultValue
                out += (node.label.ifBlank { node.id }) to value.trim()
            }
            is RichNode.Textarea -> {
                val value = textValues[node.id] ?: node.defaultValue
                out += (node.label.ifBlank { node.id }) to value.trim()
            }
            is RichNode.Checkbox -> {
                val value = boolValues[node.id] ?: node.defaultChecked
                out += (node.label.ifBlank { node.id }) to if (value) "Yes" else "No"
            }
            is RichNode.RadioGroup -> {
                val raw = textValues[node.id] ?: node.defaultSelected
                val display = node.options.firstOrNull { it.value == raw }?.label ?: raw
                out += (node.label.ifBlank { node.id }) to display
            }
            is RichNode.Select -> {
                val raw = textValues[node.id] ?: node.defaultSelected
                val display = node.options.firstOrNull { it.value == raw }?.label ?: raw
                out += (node.label.ifBlank { node.id }) to display
            }
            is RichNode.Slider -> {
                val v = numberValues[node.id] ?: node.defaultValue
                val fmt = if (v % 1.0 == 0.0) v.roundToInt().toString() else String.format(Locale.US, "%.1f", v)
                val suffix = node.unit.takeIf { it.isNotBlank() }?.let { " $it" }.orEmpty()
                out += (node.label.ifBlank { node.id }) to "$fmt$suffix"
            }
            is RichNode.DatePicker -> {
                val value = textValues[node.id] ?: node.defaultValue
                out += (node.label.ifBlank { node.id }) to value.trim()
            }
            is RichNode.Box -> node.children.forEach { collectFields(it, out) }
            is RichNode.Row -> node.children.forEach { collectFields(it, out) }
            is RichNode.Column -> node.children.forEach { collectFields(it, out) }
            is RichNode.Grid -> node.children.forEach { collectFields(it, out) }
            is RichNode.Stack -> node.children.forEach { collectFields(it, out) }
            is RichNode.Card -> node.children.forEach { collectFields(it, out) }
            is RichNode.Carousel -> node.children.forEach { collectFields(it, out) }
            is RichNode.Reveal -> node.children.forEach { collectFields(it, out) }
            is RichNode.Popover -> node.children.forEach { collectFields(it, out) }
            else -> Unit
        }
    }

    fun missingRequiredLabels(node: RichNode, out: MutableList<String>) {
        when (node) {
            is RichNode.TextInput -> {
                if (node.required && (textValues[node.id] ?: node.defaultValue).isBlank()) {
                    out += node.label.ifBlank { node.id }
                }
            }
            is RichNode.Textarea -> {
                if (node.required && (textValues[node.id] ?: node.defaultValue).isBlank()) {
                    out += node.label.ifBlank { node.id }
                }
            }
            is RichNode.Box -> node.children.forEach { missingRequiredLabels(it, out) }
            is RichNode.Row -> node.children.forEach { missingRequiredLabels(it, out) }
            is RichNode.Column -> node.children.forEach { missingRequiredLabels(it, out) }
            is RichNode.Grid -> node.children.forEach { missingRequiredLabels(it, out) }
            is RichNode.Stack -> node.children.forEach { missingRequiredLabels(it, out) }
            is RichNode.Card -> node.children.forEach { missingRequiredLabels(it, out) }
            is RichNode.Carousel -> node.children.forEach { missingRequiredLabels(it, out) }
            is RichNode.Reveal -> node.children.forEach { missingRequiredLabels(it, out) }
            is RichNode.Popover -> node.children.forEach { missingRequiredLabels(it, out) }
            else -> Unit
        }
    }
}

@Composable
internal fun rememberRichUiInteractionState(
    messageKey: Any,
    persistedJson: String? = null,
    onPersist: ((String) -> Unit)? = null,
): RichUiInteractionState {
    val state = remember(messageKey) { RichUiInteractionState(onPersist) }
    LaunchedEffect(persistedJson) {
        if (!persistedJson.isNullOrBlank()) state.hydrateFromJson(persistedJson)
    }
    return state
}

internal data class RichUiActionCallbacks(
    val onSendPrompt: (String) -> Unit,
    val onOpenUrl: (String) -> Unit,
    val onCopyText: (String) -> Unit,
    val onOpenCitation: (WebCitation) -> Unit,
)

/**
 * Strictly dispatches whitelisted `UiAction` values. No arbitrary execution is permitted.
 */
internal fun dispatchUiAction(
    action: UiAction?,
    state: RichUiInteractionState,
    callbacks: RichUiActionCallbacks,
    formNode: RichNode.Form? = null,
    requiredErrorTemplate: String = "",
) {
    if (action == null) return
    when (action) {
        is UiAction.SendPrompt -> {
            if (action.prompt.isNotBlank()) callbacks.onSendPrompt(action.prompt)
        }
        is UiAction.OpenUrl -> {
            sanitizeHttpUrl(action.url)?.let { callbacks.onOpenUrl(it) }
        }
        is UiAction.CopyText -> {
            if (action.text.isNotBlank()) callbacks.onCopyText(action.text)
        }
        is UiAction.ToggleState -> {
            val current = state.boolValues[action.targetId] ?: false
            state.setPersistedBool(action.targetId, !current)
        }
        is UiAction.OpenCitation -> {
            sanitizeHttpUrl(action.url)?.let { safeUrl ->
                callbacks.onOpenCitation(
                    WebCitation(
                        title = action.title.ifBlank { action.domain },
                        url = safeUrl,
                        domain = action.domain,
                        snippet = action.snippet,
                    ),
                )
            }
        }
        is UiAction.SubmitForm -> {
            val form = formNode ?: return
            val missing = mutableListOf<String>()
            form.children.forEach { state.missingRequiredLabels(it, missing) }
            if (missing.isNotEmpty()) {
                state.formErrors[form.id] = if (requiredErrorTemplate.contains("%1\$s")) {
                    String.format(Locale.getDefault(), requiredErrorTemplate, missing.joinToString(", "))
                } else {
                    missing.joinToString(", ")
                }
                return
            }
            state.formErrors.remove(form.id)
            val fields = mutableListOf<Pair<String, String>>()
            form.children.forEach { state.collectFields(it, fields) }
            val header = action.promptPrefix
                .ifBlank { form.promptPrefix }
                .ifBlank { action.title.ifBlank { form.title } }
                .ifBlank { "Form response" }
            val body = fields
                .filter { (_, v) -> v.isNotBlank() }
                .joinToString("\n") { (k, v) -> "- $k: $v" }
            val prompt = if (body.isBlank()) header else "$header\n$body"
            callbacks.onSendPrompt(prompt)
        }
    }
}
