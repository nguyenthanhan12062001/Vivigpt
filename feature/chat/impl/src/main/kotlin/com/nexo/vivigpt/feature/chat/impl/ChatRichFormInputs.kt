package com.nexo.vivigpt.feature.chat.impl

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.theme.JetBrainsMonoFontFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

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
            colors = OutlinedTextFieldDefaults.colors(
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
