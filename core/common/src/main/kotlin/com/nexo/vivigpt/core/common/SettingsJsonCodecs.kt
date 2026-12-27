package com.nexo.vivigpt.core.common

import com.nexo.vivigpt.core.model.CatalogModelInfo
import com.nexo.vivigpt.core.model.ChatAgentProfile
import com.nexo.vivigpt.core.model.DefaultModelCatalog
import com.nexo.vivigpt.core.model.FallbackPolicy
import com.nexo.vivigpt.core.model.GeminiDiscoveredModel
import com.nexo.vivigpt.core.model.ModelVisibilityPrefs
import com.nexo.vivigpt.core.model.ReminderRecord
import kotlinx.serialization.json.Json

object SettingsJsonCodecs {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun decodeKiloCatalog(raw: String): List<CatalogModelInfo> {
        val decoded = runCatching { json.decodeFromString<List<CatalogModelInfo>>(raw) }.getOrNull()
        return if (decoded.isNullOrEmpty()) DefaultModelCatalog.kiloBuiltInFreeCatalog else decoded
    }

    fun encodeKiloCatalog(models: List<CatalogModelInfo>): String =
        json.encodeToString(models)

    fun decodeModelsDevMap(raw: String): Map<String, CatalogModelInfo> =
        runCatching { json.decodeFromString<Map<String, CatalogModelInfo>>(raw) }.getOrDefault(emptyMap())

    fun encodeModelsDevMap(map: Map<String, CatalogModelInfo>): String =
        json.encodeToString(map)

    fun decodeModelVisibility(raw: String): ModelVisibilityPrefs =
        runCatching { json.decodeFromString<ModelVisibilityPrefs>(raw) }.getOrDefault(ModelVisibilityPrefs())

    fun encodeModelVisibility(prefs: ModelVisibilityPrefs): String =
        json.encodeToString(prefs)

    fun decodeFallbackPolicy(raw: String): FallbackPolicy =
        runCatching { json.decodeFromString<FallbackPolicy>(raw) }.getOrDefault(FallbackPolicy())

    fun encodeFallbackPolicy(policy: FallbackPolicy): String =
        json.encodeToString(policy)

    fun decodeChatAgents(raw: String): List<ChatAgentProfile> =
        runCatching { json.decodeFromString<List<ChatAgentProfile>>(raw) }.getOrDefault(emptyList())

    fun encodeChatAgents(agents: List<ChatAgentProfile>): String =
        json.encodeToString(agents)

    fun decodeReminders(raw: String): List<ReminderRecord> =
        runCatching { json.decodeFromString<List<ReminderRecord>>(raw) }.getOrDefault(emptyList())

    fun encodeReminders(reminders: List<ReminderRecord>): String =
        json.encodeToString(reminders)

    fun decodeGeminiDiscoveredModels(raw: String): List<GeminiDiscoveredModel> =
        runCatching { json.decodeFromString<List<GeminiDiscoveredModel>>(raw) }.getOrDefault(emptyList())

    fun encodeGeminiDiscoveredModels(models: List<GeminiDiscoveredModel>): String =
        json.encodeToString(models)
}
