package io.github.wahaya1122.xiaoaiopenai.domain

enum class BridgeMode(
    val key: String,
    val title: String,
    val description: String,
    val defaultThinking: ThinkingLevel
) {
    VOICE(
        key = "voice",
        title = "语音模式",
        description = "长按电源键或语音浮层唤醒时使用",
        defaultThinking = ThinkingLevel.OFF
    ),
    AUTO(
        key = "auto",
        title = "自动模式",
        description = "超级小爱处于「自动」模式时使用",
        defaultThinking = ThinkingLevel.MEDIUM
    ),
    QUICK(
        key = "quick",
        title = "快速模式",
        description = "超级小爱处于「快速」模式时使用",
        defaultThinking = ThinkingLevel.OFF
    ),
    EXPERT(
        key = "expert",
        title = "专家模式",
        description = "超级小爱处于「专家」模式时使用",
        defaultThinking = ThinkingLevel.MEDIUM
    );

    companion object {
        fun fromHostModeName(modeName: String?): BridgeMode = when (modeName?.trim()?.uppercase()) {
            "FAST", "QUICK" -> QUICK
            "AUTO" -> AUTO
            "VOICE" -> VOICE
            else -> EXPERT
        }
    }
}
