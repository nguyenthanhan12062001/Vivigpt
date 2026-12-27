package com.nexo.vivigpt.core.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.nexo.vivigpt.core.model.AgentPermissionMode
import com.nexo.vivigpt.core.model.AgentSettingsAccess
import com.nexo.vivigpt.core.model.AiProviderKind
import com.nexo.vivigpt.core.model.AppLanguage
import com.nexo.vivigpt.core.model.AppSettingsState
import com.nexo.vivigpt.core.model.CustomOpenAiEndpoint
import com.nexo.vivigpt.core.model.SearchDepth
import com.nexo.vivigpt.core.model.SteeringMode
import com.nexo.vivigpt.core.model.ThemeMode
import com.nexo.vivigpt.core.model.ThinkingLevelOption
import com.nexo.vivigpt.core.model.VoiceEngine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.viviSettingsDataStore by preferencesDataStore(name = "vivigpt_settings")

class DataStoreSettingsRepository(
    private val context: Context,
) : SettingsRepository {

    private val json = Json { ignoreUnknownKeys = true }

    override val settings: Flow<AppSettingsState> = context.viviSettingsDataStore.data.map { prefs ->
        val customEndpoints = prefs[KEY_CUSTOM_ENDPOINTS]?.let { raw ->
            runCatching { json.decodeFromString<List<CustomOpenAiEndpoint>>(raw) }.getOrDefault(emptyList())
        }.orEmpty()
        val searchKeysMap = prefs[KEY_SEARCH_API_KEYS_MAP]?.let { raw ->
            runCatching { json.decodeFromString<Map<String, String>>(raw) }.getOrDefault(emptyMap())
        }.orEmpty()
        val activeSearchProvider = prefs[KEY_SEARCH_PROVIDER] ?: "keyless"
        val legacySearchKey = prefs[KEY_SEARCH_API_KEY].orEmpty()
        val mergedSearchMap = if (legacySearchKey.isNotBlank() && !searchKeysMap.containsKey(activeSearchProvider)) {
            searchKeysMap + (activeSearchProvider to legacySearchKey)
        } else {
            searchKeysMap
        }

        AppSettingsState(
            themeMode = prefs[KEY_THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM,
            dynamicColor = prefs[KEY_DYNAMIC_COLOR] ?: false,
            glassEnabled = prefs[KEY_GLASS_ENABLED] ?: true,
            appLanguage = prefs[KEY_LANGUAGE]?.let { runCatching { AppLanguage.valueOf(it) }.getOrNull() } ?: AppLanguage.SYSTEM,
            firebaseFreeEnabled = prefs[KEY_FIREBASE_FREE] ?: true,
            geminiByokEnabled = prefs[KEY_GEMINI_BYOK] ?: true,
            geminiByokKey = prefs[KEY_GEMINI_BYOK_KEY].orEmpty(),
            geminiByokModelId = prefs[KEY_GEMINI_BYOK_MODEL] ?: "gemini-2.5-flash",
            geminiDiscoveredModelsJson = prefs[KEY_GEMINI_DISCOVERED_MODELS] ?: "[]",
            geminiSearchGroundingEnabled = prefs[KEY_GEMINI_SEARCH_GROUNDING] ?: false,
            showDeveloperMetrics = prefs[KEY_SHOW_DEVELOPER_METRICS] ?: false,
            kiloGatewayEnabled = prefs[KEY_KILO_ENABLED] ?: true,
            customEndpoints = customEndpoints,
            activeProvider = prefs[KEY_ACTIVE_PROVIDER]?.let { runCatching { AiProviderKind.valueOf(it) }.getOrNull() }
                ?: AiProviderKind.GEMINI_FREE_FIREBASE,
            activeModelId = prefs[KEY_ACTIVE_MODEL] ?: "gemini-4-hydrogen",
            thinkingLevel = prefs[KEY_THINKING_LEVEL]?.let { runCatching { ThinkingLevelOption.valueOf(it) }.getOrNull() }
                ?: ThinkingLevelOption.LOW,
            searchDepth = prefs[KEY_SEARCH_DEPTH]?.let { runCatching { SearchDepth.valueOf(it) }.getOrNull() }
                ?: SearchDepth.AUTO,
            keylessMultiEngineSearch = prefs[KEY_KEYLESS_SEARCH] ?: true,
            allowWebSearchOnOfflineModels = prefs[KEY_ALLOW_OFFLINE_WEB] ?: false,
            offlineWebSearchToggleInChat = prefs[KEY_OFFLINE_WEB_CHAT_TOGGLE] ?: false,
            voiceEngine = prefs[KEY_VOICE_ENGINE]?.let { runCatching { VoiceEngine.valueOf(it) }.getOrNull() }
                ?: VoiceEngine.INBUILT,
            groqApiKey = prefs[KEY_GROQ_KEY].orEmpty(),
            ttsRate = prefs[KEY_TTS_RATE] ?: 1.0f,
            memoryEnabled = prefs[KEY_MEMORY_ENABLED] ?: true,
            biometricLockEnabled = prefs[KEY_BIOMETRIC_LOCK] ?: false,
            biometricRelockMinutes = prefs[KEY_BIOMETRIC_RELOCK_MINUTES] ?: 5,
            personalizationId = prefs[KEY_PERSONALIZATION] ?: "default",
            searchProvider = activeSearchProvider,
            searchApiKey = mergedSearchMap[activeSearchProvider] ?: legacySearchKey,
            searchApiKeysByProvider = mergedSearchMap,
            kiloCatalogJson = prefs[KEY_KILO_CATALOG_JSON] ?: "[]",
            kiloCatalogUpdatedAtMs = prefs[KEY_KILO_CATALOG_UPDATED_AT] ?: 0L,
            modelsDevJson = prefs[KEY_MODELS_DEV_JSON] ?: "{}",
            modelsDevUpdatedAtMs = prefs[KEY_MODELS_DEV_UPDATED_AT] ?: 0L,
            modelVisibilityJson = prefs[KEY_MODEL_VISIBILITY_JSON] ?: "{}",
            fallbackPolicyJson = prefs[KEY_FALLBACK_POLICY_JSON] ?: "{}",
            steeringMode = prefs[KEY_STEERING_MODE]?.let { runCatching { SteeringMode.valueOf(it) }.getOrNull() }
                ?: SteeringMode.AFTER_TASK,
            autoCompactTokens = prefs[KEY_AUTO_COMPACT_TOKENS] ?: 0,
            chatAgentsJson = prefs[KEY_CHAT_AGENTS_JSON] ?: "[]",
            activeAgentId = prefs[KEY_ACTIVE_AGENT_ID].orEmpty(),
            agentPermissionMode = prefs[KEY_AGENT_PERMISSION_MODE]?.let {
                runCatching { AgentPermissionMode.valueOf(it) }.getOrNull()
            } ?: AgentPermissionMode.CONFIRM_RISKY,
            agentSettingsAccess = prefs[KEY_AGENT_SETTINGS_ACCESS]?.let {
                runCatching { AgentSettingsAccess.valueOf(it) }.getOrNull()
            } ?: AgentSettingsAccess.ASK,
            agentMaxContextTokens = prefs[KEY_AGENT_MAX_CONTEXT] ?: 128_000,
            agentMaxIterations = prefs[KEY_AGENT_MAX_ITERATIONS] ?: 12,
            agentStallTimeoutSeconds = prefs[KEY_AGENT_STALL_TIMEOUT] ?: 90,
            agentDeferTools = prefs[KEY_AGENT_DEFER_TOOLS] ?: true,
            agentRunTipsEnabled = prefs[KEY_AGENT_RUN_TIPS] ?: true,
            agentAutoContinueQuestions = prefs[KEY_AGENT_AUTO_CONTINUE] ?: false,
            agentLiveUpdatesEnabled = prefs[KEY_AGENT_LIVE_UPDATES] ?: true,
            agentResumePrompt = prefs[KEY_AGENT_RESUME_PROMPT].orEmpty(),
            remindersJson = prefs[KEY_REMINDERS_JSON] ?: "[]",
        )
    }

    override suspend fun setThemeMode(mode: ThemeMode) {
        context.viviSettingsDataStore.edit { it[KEY_THEME_MODE] = mode.name }
    }

    override suspend fun setDynamicColor(enabled: Boolean) {
        context.viviSettingsDataStore.edit { it[KEY_DYNAMIC_COLOR] = enabled }
    }

    override suspend fun setGlassEnabled(enabled: Boolean) {
        context.viviSettingsDataStore.edit { it[KEY_GLASS_ENABLED] = enabled }
    }

    override suspend fun setAppLanguage(language: AppLanguage) {
        context.viviSettingsDataStore.edit { it[KEY_LANGUAGE] = language.name }
    }

    override suspend fun setFirebaseFreeEnabled(enabled: Boolean) {
        context.viviSettingsDataStore.edit { it[KEY_FIREBASE_FREE] = enabled }
    }

    override suspend fun setGeminiByokEnabled(enabled: Boolean) {
        context.viviSettingsDataStore.edit { it[KEY_GEMINI_BYOK] = enabled }
    }

    override suspend fun setGeminiByokKey(key: String) {
        context.viviSettingsDataStore.edit { it[KEY_GEMINI_BYOK_KEY] = key.trim() }
    }

    override suspend fun setGeminiByokModelId(modelId: String) {
        context.viviSettingsDataStore.edit { it[KEY_GEMINI_BYOK_MODEL] = modelId }
    }

    override suspend fun setGeminiDiscoveredModelsJson(json: String) {
        context.viviSettingsDataStore.edit { it[KEY_GEMINI_DISCOVERED_MODELS] = json }
    }

    override suspend fun setGeminiSearchGroundingEnabled(enabled: Boolean) {
        context.viviSettingsDataStore.edit { it[KEY_GEMINI_SEARCH_GROUNDING] = enabled }
    }

    override suspend fun setShowDeveloperMetrics(enabled: Boolean) {
        context.viviSettingsDataStore.edit { it[KEY_SHOW_DEVELOPER_METRICS] = enabled }
    }

    override suspend fun setKiloGatewayEnabled(enabled: Boolean) {
        context.viviSettingsDataStore.edit { it[KEY_KILO_ENABLED] = enabled }
    }

    override suspend fun addCustomEndpoint(endpoint: CustomOpenAiEndpoint) {
        context.viviSettingsDataStore.edit { prefs ->
            val current = prefs[KEY_CUSTOM_ENDPOINTS]?.let { raw ->
                runCatching { json.decodeFromString<List<CustomOpenAiEndpoint>>(raw) }.getOrDefault(emptyList())
            }.orEmpty()
            prefs[KEY_CUSTOM_ENDPOINTS] = json.encodeToString(current + endpoint)
        }
    }

    override suspend fun removeCustomEndpoint(id: String) {
        context.viviSettingsDataStore.edit { prefs ->
            val current = prefs[KEY_CUSTOM_ENDPOINTS]?.let { raw ->
                runCatching { json.decodeFromString<List<CustomOpenAiEndpoint>>(raw) }.getOrDefault(emptyList())
            }.orEmpty()
            prefs[KEY_CUSTOM_ENDPOINTS] = json.encodeToString(current.filterNot { it.id == id })
        }
    }

    override suspend fun setActiveModel(provider: AiProviderKind, modelId: String) {
        context.viviSettingsDataStore.edit {
            it[KEY_ACTIVE_PROVIDER] = provider.name
            it[KEY_ACTIVE_MODEL] = modelId
        }
    }

    override suspend fun setThinkingLevel(level: ThinkingLevelOption) {
        context.viviSettingsDataStore.edit { it[KEY_THINKING_LEVEL] = level.name }
    }

    override suspend fun setSearchDepth(depth: SearchDepth) {
        context.viviSettingsDataStore.edit { it[KEY_SEARCH_DEPTH] = depth.name }
    }

    override suspend fun setKeylessMultiEngineSearch(enabled: Boolean) {
        context.viviSettingsDataStore.edit { it[KEY_KEYLESS_SEARCH] = enabled }
    }

    override suspend fun setAllowWebSearchOnOfflineModels(enabled: Boolean) {
        context.viviSettingsDataStore.edit {
            it[KEY_ALLOW_OFFLINE_WEB] = enabled
            if (!enabled) it[KEY_OFFLINE_WEB_CHAT_TOGGLE] = false
        }
    }

    override suspend fun setOfflineWebSearchToggleInChat(enabled: Boolean) {
        context.viviSettingsDataStore.edit { it[KEY_OFFLINE_WEB_CHAT_TOGGLE] = enabled }
    }

    override suspend fun setSearchProvider(providerId: String) {
        context.viviSettingsDataStore.edit { prefs ->
            prefs[KEY_SEARCH_PROVIDER] = providerId
            val map = prefs[KEY_SEARCH_API_KEYS_MAP]?.let { raw ->
                runCatching { json.decodeFromString<Map<String, String>>(raw) }.getOrDefault(emptyMap())
            }.orEmpty()
            prefs[KEY_SEARCH_API_KEY] = map[providerId].orEmpty()
        }
    }

    override suspend fun setSearchApiKey(key: String) {
        context.viviSettingsDataStore.edit { prefs ->
            val trimmed = key.trim()
            val providerId = prefs[KEY_SEARCH_PROVIDER] ?: "keyless"
            val map = prefs[KEY_SEARCH_API_KEYS_MAP]?.let { raw ->
                runCatching { json.decodeFromString<Map<String, String>>(raw) }.getOrDefault(emptyMap())
            }.orEmpty().toMutableMap()
            if (trimmed.isEmpty()) map.remove(providerId) else map[providerId] = trimmed
            prefs[KEY_SEARCH_API_KEY] = trimmed
            prefs[KEY_SEARCH_API_KEYS_MAP] = json.encodeToString(map)
        }
    }

    override suspend fun setSearchApiKeyForProvider(providerId: String, key: String) {
        context.viviSettingsDataStore.edit { prefs ->
            val trimmed = key.trim()
            val map = prefs[KEY_SEARCH_API_KEYS_MAP]?.let { raw ->
                runCatching { json.decodeFromString<Map<String, String>>(raw) }.getOrDefault(emptyMap())
            }.orEmpty().toMutableMap()
            if (trimmed.isEmpty()) map.remove(providerId) else map[providerId] = trimmed
            prefs[KEY_SEARCH_API_KEYS_MAP] = json.encodeToString(map)
            if ((prefs[KEY_SEARCH_PROVIDER] ?: "keyless") == providerId) {
                prefs[KEY_SEARCH_API_KEY] = trimmed
            }
        }
    }

    override suspend fun setVoiceEngine(engine: VoiceEngine) {
        context.viviSettingsDataStore.edit { it[KEY_VOICE_ENGINE] = engine.name }
    }

    override suspend fun setGroqApiKey(key: String) {
        context.viviSettingsDataStore.edit { it[KEY_GROQ_KEY] = key.trim() }
    }

    override suspend fun setTtsRate(rate: Float) {
        context.viviSettingsDataStore.edit { it[KEY_TTS_RATE] = rate.coerceIn(0.5f, 2.0f) }
    }

    override suspend fun setMemoryEnabled(enabled: Boolean) {
        context.viviSettingsDataStore.edit { it[KEY_MEMORY_ENABLED] = enabled }
    }

    override suspend fun setBiometricLockEnabled(enabled: Boolean) {
        context.viviSettingsDataStore.edit { it[KEY_BIOMETRIC_LOCK] = enabled }
    }

    override suspend fun setBiometricRelockMinutes(minutes: Int) {
        context.viviSettingsDataStore.edit { it[KEY_BIOMETRIC_RELOCK_MINUTES] = minutes.coerceIn(0, 120) }
    }

    override suspend fun setPersonalizationId(id: String) {
        context.viviSettingsDataStore.edit { it[KEY_PERSONALIZATION] = id }
    }

    override suspend fun setKiloCatalogCache(catalogJson: String, updatedAtMs: Long) {
        context.viviSettingsDataStore.edit {
            it[KEY_KILO_CATALOG_JSON] = catalogJson
            it[KEY_KILO_CATALOG_UPDATED_AT] = updatedAtMs
        }
    }

    override suspend fun setModelsDevCache(modelsDevJson: String, updatedAtMs: Long) {
        context.viviSettingsDataStore.edit {
            it[KEY_MODELS_DEV_JSON] = modelsDevJson
            it[KEY_MODELS_DEV_UPDATED_AT] = updatedAtMs
        }
    }

    override suspend fun setModelVisibilityJson(json: String) {
        context.viviSettingsDataStore.edit { it[KEY_MODEL_VISIBILITY_JSON] = json }
    }

    override suspend fun setFallbackPolicyJson(json: String) {
        context.viviSettingsDataStore.edit { it[KEY_FALLBACK_POLICY_JSON] = json }
    }

    override suspend fun setSteeringMode(mode: SteeringMode) {
        context.viviSettingsDataStore.edit { it[KEY_STEERING_MODE] = mode.name }
    }

    override suspend fun setAutoCompactTokens(tokens: Int) {
        context.viviSettingsDataStore.edit { it[KEY_AUTO_COMPACT_TOKENS] = tokens.coerceAtLeast(0) }
    }

    override suspend fun setChatAgentsJson(json: String) {
        context.viviSettingsDataStore.edit { it[KEY_CHAT_AGENTS_JSON] = json }
    }

    override suspend fun setActiveAgentId(agentId: String) {
        context.viviSettingsDataStore.edit { it[KEY_ACTIVE_AGENT_ID] = agentId }
    }

    override suspend fun setAgentPermissionMode(mode: AgentPermissionMode) {
        context.viviSettingsDataStore.edit { it[KEY_AGENT_PERMISSION_MODE] = mode.name }
    }

    override suspend fun setAgentSettingsAccess(access: AgentSettingsAccess) {
        context.viviSettingsDataStore.edit { it[KEY_AGENT_SETTINGS_ACCESS] = access.name }
    }

    override suspend fun setAgentMaxContextTokens(tokens: Int) {
        context.viviSettingsDataStore.edit { it[KEY_AGENT_MAX_CONTEXT] = tokens.coerceIn(8_000, 1_000_000) }
    }

    override suspend fun setAgentMaxIterations(iterations: Int) {
        context.viviSettingsDataStore.edit { it[KEY_AGENT_MAX_ITERATIONS] = iterations.coerceIn(0, 100) }
    }

    override suspend fun setAgentStallTimeoutSeconds(seconds: Int) {
        context.viviSettingsDataStore.edit { it[KEY_AGENT_STALL_TIMEOUT] = seconds.coerceIn(15, 600) }
    }

    override suspend fun setAgentDeferTools(enabled: Boolean) {
        context.viviSettingsDataStore.edit { it[KEY_AGENT_DEFER_TOOLS] = enabled }
    }

    override suspend fun setAgentRunTipsEnabled(enabled: Boolean) {
        context.viviSettingsDataStore.edit { it[KEY_AGENT_RUN_TIPS] = enabled }
    }

    override suspend fun setAgentAutoContinueQuestions(enabled: Boolean) {
        context.viviSettingsDataStore.edit { it[KEY_AGENT_AUTO_CONTINUE] = enabled }
    }

    override suspend fun setAgentLiveUpdatesEnabled(enabled: Boolean) {
        context.viviSettingsDataStore.edit { it[KEY_AGENT_LIVE_UPDATES] = enabled }
    }

    override suspend fun setAgentResumePrompt(prompt: String) {
        context.viviSettingsDataStore.edit { it[KEY_AGENT_RESUME_PROMPT] = prompt.trim() }
    }

    override suspend fun setRemindersJson(json: String) {
        context.viviSettingsDataStore.edit { it[KEY_REMINDERS_JSON] = json }
    }

    private companion object {
        val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        val KEY_DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val KEY_GLASS_ENABLED = booleanPreferencesKey("glass_enabled")
        val KEY_LANGUAGE = stringPreferencesKey("app_language")
        val KEY_FIREBASE_FREE = booleanPreferencesKey("firebase_free_enabled")
        val KEY_GEMINI_BYOK = booleanPreferencesKey("gemini_byok_enabled")
        val KEY_GEMINI_BYOK_KEY = stringPreferencesKey("gemini_byok_key")
        val KEY_GEMINI_BYOK_MODEL = stringPreferencesKey("gemini_byok_model")
        val KEY_GEMINI_DISCOVERED_MODELS = stringPreferencesKey("gemini_discovered_models_json")
        val KEY_GEMINI_SEARCH_GROUNDING = booleanPreferencesKey("gemini_search_grounding_enabled")
        val KEY_SHOW_DEVELOPER_METRICS = booleanPreferencesKey("show_developer_metrics")
        val KEY_KILO_ENABLED = booleanPreferencesKey("kilo_enabled")
        val KEY_CUSTOM_ENDPOINTS = stringPreferencesKey("custom_endpoints")
        val KEY_ACTIVE_PROVIDER = stringPreferencesKey("active_provider")
        val KEY_ACTIVE_MODEL = stringPreferencesKey("active_model")
        val KEY_THINKING_LEVEL = stringPreferencesKey("thinking_level")
        val KEY_SEARCH_DEPTH = stringPreferencesKey("search_depth")
        val KEY_KEYLESS_SEARCH = booleanPreferencesKey("keyless_search")
        val KEY_ALLOW_OFFLINE_WEB = booleanPreferencesKey("allow_offline_web")
        val KEY_OFFLINE_WEB_CHAT_TOGGLE = booleanPreferencesKey("offline_web_chat_toggle")
        val KEY_SEARCH_PROVIDER = stringPreferencesKey("search_provider")
        val KEY_SEARCH_API_KEY = stringPreferencesKey("search_api_key")
        val KEY_SEARCH_API_KEYS_MAP = stringPreferencesKey("search_api_keys_map")
        val KEY_VOICE_ENGINE = stringPreferencesKey("voice_engine")
        val KEY_GROQ_KEY = stringPreferencesKey("groq_key")
        val KEY_TTS_RATE = floatPreferencesKey("tts_rate")
        val KEY_MEMORY_ENABLED = booleanPreferencesKey("memory_enabled")
        val KEY_BIOMETRIC_LOCK = booleanPreferencesKey("biometric_lock")
        val KEY_BIOMETRIC_RELOCK_MINUTES = intPreferencesKey("biometric_relock_minutes")
        val KEY_PERSONALIZATION = stringPreferencesKey("personalization_id")
        val KEY_KILO_CATALOG_JSON = stringPreferencesKey("kilo_catalog_json")
        val KEY_KILO_CATALOG_UPDATED_AT = longPreferencesKey("kilo_catalog_updated_at")
        val KEY_MODELS_DEV_JSON = stringPreferencesKey("models_dev_json")
        val KEY_MODELS_DEV_UPDATED_AT = longPreferencesKey("models_dev_updated_at")
        val KEY_MODEL_VISIBILITY_JSON = stringPreferencesKey("model_visibility_json")
        val KEY_FALLBACK_POLICY_JSON = stringPreferencesKey("fallback_policy_json")
        val KEY_STEERING_MODE = stringPreferencesKey("steering_mode")
        val KEY_AUTO_COMPACT_TOKENS = intPreferencesKey("auto_compact_tokens")
        val KEY_CHAT_AGENTS_JSON = stringPreferencesKey("chat_agents_json")
        val KEY_ACTIVE_AGENT_ID = stringPreferencesKey("active_agent_id")
        val KEY_AGENT_PERMISSION_MODE = stringPreferencesKey("agent_permission_mode")
        val KEY_AGENT_SETTINGS_ACCESS = stringPreferencesKey("agent_settings_access")
        val KEY_AGENT_MAX_CONTEXT = intPreferencesKey("agent_max_context_tokens")
        val KEY_AGENT_MAX_ITERATIONS = intPreferencesKey("agent_max_iterations")
        val KEY_AGENT_STALL_TIMEOUT = intPreferencesKey("agent_stall_timeout_seconds")
        val KEY_AGENT_DEFER_TOOLS = booleanPreferencesKey("agent_defer_tools")
        val KEY_AGENT_RUN_TIPS = booleanPreferencesKey("agent_run_tips_enabled")
        val KEY_AGENT_AUTO_CONTINUE = booleanPreferencesKey("agent_auto_continue_questions")
        val KEY_AGENT_LIVE_UPDATES = booleanPreferencesKey("agent_live_updates_enabled")
        val KEY_AGENT_RESUME_PROMPT = stringPreferencesKey("agent_resume_prompt")
        val KEY_REMINDERS_JSON = stringPreferencesKey("reminders_json")
    }
}
