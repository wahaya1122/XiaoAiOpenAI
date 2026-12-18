package io.github.wahaya1122.xiaoaiopenai.domain

enum class ThemeMode(
    val code: Int,
    val displayName: String
) {
    SYSTEM(0, "跟随系统"),
    LIGHT(1, "浅色模式"),
    DARK(2, "深色模式");

    companion object {
        fun fromCode(code: Int): ThemeMode = entries.firstOrNull { it.code == code } ?: SYSTEM
    }
}
