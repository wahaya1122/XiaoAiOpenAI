package io.github.wahaya1122.xiaoaiopenai.config

object ConfigKeys {
    const val PREFS_NAME = "xiaoai_openai_prefs"
    const val SOURCE_REPO_URL = "https://github.com/wahaya1122/XiaoAiOpenAI"

    const val ACTION_QUERY_STATUS = "io.github.wahaya1122.xiaoaiopenai.ACTION_QUERY_STATUS"
    const val ACTION_STATUS_REPLY = "io.github.wahaya1122.xiaoaiopenai.ACTION_STATUS_REPLY"
    const val ACTION_CLEAR_DEXKIT_CACHE = "io.github.wahaya1122.xiaoaiopenai.ACTION_CLEAR_DEXKIT_CACHE"
    const val ACTION_RESCAN_DEXKIT = "io.github.wahaya1122.xiaoaiopenai.ACTION_RESCAN_DEXKIT"
    const val EXTRA_STATUS_JSON = "status_json"
    const val EXTRA_IPC_TOKEN = "ipc_token"

    // Global & Engine
    const val KEY_ENABLED = "enabled"
    const val KEY_LOGGING_ENABLED = "logging_enabled"
    const val KEY_DEBUG_TOAST = "debug_toast"
    const val KEY_HOOK_VOICE_OVERLAY = "hook_voice_overlay"
    const val KEY_ANTHROPIC_FORCE_TEMP_ONE = "anthropic_force_temp_one"
    const val KEY_IPC_TOKEN = "ipc_token"

    // Global Prompt Replacement (shared across bridge modes)
    const val KEY_PROMPT_REPLACE_ENABLED = "prompt_replace_enabled"
    const val KEY_PROMPT_REPLACE_TEXT = "prompt_replace_text"

    // Appearance & Theme (Material 3)
    const val KEY_THEME_MODE = "theme_mode" // 0: system, 1: light, 2: dark
    const val KEY_DYNAMIC_COLOR = "dynamic_color"

    const val THEME_SYSTEM = 0
    const val THEME_LIGHT = 1
    const val THEME_DARK = 2

    // Providers
    const val KEY_PROVIDERS_JSON = "providers_json"

    // Protocols
    const val PROVIDER_OPENAI = "openai"
    const val PROVIDER_OPENAI_RESPONSES = "openai-responses"
    const val PROVIDER_ANTHROPIC = "anthropic"

    // Thinking Levels
    const val THINKING_OFF = "off"
    const val THINKING_LOW = "low"
    const val THINKING_MEDIUM = "medium"
    const val THINKING_HIGH = "high"

    // Mode Prefixes
    const val MODE_VOICE = "voice"
    const val MODE_AUTO = "auto"
    const val MODE_QUICK = "quick"
    const val MODE_EXPERT = "expert"

    const val DEFAULT_OPENAI_URL = "https://api.openai.com/v1"
    const val DEFAULT_ANTHROPIC_URL = "https://api.anthropic.com"
    const val DEFAULT_MODEL = "gpt-4o-mini"
    const val DEFAULT_ANTHROPIC_MODEL = "claude-sonnet-4-20250514"
    const val DEFAULT_TEMP = "0.7"
}

data class ProviderConfig(
    val id: String,
    val name: String,
    val protocol: String = ConfigKeys.PROVIDER_OPENAI,
    val baseUrl: String = ConfigKeys.DEFAULT_OPENAI_URL,
    val apiKey: String = "",
    val models: List<String> = emptyList()
) {
    fun isValid(): Boolean = baseUrl.isNotBlank() && apiKey.isNotBlank()
}

data class BridgeModeConfig(
    val enabled: Boolean = false,
    val providerId: String = "",
    val model: String = "",
    val thinking: String = ConfigKeys.THINKING_OFF,
    val temperature: Double = 0.7
)

data class ResolvedBridgeConfig(
    val providerName: String,
    val provider: String,
    val baseUrl: String,
    val apiKey: String,
    val model: String,
    val thinking: String,
    val temperature: Double,
    val promptReplaceEnabled: Boolean,
    val promptReplaceText: String
)

data class ModuleConfig(
    val enabled: Boolean = false,
    val loggingEnabled: Boolean = true,
    val debugToast: Boolean = false,
    val hookVoiceOverlay: Boolean = true,
    val anthropicForceTempOne: Boolean = true,
    val ipcToken: String = "",
    val themeMode: Int = ConfigKeys.THEME_SYSTEM,
    val dynamicColor: Boolean = true,
    val promptReplaceEnabled: Boolean = false,
    val promptReplaceText: String = "",
    val providers: List<ProviderConfig> = emptyList(),
    val voice: BridgeModeConfig = BridgeModeConfig(thinking = ConfigKeys.THINKING_OFF),
    val auto: BridgeModeConfig = BridgeModeConfig(thinking = ConfigKeys.THINKING_MEDIUM),
    val quick: BridgeModeConfig = BridgeModeConfig(thinking = ConfigKeys.THINKING_OFF),
    val expert: BridgeModeConfig = BridgeModeConfig(thinking = ConfigKeys.THINKING_MEDIUM)
) {
    fun findProvider(providerId: String): ProviderConfig? {
        if (providerId.isBlank()) return null
        return providers.firstOrNull { it.id == providerId }
    }

    fun resolveBridge(modeCfg: BridgeModeConfig): ResolvedBridgeConfig? {
        if (!enabled || !modeCfg.enabled) return null
        val p = findProvider(modeCfg.providerId) ?: return null
        if (!p.isValid()) return null
        val modelId = modeCfg.model.trim().ifEmpty { p.models.firstOrNull().orEmpty() }
        if (modelId.isBlank()) return null
        return ResolvedBridgeConfig(
            providerName = p.name,
            provider = p.protocol,
            baseUrl = p.baseUrl,
            apiKey = p.apiKey,
            model = modelId,
            thinking = modeCfg.thinking,
            temperature = modeCfg.temperature,
            promptReplaceEnabled = promptReplaceEnabled,
            promptReplaceText = promptReplaceText
        )
    }

    fun resolveForMode(modeName: String): ResolvedBridgeConfig? {
        val cfg = when (modeName.uppercase()) {
            "FAST", "QUICK" -> quick
            "AUTO" -> auto
            else -> expert
        }
        return resolveBridge(cfg)
    }

    fun resolveForVoice(): ResolvedBridgeConfig? {
        if (!hookVoiceOverlay) return null
        return resolveBridge(voice)
    }
}
