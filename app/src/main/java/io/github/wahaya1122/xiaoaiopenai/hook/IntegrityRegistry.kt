package io.github.wahaya1122.xiaoaiopenai.hook

import io.github.wahaya1122.xiaoaiopenai.log.ModuleLogger
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

enum class HookState {
    PENDING,
    OK,
    FALLBACK,
    FAILED
}

data class HookRecord(
    val id: String,
    val title: String,
    val target: String,
    val state: HookState,
    val detail: String
)

object IntegrityRegistry {
    private val records = ConcurrentHashMap<String, HookRecord>()

    @Volatile
    var moduleVersion: String = "2.1.0"

    @Volatile
    var hostPackageVersion: String = "unknown"

    @Volatile
    var dexKitStatus: String = "待命（主路径优先）"

    @Volatile
    var lastAiMode: String = "-"

    @Volatile
    var lastProvider: String = "-"

    @Volatile
    var lastModel: String = "-"

    @Volatile
    var lastThinking: String = "-"

    @Volatile
    var lastRequestTime: Long = 0L

    fun record(id: String, title: String, target: String, state: HookState, detail: String) {
        records[id] = HookRecord(id, title, target, state, detail)
    }

    fun allRecords(): List<HookRecord> = records.values.sortedBy { it.id }

    fun toStatusJson(): String {
        val root = JSONObject()
        root.put("moduleVersion", moduleVersion)
        root.put("hostVersion", hostPackageVersion)
        root.put("dexKitStatus", dexKitStatus)
        root.put("lastAiMode", lastAiMode)
        root.put("lastProvider", lastProvider)
        root.put("lastModel", lastModel)
        root.put("lastThinking", lastThinking)
        root.put("lastRequestTime", lastRequestTime)

        val hooksArr = JSONArray()
        for (r in allRecords()) {
            val obj = JSONObject()
            obj.put("id", r.id)
            obj.put("title", r.title)
            obj.put("target", r.target)
            obj.put("state", r.state.name)
            obj.put("detail", r.detail)
            hooksArr.put(obj)
        }
        root.put("hooks", hooksArr)

        val logsArr = JSONArray()
        for (line in ModuleLogger.getRecentLogs()) {
            logsArr.put(line)
        }
        root.put("logs", logsArr)
        return root.toString()
    }
}
