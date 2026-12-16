package io.github.wahaya1122.xiaoaiopenai.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.wahaya1122.xiaoaiopenai.R
import io.github.wahaya1122.xiaoaiopenai.config.ConfigKeys
import io.github.wahaya1122.xiaoaiopenai.ui.ModeDraft
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun GlobalSettingsCard(
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    loggingEnabled: Boolean,
    onLoggingChange: (Boolean) -> Unit,
    hookVoiceOverlay: Boolean,
    onHookVoiceOverlayChange: (Boolean) -> Unit,
    anthropicForceTempOne: Boolean,
    onAnthropicForceTempOneChange: (Boolean) -> Unit,
    debugToast: Boolean,
    onDebugToastChange: (Boolean) -> Unit
) {
    SmallTitle(stringResource(R.string.section_global))
    Card(modifier = Modifier.fillMaxWidth()) {
        Column {
            SwitchPreference(
                title = stringResource(R.string.switch_enable_module),
                summary = stringResource(R.string.switch_enable_module_desc),
                checked = enabled,
                onCheckedChange = onEnabledChange
            )
            SwitchPreference(
                title = stringResource(R.string.switch_voice_overlay),
                summary = stringResource(R.string.switch_voice_overlay_desc),
                checked = hookVoiceOverlay,
                onCheckedChange = onHookVoiceOverlayChange
            )
            SwitchPreference(
                title = stringResource(R.string.switch_anthropic_temp),
                summary = stringResource(R.string.switch_anthropic_temp_desc),
                checked = anthropicForceTempOne,
                onCheckedChange = onAnthropicForceTempOneChange
            )
            SwitchPreference(
                title = stringResource(R.string.switch_logging),
                summary = "记录模式路由、协议分发、思考参数与异常信息",
                checked = loggingEnabled,
                onCheckedChange = onLoggingChange
            )
            SwitchPreference(
                title = stringResource(R.string.switch_debug_toast),
                summary = "每次发起对话时弹出当前命中的模式与模型",
                checked = debugToast,
                onCheckedChange = onDebugToastChange
            )
        }
    }
}

@Composable
fun SystemPromptCard(
    systemPromptMode: String,
    onModeChange: (String) -> Unit,
    systemPrompt: String,
    onPromptChange: (String) -> Unit
) {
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
                    onModeChange(ConfigKeys.PROMPT_KEEP)
                }
                OptionChip("追加到末尾", systemPromptMode == ConfigKeys.PROMPT_APPEND, Modifier.weight(1f)) {
                    onModeChange(ConfigKeys.PROMPT_APPEND)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OptionChip("前置到开头", systemPromptMode == ConfigKeys.PROMPT_PREPEND, Modifier.weight(1f)) {
                    onModeChange(ConfigKeys.PROMPT_PREPEND)
                }
                OptionChip("完全替换", systemPromptMode == ConfigKeys.PROMPT_REPLACE, Modifier.weight(1f)) {
                    onModeChange(ConfigKeys.PROMPT_REPLACE)
                }
            }
            if (systemPromptMode != ConfigKeys.PROMPT_KEEP) {
                TextField(
                    value = systemPrompt,
                    onValueChange = onPromptChange,
                    label = "系统提示词内容",
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
fun ModeConfigCard(
    selectedTab: String,
    onSelectTab: (String) -> Unit,
    autoStrategy: String,
    onAutoStrategyChange: (String) -> Unit,
    voiceStrategy: String,
    onVoiceStrategyChange: (String) -> Unit,
    activeDraft: ModeDraft?,
    onUpdateDraft: (ModeDraft) -> Unit,
    isTesting: Boolean,
    testResultText: String?,
    onTestConnection: (ModeDraft) -> Unit,
    onSaveAll: () -> Unit
) {
    var apiKeyVisible by remember(selectedTab) { mutableStateOf(false) }

    SmallTitle(stringResource(R.string.section_mode_config))
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OptionChip("自动", selectedTab == "AUTO", Modifier.weight(1f)) { onSelectTab("AUTO") }
                OptionChip("专家", selectedTab == "EXPERT", Modifier.weight(1f)) { onSelectTab("EXPERT") }
                OptionChip("快速", selectedTab == "QUICK", Modifier.weight(1f)) { onSelectTab("QUICK") }
                OptionChip("语音", selectedTab == "VOICE", Modifier.weight(1f)) { onSelectTab("VOICE") }
            }

            if (selectedTab == "VOICE") {
                Text("长按电源键 / 语音浮层策略", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OptionChip("跟随当前模式", voiceStrategy == ConfigKeys.VOICE_FOLLOW_CURRENT, Modifier.weight(1f)) {
                        onVoiceStrategyChange(ConfigKeys.VOICE_FOLLOW_CURRENT)
                    }
                    OptionChip("使用官方模型", voiceStrategy == ConfigKeys.AUTO_OFFICIAL, Modifier.weight(1f)) {
                        onVoiceStrategyChange(ConfigKeys.AUTO_OFFICIAL)
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OptionChip("跟随快速模式", voiceStrategy == ConfigKeys.AUTO_FOLLOW_QUICK, Modifier.weight(1f)) {
                        onVoiceStrategyChange(ConfigKeys.AUTO_FOLLOW_QUICK)
                    }
                    OptionChip("跟随专家模式", voiceStrategy == ConfigKeys.AUTO_FOLLOW_EXPERT, Modifier.weight(1f)) {
                        onVoiceStrategyChange(ConfigKeys.AUTO_FOLLOW_EXPERT)
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OptionChip("独立自定义语音模型", voiceStrategy == ConfigKeys.AUTO_CUSTOM, Modifier.weight(1f)) {
                        onVoiceStrategyChange(ConfigKeys.AUTO_CUSTOM)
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
                        onAutoStrategyChange(ConfigKeys.AUTO_OFFICIAL)
                    }
                    OptionChip("跟随快速模式", autoStrategy == ConfigKeys.AUTO_FOLLOW_QUICK, Modifier.weight(1f)) {
                        onAutoStrategyChange(ConfigKeys.AUTO_FOLLOW_QUICK)
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OptionChip("跟随专家模式", autoStrategy == ConfigKeys.AUTO_FOLLOW_EXPERT, Modifier.weight(1f)) {
                        onAutoStrategyChange(ConfigKeys.AUTO_FOLLOW_EXPERT)
                    }
                    OptionChip("独立自定义", autoStrategy == ConfigKeys.AUTO_CUSTOM, Modifier.weight(1f)) {
                        onAutoStrategyChange(ConfigKeys.AUTO_CUSTOM)
                    }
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
                    onCheckedChange = { onUpdateDraft(activeDraft.copy(enabled = it)) }
                )

                Text("API 协议（内置兼容引擎）", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OptionChip("OpenAI", activeDraft.provider == ConfigKeys.PROVIDER_OPENAI, Modifier.weight(1f)) {
                        val newUrl = if (activeDraft.baseUrl == ConfigKeys.DEFAULT_ANTHROPIC_URL) ConfigKeys.DEFAULT_OPENAI_URL else activeDraft.baseUrl
                        onUpdateDraft(activeDraft.copy(provider = ConfigKeys.PROVIDER_OPENAI, baseUrl = newUrl))
                    }
                    OptionChip("Responses", activeDraft.provider == ConfigKeys.PROVIDER_OPENAI_RESPONSES, Modifier.weight(1f)) {
                        val newUrl = if (activeDraft.baseUrl == ConfigKeys.DEFAULT_ANTHROPIC_URL) ConfigKeys.DEFAULT_OPENAI_URL else activeDraft.baseUrl
                        onUpdateDraft(activeDraft.copy(provider = ConfigKeys.PROVIDER_OPENAI_RESPONSES, baseUrl = newUrl))
                    }
                    OptionChip("Anthropic", activeDraft.provider == ConfigKeys.PROVIDER_ANTHROPIC, Modifier.weight(1f)) {
                        val newUrl = if (activeDraft.baseUrl == ConfigKeys.DEFAULT_OPENAI_URL) ConfigKeys.DEFAULT_ANTHROPIC_URL else activeDraft.baseUrl
                        val newModel = if (activeDraft.model == ConfigKeys.DEFAULT_MODEL) ConfigKeys.DEFAULT_ANTHROPIC_MODEL else activeDraft.model
                        onUpdateDraft(activeDraft.copy(provider = ConfigKeys.PROVIDER_ANTHROPIC, baseUrl = newUrl, model = newModel))
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextField(
                        value = activeDraft.baseUrl,
                        onValueChange = { onUpdateDraft(activeDraft.copy(baseUrl = it)) },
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

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextField(
                        value = activeDraft.apiKey,
                        onValueChange = { onUpdateDraft(activeDraft.copy(apiKey = it)) },
                        label = stringResource(R.string.label_api_key),
                        singleLine = true,
                        visualTransformation = if (apiKeyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        text = stringResource(if (apiKeyVisible) R.string.btn_hide_key else R.string.btn_show_key),
                        onClick = { apiKeyVisible = !apiKeyVisible },
                        modifier = Modifier.width(72.dp)
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextField(
                        value = activeDraft.model,
                        onValueChange = { onUpdateDraft(activeDraft.copy(model = it)) },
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
                        onUpdateDraft(activeDraft.copy(thinking = ConfigKeys.THINKING_OFF))
                    }
                    OptionChip("低", activeDraft.thinking == ConfigKeys.THINKING_LOW, Modifier.weight(1f)) {
                        onUpdateDraft(activeDraft.copy(thinking = ConfigKeys.THINKING_LOW))
                    }
                    OptionChip("中", activeDraft.thinking == ConfigKeys.THINKING_MEDIUM, Modifier.weight(1f)) {
                        onUpdateDraft(activeDraft.copy(thinking = ConfigKeys.THINKING_MEDIUM))
                    }
                    OptionChip("高", activeDraft.thinking == ConfigKeys.THINKING_HIGH, Modifier.weight(1f)) {
                        onUpdateDraft(activeDraft.copy(thinking = ConfigKeys.THINKING_HIGH))
                    }
                }

                TextField(
                    value = activeDraft.temp,
                    onValueChange = { onUpdateDraft(activeDraft.copy(temp = it)) },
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
                        text = stringResource(if (isTesting) R.string.btn_testing else R.string.btn_test_conn),
                        enabled = !isTesting,
                        modifier = Modifier.weight(1f),
                        onClick = { onTestConnection(activeDraft) },
                        colors = ButtonDefaults.textButtonColorsPrimary()
                    )
                    TextButton(
                        text = "保存全部配置",
                        modifier = Modifier.weight(1f),
                        onClick = onSaveAll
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
