package io.github.wahaya1122.xiaoaiopenai.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.wahaya1122.xiaoaiopenai.R
import io.github.wahaya1122.xiaoaiopenai.ui.HostStatusUi
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun OptionChip(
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

@Composable
fun StatusRow(label: String, value: String, ok: Boolean) {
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
fun HostStatusCard(
    xposedConnected: Boolean,
    usingRemotePrefs: Boolean,
    frameworkInfo: String,
    hostStatus: HostStatusUi,
    onRefresh: () -> Unit
) {
    SmallTitle(stringResource(R.string.section_status))
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StatusRow("LSPosed 服务", if (xposedConnected) "已连接 · $frameworkInfo" else frameworkInfo, xposedConnected)
            StatusRow("RemotePrefs 通道", if (usingRemotePrefs) "正常（宿主可直接读取）" else "降级为本地存储", usingRemotePrefs)
            StatusRow(
                "宿主通信与版本",
                if (hostStatus.connected) "已连接 · ${hostStatus.hostVersion}" else hostStatus.hostVersion,
                hostStatus.connected
            )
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
                onClick = onRefresh,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
fun LogsCard(
    logs: List<String>,
    onRefresh: () -> Unit,
    onCopy: () -> Unit,
    onClear: () -> Unit
) {
    SmallTitle(stringResource(R.string.section_logs))
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TextButton(text = "刷新", modifier = Modifier.weight(1f), onClick = onRefresh)
                TextButton(text = "复制", modifier = Modifier.weight(1f), onClick = onCopy)
                TextButton(text = "清空", modifier = Modifier.weight(1f), onClick = onClear)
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
                val logBody = if (logs.isEmpty()) {
                    "暂无宿主日志。请确保已在 LSPosed 中勾选「超级小爱」并重启超级小爱进程，然后点击「刷新」。"
                } else {
                    logs.takeLast(80).joinToString("\n")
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
