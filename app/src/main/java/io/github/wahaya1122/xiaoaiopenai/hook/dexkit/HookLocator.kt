package io.github.wahaya1122.xiaoaiopenai.hook.dexkit

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import io.github.wahaya1122.xiaoaiopenai.hook.ipc.IntegrityRegistry
import io.github.wahaya1122.xiaoaiopenai.log.ModuleLogger
import org.luckypray.dexkit.DexKitBridge
import org.luckypray.dexkit.query.FindClass
import org.luckypray.dexkit.query.FindMethod
import java.lang.reflect.Method
import java.lang.reflect.Modifier

enum class LocateSource {
    CACHE,
    DEXKIT
}

data class LocatedClass(
    val clazz: Class<*>,
    val source: LocateSource,
    val detail: String
)

data class LocatedMethod(
    val method: Method,
    val source: LocateSource,
    val detail: String
)

data class JsonBuilderClasses(
    val builderClass: Class<*>,
    val helperClass: Class<*>,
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
            runCatching { dexKitBridge?.close() }
            dexKitBridge = null
            DexKitCache.init(apkPath, dataDir)
            DexKitCache.beginBatch()
        }
    }

    fun closeSession() {
        synchronized(lock) {
            bypassCache = false
            try {
                DexKitCache.flushBatch()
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

    private inline fun withClassCache(
        cacheKey: String,
        cl: ClassLoader,
        validator: (Class<*>) -> Boolean = { true },
        scan: (DexKitBridge) -> Class<*>?
    ): LocatedClass? {
        if (!bypassCache) {
            DexKitCache.getCachedClass(cacheKey, cl)?.takeIf(validator)?.let {
                return LocatedClass(it, LocateSource.CACHE, "cache:${it.name}")
            }
        }
        val dk = getDexKit() ?: return null
        val found = try {
            scan(dk)?.takeIf(validator)
        } catch (t: Throwable) {
            ModuleLogger.w("DexKit", "$cacheKey scan error: ${t.message}")
            null
        } ?: return null
        DexKitCache.putClass(cacheKey, found)
        return LocatedClass(found, LocateSource.DEXKIT, "dexkit:${found.name}")
    }

    private inline fun withMethodCache(
        cacheKey: String,
        cl: ClassLoader,
        validator: (Method) -> Boolean = { true },
        scan: (DexKitBridge) -> Method?
    ): LocatedMethod? {
        if (!bypassCache) {
            DexKitCache.getCachedMethod(cacheKey, cl)?.takeIf(validator)?.let {
                return LocatedMethod(it, LocateSource.CACHE, "cache:${it.declaringClass.name}.${it.name}")
            }
        }
        val dk = getDexKit() ?: return null
        val found = try {
            scan(dk)?.takeIf(validator)
        } catch (t: Throwable) {
            ModuleLogger.w("DexKit", "$cacheKey scan error: ${t.message}")
            null
        } ?: return null
        found.isAccessible = true
        DexKitCache.putMethod(cacheKey, found)
        return LocatedMethod(found, LocateSource.DEXKIT, "dexkit:${found.declaringClass.name}.${found.name}")
    }

    private fun DexKitBridge.findClasses(cl: ClassLoader, init: FindClass.() -> Unit): List<Class<*>> =
        findClass(init).mapNotNull { runCatching { it.getInstance(cl) }.getOrNull() }

    private fun DexKitBridge.findMethods(cl: ClassLoader, init: FindMethod.() -> Unit): List<Method> =
        findMethod(init).mapNotNull { runCatching { it.getMethodInstance(cl) }.getOrNull() }

    fun locateLlmConfigClass(cl: ClassLoader): LocatedClass? {
        val validator: (Class<*>) -> Boolean = { cls ->
            val names = cls.declaredMethods.mapTo(HashSet()) { it.name }
            "getModel" in names && "getBaseUrl" in names && "getApiKey" in names && "getProvider" in names
        }
        return withClassCache("llm_config", cl, validator) { dk ->
            dk.findClasses(cl) {
                matcher { usingStrings("LLMConfig(model=", "enableThinking=") }
            }.firstOrNull(validator)
        }
    }

    fun locateProviderCompatClass(cl: ClassLoader): LocatedClass? {
        val validator: (Class<*>) -> Boolean = { cls ->
            cls.declaredMethods.any { it.name == "getThinkingFormat" }
        }
        return withClassCache("provider_compat", cl, validator) { dk ->
            dk.findClasses(cl) {
                matcher {
                    methods { add { name = "getThinkingFormat" } }
                }
            }.firstOrNull(validator)
        }
    }

    fun locateDynLlmClient(cl: ClassLoader): LocatedMethod? {
        val validator: (Method) -> Boolean = {
            it.name == "streamCompletion" && it.parameterCount == 4
        }
        return withMethodCache("dyn_llm_stream", cl, validator) { dk ->
            dk.findMethods(cl) {
                matcher {
                    declaredClass {
                        usingStrings("DynLlmClient", "openai-responses", "anthropic")
                    }
                    name = "streamCompletion"
                    paramCount = 4
                }
            }.firstOrNull(validator)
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
            for (kw in listOf("chat_template_kwargs", "reasoning_effort")) {
                val m = dk.findMethods(cl) {
                    matcher {
                        usingStrings(kw)
                        paramCount = 3
                        returnType = "void"
                    }
                }.firstOrNull(validator)
                if (m != null) return@withMethodCache m
            }
            for (clsKw in listOf("chat_template_kwargs", "chat/completions")) {
                for (cls in dk.findClasses(cl) { matcher { usingStrings(clsKw) } }) {
                    cls.declaredMethods.firstOrNull(validator)?.let { return@withMethodCache it }
                }
            }
            null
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
            for (kw in listOf("effort", "reasoning")) {
                val m = dk.findMethods(cl) {
                    matcher {
                        usingStrings(kw)
                        paramCount = 3
                        returnType = "void"
                    }
                }.firstOrNull(validator)
                if (m != null) return@withMethodCache m
            }
            val classKeywordSets = listOf(
                listOf("responses", "reasoning"),
                listOf("responses", "effort"),
                listOf("reasoning", "effort")
            )
            for (kws in classKeywordSets) {
                for (cls in dk.findClasses(cl) { matcher { usingStrings(kws) } }) {
                    cls.declaredMethods.firstOrNull(validator)?.let { return@withMethodCache it }
                }
            }
            null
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
            dk.findMethods(cl) {
                matcher {
                    declaredClass {
                        usingStrings("messages", "anthropic-version", "ephemeral")
                    }
                    usingStrings("ephemeral", "cache_control")
                    paramCount = 4
                    returnType = "kotlinx.serialization.json.JsonObject"
                }
            }.firstOrNull(validator)
        }
    }

    fun locateJsonBuilderClasses(cl: ClassLoader, inferredBuilderClass: Class<*>?): JsonBuilderClasses? {
        val builderCls = inferredBuilderClass ?: withClassCache("json_object_builder", cl) { dk ->
            dk.findClasses(cl) {
                matcher {
                    methods {
                        add { name = "build"; returnType = "kotlinx.serialization.json.JsonObject"; paramCount = 0 }
                        add { name = "put"; paramTypes("java.lang.String", "kotlinx.serialization.json.JsonElement") }
                    }
                }
            }.firstOrNull()
        }?.clazz ?: return null

        val helper = withClassCache("json_builder_helper", cl) { dk ->
            dk.findClasses(cl) {
                matcher {
                    methods {
                        add { name = "put"; paramTypes(builderCls.name, "java.lang.String", "java.lang.String") }
                        add { name = "put"; paramTypes(builderCls.name, "java.lang.String", "java.lang.Number") }
                    }
                }
            }.firstOrNull()
        } ?: return null

        return JsonBuilderClasses(
            builderClass = builderCls,
            helperClass = helper.clazz,
            detail = "${builderCls.name}/${helper.clazz.name}"
        )
    }

    fun locateAiModeManager(cl: ClassLoader): LocatedMethod? {
        val validator: (Method) -> Boolean = { m ->
            m.name == "getCurrentMode" &&
                m.parameterCount == 0 &&
                Modifier.isStatic(m.modifiers) &&
                !m.declaringClass.name.startsWith("com.xiaomi.ai.api.") &&
                (m.returnType.name.contains("Flow") || m.returnType.methods.any { it.name == "getValue" })
        }
        return withMethodCache("ai_mode_manager", cl, validator) { dk ->
            dk.findMethods(cl) {
                matcher {
                    name = "getCurrentMode"
                    paramCount = 0
                }
            }.firstOrNull(validator)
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
            dk.findMethods(cl) {
                matcher {
                    usingStrings("FORCE_MAIN")
                    paramTypes("java.lang.String", "java.lang.String")
                    returnType = "boolean"
                }
            }.firstOrNull(validator)
        }
    }

    fun locateEngineResolver(cl: ClassLoader): LocatedMethod? {
        val validator: (Method) -> Boolean = { m ->
            m.name == "resolveEngineId" &&
                m.parameterCount >= 1 &&
                m.returnType == String::class.java
        }
        return withMethodCache("engine_resolver", cl, validator) { dk ->
            val strategyMethods = dk.findMethods(cl) {
                matcher {
                    declaredClass { usingStrings("MiClawRoutingStrategy") }
                    name = "resolveEngineId"
                    returnType = "java.lang.String"
                }
            }.filter(validator)
            if (strategyMethods.isNotEmpty()) {
                return@withMethodCache strategyMethods.maxByOrNull { it.parameterCount }
            }

            val taggedMethods = dk.findMethods(cl) {
                matcher {
                    usingStrings("resolveEngineId:")
                    name = "resolveEngineId"
                    returnType = "java.lang.String"
                }
            }.filter(validator)
            if (taggedMethods.isNotEmpty()) {
                return@withMethodCache taggedMethods.maxByOrNull { it.parameterCount }
            }

            dk.findMethods(cl) {
                matcher {
                    name = "resolveEngineId"
                    returnType = "java.lang.String"
                }
            }.filter(validator).maxByOrNull { it.parameterCount }
        }
    }

    fun locateVoiceSpeechStart(cl: ClassLoader): LocatedMethod? {
        val validator: (Method) -> Boolean = { m ->
            m.parameterCount == 2 &&
                m.parameterTypes[0] == String::class.java &&
                m.parameterTypes[1] == Intent::class.java
        }
        return withMethodCache("voice_speech_start", cl, validator) { dk ->
            for (kw in listOf("start speech request by voice", "start speech request", "engineId=main")) {
                val m = dk.findMethods(cl) {
                    matcher {
                        usingStrings(kw)
                        paramTypes("java.lang.String", "android.content.Intent")
                    }
                }.firstOrNull(validator)
                if (m != null) return@withMethodCache m
            }
            val textStart = dk.findMethods(cl) {
                matcher {
                    usingStrings("startSpeechRecognizeWithoutVoice")
                    paramTypes("android.content.Intent", "java.util.List")
                }
            }.firstOrNull()
            textStart?.declaringClass?.declaredMethods?.firstOrNull(validator)?.let { return@withMethodCache it }

            val asrCls = dk.findClasses(cl) { matcher { usingStrings("fullDuplexVadStart") } }.firstOrNull()
            val enclosingName = asrCls?.name?.substringBefore('$')
            if (!enclosingName.isNullOrBlank()) {
                val encCls = runCatching { Class.forName(enclosingName, false, cl) }.getOrNull()
                encCls?.declaredMethods?.firstOrNull(validator)?.let { return@withMethodCache it }
            }
            null
        }
    }

    fun locateVoiceAsrCallback(cl: ClassLoader, engineManagerClass: Class<*>): LocatedMethod? {
        val validator: (Method) -> Boolean = { it.name == "onResults" && it.parameterCount == 1 }
        return withMethodCache("voice_asr_callback", cl, validator) { dk ->
            val candidates = dk.findMethods(cl) {
                matcher {
                    declaredClass { usingStrings("fullDuplexVadStart") }
                    name = "onResults"
                    paramCount = 1
                }
            }.filter(validator)
            candidates.firstOrNull { it.declaringClass.name.startsWith("${engineManagerClass.name}\$") }
                ?: candidates.firstOrNull()
        }
    }

    fun locateTextQueryStart(cl: ClassLoader, engineManagerClass: Class<*>): LocatedMethod? {
        val validator: (Method) -> Boolean = { m ->
            m.parameterCount == 2 &&
                m.parameterTypes[0] == Intent::class.java &&
                m.parameterTypes[1] == List::class.java
        }
        return withMethodCache("text_query_start", cl, validator) { dk ->
            dk.findMethods(cl) {
                matcher {
                    declaredClass(engineManagerClass.name)
                    usingStrings("startSpeechRecognizeWithoutVoice")
                    paramTypes("android.content.Intent", "java.util.List")
                }
            }.firstOrNull(validator)
                ?: engineManagerClass.declaredMethods.firstOrNull(validator)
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
            dk.findMethods(cl) {
                matcher {
                    declaredClass(engineManagerClass.name)
                    paramTypes("java.lang.String")
                    invokeMethods { add { name = "createOrGetEngine" } }
                }
            }.firstOrNull(validator)
                ?: engineManagerClass.declaredMethods.firstOrNull(validator)
        }
    }

    fun locateUiAgentStateClass(cl: ClassLoader): LocatedClass? {
        val validator: (Class<*>) -> Boolean = { cls ->
            cls.declaredMethods.any { it.name == "isAiBotControl" && it.parameterCount == 0 } &&
                cls.declaredMethods.any { it.name == "isInUiAgentState" && it.parameterCount == 0 }
        }
        return withClassCache("uiagent_state", cl, validator) { dk ->
            dk.findClasses(cl) {
                matcher {
                    methods {
                        add { name = "isAiBotControl"; paramCount = 0 }
                        add { name = "isInUiAgentState"; paramCount = 0 }
                    }
                }
            }.firstOrNull(validator)
        }
    }

    fun locateControlAppRunner(cl: ClassLoader): LocatedMethod? {
        val validator: (Method) -> Boolean = { m ->
            m.name == "controlApp" &&
                m.parameterCount == 1 &&
                m.parameterTypes[0] == String::class.java &&
                m.returnType.name.endsWith("AppResult")
        }
        return withMethodCache("uiagent_control_app_runner", cl, validator) { dk ->
            dk.findMethods(cl) {
                matcher {
                    declaredClass {
                        usingStrings("UIAgentControlAppRunner", "MC.uiAgent.controlApp")
                    }
                    name = "controlApp"
                    paramTypes("java.lang.String")
                }
            }.firstOrNull(validator) ?: dk.findMethods(cl) {
                matcher {
                    usingStrings("MC.uiAgent.controlApp")
                    name = "controlApp"
                    paramTypes("java.lang.String")
                }
            }.firstOrNull(validator) ?: dk.findMethods(cl) {
                matcher {
                    name = "controlApp"
                    paramTypes("java.lang.String")
                }
            }.firstOrNull(validator)
        }
    }

    fun locateScreenShotUtilClass(cl: ClassLoader): LocatedClass? {
        val validator: (Class<*>) -> Boolean = { cls ->
            cls.declaredMethods.any { m ->
                m.name == "takeScreenshotAndExcludeSelf" &&
                    m.parameterCount == 5 &&
                    m.returnType == Bitmap::class.java
            }
        }
        return withClassCache("uiagent_screenshot_util", cl, validator) { dk ->
            dk.findClasses(cl) {
                matcher {
                    methods {
                        add {
                            name = "takeScreenshotAndExcludeSelf"
                            paramCount = 5
                            returnType = "android.graphics.Bitmap"
                        }
                    }
                }
            }.firstOrNull(validator) ?: dk.findClasses(cl) {
                matcher {
                    usingStrings("UIAgentScreenShotUtil")
                }
            }.firstOrNull(validator)
        }
    }

    fun locateInputMethodHelperClass(cl: ClassLoader): LocatedClass? {
        val validator: (Class<*>) -> Boolean = { cls ->
            val names = cls.declaredMethods.mapTo(HashSet()) { it.name }
            "mockClickInDisplay" in names &&
                "mockScrollInDisplay" in names &&
                "sendBack" in names &&
                "sendEnter" in names
        }
        return withClassCache("uiagent_input_helper", cl, validator) { dk ->
            dk.findClasses(cl) {
                matcher {
                    methods {
                        add { name = "mockClickInDisplay" }
                        add { name = "mockScrollInDisplay" }
                    }
                }
            }.firstOrNull(validator) ?: dk.findClasses(cl) {
                matcher {
                    usingStrings("InputMethodHelper", "MiuiInputManager")
                }
            }.firstOrNull(validator)
        }
    }

    fun locateInputEventUtilsClass(cl: ClassLoader): LocatedClass? {
        val validator: (Class<*>) -> Boolean = { cls ->
            cls.declaredMethods.any { m ->
                (m.name == "insertTextForCatcher" && m.parameterCount == 8) ||
                    (m.name == "injectTextToDisplay" && m.parameterCount == 4)
            }
        }
        return withClassCache("uiagent_input_event_utils", cl, validator) { dk ->
            dk.findClasses(cl) {
                matcher {
                    methods {
                        add {
                            name = "insertTextForCatcher"
                            paramCount = 8
                        }
                        add {
                            name = "injectTextToDisplay"
                            paramCount = 4
                        }
                    }
                }
            }.firstOrNull(validator) ?: dk.findClasses(cl) {
                matcher {
                    methods {
                        add {
                            name = "injectTextToDisplay"
                            paramCount = 4
                        }
                    }
                }
            }.firstOrNull(validator) ?: dk.findClasses(cl) {
                matcher {
                    usingStrings("EventUtils", "injectTextToDisplay, text = ")
                }
            }.firstOrNull(validator)
        }
    }

    fun locateLaunchAppClass(cl: ClassLoader): LocatedClass? {
        val validator: (Class<*>) -> Boolean = { cls ->
            cls.declaredMethods.any { m ->
                m.name == "launchApp" &&
                    m.parameterCount == 2 &&
                    m.parameterTypes[0] == Context::class.java &&
                    m.parameterTypes[1] == String::class.java
            }
        }
        return withClassCache("uiagent_launch_app", cl, validator) { dk ->
            dk.findClasses(cl) {
                matcher {
                    methods {
                        add {
                            name = "launchApp"
                            paramTypes("android.content.Context", "java.lang.String")
                        }
                        add { name = "launchAppIntoDisplay" }
                    }
                }
            }.firstOrNull(validator) ?: dk.findClasses(cl) {
                matcher {
                    usingStrings("LaunchApp", "IActivityTaskManagerSingleton")
                }
            }.firstOrNull(validator)
        }
    }

    fun locateAppTaskUtilsClass(cl: ClassLoader): LocatedClass? {
        val validator: (Class<*>) -> Boolean = { cls ->
            cls.declaredMethods.any { m ->
                (m.name == "getTopTaskOfDisplay" && m.parameterCount == 1 && m.parameterTypes[0] == Int::class.javaPrimitiveType) ||
                    (m.name == "getTopTaskOfDefaultDisplay" && m.parameterCount == 0)
            }
        }
        return withClassCache("uiagent_task_utils", cl, validator) { dk ->
            dk.findClasses(cl) {
                matcher {
                    methods {
                        add {
                            name = "getTopTaskOfDisplay"
                            paramTypes("int")
                        }
                    }
                }
            }.firstOrNull(validator) ?: dk.findClasses(cl) {
                matcher {
                    usingStrings("UIAgentTaskUtils", "getTasks")
                }
            }.firstOrNull(validator)
        }
    }

    fun locateUiManagerBridgeMethod(cl: ClassLoader): LocatedMethod? {
        val validator: (Method) -> Boolean = { m ->
            Modifier.isStatic(m.modifiers) &&
                m.name == "getUiManagerBridge" &&
                m.parameterCount == 0 &&
                m.returnType.methods.any { rm ->
                    rm.name == "exitBoardNoAnimation" &&
                        rm.parameterCount == 1 &&
                        rm.parameterTypes[0] == Boolean::class.javaPrimitiveType
                }
        }
        return withMethodCache("uiagent_ui_bridge", cl, validator) { dk ->
            dk.findMethods(cl) {
                matcher {
                    declaredClass {
                        usingStrings("BusinessApplication")
                    }
                    name = "getUiManagerBridge"
                    paramCount = 0
                }
            }.firstOrNull(validator) ?: dk.findMethods(cl) {
                matcher {
                    name = "getUiManagerBridge"
                    paramCount = 0
                }
            }.firstOrNull(validator)
        }
    }
}
