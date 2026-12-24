package io.github.wahaya1122.xiaoaiopenai.data

object ConfigKeys {
    const val PREFS_NAME = "xiaoai_openai_prefs"
    const val TARGET_PKG = "com.miui.voiceassist"
    const val MODULE_PKG = "io.github.wahaya1122.xiaoaiopenai"
    const val SOURCE_REPO_URL = "https://github.com/wahaya1122/XiaoAiOpenAI"

    // IPC Broadcast Actions & Extras
    const val ACTION_QUERY_STATUS = "io.github.wahaya1122.xiaoaiopenai.ACTION_QUERY_STATUS"
    const val ACTION_STATUS_REPLY = "io.github.wahaya1122.xiaoaiopenai.ACTION_STATUS_REPLY"
    const val ACTION_CLEAR_DEXKIT_CACHE = "io.github.wahaya1122.xiaoaiopenai.ACTION_CLEAR_DEXKIT_CACHE"
    const val ACTION_RESCAN_DEXKIT = "io.github.wahaya1122.xiaoaiopenai.ACTION_RESCAN_DEXKIT"
    const val EXTRA_STATUS_JSON = "status_json"
    const val EXTRA_IPC_TOKEN = "ipc_token"

    // Global & Engine Keys
    const val KEY_ENABLED = "enabled"
    const val KEY_LOGGING_ENABLED = "logging_enabled"
    const val KEY_DEBUG_TOAST = "debug_toast"
    const val KEY_HOOK_VOICE_OVERLAY = "hook_voice_overlay"
    const val KEY_ANTHROPIC_FORCE_TEMP_ONE = "anthropic_force_temp_one"
    const val KEY_IPC_TOKEN = "ipc_token"

    // Global Prompt Replacement
    const val KEY_PROMPT_REPLACE_ENABLED = "prompt_replace_enabled"
    const val KEY_PROMPT_REPLACE_TEXT = "prompt_replace_text"

    // Appearance & Theme
    const val KEY_UI_STYLE = "ui_style"
    const val KEY_THEME_MODE = "theme_mode"
    const val KEY_DYNAMIC_COLOR = "dynamic_color"
    const val KEY_MIUIX_FLOATING_NAV_BAR = "miuix_floating_nav_bar"
    const val KEY_MIUIX_LIQUID_GLASS = "miuix_liquid_glass"

    // Providers JSON
    const val KEY_PROVIDERS_JSON = "providers_json"

    // Defaults
    const val DEFAULT_MODEL = "gpt-4o-mini"
    const val DEFAULT_TEMP = "0.7"
}
