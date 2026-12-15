package com.example.xiaoaiopenai.config

object ConfigKeys {
    const val PREFS_NAME = "xiaoai_openai_prefs"

    const val KEY_ENABLED = "enabled"
    const val KEY_INTERCEPT_VOICE = "intercept_voice"
    const val KEY_SHOW_THINKING = "show_thinking"
    const val KEY_ENABLE_HISTORY = "enable_history"
    const val KEY_MAX_HISTORY_TURNS = "max_history_turns"
    const val KEY_ROUTE_FAST_TO_BUILTIN = "route_fast_to_builtin"
    const val KEY_DEBUG_TOAST = "debug_toast"
    const val KEY_BASE_URL = "base_url"
    const val KEY_API_KEY = "api_key"
    const val KEY_MODEL = "model"
    const val KEY_SYSTEM_PROMPT = "system_prompt"
    const val KEY_TEMPERATURE = "temperature"

    const val DEFAULT_BASE_URL = "https://api.openai.com/v1"
    const val DEFAULT_MODEL = "gpt-4o-mini"
    const val DEFAULT_SYSTEM_PROMPT = "你是超级小爱，一个聪明、简洁、乐于助人的中文 AI 助手。请直接给出清晰准确的回答。"
    const val DEFAULT_TEMPERATURE = "0.7"
    const val DEFAULT_MAX_HISTORY_TURNS = 6
}

data class OpenAiConfig(
    val enabled: Boolean = true,
    val interceptVoice: Boolean = true,
    val showThinking: Boolean = true,
    val enableHistory: Boolean = true,
    val maxHistoryTurns: Int = ConfigKeys.DEFAULT_MAX_HISTORY_TURNS,
    val routeFastToBuiltin: Boolean = true,
    val debugToast: Boolean = false,
    val baseUrl: String = ConfigKeys.DEFAULT_BASE_URL,
    val apiKey: String = "",
    val model: String = ConfigKeys.DEFAULT_MODEL,
    val systemPrompt: String = ConfigKeys.DEFAULT_SYSTEM_PROMPT,
    val temperature: Double = 0.7
)
