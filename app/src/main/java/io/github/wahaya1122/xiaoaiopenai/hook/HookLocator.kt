package io.github.wahaya1122.xiaoaiopenai.hook

import android.content.Intent
import io.github.wahaya1122.xiaoaiopenai.log.ModuleLogger
import org.luckypray.dexkit.DexKitBridge
import java.lang.reflect.Method

data class LocatedClass(
    val clazz: Class<*>,
    val usedFallback: Boolean,
    val detail: String
)

data class LocatedMethod(
    val method: Method,
    val usedFallback: Boolean,
    val detail: String
)

data class JsonBuilderClasses(
    val builderClass: Class<*>,
    val helperClass: Class<*>,
    val usedFallback: Boolean,
    val detail: String
)

object HookLocator {

    private val lock = Any()

    @Volatile
    private var hostApkPath: String? = null

    @Volatile
    private var dexKitBridge: DexKitBridge? = null

    @Volatile
    private var dexKitAttempted: Boolean = false

    @Volatile
    private var openAiThinkingClass: Class<*>? = null

    @Volatile
    private var bypassCache: Boolean = false

    fun initSession(apkPath: String?, dataDir: String? = null, forceRescan: Boolean = false) {
        synchronized(lock) {
            hostApkPath = apkPath
            dexKitAttempted = false
            bypassCache = forceRescan
            try {
                dexKitBridge?.close()
            } catch (_: Throwable) {
            }
            dexKitBridge = null
            DexKitCache.init(apkPath, dataDir)
        }
    }

    private inline fun withClassCache(
        cacheKey: String,
        cl: ClassLoader,
        validator: (Class<*>) -> Boolean = { true },
        scan: (DexKitBridge) -> Class<*>?
    ): LocatedClass? {
        if (!bypassCache) {
            DexKitCache.getCachedClass(cacheKey, cl)?.takeIf(validator)?.let {
                return LocatedClass(it, false, "cache:${it.name}")
            }
        }
        val dk = getDexKit() ?: return null
        val found = scan(dk)?.takeIf(validator) ?: return null
        DexKitCache.putClass(cacheKey, found)
        return LocatedClass(found, false, "dexkit:${found.name}")
    }

    private inline fun withMethodCache(
        cacheKey: String,
        cl: ClassLoader,
        validator: (Method) -> Boolean = { true },
        scan: (DexKitBridge) -> Method?
    ): LocatedMethod? {
        if (!bypassCache) {
            DexKitCache.getCachedMethod(cacheKey, cl)?.takeIf(validator)?.let {
                return LocatedMethod(it, false, "cache:${it.declaringClass.name}.${it.name}")
            }
        }
        val dk = getDexKit() ?: return null
        val found = scan(dk)?.takeIf(validator) ?: return null
        found.isAccessible = true
        DexKitCache.putMethod(cacheKey, found)
        return LocatedMethod(found, false, "dexkit:${found.declaringClass.name}.${found.name}")
    }

    fun closeSession() {
        synchronized(lock) {
            bypassCache = false
            try {
                dexKitBridge?.close()
            } catch (_: Throwable) {
            } finally {
                dexKitBridge = null
            }
        }
    }

    private fun getDexKit(): DexKitBridge? {
        synchronized(lock) {
            dexKitBridge?.let { return it }
            if (dexKitAttempted) return null
            dexKitAttempted = true
            val path = hostApkPath
            if (path.isNullOrBlank()) {
                IntegrityRegistry.dexKitStatus = "不可用（未获取宿主 APK 路径）"
                return null
            }
            return try {
                System.loadLibrary("dexkit")
                DexKitBridge.create(path).also {
                    dexKitBridge = it
                    ModuleLogger.i("DexKit", "Initialized DexKitBridge for $path")
                }
            } catch (t: Throwable) {
                IntegrityRegistry.dexKitStatus = "DexKit 加载失败：${t.javaClass.simpleName}"
                ModuleLogger.w("DexKit", "DexKit init failed: ${t.message}")
                null
            }
        }
    }

    fun locateLlmConfigClass(cl: ClassLoader): LocatedClass? {
        val validator: (Class<*>) -> Boolean = { cls ->
            val names = cls.declaredMethods.map { it.name }.toSet()
            "getModel" in names && "getBaseUrl" in names && "getApiKey" in names && "getProvider" in names
        }
        return withClassCache("llm_config", cl, validator) { dk ->
            try {
                dk.findClass {
                    matcher {
                        usingStrings("LLMConfig(model=", "enableThinking=")
                    }
                }.mapNotNull { runCatching { it.getInstance(cl) }.getOrNull() }
                    .firstOrNull(validator)
            } catch (t: Throwable) {
                ModuleLogger.w("DexKit", "locateLlmConfigClass error: ${t.message}")
                null
            }
        }
    }

    fun locateProviderCompatClass(cl: ClassLoader): LocatedClass? {
        val validator: (Class<*>) -> Boolean = { cls ->
            cls.declaredMethods.any { it.name == "getThinkingFormat" }
        }
        return withClassCache("provider_compat", cl, validator) { dk ->
            try {
                dk.findClass {
                    matcher {
                        methods {
                            add { name = "getThinkingFormat" }
                        }
                    }
                }.mapNotNull { runCatching { it.getInstance(cl) }.getOrNull() }
                    .firstOrNull(validator)
            } catch (t: Throwable) {
                ModuleLogger.w("DexKit", "locateProviderCompatClass error: ${t.message}")
                null
            }
        }
    }

    fun locateDynLlmClient(cl: ClassLoader): LocatedMethod? {
        val validator: (Method) -> Boolean = {
            it.name == "streamCompletion" && it.parameterCount == 4
        }
        return withMethodCache("dyn_llm_stream", cl, validator) { dk ->
            try {
                dk.findMethod {
                    matcher {
                        declaredClass {
                            usingStrings("DynLlmClient", "openai-responses", "anthropic")
                        }
                        name = "streamCompletion"
                        paramCount = 4
                    }
                }.mapNotNull { runCatching { it.getMethodInstance(cl) }.getOrNull() }
                    .firstOrNull(validator)
            } catch (t: Throwable) {
                ModuleLogger.w("DexKit", "locateDynLlmClient error: ${t.message}")
                null
            }
        }
    }

    fun locateOpenAiClientThinking(
        cl: ClassLoader,
        llmConfigClass: Class<*>,
        providerCompatClass: Class<*>
    ): LocatedMethod? {
        val validator: (Method) -> Boolean = { m ->
            m.parameterCount == 3 &&
                m.returnType == Void.TYPE &&
                m.parameterTypes[1] == providerCompatClass &&
                m.parameterTypes[2] == llmConfigClass
        }
        val res = withMethodCache("openai_thinking", cl, validator) { dk ->
            try {
                // Pass 1: method directly references chat_template_kwargs or reasoning_effort
                for (kw in listOf("chat_template_kwargs", "reasoning_effort")) {
                    val m = dk.findMethod {
                        matcher {
                            usingStrings(kw)
                            paramCount = 3
                            returnType = "void"
                        }
                    }.mapNotNull { runCatching { it.getMethodInstance(cl) }.getOrNull() }
                        .firstOrNull(validator)
                    if (m != null) return@withMethodCache m
                }

                // Pass 2: class references chat_template_kwargs or chat/completions
                for (clsKw in listOf("chat_template_kwargs", "chat/completions")) {
                    val classes = dk.findClass {
                        matcher { usingStrings(clsKw) }
                    }.mapNotNull { runCatching { it.getInstance(cl) }.getOrNull() }
                    for (cls in classes) {
                        val m = cls.declaredMethods.firstOrNull(validator)
                        if (m != null) return@withMethodCache m
                    }
                }
                null
            } catch (t: Throwable) {
                ModuleLogger.w("DexKit", "locateOpenAiClientThinking error: ${t.message}")
                null
            }
        }
        openAiThinkingClass = res?.method?.declaringClass
        return res
    }

    fun locateResponsesClientThinking(
        cl: ClassLoader,
        llmConfigClass: Class<*>,
        providerCompatClass: Class<*>
    ): LocatedMethod? {
        val validator: (Method) -> Boolean = { m ->
            m.parameterCount == 3 &&
                m.returnType == Void.TYPE &&
                m.parameterTypes[1] == providerCompatClass &&
                m.parameterTypes[2] == llmConfigClass &&
                m.declaringClass != openAiThinkingClass
        }
        return withMethodCache("responses_thinking", cl, validator) { dk ->
            try {
                // Pass 1: method directly references effort or reasoning
                for (kw in listOf("effort", "reasoning")) {
                    val m = dk.findMethod {
                        matcher {
                            usingStrings(kw)
                            paramCount = 3
                            returnType = "void"
                        }
                    }.mapNotNull { runCatching { it.getMethodInstance(cl) }.getOrNull() }
                        .firstOrNull(validator)
                    if (m != null) return@withMethodCache m
                }

                // Pass 2: class references responses + reasoning/effort
                for (kws in listOf(listOf("responses", "reasoning"), listOf("responses", "effort"), listOf("reasoning", "effort"))) {
                    val classes = dk.findClass {
                        matcher { usingStrings(kws) }
                    }.mapNotNull { runCatching { it.getInstance(cl) }.getOrNull() }
                    for (cls in classes) {
                        val m = cls.declaredMethods.firstOrNull(validator)
                        if (m != null) return@withMethodCache m
                    }
                }
                null
            } catch (t: Throwable) {
                ModuleLogger.w("DexKit", "locateResponsesClientThinking error: ${t.message}")
                null
            }
        }
    }

    fun locateAnthropicBuildRequest(cl: ClassLoader, llmConfigClass: Class<*>): LocatedMethod? {
        val validator: (Method) -> Boolean = { m ->
            m.parameterCount == 4 &&
                m.parameterTypes[0] == llmConfigClass &&
                m.parameterTypes[1] == List::class.java &&
                m.parameterTypes[2] == List::class.java
        }
        return withMethodCache("anthropic_build_req", cl, validator) { dk ->
            try {
                dk.findMethod {
                    matcher {
                        declaredClass {
                            usingStrings("messages", "anthropic-version", "ephemeral")
                        }
                        usingStrings("ephemeral", "cache_control")
                        paramCount = 4
                        returnType = "kotlinx.serialization.json.JsonObject"
                    }
                }.mapNotNull { runCatching { it.getMethodInstance(cl) }.getOrNull() }
                    .firstOrNull(validator)
            } catch (t: Throwable) {
                ModuleLogger.w("DexKit", "locateAnthropicBuildRequest error: ${t.message}")
                null
            }
        }
    }

    fun locateJsonBuilderClasses(cl: ClassLoader, inferredBuilderClass: Class<*>?): JsonBuilderClasses? {
        val builderCls = inferredBuilderClass ?: withClassCache("json_object_builder", cl) { dk ->
            try {
                dk.findClass {
                    matcher {
                        methods {
                            add { name = "build"; returnType = "kotlinx.serialization.json.JsonObject"; paramCount = 0 }
                            add { name = "put"; paramTypes("java.lang.String", "kotlinx.serialization.json.JsonElement") }
                        }
                    }
                }.firstOrNull()?.getInstance(cl)
            } catch (t: Throwable) {
                ModuleLogger.w("DexKit", "locateJsonObjectBuilder error: ${t.message}")
                null
            }
        }?.clazz ?: return null

        val helper = withClassCache("json_builder_helper", cl) { dk ->
            try {
                dk.findClass {
                    matcher {
                        methods {
                            add {
                                name = "put"
                                paramTypes(builderCls.name, "java.lang.String", "java.lang.String")
                            }
                            add {
                                name = "put"
                                paramTypes(builderCls.name, "java.lang.String", "java.lang.Number")
                            }
                        }
                    }
                }.firstOrNull()?.getInstance(cl)
            } catch (t: Throwable) {
                ModuleLogger.w("DexKit", "locateJsonBuilderClasses error: ${t.message}")
                null
            }
        } ?: return null

        return JsonBuilderClasses(
            builderClass = builderCls,
            helperClass = helper.clazz,
            usedFallback = false,
            detail = "${builderCls.name}/${helper.clazz.name}"
        )
    }

    fun locateAiModeManager(cl: ClassLoader): LocatedMethod? {
        val validator: (Method) -> Boolean = { m ->
            m.name == "getCurrentMode" &&
                m.parameterCount == 0 &&
                java.lang.reflect.Modifier.isStatic(m.modifiers) &&
                !m.declaringClass.name.startsWith("com.xiaomi.ai.api.") &&
                (m.returnType.name.contains("Flow") || m.returnType.methods.any { it.name == "getValue" })
        }
        return withMethodCache("ai_mode_manager", cl, validator) { dk ->
            try {
                dk.findMethod {
                    matcher {
                        name = "getCurrentMode"
                        paramCount = 0
                    }
                }.mapNotNull { runCatching { it.getMethodInstance(cl) }.getOrNull() }
                    .firstOrNull(validator)
            } catch (t: Throwable) {
                ModuleLogger.w("DexKit", "locateAiModeManager error: ${t.message}")
                null
            }
        }
    }

    fun locateForceMainCheck(cl: ClassLoader): LocatedMethod? {
        val validator: (Method) -> Boolean = { m ->
            m.parameterCount == 2 &&
                m.parameterTypes[0] == String::class.java &&
                m.parameterTypes[1] == String::class.java &&
                m.returnType == java.lang.Boolean.TYPE
        }
        return withMethodCache("force_main_check", cl, validator) { dk ->
            try {
                dk.findMethod {
                    matcher {
                        usingStrings("FORCE_MAIN")
                        paramTypes("java.lang.String", "java.lang.String")
                        returnType = "boolean"
                    }
                }.mapNotNull { runCatching { it.getMethodInstance(cl) }.getOrNull() }
                    .firstOrNull(validator)
            } catch (t: Throwable) {
                ModuleLogger.w("DexKit", "locateForceMainCheck error: ${t.message}")
                null
            }
        }
    }

    fun locateEngineResolver(cl: ClassLoader): LocatedMethod? {
        val validator: (Method) -> Boolean = { m ->
            m.name == "resolveEngineId" &&
                m.parameterCount >= 1 &&
                m.returnType == String::class.java
        }
        return withMethodCache("engine_resolver", cl, validator) { dk ->
            try {
                val strategyMethods = dk.findMethod {
                    matcher {
                        declaredClass {
                            usingStrings("MiClawRoutingStrategy")
                        }
                        name = "resolveEngineId"
                        returnType = "java.lang.String"
                    }
                }.mapNotNull { runCatching { it.getMethodInstance(cl) }.getOrNull() }
                    .filter(validator)
                if (strategyMethods.isNotEmpty()) {
                    return@withMethodCache strategyMethods.maxByOrNull { it.parameterCount }
                }

                val taggedMethods = dk.findMethod {
                    matcher {
                        usingStrings("resolveEngineId:")
                        name = "resolveEngineId"
                        returnType = "java.lang.String"
                    }
                }.mapNotNull { runCatching { it.getMethodInstance(cl) }.getOrNull() }
                    .filter(validator)
                if (taggedMethods.isNotEmpty()) {
                    return@withMethodCache taggedMethods.maxByOrNull { it.parameterCount }
                }

                dk.findMethod {
                    matcher {
                        name = "resolveEngineId"
                        returnType = "java.lang.String"
                    }
                }.mapNotNull { runCatching { it.getMethodInstance(cl) }.getOrNull() }
                    .filter(validator)
                    .maxByOrNull { it.parameterCount }
            } catch (t: Throwable) {
                ModuleLogger.w("DexKit", "locateEngineResolver error: ${t.message}")
                null
            }
        }
    }

    fun locateVoiceSpeechStart(cl: ClassLoader): LocatedMethod? {
        val validator: (Method) -> Boolean = { m ->
            m.parameterCount == 2 &&
                m.parameterTypes[0] == String::class.java &&
                m.parameterTypes[1] == Intent::class.java
        }
        return withMethodCache("voice_speech_start", cl, validator) { dk ->
            try {
                for (kw in listOf("start speech request by voice", "start speech request", "engineId=main")) {
                    val m = dk.findMethod {
                        matcher {
                            usingStrings(kw)
                            paramTypes("java.lang.String", "android.content.Intent")
                        }
                    }.mapNotNull { runCatching { it.getMethodInstance(cl) }.getOrNull() }
                        .firstOrNull(validator)
                    if (m != null) return@withMethodCache m
                }
                // Derive EngineManager from textQueryStart or ASR callback enclosing class
                val textStart = dk.findMethod {
                    matcher {
                        usingStrings("startSpeechRecognizeWithoutVoice")
                        paramTypes("android.content.Intent", "java.util.List")
                    }
                }.mapNotNull { runCatching { it.getMethodInstance(cl) }.getOrNull() }.firstOrNull()
                if (textStart != null) {
                    textStart.declaringClass.declaredMethods.firstOrNull(validator)?.let { return@withMethodCache it }
                }
                val asrCls = dk.findClass {
                    matcher { usingStrings("fullDuplexVadStart") }
                }.mapNotNull { runCatching { it.getInstance(cl) }.getOrNull() }.firstOrNull()
                val enclosingName = asrCls?.name?.substringBefore('$')
                if (!enclosingName.isNullOrBlank()) {
                    val encCls = runCatching { Class.forName(enclosingName, false, cl) }.getOrNull()
                    encCls?.declaredMethods?.firstOrNull(validator)?.let { return@withMethodCache it }
                }
                null
            } catch (t: Throwable) {
                ModuleLogger.w("DexKit", "locateVoiceSpeechStart error: ${t.message}")
                null
            }
        }
    }

    fun locateVoiceAsrCallback(cl: ClassLoader, engineManagerClass: Class<*>): LocatedMethod? {
        val validator: (Method) -> Boolean = { it.name == "onResults" && it.parameterCount == 1 }
        return withMethodCache("voice_asr_callback", cl, validator) { dk ->
            try {
                val candidates = dk.findMethod {
                    matcher {
                        declaredClass {
                            usingStrings("fullDuplexVadStart")
                        }
                        name = "onResults"
                        paramCount = 1
                    }
                }.mapNotNull { runCatching { it.getMethodInstance(cl) }.getOrNull() }
                    .filter(validator)
                candidates.firstOrNull { it.declaringClass.name.startsWith("${engineManagerClass.name}\$") }
                    ?: candidates.firstOrNull()
            } catch (t: Throwable) {
                ModuleLogger.w("DexKit", "locateVoiceAsrCallback error: ${t.message}")
                null
            }
        }
    }

    fun locateTextQueryStart(cl: ClassLoader, engineManagerClass: Class<*>): LocatedMethod? {
        val validator: (Method) -> Boolean = { m ->
            m.parameterCount == 2 &&
                m.parameterTypes[0] == Intent::class.java &&
                m.parameterTypes[1] == List::class.java
        }
        return withMethodCache("text_query_start", cl, validator) { dk ->
            try {
                dk.findMethod {
                    matcher {
                        declaredClass(engineManagerClass.name)
                        usingStrings("startSpeechRecognizeWithoutVoice")
                        paramTypes("android.content.Intent", "java.util.List")
                    }
                }.mapNotNull { runCatching { it.getMethodInstance(cl) }.getOrNull() }
                    .firstOrNull(validator)
                    ?: engineManagerClass.declaredMethods.firstOrNull(validator)
            } catch (t: Throwable) {
                ModuleLogger.w("DexKit", "locateTextQueryStart error: ${t.message}")
                null
            }
        }
    }

    fun locateGetEngineMethod(cl: ClassLoader, engineManagerClass: Class<*>): LocatedMethod? {
        val validator: (Method) -> Boolean = { m ->
            m.parameterCount == 1 &&
                m.parameterTypes[0] == String::class.java &&
                m.returnType != Void.TYPE &&
                m.returnType != String::class.java &&
                m.returnType != Boolean::class.javaPrimitiveType &&
                m.returnType != Boolean::class.javaObjectType
        }
        return withMethodCache("get_engine_method", cl, validator) { dk ->
            try {
                dk.findMethod {
                    matcher {
                        declaredClass(engineManagerClass.name)
                        paramTypes("java.lang.String")
                        invokeMethods {
                            add { name = "createOrGetEngine" }
                        }
                    }
                }.mapNotNull { runCatching { it.getMethodInstance(cl) }.getOrNull() }
                    .firstOrNull(validator)
                    ?: engineManagerClass.declaredMethods.firstOrNull(validator)
            } catch (t: Throwable) {
                ModuleLogger.w("DexKit", "locateGetEngineMethod error: ${t.message}")
                null
            }
        }
    }

    fun locateUiAgentStateClass(cl: ClassLoader): LocatedClass? {
        val validator: (Class<*>) -> Boolean = { cls ->
            cls.declaredMethods.any { it.name == "isAiBotControl" && it.parameterCount == 0 } &&
                cls.declaredMethods.any { it.name == "isInUiAgentState" && it.parameterCount == 0 }
        }
        return withClassCache("uiagent_state", cl, validator) { dk ->
            try {
                dk.findClass {
                    matcher {
                        methods {
                            add {
                                name = "isAiBotControl"
                                paramCount = 0
                            }
                            add {
                                name = "isInUiAgentState"
                                paramCount = 0
                            }
                        }
                    }
                }.mapNotNull { runCatching { it.getInstance(cl) }.getOrNull() }
                    .firstOrNull(validator)
            } catch (t: Throwable) {
                ModuleLogger.w("DexKit", "locateUiAgentStateClass error: ${t.message}")
                null
            }
        }
    }
}
