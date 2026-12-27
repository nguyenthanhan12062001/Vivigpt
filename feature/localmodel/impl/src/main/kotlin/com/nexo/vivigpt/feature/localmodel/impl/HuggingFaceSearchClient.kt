package com.nexo.vivigpt.feature.localmodel.impl

import com.nexo.vivigpt.core.model.HuggingFaceModelCandidate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

object HuggingFaceSearchClient {
    private val json = Json { ignoreUnknownKeys = true }
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    suspend fun searchGgufModels(query: String, limit: Int = 8): Result<List<HuggingFaceModelCandidate>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val trimmed = query.trim().ifBlank { "qwen3 gguf" }
                val encoded = URLEncoder.encode(trimmed, "UTF-8")
                val listUrl = "https://huggingface.co/api/models?search=$encoded&filter=gguf&sort=downloads&direction=-1&limit=$limit"
                val repos = fetchJsonArray(listUrl).mapNotNull { el ->
                    val obj = el.jsonObject
                    val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                    val downloads = obj["downloads"]?.jsonPrimitive?.longOrNull ?: 0L
                    val likes = obj["likes"]?.jsonPrimitive?.longOrNull ?: 0L
                    Triple(id, downloads, likes)
                }

                val candidates = mutableListOf<HuggingFaceModelCandidate>()
                for ((repoId, downloads, likes) in repos) {
                    val detailUrl = "https://huggingface.co/api/models/$repoId?blobs=true"
                    val detail = runCatching { fetchJsonObject(detailUrl) }.getOrNull() ?: continue
                    val siblings = detail["siblings"]?.jsonArray ?: continue
                    val ggufFiles = siblings.mapNotNull { sib ->
                        val sObj = sib.jsonObject
                        val fileName = sObj["rfilename"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                        if (!fileName.endsWith(".gguf", ignoreCase = true)) return@mapNotNull null
                        val size = sObj["size"]?.jsonPrimitive?.longOrNull
                            ?: sObj["lfs"]?.jsonObject?.get("size")?.jsonPrimitive?.longOrNull
                            ?: 0L
                        fileName to size
                    }
                    // Prefer compact mobile quantizations first (Q4_K_M, Q4_0, Q3_K_M, Q5_K_M)
                    val best = ggufFiles.sortedWith(
                        compareByDescending<Pair<String, Long>> { (name, _) ->
                            val upper = name.uppercase()
                            when {
                                "Q4_K_M" in upper -> 5
                                "Q4_K_S" in upper -> 4
                                "Q4_0" in upper -> 3
                                "Q3_K" in upper -> 2
                                "Q5_K" in upper -> 1
                                else -> 0
                            }
                        }.thenBy { (_, size) -> if (size <= 0L) Long.MAX_VALUE else size },
                    ).firstOrNull() ?: continue

                    val (fileName, sizeBytes) = best
                    val encodedFile = fileName.split("/").joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }
                    candidates += HuggingFaceModelCandidate(
                        repoId = repoId,
                        fileName = fileName,
                        downloadUrl = "https://huggingface.co/$repoId/resolve/main/$encodedFile?download=true",
                        sizeBytes = sizeBytes,
                        downloads = downloads,
                        likes = likes,
                    )
                }
                candidates
            }
        }

    private fun fetchJsonArray(url: String): JsonArray {
        val req = Request.Builder().url(url).header("Accept", "application/json").build()
        client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) error("HuggingFace HTTP ${res.code}")
            val raw = res.body?.string().orEmpty()
            return json.parseToJsonElement(raw).jsonArray
        }
    }

    private fun fetchJsonObject(url: String) =
        client.newCall(Request.Builder().url(url).header("Accept", "application/json").build()).execute().use { res ->
            if (!res.isSuccessful) error("HuggingFace HTTP ${res.code}")
            val raw = res.body?.string().orEmpty()
            json.parseToJsonElement(raw).jsonObject
        }
}
