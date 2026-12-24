package io.github.wahaya1122.xiaoaiopenai.data

import org.json.JSONArray
import org.json.JSONObject

enum class HookState(val wireId: String) {
    PENDING("pending"),
    OK("ok"),
    FALLBACK("fallback"),
    FAILED("failed");

    companion object {
        fun fromWireId(raw: String?): HookState {
            val normalized = raw?.trim()?.lowercase().orEmpty()
            return entries.firstOrNull {
                it.wireId == normalized || it.name.lowercase() == normalized
            } ?: PENDING
        }
    }
}

data class HookRecord(
    val id: String,
    val title: String,
    val target: String,
    val state: HookState,
    val detail: String
)

data class HostStatusSnapshot(
    val connected: Boolean = false,
    val moduleVersion: String = "-",
    val hostVersion: String = "未连接（请先在 LSPosed 中激活并重启超级小爱）",
    val dexKitStatus: String = "-",
    val lastAiMode: String = "-",
    val lastProvider: String = "-",
    val lastModel: String = "-",
    val lastThinking: String = "-",
    val lastRequestTime: Long = 0L,
    val hooks: List<HookRecord> = emptyList()
)

object HostStatusCodec {

    fun encode(snapshot: HostStatusSnapshot): String {
        val hooksArr = JSONArray()
        for (r in snapshot.hooks) {
            hooksArr.put(
                JSONObject()
                    .put("id", r.id)
                    .put("title", r.title)
                    .put("target", r.target)
                    .put("state", r.state.wireId)
                    .put("detail", r.detail)
            )
        }
        return JSONObject()
            .put("moduleVersion", snapshot.moduleVersion)
            .put("hostVersion", snapshot.hostVersion)
            .put("dexKitStatus", snapshot.dexKitStatus)
            .put("lastAiMode", snapshot.lastAiMode)
            .put("lastProvider", snapshot.lastProvider)
            .put("lastModel", snapshot.lastModel)
            .put("lastThinking", snapshot.lastThinking)
            .put("lastRequestTime", snapshot.lastRequestTime)
            .put("hooks", hooksArr)
            .toString()
    }

    fun decode(raw: String): HostStatusSnapshot {
        return try {
            val root = JSONObject(raw)
            val hooksArr = root.optJSONArray("hooks")
            val hooks = buildList {
                if (hooksArr != null) {
                    for (i in 0 until hooksArr.length()) {
                        val obj = hooksArr.optJSONObject(i) ?: continue
                        val state = HookState.fromWireId(obj.optString("state", HookState.PENDING.wireId))
                        add(
                            HookRecord(
                                id = obj.optString("id"),
                                title = obj.optString("title"),
                                target = obj.optString("target"),
                                state = state,
                                detail = obj.optString("detail")
                            )
                        )
                    }
                }
            }
            HostStatusSnapshot(
                connected = true,
                moduleVersion = root.optString("moduleVersion", "-"),
                hostVersion = root.optString("hostVersion", "-"),
                dexKitStatus = root.optString("dexKitStatus", "-"),
                lastAiMode = root.optString("lastAiMode", "-"),
                lastProvider = root.optString("lastProvider", "-"),
                lastModel = root.optString("lastModel", "-"),
                lastThinking = root.optString("lastThinking", "-"),
                lastRequestTime = root.optLong("lastRequestTime", 0L),
                hooks = hooks
            )
        } catch (_: Throwable) {
            HostStatusSnapshot(connected = false)
        }
    }
}
