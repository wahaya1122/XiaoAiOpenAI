package io.github.wahaya1122.xiaoaiopenai.util

import io.github.wahaya1122.xiaoaiopenai.domain.Protocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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
    fun normalizeBaseUrl_stripsOnlyLeafEndpointAndPreservesSubpathV1() {
        assertEquals(
            "https://example.com/v1",
            UrlUtils.normalizeBaseUrl("https://example.com/chat/completions", Protocol.OPENAI_CHAT)
        )
        assertEquals(
            "https://proxy.example.com/openai/v1",
            UrlUtils.normalizeBaseUrl("https://proxy.example.com/openai/v1/chat/completions", Protocol.OPENAI_CHAT)
        )
        assertEquals(
            "https://proxy.example.com/gw/v1",
            UrlUtils.normalizeBaseUrl("https://proxy.example.com/gw/v1/responses", Protocol.OPENAI_RESPONSES)
        )
        assertEquals(
            "https://proxy.example.com/claude/v1",
            UrlUtils.normalizeBaseUrl("https://proxy.example.com/claude/v1/messages", Protocol.ANTHROPIC)
        )
    }

    @Test
    fun normalizeBaseUrl_autoPrependsSchemeAndPreservesCustomPrefix() {
        assertEquals(
            "https://proxy.example.com/custom/openai",
            UrlUtils.normalizeBaseUrl("proxy.example.com/custom/openai/chat/completions", Protocol.OPENAI_CHAT)
        )
        assertEquals(
            "http://192.168.1.10:11434/v1",
            UrlUtils.normalizeBaseUrl("192.168.1.10:11434", Protocol.OPENAI_CHAT)
        )
    }

    @Test
    fun isLocalOrLanUrl_detectsLoopbackAndPrivateRanges() {
        assertTrue(UrlUtils.isLocalOrLanUrl("http://localhost:11434/v1"))
        assertTrue(UrlUtils.isLocalOrLanUrl("http://127.0.0.1:8000/v1"))
        assertTrue(UrlUtils.isLocalOrLanUrl("http://[::1]:8080/v1"))
        assertTrue(UrlUtils.isLocalOrLanUrl("http://192.168.31.50:11434/v1"))
        assertTrue(UrlUtils.isLocalOrLanUrl("http://10.0.0.5:3000/v1"))
        assertTrue(UrlUtils.isLocalOrLanUrl("http://172.16.0.9:11434/v1"))
        assertTrue(UrlUtils.isLocalOrLanUrl("http://172.31.255.1:11434/v1"))
        assertTrue(UrlUtils.isLocalOrLanUrl("http://ollama.local:11434/v1"))

        assertFalse(UrlUtils.isLocalOrLanUrl("https://api.openai.com/v1"))
        assertFalse(UrlUtils.isLocalOrLanUrl("http://172.32.0.1:11434/v1"))
        assertFalse(UrlUtils.isLocalOrLanUrl("https://192.168.1.1.example.com/v1"))
    }

    @Test
    fun buildEndpoint_constructsConsistentFullUrls() {
        assertEquals(
            "https://example.com/v1/chat/completions",
            UrlUtils.buildEndpoint("https://example.com/chat/completions", Protocol.OPENAI_CHAT)
        )
        assertEquals(
            "https://proxy.example.com/openai/v1/chat/completions",
            UrlUtils.buildEndpoint("https://proxy.example.com/openai/v1/chat/completions", Protocol.OPENAI_CHAT)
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
