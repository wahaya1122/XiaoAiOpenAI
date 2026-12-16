package io.github.wahaya1122.xiaoaiopenai.util

import io.github.wahaya1122.xiaoaiopenai.config.ConfigKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PromptUtilsTest {

    @Test
    fun applySystemPrompt_handlesAllModes() {
        assertEquals("orig", PromptUtils.applySystemPrompt("orig", ConfigKeys.PROMPT_KEEP, "custom"))
        assertEquals("custom", PromptUtils.applySystemPrompt("orig", ConfigKeys.PROMPT_REPLACE, "custom"))
        assertEquals("orig\n\ncustom", PromptUtils.applySystemPrompt("orig", ConfigKeys.PROMPT_APPEND, "  custom  "))
        assertEquals("custom\n\norig", PromptUtils.applySystemPrompt("orig", ConfigKeys.PROMPT_PREPEND, "  custom  "))
        assertEquals("custom", PromptUtils.applySystemPrompt("   ", ConfigKeys.PROMPT_APPEND, "custom"))
        assertEquals("orig", PromptUtils.applySystemPrompt("orig", ConfigKeys.PROMPT_APPEND, "   "))
    }

    @Test
    fun computeAnthropicThinking_ensuresMaxTokensExceedsBudget() {
        assertNull(PromptUtils.computeAnthropicThinking(ConfigKeys.THINKING_OFF, 4096))

        val low = PromptUtils.computeAnthropicThinking(ConfigKeys.THINKING_LOW, 1024, forceTempOne = true)!!
        assertEquals(1024, low.budgetTokens)
        assertEquals(2048, low.adjustedMaxTokens)
        assertTrue(low.shouldForceTempOne)

        val high = PromptUtils.computeAnthropicThinking(ConfigKeys.THINKING_HIGH, 32768, forceTempOne = false)!!
        assertEquals(16384, high.budgetTokens)
        assertEquals(32768, high.adjustedMaxTokens)
        assertFalse(high.shouldForceTempOne)
    }
}
