package io.github.wahaya1122.xiaoaiopenai.domain

enum class UiStyle(
    val code: Int,
    val displayName: String,
    val subtitle: String
) {
    MIUIX(
        code = 0,
        displayName = "Miuix",
        subtitle = "HyperOS 原生大标题与圆角风格"
    ),
    MATERIAL3(
        code = 1,
        displayName = "Material 3",
        subtitle = "Google Material You 现代卡片风格"
    );

    companion object {
        fun fromCode(code: Int): UiStyle = entries.firstOrNull { it.code == code } ?: MIUIX
    }
}
