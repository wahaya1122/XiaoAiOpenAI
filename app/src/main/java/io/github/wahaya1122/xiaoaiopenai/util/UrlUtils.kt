package io.github.wahaya1122.xiaoaiopenai.util

import io.github.wahaya1122.xiaoaiopenai.domain.Protocol
import java.net.URI
import java.util.Locale

object UrlUtils {

    private val LOCAL_IPV4_REGEX = Regex(
        """^((127|10)\.\d{1,3}\.\d{1,3}\.\d{1,3}|192\.168\.\d{1,3}\.\d{1,3}|172\.(1[6-9]|2\d|3[0-1])\.\d{1,3}\.\d{1,3})$"""
    )

    fun isLocalOrLanUrl(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return false
        val candidate = if (trimmed.contains("://")) trimmed else "http://$trimmed"
        val host = extractHost(candidate)?.lowercase(Locale.ROOT) ?: return false
        val unbracketed = host.removePrefix("[").removeSuffix("]")
        return unbracketed == "localhost" ||
            unbracketed == "::1" ||
            unbracketed == "0:0:0:0:0:0:0:1" ||
            unbracketed.endsWith(".local") ||
            LOCAL_IPV4_REGEX.containsMatchIn(unbracketed)
    }

    fun normalizeBaseUrl(raw: String, protocol: Protocol): String {
        var url = raw.trim().trimEnd('/')
        if (url.isEmpty()) {
            url = protocol.defaultBaseUrl
        }
        if (!url.contains("://")) {
            val scheme = if (isLocalOrLanUrl(url)) "http://" else "https://"
            url = scheme + url.trimStart('/')
        }
        // Only strip the leaf endpoint segment so subpath proxies like /openai/v1/chat/completions keep /v1.
        url = when (protocol) {
            Protocol.ANTHROPIC -> url.removeSuffix("/messages")
            Protocol.OPENAI_RESPONSES -> url.removeSuffix("/responses")
            Protocol.OPENAI_CHAT -> url.removeSuffix("/chat/completions")
        }.trimEnd('/')

        val path = try {
            URI(url).path.orEmpty()
        } catch (_: Throwable) {
            ""
        }
        if (path.isEmpty() || path == "/") {
            url = "$url/v1"
        }
        return url
    }

    fun buildEndpoint(rawBase: String, protocol: Protocol): String {
        val base = normalizeBaseUrl(rawBase, protocol).trimEnd('/')
        return when (protocol) {
            Protocol.ANTHROPIC -> "$base/messages"
            Protocol.OPENAI_RESPONSES -> "$base/responses"
            Protocol.OPENAI_CHAT -> "$base/chat/completions"
        }
    }

    fun buildModelsEndpoint(rawBase: String, protocol: Protocol): String {
        return "${normalizeBaseUrl(rawBase, protocol).trimEnd('/')}/models"
    }

    private fun extractHost(url: String): String? {
        return try {
            URI(url).host?.takeIf { it.isNotBlank() }
        } catch (_: Throwable) {
            null
        } ?: url.substringAfter("://", "")
            .substringBefore("/")
            .substringBefore("?")
            .substringBefore("#")
            .let { authority ->
                val withoutUserInfo = authority.substringAfterLast("@")
                if (withoutUserInfo.startsWith("[")) {
                    withoutUserInfo.substringBefore("]") + "]"
                } else {
                    withoutUserInfo.substringBefore(":")
                }
            }
            .takeIf { it.isNotBlank() }
    }
}
