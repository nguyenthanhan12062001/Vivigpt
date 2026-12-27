package com.nexo.vivigpt.feature.settings.impl

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.NetworkCheck
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.components.ViviGlassCard
import com.nexo.vivigpt.core.designsystem.theme.LocalViviGlass
import com.nexo.vivigpt.core.designsystem.theme.ViviIndigo
import com.nexo.vivigpt.core.designsystem.theme.ViviViolet
import com.nexo.vivigpt.core.model.DefaultModelCatalog
import com.nexo.vivigpt.core.model.GeminiKeyHealthStatus

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GeminiByokProviderCard(
    state: SettingsUiState,
    onEvent: (SettingsUiEvent) -> Unit,
) {
    val settings = state.settings
    val glass = LocalViviGlass.current
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current

    var byokExpanded by remember { mutableStateOf(true) }
    var byokKeyVisible by remember { mutableStateOf(false) }
    var diagnosticsExpanded by remember { mutableStateOf(false) }
    var keyDraft by remember { mutableStateOf(settings.geminiByokKey) }
    var customModelDraft by remember { mutableStateOf(settings.geminiByokModelId) }

    LaunchedEffect(settings.geminiByokKey) {
        if (keyDraft.isEmpty() && settings.geminiByokKey.isNotEmpty()) {
            keyDraft = settings.geminiByokKey
        }
    }
    LaunchedEffect(settings.geminiByokModelId) {
        if (customModelDraft != settings.geminiByokModelId) {
            customModelDraft = settings.geminiByokModelId
        }
    }

    val mergedModelIds = remember(state.discoveredGeminiModels, settings.geminiByokModelId) {
        val builtInIds = DefaultModelCatalog.geminiByokModels.map { it.id }
        val discoveredIds = state.discoveredGeminiModels.map { it.id }
        (discoveredIds + builtInIds + listOfNotNull(settings.geminiByokModelId.takeIf { it.isNotBlank() }))
            .distinct()
    }

    ViviGlassCard(
        shape = RoundedCornerShape(24.dp),
        borderColor = if (settings.geminiByokEnabled && settings.geminiByokKey.isNotBlank()) {
            glass.success.copy(alpha = 0.55f)
        } else {
            glass.glassBorder
        },
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .background(ViviViolet.copy(alpha = 0.18f), RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Outlined.Key, contentDescription = null, tint = ViviViolet)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (state.firebaseBuildEnabled) {
                            stringResource(R.string.providers_gemini_byok_title)
                        } else {
                            stringResource(R.string.providers_gemini_byok_title).substringAfter(". ")
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = stringResource(R.string.providers_gemini_byok_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = settings.geminiByokEnabled,
                    onCheckedChange = { onEvent(SettingsUiEvent.SetGeminiByokEnabled(it)) },
                    modifier = Modifier.testTag("provider_gemini_byok_switch"),
                )
                IconButton(onClick = { byokExpanded = !byokExpanded }) {
                    Icon(
                        imageVector = if (byokExpanded) {
                            Icons.Filled.KeyboardArrowUp
                        } else {
                            Icons.Filled.KeyboardArrowDown
                        },
                        contentDescription = null,
                    )
                }
            }

            AnimatedVisibility(visible = byokExpanded) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.providers_your_api_key),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    OutlinedTextField(
                        value = keyDraft,
                        onValueChange = { next ->
                            keyDraft = next
                            onEvent(SettingsUiEvent.SaveGeminiByokKey(next))
                        },
                        placeholder = { Text(stringResource(R.string.providers_byok_key_pool_hint)) },
                        leadingIcon = { Icon(Icons.Outlined.Key, contentDescription = null) },
                        trailingIcon = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        val pasted = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty().trim()
                                        if (pasted.isNotEmpty()) {
                                            keyDraft = pasted
                                            onEvent(SettingsUiEvent.SaveGeminiByokKey(pasted))
                                        }
                                    },
                                    modifier = Modifier.testTag("paste_byok_key_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.ContentPaste,
                                        contentDescription = stringResource(R.string.providers_paste_verify),
                                    )
                                }
                                IconButton(
                                    onClick = { byokKeyVisible = !byokKeyVisible },
                                    modifier = Modifier.testTag("toggle_byok_key_visibility"),
                                ) {
                                    Icon(
                                        imageVector = if (byokKeyVisible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                        contentDescription = stringResource(
                                            if (byokKeyVisible) R.string.providers_hide_api_key else R.string.providers_show_api_key,
                                        ),
                                    )
                                }
                            }
                        },
                        visualTransformation = if (byokKeyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            autoCorrectEnabled = false,
                            keyboardType = KeyboardType.Password,
                        ),
                        singleLine = false,
                        maxLines = 4,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("byok_key_input"),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = Color.Transparent,
                            modifier = Modifier
                                .weight(1.3f)
                                .heightIn(min = 50.dp)
                                .background(
                                    brush = Brush.horizontalGradient(listOf(ViviIndigo, ViviViolet)),
                                    shape = RoundedCornerShape(50),
                                ),
                        ) {
                            Button(
                                onClick = {
                                    val candidate = if (keyDraft.isBlank()) {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        val pasted = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty().trim()
                                        keyDraft = pasted
                                        pasted
                                    } else {
                                        keyDraft.trim()
                                    }
                                    onEvent(SettingsUiEvent.VerifyGeminiByokKey(candidate))
                                },
                                enabled = !state.isVerifyingByok,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color.Transparent,
                                    contentColor = Color.White,
                                ),
                                shape = RoundedCornerShape(50),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 50.dp)
                                    .testTag("byok_paste_verify_button"),
                            ) {
                                if (state.isVerifyingByok) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = Color.White,
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Outlined.ContentPaste,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.size(6.dp))
                                    Text(
                                        text = stringResource(R.string.providers_paste_verify),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                onEvent(
                                    SettingsUiEvent.PingGeminiByok(
                                        keyDraft.trim().ifBlank { settings.geminiByokKey },
                                        settings.geminiByokModelId,
                                    ),
                                )
                            },
                            enabled = !state.isPingingByok && (keyDraft.isNotBlank() || settings.geminiByokKey.isNotBlank()),
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .weight(0.9f)
                                .heightIn(min = 50.dp)
                                .testTag("byok_ping_button"),
                        ) {
                            if (state.isPingingByok) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Outlined.NetworkCheck, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(4.dp))
                                Text(
                                    text = stringResource(R.string.providers_byok_ping_test),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    state.byokStatusMessage?.let { status ->
                        val tone = if (state.byokStatusIsError) scheme.error else glass.success
                        Text(
                            text = status,
                            style = MaterialTheme.typography.labelMedium,
                            color = tone,
                            modifier = Modifier.testTag("byok_status_text"),
                        )
                    }

                    state.byokVerificationReport?.let { report ->
                        if (report.validKeyCount > 0 && !report.selectedModelFound) {
                            Text(
                                text = stringResource(R.string.providers_byok_model_missing_warn),
                                style = MaterialTheme.typography.labelSmall,
                                color = glass.warning,
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            report.keyResults.forEach { item ->
                                val statusColor = when (item.status) {
                                    GeminiKeyHealthStatus.VALID -> glass.success
                                    GeminiKeyHealthStatus.QUOTA_EXCEEDED -> glass.warning
                                    else -> scheme.error
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = item.maskedKey,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = FontFamily.Monospace,
                                    )
                                    Text(
                                        text = "${item.status.name} · ${item.message}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = statusColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = glass.glassBorder.copy(alpha = 0.35f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.providers_byok_grounding),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = stringResource(R.string.providers_byok_grounding_sub),
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = settings.geminiSearchGroundingEnabled,
                            onCheckedChange = { onEvent(SettingsUiEvent.SetGeminiSearchGrounding(it)) },
                            modifier = Modifier.testTag("byok_search_grounding_switch"),
                        )
                    }

                    Text(
                        text = if (state.discoveredGeminiModels.isNotEmpty()) {
                            stringResource(R.string.providers_byok_discovered_label, mergedModelIds.size)
                        } else {
                            stringResource(R.string.providers_select_model)
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = customModelDraft,
                            onValueChange = { customModelDraft = it },
                            placeholder = { Text(stringResource(R.string.providers_byok_custom_model_hint)) },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("byok_custom_model_input"),
                        )
                        TextButton(
                            onClick = {
                                if (customModelDraft.isNotBlank()) {
                                    onEvent(SettingsUiEvent.SetGeminiByokModel(customModelDraft))
                                }
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("byok_custom_model_apply"),
                        ) {
                            Text(stringResource(R.string.providers_byok_apply_custom))
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        mergedModelIds.forEach { modelId ->
                            val selected = settings.geminiByokModelId == modelId
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    onEvent(SettingsUiEvent.SetGeminiByokModel(modelId))
                                },
                                leadingIcon = if (selected) {
                                    {
                                        Icon(
                                            Icons.Filled.Check,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                } else {
                                    null
                                },
                                label = { Text(modelId) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("byok_model_$modelId"),
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = glass.glassSurfaceElevated,
                        border = BorderStroke(1.dp, glass.glassBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { diagnosticsExpanded = !diagnosticsExpanded }
                            .testTag("byok_diagnostics_toggle"),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    Icons.Outlined.BugReport,
                                    contentDescription = null,
                                    tint = scheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = stringResource(R.string.providers_byok_diagnostics),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f),
                                )
                                Icon(
                                    imageVector = if (diagnosticsExpanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                                    contentDescription = null,
                                )
                            }
                            if (diagnosticsExpanded || state.byokPingResult != null) {
                                val maskedKey = com.nexo.vivigpt.core.llm.GeminiByokProtocol.maskApiKey(
                                    keyDraft.ifBlank { settings.geminiByokKey },
                                )
                                Text(
                                    text = "Endpoint: v1beta/models/${settings.geminiByokModelId}:streamGenerateContent?alt=sse\nKey: $maskedKey",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = scheme.onSurfaceVariant,
                                )
                                state.byokPingResult?.let { ping ->
                                    Text(
                                        text = ping,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = FontFamily.Monospace,
                                        color = if (state.byokPingIsError) scheme.error else glass.success,
                                        modifier = Modifier.testTag("byok_ping_result"),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
