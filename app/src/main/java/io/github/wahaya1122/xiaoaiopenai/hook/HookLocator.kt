package io.github.wahaya1122.xiaoaiopenai.hook

import io.github.wahaya1122.xiaoaiopenai.log.ModuleLogger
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

object HookLocator {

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
        return locateClass(cl, "sm.a", obfuscatedAlphabetNames("sm"), validator)
    }

    fun locateProviderCompatClass(cl: ClassLoader): LocatedClass? {
        val validator: (Class<*>) -> Boolean = { cls ->
            val names = cls.declaredMethods.map { it.name }.toSet()
            "getThinkingFormat" in names
        }
        return locateClass(cl, "sm.f", obfuscatedAlphabetNames("sm"), validator)
    }

    fun locateDynLlmClient(cl: ClassLoader): LocatedMethod? {
        val validator: (Class<*>) -> Boolean = { cls ->
            cls.declaredMethods.any { it.name == "streamCompletion" && it.parameterCount == 4 }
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
        val wClass = tryLoadClass(cl, "u92.w") ?: return null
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
        val method = locateMethod(
            located.clazz,
            "r",
            arrayOf(wClass, providerCompatClass, llmConfigClass)
        ) { m ->
            m.parameterCount == 3 &&
                m.returnType == Void.TYPE &&
                m.parameterTypes[0] == wClass &&
                m.parameterTypes[1] == providerCompatClass &&
                m.parameterTypes[2] == llmConfigClass
        } ?: return null
        return LocatedMethod(
            method.method,
            located.usedFallback || method.usedFallback,
            "${located.detail}.${method.method.name}"
        )
    }

    fun locateResponsesClientThinking(
        cl: ClassLoader,
        llmConfigClass: Class<*>,
        providerCompatClass: Class<*>
    ): LocatedMethod? {
        val wClass = tryLoadClass(cl, "u92.w") ?: return null
        val validator: (Class<*>) -> Boolean = { cls ->
            cls.declaredMethods.any { m ->
                m.name == "G" && m.parameterCount == 3 &&
                    m.parameterTypes[0] == wClass &&
                    m.parameterTypes[1] == providerCompatClass &&
                    m.parameterTypes[2] == llmConfigClass
            } || (cls.name != "qm.i" && cls.declaredMethods.any { m ->
                m.parameterCount == 3 &&
                    m.returnType == Void.TYPE &&
                    m.parameterTypes[0] == wClass &&
                    m.parameterTypes[1] == providerCompatClass &&
                    m.parameterTypes[2] == llmConfigClass &&
                    cls.declaredMethods.any { it.name == "streamCompletion" }
            })
        }
        val located = locateClass(cl, "qm.j", obfuscatedAlphabetNames("qm"), validator) ?: return null
        val method = locateMethod(
            located.clazz,
            "G",
            arrayOf(wClass, providerCompatClass, llmConfigClass)
        ) { m ->
            m.parameterCount == 3 &&
                m.returnType == Void.TYPE &&
                m.parameterTypes[0] == wClass &&
                m.parameterTypes[1] == providerCompatClass &&
                m.parameterTypes[2] == llmConfigClass
        } ?: return null
        return LocatedMethod(
            method.method,
            located.usedFallback || method.usedFallback,
            "${located.detail}.${method.method.name}"
        )
    }

    fun locateAnthropicBuildRequest(cl: ClassLoader, llmConfigClass: Class<*>): LocatedMethod? {
        val jsonArrayClass = tryLoadClass(cl, "kotlinx.serialization.json.JsonArray") ?: return null
        val jsonObjectClass = tryLoadClass(cl, "kotlinx.serialization.json.JsonObject") ?: return null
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
        return LocatedMethod(
            method.method,
            located.usedFallback || method.usedFallback,
            "${located.detail}.${method.method.name}"
        )
    }

    fun locateAiModeManager(cl: ClassLoader): LocatedMethod? {
        val validator: (Class<*>) -> Boolean = { cls ->
            cls.declaredMethods.any { it.name == "getCurrentMode" && it.parameterCount == 0 }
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
        val located = locateClass(cl, "e51.b0", obfuscatedAlphabetNames("e51"), validator) ?: return null
        val m = located.clazz.declaredMethods.firstOrNull {
            it.name == "resolveEngineId" && it.parameterCount == 1
        } ?: return null
        m.isAccessible = true
        return LocatedMethod(m, located.usedFallback, located.detail + ".resolveEngineId")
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
