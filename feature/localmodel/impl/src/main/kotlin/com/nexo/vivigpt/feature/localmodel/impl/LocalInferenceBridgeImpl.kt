package com.nexo.vivigpt.feature.localmodel.impl

import com.nexo.vivigpt.core.model.LocalEngineSettings
import com.nexo.vivigpt.core.model.LocalModelSpec
import com.nexo.vivigpt.feature.localmodel.api.LocalInferenceBridge
import java.io.File

class LocalInferenceBridgeImpl : LocalInferenceBridge {

    override suspend fun isReady(modelId: String): Boolean {
        return false
    }

    override suspend fun generate(
        model: LocalModelSpec,
        prompt: String,
        settings: LocalEngineSettings,
    ): Result<String> {
        val path = model.localFilePath
        val exists = !path.isNullOrBlank() && runCatching { File(path).exists() }.getOrDefault(false)
        val detail = if (exists) {
            "GGUF file located at $path, but native llama.cpp runtime is scheduled for Phase 2."
        } else {
            "Local llama.cpp GGUF inference engine (${model.name}) activates in Phase 2."
        }
        return Result.failure(UnsupportedOperationException(detail))
    }
}
