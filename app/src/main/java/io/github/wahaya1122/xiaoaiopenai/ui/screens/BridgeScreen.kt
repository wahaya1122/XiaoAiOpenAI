package io.github.wahaya1122.xiaoaiopenai.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.wahaya1122.xiaoaiopenai.domain.BridgeMode
import io.github.wahaya1122.xiaoaiopenai.domain.BridgeModeConfig
import io.github.wahaya1122.xiaoaiopenai.domain.ModuleConfig
import io.github.wahaya1122.xiaoaiopenai.domain.ProviderConfig
import io.github.wahaya1122.xiaoaiopenai.domain.ThinkingLevel
import io.github.wahaya1122.xiaoaiopenai.net.ApiClient
import io.github.wahaya1122.xiaoaiopenai.net.TestResult
import io.github.wahaya1122.xiaoaiopenai.ui.components.AppDialog
import io.github.wahaya1122.xiaoaiopenai.ui.components.AppDivider
import io.github.wahaya1122.xiaoaiopenai.ui.components.AppText
import io.github.wahaya1122.xiaoaiopenai.ui.components.AppTextField
import io.github.wahaya1122.xiaoaiopenai.ui.components.ClickableSettingRow
import io.github.wahaya1122.xiaoaiopenai.ui.components.PrimaryButton
import io.github.wahaya1122.xiaoaiopenai.ui.components.SectionHeader
import io.github.wahaya1122.xiaoaiopenai.ui.components.SelectableChip
import io.github.wahaya1122.xiaoaiopenai.ui.components.StatusBadge
import io.github.wahaya1122.xiaoaiopenai.ui.components.SurfaceCard
import io.github.wahaya1122.xiaoaiopenai.ui.components.SwitchSettingRow
import io.github.wahaya1122.xiaoaiopenai.ui.components.TonalButton
import io.github.wahaya1122.xiaoaiopenai.ui.components.accentColor
import io.github.wahaya1122.xiaoaiopenai.ui.components.errorColor
import io.github.wahaya1122.xiaoaiopenai.ui.components.secondaryTextColor
import io.github.wahaya1122.xiaoaiopenai.ui.components.successColor
import io.github.wahaya1122.xiaoaiopenai.ui.components.warningColor
import kotlinx.coroutines.launch

@Composable
fun BridgeScreen(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues,
    cfg: ModuleConfig,
    onUpdateConfig: (ModuleConfig) -> Unit,
    onNavigateToProviders: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val testingMap = remember { mutableStateMapOf<BridgeMode, Boolean>() }
    val testResultMap = remember { mutableStateMapOf<BridgeMode, TestResult>() }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = contentPadding.calculateTopPadding() + 12.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SurfaceCard {
                SwitchSettingRow(
                    title = "启用第三方模型桥接",
                    subtitle = "关闭后所有模式均直连官方超级小爱",
                    checked = cfg.enabled,
                    onCheckedChange = { onUpdateConfig(cfg.copy(enabled = it)) }
                )
            }
        }

        item {
            SurfaceCard {
                SwitchSettingRow(
                    title = "全局提示词替换",
                    subtitle = "开启后将使用下方自定义系统提示词替换所有已桥接模式的默认系统提示词",
                    checked = cfg.promptReplaceEnabled,
                    onCheckedChange = { onUpdateConfig(cfg.copy(promptReplaceEnabled = it)) }
                )
                if (cfg.promptReplaceEnabled) {
                    AppTextField(
                        value = cfg.promptReplaceText,
                        onValueChange = { onUpdateConfig(cfg.copy(promptReplaceText = it)) },
                        label = "替换后的系统提示词",
                        singleLine = false,
                        minLines = 2,
                        maxLines = 4
                    )
                }
            }
        }

        if (cfg.providers.isEmpty()) {
            item {
                SurfaceCard {
                    AppText("尚未配置 API 提供商", fontSize = 15, fontWeight = FontWeight.SemiBold)
                    AppText(
                        "请先在「提供商」页面添加 OpenAI / Anthropic / 本地 Ollama 等 API 提供商与模型，再回到此处为各个模式分配模型。",
                        fontSize = 13,
                        color = secondaryTextColor()
                    )
                    PrimaryButton(
                        text = "前往添加提供商",
                        onClick = onNavigateToProviders,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        BridgeMode.entries.forEach { mode ->
            val modeCfg = cfg.modeConfig(mode)
            item(key = mode.key) {
                SectionHeader(mode.title)
                BridgeModeCard(
                    mode = mode,
                    providers = cfg.providers,
                    modeCfg = modeCfg,
                    voiceOverlayDisabled = mode == BridgeMode.VOICE && !cfg.hookVoiceOverlay,
                    onEnableVoiceOverlay = {
                        onUpdateConfig(cfg.copy(hookVoiceOverlay = true))
                    },
                    isTesting = testingMap[mode] == true,
                    testResult = testResultMap[mode],
                    onChange = { updated -> onUpdateConfig(cfg.withModeConfig(mode, updated)) },
                    onTest = {
                        val provider = cfg.findProvider(modeCfg.providerId)
                        testingMap[mode] = true
                        scope.launch {
                            val res = ApiClient.testBridgeMode(
                                provider = provider,
                                modeCfg = modeCfg,
                                anthropicForceTempOne = cfg.anthropicForceTempOne,
                                promptReplaceEnabled = cfg.promptReplaceEnabled,
                                promptReplaceText = cfg.promptReplaceText
                            )
                            testResultMap[mode] = res
                            testingMap[mode] = false
                        }
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BridgeModeCard(
    mode: BridgeMode,
    providers: List<ProviderConfig>,
    modeCfg: BridgeModeConfig,
    voiceOverlayDisabled: Boolean,
    onEnableVoiceOverlay: () -> Unit,
    isTesting: Boolean,
    testResult: TestResult?,
    onChange: (BridgeModeConfig) -> Unit,
    onTest: () -> Unit
) {
    var showProviderPicker by remember { mutableStateOf(false) }
    var showModelPicker by remember { mutableStateOf(false) }
    var tempText by remember(mode) { mutableStateOf(modeCfg.temperature.toString()) }

    LaunchedEffect(modeCfg.temperature) {
        val currentParsed = tempText.toDoubleOrNull()
        if (currentParsed == null || currentParsed != modeCfg.temperature) {
            tempText = modeCfg.temperature.toString()
        }
    }

    val selectedProvider = providers.firstOrNull { it.id == modeCfg.providerId }

    SurfaceCard {
        SwitchSettingRow(
            title = "启用 ${mode.title} 桥接",
            subtitle = mode.description,
            checked = modeCfg.enabled,
            onCheckedChange = { onChange(modeCfg.copy(enabled = it)) }
        )

        if (voiceOverlayDisabled) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(warningColor().copy(alpha = 0.12f))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                AppText(
                    "设置中的「接管语音浮层」已关闭，当前语音模式不会生效",
                    fontSize = 12,
                    color = warningColor(),
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onEnableVoiceOverlay) {
                    AppText("开启", fontSize = 12, fontWeight = FontWeight.SemiBold, color = warningColor())
                }
            }
        }

        AppDivider()

        ClickableSettingRow(
            title = "提供商",
            subtitle = selectedProvider?.let { "${it.name} (${it.protocol.displayName})" } ?: "点击选择提供商",
            trailingText = if (selectedProvider != null) "更换" else "选择",
            onClick = { showProviderPicker = true }
        )

        ClickableSettingRow(
            title = "模型",
            subtitle = modeCfg.model.ifBlank { "未选择模型" },
            trailingText = "选择 / 输入",
            onClick = { showModelPicker = true }
        )

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            AppText("思考强度", fontSize = 13, color = secondaryTextColor())
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ThinkingLevel.entries.forEach { level ->
                    SelectableChip(
                        label = level.displayName,
                        selected = modeCfg.thinking == level,
                        onClick = { onChange(modeCfg.copy(thinking = level)) }
                    )
                }
            }
        }

        AppTextField(
            value = tempText,
            onValueChange = { raw ->
                tempText = raw
                raw.toDoubleOrNull()?.let { parsed ->
                    val clamped = parsed.coerceIn(
                        BridgeModeConfig.MIN_TEMPERATURE,
                        BridgeModeConfig.MAX_TEMPERATURE
                    )
                    if (clamped != modeCfg.temperature) {
                        onChange(modeCfg.copy(temperature = clamped))
                    }
                }
            },
            label = "Temperature (0.0 ~ 2.0)",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
        )

        TonalButton(
            text = if (isTesting) "测试中..." else "连通性测试",
            onClick = onTest,
            enabled = !isTesting,
            modifier = Modifier.fillMaxWidth()
        )

        if (testResult != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatusBadge(
                    text = if (testResult.success) "${testResult.latencyMs}ms" else "失败",
                    tint = if (testResult.success) successColor() else errorColor()
                )
                AppText(
                    text = testResult.message,
                    fontSize = 12,
                    color = if (testResult.success) successColor() else errorColor(),
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    if (showProviderPicker) {
        AppDialog(
            title = "选择 ${mode.title} 提供商",
            onDismiss = { showProviderPicker = false }
        ) {
            if (providers.isEmpty()) {
                AppText("暂无可用提供商，请先在「提供商」页面添加。", fontSize = 13, color = secondaryTextColor())
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    providers.forEach { p ->
                        val isSelected = p.id == modeCfg.providerId
                        ClickableSettingRow(
                            title = p.name,
                            subtitle = "${p.protocol.displayName} · ${p.models.size} 个模型",
                            trailingText = if (isSelected) "当前" else "选择",
                            onClick = {
                                val nextModel = if (modeCfg.model in p.models) {
                                    modeCfg.model
                                } else {
                                    p.primaryModelOrEmpty()
                                }
                                onChange(modeCfg.copy(providerId = p.id, model = nextModel))
                                showProviderPicker = false
                            }
                        )
                    }
                }
            }
        }
    }

    if (showModelPicker) {
        var customModel by remember { mutableStateOf(modeCfg.model) }
        var searchQuery by remember { mutableStateOf("") }
        val models = selectedProvider?.models.orEmpty()
        val filteredModels = remember(models, searchQuery) {
            val q = searchQuery.trim()
            if (q.isEmpty()) models else models.filter { it.contains(q, ignoreCase = true) }
        }
        AppDialog(
            title = "选择或输入模型 ID",
            onDismiss = { showModelPicker = false },
            confirmText = "使用输入 ID",
            onConfirm = {
                onChange(modeCfg.copy(model = customModel.trim()))
                showModelPicker = false
            }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AppTextField(
                    value = customModel,
                    onValueChange = { customModel = it },
                    label = "手动输入模型 ID"
                )
                if (models.size > 6) {
                    AppTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        label = "搜索模型 (${filteredModels.size}/${models.size})"
                    )
                }
                if (filteredModels.isNotEmpty()) {
                    AppText("从提供商模型列表快速选择：", fontSize = 12, color = secondaryTextColor())
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        filteredModels.forEach { m ->
                            SelectableChip(
                                label = m,
                                selected = m == customModel.trim(),
                                onClick = {
                                    onChange(modeCfg.copy(model = m))
                                    showModelPicker = false
                                }
                            )
                        }
                    }
                } else if (models.isNotEmpty()) {
                    AppText("未找到匹配的模型", fontSize = 12, color = secondaryTextColor())
                } else {
                    AppText(
                        "当前提供商暂无预设模型，可直接手动输入模型 ID 或前往「提供商」页获取模型列表。",
                        fontSize = 12,
                        color = accentColor()
                    )
                }
            }
        }
    }
}
