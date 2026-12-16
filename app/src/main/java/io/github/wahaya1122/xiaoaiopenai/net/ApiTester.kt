package io.github.wahaya1122.xiaoaiopenai.net

import io.github.wahaya1122.xiaoaiopenai.config.BridgeModeConfig
import io.github.wahaya1122.xiaoaiopenai.config.ConfigKeys
import io.github.wahaya1122.xiaoaiopenai.config.ProviderConfig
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

object ApiTester {

    suspend fun fetchModels(
        protocol: String,
        baseUrl: String,
        apiKey: String
    ): FetchModelsResult = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext FetchModelsResult(false, message = "请先填写 API Key")
        }
        val normalizedBase = UrlUtils.normalizeBaseUrl(baseUrl, protocol).trimEnd('/')
        val modelsEndpoint = "$normalizedBase/models"
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(modelsEndpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 15_000
                setRequestProperty("Accept", "application/json")
                if (protocol == ConfigKeys.PROVIDER_ANTHROPIC) {
                    setRequestProperty("x-api-key", apiKey.trim())
                    setRequestProperty("anthropic-version", "2023-06-01")
                } else {
                    setRequestProperty("Authorization", "Bearer ${apiKey.trim()}")
                }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val respText = stream?.use {
                BufferedReader(InputStreamReader(it, Charsets.UTF_8)).readText()
            }.orEmpty()
            if (code !in 200..299) {
                return@withContext FetchModelsResult(false, message = "HTTP $code: ${respText.take(200)}")
            }
            val models = parseModelsResponse(respText)
            if (models.isEmpty()) {
                FetchModelsResult(false, message = "接口返回成功，但未解析到模型列表")
            } else {
                FetchModelsResult(true, models = models, message = "已获取 ${models.size} 个模型")
            }
        } catch (t: Throwable) {
            FetchModelsResult(false, message = "请求异常：${t.javaClass.simpleName}: ${t.message}")
        } finally {
            conn?.disconnect()
        }
    }

    private fun parseModelsResponse(respText: String): List<String> {
        val result = linkedSetOf<String>()
        try {
            val trimmed = respText.trim()
            if (trimmed.startsWith("[")) {
                val arr = JSONArray(trimmed)
                for (i in 0 until arr.length()) {
                    val item = arr.opt(i)
                    when (item) {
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
        if (provider.apiKey.isBlank()) {
            return@withContext TestResult(false, "提供商「${provider.name}」未填写 API Key")
        }
        val modelId = modeCfg.model.trim().ifEmpty { provider.models.firstOrNull().orEmpty() }
        if (modelId.isBlank()) {
            return@withContext TestResult(false, "请先选择或输入模型 ID")
        }
        val endpoint = UrlUtils.buildEndpoint(provider.baseUrl, provider.protocol)
        val startMs = System.currentTimeMillis()
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 12_000
                readTimeout = 25_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                if (provider.protocol == ConfigKeys.PROVIDER_ANTHROPIC) {
                    setRequestProperty("x-api-key", provider.apiKey.trim())
                    setRequestProperty("anthropic-version", "2023-06-01")
                } else {
                    setRequestProperty("Authorization", "Bearer ${provider.apiKey.trim()}")
                }
            }

            val body = buildPayload(provider.protocol, modelId, modeCfg, anthropicForceTempOne, promptReplaceEnabled, promptReplaceText)
            conn.outputStream.use { os ->
                os.write(body.toString().toByteArray(Charsets.UTF_8))
            }

            val code = conn.responseCode
            val latency = System.currentTimeMillis() - startMs
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val respText = stream?.use {
                BufferedReader(InputStreamReader(it, Charsets.UTF_8)).readText()
            }.orEmpty()

            if (code in 200..299) {
                val replySnippet = extractReplySnippet(respText, provider.protocol)
                TestResult(true, "HTTP $code (${latency}ms)：$replySnippet", latency)
            } else {
                TestResult(false, "HTTP $code (${latency}ms)：${respText.take(220)}", latency)
            }
        } catch (t: Throwable) {
            val latency = System.currentTimeMillis() - startMs
            TestResult(false, "请求异常 (${latency}ms)：${t.javaClass.simpleName}: ${t.message}", latency)
        } finally {
            conn?.disconnect()
        }
    }

    private fun buildPayload(
        protocol: String,
        modelId: String,
        modeCfg: BridgeModeConfig,
        anthropicForceTempOne: Boolean,
        promptReplaceEnabled: Boolean,
        promptReplaceText: String
    ): JSONObject {
        val root = JSONObject()
        root.put("model", modelId)
        root.put("stream", false)
        val systemPrompt = if (promptReplaceEnabled && promptReplaceText.isNotBlank()) {
            promptReplaceText
        } else {
            null
        }
        return when (protocol) {
            ConfigKeys.PROVIDER_ANTHROPIC -> {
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
                    if (adj.shouldForceTempOne) {
                        root.put("temperature", 1.0)
                    } else {
                        root.put("temperature", modeCfg.temperature)
                    }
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
                        JSONObject().put("role", "user").put("content", "Reply with OK only.")
                    )
                )
                root
            }
            ConfigKeys.PROVIDER_OPENAI_RESPONSES -> {
                root.put("input", "Reply with OK only.")
                root.put("max_output_tokens", 64)
                val effort = if (modeCfg.thinking == ConfigKeys.THINKING_OFF) "none" else modeCfg.thinking
                root.put("reasoning", JSONObject().put("effort", effort))
                if (systemPrompt != null) {
                    root.put("instructions", systemPrompt)
                }
                root
            }
            else -> {
                root.put("max_tokens", 64)
                root.put("temperature", modeCfg.temperature)
                if (modeCfg.thinking in listOf(
                        ConfigKeys.THINKING_LOW,
                        ConfigKeys.THINKING_MEDIUM,
                        ConfigKeys.THINKING_HIGH
                    )
                ) {
                    root.put("reasoning_effort", modeCfg.thinking)
                }
                val msgs = JSONArray()
                if (systemPrompt != null) {
                    msgs.put(JSONObject().put("role", "system").put("content", systemPrompt))
                }
                msgs.put(JSONObject().put("role", "user").put("content", "Reply with OK only."))
                root.put("messages", msgs)
                root
            }
        }
    }

    private fun extractReplySnippet(resp: String, provider: String): String {
        return try {
            val json = JSONObject(resp)
            when (provider) {
                ConfigKeys.PROVIDER_ANTHROPIC -> {
                    val content = json.optJSONArray("content")
                    var text: String? = null
                    if (content != null) {
                        for (i in 0 until content.length()) {
                            val block = content.optJSONObject(i)
                            if (block?.optString("type") == "text") {
                                text = block.optString("text")
                                break
                            }
                        }
                    }
                    text?.take(60)?.ifBlank { "响应正常" } ?: "响应正常"
                }
                ConfigKeys.PROVIDER_OPENAI_RESPONSES -> {
                    json.optString("output_text").ifBlank { "响应正常" }.take(60)
                }
                else -> {
                    json.optJSONArray("choices")
                        ?.optJSONObject(0)
                        ?.optJSONObject("message")
                        ?.optString("content")
                        ?.take(60) ?: "响应正常"
                }
            }
        } catch (_: Throwable) {
            resp.take(60).ifBlank { "响应正常" }
        }
    }
}
