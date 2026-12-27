package com.nexo.vivigpt.feature.web.impl

import com.nexo.vivigpt.core.common.PublicHttpAddresses
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.net.URI

internal object WebPageParsingHelpers {
    fun extractJsonLdSummary(json: Json, html: String): String {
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

    fun extractOgImageUrl(html: String): String {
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

    fun isCloudflareOrJsWall(raw: String): Boolean {
        if (raw.isBlank()) return false
        val lower = raw.lowercase()
        return ("just a moment..." in lower && "cloudflare" in lower) ||
            "cf-browser-verification" in lower ||
            "enable javascript and cookies to continue" in lower ||
            ("checking your browser before accessing" in lower)
    }

    fun stripHtml(s: String): String = s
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

    fun domainOf(rawUrl: String): String =
        runCatching { URI(rawUrl).host.orEmpty().removePrefix("www.") }.getOrDefault(rawUrl)

    fun canonicalKey(rawUrl: String): String =
        rawUrl.substringBefore('#').trimEnd('/').lowercase()
}
