package com.nexo.vivigpt.feature.localmodel.impl

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.nexo.vivigpt.core.data.LocalModelRepository
import com.nexo.vivigpt.core.model.GgufInspection
import com.nexo.vivigpt.core.model.HuggingFaceModelCandidate
import com.nexo.vivigpt.core.model.LocalEngineSettings
import com.nexo.vivigpt.core.model.LocalModelDownloadState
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
    val isSearchingHf: Boolean = false,
    val hfResults: List<HuggingFaceModelCandidate> = emptyList(),
    val hfSearched: Boolean = false,
    val hfError: String? = null,
) {
    val filteredModels: List<LocalModelSpec>
        get() {
            val q = searchQuery.trim()
            if (q.isEmpty()) return models
            return models.filter {
                it.name.contains(q, ignoreCase = true) ||
                    it.quantId.contains(q, ignoreCase = true) ||
                    it.architecture.contains(q, ignoreCase = true)
            }
        }
}

sealed interface LocalModelsUiEvent {
    data class SearchQueryChanged(val query: String) : LocalModelsUiEvent
    data object SearchHuggingFace : LocalModelsUiEvent
    data class AddAndDownloadCandidate(val candidate: HuggingFaceModelCandidate) : LocalModelsUiEvent
    data class ImportGguf(val name: String, val path: String, val sizeBytes: Long, val inspection: GgufInspection? = null) : LocalModelsUiEvent
    data class ToggleDownload(val modelId: String) : LocalModelsUiEvent
    data class CancelDownload(val modelId: String) : LocalModelsUiEvent
    data class RemoveModel(val modelId: String) : LocalModelsUiEvent
    data class ToggleParamsExpanded(val expanded: Boolean) : LocalModelsUiEvent
    data class UpdateEngineSettings(val settings: LocalEngineSettings) : LocalModelsUiEvent
}

sealed interface LocalModelsEffect {
    data class ModelImported(val name: String, val inspection: GgufInspection?) : LocalModelsEffect
    data class ShowError(val message: String) : LocalModelsEffect
}

class LocalModelsViewModel(
    private val localModelRepository: LocalModelRepository,
    private val appContext: Context? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow(LocalModelsUiState())
    val uiState: StateFlow<LocalModelsUiState> = _uiState.asStateFlow()

    private val _effects = Channel<LocalModelsEffect>(Channel.BUFFERED)
    val effects: Flow<LocalModelsEffect> = _effects.receiveAsFlow()

    init {
        LocalModelWorkerHost.repository = localModelRepository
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

            LocalModelsUiEvent.SearchHuggingFace -> searchHuggingFace()

            is LocalModelsUiEvent.AddAndDownloadCandidate -> viewModelScope.launch {
                val modelId = localModelRepository.addRemoteCandidate(event.candidate)
                val ctx = appContext
                if (ctx != null) {
                    localModelRepository.updateModelTransfer(
                        modelId = modelId,
                        state = LocalModelDownloadState.DOWNLOADING,
                        progress = 0f,
                        speedMbPerSec = 0f,
                    )
                    GgufDownloadWorker.enqueue(
                        context = ctx,
                        modelId = modelId,
                        url = event.candidate.downloadUrl,
                        expectedBytes = event.candidate.sizeBytes,
                    )
                }
            }

            is LocalModelsUiEvent.ImportGguf -> viewModelScope.launch {
                val inspection = event.inspection ?: appContext?.let { ctx ->
                    if (event.path.startsWith("content://")) {
                        GgufMetadata.inspectUri(ctx, Uri.parse(event.path))
                    } else {
                        null
                    }
                }
                localModelRepository.importGgufModel(
                    name = event.name,
                    filePath = event.path,
                    sizeBytes = event.sizeBytes,
                    inspection = inspection,
                )
                _effects.send(LocalModelsEffect.ModelImported(event.name, inspection))
            }

            is LocalModelsUiEvent.ToggleDownload -> viewModelScope.launch {
                val spec = _uiState.value.models.firstOrNull { it.id == event.modelId } ?: return@launch
                val ctx = appContext
                val url = spec.downloadUrl
                if (ctx != null && !url.isNullOrBlank()) {
                    if (spec.state == LocalModelDownloadState.DOWNLOADING) {
                        GgufDownloadWorker.cancel(ctx, spec.id)
                        localModelRepository.updateModelTransfer(
                            modelId = spec.id,
                            state = LocalModelDownloadState.PAUSED,
                            progress = spec.downloadProgress,
                            speedMbPerSec = 0f,
                        )
                    } else {
                        localModelRepository.updateModelTransfer(
                            modelId = spec.id,
                            state = LocalModelDownloadState.DOWNLOADING,
                            progress = spec.downloadProgress,
                            speedMbPerSec = 0f,
                        )
                        GgufDownloadWorker.enqueue(ctx, spec.id, url, spec.sizeBytes)
                    }
                } else {
                    localModelRepository.requestDownloadToggle(event.modelId)
                }
            }

            is LocalModelsUiEvent.CancelDownload -> viewModelScope.launch {
                appContext?.let { GgufDownloadWorker.cancel(it, event.modelId) }
                localModelRepository.updateModelTransfer(
                    modelId = event.modelId,
                    state = LocalModelDownloadState.NOT_DOWNLOADED,
                    progress = 0f,
                    speedMbPerSec = 0f,
                )
            }

            is LocalModelsUiEvent.RemoveModel -> viewModelScope.launch {
                appContext?.let { GgufDownloadWorker.cancel(it, event.modelId) }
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

    private fun searchHuggingFace() {
        val q = _uiState.value.searchQuery.trim()
        if (_uiState.value.isSearchingHf) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSearchingHf = true, hfError = null, hfSearched = true) }
            HuggingFaceSearchClient.searchGgufModels(q).fold(
                onSuccess = { results ->
                    _uiState.update { it.copy(isSearchingHf = false, hfResults = results) }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isSearchingHf = false,
                            hfResults = emptyList(),
                            hfError = err.message ?: "Search failed",
                        )
                    }
                    _effects.send(LocalModelsEffect.ShowError(err.message ?: "Search failed"))
                },
            )
        }
    }

    companion object {
        fun factory(
            localModelRepository: LocalModelRepository,
            appContext: Context? = null,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return LocalModelsViewModel(localModelRepository, appContext?.applicationContext) as T
            }
        }
    }
}
