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

    // UIAgent Config Keys
    const val KEY_UIAGENT_ENABLED = "uiagent_enabled"
    const val KEY_UIAGENT_PROVIDER_ID = "uiagent_provider_id"
    const val KEY_UIAGENT_MODEL = "uiagent_model"
    const val KEY_UIAGENT_THINKING = "uiagent_thinking"
    const val KEY_UIAGENT_TEMP = "uiagent_temp"
    const val KEY_UIAGENT_COORD_MODE = "uiagent_coord_mode"
    const val KEY_UIAGENT_MAX_STEPS = "uiagent_max_steps"
    const val KEY_UIAGENT_STEP_DELAY_MS = "uiagent_step_delay_ms"
    const val KEY_UIAGENT_SCREENSHOT_MAX_EDGE = "uiagent_screenshot_max_edge"
    const val KEY_UIAGENT_SCREENSHOT_QUALITY = "uiagent_screenshot_quality"
    const val KEY_UIAGENT_A11Y_HINT = "uiagent_a11y_hint"
    const val KEY_UIAGENT_STATUS_OVERLAY = "uiagent_status_overlay"
    const val KEY_UIAGENT_CUSTOM_PROMPT = "uiagent_custom_prompt"

    // Defaults
    const val DEFAULT_MODEL = "gpt-4o-mini"
    const val DEFAULT_TEMP = "0.7"
}
