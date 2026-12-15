package com.example.xiaoaiopenai.hook

import android.app.Application
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.Toast
import com.example.xiaoaiopenai.config.ConfigKeys
import com.example.xiaoaiopenai.config.OpenAiConfig
import com.example.xiaoaiopenai.net.ChatMessage
import com.example.xiaoaiopenai.net.OpenAiClient
import com.example.xiaoaiopenai.net.StreamCallback
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface
import java.lang.reflect.Method
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

class XiaoAiOpenAiModule : XposedModule() {

    companion object {
        private const val TAG = "XiaoAiOpenAI"
        private const val TARGET_PKG = "com.miui.voiceassist"

        @Volatile
        private var bridge: XiaoAiInstructionBridge? = null

        @Volatile
        private var handleInstructionInvoker: XposedInterface.Invoker<*, Method>? = null

        private val executor = Executors.newCachedThreadPool()
        private val mainHandler = Handler(Looper.getMainLooper())
        private val isInjecting = ThreadLocal.withInitial { false }
        private val interceptedDialogs = Collections.newSetFromMap(ConcurrentHashMap<String, Boolean>())
        private val conversationHistory = Collections.synchronizedList(mutableListOf<ChatMessage>())
    }

    override fun onPackageReady(param: XposedModuleInterface.PackageReadyParam) {
        if (param.packageName != TARGET_PKG || !param.isFirstPackage) return
        val cl = param.classLoader
        log(Log.INFO, TAG, "Loaded in $TARGET_PKG, initializing hooks")

        val cfg = loadConfig()
        if (cfg.debugToast) {
            showToast("XiaoAiOpenAI 已加载到超级小爱")
        }

        val insBridge = try {
            XiaoAiInstructionBridge(cl).also { bridge = it }
        } catch (t: Throwable) {
            log(Log.ERROR, TAG, "Failed to initialize XiaoAiInstructionBridge", t)
            null
        }

        hookBuiltInOsbotOpenAi(cl)
        hookFastModeRoute(cl)
        if (insBridge != null) {
            hookMiAiEngine(cl, insBridge)
        }
    }

    private fun hookFastModeRoute(cl: ClassLoader) {
        try {
            val clsManager = cl.loadClass("p31.p1")
            val mForceMain = clsManager.getDeclaredMethod("F", String::class.java, String::class.java)
            hook(mForceMain).intercept { chain ->
                val config = loadConfig()
                if (config.enabled && config.routeFastToBuiltin && config.apiKey.isNotBlank()) {
                    log(Log.INFO, TAG, "Bypassing FORCE_MAIN so fast mode uses built-in OpenAI")
                    return@intercept false
                }
                chain.proceed()
            }

            val clsRouter = cl.loadClass("e51.b0")
            val clsRouteCtx = cl.loadClass("e51.e")
            val mResolveEngineId = clsRouter.getDeclaredMethod("resolveEngineId", clsRouteCtx)
            hook(mResolveEngineId).intercept { chain ->
                val config = loadConfig()
                if (config.enabled && config.routeFastToBuiltin && config.apiKey.isNotBlank()) {
                    val result = chain.proceed() as? String
                    if (result != "miclaw_v2") {
                        log(Log.INFO, TAG, "Overriding resolveEngineId($result) -> miclaw_v2")
                        return@intercept "miclaw_v2"
                    }
                    return@intercept result
                }
                chain.proceed()
            }

            log(Log.INFO, TAG, "Successfully hooked fast mode route (p31.p1.F & e51.b0.resolveEngineId)")
        } catch (t: Throwable) {
            log(Log.ERROR, TAG, "Failed to hook fast mode route", t)
        }
    }

    private fun hookBuiltInOsbotOpenAi(cl: ClassLoader) {
        try {
            val clsDynLlm = cl.loadClass("qm.c")
            val clsLlmConfig = cl.loadClass("sm.a")
            val clsCont = cl.loadClass("kotlin.coroutines.Continuation")
            val mStreamCompletion = clsDynLlm.getDeclaredMethod(
                "streamCompletion",
                List::class.java,
                List::class.java,
                clsLlmConfig,
                clsCont
            )

            val fModel = clsLlmConfig.getDeclaredField("a").apply { isAccessible = true }
            val fTemp = clsLlmConfig.getDeclaredField("b").apply { isAccessible = true }
            val fMaxTokens = clsLlmConfig.getDeclaredField("c").apply { isAccessible = true }
            val fTopP = clsLlmConfig.getDeclaredField("d").apply { isAccessible = true }
            val fBaseUrl = clsLlmConfig.getDeclaredField("e").apply { isAccessible = true }
            val fModelProviderId = clsLlmConfig.getDeclaredField("f").apply { isAccessible = true }
            val fSystemPrompt = clsLlmConfig.getDeclaredField("g").apply { isAccessible = true }
            val fApiKey = clsLlmConfig.getDeclaredField("h").apply { isAccessible = true }
            val fEnableThinking = clsLlmConfig.getDeclaredField("i").apply { isAccessible = true }
            val fProvider = clsLlmConfig.getDeclaredField("j").apply { isAccessible = true }
            val fModelId = clsLlmConfig.getDeclaredField("k").apply { isAccessible = true }
            val fFlagL = clsLlmConfig.getDeclaredField("l").apply { isAccessible = true }
            val fCompat = clsLlmConfig.getDeclaredField("m").apply { isAccessible = true }
            val fRegion = clsLlmConfig.getDeclaredField("n").apply { isAccessible = true }
            val fFlagO = clsLlmConfig.getDeclaredField("o").apply { isAccessible = true }

            val ctorLlmConfig = clsLlmConfig.constructors.first { it.parameterCount == 15 }

            hook(mStreamCompletion).intercept { chain ->
                val config = loadConfig()
                if (!config.enabled || config.apiKey.isBlank()) {
                    return@intercept chain.proceed()
                }
                val orig = chain.getArg(2) ?: return@intercept chain.proceed()
                val normalizedBase = normalizeBaseUrlForBuiltin(config.baseUrl)
                val sysPrompt = config.systemPrompt.ifBlank { fSystemPrompt.get(orig) as? String ?: "" }

                val newCfg = ctorLlmConfig.newInstance(
                    config.model,
                    config.temperature,
                    fMaxTokens.get(orig),
                    fTopP.get(orig),
                    normalizedBase,
                    fModelProviderId.get(orig),
                    sysPrompt,
                    config.apiKey,
                    config.showThinking,
                    "openai",
                    fModelId.get(orig),
                    fFlagL.get(orig),
                    fCompat.get(orig),
                    fRegion.get(orig),
                    fFlagO.get(orig)
                )

                log(Log.INFO, TAG, "DynLlmClient -> built-in OpenAI model=${config.model} base=$normalizedBase")
                if (config.debugToast) {
                    showToast("已切换内置 OpenAI: ${config.model}")
                }
                chain.proceed(arrayOf(chain.getArg(0), chain.getArg(1), newCfg, chain.getArg(3)))
            }
            log(Log.INFO, TAG, "Successfully hooked qm.c.streamCompletion (built-in OpenAI)")
        } catch (t: Throwable) {
            log(Log.ERROR, TAG, "Failed to hook qm.c.streamCompletion", t)
        }
    }

    private fun normalizeBaseUrlForBuiltin(raw: String): String {
        var u = raw.trim().trimEnd('/')
        if (u.endsWith("/chat/completions")) {
            u = u.removeSuffix("/chat/completions").trimEnd('/')
        }
        return u.ifEmpty { ConfigKeys.DEFAULT_BASE_URL }
    }

    private fun hookMiAiEngine(cl: ClassLoader, insBridge: XiaoAiInstructionBridge) {
        try {
            val clsEngine = cl.loadClass("p31.o0")
            val clsEvent = cl.loadClass("com.xiaomi.ai.api.common.Event")
            val clsInstruction = cl.loadClass("com.xiaomi.ai.api.common.Instruction")

            val methodPostEvent = clsEngine.getDeclaredMethod("D0", clsEvent)
            val methodHandleInstruction = clsEngine.getDeclaredMethod("H0", clsInstruction)
            handleInstructionInvoker = getInvoker(methodHandleInstruction)

            hook(methodPostEvent).intercept { chain ->
                val engineObj = chain.thisObject ?: return@intercept chain.proceed()
                val event = chain.getArg(0) ?: return@intercept chain.proceed()
                val config = loadConfig()
                if (!config.enabled) {
                    return@intercept chain.proceed()
                }

                val fullName = insBridge.getEventFullName(event)
                if (fullName == "Nlp.Request" || fullName == "Nlp.RequestLargeLanguageModelContent") {
                    val query = insBridge.extractNlpRequestQuery(event)
                    val dialogId = insBridge.getEventId(event)
                    if (!query.isNullOrBlank() && !dialogId.isNullOrBlank()) {
                        log(Log.INFO, TAG, "Intercepted MiAiEngine $fullName dialogId=$dialogId queryLen=${query.length}")
                        if (config.debugToast) {
                            showToast("拦截 $fullName -> ${config.model}")
                        }
                        interceptedDialogs.add(dialogId)
                        dispatchOpenAiAsync(engineObj, dialogId, query, config, insBridge)
                        return@intercept true
                    }
                }
                chain.proceed()
            }

            hook(methodHandleInstruction).intercept { chain ->
                if (isInjecting.get() == true) {
                    return@intercept chain.proceed()
                }

                val engineObj = chain.thisObject ?: return@intercept chain.proceed()
                val instruction = chain.getArg(0) ?: return@intercept chain.proceed()
                val config = loadConfig()
                if (!config.enabled) {
                    return@intercept chain.proceed()
                }

                val fullName = insBridge.getInstructionFullName(instruction)
                val dialogId = insBridge.getInstructionDialogId(instruction)

                if (config.interceptVoice && fullName == "SpeechRecognizer.RecognizeResult" && !dialogId.isNullOrBlank()) {
                    val recognized = insBridge.extractFinalAsrText(instruction)
                    if (!recognized.isNullOrBlank() && interceptedDialogs.add(dialogId)) {
                        log(Log.INFO, TAG, "Intercepted final ASR dialogId=$dialogId textLen=${recognized.length}")
                        if (config.debugToast) {
                            showToast("拦截语音 ASR -> ${config.model}")
                        }
                        dispatchOpenAiAsync(engineObj, dialogId, recognized, config, insBridge)
                    }
                    return@intercept chain.proceed()
                }

                if (!dialogId.isNullOrBlank() && interceptedDialogs.contains(dialogId)) {
                    if (fullName != null && (
                            fullName.startsWith("Nlp.") ||
                            fullName.startsWith("Template.") ||
                            fullName.startsWith("FullScreenTemplate.") ||
                            fullName.startsWith("SpeechSynthesizer.")
                        )
                    ) {
                        log(Log.DEBUG, TAG, "Suppressed cloud instruction $fullName for dialogId=$dialogId")
                        return@intercept null
                    }
                }

                chain.proceed()
            }

            log(Log.INFO, TAG, "Successfully hooked p31.o0.D0 & p31.o0.H0")
        } catch (t: Throwable) {
            log(Log.ERROR, TAG, "Failed to hook MiAiEngine (p31.o0)", t)
        }
    }

    private fun showToast(msg: String) {
        mainHandler.post {
            try {
                val at = Class.forName("android.app.ActivityThread")
                val app = at.getMethod("currentApplication").invoke(null) as? Application ?: return@post
                Toast.makeText(app, msg, Toast.LENGTH_SHORT).show()
            } catch (_: Throwable) {
            }
        }
    }

    private fun loadConfig(): OpenAiConfig {
        return try {
            val prefs: SharedPreferences = getRemotePreferences(ConfigKeys.PREFS_NAME)
            val tempStr = prefs.getString(ConfigKeys.KEY_TEMPERATURE, ConfigKeys.DEFAULT_TEMPERATURE)
                ?: ConfigKeys.DEFAULT_TEMPERATURE
            OpenAiConfig(
                enabled = prefs.getBoolean(ConfigKeys.KEY_ENABLED, true),
                interceptVoice = prefs.getBoolean(ConfigKeys.KEY_INTERCEPT_VOICE, true),
                showThinking = prefs.getBoolean(ConfigKeys.KEY_SHOW_THINKING, true),
                enableHistory = prefs.getBoolean(ConfigKeys.KEY_ENABLE_HISTORY, true),
                maxHistoryTurns = prefs.getInt(ConfigKeys.KEY_MAX_HISTORY_TURNS, ConfigKeys.DEFAULT_MAX_HISTORY_TURNS),
                routeFastToBuiltin = prefs.getBoolean(ConfigKeys.KEY_ROUTE_FAST_TO_BUILTIN, true),
                debugToast = prefs.getBoolean(ConfigKeys.KEY_DEBUG_TOAST, false),
                baseUrl = prefs.getString(ConfigKeys.KEY_BASE_URL, ConfigKeys.DEFAULT_BASE_URL)
                    ?: ConfigKeys.DEFAULT_BASE_URL,
                apiKey = prefs.getString(ConfigKeys.KEY_API_KEY, "") ?: "",
                model = prefs.getString(ConfigKeys.KEY_MODEL, ConfigKeys.DEFAULT_MODEL)
                    ?: ConfigKeys.DEFAULT_MODEL,
                systemPrompt = prefs.getString(ConfigKeys.KEY_SYSTEM_PROMPT, ConfigKeys.DEFAULT_SYSTEM_PROMPT)
                    ?: ConfigKeys.DEFAULT_SYSTEM_PROMPT,
                temperature = tempStr.toDoubleOrNull()?.coerceIn(0.0, 2.0) ?: 0.7
            )
        } catch (t: Throwable) {
            log(Log.WARN, TAG, "Failed to read RemotePreferences, falling back to enabled defaults", t)
            OpenAiConfig(enabled = true)
        }
    }

    private fun injectInstruction(engineObj: Any, instruction: Any) {
        val invoker = handleInstructionInvoker ?: return
        val prev = isInjecting.get() ?: false
        isInjecting.set(true)
        try {
            invoker.invoke(engineObj, instruction)
        } catch (t: Throwable) {
            log(Log.ERROR, TAG, "injectInstruction error", t)
        } finally {
            isInjecting.set(prev)
        }
    }

    private fun dispatchOpenAiAsync(
        engineObj: Any,
        dialogId: String,
        query: String,
        config: OpenAiConfig,
        insBridge: XiaoAiInstructionBridge
    ) {
        executor.execute {
            val historySnapshot: List<ChatMessage> = if (config.enableHistory) {
                synchronized(conversationHistory) {
                    val maxMsgs = (config.maxHistoryTurns.coerceAtLeast(0)) * 2
                    if (maxMsgs == 0) emptyList()
                    else conversationHistory.takeLast(maxMsgs).toList()
                }
            } else {
                emptyList()
            }

            injectInstruction(engineObj, insBridge.buildStartStream(dialogId))
            injectInstruction(engineObj, insBridge.buildLlmContent(dialogId, "内容由 ${config.model} 生成"))
            injectInstruction(engineObj, insBridge.buildUpdateStreamProperties(dialogId))

            var reasoningStarted = false
            var reasoningClosed = false

            OpenAiClient.streamChatCompletion(config, historySnapshot, query, object : StreamCallback {
                override fun onReasoningDelta(delta: String) {
                    if (!config.showThinking) return
                    if (!reasoningStarted) {
                        reasoningStarted = true
                        injectInstruction(engineObj, insBridge.buildStyleToastStreamStart(dialogId))
                    }
                    injectInstruction(engineObj, insBridge.buildToastStream(dialogId, delta))
                }

                override fun onContentDelta(delta: String) {
                    if (reasoningStarted && !reasoningClosed) {
                        reasoningClosed = true
                        injectInstruction(engineObj, insBridge.buildStyleToastStreamFinish(dialogId))
                    }
                    injectInstruction(engineObj, insBridge.buildToastStream(dialogId, delta))
                }

                override fun onComplete(fullContent: String) {
                    if (reasoningStarted && !reasoningClosed) {
                        reasoningClosed = true
                        injectInstruction(engineObj, insBridge.buildStyleToastStreamFinish(dialogId))
                    }
                    injectInstruction(engineObj, insBridge.buildFinishStream(dialogId))
                    injectInstruction(engineObj, insBridge.buildDialogFinish(dialogId))
                    if (config.enableHistory && fullContent.isNotBlank()) {
                        synchronized(conversationHistory) {
                            conversationHistory.add(ChatMessage("user", query))
                            conversationHistory.add(ChatMessage("assistant", fullContent))
                            val maxTotal = (config.maxHistoryTurns.coerceAtLeast(1)) * 2
                            while (conversationHistory.size > maxTotal) {
                                conversationHistory.removeAt(0)
                            }
                        }
                    }
                }

                override fun onError(message: String) {
                    if (reasoningStarted && !reasoningClosed) {
                        reasoningClosed = true
                        injectInstruction(engineObj, insBridge.buildStyleToastStreamFinish(dialogId))
                    }
                    injectInstruction(engineObj, insBridge.buildToastStream(dialogId, "⚠️ OpenAI 请求失败：$message"))
                    injectInstruction(engineObj, insBridge.buildFinishStream(dialogId))
                    injectInstruction(engineObj, insBridge.buildDialogFinish(dialogId))
                }
            })
        }
    }
}
