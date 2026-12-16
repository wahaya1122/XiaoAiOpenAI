package io.github.wahaya1122.xiaoaiopenai.util

import io.github.wahaya1122.xiaoaiopenai.config.ConfigKeys
import java.net.URI

object UrlUtils {

    fun normalizeBaseUrl(raw: String, provider: String): String {
        var url = raw.trim().trimEnd('/')
        if (url.isEmpty()) {
            url = if (provider == ConfigKeys.PROVIDER_ANTHROPIC) {
                ConfigKeys.DEFAULT_ANTHROPIC_URL
            } else {
                ConfigKeys.DEFAULT_OPENAI_URL
            }
        }
        url = when (provider) {
            ConfigKeys.PROVIDER_ANTHROPIC ->
                url.removeSuffix("/v1/messages").removeSuffix("/messages").trimEnd('/')
            ConfigKeys.PROVIDER_OPENAI_RESPONSES ->
                url.removeSuffix("/v1/responses").removeSuffix("/responses").trimEnd('/')
            else ->
                url.removeSuffix("/v1/chat/completions").removeSuffix("/chat/completions").trimEnd('/')
        }
        val path = try {
            URI(url).path ?: ""
        } catch (_: Throwable) {
            ""
        }
        if (path.isEmpty() || path == "/") {
            url = "$url/v1"
        }
        return url
    }

    fun buildEndpoint(rawBase: String, provider: String): String {
        val base = normalizeBaseUrl(rawBase, provider).trimEnd('/')
        return when (provider) {
            ConfigKeys.PROVIDER_ANTHROPIC -> "$base/messages"
            ConfigKeys.PROVIDER_OPENAI_RESPONSES -> "$base/responses"
            else -> "$base/chat/completions"
        }
    }
}
