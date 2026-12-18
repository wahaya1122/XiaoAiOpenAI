package io.github.wahaya1122.xiaoaiopenai.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import io.github.libxposed.service.XposedService
import io.github.libxposed.service.XposedServiceHelper
import io.github.wahaya1122.xiaoaiopenai.data.ConfigKeys
import io.github.wahaya1122.xiaoaiopenai.data.HostStatusCodec
import io.github.wahaya1122.xiaoaiopenai.data.HostStatusSnapshot
import java.util.concurrent.atomic.AtomicBoolean

data class XposedBindingState(
    val connected: Boolean = false,
    val service: XposedService? = null,
    val remotePrefs: SharedPreferences? = null
)

object XposedServiceHolder {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val initialized = AtomicBoolean(false)
    private val _state = mutableStateOf(XposedBindingState())
    val state: State<XposedBindingState> = _state

    fun ensureRegistered() {
        if (!initialized.compareAndSet(false, true)) return
        XposedServiceHelper.registerListener(object : XposedServiceHelper.OnServiceListener {
            override fun onServiceBind(service: XposedService) {
                val rp = runCatching {
                    service.getRemotePreferences(ConfigKeys.PREFS_NAME)
                }.getOrNull()
                mainHandler.post {
                    _state.value = XposedBindingState(
                        connected = true,
                        service = service,
                        remotePrefs = rp
                    )
                }
            }

            override fun onServiceDied(service: XposedService) {
                mainHandler.post {
                    _state.value = XposedBindingState()
                }
            }
        })
    }
}

object HostIpcClient {

    fun sendAction(context: Context, action: String, ipcToken: String) {
        runCatching {
            val intent = Intent(action).apply {
                setPackage(ConfigKeys.TARGET_PKG)
                putExtra(ConfigKeys.EXTRA_IPC_TOKEN, ipcToken)
            }
            context.sendBroadcast(intent)
        }
    }

    fun registerStatusReceiver(
        context: Context,
        ipcToken: String,
        onStatusReceived: (HostStatusSnapshot) -> Unit
    ): BroadcastReceiver {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                if (intent?.action != ConfigKeys.ACTION_STATUS_REPLY) return
                val replyToken = intent.getStringExtra(ConfigKeys.EXTRA_IPC_TOKEN).orEmpty()
                if (replyToken.isNotEmpty() && replyToken != ipcToken) return
                val raw = intent.getStringExtra(ConfigKeys.EXTRA_STATUS_JSON) ?: return
                onStatusReceived(HostStatusCodec.decode(raw))
            }
        }
        val filter = IntentFilter(ConfigKeys.ACTION_STATUS_REPLY)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            context.registerReceiver(receiver, filter)
        }
        return receiver
    }
}
