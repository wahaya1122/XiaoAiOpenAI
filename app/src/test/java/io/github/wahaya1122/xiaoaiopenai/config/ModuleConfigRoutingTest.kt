package io.github.wahaya1122.xiaoaiopenai.config

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ModuleConfigRoutingTest {

    private fun readyMode(model: String) = ModeModelConfig(
        enabled = true,
        provider = ConfigKeys.PROVIDER_OPENAI,
        baseUrl = ConfigKeys.DEFAULT_OPENAI_URL,
        apiKey = "sk-test",
        model = model,
        thinking = ConfigKeys.THINKING_MEDIUM,
        temperature = 0.7
    )

    @Test
    fun resolveForMode_respectsAutoStrategies() {
        val cfg = ModuleConfig(
            enabled = true,
            expert = readyMode("expert-model"),
            quick = readyMode("quick-model"),
            autoStrategy = ConfigKeys.AUTO_FOLLOW_QUICK,
            autoCustom = readyMode("auto-model")
        )
        assertEquals("expert-model", cfg.resolveForMode("EXPERT")?.model)
        assertEquals("quick-model", cfg.resolveForMode("QUICK")?.model)
        assertEquals("quick-model", cfg.resolveForMode("AUTO")?.model)
        assertNull(cfg.copy(autoStrategy = ConfigKeys.AUTO_OFFICIAL).resolveForMode("AUTO"))
        assertEquals("auto-model", cfg.copy(autoStrategy = ConfigKeys.AUTO_CUSTOM).resolveForMode("AUTO")?.model)
    }

    @Test
    fun resolveForVoice_respectsHookToggleAndStrategy() {
        val cfg = ModuleConfig(
            enabled = true,
            hookVoiceOverlay = true,
            expert = readyMode("expert-model"),
            quick = readyMode("quick-model"),
            voiceStrategy = ConfigKeys.VOICE_FOLLOW_CURRENT,
            voiceCustom = readyMode("voice-model")
        )
        assertEquals("quick-model", cfg.resolveForVoice("QUICK")?.model)
        assertNull(cfg.copy(hookVoiceOverlay = false).resolveForVoice("EXPERT"))
        assertNull(cfg.copy(voiceStrategy = ConfigKeys.AUTO_OFFICIAL).resolveForVoice("EXPERT"))
        assertEquals("voice-model", cfg.copy(voiceStrategy = ConfigKeys.AUTO_CUSTOM).resolveForVoice("EXPERT")?.model)
    }
}
