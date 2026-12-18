package io.github.wahaya1122.xiaoaiopenai.util

import io.github.wahaya1122.xiaoaiopenai.domain.Protocol
import java.net.URI

object UrlUtils {

    fun normalizeBaseUrl(raw: String, protocol: Protocol): String {
        var url = raw.trim().trimEnd('/')
        if (url.isEmpty()) {
            url = protocol.defaultBaseUrl
        }
        url = when (protocol) {
            Protocol.ANTHROPIC ->
                url.removeSuffix("/v1/messages").removeSuffix("/messages").trimEnd('/')
            Protocol.OPENAI_RESPONSES ->
                url.removeSuffix("/v1/responses").removeSuffix("/responses").trimEnd('/')
            Protocol.OPENAI_CHAT ->
                url.removeSuffix("/v1/chat/completions").removeSuffix("/chat/completions").trimEnd('/')
        }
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
}
