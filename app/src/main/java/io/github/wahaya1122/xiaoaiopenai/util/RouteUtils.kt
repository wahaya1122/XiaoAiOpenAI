package io.github.wahaya1122.xiaoaiopenai.util

import android.content.Intent

object RouteUtils {
    private const val ENGINE_ROUTE_MODE_FORCE_MAIN = "FORCE_MAIN"
    private const val EXTRA_ENGINE_ROUTE_MODE = "engine_route_mode"
    private const val EXTRA_QUERY_ORIGIN = "queryOrigin"
    private const val EXTRA_AI_MEMORY_PARAM = "aiMemoryParam"

    private val PRESERVED_MAIN_ORIGINS = setOf(
        "com.miui.voiceassist.query&&memory",
        "com.miui.voiceassist.query&&three_gesture_up",
        "com.miui.voiceassist.query&&ai_physical_key",
        "com.miui.voiceassist.query&&favorite_auto_sync",
        "query_from_os_bot",
        "query_from_os_bot_car_control",
        "QueryImg2Img",
        "com.miui.voiceassist.query&&intentional_ball"
    )

    fun isForceMainMode(engineRouteMode: String?): Boolean {
        return engineRouteMode == ENGINE_ROUTE_MODE_FORCE_MAIN
    }

    fun shouldPreserveMainRoute(
        engineRouteMode: String?,
        queryOrigin: String?,
        hasAiMemoryParam: Boolean
    ): Boolean {
        if (isForceMainMode(engineRouteMode)) return true
        if (hasAiMemoryParam) return true
        val origin = queryOrigin?.trim().orEmpty()
        if (origin.isEmpty()) return false
        return origin in PRESERVED_MAIN_ORIGINS ||
            origin.startsWith("com.miui.voiceassist.query&&memory")
    }

    fun shouldPreserveMainRoute(intent: Intent?): Boolean {
        if (intent == null) return false
        return shouldPreserveMainRoute(
            engineRouteMode = intent.getStringExtra(EXTRA_ENGINE_ROUTE_MODE),
            queryOrigin = intent.getStringExtra(EXTRA_QUERY_ORIGIN),
            hasAiMemoryParam = intent.hasExtra(EXTRA_AI_MEMORY_PARAM)
        )
    }
}
