package com.nexo.vivigpt.feature.settings.impl

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.nexo.vivigpt.core.data.MemoryRepository
import com.nexo.vivigpt.core.data.SettingsRepository
import com.nexo.vivigpt.core.data.UsageRepository
import com.nexo.vivigpt.core.llm.AiGateway
import com.nexo.vivigpt.core.model.AppLanguage
import com.nexo.vivigpt.core.model.AppSettingsState
import com.nexo.vivigpt.core.model.CustomOpenAiEndpoint
import com.nexo.vivigpt.core.model.MemoryCategory
import com.nexo.vivigpt.core.model.MemoryEntry
import com.nexo.vivigpt.core.model.ProviderUsageMetric
import com.nexo.vivigpt.core.model.StatsPeriod
import com.nexo.vivigpt.core.model.ThemeMode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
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
    val statsPeriod: StatsPeriod = StatsPeriod.ALL,
    val isFetchingEndpointModels: Boolean = false,
    val fetchedEndpointModels: List<String> = emptyList(),
    val endpointCatalogError: String? = null,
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
    data class SetGeminiByokModel(val modelId: String) : SettingsUiEvent
    data class SetKiloGatewayEnabled(val enabled: Boolean) : SettingsUiEvent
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
    data class SetBiometricLock(val enabled: Boolean) : SettingsUiEvent
    data class SelectStatsPeriod(val period: StatsPeriod) : SettingsUiEvent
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
            is SettingsUiEvent.SaveGeminiByokKey -> viewModelScope.launch {
                settingsRepository.setGeminiByokKey(event.key.trim())
                _uiState.update { it.copy(byokStatusMessage = null, byokStatusIsError = false) }
            }
            is SettingsUiEvent.VerifyGeminiByokKey -> verifyKey(event.key.trim())
            is SettingsUiEvent.SetGeminiByokModel -> viewModelScope.launch {
                settingsRepository.setGeminiByokModelId(event.modelId)
            }
            is SettingsUiEvent.SetKiloGatewayEnabled -> viewModelScope.launch {
                settingsRepository.setKiloGatewayEnabled(event.enabled)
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
            is SettingsUiEvent.SetBiometricLock -> viewModelScope.launch {
                settingsRepository.setBiometricLockEnabled(event.enabled)
            }
            is SettingsUiEvent.SelectStatsPeriod -> {
                _statsPeriod.value = event.period
                _uiState.update { it.copy(statsPeriod = event.period) }
            }
        }
    }

    private fun fetchEndpointModels(baseUrl: String, apiKey: String, isAnthropic: Boolean) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isFetchingEndpointModels = true,
                    endpointCatalogError = null,
                )
            }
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
                it.copy(byokStatusIsError = true, byokStatusMessage = "API key is empty")
            }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isVerifyingByok = true, byokStatusMessage = null) }
            settingsRepository.setGeminiByokKey(key)
            val result = aiGateway.verifyGeminiByokKey(key)
            result.onSuccess { modelCount ->
                _uiState.update {
                    it.copy(
                        isVerifyingByok = false,
                        byokStatusIsError = false,
                        byokStatusMessage = "OK ($modelCount models)",
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isVerifyingByok = false,
                        byokStatusIsError = true,
                        byokStatusMessage = err.message ?: "Verification error",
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
