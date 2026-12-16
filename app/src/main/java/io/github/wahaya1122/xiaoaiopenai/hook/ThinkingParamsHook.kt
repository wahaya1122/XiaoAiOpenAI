package io.github.wahaya1122.xiaoaiopenai.hook

import io.github.libxposed.api.XposedModule
import io.github.wahaya1122.xiaoaiopenai.config.ConfigKeys
import io.github.wahaya1122.xiaoaiopenai.log.ModuleLogger
import io.github.wahaya1122.xiaoaiopenai.util.PromptUtils
import java.util.Collections

data class ThinkingRequestMeta(
    val level: String,
    val anthropicForceTempOne: Boolean
)

class ThinkingParamsHook(private val module: XposedModule) {

    private val hookedMethods = Collections.synchronizedSet(HashSet<java.lang.reflect.Method>())
    private val maxCacheEntries = 256
    private val thinkingByConfigId: MutableMap<Int, ThinkingRequestMeta> = Collections.synchronizedMap(
        object : LinkedHashMap<Int, ThinkingRequestMeta>(maxCacheEntries, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, ThinkingRequestMeta>?): Boolean {
                return size > maxCacheEntries
            }
        }
    )

    fun recordConfigMeta(configObj: Any, level: String, anthropicForceTempOne: Boolean) {
        thinkingByConfigId[System.identityHashCode(configObj)] = ThinkingRequestMeta(level, anthropicForceTempOne)
    }

    private fun resolveMeta(llmConfigObj: Any?): ThinkingRequestMeta? {
        if (llmConfigObj != null) {
            thinkingByConfigId[System.identityHashCode(llmConfigObj)]?.let { return it }
        }
        val fallbackLevel = IntegrityRegistry.lastThinking.takeIf { it != "-" } ?: return null
        return ThinkingRequestMeta(fallbackLevel, anthropicForceTempOne = true)
    }

    fun install(cl: ClassLoader, clsLlmConfig: Class<*>, clsProviderCompat: Class<*>) {
        val openAiThinking = HookLocator.locateOpenAiClientThinking(cl, clsLlmConfig, clsProviderCompat)
        val respThinking = HookLocator.locateResponsesClientThinking(cl, clsLlmConfig, clsProviderCompat)
        val inferredBuilder = openAiThinking?.method?.parameterTypes?.getOrNull(0)
            ?: respThinking?.method?.parameterTypes?.getOrNull(0)
        val jsonClasses = HookLocator.locateJsonBuilderClasses(cl, inferredBuilder)
        val u92wClass = jsonClasses?.builderClass
        val u92kClass = jsonClasses?.helperClass

        // 1. OpenAI Chat Completions
        if (openAiThinking != null && u92kClass != null) {
            try {
                val putStr = u92kClass.getMethod("put", u92wClass, String::class.java, String::class.java)
                if (hookedMethods.add(openAiThinking.method)) module.hook(openAiThinking.method).intercept { chain ->
                    val res = chain.proceed()
                    val wVar = chain.getArg(0)
                    val aVar = chain.getArg(2)
                    val level = resolveMeta(aVar)?.level
                    if (wVar != null && level in listOf(ConfigKeys.THINKING_LOW, ConfigKeys.THINKING_MEDIUM, ConfigKeys.THINKING_HIGH)) {
                        putStr.invoke(null, wVar, "reasoning_effort", level)
                        ModuleLogger.i("Thinking", "OpenAI reasoning_effort=$level")
                    }
                    res
                }
                IntegrityRegistry.record(
                    "07_think_openai",
                    "OpenAI Chat 思考强度控制",
                    openAiThinking.detail,
                    if (openAiThinking.usedFallback) HookState.FALLBACK else HookState.OK,
                    "注入 reasoning_effort (low/medium/high)"
                )
            } catch (t: Throwable) {
                IntegrityRegistry.record(
                    "07_think_openai",
                    "OpenAI Chat 思考强度控制",
                    openAiThinking.detail,
                    HookState.FAILED,
                    t.message ?: "hook error"
                )
            }
        } else {
            IntegrityRegistry.record(
                "07_think_openai",
                "OpenAI Chat 思考强度控制",
                "DexKit:openai_thinking",
                HookState.FAILED,
                "未定位到 OpenAIClient 思考参数方法"
            )
        }

        // 2. OpenAI Responses API
        if (respThinking != null && u92kClass != null && u92wClass != null) {
            try {
                val putStr = u92kClass.getMethod("put", u92wClass, String::class.java, String::class.java)
                val wCtor = u92wClass.getConstructor()
                val wBuild = u92wClass.getMethod("build")
                val jsonElemCls = Class.forName("kotlinx.serialization.json.JsonElement", false, cl)
                val wPutElem = u92wClass.getMethod("put", String::class.java, jsonElemCls)

                if (hookedMethods.add(respThinking.method)) module.hook(respThinking.method).intercept { chain ->
                    val res = chain.proceed()
                    val wVar = chain.getArg(0)
                    val aVar = chain.getArg(2)
                    val level = resolveMeta(aVar)?.level
                    if (wVar != null && level != null) {
                        val effort = if (level == ConfigKeys.THINKING_OFF) "none" else level
                        val subBuilder = wCtor.newInstance()
                        putStr.invoke(null, subBuilder, "effort", effort)
                        wPutElem.invoke(wVar, "reasoning", wBuild.invoke(subBuilder))
                        ModuleLogger.i("Thinking", "Responses reasoning.effort=$effort")
                    }
                    res
                }
                IntegrityRegistry.record(
                    "08_think_responses",
                    "OpenAI Responses 思考强度控制",
                    respThinking.detail,
                    if (respThinking.usedFallback) HookState.FALLBACK else HookState.OK,
                    "注入 reasoning.effort (none/low/medium/high)"
                )
            } catch (t: Throwable) {
                IntegrityRegistry.record(
                    "08_think_responses",
                    "OpenAI Responses 思考强度控制",
                    respThinking.detail,
                    HookState.FAILED,
                    t.message ?: "hook error"
                )
            }
        } else {
            IntegrityRegistry.record(
                "08_think_responses",
                "OpenAI Responses 思考强度控制",
                "DexKit:responses_thinking",
                HookState.FAILED,
                "未定位到 OpenAIResponsesClient 思考参数方法"
            )
        }

        // 3. Anthropic Messages API
        val anthropicReq = HookLocator.locateAnthropicBuildRequest(cl, clsLlmConfig)
        if (anthropicReq != null && u92kClass != null && u92wClass != null) {
            try {
                val putStr = u92kClass.getMethod("put", u92wClass, String::class.java, String::class.java)
                val putNum = u92kClass.getMethod("put", u92wClass, String::class.java, Number::class.java)
                val wCtor = u92wClass.getConstructor()
                val wBuild = u92wClass.getMethod("build")
                val jsonElemCls = Class.forName("kotlinx.serialization.json.JsonElement", false, cl)
                val jsonObjCls = Class.forName("kotlinx.serialization.json.JsonObject", false, cl)
                val wPutElem = u92wClass.getMethod("put", String::class.java, jsonElemCls)

                if (hookedMethods.add(anthropicReq.method)) module.hook(anthropicReq.method).intercept { chain ->
                    val origObj = chain.proceed() ?: return@intercept null
                    val meta = resolveMeta(chain.getArg(0)) ?: return@intercept origObj
                    @Suppress("UNCHECKED_CAST")
                    val origMap = origObj as? Map<String, Any?> ?: return@intercept origObj
                    val origMaxTokens = origMap["max_tokens"]?.toString()?.trim()?.toIntOrNull()
                    val adj = PromptUtils.computeAnthropicThinking(
                        level = meta.level,
                        origMaxTokens = origMaxTokens,
                        forceTempOne = meta.anthropicForceTempOne
                    ) ?: return@intercept origObj

                    val rootBuilder = wCtor.newInstance()
                    for ((k, v) in origMap) {
                        if (k == "thinking") continue
                        if (k == "max_tokens") continue
                        if (k == "temperature" && adj.shouldForceTempOne) continue
                        if (v != null) {
                            wPutElem.invoke(rootBuilder, k, v)
                        }
                    }
                    putNum.invoke(null, rootBuilder, "max_tokens", adj.adjustedMaxTokens)
                    if (adj.shouldForceTempOne) {
                        putNum.invoke(null, rootBuilder, "temperature", 1.0)
                    }
                    val thinkBuilder = wCtor.newInstance()
                    putStr.invoke(null, thinkBuilder, "type", "enabled")
                    putNum.invoke(null, thinkBuilder, "budget_tokens", adj.budgetTokens)
                    wPutElem.invoke(rootBuilder, "thinking", wBuild.invoke(thinkBuilder))
                    ModuleLogger.i(
                        "Thinking",
                        "Anthropic thinking budget_tokens=${adj.budgetTokens}, max_tokens=${adj.adjustedMaxTokens}, forceTemp1=${adj.shouldForceTempOne}"
                    )
                    jsonObjCls.cast(wBuild.invoke(rootBuilder))
                }
                IntegrityRegistry.record(
                    "09_think_anthropic",
                    "Anthropic 协议与扩展思考支持",
                    anthropicReq.detail,
                    if (anthropicReq.usedFallback) HookState.FALLBACK else HookState.OK,
                    "注入 thinking.budget_tokens 并校验 max_tokens > budget"
                )
            } catch (t: Throwable) {
                IntegrityRegistry.record(
                    "09_think_anthropic",
                    "Anthropic 协议与扩展思考支持",
                    anthropicReq.detail,
                    HookState.FAILED,
                    t.message ?: "hook error"
                )
            }
        } else {
            IntegrityRegistry.record(
                "09_think_anthropic",
                "Anthropic 协议与扩展思考支持",
                "DexKit:anthropic_request",
                HookState.FAILED,
                "未定位到 AnthropicClient 请求构建方法"
            )
        }
    }
}
