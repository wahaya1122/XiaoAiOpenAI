package io.github.wahaya1122.xiaoaiopenai.hook

import java.lang.reflect.Constructor
import java.lang.reflect.Field
import java.lang.reflect.Method

class LlmConfigAccessor(private val clsLlmConfig: Class<*>) {

    private val gModel = findGetter("getModel", "a")
    private val gTemp = findGetter("getTemperature", "b")
    private val gMaxTokens = findGetter("getMaxTokens", "c")
    private val gTopP = findGetter("getTopP", "d")
    private val gBaseUrl = findGetter("getBaseUrl", "e")
    private val gModelProviderId = findGetter("getModelProviderId", "f")
    private val gSystemPrompt = findGetter("getSystemPrompt", "g")
    private val gApiKey = findGetter("getApiKey", "h")
    private val gEnableThinking = findGetter("getEnableThinking", "i")
    private val gProvider = findGetter("getProvider", "j")
    private val gSourceModelId = findGetter("getSourceModelId", "k")
    private val gHasAgentOverrides = findGetter("getHasAgentOverrides", "l")
    private val gProviderCompat = findGetter("getProviderCompat", "m")
    private val gBillingId = findGetter("getBillingId", "n")
    private val gIsFirstQuery = findGetter("isFirstQuery", "o")

    private val ctor15: Constructor<*> = clsLlmConfig.constructors.first { ctor ->
        val pts = ctor.parameterTypes
        pts.size == 15 &&
            pts[0] == String::class.java &&
            pts[1] == Double::class.javaPrimitiveType &&
            pts[2] == Integer::class.java &&
            pts[3] == Double::class.javaPrimitiveType
    }

    private sealed interface Reader {
        fun read(obj: Any): Any?
        class MethodReader(private val m: Method) : Reader {
            override fun read(obj: Any): Any? = m.invoke(obj)
        }
        class FieldReader(private val f: Field) : Reader {
            override fun read(obj: Any): Any? = f.get(obj)
        }
    }

    private fun findGetter(methodName: String, fallbackField: String): Reader {
        val m = try {
            clsLlmConfig.getDeclaredMethod(methodName).apply { isAccessible = true }
        } catch (_: Throwable) {
            null
        }
        if (m != null) return Reader.MethodReader(m)
        val f = clsLlmConfig.getDeclaredField(fallbackField).apply { isAccessible = true }
        return Reader.FieldReader(f)
    }

    fun getSystemPrompt(orig: Any): String = (gSystemPrompt.read(orig) as? String).orEmpty()

    fun cloneWithOverrides(
        orig: Any,
        model: String,
        temperature: Double,
        baseUrl: String,
        systemPrompt: String,
        apiKey: String,
        enableThinking: Boolean,
        provider: String,
        providerCompat: Any?
    ): Any {
        return ctor15.newInstance(
            model,
            temperature,
            gMaxTokens.read(orig),
            gTopP.read(orig),
            baseUrl,
            gModelProviderId.read(orig),
            systemPrompt,
            apiKey,
            enableThinking,
            provider,
            gSourceModelId.read(orig),
            gHasAgentOverrides.read(orig),
            providerCompat ?: gProviderCompat.read(orig),
            gBillingId.read(orig),
            gIsFirstQuery.read(orig)
        )
    }
}
