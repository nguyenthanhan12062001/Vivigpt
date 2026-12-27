package com.nexo.vivigpt.core.llm

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.File
import java.util.concurrent.TimeUnit

object GroqWhisperClient {
    private val json = Json { ignoreUnknownKeys = true }
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    suspend fun transcribe(
        apiKey: String,
        audioFile: File,
        model: String = "whisper-large-v3-turbo",
        languageHint: String? = null,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanKey = apiKey.trim()
            require(cleanKey.isNotEmpty()) { "Groq API key is missing" }
            require(audioFile.exists() && audioFile.length() > 0L) { "Audio recording is empty" }

            val mediaType = when (audioFile.extension.lowercase()) {
                "m4a", "mp4" -> "audio/mp4"
                "wav" -> "audio/wav"
                "ogg" -> "audio/ogg"
                "webm" -> "audio/webm"
                else -> "audio/mpeg"
            }.toMediaType()

            val bodyBuilder = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("file", audioFile.name, audioFile.asRequestBody(mediaType))
                .addFormDataPart("model", model)
                .addFormDataPart("response_format", "json")
            if (!languageHint.isNullOrBlank()) {
                bodyBuilder.addFormDataPart("language", languageHint.take(2).lowercase())
            }

            val request = Request.Builder()
                .url("https://api.groq.com/openai/v1/audio/transcriptions")
                .header("Authorization", "Bearer $cleanKey")
                .post(bodyBuilder.build())
                .build()

            httpClient.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val detail = runCatching {
                        json.parseToJsonElement(raw).jsonObject["error"]
                            ?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull
                    }.getOrNull() ?: raw.take(180)
                    error("Groq HTTP ${response.code}: $detail")
                }
                val text = json.parseToJsonElement(raw).jsonObject["text"]
                    ?.jsonPrimitive?.contentOrNull
                    .orEmpty()
                    .trim()
                if (text.isEmpty()) error("Empty transcription returned")
                text
            }
        }
    }
}
