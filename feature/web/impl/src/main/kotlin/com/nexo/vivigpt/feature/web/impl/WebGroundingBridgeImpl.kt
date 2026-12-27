package com.nexo.vivigpt.feature.web.impl

import com.nexo.vivigpt.core.common.PublicHttpAddresses
import com.nexo.vivigpt.core.common.RetryAfterParser
import com.nexo.vivigpt.core.common.SearchPassages
import com.nexo.vivigpt.core.common.StructuredPageTextExtractor
import com.nexo.vivigpt.core.data.WebCacheRepository
import com.nexo.vivigpt.core.model.SearchDepth
import com.nexo.vivigpt.core.model.WebCitation
import com.nexo.vivigpt.feature.web.api.WebGroundingBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class WebGroundingBridgeImpl(
    private val webCacheRepository: WebCacheRepository? = null,
) : WebGroundingBridge {

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    private val json = Json { ignoreUnknownKeys = true }
    private val cacheLock = Any()
    private val searchCache = LinkedHashMap<String, Pair<Long, List<WebCitation>>>(32, 0.75f, true)
    private val pageCache = LinkedHashMap<String, Pair<Long, String>>(24, 0.75f, true)
    private val requestSemaphore = Semaphore(6)
    private val hostLastFetchMs = ConcurrentHashMap<String, Long>()
    private val hostCooldownUntilMs = ConcurrentHashMap<String, Long>()
    private val backends = WebSearchBackends(client, json, requestSemaphore, BROWSER_UA)

    override suspend fun search(
        query: String,
        depth: SearchDepth,
        providerId: String,
        apiKey: String,
    ): Result<List<WebCitation>> = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        if (depth == SearchDepth.OFF || cleanQuery.isEmpty()) {
            return@withContext Result.success(emptyList())
        }
        val targetCount = when (depth) {
            SearchDepth.OFF -> 0
            SearchDepth.INSTANT -> 5
            SearchDepth.AUTO -> 6
            SearchDepth.DEEP -> 12
            SearchDepth.DEEP_RESEARCH -> 20
            SearchDepth.MAX_RESEARCH -> 30
        }
        val normProvider = providerId.trim().lowercase().ifBlank { "keyless" }
        val cacheKey = "search|$normProvider|$targetCount|${cleanQuery.lowercase()}"

        synchronized(cacheLock) {
            searchCache[cacheKey]?.let { (ts, items) ->
                if (System.currentTimeMillis() - ts < SEARCH_TTL_MS && items.isNotEmpty()) {
                    return@withContext Result.success(items)
                }
            }
        }
        webCacheRepository?.getValid(cacheKey)?.let { rawCached ->
            val decoded = runCatching { json.decodeFromString<List<WebCitation>>(rawCached) }.getOrNull()
            if (!decoded.isNullOrEmpty()) {
                synchronized(cacheLock) { searchCache[cacheKey] = System.currentTimeMillis() to decoded }
                return@withContext Result.success(decoded)
            }
        }

        runCatching {
            val rawResults = if (normProvider == "keyless" || apiKey.isBlank()) {
                backends.searchKeylessMulti(cleanQuery, targetCount)
            } else {
                searchWithKeyFailover(normProvider, cleanQuery, targetCount, apiKey, depth != SearchDepth.INSTANT)
            }

            val deduped = rawResults
                .filter { it.url.startsWith("http://") || it.url.startsWith("https://") }
                .distinctBy { WebPageParsingHelpers.canonicalKey(it.url) }

            val ranked = if (deduped.size > 1) {
                val combinedTexts = deduped.map { "${it.title}. ${it.snippet}" }
                val topTexts = SearchPassages.topPassages(cleanQuery, combinedTexts, targetCount)
                val byText = deduped.associateBy { "${it.title}. ${it.snippet}" }
                topTexts.mapNotNull { byText[it] }.ifEmpty { deduped.take(targetCount) }
            } else {
                deduped.take(targetCount)
            }

            if (ranked.isNotEmpty()) {
                synchronized(cacheLock) {
                    if (searchCache.size >= 32) {
                        searchCache.keys.firstOrNull()?.let { searchCache.remove(it) }
                    }
                    searchCache[cacheKey] = System.currentTimeMillis() to ranked
                }
                runCatching {
                    webCacheRepository?.put(cacheKey, "search", json.encodeToString(ranked), SEARCH_TTL_MS)
                }
            }
            ranked
        }
    }

    override suspend fun fetchPage(url: String, tavilyExtractKey: String): Result<String> = withContext(Dispatchers.IO) {
        val validUri = PublicHttpAddresses.validatePublicHttpUrl(url).getOrElse { err ->
            return@withContext Result.failure(err)
        }
        val cleanUrl = validUri.toString()
        val cacheKey = "page|${WebPageParsingHelpers.canonicalKey(cleanUrl)}"

        synchronized(cacheLock) {
            pageCache[cacheKey]?.let { (ts, text) ->
                if (System.currentTimeMillis() - ts < PAGE_TTL_MS) {
                    return@withContext Result.success(text)
                }
            }
        }
        webCacheRepository?.getValid(cacheKey)?.let { cachedText ->
            if (cachedText.isNotBlank()) {
                synchronized(cacheLock) { pageCache[cacheKey] = System.currentTimeMillis() to cachedText }
                return@withContext Result.success(cachedText)
            }
        }

        runCatching {
            val host = validUri.host.orEmpty().lowercase()
            awaitHostPacing(host)

            if (host.endsWith("reddit.com") && "/comments/" in cleanUrl) {
                fetchRedditThreadStructured(cleanUrl)?.let { redditText ->
                    cachePageResult(cacheKey, redditText)
                    return@runCatching redditText
                }
            }

            val req = Request.Builder()
                .url(cleanUrl)
                .header("User-Agent", BROWSER_UA)
                .header("Accept", "text/html,application/xhtml+xml,text/plain;q=0.9,*/*;q=0.8")
                .build()

            val readable = executeWithSafeRedirects(req).use { res ->
                if (res.code == 429 || res.code == 403 || res.code == 503) {
                    val raw = res.body?.string().orEmpty()
                    val retrySec = RetryAfterParser.parseRetryAfterSeconds(res.header("Retry-After"), raw) ?: 30
                    hostCooldownUntilMs[host] = System.currentTimeMillis() + retrySec * 1_000L
                    if (tavilyExtractKey.isNotBlank() && WebPageParsingHelpers.isCloudflareOrJsWall(raw)) {
                        return@use backends.extractViaTavily(cleanUrl, tavilyExtractKey)
                    }
                    error("HTTP ${res.code}")
                }
                if (!res.isSuccessful) error("HTTP ${res.code}")
                val raw = res.body?.string().orEmpty().take(400_000)
                if (WebPageParsingHelpers.isCloudflareOrJsWall(raw)) {
                    if (tavilyExtractKey.isNotBlank()) {
                        return@use backends.extractViaTavily(cleanUrl, tavilyExtractKey)
                    }
                    error("Page requires JavaScript / Cloudflare verification")
                }
                val structuredJsonLd = WebPageParsingHelpers.extractJsonLdSummary(json, raw)
                val pageTitle = StructuredPageTextExtractor.extractTitle(raw)
                val metaDesc = StructuredPageTextExtractor.extractMetaDescription(raw)
                val ogImage = WebPageParsingHelpers.extractOgImageUrl(raw)
                val bodyText = StructuredPageTextExtractor.extractReadableText(raw, maxChars = 13_000)
                buildString {
                    if (pageTitle.isNotBlank()) append("Title: ").append(pageTitle).append('\n')
                    if (metaDesc.isNotBlank()) append("Description: ").append(metaDesc).append('\n')
                    if (ogImage.isNotBlank()) append("Image: ").append(ogImage).append('\n')
                    if (structuredJsonLd.isNotBlank()) {
                        append("[Structured Metadata]\n").append(structuredJsonLd).append("\n\n")
                    }
                    append(bodyText)
                }.trim().take(14_000)
            }

            if (readable.isBlank()) error("No readable text on page")
            cachePageResult(cacheKey, readable)
            readable
        }
    }

    override suspend fun verifySearchKey(providerId: String, apiKey: String): Result<String> = withContext(Dispatchers.IO) {
        val norm = providerId.trim().lowercase()
        if (norm == "keyless") {
            return@withContext runCatching {
                val items = backends.searchKeylessMulti("wikipedia", 2)
                "Keyless OK • ${items.size} results"
            }
        }
        val firstKey = apiKey.split(',', '\n').map { it.trim() }.firstOrNull { it.isNotEmpty() }
            ?: return@withContext Result.failure(IllegalArgumentException("API key is empty"))
        runCatching {
            val items = backends.searchWithProvider(norm, "OpenAI GPT", 2, firstKey, deep = false)
            "Verified (${items.size} results)"
        }
    }

    override suspend fun clearCache() {
        synchronized(cacheLock) {
            searchCache.clear()
            pageCache.clear()
        }
        runCatching { webCacheRepository?.clearAll() }
    }

    private suspend fun cachePageResult(cacheKey: String, text: String) {
        synchronized(cacheLock) {
            if (pageCache.size >= 24) {
                pageCache.keys.firstOrNull()?.let { pageCache.remove(it) }
            }
            pageCache[cacheKey] = System.currentTimeMillis() to text
        }
        runCatching { webCacheRepository?.put(cacheKey, "page", text, PAGE_TTL_MS) }
    }

    private suspend fun awaitHostPacing(host: String) {
        if (host.isBlank()) return
        val now = System.currentTimeMillis()
        val cooldownUntil = hostCooldownUntilMs[host] ?: 0L
        if (cooldownUntil > now) {
            val wait = (cooldownUntil - now).coerceAtMost(5_000L)
            if (wait > 0) delay(wait)
        }
        val last = hostLastFetchMs[host] ?: 0L
        val diff = System.currentTimeMillis() - last
        if (diff in 0 until HOST_PACE_MS) {
            delay(HOST_PACE_MS - diff)
        }
        hostLastFetchMs[host] = System.currentTimeMillis()
    }

    private suspend fun executeWithSafeRedirects(initialRequest: Request): Response {
        return requestSemaphore.withPermit {
            var currentReq = initialRequest
            for (hop in 0..MAX_REDIRECT_HOPS) {
                val res = client.newCall(currentReq).execute()
                if (res.code in setOf(301, 302, 303, 307, 308)) {
                    val location = res.header("Location")
                    res.close()
                    if (location.isNullOrBlank()) error("Redirect without Location header")
                    val resolvedUri = currentReq.url.toUri().resolve(location).toString()
                    val safeUri = PublicHttpAddresses.validatePublicHttpUrl(resolvedUri).getOrThrow()
                    currentReq = currentReq.newBuilder().url(safeUri.toString()).build()
                } else {
                    return@withPermit res
                }
            }
            error("Too many redirects (>$MAX_REDIRECT_HOPS)")
        }
    }

    private suspend fun searchWithKeyFailover(
        provider: String,
        query: String,
        limit: Int,
        rawApiKey: String,
        deep: Boolean,
    ): List<WebCitation> {
        val keys = rawApiKey.split(',', '\n').map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        var lastError: Throwable? = null
        for (key in keys) {
            val attempt = runCatching { backends.searchWithProvider(provider, query, limit, key, deep) }
            attempt.getOrNull()?.let { return it }
            lastError = attempt.exceptionOrNull()
        }
        if (lastError != null) throw lastError
        return backends.searchKeylessMulti(query, limit)
    }

    private suspend fun fetchRedditThreadStructured(cleanUrl: String): String? = runCatching {
        val base = cleanUrl.substringBefore('?').trimEnd('/')
        val jsonUrl = if (base.endsWith(".json")) base else "$base.json?limit=25"
        val req = Request.Builder().url(jsonUrl).header("User-Agent", "ViviGPTAndroid/1.0").build()
        executeWithSafeRedirects(req).use { res ->
            if (!res.isSuccessful) return@runCatching null
            val body = res.body?.string().orEmpty().take(300_000)
            val arr = json.parseToJsonElement(body) as? JsonArray ?: return@runCatching null
            val postObj = arr.getOrNull(0)?.jsonObject?.get("data")?.jsonObject?.get("children")?.jsonArray
                ?.firstOrNull()?.jsonObject?.get("data")?.jsonObject
            val commentsArr = arr.getOrNull(1)?.jsonObject?.get("data")?.jsonObject?.get("children")?.jsonArray
            buildString {
                postObj?.let { p ->
                    append("Reddit Thread: ").append(p["title"]?.jsonPrimitive?.contentOrNull.orEmpty()).append("\n")
                    val selfText = p["selftext"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    if (selfText.isNotBlank()) append(selfText.take(4000)).append("\n\n")
                }
                commentsArr?.take(12)?.forEachIndexed { idx, c ->
                    val cd = c.jsonObject["data"] as? JsonObject ?: return@forEachIndexed
                    val cBody = cd["body"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                    val author = cd["author"]?.jsonPrimitive?.contentOrNull ?: "user"
                    if (cBody.isNotBlank() && cBody != "[deleted]") {
                        append("${idx + 1}. u/$author: ${cBody.take(500)}\n")
                    }
                }
            }.trim().take(12_000).ifBlank { null }
        }
    }.getOrNull()

    private companion object {
        const val SEARCH_TTL_MS = 30 * 60_000L
        const val PAGE_TTL_MS = 6 * 60 * 60_000L
        const val HOST_PACE_MS = 1_000L
        const val MAX_REDIRECT_HOPS = 5
        const val BROWSER_UA =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/125.0.0.0 Mobile Safari/537.36"
    }
}
