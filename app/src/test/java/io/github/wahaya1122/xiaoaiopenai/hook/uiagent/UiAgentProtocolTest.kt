package io.github.wahaya1122.xiaoaiopenai.hook.uiagent

import io.github.wahaya1122.xiaoaiopenai.domain.Protocol
import io.github.wahaya1122.xiaoaiopenai.domain.ResolvedUiAgentConfig
import io.github.wahaya1122.xiaoaiopenai.domain.ThinkingLevel
import io.github.wahaya1122.xiaoaiopenai.domain.UiAgentCoordMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UiAgentProtocolTest {

    @Test
    fun parse_handlesAllCoreActionsAndFormats() {
        val tap = UiAgentActionParser.parse(
            """<think>Need to press search icon.</think>```json {"action":"tap","x":500,"y":120,"thought":"点击搜索"} ```""",
            UiAgentCoordMode.NORM_1000,
            1080,
            2400
        ) as UiAgentAction.Tap
        assertEquals(500.0, tap.x, 0.001)
        assertEquals(120.0, tap.y, 0.001)
        assertEquals("点击搜索", tap.thought)

        val clickBox = UiAgentActionParser.parse(
            """prefix {"action":"click","start_box":[100,200,300,400]} suffix""",
            UiAgentCoordMode.NORM_1000,
            1080,
            2400
        ) as UiAgentAction.Tap
        assertEquals(200.0, clickBox.x, 0.001)
        assertEquals(300.0, clickBox.y, 0.001)

        val pressPoint = UiAgentActionParser.parse(
            """{"action":"press","point":[0.25,0.75]}""",
            UiAgentCoordMode.NORM_1,
            1080,
            2400
        ) as UiAgentAction.Tap
        assertEquals(0.25, pressPoint.x, 0.001)
        assertEquals(0.75, pressPoint.y, 0.001)

        val longPress = UiAgentActionParser.parse(
            """{"action":"long_press","coordinate":[400,600],"duration_ms":950}""",
            UiAgentCoordMode.NORM_1000,
            1080,
            2400
        ) as UiAgentAction.LongPress
        assertEquals(400.0, longPress.x, 0.001)
        assertEquals(950, longPress.durationMs)

        val swipeDir = UiAgentActionParser.parse(
            """{"action":"scroll","direction":"up","thought":"上滑"}""",
            UiAgentCoordMode.NORM_1000,
            1080,
            2400
        ) as UiAgentAction.Swipe
        assertTrue(swipeDir.startY > swipeDir.endY)

        val swipePairs = UiAgentActionParser.parse(
            """{"action":"drag","start":[100,200],"end":[800,200]}""",
            UiAgentCoordMode.NORM_1000,
            1080,
            2400
        ) as UiAgentAction.Swipe
        assertEquals(100.0, swipePairs.startX, 0.001)
        assertEquals(800.0, swipePairs.endX, 0.001)

        val typeAct = UiAgentActionParser.parse(
            """{"action":"input_text","text":"天气预报","x":500,"y":180,"clear":true,"submit":true}""",
            UiAgentCoordMode.NORM_1000,
            1080,
            2400
        ) as UiAgentAction.Type
        assertEquals("天气预报", typeAct.text)
        assertEquals(500.0, typeAct.x!!, 0.001)
        assertTrue(typeAct.clear)
        assertTrue(typeAct.submit)

        val openApp = UiAgentActionParser.parse(
            """{"action":"launch_app","app":"微信"}""",
            UiAgentCoordMode.NORM_1000,
            1080,
            2400
        ) as UiAgentAction.OpenApp
        assertEquals("微信", openApp.app)

        assertTrue(UiAgentActionParser.parse("""{"action":"back"}""", UiAgentCoordMode.NORM_1000, 1080, 2400) is UiAgentAction.Back)
        assertTrue(UiAgentActionParser.parse("""{"action":"home"}""", UiAgentCoordMode.NORM_1000, 1080, 2400) is UiAgentAction.Home)

        val waitAct = UiAgentActionParser.parse(
            """{"action":"wait","duration_ms":1500}""",
            UiAgentCoordMode.NORM_1000,
            1080,
            2400
        ) as UiAgentAction.Wait
        assertEquals(1500, waitAct.durationMs)

        val takeover = UiAgentActionParser.parse(
            """{"action":"ask_user","reason":"请输入验证码"}""",
            UiAgentCoordMode.NORM_1000,
            1080,
            2400
        ) as UiAgentAction.Takeover
        assertEquals("请输入验证码", takeover.reason)

        val finish = UiAgentActionParser.parse(
            """{"action":"done","summary":"已打开设置"}""",
            UiAgentCoordMode.NORM_1000,
            1080,
            2400
        ) as UiAgentAction.Finish
        assertEquals("已打开设置", finish.message)

        val fail = UiAgentActionParser.parse(
            """{"action":"abort","reason":"未找到按钮"}""",
            UiAgentCoordMode.NORM_1000,
            1080,
            2400
        ) as UiAgentAction.Fail
        assertEquals("未找到按钮", fail.message)

        assertNull(UiAgentActionParser.parse("no json here", UiAgentCoordMode.NORM_1000, 1080, 2400))
        assertNull(UiAgentActionParser.parse("""{"action":"unknown_op"}""", UiAgentCoordMode.NORM_1000, 1080, 2400))
    }

    @Test
    fun coordMapper_convertsAndClampsAllModes() {
        val norm1000 = UiAgentCoordMapper.toScreenPixels(500.0, 250.0, 1080, 2400, 540, 1200, UiAgentCoordMode.NORM_1000)
        assertEquals(540, norm1000.x)
        assertEquals(600, norm1000.y)

        val norm1 = UiAgentCoordMapper.toScreenPixels(0.5, 0.25, 1080, 2400, 540, 1200, UiAgentCoordMode.NORM_1)
        assertEquals(540, norm1.x)
        assertEquals(600, norm1.y)

        val imgPx = UiAgentCoordMapper.toScreenPixels(270.0, 300.0, 1080, 2400, 540, 1200, UiAgentCoordMode.IMAGE_PIXEL)
        assertEquals(540, imgPx.x)
        assertEquals(600, imgPx.y)

        val clamped = UiAgentCoordMapper.toScreenPixels(2000.0, -50.0, 1080, 2400, 540, 1200, UiAgentCoordMode.NORM_1000)
        assertEquals(1079, clamped.x)
        assertEquals(0, clamped.y)

        assertEquals(500 to 250, UiAgentCoordMapper.fromScreenPixels(540, 600, 1080, 2400, 540, 1200, UiAgentCoordMode.NORM_1000))
        assertEquals(270 to 300, UiAgentCoordMapper.fromScreenPixels(540, 600, 1080, 2400, 540, 1200, UiAgentCoordMode.IMAGE_PIXEL))
        assertEquals("(0.500,0.250)", UiAgentCoordMapper.formatCoordPair(540, 600, 1080, 2400, 540, 1200, UiAgentCoordMode.NORM_1))

        val rightSwipe = UiAgentCoordMapper.directionToSwipeCoords("right", 540, 1200, UiAgentCoordMode.IMAGE_PIXEL)!!
        assertTrue(rightSwipe[0] < rightSwipe[2])
        assertNull(UiAgentCoordMapper.directionToSwipeCoords("diagonal", 540, 1200, UiAgentCoordMode.NORM_1000))
    }

    @Test
    fun safetyGuard_detectsSensitivePagesAndLoops() {
        assertNotNull(
            UiAgentSafetyGuard.detectSensitiveForeground(
                "com.miui.securitycenter",
                "com.miui.applicationlock.ConfirmAccessControl"
            )
        )
        assertNotNull(
            UiAgentSafetyGuard.detectSensitiveForeground(
                "com.eg.android.AlipayGphone",
                "com.alipay.android.msp.ui.views.MspContainerActivity"
            )
        )
        assertNull(
            UiAgentSafetyGuard.detectSensitiveForeground(
                "com.android.settings",
                "com.android.settings.MainSettings"
            )
        )

        assertFalse(UiAgentSafetyGuard.isStuckInLoop(listOf("tap:500:500", "tap:500:500")))
        assertTrue(UiAgentSafetyGuard.isStuckInLoop(listOf("back", "tap:500:500", "tap:500:500", "tap:500:500")))
        assertFalse(UiAgentSafetyGuard.isStuckInLoop(listOf("tap:500:500", "tap:500:500", "swipe:500:780:500:250")))
    }

    @Test
    fun vlmClient_buildsValidVisionPayloadsAndExtractsTextAcrossProtocols() {
        fun cfg(protocol: Protocol, thinking: ThinkingLevel = ThinkingLevel.OFF, forceTempOne: Boolean = true) =
            ResolvedUiAgentConfig(
                providerName = "Test",
                protocol = protocol,
                baseUrl = protocol.defaultBaseUrl,
                apiKey = "sk-test",
                model = "test-vlm",
                thinking = thinking,
                temperature = 0.2,
                coordMode = UiAgentCoordMode.NORM_1000,
                maxSteps = 15,
                stepDelayMs = 900,
                screenshotMaxEdge = 1080,
                screenshotQuality = 75,
                includeAccessibilityHint = true,
                showStatusOverlay = true,
                customPrompt = "",
                anthropicForceTempOne = forceTempOne
            )

        val openAiPayload = UiAgentVlmClient.buildVisionRequestPayload(cfg(Protocol.OPENAI_CHAT), "sys", "usr", "BASE64")
        val openAiUserContent = openAiPayload.getJSONArray("messages").getJSONObject(1).getJSONArray("content")
        assertEquals("image_url", openAiUserContent.getJSONObject(1).getString("type"))
        assertEquals("data:image/jpeg;base64,BASE64", openAiUserContent.getJSONObject(1).getJSONObject("image_url").getString("url"))

        val respPayload = UiAgentVlmClient.buildVisionRequestPayload(
            cfg(Protocol.OPENAI_RESPONSES, ThinkingLevel.MEDIUM),
            "sys",
            "usr",
            "BASE64"
        )
        assertEquals("sys", respPayload.getString("instructions"))
        assertEquals("medium", respPayload.getJSONObject("reasoning").getString("effort"))
        val respContent = respPayload.getJSONArray("input").getJSONObject(0).getJSONArray("content")
        assertEquals("input_image", respContent.getJSONObject(1).getString("type"))
        assertEquals("data:image/jpeg;base64,BASE64", respContent.getJSONObject(1).getString("image_url"))

        val anthropicPayload = UiAgentVlmClient.buildVisionRequestPayload(
            cfg(Protocol.ANTHROPIC, ThinkingLevel.LOW, forceTempOne = true),
            "sys",
            "usr",
            "BASE64"
        )
        assertEquals("sys", anthropicPayload.getString("system"))
        assertEquals(1.0, anthropicPayload.getDouble("temperature"), 0.001)
        assertEquals("enabled", anthropicPayload.getJSONObject("thinking").getString("type"))
        val antContent = anthropicPayload.getJSONArray("messages").getJSONObject(0).getJSONArray("content")
        assertEquals("image", antContent.getJSONObject(0).getString("type"))
        assertEquals("BASE64", antContent.getJSONObject(0).getJSONObject("source").getString("data"))

        assertEquals(
            """{"action":"finish","message":"ok"}""",
            UiAgentVlmClient.extractModelText(
                """{"choices":[{"message":{"content":"{\"action\":\"finish\",\"message\":\"ok\"}"}}]}""",
                Protocol.OPENAI_CHAT
            )
        )
        assertEquals(
            "hello world",
            UiAgentVlmClient.extractModelText(
                """{"output":[{"content":[{"type":"output_text","text":"hello "},{"type":"output_text","text":"world"}]}]}""",
                Protocol.OPENAI_RESPONSES
            )
        )
        assertEquals(
            "done",
            UiAgentVlmClient.extractModelText(
                """{"content":[{"type":"thinking","thinking":"..."},{"type":"text","text":"done"}]}""",
                Protocol.ANTHROPIC
            )
        )
    }

    @Test
    fun appDirectory_formatsAndPrioritizesInstalledAppsForPrompt() {
        val installed = listOf(
            InstalledAppEntry("小众笔记", "com.example.mynotes"),
            InstalledAppEntry("手机设置", "com.android.settings"),
            InstalledAppEntry("超级小爱", "com.miui.voiceassist"),
            InstalledAppEntry("系统桌面", "com.miui.home"),
            InstalledAppEntry("微信", "com.tencent.mm"),
            InstalledAppEntry("哔哩哔哩", "tv.danmaku.bili"),
            InstalledAppEntry("支付宝", "com.eg.android.AlipayGphone")
        )

        val fullHint = UiAgentAppDirectory.formatInstalledAppsForPrompt(
            goal = "打开B站搜索小米",
            installedApps = installed,
            includeFullList = true,
            maxEntries = 4
        )
        assertNotNull(fullHint)
        val entries = fullHint!!.split("; ")
        assertEquals(4, entries.size)
        assertEquals("哔哩哔哩=tv.danmaku.bili", entries[0])
        assertFalse(fullHint.contains("com.miui.voiceassist"))
        assertFalse(fullHint.contains("com.miui.home"))
        assertTrue(fullHint.contains("微信=com.tencent.mm"))

        val goalOnly = UiAgentAppDirectory.formatInstalledAppsForPrompt(
            goal = "帮我打开B站看视频",
            installedApps = installed,
            includeFullList = false
        )
        assertEquals("哔哩哔哩=tv.danmaku.bili", goalOnly)

        val goalNone = UiAgentAppDirectory.formatInstalledAppsForPrompt(
            goal = "向上滑动页面",
            installedApps = installed,
            includeFullList = false
        )
        assertNull(goalNone)

        // Short ASCII alias boundary check: "adjust" should not match "jd"
        val jdInstalled = listOf(InstalledAppEntry("京东", "com.jingdong.app.mall"))
        assertNull(
            UiAgentAppDirectory.formatInstalledAppsForPrompt(
                goal = "adjust screen brightness",
                installedApps = jdInstalled,
                includeFullList = false
            )
        )
        assertEquals(
            "京东=com.jingdong.app.mall",
            UiAgentAppDirectory.formatInstalledAppsForPrompt(
                goal = "打开JD搜索手机",
                installedApps = jdInstalled,
                includeFullList = false
            )
        )
    }

    @Test
    fun appDirectory_resolvesPackagesAndDetectsLaunchers() {
        val installed = listOf(
            InstalledAppEntry("微信", "com.tencent.mm"),
            InstalledAppEntry("哔哩哔哩", "tv.danmaku.bili"),
            InstalledAppEntry("时钟", "com.android.deskclock"),
            InstalledAppEntry("酷安应用", "com.coolapk.market")
        )

        assertEquals("com.tencent.mm", UiAgentAppDirectory.resolveAppPackage("com.tencent.mm", installed))
        assertEquals("com.tencent.mm", UiAgentAppDirectory.resolveAppPackage("微信", installed))
        assertEquals("com.tencent.mm", UiAgentAppDirectory.resolveAppPackage("wechat", installed))
        assertEquals("tv.danmaku.bili", UiAgentAppDirectory.resolveAppPackage("B站", installed))
        assertEquals("com.android.deskclock", UiAgentAppDirectory.resolveAppPackage("闹钟", installed))
        assertEquals("com.coolapk.market", UiAgentAppDirectory.resolveAppPackage("酷安", installed))
        assertNull(UiAgentAppDirectory.resolveAppPackage("不存在的神秘应用", installed))

        assertTrue(UiAgentAppDirectory.isLauncherPackage("com.miui.home"))
        assertTrue(UiAgentAppDirectory.isLauncherPackage("com.mi.android.globallauncher"))
        assertTrue(UiAgentAppDirectory.isLauncherPackage("com.android.launcher3"))
        assertTrue(UiAgentAppDirectory.isLauncherPackage(""))
        assertFalse(UiAgentAppDirectory.isLauncherPackage("com.tencent.mm"))
    }

    @Test
    fun promptBuilder_includesStrongOpenAppRuleAndInstalledAppsBlock() {
        val sys = UiAgentPromptBuilder.buildSystemPrompt(UiAgentCoordMode.NORM_1000, "")
        assertTrue(sys.contains("open_app"))
        assertTrue(sys.contains("准确包名"))
        assertTrue(sys.contains("严禁在桌面左右翻页找图标"))

        val withApps = UiAgentPromptBuilder.buildUserStepPrompt(
            goal = "打开微信",
            step = 1,
            maxSteps = 15,
            foregroundPkg = "com.miui.home",
            screenWidth = 1080,
            screenHeight = 2400,
            imageWidth = 540,
            imageHeight = 1200,
            history = emptyList(),
            accessibilityHint = null,
            extraWarning = null,
            installedAppsHint = "微信=com.tencent.mm; 设置=com.android.settings"
        )
        assertTrue(withApps.contains("【已安装应用（名称=包名，打开/切换请直接用 open_app 填包名）】"))
        assertTrue(withApps.contains("微信=com.tencent.mm; 设置=com.android.settings"))

        val withoutApps = UiAgentPromptBuilder.buildUserStepPrompt(
            goal = "继续下滑",
            step = 3,
            maxSteps = 15,
            foregroundPkg = "com.tencent.mm",
            screenWidth = 1080,
            screenHeight = 2400,
            imageWidth = 540,
            imageHeight = 1200,
            history = emptyList(),
            accessibilityHint = null,
            extraWarning = null,
            installedAppsHint = null
        )
        assertFalse(withoutApps.contains("【已安装应用"))
    }
}
