package com.nexo.vivigpt.feature.settings.impl

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.components.ViviAmbientBackground
import com.nexo.vivigpt.core.designsystem.components.ViviGlassCard
import com.nexo.vivigpt.core.designsystem.components.ViviGlassIconButton
import com.nexo.vivigpt.core.designsystem.theme.LocalViviGlass
import com.nexo.vivigpt.core.designsystem.theme.ViviCyan
import com.nexo.vivigpt.core.designsystem.theme.ViviIndigo
import com.nexo.vivigpt.core.designsystem.theme.ViviViolet
import com.nexo.vivigpt.core.model.AgentPermissionMode
import com.nexo.vivigpt.core.model.AgentSettingsAccess
import com.nexo.vivigpt.core.model.SteeringMode

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AgentBehaviorScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val settings = state.settings
    val glass = LocalViviGlass.current
    val scheme = MaterialTheme.colorScheme
    var resumeDraft by remember(settings.agentResumePrompt) { mutableStateOf(settings.agentResumePrompt) }

    ViviAmbientBackground {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0),
            topBar = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    ViviGlassIconButton(onClick = onBack, modifier = Modifier.testTag("agent_behavior_back")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.nav_back),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Text(
                        text = stringResource(R.string.settings_item_agent_behavior),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
        ) { innerPadding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .navigationBarsPadding()
                    .widthIn(max = 640.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item {
                    ViviGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            SectionHeaderRow(
                                icon = Icons.Outlined.Security,
                                tint = ViviIndigo,
                                title = stringResource(R.string.agent_perm_title),
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                listOf(
                                    AgentPermissionMode.CONFIRM_ALL to R.string.agent_perm_confirm_all,
                                    AgentPermissionMode.CONFIRM_RISKY to R.string.agent_perm_confirm_risky,
                                    AgentPermissionMode.FULL_AUTO to R.string.agent_perm_full_auto,
                                ).forEach { (mode, labelRes) ->
                                    FilterChip(
                                        selected = settings.agentPermissionMode == mode,
                                        onClick = { viewModel.onEvent(SettingsUiEvent.SetAgentPermissionMode(mode)) },
                                        label = { Text(stringResource(labelRes)) },
                                        modifier = Modifier.testTag("agent_perm_${mode.name.lowercase()}"),
                                    )
                                }
                            }
                            HorizontalDivider(color = glass.glassBorder.copy(alpha = 0.4f))
                            Text(
                                text = stringResource(R.string.agent_settings_access_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(
                                    AgentSettingsAccess.OFF to R.string.agent_access_off,
                                    AgentSettingsAccess.ASK to R.string.agent_access_ask,
                                    AgentSettingsAccess.ALLOWED to R.string.agent_access_allowed,
                                ).forEach { (access, labelRes) ->
                                    FilterChip(
                                        selected = settings.agentSettingsAccess == access,
                                        onClick = { viewModel.onEvent(SettingsUiEvent.SetAgentSettingsAccess(access)) },
                                        label = { Text(stringResource(labelRes)) },
                                        modifier = Modifier.testTag("agent_access_${access.name.lowercase()}"),
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    ViviGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            SectionHeaderRow(
                                icon = Icons.Outlined.Tune,
                                tint = ViviCyan,
                                title = stringResource(R.string.agent_group_limits),
                            )
                            Text(
                                text = "${stringResource(R.string.agent_max_context)}: ${settings.agentMaxContextTokens / 1000}K",
                                style = MaterialTheme.typography.labelLarge,
                                color = scheme.onSurfaceVariant,
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(32_000, 64_000, 128_000, 200_000, 500_000).forEach { cap ->
                                    FilterChip(
                                        selected = settings.agentMaxContextTokens == cap,
                                        onClick = { viewModel.onEvent(SettingsUiEvent.SetAgentMaxContextTokens(cap)) },
                                        label = { Text("${cap / 1000}K") },
                                    )
                                }
                            }
                            HorizontalDivider(color = glass.glassBorder.copy(alpha = 0.4f))
                            Text(
                                text = "${stringResource(R.string.agent_max_iterations)}: " +
                                    if (settings.agentMaxIterations == 0) stringResource(R.string.agent_unlimited) else "${settings.agentMaxIterations}",
                                style = MaterialTheme.typography.labelLarge,
                                color = scheme.onSurfaceVariant,
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(4, 8, 12, 24, 0).forEach { rounds ->
                                    FilterChip(
                                        selected = settings.agentMaxIterations == rounds,
                                        onClick = { viewModel.onEvent(SettingsUiEvent.SetAgentMaxIterations(rounds)) },
                                        label = {
                                            Text(if (rounds == 0) stringResource(R.string.agent_unlimited) else "$rounds")
                                        },
                                    )
                                }
                            }
                            HorizontalDivider(color = glass.glassBorder.copy(alpha = 0.4f))
                            Text(
                                text = "${stringResource(R.string.agent_stall_timeout)}: ${settings.agentStallTimeoutSeconds}s",
                                style = MaterialTheme.typography.labelLarge,
                                color = scheme.onSurfaceVariant,
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(30, 60, 90, 120, 180).forEach { sec ->
                                    FilterChip(
                                        selected = settings.agentStallTimeoutSeconds == sec,
                                        onClick = { viewModel.onEvent(SettingsUiEvent.SetAgentStallTimeoutSeconds(sec)) },
                                        label = { Text("${sec}s") },
                                    )
                                }
                            }
                            HorizontalDivider(color = glass.glassBorder.copy(alpha = 0.4f))
                            Text(
                                text = "Steering Mode",
                                style = MaterialTheme.typography.labelLarge,
                                color = scheme.onSurfaceVariant,
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SteeringMode.entries.forEach { mode ->
                                    FilterChip(
                                        selected = settings.steeringMode == mode,
                                        onClick = { viewModel.onEvent(SettingsUiEvent.SetSteeringMode(mode)) },
                                        label = { Text(if (mode == SteeringMode.AFTER_TASK) "After task" else "Interrupt") },
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    ViviGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            SectionHeaderRow(
                                icon = Icons.Outlined.AutoAwesome,
                                tint = ViviViolet,
                                title = stringResource(R.string.agent_group_automation),
                            )
                            AgentSwitchRow(
                                title = stringResource(R.string.agent_defer_tools),
                                subtitle = stringResource(R.string.agent_defer_tools_sub),
                                checked = settings.agentDeferTools,
                                testTag = "agent_toggle_defer_tools",
                                onCheckedChange = { viewModel.onEvent(SettingsUiEvent.SetAgentDeferTools(it)) },
                            )
                            HorizontalDivider(color = glass.glassBorder.copy(alpha = 0.4f))
                            AgentSwitchRow(
                                title = stringResource(R.string.agent_run_tips),
                                subtitle = stringResource(R.string.agent_run_tips_sub),
                                checked = settings.agentRunTipsEnabled,
                                testTag = "agent_toggle_run_tips",
                                onCheckedChange = { viewModel.onEvent(SettingsUiEvent.SetAgentRunTipsEnabled(it)) },
                            )
                            HorizontalDivider(color = glass.glassBorder.copy(alpha = 0.4f))
                            AgentSwitchRow(
                                title = stringResource(R.string.agent_auto_continue),
                                subtitle = stringResource(R.string.agent_auto_continue_sub),
                                checked = settings.agentAutoContinueQuestions,
                                testTag = "agent_toggle_auto_continue",
                                onCheckedChange = { viewModel.onEvent(SettingsUiEvent.SetAgentAutoContinueQuestions(it)) },
                            )
                            HorizontalDivider(color = glass.glassBorder.copy(alpha = 0.4f))
                            AgentSwitchRow(
                                title = stringResource(R.string.agent_live_updates),
                                subtitle = stringResource(R.string.agent_live_updates_sub),
                                checked = settings.agentLiveUpdatesEnabled,
                                testTag = "agent_toggle_live_updates",
                                onCheckedChange = { viewModel.onEvent(SettingsUiEvent.SetAgentLiveUpdatesEnabled(it)) },
                            )
                            HorizontalDivider(color = glass.glassBorder.copy(alpha = 0.4f))
                            OutlinedTextField(
                                value = resumeDraft,
                                onValueChange = {
                                    resumeDraft = it
                                    viewModel.onEvent(SettingsUiEvent.SetAgentResumePrompt(it))
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("agent_resume_prompt_input"),
                                label = { Text(stringResource(R.string.agent_resume_prompt)) },
                                placeholder = { Text(stringResource(R.string.agent_resume_prompt_hint)) },
                                shape = RoundedCornerShape(16.dp),
                                minLines = 2,
                                maxLines = 4,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeaderRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    title: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun AgentSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag),
        )
    }
}
