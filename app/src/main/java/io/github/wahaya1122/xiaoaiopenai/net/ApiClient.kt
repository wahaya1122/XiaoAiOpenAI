package io.github.wahaya1122.xiaoaiopenai.net

import io.github.wahaya1122.xiaoaiopenai.domain.BridgeModeConfig
import io.github.wahaya1122.xiaoaiopenai.domain.Protocol
import io.github.wahaya1122.xiaoaiopenai.domain.ProviderConfig
import io.github.wahaya1122.xiaoaiopenai.util.PromptUtils
import io.github.wahaya1122.xiaoaiopenai.util.UrlUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

data class TestResult(
    val success: Boolean,
    val message: String,
    val latencyMs: Long = 0L
)

data class FetchModelsResult(
    val success: Boolean,
    val models: List<String> = emptyList(),
    val message: String = ""
)

object ApiClient {
    private const val ANTHROPIC_VERSION = "2023-06-01"
    private const val TEST_PROMPT = "Reply with OK only."

    suspend fun fetchModels(
        protocol: Protocol,
        baseUrl: String,
        apiKey: String
    ): FetchModelsResult = withContext(Dispatchers.IO) {
        if (apiKey.isBlank() && !UrlUtils.isLocalOrLanUrl(baseUrl)) {
            return@withContext FetchModelsResult(false, message = "请先填写 API Key（本地/局域网地址可留空）")
        }
        val endpoint = UrlUtils.buildModelsEndpoint(baseUrl, protocol)
        try {
            val response = executeHttp(
                url = endpoint,
                method = "GET",
                protocol = protocol,
                apiKey = apiKey,
                body = null,
                connectTimeoutMs = 10_000,
                readTimeoutMs = 15_000
            )
            if (response.code !in 200..299) {
                return@withContext FetchModelsResult(
                    success = false,
                    message = "HTTP ${response.code}: ${response.body.take(200)}"
                )
            }
            val models = parseModelsResponse(response.body)
            if (models.isEmpty()) {
                FetchModelsResult(false, message = "接口返回成功，但未解析到模型列表")
            } else {
                FetchModelsResult(true, models = models, message = "已获取 ${models.size} 个模型")
            }
        } catch (t: Throwable) {
            FetchModelsResult(false, message = "请求异常：${t.javaClass.simpleName}: ${t.message}")
        }
    }

    suspend fun testBridgeMode(
        provider: ProviderConfig?,
        modeCfg: BridgeModeConfig,
        anthropicForceTempOne: Boolean,
        promptReplaceEnabled: Boolean = false,
        promptReplaceText: String = ""
    ): TestResult = withContext(Dispatchers.IO) {
        if (provider == null) {
            return@withContext TestResult(false, "请先选择提供商")
        }
        if (provider.apiKey.isBlank() && !UrlUtils.isLocalOrLanUrl(provider.baseUrl)) {
            return@withContext TestResult(false, "提供商「${provider.name}」未填写 API Key")
        }
        val modelId = modeCfg.model.trim().ifEmpty { provider.primaryModelOrEmpty() }
        if (modelId.isBlank()) {
            return@withContext TestResult(false, "请先选择或输入模型 ID")
        }

        val endpoint = UrlUtils.buildEndpoint(provider.baseUrl, provider.protocol)
        val startMs = System.currentTimeMillis()
        try {
            val payload = buildTestPayload(
                protocol = provider.protocol,
                modelId = modelId,
                modeCfg = modeCfg,
                anthropicForceTempOne = anthropicForceTempOne,
                promptReplaceEnabled = promptReplaceEnabled,
                promptReplaceText = promptReplaceText
            )
            val response = executeHttp(
                url = endpoint,
                method = "POST",
                protocol = provider.protocol,
                apiKey = provider.apiKey,
                body = payload.toString(),
                connectTimeoutMs = 12_000,
                readTimeoutMs = 25_000
            )
            val latency = System.currentTimeMillis() - startMs
            if (response.code in 200..299) {
                val snippet = extractReplySnippet(response.body, provider.protocol)
                TestResult(true, "HTTP ${response.code} (${latency}ms)：$snippet", latency)
            } else {
                TestResult(false, "HTTP ${response.code} (${latency}ms)：${response.body.take(220)}", latency)
            }
        } catch (t: Throwable) {
            val latency = System.currentTimeMillis() - startMs
            TestResult(false, "请求异常 (${latency}ms)：${t.javaClass.simpleName}: ${t.message}", latency)
        }
    }

    private data class HttpResponse(val code: Int, val body: String)

    private fun executeHttp(
        url: String,
        method: String,
        protocol: Protocol,
        apiKey: String,
        body: String?,
        connectTimeoutMs: Int,
        readTimeoutMs: Int
    ): HttpResponse {
        var conn: HttpURLConnection? = null
        try {
            val trimmedKey = apiKey.trim()
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                setRequestProperty("Accept", "application/json")
                if (body != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                }
                if (protocol == Protocol.ANTHROPIC) {
                    if (trimmedKey.isNotEmpty()) {
                        setRequestProperty("x-api-key", trimmedKey)
                    }
                    setRequestProperty("anthropic-version", ANTHROPIC_VERSION)
                } else if (trimmedKey.isNotEmpty()) {
                    setRequestProperty("Authorization", "Bearer $trimmedKey")
                }
            }
            if (body != null) {
                conn.outputStream.use { os ->
                    os.write(body.toByteArray(Charsets.UTF_8))
                }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val respText = stream?.use {
                BufferedReader(InputStreamReader(it, Charsets.UTF_8)).readText()
            }.orEmpty()
            return HttpResponse(code, respText)
        } finally {
            conn?.disconnect()
        }
    }

    internal fun parseModelsResponse(respText: String): List<String> {
        val result = linkedSetOf<String>()
        try {
            val trimmed = respText.trim()
            if (trimmed.startsWith("[")) {
                val arr = JSONArray(trimmed)
                for (i in 0 until arr.length()) {
                    when (val item = arr.opt(i)) {
                        is String -> if (item.isNotBlank()) result.add(item.trim())
                        is JSONObject -> item.optString("id").takeIf { it.isNotBlank() }?.let { result.add(it.trim()) }
                    }
                }
                return result.sorted()
            }
            val root = JSONObject(trimmed)
            val dataArr = root.optJSONArray("data") ?: root.optJSONArray("models")
            if (dataArr != null) {
                for (i in 0 until dataArr.length()) {
                    val obj = dataArr.optJSONObject(i)
                    val id = obj?.optString("id")?.ifBlank { obj.optString("name") }
                        ?: dataArr.optString(i)
                    if (id.isNotBlank()) result.add(id.trim())
                }
            }
        } catch (_: Throwable) {
        }
        return result.sorted()
    }

    internal fun buildTestPayload(
        protocol: Protocol,
        modelId: String,
        modeCfg: BridgeModeConfig,
        anthropicForceTempOne: Boolean,
        promptReplaceEnabled: Boolean,
        promptReplaceText: String
    ): JSONObject {
        val root = JSONObject()
            .put("model", modelId)
            .put("stream", false)
        val systemPrompt = promptReplaceText.takeIf { promptReplaceEnabled && it.isNotBlank() }

        return when (protocol) {
            Protocol.ANTHROPIC -> {
                val adj = PromptUtils.computeAnthropicThinking(
                    level = modeCfg.thinking,
                    origMaxTokens = 64,
                    forceTempOne = anthropicForceTempOne
                )
                if (adj != null) {
                    root.put("max_tokens", adj.adjustedMaxTokens)
                    root.put(
                        "thinking",
                        JSONObject()
                            .put("type", "enabled")
                            .put("budget_tokens", adj.budgetTokens)
                    )
                    root.put("temperature", if (adj.shouldForceTempOne) 1.0 else modeCfg.temperature)
                } else {
                    root.put("max_tokens", 64)
                    root.put("temperature", modeCfg.temperature)
                }
                if (systemPrompt != null) {
                    root.put("system", systemPrompt)
                }
                root.put(
                    "messages",
                    JSONArray().put(
                        JSONObject().put("role", "user").put("content", TEST_PROMPT)
                    )
                )
            }

            Protocol.OPENAI_RESPONSES -> {
                root.put("input", TEST_PROMPT)
                root.put("max_output_tokens", if (modeCfg.thinking.isEnabled) 512 else 64)
                val effort = modeCfg.thinking.responsesEffort
                if (effort != null) {
                    root.put("reasoning", JSONObject().put("effort", effort))
                }
                if (systemPrompt != null) {
                    root.put("instructions", systemPrompt)
                }
                root
            }

            Protocol.OPENAI_CHAT -> {
                root.put("max_tokens", if (modeCfg.thinking.isEnabled) 512 else 64)
                root.put("temperature", modeCfg.temperature)
                if (modeCfg.thinking.isEnabled) {
                    root.put("reasoning_effort", modeCfg.thinking.wireId)
                }
                val msgs = JSONArray()
                if (systemPrompt != null) {
                    msgs.put(JSONObject().put("role", "system").put("content", systemPrompt))
                }
                msgs.put(JSONObject().put("role", "user").put("content", TEST_PROMPT))
                root.put("messages", msgs)
            }
        }
    }

    internal fun extractReplySnippet(resp: String, protocol: Protocol): String {
        return try {
            val json = JSONObject(resp)
            val text = when (protocol) {
                Protocol.ANTHROPIC -> extractAnthropicText(json)
                Protocol.OPENAI_RESPONSES -> extractResponsesText(json)
                Protocol.OPENAI_CHAT -> {
                    val msg = json.optJSONArray("choices")
                        ?.optJSONObject(0)
                        ?.optJSONObject("message")
                    msg?.optString("content")?.takeIf { it.isNotBlank() }
                        ?: msg?.optString("reasoning_content")?.takeIf { it.isNotBlank() }
                }
            }
            text?.trim()?.take(60)?.ifBlank { "响应正常" } ?: "响应正常"
        } catch (_: Throwable) {
            resp.trim().take(60).ifBlank { "响应正常" }
        }
    }

    private fun extractAnthropicText(json: JSONObject): String? {
        val content = json.optJSONArray("content") ?: return null
        for (i in 0 until content.length()) {
            val block = content.optJSONObject(i)
            if (block?.optString("type") == "text") {
                val t = block.optString("text")
                if (t.isNotBlank()) return t
            }
        }
        return null
    }

    private fun extractResponsesText(json: JSONObject): String? {
        val direct = json.optString("output_text")
        if (direct.isNotBlank()) return direct
        val output = json.optJSONArray("output") ?: return null
        for (i in 0 until output.length()) {
            val item = output.optJSONObject(i) ?: continue
            val content = item.optJSONArray("content") ?: continue
            for (j in 0 until content.length()) {
                val part = content.optJSONObject(j) ?: continue
                val text = part.optString("text")
                if (text.isNotBlank()) return text
            }
        }
        return null
    }
}
