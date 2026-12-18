package io.github.wahaya1122.xiaoaiopenai.util

import io.github.wahaya1122.xiaoaiopenai.domain.ThinkingLevel

data class AnthropicThinkingAdjustment(
    val budgetTokens: Int,
    val adjustedMaxTokens: Int,
    val shouldForceTempOne: Boolean
)

object PromptUtils {
    private const val MIN_OUTPUT_BUFFER_TOKENS = 1024

    fun applyPromptReplace(original: String, replaceEnabled: Boolean, replaceText: String): String {
        return if (replaceEnabled) replaceText else original
    }

    fun computeAnthropicThinking(
        level: ThinkingLevel,
        origMaxTokens: Int?,
        forceTempOne: Boolean = true
    ): AnthropicThinkingAdjustment? {
        val budget = level.anthropicBudgetTokens ?: return null
        val adjustedMaxTokens = if (origMaxTokens == null || origMaxTokens <= budget) {
            budget + MIN_OUTPUT_BUFFER_TOKENS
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
