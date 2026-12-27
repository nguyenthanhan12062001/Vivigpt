package com.nexo.vivigpt.feature.chat.impl

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nexo.vivigpt.core.common.RichNode
import com.nexo.vivigpt.core.common.UiAction
import com.nexo.vivigpt.core.designsystem.R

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
