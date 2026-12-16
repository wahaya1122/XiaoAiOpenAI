package io.github.wahaya1122.xiaoaiopenai.config

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

object ConfigRepository {

    fun load(prefs: SharedPreferences): ModuleConfig {
        val rawProviders = prefs.getString(ConfigKeys.KEY_PROVIDERS_JSON, null)
        if (rawProviders == null && hasLegacyConfig(prefs)) {
            val migrated = migrateFromLegacy(prefs)
            save(prefs, migrated)
            return migrated
        }

        val providers = parseProviders(rawProviders)
        val globalReplaceEnabled = prefs.getBoolean(
            ConfigKeys.KEY_PROMPT_REPLACE_ENABLED,
            listOf(ConfigKeys.MODE_EXPERT, ConfigKeys.MODE_QUICK, ConfigKeys.MODE_AUTO, ConfigKeys.MODE_VOICE)
                .any { prefs.getBoolean("${it}_prompt_replace_enabled", false) }
        )
        val globalReplaceText = prefs.getString(ConfigKeys.KEY_PROMPT_REPLACE_TEXT, null)
            ?: listOf(ConfigKeys.MODE_EXPERT, ConfigKeys.MODE_QUICK, ConfigKeys.MODE_AUTO, ConfigKeys.MODE_VOICE)
                .firstNotNullOfOrNull { prefix ->
                    prefs.getString("${prefix}_prompt_replace_text", null)?.takeIf { it.isNotBlank() }
                }.orEmpty()

        return ModuleConfig(
            enabled = prefs.getBoolean(ConfigKeys.KEY_ENABLED, false),
            loggingEnabled = prefs.getBoolean(ConfigKeys.KEY_LOGGING_ENABLED, true),
            debugToast = prefs.getBoolean(ConfigKeys.KEY_DEBUG_TOAST, false),
            hookVoiceOverlay = prefs.getBoolean(ConfigKeys.KEY_HOOK_VOICE_OVERLAY, true),
            anthropicForceTempOne = prefs.getBoolean(ConfigKeys.KEY_ANTHROPIC_FORCE_TEMP_ONE, true),
            ipcToken = prefs.getString(ConfigKeys.KEY_IPC_TOKEN, "") ?: "",
            themeMode = prefs.getInt(ConfigKeys.KEY_THEME_MODE, ConfigKeys.THEME_SYSTEM),
            dynamicColor = prefs.getBoolean(ConfigKeys.KEY_DYNAMIC_COLOR, true),
            promptReplaceEnabled = globalReplaceEnabled,
            promptReplaceText = globalReplaceText,
            providers = providers,
            voice = readBridgeMode(prefs, ConfigKeys.MODE_VOICE, ConfigKeys.THINKING_OFF),
            auto = readBridgeMode(prefs, ConfigKeys.MODE_AUTO, ConfigKeys.THINKING_MEDIUM),
            quick = readBridgeMode(prefs, ConfigKeys.MODE_QUICK, ConfigKeys.THINKING_OFF),
            expert = readBridgeMode(prefs, ConfigKeys.MODE_EXPERT, ConfigKeys.THINKING_MEDIUM)
        )
    }

    private fun hasLegacyConfig(prefs: SharedPreferences): Boolean {
        return prefs.contains("expert_api_key") ||
            prefs.contains("quick_api_key") ||
            prefs.contains("auto_api_key") ||
            prefs.contains("voice_api_key")
    }

    private fun migrateFromLegacy(prefs: SharedPreferences): ModuleConfig {
        val providers = mutableListOf<ProviderConfig>()
        fun findOrAddProvider(nameHint: String, protocol: String, baseUrl: String, apiKey: String, model: String): String {
            if (apiKey.isBlank()) return ""
            val existing = providers.firstOrNull {
                it.protocol == protocol && it.baseUrl == baseUrl && it.apiKey == apiKey
            }
            if (existing != null) {
                if (model.isNotBlank() && model !in existing.models) {
                    val idx = providers.indexOf(existing)
                    providers[idx] = existing.copy(models = existing.models + model)
                }
                return existing.id
            }
            val id = UUID.randomUUID().toString()
            providers.add(
                ProviderConfig(
                    id = id,
                    name = nameHint,
                    protocol = protocol,
                    baseUrl = baseUrl,
                    apiKey = apiKey,
                    models = if (model.isNotBlank()) listOf(model) else emptyList()
                )
            )
            return id
        }

        val globalReplaceEnabled = prefs.getString("system_prompt_mode", "") == "replace"
        val globalReplaceText = if (globalReplaceEnabled) {
            prefs.getString("system_prompt", "") ?: ""
        } else {
            ""
        }

        fun migrateMode(prefix: String, label: String, defaultThinking: String): BridgeModeConfig {
            val enabled = prefs.getBoolean("${prefix}_enabled", false)
            val protocol = prefs.getString("${prefix}_provider", ConfigKeys.PROVIDER_OPENAI)
                ?: ConfigKeys.PROVIDER_OPENAI
            val baseUrl = prefs.getString("${prefix}_base_url", ConfigKeys.DEFAULT_OPENAI_URL)
                ?: ConfigKeys.DEFAULT_OPENAI_URL
            val apiKey = prefs.getString("${prefix}_api_key", "") ?: ""
            val model = prefs.getString("${prefix}_model", ConfigKeys.DEFAULT_MODEL)
                ?: ConfigKeys.DEFAULT_MODEL
            val thinking = prefs.getString("${prefix}_thinking", defaultThinking) ?: defaultThinking
            val temp = (prefs.getString("${prefix}_temp", ConfigKeys.DEFAULT_TEMP) ?: ConfigKeys.DEFAULT_TEMP)
                .toDoubleOrNull()?.coerceIn(0.0, 2.0) ?: 0.7
            val pid = findOrAddProvider("$label API", protocol, baseUrl, apiKey, model)
            return BridgeModeConfig(
                enabled = enabled && pid.isNotEmpty(),
                providerId = pid,
                model = model,
                thinking = thinking,
                temperature = temp
            )
        }

        return ModuleConfig(
            enabled = prefs.getBoolean(ConfigKeys.KEY_ENABLED, false),
            loggingEnabled = prefs.getBoolean(ConfigKeys.KEY_LOGGING_ENABLED, true),
            debugToast = prefs.getBoolean(ConfigKeys.KEY_DEBUG_TOAST, false),
            hookVoiceOverlay = prefs.getBoolean(ConfigKeys.KEY_HOOK_VOICE_OVERLAY, true),
            anthropicForceTempOne = prefs.getBoolean(ConfigKeys.KEY_ANTHROPIC_FORCE_TEMP_ONE, true),
            ipcToken = prefs.getString(ConfigKeys.KEY_IPC_TOKEN, "") ?: "",
            promptReplaceEnabled = globalReplaceEnabled,
            promptReplaceText = globalReplaceText,
            expert = migrateMode("expert", "专家", ConfigKeys.THINKING_MEDIUM),
            quick = migrateMode("quick", "快速", ConfigKeys.THINKING_OFF),
            auto = migrateMode("auto", "自动", ConfigKeys.THINKING_MEDIUM),
            voice = migrateMode("voice", "语音", ConfigKeys.THINKING_OFF),
            providers = providers
        )
    }

    private fun readBridgeMode(
        prefs: SharedPreferences,
        prefix: String,
        defaultThinking: String
    ): BridgeModeConfig {
        val tempStr = prefs.getString("${prefix}_temp", ConfigKeys.DEFAULT_TEMP) ?: ConfigKeys.DEFAULT_TEMP
        return BridgeModeConfig(
            enabled = prefs.getBoolean("${prefix}_bridge_enabled", false),
            providerId = prefs.getString("${prefix}_provider_id", "") ?: "",
            model = prefs.getString("${prefix}_model", "") ?: "",
            thinking = prefs.getString("${prefix}_thinking", defaultThinking) ?: defaultThinking,
            temperature = tempStr.toDoubleOrNull()?.coerceIn(0.0, 2.0) ?: 0.7
        )
    }

    fun parseProviders(raw: String?): List<ProviderConfig> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").ifBlank { UUID.randomUUID().toString() }
                    val modelsArr = obj.optJSONArray("models")
                    val models = buildList {
                        if (modelsArr != null) {
                            for (j in 0 until modelsArr.length()) {
                                val m = modelsArr.optString(j).trim()
                                if (m.isNotEmpty() && m !in this) add(m)
                            }
                        }
                    }
                    add(
                        ProviderConfig(
                            id = id,
                            name = obj.optString("name", "未命名提供商"),
                            protocol = obj.optString("protocol", ConfigKeys.PROVIDER_OPENAI),
                            baseUrl = obj.optString("baseUrl", ConfigKeys.DEFAULT_OPENAI_URL),
                            apiKey = obj.optString("apiKey", ""),
                            models = models
                        )
                    )
                }
            }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun serializeProviders(providers: List<ProviderConfig>): String {
        val arr = JSONArray()
        for (p in providers) {
            val obj = JSONObject()
            obj.put("id", p.id)
            obj.put("name", p.name.trim())
            obj.put("protocol", p.protocol)
            obj.put("baseUrl", p.baseUrl.trim())
            obj.put("apiKey", p.apiKey.trim())
            val modelsArr = JSONArray()
            p.models.distinct().filter { it.isNotBlank() }.forEach { modelsArr.put(it.trim()) }
            obj.put("models", modelsArr)
            arr.put(obj)
        }
        return arr.toString()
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
            putInt(ConfigKeys.KEY_THEME_MODE, cfg.themeMode)
            putBoolean(ConfigKeys.KEY_DYNAMIC_COLOR, cfg.dynamicColor)
            putBoolean(ConfigKeys.KEY_PROMPT_REPLACE_ENABLED, cfg.promptReplaceEnabled)
            putString(ConfigKeys.KEY_PROMPT_REPLACE_TEXT, cfg.promptReplaceText)
            putString(ConfigKeys.KEY_PROVIDERS_JSON, serializeProviders(cfg.providers))
            writeBridgeMode(this, ConfigKeys.MODE_VOICE, cfg.voice)
            writeBridgeMode(this, ConfigKeys.MODE_AUTO, cfg.auto)
            writeBridgeMode(this, ConfigKeys.MODE_QUICK, cfg.quick)
            writeBridgeMode(this, ConfigKeys.MODE_EXPERT, cfg.expert)
            apply()
        }
    }

    private fun writeBridgeMode(editor: SharedPreferences.Editor, prefix: String, m: BridgeModeConfig) {
        editor.putBoolean("${prefix}_bridge_enabled", m.enabled)
        editor.putString("${prefix}_provider_id", m.providerId)
        editor.putString("${prefix}_model", m.model.trim())
        editor.putString("${prefix}_thinking", m.thinking)
        editor.putString("${prefix}_temp", m.temperature.toString())
    }
}
