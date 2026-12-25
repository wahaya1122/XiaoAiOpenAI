package io.github.wahaya1122.xiaoaiopenai.hook.uiagent

import io.github.wahaya1122.xiaoaiopenai.domain.UiAgentCoordMode
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

sealed class UiAgentAction(open val thought: String) {
    data class Tap(
        val x: Double,
        val y: Double,
        override val thought: String = ""
    ) : UiAgentAction(thought)

    data class LongPress(
        val x: Double,
        val y: Double,
        val durationMs: Int = 800,
        override val thought: String = ""
    ) : UiAgentAction(thought)

    data class Swipe(
        val startX: Double,
        val startY: Double,
        val endX: Double,
        val endY: Double,
        val durationMs: Int = 500,
        override val thought: String = ""
    ) : UiAgentAction(thought)

    data class Type(
        val text: String,
        val x: Double? = null,
        val y: Double? = null,
        val clear: Boolean = false,
        val submit: Boolean = false,
        override val thought: String = ""
    ) : UiAgentAction(thought)

    data class OpenApp(
        val app: String,
        override val thought: String = ""
    ) : UiAgentAction(thought)

    data class Back(override val thought: String = "") : UiAgentAction(thought)

    data class Home(override val thought: String = "") : UiAgentAction(thought)

    data class Wait(
        val durationMs: Int = 1000,
        override val thought: String = ""
    ) : UiAgentAction(thought)

    data class Takeover(
        val reason: String,
        override val thought: String = ""
    ) : UiAgentAction(thought)

    data class Finish(
        val message: String,
        override val thought: String = ""
    ) : UiAgentAction(thought)

    data class Fail(
        val message: String,
        override val thought: String = ""
    ) : UiAgentAction(thought)

    fun shortLabel(): String = when (this) {
        is Tap -> "点击 (${x.roundToInt()},${y.roundToInt()})"
        is LongPress -> "长按 (${x.roundToInt()},${y.roundToInt()})"
        is Swipe -> "滑动 (${startX.roundToInt()},${startY.roundToInt()})→(${endX.roundToInt()},${endY.roundToInt()})"
        is Type -> "输入「${text.take(12)}${if (text.length > 12) "…" else ""}」"
        is OpenApp -> "打开「${app.take(16)}」"
        is Back -> "返回上一页"
        is Home -> "回到桌面"
        is Wait -> "等待 ${durationMs}ms"
        is Takeover -> "请求手动接管"
        is Finish -> "已完成"
        is Fail -> "执行失败"
    }

    fun signatureKey(): String = when (this) {
        is Tap -> "tap:${bucket(x)}:${bucket(y)}"
        is LongPress -> "long_press:${bucket(x)}:${bucket(y)}"
        is Swipe -> "swipe:${bucket(startX)}:${bucket(startY)}:${bucket(endX)}:${bucket(endY)}"
        is Type -> "type:${text.trim()}:${x?.let { bucket(it) } ?: "none"}:${y?.let { bucket(it) } ?: "none"}:$clear:$submit"
        is OpenApp -> "open_app:${app.trim().lowercase(Locale.ROOT)}"
        is Back -> "back"
        is Home -> "home"
        is Wait -> "wait:$durationMs"
        is Takeover -> "takeover:${reason.trim()}"
        is Finish -> "finish"
        is Fail -> "fail"
    }

    private fun bucket(v: Double): Int = if (v in 0.0..1.0) (v * 100.0).roundToInt() else (v / 10.0).roundToInt() * 10
}

object UiAgentCoordMapper {
    data class ScreenPoint(val x: Int, val y: Int)

    fun toScreenPixels(
        x: Double,
        y: Double,
        screenWidth: Int,
        screenHeight: Int,
        imageWidth: Int,
        imageHeight: Int,
        mode: UiAgentCoordMode
    ): ScreenPoint {
        val safeScreenW = max(1, screenWidth)
        val safeScreenH = max(1, screenHeight)
        val safeImgW = max(1, imageWidth)
        val safeImgH = max(1, imageHeight)

        val rawX = when (mode) {
            UiAgentCoordMode.NORM_1000 -> (x / 1000.0) * safeScreenW
            UiAgentCoordMode.NORM_1 -> x * safeScreenW
            UiAgentCoordMode.IMAGE_PIXEL -> (x / safeImgW) * safeScreenW
        }
        val rawY = when (mode) {
            UiAgentCoordMode.NORM_1000 -> (y / 1000.0) * safeScreenH
            UiAgentCoordMode.NORM_1 -> y * safeScreenH
            UiAgentCoordMode.IMAGE_PIXEL -> (y / safeImgH) * safeScreenH
        }
        return ScreenPoint(
            x = rawX.roundToInt().coerceIn(0, max(0, screenWidth - 1)),
            y = rawY.roundToInt().coerceIn(0, max(0, screenHeight - 1))
        )
    }

    fun fromScreenPixels(
        px: Int,
        py: Int,
        screenWidth: Int,
        screenHeight: Int,
        imageWidth: Int,
        imageHeight: Int,
        mode: UiAgentCoordMode
    ): Pair<Int, Int> {
        val safeScreenW = max(1, screenWidth).toDouble()
        val safeScreenH = max(1, screenHeight).toDouble()
        return when (mode) {
            UiAgentCoordMode.NORM_1000 -> {
                val nx = ((px / safeScreenW) * 1000.0).roundToInt().coerceIn(0, 1000)
                val ny = ((py / safeScreenH) * 1000.0).roundToInt().coerceIn(0, 1000)
                nx to ny
            }
            UiAgentCoordMode.NORM_1 -> {
                // Use integer milli-units for compact formatting? Plan signature returns Pair<Int, Int>.
                val nx = ((px / safeScreenW) * 1000.0).roundToInt().coerceIn(0, 1000)
                val ny = ((py / safeScreenH) * 1000.0).roundToInt().coerceIn(0, 1000)
                nx to ny
            }
            UiAgentCoordMode.IMAGE_PIXEL -> {
                val ix = ((px / safeScreenW) * max(1, imageWidth)).roundToInt().coerceIn(0, max(0, imageWidth - 1))
                val iy = ((py / safeScreenH) * max(1, imageHeight)).roundToInt().coerceIn(0, max(0, imageHeight - 1))
                ix to iy
            }
        }
    }

    fun formatCoordPair(
        px: Int,
        py: Int,
        screenWidth: Int,
        screenHeight: Int,
        imageWidth: Int,
        imageHeight: Int,
        mode: UiAgentCoordMode
    ): String {
        val safeScreenW = max(1, screenWidth).toDouble()
        val safeScreenH = max(1, screenHeight).toDouble()
        return when (mode) {
            UiAgentCoordMode.NORM_1 -> {
                val fx = (px / safeScreenW).coerceIn(0.0, 1.0)
                val fy = (py / safeScreenH).coerceIn(0.0, 1.0)
                String.format(Locale.US, "(%.3f,%.3f)", fx, fy)
            }
            else -> {
                val (cx, cy) = fromScreenPixels(px, py, screenWidth, screenHeight, imageWidth, imageHeight, mode)
                "($cx,$cy)"
            }
        }
    }

    fun directionToSwipeCoords(
        direction: String,
        imageWidth: Int,
        imageHeight: Int,
        mode: UiAgentCoordMode
    ): DoubleArray? {
        val normCoords = when (direction.trim().lowercase(Locale.ROOT)) {
            "up" -> doubleArrayOf(0.5, 0.78, 0.5, 0.25)
            "down" -> doubleArrayOf(0.5, 0.25, 0.5, 0.78)
            "left" -> doubleArrayOf(0.82, 0.5, 0.18, 0.5)
            "right" -> doubleArrayOf(0.18, 0.5, 0.82, 0.5)
            else -> return null
        }
        return when (mode) {
            UiAgentCoordMode.NORM_1000 -> doubleArrayOf(
                normCoords[0] * 1000.0,
                normCoords[1] * 1000.0,
                normCoords[2] * 1000.0,
                normCoords[3] * 1000.0
            )
            UiAgentCoordMode.NORM_1 -> normCoords
            UiAgentCoordMode.IMAGE_PIXEL -> {
                val w = max(1, imageWidth).toDouble()
                val h = max(1, imageHeight).toDouble()
                doubleArrayOf(
                    normCoords[0] * w,
                    normCoords[1] * h,
                    normCoords[2] * w,
                    normCoords[3] * h
                )
            }
        }
    }
}

data class InstalledAppEntry(
    val label: String,
    val packageName: String
)

object UiAgentAppDirectory {
    data class KnownApp(
        val packageName: String,
        val primaryLabel: String,
        val aliases: List<String>
    )

    val KNOWN_APPS: List<KnownApp> = listOf(
        // Social / IM
        KnownApp("com.tencent.mm", "微信", listOf("微信", "wechat", "weixin", "wx")),
        KnownApp("com.tencent.mobileqq", "QQ", listOf("qq", "腾讯qq")),
        KnownApp("com.tencent.wework", "企业微信", listOf("企业微信", "wework", "企微")),
        KnownApp("com.alibaba.android.rimet", "钉钉", listOf("钉钉", "dingtalk")),
        KnownApp("com.ss.android.lark", "飞书", listOf("飞书", "lark")),
        KnownApp("com.sina.weibo", "微博", listOf("微博", "新浪微博", "weibo")),
        KnownApp("com.xingin.xhs", "小红书", listOf("小红书", "xhs", "红薯")),
        KnownApp("com.zhihu.android", "知乎", listOf("知乎", "zhihu")),
        KnownApp("com.douban.frodo", "豆瓣", listOf("豆瓣", "douban")),

        // Payment / Shopping
        KnownApp("com.eg.android.AlipayGphone", "支付宝", listOf("支付宝", "alipay", "zfb")),
        KnownApp("com.taobao.taobao", "淘宝", listOf("淘宝", "taobao", "tb")),
        KnownApp("com.jingdong.app.mall", "京东", listOf("京东", "jd")),
        KnownApp("com.xunmeng.pinduoduo", "拼多多", listOf("拼多多", "pdd")),
        KnownApp("com.taobao.idlefish", "闲鱼", listOf("闲鱼", "xianyu")),
        KnownApp("com.tmall.wireless", "天猫", listOf("天猫", "tmall")),
        KnownApp("com.unionpay", "云闪付", listOf("云闪付", "unionpay")),

        // Video / Media / Music
        KnownApp("com.ss.android.ugc.aweme", "抖音", listOf("抖音", "douyin")),
        KnownApp("tv.danmaku.bili", "哔哩哔哩", listOf("哔哩哔哩", "b站", "bilibili", "bili")),
        KnownApp("com.smile.gifmaker", "快手", listOf("快手", "kuaishou")),
        KnownApp("com.tencent.qqlive", "腾讯视频", listOf("腾讯视频", "qqlive")),
        KnownApp("com.qiyi.video", "爱奇艺", listOf("爱奇艺", "iqiyi")),
        KnownApp("com.youku.phone", "优酷", listOf("优酷", "youku")),
        KnownApp("com.netease.cloudmusic", "网易云音乐", listOf("网易云音乐", "网易云", "云音乐", "netease")),
        KnownApp("com.tencent.qqmusic", "QQ音乐", listOf("qq音乐", "qqmusic")),
        KnownApp("com.kugou.android", "酷狗音乐", listOf("酷狗音乐", "酷狗")),
        KnownApp("com.luna.music", "汽水音乐", listOf("汽水音乐")),
        KnownApp("com.ximalaya.ting.android", "喜马拉雅", listOf("喜马拉雅")),
        KnownApp("com.tencent.weread", "微信读书", listOf("微信读书")),

        // Local Life / Travel / Maps
        KnownApp("com.sankuai.meituan", "美团", listOf("美团", "meituan")),
        KnownApp("com.sankuai.meituan.takeoutnew", "美团外卖", listOf("美团外卖", "外卖")),
        KnownApp("me.ele", "饿了么", listOf("饿了么", "eleme")),
        KnownApp("com.dianping.v1", "大众点评", listOf("大众点评", "点评")),
        KnownApp("com.wudaokou.hippo", "盒马", listOf("盒马", "盒马鲜生")),
        KnownApp("com.lucky.luckyclient", "瑞幸咖啡", listOf("瑞幸", "瑞幸咖啡", "luckin")),
        KnownApp("com.autonavi.minimap", "高德地图", listOf("高德地图", "高德", "amap", "导航")),
        KnownApp("com.baidu.BaiduMap", "百度地图", listOf("百度地图", "baidumap")),
        KnownApp("com.tencent.map", "腾讯地图", listOf("腾讯地图")),
        KnownApp("com.sdu.didi.psnger", "滴滴出行", listOf("滴滴", "滴滴出行", "打车", "didi")),
        KnownApp("ctrip.android.view", "携程旅行", listOf("携程", "携程旅行", "ctrip")),
        KnownApp("com.MobileTicket", "铁路12306", listOf("12306", "铁路12306", "火车票")),
        KnownApp("com.taobao.trip", "飞猪旅行", listOf("飞猪", "飞猪旅行")),

        // Tools / AI / Browsers
        KnownApp("com.baidu.searchbox", "百度", listOf("百度", "baidu")),
        KnownApp("com.quark.browser", "夸克", listOf("夸克", "quark")),
        KnownApp("com.android.chrome", "Chrome", listOf("chrome", "谷歌浏览器")),
        KnownApp("com.microsoft.emmx", "Edge", listOf("edge", "微软浏览器")),
        KnownApp("cn.wps.moffice_eng", "WPS Office", listOf("wps", "文档")),
        KnownApp("com.baidu.netdisk", "百度网盘", listOf("百度网盘", "网盘")),
        KnownApp("com.tencent.wemeet.app", "腾讯会议", listOf("腾讯会议")),
        KnownApp("com.coolapk.market", "酷安", listOf("酷安", "coolapk")),
        KnownApp("com.ss.android.article.news", "今日头条", listOf("今日头条", "头条")),
        KnownApp("com.larus.nova", "豆包", listOf("豆包", "doubao")),
        KnownApp("com.deepseek.chat", "DeepSeek", listOf("deepseek", "深度求索")),
        KnownApp("com.moonshot.kimichat", "Kimi", listOf("kimi")),

        // Xiaomi / HyperOS System Apps
        KnownApp("com.android.settings", "设置", listOf("设置", "系统设置", "settings")),
        KnownApp("com.android.camera", "相机", listOf("相机", "拍照", "camera")),
        KnownApp("com.miui.gallery", "相册", listOf("相册", "图库", "gallery")),
        KnownApp("com.android.deskclock", "时钟", listOf("时钟", "闹钟", "计时器", "clock", "alarm")),
        KnownApp("com.android.calendar", "日历", listOf("日历", "日程", "calendar")),
        KnownApp("com.miui.notes", "笔记", listOf("笔记", "便签", "备忘录", "notes")),
        KnownApp("com.android.mms", "短信", listOf("短信", "信息", "sms")),
        KnownApp("com.android.contacts", "电话", listOf("电话", "拨号", "联系人", "通讯录", "phone")),
        KnownApp("com.android.browser", "浏览器", listOf("浏览器", "小米浏览器", "browser")),
        KnownApp("com.miui.calculator", "计算器", listOf("计算器", "calculator")),
        KnownApp("com.miui.weather2", "天气", listOf("天气", "weather")),
        KnownApp("com.android.fileexplorer", "文件管理", listOf("文件管理", "文件", "files")),
        KnownApp("com.miui.player", "音乐", listOf("音乐", "小米音乐")),
        KnownApp("com.android.soundrecorder", "录音机", listOf("录音机", "录音")),
        KnownApp("com.miui.securitycenter", "手机管家", listOf("手机管家", "安全中心")),
        KnownApp("com.xiaomi.market", "应用商店", listOf("应用商店", "小米应用商店")),
        KnownApp("com.xiaomi.smarthome", "米家", listOf("米家", "智能家居", "mijia")),
        KnownApp("com.xiaomi.shop", "小米商城", listOf("小米商城")),
        KnownApp("com.mipay.wallet", "钱包", listOf("钱包", "小米钱包", "门禁卡", "交通卡")),
        KnownApp("com.android.email", "电子邮件", listOf("邮件", "电子邮件", "邮箱")),
        KnownApp("com.mi.health", "小米运动健康", listOf("小米运动健康", "运动健康", "健康"))
    )

    private val KNOWN_INDEX_BY_PKG: Map<String, Int> = KNOWN_APPS.withIndex()
        .associate { (idx, app) -> app.packageName.lowercase(Locale.ROOT) to idx }

    private val KNOWN_BY_PKG: Map<String, KnownApp> = KNOWN_APPS
        .associateBy { it.packageName.lowercase(Locale.ROOT) }

    private val EXCLUDED_PACKAGES = setOf(
        "com.miui.voiceassist",
        "com.miui.home",
        "com.mi.android.globallauncher"
    )

    private val LAUNCHER_PACKAGES = setOf(
        "com.miui.home",
        "com.mi.android.globallauncher",
        "com.android.launcher",
        "com.android.launcher3",
        "com.google.android.apps.nexuslauncher"
    )

    private val SYSTEM_PREFIXES = listOf("com.android.", "com.miui.", "com.xiaomi.")

    fun isLauncherPackage(pkg: String?): Boolean {
        val normalized = pkg?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (normalized.isEmpty()) return true
        return normalized in LAUNCHER_PACKAGES || normalized.contains("launcher")
    }

    fun formatInstalledAppsForPrompt(
        goal: String,
        installedApps: List<InstalledAppEntry>,
        includeFullList: Boolean,
        maxEntries: Int = 60
    ): String? {
        val goalLower = goal.trim().lowercase(Locale.ROOT)
        val sanitized = sanitizeInstalledApps(installedApps)

        val candidates = if (sanitized.isNotEmpty()) {
            sanitized
        } else {
            KNOWN_APPS
                .filter { matchesKnownApp(goalLower, it) }
                .map { InstalledAppEntry(label = it.primaryLabel, packageName = it.packageName) }
        }
        if (candidates.isEmpty()) return null

        val goalMatched = candidates
            .filter { entry -> matchesEntry(goalLower, entry) }
            .sortedWith(
                compareBy<InstalledAppEntry>(
                    { KNOWN_INDEX_BY_PKG[it.packageName.lowercase(Locale.ROOT)] ?: Int.MAX_VALUE },
                    { it.label.lowercase(Locale.ROOT) }
                )
            )

        if (!includeFullList) {
            return goalMatched
                .take(8)
                .takeIf { it.isNotEmpty() }
                ?.joinToString("; ") { formatEntry(it) }
        }

        val matchedPkgs = goalMatched.mapTo(HashSet()) { it.packageName.lowercase(Locale.ROOT) }
        val knownInstalled = candidates
            .filter {
                val pkgLower = it.packageName.lowercase(Locale.ROOT)
                pkgLower !in matchedPkgs && pkgLower in KNOWN_INDEX_BY_PKG
            }
            .sortedBy { KNOWN_INDEX_BY_PKG[it.packageName.lowercase(Locale.ROOT)] ?: Int.MAX_VALUE }

        val knownPkgs = knownInstalled.mapTo(HashSet()) { it.packageName.lowercase(Locale.ROOT) }
        val otherInstalled = candidates
            .filter {
                val pkgLower = it.packageName.lowercase(Locale.ROOT)
                pkgLower !in matchedPkgs && pkgLower !in knownPkgs
            }
            .sortedWith(
                compareBy<InstalledAppEntry>(
                    { entry ->
                        val pkgLower = entry.packageName.lowercase(Locale.ROOT)
                        if (SYSTEM_PREFIXES.any { pkgLower.startsWith(it) }) 1 else 0
                    },
                    { it.label.lowercase(Locale.ROOT) },
                    { it.packageName.lowercase(Locale.ROOT) }
                )
            )

        return (goalMatched + knownInstalled + otherInstalled)
            .distinctBy { it.packageName.lowercase(Locale.ROOT) }
            .take(maxEntries.coerceAtLeast(1))
            .takeIf { it.isNotEmpty() }
            ?.joinToString("; ") { formatEntry(it) }
    }

    fun resolveAppPackage(query: String, installedApps: List<InstalledAppEntry>): String? {
        val q = query.trim()
        if (q.isEmpty()) return null
        val qLower = q.lowercase(Locale.ROOT)
        val byPkg = installedApps
            .filter { it.packageName.isNotBlank() }
            .associateBy { it.packageName.lowercase(Locale.ROOT) }

        // 1. Exact package name
        byPkg[qLower]?.let { return it.packageName }

        // 2. Exact label match
        installedApps.firstOrNull {
            it.packageName.isNotBlank() && it.label.trim().lowercase(Locale.ROOT) == qLower
        }?.let { return it.packageName }

        // 3. Exact alias match among installed apps
        KNOWN_APPS.firstOrNull { known ->
            known.packageName.lowercase(Locale.ROOT) in byPkg &&
                (known.primaryLabel.equals(qLower, ignoreCase = true) ||
                    known.aliases.any { it.equals(qLower, ignoreCase = true) })
        }?.let { return byPkg[it.packageName.lowercase(Locale.ROOT)]?.packageName }

        // 4. Partial alias match among installed apps
        KNOWN_APPS.firstOrNull { known ->
            known.packageName.lowercase(Locale.ROOT) in byPkg &&
                known.aliases.any { alias ->
                    val aliasLower = alias.lowercase(Locale.ROOT)
                    aliasLower.length >= 2 && (qLower.contains(aliasLower) || aliasLower.contains(qLower))
                }
        }?.let { return byPkg[it.packageName.lowercase(Locale.ROOT)]?.packageName }

        // 5. Partial label match (prefer shortest label for precision)
        installedApps
            .filter { entry ->
                val labelLower = entry.label.trim().lowercase(Locale.ROOT)
                entry.packageName.isNotBlank() &&
                    labelLower.isNotEmpty() &&
                    (labelLower.contains(qLower) || (labelLower.length >= 2 && qLower.contains(labelLower)))
            }
            .minByOrNull { it.label.trim().length }
            ?.let { return it.packageName }

        // 6. Substring package name match for longer queries
        if (qLower.length >= 4) {
            installedApps.firstOrNull {
                it.packageName.lowercase(Locale.ROOT).contains(qLower)
            }?.let { return it.packageName }
        }

        return null
    }

    fun resolveKnownAliasPackages(query: String): List<String> {
        val qLower = query.trim().lowercase(Locale.ROOT)
        if (qLower.isEmpty()) return emptyList()
        val exact = KNOWN_APPS.filter { known ->
            known.primaryLabel.equals(qLower, ignoreCase = true) ||
                known.aliases.any { it.equals(qLower, ignoreCase = true) }
        }.map { it.packageName }
        val partial = KNOWN_APPS.filter { known ->
            known.packageName !in exact &&
                known.aliases.any { alias ->
                    val aliasLower = alias.lowercase(Locale.ROOT)
                    aliasLower.length >= 2 && (qLower.contains(aliasLower) || aliasLower.contains(qLower))
                }
        }.map { it.packageName }
        return exact + partial
    }

    private fun sanitizeInstalledApps(apps: List<InstalledAppEntry>): List<InstalledAppEntry> {
        val map = LinkedHashMap<String, InstalledAppEntry>()
        for (entry in apps) {
            val pkg = entry.packageName.trim()
            if (pkg.isEmpty()) continue
            val pkgLower = pkg.lowercase(Locale.ROOT)
            if (pkgLower in EXCLUDED_PACKAGES) continue
            val existing = map[pkgLower]
            val cleanLabel = entry.label.trim()
            if (existing == null || (existing.label.isBlank() && cleanLabel.isNotBlank())) {
                map[pkgLower] = InstalledAppEntry(label = cleanLabel, packageName = pkg)
            }
        }
        return map.values.toList()
    }

    private fun matchesEntry(goalLower: String, entry: InstalledAppEntry): Boolean {
        if (goalLower.isEmpty()) return false
        val pkgLower = entry.packageName.lowercase(Locale.ROOT)
        if (goalLower.contains(pkgLower)) return true
        val labelLower = entry.label.trim().lowercase(Locale.ROOT)
        if (labelLower.length >= 2 && containsTerm(goalLower, labelLower)) return true
        val known = KNOWN_BY_PKG[pkgLower] ?: return false
        return matchesKnownApp(goalLower, known)
    }

    private fun matchesKnownApp(goalLower: String, known: KnownApp): Boolean {
        if (goalLower.isEmpty()) return false
        if (goalLower.contains(known.packageName.lowercase(Locale.ROOT))) return true
        if (known.primaryLabel.length >= 2 && containsTerm(goalLower, known.primaryLabel.lowercase(Locale.ROOT))) {
            return true
        }
        return known.aliases.any { alias ->
            val aliasLower = alias.lowercase(Locale.ROOT)
            containsTerm(goalLower, aliasLower)
        }
    }

    private fun containsTerm(textLower: String, termLower: String): Boolean {
        if (termLower.isEmpty()) return false
        val isShortAscii = termLower.length <= 3 && termLower.all { it in 'a'..'z' || it in '0'..'9' }
        return if (isShortAscii) {
            Regex("(?<![a-z0-9])${Regex.escape(termLower)}(?![a-z0-9])").containsMatchIn(textLower)
        } else {
            termLower.length >= 2 && textLower.contains(termLower)
        }
    }

    private fun formatEntry(entry: InstalledAppEntry): String =
        "${entry.label.ifBlank { entry.packageName }}=${entry.packageName}"
}

object UiAgentPromptBuilder {
    fun buildSystemPrompt(coordMode: UiAgentCoordMode, customPrompt: String): String {
        val coordDesc = when (coordMode) {
            UiAgentCoordMode.NORM_1000 -> "所有坐标使用 [0, 1000] 归一化整数/浮点数，左上角为 (0, 0)，右下角为 (1000, 1000)。"
            UiAgentCoordMode.NORM_1 -> "所有坐标使用 [0.0, 1.0] 归一化浮点数，左上角为 (0.0, 0.0)，右下角为 (1.0, 1.0)。"
            UiAgentCoordMode.IMAGE_PIXEL -> "所有坐标使用当前附带截图的实际像素坐标，左上角为 (0, 0)，右下角为 (截图宽度, 截图高度)。"
        }
        val base = buildString {
            appendLine("你是一个运行在 Android 手机上的 GUI 自动化操作助手。每一步你会收到当前屏幕截图、任务目标与历史动作。")
            appendLine("你必须只输出一个合法 JSON 对象，严禁输出任何多余解释、前缀或后缀文字。")
            appendLine()
            appendLine("【坐标系规范】")
            appendLine(coordDesc)
            appendLine()
            appendLine("【可执行动作 JSON 格式】")
            appendLine("""1. 点击: {"action":"tap","x":500,"y":500,"thought":"简短说明"}""")
            appendLine("""2. 长按: {"action":"long_press","x":500,"y":500,"duration_ms":800,"thought":"..."}""")
            appendLine("""3. 滑动: {"action":"swipe","start_x":500,"start_y":780,"end_x":500,"end_y":250,"duration_ms":500,"thought":"..."} 或 {"action":"swipe","direction":"up","thought":"..."}（up=手指上滑看下方内容）""")
            appendLine("""4. 输入文本: {"action":"type","text":"要输入的内容","x":500,"y":180,"clear":false,"submit":true,"thought":"..."}（若搜索框是跳转按钮，先 tap 进入搜索页再输入；输入框已在当前页时可直接带 x,y 点击并输入）""")
            appendLine("""5. 直接启动/切换应用（优先推荐）: {"action":"open_app","app":"包名","thought":"..."}（直接填「已安装应用」列表中的准确包名，例如 com.tencent.mm）""")
            appendLine("""6. 返回: {"action":"back","thought":"..."}""")
            appendLine("""7. 回桌面: {"action":"home","thought":"..."}""")
            appendLine("""8. 等待加载: {"action":"wait","duration_ms":1000,"thought":"..."}""")
            appendLine("""9. 请求用户接管: {"action":"takeover","reason":"需要用户手动操作的原因","thought":"..."}""")
            appendLine("""10. 任务完成: {"action":"finish","message":"给用户的简洁中文结果总结","thought":"..."}""")
            appendLine("""11. 任务失败: {"action":"fail","message":"失败原因","thought":"..."}""")
            appendLine()
            appendLine("【高效操作规则（必须遵守）】")
            appendLine("- 打开或切换应用时，只要目标应用不在当前前台，必须第一时间直接调用 {\"action\":\"open_app\",\"app\":\"准确包名\"}（优先从下方「已安装应用」列表中选取准确包名）；严禁先回桌面、严禁在桌面左右翻页找图标、严禁点击桌面图标来打开列表里已有的应用！")
            appendLine("- 点击首页搜索栏若会跳转到新搜索页，可先 tap 打开搜索页，下一帧确认输入框出现后再执行 type；提交搜索时将 \"submit\":true。")
            appendLine("- 每次只规划一个最关键的原子动作；确认任务已完成时立即输出 finish。")
            appendLine()
            appendLine("【安全护栏（必须严格遵守）】")
            appendLine("- 遇到支付/转账/下单付款确认、密码输入、短信验证码、图形验证码、人脸/指纹验证、登录认证、高风险删除/卸载/系统权限授予弹窗时，严禁自动操作，必须立即输出 {\"action\":\"takeover\",\"reason\":\"...\"} 交由用户手动处理。")
        }
        val extra = customPrompt.trim()
        return if (extra.isEmpty()) base.trim() else "$base\n【用户补充指令】\n$extra".trim()
    }

    fun buildUserStepPrompt(
        goal: String,
        step: Int,
        maxSteps: Int,
        foregroundPkg: String,
        screenWidth: Int,
        screenHeight: Int,
        imageWidth: Int,
        imageHeight: Int,
        history: List<String>,
        accessibilityHint: String?,
        extraWarning: String?,
        installedAppsHint: String? = null
    ): String = buildString {
        appendLine("任务目标：$goal")
        appendLine("当前步骤：第 $step / $maxSteps 步")
        appendLine("前台包名：${foregroundPkg.ifBlank { "未知" }}")
        appendLine("屏幕分辨率：${screenWidth}x${screenHeight}，当前截图尺寸：${imageWidth}x${imageHeight}")
        if (!installedAppsHint.isNullOrBlank()) {
            appendLine("【已安装应用（名称=包名，打开/切换请直接用 open_app 填包名）】")
            appendLine(installedAppsHint)
        }
        if (history.isNotEmpty()) {
            appendLine("近期动作历史：")
            history.takeLast(8).forEachIndexed { idx, line ->
                val startIdx = max(1, history.size - 7)
                appendLine("${startIdx + idx}. $line")
            }
        }
        if (!accessibilityHint.isNullOrBlank()) {
            appendLine("界面无障碍节点参考：")
            appendLine(accessibilityHint)
        }
        if (!extraWarning.isNullOrBlank()) {
            appendLine("重要提示：$extraWarning")
        }
        append("请根据当前截图输出下一步单个 JSON 动作。")
    }.trim()
}

object UiAgentActionParser {
    private val THINK_BLOCK_REGEX = Regex("<think>.*?</think>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
    private val CODE_FENCE_REGEX = Regex("```(?:json)?\\s*(.*?)\\s*```", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))

    fun parse(
        rawText: String,
        coordMode: UiAgentCoordMode,
        imageWidth: Int,
        imageHeight: Int
    ): UiAgentAction? {
        if (rawText.isBlank()) return null
        val cleaned = THINK_BLOCK_REGEX.replace(rawText, "").trim()
        val jsonCandidate = extractJsonObject(cleaned) ?: return null
        val obj = runCatching { JSONObject(jsonCandidate) }.getOrNull() ?: return null

        val rawAction = (
            obj.optString("action")
                .ifBlank { obj.optString("type") }
                .ifBlank { obj.optString("name") }
            ).trim().lowercase(Locale.ROOT)
        val thought = obj.optString("thought")
            .ifBlank { obj.optString("reasoning") }
            .trim()

        return when (rawAction) {
            "tap", "click", "press" -> {
                val pt = extractPoint(obj) ?: return null
                UiAgentAction.Tap(x = pt.first, y = pt.second, thought = thought)
            }

            "long_press", "longpress", "long_click" -> {
                val pt = extractPoint(obj) ?: return null
                val duration = optPositiveInt(obj, "duration_ms", "duration", defaultVal = 800)
                    .coerceIn(300, 3000)
                UiAgentAction.LongPress(x = pt.first, y = pt.second, durationMs = duration, thought = thought)
            }

            "swipe", "scroll", "drag" -> {
                val duration = optPositiveInt(obj, "duration_ms", "duration", defaultVal = 500)
                    .coerceIn(150, 2000)
                val coords = extractSwipeCoords(obj, coordMode, imageWidth, imageHeight) ?: return null
                UiAgentAction.Swipe(
                    startX = coords[0],
                    startY = coords[1],
                    endX = coords[2],
                    endY = coords[3],
                    durationMs = duration,
                    thought = thought
                )
            }

            "type", "input", "input_text", "text" -> {
                val text = obj.optString("text")
                    .ifEmpty { obj.optString("content") }
                    .ifEmpty { obj.optString("value") }
                if (text.isEmpty()) return null
                val pt = extractPoint(obj)
                val clear = obj.optBoolean("clear", false)
                val submit = obj.optBoolean("submit", obj.optBoolean("enter", false))
                UiAgentAction.Type(
                    text = text,
                    x = pt?.first,
                    y = pt?.second,
                    clear = clear,
                    submit = submit,
                    thought = thought
                )
            }

            "open_app", "launch", "launch_app" -> {
                val app = obj.optString("app")
                    .ifBlank { obj.optString("app_name") }
                    .ifBlank { obj.optString("package") }
                    .ifBlank { obj.optString("package_name") }
                    .trim()
                if (app.isEmpty()) return null
                UiAgentAction.OpenApp(app = app, thought = thought)
            }

            "back" -> UiAgentAction.Back(thought = thought)

            "home" -> UiAgentAction.Home(thought = thought)

            "wait", "sleep" -> {
                val duration = optPositiveInt(obj, "duration_ms", "duration", defaultVal = 1000)
                    .coerceIn(200, 5000)
                UiAgentAction.Wait(durationMs = duration, thought = thought)
            }

            "takeover", "ask_user", "need_user", "pause" -> {
                val reason = obj.optString("reason")
                    .ifBlank { obj.optString("message") }
                    .ifBlank { "当前步骤需要您手动操作确认" }
                    .trim()
                UiAgentAction.Takeover(reason = reason, thought = thought)
            }

            "finish", "done", "complete", "completed" -> {
                val msg = obj.optString("message")
                    .ifBlank { obj.optString("summary") }
                    .ifBlank { obj.optString("result") }
                    .ifBlank { "已完成操作" }
                    .trim()
                UiAgentAction.Finish(message = msg, thought = thought)
            }

            "fail", "error", "abort" -> {
                val msg = obj.optString("message")
                    .ifBlank { obj.optString("reason") }
                    .ifBlank { "无法完成当前任务" }
                    .trim()
                UiAgentAction.Fail(message = msg, thought = thought)
            }

            else -> null
        }
    }

    internal fun extractJsonObject(text: String): String? {
        val fenced = CODE_FENCE_REGEX.find(text)?.groupValues?.getOrNull(1)?.trim()
        if (!fenced.isNullOrEmpty()) {
            findBalancedBraceJson(fenced)?.let { return it }
        }
        return findBalancedBraceJson(text)
    }

    private fun findBalancedBraceJson(input: String): String? {
        var searchFrom = 0
        while (searchFrom < input.length) {
            val start = input.indexOf('{', searchFrom)
            if (start < 0) return null
            var depth = 0
            var inString = false
            var escaped = false
            for (i in start until input.length) {
                val ch = input[i]
                if (inString) {
                    if (escaped) {
                        escaped = false
                    } else if (ch == '\\') {
                        escaped = true
                    } else if (ch == '"') {
                        inString = false
                    }
                } else {
                    when (ch) {
                        '"' -> inString = true
                        '{' -> depth++
                        '}' -> {
                            depth--
                            if (depth == 0) {
                                val candidate = input.substring(start, i + 1)
                                if (runCatching { JSONObject(candidate) }.isSuccess) {
                                    return candidate
                                }
                                break
                            }
                        }
                    }
                }
            }
            searchFrom = start + 1
        }
        return null
    }

    private fun extractPoint(obj: JSONObject): Pair<Double, Double>? {
        val x = optFiniteDouble(obj, "x")
        val y = optFiniteDouble(obj, "y")
        if (x != null && y != null) return x to y

        for (arrKey in listOf("point", "coordinate", "position", "start_point")) {
            val pair = extractPairFromArray(obj.optJSONArray(arrKey))
            if (pair != null) return pair
        }
        for (boxKey in listOf("bbox", "box", "start_box")) {
            val boxCenter = extractCenterFromBox(obj.optJSONArray(boxKey))
            if (boxCenter != null) return boxCenter
        }
        return null
    }

    private fun extractSwipeCoords(
        obj: JSONObject,
        coordMode: UiAgentCoordMode,
        imageWidth: Int,
        imageHeight: Int
    ): DoubleArray? {
        val sx = optFiniteDouble(obj, "start_x") ?: optFiniteDouble(obj, "from_x")
        val sy = optFiniteDouble(obj, "start_y") ?: optFiniteDouble(obj, "from_y")
        val ex = optFiniteDouble(obj, "end_x") ?: optFiniteDouble(obj, "to_x")
        val ey = optFiniteDouble(obj, "end_y") ?: optFiniteDouble(obj, "to_y")
        if (sx != null && sy != null && ex != null && ey != null) {
            return doubleArrayOf(sx, sy, ex, ey)
        }

        val startArr = extractPairFromArray(obj.optJSONArray("start"))
            ?: extractPairFromArray(obj.optJSONArray("from"))
        val endArr = extractPairFromArray(obj.optJSONArray("end"))
            ?: extractPairFromArray(obj.optJSONArray("to"))
        if (startArr != null && endArr != null) {
            return doubleArrayOf(startArr.first, startArr.second, endArr.first, endArr.second)
        }

        val direction = obj.optString("direction")
        if (direction.isNotBlank()) {
            return UiAgentCoordMapper.directionToSwipeCoords(direction, imageWidth, imageHeight, coordMode)
        }
        return null
    }

    private fun extractPairFromArray(arr: JSONArray?): Pair<Double, Double>? {
        if (arr == null || arr.length() < 2) return null
        val x = arr.optDouble(0, Double.NaN)
        val y = arr.optDouble(1, Double.NaN)
        return if (x.isFinite() && y.isFinite()) x to y else null
    }

    private fun extractCenterFromBox(arr: JSONArray?): Pair<Double, Double>? {
        if (arr == null || arr.length() < 4) return null
        val x1 = arr.optDouble(0, Double.NaN)
        val y1 = arr.optDouble(1, Double.NaN)
        val x2 = arr.optDouble(2, Double.NaN)
        val y2 = arr.optDouble(3, Double.NaN)
        if (!x1.isFinite() || !y1.isFinite() || !x2.isFinite() || !y2.isFinite()) return null
        return ((x1 + x2) / 2.0) to ((y1 + y2) / 2.0)
    }

    private fun optFiniteDouble(obj: JSONObject, key: String): Double? {
        if (!obj.has(key) || obj.isNull(key)) return null
        val v = obj.optDouble(key, Double.NaN)
        return v.takeIf { it.isFinite() }
    }

    private fun optPositiveInt(obj: JSONObject, vararg keys: String, defaultVal: Int): Int {
        for (k in keys) {
            if (!obj.has(k) || obj.isNull(k)) continue
            val v = obj.optDouble(k, Double.NaN)
            if (v.isFinite() && v > 0) return v.roundToInt()
        }
        return defaultVal
    }
}

object UiAgentSafetyGuard {
    private val SENSITIVE_ACTIVITY_KEYWORDS = listOf(
        "confirmaccesscontrol",
        "confirmlockpassword",
        "confirmlockpattern",
        "biometricprompt",
        "payactivity",
        "cashieractivity",
        "mspcontaineractivity",
        "walletpayui",
        "paypwd",
        "passwordinput"
    )

    fun detectSensitiveForeground(packageName: String?, activityClassName: String?): String? {
        val pkg = packageName?.trim()?.lowercase(Locale.ROOT).orEmpty()
        val act = activityClassName?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (pkg == "com.miui.securitycenter" &&
            (act.contains("confirmaccesscontrol") || act.contains("confirmlockpassword") || act.contains("confirmlockpattern"))
        ) {
            return "检测到应用锁或系统密码验证界面，已暂停交由您手动解锁"
        }
        if (pkg == "com.android.systemui" &&
            (act.contains("biometric") || act.contains("keyguard") || act.contains("lockpassword"))
        ) {
            return "检测到系统锁屏或生物识别验证界面，已暂停交由您手动完成"
        }
        for (kw in SENSITIVE_ACTIVITY_KEYWORDS) {
            if (act.contains(kw)) {
                return "检测到敏感验证或支付收银台界面，已暂停交由您手动操作"
            }
        }
        return null
    }

    fun isStuckInLoop(recentSignatures: List<String>): Boolean {
        if (recentSignatures.size < 3) return false
        val last = recentSignatures.last()
        return recentSignatures.takeLast(3).all { it == last }
    }
}
