package io.github.wahaya1122.xiaoaiopenai.hook.dexkit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File
import java.nio.file.Files

class DexKitCacheTest {

    @Test
    fun initBatchAndFingerprintReset_workWithoutNestedLockErrors() {
        val tempRoot = Files.createTempDirectory("dexkit-cache-test").toFile()
        try {
            val apkFile = File(tempRoot, "host.apk").apply { writeText("v1-apk") }
            val dataDir = File(tempRoot, "data").apply { mkdirs() }

            DexKitCache.init(apkFile.absolutePath, dataDir.absolutePath)
            DexKitCache.beginBatch()
            DexKitCache.putClass("sample_cls", String::class.java)
            DexKitCache.putMethod("sample_mtd", String::class.java.getDeclaredMethod("length"))

            val cacheFile = File(dataDir, "files/xiaoai_openai_dexkit_cache.properties")
            // Should not flush until flushBatch is called.
            assertEquals(false, cacheFile.readText().contains("cls_sample_cls"))

            DexKitCache.flushBatch()
            assertEquals(true, cacheFile.readText().contains("cls_sample_cls"))
            assertNotNull(DexKitCache.getCachedClass("sample_cls", String::class.java.classLoader ?: ClassLoader.getSystemClassLoader()))
            assertNotNull(DexKitCache.getCachedMethod("sample_mtd", String::class.java.classLoader ?: ClassLoader.getSystemClassLoader()))

            // No stray .tmp files should remain after atomic rename.
            val tmpFiles = File(dataDir, "files").listFiles { _, name -> name.endsWith(".tmp") }.orEmpty()
            assertEquals(0, tmpFiles.size)

            // Changing APK content resets fingerprint and clears stale cache entries.
            apkFile.writeText("v2-apk-different-length")
            DexKitCache.init(apkFile.absolutePath, dataDir.absolutePath)
            assertNull(DexKitCache.getCachedClass("sample_cls", String::class.java.classLoader ?: ClassLoader.getSystemClassLoader()))
            assertEquals(1, DexKitCache.getSnapshotForTest().size)
        } finally {
            tempRoot.deleteRecursively()
        }
    }
}
