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
}
