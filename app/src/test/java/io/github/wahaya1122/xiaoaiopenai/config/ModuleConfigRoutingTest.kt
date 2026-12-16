package io.github.wahaya1122.xiaoaiopenai.config

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModuleConfigRoutingTest {

    private val testProvider = ProviderConfig(
        id = "p1",
        name = "TestOpenAI",
        protocol = ConfigKeys.PROVIDER_OPENAI,
        baseUrl = ConfigKeys.DEFAULT_OPENAI_URL,
        apiKey = "sk-test",
        models = listOf("gpt-4o-mini", "gpt-4.1")
    )

    private fun readyBridge(model: String, enabled: Boolean = true) = BridgeModeConfig(
        enabled = enabled,
        providerId = testProvider.id,
        model = model,
        thinking = ConfigKeys.THINKING_MEDIUM,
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
}
