package io.github.wahaya1122.xiaoaiopenai.hook

import android.content.Intent
import android.os.Handler
import io.github.libxposed.api.XposedModule
import io.github.wahaya1122.xiaoaiopenai.config.ModuleConfig
import io.github.wahaya1122.xiaoaiopenai.log.ModuleLogger
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

class VoiceOverlayRouter(
    private val module: XposedModule,
    private val mainHandler: Handler,
    private val loadConfig: () -> ModuleConfig,
    private val getCurrentAiModeName: () -> String
) {
    companion object {
        private const val EXTRA_VOICE_BRIDGE_TOKEN = "xiaoai_openai_voice_bridge_token"
        private const val VOICE_WINDOW_MS = 15_000L
    }

    private val inVoiceStartSpeech = AtomicBoolean(false)
    private val voiceStartSpeechExpiresAtMs = AtomicLong(0L)
    private val pendingVoiceAsrUntilMs = AtomicLong(0L)
    private val pendingVoiceLlmUntilMs = AtomicLong(0L)
    private val hookedMainStartSpeech = AtomicBoolean(false)

    @Volatile
    private var lastVoiceIntent: Intent? = null

    @Volatile
    private var lastEngineManager: Any? = null

    @Volatile
    private var expectedBridgeToken: String? = null

    fun consumePendingVoiceLlmRequest(): Boolean {
        val until = pendingVoiceLlmUntilMs.getAndSet(0L)
        return System.currentTimeMillis() <= until
    }

    fun clearAllPendingStates() {
        inVoiceStartSpeech.set(false)
        voiceStartSpeechExpiresAtMs.set(0L)
        pendingVoiceAsrUntilMs.set(0L)
        pendingVoiceLlmUntilMs.set(0L)
        expectedBridgeToken = null
        lastVoiceIntent = null
    }

    private fun isStartSpeechActive(): Boolean {
        return inVoiceStartSpeech.get() && System.currentTimeMillis() <= voiceStartSpeechExpiresAtMs.get()
    }

    fun install(cl: ClassLoader) {
        val voiceStart = HookLocator.locateVoiceSpeechStart(cl)
        if (voiceStart == null) {
            IntegrityRegistry.record(
                "10_voice_overlay",
                "长按电源键 / 语音浮层路由",
                "p31.p1.O",
                HookState.FAILED,
                "未定位到语音入口方法"
            )
            return
        }
        val engineMgrCls = voiceStart.method.declaringClass
        val getEngine = HookLocator.locateGetEngineMethod(cl, engineMgrCls)
        val asrCallback = HookLocator.locateVoiceAsrCallback(cl, engineMgrCls)
        val textQueryStart = HookLocator.locateTextQueryStart(cl, engineMgrCls)

        if (getEngine == null || asrCallback == null || textQueryStart == null) {
            IntegrityRegistry.record(
                "10_voice_overlay",
                "长按电源键 / 语音浮层路由",
                "p31.p1.O/m/onResults/Q",
                HookState.FAILED,
                "语音 ASR 桥接方法定位不完整"
            )
            return
        }

        try {
            // 1. Intercept p31.p1.O(str, intent): keep main ASR audio pipeline, force startSpeech -> startAsr
            module.hook(voiceStart.method).intercept { chain ->
                val cfg = loadConfig()
                val mode = getCurrentAiModeName()
                val intent = chain.getArg(1) as? Intent
                if (intent != null && cfg.resolveForVoice(mode) != null) {
                    val now = System.currentTimeMillis()
                    lastVoiceIntent = Intent(intent)
                    lastEngineManager = chain.thisObject
                    pendingVoiceAsrUntilMs.set(now + VOICE_WINDOW_MS)
                    voiceStartSpeechExpiresAtMs.set(now + 5_000L)
                    inVoiceStartSpeech.set(true)
                    try {
                        return@intercept chain.proceed()
                    } finally {
                        inVoiceStartSpeech.set(false)
                    }
                }
                clearAllPendingStates()
                chain.proceed()
            }

            // 2. Lazily hook main engine's startSpeech(requestInfo) to call startAsr(requestInfo)
            module.hook(getEngine.method).intercept { chain ->
                val engine = chain.proceed()
                if (isStartSpeechActive() && chain.getArg(0) == "main" && engine != null) {
                    if (hookedMainStartSpeech.compareAndSet(false, true)) {
                        try {
                            val startSpeechMethod = engine.javaClass.methods.firstOrNull {
                                it.name == "startSpeech" && it.parameterCount == 1
                            }
                            val startAsrMethod = engine.javaClass.methods.firstOrNull {
                                it.name == "startAsr" && it.parameterCount == 1
                            }
                            if (startSpeechMethod != null && startAsrMethod != null) {
                                module.hook(startSpeechMethod).intercept { spChain ->
                                    if (isStartSpeechActive()) {
                                        inVoiceStartSpeech.set(false)
                                        ModuleLogger.i("VoiceRoute", "Switching main startSpeech -> startAsr (ASR only)")
                                        return@intercept startAsrMethod.invoke(spChain.thisObject, spChain.getArg(0))
                                    }
                                    spChain.proceed()
                                }
                            }
                        } catch (t: Throwable) {
                            ModuleLogger.e("VoiceRoute", "Failed hooking main startSpeech", t)
                        }
                    }
                }
                engine
            }

            // 3. Guard textQueryStart Q(intent, ...): correlate token or clear cancelled voice state
            module.hook(textQueryStart.method).intercept { chain ->
                val intent = chain.getArg(0) as? Intent
                val token = intent?.getStringExtra(EXTRA_VOICE_BRIDGE_TOKEN)
                val expected = expectedBridgeToken
                if (!token.isNullOrEmpty() && token == expected) {
                    expectedBridgeToken = null
                    intent.removeExtra(EXTRA_VOICE_BRIDGE_TOKEN)
                    pendingVoiceLlmUntilMs.set(System.currentTimeMillis() + VOICE_WINDOW_MS)
                } else {
                    // Normal text query or UIAgent query: clear stale voice state so modes don't bleed
                    clearAllPendingStates()
                }
                chain.proceed()
            }

            // 4. When main ASR finishes onResults(bVar), forward recognized text to miclaw_v2 via Q(intent, null)
            module.hook(asrCallback.method).intercept { chain ->
                val bVar = chain.getArg(0)
                val res = chain.proceed()
                val until = pendingVoiceAsrUntilMs.get()
                if (bVar != null && System.currentTimeMillis() <= until) {
                    val query = try {
                        bVar.javaClass.getMethod("getQuery").invoke(bVar) as? String
                    } catch (_: Throwable) {
                        null
                    }
                    if (!query.isNullOrBlank()) {
                        pendingVoiceAsrUntilMs.set(0L)
                        val mgr = lastEngineManager
                        val baseIntent = lastVoiceIntent
                        if (mgr != null && baseIntent != null) {
                            val token = UUID.randomUUID().toString()
                            expectedBridgeToken = token
                            val textIntent = Intent(baseIntent).apply {
                                putExtra("assist_query", query)
                                putExtra("xiaoai_claw_agent_id", "miclaw_v2")
                                putExtra(EXTRA_VOICE_BRIDGE_TOKEN, token)
                                removeExtra("engine_route_mode")
                            }
                            ModuleLogger.i("VoiceRoute", "ASR final -> miclaw_v2 text query (len=${query.length})")
                            mainHandler.post {
                                try {
                                    textQueryStart.method.invoke(mgr, textIntent, null)
                                } catch (t: Throwable) {
                                    clearAllPendingStates()
                                    ModuleLogger.e("VoiceRoute", "Failed dispatching voice query to miclaw_v2", t)
                                }
                            }
                        }
                    }
                }
                res
            }

            val anyFallback = voiceStart.usedFallback || getEngine.usedFallback || asrCallback.usedFallback || textQueryStart.usedFallback
            IntegrityRegistry.record(
                "10_voice_overlay",
                "长按电源键 / 语音浮层路由",
                "${voiceStart.detail} -> ${asrCallback.detail}",
                if (anyFallback) HookState.FALLBACK else HookState.OK,
                "主引擎 ASR 拾音 + miclaw_v2 多协议模型回答"
            )
        } catch (t: Throwable) {
            ModuleLogger.e("VoiceRoute", "Failed to hook voice overlay", t)
            IntegrityRegistry.record(
                "10_voice_overlay",
                "长按电源键 / 语音浮层路由",
                voiceStart.detail,
                HookState.FAILED,
                t.message ?: "hook error"
            )
        }
    }
}
