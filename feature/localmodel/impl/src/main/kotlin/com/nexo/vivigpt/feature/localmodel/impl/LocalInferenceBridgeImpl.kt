package com.nexo.vivigpt.feature.localmodel.impl

import android.content.Context
import android.net.Uri
import com.nexo.vivigpt.core.model.LocalEngineSettings
import com.nexo.vivigpt.core.model.LocalModelSpec
import com.nexo.vivigpt.feature.localmodel.api.LocalInferenceBridge
import java.io.File

class LocalInferenceBridgeImpl(
    private val context: Context? = null,
) : LocalInferenceBridge {

    private val nativeLibraryLoaded: Boolean by lazy {
        runCatching {
            System.loadLibrary("vivi_local")
            true
        }.getOrDefault(false)
    }

    private external fun nativeIsEngineLinked(): Boolean

    private fun isNativeEngineLinked(): Boolean =
        nativeLibraryLoaded && runCatching { nativeIsEngineLinked() }.getOrDefault(false)

    override suspend fun isReady(modelId: String): Boolean {
        val ctx = context ?: return false
        val safeName = modelId.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val file = File(File(ctx.noBackupFilesDir, "local-models"), "$safeName.gguf")
        return isNativeEngineLinked() && file.exists() && GgufMetadata.inspectFile(file).valid
    }

    override suspend fun generate(
        model: LocalModelSpec,
        prompt: String,
        settings: LocalEngineSettings,
    ): Result<String> {
        val path = model.localFilePath
        val inspection = when {
            path.isNullOrBlank() -> null
            path.startsWith("content://") && context != null -> {
                GgufMetadata.inspectUri(context, Uri.parse(path))
            }
            else -> GgufMetadata.inspectFile(File(path))
        }
        val detail = when {
            inspection == null -> {
                "No GGUF model file is downloaded or imported for ${model.name} yet. Open Offline Models to search HuggingFace or import a .gguf file."
            }
            !inspection.valid -> {
                "Selected file for ${model.name} failed GGUF verification: ${inspection.error ?: "invalid header"}."
            }
            !isNativeEngineLinked() -> {
                "GGUF verified (v${inspection.version}, ${inspection.architecture.ifBlank { "unknown" }}, ${inspection.tensorCount} tensors). Native llama.cpp runtime (libvivi_local.so) is not bundled in this cloud APK build — switch to Gemini Free, BYOK, or Kilo Gateway to chat immediately."
            }
            else -> {
                "Native engine initialized for ${model.name}, but JNI generation entrypoint is awaiting native bindings."
            }
        }
        return Result.failure(UnsupportedOperationException(detail))
    }
}
