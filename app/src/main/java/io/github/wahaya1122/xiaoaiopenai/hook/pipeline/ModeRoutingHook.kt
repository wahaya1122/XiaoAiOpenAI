package io.github.wahaya1122.xiaoaiopenai.hook.pipeline

import android.content.Intent
import io.github.libxposed.api.XposedModule
import io.github.wahaya1122.xiaoaiopenai.data.HookState
import io.github.wahaya1122.xiaoaiopenai.domain.ModuleConfig
import io.github.wahaya1122.xiaoaiopenai.hook.dexkit.HookLocator
import io.github.wahaya1122.xiaoaiopenai.hook.ipc.IntegrityRegistry
import io.github.wahaya1122.xiaoaiopenai.log.ModuleLogger
import io.github.wahaya1122.xiaoaiopenai.util.RouteUtils
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.util.Collections

class ModeRoutingHook(
    private val module: XposedModule,
    private val loadConfig: () -> ModuleConfig
) {
    private val hookedMethods = Collections.synchronizedSet(HashSet<Method>())
    private val preserveMainRouteThreadLocal = ThreadLocal<Boolean>()

    @Volatile
    private var aiModeMethod: Method? = null

    fun getCurrentAiModeName(): String {
        val m = aiModeMethod ?: return "EXPERT"
        return try {
            val flow = m.invoke(null) ?: return "EXPERT"
            val modeEnum = flow.javaClass.getMethod("getValue").invoke(flow) ?: return "EXPERT"
            modeEnum.toString().uppercase()
        } catch (_: Throwable) {
            "EXPERT"
        }
    }

    fun install(cl: ClassLoader) {
        installModeDetector(cl)
        val uiAgentChecker = initUiAgentStateChecker(cl)
        installForceMainAndNativeGuard(cl, uiAgentChecker)
        installEngineResolver(cl, uiAgentChecker)
    }

    private fun installModeDetector(cl: ClassLoader) {
        val located = HookLocator.locateAiModeManager(cl)
        if (located != null) {
            aiModeMethod = located.method
            IntegrityRegistry.record(
                "03_mode_detector",
                "对话模式识别 (自动/专家/快速)",
                located.detail,
                HookState.OK,
                "已定位 AiModeManager.getCurrentMode"
            )
        } else {
            IntegrityRegistry.record(
                "03_mode_detector",
                "对话模式识别 (自动/专家/快速)",
                "DexKit:ai_mode_manager",
                HookState.FAILED,
                "未找到模式状态流，将默认按 EXPERT 处理"
            )
        }
    }

    private fun installForceMainAndNativeGuard(cl: ClassLoader, uiAgentChecker: () -> Boolean) {
        val forceMain = HookLocator.locateForceMainCheck(cl)
        val engineMgrCls = forceMain?.method?.declaringClass
            ?: HookLocator.locateVoiceSpeechStart(cl)?.method?.declaringClass
        val textQueryStart = engineMgrCls?.let { HookLocator.locateTextQueryStart(cl, it) }

        if (textQueryStart != null) {
            try {
                if (hookedMethods.add(textQueryStart.method)) {
                    module.hook(textQueryStart.method).intercept { chain ->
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
                }
            } catch (t: Throwable) {
                ModuleLogger.w("Route", "Failed hooking textQueryStart for native route guard: ${t.message}")
            }
        }

        if (forceMain == null) {
            IntegrityRegistry.record(
                "04_force_main",
                "快速/自动模式主链放行",
                "DexKit:force_main_check",
                HookState.FAILED,
                "未找到 FORCE_MAIN 方法"
            )
            return
        }

        try {
            if (hookedMethods.add(forceMain.method)) {
                module.hook(forceMain.method).intercept { chain ->
                    if (uiAgentChecker()) {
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
            }
            IntegrityRegistry.record(
                "04_force_main",
                "快速/自动模式主链放行",
                forceMain.detail,
                HookState.OK,
                "已拦截 FORCE_MAIN 并保留记一下/智控原生路由"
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
    }

    private fun installEngineResolver(cl: ClassLoader, uiAgentChecker: () -> Boolean) {
        val engineResolver = HookLocator.locateEngineResolver(cl)
        if (engineResolver == null) {
            IntegrityRegistry.record(
                "05_engine_route",
                "内置兼容引擎路由 (miclaw_v2)",
                "DexKit:engine_resolver",
                HookState.FAILED,
                "未找到 resolveEngineId"
            )
            return
        }

        try {
            val resolverMethods = (listOf(engineResolver.method) +
                engineResolver.method.declaringClass.declaredMethods.filter { m ->
                    m.name == "resolveEngineId" &&
                        m.returnType == String::class.java &&
                        !m.isBridge &&
                        !m.isSynthetic
                }).distinct()

            for (resolverMethod in resolverMethods) {
                if (hookedMethods.add(resolverMethod)) {
                    module.hook(resolverMethod).intercept { chain ->
                        val origEngine = chain.proceed() as? String
                        if (preserveMainRouteThreadLocal.get() == true) {
                            ModuleLogger.i("Route", "Preserve engine=$origEngine for native/memory route")
                            return@intercept origEngine
                        }
                        if (uiAgentChecker()) {
                            ModuleLogger.i("Route", "Preserve engine=$origEngine for UIAgent/controlApp")
                            return@intercept origEngine
                        }
                        val cfg = loadConfig()
                        val mode = getCurrentAiModeName()
                        if (cfg.resolveForMode(mode) != null && origEngine != "miclaw_v2") {
                            ModuleLogger.i("Route", "Engine override [$mode]: $origEngine -> miclaw_v2")
                            return@intercept "miclaw_v2"
                        }
                        origEngine
                    }
                    val sig = resolverMethod.parameterTypes.joinToString(",") { it.simpleName }
                    ModuleLogger.i("Route", "Hooked engineResolver: ${resolverMethod.declaringClass.name}.${resolverMethod.name}($sig)")
                }
            }
            IntegrityRegistry.record(
                "05_engine_route",
                "内置兼容引擎路由 (miclaw_v2)",
                engineResolver.detail,
                HookState.OK,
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
    }

    private fun initUiAgentStateChecker(cl: ClassLoader): () -> Boolean {
        val located = HookLocator.locateUiAgentStateClass(cl) ?: return { false }
        return try {
            val cls = located.clazz
            val instanceField = cls.declaredFields.firstOrNull {
                it.type == cls && Modifier.isStatic(it.modifiers)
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
}
