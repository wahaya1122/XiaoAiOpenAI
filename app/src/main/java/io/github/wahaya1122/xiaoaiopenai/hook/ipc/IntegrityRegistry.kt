package io.github.wahaya1122.xiaoaiopenai.hook.ipc

import io.github.wahaya1122.xiaoaiopenai.BuildConfig
import io.github.wahaya1122.xiaoaiopenai.data.HookRecord
import io.github.wahaya1122.xiaoaiopenai.data.HookState
import io.github.wahaya1122.xiaoaiopenai.data.HostStatusCodec
import io.github.wahaya1122.xiaoaiopenai.data.HostStatusSnapshot
import io.github.wahaya1122.xiaoaiopenai.domain.ThinkingLevel
import java.util.concurrent.ConcurrentHashMap

object IntegrityRegistry {
    private val records = ConcurrentHashMap<String, HookRecord>()

    @Volatile
    var moduleVersion: String = BuildConfig.VERSION_NAME

    @Volatile
    var hostPackageVersion: String = "unknown"

    @Volatile
    var dexKitStatus: String = "待命（纯 DexKit + 缓存）"

    @Volatile
    var lastAiMode: String = "-"

    @Volatile
    var lastProvider: String = "-"

    @Volatile
    var lastModel: String = "-"

    @Volatile
    var lastThinking: String = "-"

    @Volatile
    var lastThinkingLevel: ThinkingLevel? = null

    @Volatile
    var lastAnthropicForceTempOne: Boolean = true

    @Volatile
    var lastRequestTime: Long = 0L

    fun record(id: String, title: String, target: String, state: HookState, detail: String) {
        records[id] = HookRecord(id, title, target, state, detail)
    }

    fun recordRequest(
        modeName: String,
        providerDisplay: String,
        model: String,
        thinkingLevel: ThinkingLevel?,
        anthropicForceTempOne: Boolean
    ) {
        lastAiMode = modeName
        lastProvider = providerDisplay
        lastModel = model
        lastThinking = thinkingLevel?.wireId ?: "-"
        lastThinkingLevel = thinkingLevel
        lastAnthropicForceTempOne = anthropicForceTempOne
        lastRequestTime = System.currentTimeMillis()
    }

    fun snapshot(): HostStatusSnapshot = HostStatusSnapshot(
        connected = true,
        moduleVersion = moduleVersion,
        hostVersion = hostPackageVersion,
        dexKitStatus = dexKitStatus,
        lastAiMode = lastAiMode,
        lastProvider = lastProvider,
        lastModel = lastModel,
        lastThinking = lastThinking,
        lastRequestTime = lastRequestTime,
        hooks = records.values.sortedBy { it.id }
    )

    fun toStatusJson(): String = HostStatusCodec.encode(snapshot())
}
