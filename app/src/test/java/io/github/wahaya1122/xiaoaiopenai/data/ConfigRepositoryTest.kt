package io.github.wahaya1122.xiaoaiopenai.data

import android.content.SharedPreferences
import io.github.wahaya1122.xiaoaiopenai.domain.BridgeModeConfig
import io.github.wahaya1122.xiaoaiopenai.domain.ModuleConfig
import io.github.wahaya1122.xiaoaiopenai.domain.Protocol
import io.github.wahaya1122.xiaoaiopenai.domain.ProviderConfig
import io.github.wahaya1122.xiaoaiopenai.domain.ThemeMode
import io.github.wahaya1122.xiaoaiopenai.domain.ThinkingLevel
import io.github.wahaya1122.xiaoaiopenai.domain.UiStyle
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfigRepositoryTest {

    private class FakeSharedPreferences(
        initial: Map<String, Any?> = emptyMap()
    ) : SharedPreferences {
        private val data = initial.toMutableMap()

        override fun getAll(): MutableMap<String, *> = data.toMutableMap()
        override fun getString(key: String?, defValue: String?): String? = data[key] as? String ?: defValue
        @Suppress("UNCHECKED_CAST")
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
            data[key] as? MutableSet<String> ?: defValues
        override fun getInt(key: String?, defValue: Int): Int = data[key] as? Int ?: defValue
        override fun getLong(key: String?, defValue: Long): Long = data[key] as? Long ?: defValue
        override fun getFloat(key: String?, defValue: Float): Float = data[key] as? Float ?: defValue
        override fun getBoolean(key: String?, defValue: Boolean): Boolean = data[key] as? Boolean ?: defValue
        override fun contains(key: String?): Boolean = data.containsKey(key)
        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            private val pending = mutableMapOf<String, Any?>()
            private var clearAll = false
            override fun putString(key: String?, value: String?) = apply { if (key != null) pending[key] = value }
            override fun putStringSet(key: String?, values: MutableSet<String>?) = apply { if (key != null) pending[key] = values }
            override fun putInt(key: String?, value: Int) = apply { if (key != null) pending[key] = value }
            override fun putLong(key: String?, value: Long) = apply { if (key != null) pending[key] = value }
            override fun putFloat(key: String?, value: Float) = apply { if (key != null) pending[key] = value }
            override fun putBoolean(key: String?, value: Boolean) = apply { if (key != null) pending[key] = value }
            override fun remove(key: String?) = apply { if (key != null) pending[key] = null }
            override fun clear() = apply { clearAll = true }
            override fun commit(): Boolean {
                apply()
                return true
            }
            override fun apply() {
                if (clearAll) data.clear()
                pending.forEach { (k, v) -> if (v == null) data.remove(k) else data[k] = v }
            }
        }
        override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
        override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
    }

    @Test
    fun saveAndLoad_roundTripsUiStyleProvidersAndModes() {
        val prefs = FakeSharedPreferences()
        val provider = ProviderConfig(
            id = "p1",
            name = "Ollama",
            protocol = Protocol.OPENAI_CHAT,
            baseUrl = "http://127.0.0.1:11434/v1",
            apiKey = "",
            models = listOf("qwen2.5:7b", "deepseek-r1:8b")
        )
        val original = ModuleConfig(
            enabled = true,
            loggingEnabled = false,
            debugToast = true,
            hookVoiceOverlay = false,
            anthropicForceTempOne = false,
            ipcToken = "tok-123",
            uiStyle = UiStyle.MATERIAL3,
            themeMode = ThemeMode.DARK,
            dynamicColor = false,
            miuixFloatingNavBar = true,
            miuixLiquidGlass = true,
            promptReplaceEnabled = true,
            promptReplaceText = "Be concise",
            providers = listOf(provider),
            expert = BridgeModeConfig(
                enabled = true,
                providerId = "p1",
                model = "deepseek-r1:8b",
                thinking = ThinkingLevel.HIGH,
                temperature = 0.6
            )
        )

        ConfigRepository.save(prefs, original)
        val loaded = ConfigRepository.load(prefs)

        assertEquals(UiStyle.MATERIAL3, loaded.uiStyle)
        assertEquals(ThemeMode.DARK, loaded.themeMode)
        assertFalse(loaded.dynamicColor)
        assertTrue(loaded.miuixFloatingNavBar)
        assertTrue(loaded.miuixLiquidGlass)
        assertTrue(loaded.enabled)
        assertEquals("tok-123", loaded.ipcToken)
        assertEquals(1, loaded.providers.size)
        assertEquals(listOf("qwen2.5:7b", "deepseek-r1:8b"), loaded.providers[0].models)
        assertEquals("deepseek-r1:8b", loaded.expert.model)
        assertEquals(ThinkingLevel.HIGH, loaded.expert.thinking)
        assertEquals(0.6, loaded.expert.temperature, 0.001)
    }

    @Test
    fun exportAndImportJson_omitsIpcTokenAndPreservesExistingToken() {
        val original = ModuleConfig(
            enabled = true,
            ipcToken = "secret-device-token",
            uiStyle = UiStyle.MATERIAL3,
            themeMode = ThemeMode.LIGHT,
            miuixFloatingNavBar = true,
            miuixLiquidGlass = true,
            providers = listOf(
                ProviderConfig(
                    id = "p-anthropic",
                    name = "Claude",
                    protocol = Protocol.ANTHROPIC,
                    baseUrl = "https://api.anthropic.com/v1",
                    apiKey = "sk-ant-test",
                    models = listOf("claude-sonnet-4")
                )
            ),
            voice = BridgeModeConfig(
                enabled = true,
                providerId = "p-anthropic",
                model = "claude-sonnet-4",
                thinking = ThinkingLevel.MEDIUM,
                temperature = 1.0
            )
        )

        val json = ConfigRepository.exportToJson(original)
        assertFalse(JSONObject(json).has("ipcToken"))

        val targetExisting = ModuleConfig(ipcToken = "new-device-token")
        val imported = ConfigRepository.importFromJson(json, targetExisting)
        assertNotNull(imported)
        assertEquals("new-device-token", imported!!.ipcToken)
        assertEquals(UiStyle.MATERIAL3, imported.uiStyle)
        assertEquals(ThemeMode.LIGHT, imported.themeMode)
        assertTrue(imported.miuixFloatingNavBar)
        assertTrue(imported.miuixLiquidGlass)
        assertEquals(1, imported.providers.size)
        assertEquals("claude-sonnet-4", imported.voice.model)
        assertEquals(ThinkingLevel.MEDIUM, imported.voice.thinking)

        assertNull(ConfigRepository.importFromJson("{invalid", targetExisting))
    }

    @Test
    fun load_migratesLegacyConfig() {
        val prefs = FakeSharedPreferences(
            mapOf(
                "enabled" to true,
                "system_prompt_mode" to "replace",
                "system_prompt" to "Legacy prompt",
                "expert_enabled" to true,
                "expert_provider" to "anthropic",
                "expert_base_url" to "https://api.anthropic.com",
                "expert_api_key" to "sk-legacy",
                "expert_model" to "claude-sonnet-4"
            )
        )

        val migrated = ConfigRepository.load(prefs)
        assertTrue(migrated.enabled)
        assertTrue(migrated.promptReplaceEnabled)
        assertEquals("Legacy prompt", migrated.promptReplaceText)
        assertEquals(1, migrated.providers.size)
        assertEquals(Protocol.ANTHROPIC, migrated.providers[0].protocol)
        assertTrue(migrated.expert.enabled)
        assertEquals("claude-sonnet-4", migrated.expert.model)
    }

    @Test
    fun saveLoadAndBackup_roundTripsUiAgentAndSupportsLegacyJsonWithoutUiAgent() {
        val prefs = FakeSharedPreferences()
        val ua = io.github.wahaya1122.xiaoaiopenai.domain.UiAgentConfig(
            enabled = true,
            providerId = "p-vision",
            model = "qwen2.5-vl-72b",
            thinking = ThinkingLevel.HIGH,
            temperature = 0.15,
            coordMode = io.github.wahaya1122.xiaoaiopenai.domain.UiAgentCoordMode.NORM_1,
            maxSteps = 22,
            stepDelayMs = 1200,
            screenshotMaxEdge = 1440,
            screenshotQuality = 82,
            includeAccessibilityHint = false,
            showStatusOverlay = false,
            customPrompt = "Wait carefully after search"
        )
        val original = ModuleConfig(
            enabled = true,
            ipcToken = "tok-ua",
            uiAgent = ua
        )

        ConfigRepository.save(prefs, original)
        val loaded = ConfigRepository.load(prefs)
        assertEquals(ua, loaded.uiAgent)

        val exported = ConfigRepository.exportToJson(original)
        val imported = ConfigRepository.importFromJson(exported, ModuleConfig(ipcToken = "keep-me"))
        assertNotNull(imported)
        assertEquals("keep-me", imported!!.ipcToken)
        assertEquals(ua, imported.uiAgent)

        val legacyJson = JSONObject(exported).apply { remove("uiAgent") }.toString()
        val importedLegacy = ConfigRepository.importFromJson(legacyJson, original)
        assertNotNull(importedLegacy)
        assertEquals(ua, importedLegacy!!.uiAgent)
    }
}
