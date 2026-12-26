package com.nexo.vivigpt.feature.web.impl

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.nexo.vivigpt.core.data.SettingsRepository
import com.nexo.vivigpt.core.model.AppSettingsState
import com.nexo.vivigpt.core.model.SearchDepth
import com.nexo.vivigpt.core.model.VoiceEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class WebVoiceUiState(
    val settings: AppSettingsState = AppSettingsState(),
)

sealed interface WebVoiceUiEvent {
    data class SetSearchDepth(val depth: SearchDepth) : WebVoiceUiEvent
    data class SetKeylessMultiEngine(val enabled: Boolean) : WebVoiceUiEvent
    data class SetAllowOfflineWebSearch(val enabled: Boolean) : WebVoiceUiEvent
    data class SetVoiceEngine(val engine: VoiceEngine) : WebVoiceUiEvent
    data class SaveGroqKey(val key: String) : WebVoiceUiEvent
    data class SetTtsRate(val rate: Float) : WebVoiceUiEvent
}

class WebAndVoiceViewModel(
    private val settingsRepository: SettingsRepository,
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
                is WebVoiceUiEvent.SetVoiceEngine -> settingsRepository.setVoiceEngine(event.engine)
                is WebVoiceUiEvent.SaveGroqKey -> settingsRepository.setGroqApiKey(event.key.trim())
                is WebVoiceUiEvent.SetTtsRate -> settingsRepository.setTtsRate(event.rate)
            }
        }
    }

    companion object {
        fun factory(
            settingsRepository: SettingsRepository,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return WebAndVoiceViewModel(settingsRepository) as T
            }
        }
    }
}
