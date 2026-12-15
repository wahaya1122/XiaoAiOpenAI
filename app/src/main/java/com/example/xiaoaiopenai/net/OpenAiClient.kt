package com.example.xiaoaiopenai.net

import com.example.xiaoaiopenai.config.OpenAiConfig
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets

data class ChatMessage(
    val role: String,
    val content: String
)

interface StreamCallback {
    fun onReasoningDelta(delta: String)
    fun onContentDelta(delta: String)
    fun onComplete(fullContent: String)
    fun onError(message: String)
}

object OpenAiClient {

    fun buildChatCompletionsUrl(baseUrl: String): String {
        val trimmed = baseUrl.trim().trimEnd('/')
        return when {
            trimmed.endsWith("/chat/completions") -> trimmed
            trimmed.endsWith("/v1") -> "$trimmed/chat/completions"
            else -> "$trimmed/v1/chat/completions"
        }
    }

    fun streamChatCompletion(
        config: OpenAiConfig,
        history: List<ChatMessage>,
        userQuery: String,
        callback: StreamCallback
    ) {
        if (config.apiKey.isBlank()) {
            callback.onError("未配置 API Key，请先在「小爱 OpenAI 桥接」应用内填写。")
            return
        }
        val endpoint = buildChatCompletionsUrl(config.baseUrl)
        var conn: HttpURLConnection? = null
        try {
            val url = URL(endpoint)
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15_000
                readTimeout = 60_000
                doInput = true
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("Accept", "text/event-stream")
                setRequestProperty("Authorization", "Bearer ${config.apiKey.trim()}")
            }

            val messages = JSONArray()
            if (config.systemPrompt.isNotBlank()) {
                messages.put(JSONObject().apply {
                    put("role", "system")
                    put("content", config.systemPrompt.trim())
                })
            }
            for (msg in history) {
                messages.put(JSONObject().apply {
                    put("role", msg.role)
                    put("content", msg.content)
                })
            }
            messages.put(JSONObject().apply {
                put("role", "user")
                put("content", userQuery)
            })

            val body = JSONObject().apply {
                put("model", config.model.trim().ifEmpty { "gpt-4o-mini" })
                put("messages", messages)
                put("stream", true)
                put("temperature", config.temperature)
            }

            OutputStreamWriter(conn.outputStream, StandardCharsets.UTF_8).use { writer ->
                writer.write(body.toString())
                writer.flush()
            }

            val code = conn.responseCode
            if (code !in 200..299) {
                val errBody = conn.errorStream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() }
                    ?: "HTTP $code"
                callback.onError("HTTP $code: ${errBody.take(300)}")
                return
            }

            val fullContent = StringBuilder()
            BufferedReader(InputStreamReader(conn.inputStream, StandardCharsets.UTF_8)).use { reader ->
                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    val raw = line?.trim() ?: continue
                    if (raw.isEmpty() || raw.startsWith(":")) continue
                    if (!raw.startsWith("data:")) continue
                    val data = raw.removePrefix("data:").trim()
                    if (data == "[DONE]") break

                    try {
                        val json = JSONObject(data)
                        val choices = json.optJSONArray("choices") ?: continue
                        if (choices.length() == 0) continue
                        val delta = choices.getJSONObject(0).optJSONObject("delta") ?: continue

                        val reasoning = delta.optString("reasoning_content", "")
                        if (reasoning.isNotEmpty() && reasoning != "null") {
                            callback.onReasoningDelta(reasoning)
                        }

                        val content = delta.optString("content", "")
                        if (content.isNotEmpty() && content != "null") {
                            fullContent.append(content)
                            callback.onContentDelta(content)
                        }
                    } catch (_: Throwable) {
                        // Ignore malformed SSE chunks
                    }
                }
            }
            callback.onComplete(fullContent.toString())
        } catch (t: Throwable) {
            callback.onError(t.message ?: t.javaClass.simpleName)
        } finally {
            conn?.disconnect()
        }
    }

    fun testConnection(config: OpenAiConfig): Result<String> {
        if (config.apiKey.isBlank()) {
            return Result.failure(IllegalArgumentException("API Key 不能为空"))
        }
        val endpoint = buildChatCompletionsUrl(config.baseUrl)
        var conn: HttpURLConnection? = null
        return try {
            val start = System.currentTimeMillis()
            conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 12_000
                readTimeout = 20_000
                doInput = true
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("Authorization", "Bearer ${config.apiKey.trim()}")
            }
            val body = JSONObject().apply {
                put("model", config.model.trim().ifEmpty { "gpt-4o-mini" })
                put("messages", JSONArray().apply {
                    put(JSONObject().apply {
                        put("role", "user")
                        put("content", "Hi, reply with OK only.")
                    })
                })
                put("max_tokens", 16)
                put("stream", false)
            }
            OutputStreamWriter(conn.outputStream, StandardCharsets.UTF_8).use {
                it.write(body.toString())
                it.flush()
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() }.orEmpty()
            val cost = System.currentTimeMillis() - start
            if (code in 200..299) {
                val json = JSONObject(text)
                val reply = json.optJSONArray("choices")
                    ?.optJSONObject(0)
                    ?.optJSONObject("message")
                    ?.optString("content", "")
                    .orEmpty()
                Result.success("连接成功 (${cost}ms): ${reply.trim().ifEmpty { "OK" }}")
            } else {
                Result.failure(RuntimeException("HTTP $code: ${text.take(200)}"))
            }
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            conn?.disconnect()
        }
    }
}
