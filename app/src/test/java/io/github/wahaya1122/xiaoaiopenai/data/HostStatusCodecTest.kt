package io.github.wahaya1122.xiaoaiopenai.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HostStatusCodecTest {

    @Test
    fun encodeAndDecode_roundTripsSnapshotAndHooks() {
        val original = HostStatusSnapshot(
            connected = true,
            moduleVersion = "2.5.0",
            hostVersion = "7.5.0 (75000)",
            dexKitStatus = "缓存命中 (9 项)",
            lastAiMode = "EXPERT",
            lastProvider = "OpenAI (openai)",
            lastModel = "gpt-4.1",
            lastThinking = "medium",
            lastRequestTime = 1734500000000L,
            hooks = listOf(
                HookRecord("01_app_ipc", "IPC", "Application.onCreate", HookState.OK, "ready"),
                HookRecord("09_think_anthropic", "Anthropic", "DexKit:anthropic", HookState.FAILED, "missing")
            )
        )

        val encoded = HostStatusCodec.encode(original)
        val decoded = HostStatusCodec.decode(encoded)

        assertTrue(decoded.connected)
        assertEquals(original.moduleVersion, decoded.moduleVersion)
        assertEquals(original.hostVersion, decoded.hostVersion)
        assertEquals(original.dexKitStatus, decoded.dexKitStatus)
        assertEquals(original.lastAiMode, decoded.lastAiMode)
        assertEquals(original.lastProvider, decoded.lastProvider)
        assertEquals(original.lastModel, decoded.lastModel)
        assertEquals(original.lastThinking, decoded.lastThinking)
        assertEquals(original.lastRequestTime, decoded.lastRequestTime)
        assertEquals(original.hooks, decoded.hooks)
    }

    @Test
    fun decode_invalidJsonReturnsDisconnectedSnapshot() {
        val decoded = HostStatusCodec.decode("not-valid-json")
        assertFalse(decoded.connected)
        assertTrue(decoded.hooks.isEmpty())
    }

    @Test
    fun decode_acceptsLegacyUppercaseAndLowercaseWireIds() {
        val json = """
            {
              "hooks": [
                {"id": "1", "title": "A", "target": "t", "state": "OK", "detail": ""},
                {"id": "2", "title": "B", "target": "t", "state": "failed", "detail": ""},
                {"id": "3", "title": "C", "target": "t", "state": "unknown", "detail": ""}
              ]
            }
        """.trimIndent()
        val decoded = HostStatusCodec.decode(json)
        assertEquals(HookState.OK, decoded.hooks[0].state)
        assertEquals(HookState.FAILED, decoded.hooks[1].state)
        assertEquals(HookState.PENDING, decoded.hooks[2].state)
    }
}
