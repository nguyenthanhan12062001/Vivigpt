package com.nexo.vivigpt.feature.settings.impl

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.components.ViviAmbientBackground
import com.nexo.vivigpt.core.designsystem.components.ViviBrandLogo
import com.nexo.vivigpt.core.designsystem.components.ViviGlassCard
import com.nexo.vivigpt.core.designsystem.components.ViviGlassIconButton
import com.nexo.vivigpt.core.designsystem.theme.LocalViviGlass
import com.nexo.vivigpt.core.designsystem.theme.ViviCyan
import com.nexo.vivigpt.core.designsystem.theme.ViviIndigo
import com.nexo.vivigpt.core.designsystem.theme.ViviViolet
import com.nexo.vivigpt.core.model.AiProviderKind
import com.nexo.vivigpt.core.model.AppSettingsState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    onOpenProviders: () -> Unit,
    onOpenWebVoice: () -> Unit,
    onOpenAppearance: () -> Unit,
    onOpenMemory: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenLocalModels: () -> Unit,
    onOpenAgentBehavior: () -> Unit = {},
    onOpenReminders: () -> Unit = {},
    onOpenStorage: () -> Unit = {},
) {
    BackHandler(onBack = onBack)

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val settings = state.settings
    val query = state.settingsSearch.trim()
    val glass = LocalViviGlass.current
    val scheme = MaterialTheme.colorScheme

    var aiGroupExpanded by remember { mutableStateOf(true) }
    var personalGroupExpanded by remember { mutableStateOf(true) }
    var systemGroupExpanded by remember { mutableStateOf(true) }

    fun matches(vararg labels: String): Boolean {
        if (query.isEmpty()) return true
        return labels.any { it.contains(query, ignoreCase = true) }
    }

    val providersTitle = stringResource(R.string.settings_item_providers)
    val providersSub = stringResource(R.string.settings_item_providers_sub)
    val webVoiceTitle = stringResource(R.string.settings_item_web_voice)
    val webVoiceSub = stringResource(R.string.settings_item_web_voice_sub)
    val localTitle = stringResource(R.string.settings_item_local_models)
    val localSub = stringResource(R.string.settings_item_local_models_sub)
    val memoryTitle = stringResource(R.string.settings_item_memory)
    val memorySub = stringResource(R.string.settings_item_memory_sub, state.memories.size)
    val appearanceTitle = stringResource(R.string.settings_item_appearance)
    val appearanceSub = stringResource(R.string.settings_item_appearance_sub)
    val statsTitle = stringResource(R.string.settings_item_stats)
    val statsSub = stringResource(R.string.settings_item_stats_sub)
    val agentTitle = stringResource(R.string.settings_item_agent_behavior)
    val agentSub = stringResource(R.string.settings_item_agent_behavior_sub)
    val remindersTitle = stringResource(R.string.settings_item_reminders)
    val remindersSub = stringResource(R.string.settings_item_reminders_sub)
    val storageTitle = stringResource(R.string.settings_item_storage)
    val storageSub = stringResource(R.string.settings_item_storage_sub)
    val lockTitle = stringResource(R.string.settings_biometric_lock)
    val lockSub = stringResource(R.string.settings_biometric_lock_sub)

    ViviAmbientBackground {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0),
            topBar = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(
                            WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                        )
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    ViviGlassIconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_button")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.nav_back),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        ViviBrandLogo(size = 28.dp, showOrbit = false)
                        Spacer(Modifier.size(8.dp))
                        Text(
                            text = stringResource(R.string.brand_name),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = scheme.onBackground,
                        )
                    }
                    Spacer(Modifier.size(48.dp))
                }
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
                        .testTag("settings_home_list"),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 4.dp,
                        bottom = 28.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    item {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(52.dp)
                                    .background(ViviViolet.copy(alpha = 0.22f), RoundedCornerShape(16.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Settings,
                                    contentDescription = null,
                                    tint = ViviViolet,
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                            Column {
                                Text(
                                    text = stringResource(R.string.settings_title),
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = scheme.onBackground,
                                )
                                Text(
                                    text = stringResource(R.string.settings_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    item {
                        OutlinedTextField(
                            value = state.settingsSearch,
                            onValueChange = { viewModel.onEvent(SettingsUiEvent.SearchChanged(it)) },
                            placeholder = { Text(stringResource(R.string.settings_search_hint)) },
                            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                            singleLine = true,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_search_input"),
                        )
                    }

                    if (matches(providersTitle, providersSub, "gemini", "byok", "kilo", "api", "gguf")) {
                        item {
                            FeaturedProvidersCard(
                                settings = settings,
                                firebaseBuildEnabled = state.firebaseBuildEnabled,
                                onClick = onOpenProviders,
                            )
                        }
                    }

                    if (matches(webVoiceTitle, webVoiceSub, localTitle, localSub, "model", "offline", "web")) {
                        item {
                            CollapsibleGroupCard(
                                icon = Icons.Outlined.AutoAwesome,
                                iconTint = ViviViolet,
                                title = stringResource(R.string.chat_search_depth),
                                expanded = aiGroupExpanded,
                                onToggle = { aiGroupExpanded = !aiGroupExpanded },
                            ) {
                                SettingsRowItem(
                                    icon = Icons.Outlined.Hub,
                                    tint = ViviIndigo,
                                    title = providersTitle,
                                    subtitle = settings.activeModelId,
                                    testTag = "settings_row_models",
                                    onClick = onOpenProviders,
                                )
                                HorizontalDivider(color = glass.glassBorder.copy(alpha = 0.4f))
                                SettingsRowItem(
                                    icon = Icons.Outlined.Public,
                                    tint = ViviCyan,
                                    title = webVoiceTitle,
                                    subtitle = "${settings.searchDepth.name} · ${webVoiceSub}",
                                    testTag = "settings_row_web_voice",
                                    onClick = onOpenWebVoice,
                                )
                                HorizontalDivider(color = glass.glassBorder.copy(alpha = 0.4f))
                                SettingsRowItem(
                                    icon = Icons.Outlined.Memory,
                                    tint = ViviViolet,
                                    title = localTitle,
                                    subtitle = localSub,
                                    testTag = "settings_row_local_models",
                                    onClick = onOpenLocalModels,
                                )
                                HorizontalDivider(color = glass.glassBorder.copy(alpha = 0.4f))
                                SettingsRowItem(
                                    icon = Icons.Outlined.SmartToy,
                                    tint = ViviCyan,
                                    title = agentTitle,
                                    subtitle = agentSub,
                                    testTag = "settings_row_agent_behavior",
                                    onClick = onOpenAgentBehavior,
                                )
                            }
                        }
                    }

                    if (matches(memoryTitle, memorySub, webVoiceTitle, statsTitle, "voice", "tts", "memory")) {
                        item {
                            CollapsibleGroupCard(
                                icon = Icons.Outlined.PersonOutline,
                                iconTint = ViviCyan,
                                title = memoryTitle,
                                expanded = personalGroupExpanded,
                                onToggle = { personalGroupExpanded = !personalGroupExpanded },
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 60.dp)
                                        .clickable(onClick = onOpenMemory)
                                        .padding(horizontal = 14.dp, vertical = 10.dp)
                                        .testTag("settings_row_memory"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    IconBadge(Icons.Outlined.Psychology, ViviCyan)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = memoryTitle,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            text = memorySub,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = scheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Switch(
                                        checked = settings.memoryEnabled,
                                        onCheckedChange = {
                                            viewModel.onEvent(SettingsUiEvent.SetMemoryEnabled(it))
                                        },
                                    )
                                }
                                HorizontalDivider(color = glass.glassBorder.copy(alpha = 0.4f))
                                SettingsRowItem(
                                    icon = Icons.Outlined.GraphicEq,
                                    tint = Color(0xFFEC4899),
                                    title = stringResource(R.string.voice_card_title),
                                    subtitle = "${settings.voiceEngine.name} · ${String.format("%.1fx", settings.ttsRate)}",
                                    testTag = "settings_row_voice",
                                    onClick = onOpenWebVoice,
                                )
                                HorizontalDivider(color = glass.glassBorder.copy(alpha = 0.4f))
                                SettingsRowItem(
                                    icon = Icons.Outlined.BarChart,
                                    tint = ViviIndigo,
                                    title = statsTitle,
                                    subtitle = statsSub,
                                    testTag = "settings_row_stats",
                                    onClick = onOpenStats,
                                )
                                HorizontalDivider(color = glass.glassBorder.copy(alpha = 0.4f))
                                SettingsRowItem(
                                    icon = Icons.Outlined.Settings,
                                    tint = ViviViolet,
                                    title = remindersTitle,
                                    subtitle = remindersSub,
                                    testTag = "settings_row_reminders",
                                    onClick = onOpenReminders,
                                )
                            }
                        }
                    }

                    if (matches(appearanceTitle, appearanceSub, lockTitle, lockSub, "theme", "language", "dark")) {
                        item {
                            CollapsibleGroupCard(
                                icon = Icons.Outlined.Palette,
                                iconTint = ViviViolet,
                                title = appearanceTitle,
                                expanded = systemGroupExpanded,
                                onToggle = { systemGroupExpanded = !systemGroupExpanded },
                            ) {
                                SettingsRowItem(
                                    icon = Icons.Outlined.Palette,
                                    tint = ViviViolet,
                                    title = appearanceTitle,
                                    subtitle = "${settings.themeMode.name} · ${settings.appLanguage.name}",
                                    testTag = "settings_row_appearance",
                                    onClick = onOpenAppearance,
                                )
                                HorizontalDivider(color = glass.glassBorder.copy(alpha = 0.4f))
                                SettingsRowItem(
                                    icon = Icons.Outlined.Cloud,
                                    tint = ViviCyan,
                                    title = storageTitle,
                                    subtitle = storageSub,
                                    testTag = "settings_row_storage",
                                    onClick = onOpenStorage,
                                )
                                HorizontalDivider(color = glass.glassBorder.copy(alpha = 0.4f))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 60.dp)
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    IconBadge(Icons.Outlined.Fingerprint, glass.success)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = lockTitle,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            text = lockSub,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = scheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Switch(
                                        checked = settings.biometricLockEnabled,
                                        onCheckedChange = {
                                            viewModel.onEvent(SettingsUiEvent.SetBiometricLock(it))
                                        },
                                        modifier = Modifier.testTag("settings_biometric_switch"),
                                    )
                                }
                                AnimatedVisibility(visible = settings.biometricLockEnabled) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.settings_relock_title),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = scheme.onSurfaceVariant,
                                        )
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            listOf(0, 1, 5, 15).forEach { mins ->
                                                FilterChip(
                                                    selected = settings.biometricRelockMinutes == mins,
                                                    onClick = { viewModel.onEvent(SettingsUiEvent.SetBiometricRelockMinutes(mins)) },
                                                    label = {
                                                        Text(
                                                            if (mins == 0) stringResource(R.string.settings_relock_immediately)
                                                            else stringResource(R.string.settings_relock_minutes, mins),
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
                    }
                }
            }
        }
    }
}

@Composable
private fun FeaturedProvidersCard(
    settings: AppSettingsState,
    firebaseBuildEnabled: Boolean,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val glass = LocalViviGlass.current
    val hasByok = settings.geminiByokKey.isNotBlank()
    val maskedKey = if (hasByok) settings.geminiByokKey.take(4) + "••••" else stringResource(R.string.model_gemini_byok_missing)

    ViviGlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_featured_providers_card"),
        shape = RoundedCornerShape(24.dp),
        onClick = onClick,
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
                        .size(44.dp)
                        .background(ViviIndigo.copy(alpha = 0.25f), RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Cloud,
                        contentDescription = null,
                        tint = ViviViolet,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_item_providers),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = if (firebaseBuildEnabled) {
                            stringResource(R.string.settings_item_providers_sub)
                        } else {
                            stringResource(R.string.settings_item_providers_sub).removePrefix("Gemini Free, ")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(Icons.Outlined.ChevronRight, contentDescription = null)
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (firebaseBuildEnabled) {
                    PathwayStatusChip(
                        label = "Gemini Free",
                        sub = if (settings.firebaseFreeEnabled) "Ready" else "Off",
                        icon = Icons.Outlined.AutoAwesome,
                        highlighted = settings.activeProvider == AiProviderKind.GEMINI_FREE_FIREBASE,
                        accent = ViviCyan,
                    )
                }
                PathwayStatusChip(
                    label = "Gemini BYOK",
                    sub = maskedKey,
                    icon = Icons.Outlined.VerifiedUser,
                    highlighted = hasByok,
                    accent = glass.success,
                )
                PathwayStatusChip(
                    label = "Kilo Free",
                    sub = if (settings.kiloGatewayEnabled) "Auto" else "Off",
                    icon = Icons.Outlined.SmartToy,
                    highlighted = settings.activeProvider == AiProviderKind.KILO_GATEWAY,
                    accent = ViviIndigo,
                )
                PathwayStatusChip(
                    label = "Offline GGUF",
                    sub = "llama.cpp",
                    icon = Icons.Outlined.Memory,
                    highlighted = settings.activeProvider == AiProviderKind.LOCAL_GGUF,
                    accent = ViviViolet,
                )
            }
        }
    }
}

@Composable
private fun PathwayStatusChip(
    label: String,
    sub: String,
    icon: ImageVector,
    highlighted: Boolean,
    accent: Color,
) {
    val glass = LocalViviGlass.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (highlighted) accent.copy(alpha = 0.14f) else glass.glassSurfaceElevated,
        border = BorderStroke(1.dp, if (highlighted) accent.copy(alpha = 0.65f) else glass.glassBorder),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
                Text(
                    text = sub,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun CollapsibleGroupCard(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable () -> Unit,
) {
    ViviGlassCard(shape = RoundedCornerShape(24.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .clickable(onClick = onToggle)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                contentDescription = null,
            )
        }
        AnimatedVisibility(visible = expanded) {
            Column { content() }
        }
    }
}

@Composable
private fun SettingsRowItem(
    icon: ImageVector,
    tint: Color,
    title: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        IconBadge(icon, tint)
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
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun IconBadge(icon: ImageVector, tint: Color) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .background(tint.copy(alpha = 0.16f), RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
    }
}
