package io.github.wahaya1122.xiaoaiopenai.domain

enum class ThinkingLevel(
    val wireId: String,
    val displayName: String,
    val anthropicBudgetTokens: Int?
) {
    OFF(wireId = "off", displayName = "关闭", anthropicBudgetTokens = null),
    LOW(wireId = "low", displayName = "低", anthropicBudgetTokens = 1024),
    MEDIUM(wireId = "medium", displayName = "中", anthropicBudgetTokens = 4096),
    HIGH(wireId = "high", displayName = "高", anthropicBudgetTokens = 16384);

    val isEnabled: Boolean
        get() = this != OFF

    val responsesEffort: String
        get() = if (this == OFF) "none" else wireId

    companion object {
        fun fromWireId(raw: String?, default: ThinkingLevel = OFF): ThinkingLevel {
            val normalized = raw?.trim()?.lowercase().orEmpty()
            return entries.firstOrNull { it.wireId == normalized } ?: default
        }
    }
}
