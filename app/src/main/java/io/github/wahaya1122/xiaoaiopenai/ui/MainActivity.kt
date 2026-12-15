package io.github.wahaya1122.xiaoaiopenai.ui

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
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.wahaya1122.xiaoaiopenai.config.ConfigKeys
import io.github.wahaya1122.xiaoaiopenai.config.ModeModelConfig
import io.github.wahaya1122.xiaoaiopenai.net.ApiTester
import io.github.libxposed.service.XposedService
import io.github.libxposed.service.XposedServiceHelper
import kotlinx.coroutines.launch
import org.json.JSONObject
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class HookStatusUi(
    val id: String,
    val title: String,
    val target: String,
    val state: String,
    val detail: String
)

private data class HostStatusUi(
    val connected: Boolean = false,
    val hostVersion: String = "未连接（请先唤醒一次超级小爱）",
    val dexKitStatus: String = "待命",
    val lastAiMode: String = "-",
    val lastProvider: String = "-",
    val lastModel: String = "-",
    val lastThinking: String = "-",
    val lastRequestTime: Long = 0L,
    val hooks: List<HookStatusUi> = emptyList(),
    val logs: List<String> = emptyList()
)

private data class ModeDraft(
    var enabled: Boolean,
    var provider: String,
    var baseUrl: String,
    var apiKey: String,
    var model: String,
    var thinking: String,
    var temp: String
)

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
                    frameworkInfo = service?.let { "${it.frameworkName} (API ${it.apiVersion})" } ?: "未检测到 LSPosed 服务",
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

    var enabled by remember(prefs) { mutableStateOf(prefs.getBoolean(ConfigKeys.KEY_ENABLED, true)) }
    var loggingEnabled by remember(prefs) { mutableStateOf(prefs.getBoolean(ConfigKeys.KEY_LOGGING_ENABLED, true)) }
    var debugToast by remember(prefs) { mutableStateOf(prefs.getBoolean(ConfigKeys.KEY_DEBUG_TOAST, false)) }
    var hookVoiceOverlay by remember(prefs) { mutableStateOf(prefs.getBoolean(ConfigKeys.KEY_HOOK_VOICE_OVERLAY, true)) }

    var systemPromptMode by remember(prefs) {
        mutableStateOf(prefs.getString(ConfigKeys.KEY_SYSTEM_PROMPT_MODE, ConfigKeys.PROMPT_KEEP) ?: ConfigKeys.PROMPT_KEEP)
    }
    var systemPrompt by remember(prefs) {
        mutableStateOf(prefs.getString(ConfigKeys.KEY_SYSTEM_PROMPT, "") ?: "")
    }

    var autoStrategy by remember(prefs) {
        mutableStateOf(prefs.getString(ConfigKeys.KEY_AUTO_STRATEGY, ConfigKeys.AUTO_FOLLOW_EXPERT) ?: ConfigKeys.AUTO_FOLLOW_EXPERT)
    }
    var voiceStrategy by remember(prefs) {
        mutableStateOf(prefs.getString(ConfigKeys.KEY_VOICE_STRATEGY, ConfigKeys.VOICE_FOLLOW_CURRENT) ?: ConfigKeys.VOICE_FOLLOW_CURRENT)
    }

    fun loadDraft(prefix: String, defaultThinking: String): ModeDraft {
        val provider = prefs.getString("${prefix}_provider", ConfigKeys.PROVIDER_OPENAI) ?: ConfigKeys.PROVIDER_OPENAI
        val defUrl = if (provider == ConfigKeys.PROVIDER_ANTHROPIC) ConfigKeys.DEFAULT_ANTHROPIC_URL else ConfigKeys.DEFAULT_OPENAI_URL
        val defModel = if (provider == ConfigKeys.PROVIDER_ANTHROPIC) ConfigKeys.DEFAULT_ANTHROPIC_MODEL else ConfigKeys.DEFAULT_MODEL
        return ModeDraft(
            enabled = prefs.getBoolean("${prefix}_enabled", true),
            provider = provider,
            baseUrl = prefs.getString("${prefix}_base_url", defUrl) ?: defUrl,
            apiKey = prefs.getString("${prefix}_api_key", "") ?: "",
            model = prefs.getString("${prefix}_model", defModel) ?: defModel,
            thinking = prefs.getString("${prefix}_thinking", defaultThinking) ?: defaultThinking,
            temp = prefs.getString("${prefix}_temp", ConfigKeys.DEFAULT_TEMP) ?: ConfigKeys.DEFAULT_TEMP
        )
    }

    var selectedTab by remember { mutableStateOf("EXPERT") }
    var expertDraft by remember(prefs) { mutableStateOf(loadDraft("expert", ConfigKeys.THINKING_MEDIUM)) }
    var quickDraft by remember(prefs) { mutableStateOf(loadDraft("quick", ConfigKeys.THINKING_OFF)) }
    var autoDraft by remember(prefs) { mutableStateOf(loadDraft("auto", ConfigKeys.THINKING_MEDIUM)) }
    var voiceDraft by remember(prefs) { mutableStateOf(loadDraft("voice", ConfigKeys.THINKING_OFF)) }

    var testResultText by remember { mutableStateOf<String?>(null) }
    var isTesting by remember { mutableStateOf(false) }
    var hostStatus by remember { mutableStateOf(HostStatusUi()) }

    fun queryHostStatus() {
        try {
            val intent = Intent(ConfigKeys.ACTION_QUERY_STATUS).apply {
                setPackage("com.miui.voiceassist")
            }
            context.sendBroadcast(intent)
        } catch (_: Throwable) {
        }
    }

    fun clearHostLogs() {
        try {
            val intent = Intent(ConfigKeys.ACTION_CLEAR_LOGS).apply {
                setPackage("com.miui.voiceassist")
            }
            context.sendBroadcast(intent)
        } catch (_: Throwable) {
        }
    }

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                if (intent?.action == ConfigKeys.ACTION_STATUS_REPLY) {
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

    fun saveAll() {
        prefs.edit().apply {
            putBoolean(ConfigKeys.KEY_ENABLED, enabled)
            putBoolean(ConfigKeys.KEY_LOGGING_ENABLED, loggingEnabled)
            putBoolean(ConfigKeys.KEY_DEBUG_TOAST, debugToast)
            putBoolean(ConfigKeys.KEY_HOOK_VOICE_OVERLAY, hookVoiceOverlay)
            putString(ConfigKeys.KEY_SYSTEM_PROMPT_MODE, systemPromptMode)
            putString(ConfigKeys.KEY_SYSTEM_PROMPT, systemPrompt)
            putString(ConfigKeys.KEY_AUTO_STRATEGY, autoStrategy)
            putString(ConfigKeys.KEY_VOICE_STRATEGY, voiceStrategy)

            fun putDraft(prefix: String, d: ModeDraft) {
                putBoolean("${prefix}_enabled", d.enabled)
                putString("${prefix}_provider", d.provider)
                putString("${prefix}_base_url", d.baseUrl.trim())
                putString("${prefix}_api_key", d.apiKey.trim())
                putString("${prefix}_model", d.model.trim())
                putString("${prefix}_thinking", d.thinking)
                putString("${prefix}_temp", d.temp.trim().ifBlank { ConfigKeys.DEFAULT_TEMP })
            }
            putDraft("expert", expertDraft)
            putDraft("quick", quickDraft)
            putDraft("auto", autoDraft)
            putDraft("voice", voiceDraft)
            apply()
        }
        Toast.makeText(context, "配置已保存（实时生效）", Toast.LENGTH_SHORT).show()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = "小爱多协议 AI 桥接",
                actions = {
                    TextButton(
                        text = "保存",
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
            // 1. 模块功能完整性检测
            item {
                SmallTitle("模块功能完整性检测")
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatusRow("LSPosed 服务", if (xposedConnected) "已连接 · $frameworkInfo" else frameworkInfo, xposedConnected)
                        StatusRow("RemotePrefs 通道", if (usingRemotePrefs) "正常（宿主可直接读取）" else "降级为本地存储", usingRemotePrefs)
                        StatusRow("宿主通信与版本", if (hostStatus.connected) "已连接 · ${hostStatus.hostVersion}" else hostStatus.hostVersion, hostStatus.connected)
                        if (hostStatus.connected) {
                            StatusRow("DexKit 兼容引擎", hostStatus.dexKitStatus, !hostStatus.dexKitStatus.contains("失败"))
                        }

                        if (hostStatus.lastRequestTime > 0L) {
                            val timeStr = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(hostStatus.lastRequestTime))
                            Text(
                                text = "最近请求 [$timeStr]：模式=${hostStatus.lastAiMode} · 协议=${hostStatus.lastProvider} · 模型=${hostStatus.lastModel} · 思考=${hostStatus.lastThinking}",
                                fontSize = 12.sp,
                                color = MiuixTheme.colorScheme.onSurfaceSecondary
                            )
                        }

                        if (hostStatus.hooks.isNotEmpty()) {
                            Spacer(Modifier.height(2.dp))
                            hostStatus.hooks.forEach { h ->
                                val badgeColor = when (h.state) {
                                    "OK" -> Color(0xFF2E7D32)
                                    "FALLBACK" -> Color(0xFFEF6C00)
                                    else -> Color(0xFFC62828)
                                }
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(
                                            MiuixTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f),
                                            RoundedCornerShape(8.dp)
                                        )
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(h.title, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                        Text(h.state, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = badgeColor)
                                    }
                                    Text("${h.target} · ${h.detail}", fontSize = 11.sp, color = MiuixTheme.colorScheme.onSurfaceSecondary)
                                }
                            }
                        }

                        TextButton(
                            text = "刷新检测状态",
                            onClick = { queryHostStatus() },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // 2. 全局开关
            item {
                SmallTitle("全局控制（与 超级小爱->我的->设置 同步）")
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column {
                        SwitchPreference(
                            title = "启用自定义 API 桥接",
                            summary = "关闭后所有模式将回退至官方小爱服务",
                            checked = enabled,
                            onCheckedChange = { enabled = it }
                        )
                        SwitchPreference(
                            title = "启用模块运行日志",
                            summary = "记录模式路由、协议分发、思考参数与异常信息",
                            checked = loggingEnabled,
                            onCheckedChange = { loggingEnabled = it }
                        )
                        SwitchPreference(
                            title = "接管长按电源键 / 语音浮层",
                            summary = "开启后长按电源键语音对话也将路由至自定义 API",
                            checked = hookVoiceOverlay,
                            onCheckedChange = { hookVoiceOverlay = it }
                        )
                        SwitchPreference(
                            title = "调试 Toast 提示",
                            summary = "每次发起对话时弹出当前命中的模式与模型",
                            checked = debugToast,
                            onCheckedChange = { debugToast = it }
                        )
                    }
                }
            }

            // 3. 系统提示词
            item {
                SmallTitle("系统提示词定制")
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OptionChip("保留官方", systemPromptMode == ConfigKeys.PROMPT_KEEP, Modifier.weight(1f)) {
                                systemPromptMode = ConfigKeys.PROMPT_KEEP
                            }
                            OptionChip("追加到末尾", systemPromptMode == ConfigKeys.PROMPT_APPEND, Modifier.weight(1f)) {
                                systemPromptMode = ConfigKeys.PROMPT_APPEND
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OptionChip("前置到开头", systemPromptMode == ConfigKeys.PROMPT_PREPEND, Modifier.weight(1f)) {
                                systemPromptMode = ConfigKeys.PROMPT_PREPEND
                            }
                            OptionChip("完全替换", systemPromptMode == ConfigKeys.PROMPT_REPLACE, Modifier.weight(1f)) {
                                systemPromptMode = ConfigKeys.PROMPT_REPLACE
                            }
                        }
                        if (systemPromptMode != ConfigKeys.PROMPT_KEEP) {
                            TextField(
                                value = systemPrompt,
                                onValueChange = { systemPrompt = it },
                                label = "系统提示词内容",
                                maxLines = 6,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            // 4. 自动 / 专家 / 快速 模式配置
            item {
                SmallTitle("模式独立配置（自动 / 专家 / 快速 / 语音）")
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OptionChip("自动", selectedTab == "AUTO", Modifier.weight(1f)) { selectedTab = "AUTO" }
                            OptionChip("专家", selectedTab == "EXPERT", Modifier.weight(1f)) { selectedTab = "EXPERT" }
                            OptionChip("快速", selectedTab == "QUICK", Modifier.weight(1f)) { selectedTab = "QUICK" }
                            OptionChip("语音", selectedTab == "VOICE", Modifier.weight(1f)) { selectedTab = "VOICE" }
                        }

                        if (selectedTab == "VOICE") {
                            Text("长按电源键 / 语音浮层策略", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OptionChip("跟随当前模式", voiceStrategy == ConfigKeys.VOICE_FOLLOW_CURRENT, Modifier.weight(1f)) {
                                    voiceStrategy = ConfigKeys.VOICE_FOLLOW_CURRENT
                                }
                                OptionChip("使用官方模型", voiceStrategy == ConfigKeys.AUTO_OFFICIAL, Modifier.weight(1f)) {
                                    voiceStrategy = ConfigKeys.AUTO_OFFICIAL
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OptionChip("跟随快速模式", voiceStrategy == ConfigKeys.AUTO_FOLLOW_QUICK, Modifier.weight(1f)) {
                                    voiceStrategy = ConfigKeys.AUTO_FOLLOW_QUICK
                                }
                                OptionChip("跟随专家模式", voiceStrategy == ConfigKeys.AUTO_FOLLOW_EXPERT, Modifier.weight(1f)) {
                                    voiceStrategy = ConfigKeys.AUTO_FOLLOW_EXPERT
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OptionChip("独立自定义语音模型", voiceStrategy == ConfigKeys.AUTO_CUSTOM, Modifier.weight(1f)) {
                                    voiceStrategy = ConfigKeys.AUTO_CUSTOM
                                }
                            }
                        }

                        if (selectedTab == "AUTO") {
                            Text("自动模式路由策略", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OptionChip("使用官方模型", autoStrategy == ConfigKeys.AUTO_OFFICIAL, Modifier.weight(1f)) {
                                    autoStrategy = ConfigKeys.AUTO_OFFICIAL
                                }
                                OptionChip("跟随快速模式", autoStrategy == ConfigKeys.AUTO_FOLLOW_QUICK, Modifier.weight(1f)) {
                                    autoStrategy = ConfigKeys.AUTO_FOLLOW_QUICK
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OptionChip("跟随专家模式", autoStrategy == ConfigKeys.AUTO_FOLLOW_EXPERT, Modifier.weight(1f)) {
                                    autoStrategy = ConfigKeys.AUTO_FOLLOW_EXPERT
                                }
                                OptionChip("独立自定义", autoStrategy == ConfigKeys.AUTO_CUSTOM, Modifier.weight(1f)) {
                                    autoStrategy = ConfigKeys.AUTO_CUSTOM
                                }
                            }
                        }

                        val activeDraft: ModeDraft? = when (selectedTab) {
                            "EXPERT" -> expertDraft
                            "QUICK" -> quickDraft
                            "AUTO" -> if (autoStrategy == ConfigKeys.AUTO_CUSTOM) autoDraft else null
                            "VOICE" -> if (voiceStrategy == ConfigKeys.AUTO_CUSTOM) voiceDraft else null
                            else -> expertDraft
                        }

                        val updateDraft: (ModeDraft) -> Unit = { updated ->
                            when (selectedTab) {
                                "EXPERT" -> expertDraft = updated
                                "QUICK" -> quickDraft = updated
                                "AUTO" -> autoDraft = updated
                                "VOICE" -> voiceDraft = updated
                            }
                        }

                        if (activeDraft == null) {
                            Text(
                                text = if (selectedTab == "VOICE") {
                                    when (voiceStrategy) {
                                        ConfigKeys.AUTO_OFFICIAL -> "当前语音浮层将直接使用超级小爱官方语音助手。"
                                        ConfigKeys.AUTO_FOLLOW_QUICK -> "当前语音浮层将复用「快速」模式的协议、模型与思考强度。"
                                        ConfigKeys.AUTO_FOLLOW_EXPERT -> "当前语音浮层将复用「专家」模式的协议、模型与思考强度。"
                                        else -> "当前语音浮层将跟随主界面当前激活的对话模式（自动/专家/快速）。"
                                    }
                                } else {
                                    when (autoStrategy) {
                                        ConfigKeys.AUTO_OFFICIAL -> "当前自动模式将直接使用超级小爱官方大模型。"
                                        ConfigKeys.AUTO_FOLLOW_QUICK -> "当前自动模式将复用「快速」模式的协议、模型与思考强度。"
                                        else -> "当前自动模式将复用「专家」模式的协议、模型与思考强度。"
                                    }
                                },
                                fontSize = 13.sp,
                                color = MiuixTheme.colorScheme.onSurfaceSecondary
                            )
                        } else {
                            SwitchPreference(
                                title = "启用该模式自定义模型",
                                summary = "关闭时该模式将走官方通道",
                                checked = activeDraft.enabled,
                                onCheckedChange = { updateDraft(activeDraft.copy(enabled = it)) }
                            )

                            Text("API 协议（内置兼容引擎）", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OptionChip("OpenAI", activeDraft.provider == ConfigKeys.PROVIDER_OPENAI, Modifier.weight(1f)) {
                                    val newUrl = if (activeDraft.baseUrl == ConfigKeys.DEFAULT_ANTHROPIC_URL) ConfigKeys.DEFAULT_OPENAI_URL else activeDraft.baseUrl
                                    updateDraft(activeDraft.copy(provider = ConfigKeys.PROVIDER_OPENAI, baseUrl = newUrl))
                                }
                                OptionChip("Responses", activeDraft.provider == ConfigKeys.PROVIDER_OPENAI_RESPONSES, Modifier.weight(1f)) {
                                    val newUrl = if (activeDraft.baseUrl == ConfigKeys.DEFAULT_ANTHROPIC_URL) ConfigKeys.DEFAULT_OPENAI_URL else activeDraft.baseUrl
                                    updateDraft(activeDraft.copy(provider = ConfigKeys.PROVIDER_OPENAI_RESPONSES, baseUrl = newUrl))
                                }
                                OptionChip("Anthropic", activeDraft.provider == ConfigKeys.PROVIDER_ANTHROPIC, Modifier.weight(1f)) {
                                    val newUrl = if (activeDraft.baseUrl == ConfigKeys.DEFAULT_OPENAI_URL) ConfigKeys.DEFAULT_ANTHROPIC_URL else activeDraft.baseUrl
                                    val newModel = if (activeDraft.model == ConfigKeys.DEFAULT_MODEL) ConfigKeys.DEFAULT_ANTHROPIC_MODEL else activeDraft.model
                                    updateDraft(activeDraft.copy(provider = ConfigKeys.PROVIDER_ANTHROPIC, baseUrl = newUrl, model = newModel))
                                }
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                TextField(
                                    value = activeDraft.baseUrl,
                                    onValueChange = { updateDraft(activeDraft.copy(baseUrl = it)) },
                                    label = "Base URL",
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Text(
                                    text = "OpenAI 示例: https://api.openai.com/v1 · Anthropic 示例: https://api.anthropic.com/v1",
                                    fontSize = 11.sp,
                                    color = MiuixTheme.colorScheme.onSurfaceSecondary
                                )
                            }

                            TextField(
                                value = activeDraft.apiKey,
                                onValueChange = { updateDraft(activeDraft.copy(apiKey = it)) },
                                label = "API Key",
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                TextField(
                                    value = activeDraft.model,
                                    onValueChange = { updateDraft(activeDraft.copy(model = it)) },
                                    label = "模型名称",
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Text(
                                    text = "如 gpt-4o / claude-sonnet-4-20250514 / deepseek-reasoner",
                                    fontSize = 11.sp,
                                    color = MiuixTheme.colorScheme.onSurfaceSecondary
                                )
                            }

                            Text("思考强度", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OptionChip("关闭", activeDraft.thinking == ConfigKeys.THINKING_OFF, Modifier.weight(1f)) {
                                    updateDraft(activeDraft.copy(thinking = ConfigKeys.THINKING_OFF))
                                }
                                OptionChip("低", activeDraft.thinking == ConfigKeys.THINKING_LOW, Modifier.weight(1f)) {
                                    updateDraft(activeDraft.copy(thinking = ConfigKeys.THINKING_LOW))
                                }
                                OptionChip("中", activeDraft.thinking == ConfigKeys.THINKING_MEDIUM, Modifier.weight(1f)) {
                                    updateDraft(activeDraft.copy(thinking = ConfigKeys.THINKING_MEDIUM))
                                }
                                OptionChip("高", activeDraft.thinking == ConfigKeys.THINKING_HIGH, Modifier.weight(1f)) {
                                    updateDraft(activeDraft.copy(thinking = ConfigKeys.THINKING_HIGH))
                                }
                            }

                            TextField(
                                value = activeDraft.temp,
                                onValueChange = { updateDraft(activeDraft.copy(temp = it)) },
                                label = "温度 Temperature (0.0 - 2.0)",
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(
                                    text = if (isTesting) "测试中..." else "测试连通性",
                                    enabled = !isTesting,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        isTesting = true
                                        testResultText = null
                                        scope.launch {
                                            val cfg = ModeModelConfig(
                                                enabled = activeDraft.enabled,
                                                provider = activeDraft.provider,
                                                baseUrl = activeDraft.baseUrl,
                                                apiKey = activeDraft.apiKey,
                                                model = activeDraft.model,
                                                thinking = activeDraft.thinking,
                                                temperature = activeDraft.temp.toDoubleOrNull() ?: 0.7
                                            )
                                            val res = ApiTester.testConnection(cfg)
                                            testResultText = res.message
                                            isTesting = false
                                        }
                                    },
                                    colors = ButtonDefaults.textButtonColorsPrimary()
                                )
                                TextButton(
                                    text = "保存全部配置",
                                    modifier = Modifier.weight(1f),
                                    onClick = { saveAll() }
                                )
                            }

                            testResultText?.let { msg ->
                                Text(
                                    text = msg,
                                    fontSize = 12.sp,
                                    color = if (msg.contains("成功")) Color(0xFF2E7D32) else Color(0xFFC62828)
                                )
                            }
                        }
                    }
                }
            }

            // 5. 模块日志
            item {
                SmallTitle("模块运行日志")
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TextButton(text = "刷新", modifier = Modifier.weight(1f), onClick = { queryHostStatus() })
                            TextButton(
                                text = "复制",
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    val text = hostStatus.logs.joinToString("\n").ifBlank { "暂无日志" }
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("XiaoAiOpenAI Logs", text))
                                    Toast.makeText(context, "已复制 ${hostStatus.logs.size} 条日志", Toast.LENGTH_SHORT).show()
                                }
                            )
                            TextButton(
                                text = "清空",
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    clearHostLogs()
                                    Toast.makeText(context, "已发送清空指令", Toast.LENGTH_SHORT).show()
                                }
                            )
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    MiuixTheme.colorScheme.secondaryContainer.copy(alpha = 0.3f),
                                    RoundedCornerShape(8.dp)
                                )
                                .padding(10.dp)
                        ) {
                            val logBody = if (hostStatus.logs.isEmpty()) {
                                "暂无宿主日志。请确保已在 LSPosed 中勾选「超级小爱」并重启超级小爱进程，然后点击「刷新」。"
                            } else {
                                hostStatus.logs.takeLast(80).joinToString("\n")
                            }
                            Text(
                                text = logBody,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                lineHeight = 15.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusRow(label: String, value: String, ok: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Text(
            text = value,
            fontSize = 12.sp,
            color = if (ok) Color(0xFF2E7D32) else MiuixTheme.colorScheme.onSurfaceSecondary
        )
    }
}

@Composable
private fun OptionChip(
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    TextButton(
        text = text,
        onClick = onClick,
        modifier = modifier,
        insideMargin = PaddingValues(horizontal = 6.dp, vertical = 10.dp),
        colors = if (selected) ButtonDefaults.textButtonColorsPrimary() else ButtonDefaults.textButtonColors()
    )
}

private fun parseHostStatus(raw: String): HostStatusUi {
    return try {
        val root = JSONObject(raw)
        val hooksArr = root.optJSONArray("hooks")
        val hooks = buildList {
            if (hooksArr != null) {
                for (i in 0 until hooksArr.length()) {
                    val o = hooksArr.optJSONObject(i) ?: continue
                    add(
                        HookStatusUi(
                            id = o.optString("id"),
                            title = o.optString("title"),
                            target = o.optString("target"),
                            state = o.optString("state"),
                            detail = o.optString("detail")
                        )
                    )
                }
            }
        }
        val logsArr = root.optJSONArray("logs")
        val logs = buildList {
            if (logsArr != null) {
                for (i in 0 until logsArr.length()) {
                    add(logsArr.optString(i))
                }
            }
        }
        HostStatusUi(
            connected = true,
            hostVersion = root.optString("hostVersion", "unknown"),
            dexKitStatus = root.optString("dexKitStatus", "待命（主路径优先）"),
            lastAiMode = root.optString("lastAiMode", "-"),
            lastProvider = root.optString("lastProvider", "-"),
            lastModel = root.optString("lastModel", "-"),
            lastThinking = root.optString("lastThinking", "-"),
            lastRequestTime = root.optLong("lastRequestTime", 0L),
            hooks = hooks,
            logs = logs
        )
    } catch (_: Throwable) {
        HostStatusUi(connected = false)
    }
}
