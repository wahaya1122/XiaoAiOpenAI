package io.github.wahaya1122.xiaoaiopenai.config

import android.content.SharedPreferences
import java.util.UUID

object ConfigRepository {

    fun load(prefs: SharedPreferences): ModuleConfig {
        return ModuleConfig(
            enabled = prefs.getBoolean(ConfigKeys.KEY_ENABLED, true),
            loggingEnabled = prefs.getBoolean(ConfigKeys.KEY_LOGGING_ENABLED, true),
            debugToast = prefs.getBoolean(ConfigKeys.KEY_DEBUG_TOAST, false),
            hookVoiceOverlay = prefs.getBoolean(ConfigKeys.KEY_HOOK_VOICE_OVERLAY, true),
            anthropicForceTempOne = prefs.getBoolean(ConfigKeys.KEY_ANTHROPIC_FORCE_TEMP_ONE, true),
            ipcToken = prefs.getString(ConfigKeys.KEY_IPC_TOKEN, "") ?: "",
            systemPromptMode = prefs.getString(ConfigKeys.KEY_SYSTEM_PROMPT_MODE, ConfigKeys.PROMPT_KEEP)
                ?: ConfigKeys.PROMPT_KEEP,
            systemPrompt = prefs.getString(ConfigKeys.KEY_SYSTEM_PROMPT, "") ?: "",
            expert = readMode(prefs, "expert", ConfigKeys.THINKING_MEDIUM),
            quick = readMode(prefs, "quick", ConfigKeys.THINKING_OFF),
            autoStrategy = prefs.getString(ConfigKeys.KEY_AUTO_STRATEGY, ConfigKeys.AUTO_FOLLOW_EXPERT)
                ?: ConfigKeys.AUTO_FOLLOW_EXPERT,
            autoCustom = readMode(prefs, "auto", ConfigKeys.THINKING_MEDIUM),
            voiceStrategy = prefs.getString(ConfigKeys.KEY_VOICE_STRATEGY, ConfigKeys.VOICE_FOLLOW_CURRENT)
                ?: ConfigKeys.VOICE_FOLLOW_CURRENT,
            voiceCustom = readMode(prefs, "voice", ConfigKeys.THINKING_OFF)
        )
    }

    fun readMode(prefs: SharedPreferences, prefix: String, defaultThinking: String): ModeModelConfig {
        val provider = prefs.getString("${prefix}_provider", ConfigKeys.PROVIDER_OPENAI)
            ?: ConfigKeys.PROVIDER_OPENAI
        val defaultUrl = if (provider == ConfigKeys.PROVIDER_ANTHROPIC) {
            ConfigKeys.DEFAULT_ANTHROPIC_URL
        } else {
            ConfigKeys.DEFAULT_OPENAI_URL
        }
        val defaultModel = if (provider == ConfigKeys.PROVIDER_ANTHROPIC) {
            ConfigKeys.DEFAULT_ANTHROPIC_MODEL
        } else {
            ConfigKeys.DEFAULT_MODEL
        }
        val tempStr = prefs.getString("${prefix}_temp", ConfigKeys.DEFAULT_TEMP) ?: ConfigKeys.DEFAULT_TEMP
        return ModeModelConfig(
            enabled = prefs.getBoolean("${prefix}_enabled", true),
            provider = provider,
            baseUrl = prefs.getString("${prefix}_base_url", defaultUrl) ?: defaultUrl,
            apiKey = prefs.getString("${prefix}_api_key", "") ?: "",
            model = prefs.getString("${prefix}_model", defaultModel) ?: defaultModel,
            thinking = prefs.getString("${prefix}_thinking", defaultThinking) ?: defaultThinking,
            temperature = tempStr.toDoubleOrNull()?.coerceIn(0.0, 2.0) ?: 0.7
        )
    }

    fun ensureIpcToken(prefs: SharedPreferences): String {
        val existing = prefs.getString(ConfigKeys.KEY_IPC_TOKEN, "")?.trim().orEmpty()
        if (existing.isNotEmpty()) return existing
        val generated = UUID.randomUUID().toString()
        prefs.edit().putString(ConfigKeys.KEY_IPC_TOKEN, generated).apply()
        return generated
    }

    fun save(prefs: SharedPreferences, cfg: ModuleConfig) {
        prefs.edit().apply {
            putBoolean(ConfigKeys.KEY_ENABLED, cfg.enabled)
            putBoolean(ConfigKeys.KEY_LOGGING_ENABLED, cfg.loggingEnabled)
            putBoolean(ConfigKeys.KEY_DEBUG_TOAST, cfg.debugToast)
            putBoolean(ConfigKeys.KEY_HOOK_VOICE_OVERLAY, cfg.hookVoiceOverlay)
            putBoolean(ConfigKeys.KEY_ANTHROPIC_FORCE_TEMP_ONE, cfg.anthropicForceTempOne)
            if (cfg.ipcToken.isNotBlank()) {
                putString(ConfigKeys.KEY_IPC_TOKEN, cfg.ipcToken)
            }
            putString(ConfigKeys.KEY_SYSTEM_PROMPT_MODE, cfg.systemPromptMode)
            putString(ConfigKeys.KEY_SYSTEM_PROMPT, cfg.systemPrompt)
            putString(ConfigKeys.KEY_AUTO_STRATEGY, cfg.autoStrategy)
            putString(ConfigKeys.KEY_VOICE_STRATEGY, cfg.voiceStrategy)
            writeMode(this, "expert", cfg.expert)
            writeMode(this, "quick", cfg.quick)
            writeMode(this, "auto", cfg.autoCustom)
            writeMode(this, "voice", cfg.voiceCustom)
            apply()
        }
    }

    private fun writeMode(editor: SharedPreferences.Editor, prefix: String, m: ModeModelConfig) {
        editor.putBoolean("${prefix}_enabled", m.enabled)
        editor.putString("${prefix}_provider", m.provider)
        editor.putString("${prefix}_base_url", m.baseUrl.trim())
        editor.putString("${prefix}_api_key", m.apiKey.trim())
        editor.putString("${prefix}_model", m.model.trim())
        editor.putString("${prefix}_thinking", m.thinking)
        editor.putString("${prefix}_temp", m.temperature.toString())
    }
}
