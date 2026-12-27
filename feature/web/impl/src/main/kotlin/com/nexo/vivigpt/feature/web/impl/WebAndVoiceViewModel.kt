package com.nexo.vivigpt.feature.web.impl

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.nexo.vivigpt.core.data.SettingsRepository
import com.nexo.vivigpt.core.model.AppSettingsState
import com.nexo.vivigpt.core.model.SearchDepth
import com.nexo.vivigpt.core.model.VoiceEngine
import com.nexo.vivigpt.feature.web.api.WebGroundingBridge
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class WebVoiceUiState(
    val settings: AppSettingsState = AppSettingsState(),
    val verifyStatus: String? = null,
    val verifyingKey: Boolean = false,
)

sealed interface WebVoiceUiEvent {
    data class SetSearchDepth(val depth: SearchDepth) : WebVoiceUiEvent
    data class SetKeylessMultiEngine(val enabled: Boolean) : WebVoiceUiEvent
    data class SetAllowOfflineWebSearch(val enabled: Boolean) : WebVoiceUiEvent
    data class SetSearchProvider(val providerId: String) : WebVoiceUiEvent
    data class SaveSearchApiKey(val providerId: String, val key: String) : WebVoiceUiEvent
    data class VerifySearchApiKey(val providerId: String, val key: String) : WebVoiceUiEvent
    data object ClearWebCache : WebVoiceUiEvent
    data class SetVoiceEngine(val engine: VoiceEngine) : WebVoiceUiEvent
    data class SaveGroqKey(val key: String) : WebVoiceUiEvent
    data class SetTtsRate(val rate: Float) : WebVoiceUiEvent
}

class WebAndVoiceViewModel(
    private val settingsRepository: SettingsRepository,
    private val webGroundingBridge: WebGroundingBridge? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow(WebVoiceUiState())
    val uiState: StateFlow<WebVoiceUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            settingsRepository.settings.collect { current ->
                _uiState.update { it.copy(settings = current) }
            }
        }
    }

    fun onEvent(event: WebVoiceUiEvent) {
        viewModelScope.launch {
            when (event) {
                is WebVoiceUiEvent.SetSearchDepth -> settingsRepository.setSearchDepth(event.depth)
                is WebVoiceUiEvent.SetKeylessMultiEngine -> settingsRepository.setKeylessMultiEngineSearch(event.enabled)
                is WebVoiceUiEvent.SetAllowOfflineWebSearch -> {
                    settingsRepository.setAllowWebSearchOnOfflineModels(event.enabled)
                }
                is WebVoiceUiEvent.SetSearchProvider -> {
                    _uiState.update { it.copy(verifyStatus = null) }
                    settingsRepository.setSearchProvider(event.providerId)
                }
                is WebVoiceUiEvent.SaveSearchApiKey -> {
                    settingsRepository.setSearchApiKeyForProvider(event.providerId, event.key.trim())
                }
                is WebVoiceUiEvent.VerifySearchApiKey -> {
                    val bridge = webGroundingBridge ?: return@launch
                    _uiState.update { it.copy(verifyingKey = true, verifyStatus = null) }
                    val res = bridge.verifySearchKey(event.providerId, event.key.trim())
                    _uiState.update {
                        it.copy(
                            verifyingKey = false,
                            verifyStatus = res.getOrElse { err -> "Failed: ${err.message}" },
                        )
                    }
                }
                WebVoiceUiEvent.ClearWebCache -> {
                    webGroundingBridge?.clearCache()
                    _uiState.update { it.copy(verifyStatus = "Cache cleared") }
                }
                is WebVoiceUiEvent.SetVoiceEngine -> settingsRepository.setVoiceEngine(event.engine)
                is WebVoiceUiEvent.SaveGroqKey -> settingsRepository.setGroqApiKey(event.key.trim())
                is WebVoiceUiEvent.SetTtsRate -> settingsRepository.setTtsRate(event.rate)
            }
        }
    }

    companion object {
        fun factory(
            settingsRepository: SettingsRepository,
            webGroundingBridge: WebGroundingBridge? = null,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return WebAndVoiceViewModel(settingsRepository, webGroundingBridge) as T
            }
        }
    }
}
