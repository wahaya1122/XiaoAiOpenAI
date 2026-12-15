package com.example.xiaoaiopenai.ui

import android.content.Context
import android.content.SharedPreferences
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.xiaoaiopenai.config.ConfigKeys
import com.example.xiaoaiopenai.config.OpenAiConfig
import com.example.xiaoaiopenai.net.OpenAiClient
import io.github.libxposed.service.XposedService
import io.github.libxposed.service.XposedServiceHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController
import java.io.PrintWriter
import java.io.StringWriter

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        installCrashRecorder()
        enableEdgeToEdge()
        setContent {
            val controller = remember {
                ThemeController(
                    colorSchemeMode = ColorSchemeMode.MonetSystem,
                    keyColor = Color(0xFF3482FF)
                )
            }
            MiuixTheme(controller = controller) {
                MainScreen()
            }
        }
    }

    private fun installCrashRecorder() {
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val sw = StringWriter()
                throwable.printStackTrace(PrintWriter(sw))
                getSharedPreferences(ConfigKeys.PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putString("last_crash", "${thread.name}: ${sw.toString().take(2000)}")
                    .commit()
            } catch (_: Throwable) {
            }
            defaultHandler?.uncaughtException(thread, throwable)
        }
    }
}

@Composable
private fun MainScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val localPrefs = remember {
        context.getSharedPreferences(ConfigKeys.PREFS_NAME, Context.MODE_PRIVATE)
    }

    var lastCrash by remember {
        mutableStateOf(localPrefs.getString("last_crash", null))
    }
    var xposedService by remember { mutableStateOf<XposedService?>(null) }
    var remotePrefs by remember { mutableStateOf<SharedPreferences?>(null) }
    var remoteError by remember { mutableStateOf<String?>(null) }

    var enabled by remember { mutableStateOf(localPrefs.getBoolean(ConfigKeys.KEY_ENABLED, true)) }
    var interceptVoice by remember { mutableStateOf(localPrefs.getBoolean(ConfigKeys.KEY_INTERCEPT_VOICE, true)) }
    var showThinking by remember { mutableStateOf(localPrefs.getBoolean(ConfigKeys.KEY_SHOW_THINKING, true)) }
    var enableHistory by remember { mutableStateOf(localPrefs.getBoolean(ConfigKeys.KEY_ENABLE_HISTORY, true)) }
    var routeFastToBuiltin by remember { mutableStateOf(localPrefs.getBoolean(ConfigKeys.KEY_ROUTE_FAST_TO_BUILTIN, true)) }
    var debugToast by remember { mutableStateOf(localPrefs.getBoolean(ConfigKeys.KEY_DEBUG_TOAST, false)) }
    var maxHistoryTurns by remember {
        mutableStateOf(localPrefs.getInt(ConfigKeys.KEY_MAX_HISTORY_TURNS, ConfigKeys.DEFAULT_MAX_HISTORY_TURNS).toString())
    }
    var baseUrl by remember {
        mutableStateOf(localPrefs.getString(ConfigKeys.KEY_BASE_URL, ConfigKeys.DEFAULT_BASE_URL) ?: ConfigKeys.DEFAULT_BASE_URL)
    }
    var apiKey by remember {
        mutableStateOf(localPrefs.getString(ConfigKeys.KEY_API_KEY, "") ?: "")
    }
    var showApiKey by remember { mutableStateOf(false) }
    var model by remember {
        mutableStateOf(localPrefs.getString(ConfigKeys.KEY_MODEL, ConfigKeys.DEFAULT_MODEL) ?: ConfigKeys.DEFAULT_MODEL)
    }
    var systemPrompt by remember {
        mutableStateOf(localPrefs.getString(ConfigKeys.KEY_SYSTEM_PROMPT, ConfigKeys.DEFAULT_SYSTEM_PROMPT) ?: ConfigKeys.DEFAULT_SYSTEM_PROMPT)
    }
    var temperature by remember {
        mutableStateOf(localPrefs.getString(ConfigKeys.KEY_TEMPERATURE, ConfigKeys.DEFAULT_TEMPERATURE) ?: ConfigKeys.DEFAULT_TEMPERATURE)
    }

    var testStatus by remember { mutableStateOf<String?>(null) }
    var isTesting by remember { mutableStateOf(false) }

    fun writeToPrefs(sp: SharedPreferences, useCommit: Boolean) {
        val turns = maxHistoryTurns.toIntOrNull()?.coerceIn(1, 30) ?: ConfigKeys.DEFAULT_MAX_HISTORY_TURNS
        val editor = sp.edit()
            .putBoolean(ConfigKeys.KEY_ENABLED, enabled)
            .putBoolean(ConfigKeys.KEY_INTERCEPT_VOICE, interceptVoice)
            .putBoolean(ConfigKeys.KEY_SHOW_THINKING, showThinking)
            .putBoolean(ConfigKeys.KEY_ENABLE_HISTORY, enableHistory)
            .putBoolean(ConfigKeys.KEY_ROUTE_FAST_TO_BUILTIN, routeFastToBuiltin)
            .putBoolean(ConfigKeys.KEY_DEBUG_TOAST, debugToast)
            .putInt(ConfigKeys.KEY_MAX_HISTORY_TURNS, turns)
            .putString(ConfigKeys.KEY_BASE_URL, baseUrl.trim())
            .putString(ConfigKeys.KEY_API_KEY, apiKey.trim())
            .putString(ConfigKeys.KEY_MODEL, model.trim())
            .putString(ConfigKeys.KEY_SYSTEM_PROMPT, systemPrompt)
            .putString(ConfigKeys.KEY_TEMPERATURE, temperature.trim())
        if (useCommit) {
            editor.commit()
        } else {
            editor.apply()
        }
    }

    fun saveAll(target: SharedPreferences? = remotePrefs) {
        try {
            writeToPrefs(localPrefs, useCommit = false)
        } catch (t: Throwable) {
            remoteError = "本地保存异常: ${t.message}"
        }
        val rp = target ?: return
        scope.launch(Dispatchers.IO) {
            try {
                writeToPrefs(rp, useCommit = true)
                withContext(Dispatchers.Main) {
                    remoteError = null
                }
            } catch (t: Throwable) {
                withContext(Dispatchers.Main) {
                    remoteError = "远程配置同步失败: ${t.javaClass.simpleName}: ${t.message}"
                }
            }
        }
    }

    DisposableEffect(Unit) {
        val listener = object : XposedServiceHelper.OnServiceListener {
            override fun onServiceBind(service: XposedService) {
                scope.launch(Dispatchers.Main) {
                    xposedService = service
                    try {
                        val rp = withContext(Dispatchers.IO) {
                            service.getRemotePreferences(ConfigKeys.PREFS_NAME)
                        }
                        remotePrefs = rp
                        saveAll(rp)
                    } catch (t: Throwable) {
                        remoteError = "获取 RemotePreferences 失败: ${t.javaClass.simpleName}: ${t.message}"
                    }
                }
            }

            override fun onServiceDied(service: XposedService) {
                scope.launch(Dispatchers.Main) {
                    xposedService = null
                    remotePrefs = null
                }
            }
        }
        try {
            XposedServiceHelper.registerListener(listener)
        } catch (t: Throwable) {
            remoteError = "注册 XposedService 失败: ${t.message}"
        }
        onDispose { }
    }

    val scrollBehavior = MiuixScrollBehavior()

    Scaffold(
        topBar = {
            TopAppBar(
                title = "小爱 OpenAI 桥接",
                scrollBehavior = scrollBehavior
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding()),
            contentPadding = PaddingValues(
                start = 12.dp,
                end = 12.dp,
                top = 8.dp,
                bottom = innerPadding.calculateBottomPadding() + 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!lastCrash.isNullOrBlank()) {
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "检测到上次崩溃日志",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFFD32F2F)
                            )
                            SelectionContainer {
                                Text(text = lastCrash!!, fontSize = 11.sp)
                            }
                            TextButton(
                                text = "清除崩溃日志",
                                onClick = {
                                    localPrefs.edit().remove("last_crash").apply()
                                    lastCrash = null
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            item {
                val active = xposedService != null
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column {
                        BasicComponent(
                            title = if (active) "LSPosed 模块已激活" else "等待 LSPosed 激活",
                            summary = if (active) {
                                "${xposedService?.frameworkName} ${xposedService?.frameworkVersion} · API ${xposedService?.apiVersion} · 作用域: com.miui.voiceassist"
                            } else {
                                "请在 LSPosed 管理器中启用本模块并勾选「超级小爱 (com.miui.voiceassist)」，修改配置后将自动同步。"
                            }
                        )
                        if (!remoteError.isNullOrBlank()) {
                            Text(
                                text = remoteError!!,
                                fontSize = 12.sp,
                                color = Color(0xFFD32F2F),
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }

            item {
                SmallTitle(text = "功能开关")
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column {
                        SwitchPreference(
                            title = "启用 OpenAI 模型替换",
                            summary = "拦截超级小爱对话请求并转发至标准 OpenAI API",
                            checked = enabled,
                            onCheckedChange = {
                                enabled = it
                                saveAll()
                            }
                        )
                        SwitchPreference(
                            title = "接管语音输入",
                            summary = "保留小米语音转文字(ASR)，将识别结果转发至 OpenAI",
                            checked = interceptVoice,
                            onCheckedChange = {
                                interceptVoice = it
                                saveAll()
                            }
                        )
                        SwitchPreference(
                            title = "显示思考过程",
                            summary = "兼容 DeepSeek-R1 等模型的 reasoning_content 思考链卡片",
                            checked = showThinking,
                            onCheckedChange = {
                                showThinking = it
                                saveAll()
                            }
                        )
                        SwitchPreference(
                            title = "多轮对话上下文",
                            summary = "在内存中保留近期对话历史以支持连续追问",
                            checked = enableHistory,
                            onCheckedChange = {
                                enableHistory = it
                                saveAll()
                            }
                        )
                        SwitchPreference(
                            title = "快速模式走内置 OpenAI",
                            summary = "将快速模式也路由至超级小爱内置 OpenAI 引擎，确保快速/专家模式均生效",
                            checked = routeFastToBuiltin,
                            onCheckedChange = {
                                routeFastToBuiltin = it
                                saveAll()
                            }
                        )
                        SwitchPreference(
                            title = "调试提示 (Toast)",
                            summary = "在超级小爱内弹出加载与拦截提示，用于排查模块是否生效",
                            checked = debugToast,
                            onCheckedChange = {
                                debugToast = it
                                saveAll()
                            }
                        )
                    }
                }
            }

            item {
                SmallTitle(text = "OpenAI API 配置")
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(text = "Base URL", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        TextField(
                            value = baseUrl,
                            onValueChange = {
                                baseUrl = it
                                saveAll()
                            },
                            label = "例如 https://api.openai.com/v1",
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Text(text = "API Key", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        TextField(
                            value = apiKey,
                            onValueChange = {
                                apiKey = it
                                saveAll()
                            },
                            label = "sk-...",
                            singleLine = true,
                            visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        TextButton(
                            text = if (showApiKey) "隐藏 API Key" else "显示 API Key",
                            onClick = { showApiKey = !showApiKey },
                            modifier = Modifier.fillMaxWidth()
                        )

                        Text(text = "模型名称 (Model)", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        TextField(
                            value = model,
                            onValueChange = {
                                model = it
                                saveAll()
                            },
                            label = "例如 gpt-4o-mini / deepseek-chat",
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = "Temperature", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                Spacer(modifier = Modifier.height(6.dp))
                                TextField(
                                    value = temperature,
                                    onValueChange = {
                                        temperature = it
                                        saveAll()
                                    },
                                    label = "0.0 ~ 2.0",
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = "上下文轮数", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                Spacer(modifier = Modifier.height(6.dp))
                                TextField(
                                    value = maxHistoryTurns,
                                    onValueChange = {
                                        maxHistoryTurns = it
                                        saveAll()
                                    },
                                    label = "默认 6",
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        Text(text = "System Prompt", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        TextField(
                            value = systemPrompt,
                            onValueChange = {
                                systemPrompt = it
                                saveAll()
                            },
                            label = "系统提示词",
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            item {
                SmallTitle(text = "连接测试与保存")
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TextButton(
                            text = if (isTesting) "正在测试连接..." else "测试 API 连通性",
                            enabled = !isTesting,
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                            onClick = {
                                saveAll()
                                isTesting = true
                                testStatus = null
                                val cfg = OpenAiConfig(
                                    enabled = enabled,
                                    interceptVoice = interceptVoice,
                                    showThinking = showThinking,
                                    enableHistory = enableHistory,
                                    maxHistoryTurns = maxHistoryTurns.toIntOrNull() ?: 6,
                                    baseUrl = baseUrl,
                                    apiKey = apiKey,
                                    model = model,
                                    systemPrompt = systemPrompt,
                                    temperature = temperature.toDoubleOrNull() ?: 0.7
                                )
                                scope.launch {
                                    val res = withContext(Dispatchers.IO) {
                                        OpenAiClient.testConnection(cfg)
                                    }
                                    testStatus = res.fold(
                                        onSuccess = { it },
                                        onFailure = { "失败: ${it.message ?: it.javaClass.simpleName}" }
                                    )
                                    isTesting = false
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (testStatus != null) {
                            Text(
                                text = testStatus!!,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }
        }
    }
}
