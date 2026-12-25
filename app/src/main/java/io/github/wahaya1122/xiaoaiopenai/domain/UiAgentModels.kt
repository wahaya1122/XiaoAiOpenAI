package io.github.wahaya1122.xiaoaiopenai.domain

enum class UiAgentCoordMode(
    val wireId: String,
    val displayName: String,
    val description: String
) {
    NORM_1000(
        wireId = "norm_1000",
        displayName = "0~1000 归一化",
        description = "推荐：适配 Qwen-VL / UI-TARS / AutoGLM / Gemini / 通用 VLM"
    ),
    NORM_1(
        wireId = "norm_1",
        displayName = "0~1 浮点比例",
        description = "适配输出 [0.0, 1.0] 归一化坐标的模型"
    ),
    IMAGE_PIXEL(
        wireId = "image_pixel",
        displayName = "截图物理像素",
        description = "坐标对应发送给模型的缩放后截图宽高"
    );

    companion object {
        fun fromWireId(raw: String?): UiAgentCoordMode {
            val normalized = raw?.trim()?.lowercase().orEmpty()
            return entries.firstOrNull { it.wireId == normalized } ?: NORM_1000
        }
    }
}

data class UiAgentConfig(
    val enabled: Boolean = false,
    val providerId: String = "",
    val model: String = "",
    val thinking: ThinkingLevel = ThinkingLevel.OFF,
    val temperature: Double = DEFAULT_TEMPERATURE,
    val coordMode: UiAgentCoordMode = UiAgentCoordMode.NORM_1000,
    val maxSteps: Int = DEFAULT_MAX_STEPS,
    val stepDelayMs: Int = DEFAULT_STEP_DELAY_MS,
    val screenshotMaxEdge: Int = DEFAULT_SCREENSHOT_MAX_EDGE,
    val screenshotQuality: Int = DEFAULT_SCREENSHOT_QUALITY,
    val includeAccessibilityHint: Boolean = true,
    val showStatusOverlay: Boolean = true,
    val customPrompt: String = ""
) {
    companion object {
        const val DEFAULT_TEMPERATURE = 0.2
        const val MIN_TEMPERATURE = 0.0
        const val MAX_TEMPERATURE = 2.0

        const val DEFAULT_MAX_STEPS = 15
        const val MIN_MAX_STEPS = 1
        const val MAX_MAX_STEPS = 50

        const val DEFAULT_STEP_DELAY_MS = 900
        const val MIN_STEP_DELAY_MS = 200
        const val MAX_STEP_DELAY_MS = 5000

        const val DEFAULT_SCREENSHOT_MAX_EDGE = 1080
        const val MIN_SCREENSHOT_MAX_EDGE = 480
        const val MAX_SCREENSHOT_MAX_EDGE = 2160

        const val DEFAULT_SCREENSHOT_QUALITY = 75
        const val MIN_SCREENSHOT_QUALITY = 30
        const val MAX_SCREENSHOT_QUALITY = 95
    }
}

data class ResolvedUiAgentConfig(
    val providerName: String,
    val protocol: Protocol,
    val baseUrl: String,
    val apiKey: String,
    val model: String,
    val thinking: ThinkingLevel,
    val temperature: Double,
    val coordMode: UiAgentCoordMode,
    val maxSteps: Int,
    val stepDelayMs: Int,
    val screenshotMaxEdge: Int,
    val screenshotQuality: Int,
    val includeAccessibilityHint: Boolean,
    val showStatusOverlay: Boolean,
    val customPrompt: String,
    val anthropicForceTempOne: Boolean
)
