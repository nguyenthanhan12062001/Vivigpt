package com.nexo.vivigpt.feature.chat.impl

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.CompareArrows
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nexo.vivigpt.core.common.ThinkingSpecs
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.theme.LocalViviGlass
import com.nexo.vivigpt.core.designsystem.theme.ViviCyan
import com.nexo.vivigpt.core.designsystem.theme.ViviIndigo
import com.nexo.vivigpt.core.designsystem.theme.ViviViolet
import com.nexo.vivigpt.core.model.AiProviderKind
import com.nexo.vivigpt.core.model.CatalogModelInfo
import com.nexo.vivigpt.core.model.DefaultModelCatalog
import com.nexo.vivigpt.core.model.ModelFilterTab
import com.nexo.vivigpt.core.model.ModelOption
import com.nexo.vivigpt.core.model.ThinkingLevelOption

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun ModelPickerSheet(
    state: ChatUiState,
    onDismiss: () -> Unit,
    onSelectModel: (AiProviderKind, String) -> Unit,
    onEvent: (ChatUiEvent) -> Unit,
    onManageLocalModels: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val glass = LocalViviGlass.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val prefs = state.visibilityPrefs
    val needle = state.modelSearchQuery.trim().lowercase()

    val kiloFiltered = remember(
        state.kiloCatalogModels,
        state.modelFilterTab,
        needle,
        state.showHiddenModels,
        prefs,
    ) {
        state.kiloCatalogModels.filter { item ->
            val key = "${item.provider.name}::${item.id}"
            val hidden = key in prefs.hiddenIds
            if (!state.showHiddenModels && hidden) return@filter false
            val matchesQuery = needle.isEmpty() ||
                item.displayName.lowercase().contains(needle) ||
                item.id.lowercase().contains(needle)
            if (!matchesQuery) return@filter false
            when (state.modelFilterTab) {
                ModelFilterTab.ALL -> true
                ModelFilterTab.STARRED -> key in prefs.starredIds
                ModelFilterTab.RECENT -> key in prefs.recentIds
                ModelFilterTab.THINKING -> item.supportsThinking
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = scheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Outlined.SmartToy, contentDescription = null, tint = ViviViolet)
                    Text(
                        text = stringResource(R.string.model_picker_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { onEvent(ChatUiEvent.RefreshKiloCatalog) },
                        enabled = !state.isRefreshingKiloCatalog,
                        modifier = Modifier.testTag("model_kilo_refresh"),
                    ) {
                        if (state.isRefreshingKiloCatalog) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = stringResource(R.string.model_kilo_refresh),
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.model_picker_close))
                    }
                }
            }

            OutlinedTextField(
                value = state.modelSearchQuery,
                onValueChange = { onEvent(ChatUiEvent.SetModelSearchQuery(it)) },
                placeholder = { Text(stringResource(R.string.model_search_hint)) },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("model_search_input"),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ModelFilterTab.entries.forEach { tab ->
                    val label = when (tab) {
                        ModelFilterTab.ALL -> stringResource(R.string.model_filter_all)
                        ModelFilterTab.STARRED -> stringResource(R.string.model_filter_starred)
                        ModelFilterTab.RECENT -> stringResource(R.string.model_filter_recent)
                        ModelFilterTab.THINKING -> stringResource(R.string.model_filter_thinking)
                    }
                    FilterChip(
                        selected = state.modelFilterTab == tab,
                        onClick = { onEvent(ChatUiEvent.SetModelFilterTab(tab)) },
                        label = { Text(label) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
                if (prefs.hiddenIds.isNotEmpty()) {
                    FilterChip(
                        selected = state.showHiddenModels,
                        onClick = { onEvent(ChatUiEvent.SetShowHiddenModels(!state.showHiddenModels)) },
                        label = { Text(stringResource(R.string.model_show_hidden, prefs.hiddenIds.size)) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
                FilterChip(
                    selected = false,
                    onClick = {
                        onDismiss()
                        onEvent(ChatUiEvent.OpenArena())
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.CompareArrows,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    label = { Text(stringResource(R.string.arena_compare_btn)) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("model_picker_compare_arena"),
                )
            }

            if (state.activeModelSupportsThinking && state.activeSupportedThinkingLevels.isNotEmpty()) {
                val levels = state.activeSupportedThinkingLevels
                val effectiveLevel = state.effectiveThinkingLevel
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.chat_thinking_level) + ":",
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.onSurfaceVariant,
                    )
                    levels.forEach { level ->
                        FilterChip(
                            selected = effectiveLevel == level,
                            onClick = { onEvent(ChatUiEvent.SetThinkingLevel(level)) },
                            label = { Text(localizedThinkingLabel(level)) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("model_picker_thinking_${level.name.lowercase()}"),
                        )
                    }
                }
            } else {
                Text(
                    text = "${stringResource(R.string.chat_thinking_level)}: ${stringResource(R.string.chat_thinking_unsupported)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                        .testTag("model_picker_thinking_unsupported"),
                )
            }

            val mergedByokOptions = remember(
                state.discoveredGeminiModels,
                state.settings.geminiByokModelId,
            ) {
                val byId = LinkedHashMap<String, ModelOption>()
                state.discoveredGeminiModels.forEach { d ->
                    byId[d.id] = ModelOption(
                        id = d.id,
                        displayName = d.displayName,
                        provider = AiProviderKind.GEMINI_BYOK,
                        badgeText = "BYOK",
                        supportsThinking = d.supportsThinking,
                        contextLength = d.inputTokenLimit,
                    )
                }
                DefaultModelCatalog.geminiByokModels.forEach { def ->
                    byId.putIfAbsent(def.id, def)
                }
                val customId = state.settings.geminiByokModelId.trim()
                if (customId.isNotEmpty() && !byId.containsKey(customId)) {
                    byId[customId] = ModelOption(
                        id = customId,
                        displayName = customId,
                        provider = AiProviderKind.GEMINI_BYOK,
                        badgeText = "BYOK",
                        supportsThinking = ThinkingSpecs.supportsThinkingConfig(customId),
                    )
                }
                byId.values.toList()
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (state.modelFilterTab == ModelFilterTab.ALL && needle.isEmpty()) {
                    item {
                        val preferredAutoProvider = when {
                            state.settings.geminiByokEnabled && state.settings.geminiByokKey.isNotBlank() ->
                                AiProviderKind.GEMINI_BYOK
                            state.firebaseBuildEnabled && state.settings.firebaseFreeEnabled ->
                                AiProviderKind.GEMINI_FREE_FIREBASE
                            state.settings.kiloGatewayEnabled -> AiProviderKind.KILO_GATEWAY
                            else -> AiProviderKind.LOCAL_GGUF
                        }
                        PathwayPickerRow(
                            title = stringResource(R.string.model_auto_router_title),
                            subtitle = stringResource(R.string.model_auto_router_sub),
                            badgeText = stringResource(R.string.model_auto_router_badge),
                            badgeColor = ViviIndigo,
                            selected = state.settings.activeModelId == DefaultModelCatalog.AUTO_ROUTER_MODEL_ID,
                            icon = Icons.Outlined.AutoAwesome,
                            iconTint = ViviIndigo,
                            testTag = "pathway_auto_router",
                            onClick = {
                                onSelectModel(preferredAutoProvider, DefaultModelCatalog.AUTO_ROUTER_MODEL_ID)
                            },
                        )
                    }
                }
                if (state.modelFilterTab == ModelFilterTab.ALL && needle.isEmpty() && state.firebaseBuildEnabled) {
                    item {
                        val firebaseEnabled = state.firebaseBuildEnabled && state.settings.firebaseFreeEnabled
                        PathwayPickerRow(
                            title = stringResource(R.string.model_gemini_free_title),
                            subtitle = "gemini-4-hydrogen",
                            badgeText = stringResource(
                                if (firebaseEnabled) R.string.model_gemini_free_badge else R.string.model_firebase_disabled_badge,
                            ),
                            badgeColor = if (firebaseEnabled) glass.success else scheme.error,
                            selected = state.settings.activeProvider == AiProviderKind.GEMINI_FREE_FIREBASE &&
                                state.settings.activeModelId != DefaultModelCatalog.AUTO_ROUTER_MODEL_ID,
                            icon = Icons.Outlined.AutoAwesome,
                            iconTint = ViviCyan,
                            testTag = "pathway_gemini_free",
                            onClick = { onSelectModel(AiProviderKind.GEMINI_FREE_FIREBASE, "gemini-4-hydrogen") },
                        )
                    }
                }
                val hasKey = state.settings.geminiByokKey.isNotBlank() && state.settings.geminiByokEnabled
                val byokModels = mergedByokOptions.filter { option ->
                    val key = "${AiProviderKind.GEMINI_BYOK.name}::${option.id}"
                    val matchesTab = when (state.modelFilterTab) {
                        ModelFilterTab.ALL -> true
                        ModelFilterTab.STARRED -> key in prefs.starredIds
                        ModelFilterTab.RECENT -> key in prefs.recentIds
                        ModelFilterTab.THINKING -> option.supportsThinking
                    }
                    val matchesQuery = needle.isEmpty() ||
                        option.displayName.lowercase().contains(needle) ||
                        option.id.lowercase().contains(needle)
                    matchesTab && matchesQuery
                }
                items(byokModels, key = { "byok_${it.id}" }) { option ->
                    val isSelected = state.settings.activeProvider == AiProviderKind.GEMINI_BYOK &&
                        state.settings.activeModelId != DefaultModelCatalog.AUTO_ROUTER_MODEL_ID &&
                        (state.settings.activeModelId == option.id ||
                            (state.settings.activeModelId.isBlank() && state.settings.geminiByokModelId == option.id))
                    PathwayPickerRow(
                        title = "${option.displayName} (${stringResource(R.string.model_gemini_byok_title)})",
                        subtitle = "${option.id} · ${
                            stringResource(if (hasKey) R.string.model_gemini_byok_ready else R.string.model_gemini_byok_missing)
                        }",
                        badgeText = "BYOK",
                        badgeColor = if (hasKey) glass.success else glass.warning,
                        selected = isSelected,
                        icon = Icons.Outlined.Settings,
                        iconTint = ViviViolet,
                        testTag = "pathway_gemini_byok_${option.id}",
                        onClick = { onSelectModel(AiProviderKind.GEMINI_BYOK, option.id) },
                    )
                }

                if (state.settings.kiloGatewayEnabled) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp, start = 4.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "${stringResource(R.string.model_kilo_live_title)} (${kiloFiltered.size})",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = scheme.primary,
                            )
                        }
                    }

                    if (kiloFiltered.isEmpty()) {
                        item {
                            Text(
                                text = stringResource(R.string.model_kilo_empty_refresh),
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            )
                        }
                    } else {
                        items(kiloFiltered, key = { "kilo_${it.id}" }) { catalogItem ->
                            val key = "${catalogItem.provider.name}::${catalogItem.id}"
                            KiloCatalogModelRow(
                                model = catalogItem,
                                selected = state.settings.activeProvider == catalogItem.provider &&
                                    state.settings.activeModelId == catalogItem.id,
                                starred = key in prefs.starredIds,
                                hidden = key in prefs.hiddenIds,
                                onSelect = { onSelectModel(catalogItem.provider, catalogItem.id) },
                                onToggleStar = { onEvent(ChatUiEvent.ToggleStarModel(key)) },
                                onToggleHide = { onEvent(ChatUiEvent.ToggleHideModel(key)) },
                            )
                        }
                    }
                }

                if (state.settings.customEndpoints.isNotEmpty()) {
                    item {
                        Text(
                            text = stringResource(R.string.model_custom_endpoints_title),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp, start = 4.dp),
                        )
                    }
                    items(state.settings.customEndpoints, key = { "ep_${it.id}" }) { endpoint ->
                        val kind = if (endpoint.isAnthropic) AiProviderKind.ANTHROPIC_COMPAT else AiProviderKind.OPENAI_COMPAT
                        val matchesFilter = needle.isEmpty() ||
                            endpoint.name.lowercase().contains(needle) ||
                            endpoint.modelId.lowercase().contains(needle)
                        if (matchesFilter) {
                            PathwayPickerRow(
                                title = endpoint.name,
                                subtitle = endpoint.modelId,
                                badgeText = if (endpoint.isAnthropic) "Claude" else "OpenAI",
                                badgeColor = ViviCyan,
                                selected = state.settings.activeProvider == kind && state.settings.activeModelId == endpoint.modelId,
                                icon = Icons.Outlined.Public,
                                iconTint = ViviCyan,
                                testTag = "pathway_custom_${endpoint.id}",
                                onClick = { onSelectModel(kind, endpoint.modelId) },
                            )
                        }
                    }
                }

                if (state.modelFilterTab == ModelFilterTab.ALL && needle.isEmpty()) {
                    item {
                        val activeLocal = state.localModels.firstOrNull { it.id == state.settings.activeModelId }
                            ?: state.localModels.firstOrNull()
                        PathwayPickerRow(
                            title = stringResource(R.string.model_offline_title),
                            subtitle = activeLocal?.quantId ?: "Qwen3-4B-Q4_K_M",
                            badgeText = activeLocal?.sizeLabel ?: "~2.4 GB",
                            badgeColor = ViviViolet,
                            selected = state.settings.activeProvider == AiProviderKind.LOCAL_GGUF,
                            icon = Icons.Outlined.Memory,
                            iconTint = scheme.onSurface,
                            testTag = "pathway_offline_gguf",
                            onClick = {
                                onSelectModel(
                                    AiProviderKind.LOCAL_GGUF,
                                    activeLocal?.id ?: "qwen3-4b-q4_k_m",
                                )
                            },
                        )
                    }
                }
            }

            Spacer(Modifier.height(2.dp))
            Surface(
                shape = RoundedCornerShape(50),
                color = ViviIndigo.copy(alpha = 0.24f),
                border = BorderStroke(1.dp, ViviViolet.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clip(RoundedCornerShape(50))
                    .clickable {
                        onDismiss()
                        onManageLocalModels()
                    }
                    .testTag("manage_local_models_button"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Outlined.Settings, contentDescription = null, tint = scheme.primary)
                    Text(
                        text = stringResource(R.string.model_manage_local),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(Icons.Outlined.ChevronRight, contentDescription = null)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KiloCatalogModelRow(
    model: CatalogModelInfo,
    selected: Boolean,
    starred: Boolean,
    hidden: Boolean,
    onSelect: () -> Unit,
    onToggleStar: () -> Unit,
    onToggleHide: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val glass = LocalViviGlass.current
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (selected) scheme.primaryContainer.copy(alpha = 0.28f) else glass.glassSurface,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) scheme.primary else glass.glassBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onSelect)
            .testTag("kilo_model_${model.id}"),
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = model.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = model.id,
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    CapabilityChip(stringResource(R.string.model_kilo_badge), glass.success)
                    if (model.supportsTools) CapabilityChip(stringResource(R.string.model_badge_tools), ViviIndigo)
                    if (model.supportsVision) CapabilityChip(stringResource(R.string.model_badge_vision), ViviCyan)
                    if (model.supportsThinking) CapabilityChip(stringResource(R.string.model_badge_thinking), ViviViolet)
                    CapabilityChip("${model.contextLength / 1000}K", scheme.onSurfaceVariant)
                }
            }
            IconButton(
                onClick = onToggleStar,
                modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
                Icon(
                    imageVector = if (starred) Icons.Filled.Star else Icons.Outlined.StarBorder,
                    contentDescription = stringResource(R.string.model_star_cd),
                    tint = if (starred) Color(0xFFFFB020) else scheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
            IconButton(
                onClick = onToggleHide,
                modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
                Icon(
                    imageVector = if (hidden) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                    contentDescription = stringResource(R.string.model_hide_cd),
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
            RadioButton(selected = selected, onClick = onSelect)
        }
    }
}

@Composable
private fun CapabilityChip(text: String, tint: Color) {
    Surface(
        shape = RoundedCornerShape(50),
        color = tint.copy(alpha = 0.14f),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = tint,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun PathwayPickerRow(
    title: String,
    subtitle: String,
    badgeText: String,
    badgeColor: Color,
    selected: Boolean,
    icon: ImageVector,
    iconTint: Color,
    testTag: String,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val glass = LocalViviGlass.current
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (selected) scheme.primaryContainer.copy(alpha = 0.25f) else glass.glassSurface,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) scheme.primary else glass.glassBorder),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .background(iconTint.copy(alpha = 0.14f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Surface(
                shape = RoundedCornerShape(50),
                color = badgeColor.copy(alpha = 0.16f),
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = badgeColor,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
            RadioButton(selected = selected, onClick = onClick)
        }
    }
}
