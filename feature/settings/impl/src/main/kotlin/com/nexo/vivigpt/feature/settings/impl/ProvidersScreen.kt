package com.nexo.vivigpt.feature.settings.impl

import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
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

                    // 2. Gemini BYOK (Personal Key Pool & Discovery)
                    item {
                        GeminiByokProviderCard(
                            state = state,
                            onEvent = viewModel::onEvent,
                        )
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
                        FailoverChainCard(
                            policy = state.fallbackPolicy,
                            onAddCurrent = {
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
                            onRequestRemove = { fallbackPendingRemoveIdx = it },
                            onRequestClear = { confirmClearFallbacks = true },
                        )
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
            RemoveFallbackConfirmDialog(
                target = target,
                onConfirm = {
                    viewModel.onEvent(SettingsUiEvent.RemoveFallbackTarget(removeIdx))
                    fallbackPendingRemoveIdx = null
                },
                onDismiss = { fallbackPendingRemoveIdx = null },
            )
        } else {
            fallbackPendingRemoveIdx = null
        }
    }

    if (confirmClearFallbacks) {
        ClearFallbacksConfirmDialog(
            onConfirm = {
                viewModel.onEvent(SettingsUiEvent.ClearFallbackTargets)
                confirmClearFallbacks = false
            },
            onDismiss = { confirmClearFallbacks = false },
        )
    }
}
