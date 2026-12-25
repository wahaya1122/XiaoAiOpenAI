package io.github.wahaya1122.xiaoaiopenai.hook.uiagent

import android.os.Handler
import io.github.wahaya1122.xiaoaiopenai.domain.ResolvedUiAgentConfig
import io.github.wahaya1122.xiaoaiopenai.domain.UiAgentCoordMode
import io.github.wahaya1122.xiaoaiopenai.log.ModuleLogger
import java.net.HttpURLConnection
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

data class UiAgentRunResult(
    val success: Boolean,
    val message: String
)

object UiAgentLoopEngine {
    private const val INITIAL_BOARD_DISMISS_DELAY_MS = 350L
    private const val MAX_CONSECUTIVE_PARSE_FAILS = 2
    private const val MAX_CONSECUTIVE_STUCK_LOOPS = 2

    fun execute(
        query: String,
        cfg: ResolvedUiAgentConfig,
        executor: UiAgentHostExecutor,
        mainHandler: Handler,
        showToast: (String) -> Unit
    ): UiAgentRunResult {
        val cancelSignal = AtomicBoolean(false)
        val activeConnRef = AtomicReference<HttpURLConnection?>()
        val appCtx = executor.getApplicationContext()
        val overlay = if (cfg.showStatusOverlay && appCtx != null) {
            UiAgentStatusOverlay(
                context = appCtx,
                mainHandler = mainHandler,
                onStopRequested = {
                    cancelSignal.set(true)
                    runCatching { activeConnRef.getAndSet(null)?.disconnect() }
                }
            )
        } else {
            null
        }

        val systemPrompt = UiAgentPromptBuilder.buildSystemPrompt(cfg.coordMode, cfg.customPrompt)
        val installedApps = executor.queryInstalledLaunchableApps()
        ModuleLogger.i("UIAgent", "Cached ${installedApps.size} launchable apps")
        val history = mutableListOf<String>()
        val recentSignatures = mutableListOf<String>()
        var lastThought = ""
        var parseFailCount = 0
        var stuckLoopCount = 0
        var lastOpenAppFailed = false
        var extraWarning: String? = null

        try {
            overlay?.show("AI 智控启动中…")
            executor.dismissXiaoAiBoard()
            sleepInterruptibly(INITIAL_BOARD_DISMISS_DELAY_MS, cancelSignal)

            for (step in 1..cfg.maxSteps) {
                if (cancelSignal.get()) {
                    return UiAgentRunResult(false, "已手动停止 AI 智控任务（已完成 ${step - 1} 步）")
                }

                val fg = executor.getForegroundAppInfo()
                val sensitiveReason = UiAgentSafetyGuard.detectSensitiveForeground(fg.packageName, fg.activityName)
                if (sensitiveReason != null) {
                    showToast("AI 智控已暂停：$sensitiveReason")
                    return UiAgentRunResult(true, "需要您手动操作：$sensitiveReason")
                }

                overlay?.update("AI 智控 $step/${cfg.maxSteps} · 截屏中…")
                var captured = executor.captureEncodedScreenshot(cfg.screenshotMaxEdge, cfg.screenshotQuality)
                if (captured == null && !cancelSignal.get()) {
                    sleepInterruptibly(400L, cancelSignal)
                    captured = executor.captureEncodedScreenshot(cfg.screenshotMaxEdge, cfg.screenshotQuality)
                }
                if (captured == null) {
                    return UiAgentRunResult(
                        false,
                        "无法获取屏幕截图，请确认已开启超级小爱的屏幕识别/智控权限（可能当前页面为防截屏安全界面）。"
                    )
                }

                val a11yHint = if (cfg.includeAccessibilityHint) {
                    executor.collectAccessibilityHint(
                        screenWidth = captured.screenWidth,
                        screenHeight = captured.screenHeight,
                        imageWidth = captured.imageWidth,
                        imageHeight = captured.imageHeight,
                        coordMode = cfg.coordMode
                    )
                } else {
                    null
                }

                val includeFullAppList = (step == 1) ||
                    UiAgentAppDirectory.isLauncherPackage(fg.packageName) ||
                    lastOpenAppFailed
                val appsHint = UiAgentAppDirectory.formatInstalledAppsForPrompt(
                    goal = query,
                    installedApps = installedApps,
                    includeFullList = includeFullAppList
                )

                val userPrompt = UiAgentPromptBuilder.buildUserStepPrompt(
                    goal = query,
                    step = step,
                    maxSteps = cfg.maxSteps,
                    foregroundPkg = fg.packageName,
                    screenWidth = captured.screenWidth,
                    screenHeight = captured.screenHeight,
                    imageWidth = captured.imageWidth,
                    imageHeight = captured.imageHeight,
                    history = history,
                    accessibilityHint = a11yHint,
                    extraWarning = extraWarning,
                    installedAppsHint = appsHint
                )
                extraWarning = null

                overlay?.update("AI 智控 $step/${cfg.maxSteps} · 思考中…")
                val vlmRes = UiAgentVlmClient.requestNextStep(
                    cfg = cfg,
                    systemPrompt = systemPrompt,
                    userPrompt = userPrompt,
                    jpegBase64 = captured.jpegBase64,
                    cancelSignal = cancelSignal,
                    onActiveConnection = { conn -> activeConnRef.set(conn) }
                )

                if (cancelSignal.get()) {
                    return UiAgentRunResult(false, "已手动停止 AI 智控任务（已完成 ${step - 1} 步）")
                }
                if (!vlmRes.success) {
                    ModuleLogger.w("UIAgent", "Step $step VLM error: ${vlmRes.errorMessage}")
                    return UiAgentRunResult(false, "第 $step 步调用视觉模型失败：${vlmRes.errorMessage}")
                }

                val action = UiAgentActionParser.parse(
                    rawText = vlmRes.text,
                    coordMode = cfg.coordMode,
                    imageWidth = captured.imageWidth,
                    imageHeight = captured.imageHeight
                )
                if (action == null) {
                    parseFailCount++
                    ModuleLogger.w("UIAgent", "Step $step parse failed ($parseFailCount): ${vlmRes.text.take(240)}")
                    if (parseFailCount >= MAX_CONSECUTIVE_PARSE_FAILS) {
                        return UiAgentRunResult(
                            false,
                            "视觉模型连续 $parseFailCount 次未返回合法动作 JSON，已终止。最后回复：${vlmRes.text.take(120)}"
                        )
                    }
                    extraWarning = "上一步输出无法解析为合法 JSON。请只输出单个合法 JSON 对象，例如 {\"action\":\"tap\",\"x\":500,\"y\":500,\"thought\":\"...\"}。"
                    continue
                }
                parseFailCount = 0
                if (action.thought.isNotBlank()) {
                    lastThought = action.thought
                }

                ModuleLogger.i(
                    "UIAgent",
                    "Step $step/${cfg.maxSteps} [${vlmRes.latencyMs}ms]: ${action.shortLabel()} | ${action.thought}"
                )

                when (action) {
                    is UiAgentAction.Finish -> {
                        return UiAgentRunResult(true, action.message)
                    }
                    is UiAgentAction.Fail -> {
                        return UiAgentRunResult(false, action.message)
                    }
                    is UiAgentAction.Takeover -> {
                        showToast("AI 智控需要接管：${action.reason}")
                        return UiAgentRunResult(true, "需要您手动操作：${action.reason}")
                    }
                    else -> Unit
                }

                val sig = action.signatureKey()
                recentSignatures.add(sig)
                if (UiAgentSafetyGuard.isStuckInLoop(recentSignatures)) {
                    stuckLoopCount++
                    if (stuckLoopCount >= MAX_CONSECUTIVE_STUCK_LOOPS) {
                        return UiAgentRunResult(
                            false,
                            "检测到连续重复执行相同动作且页面未推进，已自动停止。最后想法：${lastThought.ifBlank { "无" }}"
                        )
                    }
                    extraWarning = "你已连续 3 次执行相同的动作（${action.shortLabel()}），请尝试其他位置、滑动查找、返回上一页，或判断任务是否已完成/无法继续。"
                } else {
                    stuckLoopCount = 0
                }

                overlay?.update("AI 智控 $step/${cfg.maxSteps} · ${action.shortLabel()}")
                val execRes = dispatchAction(
                    action = action,
                    captured = captured,
                    coordMode = cfg.coordMode,
                    fgPkg = fg.packageName,
                    installedApps = installedApps,
                    executor = executor,
                    cancelSignal = cancelSignal
                )

                if (execRes is ActionExecResult.PermissionDenied) {
                    val msg = if (execRes.isBlacklist) {
                        "当前应用属于系统限制名单，超级小爱无法自动操作该应用，请手动操作。"
                    } else {
                        "缺少超级小爱屏幕控制权限，请在系统设置 → 应用权限中开启「屏幕控制/自动操作」后重试。"
                    }
                    showToast(msg)
                    return UiAgentRunResult(false, msg)
                }

                lastOpenAppFailed = (action is UiAgentAction.OpenApp && execRes is ActionExecResult.Failed)
                val execSuffix = if (execRes is ActionExecResult.Failed) {
                    extraWarning = "上一步执行提示：${execRes.reason}"
                    "（执行失败：${execRes.reason}）"
                } else {
                    ""
                }
                val thoughtHint = action.thought.take(36).takeIf { it.isNotBlank() }?.let { " | $it" }.orEmpty()
                history.add("${action.shortLabel()}$execSuffix$thoughtHint")

                if (action !is UiAgentAction.Wait && step < cfg.maxSteps) {
                    val delayMs = if (action is UiAgentAction.OpenApp && execRes is ActionExecResult.Ok) {
                        maxOf(cfg.stepDelayMs.toLong(), 1300L)
                    } else {
                        cfg.stepDelayMs.toLong()
                    }
                    sleepInterruptibly(delayMs, cancelSignal)
                }
            }

            val summary = if (lastThought.isNotBlank()) {
                "已达到最大操作步数（${cfg.maxSteps} 步），任务尚未确认完成。最后进展：$lastThought"
            } else {
                "已达到最大操作步数（${cfg.maxSteps} 步），任务尚未确认完成。"
            }
            return UiAgentRunResult(false, summary)
        } catch (t: Throwable) {
            ModuleLogger.e("UIAgent", "UiAgentLoopEngine crashed", t)
            return UiAgentRunResult(false, "AI 智控执行异常：${t.javaClass.simpleName}: ${t.message}")
        } finally {
            runCatching { activeConnRef.getAndSet(null)?.disconnect() }
            overlay?.dismiss()
        }
    }

    private fun dispatchAction(
        action: UiAgentAction,
        captured: CapturedScreen,
        coordMode: UiAgentCoordMode,
        fgPkg: String,
        installedApps: List<InstalledAppEntry>,
        executor: UiAgentHostExecutor,
        cancelSignal: AtomicBoolean
    ): ActionExecResult = when (action) {
        is UiAgentAction.Tap -> {
            val pt = UiAgentCoordMapper.toScreenPixels(
                action.x, action.y,
                captured.screenWidth, captured.screenHeight,
                captured.imageWidth, captured.imageHeight,
                coordMode
            )
            executor.tap(pt.x, pt.y, durationMs = 50, topPkg = fgPkg)
        }

        is UiAgentAction.LongPress -> {
            val pt = UiAgentCoordMapper.toScreenPixels(
                action.x, action.y,
                captured.screenWidth, captured.screenHeight,
                captured.imageWidth, captured.imageHeight,
                coordMode
            )
            executor.tap(pt.x, pt.y, durationMs = action.durationMs, topPkg = fgPkg)
        }

        is UiAgentAction.Swipe -> {
            val start = UiAgentCoordMapper.toScreenPixels(
                action.startX, action.startY,
                captured.screenWidth, captured.screenHeight,
                captured.imageWidth, captured.imageHeight,
                coordMode
            )
            val end = UiAgentCoordMapper.toScreenPixels(
                action.endX, action.endY,
                captured.screenWidth, captured.screenHeight,
                captured.imageWidth, captured.imageHeight,
                coordMode
            )
            executor.swipe(start.x, start.y, end.x, end.y, action.durationMs, fgPkg)
        }

        is UiAgentAction.Type -> {
            var targetPkg = fgPkg
            if (action.x != null && action.y != null) {
                val pt = UiAgentCoordMapper.toScreenPixels(
                    action.x, action.y,
                    captured.screenWidth, captured.screenHeight,
                    captured.imageWidth, captured.imageHeight,
                    coordMode
                )
                val tapRes = executor.tap(pt.x, pt.y, durationMs = 50, topPkg = fgPkg)
                if (tapRes is ActionExecResult.PermissionDenied) return tapRes
                sleepInterruptibly(550L, cancelSignal)
                if (cancelSignal.get()) return ActionExecResult.Failed("已取消")
                targetPkg = executor.getForegroundAppInfo().packageName.ifBlank { fgPkg }
            }
            executor.typeText(action.text, action.clear, action.submit, targetPkg, cancelSignal)
        }

        is UiAgentAction.OpenApp -> executor.launchApp(action.app, installedApps)

        is UiAgentAction.Back -> executor.pressBack(fgPkg)

        is UiAgentAction.Home -> executor.goHome()

        is UiAgentAction.Wait -> {
            sleepInterruptibly(action.durationMs.toLong(), cancelSignal)
            ActionExecResult.Ok
        }

        is UiAgentAction.Finish, is UiAgentAction.Fail, is UiAgentAction.Takeover -> ActionExecResult.Ok
    }

    private fun sleepInterruptibly(totalMs: Long, cancelSignal: AtomicBoolean) {
        var remaining = totalMs.coerceAtLeast(0L)
        while (remaining > 0L && !cancelSignal.get()) {
            val chunk = minOf(remaining, 100L)
            try {
                Thread.sleep(chunk)
            } catch (_: InterruptedException) {
                return
            }
            remaining -= chunk
        }
    }
}
