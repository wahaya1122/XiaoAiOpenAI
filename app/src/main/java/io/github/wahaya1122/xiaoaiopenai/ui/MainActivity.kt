package io.github.wahaya1122.xiaoaiopenai.ui

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.libxposed.service.XposedService
import io.github.libxposed.service.XposedServiceHelper
import io.github.wahaya1122.xiaoaiopenai.R
import io.github.wahaya1122.xiaoaiopenai.config.ConfigKeys
import io.github.wahaya1122.xiaoaiopenai.config.ConfigRepository
import io.github.wahaya1122.xiaoaiopenai.config.ModuleConfig
import io.github.wahaya1122.xiaoaiopenai.net.ApiTester
import io.github.wahaya1122.xiaoaiopenai.ui.components.GlobalSettingsCard
import io.github.wahaya1122.xiaoaiopenai.ui.components.HostStatusCard
import io.github.wahaya1122.xiaoaiopenai.ui.components.LogsCard
import io.github.wahaya1122.xiaoaiopenai.ui.components.ModeConfigCard
import io.github.wahaya1122.xiaoaiopenai.ui.components.SystemPromptCard
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme

class MainActivity : ComponentActivity() {

    private var remotePrefs: SharedPreferences? = null
    private var xposedServiceState = mutableStateOf<XposedService?>(null)
    private var serviceReadyState = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        XposedServiceHelper.registerListener(object : XposedServiceHelper.OnServiceListener {
            override fun onServiceBind(service: XposedService) {
                xposedServiceState.value = service
                remotePrefs = try {
                    service.getRemotePreferences(ConfigKeys.PREFS_NAME)
                } catch (_: Throwable) {
                    null
                }
                serviceReadyState.value = true
            }

            override fun onServiceDied(service: XposedService) {
                xposedServiceState.value = null
                remotePrefs = null
                serviceReadyState.value = false
            }
        })

        setContent {
            val isDark = androidx.compose.foundation.isSystemInDarkTheme()
            MiuixTheme(colors = if (isDark) darkColorScheme() else lightColorScheme()) {
                val serviceReady by serviceReadyState
                val service = xposedServiceState.value
                val prefs = remotePrefs ?: getSharedPreferences(ConfigKeys.PREFS_NAME, MODE_PRIVATE)
                MainScreen(
                    xposedConnected = serviceReady && service != null,
                    usingRemotePrefs = remotePrefs != null,
                    frameworkInfo = service?.let { "${it.frameworkName} (API ${it.apiVersion})" }
                        ?: stringResource(R.string.status_framework_missing),
                    prefs = prefs
                )
            }
        }
    }
}

@Composable
private fun MainScreen(
    xposedConnected: Boolean,
    usingRemotePrefs: Boolean,
    frameworkInfo: String,
    prefs: SharedPreferences
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val initialConfig = remember(prefs) { ConfigRepository.load(prefs) }
    val ipcToken = remember(prefs) { ConfigRepository.ensureIpcToken(prefs) }

    var savedSnapshot by remember(prefs) { mutableStateOf(initialConfig) }
    var enabled by remember(prefs) { mutableStateOf(initialConfig.enabled) }
    var loggingEnabled by remember(prefs) { mutableStateOf(initialConfig.loggingEnabled) }
    var debugToast by remember(prefs) { mutableStateOf(initialConfig.debugToast) }
    var hookVoiceOverlay by remember(prefs) { mutableStateOf(initialConfig.hookVoiceOverlay) }
    var anthropicForceTempOne by remember(prefs) { mutableStateOf(initialConfig.anthropicForceTempOne) }
    var systemPromptMode by remember(prefs) { mutableStateOf(initialConfig.systemPromptMode) }
    var systemPrompt by remember(prefs) { mutableStateOf(initialConfig.systemPrompt) }
    var autoStrategy by remember(prefs) { mutableStateOf(initialConfig.autoStrategy) }
    var voiceStrategy by remember(prefs) { mutableStateOf(initialConfig.voiceStrategy) }

    var selectedTab by remember { mutableStateOf("EXPERT") }
    var expertDraft by remember(prefs) { mutableStateOf(ModeDraft.fromConfig(initialConfig.expert)) }
    var quickDraft by remember(prefs) { mutableStateOf(ModeDraft.fromConfig(initialConfig.quick)) }
    var autoDraft by remember(prefs) { mutableStateOf(ModeDraft.fromConfig(initialConfig.autoCustom)) }
    var voiceDraft by remember(prefs) { mutableStateOf(ModeDraft.fromConfig(initialConfig.voiceCustom)) }

    var testResultText by remember { mutableStateOf<String?>(null) }
    var isTesting by remember { mutableStateOf(false) }
    var hostStatus by remember { mutableStateOf(HostStatusUi()) }
    var showUnsavedDialog by remember { mutableStateOf(false) }

    fun buildCurrentConfig(): ModuleConfig = ModuleConfig(
        enabled = enabled,
        loggingEnabled = loggingEnabled,
        debugToast = debugToast,
        hookVoiceOverlay = hookVoiceOverlay,
        anthropicForceTempOne = anthropicForceTempOne,
        ipcToken = ipcToken,
        systemPromptMode = systemPromptMode,
        systemPrompt = systemPrompt,
        expert = expertDraft.toModeModelConfig(),
        quick = quickDraft.toModeModelConfig(),
        autoStrategy = autoStrategy,
        autoCustom = autoDraft.toModeModelConfig(),
        voiceStrategy = voiceStrategy,
        voiceCustom = voiceDraft.toModeModelConfig()
    )

    val currentConfig = buildCurrentConfig()
    val isDirty = currentConfig.copy(ipcToken = "") != savedSnapshot.copy(ipcToken = "")

    fun saveAll() {
        val toSave = buildCurrentConfig()
        ConfigRepository.save(prefs, toSave)
        savedSnapshot = toSave
        val msg = context.getString(
            if (usingRemotePrefs) R.string.toast_saved_remote else R.string.toast_saved_local
        )
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }

    BackHandler(enabled = isDirty && !showUnsavedDialog) {
        showUnsavedDialog = true
    }

    fun queryHostStatus() {
        try {
            val intent = Intent(ConfigKeys.ACTION_QUERY_STATUS).apply {
                setPackage("com.miui.voiceassist")
                putExtra(ConfigKeys.EXTRA_IPC_TOKEN, ipcToken)
            }
            context.sendBroadcast(intent)
        } catch (_: Throwable) {
        }
    }

    fun clearHostLogs() {
        try {
            val intent = Intent(ConfigKeys.ACTION_CLEAR_LOGS).apply {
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
                    hostStatus = parseHostStatus(raw)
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
        queryHostStatus()
        onDispose {
            try {
                context.unregisterReceiver(receiver)
            } catch (_: Throwable) {
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = stringResource(R.string.top_bar_title),
                    actions = {
                        TextButton(
                            text = stringResource(if (isDirty) R.string.btn_save_dirty else R.string.btn_save),
                            onClick = { saveAll() },
                            colors = ButtonDefaults.textButtonColorsPrimary()
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                )
            }
        ) { innerPadding ->
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = innerPadding.calculateTopPadding() + 8.dp,
                    bottom = innerPadding.calculateBottomPadding() + 28.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    HostStatusCard(
                        xposedConnected = xposedConnected,
                        usingRemotePrefs = usingRemotePrefs,
                        frameworkInfo = frameworkInfo,
                        hostStatus = hostStatus,
                        onRefresh = { queryHostStatus() }
                    )
                }
                item {
                    GlobalSettingsCard(
                        enabled = enabled,
                        onEnabledChange = { enabled = it },
                        loggingEnabled = loggingEnabled,
                        onLoggingChange = { loggingEnabled = it },
                        hookVoiceOverlay = hookVoiceOverlay,
                        onHookVoiceOverlayChange = { hookVoiceOverlay = it },
                        anthropicForceTempOne = anthropicForceTempOne,
                        onAnthropicForceTempOneChange = { anthropicForceTempOne = it },
                        debugToast = debugToast,
                        onDebugToastChange = { debugToast = it }
                    )
                }
                item {
                    SystemPromptCard(
                        systemPromptMode = systemPromptMode,
                        onModeChange = { systemPromptMode = it },
                        systemPrompt = systemPrompt,
                        onPromptChange = { systemPrompt = it }
                    )
                }
                item {
                    val activeDraft: ModeDraft? = when (selectedTab) {
                        "EXPERT" -> expertDraft
                        "QUICK" -> quickDraft
                        "AUTO" -> if (autoStrategy == ConfigKeys.AUTO_CUSTOM) autoDraft else null
                        "VOICE" -> if (voiceStrategy == ConfigKeys.AUTO_CUSTOM) voiceDraft else null
                        else -> expertDraft
                    }
                    ModeConfigCard(
                        selectedTab = selectedTab,
                        onSelectTab = { selectedTab = it },
                        autoStrategy = autoStrategy,
                        onAutoStrategyChange = { autoStrategy = it },
                        voiceStrategy = voiceStrategy,
                        onVoiceStrategyChange = { voiceStrategy = it },
                        activeDraft = activeDraft,
                        onUpdateDraft = { updated ->
                            when (selectedTab) {
                                "EXPERT" -> expertDraft = updated
                                "QUICK" -> quickDraft = updated
                                "AUTO" -> autoDraft = updated
                                "VOICE" -> voiceDraft = updated
                            }
                        },
                        isTesting = isTesting,
                        testResultText = testResultText,
                        onTestConnection = { draft ->
                            isTesting = true
                            testResultText = null
                            scope.launch {
                                val res = ApiTester.testConnection(draft.toModeModelConfig())
                                testResultText = res.message
                                isTesting = false
                            }
                        },
                        onSaveAll = { saveAll() }
                    )
                }
                item {
                    LogsCard(
                        logs = hostStatus.logs,
                        onRefresh = { queryHostStatus() },
                        onCopy = {
                            val text = hostStatus.logs.joinToString("\n").ifBlank { "暂无日志" }
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("XiaoAiOpenAI Logs", text))
                            Toast.makeText(context, context.getString(R.string.toast_logs_copied), Toast.LENGTH_SHORT).show()
                        },
                        onClear = {
                            clearHostLogs()
                            Toast.makeText(context, "已发送清空指令", Toast.LENGTH_SHORT).show()
                        }
                    )
                }
            }
        }

        if (showUnsavedDialog) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.5f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { showUnsavedDialog = false },
                contentAlignment = Alignment.Center
            ) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.dialog_unsaved_title),
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.dialog_unsaved_msg),
                            fontSize = 14.sp,
                            color = MiuixTheme.colorScheme.onSurfaceSecondary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TextButton(
                                text = stringResource(R.string.dialog_cancel),
                                modifier = Modifier.weight(1f),
                                onClick = { showUnsavedDialog = false }
                            )
                            TextButton(
                                text = stringResource(R.string.dialog_discard_and_exit),
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    showUnsavedDialog = false
                                    (context as? Activity)?.finish()
                                }
                            )
                            TextButton(
                                text = stringResource(R.string.dialog_save_and_exit),
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.textButtonColorsPrimary(),
                                onClick = {
                                    saveAll()
                                    showUnsavedDialog = false
                                    (context as? Activity)?.finish()
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
