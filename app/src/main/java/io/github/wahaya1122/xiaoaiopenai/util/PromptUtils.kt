package io.github.wahaya1122.xiaoaiopenai.util

import io.github.wahaya1122.xiaoaiopenai.config.ConfigKeys

data class AnthropicThinkingAdjustment(
    val budgetTokens: Int,
    val adjustedMaxTokens: Int,
    val shouldForceTempOne: Boolean
)

object PromptUtils {

    fun applyPromptReplace(original: String, replaceEnabled: Boolean, replaceText: String): String {
        return if (replaceEnabled) replaceText else original
    }

    fun computeAnthropicThinking(
        level: String?,
        origMaxTokens: Int?,
        forceTempOne: Boolean = true
    ): AnthropicThinkingAdjustment? {
        val budget = when (level) {
            ConfigKeys.THINKING_LOW -> 1024
            ConfigKeys.THINKING_MEDIUM -> 4096
            ConfigKeys.THINKING_HIGH -> 16384
            else -> return null
        }
        val adjustedMaxTokens = if (origMaxTokens == null || origMaxTokens <= budget) {
            budget + 1024
        } else {
            origMaxTokens
        }
        return AnthropicThinkingAdjustment(
            budgetTokens = budget,
            adjustedMaxTokens = adjustedMaxTokens,
            shouldForceTempOne = forceTempOne
        )
    }
}
