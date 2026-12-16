package io.github.wahaya1122.xiaoaiopenai.util

import io.github.wahaya1122.xiaoaiopenai.config.ConfigKeys
import org.junit.Assert.assertEquals
import org.junit.Test

class UrlUtilsTest {

    @Test
    fun normalizeBaseUrl_addsV1WhenMissingPath() {
        assertEquals(
            "https://api.openai.com/v1",
            UrlUtils.normalizeBaseUrl("https://api.openai.com", ConfigKeys.PROVIDER_OPENAI)
        )
        assertEquals(
            "https://api.anthropic.com/v1",
            UrlUtils.normalizeBaseUrl("https://api.anthropic.com/", ConfigKeys.PROVIDER_ANTHROPIC)
        )
    }

    @Test
    fun normalizeBaseUrl_stripsEndpointSuffixBeforeCheckingPath() {
        assertEquals(
            "https://example.com/v1",
            UrlUtils.normalizeBaseUrl("https://example.com/chat/completions", ConfigKeys.PROVIDER_OPENAI)
        )
        assertEquals(
            "https://example.com/v1",
            UrlUtils.normalizeBaseUrl("https://example.com/responses", ConfigKeys.PROVIDER_OPENAI_RESPONSES)
        )
        assertEquals(
            "https://example.com/v1",
            UrlUtils.normalizeBaseUrl("https://example.com/messages", ConfigKeys.PROVIDER_ANTHROPIC)
        )
    }

    @Test
    fun normalizeBaseUrl_preservesCustomPrefix() {
        assertEquals(
            "https://proxy.example.com/custom/openai",
            UrlUtils.normalizeBaseUrl("https://proxy.example.com/custom/openai/chat/completions", ConfigKeys.PROVIDER_OPENAI)
        )
    }

    @Test
    fun buildEndpoint_constructsConsistentFullUrls() {
        assertEquals(
            "https://example.com/v1/chat/completions",
            UrlUtils.buildEndpoint("https://example.com/chat/completions", ConfigKeys.PROVIDER_OPENAI)
        )
        assertEquals(
            "https://example.com/v1/responses",
            UrlUtils.buildEndpoint("https://example.com", ConfigKeys.PROVIDER_OPENAI_RESPONSES)
        )
        assertEquals(
            "https://api.anthropic.com/v1/messages",
            UrlUtils.buildEndpoint("", ConfigKeys.PROVIDER_ANTHROPIC)
        )
    }
}
