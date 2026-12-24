package io.github.wahaya1122.xiaoaiopenai.net

import io.github.wahaya1122.xiaoaiopenai.domain.BridgeModeConfig
import io.github.wahaya1122.xiaoaiopenai.domain.Protocol
import io.github.wahaya1122.xiaoaiopenai.domain.ThinkingLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class ApiClientParserTest {

    @Test
    fun parseModelsResponse_supportsOpenAiObjectAndArrayFormats() {
        val openAiJson = """{"data":[{"id":"gpt-4.1"},{"id":"gpt-4o-mini"},{"id":"gpt-4.1"}]}"""
        assertEquals(listOf("gpt-4.1", "gpt-4o-mini"), ApiClient.parseModelsResponse(openAiJson))

        val arrayJson = """["claude-sonnet-4","claude-opus-4"]"""
        assertEquals(listOf("claude-opus-4", "claude-sonnet-4"), ApiClient.parseModelsResponse(arrayJson))
    }

    @Test
    fun extractReplySnippet_supportsResponsesNestedOutputAndReasoningFallback() {
        val nestedResponses = """{"output":[{"type":"message","content":[{"type":"output_text","text":"OK"}]}]}"""
        assertEquals("OK", ApiClient.extractReplySnippet(nestedResponses, Protocol.OPENAI_RESPONSES))

        val directResponses = """{"output_text":"Hello"}"""
        assertEquals("Hello", ApiClient.extractReplySnippet(directResponses, Protocol.OPENAI_RESPONSES))

        val anthropic = """{"content":[{"type":"thinking","thinking":"..."},{"type":"text","text":"OK"}]}"""
        assertEquals("OK", ApiClient.extractReplySnippet(anthropic, Protocol.ANTHROPIC))

        val chat = """{"choices":[{"message":{"content":"OK"}}]}"""
        assertEquals("OK", ApiClient.extractReplySnippet(chat, Protocol.OPENAI_CHAT))

        val chatReasoningOnly = """{"choices":[{"message":{"content":"","reasoning_content":"Thinking result"}}]}"""
        assertEquals("Thinking result", ApiClient.extractReplySnippet(chatReasoningOnly, Protocol.OPENAI_CHAT))
    }

    @Test
    fun buildTestPayload_handlesThinkingAndOmitsResponsesReasoningWhenOff() {
        val anthropicMode = BridgeModeConfig(
            enabled = true,
            providerId = "p1",
            model = "claude-sonnet-4",
            thinking = ThinkingLevel.LOW,
            temperature = 0.5
        )
        val anthropicPayload = ApiClient.buildTestPayload(
            protocol = Protocol.ANTHROPIC,
            modelId = anthropicMode.model,
            modeCfg = anthropicMode,
            anthropicForceTempOne = true,
            promptReplaceEnabled = true,
            promptReplaceText = "Be terse"
        )
        assertEquals(2048, anthropicPayload.getInt("max_tokens"))
        assertEquals(1.0, anthropicPayload.getDouble("temperature"), 0.001)
        assertEquals("Be terse", anthropicPayload.getString("system"))
        assertEquals(1024, anthropicPayload.getJSONObject("thinking").getInt("budget_tokens"))

        val respOff = ApiClient.buildTestPayload(
            protocol = Protocol.OPENAI_RESPONSES,
            modelId = "gpt-4.1",
            modeCfg = BridgeModeConfig(thinking = ThinkingLevel.OFF),
            anthropicForceTempOne = true,
            promptReplaceEnabled = false,
            promptReplaceText = ""
        )
        assertFalse(respOff.has("reasoning"))
        assertEquals(64, respOff.getInt("max_output_tokens"))

        val respMedium = ApiClient.buildTestPayload(
            protocol = Protocol.OPENAI_RESPONSES,
            modelId = "o4-mini",
            modeCfg = BridgeModeConfig(thinking = ThinkingLevel.MEDIUM),
            anthropicForceTempOne = true,
            promptReplaceEnabled = false,
            promptReplaceText = ""
        )
        assertEquals("medium", respMedium.getJSONObject("reasoning").getString("effort"))
        assertEquals(512, respMedium.getInt("max_output_tokens"))

        val chatHigh = ApiClient.buildTestPayload(
            protocol = Protocol.OPENAI_CHAT,
            modelId = "o3",
            modeCfg = BridgeModeConfig(thinking = ThinkingLevel.HIGH),
            anthropicForceTempOne = true,
            promptReplaceEnabled = false,
            promptReplaceText = ""
        )
        assertEquals("high", chatHigh.getString("reasoning_effort"))
        assertEquals(512, chatHigh.getInt("max_tokens"))
    }
}
