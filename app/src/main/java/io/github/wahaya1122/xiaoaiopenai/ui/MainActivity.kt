package io.github.wahaya1122.xiaoaiopenai.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.libxposed.service.XposedService
import io.github.libxposed.service.XposedServiceHelper
import io.github.wahaya1122.xiaoaiopenai.BuildConfig
import io.github.wahaya1122.xiaoaiopenai.R
import io.github.wahaya1122.xiaoaiopenai.config.ConfigKeys
import io.github.wahaya1122.xiaoaiopenai.config.ConfigRepository
import io.github.wahaya1122.xiaoaiopenai.config.ModuleConfig
import io.github.wahaya1122.xiaoaiopenai.hook.HookState
import io.github.wahaya1122.xiaoaiopenai.ui.components.AdaptiveScaffold
import io.github.wahaya1122.xiaoaiopenai.ui.components.NavTabItem
import io.github.wahaya1122.xiaoaiopenai.ui.screens.BridgeScreen
import io.github.wahaya1122.xiaoaiopenai.ui.screens.HomeScreen
import io.github.wahaya1122.xiaoaiopenai.ui.screens.ProvidersScreen
import io.github.wahaya1122.xiaoaiopenai.ui.screens.SettingsScreen
import io.github.wahaya1122.xiaoaiopenai.ui.theme.XiaoAiTheme
import kotlinx.coroutines.launch
import org.json.JSONObject

class MainActivity : ComponentActivity() {

    private var remotePrefsState = mutableStateOf<SharedPreferences?>(null)
    private var xposedServiceState = mutableStateOf<XposedService?>(null)
    private var serviceReadyState = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        XposedServiceHelper.registerListener(object : XposedServiceHelper.OnServiceListener {
            override fun onServiceBind(service: XposedService) {
                val rp = try {
                    service.getRemotePreferences(ConfigKeys.PREFS_NAME)
                } catch (_: Throwable) {
                    null
                }
                runOnUiThread {
                    xposedServiceState.value = service
                    remotePrefsState.value = rp
                    serviceReadyState.value = true
                }
            }

            override fun onServiceDied(service: XposedService) {
                runOnUiThread {
                    xposedServiceState.value = null
                    remotePrefsState.value = null
                    serviceReadyState.value = false
                }
            }
        })

        setContent {
            val serviceReady by serviceReadyState
            val service by xposedServiceState
            val remotePrefs by remotePrefsState
            val prefs = remotePrefs ?: getSharedPreferences(ConfigKeys.PREFS_NAME, MODE_PRIVATE)
            MainRoot(
                xposedConnected = serviceReady && service != null,
                usingRemotePrefs = remotePrefs != null,
                frameworkInfo = service?.let { "${it.frameworkName} (API ${it.apiVersion})" }
                    ?: getString(R.string.status_framework_missing),
                prefs = prefs
            )
        }
    }
}

@Composable
private fun MainRoot(
    xposedConnected: Boolean,
    usingRemotePrefs: Boolean,
    frameworkInfo: String,
    prefs: SharedPreferences
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val initialConfig = remember(prefs) { ConfigRepository.load(prefs) }
    val ipcToken = remember(prefs) { ConfigRepository.ensureIpcToken(prefs) }

    var cfg by remember(prefs) { mutableStateOf(initialConfig.copy(ipcToken = ipcToken)) }
    var hostStatus by remember { mutableStateOf(HostStatusSnapshot()) }

    fun updateConfig(next: ModuleConfig) {
        val withToken = next.copy(ipcToken = ipcToken)
        cfg = withToken
        ConfigRepository.save(prefs, withToken)
    }

    fun sendHostAction(action: String) {
        try {
            val intent = Intent(action).apply {
                setPackage("com.miui.voiceassist")
                putExtra(ConfigKeys.EXTRA_IPC_TOKEN, ipcToken)
            }
            context.sendBroadcast(intent)
        } catch (_: Throwable) {
        }
    }

    DisposableEffect(context, ipcToken) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                if (intent?.action == ConfigKeys.ACTION_STATUS_REPLY) {
                    val replyToken = intent.getStringExtra(ConfigKeys.EXTRA_IPC_TOKEN).orEmpty()
                    if (replyToken.isNotEmpty() && replyToken != ipcToken) return
                    val raw = intent.getStringExtra(ConfigKeys.EXTRA_STATUS_JSON) ?: return
                    hostStatus = parseHostStatusSnapshot(raw)
                }
            }
        }
        val filter = IntentFilter(ConfigKeys.ACTION_STATUS_REPLY)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            context.registerReceiver(receiver, filter)
        }
        sendHostAction(ConfigKeys.ACTION_QUERY_STATUS)
        onDispose {
            try {
                context.unregisterReceiver(receiver)
            } catch (_: Throwable) {
            }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, ipcToken) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                sendHostAction(ConfigKeys.ACTION_QUERY_STATUS)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val tabs = remember {
        listOf(
            NavTabItem("主页", Icons.Filled.Home, Icons.Outlined.Home),
            NavTabItem("桥接", Icons.Filled.SwapHoriz, Icons.Outlined.SwapHoriz),
            NavTabItem("提供商", Icons.Filled.Dns, Icons.Outlined.Dns),
            NavTabItem("设置", Icons.Filled.Settings, Icons.Outlined.Settings)
        )
    }
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { tabs.size })

    XiaoAiTheme(
        themeMode = cfg.themeMode,
        dynamicColor = cfg.dynamicColor
    ) {
        AdaptiveScaffold(
            title = tabs[pagerState.currentPage].label,
            subtitle = "XiaoAiOpenAI v${BuildConfig.VERSION_NAME}",
            tabs = tabs,
            selectedTab = pagerState.currentPage,
            onSelectTab = { target ->
                scope.launch { pagerState.animateScrollToPage(target) }
            }
        ) { innerPadding ->
            HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = 1
            ) { page ->
                when (page) {
                    0 -> HomeScreen(
                        contentPadding = innerPadding,
                        xposedConnected = xposedConnected,
                        usingRemotePrefs = usingRemotePrefs,
                        frameworkInfo = frameworkInfo,
                        cfg = cfg,
                        status = hostStatus,
                        onRefreshStatus = { sendHostAction(ConfigKeys.ACTION_QUERY_STATUS) },
                        onRescanDexKit = {
                            sendHostAction(ConfigKeys.ACTION_RESCAN_DEXKIT)
                            Toast.makeText(context, "已触发 DexKit 手动扫描", Toast.LENGTH_SHORT).show()
                        },
                        onClearDexKitCache = {
                            sendHostAction(ConfigKeys.ACTION_CLEAR_DEXKIT_CACHE)
                            Toast.makeText(context, "已发送重建 DexKit 缓存指令", Toast.LENGTH_SHORT).show()
                        }
                    )
                    1 -> BridgeScreen(
                        contentPadding = innerPadding,
                        cfg = cfg,
                        onUpdateConfig = ::updateConfig,
                        onNavigateToProviders = {
                            scope.launch { pagerState.animateScrollToPage(2) }
                        }
                    )
                    2 -> ProvidersScreen(
                        contentPadding = innerPadding,
                        cfg = cfg,
                        onUpdateConfig = ::updateConfig
                    )
                    3 -> SettingsScreen(
                        contentPadding = innerPadding,
                        cfg = cfg,
                        onUpdateConfig = ::updateConfig
                    )
                }
            }
        }
    }
}

private fun parseHostStatusSnapshot(raw: String): HostStatusSnapshot {
    return try {
        val root = JSONObject(raw)
        val hooksArr = root.optJSONArray("hooks")
        val hooks = buildList {
            if (hooksArr != null) {
                for (i in 0 until hooksArr.length()) {
                    val obj = hooksArr.optJSONObject(i) ?: continue
                    val stateStr = obj.optString("state", "PENDING")
                    val state = runCatching { HookState.valueOf(stateStr) }.getOrDefault(HookState.PENDING)
                    add(
                        HookStatusItem(
                            id = obj.optString("id"),
                            title = obj.optString("title"),
                            target = obj.optString("target"),
                            state = state,
                            detail = obj.optString("detail")
                        )
                    )
                }
            }
        }
        HostStatusSnapshot(
            connected = true,
            moduleVersion = root.optString("moduleVersion", "-"),
            hostVersion = root.optString("hostVersion", "-"),
            dexKitStatus = root.optString("dexKitStatus", "-"),
            lastAiMode = root.optString("lastAiMode", "-"),
            lastProvider = root.optString("lastProvider", "-"),
            lastModel = root.optString("lastModel", "-"),
            lastThinking = root.optString("lastThinking", "-"),
            lastRequestTime = root.optLong("lastRequestTime", 0L),
            hooks = hooks
        )
    } catch (_: Throwable) {
        HostStatusSnapshot(connected = false)
    }
}
