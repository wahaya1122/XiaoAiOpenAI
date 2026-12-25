package io.github.wahaya1122.xiaoaiopenai.hook.uiagent

import android.accessibilityservice.AccessibilityService
import android.app.ActivityManager
import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.os.Binder
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Parcel
import android.os.SystemClock
import android.util.Base64
import android.util.DisplayMetrics
import android.view.Display
import android.view.InputEvent
import android.view.KeyEvent
import android.view.WindowManager
import android.view.accessibility.AccessibilityNodeInfo
import io.github.wahaya1122.xiaoaiopenai.domain.UiAgentCoordMode
import io.github.wahaya1122.xiaoaiopenai.log.ModuleLogger
import java.io.ByteArrayOutputStream
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.lang.reflect.Proxy
import java.util.ArrayDeque
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.max
import kotlin.math.roundToInt

data class CapturedScreen(
    val jpegBase64: String,
    val imageWidth: Int,
    val imageHeight: Int,
    val screenWidth: Int,
    val screenHeight: Int
)

data class ForegroundAppInfo(
    val packageName: String = "",
    val activityName: String = ""
)

sealed class ActionExecResult {
    data object Ok : ActionExecResult()
    data class Failed(val reason: String) : ActionExecResult()
    data class PermissionDenied(val isBlacklist: Boolean) : ActionExecResult()
}

class UiAgentHostExecutor(
    private val classLoader: ClassLoader,
    private val mainHandler: Handler,
    private val screenshotUtilClass: Class<*>?,
    private val inputHelperClass: Class<*>?,
    private val inputEventUtilsClass: Class<*>? = null,
    private val launchAppClass: Class<*>?,
    private val taskUtilsClass: Class<*>?,
    private val getUiBridgeMethod: Method?
) {
    private val screenshotSingleton: Any? by lazy { resolveSingleton(screenshotUtilClass) }
    private val inputHelperSingleton: Any? by lazy { resolveSingleton(inputHelperClass) }
    private val inputEventUtilsSingleton: Any? by lazy { resolveSingleton(inputEventUtilsClass) }
    private val launchAppSingleton: Any? by lazy { resolveSingleton(launchAppClass) }
    private val taskUtilsSingleton: Any? by lazy { resolveSingleton(taskUtilsClass) }

    private val mTakeScreenshot: Method? by lazy {
        screenshotUtilClass?.declaredMethods?.firstOrNull { m ->
            m.name == "takeScreenshotAndExcludeSelf" &&
                m.parameterCount == 5 &&
                m.returnType == Bitmap::class.java
        }?.apply { isAccessible = true }
    }

    private val mMockClick: Method? by lazy {
        inputHelperClass?.declaredMethods?.firstOrNull { m ->
            m.name == "mockClickInDisplay" && m.parameterCount == 9
        }?.apply { isAccessible = true }
    }

    private val mMockScroll: Method? by lazy {
        inputHelperClass?.declaredMethods?.firstOrNull { m ->
            m.name == "mockScrollInDisplay" && m.parameterCount == 11
        }?.apply { isAccessible = true }
    }

    private val mSendBack: Method? by lazy {
        inputHelperClass?.declaredMethods?.firstOrNull { m ->
            m.name == "sendBack" && m.parameterCount == 5
        }?.apply { isAccessible = true }
    }

    private val mSendEnter: Method? by lazy {
        inputHelperClass?.declaredMethods?.firstOrNull { m ->
            m.name == "sendEnter" && m.parameterCount == 6
        }?.apply { isAccessible = true }
    }

    private val mClearCurrText: Method? by lazy {
        inputHelperClass?.declaredMethods?.firstOrNull { m ->
            m.name == "clearCurrTextInDisplay" && m.parameterCount == 6
        }?.apply { isAccessible = true }
    }

    private val mInjectEventDirectly: Method? by lazy {
        inputHelperClass?.declaredMethods?.firstOrNull { m ->
            m.name == "injectEventIntoDisplayDirectly" &&
                m.parameterCount == 6 &&
                m.parameterTypes[0] == Context::class.java &&
                m.parameterTypes[2] == Int::class.javaPrimitiveType &&
                InputEvent::class.java.isAssignableFrom(m.parameterTypes[3]) &&
                m.parameterTypes[4].isInterface &&
                m.parameterTypes[5] == Boolean::class.javaPrimitiveType
        }?.apply { isAccessible = true }
    }

    private val mInsertTextForCatcher: Method? by lazy {
        inputEventUtilsClass?.declaredMethods?.firstOrNull { m ->
            m.name == "insertTextForCatcher" &&
                m.parameterCount == 8 &&
                m.parameterTypes[0] == Context::class.java &&
                m.parameterTypes[1] == Int::class.javaPrimitiveType &&
                m.parameterTypes[2] == String::class.java &&
                m.parameterTypes[3] == String::class.java &&
                m.parameterTypes[4] == Int::class.javaPrimitiveType &&
                m.parameterTypes[5].isInterface &&
                m.parameterTypes[6] == Boolean::class.javaPrimitiveType
        }?.apply { isAccessible = true }
    }

    private val mInjectTextToDisplay: Method? by lazy {
        inputEventUtilsClass?.declaredMethods?.firstOrNull { m ->
            m.name == "injectTextToDisplay" &&
                m.parameterCount == 4 &&
                m.parameterTypes[0] == String::class.java &&
                m.parameterTypes[1] == Int::class.javaPrimitiveType &&
                m.parameterTypes[3].isInterface
        }?.apply { isAccessible = true }
    }

    private val mLaunchApp: Method? by lazy {
        launchAppClass?.declaredMethods?.firstOrNull { m ->
            m.name == "launchApp" &&
                m.parameterCount == 2 &&
                m.parameterTypes[0] == Context::class.java &&
                m.parameterTypes[1] == String::class.java
        }?.apply { isAccessible = true }
    }

    private val mGetTopTaskOfDisplay: Method? by lazy {
        taskUtilsClass?.declaredMethods?.firstOrNull { m ->
            m.name == "getTopTaskOfDisplay" &&
                m.parameterCount == 1 &&
                m.parameterTypes[0] == Int::class.javaPrimitiveType
        }?.apply { isAccessible = true }
    }

    private val mGetTopTaskOfDefault: Method? by lazy {
        taskUtilsClass?.declaredMethods?.firstOrNull { m ->
            m.name == "getTopTaskOfDefaultDisplay" && m.parameterCount == 0
        }?.apply { isAccessible = true }
    }

    private val mVoiceServiceGetter: Method? by lazy {
        runCatching {
            Class.forName(
                "com.miui.voiceassist.accessibility.VoiceAccessibilityService",
                false,
                classLoader
            ).getMethod("getVoiceServiceInstance")
        }.getOrNull()
    }

    fun isReadyForBasicControl(): Boolean =
        screenshotSingleton != null &&
            mTakeScreenshot != null &&
            inputHelperSingleton != null &&
            mMockClick != null &&
            mMockScroll != null

    fun summary(): String {
        val textCap = when {
            inputEventUtilsSingleton != null && (mInsertTextForCatcher != null || mInjectTextToDisplay != null) ->
                "Catcher+多级兜底"
            mInjectEventDirectly != null -> "多级兜底"
            else -> "无障碍兜底"
        }
        val parts = buildList {
            add("截屏=${if (screenshotSingleton != null && mTakeScreenshot != null) "OK" else "缺失"}")
            add("触控=${if (inputHelperSingleton != null && mMockClick != null && mMockScroll != null) "OK" else "缺失"}")
            add("文本注入=$textCap")
            add("启动=${if (launchAppSingleton != null && mLaunchApp != null) "OK" else "系统兜底"}")
            add("任务=${if (taskUtilsSingleton != null && (mGetTopTaskOfDisplay != null || mGetTopTaskOfDefault != null)) "OK" else "无障碍兜底"}")
            add("收起面板=${if (getUiBridgeMethod != null) "OK" else "跳过"}")
        }
        return parts.joinToString(" · ")
    }

    fun getApplicationContext(): Context? = runCatching {
        Class.forName("android.app.ActivityThread")
            .getMethod("currentApplication")
            .invoke(null) as? Application
    }.getOrNull()

    fun dismissXiaoAiBoard() {
        val getter = getUiBridgeMethod ?: return
        mainHandler.post {
            runCatching {
                val bridge = getter.invoke(null) ?: return@runCatching
                val exitMethod = bridge.javaClass.getMethod("exitBoardNoAnimation", Boolean::class.javaPrimitiveType)
                exitMethod.invoke(bridge, false)
            }.onFailure { err ->
                ModuleLogger.w("UIAgent", "dismissXiaoAiBoard failed: ${err.message}")
            }
        }
    }

    fun getForegroundAppInfo(): ForegroundAppInfo {
        runCatching {
            val helper = taskUtilsSingleton
            val taskInfo = when {
                helper != null && mGetTopTaskOfDisplay != null ->
                    mGetTopTaskOfDisplay?.invoke(helper, Display.DEFAULT_DISPLAY)
                helper != null && mGetTopTaskOfDefault != null ->
                    mGetTopTaskOfDefault?.invoke(helper)
                else -> null
            } as? ActivityManager.RunningTaskInfo
            val comp = taskInfo?.topActivity
            if (comp != null) {
                return ForegroundAppInfo(
                    packageName = comp.packageName.orEmpty(),
                    activityName = comp.className.orEmpty()
                )
            }
        }

        val service = getAccessibilityService()
        val pkg = runCatching { service?.rootInActiveWindow?.packageName?.toString().orEmpty() }.getOrDefault("")
        return ForegroundAppInfo(packageName = pkg, activityName = "")
    }

    fun captureEncodedScreenshot(maxEdge: Int, quality: Int): CapturedScreen? {
        val ctx = getApplicationContext() ?: return null
        val helper = screenshotSingleton ?: return null
        val takeMethod = mTakeScreenshot ?: return null

        val dm = ctx.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
        val display = dm?.getDisplay(Display.DEFAULT_DISPLAY)
        val (screenW, screenH) = getRealScreenSize(ctx)
        if (screenW <= 0 || screenH <= 0) return null

        var rawBitmap: Bitmap? = null
        var softwareBitmap: Bitmap? = null
        var scaledBitmap: Bitmap? = null
        return try {
            rawBitmap = takeMethod.invoke(helper, screenW, screenH, display, true, false) as? Bitmap
            if (rawBitmap == null) {
                ModuleLogger.w("UIAgent", "takeScreenshotAndExcludeSelf returned null")
                return null
            }

            val baseBitmap = if (rawBitmap.config == Bitmap.Config.HARDWARE) {
                softwareBitmap = rawBitmap.copy(Bitmap.Config.ARGB_8888, false)
                softwareBitmap ?: return null
            } else {
                rawBitmap
            }

            val origW = baseBitmap.width
            val origH = baseBitmap.height
            val longest = max(origW, origH)
            val targetBitmap = if (longest > maxEdge && maxEdge > 0) {
                val scale = maxEdge.toFloat() / longest.toFloat()
                val newW = max(1, (origW * scale).roundToInt())
                val newH = max(1, (origH * scale).roundToInt())
                scaledBitmap = Bitmap.createScaledBitmap(baseBitmap, newW, newH, true)
                scaledBitmap
            } else {
                baseBitmap
            }

            val baos = ByteArrayOutputStream()
            targetBitmap.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(30, 95), baos)
            val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
            CapturedScreen(
                jpegBase64 = b64,
                imageWidth = targetBitmap.width,
                imageHeight = targetBitmap.height,
                screenWidth = screenW,
                screenHeight = screenH
            )
        } catch (t: Throwable) {
            val root = if (t is InvocationTargetException) t.targetException ?: t else t
            ModuleLogger.e("UIAgent", "captureEncodedScreenshot failed: ${root.javaClass.simpleName}: ${root.message}", root)
            null
        } finally {
            runCatching { if (scaledBitmap != null && scaledBitmap !== softwareBitmap && scaledBitmap !== rawBitmap) scaledBitmap.recycle() }
            runCatching { if (softwareBitmap != null && softwareBitmap !== rawBitmap) softwareBitmap.recycle() }
            runCatching { if (rawBitmap != null && !rawBitmap.isRecycled) rawBitmap.recycle() }
        }
    }

    fun collectAccessibilityHint(
        screenWidth: Int,
        screenHeight: Int,
        imageWidth: Int,
        imageHeight: Int,
        coordMode: UiAgentCoordMode
    ): String? = runCatching {
        val service = getAccessibilityService() ?: return@runCatching null
        val root = service.rootInActiveWindow ?: return@runCatching null
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        val lines = mutableListOf<String>()
        var visited = 0
        val rect = Rect()

        while (queue.isNotEmpty() && visited < 250 && lines.size < 40) {
            val node = queue.removeFirst()
            visited++
            val childCount = node.childCount
            for (i in 0 until childCount) {
                node.getChild(i)?.let { queue.addLast(it) }
            }
            if (!node.isVisibleToUser) continue

            val text = node.text?.toString()?.trim().orEmpty()
            val desc = node.contentDescription?.toString()?.trim().orEmpty()
            val label = text.ifEmpty { desc }.replace("\n", " ").take(28)
            val interactive = node.isClickable || node.isEditable || node.isLongClickable
            if (label.isEmpty() && !node.isEditable) continue
            if (!interactive && label.length < 2) continue

            node.getBoundsInScreen(rect)
            if (rect.width() <= 0 || rect.height() <= 0) continue
            val cx = rect.centerX().coerceIn(0, max(0, screenWidth - 1))
            val cy = rect.centerY().coerceIn(0, max(0, screenHeight - 1))
            val coordStr = UiAgentCoordMapper.formatCoordPair(
                px = cx,
                py = cy,
                screenWidth = screenWidth,
                screenHeight = screenHeight,
                imageWidth = imageWidth,
                imageHeight = imageHeight,
                mode = coordMode
            )
            val tag = buildString {
                if (node.isEditable) append("输入框")
                else if (node.isClickable) append("按钮")
                else append("文本")
            }
            lines.add("[$tag] ${label.ifEmpty { "(无文字)" }} @ $coordStr")
        }
        lines.takeIf { it.isNotEmpty() }?.joinToString("\n")
    }.getOrNull()

    fun tap(xPx: Int, yPx: Int, durationMs: Int, topPkg: String): ActionExecResult {
        val ctx = getApplicationContext() ?: return ActionExecResult.Failed("无法获取宿主 Context")
        val helper = inputHelperSingleton ?: return ActionExecResult.Failed("触控原语未就绪")
        val method = mMockClick ?: return ActionExecResult.Failed("mockClickInDisplay 未定位")
        val callbackType = method.parameterTypes[6]
        return invokeWithInputCallback(callbackType, timeoutMs = durationMs.toLong() + 3000L) { cb ->
            method.invoke(
                helper,
                ctx,
                arrayOf(topPkg),
                xPx,
                yPx,
                durationMs.coerceIn(30, 3000),
                Display.DEFAULT_DISPLAY,
                cb,
                true,
                null
            )
        }
    }

    fun swipe(
        startX: Int,
        startY: Int,
        endX: Int,
        endY: Int,
        durationMs: Int,
        topPkg: String
    ): ActionExecResult {
        val ctx = getApplicationContext() ?: return ActionExecResult.Failed("无法获取宿主 Context")
        val helper = inputHelperSingleton ?: return ActionExecResult.Failed("触控原语未就绪")
        val method = mMockScroll ?: return ActionExecResult.Failed("mockScrollInDisplay 未定位")
        val callbackType = method.parameterTypes[8]
        return invokeWithInputCallback(callbackType, timeoutMs = durationMs.toLong() + 4000L) { cb ->
            method.invoke(
                helper,
                ctx,
                arrayOf(topPkg),
                startX,
                startY,
                endX,
                endY,
                durationMs.coerceIn(150, 2000).toLong(),
                Display.DEFAULT_DISPLAY,
                cb,
                true,
                null
            )
        }
    }

    fun pressBack(topPkg: String): ActionExecResult {
        val ctx = getApplicationContext() ?: return ActionExecResult.Failed("无法获取宿主 Context")
        val helper = inputHelperSingleton
        val method = mSendBack
        if (helper != null && method != null) {
            val callbackType = method.parameterTypes[3]
            val res = invokeWithInputCallback(callbackType, timeoutMs = 3000L) { cb ->
                method.invoke(helper, ctx, arrayOf(topPkg), Display.DEFAULT_DISPLAY, cb, true)
            }
            if (res is ActionExecResult.Ok || res is ActionExecResult.PermissionDenied) {
                return res
            }
        }
        val svc = getAccessibilityService()
        return if (svc?.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK) == true) {
            ActionExecResult.Ok
        } else {
            ActionExecResult.Failed("返回键执行失败")
        }
    }

    fun pressEnter(topPkg: String): ActionExecResult {
        val ctx = getApplicationContext() ?: return ActionExecResult.Failed("无法获取宿主 Context")
        val helper = inputHelperSingleton ?: return ActionExecResult.Failed("输入原语未就绪")
        val method = mSendEnter ?: return ActionExecResult.Failed("sendEnter 未定位")
        val callbackType = method.parameterTypes[3]
        return invokeWithInputCallback(callbackType, timeoutMs = 3000L) { cb ->
            method.invoke(helper, ctx, arrayOf(topPkg), Display.DEFAULT_DISPLAY, cb, true, null)
        }
    }

    fun clearFocusedText(topPkg: String): ActionExecResult {
        val ctx = getApplicationContext() ?: return ActionExecResult.Failed("无法获取宿主 Context")
        val helper = inputHelperSingleton ?: return ActionExecResult.Failed("输入原语未就绪")
        val method = mClearCurrText ?: return ActionExecResult.Failed("clearCurrTextInDisplay 未定位")
        val callbackType = method.parameterTypes[3]
        return invokeWithInputCallback(callbackType, timeoutMs = 3000L) { cb ->
            method.invoke(helper, ctx, arrayOf(topPkg), Display.DEFAULT_DISPLAY, cb, true, null)
        }
    }

    fun typeText(
        text: String,
        clearFirst: Boolean,
        submit: Boolean,
        topPkg: String,
        cancelSignal: AtomicBoolean? = null
    ): ActionExecResult {
        val ctx = getApplicationContext() ?: return ActionExecResult.Failed("无法获取宿主 Context")
        var targetPkg = topPkg.ifBlank { getForegroundAppInfo().packageName }

        if (clearFirst) {
            val clearRes = clearFocusedText(targetPkg)
            if (clearRes is ActionExecResult.PermissionDenied) return clearRes
            sleepQuietly(120L, cancelSignal)
        }

        // Attempt 1: verified tiers (Accessibility -> ContentCatcher -> AIInputTextManager)
        var res = tryVerifiedTextInput(ctx, text, targetPkg)
        if (res is ActionExecResult.PermissionDenied) return res

        // Attempt 2: settle pause + foreground refresh + retry
        if (res !is ActionExecResult.Ok && cancelSignal?.get() != true) {
            ModuleLogger.i("UIAgent", "typeText attempt 1 failed, settling 350ms before retry (pkg=$targetPkg)")
            sleepQuietly(350L, cancelSignal)
            if (cancelSignal?.get() == true) return ActionExecResult.Failed("已取消")
            targetPkg = getForegroundAppInfo().packageName.ifBlank { targetPkg }
            if (clearFirst) {
                val clearRes = clearFocusedText(targetPkg)
                if (clearRes is ActionExecResult.PermissionDenied) return clearRes
                sleepQuietly(100L, cancelSignal)
            }
            res = tryVerifiedTextInput(ctx, text, targetPkg)
            if (res is ActionExecResult.PermissionDenied) return res
        }

        // Tier 4: Clipboard + ACTION_PASTE / Ctrl+V fallback
        if (res !is ActionExecResult.Ok && cancelSignal?.get() != true) {
            ModuleLogger.i("UIAgent", "typeText verified tiers failed, trying Clipboard+Paste fallback (pkg=$targetPkg)")
            res = tryClipboardPaste(ctx, text, targetPkg)
            if (res is ActionExecResult.PermissionDenied) return res
        }

        if (res !is ActionExecResult.Ok) {
            return res
        }

        if (submit && cancelSignal?.get() != true) {
            sleepQuietly(200L, cancelSignal)
            val enterRes = pressEnter(targetPkg)
            if (enterRes is ActionExecResult.PermissionDenied) return enterRes
        }
        return ActionExecResult.Ok
    }

    private fun tryVerifiedTextInput(ctx: Context, text: String, targetPkg: String): ActionExecResult {
        // Tier 1: Accessibility ACTION_SET_TEXT (focus node or visible editable node scan)
        val svc = getAccessibilityService()
        if (svc != null) {
            val editableNode = runCatching { findEditableAccessibilityNode(svc) }.getOrNull()
            if (editableNode != null) {
                val args = Bundle().apply {
                    putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
                }
                val ok = runCatching {
                    editableNode.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
                }.getOrDefault(false)
                if (ok) {
                    ModuleLogger.i("UIAgent", "typeText succeeded via Accessibility ACTION_SET_TEXT")
                    return ActionExecResult.Ok
                }
                ModuleLogger.w("UIAgent", "typeText Accessibility ACTION_SET_TEXT returned false")
            }
        }

        // Tier 2: HyperOS 3+ ContentCatcherManager (r21.i)
        val catcherRes = tryContentCatcherInsert(ctx, text, targetPkg)
        if (catcherRes is ActionExecResult.Ok || catcherRes is ActionExecResult.PermissionDenied) {
            return catcherRes
        }

        // Tier 3: AIInputTextManager with real Binder callback verification
        if (tryAiInputTextManager(ctx, text)) {
            ModuleLogger.i("UIAgent", "typeText succeeded via AIInputTextManager (verified)")
            return ActionExecResult.Ok
        }

        return ActionExecResult.Failed("文本输入失败：请确认输入框已聚焦")
    }

    private fun tryContentCatcherInsert(ctx: Context, text: String, targetPkg: String): ActionExecResult {
        val singleton = inputEventUtilsSingleton ?: return ActionExecResult.Failed("ContentCatcher 原语未定位")
        val insertMethod = mInsertTextForCatcher
        if (insertMethod != null && targetPkg.isNotBlank()) {
            val uid = resolveForegroundAppUid(ctx, targetPkg)
            val callbackType = insertMethod.parameterTypes[5]
            val res = invokeWithInputCallback(callbackType, timeoutMs = 3500L) { cb ->
                insertMethod.invoke(
                    singleton,
                    ctx,
                    uid,
                    targetPkg,
                    text,
                    Display.DEFAULT_DISPLAY,
                    cb,
                    true,
                    null
                )
            }
            if (res is ActionExecResult.Ok) {
                ModuleLogger.i("UIAgent", "typeText succeeded via ContentCatcher (insertTextForCatcher)")
                return res
            }
            if (res is ActionExecResult.PermissionDenied) return res
            ModuleLogger.w("UIAgent", "insertTextForCatcher failed: ${(res as ActionExecResult.Failed).reason}")
            return res
        }

        val injectMethod = mInjectTextToDisplay ?: return ActionExecResult.Failed("injectTextToDisplay 未定位")
        val fn1Type = injectMethod.parameterTypes[3]
        val hostUnit = runCatching {
            Class.forName("kotlin.Unit", false, fn1Type.classLoader).getField("INSTANCE").get(null)
        }.getOrNull()
        val latch = CountDownLatch(1)
        val resultRef = AtomicReference<Boolean?>()
        val proxy = Proxy.newProxyInstance(
            fn1Type.classLoader,
            arrayOf(fn1Type)
        ) { self, method, args ->
            when (method.name) {
                "invoke" -> {
                    val ok = (args?.getOrNull(0) as? Boolean) == true
                    resultRef.compareAndSet(null, ok)
                    latch.countDown()
                    hostUnit
                }
                "toString" -> "UiAgentTextCallback"
                "hashCode" -> System.identityHashCode(self)
                "equals" -> (args?.getOrNull(0) === self)
                else -> null
            }
        }
        return try {
            injectMethod.invoke(singleton, text, Display.DEFAULT_DISPLAY, null, proxy)
            val completed = latch.await(3500L, TimeUnit.MILLISECONDS)
            if (completed && resultRef.get() == true) {
                ModuleLogger.i("UIAgent", "typeText succeeded via ContentCatcher (injectTextToDisplay)")
                ActionExecResult.Ok
            } else {
                val reason = if (!completed) "timeout" else "returned false"
                ModuleLogger.w("UIAgent", "injectTextToDisplay failed: $reason")
                ActionExecResult.Failed("ContentCatcher 注入失败：$reason")
            }
        } catch (t: Throwable) {
            val root = if (t is InvocationTargetException) t.targetException ?: t else t
            ModuleLogger.w("UIAgent", "injectTextToDisplay error: ${root.javaClass.simpleName}: ${root.message}")
            ActionExecResult.Failed("ContentCatcher 注入异常：${root.message}")
        }
    }

    private fun tryAiInputTextManager(ctx: Context, text: String): Boolean = runCatching {
        val mgrCls = Class.forName("com.xiaomi.aiinput.AIInputTextManager", false, classLoader)
        val mgr = mgrCls.getMethod("getInstance", Context::class.java).invoke(null, ctx) ?: return@runCatching false
        val client = mgrCls.getMethod("getAIInputTextClient").invoke(mgr) ?: run {
            ModuleLogger.i("UIAgent", "AIInputTextManager client is null")
            return@runCatching false
        }

        val listenerDescriptor = "com.xiaomi.aiinput.AIInputResultListener"
        val listenerCls = Class.forName(listenerDescriptor, false, classLoader)
        val stubCls = Class.forName("$listenerDescriptor\$Stub", false, classLoader)
        val latch = CountDownLatch(1)
        val resultBool = AtomicBoolean(false)

        val callbackBinder = object : Binder() {
            override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
                when (code) {
                    IBinder.INTERFACE_TRANSACTION -> {
                        reply?.writeString(listenerDescriptor)
                        return true
                    }
                    1 -> { // onGetFocusedAITextInfo
                        data.enforceInterface(listenerDescriptor)
                        latch.countDown()
                        reply?.writeNoException()
                        reply?.writeInt(0)
                        return true
                    }
                    2 -> { // onHandleTextView(int code, boolean success)
                        data.enforceInterface(listenerDescriptor)
                        val handleCode = data.readInt()
                        val ok = data.readInt() != 0
                        ModuleLogger.i("UIAgent", "AIInputTextManager onHandleTextView code=$handleCode ok=$ok")
                        resultBool.set(ok)
                        latch.countDown()
                        reply?.writeNoException()
                        return true
                    }
                }
                return super.onTransact(code, data, reply, flags)
            }
        }

        val listenerProxy = stubCls.getMethod("asInterface", IBinder::class.java).invoke(null, callbackBinder)
        val insertMethod = client.javaClass.getMethod("insertFocusedAIText", String::class.java, listenerCls)
        insertMethod.invoke(client, text, listenerProxy)
        val completed = latch.await(1200L, TimeUnit.MILLISECONDS)
        completed && resultBool.get()
    }.onFailure { err ->
        val root = if (err is InvocationTargetException) err.targetException ?: err else err
        ModuleLogger.w("UIAgent", "tryAiInputTextManager failed: ${root.javaClass.simpleName}: ${root.message}")
    }.getOrDefault(false)

    private fun tryClipboardPaste(ctx: Context, text: String, targetPkg: String): ActionExecResult {
        if (!setClipboardText(ctx, text)) {
            return ActionExecResult.Failed("文本输入失败：所有注入通道均未成功且剪贴板不可用")
        }
        sleepQuietly(80L, null)

        val svc = getAccessibilityService()
        if (svc != null) {
            val editableNode = runCatching { findEditableAccessibilityNode(svc) }.getOrNull()
            if (editableNode != null) {
                val pasted = runCatching {
                    editableNode.performAction(AccessibilityNodeInfo.ACTION_PASTE)
                }.getOrDefault(false)
                if (pasted) {
                    ModuleLogger.i("UIAgent", "typeText succeeded via Clipboard + ACTION_PASTE")
                    return ActionExecResult.Ok
                }
            }
        }

        val helper = inputHelperSingleton
        val injectDirect = mInjectEventDirectly
        if (helper != null && injectDirect != null) {
            val now = SystemClock.uptimeMillis()
            val downEvent = KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_V, 0, KeyEvent.META_CTRL_ON)
            val callbackType = injectDirect.parameterTypes[4]
            val downRes = invokeWithInputCallback(callbackType, timeoutMs = 3000L) { cb ->
                injectDirect.invoke(helper, ctx, arrayOf(targetPkg), Display.DEFAULT_DISPLAY, downEvent, cb, true)
            }
            if (downRes is ActionExecResult.PermissionDenied) return downRes
            if (downRes is ActionExecResult.Ok) {
                sleepQuietly(20L, null)
                val upEvent = KeyEvent(now, SystemClock.uptimeMillis(), KeyEvent.ACTION_UP, KeyEvent.KEYCODE_V, 0, KeyEvent.META_CTRL_ON)
                val upRes = invokeWithInputCallback(callbackType, timeoutMs = 3000L) { cb ->
                    injectDirect.invoke(helper, ctx, arrayOf(targetPkg), Display.DEFAULT_DISPLAY, upEvent, cb, true)
                }
                if (upRes is ActionExecResult.PermissionDenied) return upRes
                if (upRes is ActionExecResult.Ok) {
                    ModuleLogger.i("UIAgent", "typeText succeeded via Clipboard + Ctrl+V")
                    return ActionExecResult.Ok
                }
            }
        }

        return ActionExecResult.Failed("文本输入失败：请确认输入框已聚焦")
    }

    private fun setClipboardText(ctx: Context, text: String): Boolean {
        val latch = CountDownLatch(1)
        val success = AtomicBoolean(false)
        mainHandler.post {
            try {
                val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                if (cm != null) {
                    cm.setPrimaryClip(ClipData.newPlainText("xiaoai_uiagent", text))
                    success.set(true)
                }
            } catch (t: Throwable) {
                ModuleLogger.w("UIAgent", "setClipboardText failed: ${t.message}")
            } finally {
                latch.countDown()
            }
        }
        return runCatching { latch.await(1500L, TimeUnit.MILLISECONDS) && success.get() }.getOrDefault(false)
    }

    private fun findEditableAccessibilityNode(service: AccessibilityService): AccessibilityNodeInfo? {
        val focused = service.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        if (focused != null &&
            (focused.isEditable || focused.actionList.any { it.id == AccessibilityNodeInfo.ACTION_SET_TEXT })
        ) {
            return focused
        }

        val root = service.rootInActiveWindow ?: return null
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        val editableNodes = mutableListOf<AccessibilityNodeInfo>()
        var visited = 0
        while (queue.isNotEmpty() && visited < 250) {
            val node = queue.removeFirst()
            visited++
            val childCount = node.childCount
            for (i in 0 until childCount) {
                node.getChild(i)?.let { queue.addLast(it) }
            }
            if (!node.isVisibleToUser) continue
            if (node.isEditable) {
                if (node.isFocused) return node
                editableNodes.add(node)
            }
        }
        if (editableNodes.size == 1) {
            val single = editableNodes[0]
            runCatching { single.performAction(AccessibilityNodeInfo.ACTION_FOCUS) }
            return single
        }
        return null
    }

    private fun resolveForegroundAppUid(ctx: Context, targetPkg: String): Int {
        runCatching {
            val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val procs = am?.runningAppProcesses.orEmpty()
            for (proc in procs) {
                if (proc.importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND &&
                    proc.pkgList?.contains(targetPkg) == true
                ) {
                    return proc.uid
                }
            }
        }
        return runCatching {
            ctx.packageManager.getApplicationInfo(targetPkg, 0).uid
        }.getOrDefault(-1)
    }

    private fun sleepQuietly(totalMs: Long, cancelSignal: AtomicBoolean?) {
        var remaining = totalMs.coerceAtLeast(0L)
        while (remaining > 0L && cancelSignal?.get() != true) {
            val chunk = minOf(remaining, 100L)
            try {
                Thread.sleep(chunk)
            } catch (_: InterruptedException) {
                return
            }
            remaining -= chunk
        }
    }

    fun queryInstalledLaunchableApps(): List<InstalledAppEntry> {
        val ctx = getApplicationContext() ?: return emptyList()
        val pm = ctx.packageManager
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val candidates = runCatching { pm.queryIntentActivities(launcherIntent, 0) }.getOrDefault(emptyList())
        val map = LinkedHashMap<String, InstalledAppEntry>()
        for (info in candidates) {
            val pkg = info.activityInfo?.packageName?.trim().orEmpty()
            if (pkg.isEmpty() || pkg == "com.miui.voiceassist") continue
            val pkgLower = pkg.lowercase(Locale.ROOT)
            val label = runCatching { info.loadLabel(pm)?.toString()?.trim().orEmpty() }.getOrDefault("")
            val existing = map[pkgLower]
            if (existing == null || (existing.label.isBlank() && label.isNotBlank())) {
                map[pkgLower] = InstalledAppEntry(label = label, packageName = pkg)
            }
        }
        return map.values.toList()
    }

    fun goHome(): ActionExecResult {
        val svc = getAccessibilityService()
        if (svc?.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME) == true) {
            return ActionExecResult.Ok
        }
        val ctx = getApplicationContext() ?: return ActionExecResult.Failed("无法获取宿主 Context")
        return runCatching {
            val intent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            ctx.startActivity(intent)
            ActionExecResult.Ok
        }.getOrElse { err ->
            ActionExecResult.Failed("返回桌面失败：${err.message}")
        }
    }

    fun launchApp(
        appQuery: String,
        cachedInstalledApps: List<InstalledAppEntry>? = null
    ): ActionExecResult {
        val ctx = getApplicationContext() ?: return ActionExecResult.Failed("无法获取宿主 Context")
        val target = appQuery.trim()
        if (target.isEmpty()) return ActionExecResult.Failed("应用名称为空")

        val pm = ctx.packageManager
        val resolvedPkg = if (target.contains('.') && pm.getLaunchIntentForPackage(target) != null) {
            target
        } else {
            val apps = cachedInstalledApps?.takeIf { it.isNotEmpty() } ?: queryInstalledLaunchableApps()
            val matched = UiAgentAppDirectory.resolveAppPackage(target, apps)
                ?: UiAgentAppDirectory.resolveKnownAliasPackages(target)
                    .firstOrNull { pm.getLaunchIntentForPackage(it) != null }
            if (matched == null) {
                val hints = apps.asSequence()
                    .filter { it.packageName.isNotBlank() }
                    .take(15)
                    .joinToString("; ") { "${it.label.ifBlank { it.packageName }}=${it.packageName}" }
                return ActionExecResult.Failed("未找到应用「$target」；已安装应用示例：$hints")
            }
            matched
        }
        ModuleLogger.i("UIAgent", "launchApp query=$target -> resolved=$resolvedPkg")

        val helper = launchAppSingleton
        val launchMethod = mLaunchApp
        if (helper != null && launchMethod != null) {
            val ok = runCatching {
                (launchMethod.invoke(helper, ctx, resolvedPkg) as? Boolean) == true
            }.getOrDefault(false)
            if (ok) return ActionExecResult.Ok
        }

        return runCatching {
            val launchIntent = pm.getLaunchIntentForPackage(resolvedPkg)
                ?: return@runCatching ActionExecResult.Failed("无法获取应用启动 Intent：$resolvedPkg")
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            ctx.startActivity(launchIntent)
            ActionExecResult.Ok
        }.getOrElse { err ->
            ActionExecResult.Failed("启动应用 $resolvedPkg 失败：${err.message}")
        }
    }

    private fun invokeWithInputCallback(
        callbackInterface: Class<*>,
        timeoutMs: Long,
        invoker: (Any) -> Unit
    ): ActionExecResult {
        val latch = CountDownLatch(1)
        val resultRef = AtomicReference<ActionExecResult>()
        val proxy = Proxy.newProxyInstance(
            callbackInterface.classLoader,
            arrayOf(callbackInterface)
        ) { self, method, args ->
            when (method.name) {
                "onInputResult" -> {
                    val ok = (args?.getOrNull(0) as? Boolean) == true
                    resultRef.compareAndSet(
                        null,
                        if (ok) ActionExecResult.Ok else ActionExecResult.Failed("宿主注入返回失败")
                    )
                    latch.countDown()
                }
                "onPermissionDenied" -> {
                    val isBlacklist = (args?.getOrNull(0) as? Boolean) == true
                    resultRef.compareAndSet(null, ActionExecResult.PermissionDenied(isBlacklist))
                    latch.countDown()
                }
                "onPermissionGrant" -> Unit
                "toString" -> return@newProxyInstance "UiAgentInputCallback"
                "hashCode" -> return@newProxyInstance System.identityHashCode(self)
                "equals" -> return@newProxyInstance (args?.getOrNull(0) === self)
            }
            when (method.returnType) {
                Boolean::class.javaPrimitiveType -> false
                Int::class.javaPrimitiveType -> 0
                else -> null
            }
        }
        return try {
            invoker(proxy)
            val completed = latch.await(timeoutMs.coerceAtLeast(1000L), TimeUnit.MILLISECONDS)
            if (!completed) {
                ActionExecResult.Failed("等待触控注入结果超时")
            } else {
                resultRef.get() ?: ActionExecResult.Failed("未收到注入结果回调")
            }
        } catch (t: Throwable) {
            val root = if (t is InvocationTargetException) t.targetException ?: t else t
            ModuleLogger.e("UIAgent", "invokeWithInputCallback failed: ${root.javaClass.simpleName}: ${root.message}", root)
            ActionExecResult.Failed("调用注入原语异常：${root.javaClass.simpleName}: ${root.message}")
        }
    }

    private fun getAccessibilityService(): AccessibilityService? = runCatching {
        mVoiceServiceGetter?.invoke(null) as? AccessibilityService
    }.getOrNull()

    private fun getRealScreenSize(ctx: Context): Pair<Int, Int> {
        val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return 0 to 0
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = wm.currentWindowMetrics.bounds
            bounds.width() to bounds.height()
        } else {
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(metrics)
            metrics.widthPixels to metrics.heightPixels
        }
    }

    private fun resolveSingleton(cls: Class<*>?): Any? {
        cls ?: return null
        return runCatching {
            val field = cls.declaredFields.firstOrNull {
                it.type == cls && Modifier.isStatic(it.modifiers)
            } ?: cls.declaredFields.firstOrNull {
                Modifier.isStatic(it.modifiers) && (it.name == "INSTANCE" || it.name == "a")
            }
            if (field == null) {
                ModuleLogger.w("UIAgent", "resolveSingleton: no singleton field found in ${cls.name}")
                null
            } else {
                field.apply { isAccessible = true }.get(null)
            }
        }.onFailure { err ->
            val root = if (err is InvocationTargetException) err.targetException ?: err else err
            ModuleLogger.w("UIAgent", "resolveSingleton(${cls.name}) failed: ${root.javaClass.simpleName}: ${root.message}")
        }.getOrNull()
    }
}
