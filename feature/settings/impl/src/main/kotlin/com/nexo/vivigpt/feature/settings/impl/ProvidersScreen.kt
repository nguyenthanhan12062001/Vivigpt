package com.nexo.vivigpt.feature.settings.impl

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.components.ViviAmbientBackground
import com.nexo.vivigpt.core.designsystem.components.ViviGlassCard
import com.nexo.vivigpt.core.designsystem.components.ViviSubScreenTopBar
import com.nexo.vivigpt.core.designsystem.theme.LocalViviGlass
import com.nexo.vivigpt.core.designsystem.theme.ViviCyan
import com.nexo.vivigpt.core.designsystem.theme.ViviIndigo
import com.nexo.vivigpt.core.designsystem.theme.ViviViolet
import com.nexo.vivigpt.core.model.DefaultModelCatalog
import com.nexo.vivigpt.core.model.FallbackTarget

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProvidersScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val settings = state.settings
    val glass = LocalViviGlass.current
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current

    var byokExpanded by remember { mutableStateOf(true) }
    var byokKeyVisible by remember { mutableStateOf(false) }
    var keyDraft by remember { mutableStateOf(settings.geminiByokKey) }
    androidx.compose.runtime.LaunchedEffect(settings.geminiByokKey) {
        if (keyDraft.isEmpty() && settings.geminiByokKey.isNotEmpty()) {
            keyDraft = settings.geminiByokKey
        }
    }
    var customDialogOpen by remember { mutableStateOf(false) }
    var fallbackPendingRemoveIdx by remember { mutableStateOf<Int?>(null) }
    var confirmClearFallbacks by remember { mutableStateOf(false) }

    ViviAmbientBackground {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0),
            topBar = {
                ViviSubScreenTopBar(
                    title = stringResource(R.string.providers_title),
                    subtitle = stringResource(R.string.providers_subtitle),
                    onBack = onBack,
                )
            },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .navigationBarsPadding()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
                contentAlignment = Alignment.TopCenter,
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 820.dp)
                        .testTag("providers_list"),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // 1. Gemini Free (Firebase AI Logic)
                    if (state.firebaseBuildEnabled) {
                        item {
                            ViviGlassCard(shape = RoundedCornerShape(24.dp)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(42.dp)
                                            .background(ViviCyan.copy(alpha = 0.16f), RoundedCornerShape(14.dp)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = ViviCyan)
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(R.string.providers_gemini_free_title),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            text = stringResource(R.string.providers_gemini_free_desc),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = scheme.onSurfaceVariant,
                                        )
                                    }
                                    Switch(
                                        checked = state.firebaseBuildEnabled && settings.firebaseFreeEnabled,
                                        enabled = state.firebaseBuildEnabled,
                                        onCheckedChange = {
                                            viewModel.onEvent(SettingsUiEvent.SetFirebaseFreeEnabled(it))
                                        },
                                        modifier = Modifier.testTag("provider_firebase_switch"),
                                    )
                                }
                            }
                        }
                    }

                    // 2. Gemini BYOK (Personal Key)
                    item {
                        ViviGlassCard(
                            shape = RoundedCornerShape(24.dp),
                            borderColor = if (settings.geminiByokKey.isNotBlank()) {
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
                                                viewModel.onEvent(SettingsUiEvent.SaveGeminiByokKey(next))
                                            },
                                            placeholder = { Text(stringResource(R.string.providers_api_key_hint)) },
                                            leadingIcon = { Icon(Icons.Outlined.Key, contentDescription = null) },
                                            trailingIcon = {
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
                                            },
                                            visualTransformation = if (byokKeyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                            keyboardOptions = KeyboardOptions(
                                                autoCorrectEnabled = false,
                                                keyboardType = KeyboardType.Password,
                                            ),
                                            singleLine = true,
                                            shape = RoundedCornerShape(18.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("byok_key_input"),
                                        )

                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = Color.Transparent,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 50.dp)
                                                .background(
                                                    brush = Brush.horizontalGradient(listOf(ViviIndigo, ViviViolet)),
                                                    shape = RoundedCornerShape(50),
                                                ),
                                        ) {
                                            Button(
                                                onClick = {
                                                    val candidate = if (keyDraft.isBlank()) {
                                                        val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                                        val pasted = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty().trim()
                                                        keyDraft = pasted
                                                        pasted
                                                    } else {
                                                        keyDraft.trim()
                                                    }
                                                    viewModel.onEvent(SettingsUiEvent.VerifyGeminiByokKey(candidate))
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
                                                    Spacer(Modifier.size(8.dp))
                                                    Text(stringResource(R.string.providers_paste_verify))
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

                                        Text(
                                            text = stringResource(R.string.providers_select_model),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            DefaultModelCatalog.geminiByokModels.forEach { option ->
                                                val selected = settings.geminiByokModelId == option.id
                                                FilterChip(
                                                    selected = selected,
                                                    onClick = {
                                                        viewModel.onEvent(SettingsUiEvent.SetGeminiByokModel(option.id))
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
                                                    label = { Text(option.id) },
                                                    modifier = Modifier.testTag("byok_model_${option.id}"),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 3. Kilo AI Gateway + Custom Endpoints
                    item {
                        ViviGlassCard(shape = RoundedCornerShape(24.dp)) {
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
                                            .background(ViviIndigo.copy(alpha = 0.2f), RoundedCornerShape(14.dp)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(Icons.Outlined.SmartToy, contentDescription = null, tint = ViviIndigo)
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (state.firebaseBuildEnabled) {
                                                stringResource(R.string.providers_kilo_title)
                                            } else {
                                                stringResource(R.string.providers_kilo_title).substringAfter(". ")
                                            },
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            text = stringResource(R.string.providers_kilo_desc),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = scheme.onSurfaceVariant,
                                        )
                                    }
                                    Switch(
                                        checked = settings.kiloGatewayEnabled,
                                        onCheckedChange = {
                                            viewModel.onEvent(SettingsUiEvent.SetKiloGatewayEnabled(it))
                                        },
                                        modifier = Modifier.testTag("provider_kilo_switch"),
                                    )
                                }

                                if (settings.customEndpoints.isNotEmpty()) {
                                    HorizontalDivider(color = glass.glassBorder.copy(alpha = 0.4f))
                                    settings.customEndpoints.forEach { ep ->
                                        Surface(
                                            shape = RoundedCornerShape(14.dp),
                                            color = glass.glassSurfaceElevated,
                                            border = BorderStroke(1.dp, glass.glassBorder),
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            ) {
                                                Icon(
                                                    Icons.Outlined.Public,
                                                    contentDescription = null,
                                                    tint = scheme.primary,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = ep.name,
                                                        style = MaterialTheme.typography.labelLarge,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    Text(
                                                        text = "${ep.modelId} · ${ep.baseUrl}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = scheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                                IconButton(
                                                    onClick = {
                                                        viewModel.onEvent(SettingsUiEvent.RemoveCustomEndpoint(ep.id))
                                                    },
                                                ) {
                                                    Icon(
                                                        Icons.Outlined.DeleteOutline,
                                                        contentDescription = stringResource(R.string.memory_delete),
                                                        tint = scheme.error,
                                                        modifier = Modifier.size(18.dp),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                OutlinedButton(
                                    onClick = { customDialogOpen = true },
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("add_custom_endpoint_button"),
                                ) {
                                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.size(6.dp))
                                    Text(stringResource(R.string.providers_add_custom))
                                }

                                if (settings.kiloGatewayEnabled) {
                                    HorizontalDivider(color = glass.glassBorder.copy(alpha = 0.4f))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = "${stringResource(R.string.model_kilo_live_title)} (${state.kiloCatalogModels.size})",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = scheme.primary,
                                        )
                                        IconButton(
                                            onClick = { viewModel.onEvent(SettingsUiEvent.RefreshKiloCatalog) },
                                            enabled = !state.isRefreshingKiloCatalog,
                                            modifier = Modifier.testTag("providers_kilo_refresh"),
                                        ) {
                                            if (state.isRefreshingKiloCatalog) {
                                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                            } else {
                                                Icon(Icons.Outlined.Refresh, contentDescription = stringResource(R.string.model_kilo_refresh))
                                            }
                                        }
                                    }
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        state.kiloCatalogModels.take(16).forEach { kiloModel ->
                                            val selected = settings.activeProvider == kiloModel.provider &&
                                                settings.activeModelId == kiloModel.id
                                            FilterChip(
                                                selected = selected,
                                                onClick = {
                                                    viewModel.onEvent(SettingsUiEvent.SelectActiveModel(kiloModel.provider, kiloModel.id))
                                                },
                                                label = {
                                                    Text(
                                                        text = kiloModel.displayName,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                },
                                                modifier = Modifier.heightIn(min = 48.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 4. Failover Chain
                    item {
                        ViviGlassCard(shape = RoundedCornerShape(24.dp)) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .background(ViviCyan.copy(alpha = 0.16f), RoundedCornerShape(12.dp)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(Icons.Outlined.Shield, contentDescription = null, tint = ViviCyan)
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(R.string.providers_fallback_title),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            text = stringResource(R.string.providers_fallback_sub),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = scheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                state.fallbackPolicy.targets.forEachIndexed { idx, target ->
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = glass.glassSurfaceElevated,
                                        border = BorderStroke(1.dp, glass.glassBorder),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = "${idx + 1}. ${target.label.ifBlank { target.modelId }}",
                                                style = MaterialTheme.typography.bodyMedium,
                                                modifier = Modifier.weight(1f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            IconButton(onClick = { fallbackPendingRemoveIdx = idx }) {
                                                Icon(
                                                    Icons.Outlined.DeleteOutline,
                                                    contentDescription = stringResource(R.string.providers_fallback_remove_title),
                                                    tint = scheme.error,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            viewModel.onEvent(
                                                SettingsUiEvent.AddFallbackTarget(
                                                    FallbackTarget(
                                                        provider = settings.activeProvider,
                                                        modelId = settings.activeModelId,
                                                        label = "${settings.activeProvider.name}: ${settings.activeModelId}",
                                                    ),
                                                ),
                                            )
                                        },
                                        enabled = state.fallbackPolicy.targets.size < state.fallbackPolicy.maxFallbacks,
                                        shape = RoundedCornerShape(50),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("add_fallback_button"),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.providers_fallback_add),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    if (state.fallbackPolicy.targets.isNotEmpty()) {
                                        TextButton(
                                            onClick = { confirmClearFallbacks = true },
                                            modifier = Modifier.heightIn(min = 48.dp),
                                        ) {
                                            Text(stringResource(R.string.providers_fallback_clear))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (customDialogOpen) {
        AddCustomEndpointDialog(
            isFetchingModels = state.isFetchingEndpointModels,
            fetchedModels = state.fetchedEndpointModels,
            catalogError = state.endpointCatalogError,
            onFetchModels = { url, key, isAnthropic ->
                viewModel.onEvent(SettingsUiEvent.FetchEndpointModels(url, key, isAnthropic))
            },
            onDismiss = {
                viewModel.onEvent(SettingsUiEvent.ClearFetchedEndpointModels)
                customDialogOpen = false
            },
            onSave = { name, url, apiKey, modelId, isAnthropic ->
                viewModel.onEvent(
                    SettingsUiEvent.AddCustomEndpoint(
                        name = name,
                        baseUrl = url,
                        apiKey = apiKey,
                        modelId = modelId,
                        isAnthropic = isAnthropic,
                    ),
                )
                viewModel.onEvent(SettingsUiEvent.ClearFetchedEndpointModels)
                customDialogOpen = false
            },
        )
    }

    val removeIdx = fallbackPendingRemoveIdx
    if (removeIdx != null) {
        val target = state.fallbackPolicy.targets.getOrNull(removeIdx)
        if (target != null) {
            AlertDialog(
                onDismissRequest = { fallbackPendingRemoveIdx = null },
                title = { Text(stringResource(R.string.providers_fallback_remove_title)) },
                text = {
                    Text(
                        text = stringResource(
                            R.string.providers_fallback_remove_msg,
                            target.label.ifBlank { target.modelId },
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            viewModel.onEvent(SettingsUiEvent.RemoveFallbackTarget(removeIdx))
                            fallbackPendingRemoveIdx = null
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = scheme.error,
                            contentColor = scheme.onError,
                        ),
                        modifier = Modifier.testTag("confirm_remove_fallback_button"),
                    ) {
                        Text(stringResource(R.string.chat_delete_confirm_btn))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { fallbackPendingRemoveIdx = null }) {
                        Text(stringResource(R.string.providers_custom_cancel))
                    }
                },
            )
        } else {
            fallbackPendingRemoveIdx = null
        }
    }

    if (confirmClearFallbacks) {
        AlertDialog(
            onDismissRequest = { confirmClearFallbacks = false },
            title = { Text(stringResource(R.string.providers_fallback_clear_title)) },
            text = {
                Text(
                    text = stringResource(R.string.providers_fallback_clear_msg),
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.onEvent(SettingsUiEvent.ClearFallbackTargets)
                        confirmClearFallbacks = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = scheme.error,
                        contentColor = scheme.onError,
                    ),
                    modifier = Modifier.testTag("confirm_clear_fallbacks_button"),
                ) {
                    Text(stringResource(R.string.providers_clear_confirm_btn))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearFallbacks = false }) {
                    Text(stringResource(R.string.providers_custom_cancel))
                }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddCustomEndpointDialog(
    isFetchingModels: Boolean,
    fetchedModels: List<String>,
    catalogError: String?,
    onFetchModels: (String, String, Boolean) -> Unit,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, Boolean) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("https://api.openai.com/v1") }
    var apiKey by remember { mutableStateOf("") }
    var apiKeyVisible by remember { mutableStateOf(false) }
    var modelId by remember { mutableStateOf("gpt-4.1-mini") }
    var isAnthropic by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.providers_custom_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.providers_custom_name)) },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text(stringResource(R.string.providers_custom_url)) },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text(stringResource(R.string.providers_your_api_key)) },
                    trailingIcon = {
                        IconButton(
                            onClick = { apiKeyVisible = !apiKeyVisible },
                            modifier = Modifier.testTag("toggle_custom_api_key_visibility"),
                        ) {
                            Icon(
                                imageVector = if (apiKeyVisible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = stringResource(
                                    if (apiKeyVisible) R.string.providers_hide_api_key else R.string.providers_show_api_key,
                                ),
                            )
                        }
                    },
                    visualTransformation = if (apiKeyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        autoCorrectEnabled = false,
                        keyboardType = KeyboardType.Password,
                    ),
                    singleLine = true,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(stringResource(R.string.providers_anthropic_api_toggle), style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = isAnthropic, onCheckedChange = {
                        isAnthropic = it
                        if (it && url == "https://api.openai.com/v1") {
                            url = "https://api.anthropic.com"
                            modelId = "claude-sonnet-4-5"
                        } else if (!it && url == "https://api.anthropic.com") {
                            url = "https://api.openai.com/v1"
                            modelId = "gpt-4.1-mini"
                        }
                    })
                }
                OutlinedTextField(
                    value = modelId,
                    onValueChange = { modelId = it },
                    label = { Text(stringResource(R.string.providers_custom_model)) },
                    singleLine = true,
                )
                OutlinedButton(
                    onClick = { onFetchModels(url, apiKey, isAnthropic) },
                    enabled = url.isNotBlank() && !isFetchingModels,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("fetch_endpoint_models_button"),
                ) {
                    if (isFetchingModels) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.size(8.dp))
                    }
                    Text(stringResource(R.string.providers_fetch_models))
                }
                catalogError?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (fetchedModels.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        fetchedModels.take(8).forEach { id ->
                            FilterChip(
                                selected = modelId == id,
                                onClick = { modelId = id },
                                label = {
                                    Text(
                                        text = id,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name.ifBlank { modelId }, url, apiKey, modelId, isAnthropic) },
                enabled = url.isNotBlank() && modelId.isNotBlank(),
            ) {
                Text(stringResource(R.string.providers_custom_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.providers_custom_cancel))
            }
        },
    )
}
