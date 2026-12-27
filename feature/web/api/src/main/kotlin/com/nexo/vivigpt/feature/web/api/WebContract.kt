package com.nexo.vivigpt.feature.web.api

import com.nexo.vivigpt.core.model.SearchDepth
import com.nexo.vivigpt.core.model.WebCitation
import kotlinx.serialization.Serializable

@Serializable
data object WebVoiceSettingsRoute

interface WebGroundingBridge {
    suspend fun search(
        query: String,
        depth: SearchDepth,
        providerId: String = "keyless",
        apiKey: String = "",
    ): Result<List<WebCitation>>

    suspend fun fetchPage(
        url: String,
        tavilyExtractKey: String = "",
    ): Result<String>

    suspend fun verifySearchKey(
        providerId: String,
        apiKey: String,
    ): Result<String>

    suspend fun clearCache()
}
