package io.github.wahaya1122.xiaoaiopenai.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BridgeModelsTest {

    private val testProvider = ProviderConfig(
        id = "p1",
        name = "TestOpenAI",
        protocol = Protocol.OPENAI_CHAT,
        baseUrl = Protocol.OPENAI_CHAT.defaultBaseUrl,
        apiKey = "sk-test",
        models = listOf("gpt-4o-mini", "gpt-4.1")
    )

    private fun readyBridge(model: String, enabled: Boolean = true) = BridgeModeConfig(
        enabled = enabled,
        providerId = testProvider.id,
        model = model,
        thinking = ThinkingLevel.MEDIUM,
        temperature = 0.7
    )

    @Test
    fun resolveForMode_resolvesEachIndependentBridgeMode() {
        val cfg = ModuleConfig(
            enabled = true,
            promptReplaceEnabled = true,
            promptReplaceText = "Global prompt",
            providers = listOf(testProvider),
            expert = readyBridge("expert-model"),
            quick = readyBridge("quick-model"),
            auto = readyBridge("auto-model", enabled = false)
        )
        val expertResolved = cfg.resolveForMode("EXPERT")!!
        assertEquals("expert-model", expertResolved.model)
        assertEquals(Protocol.OPENAI_CHAT, expertResolved.protocol)
        assertTrue(expertResolved.promptReplaceEnabled)
        assertEquals("Global prompt", expertResolved.promptReplaceText)

        assertEquals("quick-model", cfg.resolveForMode("QUICK")?.model)
        assertEquals("quick-model", cfg.resolveForMode("FAST")?.model)
        assertNull(cfg.resolveForMode("AUTO"))
        assertNull(cfg.copy(enabled = false).resolveForMode("EXPERT"))
    }

    @Test
    fun resolveForVoice_respectsHookToggleAndIndependentBridge() {
        val cfg = ModuleConfig(
            enabled = true,
            hookVoiceOverlay = true,
            providers = listOf(testProvider),
            voice = readyBridge("voice-model")
        )
        assertEquals("voice-model", cfg.resolveForVoice()?.model)
        assertNull(cfg.copy(hookVoiceOverlay = false).resolveForVoice())
        assertNull(cfg.copy(voice = readyBridge("voice-model", enabled = false)).resolveForVoice())
    }

    @Test
    fun removeProvider_clearsBoundModesWithoutTouchingOthers() {
        val otherProvider = testProvider.copy(id = "p2", name = "Anthropic", protocol = Protocol.ANTHROPIC)
        val cfg = ModuleConfig(
            enabled = true,
            providers = listOf(testProvider, otherProvider),
            voice = readyBridge("gpt-4o-mini"),
            expert = BridgeModeConfig(enabled = true, providerId = "p2", model = "claude-sonnet-4")
        )
        val updated = cfg.removeProvider("p1")
        assertEquals(listOf(otherProvider), updated.providers)
        assertEquals("", updated.voice.providerId)
        assertEquals("", updated.voice.model)
        assertEquals("p2", updated.expert.providerId)
        assertEquals("claude-sonnet-4", updated.expert.model)
    }

    @Test
    fun enums_mapWireIdsReliably() {
        assertEquals(Protocol.ANTHROPIC, Protocol.fromWireId("anthropic"))
        assertEquals(Protocol.OPENAI_RESPONSES, Protocol.fromWireId("openai-responses"))
        assertEquals(Protocol.OPENAI_CHAT, Protocol.fromWireId("unknown"))

        assertNull(ThinkingLevel.OFF.responsesEffort)
        assertEquals("high", ThinkingLevel.HIGH.responsesEffort)
        assertEquals(ThinkingLevel.LOW, ThinkingLevel.fromWireId("LOW"))

        assertEquals(UiStyle.MIUIX, UiStyle.fromCode(0))
        assertEquals(UiStyle.MATERIAL3, UiStyle.fromCode(1))
        assertEquals(UiStyle.MIUIX, UiStyle.fromCode(99))
    }

    @Test
    fun providerValidity_allowsBlankApiKeyOnlyForLocalOrLanUrls() {
        val local = ProviderConfig(
            id = "local",
            name = "Ollama",
            baseUrl = "http://192.168.1.20:11434/v1",
            apiKey = "",
            models = listOf("qwen2.5:7b")
        )
        assertTrue(local.isValid)

        val remoteNoKey = ProviderConfig(
            id = "remote",
            name = "OpenAI",
            baseUrl = "https://api.openai.com/v1",
            apiKey = "",
            models = listOf("gpt-4o-mini")
        )
        assertEquals(false, remoteNoKey.isValid)
    }

    @Test
    fun resolveForUiAgent_resolvesAndClampsBounds() {
        val cfg = ModuleConfig(
            enabled = true,
            anthropicForceTempOne = false,
            providers = listOf(testProvider),
            uiAgent = UiAgentConfig(
                enabled = true,
                providerId = testProvider.id,
                model = "  qwen2.5-vl-72b  ",
                thinking = ThinkingLevel.LOW,
                temperature = 5.0,
                coordMode = UiAgentCoordMode.IMAGE_PIXEL,
                maxSteps = 999,
                stepDelayMs = 50,
                screenshotMaxEdge = 100,
                screenshotQuality = 10,
                includeAccessibilityHint = false,
                showStatusOverlay = false,
                customPrompt = "Prefer search button"
            )
        )
        val resolved = cfg.resolveForUiAgent()!!
        assertEquals("qwen2.5-vl-72b", resolved.model)
        assertEquals(UiAgentCoordMode.IMAGE_PIXEL, resolved.coordMode)
        assertEquals(UiAgentConfig.MAX_TEMPERATURE, resolved.temperature, 0.001)
        assertEquals(UiAgentConfig.MAX_MAX_STEPS, resolved.maxSteps)
        assertEquals(UiAgentConfig.MIN_STEP_DELAY_MS, resolved.stepDelayMs)
        assertEquals(UiAgentConfig.MIN_SCREENSHOT_MAX_EDGE, resolved.screenshotMaxEdge)
        assertEquals(UiAgentConfig.MIN_SCREENSHOT_QUALITY, resolved.screenshotQuality)
        assertEquals(false, resolved.includeAccessibilityHint)
        assertEquals(false, resolved.showStatusOverlay)
        assertEquals(false, resolved.anthropicForceTempOne)
        assertEquals("Prefer search button", resolved.customPrompt)

        assertNull(cfg.copy(enabled = false).resolveForUiAgent())
        assertNull(cfg.copy(uiAgent = cfg.uiAgent.copy(enabled = false)).resolveForUiAgent())
        assertEquals(UiAgentCoordMode.NORM_1000, UiAgentCoordMode.fromWireId("unknown"))
        assertEquals(UiAgentCoordMode.NORM_1, UiAgentCoordMode.fromWireId("norm_1"))
    }

    @Test
    fun removeProvider_clearsUiAgentBindingWhenMatched() {
        val cfg = ModuleConfig(
            enabled = true,
            providers = listOf(testProvider),
            uiAgent = UiAgentConfig(enabled = true, providerId = "p1", model = "gpt-4o")
        )
        val updated = cfg.removeProvider("p1")
        assertEquals("", updated.uiAgent.providerId)
        assertEquals("", updated.uiAgent.model)
        assertNull(updated.resolveForUiAgent())
    }
}
