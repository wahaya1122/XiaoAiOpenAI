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
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface
import io.github.wahaya1122.xiaoaiopenai.BuildConfig
import io.github.wahaya1122.xiaoaiopenai.config.ConfigKeys
import io.github.wahaya1122.xiaoaiopenai.config.ConfigRepository
import io.github.wahaya1122.xiaoaiopenai.config.ModuleConfig
import io.github.wahaya1122.xiaoaiopenai.log.ModuleLogger
import io.github.wahaya1122.xiaoaiopenai.util.PromptUtils
import io.github.wahaya1122.xiaoaiopenai.util.RouteUtils
import io.github.wahaya1122.xiaoaiopenai.util.UrlUtils
import java.lang.reflect.Method
import java.lang.reflect.Proxy
import java.util.concurrent.atomic.AtomicBoolean

class XiaoAiOpenAiModule : XposedModule() {

    companion object {
        private const val TAG = "XiaoAiOpenAI"
        private const val TARGET_PKG = "com.miui.voiceassist"
        private const val MODULE_PKG = "io.github.wahaya1122.xiaoaiopenai"
        private const val PREF_KEY_SETTINGS_BRIDGE = "key_xiaoai_openai_bridge"

        private val mainHandler = Handler(Looper.getMainLooper())
        private val receiverRegistered = AtomicBoolean(false)

        @Volatile
        private var aiModeMethod: Method? = null

        private val preserveMainRouteThreadLocal = ThreadLocal<Boolean>()
    }

    private val voiceOverlayRouter by lazy {
        VoiceOverlayRouter(
            module = this,
            mainHandler = mainHandler,
            loadConfig = ::loadConfig,
            getCurrentAiModeName = ::getCurrentAiModeName
        )
    }

    private val thinkingParamsHook by lazy { ThinkingParamsHook(this) }

    override fun onPackageReady(param: XposedModuleInterface.PackageReadyParam) {
        if (param.packageName != TARGET_PKG || !param.isFirstPackage) return
        val cl = param.classLoader
        ModuleLogger.i("Init", "Loaded in $TARGET_PKG (API 102)")

        val cfg = loadConfig()
        ModuleLogger.loggingEnabled = cfg.loggingEnabled
        if (cfg.debugToast) {
            showToast("XiaoAiOpenAI v${BuildConfig.VERSION_NAME} 已加载")
        }

        HookLocator.initSession(param.applicationInfo.sourceDir, param.applicationInfo.dataDir)
        try {
            hookApplicationLifecycle()
            hookVoiceSettingsEntry(cl)
            hookModeRouting(cl)
            voiceOverlayRouter.install(cl)
            hookBuiltInLlmPipeline(cl)
        } finally {
            HookLocator.closeSession()
        }
    }

    private fun hookApplicationLifecycle() {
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
                "已挂载日志与状态广播接收器（Token 鉴权）"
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
                val action = intent?.action ?: return
                val expectedToken = loadConfig().ipcToken
                val incomingToken = intent.getStringExtra(ConfigKeys.EXTRA_IPC_TOKEN).orEmpty()
                if (expectedToken.isNotEmpty() && incomingToken != expectedToken) {
                    ModuleLogger.w("IPC", "Rejected unauthorized broadcast action=$action")
                    return
                }
                when (action) {
                    ConfigKeys.ACTION_QUERY_STATUS -> sendStatusReply(app, expectedToken)
                    ConfigKeys.ACTION_CLEAR_LOGS -> {
                        ModuleLogger.clear()
                        ModuleLogger.i("Log", "Logs cleared by module UI")
                        sendStatusReply(app, expectedToken)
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

    private fun sendStatusReply(context: Context, ipcToken: String) {
        try {
            val reply = Intent(ConfigKeys.ACTION_STATUS_REPLY).apply {
                setPackage(MODULE_PKG)
                if (ipcToken.isNotEmpty()) {
                    putExtra(ConfigKeys.EXTRA_IPC_TOKEN, ipcToken)
                }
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
        val engineMgrCls = forceMain?.method?.declaringClass
            ?: HookLocator.locateVoiceSpeechStart(cl)?.method?.declaringClass
        val textQueryStart = engineMgrCls?.let { HookLocator.locateTextQueryStart(cl, it) }
        if (textQueryStart != null) {
            try {
                hook(textQueryStart.method).intercept { chain ->
                    val intent = chain.getArg(0) as? Intent
                    if (RouteUtils.shouldPreserveMainRoute(intent)) {
                        preserveMainRouteThreadLocal.set(true)
                        ModuleLogger.i("Route", "Preserve main engine for memory/FORCE_MAIN query")
                        try {
                            return@intercept chain.proceed()
                        } finally {
                            preserveMainRouteThreadLocal.remove()
                        }
                    }
                    chain.proceed()
                }
            } catch (t: Throwable) {
                ModuleLogger.w("Route", "Failed hooking textQueryStart for native route guard: ${t.message}")
            }
        }

        if (forceMain != null) {
            try {
                hook(forceMain.method).intercept { chain ->
                    if (uiAgentHelper()) {
                        ModuleLogger.i("Route", "Preserve FORCE_MAIN for UIAgent/controlApp")
                        return@intercept chain.proceed()
                    }
                    if (preserveMainRouteThreadLocal.get() == true ||
                        RouteUtils.isForceMainMode(chain.getArg(1) as? String)
                    ) {
                        ModuleLogger.i("Route", "Preserve FORCE_MAIN for native/memory route")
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
                    if (preserveMainRouteThreadLocal.get() == true) {
                        ModuleLogger.i("Route", "Preserve engine=$origEngine for native/memory route")
                        return@intercept origEngine
                    }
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
            val accessor = LlmConfigAccessor(clsLlmConfig)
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
                val isVoiceRequest = voiceOverlayRouter.consumePendingVoiceLlmRequest()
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
                val origSysPrompt = accessor.getSystemPrompt(orig)
                val mergedSysPrompt = PromptUtils.applySystemPrompt(origSysPrompt, cfg.systemPromptMode, cfg.systemPrompt)
                val normalizedBase = UrlUtils.normalizeBaseUrl(modeCfg.baseUrl, modeCfg.provider)
                val enableThinking = modeCfg.thinking != ConfigKeys.THINKING_OFF

                val newCfg = accessor.cloneWithOverrides(
                    orig = orig,
                    model = modeCfg.model,
                    temperature = modeCfg.temperature,
                    baseUrl = normalizedBase,
                    systemPrompt = mergedSysPrompt,
                    apiKey = modeCfg.apiKey,
                    enableThinking = enableThinking,
                    provider = modeCfg.provider,
                    providerCompat = defaultVisionCompat
                )

                thinkingParamsHook.recordConfigMeta(
                    configObj = newCfg,
                    level = modeCfg.thinking,
                    anthropicForceTempOne = cfg.anthropicForceTempOne
                )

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
            thinkingParamsHook.install(cl, clsLlmConfig, compatLocated.clazz)
        }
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

    private fun loadConfig(): ModuleConfig {
        val prefs = try {
            getRemotePreferences(ConfigKeys.PREFS_NAME)
        } catch (t: Throwable) {
            Log.e(TAG, "getRemotePreferences failed", t)
            return ModuleConfig()
        }
        return ConfigRepository.load(prefs)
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
