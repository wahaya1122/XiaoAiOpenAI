package io.github.wahaya1122.xiaoaiopenai.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import io.github.wahaya1122.xiaoaiopenai.domain.ModuleConfig
import io.github.wahaya1122.xiaoaiopenai.domain.Protocol
import io.github.wahaya1122.xiaoaiopenai.domain.ProviderConfig
import io.github.wahaya1122.xiaoaiopenai.net.ApiClient
import io.github.wahaya1122.xiaoaiopenai.ui.components.AppCheckbox
import io.github.wahaya1122.xiaoaiopenai.ui.components.AppDialog
import io.github.wahaya1122.xiaoaiopenai.ui.components.AppDivider
import io.github.wahaya1122.xiaoaiopenai.ui.components.AppText
import io.github.wahaya1122.xiaoaiopenai.ui.components.AppTextField
import io.github.wahaya1122.xiaoaiopenai.ui.components.OutlinedActionButton
import io.github.wahaya1122.xiaoaiopenai.ui.components.PrimaryButton
import io.github.wahaya1122.xiaoaiopenai.ui.components.SectionHeader
import io.github.wahaya1122.xiaoaiopenai.ui.components.SelectableChip
import io.github.wahaya1122.xiaoaiopenai.ui.components.StatusBadge
import io.github.wahaya1122.xiaoaiopenai.ui.components.SurfaceCard
import io.github.wahaya1122.xiaoaiopenai.ui.components.TonalButton
import io.github.wahaya1122.xiaoaiopenai.ui.components.accentColor
import io.github.wahaya1122.xiaoaiopenai.ui.components.errorColor
import io.github.wahaya1122.xiaoaiopenai.ui.components.secondaryTextColor
import io.github.wahaya1122.xiaoaiopenai.ui.components.successColor
import io.github.wahaya1122.xiaoaiopenai.util.UrlUtils
import kotlinx.coroutines.launch
import java.util.UUID

private data class ProviderPreset(
    val label: String,
    val name: String,
    val protocol: Protocol,
    val baseUrl: String
)

private val PROVIDER_PRESETS = listOf(
    ProviderPreset("OpenAI", "OpenAI", Protocol.OPENAI_CHAT, "https://api.openai.com/v1"),
    ProviderPreset("Anthropic", "Anthropic", Protocol.ANTHROPIC, "https://api.anthropic.com/v1"),
    ProviderPreset("DeepSeek", "DeepSeek", Protocol.OPENAI_CHAT, "https://api.deepseek.com/v1"),
    ProviderPreset("Ollama 本地", "Ollama 本地", Protocol.OPENAI_CHAT, "http://127.0.0.1:11434/v1")
)

@Composable
fun ProvidersScreen(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues,
    cfg: ModuleConfig,
    onUpdateConfig: (ModuleConfig) -> Unit
) {
    var editingProvider by remember { mutableStateOf<ProviderConfig?>(null) }
    var isCreatingNew by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<ProviderConfig?>(null) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = contentPadding.calculateTopPadding() + 12.dp,
            bottom = contentPadding.calculateBottomPadding() + 88.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    SectionHeader("API 提供商 (${cfg.providers.size})")
                    AppText(
                        "支持 OpenAI / Responses / Anthropic 与本地 Ollama / vLLM",
                        fontSize = 12,
                        color = secondaryTextColor(),
                        modifier = Modifier.padding(start = 10.dp, top = 2.dp)
                    )
                }
                PrimaryButton(
                    text = "添加提供商",
                    onClick = {
                        isCreatingNew = true
                        editingProvider = ProviderConfig(
                            id = UUID.randomUUID().toString(),
                            name = "OpenAI",
                            protocol = Protocol.OPENAI_CHAT
                        )
                    }
                )
            }
        }

        if (cfg.providers.isEmpty()) {
            item {
                SurfaceCard {
                    AppText("尚未添加任何 API 提供商", fontSize = 15, fontWeight = FontWeight.SemiBold)
                    AppText(
                        "点击右上角「添加提供商」，可一键选用 OpenAI、Anthropic、DeepSeek 或本地 Ollama 预设，并拉取远程模型列表或手动添加模型 ID。",
                        fontSize = 13,
                        color = secondaryTextColor()
                    )
                }
            }
        } else {
            items(cfg.providers, key = { it.id }) { provider ->
                ProviderCard(
                    provider = provider,
                    onEdit = {
                        isCreatingNew = false
                        editingProvider = provider
                    },
                    onDelete = { pendingDelete = provider }
                )
            }
        }
    }

    val activeEdit = editingProvider
    if (activeEdit != null) {
        ProviderEditorDialog(
            initial = activeEdit,
            isNew = isCreatingNew,
            onDismiss = { editingProvider = null },
            onSave = { saved ->
                val updatedList = if (isCreatingNew) {
                    cfg.providers + saved
                } else {
                    cfg.providers.map { if (it.id == saved.id) saved else it }
                }
                onUpdateConfig(cfg.copy(providers = updatedList))
                editingProvider = null
            }
        )
    }

    val deleting = pendingDelete
    if (deleting != null) {
        AppDialog(
            title = "删除提供商",
            onDismiss = { pendingDelete = null },
            confirmText = "确认删除",
            onConfirm = {
                onUpdateConfig(cfg.removeProvider(deleting.id))
                pendingDelete = null
            },
            dismissText = "取消"
        ) {
            AppText(
                "确定要删除「${deleting.name.ifBlank { "未命名提供商" }}」吗？已绑定该提供商的桥接模式将被重置为未选择。",
                fontSize = 13,
                color = secondaryTextColor()
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProviderCard(
    provider: ProviderConfig,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val isLocal = UrlUtils.isLocalOrLanUrl(provider.baseUrl)
    SurfaceCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AppText(
                        provider.name.ifBlank { "未命名提供商" },
                        fontSize = 16,
                        fontWeight = FontWeight.Bold
                    )
                    StatusBadge(text = provider.protocol.displayName, tint = accentColor())
                }
                AppText(
                    provider.baseUrl,
                    fontSize = 12,
                    color = secondaryTextColor(),
                    maxLines = 1
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    when {
                        provider.apiKey.isNotBlank() -> AppText(
                            "API Key：已配置 (${provider.apiKey.take(4)}…)",
                            fontSize = 12,
                            color = secondaryTextColor()
                        )
                        isLocal -> StatusBadge(text = "本地/局域网免 Key", tint = successColor())
                        else -> AppText(
                            "API Key：未填写",
                            fontSize = 12,
                            color = errorColor()
                        )
                    }
                }
            }
            Row {
                IconButton(onClick = onEdit) {
                    Icon(Icons.Default.Edit, contentDescription = "编辑", tint = accentColor())
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = "删除", tint = errorColor())
                }
            }
        }

        AppDivider()

        AppText(
            "已配置模型 (${provider.models.size})",
            fontSize = 12,
            color = secondaryTextColor(),
            fontWeight = FontWeight.Medium
        )
        if (provider.models.isEmpty()) {
            AppText("暂无模型，点击编辑获取模型列表或手动添加", fontSize = 12, color = secondaryTextColor())
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                provider.models.take(12).forEach { modelId ->
                    SelectableChip(
                        label = modelId,
                        selected = false,
                        onClick = onEdit
                    )
                }
                if (provider.models.size > 12) {
                    AppText(
                        "+${provider.models.size - 12} 更多",
                        fontSize = 12,
                        color = secondaryTextColor(),
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProviderEditorDialog(
    initial: ProviderConfig,
    isNew: Boolean,
    onDismiss: () -> Unit,
    onSave: (ProviderConfig) -> Unit
) {
    val scope = rememberCoroutineScope()
    var name by remember(initial.id) { mutableStateOf(initial.name) }
    var protocol by remember(initial.id) { mutableStateOf(initial.protocol) }
    var baseUrl by remember(initial.id) { mutableStateOf(initial.baseUrl) }
    var apiKey by remember(initial.id) { mutableStateOf(initial.apiKey) }
    var showKey by remember { mutableStateOf(false) }
    var models by remember(initial.id) { mutableStateOf(initial.models) }

    var manualModelInput by remember { mutableStateOf("") }
    var modelSearchQuery by remember { mutableStateOf("") }
    var isFetchingModels by remember { mutableStateOf(false) }
    var fetchStatusMsg by remember { mutableStateOf<String?>(null) }
    var fetchSuccess by remember { mutableStateOf(false) }
    var remoteModels by remember { mutableStateOf<List<String>>(emptyList()) }

    val isLocalUrl = UrlUtils.isLocalOrLanUrl(baseUrl)

    AppDialog(
        title = if (isNew) "添加 API 提供商" else "编辑提供商",
        onDismiss = onDismiss,
        confirmText = "保存",
        onConfirm = {
            val cleanedName = name.trim().ifEmpty { protocol.displayName }
            val cleanedUrl = baseUrl.trim().ifEmpty { protocol.defaultBaseUrl }
            onSave(
                initial.copy(
                    name = cleanedName,
                    protocol = protocol,
                    baseUrl = cleanedUrl,
                    apiKey = apiKey.trim(),
                    models = models.distinct()
                )
            )
        },
        dismissText = "取消"
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 460.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (isNew) {
                AppText("快速预设", fontSize = 12, color = secondaryTextColor())
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PROVIDER_PRESETS.forEach { preset ->
                        SelectableChip(
                            label = preset.label,
                            selected = name == preset.name && baseUrl == preset.baseUrl && protocol == preset.protocol,
                            onClick = {
                                name = preset.name
                                protocol = preset.protocol
                                baseUrl = preset.baseUrl
                            }
                        )
                    }
                }
            }

            AppTextField(
                value = name,
                onValueChange = { name = it },
                label = "提供商名称"
            )

            AppText("协议类型", fontSize = 12, color = secondaryTextColor())
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Protocol.entries.forEach { proto ->
                    SelectableChip(
                        label = proto.displayName,
                        selected = protocol == proto,
                        onClick = {
                            val oldDefault = protocol.defaultBaseUrl
                            protocol = proto
                            if (baseUrl.isBlank() || baseUrl == oldDefault) {
                                baseUrl = proto.defaultBaseUrl
                            }
                        }
                    )
                }
            }

            AppTextField(
                value = baseUrl,
                onValueChange = { baseUrl = it },
                label = "Base URL"
            )

            AppTextField(
                value = apiKey,
                onValueChange = { apiKey = it },
                label = if (isLocalUrl) "API Key（本地/局域网可选）" else "API Key",
                visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                trailingContent = {
                    IconButton(onClick = { showKey = !showKey }, modifier = Modifier.size(28.dp)) {
                        Icon(
                            imageVector = if (showKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = if (showKey) "隐藏" else "显示",
                            tint = secondaryTextColor(),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            )

            if (isLocalUrl) {
                AppText(
                    "检测到本地或局域网地址：已支持明文 HTTP 且 API Key 可留空。",
                    fontSize = 11,
                    color = successColor()
                )
            }

            AppDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                AppText("模型列表 (${models.size})", fontSize = 13, fontWeight = FontWeight.SemiBold)
                TonalButton(
                    text = if (isFetchingModels) "获取中..." else "获取模型列表",
                    enabled = !isFetchingModels,
                    onClick = {
                        isFetchingModels = true
                        fetchStatusMsg = null
                        scope.launch {
                            val res = ApiClient.fetchModels(protocol, baseUrl, apiKey)
                            fetchSuccess = res.success
                            fetchStatusMsg = res.message
                            if (res.success) {
                                remoteModels = res.models
                                modelSearchQuery = ""
                            }
                            isFetchingModels = false
                        }
                    }
                )
            }

            if (fetchStatusMsg != null) {
                AppText(
                    fetchStatusMsg!!,
                    fontSize = 12,
                    color = if (fetchSuccess) successColor() else errorColor()
                )
            }

            if (remoteModels.isNotEmpty()) {
                val filteredRemote = remember(remoteModels, modelSearchQuery) {
                    val q = modelSearchQuery.trim()
                    if (q.isEmpty()) remoteModels else remoteModels.filter { it.contains(q, ignoreCase = true) }
                }
                if (remoteModels.size > 6) {
                    AppTextField(
                        value = modelSearchQuery,
                        onValueChange = { modelSearchQuery = it },
                        label = "筛选模型 (${filteredRemote.size}/${remoteModels.size})"
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedActionButton(
                        text = "添加当前结果",
                        onClick = { models = (models + filteredRemote).distinct() },
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedActionButton(
                        text = "收起列表",
                        onClick = {
                            remoteModels = emptyList()
                            modelSearchQuery = ""
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height((filteredRemote.size * 44).coerceIn(44, 180).dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    items(filteredRemote, key = { it }) { rm ->
                        val checked = rm in models
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    models = if (checked) models - rm else models + rm
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AppCheckbox(
                                checked = checked,
                                onCheckedChange = { isChecked ->
                                    models = if (isChecked) models + rm else models - rm
                                }
                            )
                            AppText(rm, fontSize = 13, maxLines = 1)
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AppTextField(
                    value = manualModelInput,
                    onValueChange = { manualModelInput = it },
                    label = "手动添加模型 ID",
                    modifier = Modifier.weight(1f)
                )
                TonalButton(
                    text = "添加",
                    onClick = {
                        val trimmed = manualModelInput.trim()
                        if (trimmed.isNotEmpty() && trimmed !in models) {
                            models = models + trimmed
                            manualModelInput = ""
                        }
                    }
                )
            }

            if (models.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AppText("已选模型（点击移除）", fontSize = 12, color = secondaryTextColor())
                    AppText(
                        "清空全部",
                        fontSize = 12,
                        color = errorColor(),
                        modifier = Modifier.clickable { models = emptyList() }
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    models.forEach { m ->
                        SelectableChip(
                            label = "$m ×",
                            selected = true,
                            onClick = { models = models - m }
                        )
                    }
                }
            }
        }
    }
}
