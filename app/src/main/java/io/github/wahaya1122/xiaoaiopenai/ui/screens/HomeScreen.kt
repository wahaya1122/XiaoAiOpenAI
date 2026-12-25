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
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.wahaya1122.xiaoaiopenai.BuildConfig
import io.github.wahaya1122.xiaoaiopenai.data.HookState
import io.github.wahaya1122.xiaoaiopenai.data.HostStatusSnapshot
import io.github.wahaya1122.xiaoaiopenai.domain.BridgeMode
import io.github.wahaya1122.xiaoaiopenai.domain.ModuleConfig
import io.github.wahaya1122.xiaoaiopenai.ui.components.AppDivider
import io.github.wahaya1122.xiaoaiopenai.ui.components.AppText
import io.github.wahaya1122.xiaoaiopenai.ui.components.MetricTile
import io.github.wahaya1122.xiaoaiopenai.ui.components.OutlinedActionButton
import io.github.wahaya1122.xiaoaiopenai.ui.components.SectionHeader
import io.github.wahaya1122.xiaoaiopenai.ui.components.StatusBadge
import io.github.wahaya1122.xiaoaiopenai.ui.components.SurfaceCard
import io.github.wahaya1122.xiaoaiopenai.ui.components.TonalButton
import io.github.wahaya1122.xiaoaiopenai.ui.components.accentColor
import io.github.wahaya1122.xiaoaiopenai.ui.components.errorColor
import io.github.wahaya1122.xiaoaiopenai.ui.components.secondaryTextColor
import io.github.wahaya1122.xiaoaiopenai.ui.components.subtleContainerColor
import io.github.wahaya1122.xiaoaiopenai.ui.components.successColor
import io.github.wahaya1122.xiaoaiopenai.ui.components.warningColor
import io.github.wahaya1122.xiaoaiopenai.ui.theme.LocalIsDarkTheme
import java.text.SimpleDateFormat
import java.util.Date

@Composable
fun HomeScreen(
    modifier: Modifier = Modifier,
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
    val uiAgentActive = cfg.resolveForUiAgent() != null
    val activeModesCount = BridgeMode.entries.count { mode ->
        val enabledOverride = if (mode == BridgeMode.VOICE) cfg.hookVoiceOverlay else true
        val modeCfg = cfg.modeConfig(mode)
        val provider = cfg.findProvider(modeCfg.providerId)
        val model = modeCfg.model.ifBlank { provider?.primaryModelOrEmpty().orEmpty() }
        cfg.enabled && enabledOverride && modeCfg.enabled && provider != null && provider.isValid && model.isNotBlank()
    } + if (uiAgentActive) 1 else 0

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
            HeroStatusCard(
                xposedConnected = xposedConnected,
                usingRemotePrefs = usingRemotePrefs,
                frameworkInfo = frameworkInfo,
                status = status,
                okCount = okCount,
                failedCount = failedCount,
                activeModesCount = activeModesCount,
                providerCount = cfg.providers.size,
                onRefreshStatus = onRefreshStatus,
                onRescanDexKit = onRescanDexKit,
                onClearDexKitCache = onClearDexKitCache
            )
        }

        if (!usingRemotePrefs) {
            item {
                val warnBg = if (LocalIsDarkTheme.current) Color(0xFF3A2B12) else Color(0xFFFFF4DE)
                SurfaceCard(containerColor = warnBg, insidePadding = 14.dp) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Warning,
                            contentDescription = null,
                            tint = warningColor(),
                            modifier = Modifier.size(20.dp)
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            AppText("当前使用本地回退存储", fontSize = 14, fontWeight = FontWeight.SemiBold)
                            AppText(
                                "未能连接 LSPosed RemotePreferences，修改暂不会同步至超级小爱宿主进程。请在管理器中激活模块并重启后重新打开。",
                                fontSize = 12,
                                color = secondaryTextColor()
                            )
                        }
                    }
                }
            }
        }

        item {
            SectionHeader("模式桥接概览")
            SurfaceCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AppText("全局总开关", fontSize = 13, color = secondaryTextColor())
                    StatusBadge(
                        text = if (cfg.enabled) "已开启" else "官方直连",
                        tint = if (cfg.enabled) successColor() else secondaryTextColor()
                    )
                }
                AppDivider()
                BridgeMode.entries.forEach { mode ->
                    ModeOverviewRow(
                        label = mode.title,
                        cfg = cfg,
                        mode = mode
                    )
                }
                AppDivider()
                UiAgentOverviewRow(cfg = cfg)
            }
        }

        item {
            SectionHeader("最近一次请求")
            SurfaceCard {
                val locale = LocalLocale.current.platformLocale
                val timeStr = if (status.lastRequestTime > 0L) {
                    SimpleDateFormat("HH:mm:ss", locale).format(Date(status.lastRequestTime))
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

        if (status.hooks.isNotEmpty()) {
            item {
                SectionHeader("DexKit 定位与 Hook 健康度")
                SurfaceCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            AppText(
                                "共 ${status.hooks.size} 个挂载点",
                                fontSize = 14,
                                fontWeight = FontWeight.SemiBold
                            )
                            AppText(
                                "正常 $okCount · 异常 $failedCount",
                                fontSize = 12,
                                color = if (failedCount > 0) warningColor() else secondaryTextColor()
                            )
                        }
                        OutlinedActionButton(
                            text = if (expandHooks) "收起" else "展开详情",
                            onClick = { expandHooks = !expandHooks }
                        )
                    }
                    if (expandHooks) {
                        AppDivider()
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
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(subtleContainerColor())
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AppText(
                                        item.title,
                                        fontSize = 13,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    StatusBadge(text = item.state.wireId.uppercase(), tint = stColor)
                                }
                                AppText(item.target, fontSize = 11, color = secondaryTextColor(), maxLines = 2)
                                AppText(item.detail, fontSize = 12, color = secondaryTextColor())
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroStatusCard(
    xposedConnected: Boolean,
    usingRemotePrefs: Boolean,
    frameworkInfo: String,
    status: HostStatusSnapshot,
    okCount: Int,
    failedCount: Int,
    activeModesCount: Int,
    providerCount: Int,
    onRefreshStatus: () -> Unit,
    onRescanDexKit: () -> Unit,
    onClearDexKitCache: () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val heroBg = when {
        status.connected && failedCount == 0 ->
            if (isDark) Color(0xFF132D20) else Color(0xFFDCF3E5)
        status.connected && failedCount > 0 ->
            if (isDark) Color(0xFF3A2B12) else Color(0xFFFFF0D4)
        xposedConnected ->
            if (isDark) Color(0xFF19283B) else Color(0xFFDCEAFE)
        else ->
            if (isDark) Color(0xFF3B1D1D) else Color(0xFFFCE3E3)
    }
    val heroIcon = when {
        status.connected && failedCount == 0 -> Icons.Filled.CheckCircle
        status.connected && failedCount > 0 -> Icons.Filled.Warning
        xposedConnected -> Icons.Filled.Info
        else -> Icons.Filled.Error
    }
    val heroTint = when {
        status.connected && failedCount == 0 -> successColor()
        status.connected && failedCount > 0 -> warningColor()
        xposedConnected -> accentColor()
        else -> errorColor()
    }
    val heroTitle = when {
        status.connected && failedCount == 0 -> "模块运行正常"
        status.connected && failedCount > 0 -> "部分 Hook 异常"
        xposedConnected -> "等待宿主连接"
        else -> "模块未激活"
    }
    val heroBadge = when {
        status.connected && failedCount == 0 -> "已连接"
        status.connected && failedCount > 0 -> "$failedCount 项异常"
        xposedConnected -> "待同步"
        else -> "未激活"
    }
    val heroSubtitle = when {
        status.connected -> "宿主 ${status.hostVersion}"
        xposedConnected -> "LSPosed 已连接，请打开一次超级小爱同步状态"
        else -> "请在 LSPosed 勾选「超级小爱」作用域并重启宿主"
    }

    SurfaceCard(containerColor = heroBg) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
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
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AppText(heroTitle, fontSize = 18, fontWeight = FontWeight.Bold)
                    StatusBadge(text = heroBadge, tint = heroTint)
                }
                AppText(heroSubtitle, fontSize = 12, color = secondaryTextColor(), maxLines = 2)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MetricTile(
                label = "Hook 正常",
                value = if (status.connected) "$okCount/${status.hooks.size}" else "-",
                valueColor = if (status.connected && failedCount == 0) successColor() else heroTint,
                modifier = Modifier.weight(1f)
            )
            MetricTile(
                label = "启用模式",
                value = "$activeModesCount/5",
                valueColor = if (activeModesCount > 0) accentColor() else secondaryTextColor(),
                modifier = Modifier.weight(1f)
            )
            MetricTile(
                label = "提供商",
                value = providerCount.toString(),
                modifier = Modifier.weight(1f)
            )
        }

        AppDivider(modifier = Modifier.padding(vertical = 2.dp))
        InfoLine("模块版本", "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
        InfoLine("Xposed 框架", frameworkInfo)
        InfoLine("配置通道", if (usingRemotePrefs) "RemotePreferences" else "本地回退存储")
        InfoLine("DexKit 与缓存", status.dexKitStatus)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TonalButton(text = "刷新状态", onClick = onRefreshStatus, modifier = Modifier.weight(1f))
            TonalButton(text = "手动扫描", onClick = onRescanDexKit, modifier = Modifier.weight(1f))
            OutlinedActionButton(text = "清除缓存", onClick = onClearDexKitCache, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun ModeOverviewRow(
    label: String,
    cfg: ModuleConfig,
    mode: BridgeMode
) {
    val modeCfg = cfg.modeConfig(mode)
    val enabledOverride = if (mode == BridgeMode.VOICE) cfg.hookVoiceOverlay else true
    val provider = cfg.findProvider(modeCfg.providerId)
    val active = cfg.enabled && enabledOverride && modeCfg.enabled && provider != null && provider.isValid
    val modelText = modeCfg.model.ifBlank { provider?.primaryModelOrEmpty().orEmpty() }
    val dotColor = when {
        active && modelText.isNotBlank() -> successColor()
        cfg.enabled && enabledOverride && modeCfg.enabled -> warningColor()
        else -> secondaryTextColor().copy(alpha = 0.5f)
    }
    val summary = when {
        !cfg.enabled || !enabledOverride || !modeCfg.enabled -> "官方直连"
        provider == null || !provider.isValid -> "未配置有效提供商"
        modelText.isBlank() -> "${provider.name} · 未选模型"
        else -> "${provider.name} · $modelText"
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            AppText(label, fontSize = 13, fontWeight = FontWeight.Medium)
        }
        Spacer(Modifier.width(12.dp))
        AppText(
            text = summary,
            fontSize = 13,
            fontWeight = FontWeight.Medium,
            color = if (active && modelText.isNotBlank()) accentColor() else secondaryTextColor(),
            maxLines = 1
        )
    }
}

@Composable
private fun UiAgentOverviewRow(cfg: ModuleConfig) {
    val ua = cfg.uiAgent
    val provider = cfg.findProvider(ua.providerId)
    val modelText = ua.model.ifBlank { provider?.primaryModelOrEmpty().orEmpty() }
    val active = cfg.enabled && ua.enabled && provider != null && provider.isValid
    val dotColor = when {
        active && modelText.isNotBlank() -> successColor()
        cfg.enabled && ua.enabled -> warningColor()
        else -> secondaryTextColor().copy(alpha = 0.5f)
    }
    val summary = when {
        !cfg.enabled || !ua.enabled -> "未启用（走官方）"
        provider == null || !provider.isValid -> "未配置有效提供商"
        modelText.isBlank() -> "${provider.name} · 未选模型"
        else -> "${provider.name} · $modelText"
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            AppText("智控 (UIAgent)", fontSize = 13, fontWeight = FontWeight.Medium)
        }
        Spacer(Modifier.width(12.dp))
        AppText(
            text = summary,
            fontSize = 13,
            fontWeight = FontWeight.Medium,
            color = if (active && modelText.isNotBlank()) accentColor() else secondaryTextColor(),
            maxLines = 1
        )
    }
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
        AppText(label, fontSize = 13, color = secondaryTextColor())
        Spacer(Modifier.width(12.dp))
        AppText(
            text = value,
            fontSize = 13,
            fontWeight = FontWeight.Medium,
            color = valueColor,
            maxLines = 2
        )
    }
}
