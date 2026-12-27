package com.nexo.vivigpt.feature.settings.impl

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.nexo.vivigpt.core.common.MemoryExportCodec
import com.nexo.vivigpt.core.common.SettingsJsonCodecs
import com.nexo.vivigpt.core.data.MemoryRepository
import com.nexo.vivigpt.core.data.SettingsRepository
import com.nexo.vivigpt.core.data.UsageRepository
import com.nexo.vivigpt.core.llm.AiGateway
import com.nexo.vivigpt.core.model.AgentPermissionMode
import com.nexo.vivigpt.core.model.AgentSettingsAccess
import com.nexo.vivigpt.core.model.AiProviderKind
import com.nexo.vivigpt.core.model.AppLanguage
import com.nexo.vivigpt.core.model.AppSettingsState
import com.nexo.vivigpt.core.model.CatalogModelInfo
import com.nexo.vivigpt.core.model.CustomOpenAiEndpoint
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
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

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

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModel(
    private val firebaseBuildEnabled: Boolean,
    private val settingsRepository: SettingsRepository,
    private val memoryRepository: MemoryRepository,
    private val usageRepository: UsageRepository,
    private val aiGateway: AiGateway,
) : ViewModel() {

    private val _statsPeriod = MutableStateFlow(StatsPeriod.ALL)
    private val _uiState = MutableStateFlow(SettingsUiState(firebaseBuildEnabled = firebaseBuildEnabled))
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    private val _effects = Channel<SettingsEffect>(Channel.BUFFERED)
    val effects: Flow<SettingsEffect> = _effects.receiveAsFlow()
    private var saveByokKeyJob: Job? = null

    init {
        viewModelScope.launch {
            val periodUsageFlow = _statsPeriod.flatMapLatest { period ->
                usageRepository.observeMetricsForPeriod(period)
            }
            combine(
                settingsRepository.settings,
                memoryRepository.memories,
                periodUsageFlow,
            ) { s, m, u ->
                Triple(s, m, u)
            }.collect { (settings, memories, metrics) ->
                _uiState.update {
                    it.copy(
                        settings = settings,
                        memories = memories,
                        usageMetrics = metrics,
                        statsPeriod = _statsPeriod.value,
                        kiloCatalogModels = SettingsJsonCodecs.decodeKiloCatalog(settings.kiloCatalogJson),
                        discoveredGeminiModels = SettingsJsonCodecs.decodeGeminiDiscoveredModels(settings.geminiDiscoveredModelsJson),
                        fallbackPolicy = SettingsJsonCodecs.decodeFallbackPolicy(settings.fallbackPolicyJson),
                    )
                }
            }
        }
    }

    fun onEvent(event: SettingsUiEvent) {
        when (event) {
            is SettingsUiEvent.SearchChanged -> _uiState.update { it.copy(settingsSearch = event.query) }
            is SettingsUiEvent.SetThemeMode -> viewModelScope.launch { settingsRepository.setThemeMode(event.mode) }
            is SettingsUiEvent.SetDynamicColor -> viewModelScope.launch { settingsRepository.setDynamicColor(event.enabled) }
            is SettingsUiEvent.SetGlassEnabled -> viewModelScope.launch { settingsRepository.setGlassEnabled(event.enabled) }
            is SettingsUiEvent.SetLanguage -> viewModelScope.launch {
                settingsRepository.setAppLanguage(event.language)
                _effects.send(SettingsEffect.ApplyLocale(event.language.tag))
            }
            is SettingsUiEvent.SetFirebaseFreeEnabled -> viewModelScope.launch {
                settingsRepository.setFirebaseFreeEnabled(event.enabled)
            }
            is SettingsUiEvent.SetGeminiByokEnabled -> viewModelScope.launch {
                settingsRepository.setGeminiByokEnabled(event.enabled)
            }
            is SettingsUiEvent.SaveGeminiByokKey -> {
                saveByokKeyJob?.cancel()
                saveByokKeyJob = viewModelScope.launch {
                    delay(350L)
                    settingsRepository.setGeminiByokKey(event.key.trim())
                }
                _uiState.update { it.copy(byokStatusMessage = null, byokStatusIsError = false) }
            }
            is SettingsUiEvent.VerifyGeminiByokKey -> verifyKey(event.key.trim())
            is SettingsUiEvent.PingGeminiByok -> pingByok(event.key.trim(), event.modelId.trim())
            is SettingsUiEvent.SetGeminiByokModel -> viewModelScope.launch {
                val clean = event.modelId.trim().removePrefix("models/")
                if (clean.isEmpty()) return@launch
                settingsRepository.setGeminiByokModelId(clean)
                val cur = _uiState.value.settings
                if (cur.activeProvider == AiProviderKind.GEMINI_BYOK ||
                    (!firebaseBuildEnabled && cur.geminiByokKey.isNotBlank())
                ) {
                    settingsRepository.setActiveModel(AiProviderKind.GEMINI_BYOK, clean)
                }
            }
            is SettingsUiEvent.SetGeminiSearchGrounding -> viewModelScope.launch {
                settingsRepository.setGeminiSearchGroundingEnabled(event.enabled)
            }
            is SettingsUiEvent.SetShowDeveloperMetrics -> viewModelScope.launch {
                settingsRepository.setShowDeveloperMetrics(event.enabled)
            }
            is SettingsUiEvent.SetKiloGatewayEnabled -> viewModelScope.launch {
                settingsRepository.setKiloGatewayEnabled(event.enabled)
            }
            SettingsUiEvent.RefreshKiloCatalog -> refreshKiloCatalog()
            is SettingsUiEvent.SelectActiveModel -> viewModelScope.launch {
                settingsRepository.setActiveModel(event.provider, event.modelId)
                _effects.send(SettingsEffect.Toast("${event.modelId} selected"))
            }
            is SettingsUiEvent.AddFallbackTarget -> viewModelScope.launch {
                val current = _uiState.value.fallbackPolicy
                val deduped = current.targets.filterNot {
                    it.provider == event.target.provider && it.modelId == event.target.modelId
                } + event.target
                val next = current.copy(targets = deduped.take(current.maxFallbacks))
                settingsRepository.setFallbackPolicyJson(SettingsJsonCodecs.encodeFallbackPolicy(next))
            }
            is SettingsUiEvent.RemoveFallbackTarget -> viewModelScope.launch {
                val current = _uiState.value.fallbackPolicy
                val nextList = current.targets.toMutableList()
                if (event.index in nextList.indices) nextList.removeAt(event.index)
                settingsRepository.setFallbackPolicyJson(
                    SettingsJsonCodecs.encodeFallbackPolicy(current.copy(targets = nextList)),
                )
            }
            SettingsUiEvent.ClearFallbackTargets -> viewModelScope.launch {
                val current = _uiState.value.fallbackPolicy
                settingsRepository.setFallbackPolicyJson(
                    SettingsJsonCodecs.encodeFallbackPolicy(current.copy(targets = emptyList())),
                )
            }
            is SettingsUiEvent.FetchEndpointModels -> fetchEndpointModels(
                baseUrl = event.baseUrl,
                apiKey = event.apiKey,
                isAnthropic = event.isAnthropic,
            )
            is SettingsUiEvent.ClearFetchedEndpointModels -> _uiState.update {
                it.copy(fetchedEndpointModels = emptyList(), endpointCatalogError = null)
            }
            is SettingsUiEvent.AddCustomEndpoint -> viewModelScope.launch {
                val entry = CustomOpenAiEndpoint(
                    id = UUID.randomUUID().toString(),
                    name = event.name.trim(),
                    baseUrl = event.baseUrl.trim(),
                    apiKey = event.apiKey.trim(),
                    modelId = event.modelId.trim(),
                    isAnthropic = event.isAnthropic,
                )
                settingsRepository.addCustomEndpoint(entry)
            }
            is SettingsUiEvent.RemoveCustomEndpoint -> viewModelScope.launch {
                settingsRepository.removeCustomEndpoint(event.id)
            }
            is SettingsUiEvent.SetMemoryEnabled -> viewModelScope.launch {
                settingsRepository.setMemoryEnabled(event.enabled)
            }
            is SettingsUiEvent.AddMemory -> viewModelScope.launch {
                val clean = event.content.trim()
                if (clean.isNotEmpty()) {
                    memoryRepository.addMemory(clean, event.category)
                }
            }
            is SettingsUiEvent.TogglePinMemory -> viewModelScope.launch { memoryRepository.togglePin(event.id) }
            is SettingsUiEvent.DeleteMemory -> viewModelScope.launch { memoryRepository.deleteMemory(event.id) }
            SettingsUiEvent.ConsolidateMemories -> viewModelScope.launch {
                val count = memoryRepository.consolidateMemories()
                _effects.send(SettingsEffect.Toast("Consolidated $count memories"))
            }
            SettingsUiEvent.RestoreConsolidatedMemories -> viewModelScope.launch {
                val count = memoryRepository.restoreConsolidatedMemories()
                _effects.send(SettingsEffect.Toast("Restored $count memories"))
            }
            is SettingsUiEvent.ImportMemoriesJson -> viewModelScope.launch {
                val decoded = MemoryExportCodec.decode(event.rawJson)
                decoded.fold(
                    onSuccess = { entries ->
                        val existing = memoryRepository.memories.value.map { it.content.lowercase() }.toSet()
                        var added = 0
                        entries.forEach { entry ->
                            if (entry.content.lowercase() !in existing) {
                                memoryRepository.addMemory(entry.content, entry.category)
                                added++
                            }
                        }
                        event.onResult(Result.success(added))
                    },
                    onFailure = { err -> event.onResult(Result.failure(err)) },
                )
            }
            is SettingsUiEvent.SetBiometricLock -> viewModelScope.launch {
                settingsRepository.setBiometricLockEnabled(event.enabled)
            }
            is SettingsUiEvent.SetBiometricRelockMinutes -> viewModelScope.launch {
                settingsRepository.setBiometricRelockMinutes(event.minutes)
            }
            is SettingsUiEvent.SelectStatsPeriod -> {
                _statsPeriod.value = event.period
                _uiState.update { it.copy(statsPeriod = event.period) }
            }
            is SettingsUiEvent.SetAgentPermissionMode -> viewModelScope.launch {
                settingsRepository.setAgentPermissionMode(event.mode)
            }
            is SettingsUiEvent.SetAgentSettingsAccess -> viewModelScope.launch {
                settingsRepository.setAgentSettingsAccess(event.access)
            }
            is SettingsUiEvent.SetAgentMaxContextTokens -> viewModelScope.launch {
                settingsRepository.setAgentMaxContextTokens(event.tokens)
            }
            is SettingsUiEvent.SetAgentMaxIterations -> viewModelScope.launch {
                settingsRepository.setAgentMaxIterations(event.iterations)
            }
            is SettingsUiEvent.SetAgentStallTimeoutSeconds -> viewModelScope.launch {
                settingsRepository.setAgentStallTimeoutSeconds(event.seconds)
            }
            is SettingsUiEvent.SetSteeringMode -> viewModelScope.launch {
                settingsRepository.setSteeringMode(event.mode)
            }
            is SettingsUiEvent.SetAgentDeferTools -> viewModelScope.launch {
                settingsRepository.setAgentDeferTools(event.enabled)
            }
            is SettingsUiEvent.SetAgentRunTipsEnabled -> viewModelScope.launch {
                settingsRepository.setAgentRunTipsEnabled(event.enabled)
            }
            is SettingsUiEvent.SetAgentAutoContinueQuestions -> viewModelScope.launch {
                settingsRepository.setAgentAutoContinueQuestions(event.enabled)
            }
            is SettingsUiEvent.SetAgentLiveUpdatesEnabled -> viewModelScope.launch {
                settingsRepository.setAgentLiveUpdatesEnabled(event.enabled)
            }
            is SettingsUiEvent.SetAgentResumePrompt -> viewModelScope.launch {
                settingsRepository.setAgentResumePrompt(event.prompt)
            }
            is SettingsUiEvent.SaveReminders -> viewModelScope.launch {
                settingsRepository.setRemindersJson(SettingsJsonCodecs.encodeReminders(event.reminders))
            }
        }
    }

    private fun refreshKiloCatalog() {
        if (_uiState.value.isRefreshingKiloCatalog) return
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshingKiloCatalog = true) }
            aiGateway.fetchKiloFreeCatalog().onSuccess { list ->
                settingsRepository.setKiloCatalogCache(SettingsJsonCodecs.encodeKiloCatalog(list), System.currentTimeMillis())
                _effects.send(SettingsEffect.Toast("${list.size} Kilo free models synced"))
            }.onFailure { err ->
                _effects.send(SettingsEffect.Toast(err.message ?: "Kilo catalog failed"))
            }
            aiGateway.fetchModelsDevCatalog().onSuccess { map ->
                settingsRepository.setModelsDevCache(SettingsJsonCodecs.encodeModelsDevMap(map), System.currentTimeMillis())
            }
            _uiState.update { it.copy(isRefreshingKiloCatalog = false) }
        }
    }

    private fun fetchEndpointModels(baseUrl: String, apiKey: String, isAnthropic: Boolean) {
        viewModelScope.launch {
            _uiState.update { it.copy(isFetchingEndpointModels = true, endpointCatalogError = null) }
            aiGateway.fetchEndpointModels(baseUrl, apiKey, isAnthropic)
                .onSuccess { models ->
                    _uiState.update {
                        it.copy(
                            isFetchingEndpointModels = false,
                            fetchedEndpointModels = models,
                            endpointCatalogError = if (models.isEmpty()) "No models returned" else null,
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isFetchingEndpointModels = false,
                            endpointCatalogError = err.message ?: "Failed to fetch models",
                        )
                    }
                }
        }
    }

    private fun verifyKey(key: String) {
        if (key.isEmpty()) {
            _uiState.update {
                it.copy(
                    byokStatusIsError = true,
                    byokStatusMessage = "API key is empty",
                    byokVerificationReport = null,
                )
            }
            return
        }
        saveByokKeyJob?.cancel()
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isVerifyingByok = true,
                    byokStatusMessage = null,
                    byokVerificationReport = null,
                )
            }
            settingsRepository.setGeminiByokKey(key)
            val curSettings = _uiState.value.settings
            if (!firebaseBuildEnabled && curSettings.activeProvider == AiProviderKind.GEMINI_FREE_FIREBASE) {
                settingsRepository.setActiveModel(AiProviderKind.GEMINI_BYOK, curSettings.geminiByokModelId)
            }
            val result = aiGateway.verifyGeminiByokDetailed(key, curSettings.geminiByokModelId)
            result.onSuccess { report ->
                if (report.discoveredModels.isNotEmpty()) {
                    settingsRepository.setGeminiDiscoveredModelsJson(
                        SettingsJsonCodecs.encodeGeminiDiscoveredModels(report.discoveredModels),
                    )
                }
                val hasValid = report.validKeyCount > 0
                val summary = if (hasValid) {
                    "${report.validKeyCount}/${report.totalKeyCount} keys OK · ${report.modelCount} models"
                } else {
                    report.keyResults.firstOrNull()?.message?.ifBlank { "All API keys failed" } ?: "Verification failed"
                }
                _uiState.update {
                    it.copy(
                        isVerifyingByok = false,
                        byokStatusIsError = !hasValid,
                        byokStatusMessage = summary,
                        byokVerificationReport = report,
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isVerifyingByok = false,
                        byokStatusIsError = true,
                        byokStatusMessage = err.message ?: "Verification error",
                        byokVerificationReport = null,
                    )
                }
            }
        }
    }

    private fun pingByok(key: String, modelId: String) {
        if (key.isEmpty()) {
            _uiState.update { it.copy(byokPingIsError = true, byokPingResult = "API key is empty") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isPingingByok = true, byokPingResult = null) }
            settingsRepository.setGeminiByokKey(key)
            aiGateway.pingGeminiByok(key, modelId)
                .onSuccess { info ->
                    _uiState.update {
                        it.copy(
                            isPingingByok = false,
                            byokPingIsError = false,
                            byokPingResult = info,
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isPingingByok = false,
                            byokPingIsError = true,
                            byokPingResult = err.message ?: "Ping failed",
                        )
                    }
                }
        }
    }

    companion object {
        fun factory(
            firebaseBuildEnabled: Boolean,
            settingsRepository: SettingsRepository,
            memoryRepository: MemoryRepository,
            usageRepository: UsageRepository,
            aiGateway: AiGateway,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return SettingsViewModel(
                    firebaseBuildEnabled = firebaseBuildEnabled,
                    settingsRepository = settingsRepository,
                    memoryRepository = memoryRepository,
                    usageRepository = usageRepository,
                    aiGateway = aiGateway,
                ) as T
            }
        }
    }
}
