package com.nexo.vivigpt.core.common

import java.net.InetAddress
import java.net.URI

/**
 * Validates HTTP(S) URLs and rejects loopback/private/link-local addresses (SSRF protection).
 */
object PublicHttpAddresses {
    fun validatePublicHttpUrl(rawUrl: String): Result<URI> {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return Result.failure(IllegalArgumentException("Empty URL"))
        val uri = runCatching { URI(trimmed) }.getOrElse {
            return Result.failure(IllegalArgumentException("Malformed URL"))
        }
        val scheme = uri.scheme?.lowercase()
        if (scheme != "http" && scheme != "https") {
            return Result.failure(IllegalArgumentException("Unsupported scheme: $scheme"))
        }
        val host = uri.host?.lowercase()?.trim()
            ?: return Result.failure(IllegalArgumentException("Missing host"))
        if (host == "localhost" || host.endsWith(".local") || host.endsWith(".internal")) {
            return Result.failure(IllegalArgumentException("Private host rejected"))
        }
        val resolved = runCatching { InetAddress.getAllByName(host) }.getOrNull()
        if (resolved != null) {
            for (addr in resolved) {
                if (addr.isAnyLocalAddress ||
                    addr.isLoopbackAddress ||
                    addr.isLinkLocalAddress ||
                    addr.isSiteLocalAddress ||
                    addr.isMulticastAddress
                ) {
                    return Result.failure(IllegalArgumentException("Non-public address rejected"))
                }
            }
        }
        return Result.success(uri)
    }

    /**
     * Normalizes HTTP(S) image URLs for native Coil rendering without extra decoders:
     * converts Wikimedia/Wikipedia `File:` HTML links and raw non-thumbnail `.svg`
     * assets on `upload.wikimedia.org` to rasterized `Special:FilePath/<name>?width=960`
     * redirects, and upgrades Wikimedia hosts to HTTPS.
     */
    fun normalizeDisplayImageUrl(rawUrl: String): String {
        val safe = sanitizeHttpUrl(rawUrl) ?: return ""
        val uri = runCatching { URI(safe) }.getOrNull() ?: return safe
        val host = uri.host?.lowercase().orEmpty()
        val rawPath = uri.rawPath.orEmpty()
        val isWikiSite = host == "commons.wikimedia.org" || host.endsWith(".wikipedia.org") || host.endsWith(".wikimedia.org")

        if (isWikiSite) {
            val fileMarkerIdx = rawPath.indexOf("/wiki/File:", ignoreCase = true)
            if (fileMarkerIdx >= 0) {
                val fileName = rawPath.substring(fileMarkerIdx + "/wiki/File:".length).substringBefore('/')
                if (fileName.isNotBlank()) {
                    return "https://commons.wikimedia.org/wiki/Special:FilePath/$fileName?width=960"
                }
            }
            if (host == "upload.wikimedia.org" && rawPath.lowercase().endsWith(".svg") && "/thumb/" !in rawPath.lowercase()) {
                val fileName = rawPath.substringAfterLast('/')
                if (fileName.isNotBlank()) {
                    return "https://commons.wikimedia.org/wiki/Special:FilePath/$fileName?width=960"
                }
            }
            if (uri.scheme?.equals("http", ignoreCase = true) == true) {
                return "https://" + safe.removePrefix("http://").removePrefix("HTTP://")
            }
        }
        return safe
    }
}
