package com.nexo.vivigpt.feature.localmodel.api

import com.nexo.vivigpt.core.model.LocalEngineSettings
import com.nexo.vivigpt.core.model.LocalModelSpec
import kotlinx.serialization.Serializable

@Serializable
data object LocalModelsRoute

interface LocalInferenceBridge {
    suspend fun isReady(modelId: String): Boolean
    suspend fun generate(
        model: LocalModelSpec,
        prompt: String,
        settings: LocalEngineSettings,
    ): Result<String>
}
