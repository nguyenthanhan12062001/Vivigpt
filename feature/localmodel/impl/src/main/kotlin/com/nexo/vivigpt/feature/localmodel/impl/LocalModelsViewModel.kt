package com.nexo.vivigpt.feature.localmodel.impl

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.nexo.vivigpt.core.data.LocalModelRepository
import com.nexo.vivigpt.core.model.LocalEngineSettings
import com.nexo.vivigpt.core.model.LocalModelSpec
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LocalModelsUiState(
    val models: List<LocalModelSpec> = emptyList(),
    val engineSettings: LocalEngineSettings = LocalEngineSettings(),
    val searchQuery: String = "",
    val paramsExpanded: Boolean = false,
) {
    val filteredModels: List<LocalModelSpec>
        get() {
            val q = searchQuery.trim()
            if (q.isEmpty()) return models
            return models.filter {
                it.name.contains(q, ignoreCase = true) ||
                    it.quantId.contains(q, ignoreCase = true)
            }
        }
}

sealed interface LocalModelsUiEvent {
    data class SearchQueryChanged(val query: String) : LocalModelsUiEvent
    data class ImportGguf(val name: String, val path: String, val sizeBytes: Long) : LocalModelsUiEvent
    data class ToggleDownload(val modelId: String) : LocalModelsUiEvent
    data class RemoveModel(val modelId: String) : LocalModelsUiEvent
    data class ToggleParamsExpanded(val expanded: Boolean) : LocalModelsUiEvent
    data class UpdateEngineSettings(val settings: LocalEngineSettings) : LocalModelsUiEvent
}

sealed interface LocalModelsEffect {
    data class ModelImported(val name: String) : LocalModelsEffect
}

class LocalModelsViewModel(
    private val localModelRepository: LocalModelRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(LocalModelsUiState())
    val uiState: StateFlow<LocalModelsUiState> = _uiState.asStateFlow()

    private val _effects = Channel<LocalModelsEffect>(Channel.BUFFERED)
    val effects: Flow<LocalModelsEffect> = _effects.receiveAsFlow()

    init {
        viewModelScope.launch {
            combine(
                localModelRepository.models,
                localModelRepository.engineSettings,
            ) { models, engine ->
                models to engine
            }.collect { (models, engine) ->
                _uiState.update { it.copy(models = models, engineSettings = engine) }
            }
        }
    }

    fun onEvent(event: LocalModelsUiEvent) {
        when (event) {
            is LocalModelsUiEvent.SearchQueryChanged -> {
                _uiState.update { it.copy(searchQuery = event.query) }
            }
            is LocalModelsUiEvent.ImportGguf -> viewModelScope.launch {
                localModelRepository.importGgufModel(event.name, event.path, event.sizeBytes)
                _effects.send(LocalModelsEffect.ModelImported(event.name))
            }
            is LocalModelsUiEvent.ToggleDownload -> viewModelScope.launch {
                localModelRepository.requestDownloadToggle(event.modelId)
            }
            is LocalModelsUiEvent.RemoveModel -> viewModelScope.launch {
                localModelRepository.removeModel(event.modelId)
            }
            is LocalModelsUiEvent.ToggleParamsExpanded -> {
                _uiState.update { it.copy(paramsExpanded = event.expanded) }
            }
            is LocalModelsUiEvent.UpdateEngineSettings -> viewModelScope.launch {
                localModelRepository.updateEngineSettings(event.settings)
            }
        }
    }

    companion object {
        fun factory(
            localModelRepository: LocalModelRepository,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return LocalModelsViewModel(localModelRepository) as T
            }
        }
    }
}
