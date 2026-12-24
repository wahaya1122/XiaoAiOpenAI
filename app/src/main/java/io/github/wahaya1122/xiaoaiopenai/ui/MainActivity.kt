package io.github.wahaya1122.xiaoaiopenai.ui

import android.content.SharedPreferences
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.wahaya1122.xiaoaiopenai.BuildConfig
import io.github.wahaya1122.xiaoaiopenai.R
import io.github.wahaya1122.xiaoaiopenai.data.ConfigKeys
import io.github.wahaya1122.xiaoaiopenai.data.ConfigRepository
import io.github.wahaya1122.xiaoaiopenai.data.HostStatusSnapshot
import io.github.wahaya1122.xiaoaiopenai.domain.ModuleConfig
import io.github.wahaya1122.xiaoaiopenai.ui.components.AppScaffold
import io.github.wahaya1122.xiaoaiopenai.ui.components.NavTabItem
import io.github.wahaya1122.xiaoaiopenai.ui.screens.BridgeScreen
import io.github.wahaya1122.xiaoaiopenai.ui.screens.HomeScreen
import io.github.wahaya1122.xiaoaiopenai.ui.screens.ProvidersScreen
import io.github.wahaya1122.xiaoaiopenai.ui.screens.SettingsScreen
import io.github.wahaya1122.xiaoaiopenai.ui.theme.XiaoAiTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        XposedServiceHolder.ensureRegistered()

        setContent {
            val binding by XposedServiceHolder.state
            val prefs = binding.remotePrefs ?: getSharedPreferences(ConfigKeys.PREFS_NAME, MODE_PRIVATE)
            MainRoot(
                xposedConnected = binding.connected && binding.service != null,
                usingRemotePrefs = binding.remotePrefs != null,
                frameworkInfo = binding.service?.let { "${it.frameworkName} (API ${it.apiVersion})" }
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

    DisposableEffect(context, ipcToken) {
        val receiver = HostIpcClient.registerStatusReceiver(context, ipcToken) { snapshot ->
            hostStatus = snapshot
        }
        HostIpcClient.sendAction(context, ConfigKeys.ACTION_QUERY_STATUS, ipcToken)
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, ipcToken) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                HostIpcClient.sendAction(context, ConfigKeys.ACTION_QUERY_STATUS, ipcToken)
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
        uiStyle = cfg.uiStyle,
        themeMode = cfg.themeMode,
        dynamicColor = cfg.dynamicColor
    ) {
        AppScaffold(
            title = tabs[pagerState.currentPage].label,
            subtitle = "XiaoAiOpenAI v${BuildConfig.VERSION_NAME} · ${cfg.uiStyle.displayName}",
            tabs = tabs,
            selectedTab = pagerState.currentPage,
            onSelectTab = { target ->
                scope.launch { pagerState.animateScrollToPage(target) }
            },
            miuixFloatingNavBar = cfg.miuixFloatingNavBar,
            miuixLiquidGlass = cfg.miuixLiquidGlass
        ) { innerPadding, nestedScrollConnection ->
            val scrollModifier = if (nestedScrollConnection != null) {
                Modifier.nestedScroll(nestedScrollConnection)
            } else {
                Modifier
            }
            HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = 1
            ) { page ->
                when (page) {
                    0 -> HomeScreen(
                        modifier = scrollModifier,
                        contentPadding = innerPadding,
                        xposedConnected = xposedConnected,
                        usingRemotePrefs = usingRemotePrefs,
                        frameworkInfo = frameworkInfo,
                        cfg = cfg,
                        status = hostStatus,
                        onRefreshStatus = {
                            HostIpcClient.sendAction(context, ConfigKeys.ACTION_QUERY_STATUS, ipcToken)
                        },
                        onRescanDexKit = {
                            HostIpcClient.sendAction(context, ConfigKeys.ACTION_RESCAN_DEXKIT, ipcToken)
                            Toast.makeText(context, "已触发 DexKit 手动扫描", Toast.LENGTH_SHORT).show()
                        },
                        onClearDexKitCache = {
                            HostIpcClient.sendAction(context, ConfigKeys.ACTION_CLEAR_DEXKIT_CACHE, ipcToken)
                            Toast.makeText(context, "已发送清除 DexKit 缓存指令", Toast.LENGTH_SHORT).show()
                        }
                    )
                    1 -> BridgeScreen(
                        modifier = scrollModifier,
                        contentPadding = innerPadding,
                        cfg = cfg,
                        onUpdateConfig = ::updateConfig,
                        onNavigateToProviders = {
                            scope.launch { pagerState.animateScrollToPage(2) }
                        }
                    )
                    2 -> ProvidersScreen(
                        modifier = scrollModifier,
                        contentPadding = innerPadding,
                        cfg = cfg,
                        onUpdateConfig = ::updateConfig
                    )
                    3 -> SettingsScreen(
                        modifier = scrollModifier,
                        contentPadding = innerPadding,
                        cfg = cfg,
                        onUpdateConfig = ::updateConfig
                    )
                }
            }
        }
    }
}
