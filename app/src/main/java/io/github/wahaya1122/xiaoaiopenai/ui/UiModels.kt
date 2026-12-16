package io.github.wahaya1122.xiaoaiopenai.ui

import io.github.wahaya1122.xiaoaiopenai.hook.HookState

data class HookStatusItem(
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
    val hooks: List<HookStatusItem> = emptyList()
)
