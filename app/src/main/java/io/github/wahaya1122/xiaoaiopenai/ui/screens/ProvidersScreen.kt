package io.github.wahaya1122.xiaoaiopenai.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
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
import io.github.wahaya1122.xiaoaiopenai.config.ConfigKeys
import io.github.wahaya1122.xiaoaiopenai.config.ModuleConfig
import io.github.wahaya1122.xiaoaiopenai.config.ProviderConfig
import io.github.wahaya1122.xiaoaiopenai.net.ApiTester
import io.github.wahaya1122.xiaoaiopenai.ui.components.AdaptiveCard
import io.github.wahaya1122.xiaoaiopenai.ui.components.AdaptiveChip
import io.github.wahaya1122.xiaoaiopenai.ui.components.AdaptiveDialog
import io.github.wahaya1122.xiaoaiopenai.ui.components.AdaptiveOutlinedButton
import io.github.wahaya1122.xiaoaiopenai.ui.components.AdaptivePrimaryButton
import io.github.wahaya1122.xiaoaiopenai.ui.components.AdaptiveText
import io.github.wahaya1122.xiaoaiopenai.ui.components.AdaptiveTextField
import io.github.wahaya1122.xiaoaiopenai.ui.components.AdaptiveTonalButton
import io.github.wahaya1122.xiaoaiopenai.ui.components.SectionHeader
import io.github.wahaya1122.xiaoaiopenai.ui.components.accentColor
import io.github.wahaya1122.xiaoaiopenai.ui.components.errorColor
import io.github.wahaya1122.xiaoaiopenai.ui.components.secondaryTextColor
import io.github.wahaya1122.xiaoaiopenai.ui.components.successColor
import kotlinx.coroutines.launch
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProvidersScreen(
    contentPadding: PaddingValues,
    cfg: ModuleConfig,
    onUpdateConfig: (ModuleConfig) -> Unit
) {
    var editingProvider by remember { mutableStateOf<ProviderConfig?>(null) }
    var isCreatingNew by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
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
                    AdaptiveText(
                        "配置接口地址、密钥与可用模型，供桥接模式选择",
                        fontSize = 12,
                        color = secondaryTextColor(),
                        modifier = Modifier.padding(start = 4.dp, top = 2.dp)
                    )
                }
                AdaptivePrimaryButton(
                    text = "添加提供商",
                    onClick = {
                        isCreatingNew = true
                        editingProvider = ProviderConfig(
                            id = UUID.randomUUID().toString(),
                            name = "OpenAI",
                            protocol = ConfigKeys.PROVIDER_OPENAI,
                            baseUrl = ConfigKeys.DEFAULT_OPENAI_URL
                        )
                    }
                )
            }
        }

        if (cfg.providers.isEmpty()) {
            item {
                AdaptiveCard {
                    AdaptiveText("尚未添加任何 API 提供商", fontSize = 15, fontWeight = FontWeight.SemiBold)
                    AdaptiveText(
                        "点击右上角「添加提供商」配置 OpenAI Chat、OpenAI Responses 或 Anthropic 接口，支持一键拉取远程模型列表或手动添加模型 ID。",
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
                    onDelete = {
                        val remaining = cfg.providers.filterNot { it.id == provider.id }
                        val nextCfg = cfg.copy(
                            providers = remaining,
                            voice = if (cfg.voice.providerId == provider.id) cfg.voice.copy(providerId = "", model = "") else cfg.voice,
                            auto = if (cfg.auto.providerId == provider.id) cfg.auto.copy(providerId = "", model = "") else cfg.auto,
                            quick = if (cfg.quick.providerId == provider.id) cfg.quick.copy(providerId = "", model = "") else cfg.quick,
                            expert = if (cfg.expert.providerId == provider.id) cfg.expert.copy(providerId = "", model = "") else cfg.expert
                        )
                        onUpdateConfig(nextCfg)
                    }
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
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProviderCard(
    provider: ProviderConfig,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    AdaptiveCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AdaptiveText(
                        provider.name.ifBlank { "未命名提供商" },
                        fontSize = 16,
                        fontWeight = FontWeight.Bold
                    )
                    AdaptiveText(
                        protocolLabel(provider.protocol),
                        fontSize = 11,
                        color = accentColor(),
                        fontWeight = FontWeight.SemiBold
                    )
                }
                AdaptiveText(
                    provider.baseUrl,
                    fontSize = 12,
                    color = secondaryTextColor(),
                    maxLines = 1
                )
                AdaptiveText(
                    if (provider.apiKey.isBlank()) "API Key：未填写" else "API Key：已配置 (${provider.apiKey.take(4)}…)",
                    fontSize = 12,
                    color = if (provider.apiKey.isBlank()) errorColor() else secondaryTextColor()
                )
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

        HorizontalDivider()

        AdaptiveText(
            "已配置模型 (${provider.models.size})",
            fontSize = 12,
            color = secondaryTextColor(),
            fontWeight = FontWeight.Medium
        )
        if (provider.models.isEmpty()) {
            AdaptiveText("暂无模型，点击编辑获取模型列表或手动添加", fontSize = 12, color = secondaryTextColor())
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                provider.models.take(12).forEach { modelId ->
                    AdaptiveChip(
                        label = modelId,
                        selected = false,
                        onClick = onEdit
                    )
                }
                if (provider.models.size > 12) {
                    AdaptiveText(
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
    var isFetchingModels by remember { mutableStateOf(false) }
    var fetchStatusMsg by remember { mutableStateOf<String?>(null) }
    var fetchSuccess by remember { mutableStateOf(false) }
    var remoteModels by remember { mutableStateOf<List<String>>(emptyList()) }

    AdaptiveDialog(
        title = if (isNew) "添加 API 提供商" else "编辑提供商",
        onDismiss = onDismiss,
        confirmText = "保存",
        onConfirm = {
            val cleanedName = name.trim().ifEmpty { protocolLabel(protocol) }
            val cleanedUrl = baseUrl.trim().ifEmpty {
                if (protocol == ConfigKeys.PROVIDER_ANTHROPIC) ConfigKeys.DEFAULT_ANTHROPIC_URL
                else ConfigKeys.DEFAULT_OPENAI_URL
            }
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
            AdaptiveTextField(
                value = name,
                onValueChange = { name = it },
                label = "提供商名称"
            )

            AdaptiveText("协议类型", fontSize = 12, color = secondaryTextColor())
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    ConfigKeys.PROVIDER_OPENAI to "OpenAI Chat",
                    ConfigKeys.PROVIDER_OPENAI_RESPONSES to "OpenAI Responses",
                    ConfigKeys.PROVIDER_ANTHROPIC to "Anthropic"
                ).forEach { (protoKey, label) ->
                    AdaptiveChip(
                        label = label,
                        selected = protocol == protoKey,
                        onClick = {
                            val oldDefault = if (protocol == ConfigKeys.PROVIDER_ANTHROPIC) {
                                ConfigKeys.DEFAULT_ANTHROPIC_URL
                            } else {
                                ConfigKeys.DEFAULT_OPENAI_URL
                            }
                            protocol = protoKey
                            if (baseUrl.isBlank() || baseUrl == oldDefault) {
                                baseUrl = if (protoKey == ConfigKeys.PROVIDER_ANTHROPIC) {
                                    ConfigKeys.DEFAULT_ANTHROPIC_URL
                                } else {
                                    ConfigKeys.DEFAULT_OPENAI_URL
                                }
                            }
                        }
                    )
                }
            }

            AdaptiveTextField(
                value = baseUrl,
                onValueChange = { baseUrl = it },
                label = "Base URL"
            )

            AdaptiveTextField(
                value = apiKey,
                onValueChange = { apiKey = it },
                label = "API Key",
                visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                trailingContent = {
                    IconButton(onClick = { showKey = !showKey }, modifier = Modifier.size(28.dp)) {
                        Icon(
                            imageVector = if (showKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = if (showKey) "隐藏" else "显示",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            )

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                AdaptiveText("模型列表 (${models.size})", fontSize = 13, fontWeight = FontWeight.SemiBold)
                AdaptiveTonalButton(
                    text = if (isFetchingModels) "获取中..." else "获取模型列表",
                    enabled = !isFetchingModels,
                    onClick = {
                        isFetchingModels = true
                        fetchStatusMsg = null
                        scope.launch {
                            val res = ApiTester.fetchModels(protocol, baseUrl, apiKey)
                            fetchSuccess = res.success
                            fetchStatusMsg = res.message
                            if (res.success) {
                                remoteModels = res.models
                            }
                            isFetchingModels = false
                        }
                    }
                )
            }

            if (fetchStatusMsg != null) {
                AdaptiveText(
                    fetchStatusMsg!!,
                    fontSize = 12,
                    color = if (fetchSuccess) successColor() else errorColor()
                )
            }

            // Remote models picker
            if (remoteModels.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AdaptiveOutlinedButton(
                        text = "全部添加",
                        onClick = { models = (models + remoteModels).distinct() }
                    )
                    AdaptiveOutlinedButton(
                        text = "收起列表",
                        onClick = { remoteModels = emptyList() }
                    )
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 160.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    remoteModels.forEach { rm ->
                        val checked = rm in models
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    models = if (checked) models - rm else models + rm
                                }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { isChecked ->
                                    models = if (isChecked) models + rm else models - rm
                                }
                            )
                            AdaptiveText(rm, fontSize = 13, maxLines = 1)
                        }
                    }
                }
            }

            // Manual add model ID
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AdaptiveTextField(
                    value = manualModelInput,
                    onValueChange = { manualModelInput = it },
                    label = "手动添加模型 ID",
                    modifier = Modifier.weight(1f)
                )
                AdaptiveTonalButton(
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
                AdaptiveText("已选模型（点击移除）", fontSize = 12, color = secondaryTextColor())
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    models.forEach { m ->
                        AdaptiveChip(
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

private fun protocolLabel(protocol: String): String = when (protocol) {
    ConfigKeys.PROVIDER_ANTHROPIC -> "Anthropic"
    ConfigKeys.PROVIDER_OPENAI_RESPONSES -> "OpenAI Responses"
    else -> "OpenAI Chat"
}
