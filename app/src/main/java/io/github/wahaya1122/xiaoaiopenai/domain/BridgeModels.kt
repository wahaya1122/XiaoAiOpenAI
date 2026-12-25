package io.github.wahaya1122.xiaoaiopenai.domain

import io.github.wahaya1122.xiaoaiopenai.util.UrlUtils

data class ProviderConfig(
    val id: String,
    val name: String,
    val protocol: Protocol = Protocol.OPENAI_CHAT,
    val baseUrl: String = protocol.defaultBaseUrl,
    val apiKey: String = "",
    val models: List<String> = emptyList()
) {
    val isValid: Boolean
        get() = baseUrl.isNotBlank() && (apiKey.isNotBlank() || UrlUtils.isLocalOrLanUrl(baseUrl))

    fun primaryModelOrEmpty(): String = models.firstOrNull().orEmpty()
}

data class BridgeModeConfig(
    val enabled: Boolean = false,
    val providerId: String = "",
    val model: String = "",
    val thinking: ThinkingLevel = ThinkingLevel.OFF,
    val temperature: Double = DEFAULT_TEMPERATURE
) {
    companion object {
        const val DEFAULT_TEMPERATURE = 0.7
        const val MIN_TEMPERATURE = 0.0
        const val MAX_TEMPERATURE = 2.0
    }
}

data class ResolvedBridgeConfig(
    val providerName: String,
    val protocol: Protocol,
    val baseUrl: String,
    val apiKey: String,
    val model: String,
    val thinking: ThinkingLevel,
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
    val uiStyle: UiStyle = UiStyle.MIUIX,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val miuixFloatingNavBar: Boolean = false,
    val miuixLiquidGlass: Boolean = false,
    val promptReplaceEnabled: Boolean = false,
    val promptReplaceText: String = "",
    val providers: List<ProviderConfig> = emptyList(),
    val voice: BridgeModeConfig = BridgeModeConfig(thinking = BridgeMode.VOICE.defaultThinking),
    val auto: BridgeModeConfig = BridgeModeConfig(thinking = BridgeMode.AUTO.defaultThinking),
    val quick: BridgeModeConfig = BridgeModeConfig(thinking = BridgeMode.QUICK.defaultThinking),
    val expert: BridgeModeConfig = BridgeModeConfig(thinking = BridgeMode.EXPERT.defaultThinking),
    val uiAgent: UiAgentConfig = UiAgentConfig()
) {
    fun modeConfig(mode: BridgeMode): BridgeModeConfig = when (mode) {
        BridgeMode.VOICE -> voice
        BridgeMode.AUTO -> auto
        BridgeMode.QUICK -> quick
        BridgeMode.EXPERT -> expert
    }

    fun withModeConfig(mode: BridgeMode, updated: BridgeModeConfig): ModuleConfig = when (mode) {
        BridgeMode.VOICE -> copy(voice = updated)
        BridgeMode.AUTO -> copy(auto = updated)
        BridgeMode.QUICK -> copy(quick = updated)
        BridgeMode.EXPERT -> copy(expert = updated)
    }

    fun findProvider(providerId: String): ProviderConfig? {
        if (providerId.isBlank()) return null
        return providers.firstOrNull { it.id == providerId }
    }

    fun removeProvider(providerId: String): ModuleConfig {
        fun clearIfMatched(m: BridgeModeConfig): BridgeModeConfig =
            if (m.providerId == providerId) m.copy(providerId = "", model = "") else m

        val clearedUiAgent = if (uiAgent.providerId == providerId) {
            uiAgent.copy(providerId = "", model = "")
        } else {
            uiAgent
        }

        return copy(
            providers = providers.filterNot { it.id == providerId },
            voice = clearIfMatched(voice),
            auto = clearIfMatched(auto),
            quick = clearIfMatched(quick),
            expert = clearIfMatched(expert),
            uiAgent = clearedUiAgent
        )
    }

    fun resolveBridge(modeCfg: BridgeModeConfig): ResolvedBridgeConfig? {
        if (!enabled || !modeCfg.enabled) return null
        val provider = findProvider(modeCfg.providerId) ?: return null
        if (!provider.isValid) return null
        val modelId = modeCfg.model.trim().ifEmpty { provider.primaryModelOrEmpty() }
        if (modelId.isBlank()) return null
        return ResolvedBridgeConfig(
            providerName = provider.name,
            protocol = provider.protocol,
            baseUrl = provider.baseUrl,
            apiKey = provider.apiKey,
            model = modelId,
            thinking = modeCfg.thinking,
            temperature = modeCfg.temperature,
            promptReplaceEnabled = promptReplaceEnabled,
            promptReplaceText = promptReplaceText
        )
    }

    fun resolveForMode(modeName: String): ResolvedBridgeConfig? {
        val mode = BridgeMode.fromHostModeName(modeName)
        return resolveBridge(modeConfig(mode))
    }

    fun resolveForVoice(): ResolvedBridgeConfig? {
        if (!hookVoiceOverlay) return null
        return resolveBridge(voice)
    }

    fun resolveForUiAgent(): ResolvedUiAgentConfig? {
        if (!enabled || !uiAgent.enabled) return null
        val provider = findProvider(uiAgent.providerId) ?: return null
        if (!provider.isValid) return null
        val modelId = uiAgent.model.trim().ifEmpty { provider.primaryModelOrEmpty() }
        if (modelId.isBlank()) return null
        return ResolvedUiAgentConfig(
            providerName = provider.name,
            protocol = provider.protocol,
            baseUrl = provider.baseUrl,
            apiKey = provider.apiKey,
            model = modelId,
            thinking = uiAgent.thinking,
            temperature = uiAgent.temperature.coerceIn(
                UiAgentConfig.MIN_TEMPERATURE,
                UiAgentConfig.MAX_TEMPERATURE
            ),
            coordMode = uiAgent.coordMode,
            maxSteps = uiAgent.maxSteps.coerceIn(
                UiAgentConfig.MIN_MAX_STEPS,
                UiAgentConfig.MAX_MAX_STEPS
            ),
            stepDelayMs = uiAgent.stepDelayMs.coerceIn(
                UiAgentConfig.MIN_STEP_DELAY_MS,
                UiAgentConfig.MAX_STEP_DELAY_MS
            ),
            screenshotMaxEdge = uiAgent.screenshotMaxEdge.coerceIn(
                UiAgentConfig.MIN_SCREENSHOT_MAX_EDGE,
                UiAgentConfig.MAX_SCREENSHOT_MAX_EDGE
            ),
            screenshotQuality = uiAgent.screenshotQuality.coerceIn(
                UiAgentConfig.MIN_SCREENSHOT_QUALITY,
                UiAgentConfig.MAX_SCREENSHOT_QUALITY
            ),
            includeAccessibilityHint = uiAgent.includeAccessibilityHint,
            showStatusOverlay = uiAgent.showStatusOverlay,
            customPrompt = uiAgent.customPrompt,
            anthropicForceTempOne = anthropicForceTempOne
        )
    }
}
