package io.github.wahaya1122.xiaoaiopenai.hook.pipeline

import io.github.libxposed.api.XposedModule
import io.github.wahaya1122.xiaoaiopenai.data.HookState
import io.github.wahaya1122.xiaoaiopenai.domain.ThinkingLevel
import io.github.wahaya1122.xiaoaiopenai.hook.dexkit.HookLocator
import io.github.wahaya1122.xiaoaiopenai.hook.dexkit.LocatedMethod
import io.github.wahaya1122.xiaoaiopenai.hook.ipc.IntegrityRegistry
import io.github.wahaya1122.xiaoaiopenai.log.ModuleLogger
import io.github.wahaya1122.xiaoaiopenai.util.PromptUtils
import java.lang.ref.ReferenceQueue
import java.lang.ref.WeakReference
import java.lang.reflect.Method
import java.util.Collections

data class ThinkingRequestMeta(
    val level: ThinkingLevel,
    val anthropicForceTempOne: Boolean
)

class ThinkingParamsHook(private val module: XposedModule) {

    private val hookedMethods = Collections.synchronizedSet(HashSet<Method>())
    private val metaLock = Any()
    private val refQueue = ReferenceQueue<Any>()
    private val metaByKey = HashMap<IdentityWeakKey, ThinkingRequestMeta>()

    private class IdentityWeakKey(
        referent: Any,
        queue: ReferenceQueue<Any>?
    ) : WeakReference<Any>(referent, queue) {
        private val identityHash: Int = System.identityHashCode(referent)

        override fun hashCode(): Int = identityHash

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is IdentityWeakKey) return false
            val self = get()
            val that = other.get()
            return self != null && self === that
        }
    }

    private fun expungeStaleEntriesLocked() {
        while (true) {
            val polled = refQueue.poll() ?: break
            metaByKey.remove(polled)
        }
    }

    fun recordConfigMeta(configObj: Any, level: ThinkingLevel, anthropicForceTempOne: Boolean) {
        synchronized(metaLock) {
            expungeStaleEntriesLocked()
            metaByKey[IdentityWeakKey(configObj, refQueue)] = ThinkingRequestMeta(level, anthropicForceTempOne)
        }
    }

    private fun resolveMeta(llmConfigObj: Any?): ThinkingRequestMeta? {
        if (llmConfigObj != null) {
            synchronized(metaLock) {
                expungeStaleEntriesLocked()
                metaByKey[IdentityWeakKey(llmConfigObj, null)]?.let { return it }
            }
        }
        val fallbackLevel = IntegrityRegistry.lastThinkingLevel ?: return null
        return ThinkingRequestMeta(
            level = fallbackLevel,
            anthropicForceTempOne = IntegrityRegistry.lastAnthropicForceTempOne
        )
    }

    fun install(cl: ClassLoader, clsLlmConfig: Class<*>, clsProviderCompat: Class<*>) {
        val openAiThinking = HookLocator.locateOpenAiClientThinking(cl, clsLlmConfig, clsProviderCompat)
        val respThinking = HookLocator.locateResponsesClientThinking(cl, clsLlmConfig, clsProviderCompat)
        val inferredBuilder = openAiThinking?.method?.parameterTypes?.getOrNull(0)
            ?: respThinking?.method?.parameterTypes?.getOrNull(0)
        val jsonClasses = HookLocator.locateJsonBuilderClasses(cl, inferredBuilder)
        val builderCls = jsonClasses?.builderClass
        val helperCls = jsonClasses?.helperClass

        installOpenAiChatThinking(openAiThinking, builderCls, helperCls)
        installResponsesThinking(cl, respThinking, builderCls, helperCls)
        installAnthropicThinking(cl, clsLlmConfig, builderCls, helperCls)
    }

    private fun installOpenAiChatThinking(
        located: LocatedMethod?,
        builderCls: Class<*>?,
        helperCls: Class<*>?
    ) {
        if (located == null || builderCls == null || helperCls == null) {
            IntegrityRegistry.record(
                "07_think_openai",
                "OpenAI Chat 思考强度控制",
                "DexKit:openai_thinking",
                HookState.FAILED,
                "未定位到 OpenAIClient 思考参数方法"
            )
            return
        }
        try {
            val putStr = helperCls.getMethod("put", builderCls, String::class.java, String::class.java)
            if (hookedMethods.add(located.method)) {
                module.hook(located.method).intercept { chain ->
                    val res = chain.proceed()
                    val wVar = chain.getArg(0)
                    val level = resolveMeta(chain.getArg(2))?.level
                    if (wVar != null && level != null && level.isEnabled) {
                        putStr.invoke(null, wVar, "reasoning_effort", level.wireId)
                        ModuleLogger.i("Thinking", "OpenAI reasoning_effort=${level.wireId}")
                    }
                    res
                }
            }
            IntegrityRegistry.record(
                "07_think_openai",
                "OpenAI Chat 思考强度控制",
                located.detail,
                HookState.OK,
                "注入 reasoning_effort (low/medium/high)"
            )
        } catch (t: Throwable) {
            IntegrityRegistry.record(
                "07_think_openai",
                "OpenAI Chat 思考强度控制",
                located.detail,
                HookState.FAILED,
                t.message ?: "hook error"
            )
        }
    }

    private fun installResponsesThinking(
        cl: ClassLoader,
        located: LocatedMethod?,
        builderCls: Class<*>?,
        helperCls: Class<*>?
    ) {
        if (located == null || builderCls == null || helperCls == null) {
            IntegrityRegistry.record(
                "08_think_responses",
                "OpenAI Responses 思考强度控制",
                "DexKit:responses_thinking",
                HookState.FAILED,
                "未定位到 OpenAIResponsesClient 思考参数方法"
            )
            return
        }
        try {
            val putStr = helperCls.getMethod("put", builderCls, String::class.java, String::class.java)
            val wCtor = builderCls.getConstructor()
            val wBuild = builderCls.getMethod("build")
            val jsonElemCls = Class.forName("kotlinx.serialization.json.JsonElement", false, cl)
            val wPutElem = builderCls.getMethod("put", String::class.java, jsonElemCls)

            if (hookedMethods.add(located.method)) {
                module.hook(located.method).intercept { chain ->
                    val res = chain.proceed()
                    val wVar = chain.getArg(0)
                    val effort = resolveMeta(chain.getArg(2))?.level?.responsesEffort
                    if (wVar != null && effort != null) {
                        val subBuilder = wCtor.newInstance()
                        putStr.invoke(null, subBuilder, "effort", effort)
                        wPutElem.invoke(wVar, "reasoning", wBuild.invoke(subBuilder))
                        ModuleLogger.i("Thinking", "Responses reasoning.effort=$effort")
                    }
                    res
                }
            }
            IntegrityRegistry.record(
                "08_think_responses",
                "OpenAI Responses 思考强度控制",
                located.detail,
                HookState.OK,
                "按需注入 reasoning.effort (low/medium/high)"
            )
        } catch (t: Throwable) {
            IntegrityRegistry.record(
                "08_think_responses",
                "OpenAI Responses 思考强度控制",
                located.detail,
                HookState.FAILED,
                t.message ?: "hook error"
            )
        }
    }

    private fun installAnthropicThinking(
        cl: ClassLoader,
        clsLlmConfig: Class<*>,
        builderCls: Class<*>?,
        helperCls: Class<*>?
    ) {
        val located = HookLocator.locateAnthropicBuildRequest(cl, clsLlmConfig)
        if (located == null || builderCls == null || helperCls == null) {
            IntegrityRegistry.record(
                "09_think_anthropic",
                "Anthropic 协议与扩展思考支持",
                "DexKit:anthropic_request",
                HookState.FAILED,
                "未定位到 AnthropicClient 请求构建方法"
            )
            return
        }
        try {
            val putStr = helperCls.getMethod("put", builderCls, String::class.java, String::class.java)
            val putNum = helperCls.getMethod("put", builderCls, String::class.java, Number::class.java)
            val wCtor = builderCls.getConstructor()
            val wBuild = builderCls.getMethod("build")
            val jsonElemCls = Class.forName("kotlinx.serialization.json.JsonElement", false, cl)
            val jsonObjCls = Class.forName("kotlinx.serialization.json.JsonObject", false, cl)
            val wPutElem = builderCls.getMethod("put", String::class.java, jsonElemCls)

            if (hookedMethods.add(located.method)) {
                module.hook(located.method).intercept { chain ->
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
                        if (k == "thinking" || k == "max_tokens" || k == "top_p") continue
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
            }
            IntegrityRegistry.record(
                "09_think_anthropic",
                "Anthropic 协议与扩展思考支持",
                located.detail,
                HookState.OK,
                "注入 thinking.budget_tokens、移除冲突 top_p 并校验 max_tokens > budget"
            )
        } catch (t: Throwable) {
            IntegrityRegistry.record(
                "09_think_anthropic",
                "Anthropic 协议与扩展思考支持",
                located.detail,
                HookState.FAILED,
                t.message ?: "hook error"
            )
        }
    }
}
