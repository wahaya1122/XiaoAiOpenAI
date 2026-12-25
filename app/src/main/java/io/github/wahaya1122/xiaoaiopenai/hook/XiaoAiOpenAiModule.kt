package io.github.wahaya1122.xiaoaiopenai.hook

import android.app.Application
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.Toast
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface
import io.github.wahaya1122.xiaoaiopenai.BuildConfig
import io.github.wahaya1122.xiaoaiopenai.data.ConfigKeys
import io.github.wahaya1122.xiaoaiopenai.data.ConfigRepository
import io.github.wahaya1122.xiaoaiopenai.data.HookState
import io.github.wahaya1122.xiaoaiopenai.domain.ModuleConfig
import io.github.wahaya1122.xiaoaiopenai.hook.dexkit.HookLocator
import io.github.wahaya1122.xiaoaiopenai.hook.ipc.HostIpcBridge
import io.github.wahaya1122.xiaoaiopenai.hook.ipc.IntegrityRegistry
import io.github.wahaya1122.xiaoaiopenai.hook.pipeline.LlmPipelineHook
import io.github.wahaya1122.xiaoaiopenai.hook.pipeline.ModeRoutingHook
import io.github.wahaya1122.xiaoaiopenai.hook.pipeline.VoiceOverlayHook
import io.github.wahaya1122.xiaoaiopenai.hook.uiagent.UiAgentControllerHook
import io.github.wahaya1122.xiaoaiopenai.log.ModuleLogger

class XiaoAiOpenAiModule : XposedModule() {

    companion object {
        private const val TAG = "XiaoAiOpenAI"
        private val mainHandler = Handler(Looper.getMainLooper())
    }

    @Volatile
    private var hostClassLoader: ClassLoader? = null

    private val modeRoutingHook by lazy {
        ModeRoutingHook(module = this, loadConfig = ::loadConfig)
    }

    private val voiceOverlayHook by lazy {
        VoiceOverlayHook(module = this, mainHandler = mainHandler, loadConfig = ::loadConfig)
    }

    private val llmPipelineHook by lazy {
        LlmPipelineHook(
            module = this,
            loadConfig = ::loadConfig,
            getCurrentModeName = modeRoutingHook::getCurrentAiModeName,
            consumePendingVoiceLlmRequest = voiceOverlayHook::consumePendingVoiceLlmRequest,
            showToast = ::showToast
        )
    }

    private val uiAgentControllerHook by lazy {
        UiAgentControllerHook(
            module = this,
            mainHandler = mainHandler,
            loadConfig = ::loadConfig,
            showToast = ::showToast
        )
    }

    private val ipcBridge by lazy {
        HostIpcBridge(
            loadConfig = ::loadConfig,
            onManualRescan = { app ->
                val cl = hostClassLoader ?: app.classLoader
                installAllHooks(
                    cl = cl,
                    apkPath = app.applicationInfo.sourceDir,
                    dataDir = app.applicationInfo.dataDir,
                    forceRescan = true
                )
            }
        )
    }

    override fun onPackageReady(param: XposedModuleInterface.PackageReadyParam) {
        if (param.packageName != ConfigKeys.TARGET_PKG || !param.isFirstPackage) return

        ModuleLogger.xposedModule = this
        hostClassLoader = param.classLoader

        val cfg = loadConfig()
        ModuleLogger.loggingEnabled = cfg.loggingEnabled
        ModuleLogger.i("Init", "Loaded in ${ConfigKeys.TARGET_PKG} (v${BuildConfig.VERSION_NAME}, API 102)")

        if (cfg.debugToast) {
            showToast("XiaoAiOpenAI v${BuildConfig.VERSION_NAME} 已加载")
        }

        hookApplicationLifecycle()
        installAllHooks(
            cl = param.classLoader,
            apkPath = param.applicationInfo.sourceDir,
            dataDir = param.applicationInfo.dataDir,
            forceRescan = false
        )
    }

    private fun installAllHooks(
        cl: ClassLoader,
        apkPath: String?,
        dataDir: String?,
        forceRescan: Boolean
    ) {
        HookLocator.initSession(apkPath, dataDir, forceRescan = forceRescan)
        try {
            modeRoutingHook.install(cl)
            voiceOverlayHook.install(cl)
            llmPipelineHook.install(cl)
            uiAgentControllerHook.install(cl)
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
                if (app != null) {
                    ipcBridge.attachToApplication(app)
                }
                result
            }
            IntegrityRegistry.record(
                "01_app_ipc",
                "宿主生命周期与 IPC 状态通道",
                "android.app.Application.onCreate",
                HookState.OK,
                "已挂载日志、缓存与状态广播接收器"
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
            runCatching {
                val app = Class.forName("android.app.ActivityThread")
                    .getMethod("currentApplication")
                    .invoke(null) as? Context
                if (app != null) {
                    Toast.makeText(app, msg, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
}
