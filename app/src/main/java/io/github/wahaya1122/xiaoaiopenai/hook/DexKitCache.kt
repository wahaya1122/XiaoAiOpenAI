package io.github.wahaya1122.xiaoaiopenai.hook

import io.github.wahaya1122.xiaoaiopenai.log.ModuleLogger
import java.io.File
import java.lang.reflect.Method
import java.util.Properties

object DexKitCache {
    private const val CACHE_FILE_NAME = "xiaoai_openai_dexkit_cache.properties"
    private const val KEY_APK_FINGERPRINT = "__apk_fingerprint__"

    private val lock = Any()
    private val props = Properties()

    @Volatile
    private var cacheFile: File? = null

    fun init(apkPath: String?, dataDir: String?) {
        if (apkPath.isNullOrBlank() || dataDir.isNullOrBlank()) return
        val apkFile = File(apkPath)
        val fingerprint = "${apkFile.length()}_${apkFile.lastModified()}"
        val filesDir = File(dataDir, "files").apply { mkdirs() }
        val file = File(filesDir, CACHE_FILE_NAME)
        synchronized(lock) {
            cacheFile = file
            props.clear()
            if (file.exists()) {
                try {
                    file.inputStream().use { props.load(it) }
                } catch (_: Throwable) {
                    props.clear()
                }
            }
            val cachedFp = props.getProperty(KEY_APK_FINGERPRINT)
            if (cachedFp != fingerprint) {
                props.clear()
                props.setProperty(KEY_APK_FINGERPRINT, fingerprint)
                saveLocked()
                ModuleLogger.i("DexKitCache", "Host APK changed ($cachedFp -> $fingerprint), cache reset")
            }
        }
    }

    fun getCachedClass(key: String, cl: ClassLoader): Class<*>? {
        val className = synchronized(lock) { props.getProperty("cls_$key") } ?: return null
        return try {
            Class.forName(className, false, cl)
        } catch (_: Throwable) {
            null
        }
    }

    fun putClass(key: String, cls: Class<*>) {
        synchronized(lock) {
            props.setProperty("cls_$key", cls.name)
            saveLocked()
        }
    }

    fun getCachedMethod(key: String, cl: ClassLoader): Method? {
        val raw = synchronized(lock) { props.getProperty("mtd_$key") } ?: return null
        val parts = raw.split("#")
        if (parts.size < 2) return null
        val className = parts[0]
        val methodName = parts[1]
        val paramNames = if (parts.size >= 3 && parts[2].isNotEmpty()) parts[2].split(",") else emptyList()
        return try {
            val cls = Class.forName(className, false, cl)
            val paramTypes = paramNames.map { resolveType(it, cl) }.toTypedArray()
            cls.getDeclaredMethod(methodName, *paramTypes).apply { isAccessible = true }
        } catch (_: Throwable) {
            null
        }
    }

    fun putMethod(key: String, method: Method) {
        val params = method.parameterTypes.joinToString(",") { it.name }
        synchronized(lock) {
            props.setProperty("mtd_$key", "${method.declaringClass.name}#${method.name}#$params")
            saveLocked()
        }
    }

    private fun saveLocked() {
        val file = cacheFile ?: return
        try {
            file.outputStream().use { props.store(it, "XiaoAiOpenAI DexKit Cache") }
        } catch (_: Throwable) {
        }
    }

    private fun resolveType(name: String, cl: ClassLoader): Class<*> = when (name) {
        "boolean" -> Boolean::class.javaPrimitiveType!!
        "byte" -> Byte::class.javaPrimitiveType!!
        "short" -> Short::class.javaPrimitiveType!!
        "int" -> Int::class.javaPrimitiveType!!
        "long" -> Long::class.javaPrimitiveType!!
        "float" -> Float::class.javaPrimitiveType!!
        "double" -> Double::class.javaPrimitiveType!!
        "char" -> Char::class.javaPrimitiveType!!
        "void" -> Void.TYPE
        else -> Class.forName(name, false, cl)
    }
}
