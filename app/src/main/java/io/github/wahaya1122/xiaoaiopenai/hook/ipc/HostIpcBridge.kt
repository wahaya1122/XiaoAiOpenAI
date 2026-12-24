package io.github.wahaya1122.xiaoaiopenai.hook.ipc

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import io.github.wahaya1122.xiaoaiopenai.data.ConfigKeys
import io.github.wahaya1122.xiaoaiopenai.domain.ModuleConfig
import io.github.wahaya1122.xiaoaiopenai.hook.dexkit.DexKitCache
import io.github.wahaya1122.xiaoaiopenai.log.ModuleLogger
import java.util.concurrent.atomic.AtomicBoolean

class HostIpcBridge(
    private val loadConfig: () -> ModuleConfig,
    private val onManualRescan: (Application) -> Unit
) {
    private val registered = AtomicBoolean(false)
    private val rescanInProgress = AtomicBoolean(false)

    fun attachToApplication(app: Application) {
        if (!registered.compareAndSet(false, true)) return

        runCatching {
            val pInfo = app.packageManager.getPackageInfo(ConfigKeys.TARGET_PKG, 0)
            val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pInfo.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                pInfo.versionCode.toLong()
            }
            IntegrityRegistry.hostPackageVersion = "${pInfo.versionName ?: "?"} ($versionCode)"
        }

        registerReceiver(app)
        if (isMainProcess()) {
            sendStatusReply(app, loadConfig().ipcToken)
        }
        ModuleLogger.i("Init", "Application initialized, host=${IntegrityRegistry.hostPackageVersion}")
    }

    private fun registerReceiver(app: Application) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                val action = intent?.action ?: return
                val expectedToken = loadConfig().ipcToken
                val incomingToken = intent.getStringExtra(ConfigKeys.EXTRA_IPC_TOKEN).orEmpty()
                val replyIfMain = isMainProcess()
                when (action) {
                    ConfigKeys.ACTION_QUERY_STATUS -> {
                        if (expectedToken.isNotEmpty() && incomingToken != expectedToken) {
                            ModuleLogger.w("IPC", "Rejected unauthorized broadcast action=$action")
                            return
                        }
                        if (replyIfMain) sendStatusReply(app, expectedToken)
                    }
                    ConfigKeys.ACTION_CLEAR_DEXKIT_CACHE -> {
                        if (expectedToken.isEmpty() || incomingToken != expectedToken) {
                            ModuleLogger.w("IPC", "Rejected unauthorized mutating broadcast action=$action")
                            return
                        }
                        if (!replyIfMain) return
                        DexKitCache.clear()
                        sendStatusReply(app, expectedToken)
                    }
                    ConfigKeys.ACTION_RESCAN_DEXKIT -> {
                        if (expectedToken.isEmpty() || incomingToken != expectedToken) {
                            ModuleLogger.w("IPC", "Rejected unauthorized mutating broadcast action=$action")
                            return
                        }
                        if (!replyIfMain) return
                        triggerRescan(app, expectedToken)
                    }
                }
            }
        }

        val filter = IntentFilter().apply {
            addAction(ConfigKeys.ACTION_QUERY_STATUS)
            addAction(ConfigKeys.ACTION_CLEAR_DEXKIT_CACHE)
            addAction(ConfigKeys.ACTION_RESCAN_DEXKIT)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            app.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            app.registerReceiver(receiver, filter)
        }
    }

    private fun triggerRescan(app: Application, token: String) {
        if (!rescanInProgress.compareAndSet(false, true)) {
            ModuleLogger.i("DexKit", "Rescan already in progress, ignoring duplicate request")
            return
        }
        Thread({
            try {
                DexKitCache.clear()
                IntegrityRegistry.dexKitStatus = "正在扫描 DexKit..."
                sendStatusReply(app, token)
                onManualRescan(app)
                ModuleLogger.i("DexKit", "Manual rescan completed: ${IntegrityRegistry.dexKitStatus}")
            } catch (t: Throwable) {
                ModuleLogger.e("DexKit", "Manual rescan failed", t)
            } finally {
                rescanInProgress.set(false)
                sendStatusReply(app, token)
            }
        }, "XiaoAiOpenAI-DexKitRescan").start()
    }

    private fun isMainProcess(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            Application.getProcessName() == ConfigKeys.TARGET_PKG
        } else {
            true
        }
    }

    private fun sendStatusReply(context: Context, ipcToken: String) {
        try {
            val reply = Intent(ConfigKeys.ACTION_STATUS_REPLY).apply {
                setPackage(ConfigKeys.MODULE_PKG)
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
}
