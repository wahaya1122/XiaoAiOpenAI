package io.github.wahaya1122.xiaoaiopenai.net

import io.github.wahaya1122.xiaoaiopenai.domain.BridgeModeConfig
import io.github.wahaya1122.xiaoaiopenai.domain.Protocol
import io.github.wahaya1122.xiaoaiopenai.domain.ThinkingLevel
import org.junit.Assert.assertEquals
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
    fun extractReplySnippet_supportsResponsesNestedOutputAndDirectOutputText() {
        val nestedResponses = """{"output":[{"type":"message","content":[{"type":"output_text","text":"OK"}]}]}"""
        assertEquals("OK", ApiClient.extractReplySnippet(nestedResponses, Protocol.OPENAI_RESPONSES))

        val directResponses = """{"output_text":"Hello"}"""
        assertEquals("Hello", ApiClient.extractReplySnippet(directResponses, Protocol.OPENAI_RESPONSES))

        val anthropic = """{"content":[{"type":"thinking","thinking":"..."},{"type":"text","text":"OK"}]}"""
        assertEquals("OK", ApiClient.extractReplySnippet(anthropic, Protocol.ANTHROPIC))

        val chat = """{"choices":[{"message":{"content":"OK"}}]}"""
        assertEquals("OK", ApiClient.extractReplySnippet(chat, Protocol.OPENAI_CHAT))
    }

    @Test
    fun buildTestPayload_includesThinkingAndPromptReplaceForAllProtocols() {
        val modeCfg = BridgeModeConfig(
            enabled = true,
            providerId = "p1",
            model = "claude-sonnet-4",
            thinking = ThinkingLevel.LOW,
            temperature = 0.5
        )
        val anthropicPayload = ApiClient.buildTestPayload(
            protocol = Protocol.ANTHROPIC,
            modelId = modeCfg.model,
            modeCfg = modeCfg,
            anthropicForceTempOne = true,
            promptReplaceEnabled = true,
            promptReplaceText = "Be terse"
        )
        assertEquals(2048, anthropicPayload.getInt("max_tokens"))
        assertEquals(1.0, anthropicPayload.getDouble("temperature"), 0.001)
        assertEquals("Be terse", anthropicPayload.getString("system"))
        assertEquals(1024, anthropicPayload.getJSONObject("thinking").getInt("budget_tokens"))
    }
}
