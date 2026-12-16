package io.github.wahaya1122.xiaoaiopenai.hook

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.Toast
import io.github.wahaya1122.xiaoaiopenai.config.ConfigKeys
import io.github.wahaya1122.xiaoaiopenai.config.ModeModelConfig
import io.github.wahaya1122.xiaoaiopenai.config.ModuleConfig
import io.github.wahaya1122.xiaoaiopenai.log.ModuleLogger
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface
import java.lang.reflect.Method
import java.lang.reflect.Proxy
import java.net.URI
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

class XiaoAiOpenAiModule : XposedModule() {

    companion object {
        private const val TAG = "XiaoAiOpenAI"
        private const val TARGET_PKG = "com.miui.voiceassist"
        private const val MODULE_PKG = "io.github.wahaya1122.xiaoaiopenai"
        private const val PREF_KEY_SETTINGS_BRIDGE = "key_xiaoai_openai_bridge"

        private val mainHandler = Handler(Looper.getMainLooper())
        private val receiverRegistered = AtomicBoolean(false)
        private val thinkingByConfigId = ConcurrentHashMap<Int, String>()
        private val isInVoiceOverlay = ThreadLocal.withInitial { false }

        @Volatile
        private var aiModeMethod: Method? = null

        @Volatile
        private var pendingVoiceUntilMs: Long = 0L

        @Volatile
        private var pendingVoiceAsrUntilMs: Long = 0L

        @Volatile
        private var lastVoiceIntent: Intent? = null

        @Volatile
        private var lastEngineManager: Any? = null

        private val hookedMainStartSpeech = AtomicBoolean(false)
    }

    override fun onPackageReady(param: XposedModuleInterface.PackageReadyParam) {
        if (param.packageName != TARGET_PKG || !param.isFirstPackage) return
        val cl = param.classLoader
        ModuleLogger.i("Init", "Loaded in $TARGET_PKG (API 102)")

        val cfg = loadConfig()
        ModuleLogger.loggingEnabled = cfg.loggingEnabled
        if (cfg.debugToast) {
            showToast("XiaoAiOpenAI v2.2.2 已加载")
        }

        HookLocator.initSession(param.applicationInfo?.sourceDir)
        try {
            hookApplicationLifecycle(cl)
            hookVoiceSettingsEntry(cl)
            hookModeRouting(cl)
            hookVoiceOverlayRoute(cl)
            hookBuiltInLlmPipeline(cl)
        } finally {
            HookLocator.closeSession()
        }
    }

    private fun hookApplicationLifecycle(cl: ClassLoader) {
        try {
            val mOnCreate = Application::class.java.getDeclaredMethod("onCreate")
            hook(mOnCreate).intercept { chain ->
                val result = chain.proceed()
                val app = chain.thisObject as? Application
                if (app != null && receiverRegistered.compareAndSet(false, true)) {
                    ModuleLogger.init(app)
                    try {
                        val pInfo = app.packageManager.getPackageInfo(TARGET_PKG, 0)
                        IntegrityRegistry.hostPackageVersion =
                            "${pInfo.versionName ?: "?"} (${pInfo.longVersionCode})"
                    } catch (_: Throwable) {
                    }
                    registerStatusReceiver(app)
                    ModuleLogger.i("Init", "Application initialized, host=${IntegrityRegistry.hostPackageVersion}")
                }
                result
            }
            IntegrityRegistry.record(
                "01_app_ipc",
                "宿主生命周期与 IPC 状态通道",
                "android.app.Application.onCreate",
                HookState.OK,
                "已挂载日志与状态广播接收器"
            )
        } catch (t: Throwable) {
            ModuleLogger.e("Init", "Failed to hook Application.onCreate", t)
            IntegrityRegistry.record(
                "01_app_ipc",
                "宿主生命周期与 IPC 状态通道",
                "android.app.Application.onCreate",
                HookState.FAILED,
                t.message ?: "unknown"
            )
        }
    }

    private fun registerStatusReceiver(app: Application) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    ConfigKeys.ACTION_QUERY_STATUS -> sendStatusReply(app)
                    ConfigKeys.ACTION_CLEAR_LOGS -> {
                        ModuleLogger.clear()
                        ModuleLogger.i("Log", "Logs cleared by module UI")
                        sendStatusReply(app)
                    }
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(ConfigKeys.ACTION_QUERY_STATUS)
            addAction(ConfigKeys.ACTION_CLEAR_LOGS)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            app.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            app.registerReceiver(receiver, filter)
        }
    }

    private fun sendStatusReply(context: Context) {
        try {
            val reply = Intent(ConfigKeys.ACTION_STATUS_REPLY).apply {
                setPackage(MODULE_PKG)
                putExtra(ConfigKeys.EXTRA_STATUS_JSON, IntegrityRegistry.toStatusJson())
            }
            context.sendBroadcast(reply)
        } catch (t: Throwable) {
            ModuleLogger.e("IPC", "Failed to send status reply", t)
        }
    }

    private fun hookVoiceSettingsEntry(cl: ClassLoader) {
        val located = HookLocator.locateVoiceSettingFragment(cl)
        if (located == null) {
            IntegrityRegistry.record(
                "02_settings_ui",
                "超级小爱设置入口注入",
                "MiuiVoiceSettingFragment",
                HookState.FAILED,
                "未找到 MiuiVoiceSettingFragment 设置构建方法"
            )
            return
        }
        try {
            hook(located.method).intercept { chain ->
                val result = chain.proceed()
                try {
                    val fragment = chain.thisObject
                    val screen = if (located.method.name == "onCreatePreferences") {
                        fragment?.javaClass?.getMethod("getPreferenceScreen")?.invoke(fragment)
                    } else {
                        chain.getArg(0)
                    }
                    if (fragment != null && screen != null) {
                        injectSettingsPreference(cl, fragment, screen)
                    }
                } catch (t: Throwable) {
                    ModuleLogger.e("SettingsUI", "Failed injecting preference", t)
                }
                result
            }
            IntegrityRegistry.record(
                "02_settings_ui",
                "超级小爱设置入口注入",
                located.detail,
                if (located.usedFallback) HookState.FALLBACK else HookState.OK,
                "将在 超级小爱 -> 我的 -> 设置 注入开关入口"
            )
        } catch (t: Throwable) {
            ModuleLogger.e("SettingsUI", "Hook failed", t)
            IntegrityRegistry.record(
                "02_settings_ui",
                "超级小爱设置入口注入",
                located.detail,
                HookState.FAILED,
                t.message ?: "hook error"
            )
        }
    }

    private fun injectSettingsPreference(cl: ClassLoader, fragment: Any, screen: Any) {
        val findPref = screen.javaClass.getMethod("findPreference", CharSequence::class.java)
        if (findPref.invoke(screen, PREF_KEY_SETTINGS_BRIDGE) != null) return

        val reqCtx = fragment.javaClass.getMethod("requireContext").invoke(fragment) as Context

        fun isPrefVisible(p: Any?): Boolean {
            if (p == null) return false
            return try {
                (p.javaClass.getMethod("isVisible").invoke(p) as? Boolean) ?: true
            } catch (_: Throwable) {
                true
            }
        }

        val prefCatCls = try {
            Class.forName("androidx.preference.PreferenceCategory", false, cl)
        } catch (_: Throwable) {
            null
        }
        var firstVisibleCat: Any? = null
        if (prefCatCls != null) {
            try {
                val count = screen.javaClass.getMethod("getPreferenceCount").invoke(screen) as Int
                val getPref = screen.javaClass.getMethod("getPreference", Int::class.javaPrimitiveType)
                for (i in 0 until count) {
                    val child = getPref.invoke(screen, i)
                    if (child != null && prefCatCls.isInstance(child) && isPrefVisible(child)) {
                        firstVisibleCat = child
                        break
                    }
                }
            } catch (_: Throwable) {
            }
        }
        val toolsCat = findPref.invoke(screen, "tools_and_extensions_category")
        val feedbackCat = findPref.invoke(screen, "feedback_and_other_category")
        val targetGroup = when {
            firstVisibleCat != null -> firstVisibleCat
            isPrefVisible(toolsCat) -> toolsCat!!
            isPrefVisible(feedbackCat) -> feedbackCat!!
            else -> screen
        }

        val pref = try {
            val styleCls = Class.forName(
                "com.xiaomi.voiceassistant.settings.preference.StyleableTextPreference",
                false,
                cl
            )
            styleCls.getConstructor(Context::class.java).newInstance(reqCtx)
        } catch (_: Throwable) {
            val prefCls = Class.forName("androidx.preference.Preference", false, cl)
            prefCls.getConstructor(Context::class.java).newInstance(reqCtx)
        }

        val cfg = loadConfig()
        pref.javaClass.getMethod("setKey", String::class.java).invoke(pref, PREF_KEY_SETTINGS_BRIDGE)
        pref.javaClass.getMethod("setTitle", CharSequence::class.java)
            .invoke(pref, "第三方 API 桥接 (OpenAI / Anthropic)")
        pref.javaClass.getMethod("setSummary", CharSequence::class.java)
            .invoke(pref, if (cfg.enabled) "自定义 API 已开启 · 点击配置模型与开关" else "当前使用官方模型 · 点击配置")
        try {
            pref.javaClass.getMethod("setOrder", Int::class.javaPrimitiveType).invoke(pref, 0)
            pref.javaClass.getMethod("setVisible", Boolean::class.javaPrimitiveType).invoke(pref, true)
        } catch (_: Throwable) {
        }
        try {
            pref.javaClass.getMethod("setShowRightArrow", Boolean::class.javaPrimitiveType).invoke(pref, true)
        } catch (_: Throwable) {
        }

        val setClickMethod = pref.javaClass.methods.firstOrNull {
            it.name == "setOnPreferenceClickListener" && it.parameterCount == 1
        }
        if (setClickMethod != null) {
            val listenerCls = setClickMethod.parameterTypes[0]
            val listener = Proxy.newProxyInstance(cl, arrayOf(listenerCls)) { _, method, _ ->
                if (method.name == "onPreferenceClick") {
                    try {
                        val intent = Intent().apply {
                            setClassName(MODULE_PKG, "$MODULE_PKG.ui.MainActivity")
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        reqCtx.startActivity(intent)
                    } catch (t: Throwable) {
                        ModuleLogger.e("SettingsUI", "Failed to open module UI", t)
                        showToast("无法打开模块设置界面，请从桌面图标打开")
                    }
                    true
                } else {
                    false
                }
            }
            setClickMethod.invoke(pref, listener)
        }

        val prefBaseCls = Class.forName("androidx.preference.Preference", false, cl)
        targetGroup.javaClass.getMethod("addPreference", prefBaseCls).invoke(targetGroup, pref)
        ModuleLogger.i("SettingsUI", "Injected settings entry into ${targetGroup.javaClass.simpleName}")
    }

    private fun hookModeRouting(cl: ClassLoader) {
        val aiModeLocated = HookLocator.locateAiModeManager(cl)
        if (aiModeLocated != null) {
            aiModeMethod = aiModeLocated.method
            IntegrityRegistry.record(
                "03_mode_detector",
                "对话模式识别 (自动/专家/快速)",
                aiModeLocated.detail,
                if (aiModeLocated.usedFallback) HookState.FALLBACK else HookState.OK,
                "已定位 AiModeManager.getCurrentMode"
            )
        } else {
            IntegrityRegistry.record(
                "03_mode_detector",
                "对话模式识别 (自动/专家/快速)",
                "ko1.h.getCurrentMode",
                HookState.FAILED,
                "未找到模式状态流，将默认按 EXPERT 处理"
            )
        }

        val uiAgentHelper = initUiAgentStateChecker(cl)

        val forceMain = HookLocator.locateForceMainCheck(cl)
        if (forceMain != null) {
            try {
                hook(forceMain.method).intercept { chain ->
                    if (uiAgentHelper()) {
                        ModuleLogger.i("Route", "Preserve FORCE_MAIN for UIAgent/controlApp")
                        return@intercept chain.proceed()
                    }
                    val cfg = loadConfig()
                    val mode = getCurrentAiModeName()
                    if (cfg.resolveForMode(mode) != null) {
                        ModuleLogger.i("Route", "Bypass FORCE_MAIN for mode=$mode")
                        return@intercept false
                    }
                    chain.proceed()
                }
                IntegrityRegistry.record(
                    "04_force_main",
                    "快速/自动模式主链放行",
                    forceMain.detail,
                    if (forceMain.usedFallback) HookState.FALLBACK else HookState.OK,
                    "已拦截 FORCE_MAIN 强制回退检查"
                )
            } catch (t: Throwable) {
                IntegrityRegistry.record(
                    "04_force_main",
                    "快速/自动模式主链放行",
                    forceMain.detail,
                    HookState.FAILED,
                    t.message ?: "hook error"
                )
            }
        } else {
            IntegrityRegistry.record(
                "04_force_main",
                "快速/自动模式主链放行",
                "p31.p1.F",
                HookState.FAILED,
                "未找到 FORCE_MAIN 方法"
            )
        }

        val engineResolver = HookLocator.locateEngineResolver(cl)
        if (engineResolver != null) {
            try {
                hook(engineResolver.method).intercept { chain ->
                    val origEngine = chain.proceed() as? String
                    if (uiAgentHelper()) {
                        ModuleLogger.i("Route", "Preserve engine=$origEngine for UIAgent/controlApp")
                        return@intercept origEngine
                    }
                    val cfg = loadConfig()
                    val mode = getCurrentAiModeName()
                    val resolved = cfg.resolveForMode(mode)
                    if (resolved != null && origEngine != "miclaw_v2") {
                        ModuleLogger.i("Route", "Engine override [$mode]: $origEngine -> miclaw_v2")
                        return@intercept "miclaw_v2"
                    }
                    origEngine
                }
                IntegrityRegistry.record(
                    "05_engine_route",
                    "内置兼容引擎路由 (miclaw_v2)",
                    engineResolver.detail,
                    if (engineResolver.usedFallback) HookState.FALLBACK else HookState.OK,
                    "按模式动态决定是否路由至内置兼容客户端"
                )
            } catch (t: Throwable) {
                IntegrityRegistry.record(
                    "05_engine_route",
                    "内置兼容引擎路由 (miclaw_v2)",
                    engineResolver.detail,
                    HookState.FAILED,
                    t.message ?: "hook error"
                )
            }
        } else {
            IntegrityRegistry.record(
                "05_engine_route",
                "内置兼容引擎路由 (miclaw_v2)",
                "e51.b0.resolveEngineId",
                HookState.FAILED,
                "未找到 resolveEngineId"
            )
        }
    }


    private fun initUiAgentStateChecker(cl: ClassLoader): () -> Boolean {
        val located = HookLocator.locateUiAgentStateClass(cl) ?: return { false }
        return try {
            val cls = located.clazz
            val instanceField = cls.declaredFields.firstOrNull {
                it.type == cls && java.lang.reflect.Modifier.isStatic(it.modifiers)
            } ?: cls.getDeclaredField("a")
            val instance = instanceField.apply { isAccessible = true }.get(null)
            val mIsAiBotControl = cls.getMethod("isAiBotControl")
            val mIsInUiAgentState = cls.getMethod("isInUiAgentState")
            ModuleLogger.i("Route", "UIAgent state checker ready: ${located.detail}")
            val checker: () -> Boolean = {
                try {
                    val botCtrl = (mIsAiBotControl.invoke(instance) as? Boolean) == true
                    val inUiAgent = (mIsInUiAgentState.invoke(instance) as? Boolean) == true
                    botCtrl || inUiAgent
                } catch (_: Throwable) {
                    false
                }
            }
            checker
        } catch (t: Throwable) {
            ModuleLogger.w("Route", "initUiAgentStateChecker failed: ${t.message}")
            val fallback: () -> Boolean = { false }
            fallback
        }
    }

    private fun hookVoiceOverlayRoute(cl: ClassLoader) {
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
            hook(voiceStart.method).intercept { chain ->
                val cfg = loadConfig()
                val mode = getCurrentAiModeName()
                val intent = chain.getArg(1) as? Intent
                if (intent != null && cfg.resolveForVoice(mode) != null) {
                    lastVoiceIntent = Intent(intent)
                    lastEngineManager = chain.thisObject
                    pendingVoiceAsrUntilMs = System.currentTimeMillis() + 30_000L
                    isInVoiceOverlay.set(true)
                    try {
                        return@intercept chain.proceed()
                    } finally {
                        isInVoiceOverlay.set(false)
                    }
                }
                chain.proceed()
            }

            // 2. Lazily hook main engine's startSpeech(requestInfo) to call startAsr(requestInfo) during voice overlay
            hook(getEngine.method).intercept { chain ->
                val engine = chain.proceed()
                if (isInVoiceOverlay.get() == true && chain.getArg(0) == "main" && engine != null) {
                    if (hookedMainStartSpeech.compareAndSet(false, true)) {
                        try {
                            val startSpeechMethod = engine.javaClass.methods.firstOrNull {
                                it.name == "startSpeech" && it.parameterCount == 1
                            }
                            val startAsrMethod = engine.javaClass.methods.firstOrNull {
                                it.name == "startAsr" && it.parameterCount == 1
                            }
                            if (startSpeechMethod != null && startAsrMethod != null) {
                                hook(startSpeechMethod).intercept { spChain ->
                                    if (isInVoiceOverlay.get() == true) {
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

            // 3. When main ASR finishes onResults(bVar), forward recognized text to miclaw_v2 via Q(intent, null)
            hook(asrCallback.method).intercept { chain ->
                val bVar = chain.getArg(0)
                val res = chain.proceed()
                if (bVar != null && System.currentTimeMillis() <= pendingVoiceAsrUntilMs) {
                    val query = try {
                        bVar.javaClass.getMethod("getQuery").invoke(bVar) as? String
                    } catch (_: Throwable) {
                        null
                    }
                    if (!query.isNullOrBlank()) {
                        pendingVoiceAsrUntilMs = 0L
                        val mgr = lastEngineManager
                        val baseIntent = lastVoiceIntent
                        if (mgr != null && baseIntent != null) {
                            pendingVoiceUntilMs = System.currentTimeMillis() + 30_000L
                            val textIntent = Intent(baseIntent).apply {
                                putExtra("assist_query", query)
                                putExtra("xiaoai_claw_agent_id", "miclaw_v2")
                                removeExtra("engine_route_mode")
                            }
                            ModuleLogger.i("VoiceRoute", "ASR final -> miclaw_v2 text query (len=${query.length})")
                            mainHandler.post {
                                try {
                                    textQueryStart.method.invoke(mgr, textIntent, null)
                                } catch (t: Throwable) {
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

    private fun hookBuiltInLlmPipeline(cl: ClassLoader) {
        val llmCfgLocated = HookLocator.locateLlmConfigClass(cl)
        val compatLocated = HookLocator.locateProviderCompatClass(cl)
        val dynLlmLocated = HookLocator.locateDynLlmClient(cl)

        if (llmCfgLocated == null || dynLlmLocated == null) {
            IntegrityRegistry.record(
                "06_dyn_llm",
                "内置多协议客户端 (DynLlmClient)",
                "qm.c.streamCompletion",
                HookState.FAILED,
                "核心 LLM 配置类或路由方法定位失败"
            )
            return
        }

        val clsLlmConfig = llmCfgLocated.clazz
        try {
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
            val fBilling = clsLlmConfig.getDeclaredField("n").apply { isAccessible = true }
            val fIsFirst = clsLlmConfig.getDeclaredField("o").apply { isAccessible = true }

            val ctorLlmConfig = clsLlmConfig.constructors.first { it.parameterCount == 15 }
            val defaultVisionCompat = compatLocated?.clazz?.let { compatCls ->
                try {
                    compatCls.getDeclaredConstructor(
                        Boolean::class.javaPrimitiveType,
                        String::class.java,
                        Boolean::class.javaPrimitiveType
                    ).newInstance(false, "custom", true)
                } catch (_: Throwable) {
                    null
                }
            }

            hook(dynLlmLocated.method).intercept { chain ->
                val cfg = loadConfig()
                ModuleLogger.loggingEnabled = cfg.loggingEnabled
                val rawMode = getCurrentAiModeName()
                val isVoiceRequest = System.currentTimeMillis() <= pendingVoiceUntilMs
                if (isVoiceRequest) {
                    pendingVoiceUntilMs = 0L
                }
                val modeName = if (isVoiceRequest) "VOICE" else rawMode
                val modeCfg = if (isVoiceRequest) cfg.resolveForVoice(rawMode) else cfg.resolveForMode(rawMode)

                if (modeCfg == null) {
                    IntegrityRegistry.lastAiMode = modeName
                    IntegrityRegistry.lastProvider = "official"
                    IntegrityRegistry.lastModel = "official"
                    IntegrityRegistry.lastThinking = "-"
                    IntegrityRegistry.lastRequestTime = System.currentTimeMillis()
                    ModuleLogger.i("LLM", "Mode=$modeName -> official passthrough")
                    return@intercept chain.proceed()
                }

                val orig = chain.getArg(2) ?: return@intercept chain.proceed()
                val origSysPrompt = (fSystemPrompt.get(orig) as? String).orEmpty()
                val mergedSysPrompt = applySystemPrompt(origSysPrompt, cfg.systemPromptMode, cfg.systemPrompt)
                val normalizedBase = normalizeBaseUrl(modeCfg.baseUrl, modeCfg.provider)
                val enableThinking = modeCfg.thinking != ConfigKeys.THINKING_OFF

                val newCfg = ctorLlmConfig.newInstance(
                    modeCfg.model,
                    modeCfg.temperature,
                    fMaxTokens.get(orig),
                    fTopP.get(orig),
                    normalizedBase,
                    fModelProviderId.get(orig),
                    mergedSysPrompt,
                    modeCfg.apiKey,
                    enableThinking,
                    modeCfg.provider,
                    fModelId.get(orig),
                    fFlagL.get(orig),
                    defaultVisionCompat ?: fCompat.get(orig),
                    fBilling.get(orig),
                    fIsFirst.get(orig)
                )

                if (thinkingByConfigId.size > 200) {
                    thinkingByConfigId.clear()
                }
                thinkingByConfigId[System.identityHashCode(newCfg)] = modeCfg.thinking

                IntegrityRegistry.lastAiMode = modeName
                IntegrityRegistry.lastProvider = modeCfg.provider
                IntegrityRegistry.lastModel = modeCfg.model
                IntegrityRegistry.lastThinking = modeCfg.thinking
                IntegrityRegistry.lastRequestTime = System.currentTimeMillis()

                ModuleLogger.i(
                    "LLM",
                    "Mode=$modeName provider=${modeCfg.provider} model=${modeCfg.model} thinking=${modeCfg.thinking} promptMode=${cfg.systemPromptMode} base=$normalizedBase"
                )
                if (cfg.debugToast) {
                    showToast("[$modeName] ${modeCfg.provider} · ${modeCfg.model}")
                }

                val args = chain.args.toTypedArray()
                args[2] = newCfg
                chain.proceed(args)
            }

            IntegrityRegistry.record(
                "06_dyn_llm",
                "内置多协议客户端 (DynLlmClient)",
                dynLlmLocated.detail,
                if (llmCfgLocated.usedFallback || dynLlmLocated.usedFallback) HookState.FALLBACK else HookState.OK,
                "支持 OpenAI Chat / Responses / Anthropic 与系统提示词定制"
            )
        } catch (t: Throwable) {
            ModuleLogger.e("LLM", "Failed to hook DynLlmClient.streamCompletion", t)
            IntegrityRegistry.record(
                "06_dyn_llm",
                "内置多协议客户端 (DynLlmClient)",
                dynLlmLocated.detail,
                HookState.FAILED,
                t.message ?: "hook error"
            )
        }

        if (compatLocated != null) {
            hookThinkingParams(cl, clsLlmConfig, compatLocated.clazz)
        }
    }

    private fun hookThinkingParams(
        cl: ClassLoader,
        clsLlmConfig: Class<*>,
        clsProviderCompat: Class<*>
    ) {
        // 1. OpenAI Chat Completions (qm.i.r)
        val openAiThinking = HookLocator.locateOpenAiClientThinking(cl, clsLlmConfig, clsProviderCompat)
        val respThinking = HookLocator.locateResponsesClientThinking(cl, clsLlmConfig, clsProviderCompat)
        val inferredBuilder = openAiThinking?.method?.parameterTypes?.getOrNull(0)
            ?: respThinking?.method?.parameterTypes?.getOrNull(0)
        val jsonClasses = HookLocator.locateJsonBuilderClasses(cl, inferredBuilder)
        val u92wClass = jsonClasses?.builderClass
        val u92kClass = jsonClasses?.helperClass
        if (openAiThinking != null && u92kClass != null) {
            try {
                val putStr = u92kClass.getMethod("put", u92wClass, String::class.java, String::class.java)
                hook(openAiThinking.method).intercept { chain ->
                    val res = chain.proceed()
                    val wVar = chain.getArg(0)
                    val aVar = chain.getArg(2)
                    val level = resolveThinkingLevel(aVar)
                    if (wVar != null && level in listOf(ConfigKeys.THINKING_LOW, ConfigKeys.THINKING_MEDIUM, ConfigKeys.THINKING_HIGH)) {
                        putStr.invoke(null, wVar, "reasoning_effort", level)
                        ModuleLogger.i("Thinking", "OpenAI reasoning_effort=$level")
                    }
                    res
                }
                IntegrityRegistry.record(
                    "07_think_openai",
                    "OpenAI Chat 思考强度控制",
                    openAiThinking.detail,
                    if (openAiThinking.usedFallback) HookState.FALLBACK else HookState.OK,
                    "注入 reasoning_effort (low/medium/high)"
                )
            } catch (t: Throwable) {
                IntegrityRegistry.record(
                    "07_think_openai",
                    "OpenAI Chat 思考强度控制",
                    openAiThinking.detail,
                    HookState.FAILED,
                    t.message ?: "hook error"
                )
            }
        } else {
            IntegrityRegistry.record(
                "07_think_openai",
                "OpenAI Chat 思考强度控制",
                "qm.i.r",
                HookState.FAILED,
                "未定位到 OpenAIClient 思考参数方法"
            )
        }

        // 2. OpenAI Responses API (qm.j.G)
        if (respThinking != null && u92kClass != null && u92wClass != null) {
            try {
                val putStr = u92kClass.getMethod("put", u92wClass, String::class.java, String::class.java)
                val wCtor = u92wClass.getConstructor()
                val wBuild = u92wClass.getMethod("build")
                val jsonElemCls = Class.forName("kotlinx.serialization.json.JsonElement", false, cl)
                val wPutElem = u92wClass.getMethod("put", String::class.java, jsonElemCls)

                hook(respThinking.method).intercept { chain ->
                    val res = chain.proceed()
                    val wVar = chain.getArg(0)
                    val aVar = chain.getArg(2)
                    val level = resolveThinkingLevel(aVar)
                    if (wVar != null && level != null) {
                        val effort = if (level == ConfigKeys.THINKING_OFF) "none" else level
                        val subBuilder = wCtor.newInstance()
                        putStr.invoke(null, subBuilder, "effort", effort)
                        wPutElem.invoke(wVar, "reasoning", wBuild.invoke(subBuilder))
                        ModuleLogger.i("Thinking", "Responses reasoning.effort=$effort")
                    }
                    res
                }
                IntegrityRegistry.record(
                    "08_think_responses",
                    "OpenAI Responses 思考强度控制",
                    respThinking.detail,
                    if (respThinking.usedFallback) HookState.FALLBACK else HookState.OK,
                    "注入 reasoning.effort (none/low/medium/high)"
                )
            } catch (t: Throwable) {
                IntegrityRegistry.record(
                    "08_think_responses",
                    "OpenAI Responses 思考强度控制",
                    respThinking.detail,
                    HookState.FAILED,
                    t.message ?: "hook error"
                )
            }
        } else {
            IntegrityRegistry.record(
                "08_think_responses",
                "OpenAI Responses 思考强度控制",
                "qm.j.G",
                HookState.FAILED,
                "未定位到 OpenAIResponsesClient 思考参数方法"
            )
        }

        // 3. Anthropic Messages API (qm.b.j)
        val anthropicReq = HookLocator.locateAnthropicBuildRequest(cl, clsLlmConfig)
        if (anthropicReq != null && u92kClass != null && u92wClass != null) {
            try {
                val putStr = u92kClass.getMethod("put", u92wClass, String::class.java, String::class.java)
                val putNum = u92kClass.getMethod("put", u92wClass, String::class.java, Number::class.java)
                val wCtor = u92wClass.getConstructor()
                val wBuild = u92wClass.getMethod("build")
                val jsonElemCls = Class.forName("kotlinx.serialization.json.JsonElement", false, cl)
                val jsonObjCls = Class.forName("kotlinx.serialization.json.JsonObject", false, cl)
                val wPutElem = u92wClass.getMethod("put", String::class.java, jsonElemCls)

                hook(anthropicReq.method).intercept { chain ->
                    val origObj = chain.proceed() ?: return@intercept null
                    val aVar = chain.getArg(0)
                    val level = resolveThinkingLevel(aVar)
                    if (level !in listOf(ConfigKeys.THINKING_LOW, ConfigKeys.THINKING_MEDIUM, ConfigKeys.THINKING_HIGH)) {
                        return@intercept origObj
                    }
                    val budget = when (level) {
                        ConfigKeys.THINKING_LOW -> 1024
                        ConfigKeys.THINKING_MEDIUM -> 4096
                        ConfigKeys.THINKING_HIGH -> 16384
                        else -> 4096
                    }
                    @Suppress("UNCHECKED_CAST")
                    val origMap = origObj as? Map<String, Any?> ?: return@intercept origObj
                    val rootBuilder = wCtor.newInstance()
                    for ((k, v) in origMap) {
                        if (k == "temperature" || k == "thinking") continue
                        if (v != null) {
                            wPutElem.invoke(rootBuilder, k, v)
                        }
                    }
                    putNum.invoke(null, rootBuilder, "temperature", 1.0)
                    val thinkBuilder = wCtor.newInstance()
                    putStr.invoke(null, thinkBuilder, "type", "enabled")
                    putNum.invoke(null, thinkBuilder, "budget_tokens", budget)
                    wPutElem.invoke(rootBuilder, "thinking", wBuild.invoke(thinkBuilder))
                    ModuleLogger.i("Thinking", "Anthropic thinking budget_tokens=$budget")
                    jsonObjCls.cast(wBuild.invoke(rootBuilder))
                }
                IntegrityRegistry.record(
                    "09_think_anthropic",
                    "Anthropic 协议与扩展思考支持",
                    anthropicReq.detail,
                    if (anthropicReq.usedFallback) HookState.FALLBACK else HookState.OK,
                    "注入 thinking.budget_tokens 并自动校正 temperature=1.0"
                )
            } catch (t: Throwable) {
                IntegrityRegistry.record(
                    "09_think_anthropic",
                    "Anthropic 协议与扩展思考支持",
                    anthropicReq.detail,
                    HookState.FAILED,
                    t.message ?: "hook error"
                )
            }
        } else {
            IntegrityRegistry.record(
                "09_think_anthropic",
                "Anthropic 协议与扩展思考支持",
                "qm.b.j",
                HookState.FAILED,
                "未定位到 AnthropicClient 请求构建方法"
            )
        }
    }

    private fun resolveThinkingLevel(llmConfigObj: Any?): String? {
        if (llmConfigObj != null) {
            thinkingByConfigId[System.identityHashCode(llmConfigObj)]?.let { return it }
        }
        return IntegrityRegistry.lastThinking.takeIf { it != "-" }
    }

    private fun getCurrentAiModeName(): String {
        val m = aiModeMethod ?: return "EXPERT"
        return try {
            val flow = m.invoke(null) ?: return "EXPERT"
            val valueMethod = flow.javaClass.getMethod("getValue")
            val modeEnum = valueMethod.invoke(flow) ?: return "EXPERT"
            modeEnum.toString().uppercase()
        } catch (_: Throwable) {
            "EXPERT"
        }
    }

    private fun applySystemPrompt(original: String, mode: String, custom: String): String {
        val trimmedCustom = custom.trim()
        return when (mode) {
            ConfigKeys.PROMPT_REPLACE -> custom
            ConfigKeys.PROMPT_APPEND -> when {
                trimmedCustom.isEmpty() -> original
                original.isBlank() -> trimmedCustom
                else -> "$original\n\n$trimmedCustom"
            }
            ConfigKeys.PROMPT_PREPEND -> when {
                trimmedCustom.isEmpty() -> original
                original.isBlank() -> trimmedCustom
                else -> "$trimmedCustom\n\n$original"
            }
            else -> original
        }
    }

    private fun normalizeBaseUrl(raw: String, provider: String): String {
        var url = raw.trim().trimEnd('/')
        if (url.isEmpty()) {
            return if (provider == ConfigKeys.PROVIDER_ANTHROPIC) {
                ConfigKeys.DEFAULT_ANTHROPIC_URL
            } else {
                ConfigKeys.DEFAULT_OPENAI_URL
            }
        }
        if (provider == ConfigKeys.PROVIDER_ANTHROPIC) {
            url = url.removeSuffix("/v1/messages").removeSuffix("/messages").trimEnd('/')
            val path = try {
                URI(url).path ?: ""
            } catch (_: Throwable) {
                ""
            }
            if (path.isEmpty() || path == "/") {
                url = "$url/v1"
            }
            return url
        }
        url = url.removeSuffix("/chat/completions").removeSuffix("/responses").trimEnd('/')
        val path = try {
            URI(url).path ?: ""
        } catch (_: Throwable) {
            ""
        }
        if (path.isEmpty() || path == "/") {
            url = "$url/v1"
        }
        return url
    }

    private fun loadConfig(): ModuleConfig {
        val prefs = try {
            getRemotePreferences(ConfigKeys.PREFS_NAME)
        } catch (t: Throwable) {
            Log.e(TAG, "getRemotePreferences failed", t)
            return ModuleConfig()
        }

        fun readMode(prefix: String, defaultThinking: String): ModeModelConfig {
            val provider = prefs.getString("${prefix}_provider", ConfigKeys.PROVIDER_OPENAI)
                ?: ConfigKeys.PROVIDER_OPENAI
            val defaultUrl = if (provider == ConfigKeys.PROVIDER_ANTHROPIC) {
                ConfigKeys.DEFAULT_ANTHROPIC_URL
            } else {
                ConfigKeys.DEFAULT_OPENAI_URL
            }
            val defaultModel = if (provider == ConfigKeys.PROVIDER_ANTHROPIC) {
                ConfigKeys.DEFAULT_ANTHROPIC_MODEL
            } else {
                ConfigKeys.DEFAULT_MODEL
            }
            val tempStr = prefs.getString("${prefix}_temp", ConfigKeys.DEFAULT_TEMP) ?: ConfigKeys.DEFAULT_TEMP
            return ModeModelConfig(
                enabled = prefs.getBoolean("${prefix}_enabled", true),
                provider = provider,
                baseUrl = prefs.getString("${prefix}_base_url", defaultUrl) ?: defaultUrl,
                apiKey = prefs.getString("${prefix}_api_key", "") ?: "",
                model = prefs.getString("${prefix}_model", defaultModel) ?: defaultModel,
                thinking = prefs.getString("${prefix}_thinking", defaultThinking) ?: defaultThinking,
                temperature = tempStr.toDoubleOrNull()?.coerceIn(0.0, 2.0) ?: 0.7
            )
        }

        return ModuleConfig(
            enabled = prefs.getBoolean(ConfigKeys.KEY_ENABLED, true),
            loggingEnabled = prefs.getBoolean(ConfigKeys.KEY_LOGGING_ENABLED, true),
            debugToast = prefs.getBoolean(ConfigKeys.KEY_DEBUG_TOAST, false),
            hookVoiceOverlay = prefs.getBoolean(ConfigKeys.KEY_HOOK_VOICE_OVERLAY, true),
            systemPromptMode = prefs.getString(ConfigKeys.KEY_SYSTEM_PROMPT_MODE, ConfigKeys.PROMPT_KEEP)
                ?: ConfigKeys.PROMPT_KEEP,
            systemPrompt = prefs.getString(ConfigKeys.KEY_SYSTEM_PROMPT, "") ?: "",
            expert = readMode("expert", ConfigKeys.THINKING_MEDIUM),
            quick = readMode("quick", ConfigKeys.THINKING_OFF),
            autoStrategy = prefs.getString(ConfigKeys.KEY_AUTO_STRATEGY, ConfigKeys.AUTO_FOLLOW_EXPERT)
                ?: ConfigKeys.AUTO_FOLLOW_EXPERT,
            autoCustom = readMode("auto", ConfigKeys.THINKING_MEDIUM),
            voiceStrategy = prefs.getString(ConfigKeys.KEY_VOICE_STRATEGY, ConfigKeys.VOICE_FOLLOW_CURRENT)
                ?: ConfigKeys.VOICE_FOLLOW_CURRENT,
            voiceCustom = readMode("voice", ConfigKeys.THINKING_OFF)
        )
    }

    private fun showToast(msg: String) {
        mainHandler.post {
            try {
                val app = Class.forName("android.app.ActivityThread")
                    .getMethod("currentApplication")
                    .invoke(null) as? Context
                if (app != null) {
                    Toast.makeText(app, msg, Toast.LENGTH_SHORT).show()
                }
            } catch (_: Throwable) {
            }
        }
    }
}
