package io.github.wahaya1122.xiaoaiopenai.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteUtilsTest {

    @Test
    fun `force main route is preserved for three-finger swipe up memory`() {
        assertTrue(
            RouteUtils.shouldPreserveMainRoute(
                engineRouteMode = "FORCE_MAIN",
                queryOrigin = null,
                hasAiMemoryParam = false
            )
        )
    }

    @Test
    fun `memory panel queryOrigin is preserved even without FORCE_MAIN`() {
        assertTrue(
            RouteUtils.shouldPreserveMainRoute(
                engineRouteMode = null,
                queryOrigin = "com.miui.voiceassist.query&&memory",
                hasAiMemoryParam = false
            )
        )
        assertTrue(
            RouteUtils.shouldPreserveMainRoute(
                engineRouteMode = "AUTO",
                queryOrigin = "com.miui.voiceassist.query&&three_gesture_up",
                hasAiMemoryParam = false
            )
        )
        assertTrue(
            RouteUtils.shouldPreserveMainRoute(
                engineRouteMode = "AUTO",
                queryOrigin = "com.miui.voiceassist.query&&ai_physical_key",
                hasAiMemoryParam = false
            )
        )
    }

    @Test
    fun `aiMemoryParam extra is preserved`() {
        assertTrue(
            RouteUtils.shouldPreserveMainRoute(
                engineRouteMode = null,
                queryOrigin = null,
                hasAiMemoryParam = true
            )
        )
    }

    @Test
    fun `normal chat queries are not preserved and can route to third-party model`() {
        assertFalse(
            RouteUtils.shouldPreserveMainRoute(
                engineRouteMode = "AUTO",
                queryOrigin = "QueryEditBar",
                hasAiMemoryParam = false
            )
        )
        assertFalse(
            RouteUtils.shouldPreserveMainRoute(
                engineRouteMode = null,
                queryOrigin = null,
                hasAiMemoryParam = false
            )
        )
    }
}
