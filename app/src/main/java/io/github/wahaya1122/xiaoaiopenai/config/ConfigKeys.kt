package io.github.wahaya1122.xiaoaiopenai.config

object ConfigKeys {
    const val PREFS_NAME = "xiaoai_openai_prefs"

    const val ACTION_QUERY_STATUS = "io.github.wahaya1122.xiaoaiopenai.ACTION_QUERY_STATUS"
    const val ACTION_STATUS_REPLY = "io.github.wahaya1122.xiaoaiopenai.ACTION_STATUS_REPLY"
    const val ACTION_CLEAR_LOGS = "io.github.wahaya1122.xiaoaiopenai.ACTION_CLEAR_LOGS"
    const val EXTRA_STATUS_JSON = "status_json"
    const val EXTRA_IPC_TOKEN = "ipc_token"

    // Global
    const val KEY_ENABLED = "enabled"
    const val KEY_LOGGING_ENABLED = "logging_enabled"
    const val KEY_DEBUG_TOAST = "debug_toast"
    const val KEY_HOOK_VOICE_OVERLAY = "hook_voice_overlay"
    const val KEY_ANTHROPIC_FORCE_TEMP_ONE = "anthropic_force_temp_one"
    const val KEY_IPC_TOKEN = "ipc_token"

    // System Prompt
    const val KEY_SYSTEM_PROMPT_MODE = "system_prompt_mode" // keep, append, prepend, replace
    const val KEY_SYSTEM_PROMPT = "system_prompt"

    // Expert Mode
    const val KEY_EXPERT_ENABLED = "expert_enabled"
    const val KEY_EXPERT_PROVIDER = "expert_provider" // openai, openai-responses, anthropic
    const val KEY_EXPERT_BASE_URL = "expert_base_url"
    const val KEY_EXPERT_API_KEY = "expert_api_key"
    const val KEY_EXPERT_MODEL = "expert_model"
    const val KEY_EXPERT_THINKING = "expert_thinking" // off, low, medium, high
    const val KEY_EXPERT_TEMP = "expert_temp"

    // Quick Mode
    const val KEY_QUICK_ENABLED = "quick_enabled"
    const val KEY_QUICK_PROVIDER = "quick_provider"
    const val KEY_QUICK_BASE_URL = "quick_base_url"
    const val KEY_QUICK_API_KEY = "quick_api_key"
    const val KEY_QUICK_MODEL = "quick_model"
    const val KEY_QUICK_THINKING = "quick_thinking"
    const val KEY_QUICK_TEMP = "quick_temp"

    // Auto Mode
    const val KEY_AUTO_STRATEGY = "auto_strategy" // official, follow_quick, follow_expert, custom
    const val KEY_AUTO_PROVIDER = "auto_provider"
    const val KEY_AUTO_BASE_URL = "auto_base_url"
    const val KEY_AUTO_API_KEY = "auto_api_key"
    const val KEY_AUTO_MODEL = "auto_model"
    const val KEY_AUTO_THINKING = "auto_thinking"
    const val KEY_AUTO_TEMP = "auto_temp"

    // Voice Overlay Mode
    const val KEY_VOICE_STRATEGY = "voice_strategy" // follow_current, official, follow_quick, follow_expert, custom
    const val KEY_VOICE_ENABLED = "voice_enabled"
    const val KEY_VOICE_PROVIDER = "voice_provider"
    const val KEY_VOICE_BASE_URL = "voice_base_url"
    const val KEY_VOICE_API_KEY = "voice_api_key"
    const val KEY_VOICE_MODEL = "voice_model"
    const val KEY_VOICE_THINKING = "voice_thinking"
    const val KEY_VOICE_TEMP = "voice_temp"

    const val PROVIDER_OPENAI = "openai"
    const val PROVIDER_OPENAI_RESPONSES = "openai-responses"
    const val PROVIDER_ANTHROPIC = "anthropic"

    const val THINKING_OFF = "off"
    const val THINKING_LOW = "low"
    const val THINKING_MEDIUM = "medium"
    const val THINKING_HIGH = "high"

    const val PROMPT_KEEP = "keep"
    const val PROMPT_APPEND = "append"
    const val PROMPT_PREPEND = "prepend"
    const val PROMPT_REPLACE = "replace"

    const val AUTO_OFFICIAL = "official"
    const val AUTO_FOLLOW_QUICK = "follow_quick"
    const val AUTO_FOLLOW_EXPERT = "follow_expert"
    const val AUTO_CUSTOM = "custom"
    const val VOICE_FOLLOW_CURRENT = "follow_current"

    const val DEFAULT_OPENAI_URL = "https://api.openai.com/v1"
    const val DEFAULT_ANTHROPIC_URL = "https://api.anthropic.com"
    const val DEFAULT_MODEL = "gpt-4o-mini"
    const val DEFAULT_ANTHROPIC_MODEL = "claude-sonnet-4-20250514"
    const val DEFAULT_TEMP = "0.7"
}

data class ModeModelConfig(
    val enabled: Boolean,
    val provider: String,
    val baseUrl: String,
    val apiKey: String,
    val model: String,
    val thinking: String,
    val temperature: Double
) {
    fun isReady(): Boolean = enabled && apiKey.isNotBlank() && model.isNotBlank() && baseUrl.isNotBlank()
}

data class ModuleConfig(
    val enabled: Boolean = true,
    val loggingEnabled: Boolean = true,
    val debugToast: Boolean = false,
    val hookVoiceOverlay: Boolean = true,
    val anthropicForceTempOne: Boolean = true,
    val ipcToken: String = "",
    val systemPromptMode: String = ConfigKeys.PROMPT_KEEP,
    val systemPrompt: String = "",
    val expert: ModeModelConfig = ModeModelConfig(
        enabled = true,
        provider = ConfigKeys.PROVIDER_OPENAI,
        baseUrl = ConfigKeys.DEFAULT_OPENAI_URL,
        apiKey = "",
        model = ConfigKeys.DEFAULT_MODEL,
        thinking = ConfigKeys.THINKING_MEDIUM,
        temperature = 0.7
    ),
    val quick: ModeModelConfig = ModeModelConfig(
        enabled = true,
        provider = ConfigKeys.PROVIDER_OPENAI,
        baseUrl = ConfigKeys.DEFAULT_OPENAI_URL,
        apiKey = "",
        model = ConfigKeys.DEFAULT_MODEL,
        thinking = ConfigKeys.THINKING_OFF,
        temperature = 0.7
    ),
    val autoStrategy: String = ConfigKeys.AUTO_FOLLOW_EXPERT,
    val autoCustom: ModeModelConfig = ModeModelConfig(
        enabled = true,
        provider = ConfigKeys.PROVIDER_OPENAI,
        baseUrl = ConfigKeys.DEFAULT_OPENAI_URL,
        apiKey = "",
        model = ConfigKeys.DEFAULT_MODEL,
        thinking = ConfigKeys.THINKING_MEDIUM,
        temperature = 0.7
    ),
    val voiceStrategy: String = ConfigKeys.VOICE_FOLLOW_CURRENT,
    val voiceCustom: ModeModelConfig = ModeModelConfig(
        enabled = true,
        provider = ConfigKeys.PROVIDER_OPENAI,
        baseUrl = ConfigKeys.DEFAULT_OPENAI_URL,
        apiKey = "",
        model = ConfigKeys.DEFAULT_MODEL,
        thinking = ConfigKeys.THINKING_OFF,
        temperature = 0.7
    )
) {
    fun resolveForVoice(currentModeName: String): ModeModelConfig? {
        if (!enabled || !hookVoiceOverlay) return null
        return when (voiceStrategy) {
            ConfigKeys.AUTO_OFFICIAL -> null
            ConfigKeys.AUTO_FOLLOW_QUICK -> quick.takeIf { it.isReady() }
            ConfigKeys.AUTO_FOLLOW_EXPERT -> expert.takeIf { it.isReady() }
            ConfigKeys.AUTO_CUSTOM -> voiceCustom.takeIf { it.isReady() }
            else -> resolveForMode(currentModeName)
        }
    }

    fun resolveForMode(modeName: String): ModeModelConfig? {
        if (!enabled) return null
        return when (modeName) {
            "QUICK" -> quick.takeIf { it.isReady() }
            "EXPERT" -> expert.takeIf { it.isReady() }
            "AUTO" -> when (autoStrategy) {
                ConfigKeys.AUTO_OFFICIAL -> null
                ConfigKeys.AUTO_FOLLOW_QUICK -> quick.takeIf { it.isReady() }
                ConfigKeys.AUTO_FOLLOW_EXPERT -> expert.takeIf { it.isReady() }
                ConfigKeys.AUTO_CUSTOM -> autoCustom.takeIf { it.isReady() }
                else -> expert.takeIf { it.isReady() }
            }
            else -> expert.takeIf { it.isReady() }
        }
    }
}
