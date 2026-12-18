package io.github.wahaya1122.xiaoaiopenai.domain

enum class Protocol(
    val wireId: String,
    val displayName: String,
    val defaultBaseUrl: String
) {
    OPENAI_CHAT(
        wireId = "openai",
        displayName = "OpenAI Chat",
        defaultBaseUrl = "https://api.openai.com/v1"
    ),
    OPENAI_RESPONSES(
        wireId = "openai-responses",
        displayName = "OpenAI Responses",
        defaultBaseUrl = "https://api.openai.com/v1"
    ),
    ANTHROPIC(
        wireId = "anthropic",
        displayName = "Anthropic",
        defaultBaseUrl = "https://api.anthropic.com"
    );

    companion object {
        fun fromWireId(raw: String?): Protocol {
            val normalized = raw?.trim()?.lowercase().orEmpty()
            return entries.firstOrNull { it.wireId == normalized } ?: OPENAI_CHAT
        }
    }
}
