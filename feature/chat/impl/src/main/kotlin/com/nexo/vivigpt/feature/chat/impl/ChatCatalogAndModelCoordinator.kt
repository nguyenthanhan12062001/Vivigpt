package com.nexo.vivigpt.feature.chat.impl

import com.nexo.vivigpt.core.common.SettingsJsonCodecs
import com.nexo.vivigpt.core.common.ThinkingSpecs
import com.nexo.vivigpt.core.data.SettingsRepository
import com.nexo.vivigpt.core.llm.AiGateway
import com.nexo.vivigpt.core.model.AiProviderKind
import com.nexo.vivigpt.core.model.ChatAgentProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

internal class ChatCatalogAndModelCoordinator(
    private val scope: CoroutineScope,
    private val firebaseBuildEnabled: Boolean,
    private val settingsRepository: SettingsRepository,
    private val aiGateway: AiGateway,
    private val uiState: MutableStateFlow<ChatUiState>,
    private val emitEffect: suspend (ChatEffect) -> Unit,
) {
    fun selectModel(provider: AiProviderKind, modelId: String) {
        if (!firebaseBuildEnabled && provider == AiProviderKind.GEMINI_FREE_FIREBASE) return
        scope.launch {
            val state = uiState.value
            val cap = ThinkingSpecs.resolveCapability(
                provider = provider,
                modelId = modelId,
                kiloCatalog = state.kiloCatalogModels,
                discoveredGeminiModels = state.discoveredGeminiModels,
                modelsDevMap = state.modelsDevMap,
                localModels = state.localModels,
            )
            settingsRepository.setActiveModel(provider, modelId)
            if (provider == AiProviderKind.GEMINI_BYOK) {
                settingsRepository.setGeminiByokModelId(modelId)
            }
            if (cap.supportsThinking && state.settings.thinkingLevel !in cap.supportedLevels) {
                settingsRepository.setThinkingLevel(ThinkingSpecs.clampLevel(cap, state.settings.thinkingLevel))
            }
            val key = "${provider.name}::$modelId"
            val currentPrefs = state.visibilityPrefs
            val nextRecent = (listOf(key) + currentPrefs.recentIds.filterNot { it == key }).take(8)
            settingsRepository.setModelVisibilityJson(
                SettingsJsonCodecs.encodeModelVisibility(currentPrefs.copy(recentIds = nextRecent)),
            )
            uiState.update { it.copy(isModelPickerOpen = false, harnessLimitDialog = null) }
        }
    }

    fun toggleStarModel(modelKey: String) {
        scope.launch {
            val prefs = uiState.value.visibilityPrefs
            val nextStarred = if (modelKey in prefs.starredIds) prefs.starredIds - modelKey else prefs.starredIds + modelKey
            settingsRepository.setModelVisibilityJson(
                SettingsJsonCodecs.encodeModelVisibility(prefs.copy(starredIds = nextStarred)),
            )
        }
    }

    fun toggleHideModel(modelKey: String) {
        scope.launch {
            val prefs = uiState.value.visibilityPrefs
            val nextHidden = if (modelKey in prefs.hiddenIds) prefs.hiddenIds - modelKey else prefs.hiddenIds + modelKey
            settingsRepository.setModelVisibilityJson(
                SettingsJsonCodecs.encodeModelVisibility(prefs.copy(hiddenIds = nextHidden)),
            )
        }
    }

    fun refreshKiloCatalogIfStale(force: Boolean) {
        val now = System.currentTimeMillis()
        val settings = uiState.value.settings
        val kiloStale = now - settings.kiloCatalogUpdatedAtMs > 6 * 3600_000L || settings.kiloCatalogJson == "[]"
        val modelsDevStale = now - settings.modelsDevUpdatedAtMs > 24 * 3600_000L || settings.modelsDevJson == "{}"
        if (!force && !kiloStale && !modelsDevStale) return
        if (uiState.value.isRefreshingKiloCatalog) return

        scope.launch {
            uiState.update { it.copy(isRefreshingKiloCatalog = true) }
            if (force || kiloStale) {
                aiGateway.fetchKiloFreeCatalog().onSuccess { list ->
                    settingsRepository.setKiloCatalogCache(SettingsJsonCodecs.encodeKiloCatalog(list), System.currentTimeMillis())
                }.onFailure { err ->
                    if (force) emitEffect(ChatEffect.ShowMessage(err.message ?: "Kilo catalog unavailable"))
                }
            }
            if (force || modelsDevStale) {
                aiGateway.fetchModelsDevCatalog().onSuccess { map ->
                    settingsRepository.setModelsDevCache(SettingsJsonCodecs.encodeModelsDevMap(map), System.currentTimeMillis())
                }
            }
            uiState.update { it.copy(isRefreshingKiloCatalog = false) }
        }
    }

    fun saveAgent(profile: ChatAgentProfile) {
        scope.launch {
            val clean = profile.copy(
                id = profile.id.ifBlank { UUID.randomUUID().toString() },
                name = profile.name.trim().ifBlank { "Custom Agent" },
            )
            val updated = uiState.value.chatAgents.filterNot { it.id == clean.id } + clean
            settingsRepository.setChatAgentsJson(SettingsJsonCodecs.encodeChatAgents(updated))
            settingsRepository.setActiveAgentId(clean.id)
        }
    }

    fun deleteAgent(agentId: String) {
        scope.launch {
            val updated = uiState.value.chatAgents.filterNot { it.id == agentId }
            settingsRepository.setChatAgentsJson(SettingsJsonCodecs.encodeChatAgents(updated))
            if (uiState.value.settings.activeAgentId == agentId) {
                settingsRepository.setActiveAgentId("")
            }
        }
    }
}
