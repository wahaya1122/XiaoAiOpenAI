package io.github.wahaya1122.xiaoaiopenai.hook.pipeline

import io.github.libxposed.api.XposedModule
import io.github.wahaya1122.xiaoaiopenai.data.HookState
import io.github.wahaya1122.xiaoaiopenai.domain.ModuleConfig
import io.github.wahaya1122.xiaoaiopenai.hook.dexkit.HookLocator
import io.github.wahaya1122.xiaoaiopenai.hook.ipc.IntegrityRegistry
import io.github.wahaya1122.xiaoaiopenai.log.ModuleLogger
import io.github.wahaya1122.xiaoaiopenai.util.PromptUtils
import io.github.wahaya1122.xiaoaiopenai.util.UrlUtils
import java.lang.reflect.Method
import java.util.Collections

class LlmPipelineHook(
    private val module: XposedModule,
    private val loadConfig: () -> ModuleConfig,
    private val getCurrentModeName: () -> String,
    private val consumePendingVoiceLlmRequest: () -> Boolean,
    private val showToast: (String) -> Unit
) {
    private val hookedMethods = Collections.synchronizedSet(HashSet<Method>())
    private val thinkingParamsHook = ThinkingParamsHook(module)

    fun install(cl: ClassLoader) {
        val llmCfgLocated = HookLocator.locateLlmConfigClass(cl)
        val compatLocated = HookLocator.locateProviderCompatClass(cl)
        val dynLlmLocated = HookLocator.locateDynLlmClient(cl)

        if (llmCfgLocated == null || dynLlmLocated == null) {
            IntegrityRegistry.record(
                "06_dyn_llm",
                "内置多协议客户端 (DynLlmClient)",
                "DexKit:dyn_llm_stream",
                HookState.FAILED,
                "核心 LLM 配置类或路由方法定位失败"
            )
            return
        }

        val clsLlmConfig = llmCfgLocated.clazz
        try {
            val accessor = LlmConfigAccessor(clsLlmConfig)
            val defaultVisionCompat = compatLocated?.clazz?.let { compatCls ->
                runCatching {
                    compatCls.getDeclaredConstructor(
                        Boolean::class.javaPrimitiveType,
                        String::class.java,
                        Boolean::class.javaPrimitiveType
                    ).newInstance(false, "custom", true)
                }.getOrNull()
            }

            if (hookedMethods.add(dynLlmLocated.method)) {
                module.hook(dynLlmLocated.method).intercept { chain ->
                    val cfg = loadConfig()
                    ModuleLogger.loggingEnabled = cfg.loggingEnabled
                    val rawMode = getCurrentModeName()
                    val isVoiceRequest = consumePendingVoiceLlmRequest()
                    val modeName = if (isVoiceRequest) "VOICE" else rawMode
                    val resolved = if (isVoiceRequest) cfg.resolveForVoice() else cfg.resolveForMode(rawMode)

                    if (resolved == null) {
                        IntegrityRegistry.recordRequest(
                            modeName = modeName,
                            providerDisplay = "official",
                            model = "official",
                            thinkingLevel = null,
                            anthropicForceTempOne = cfg.anthropicForceTempOne
                        )
                        ModuleLogger.i(
                            "LLM",
                            "Mode=$modeName (raw=$rawMode, voice=$isVoiceRequest) enabled=${cfg.enabled} providers=${cfg.providers.size} -> official passthrough"
                        )
                        return@intercept chain.proceed()
                    }

                    val orig = chain.getArg(2) ?: return@intercept chain.proceed()
                    val origSysPrompt = accessor.getSystemPrompt(orig)
                    val mergedSysPrompt = PromptUtils.applyPromptReplace(
                        original = origSysPrompt,
                        replaceEnabled = resolved.promptReplaceEnabled,
                        replaceText = resolved.promptReplaceText
                    )
                    val normalizedBase = UrlUtils.normalizeBaseUrl(resolved.baseUrl, resolved.protocol)
                    val newCfg = accessor.cloneWithOverrides(
                        orig = orig,
                        model = resolved.model,
                        temperature = resolved.temperature,
                        baseUrl = normalizedBase,
                        systemPrompt = mergedSysPrompt,
                        apiKey = resolved.apiKey,
                        enableThinking = resolved.thinking.isEnabled,
                        provider = resolved.protocol.wireId,
                        providerCompat = defaultVisionCompat
                    )

                    thinkingParamsHook.recordConfigMeta(
                        configObj = newCfg,
                        level = resolved.thinking,
                        anthropicForceTempOne = cfg.anthropicForceTempOne
                    )
                    IntegrityRegistry.recordRequest(
                        modeName = modeName,
                        providerDisplay = "${resolved.providerName} (${resolved.protocol.wireId})",
                        model = resolved.model,
                        thinkingLevel = resolved.thinking,
                        anthropicForceTempOne = cfg.anthropicForceTempOne
                    )

                    ModuleLogger.i(
                        "LLM",
                        "Mode=$modeName provider=${resolved.providerName}(${resolved.protocol.wireId}) model=${resolved.model} thinking=${resolved.thinking.wireId} promptReplace=${resolved.promptReplaceEnabled} base=$normalizedBase"
                    )
                    if (cfg.debugToast) {
                        showToast("[$modeName] ${resolved.providerName} · ${resolved.model}")
                    }

                    val args = chain.args.toTypedArray()
                    args[2] = newCfg
                    chain.proceed(args)
                }
            }

            IntegrityRegistry.record(
                "06_dyn_llm",
                "内置多协议客户端 (DynLlmClient)",
                dynLlmLocated.detail,
                HookState.OK,
                "支持 OpenAI Chat / Responses / Anthropic 与提示词替换"
            )
        } catch (t: Throwable) {
            ModuleLogger.e("LLM", "Failed to hook DynLlmClient.streamCompletion", t)
            IntegrityRegistry.record(
                "06_dyn_llm",
                "内置多协议客户端 (DynLlmClient)",
                dynLlmLocated.detail,
                HookState.FAILED,
                t.message ?: "hook error"
            )
        }

        if (compatLocated != null) {
            thinkingParamsHook.install(cl, clsLlmConfig, compatLocated.clazz)
        }
    }
}
