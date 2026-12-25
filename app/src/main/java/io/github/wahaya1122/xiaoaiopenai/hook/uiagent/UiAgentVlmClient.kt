package io.github.wahaya1122.xiaoaiopenai.hook.uiagent

import io.github.wahaya1122.xiaoaiopenai.domain.Protocol
import io.github.wahaya1122.xiaoaiopenai.domain.ResolvedUiAgentConfig
import io.github.wahaya1122.xiaoaiopenai.util.PromptUtils
import io.github.wahaya1122.xiaoaiopenai.util.UrlUtils
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean

data class VlmCallResult(
    val success: Boolean,
    val text: String = "",
    val errorMessage: String = "",
    val httpCode: Int = 0,
    val latencyMs: Long = 0L
)

object UiAgentVlmClient {
    private const val ANTHROPIC_VERSION = "2023-06-01"
    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 60_000

    fun requestNextStep(
        cfg: ResolvedUiAgentConfig,
        systemPrompt: String,
        userPrompt: String,
        jpegBase64: String,
        cancelSignal: AtomicBoolean,
        onActiveConnection: (HttpURLConnection?) -> Unit = {}
    ): VlmCallResult {
        if (cancelSignal.get()) {
            return VlmCallResult(success = false, errorMessage = "任务已取消")
        }
        val endpoint = UrlUtils.buildEndpoint(cfg.baseUrl, cfg.protocol)
        val payload = buildVisionRequestPayload(cfg, systemPrompt, userPrompt, jpegBase64)
        val startMs = System.currentTimeMillis()
        var conn: HttpURLConnection? = null
        try {
            val trimmedKey = cfg.apiKey.trim()
            conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                doOutput = true
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Content-Type", "application/json")
                if (cfg.protocol == Protocol.ANTHROPIC) {
                    if (trimmedKey.isNotEmpty()) {
                        setRequestProperty("x-api-key", trimmedKey)
                    }
                    setRequestProperty("anthropic-version", ANTHROPIC_VERSION)
                } else if (trimmedKey.isNotEmpty()) {
                    setRequestProperty("Authorization", "Bearer $trimmedKey")
                }
            }
            onActiveConnection(conn)
            if (cancelSignal.get()) {
                return VlmCallResult(
                    success = false,
                    errorMessage = "任务已取消",
                    latencyMs = System.currentTimeMillis() - startMs
                )
            }
            conn.outputStream.use { os ->
                os.write(payload.toString().toByteArray(Charsets.UTF_8))
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val respText = stream?.use {
                BufferedReader(InputStreamReader(it, Charsets.UTF_8)).readText()
            }.orEmpty()
            val latency = System.currentTimeMillis() - startMs
            if (cancelSignal.get()) {
                return VlmCallResult(false, errorMessage = "任务已取消", httpCode = code, latencyMs = latency)
            }
            if (code !in 200..299) {
                return VlmCallResult(
                    success = false,
                    errorMessage = "HTTP $code: ${respText.take(260)}",
                    httpCode = code,
                    latencyMs = latency
                )
            }
            val text = extractModelText(respText, cfg.protocol).orEmpty()
            return if (text.isBlank()) {
                VlmCallResult(
                    success = false,
                    errorMessage = "模型返回内容为空",
                    httpCode = code,
                    latencyMs = latency
                )
            } else {
                VlmCallResult(
                    success = true,
                    text = text,
                    httpCode = code,
                    latencyMs = latency
                )
            }
        } catch (t: Throwable) {
            val latency = System.currentTimeMillis() - startMs
            val msg = if (cancelSignal.get()) {
                "任务已取消"
            } else {
                "请求异常：${t.javaClass.simpleName}: ${t.message}"
            }
            return VlmCallResult(success = false, errorMessage = msg, latencyMs = latency)
        } finally {
            onActiveConnection(null)
            runCatching { conn?.disconnect() }
        }
    }

    internal fun buildVisionRequestPayload(
        cfg: ResolvedUiAgentConfig,
        systemPrompt: String,
        userPrompt: String,
        jpegBase64: String
    ): JSONObject {
        val dataUrl = "data:image/jpeg;base64,$jpegBase64"
        val root = JSONObject()
            .put("model", cfg.model)
            .put("stream", false)

        return when (cfg.protocol) {
            Protocol.OPENAI_CHAT -> {
                root.put("max_tokens", if (cfg.thinking.isEnabled) 2048 else 768)
                root.put("temperature", cfg.temperature)
                if (cfg.thinking.isEnabled) {
                    root.put("reasoning_effort", cfg.thinking.wireId)
                }
                val userContent = JSONArray()
                    .put(JSONObject().put("type", "text").put("text", userPrompt))
                    .put(
                        JSONObject()
                            .put("type", "image_url")
                            .put("image_url", JSONObject().put("url", dataUrl))
                    )
                val messages = JSONArray()
                if (systemPrompt.isNotBlank()) {
                    messages.put(JSONObject().put("role", "system").put("content", systemPrompt))
                }
                messages.put(JSONObject().put("role", "user").put("content", userContent))
                root.put("messages", messages)
            }

            Protocol.OPENAI_RESPONSES -> {
                if (systemPrompt.isNotBlank()) {
                    root.put("instructions", systemPrompt)
                }
                root.put("max_output_tokens", if (cfg.thinking.isEnabled) 2048 else 768)
                val effort = cfg.thinking.responsesEffort
                if (effort != null) {
                    root.put("reasoning", JSONObject().put("effort", effort))
                }
                val userContent = JSONArray()
                    .put(JSONObject().put("type", "input_text").put("text", userPrompt))
                    .put(
                        JSONObject()
                            .put("type", "input_image")
                            .put("image_url", dataUrl)
                    )
                root.put(
                    "input",
                    JSONArray().put(
                        JSONObject()
                            .put("role", "user")
                            .put("content", userContent)
                    )
                )
            }

            Protocol.ANTHROPIC -> {
                val origMaxTokens = if (cfg.thinking.isEnabled) 2048 else 768
                val adj = PromptUtils.computeAnthropicThinking(
                    level = cfg.thinking,
                    origMaxTokens = origMaxTokens,
                    forceTempOne = cfg.anthropicForceTempOne
                )
                if (adj != null) {
                    root.put("max_tokens", adj.adjustedMaxTokens)
                    root.put(
                        "thinking",
                        JSONObject()
                            .put("type", "enabled")
                            .put("budget_tokens", adj.budgetTokens)
                    )
                    root.put("temperature", if (adj.shouldForceTempOne) 1.0 else cfg.temperature)
                } else {
                    root.put("max_tokens", origMaxTokens)
                    root.put("temperature", cfg.temperature)
                }
                if (systemPrompt.isNotBlank()) {
                    root.put("system", systemPrompt)
                }
                val userContent = JSONArray()
                    .put(
                        JSONObject()
                            .put("type", "image")
                            .put(
                                "source",
                                JSONObject()
                                    .put("type", "base64")
                                    .put("media_type", "image/jpeg")
                                    .put("data", jpegBase64)
                            )
                    )
                    .put(JSONObject().put("type", "text").put("text", userPrompt))
                root.put(
                    "messages",
                    JSONArray().put(
                        JSONObject()
                            .put("role", "user")
                            .put("content", userContent)
                    )
                )
            }
        }
    }

    internal fun extractModelText(respBody: String, protocol: Protocol): String? {
        return try {
            val json = JSONObject(respBody)
            when (protocol) {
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
        } catch (_: Throwable) {
            null
        }
    }

    private fun extractAnthropicText(json: JSONObject): String? {
        val content = json.optJSONArray("content") ?: return null
        val sb = StringBuilder()
        for (i in 0 until content.length()) {
            val block = content.optJSONObject(i) ?: continue
            if (block.optString("type") == "text") {
                val text = block.optString("text")
                if (text.isNotEmpty()) sb.append(text)
            }
        }
        return sb.toString().takeIf { it.isNotBlank() }
    }

    private fun extractResponsesText(json: JSONObject): String? {
        val direct = json.optString("output_text")
        if (direct.isNotBlank()) return direct
        val output = json.optJSONArray("output") ?: return null
        val sb = StringBuilder()
        for (i in 0 until output.length()) {
            val item = output.optJSONObject(i) ?: continue
            val content = item.optJSONArray("content") ?: continue
            for (j in 0 until content.length()) {
                val part = content.optJSONObject(j) ?: continue
                val text = part.optString("text")
                if (text.isNotEmpty()) sb.append(text)
            }
        }
        return sb.toString().takeIf { it.isNotBlank() }
    }
}
