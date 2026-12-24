package io.github.wahaya1122.xiaoaiopenai.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.wahaya1122.xiaoaiopenai.BuildConfig
import io.github.wahaya1122.xiaoaiopenai.data.ConfigKeys
import io.github.wahaya1122.xiaoaiopenai.data.ConfigRepository
import io.github.wahaya1122.xiaoaiopenai.domain.ModuleConfig
import io.github.wahaya1122.xiaoaiopenai.domain.ThemeMode
import io.github.wahaya1122.xiaoaiopenai.domain.UiStyle
import io.github.wahaya1122.xiaoaiopenai.ui.components.AppDivider
import io.github.wahaya1122.xiaoaiopenai.ui.components.AppText
import io.github.wahaya1122.xiaoaiopenai.ui.components.ClickableSettingRow
import io.github.wahaya1122.xiaoaiopenai.ui.components.PreferenceGroupCard
import io.github.wahaya1122.xiaoaiopenai.ui.components.SectionHeader
import io.github.wahaya1122.xiaoaiopenai.ui.components.SelectableChip
import io.github.wahaya1122.xiaoaiopenai.ui.components.SurfaceCard
import io.github.wahaya1122.xiaoaiopenai.ui.components.SwitchSettingRow
import io.github.wahaya1122.xiaoaiopenai.ui.components.accentColor
import io.github.wahaya1122.xiaoaiopenai.ui.components.accentContainerColor
import io.github.wahaya1122.xiaoaiopenai.ui.components.secondaryTextColor
import io.github.wahaya1122.xiaoaiopenai.ui.components.subtleContainerColor
import top.yukonga.miuix.kmp.blur.isRuntimeShaderSupported
import java.io.BufferedReader
import java.io.InputStreamReader

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues,
    cfg: ModuleConfig,
    onUpdateConfig: (ModuleConfig) -> Unit
) {
    val context = LocalContext.current

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val json = ConfigRepository.exportToJson(cfg)
            context.contentResolver.openOutputStream(uri)?.use { os ->
                os.write(json.toByteArray(Charsets.UTF_8))
            } ?: error("无法打开输出流")
        }.onSuccess {
            Toast.makeText(context, "配置已导出（已自动排除本机 IPC Token）", Toast.LENGTH_SHORT).show()
        }.onFailure { err ->
            Toast.makeText(context, "导出失败：${err.message}", Toast.LENGTH_LONG).show()
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val raw = context.contentResolver.openInputStream(uri)?.use { input ->
                BufferedReader(InputStreamReader(input, Charsets.UTF_8)).readText()
            } ?: error("无法读取文件")
            val imported = ConfigRepository.importFromJson(raw, cfg)
                ?: error("配置文件格式无效")
            onUpdateConfig(imported)
        }.onSuccess {
            Toast.makeText(context, "配置已导入并立即生效", Toast.LENGTH_SHORT).show()
        }.onFailure { err ->
            Toast.makeText(context, "导入失败：${err.message}", Toast.LENGTH_LONG).show()
        }
    }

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
            SectionHeader("界面风格")
            SurfaceCard {
                AppText(
                    "实时切换 Miuix (HyperOS) 与 Material 3 原生视觉风格，无需重启应用",
                    fontSize = 12,
                    color = secondaryTextColor()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    UiStyle.entries.forEach { style ->
                        UiStylePreviewCard(
                            style = style,
                            selected = cfg.uiStyle == style,
                            onClick = { onUpdateConfig(cfg.copy(uiStyle = style)) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                AnimatedVisibility(visible = cfg.uiStyle == UiStyle.MIUIX) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppDivider()
                        SwitchSettingRow(
                            title = "悬浮导航栏",
                            subtitle = "将底部导航栏切换为居中悬浮胶囊样式",
                            checked = cfg.miuixFloatingNavBar,
                            onCheckedChange = { onUpdateConfig(cfg.copy(miuixFloatingNavBar = it)) }
                        )
                        AppDivider()
                        SwitchSettingRow(
                            title = "液态玻璃效果",
                            subtitle = if (isRuntimeShaderSupported()) {
                                "为顶栏与导航栏启用实时折射、毛玻璃与高光质感（悬浮栏支持液态滑块）"
                            } else {
                                "当前系统低于 Android 13，将自动使用轻量半透明毛玻璃样式"
                            },
                            checked = cfg.miuixLiquidGlass,
                            onCheckedChange = { onUpdateConfig(cfg.copy(miuixLiquidGlass = it)) }
                        )
                    }
                }
            }
        }

        item {
            SectionHeader("主题设置")
            SurfaceCard {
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
                    AppDivider()
                    SwitchSettingRow(
                        title = "动态取色 (Monet)",
                        subtitle = "跟随系统壁纸自动生成配色（Miuix 与 Material 3 均支持）",
                        checked = cfg.dynamicColor,
                        onCheckedChange = { onUpdateConfig(cfg.copy(dynamicColor = it)) }
                    )
                }
            }
        }

        item {
            SectionHeader("配置备份与恢复")
            PreferenceGroupCard {
                ClickableSettingRow(
                    title = "导出配置为 JSON",
                    subtitle = "保存提供商、模式配置与外观设置（不包含本机 IPC Token）",
                    icon = Icons.Default.Upload,
                    trailingText = "导出",
                    inPreferenceGroup = true,
                    onClick = {
                        exportLauncher.launch("xiaoai-openai-config-v${BuildConfig.VERSION_NAME}.json")
                    }
                )
                AppDivider(modifier = Modifier.padding(horizontal = 16.dp))
                ClickableSettingRow(
                    title = "从 JSON 导入配置",
                    subtitle = "恢复此前导出的配置并保留本机 IPC 身份令牌",
                    icon = Icons.Default.Download,
                    trailingText = "导入",
                    inPreferenceGroup = true,
                    onClick = {
                        importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                    }
                )
            }
        }

        item {
            SectionHeader("模块与引擎设置")
            PreferenceGroupCard {
                SwitchSettingRow(
                    title = "启用第三方 API 接管",
                    subtitle = "关闭后所有模式均直接透传给小米官方模型",
                    checked = cfg.enabled,
                    inPreferenceGroup = true,
                    onCheckedChange = { onUpdateConfig(cfg.copy(enabled = it)) }
                )
                AppDivider(modifier = Modifier.padding(horizontal = 16.dp))
                SwitchSettingRow(
                    title = "接管语音浮层与长按电源键",
                    subtitle = "由主引擎拾音并交由「语音」模式桥接的第三方模型回答",
                    checked = cfg.hookVoiceOverlay,
                    inPreferenceGroup = true,
                    onCheckedChange = { onUpdateConfig(cfg.copy(hookVoiceOverlay = it)) }
                )
                AppDivider(modifier = Modifier.padding(horizontal = 16.dp))
                SwitchSettingRow(
                    title = "Anthropic 思考时强制 temperature = 1.0",
                    subtitle = "官方 Claude 扩展思考要求为 1.0；部分兼容中转可关闭以保留自定义温度",
                    checked = cfg.anthropicForceTempOne,
                    inPreferenceGroup = true,
                    onCheckedChange = { onUpdateConfig(cfg.copy(anthropicForceTempOne = it)) }
                )
                AppDivider(modifier = Modifier.padding(horizontal = 16.dp))
                SwitchSettingRow(
                    title = "记录模块运行日志",
                    subtitle = "开启后将运行与请求诊断日志输出至 LSPosed 框架日志",
                    checked = cfg.loggingEnabled,
                    inPreferenceGroup = true,
                    onCheckedChange = { onUpdateConfig(cfg.copy(loggingEnabled = it)) }
                )
                AppDivider(modifier = Modifier.padding(horizontal = 16.dp))
                SwitchSettingRow(
                    title = "调试 Toast 提示",
                    subtitle = "命中第三方模型或触发异常时显示悬浮提示",
                    checked = cfg.debugToast,
                    inPreferenceGroup = true,
                    onCheckedChange = { onUpdateConfig(cfg.copy(debugToast = it)) }
                )
            }
        }

        item {
            SectionHeader("关于")
            PreferenceGroupCard {
                ClickableSettingRow(
                    title = "XiaoAiOpenAI",
                    subtitle = "版本 v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · 纯 DexKit + 缓存架构",
                    icon = Icons.Default.Info,
                    inPreferenceGroup = true,
                    onClick = {}
                )
                AppDivider(modifier = Modifier.padding(horizontal = 16.dp))
                ClickableSettingRow(
                    title = "源代码仓库",
                    subtitle = ConfigKeys.SOURCE_REPO_URL,
                    icon = Icons.Default.Code,
                    trailingText = "打开",
                    inPreferenceGroup = true,
                    onClick = {
                        runCatching {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(ConfigKeys.SOURCE_REPO_URL))
                            context.startActivity(intent)
                        }
                    }
                )
                AppText(
                    "已验证兼容超级小爱 8.2.90.11316；支持 Miuix (HyperOS) 与 Material 3 双风格无缝切换，Hook 定位完全基于 DexKit 运行时特征检索。",
                    fontSize = 12,
                    color = secondaryTextColor(),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                )
            }
        }
    }
}

@Composable
private fun UiStylePreviewCard(
    style: UiStyle,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg = if (selected) accentContainerColor() else subtleContainerColor()
    val borderCol = if (selected) accentColor() else Color.Transparent
    val shape = RoundedCornerShape(16.dp)

    Column(
        modifier = modifier
            .clip(shape)
            .background(bg)
            .border(width = if (selected) 2.dp else 1.dp, color = borderCol, shape = shape)
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Minimal visual preview representing Miuix vs Material 3 geometry
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(if (style == UiStyle.MIUIX) 10.dp else 14.dp))
                .background(Color.White.copy(alpha = 0.2f))
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(if (style == UiStyle.MIUIX) 46.dp else 38.dp)
                    .height(if (style == UiStyle.MIUIX) 8.dp else 6.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(accentColor().copy(alpha = 0.75f))
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(10.dp)
                        .clip(RoundedCornerShape(if (style == UiStyle.MIUIX) 5.dp else 999.dp))
                        .background(secondaryTextColor().copy(alpha = 0.25f))
                )
                Spacer(Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .size(if (style == UiStyle.MIUIX) 10.dp else 12.dp)
                        .clip(CircleShape)
                        .background(accentColor().copy(alpha = 0.85f))
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(14.dp)
                    .clip(RoundedCornerShape(if (style == UiStyle.MIUIX) 6.dp else 10.dp))
                    .background(secondaryTextColor().copy(alpha = 0.16f))
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                AppText(style.displayName, fontSize = 14, fontWeight = FontWeight.SemiBold)
                AppText(style.subtitle, fontSize = 10, color = secondaryTextColor(), maxLines = 2)
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = accentColor(),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
