package com.nexo.vivigpt.feature.settings.impl

import com.nexo.vivigpt.core.model.AgentPermissionMode
import com.nexo.vivigpt.core.model.AgentSettingsAccess
import com.nexo.vivigpt.core.model.AiProviderKind
import com.nexo.vivigpt.core.model.AppLanguage
import com.nexo.vivigpt.core.model.AppSettingsState
import com.nexo.vivigpt.core.model.CatalogModelInfo
import com.nexo.vivigpt.core.model.DefaultModelCatalog
import com.nexo.vivigpt.core.model.FallbackPolicy
import com.nexo.vivigpt.core.model.FallbackTarget
import com.nexo.vivigpt.core.model.GeminiDiscoveredModel
import com.nexo.vivigpt.core.model.GeminiVerificationReport
import com.nexo.vivigpt.core.model.MemoryCategory
import com.nexo.vivigpt.core.model.MemoryEntry
import com.nexo.vivigpt.core.model.ProviderUsageMetric
import com.nexo.vivigpt.core.model.ReminderRecord
import com.nexo.vivigpt.core.model.StatsPeriod
import com.nexo.vivigpt.core.model.SteeringMode
import com.nexo.vivigpt.core.model.ThemeMode

data class SettingsUiState(
    val settings: AppSettingsState = AppSettingsState(),
    val memories: List<MemoryEntry> = emptyList(),
    val usageMetrics: List<ProviderUsageMetric> = emptyList(),
    val firebaseBuildEnabled: Boolean = true,
    val settingsSearch: String = "",
    val isVerifyingByok: Boolean = false,
    val byokStatusMessage: String? = null,
    val byokStatusIsError: Boolean = false,
    val byokVerificationReport: GeminiVerificationReport? = null,
    val discoveredGeminiModels: List<GeminiDiscoveredModel> = emptyList(),
    val isPingingByok: Boolean = false,
    val byokPingResult: String? = null,
    val byokPingIsError: Boolean = false,
    val statsPeriod: StatsPeriod = StatsPeriod.ALL,
    val isFetchingEndpointModels: Boolean = false,
    val fetchedEndpointModels: List<String> = emptyList(),
    val endpointCatalogError: String? = null,
    val kiloCatalogModels: List<CatalogModelInfo> = DefaultModelCatalog.kiloBuiltInFreeCatalog,
    val fallbackPolicy: FallbackPolicy = FallbackPolicy(),
    val isRefreshingKiloCatalog: Boolean = false,
)

sealed interface SettingsUiEvent {
    data class SearchChanged(val query: String) : SettingsUiEvent
    data class SetThemeMode(val mode: ThemeMode) : SettingsUiEvent
    data class SetDynamicColor(val enabled: Boolean) : SettingsUiEvent
    data class SetGlassEnabled(val enabled: Boolean) : SettingsUiEvent
    data class SetLanguage(val language: AppLanguage) : SettingsUiEvent
    data class SetFirebaseFreeEnabled(val enabled: Boolean) : SettingsUiEvent
    data class SetGeminiByokEnabled(val enabled: Boolean) : SettingsUiEvent
    data class SaveGeminiByokKey(val key: String) : SettingsUiEvent
    data class VerifyGeminiByokKey(val key: String) : SettingsUiEvent
    data class PingGeminiByok(val key: String, val modelId: String) : SettingsUiEvent
    data class SetGeminiByokModel(val modelId: String) : SettingsUiEvent
    data class SetGeminiSearchGrounding(val enabled: Boolean) : SettingsUiEvent
    data class SetShowDeveloperMetrics(val enabled: Boolean) : SettingsUiEvent
    data class SetKiloGatewayEnabled(val enabled: Boolean) : SettingsUiEvent
    data object RefreshKiloCatalog : SettingsUiEvent
    data class SelectActiveModel(val provider: AiProviderKind, val modelId: String) : SettingsUiEvent
    data class AddFallbackTarget(val target: FallbackTarget) : SettingsUiEvent
    data class RemoveFallbackTarget(val index: Int) : SettingsUiEvent
    data object ClearFallbackTargets : SettingsUiEvent
    data class FetchEndpointModels(
        val baseUrl: String,
        val apiKey: String,
        val isAnthropic: Boolean,
    ) : SettingsUiEvent
    data object ClearFetchedEndpointModels : SettingsUiEvent
    data class AddCustomEndpoint(
        val name: String,
        val baseUrl: String,
        val apiKey: String,
        val modelId: String,
        val isAnthropic: Boolean,
    ) : SettingsUiEvent
    data class RemoveCustomEndpoint(val id: String) : SettingsUiEvent
    data class SetMemoryEnabled(val enabled: Boolean) : SettingsUiEvent
    data class AddMemory(val content: String, val category: MemoryCategory) : SettingsUiEvent
    data class TogglePinMemory(val id: String) : SettingsUiEvent
    data class DeleteMemory(val id: String) : SettingsUiEvent
    data object ConsolidateMemories : SettingsUiEvent
    data object RestoreConsolidatedMemories : SettingsUiEvent
    data class ImportMemoriesJson(val rawJson: String, val onResult: (Result<Int>) -> Unit) : SettingsUiEvent
    data class SetBiometricLock(val enabled: Boolean) : SettingsUiEvent
    data class SetBiometricRelockMinutes(val minutes: Int) : SettingsUiEvent
    data class SelectStatsPeriod(val period: StatsPeriod) : SettingsUiEvent
    data class SetAgentPermissionMode(val mode: AgentPermissionMode) : SettingsUiEvent
    data class SetAgentSettingsAccess(val access: AgentSettingsAccess) : SettingsUiEvent
    data class SetAgentMaxContextTokens(val tokens: Int) : SettingsUiEvent
    data class SetAgentMaxIterations(val iterations: Int) : SettingsUiEvent
    data class SetAgentStallTimeoutSeconds(val seconds: Int) : SettingsUiEvent
    data class SetSteeringMode(val mode: SteeringMode) : SettingsUiEvent
    data class SetAgentDeferTools(val enabled: Boolean) : SettingsUiEvent
    data class SetAgentRunTipsEnabled(val enabled: Boolean) : SettingsUiEvent
    data class SetAgentAutoContinueQuestions(val enabled: Boolean) : SettingsUiEvent
    data class SetAgentLiveUpdatesEnabled(val enabled: Boolean) : SettingsUiEvent
    data class SetAgentResumePrompt(val prompt: String) : SettingsUiEvent
    data class SaveReminders(val reminders: List<ReminderRecord>) : SettingsUiEvent
}

sealed interface SettingsEffect {
    data class Toast(val message: String) : SettingsEffect
    data class ApplyLocale(val tag: String) : SettingsEffect
}
