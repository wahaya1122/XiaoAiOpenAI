package io.github.wahaya1122.xiaoaiopenai.hook.pipeline

import java.lang.reflect.Constructor
import java.lang.reflect.Field
import java.lang.reflect.Method

class LlmConfigAccessor(private val clsLlmConfig: Class<*>) {

    private val gModel = findGetter("getModel", "component1", "a")
    private val gTemp = findGetter("getTemperature", "component2", "b")
    private val gMaxTokens = findGetter("getMaxTokens", "component3", "c")
    private val gTopP = findGetter("getTopP", "component4", "d")
    private val gBaseUrl = findGetter("getBaseUrl", "component5", "e")
    private val gModelProviderId = findGetter("getModelProviderId", "component6", "f")
    private val gSystemPrompt = findGetter("getSystemPrompt", "component7", "g")
    private val gApiKey = findGetter("getApiKey", "component8", "h")
    private val gEnableThinking = findGetter("getEnableThinking", "component9", "i")
    private val gProvider = findGetter("getProvider", "component10", "j")
    private val gSourceModelId = findGetter("getSourceModelId", "component11", "k")
    private val gHasAgentOverrides = findGetter("getHasAgentOverrides", "component12", "l")
    private val gProviderCompat = findGetter("getProviderCompat", "component13", "m")
    private val gBillingId = findGetter("getBillingId", "component14", "n")
    private val gIsFirstQuery = findGetter("isFirstQuery", "component15", "o")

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

    private fun findGetter(methodName: String, componentName: String, fallbackField: String): Reader {
        val named = runCatching {
            clsLlmConfig.getDeclaredMethod(methodName).apply { isAccessible = true }
        }.getOrNull()
        if (named != null) return Reader.MethodReader(named)

        val comp = runCatching {
            clsLlmConfig.getDeclaredMethod(componentName).apply { isAccessible = true }
        }.getOrNull()
        if (comp != null) return Reader.MethodReader(comp)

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
