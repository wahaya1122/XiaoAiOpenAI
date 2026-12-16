package io.github.wahaya1122.xiaoaiopenai.util

import io.github.wahaya1122.xiaoaiopenai.config.ConfigKeys

data class AnthropicThinkingAdjustment(
    val budgetTokens: Int,
    val adjustedMaxTokens: Int,
    val shouldForceTempOne: Boolean
)

object PromptUtils {

    fun applySystemPrompt(original: String, mode: String, custom: String): String {
        val trimmedCustom = custom.trim()
        return when (mode) {
            ConfigKeys.PROMPT_REPLACE -> custom
            ConfigKeys.PROMPT_APPEND -> when {
                trimmedCustom.isEmpty() -> original
                original.isBlank() -> trimmedCustom
                else -> "$original\n\n$trimmedCustom"
            }
            ConfigKeys.PROMPT_PREPEND -> when {
                trimmedCustom.isEmpty() -> original
                original.isBlank() -> trimmedCustom
                else -> "$trimmedCustom\n\n$original"
            }
            else -> original
        }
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
