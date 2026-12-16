package io.github.wahaya1122.xiaoaiopenai.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.wahaya1122.xiaoaiopenai.config.BridgeModeConfig
import io.github.wahaya1122.xiaoaiopenai.config.ConfigKeys
import io.github.wahaya1122.xiaoaiopenai.config.ModuleConfig
import io.github.wahaya1122.xiaoaiopenai.config.ProviderConfig
import io.github.wahaya1122.xiaoaiopenai.net.ApiTester
import io.github.wahaya1122.xiaoaiopenai.net.TestResult
import io.github.wahaya1122.xiaoaiopenai.ui.components.AdaptiveCard
import io.github.wahaya1122.xiaoaiopenai.ui.components.AdaptiveChip
import io.github.wahaya1122.xiaoaiopenai.ui.components.AdaptiveDialog
import io.github.wahaya1122.xiaoaiopenai.ui.components.AdaptiveOutlinedButton
import io.github.wahaya1122.xiaoaiopenai.ui.components.AdaptivePrimaryButton
import io.github.wahaya1122.xiaoaiopenai.ui.components.AdaptiveText
import io.github.wahaya1122.xiaoaiopenai.ui.components.AdaptiveTextField
import io.github.wahaya1122.xiaoaiopenai.ui.components.AdaptiveTonalButton
import io.github.wahaya1122.xiaoaiopenai.ui.components.ClickableSettingRow
import io.github.wahaya1122.xiaoaiopenai.ui.components.SectionHeader
import io.github.wahaya1122.xiaoaiopenai.ui.components.SwitchSettingRow
import io.github.wahaya1122.xiaoaiopenai.ui.components.accentColor
import io.github.wahaya1122.xiaoaiopenai.ui.components.errorColor
import io.github.wahaya1122.xiaoaiopenai.ui.components.secondaryTextColor
import io.github.wahaya1122.xiaoaiopenai.ui.components.successColor
import kotlinx.coroutines.launch

@Composable
fun BridgeScreen(
    contentPadding: PaddingValues,
    cfg: ModuleConfig,
    onUpdateConfig: (ModuleConfig) -> Unit,
    onNavigateToProviders: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val testingMap = remember { mutableStateMapOf<String, Boolean>() }
    val testResultMap = remember { mutableStateMapOf<String, TestResult>() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = contentPadding.calculateTopPadding() + 12.dp,
            bottom = contentPadding.calculateBottomPadding() + 20.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            AdaptiveCard {
                SwitchSettingRow(
                    title = "启用第三方模型桥接",
                    subtitle = "关闭后所有模式均直连官方超级小爱",
                    checked = cfg.enabled,
                    onCheckedChange = { onUpdateConfig(cfg.copy(enabled = it)) }
                )
            }
        }

        item {
            AdaptiveCard {
                SwitchSettingRow(
                    title = "全局提示词替换",
                    subtitle = "开启后将使用下方自定义系统提示词替换所有已桥接模式的默认系统提示词",
                    checked = cfg.promptReplaceEnabled,
                    onCheckedChange = { onUpdateConfig(cfg.copy(promptReplaceEnabled = it)) }
                )
                if (cfg.promptReplaceEnabled) {
                    AdaptiveTextField(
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
                AdaptiveCard {
                    AdaptiveText("尚未配置 API 提供商", fontSize = 15, fontWeight = FontWeight.SemiBold)
                    AdaptiveText(
                        "请先在「提供商」页面添加 OpenAI / Anthropic 等 API 提供商与模型，再回到此处为各个模式分配模型。",
                        fontSize = 13,
                        color = secondaryTextColor()
                    )
                    AdaptivePrimaryButton(
                        text = "前往添加提供商",
                        onClick = onNavigateToProviders,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        val modes = listOf(
            Triple(ConfigKeys.MODE_VOICE, "语音模式", "长按电源键或语音浮层唤醒时使用") to cfg.voice,
            Triple(ConfigKeys.MODE_AUTO, "自动模式", "超级小爱处于「自动」模式时使用") to cfg.auto,
            Triple(ConfigKeys.MODE_QUICK, "快速模式", "超级小爱处于「快速」模式时使用") to cfg.quick,
            Triple(ConfigKeys.MODE_EXPERT, "专家模式", "超级小爱处于「专家」模式时使用") to cfg.expert
        )

        modes.forEach { (meta, modeCfg) ->
            val (key, title, desc) = meta
            item(key = key) {
                SectionHeader(title)
                BridgeModeCard(
                    title = title,
                    description = desc,
                    providers = cfg.providers,
                    modeCfg = modeCfg,
                    isTesting = testingMap[key] == true,
                    testResult = testResultMap[key],
                    onChange = { updated ->
                        val next = when (key) {
                            ConfigKeys.MODE_VOICE -> cfg.copy(voice = updated)
                            ConfigKeys.MODE_AUTO -> cfg.copy(auto = updated)
                            ConfigKeys.MODE_QUICK -> cfg.copy(quick = updated)
                            else -> cfg.copy(expert = updated)
                        }
                        onUpdateConfig(next)
                    },
                    onTest = {
                        val provider = cfg.findProvider(modeCfg.providerId)
                        testingMap[key] = true
                        scope.launch {
                            val res = ApiTester.testBridgeMode(
                                provider = provider,
                                modeCfg = modeCfg,
                                anthropicForceTempOne = cfg.anthropicForceTempOne
                            )
                            testResultMap[key] = res
                            testingMap[key] = false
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
    title: String,
    description: String,
    providers: List<ProviderConfig>,
    modeCfg: BridgeModeConfig,
    isTesting: Boolean,
    testResult: TestResult?,
    onChange: (BridgeModeConfig) -> Unit,
    onTest: () -> Unit
) {
    var showProviderPicker by remember { mutableStateOf(false) }
    var showModelPicker by remember { mutableStateOf(false) }
    var tempText by remember(modeCfg.temperature) { mutableStateOf(modeCfg.temperature.toString()) }

    val selectedProvider = providers.firstOrNull { it.id == modeCfg.providerId }

    AdaptiveCard {
        SwitchSettingRow(
            title = "启用 $title 桥接",
            subtitle = description,
            checked = modeCfg.enabled,
            onCheckedChange = { onChange(modeCfg.copy(enabled = it)) }
        )

        HorizontalDivider()

        ClickableSettingRow(
            title = "提供商",
            subtitle = selectedProvider?.let { "${it.name} (${it.protocol})" } ?: "点击选择提供商",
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
            AdaptiveText("思考强度", fontSize = 13, color = secondaryTextColor())
            val efforts = listOf(
                ConfigKeys.THINKING_OFF to "关闭",
                ConfigKeys.THINKING_LOW to "低",
                ConfigKeys.THINKING_MEDIUM to "中",
                ConfigKeys.THINKING_HIGH to "高"
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                efforts.forEach { (value, label) ->
                    AdaptiveChip(
                        label = label,
                        selected = modeCfg.thinking == value,
                        onClick = { onChange(modeCfg.copy(thinking = value)) }
                    )
                }
            }
        }

        AdaptiveTextField(
            value = tempText,
            onValueChange = { raw ->
                tempText = raw
                raw.toDoubleOrNull()?.let { parsed ->
                    onChange(modeCfg.copy(temperature = parsed.coerceIn(0.0, 2.0)))
                }
            },
            label = "Temperature (0.0 ~ 2.0)",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AdaptiveTonalButton(
                text = if (isTesting) "测试中..." else "连通性测试",
                onClick = onTest,
                enabled = !isTesting,
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (testResult != null) {
            AdaptiveText(
                text = testResult.message,
                fontSize = 12,
                color = if (testResult.success) successColor() else errorColor()
            )
        }
    }

    if (showProviderPicker) {
        AdaptiveDialog(
            title = "选择 $title 提供商",
            onDismiss = { showProviderPicker = false }
        ) {
            if (providers.isEmpty()) {
                AdaptiveText("暂无可用提供商，请先在「提供商」页面添加。", fontSize = 13, color = secondaryTextColor())
            } else {
                providers.forEach { p ->
                    val isSelected = p.id == modeCfg.providerId
                    ClickableSettingRow(
                        title = p.name,
                        subtitle = "${p.protocol} · ${p.models.size} 个模型",
                        trailingText = if (isSelected) "当前" else "选择",
                        onClick = {
                            val nextModel = if (modeCfg.model in p.models) {
                                modeCfg.model
                            } else {
                                p.models.firstOrNull().orEmpty()
                            }
                            onChange(modeCfg.copy(providerId = p.id, model = nextModel))
                            showProviderPicker = false
                        }
                    )
                }
            }
        }
    }

    if (showModelPicker) {
        var customModel by remember { mutableStateOf(modeCfg.model) }
        AdaptiveDialog(
            title = "选择或输入模型 ID",
            onDismiss = { showModelPicker = false },
            confirmText = "使用输入 ID",
            onConfirm = {
                onChange(modeCfg.copy(model = customModel.trim()))
                showModelPicker = false
            }
        ) {
            AdaptiveTextField(
                value = customModel,
                onValueChange = { customModel = it },
                label = "手动输入模型 ID"
            )
            val models = selectedProvider?.models.orEmpty()
            if (models.isNotEmpty()) {
                AdaptiveText("从提供商模型列表快速选择：", fontSize = 12, color = secondaryTextColor())
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    models.forEach { m ->
                        AdaptiveChip(
                            label = m,
                            selected = m == customModel.trim(),
                            onClick = {
                                onChange(modeCfg.copy(model = m))
                                showModelPicker = false
                            }
                        )
                    }
                }
            } else {
                AdaptiveText(
                    "当前提供商暂无预设模型，可直接手动输入模型 ID 或前往「提供商」页获取模型列表。",
                    fontSize = 12,
                    color = accentColor()
                )
            }
        }
    }
}
