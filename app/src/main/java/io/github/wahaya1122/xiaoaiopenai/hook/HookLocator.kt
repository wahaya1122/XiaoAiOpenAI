package io.github.wahaya1122.xiaoaiopenai.hook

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

    @Volatile
    private var hostApkPath: String? = null

    @Volatile
    private var dexKitBridge: DexKitBridge? = null

    @Volatile
    private var dexKitAttempted: Boolean = false

    fun initSession(apkPath: String?, dataDir: String? = null) {
        hostApkPath = apkPath
        dexKitAttempted = false
        dexKitBridge = null
        DexKitCache.init(apkPath, dataDir)
    }

    private inline fun withClassCache(
        cacheKey: String,
        cl: ClassLoader,
        validator: (Class<*>) -> Boolean,
        scan: (DexKitBridge) -> Class<*>?
    ): LocatedClass? {
        DexKitCache.getCachedClass(cacheKey, cl)?.takeIf(validator)?.let {
            IntegrityRegistry.dexKitStatus = "已命中持久化缓存"
            return LocatedClass(it, true, "cache:${it.name}")
        }
        val dk = getDexKit() ?: return null
        val found = scan(dk)?.takeIf(validator) ?: return null
        DexKitCache.putClass(cacheKey, found)
        return LocatedClass(found, true, "dexkit:${found.name}")
    }

    private inline fun withMethodCache(
        cacheKey: String,
        cl: ClassLoader,
        validator: (Method) -> Boolean = { true },
        scan: (DexKitBridge) -> Method?
    ): LocatedMethod? {
        DexKitCache.getCachedMethod(cacheKey, cl)?.takeIf(validator)?.let {
            IntegrityRegistry.dexKitStatus = "已命中持久化缓存"
            return LocatedMethod(it, true, "cache:${it.declaringClass.name}.${it.name}")
        }
        val dk = getDexKit() ?: return null
        val found = scan(dk)?.takeIf(validator) ?: return null
        found.isAccessible = true
        DexKitCache.putMethod(cacheKey, found)
        return LocatedMethod(found, true, "dexkit:${found.declaringClass.name}.${found.name}")
    }

    fun closeSession() {
        try {
            dexKitBridge?.close()
        } catch (_: Throwable) {
        } finally {
            dexKitBridge = null
        }
    }

    private fun getDexKit(): DexKitBridge? {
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
                IntegrityRegistry.dexKitStatus = "已启用（DexKit 字节码匹配）"
                ModuleLogger.i("DexKit", "Initialized DexKitBridge for $path")
            }
        } catch (t: Throwable) {
            IntegrityRegistry.dexKitStatus = "加载失败（降级为反射扫描：${t.javaClass.simpleName}）"
            ModuleLogger.w("DexKit", "DexKit init failed: ${t.message}")
            null
        }
    }

    private fun tryLoadClass(cl: ClassLoader, name: String): Class<*>? = try {
        Class.forName(name, false, cl)
    } catch (_: Throwable) {
        null
    }

    fun locateClass(
        cl: ClassLoader,
        primaryName: String,
        fallbackNames: List<String> = emptyList(),
        validator: (Class<*>) -> Boolean = { true }
    ): LocatedClass? {
        tryLoadClass(cl, primaryName)?.let { cls ->
            if (validator(cls)) {
                return LocatedClass(cls, false, "primary:$primaryName")
            }
        }
        for (name in fallbackNames) {
            tryLoadClass(cl, name)?.let { cls ->
                if (validator(cls)) {
                    return LocatedClass(cls, true, "fallback:$name")
                }
            }
        }
        return null
    }

    fun locateMethod(
        cls: Class<*>,
        primaryName: String,
        paramTypes: Array<Class<*>>,
        fallbackPredicate: (Method) -> Boolean
    ): LocatedMethod? {
        try {
            val m = cls.getDeclaredMethod(primaryName, *paramTypes)
            m.isAccessible = true
            return LocatedMethod(m, false, "primary:${cls.name}.$primaryName")
        } catch (_: Throwable) {
        }
        for (m in cls.declaredMethods) {
            if (fallbackPredicate(m)) {
                m.isAccessible = true
                return LocatedMethod(m, true, "fallback:${cls.name}.${m.name}")
            }
        }
        return null
    }

    private fun obfuscatedAlphabetNames(pkg: String): List<String> =
        ('a'..'z').map { "$pkg.$it" } + ('a'..'z').map { "$pkg.${it}1" }

    fun locateLlmConfigClass(cl: ClassLoader): LocatedClass? {
        val validator: (Class<*>) -> Boolean = { cls ->
            val names = cls.declaredMethods.map { it.name }.toSet()
            "getModel" in names && "getBaseUrl" in names && "getApiKey" in names && "getProvider" in names
        }
        tryLoadClass(cl, "sm.a")?.takeIf(validator)?.let {
            return LocatedClass(it, false, "primary:sm.a")
        }
        withClassCache("llm_config", cl, validator) { dk ->
            try {
                dk.findClass {
                    matcher {
                        usingStrings("LLMConfig(model=", "enableThinking=")
                    }
                }.firstOrNull()?.getInstance(cl)
            } catch (t: Throwable) {
                ModuleLogger.w("DexKit", "locateLlmConfigClass error: ${t.message}")
                null
            }
        }?.let { return it }
        return locateClass(cl, "sm.a", obfuscatedAlphabetNames("sm"), validator)
    }

    fun locateProviderCompatClass(cl: ClassLoader): LocatedClass? {
        val validator: (Class<*>) -> Boolean = { cls ->
            cls.declaredMethods.any { it.name == "getThinkingFormat" }
        }
        tryLoadClass(cl, "sm.f")?.takeIf(validator)?.let {
            return LocatedClass(it, false, "primary:sm.f")
        }
        withClassCache("provider_compat", cl, validator) { dk ->
            try {
                dk.findClass {
                    matcher {
                        methods {
                            add { name = "getThinkingFormat" }
                        }
                    }
                }.firstOrNull()?.getInstance(cl)
            } catch (t: Throwable) {
                ModuleLogger.w("DexKit", "locateProviderCompatClass error: ${t.message}")
                null
            }
        }?.let { return it }
        return locateClass(cl, "sm.f", obfuscatedAlphabetNames("sm"), validator)
    }

    fun locateDynLlmClient(cl: ClassLoader): LocatedMethod? {
        val validator: (Class<*>) -> Boolean = { cls ->
            cls.declaredMethods.any { it.name == "streamCompletion" && it.parameterCount == 4 }
        }
        tryLoadClass(cl, "qm.c")?.takeIf(validator)?.let { cls ->
            val m = cls.declaredMethods.first { it.name == "streamCompletion" && it.parameterCount == 4 }
            m.isAccessible = true
            return LocatedMethod(m, false, "primary:qm.c.streamCompletion")
        }
        getDexKit()?.let { dk ->
            try {
                val mData = dk.findMethod {
                    matcher {
                        declaredClass {
                            usingStrings("DynLlmClient", "openai-responses", "anthropic")
                        }
                        name = "streamCompletion"
                        paramCount = 4
                    }
                }.firstOrNull()
                if (mData != null) {
                    val m = mData.getMethodInstance(cl)
                    m.isAccessible = true
                    return LocatedMethod(m, true, "dexkit:${m.declaringClass.name}.${m.name}")
                }
            } catch (t: Throwable) {
                ModuleLogger.w("DexKit", "locateDynLlmClient error: ${t.message}")
            }
        }
        val located = locateClass(cl, "qm.c", obfuscatedAlphabetNames("qm"), validator) ?: return null
        val m = located.clazz.declaredMethods.firstOrNull {
            it.name == "streamCompletion" && it.parameterCount == 4
        } ?: return null
        m.isAccessible = true
        return LocatedMethod(m, located.usedFallback, located.detail + ".streamCompletion")
    }

    fun locateOpenAiClientThinking(
        cl: ClassLoader,
        llmConfigClass: Class<*>,
        providerCompatClass: Class<*>
    ): LocatedMethod? {
        val wPrimary = tryLoadClass(cl, "u92.w")
        if (wPrimary != null) {
            tryLoadClass(cl, "qm.i")?.let { cls ->
                try {
                    val m = cls.getDeclaredMethod("r", wPrimary, providerCompatClass, llmConfigClass)
                    m.isAccessible = true
                    return LocatedMethod(m, false, "primary:qm.i.r")
                } catch (_: Throwable) {
                }
            }
        }

        getDexKit()?.let { dk ->
            try {
                val mData = dk.findMethod {
                    matcher {
                        declaredClass {
                            usingStrings("chat/completions", "chat_template_kwargs")
                        }
                        usingStrings("chat_template_kwargs")
                        paramCount = 3
                        returnType = "void"
                    }
                }.firstOrNull()
                if (mData != null) {
                    val m = mData.getMethodInstance(cl)
                    if (m.parameterTypes[1] == providerCompatClass && m.parameterTypes[2] == llmConfigClass) {
                        m.isAccessible = true
                        return LocatedMethod(m, true, "dexkit:${m.declaringClass.name}.${m.name}")
                    }
                }
            } catch (t: Throwable) {
                ModuleLogger.w("DexKit", "locateOpenAiClientThinking error: ${t.message}")
            }
        }

        val wClass = wPrimary ?: return null
        val validator: (Class<*>) -> Boolean = { cls ->
            cls.declaredMethods.any { m ->
                m.parameterCount == 3 &&
                    m.returnType == Void.TYPE &&
                    m.parameterTypes[0] == wClass &&
                    m.parameterTypes[1] == providerCompatClass &&
                    m.parameterTypes[2] == llmConfigClass
            } && cls.declaredFields.any { it.type.name.contains("HttpClient") || it.name == "b" }
        }
        val located = locateClass(cl, "qm.i", obfuscatedAlphabetNames("qm"), validator) ?: return null
        val method = locateMethod(located.clazz, "r", arrayOf(wClass, providerCompatClass, llmConfigClass)) { m ->
            m.parameterCount == 3 &&
                m.returnType == Void.TYPE &&
                m.parameterTypes[0] == wClass &&
                m.parameterTypes[1] == providerCompatClass &&
                m.parameterTypes[2] == llmConfigClass
        } ?: return null
        return LocatedMethod(method.method, true, "${located.detail}.${method.method.name}")
    }

    fun locateResponsesClientThinking(
        cl: ClassLoader,
        llmConfigClass: Class<*>,
        providerCompatClass: Class<*>
    ): LocatedMethod? {
        val wPrimary = tryLoadClass(cl, "u92.w")
        if (wPrimary != null) {
            tryLoadClass(cl, "qm.j")?.let { cls ->
                try {
                    val m = cls.getDeclaredMethod("G", wPrimary, providerCompatClass, llmConfigClass)
                    m.isAccessible = true
                    return LocatedMethod(m, false, "primary:qm.j.G")
                } catch (_: Throwable) {
                }
            }
        }

        getDexKit()?.let { dk ->
            try {
                val mData = dk.findMethod {
                    matcher {
                        declaredClass {
                            usingStrings("responses", "reasoning", "effort")
                        }
                        usingStrings("reasoning", "effort")
                        paramCount = 3
                        returnType = "void"
                    }
                }.firstOrNull()
                if (mData != null) {
                    val m = mData.getMethodInstance(cl)
                    if (m.parameterTypes[1] == providerCompatClass && m.parameterTypes[2] == llmConfigClass) {
                        m.isAccessible = true
                        return LocatedMethod(m, true, "dexkit:${m.declaringClass.name}.${m.name}")
                    }
                }
            } catch (t: Throwable) {
                ModuleLogger.w("DexKit", "locateResponsesClientThinking error: ${t.message}")
            }
        }

        val wClass = wPrimary ?: return null
        val validator: (Class<*>) -> Boolean = { cls ->
            cls.name != "qm.i" && cls.declaredMethods.any { m ->
                m.parameterCount == 3 &&
                    m.returnType == Void.TYPE &&
                    m.parameterTypes[0] == wClass &&
                    m.parameterTypes[1] == providerCompatClass &&
                    m.parameterTypes[2] == llmConfigClass
            }
        }
        val located = locateClass(cl, "qm.j", obfuscatedAlphabetNames("qm"), validator) ?: return null
        val method = locateMethod(located.clazz, "G", arrayOf(wClass, providerCompatClass, llmConfigClass)) { m ->
            m.parameterCount == 3 &&
                m.returnType == Void.TYPE &&
                m.parameterTypes[0] == wClass &&
                m.parameterTypes[1] == providerCompatClass &&
                m.parameterTypes[2] == llmConfigClass
        } ?: return null
        return LocatedMethod(method.method, true, "${located.detail}.${method.method.name}")
    }

    fun locateAnthropicBuildRequest(cl: ClassLoader, llmConfigClass: Class<*>): LocatedMethod? {
        val jsonArrayClass = tryLoadClass(cl, "kotlinx.serialization.json.JsonArray") ?: return null
        val jsonObjectClass = tryLoadClass(cl, "kotlinx.serialization.json.JsonObject") ?: return null

        tryLoadClass(cl, "qm.b")?.let { cls ->
            try {
                val m = cls.getDeclaredMethod("j", llmConfigClass, List::class.java, List::class.java, jsonArrayClass)
                m.isAccessible = true
                return LocatedMethod(m, false, "primary:qm.b.j")
            } catch (_: Throwable) {
            }
        }

        getDexKit()?.let { dk ->
            try {
                val mData = dk.findMethod {
                    matcher {
                        declaredClass {
                            usingStrings("messages", "anthropic-version", "ephemeral")
                        }
                        usingStrings("ephemeral", "cache_control")
                        paramCount = 4
                        returnType = "kotlinx.serialization.json.JsonObject"
                    }
                }.firstOrNull()
                if (mData != null) {
                    val m = mData.getMethodInstance(cl)
                    m.isAccessible = true
                    return LocatedMethod(m, true, "dexkit:${m.declaringClass.name}.${m.name}")
                }
            } catch (t: Throwable) {
                ModuleLogger.w("DexKit", "locateAnthropicBuildRequest error: ${t.message}")
            }
        }

        val validator: (Class<*>) -> Boolean = { cls ->
            cls.declaredMethods.any { m ->
                m.parameterCount == 4 &&
                    m.returnType == jsonObjectClass &&
                    m.parameterTypes[0] == llmConfigClass &&
                    m.parameterTypes[1] == List::class.java &&
                    m.parameterTypes[2] == List::class.java &&
                    m.parameterTypes[3] == jsonArrayClass
            }
        }
        val located = locateClass(cl, "qm.b", obfuscatedAlphabetNames("qm"), validator) ?: return null
        val method = locateMethod(
            located.clazz,
            "j",
            arrayOf(llmConfigClass, List::class.java, List::class.java, jsonArrayClass)
        ) { m ->
            m.parameterCount == 4 &&
                m.returnType == jsonObjectClass &&
                m.parameterTypes[0] == llmConfigClass &&
                m.parameterTypes[1] == List::class.java &&
                m.parameterTypes[2] == List::class.java &&
                m.parameterTypes[3] == jsonArrayClass
        } ?: return null
        return LocatedMethod(method.method, true, "${located.detail}.${method.method.name}")
    }

    fun locateJsonBuilderClasses(cl: ClassLoader, inferredBuilderClass: Class<*>?): JsonBuilderClasses? {
        val wPrimary = tryLoadClass(cl, "u92.w")
        val kPrimary = tryLoadClass(cl, "u92.k")
        if (wPrimary != null && kPrimary != null && (inferredBuilderClass == null || inferredBuilderClass == wPrimary)) {
            return JsonBuilderClasses(wPrimary, kPrimary, false, "primary:u92.w/k")
        }

        val builderCls = inferredBuilderClass ?: wPrimary ?: return null
        getDexKit()?.let { dk ->
            try {
                val cData = dk.findClass {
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
                }.firstOrNull()
                if (cData != null) {
                    val helperCls = cData.getInstance(cl)
                    return JsonBuilderClasses(
                        builderCls,
                        helperCls,
                        true,
                        "dexkit:${builderCls.name}/${helperCls.name}"
                    )
                }
            } catch (t: Throwable) {
                ModuleLogger.w("DexKit", "locateJsonBuilderClasses error: ${t.message}")
            }
        }
        return null
    }

    fun locateAiModeManager(cl: ClassLoader): LocatedMethod? {
        val validator: (Class<*>) -> Boolean = { cls ->
            cls.declaredMethods.any { it.name == "getCurrentMode" && it.parameterCount == 0 }
        }
        tryLoadClass(cl, "ko1.h")?.takeIf(validator)?.let { cls ->
            val m = cls.declaredMethods.first { it.name == "getCurrentMode" && it.parameterCount == 0 }
            m.isAccessible = true
            return LocatedMethod(m, false, "primary:ko1.h.getCurrentMode")
        }
        getDexKit()?.let { dk ->
            try {
                val mData = dk.findMethod {
                    matcher {
                        name = "getCurrentMode"
                        paramCount = 0
                    }
                }.firstOrNull()
                if (mData != null) {
                    val m = mData.getMethodInstance(cl)
                    m.isAccessible = true
                    return LocatedMethod(m, true, "dexkit:${m.declaringClass.name}.${m.name}")
                }
            } catch (t: Throwable) {
                ModuleLogger.w("DexKit", "locateAiModeManager error: ${t.message}")
            }
        }
        val located = locateClass(cl, "ko1.h", obfuscatedAlphabetNames("ko1"), validator) ?: return null
        val m = located.clazz.declaredMethods.firstOrNull {
            it.name == "getCurrentMode" && it.parameterCount == 0
        } ?: return null
        m.isAccessible = true
        return LocatedMethod(m, located.usedFallback, located.detail + ".getCurrentMode")
    }

    fun locateForceMainCheck(cl: ClassLoader): LocatedMethod? {
        val validator: (Class<*>) -> Boolean = { cls ->
            cls.declaredMethods.any {
                it.name == "F" && it.parameterCount == 2 &&
                    it.parameterTypes[0] == String::class.java &&
                    it.parameterTypes[1] == String::class.java &&
                    it.returnType == java.lang.Boolean.TYPE
            }
        }
        tryLoadClass(cl, "p31.p1")?.takeIf(validator)?.let { cls ->
            val m = cls.declaredMethods.first {
                it.name == "F" && it.parameterCount == 2 &&
                    it.parameterTypes[0] == String::class.java &&
                    it.parameterTypes[1] == String::class.java
            }
            m.isAccessible = true
            return LocatedMethod(m, false, "primary:p31.p1.F")
        }
        getDexKit()?.let { dk ->
            try {
                val mData = dk.findMethod {
                    matcher {
                        usingStrings("FORCE_MAIN")
                        paramTypes("java.lang.String", "java.lang.String")
                        returnType = "boolean"
                    }
                }.firstOrNull()
                if (mData != null) {
                    val m = mData.getMethodInstance(cl)
                    m.isAccessible = true
                    return LocatedMethod(m, true, "dexkit:${m.declaringClass.name}.${m.name}")
                }
            } catch (t: Throwable) {
                ModuleLogger.w("DexKit", "locateForceMainCheck error: ${t.message}")
            }
        }
        val located = locateClass(cl, "p31.p1", listOf("p31.o1", "p31.q1", "p31.r1"), validator) ?: return null
        val m = located.clazz.declaredMethods.firstOrNull {
            it.name == "F" && it.parameterCount == 2 &&
                it.parameterTypes[0] == String::class.java &&
                it.parameterTypes[1] == String::class.java
        } ?: return null
        m.isAccessible = true
        return LocatedMethod(m, located.usedFallback, located.detail + ".F")
    }

    fun locateEngineResolver(cl: ClassLoader): LocatedMethod? {
        val validator: (Class<*>) -> Boolean = { cls ->
            cls.declaredMethods.any { it.name == "resolveEngineId" && it.parameterCount == 1 }
        }
        tryLoadClass(cl, "e51.b0")?.takeIf(validator)?.let { cls ->
            val m = cls.declaredMethods.first { it.name == "resolveEngineId" && it.parameterCount == 1 }
            m.isAccessible = true
            return LocatedMethod(m, false, "primary:e51.b0.resolveEngineId")
        }
        getDexKit()?.let { dk ->
            try {
                val mData = dk.findMethod {
                    matcher {
                        name = "resolveEngineId"
                        paramCount = 1
                        returnType = "java.lang.String"
                    }
                }.firstOrNull()
                if (mData != null) {
                    val m = mData.getMethodInstance(cl)
                    m.isAccessible = true
                    return LocatedMethod(m, true, "dexkit:${m.declaringClass.name}.${m.name}")
                }
            } catch (t: Throwable) {
                ModuleLogger.w("DexKit", "locateEngineResolver error: ${t.message}")
            }
        }
        val located = locateClass(cl, "e51.b0", obfuscatedAlphabetNames("e51"), validator) ?: return null
        val m = located.clazz.declaredMethods.firstOrNull {
            it.name == "resolveEngineId" && it.parameterCount == 1
        } ?: return null
        m.isAccessible = true
        return LocatedMethod(m, located.usedFallback, located.detail + ".resolveEngineId")
    }


    fun locateVoiceSpeechStart(cl: ClassLoader): LocatedMethod? {
        val intentCls = android.content.Intent::class.java
        tryLoadClass(cl, "p31.p1")?.let { cls ->
            try {
                val m = cls.getDeclaredMethod("O", String::class.java, intentCls)
                m.isAccessible = true
                return LocatedMethod(m, false, "primary:p31.p1.O")
            } catch (_: Throwable) {
            }
        }
        getDexKit()?.let { dk ->
            try {
                val mData = dk.findMethod {
                    matcher {
                        usingStrings("start speech request by voice engineId=main")
                        paramTypes("java.lang.String", "android.content.Intent")
                    }
                }.firstOrNull()
                if (mData != null) {
                    val m = mData.getMethodInstance(cl)
                    m.isAccessible = true
                    return LocatedMethod(m, true, "dexkit:${m.declaringClass.name}.${m.name}")
                }
            } catch (t: Throwable) {
                ModuleLogger.w("DexKit", "locateVoiceSpeechStart error: ${t.message}")
            }
        }
        return null
    }

    fun locateVoiceAsrCallback(cl: ClassLoader, engineManagerClass: Class<*>): LocatedMethod? {
        val asrResultCls = tryLoadClass(cl, "t51.b")
        if (asrResultCls != null) {
            tryLoadClass(cl, "${engineManagerClass.name}\$a")?.let { innerCls ->
                try {
                    val m = innerCls.getDeclaredMethod("onResults", asrResultCls)
                    m.isAccessible = true
                    return LocatedMethod(m, false, "primary:${innerCls.name}.onResults")
                } catch (_: Throwable) {
                }
            }
        }
        getDexKit()?.let { dk ->
            try {
                val mData = dk.findMethod {
                    matcher {
                        declaredClass {
                            className("${engineManagerClass.name}\$")
                            usingStrings("fullDuplexVadStart, requestId:")
                        }
                        name = "onResults"
                        paramCount = 1
                    }
                }.firstOrNull()
                if (mData != null) {
                    val m = mData.getMethodInstance(cl)
                    m.isAccessible = true
                    return LocatedMethod(m, true, "dexkit:${m.declaringClass.name}.${m.name}")
                }
            } catch (t: Throwable) {
                ModuleLogger.w("DexKit", "locateVoiceAsrCallback error: ${t.message}")
            }
        }
        return null
    }

    fun locateTextQueryStart(cl: ClassLoader, engineManagerClass: Class<*>): LocatedMethod? {
        val intentCls = android.content.Intent::class.java
        try {
            val m = engineManagerClass.getDeclaredMethod("Q", intentCls, List::class.java)
            m.isAccessible = true
            return LocatedMethod(m, false, "primary:${engineManagerClass.name}.Q")
        } catch (_: Throwable) {
        }
        getDexKit()?.let { dk ->
            try {
                val mData = dk.findMethod {
                    matcher {
                        declaredClass(engineManagerClass.name)
                        usingStrings("startSpeechRecognizeWithoutVoice route resolved engineId=")
                        paramTypes("android.content.Intent", "java.util.List")
                    }
                }.firstOrNull()
                if (mData != null) {
                    val m = mData.getMethodInstance(cl)
                    m.isAccessible = true
                    return LocatedMethod(m, true, "dexkit:${m.declaringClass.name}.${m.name}")
                }
            } catch (t: Throwable) {
                ModuleLogger.w("DexKit", "locateTextQueryStart error: ${t.message}")
            }
        }
        return null
    }

    fun locateGetEngineMethod(cl: ClassLoader, engineManagerClass: Class<*>): LocatedMethod? {
        try {
            val m = engineManagerClass.getDeclaredMethod("m", String::class.java)
            m.isAccessible = true
            return LocatedMethod(m, false, "primary:${engineManagerClass.name}.m")
        } catch (_: Throwable) {
        }
        getDexKit()?.let { dk ->
            try {
                val mData = dk.findMethod {
                    matcher {
                        declaredClass(engineManagerClass.name)
                        paramTypes("java.lang.String")
                        invokeMethods {
                            add { name = "createOrGetEngine" }
                        }
                    }
                }.firstOrNull()
                if (mData != null) {
                    val m = mData.getMethodInstance(cl)
                    m.isAccessible = true
                    return LocatedMethod(m, true, "dexkit:${m.declaringClass.name}.${m.name}")
                }
            } catch (t: Throwable) {
                ModuleLogger.w("DexKit", "locateGetEngineMethod error: ${t.message}")
            }
        }
        return null
    }

    fun locateUiAgentStateClass(cl: ClassLoader): LocatedClass? {
        val validator: (Class<*>) -> Boolean = { cls ->
            cls.declaredMethods.any { it.name == "isAiBotControl" && it.parameterCount == 0 } &&
                cls.declaredMethods.any { it.name == "isInUiAgentState" && it.parameterCount == 0 }
        }
        tryLoadClass(cl, "com.xiaomi.voiceassist.baselibrary.uiagent.b")?.takeIf(validator)?.let {
            return LocatedClass(it, false, "primary:com.xiaomi.voiceassist.baselibrary.uiagent.b")
        }
        withClassCache("uiagent_state", cl, validator) { dk ->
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
                }.firstOrNull()?.getInstance(cl)
            } catch (t: Throwable) {
                ModuleLogger.w("DexKit", "locateUiAgentStateClass error: ${t.message}")
                null
            }
        }?.let { return it }
        return null
    }

    fun locateVoiceSettingFragment(cl: ClassLoader): LocatedMethod? {
        val cls = tryLoadClass(cl, "com.xiaomi.voiceassistant.settings.mvi.MiuiVoiceSettingFragment")
            ?: run {
                ModuleLogger.w("Locator", "MiuiVoiceSettingFragment not found")
                return null
            }
        val prefScreenCls = tryLoadClass(cl, "androidx.preference.PreferenceScreen")
        if (prefScreenCls != null) {
            locateMethod(cls, "k0", arrayOf(prefScreenCls)) { m ->
                m.parameterCount == 1 && m.parameterTypes[0] == prefScreenCls && m.returnType == Void.TYPE
            }?.let { return it }
        }
        return locateMethod(cls, "onCreatePreferences", arrayOf(android.os.Bundle::class.java, String::class.java)) { m ->
            m.name == "onCreatePreferences" && m.parameterCount == 2
        }
    }
}
