package io.github.wahaya1122.xiaoaiopenai.ui.screens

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.wahaya1122.xiaoaiopenai.BuildConfig
import io.github.wahaya1122.xiaoaiopenai.config.BridgeModeConfig
import io.github.wahaya1122.xiaoaiopenai.config.ConfigKeys
import io.github.wahaya1122.xiaoaiopenai.config.ModuleConfig
import io.github.wahaya1122.xiaoaiopenai.hook.HookState
import io.github.wahaya1122.xiaoaiopenai.ui.HostStatusSnapshot
import io.github.wahaya1122.xiaoaiopenai.ui.components.AdaptiveCard
import io.github.wahaya1122.xiaoaiopenai.ui.components.AdaptiveOutlinedButton
import io.github.wahaya1122.xiaoaiopenai.ui.components.AdaptiveText
import io.github.wahaya1122.xiaoaiopenai.ui.components.AdaptiveTonalButton
import io.github.wahaya1122.xiaoaiopenai.ui.components.SectionHeader
import io.github.wahaya1122.xiaoaiopenai.ui.components.accentColor
import io.github.wahaya1122.xiaoaiopenai.ui.components.errorColor
import io.github.wahaya1122.xiaoaiopenai.ui.components.secondaryTextColor
import io.github.wahaya1122.xiaoaiopenai.ui.components.successColor
import io.github.wahaya1122.xiaoaiopenai.ui.theme.LocalIsDarkTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(
    contentPadding: PaddingValues,
    xposedConnected: Boolean,
    usingRemotePrefs: Boolean,
    frameworkInfo: String,
    cfg: ModuleConfig,
    status: HostStatusSnapshot,
    onRefreshStatus: () -> Unit,
    onRescanDexKit: () -> Unit,
    onClearDexKitCache: () -> Unit
) {
    var expandHooks by remember { mutableStateOf(false) }

    val failedCount = status.hooks.count { it.state == HookState.FAILED }
    val okCount = status.hooks.count { it.state != HookState.FAILED }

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
        // 1. KernelSU-style Hero Status Card
        item {
            val isDark = LocalIsDarkTheme.current
            val heroBg = when {
                status.connected && failedCount == 0 ->
                    if (isDark) Color(0xFF153424) else Color(0xFFDDF3E4)
                status.connected && failedCount > 0 ->
                    if (isDark) Color(0xFF3A2B12) else Color(0xFFFFF0D4)
                xposedConnected ->
                    if (isDark) Color(0xFF1D2C3F) else Color(0xFFDCEAFE)
                else ->
                    if (isDark) Color(0xFF3D1D1D) else Color(0xFFFCE3E3)
            }
            val heroIcon = when {
                status.connected && failedCount == 0 -> Icons.Filled.CheckCircle
                status.connected && failedCount > 0 -> Icons.Filled.Warning
                xposedConnected -> Icons.Filled.Info
                else -> Icons.Filled.Error
            }
            val heroTint = when {
                status.connected && failedCount == 0 -> successColor()
                status.connected && failedCount > 0 -> Color(0xFFD97706)
                xposedConnected -> accentColor()
                else -> errorColor()
            }
            val heroTitle = when {
                status.connected && failedCount == 0 -> "模块运行正常"
                status.connected && failedCount > 0 -> "部分 Hook 异常 ($failedCount 项)"
                xposedConnected -> "等待宿主连接"
                else -> "模块未激活"
            }
            val heroSubtitle = when {
                status.connected -> "宿主：${status.hostVersion} · Hook $okCount/${status.hooks.size}"
                xposedConnected -> "LSPosed 已连接，请打开一次超级小爱以同步状态"
                else -> "请在 LSPosed 中勾选「超级小爱」作用域并重启宿主"
            }

            AdaptiveCard(containerColor = heroBg) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(heroTint.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = heroIcon,
                            contentDescription = null,
                            tint = heroTint,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        AdaptiveText(heroTitle, fontSize = 18, fontWeight = FontWeight.Bold)
                        AdaptiveText(heroSubtitle, fontSize = 13, color = secondaryTextColor())
                    }
                }
                HorizontalDivider(color = heroTint.copy(alpha = 0.18f))
                InfoLine("模块版本", "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                InfoLine("Xposed 框架", frameworkInfo)
                InfoLine(
                    "配置通道",
                    if (usingRemotePrefs) "RemotePreferences (已同步)" else "本地回退存储"
                )
                InfoLine("DexKit 与缓存", status.dexKitStatus)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AdaptiveTonalButton(
                        text = "刷新状态",
                        onClick = onRefreshStatus,
                        modifier = Modifier.weight(1f)
                    )
                    AdaptiveTonalButton(
                        text = "手动扫描",
                        onClick = onRescanDexKit,
                        modifier = Modifier.weight(1f)
                    )
                    AdaptiveOutlinedButton(
                        text = "清除缓存",
                        onClick = onClearDexKitCache,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // 2. Bridge Mode Overview
        item {
            SectionHeader("模式桥接概览")
            AdaptiveCard {
                InfoLine(
                    "全局总开关",
                    if (cfg.enabled) "已开启" else "已关闭（全部直连官方）",
                    valueColor = if (cfg.enabled) successColor() else secondaryTextColor()
                )
                ModeOverviewRow("语音模式", cfg, cfg.voice, enabledOverride = cfg.hookVoiceOverlay)
                ModeOverviewRow("自动模式", cfg, cfg.auto)
                ModeOverviewRow("快速模式", cfg, cfg.quick)
                ModeOverviewRow("专家模式", cfg, cfg.expert)
            }
        }

        // 3. Last Request Info
        item {
            SectionHeader("最近一次请求")
            AdaptiveCard {
                val timeStr = if (status.lastRequestTime > 0L) {
                    SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(status.lastRequestTime))
                } else {
                    "-"
                }
                InfoLine("对话模式", status.lastAiMode)
                InfoLine("提供商", status.lastProvider)
                InfoLine("模型", status.lastModel)
                InfoLine("思考强度", status.lastThinking)
                InfoLine("请求时间", timeStr)
            }
        }

        // 4. Hook Health
        if (status.hooks.isNotEmpty()) {
            item {
                SectionHeader("DexKit 定位与 Hook 健康度")
                AdaptiveCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AdaptiveText(
                            "共 ${status.hooks.size} 个挂载点（正常 $okCount · 失败 $failedCount）",
                            fontSize = 13,
                            color = secondaryTextColor()
                        )
                        AdaptiveOutlinedButton(
                            text = if (expandHooks) "收起" else "展开详情",
                            onClick = { expandHooks = !expandHooks }
                        )
                    }
                    if (expandHooks) {
                        status.hooks.forEach { item ->
                            val stColor = when (item.state) {
                                HookState.OK -> successColor()
                                HookState.FALLBACK -> accentColor()
                                HookState.FAILED -> errorColor()
                                HookState.PENDING -> secondaryTextColor()
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    )
                                    .padding(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    AdaptiveText(item.title, fontSize = 13, fontWeight = FontWeight.SemiBold)
                                    AdaptiveText(item.state.name, fontSize = 12, fontWeight = FontWeight.Bold, color = stColor)
                                }
                                AdaptiveText(item.target, fontSize = 11, color = secondaryTextColor())
                                AdaptiveText(item.detail, fontSize = 12, color = secondaryTextColor())
                            }
                        }
                    }
                }
            }
        }

    }
}

@Composable
private fun ModeOverviewRow(
    label: String,
    cfg: ModuleConfig,
    modeCfg: BridgeModeConfig,
    enabledOverride: Boolean = true
) {
    val provider = cfg.findProvider(modeCfg.providerId)
    val active = cfg.enabled && enabledOverride && modeCfg.enabled && provider != null && provider.isValid()
    val modelText = modeCfg.model.ifBlank { provider?.models?.firstOrNull().orEmpty() }
    val summary = when {
        !cfg.enabled || !enabledOverride || !modeCfg.enabled -> "官方直连"
        provider == null || !provider.isValid() -> "已启用（未配置有效提供商）"
        modelText.isBlank() -> "${provider.name} · 未选模型"
        else -> "${provider.name} · $modelText"
    }
    InfoLine(
        label = label,
        value = summary,
        valueColor = if (active && modelText.isNotBlank()) accentColor() else secondaryTextColor()
    )
}

@Composable
private fun InfoLine(
    label: String,
    value: String,
    valueColor: Color = Color.Unspecified
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        AdaptiveText(label, fontSize = 13, color = secondaryTextColor())
        Spacer(Modifier.width(12.dp))
        AdaptiveText(
            text = value,
            fontSize = 13,
            fontWeight = FontWeight.Medium,
            color = valueColor,
            maxLines = 2
        )
    }
}

