package io.github.wahaya1122.xiaoaiopenai.hook.uiagent

import android.os.Handler
import io.github.libxposed.api.XposedModule
import io.github.wahaya1122.xiaoaiopenai.data.HookState
import io.github.wahaya1122.xiaoaiopenai.domain.ModuleConfig
import io.github.wahaya1122.xiaoaiopenai.hook.dexkit.HookLocator
import io.github.wahaya1122.xiaoaiopenai.hook.ipc.IntegrityRegistry
import io.github.wahaya1122.xiaoaiopenai.log.ModuleLogger
import java.lang.reflect.Method
import java.util.Collections
import java.util.concurrent.atomic.AtomicBoolean

class UiAgentControllerHook(
    private val module: XposedModule,
    private val mainHandler: Handler,
    private val loadConfig: () -> ModuleConfig,
    private val showToast: (String) -> Unit
) {
    private val hookedMethods = Collections.synchronizedSet(HashSet<Method>())
    private val isRunning = AtomicBoolean(false)

    @Volatile
    private var hostExecutor: UiAgentHostExecutor? = null

    fun install(cl: ClassLoader) {
        val runnerLocated = HookLocator.locateControlAppRunner(cl)
        val screenshotCls = HookLocator.locateScreenShotUtilClass(cl)
        val inputHelperCls = HookLocator.locateInputMethodHelperClass(cl)
        val inputEventUtilsCls = HookLocator.locateInputEventUtilsClass(cl)
        val launchAppCls = HookLocator.locateLaunchAppClass(cl)
        val taskUtilsCls = HookLocator.locateAppTaskUtilsClass(cl)
        val uiBridgeMethod = HookLocator.locateUiManagerBridgeMethod(cl)

        val executor = UiAgentHostExecutor(
            classLoader = cl,
            mainHandler = mainHandler,
            screenshotUtilClass = screenshotCls?.clazz,
            inputHelperClass = inputHelperCls?.clazz,
            inputEventUtilsClass = inputEventUtilsCls?.clazz,
            launchAppClass = launchAppCls?.clazz,
            taskUtilsClass = taskUtilsCls?.clazz,
            getUiBridgeMethod = uiBridgeMethod?.method
        )
        hostExecutor = executor

        val primitiveState = when {
            executor.isReadyForBasicControl() -> HookState.OK
            screenshotCls != null || inputHelperCls != null -> HookState.FALLBACK
            else -> HookState.FAILED
        }
        IntegrityRegistry.record(
            id = "08_uiagent_primitives",
            title = "智控宿主特权原语 (截屏/触控/启动)",
            target = listOfNotNull(
                screenshotCls?.detail,
                inputHelperCls?.detail,
                inputEventUtilsCls?.detail,
                launchAppCls?.detail
            ).joinToString(" | ").ifBlank { "DexKit:uiagent_primitives" },
            state = primitiveState,
            detail = executor.summary()
        )

        if (runnerLocated == null) {
            IntegrityRegistry.record(
                id = "07_uiagent_entry",
                title = "智控入口拦截 (controlApp)",
                target = "DexKit:uiagent_control_app_runner",
                state = HookState.FAILED,
                detail = "未定位到 UIAgentControlAppRunner.controlApp"
            )
            return
        }

        val appResultClass = runnerLocated.method.returnType
        val mAppResultSuccess = runCatching {
            appResultClass.getMethod("success", String::class.java)
        }.getOrNull()
        val mAppResultError = runCatching {
            appResultClass.getMethod("error", String::class.java)
        }.getOrNull()

        if (mAppResultSuccess == null || mAppResultError == null) {
            IntegrityRegistry.record(
                id = "07_uiagent_entry",
                title = "智控入口拦截 (controlApp)",
                target = runnerLocated.detail,
                state = HookState.FAILED,
                detail = "未找到 AppResult.success/error 工厂方法"
            )
            return
        }

        try {
            if (hookedMethods.add(runnerLocated.method)) {
                module.hook(runnerLocated.method).intercept { chain ->
                    val query = (chain.getArg(0) as? String)?.trim().orEmpty()
                    val cfg = loadConfig()
                    ModuleLogger.loggingEnabled = cfg.loggingEnabled

                    val resolved = cfg.resolveForUiAgent()
                    if (resolved == null) {
                        ModuleLogger.i("UIAgent", "Third-party UIAgent disabled -> official passthrough")
                        return@intercept chain.proceed()
                    }
                    if (query.isEmpty()) {
                        return@intercept mAppResultError.invoke(null, "缺少应用操作指令")
                    }

                    val exec = hostExecutor
                    if (exec == null || !exec.isReadyForBasicControl()) {
                        val detail = exec?.summary() ?: "executor=null"
                        ModuleLogger.w("UIAgent", "Host primitives not ready ($detail) -> fallback to official controlApp")
                        showToast("AI 智控原语未就绪（$detail），已回退官方智控")
                        return@intercept chain.proceed()
                    }

                    if (!isRunning.compareAndSet(false, true)) {
                        return@intercept mAppResultError.invoke(null, "上一个 AI 智控任务正在执行中，请稍候或先点击停止")
                    }

                    try {
                        IntegrityRegistry.recordRequest(
                            modeName = "UIAGENT",
                            providerDisplay = "${resolved.providerName} (${resolved.protocol.wireId})",
                            model = resolved.model,
                            thinkingLevel = resolved.thinking,
                            anthropicForceTempOne = resolved.anthropicForceTempOne
                        )
                        ModuleLogger.i(
                            "UIAgent",
                            "Intercepted controlApp queryLen=${query.length} model=${resolved.model} coord=${resolved.coordMode.wireId} maxSteps=${resolved.maxSteps}"
                        )
                        if (cfg.debugToast) {
                            showToast("[UIAGENT] ${resolved.providerName} · ${resolved.model}")
                        }
                        val runRes = UiAgentLoopEngine.execute(
                            query = query,
                            cfg = resolved,
                            executor = exec,
                            mainHandler = mainHandler,
                            showToast = showToast
                        )
                        ModuleLogger.i("UIAgent", "Finished success=${runRes.success} msgLen=${runRes.message.length}")
                        if (runRes.success) {
                            mAppResultSuccess.invoke(null, runRes.message)
                        } else {
                            mAppResultError.invoke(null, runRes.message)
                        }
                    } finally {
                        isRunning.set(false)
                    }
                }
            }
            IntegrityRegistry.record(
                id = "07_uiagent_entry",
                title = "智控入口拦截 (controlApp)",
                target = runnerLocated.detail,
                state = HookState.OK,
                detail = "已挂载方案一 VLM 智控循环（未启用时自动放行官方）"
            )
        } catch (t: Throwable) {
            ModuleLogger.e("UIAgent", "Failed hooking controlApp", t)
            IntegrityRegistry.record(
                id = "07_uiagent_entry",
                title = "智控入口拦截 (controlApp)",
                target = runnerLocated.detail,
                state = HookState.FAILED,
                detail = t.message ?: "hook error"
            )
        }
    }
}
