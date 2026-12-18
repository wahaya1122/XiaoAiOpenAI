package io.github.wahaya1122.xiaoaiopenai.util

import io.github.wahaya1122.xiaoaiopenai.domain.Protocol
import org.junit.Assert.assertEquals
import org.junit.Test

class UrlUtilsTest {

    @Test
    fun normalizeBaseUrl_addsV1WhenMissingPath() {
        assertEquals(
            "https://api.openai.com/v1",
            UrlUtils.normalizeBaseUrl("https://api.openai.com", Protocol.OPENAI_CHAT)
        )
        assertEquals(
            "https://api.anthropic.com/v1",
            UrlUtils.normalizeBaseUrl("https://api.anthropic.com/", Protocol.ANTHROPIC)
        )
    }

    @Test
    fun normalizeBaseUrl_stripsEndpointSuffixBeforeCheckingPath() {
        assertEquals(
            "https://example.com/v1",
            UrlUtils.normalizeBaseUrl("https://example.com/chat/completions", Protocol.OPENAI_CHAT)
        )
        assertEquals(
            "https://example.com/v1",
            UrlUtils.normalizeBaseUrl("https://example.com/responses", Protocol.OPENAI_RESPONSES)
        )
        assertEquals(
            "https://example.com/v1",
            UrlUtils.normalizeBaseUrl("https://example.com/messages", Protocol.ANTHROPIC)
        )
    }

    @Test
    fun normalizeBaseUrl_preservesCustomPrefix() {
        assertEquals(
            "https://proxy.example.com/custom/openai",
            UrlUtils.normalizeBaseUrl("https://proxy.example.com/custom/openai/chat/completions", Protocol.OPENAI_CHAT)
        )
    }

    @Test
    fun buildEndpoint_constructsConsistentFullUrls() {
        assertEquals(
            "https://example.com/v1/chat/completions",
            UrlUtils.buildEndpoint("https://example.com/chat/completions", Protocol.OPENAI_CHAT)
        )
        assertEquals(
            "https://example.com/v1/responses",
            UrlUtils.buildEndpoint("https://example.com", Protocol.OPENAI_RESPONSES)
        )
        assertEquals(
            "https://api.anthropic.com/v1/messages",
            UrlUtils.buildEndpoint("", Protocol.ANTHROPIC)
        )
        assertEquals(
            "https://example.com/v1/models",
            UrlUtils.buildModelsEndpoint("https://example.com", Protocol.OPENAI_CHAT)
        )
    }
}
