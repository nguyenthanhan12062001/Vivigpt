package com.nexo.vivigpt.feature.web.impl

import com.nexo.vivigpt.core.model.WebCitation
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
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
import java.net.URLDecoder
import java.net.URLEncoder

internal class WebSearchBackends(
    private val client: OkHttpClient,
    private val json: Json,
    private val requestSemaphore: Semaphore,
    private val browserUserAgent: String,
) {
    private val jsonMedia = "application/json".toMediaType()

    suspend fun searchWithProvider(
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

    suspend fun searchKeylessMulti(query: String, limit: Int): List<WebCitation> = coroutineScope {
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
            .distinctBy { WebPageParsingHelpers.canonicalKey(it.url) }
            .take(maxOf(limit * 2, 10))
    }

    fun extractViaTavily(url: String, apiKey: String): String {
        val firstKey = apiKey.split(',', '\n').map { it.trim() }.firstOrNull { it.isNotEmpty() }.orEmpty()
        if (firstKey.isEmpty()) error("Missing Tavily key")
        val payload = buildJsonObject {
            put("urls", buildJsonArray { add(url) })
        }
        val req = Request.Builder()
            .url("https://api.tavily.com/extract")
            .header("Authorization", "Bearer $firstKey")
            .post(payload.toString().toRequestBody(jsonMedia))
            .build()
        return client.newCall(req).execute().use { res ->
            val body = res.body?.string().orEmpty()
            if (!res.isSuccessful) error("Tavily extract HTTP ${res.code}")
            val first = json.parseToJsonElement(body).jsonObject["results"]?.jsonArray?.firstOrNull()?.jsonObject
            first?.get("raw_content")?.jsonPrimitive?.contentOrNull?.take(14_000)
                ?: error("Tavily extract returned empty")
        }
    }

    private fun searchDuckDuckGoHtml(query: String): List<WebCitation> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val req = Request.Builder()
            .url("https://html.duckduckgo.com/html/?q=$encoded")
            .header("User-Agent", browserUserAgent)
            .header("Accept", "text/html,application/xhtml+xml")
            .build()
        val html = client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return emptyList()
            res.body?.string().orEmpty()
        }
        val linkRegex = Regex("(?s)<a[^>]*class=\"[^\"]*result__a[^\"]*\"[^>]*href=\"([^\"]+)\"[^>]*>(.*?)</a>")
        val snippetRegex = Regex("(?s)class=\"[^\"]*result__snippet[^\"]*\"[^>]*>(.*?)</(?:a|div|span)>")
        val links = linkRegex.findAll(html).toList()
        val snippets = snippetRegex.findAll(html).map { WebPageParsingHelpers.stripHtml(it.groupValues[1]) }.toList()
        return links.mapIndexedNotNull { idx, match ->
            var href = match.groupValues[1]
            val uddg = Regex("[?&]uddg=([^&]+)").find(href)?.groupValues?.get(1)
            if (uddg != null) {
                href = runCatching { URLDecoder.decode(uddg, "UTF-8") }.getOrDefault(href)
            }
            if (!href.startsWith("http")) return@mapIndexedNotNull null
            val domain = WebPageParsingHelpers.domainOf(href)
            val title = WebPageParsingHelpers.stripHtml(match.groupValues[2]).ifBlank { domain }
            WebCitation(title = title, url = href, domain = domain, snippet = snippets.getOrElse(idx) { "" })
        }
    }

    private fun searchDuckDuckGoLite(query: String): List<WebCitation> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val req = Request.Builder()
            .url("https://lite.duckduckgo.com/lite/?q=$encoded")
            .header("User-Agent", browserUserAgent)
            .header("Accept", "text/html,application/xhtml+xml")
            .build()
        val html = client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return emptyList()
            res.body?.string().orEmpty()
        }
        val linkRegex = Regex("(?is)<a[^>]*class=['\"]result-link['\"][^>]*href=['\"]([^'\"]+)['\"][^>]*>(.*?)</a>")
        val snippetRegex = Regex("(?is)<td[^>]*class=['\"]result-snippet['\"][^>]*>(.*?)</td>")
        val links = linkRegex.findAll(html).toList()
        val snippets = snippetRegex.findAll(html).map { WebPageParsingHelpers.stripHtml(it.groupValues[1]) }.toList()
        return links.mapIndexedNotNull { idx, match ->
            var href = match.groupValues[1]
            val uddg = Regex("[?&]uddg=([^&]+)").find(href)?.groupValues?.get(1)
            if (uddg != null) {
                href = runCatching { URLDecoder.decode(uddg, "UTF-8") }.getOrDefault(href)
            }
            if (!href.startsWith("http")) return@mapIndexedNotNull null
            val domain = WebPageParsingHelpers.domainOf(href)
            val title = WebPageParsingHelpers.stripHtml(match.groupValues[2]).ifBlank { domain }
            WebCitation(title = title, url = href, domain = domain, snippet = snippets.getOrElse(idx) { "" })
        }
    }

    private fun searchBingHtml(query: String): List<WebCitation> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val req = Request.Builder()
            .url("https://www.bing.com/search?q=$encoded")
            .header("User-Agent", browserUserAgent)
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
            val domain = WebPageParsingHelpers.domainOf(href)
            WebCitation(
                title = WebPageParsingHelpers.stripHtml(linkMatch.groupValues[2]).ifBlank { domain },
                url = href,
                domain = domain,
                snippet = WebPageParsingHelpers.stripHtml(snippet),
            )
        }.toList()
    }

    private fun searchWikipedia(query: String): List<WebCitation> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val isVi = Regex("[àáạảãâầấậẩẫăằắặẳẵèéẹẻẽêềếệểễìíịỉĩòóọỏõôồốộổỗơờớợởỡùúụủũưừứựửữỳýỵỷỹđ]", RegexOption.IGNORE_CASE)
            .containsMatchIn(query)
        val lang = if (isVi) "vi" else "en"
        val url = "https://$lang.wikipedia.org/w/api.php?action=query&generator=search&gsrnamespace=0" +
            "&gsrsearch=$encoded&gsrlimit=4&prop=pageimages|extracts&piprop=thumbnail&pithumbsize=960" +
            "&exintro=1&explaintext=1&exchars=320&utf8=&format=json"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "ViviGPTAndroid/1.0 (https://vivigpt.app; contact@vivigpt.app)")
            .build()
        return client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return emptyList()
            val body = res.body?.string().orEmpty()
            val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return emptyList()
            val pagesObj = root["query"]?.jsonObject?.get("pages") as? JsonObject ?: return emptyList()
            pagesObj.values
                .mapNotNull { it as? JsonObject }
                .sortedBy { it["index"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: Int.MAX_VALUE }
                .mapNotNull { obj ->
                    val title = obj["title"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                    val snippet = WebPageParsingHelpers.stripHtml(obj["extract"]?.jsonPrimitive?.contentOrNull.orEmpty())
                    val thumb = obj["thumbnail"]?.let { it as? JsonObject }?.get("source")?.jsonPrimitive?.contentOrNull
                        ?.takeIf { it.startsWith("https://") || it.startsWith("http://") }.orEmpty()
                    val pageUrl = "https://$lang.wikipedia.org/wiki/${URLEncoder.encode(title.replace(' ', '_'), "UTF-8")}"
                    WebCitation(
                        title = title,
                        url = pageUrl,
                        domain = "$lang.wikipedia.org",
                        snippet = snippet,
                        imageUrl = thumb,
                    )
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
            .post(payload.toString().toRequestBody(jsonMedia))
            .build()
        return client.newCall(req).execute().use { res ->
            val body = res.body?.string().orEmpty()
            if (!res.isSuccessful) error("Tavily HTTP ${res.code}")
            val arr = json.parseToJsonElement(body).jsonObject["results"]?.jsonArray ?: JsonArray(emptyList())
            arr.mapNotNull { el ->
                val o = el as? JsonObject ?: return@mapNotNull null
                val link = o["url"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                val domain = WebPageParsingHelpers.domainOf(link)
                WebCitation(title = o["title"]?.jsonPrimitive?.contentOrNull ?: domain, url = link, domain = domain, snippet = o["content"]?.jsonPrimitive?.contentOrNull.orEmpty())
            }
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
            .post(payload.toString().toRequestBody(jsonMedia))
            .build()
        return client.newCall(req).execute().use { res ->
            val body = res.body?.string().orEmpty()
            if (!res.isSuccessful) error("Exa HTTP ${res.code}")
            val arr = json.parseToJsonElement(body).jsonObject["results"]?.jsonArray ?: JsonArray(emptyList())
            arr.mapNotNull { el ->
                val o = el as? JsonObject ?: return@mapNotNull null
                val link = o["url"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                val domain = WebPageParsingHelpers.domainOf(link)
                WebCitation(title = o["title"]?.jsonPrimitive?.contentOrNull ?: domain, url = link, domain = domain, snippet = o["summary"]?.jsonPrimitive?.contentOrNull.orEmpty())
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
                val domain = WebPageParsingHelpers.domainOf(link)
                WebCitation(
                    title = o["title"]?.jsonPrimitive?.contentOrNull ?: domain,
                    url = link,
                    domain = domain,
                    snippet = WebPageParsingHelpers.stripHtml(o["description"]?.jsonPrimitive?.contentOrNull.orEmpty()),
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
            .post(payload.toString().toRequestBody(jsonMedia))
            .build()
        return client.newCall(req).execute().use { res ->
            val body = res.body?.string().orEmpty()
            if (!res.isSuccessful) error("Serper HTTP ${res.code}")
            val arr = json.parseToJsonElement(body).jsonObject["organic"]?.jsonArray ?: JsonArray(emptyList())
            arr.mapNotNull { el ->
                val o = el as? JsonObject ?: return@mapNotNull null
                val link = o["link"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                val domain = WebPageParsingHelpers.domainOf(link)
                WebCitation(title = o["title"]?.jsonPrimitive?.contentOrNull ?: domain, url = link, domain = domain, snippet = o["snippet"]?.jsonPrimitive?.contentOrNull.orEmpty())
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
                val domain = WebPageParsingHelpers.domainOf(link)
                WebCitation(title = o["title"]?.jsonPrimitive?.contentOrNull ?: domain, url = link, domain = domain, snippet = o["snippet"]?.jsonPrimitive?.contentOrNull.orEmpty())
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
                val domain = WebPageParsingHelpers.domainOf(link)
                WebCitation(title = o["title"]?.jsonPrimitive?.contentOrNull ?: domain, url = link, domain = domain, snippet = o["description"]?.jsonPrimitive?.contentOrNull ?: o["content"]?.jsonPrimitive?.contentOrNull.orEmpty().take(320))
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
            .post(payload.toString().toRequestBody(jsonMedia))
            .build()
        return client.newCall(req).execute().use { res ->
            val body = res.body?.string().orEmpty()
            if (!res.isSuccessful) error("Firecrawl HTTP ${res.code}")
            val arr = json.parseToJsonElement(body).jsonObject["data"]?.jsonArray ?: JsonArray(emptyList())
            arr.mapNotNull { el ->
                val o = el as? JsonObject ?: return@mapNotNull null
                val link = o["url"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                val domain = WebPageParsingHelpers.domainOf(link)
                WebCitation(title = o["title"]?.jsonPrimitive?.contentOrNull ?: domain, url = link, domain = domain, snippet = o["description"]?.jsonPrimitive?.contentOrNull.orEmpty())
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
            .post(payload.toString().toRequestBody(jsonMedia))
            .build()
        return client.newCall(req).execute().use { res ->
            val body = res.body?.string().orEmpty()
            if (!res.isSuccessful) error("Perplexity HTTP ${res.code}")
            val root = json.parseToJsonElement(body).jsonObject
            val summary = root["choices"]?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("message")?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull.orEmpty()
            val citations = root["citations"]?.jsonArray ?: JsonArray(emptyList())
            citations.take(limit).mapIndexedNotNull { idx, el ->
                val link = el.jsonPrimitive.contentOrNull ?: return@mapIndexedNotNull null
                val domain = WebPageParsingHelpers.domainOf(link)
                WebCitation(
                    title = domain,
                    url = link,
                    domain = domain,
                    snippet = if (idx == 0) summary.take(450) else "",
                )
            }
        }
    }
}
