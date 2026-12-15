package io.github.wahaya1122.xiaoaiopenai.net

import io.github.wahaya1122.xiaoaiopenai.config.ConfigKeys
import io.github.wahaya1122.xiaoaiopenai.config.ModeModelConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

data class TestResult(
    val success: Boolean,
    val message: String
)

object ApiTester {
    suspend fun testConnection(cfg: ModeModelConfig): TestResult = withContext(Dispatchers.IO) {
        if (cfg.apiKey.isBlank()) {
            return@withContext TestResult(false, "请先填写 API Key")
        }
        if (cfg.model.isBlank()) {
            return@withContext TestResult(false, "请先填写模型名称")
        }
        val endpoint = buildEndpoint(cfg.baseUrl, cfg.provider)
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 12_000
                readTimeout = 20_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                if (cfg.provider == ConfigKeys.PROVIDER_ANTHROPIC) {
                    setRequestProperty("x-api-key", cfg.apiKey)
                    setRequestProperty("anthropic-version", "2023-06-01")
                } else {
                    setRequestProperty("Authorization", "Bearer ${cfg.apiKey}")
                }
            }

            val body = buildPayload(cfg)
            conn.outputStream.use { os ->
                os.write(body.toString().toByteArray(Charsets.UTF_8))
            }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val respText = stream?.use {
                BufferedReader(InputStreamReader(it, Charsets.UTF_8)).readText()
            }.orEmpty()

            if (code in 200..299) {
                val replySnippet = extractReplySnippet(respText, cfg.provider)
                TestResult(true, "HTTP $code 连接成功：$replySnippet")
            } else {
                TestResult(false, "HTTP $code 错误：${respText.take(240)}")
            }
        } catch (t: Throwable) {
            TestResult(false, "请求异常：${t.javaClass.simpleName}: ${t.message}")
        } finally {
            conn?.disconnect()
        }
    }

    private fun buildEndpoint(rawBase: String, provider: String): String {
        var url = rawBase.trim().trimEnd('/')
        if (url.isEmpty()) {
            url = if (provider == ConfigKeys.PROVIDER_ANTHROPIC) {
                ConfigKeys.DEFAULT_ANTHROPIC_URL
            } else {
                ConfigKeys.DEFAULT_OPENAI_URL
            }
        }
        val path = try {
            URI(url).path ?: ""
        } catch (_: Throwable) {
            ""
        }
        return when (provider) {
            ConfigKeys.PROVIDER_ANTHROPIC -> {
                url = url.removeSuffix("/v1/messages").removeSuffix("/messages").trimEnd('/')
                if (path.isEmpty() || path == "/") "$url/v1/messages" else "$url/messages"
            }
            ConfigKeys.PROVIDER_OPENAI_RESPONSES -> {
                url = url.removeSuffix("/responses").trimEnd('/')
                if (path.isEmpty() || path == "/") "$url/v1/responses" else "$url/responses"
            }
            else -> {
                url = url.removeSuffix("/chat/completions").trimEnd('/')
                if (path.isEmpty() || path == "/") "$url/v1/chat/completions" else "$url/chat/completions"
            }
        }
    }

    private fun buildPayload(cfg: ModeModelConfig): JSONObject {
        val root = JSONObject()
        root.put("model", cfg.model)
        root.put("stream", false)
        return when (cfg.provider) {
            ConfigKeys.PROVIDER_ANTHROPIC -> {
                root.put("max_tokens", 32)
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
                root.put("max_output_tokens", 32)
                root
            }
            else -> {
                root.put("max_tokens", 32)
                root.put(
                    "messages",
                    JSONArray().put(
                        JSONObject().put("role", "user").put("content", "Reply with OK only.")
                    )
                )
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
                    content?.optJSONObject(0)?.optString("text")?.take(60) ?: "响应正常"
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
