package com.nexo.vivigpt.feature.chat.impl

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.nexo.vivigpt.core.common.RichNode
import com.nexo.vivigpt.core.common.UiAction
import com.nexo.vivigpt.core.common.sanitizeHttpUrl
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.theme.JetBrainsMonoFontFamily
import com.nexo.vivigpt.core.model.WebCitation
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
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
    androidx.compose.runtime.LaunchedEffect(persistedJson) {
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

@Composable
internal fun RichButtonNode(
    node: RichNode.Button,
    state: RichUiInteractionState,
    callbacks: RichUiActionCallbacks,
) {
    val scheme = MaterialTheme.colorScheme
    val accent = when (node.tone) {
        "danger", "error" -> scheme.error
        "success" -> Color(0xFF10B981)
        "secondary" -> scheme.secondary
        else -> scheme.primary
    }
    val onAccent = when (node.tone) {
        "danger", "error" -> scheme.onError
        "success" -> Color.White
        "secondary" -> scheme.onSecondary
        else -> scheme.onPrimary
    }
    val enabled = !node.disabled && node.action != null
    val onClick = {
        dispatchUiAction(node.action, state, callbacks)
    }
    val mod = Modifier
        .heightIn(min = 48.dp)
        .testTag("rich_button_${node.id}")

    when (node.variant) {
        "outlined" -> OutlinedButton(onClick = onClick, enabled = enabled, modifier = mod) {
            Text(node.label)
        }
        "text" -> TextButton(onClick = onClick, enabled = enabled, modifier = mod) {
            Text(node.label, color = if (enabled) accent else scheme.onSurfaceVariant)
        }
        "tonal" -> FilledTonalButton(onClick = onClick, enabled = enabled, modifier = mod) {
            Text(node.label)
        }
        else -> Button(
            onClick = onClick,
            enabled = enabled,
            colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = onAccent),
            modifier = mod,
        ) {
            Text(node.label)
        }
    }
}

@Composable
internal fun RichTextInputNode(
    node: RichNode.TextInput,
    state: RichUiInteractionState,
) {
    val value = state.ensureText(node.id, node.label, node.defaultValue)
    val kbType = when (node.inputType) {
        "number", "numeric" -> KeyboardType.Number
        "email" -> KeyboardType.Email
        "phone" -> KeyboardType.Phone
        else -> KeyboardType.Text
    }
    val labelText = if (node.required) "${node.label} *" else node.label
    OutlinedTextField(
        value = value,
        onValueChange = { state.setPersistedText(node.id, it) },
        label = { Text(labelText) },
        placeholder = if (node.placeholder.isNotBlank()) ({ Text(node.placeholder) }) else null,
        supportingText = if (node.helper.isNotBlank()) ({ Text(node.helper) }) else null,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = kbType),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("rich_input_${node.id}"),
    )
}

@Composable
internal fun RichTextareaNode(
    node: RichNode.Textarea,
    state: RichUiInteractionState,
) {
    val value = state.ensureText(node.id, node.label, node.defaultValue)
    val labelText = if (node.required) "${node.label} *" else node.label
    OutlinedTextField(
        value = value,
        onValueChange = { state.setPersistedText(node.id, it) },
        label = { Text(labelText) },
        placeholder = if (node.placeholder.isNotBlank()) ({ Text(node.placeholder) }) else null,
        supportingText = if (node.helper.isNotBlank()) ({ Text(node.helper) }) else null,
        minLines = node.minLines,
        maxLines = node.maxLines,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("rich_textarea_${node.id}"),
    )
}

@Composable
internal fun RichCheckboxNode(
    node: RichNode.Checkbox,
    inkColor: Color,
    state: RichUiInteractionState,
) {
    val checked = state.ensureBool(node.id, node.label, node.defaultChecked)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Checkbox) { state.setPersistedBool(node.id, !checked) }
            .padding(horizontal = 4.dp, vertical = 4.dp)
            .testTag("rich_checkbox_${node.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = null,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = node.label,
                style = MaterialTheme.typography.bodyMedium,
                color = inkColor,
            )
            if (node.description.isNotBlank()) {
                Text(
                    text = node.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = inkColor.copy(alpha = 0.65f),
                )
            }
        }
    }
}

@Composable
internal fun RichRadioGroupNode(
    node: RichNode.RadioGroup,
    inkColor: Color,
    state: RichUiInteractionState,
) {
    val selected = state.ensureText(node.id, node.label, node.defaultSelected)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("rich_radio_${node.id}"),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (node.label.isNotBlank()) {
            Text(
                text = node.label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = inkColor,
            )
        }
        node.options.forEach { opt ->
            val isSelected = selected == opt.value
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(role = Role.RadioButton) { state.setPersistedText(node.id, opt.value) }
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RadioButton(selected = isSelected, onClick = null)
                Column(modifier = Modifier.weight(1f)) {
                    Text(opt.label, style = MaterialTheme.typography.bodyMedium, color = inkColor)
                    if (opt.description.isNotBlank()) {
                        Text(
                            opt.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = inkColor.copy(alpha = 0.65f),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RichSelectNode(
    node: RichNode.Select,
    state: RichUiInteractionState,
) {
    val selectedValue = state.ensureText(node.id, node.label, node.defaultSelected)
    val selectedLabel = node.options.firstOrNull { it.value == selectedValue }?.label.orEmpty()
    var expanded by remember(node.id) { mutableStateOf(false) }

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        modifier = Modifier
            .fillMaxWidth()
            .testTag("rich_select_${node.id}"),
    ) {
        OutlinedTextField(
            value = selectedLabel,
            onValueChange = {},
            readOnly = true,
            label = if (node.label.isNotBlank()) ({ Text(node.label) }) else null,
            placeholder = {
                Text(node.placeholder.ifBlank { stringResource(R.string.rich_select_placeholder) })
            },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            node.options.forEach { opt ->
                DropdownMenuItem(
                    text = { Text(opt.label) },
                    onClick = {
                        state.setPersistedText(node.id, opt.value)
                        expanded = false
                    },
                )
            }
        }
    }
}

@Composable
internal fun RichSliderNode(
    node: RichNode.Slider,
    inkColor: Color,
    state: RichUiInteractionState,
) {
    val value = state.ensureNumber(node.id, node.label, node.defaultValue)
        .coerceIn(node.min, node.max)
    val span = (node.max - node.min).coerceAtLeast(0.0001)
    val stepsCount = ((span / node.step).roundToInt() - 1).coerceIn(0, 100)
    val display = if (node.step >= 1.0 && value % 1.0 == 0.0) {
        value.roundToInt().toString()
    } else {
        String.format(Locale.US, "%.1f", value)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("rich_slider_${node.id}"),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = node.label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = inkColor,
            )
            Text(
                text = if (node.unit.isNotBlank()) "$display ${node.unit}" else display,
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
            )
        }
        Slider(
            value = value.toFloat(),
            onValueChange = { raw ->
                val snapped = if (node.step > 0.0) {
                    val index = ((raw - node.min) / node.step).roundToInt()
                    (node.min + index * node.step).coerceIn(node.min, node.max)
                } else {
                    raw.toDouble().coerceIn(node.min, node.max)
                }
                state.setPersistedNumber(node.id, snapped)
            },
            valueRange = node.min.toFloat()..node.max.toFloat(),
            steps = stepsCount,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RichDatePickerNode(
    node: RichNode.DatePicker,
    state: RichUiInteractionState,
) {
    val value = state.ensureText(node.id, node.label, node.defaultValue)
    var showDialog by remember(node.id) { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable { showDialog = true }
            .testTag("rich_date_${node.id}"),
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = {},
            readOnly = true,
            label = { Text(node.label) },
            placeholder = { Text(node.placeholder.ifBlank { stringResource(R.string.rich_date_pick) }) },
            trailingIcon = {
                Icon(
                    imageVector = Icons.Outlined.CalendarToday,
                    contentDescription = stringResource(R.string.rich_date_pick),
                )
            },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
            enabled = false,
            colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                disabledTextColor = MaterialTheme.colorScheme.onSurface,
                disabledBorderColor = MaterialTheme.colorScheme.outline,
                disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                disabledPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                disabledTrailingIconColor = MaterialTheme.colorScheme.primary,
            ),
        )
    }

    if (showDialog) {
        val pickerState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showDialog = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val millis = pickerState.selectedDateMillis
                        if (millis != null) {
                            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                                timeZone = TimeZone.getTimeZone("UTC")
                            }
                            state.setPersistedText(node.id, fmt.format(Date(millis)))
                        }
                        showDialog = false
                    },
                ) {
                    Text(stringResource(R.string.rich_date_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDialog = false }) {
                    Text(stringResource(R.string.providers_custom_cancel))
                }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@Composable
internal fun RichFormNode(
    node: RichNode.Form,
    inkColor: Color,
    headerTint: Color,
    state: RichUiInteractionState,
    callbacks: RichUiActionCallbacks,
    renderChild: @Composable (RichNode) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val requiredTemplate = stringResource(R.string.rich_form_required_error)
    val errorText = state.formErrors[node.id]

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("rich_form_${node.id}"),
        shape = RoundedCornerShape(18.dp),
        color = inkColor.copy(alpha = 0.04f),
        border = BorderStroke(1.dp, inkColor.copy(alpha = 0.12f)),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (node.title.isNotBlank()) {
                Text(
                    text = node.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = inkColor,
                )
            }
            if (node.description.isNotBlank()) {
                Text(
                    text = node.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = inkColor.copy(alpha = 0.72f),
                )
            }
            node.children.forEach { child ->
                renderChild(child)
            }
            if (!errorText.isNullOrBlank()) {
                Text(
                    text = errorText,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.error,
                )
            }
            Button(
                onClick = {
                    val submitAction = node.action as? UiAction.SubmitForm ?: UiAction.SubmitForm(
                        formId = node.id,
                        title = node.title,
                        promptPrefix = node.promptPrefix,
                    )
                    dispatchUiAction(
                        action = submitAction,
                        state = state,
                        callbacks = callbacks,
                        formNode = node,
                        requiredErrorTemplate = requiredTemplate,
                    )
                },
                modifier = Modifier
                    .align(Alignment.End)
                    .heightIn(min = 48.dp)
                    .testTag("rich_form_submit_${node.id}"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Send,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = node.submitLabel.ifBlank { stringResource(R.string.rich_form_submit) },
                    modifier = Modifier.padding(start = 6.dp),
                )
            }
        }
    }
}
