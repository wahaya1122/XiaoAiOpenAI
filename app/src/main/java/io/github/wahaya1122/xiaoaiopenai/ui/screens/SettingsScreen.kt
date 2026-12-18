package io.github.wahaya1122.xiaoaiopenai.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.wahaya1122.xiaoaiopenai.BuildConfig
import io.github.wahaya1122.xiaoaiopenai.data.ConfigKeys
import io.github.wahaya1122.xiaoaiopenai.domain.ModuleConfig
import io.github.wahaya1122.xiaoaiopenai.domain.ThemeMode
import io.github.wahaya1122.xiaoaiopenai.ui.components.AppText
import io.github.wahaya1122.xiaoaiopenai.ui.components.ClickableSettingRow
import io.github.wahaya1122.xiaoaiopenai.ui.components.SectionHeader
import io.github.wahaya1122.xiaoaiopenai.ui.components.SelectableChip
import io.github.wahaya1122.xiaoaiopenai.ui.components.SurfaceCard
import io.github.wahaya1122.xiaoaiopenai.ui.components.SwitchSettingRow
import io.github.wahaya1122.xiaoaiopenai.ui.components.secondaryTextColor

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    contentPadding: PaddingValues,
    cfg: ModuleConfig,
    onUpdateConfig: (ModuleConfig) -> Unit
) {
    val context = LocalContext.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = contentPadding.calculateTopPadding() + 12.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader("主题设置")
            SurfaceCard(modifier = Modifier.padding(top = 6.dp)) {
                AppText("深浅色主题", fontSize = 14, fontWeight = FontWeight.Medium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ThemeMode.entries.forEach { mode ->
                        SelectableChip(
                            label = mode.displayName,
                            selected = cfg.themeMode == mode,
                            onClick = { onUpdateConfig(cfg.copy(themeMode = mode)) }
                        )
                    }
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    HorizontalDivider()
                    SwitchSettingRow(
                        title = "动态取色 (Monet)",
                        subtitle = "跟随系统壁纸自动生成 Material 3 主题配色",
                        checked = cfg.dynamicColor,
                        onCheckedChange = { onUpdateConfig(cfg.copy(dynamicColor = it)) }
                    )
                }
            }
        }

        item {
            SectionHeader("模块与引擎设置")
            SurfaceCard(modifier = Modifier.padding(top = 6.dp)) {
                SwitchSettingRow(
                    title = "启用第三方 API 接管",
                    subtitle = "关闭后所有模式均直接透传给小米官方模型",
                    checked = cfg.enabled,
                    onCheckedChange = { onUpdateConfig(cfg.copy(enabled = it)) }
                )
                HorizontalDivider()
                SwitchSettingRow(
                    title = "接管语音浮层与长按电源键",
                    subtitle = "由主引擎拾音并交由「语音」模式桥接的第三方模型回答",
                    checked = cfg.hookVoiceOverlay,
                    onCheckedChange = { onUpdateConfig(cfg.copy(hookVoiceOverlay = it)) }
                )
                HorizontalDivider()
                SwitchSettingRow(
                    title = "Anthropic 思考时强制 temperature = 1.0",
                    subtitle = "官方 Claude 扩展思考要求为 1.0；部分兼容中转可关闭以保留自定义温度",
                    checked = cfg.anthropicForceTempOne,
                    onCheckedChange = { onUpdateConfig(cfg.copy(anthropicForceTempOne = it)) }
                )
                HorizontalDivider()
                SwitchSettingRow(
                    title = "记录模块运行日志",
                    subtitle = "开启后将运行与请求诊断日志输出至 LSPosed 框架日志",
                    checked = cfg.loggingEnabled,
                    onCheckedChange = { onUpdateConfig(cfg.copy(loggingEnabled = it)) }
                )
                HorizontalDivider()
                SwitchSettingRow(
                    title = "调试 Toast 提示",
                    subtitle = "命中第三方模型或触发异常时显示悬浮提示",
                    checked = cfg.debugToast,
                    onCheckedChange = { onUpdateConfig(cfg.copy(debugToast = it)) }
                )
            }
        }

        item {
            SectionHeader("关于")
            SurfaceCard(modifier = Modifier.padding(top = 6.dp)) {
                ClickableSettingRow(
                    title = "XiaoAiOpenAI",
                    subtitle = "版本 v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · 纯 DexKit + 缓存架构",
                    icon = Icons.Default.Info,
                    onClick = {}
                )
                HorizontalDivider()
                ClickableSettingRow(
                    title = "源代码仓库",
                    subtitle = ConfigKeys.SOURCE_REPO_URL,
                    icon = Icons.Default.Code,
                    trailingText = "打开",
                    onClick = {
                        runCatching {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(ConfigKeys.SOURCE_REPO_URL))
                            context.startActivity(intent)
                        }
                    }
                )
                AppText(
                    "界面采用 Material 3 设计；超级小爱 Hook 定位完全基于 DexKit 运行时特征检索与本地缓存，无硬编码混淆路径。",
                    fontSize = 12,
                    color = secondaryTextColor()
                )
            }
        }
    }
}
