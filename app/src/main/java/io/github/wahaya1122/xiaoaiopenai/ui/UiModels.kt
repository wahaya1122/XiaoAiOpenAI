package io.github.wahaya1122.xiaoaiopenai.ui

import io.github.wahaya1122.xiaoaiopenai.config.ConfigKeys
import io.github.wahaya1122.xiaoaiopenai.config.ModeModelConfig
import org.json.JSONObject

data class HookStatusUi(
    val id: String,
    val title: String,
    val target: String,
    val state: String,
    val detail: String
)

data class HostStatusUi(
    val connected: Boolean = false,
    val hostVersion: String = "未连接（请先唤醒一次超级小爱）",
    val dexKitStatus: String = "待命",
    val lastAiMode: String = "-",
    val lastProvider: String = "-",
    val lastModel: String = "-",
    val lastThinking: String = "-",
    val lastRequestTime: Long = 0L,
    val hooks: List<HookStatusUi> = emptyList(),
    val logs: List<String> = emptyList()
)

data class ModeDraft(
    val enabled: Boolean,
    val provider: String,
    val baseUrl: String,
    val apiKey: String,
    val model: String,
    val thinking: String,
    val temp: String
) {
    fun toModeModelConfig(): ModeModelConfig = ModeModelConfig(
        enabled = enabled,
        provider = provider,
        baseUrl = baseUrl.trim(),
        apiKey = apiKey.trim(),
        model = model.trim(),
        thinking = thinking,
        temperature = temp.trim().toDoubleOrNull()?.coerceIn(0.0, 2.0) ?: 0.7
    )

    companion object {
        fun fromConfig(c: ModeModelConfig): ModeDraft = ModeDraft(
            enabled = c.enabled,
            provider = c.provider,
            baseUrl = c.baseUrl,
            apiKey = c.apiKey,
            model = c.model,
            thinking = c.thinking,
            temp = c.temperature.toString().ifBlank { ConfigKeys.DEFAULT_TEMP }
        )
    }
}

fun parseHostStatus(raw: String): HostStatusUi {
    return try {
        val root = JSONObject(raw)
        val hooksArr = root.optJSONArray("hooks")
        val hooks = buildList {
            if (hooksArr != null) {
                for (i in 0 until hooksArr.length()) {
                    val o = hooksArr.optJSONObject(i) ?: continue
                    add(
                        HookStatusUi(
                            id = o.optString("id"),
                            title = o.optString("title"),
                            target = o.optString("target"),
                            state = o.optString("state"),
                            detail = o.optString("detail")
                        )
                    )
                }
            }
        }
        val logsArr = root.optJSONArray("logs")
        val logs = buildList {
            if (logsArr != null) {
                for (i in 0 until logsArr.length()) {
                    add(logsArr.optString(i))
                }
            }
        }
        HostStatusUi(
            connected = true,
            hostVersion = root.optString("hostVersion", "unknown"),
            dexKitStatus = root.optString("dexKitStatus", "待命（主路径优先）"),
            lastAiMode = root.optString("lastAiMode", "-"),
            lastProvider = root.optString("lastProvider", "-"),
            lastModel = root.optString("lastModel", "-"),
            lastThinking = root.optString("lastThinking", "-"),
            lastRequestTime = root.optLong("lastRequestTime", 0L),
            hooks = hooks,
            logs = logs
        )
    } catch (_: Throwable) {
        HostStatusUi(connected = false)
    }
}
