package io.github.wahaya1122.xiaoaiopenai.data

import android.content.SharedPreferences
import io.github.wahaya1122.xiaoaiopenai.domain.BridgeMode
import io.github.wahaya1122.xiaoaiopenai.domain.BridgeModeConfig
import io.github.wahaya1122.xiaoaiopenai.domain.ModuleConfig
import io.github.wahaya1122.xiaoaiopenai.domain.Protocol
import io.github.wahaya1122.xiaoaiopenai.domain.ProviderConfig
import io.github.wahaya1122.xiaoaiopenai.domain.ThemeMode
import io.github.wahaya1122.xiaoaiopenai.domain.ThinkingLevel
import io.github.wahaya1122.xiaoaiopenai.domain.UiStyle
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

object ConfigRepository {
    private const val BACKUP_SCHEMA_VERSION = 1

    fun load(prefs: SharedPreferences): ModuleConfig {
        val rawProviders = prefs.getString(ConfigKeys.KEY_PROVIDERS_JSON, null)
        if (rawProviders == null && hasLegacyConfig(prefs)) {
            val migrated = migrateFromLegacy(prefs)
            // RemotePreferences in the hooked host process is read-only; ignore write failures there.
            runCatching { save(prefs, migrated) }
            return migrated
        }

        val providers = parseProviders(rawProviders)
        val modeKeys = listOf(BridgeMode.EXPERT, BridgeMode.QUICK, BridgeMode.AUTO, BridgeMode.VOICE)
        val globalReplaceEnabled = prefs.getBoolean(
            ConfigKeys.KEY_PROMPT_REPLACE_ENABLED,
            modeKeys.any { prefs.getBoolean("${it.key}_prompt_replace_enabled", false) }
        )
        val globalReplaceText = prefs.getString(ConfigKeys.KEY_PROMPT_REPLACE_TEXT, null)
            ?: modeKeys.firstNotNullOfOrNull { mode ->
                prefs.getString("${mode.key}_prompt_replace_text", null)?.takeIf { it.isNotBlank() }
            }.orEmpty()

        return ModuleConfig(
            enabled = prefs.getBoolean(ConfigKeys.KEY_ENABLED, false),
            loggingEnabled = prefs.getBoolean(ConfigKeys.KEY_LOGGING_ENABLED, true),
            debugToast = prefs.getBoolean(ConfigKeys.KEY_DEBUG_TOAST, false),
            hookVoiceOverlay = prefs.getBoolean(ConfigKeys.KEY_HOOK_VOICE_OVERLAY, true),
            anthropicForceTempOne = prefs.getBoolean(ConfigKeys.KEY_ANTHROPIC_FORCE_TEMP_ONE, true),
            ipcToken = prefs.getString(ConfigKeys.KEY_IPC_TOKEN, "").orEmpty(),
            uiStyle = UiStyle.fromCode(prefs.getInt(ConfigKeys.KEY_UI_STYLE, UiStyle.MIUIX.code)),
            themeMode = ThemeMode.fromCode(prefs.getInt(ConfigKeys.KEY_THEME_MODE, ThemeMode.SYSTEM.code)),
            dynamicColor = prefs.getBoolean(ConfigKeys.KEY_DYNAMIC_COLOR, true),
            miuixFloatingNavBar = prefs.getBoolean(ConfigKeys.KEY_MIUIX_FLOATING_NAV_BAR, false),
            miuixLiquidGlass = prefs.getBoolean(ConfigKeys.KEY_MIUIX_LIQUID_GLASS, false),
            promptReplaceEnabled = globalReplaceEnabled,
            promptReplaceText = globalReplaceText,
            providers = providers,
            voice = readBridgeMode(prefs, BridgeMode.VOICE),
            auto = readBridgeMode(prefs, BridgeMode.AUTO),
            quick = readBridgeMode(prefs, BridgeMode.QUICK),
            expert = readBridgeMode(prefs, BridgeMode.EXPERT)
        )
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
            putInt(ConfigKeys.KEY_UI_STYLE, cfg.uiStyle.code)
            putInt(ConfigKeys.KEY_THEME_MODE, cfg.themeMode.code)
            putBoolean(ConfigKeys.KEY_DYNAMIC_COLOR, cfg.dynamicColor)
            putBoolean(ConfigKeys.KEY_MIUIX_FLOATING_NAV_BAR, cfg.miuixFloatingNavBar)
            putBoolean(ConfigKeys.KEY_MIUIX_LIQUID_GLASS, cfg.miuixLiquidGlass)
            putBoolean(ConfigKeys.KEY_PROMPT_REPLACE_ENABLED, cfg.promptReplaceEnabled)
            putString(ConfigKeys.KEY_PROMPT_REPLACE_TEXT, cfg.promptReplaceText)
            putString(ConfigKeys.KEY_PROVIDERS_JSON, serializeProviders(cfg.providers))
            BridgeMode.entries.forEach { mode ->
                writeBridgeMode(this, mode, cfg.modeConfig(mode))
            }
            apply()
        }
    }

    fun exportToJson(cfg: ModuleConfig): String {
        val modesObj = JSONObject()
        BridgeMode.entries.forEach { mode ->
            val m = cfg.modeConfig(mode)
            modesObj.put(
                mode.key,
                JSONObject()
                    .put("enabled", m.enabled)
                    .put("providerId", m.providerId)
                    .put("model", m.model.trim())
                    .put("thinking", m.thinking.wireId)
                    .put("temperature", m.temperature)
            )
        }
        val root = JSONObject()
            .put("schemaVersion", BACKUP_SCHEMA_VERSION)
            .put("enabled", cfg.enabled)
            .put("loggingEnabled", cfg.loggingEnabled)
            .put("debugToast", cfg.debugToast)
            .put("hookVoiceOverlay", cfg.hookVoiceOverlay)
            .put("anthropicForceTempOne", cfg.anthropicForceTempOne)
            .put("uiStyle", cfg.uiStyle.code)
            .put("themeMode", cfg.themeMode.code)
            .put("dynamicColor", cfg.dynamicColor)
            .put("miuixFloatingNavBar", cfg.miuixFloatingNavBar)
            .put("miuixLiquidGlass", cfg.miuixLiquidGlass)
            .put("promptReplaceEnabled", cfg.promptReplaceEnabled)
            .put("promptReplaceText", cfg.promptReplaceText)
            .put("providers", JSONArray(serializeProviders(cfg.providers)))
            .put("modes", modesObj)
        // Intentionally omit ipcToken from backups so device-local IPC authentication tokens stay private.
        return root.toString(2)
    }

    fun importFromJson(raw: String, existing: ModuleConfig): ModuleConfig? {
        if (raw.isBlank()) return null
        return try {
            val root = JSONObject(raw)
            val providersArr = root.optJSONArray("providers")
            val providers = if (providersArr != null) {
                parseProviders(providersArr.toString())
            } else {
                existing.providers
            }
            val modesObj = root.optJSONObject("modes")
            fun parseMode(mode: BridgeMode, fallback: BridgeModeConfig): BridgeModeConfig {
                val obj = modesObj?.optJSONObject(mode.key) ?: return fallback
                val rawTemp = obj.opt("temperature")?.toString()
                return BridgeModeConfig(
                    enabled = obj.optBoolean("enabled", fallback.enabled),
                    providerId = obj.optString("providerId", fallback.providerId),
                    model = obj.optString("model", fallback.model).trim(),
                    thinking = ThinkingLevel.fromWireId(obj.optString("thinking", fallback.thinking.wireId), mode.defaultThinking),
                    temperature = parseTemperature(rawTemp)
                )
            }
            ModuleConfig(
                enabled = root.optBoolean("enabled", existing.enabled),
                loggingEnabled = root.optBoolean("loggingEnabled", existing.loggingEnabled),
                debugToast = root.optBoolean("debugToast", existing.debugToast),
                hookVoiceOverlay = root.optBoolean("hookVoiceOverlay", existing.hookVoiceOverlay),
                anthropicForceTempOne = root.optBoolean("anthropicForceTempOne", existing.anthropicForceTempOne),
                ipcToken = existing.ipcToken,
                uiStyle = UiStyle.fromCode(root.optInt("uiStyle", existing.uiStyle.code)),
                themeMode = ThemeMode.fromCode(root.optInt("themeMode", existing.themeMode.code)),
                dynamicColor = root.optBoolean("dynamicColor", existing.dynamicColor),
                miuixFloatingNavBar = root.optBoolean("miuixFloatingNavBar", existing.miuixFloatingNavBar),
                miuixLiquidGlass = root.optBoolean("miuixLiquidGlass", existing.miuixLiquidGlass),
                promptReplaceEnabled = root.optBoolean("promptReplaceEnabled", existing.promptReplaceEnabled),
                promptReplaceText = root.optString("promptReplaceText", existing.promptReplaceText),
                providers = providers,
                voice = parseMode(BridgeMode.VOICE, existing.voice),
                auto = parseMode(BridgeMode.AUTO, existing.auto),
                quick = parseMode(BridgeMode.QUICK, existing.quick),
                expert = parseMode(BridgeMode.EXPERT, existing.expert)
            )
        } catch (_: Throwable) {
            null
        }
    }

    fun ensureIpcToken(prefs: SharedPreferences): String {
        val existing = prefs.getString(ConfigKeys.KEY_IPC_TOKEN, "")?.trim().orEmpty()
        if (existing.isNotEmpty()) return existing
        val generated = UUID.randomUUID().toString()
        prefs.edit().putString(ConfigKeys.KEY_IPC_TOKEN, generated).apply()
        return generated
    }

    fun parseProviders(raw: String?): List<ProviderConfig> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").ifBlank { UUID.randomUUID().toString() }
                    val protocol = Protocol.fromWireId(obj.optString("protocol"))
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
                            protocol = protocol,
                            baseUrl = obj.optString("baseUrl", protocol.defaultBaseUrl),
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
            val modelsArr = JSONArray()
            p.models.asSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
                .forEach { modelsArr.put(it) }

            arr.put(
                JSONObject()
                    .put("id", p.id)
                    .put("name", p.name.trim())
                    .put("protocol", p.protocol.wireId)
                    .put("baseUrl", p.baseUrl.trim())
                    .put("apiKey", p.apiKey.trim())
                    .put("models", modelsArr)
            )
        }
        return arr.toString()
    }

    private fun readBridgeMode(prefs: SharedPreferences, mode: BridgeMode): BridgeModeConfig {
        val prefix = mode.key
        val tempStr = prefs.getString("${prefix}_temp", ConfigKeys.DEFAULT_TEMP) ?: ConfigKeys.DEFAULT_TEMP
        return BridgeModeConfig(
            enabled = prefs.getBoolean("${prefix}_bridge_enabled", false),
            providerId = prefs.getString("${prefix}_provider_id", "").orEmpty(),
            model = prefs.getString("${prefix}_model", "").orEmpty(),
            thinking = ThinkingLevel.fromWireId(prefs.getString("${prefix}_thinking", null), mode.defaultThinking),
            temperature = parseTemperature(tempStr)
        )
    }

    private fun writeBridgeMode(editor: SharedPreferences.Editor, mode: BridgeMode, cfg: BridgeModeConfig) {
        val prefix = mode.key
        editor.putBoolean("${prefix}_bridge_enabled", cfg.enabled)
        editor.putString("${prefix}_provider_id", cfg.providerId)
        editor.putString("${prefix}_model", cfg.model.trim())
        editor.putString("${prefix}_thinking", cfg.thinking.wireId)
        editor.putString("${prefix}_temp", cfg.temperature.toString())
    }

    private fun parseTemperature(raw: String?): Double =
        raw?.toDoubleOrNull()
            ?.coerceIn(BridgeModeConfig.MIN_TEMPERATURE, BridgeModeConfig.MAX_TEMPERATURE)
            ?: BridgeModeConfig.DEFAULT_TEMPERATURE

    private fun hasLegacyConfig(prefs: SharedPreferences): Boolean =
        BridgeMode.entries.any { prefs.contains("${it.key}_api_key") }

    private fun migrateFromLegacy(prefs: SharedPreferences): ModuleConfig {
        val providers = mutableListOf<ProviderConfig>()

        fun findOrAddProvider(
            nameHint: String,
            protocol: Protocol,
            baseUrl: String,
            apiKey: String,
            model: String
        ): String {
            if (apiKey.isBlank()) return ""
            val existingIdx = providers.indexOfFirst {
                it.protocol == protocol && it.baseUrl == baseUrl && it.apiKey == apiKey
            }
            if (existingIdx >= 0) {
                val existing = providers[existingIdx]
                if (model.isNotBlank() && model !in existing.models) {
                    providers[existingIdx] = existing.copy(models = existing.models + model)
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
            prefs.getString("system_prompt", "").orEmpty()
        } else {
            ""
        }

        fun migrateMode(mode: BridgeMode): BridgeModeConfig {
            val prefix = mode.key
            val enabled = prefs.getBoolean("${prefix}_enabled", false)
            val protocol = Protocol.fromWireId(prefs.getString("${prefix}_provider", Protocol.OPENAI_CHAT.wireId))
            val baseUrl = prefs.getString("${prefix}_base_url", protocol.defaultBaseUrl) ?: protocol.defaultBaseUrl
            val apiKey = prefs.getString("${prefix}_api_key", "").orEmpty()
            val model = prefs.getString("${prefix}_model", ConfigKeys.DEFAULT_MODEL) ?: ConfigKeys.DEFAULT_MODEL
            val thinking = ThinkingLevel.fromWireId(prefs.getString("${prefix}_thinking", null), mode.defaultThinking)
            val temp = parseTemperature(prefs.getString("${prefix}_temp", ConfigKeys.DEFAULT_TEMP))
            val label = mode.title.removeSuffix("模式")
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
            ipcToken = prefs.getString(ConfigKeys.KEY_IPC_TOKEN, "").orEmpty(),
            promptReplaceEnabled = globalReplaceEnabled,
            promptReplaceText = globalReplaceText,
            expert = migrateMode(BridgeMode.EXPERT),
            quick = migrateMode(BridgeMode.QUICK),
            auto = migrateMode(BridgeMode.AUTO),
            voice = migrateMode(BridgeMode.VOICE),
            providers = providers
        )
    }
}
