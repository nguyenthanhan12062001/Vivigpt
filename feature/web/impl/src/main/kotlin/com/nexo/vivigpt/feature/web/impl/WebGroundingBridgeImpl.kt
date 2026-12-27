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
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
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
                searchKeylessMulti(cleanQuery, targetCount)
            } else {
                searchWithKeyFailover(normProvider, cleanQuery, targetCount, apiKey, depth != SearchDepth.INSTANT)
            }

            val deduped = rawResults
                .filter { it.url.startsWith("http://") || it.url.startsWith("https://") }
                .distinctBy { canonicalKey(it.url) }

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
        val cacheKey = "page|${canonicalKey(cleanUrl)}"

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

            // Dedicated structured Reddit JSON API if thread URL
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
                    if (tavilyExtractKey.isNotBlank() && isCloudflareOrJsWall(raw)) {
                        return@use extractViaTavily(cleanUrl, tavilyExtractKey)
                    }
                    error("HTTP ${res.code}")
                }
                if (!res.isSuccessful) error("HTTP ${res.code}")
                val raw = res.body?.string().orEmpty().take(400_000)
                if (isCloudflareOrJsWall(raw)) {
                    if (tavilyExtractKey.isNotBlank()) {
                        return@use extractViaTavily(cleanUrl, tavilyExtractKey)
                    }
                    error("Page requires JavaScript / Cloudflare verification")
                }
                val structuredJsonLd = extractJsonLdSummary(raw)
                val pageTitle = StructuredPageTextExtractor.extractTitle(raw)
                val metaDesc = StructuredPageTextExtractor.extractMetaDescription(raw)
                val ogImage = extractOgImageUrl(raw)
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
                val items = searchKeylessMulti("wikipedia", 2)
                "Keyless OK • ${items.size} results"
            }
        }
        val firstKey = apiKey.split(',', '\n').map { it.trim() }.firstOrNull { it.isNotEmpty() }
            ?: return@withContext Result.failure(IllegalArgumentException("API key is empty"))
        runCatching {
            val items = searchWithProvider(norm, "OpenAI GPT", 2, firstKey, deep = false)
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
            val attempt = runCatching { searchWithProvider(provider, query, limit, key, deep) }
            attempt.getOrNull()?.let { return it }
            lastError = attempt.exceptionOrNull()
        }
        if (lastError != null) throw lastError
        return searchKeylessMulti(query, limit)
    }

    private suspend fun searchWithProvider(
        provider: String,
        query: String,
        limit: Int,
        apiKey: String,
        deep: Boolean,
    ): List<WebCitation> = requestSemaphore.withPermit {
        when (provider) {
            "tavily" -> searchTavily(query, limit, apiKey, deep)
            "exa" -> searchExa(query, limit, apiKey)
            "brave" -> searchBraveApi(query, limit, apiKey)
            "serper" -> searchSerper(query, limit, apiKey)
            "serpapi" -> searchSerpApi(query, limit, apiKey)
            "jina" -> searchJina(query, limit, apiKey)
            "firecrawl" -> searchFirecrawl(query, limit, apiKey)
            "perplexity" -> searchPerplexity(query, limit, apiKey)
            else -> searchKeylessMulti(query, limit)
        }
    }

    private suspend fun searchKeylessMulti(query: String, limit: Int): List<WebCitation> = coroutineScope {
        val ddgJob = async { runCatching { requestSemaphore.withPermit { searchDuckDuckGoHtml(query) } }.getOrDefault(emptyList()) }
        val wikiJob = async { runCatching { requestSemaphore.withPermit { searchWikipedia(query) } }.getOrDefault(emptyList()) }
        val ddgResults = ddgJob.await()
        val wikiResults = wikiJob.await()
        val generalResults = ddgResults.toMutableList()
        if (generalResults.size < 3) {
            val liteResults = runCatching { requestSemaphore.withPermit { searchDuckDuckGoLite(query) } }.getOrDefault(emptyList())
            generalResults += liteResults
        }
        if (generalResults.size < 3) {
            val bingResults = runCatching { requestSemaphore.withPermit { searchBingHtml(query) } }.getOrDefault(emptyList())
            generalResults += bingResults
        }
        (generalResults + wikiResults)
            .distinctBy { canonicalKey(it.url) }
            .take(maxOf(limit * 2, 10))
    }

    private fun searchDuckDuckGoHtml(query: String): List<WebCitation> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val req = Request.Builder()
            .url("https://html.duckduckgo.com/html/?q=$encoded")
            .header("User-Agent", BROWSER_UA)
            .header("Accept", "text/html,application/xhtml+xml")
            .build()
        val html = client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return emptyList()
            res.body?.string().orEmpty()
        }
        val linkRegex = Regex("(?s)<a[^>]*class=\"[^\"]*result__a[^\"]*\"[^>]*href=\"([^\"]+)\"[^>]*>(.*?)</a>")
        val snippetRegex = Regex("(?s)class=\"[^\"]*result__snippet[^\"]*\"[^>]*>(.*?)</(?:a|div|span)>")
        val links = linkRegex.findAll(html).toList()
        val snippets = snippetRegex.findAll(html).map { stripHtml(it.groupValues[1]) }.toList()
        return links.mapIndexedNotNull { idx, match ->
            var href = match.groupValues[1]
            val uddg = Regex("[?&]uddg=([^&]+)").find(href)?.groupValues?.get(1)
            if (uddg != null) {
                href = runCatching { URLDecoder.decode(uddg, "UTF-8") }.getOrDefault(href)
            }
            if (!href.startsWith("http")) return@mapIndexedNotNull null
            val title = stripHtml(match.groupValues[2]).ifBlank { domainOf(href) }
            WebCitation(title = title, url = href, domain = domainOf(href), snippet = snippets.getOrElse(idx) { "" })
        }
    }

    private fun searchDuckDuckGoLite(query: String): List<WebCitation> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val req = Request.Builder()
            .url("https://lite.duckduckgo.com/lite/?q=$encoded")
            .header("User-Agent", BROWSER_UA)
            .header("Accept", "text/html,application/xhtml+xml")
            .build()
        val html = client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return emptyList()
            res.body?.string().orEmpty()
        }
        val linkRegex = Regex("(?is)<a[^>]*class=['\"]result-link['\"][^>]*href=['\"]([^'\"]+)['\"][^>]*>(.*?)</a>")
        val snippetRegex = Regex("(?is)<td[^>]*class=['\"]result-snippet['\"][^>]*>(.*?)</td>")
        val links = linkRegex.findAll(html).toList()
        val snippets = snippetRegex.findAll(html).map { stripHtml(it.groupValues[1]) }.toList()
        return links.mapIndexedNotNull { idx, match ->
            var href = match.groupValues[1]
            val uddg = Regex("[?&]uddg=([^&]+)").find(href)?.groupValues?.get(1)
            if (uddg != null) {
                href = runCatching { URLDecoder.decode(uddg, "UTF-8") }.getOrDefault(href)
            }
            if (!href.startsWith("http")) return@mapIndexedNotNull null
            val title = stripHtml(match.groupValues[2]).ifBlank { domainOf(href) }
            WebCitation(title = title, url = href, domain = domainOf(href), snippet = snippets.getOrElse(idx) { "" })
        }
    }

    private fun searchBingHtml(query: String): List<WebCitation> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val req = Request.Builder()
            .url("https://www.bing.com/search?q=$encoded")
            .header("User-Agent", BROWSER_UA)
            .header("Accept", "text/html")
            .build()
        val html = client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return emptyList()
            res.body?.string().orEmpty()
        }
        val itemRegex = Regex("(?s)<li class=\"b_algo\".*?</li>")
        return itemRegex.findAll(html).mapNotNull { item ->
            val block = item.value
            val linkMatch = Regex("<h2><a[^>]*href=\"([^\"]+)\"[^>]*>(.*?)</a>").find(block) ?: return@mapNotNull null
            val href = linkMatch.groupValues[1]
            if (!href.startsWith("http")) return@mapNotNull null
            val snippet = Regex("(?s)<p[^>]*>(.*?)</p>").find(block)?.groupValues?.get(1).orEmpty()
            WebCitation(title = stripHtml(linkMatch.groupValues[2]).ifBlank { domainOf(href) }, url = href, domain = domainOf(href), snippet = stripHtml(snippet))
        }.toList()
    }

    private fun searchWikipedia(query: String): List<WebCitation> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val isVi = Regex("[àáạảãâầấậẩẫăằắặẳẵèéẹẻẽêềếệểễìíịỉĩòóọỏõôồốộổỗơờớợởỡùúụủũưừứựửữỳýỵỷỹđ]", RegexOption.IGNORE_CASE)
            .containsMatchIn(query)
        val lang = if (isVi) "vi" else "en"
        val url = "https://$lang.wikipedia.org/w/api.php?action=query&list=search&srsearch=$encoded&utf8=&format=json&srlimit=4"
        val req = Request.Builder().url(url).header("User-Agent", "ViviGPTAndroid/1.0").build()
        return client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return emptyList()
            val body = res.body?.string().orEmpty()
            val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return emptyList()
            val items = root["query"]?.jsonObject?.get("search")?.jsonArray ?: return emptyList()
            items.mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                val title = obj["title"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                val snippet = stripHtml(obj["snippet"]?.jsonPrimitive?.contentOrNull.orEmpty())
                val pageUrl = "https://$lang.wikipedia.org/wiki/${URLEncoder.encode(title.replace(' ', '_'), "UTF-8")}"
                WebCitation(title = title, url = pageUrl, domain = "$lang.wikipedia.org", snippet = snippet)
            }
        }
    }

    private fun searchTavily(query: String, limit: Int, apiKey: String, deep: Boolean): List<WebCitation> {
        val payload = buildJsonObject {
            put("query", query)
            put("max_results", limit.coerceIn(1, 20))
            put("search_depth", if (deep) "advanced" else "basic")
        }
        val req = Request.Builder()
            .url("https://api.tavily.com/search")
            .header("Authorization", "Bearer $apiKey")
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .build()
        return client.newCall(req).execute().use { res ->
            val body = res.body?.string().orEmpty()
            if (!res.isSuccessful) error("Tavily HTTP ${res.code}")
            val arr = json.parseToJsonElement(body).jsonObject["results"]?.jsonArray ?: JsonArray(emptyList())
            arr.mapNotNull { el ->
                val o = el as? JsonObject ?: return@mapNotNull null
                val link = o["url"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                WebCitation(title = o["title"]?.jsonPrimitive?.contentOrNull ?: domainOf(link), url = link, domain = domainOf(link), snippet = o["content"]?.jsonPrimitive?.contentOrNull.orEmpty())
            }
        }
    }

    private fun extractViaTavily(url: String, apiKey: String): String {
        val firstKey = apiKey.split(',', '\n').map { it.trim() }.firstOrNull { it.isNotEmpty() }.orEmpty()
        if (firstKey.isEmpty()) error("Missing Tavily key")
        val payload = buildJsonObject {
            put("urls", buildJsonArray { add(url) })
        }
        val req = Request.Builder()
            .url("https://api.tavily.com/extract")
            .header("Authorization", "Bearer $firstKey")
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .build()
        return client.newCall(req).execute().use { res ->
            val body = res.body?.string().orEmpty()
            if (!res.isSuccessful) error("Tavily extract HTTP ${res.code}")
            val first = json.parseToJsonElement(body).jsonObject["results"]?.jsonArray?.firstOrNull()?.jsonObject
            first?.get("raw_content")?.jsonPrimitive?.contentOrNull?.take(14_000)
                ?: error("Tavily extract returned empty")
        }
    }

    private fun searchExa(query: String, limit: Int, apiKey: String): List<WebCitation> {
        val payload = buildJsonObject {
            put("query", query)
            put("type", "auto")
            put("numResults", limit.coerceIn(1, 20))
        }
        val req = Request.Builder()
            .url("https://api.exa.ai/search")
            .header("x-api-key", apiKey)
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .build()
        return client.newCall(req).execute().use { res ->
            val body = res.body?.string().orEmpty()
            if (!res.isSuccessful) error("Exa HTTP ${res.code}")
            val arr = json.parseToJsonElement(body).jsonObject["results"]?.jsonArray ?: JsonArray(emptyList())
            arr.mapNotNull { el ->
                val o = el as? JsonObject ?: return@mapNotNull null
                val link = o["url"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                WebCitation(title = o["title"]?.jsonPrimitive?.contentOrNull ?: domainOf(link), url = link, domain = domainOf(link), snippet = o["summary"]?.jsonPrimitive?.contentOrNull.orEmpty())
            }
        }
    }

    private fun searchBraveApi(query: String, limit: Int, apiKey: String): List<WebCitation> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val req = Request.Builder()
            .url("https://api.search.brave.com/res/v1/web/search?q=$encoded&count=${limit.coerceIn(1, 20)}")
            .header("Accept", "application/json")
            .header("X-Subscription-Token", apiKey)
            .build()
        return client.newCall(req).execute().use { res ->
            val body = res.body?.string().orEmpty()
            if (!res.isSuccessful) error("Brave HTTP ${res.code}")
            val arr = json.parseToJsonElement(body).jsonObject["web"]?.jsonObject?.get("results")?.jsonArray ?: JsonArray(emptyList())
            arr.mapNotNull { el ->
                val o = el as? JsonObject ?: return@mapNotNull null
                val link = o["url"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                val thumb = o["thumbnail"]?.let { it as? JsonObject }?.get("src")?.jsonPrimitive?.contentOrNull
                    ?.takeIf { it.startsWith("https://") || it.startsWith("http://") }.orEmpty()
                WebCitation(
                    title = o["title"]?.jsonPrimitive?.contentOrNull ?: domainOf(link),
                    url = link,
                    domain = domainOf(link),
                    snippet = stripHtml(o["description"]?.jsonPrimitive?.contentOrNull.orEmpty()),
                    imageUrl = thumb,
                )
            }
        }
    }

    private fun searchSerper(query: String, limit: Int, apiKey: String): List<WebCitation> {
        val payload = buildJsonObject {
            put("q", query)
            put("num", limit.coerceIn(1, 20))
        }
        val req = Request.Builder()
            .url("https://google.serper.dev/search")
            .header("X-API-KEY", apiKey)
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .build()
        return client.newCall(req).execute().use { res ->
            val body = res.body?.string().orEmpty()
            if (!res.isSuccessful) error("Serper HTTP ${res.code}")
            val arr = json.parseToJsonElement(body).jsonObject["organic"]?.jsonArray ?: JsonArray(emptyList())
            arr.mapNotNull { el ->
                val o = el as? JsonObject ?: return@mapNotNull null
                val link = o["link"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                WebCitation(title = o["title"]?.jsonPrimitive?.contentOrNull ?: domainOf(link), url = link, domain = domainOf(link), snippet = o["snippet"]?.jsonPrimitive?.contentOrNull.orEmpty())
            }
        }
    }

    private fun searchSerpApi(query: String, limit: Int, apiKey: String): List<WebCitation> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val encodedKey = URLEncoder.encode(apiKey, "UTF-8")
        val req = Request.Builder()
            .url("https://serpapi.com/search.json?q=$encoded&num=${limit.coerceIn(1, 20)}&api_key=$encodedKey")
            .header("Accept", "application/json")
            .build()
        return client.newCall(req).execute().use { res ->
            val body = res.body?.string().orEmpty()
            if (!res.isSuccessful) error("SerpAPI HTTP ${res.code}")
            val arr = json.parseToJsonElement(body).jsonObject["organic_results"]?.jsonArray ?: JsonArray(emptyList())
            arr.mapNotNull { el ->
                val o = el as? JsonObject ?: return@mapNotNull null
                val link = o["link"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                WebCitation(title = o["title"]?.jsonPrimitive?.contentOrNull ?: domainOf(link), url = link, domain = domainOf(link), snippet = o["snippet"]?.jsonPrimitive?.contentOrNull.orEmpty())
            }
        }
    }

    private fun searchJina(query: String, limit: Int, apiKey: String): List<WebCitation> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val builder = Request.Builder()
            .url("https://s.jina.ai/?q=$encoded")
            .header("Accept", "application/json")
        if (apiKey.isNotBlank()) builder.header("Authorization", "Bearer $apiKey")
        return client.newCall(builder.build()).execute().use { res ->
            val body = res.body?.string().orEmpty()
            if (!res.isSuccessful) error("Jina HTTP ${res.code}")
            val arr = json.parseToJsonElement(body).jsonObject["data"]?.jsonArray ?: JsonArray(emptyList())
            arr.take(limit).mapNotNull { el ->
                val o = el as? JsonObject ?: return@mapNotNull null
                val link = o["url"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                WebCitation(title = o["title"]?.jsonPrimitive?.contentOrNull ?: domainOf(link), url = link, domain = domainOf(link), snippet = o["description"]?.jsonPrimitive?.contentOrNull ?: o["content"]?.jsonPrimitive?.contentOrNull.orEmpty().take(320))
            }
        }
    }

    private fun searchFirecrawl(query: String, limit: Int, apiKey: String): List<WebCitation> {
        val payload = buildJsonObject {
            put("query", query)
            put("limit", limit.coerceIn(1, 20))
        }
        val req = Request.Builder()
            .url("https://api.firecrawl.dev/v1/search")
            .header("Authorization", "Bearer $apiKey")
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .build()
        return client.newCall(req).execute().use { res ->
            val body = res.body?.string().orEmpty()
            if (!res.isSuccessful) error("Firecrawl HTTP ${res.code}")
            val arr = json.parseToJsonElement(body).jsonObject["data"]?.jsonArray ?: JsonArray(emptyList())
            arr.mapNotNull { el ->
                val o = el as? JsonObject ?: return@mapNotNull null
                val link = o["url"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                WebCitation(title = o["title"]?.jsonPrimitive?.contentOrNull ?: domainOf(link), url = link, domain = domainOf(link), snippet = o["description"]?.jsonPrimitive?.contentOrNull.orEmpty())
            }
        }
    }

    private fun searchPerplexity(query: String, limit: Int, apiKey: String): List<WebCitation> {
        val payload = buildJsonObject {
            put("model", "sonar")
            put("messages", buildJsonArray { add(buildJsonObject { put("role", "user"); put("content", query) }) })
        }
        val req = Request.Builder()
            .url("https://api.perplexity.ai/chat/completions")
            .header("Authorization", "Bearer $apiKey")
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .build()
        return client.newCall(req).execute().use { res ->
            val body = res.body?.string().orEmpty()
            if (!res.isSuccessful) error("Perplexity HTTP ${res.code}")
            val root = json.parseToJsonElement(body).jsonObject
            val summary = root["choices"]?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("message")?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull.orEmpty()
            val citations = root["citations"]?.jsonArray ?: JsonArray(emptyList())
            val out = citations.take(limit).mapIndexedNotNull { idx, el ->
                val link = el.jsonPrimitive.contentOrNull ?: return@mapIndexedNotNull null
                WebCitation(
                    title = domainOf(link),
                    url = link,
                    domain = domainOf(link),
                    snippet = if (idx == 0) summary.take(450) else "",
                )
            }
            out
        }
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

    private fun extractJsonLdSummary(html: String): String {
        val regex = Regex("(?is)<script[^>]*type=\"application/ld\\+json\"[^>]*>(.*?)</script>")
        val pieces = mutableListOf<String>()
        for (m in regex.findAll(html).take(2)) {
            val raw = m.groupValues[1].trim()
            val obj = runCatching { json.parseToJsonElement(raw) as? JsonObject }.getOrNull() ?: continue
            val headline = obj["headline"]?.jsonPrimitive?.contentOrNull ?: obj["name"]?.jsonPrimitive?.contentOrNull
            val desc = obj["description"]?.jsonPrimitive?.contentOrNull
            val published = obj["datePublished"]?.jsonPrimitive?.contentOrNull
            if (!headline.isNullOrBlank()) pieces += "Headline: $headline"
            if (!published.isNullOrBlank()) pieces += "Published: $published"
            if (!desc.isNullOrBlank()) pieces += "Summary: ${desc.take(320)}"
        }
        return pieces.joinToString("\n")
    }

    private fun extractOgImageUrl(html: String): String {
        val patterns = listOf(
            Regex("""(?is)<meta[^>]+(?:property|name)=["']og:image(?::secure_url)?["'][^>]+content=["'](https?://[^"']+)["']"""),
            Regex("""(?is)<meta[^>]+content=["'](https?://[^"']+)["'][^>]+(?:property|name)=["']og:image(?::secure_url)?["']"""),
            Regex("""(?is)<meta[^>]+(?:property|name)=["']twitter:image["'][^>]+content=["'](https?://[^"']+)["']"""),
            Regex("""(?is)<meta[^>]+content=["'](https?://[^"']+)["'][^>]+(?:property|name)=["']twitter:image["']"""),
        )
        for (regex in patterns) {
            val rawUrl = regex.find(html)?.groupValues?.getOrNull(1)?.trim() ?: continue
            if (PublicHttpAddresses.validatePublicHttpUrl(rawUrl).isSuccess) {
                return rawUrl
            }
        }
        return ""
    }

    private fun isCloudflareOrJsWall(raw: String): Boolean {
        if (raw.isBlank()) return false
        val lower = raw.lowercase()
        return ("just a moment..." in lower && "cloudflare" in lower) ||
            "cf-browser-verification" in lower ||
            "enable javascript and cookies to continue" in lower ||
            ("checking your browser before accessing" in lower)
    }

    private fun htmlToReadableText(html: String): String {
        val cleaned = html
            .replace(Regex("(?is)<script[^>]*>.*?</script>"), " ")
            .replace(Regex("(?is)<style[^>]*>.*?</style>"), " ")
            .replace(Regex("(?is)<noscript[^>]*>.*?</noscript>"), " ")
            .replace(Regex("(?is)<(br|p|div|li|h[1-6]|tr)[^>]*>"), "\n")
        return stripHtml(cleaned)
            .lines()
            .map { it.trim() }
            .filter { it.length >= 2 }
            .joinToString("\n")
    }

    private fun stripHtml(s: String): String = s
        .replace(Regex("<[^>]+>"), "")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&#x27;", "'")
        .replace("&nbsp;", " ")
        .replace(Regex("[ \\t]+"), " ")
        .trim()

    private fun domainOf(rawUrl: String): String =
        runCatching { URI(rawUrl).host.orEmpty().removePrefix("www.") }.getOrDefault(rawUrl)

    private fun canonicalKey(rawUrl: String): String =
        rawUrl.substringBefore('#').trimEnd('/').lowercase()

    private companion object {
        val JSON_MEDIA = "application/json".toMediaType()
        const val SEARCH_TTL_MS = 30 * 60_000L
        const val PAGE_TTL_MS = 6 * 60 * 60_000L
        const val HOST_PACE_MS = 1_000L
        const val MAX_REDIRECT_HOPS = 5
        const val BROWSER_UA =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/125.0.0.0 Mobile Safari/537.36"
    }
}
