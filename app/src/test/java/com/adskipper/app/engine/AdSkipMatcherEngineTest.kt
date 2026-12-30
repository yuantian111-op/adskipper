package com.adskipper.app.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 纯 JVM 匹配引擎单元测试。
 *
 * 所有窗口、节点及时间均使用可重复的固定输入构造，
 * 不依赖 Android Mock、真实设备或系统时间。
 */
class AdSkipMatcherEngineTest {

    private val engine = AdSkipMatcherEngine()

    private val defaultRules = DefaultSkipRules.builtInRules

    private val packageName = "com.example.adclient"

    private val defaultPolicy = AppSkipPolicy(
        packageName = packageName,
        enabled = true
    )

    private val defaultBounds = ScreenBounds(
        left = 900,
        top = 80,
        right = 1040,
        bottom = 150
    )

    private fun node(
        id: Int = 1,
        parentId: Int? = null,
        viewId: String? = null,
        text: String? = "跳过",
        description: String? = null,
        bounds: ScreenBounds = defaultBounds,
        clickable: Boolean = true,
        enabled: Boolean = true,
        visible: Boolean = true,
        layer: Int = 1,
        depth: Int = 1,
        className: String? = "android.widget.TextView"
    ): UiNodeSnapshot {
        return UiNodeSnapshot(
            nodeId = id,
            parentId = parentId,
            viewIdResourceName = viewId,
            className = className,
            text = text,
            contentDescription = description,
            bounds = bounds,
            isClickable = clickable,
            isEnabled = enabled,
            isVisibleToUser = visible,
            windowLayer = layer,
            depth = depth
        )
    }

    private fun input(
        nodes: List<UiNodeSnapshot>,
        targetPackageName: String = packageName,
        activityName: String? = "com.example.adclient.SplashActivity",
        screenWidth: Int = 1080,
        screenHeight: Int = 2400,
        nowMs: Long = 1000L,
        inSplashWindow: Boolean = true
    ): WindowScanInput {
        return WindowScanInput(
            packageName = targetPackageName,
            activityClassName = activityName,
            screenWidth = screenWidth,
            screenHeight = screenHeight,
            nowMs = nowMs,
            nodes = nodes,
            inSplashWindow = inSplashWindow
        )
    }

    private fun evaluate(
        nodes: List<UiNodeSnapshot>,
        policy: AppSkipPolicy = defaultPolicy,
        rules: List<SkipRuleSpec> = defaultRules,
        inSplashWindow: Boolean = true
    ): SkipDecision {
        return engine.evaluate(
            input = input(
                nodes = nodes,
                inSplashWindow = inSplashWindow
            ),
            policy = policy,
            rules = rules
        )
    }

    private fun requireHit(
        decision: SkipDecision
    ): SkipCandidate {
        assertTrue(
            "预期命中，实际决策为：$decision",
            decision is SkipDecision.Hit
        )

        return (decision as SkipDecision.Hit).candidate
    }

    private fun assertNotHit(
        decision: SkipDecision
    ) {
        assertFalse(
            "预期不允许自动操作，实际决策为：$decision",
            decision is SkipDecision.Hit
        )
    }

    private fun assertGuarded(
        decision: SkipDecision
    ) {
        assertTrue(
            "预期被安全守卫拦截，实际决策为：$decision",
            decision is SkipDecision.SkippedByGuard
        )
    }

    @Test
    fun builtInRules_haveUniqueStableIdsAndCompleteRuleTypes() {
        val rules = DefaultSkipRules.builtInRules

        assertTrue(rules.isNotEmpty())

        assertEquals(
            rules.size,
            rules.map { rule -> rule.id }.distinct().size
        )

        assertTrue(
            rules.all { rule ->
                rule.id.isNotBlank() &&
                    rule.pattern.isNotBlank() &&
                    rule.description.isNotBlank() &&
                    rule.isBuiltIn &&
                    rule.enabled
            }
        )

        RuleType.entries.forEach { type ->
            assertTrue(
                "缺少规则类型：$type",
                rules.any { rule -> rule.type == type }
            )
        }
    }

    @Test
    fun recommendedApps_containsRequiredPackagesAndPreservesCase() {
        val apps = DefaultSkipRules.recommendedAdApps

        assertTrue(apps.size >= 40)

        val expected = mapOf(
            "com.ss.android.ugc.aweme" to "抖音",
            "com.smile.gifmaker" to "快手",
            "com.xingin.xhs" to "小红书",
            "tv.danmaku.bili" to "哔哩哔哩",
            "com.sina.weibo" to "微博",
            "com.zhihu.android" to "知乎",
            "com.taobao.taobao" to "淘宝",
            "com.jingdong.app.mall" to "京东",
            "com.xunmeng.pinduoduo" to "拼多多",
            "com.taobao.idlefish" to "闲鱼",
            "com.sankuai.meituan" to "美团",
            "me.ele" to "饿了么",
            "com.autonavi.minimap" to "高德地图",
            "com.baidu.BaiduMap" to "百度地图",
            "com.baidu.searchbox" to "百度",
            "com.ss.android.article.news" to "今日头条",
            "com.netease.cloudmusic" to "网易云音乐",
            "com.tencent.qqmusic" to "QQ音乐",
            "com.kugou.android" to "酷狗音乐",
            "cn.kuwo.player" to "酷我音乐",
            "com.qiyi.video" to "爱奇艺",
            "com.youku.phone" to "优酷",
            "com.tencent.qqlive" to "腾讯视频",
            "com.hunantv.imgo.activity" to "芒果TV",
            "ctrip.android.view" to "携程",
            "com.taobao.trip" to "飞猪",
            "com.Qunar" to "去哪儿",
            "com.MobileTicket" to "铁路12306",
            "com.sdu.didi.psnger" to "滴滴出行",
            "com.shizhuang.duapp" to "得物",
            "com.dianping.v1" to "大众点评",
            "com.douban.frodo" to "豆瓣",
            "com.ximalaya.ting.android" to "喜马拉雅",
            "com.dragon.read" to "番茄小说",
            "com.qidian.QDReader" to "起点读书",
            "cn.wps.moffice_eng" to "WPS",
            "com.xunlei.downloadprovider" to "迅雷",
            "com.hupu.games" to "虎扑",
            "com.quark.browser" to "夸克",
            "com.UCMobile" to "UC浏览器",
            "com.ss.android.auto" to "懂车帝",
            "com.wuba" to "58同城",
            "com.lianjia.beike" to "贝壳找房"
        )

        expected.forEach { (name, label) ->
            assertEquals(
                "推荐应用名称不正确：$name",
                label,
                apps[name]
            )
        }

        assertNull(apps["com.mobileticket"])
        assertNull(apps["com.baidu.baidumap"])
    }

    @Test
    fun alwaysExcludedPackages_coverSystemInputMethodsAndLaunchers() {
        val excluded = listOf(
            "",
            " ",
            "android",
            "com.adskipper.app",
            "com.adskipper.app.debug",
            "com.android.systemui",
            "com.android.settings",
            "com.android.permissioncontroller",
            "com.google.android.permissioncontroller",
            "com.android.packageinstaller",
            "com.android.inputmethod.latin",
            "com.google.android.inputmethod.latin",
            "com.sohu.inputmethod.sogou",
            "com.sogou.inputmethod",
            "com.baidu.input",
            "com.baidu.input.huawei",
            "com.iflytek.inputmethod",
            "com.example.ime",
            "com.example.keyboard",
            "com.android.launcher3",
            "com.miui.home",
            "com.example.home",
            "com.huawei.android.launcher",
            "com.vivo.permissionmanager",
            "com.miui.securitycenter",
            "com.example.invalid package",
            "com.example..application"
        )

        excluded.forEach { name ->
            assertTrue(
                "应永久排除：$name",
                DefaultSkipRules.isAlwaysExcludedPackage(name)
            )
        }

        val ordinaryApps = listOf(
            "com.example.timer",
            "com.example.timekeeper",
            "com.example.animation",
            "com.example.application",
            "com.autonavi.minimap",
            "com.baidu.BaiduMap",
            "com.MobileTicket",
            "com.ss.android.ugc.aweme",
            "com.taobao.taobao"
        )

        ordinaryApps.forEach { name ->
            assertFalse(
                "不应误排除：$name",
                DefaultSkipRules.isAlwaysExcludedPackage(name)
            )
        }
    }

    @Test
    fun splashText_matchesChineseAndEnglishKeywords() {
        val labels = listOf(
            "跳过",
            "跳过广告",
            "点击跳过",
            "关闭广告",
            "立即跳过",
            "Skip",
            "skip",
            "SKIP",
            "Skip Ad",
            "SKIP AD",
            "Skip Ads"
        )

        labels.forEach { label ->
            val candidate = requireHit(
                evaluate(
                    nodes = listOf(node(text = label))
                )
            )

            assertEquals(
                SkipActionType.NODE_CLICK,
                candidate.actionType
            )

            assertEquals(1, candidate.clickTargetNodeId)
            assertTrue(candidate.matchedRuleId.isNotBlank())
            assertTrue(candidate.score > 0)
        }
    }

    @Test
    fun splashText_matchesCountdownVariantsAndFullWidthCharacters() {
        val labels = listOf(
            "跳过 3s",
            "3s 跳过",
            "3秒跳过",
            "5 跳过",
            "跳过(3)",
            "跳过（3）",
            "跳过（３）",
            "跳过3秒",
            "跳过 5 S",
            "3S跳过",
            "跳过广告 3s",
            "5秒 跳过广告",
            "跳过 | 3s",
            "3s | 跳过",
            "点击跳过(5)",
            "Skip 3s",
            "Skip Ad (3)",
            "3s Skip Ad",
            "跳 过",
            "跳\u200B过",
            "  跳过  ",
            "跳过\n3s"
        )

        labels.forEach { label ->
            val decision = evaluate(
                nodes = listOf(node(text = label))
            )

            assertTrue(
                "倒计时文案未命中：$label，决策为：$decision",
                decision is SkipDecision.Hit
            )
        }
    }

    @Test
    fun splashText_rejectsUnrelatedAndMalformedLabels() {
        val labels = listOf(
            "关闭",
            "确定",
            "取消",
            "继续",
            "跳转",
            "下一步",
            "点击查看",
            "广告",
            "3s",
            "3秒",
            "跳过999秒",
            "跳过()",
            "跳过(3",
            "skip advertisement details",
            "Skip this page",
            "这是一个跳过按钮",
            "请点击跳过查看内容",
            "跳过后继续支付",
            "X",
            "×"
        )

        labels.forEach { label ->
            assertNotHit(
                evaluate(
                    nodes = listOf(node(text = label))
                )
            )
        }
    }

    @Test
    fun splashText_matchesContentDescriptionWithoutText() {
        val candidate = requireHit(
            evaluate(
                nodes = listOf(
                    node(
                        text = null,
                        description = "跳过广告"
                    )
                )
            )
        )

        assertEquals(
            "跳过广告",
            candidate.matchedLabel
        )

        assertEquals(
            SkipActionType.NODE_CLICK,
            candidate.actionType
        )
    }

    @Test
    fun splashViewId_matchesAllRequiredShortAndQualifiedNames() {
        val viewIds = listOf(
            "tt_splash_skip_btn",
            "tt_splash_skip_tv",
            "ksad_splash_skip_view",
            "ksad_skip_view",
            "gdt_splash_skip",
            "bd_splash_skip",
            "splash_skip",
            "skip_btn",
            "btn_skip",
            "tv_skip",
            "ad_skip",
            "skip_view",
            "skip_text",
            "jump_btn",
            "skip_container",
            "splash_close",
            "btn_splash_skip"
        )

        viewIds.forEach { viewId ->
            val qualified = "$packageName:id/$viewId"

            val shortCandidate = requireHit(
                evaluate(
                    nodes = listOf(
                        node(
                            viewId = viewId,
                            text = null
                        )
                    )
                )
            )

            val qualifiedCandidate = requireHit(
                evaluate(
                    nodes = listOf(
                        node(
                            viewId = qualified,
                            text = null
                        )
                    )
                )
            )

            assertEquals(
                "builtin.splash.view_id.$viewId",
                shortCandidate.matchedRuleId
            )

            assertEquals(
                shortCandidate.matchedRuleId,
                qualifiedCandidate.matchedRuleId
            )
        }
    }

    @Test
    fun splashViewId_doesNotUseSubstringMatching() {
        val invalidIds = listOf(
            "not_skip_btn",
            "skip_btn_banner",
            "skip_btn_123",
            "prefix_tt_splash_skip_btn",
            "$packageName:id/not_skip_btn",
            "$packageName:id/skip_btn_product"
        )

        invalidIds.forEach { viewId ->
            assertNotHit(
                evaluate(
                    nodes = listOf(
                        node(
                            viewId = viewId,
                            text = null
                        )
                    )
                )
            )
        }
    }

    @Test
    fun blacklistedPhrases_vetoEvenMatchingViewIds() {
        val phrases = listOf(
            "不要跳过",
            "跳过此步骤",
            "跳过引导",
            "跳过登录",
            "跳过绑定",
            "跳过更新",
            "跳过校验",
            "跳过验证",
            "跳过片头",
            "跳过片尾",
            "跳过开头",
            "跳过实名",
            "跳过设置",
            "跳过任务",
            "跳过问卷",
            "跳过支付",
            "跳过密码",
            "忽略并跳过",
            "跳过教程",
            "跳过 注册",
            "跳 过 验 证",
            "Skip this step",
            "Skip Intro"
        )

        phrases.forEach { phrase ->
            val decision = evaluate(
                nodes = listOf(
                    node(
                        viewId = "$packageName:id/skip_btn",
                        text = phrase
                    )
                )
            )

            assertTrue(
                "黑名单未拦截：$phrase，实际决策为：$decision",
                decision is SkipDecision.SkippedByGuard
            )
        }
    }

    @Test
    fun blacklistedDescription_vetoesOtherwiseValidText() {
        val decision = evaluate(
            nodes = listOf(
                node(
                    text = "跳过",
                    description = "跳过登录"
                )
            )
        )

        assertGuarded(decision)
    }

    @Test
    fun protectedTargetPhrases_vetoMatchingIds() {
        val phrases = listOf(
            "立即支付",
            "确认购买",
            "同意并继续",
            "允许访问",
            "立即下载",
            "立即安装",
            "查看详情",
            "立即打开",
            "确认删除",
            "确认转账",
            "确认登录"
        )

        phrases.forEach { phrase ->
            assertGuarded(
                evaluate(
                    nodes = listOf(
                        node(
                            text = phrase,
                            viewId = "skip_btn"
                        )
                    )
                )
            )
        }
    }

    @Test
    fun protectedActivity_isAlwaysGuarded() {
        val activities = listOf(
            "com.example.PaymentActivity",
            "com.example.CashierActivity",
            "com.example.LoginActivity",
            "com.example.PermissionActivity",
            "com.example.PrivacyActivity",
            "com.example.VerifyActivity",
            "com.example.PasswordActivity"
        )

        activities.forEach { activity ->
            val decision = engine.evaluate(
                input = input(
                    nodes = listOf(node()),
                    activityName = activity
                ),
                policy = defaultPolicy,
                rules = defaultRules
            )

            assertGuarded(decision)
        }
    }

    @Test
    fun protectedControl_isNotAllowedAsSkipTarget() {
        val classes = listOf(
            "android.widget.EditText",
            "android.widget.CheckBox",
            "android.widget.Switch",
            "android.widget.RadioButton",
            "android.widget.SeekBar",
            "android.widget.ToggleButton"
        )

        classes.forEach { className ->
            assertGuarded(
                evaluate(
                    nodes = listOf(
                        node(
                            className = className,
                            viewId = "skip_btn"
                        )
                    )
                )
            )
        }
    }

    @Test
    fun invalidBounds_areRejectedIncludingOffScreenAndReversedBounds() {
        val invalidBounds = listOf(
            ScreenBounds(-1, 20, 90, 70),
            ScreenBounds(20, -1, 90, 70),
            ScreenBounds(1000, 20, 1081, 70),
            ScreenBounds(20, 2350, 90, 2401),
            ScreenBounds(100, 100, 100, 200),
            ScreenBounds(100, 100, 200, 100),
            ScreenBounds(200, 100, 100, 200),
            ScreenBounds(100, 200, 200, 100),
            ScreenBounds(0, 0, 0, 0),
            ScreenBounds(
                Int.MIN_VALUE,
                Int.MIN_VALUE,
                Int.MAX_VALUE,
                Int.MAX_VALUE
            )
        )

        invalidBounds.forEach { bounds ->
            assertGuarded(
                evaluate(
                    nodes = listOf(node(bounds = bounds))
                )
            )
        }
    }

    @Test
    fun minimumEdge_accepts18PixelsAndRejects17Pixels() {
        val accepted = ScreenBounds(
            left = 100,
            top = 100,
            right = 118,
            bottom = 118
        )

        val tooNarrow = ScreenBounds(
            left = 100,
            top = 100,
            right = 117,
            bottom = 118
        )

        val tooShort = ScreenBounds(
            left = 100,
            top = 100,
            right = 118,
            bottom = 117
        )

        requireHit(
            evaluate(
                nodes = listOf(node(bounds = accepted))
            )
        )

        assertGuarded(
            evaluate(
                nodes = listOf(node(bounds = tooNarrow))
            )
        )

        assertGuarded(
            evaluate(
                nodes = listOf(node(bounds = tooShort))
            )
        )
    }

    @Test
    fun maximumGeometry_acceptsExactLimitsAndRejectsOnePixelOver() {
        val exactLimit = ScreenBounds(
            left = 0,
            top = 0,
            right = 540,
            bottom = 384
        )

        val tooWide = ScreenBounds(
            left = 0,
            top = 0,
            right = 541,
            bottom = 384
        )

        val tooHigh = ScreenBounds(
            left = 0,
            top = 0,
            right = 540,
            bottom = 385
        )

        requireHit(
            evaluate(
                nodes = listOf(node(bounds = exactLimit))
            )
        )

        assertGuarded(
            evaluate(
                nodes = listOf(node(bounds = tooWide))
            )
        )

        assertGuarded(
            evaluate(
                nodes = listOf(node(bounds = tooHigh))
            )
        )
    }

    @Test
    fun validBounds_touchingScreenEdges_areAccepted() {
        val bounds = ScreenBounds(
            left = 980,
            top = 2340,
            right = 1080,
            bottom = 2400
        )

        val candidate = requireHit(
            evaluate(
                nodes = listOf(node(bounds = bounds))
            )
        )

        assertEquals(1030, candidate.tapX)
        assertEquals(2370, candidate.tapY)
    }

    @Test
    fun invalidScreenDimensions_areGuarded() {
        val dimensions = listOf(
            0 to 2400,
            1080 to 0,
            -1 to 2400,
            1080 to -1
        )

        dimensions.forEach { (width, height) ->
            val decision = engine.evaluate(
                input = input(
                    nodes = listOf(node()),
                    screenWidth = width,
                    screenHeight = height
                ),
                policy = defaultPolicy,
                rules = defaultRules
            )

            assertGuarded(decision)
        }
    }

    @Test
    fun excessiveTextLength_cannotBypassGuardWithMatchingViewId() {
        val fourteenCharacters = "甲".repeat(14)
        val fifteenCharacters = "甲".repeat(15)

        requireHit(
            evaluate(
                nodes = listOf(
                    node(
                        viewId = "skip_btn",
                        text = fourteenCharacters
                    )
                )
            )
        )

        assertGuarded(
            evaluate(
                nodes = listOf(
                    node(
                        viewId = "skip_btn",
                        text = fifteenCharacters
                    )
                )
            )
        )

        assertGuarded(
            evaluate(
                nodes = listOf(
                    node(
                        viewId = "skip_btn",
                        text = "跳过",
                        description = fifteenCharacters
                    )
                )
            )
        )
    }

    @Test
    fun invisibleNode_isStillEligibleWithValidGeometry() {
        val candidate = requireHit(
            evaluate(
                nodes = listOf(
                    node(
                        visible = false
                    )
                )
            )
        )

        assertFalse(candidate.node.isVisibleToUser)
        assertEquals(
            SkipActionType.NODE_CLICK,
            candidate.actionType
        )
    }

    @Test
    fun disabledNode_isAlwaysRejected() {
        assertGuarded(
            evaluate(
                nodes = listOf(
                    node(
                        enabled = false,
                        viewId = "skip_btn"
                    )
                )
            )
        )
    }

    @Test
    fun nodeClick_hasPriorityOverClickableAncestor() {
        val child = node(
            id = 1,
            parentId = 2,
            clickable = true,
            depth = 2
        )

        val parent = node(
            id = 2,
            text = null,
            bounds = ScreenBounds(880, 60, 1060, 170),
            clickable = true,
            depth = 1
        )

        val candidate = requireHit(
            evaluate(
                nodes = listOf(parent, child)
            )
        )

        assertEquals(
            SkipActionType.NODE_CLICK,
            candidate.actionType
        )

        assertEquals(1, candidate.clickTargetNodeId)
    }

    @Test
    fun nonClickableNode_usesNearestSafeClickableAncestor() {
        val child = node(
            id = 1,
            parentId = 2,
            clickable = false,
            depth = 3
        )

        val parent = node(
            id = 2,
            parentId = 3,
            text = null,
            bounds = ScreenBounds(890, 70, 1050, 160),
            clickable = true,
            depth = 2
        )

        val grandparent = node(
            id = 3,
            text = null,
            bounds = ScreenBounds(870, 50, 1070, 180),
            clickable = true,
            depth = 1
        )

        val candidate = requireHit(
            evaluate(
                nodes = listOf(grandparent, parent, child)
            )
        )

        assertEquals(
            SkipActionType.ANCESTOR_CLICK,
            candidate.actionType
        )

        assertEquals(1, candidate.node.nodeId)
        assertEquals(2, candidate.clickTargetNodeId)
        assertEquals(defaultBounds.centerX, candidate.tapX)
        assertEquals(defaultBounds.centerY, candidate.tapY)
    }

    @Test
    fun clickableAncestor_atThirdLevelIsAllowed() {
        val child = node(
            id = 1,
            parentId = 2,
            clickable = false,
            depth = 4
        )

        val first = node(
            id = 2,
            parentId = 3,
            text = null,
            clickable = false,
            depth = 3
        )

        val second = node(
            id = 3,
            parentId = 4,
            text = null,
            clickable = false,
            depth = 2
        )

        val third = node(
            id = 4,
            text = null,
            clickable = true,
            bounds = ScreenBounds(880, 60, 1060, 170),
            depth = 1
        )

        val candidate = requireHit(
            evaluate(
                nodes = listOf(child, first, second, third)
            )
        )

        assertEquals(
            SkipActionType.ANCESTOR_CLICK,
            candidate.actionType
        )

        assertEquals(4, candidate.clickTargetNodeId)
    }

    @Test
    fun clickableAncestor_atFourthLevelFallsBackToGesture() {
        val nodes = listOf(
            node(
                id = 1,
                parentId = 2,
                clickable = false,
                depth = 5
            ),
            node(
                id = 2,
                parentId = 3,
                text = null,
                clickable = false,
                depth = 4
            ),
            node(
                id = 3,
                parentId = 4,
                text = null,
                clickable = false,
                depth = 3
            ),
            node(
                id = 4,
                parentId = 5,
                text = null,
                clickable = false,
                depth = 2
            ),
            node(
                id = 5,
                text = null,
                clickable = true,
                depth = 1
            )
        )

        val candidate = requireHit(
            evaluate(nodes = nodes)
        )

        assertEquals(
            SkipActionType.GESTURE_TAP,
            candidate.actionType
        )

        assertEquals(1, candidate.clickTargetNodeId)
    }

    @Test
    fun oversizedClickableAncestor_fallsBackToOriginalGestureCenter() {
        val child = node(
            id = 1,
            parentId = 2,
            clickable = false,
            bounds = ScreenBounds(950, 80, 990, 120),
            depth = 2
        )

        val fullScreenParent = node(
            id = 2,
            text = null,
            bounds = ScreenBounds(0, 0, 1080, 2400),
            clickable = true,
            depth = 1
        )

        val candidate = requireHit(
            evaluate(
                nodes = listOf(child, fullScreenParent)
            )
        )

        assertEquals(
            SkipActionType.GESTURE_TAP,
            candidate.actionType
        )

        assertEquals(1, candidate.clickTargetNodeId)
        assertEquals(970, candidate.tapX)
        assertEquals(100, candidate.tapY)
    }

    @Test
    fun ancestorAreaMultiplier_rejectsLargeAdvertisingContainer() {
        val child = node(
            id = 1,
            parentId = 2,
            clickable = false,
            bounds = ScreenBounds(900, 100, 920, 120),
            depth = 2
        )

        val parent = node(
            id = 2,
            text = null,
            bounds = ScreenBounds(800, 50, 1000, 200),
            clickable = true,
            depth = 1
        )

        val candidate = requireHit(
            evaluate(
                nodes = listOf(child, parent)
            )
        )

        assertEquals(
            SkipActionType.GESTURE_TAP,
            candidate.actionType
        )
    }

    @Test
    fun ancestorNotContainingChild_isNotUsedForSemanticClick() {
        val child = node(
            id = 1,
            parentId = 2,
            clickable = false,
            depth = 2
        )

        val unrelatedParent = node(
            id = 2,
            text = null,
            bounds = ScreenBounds(100, 100, 250, 180),
            clickable = true,
            depth = 1
        )

        val candidate = requireHit(
            evaluate(
                nodes = listOf(child, unrelatedParent)
            )
        )

        assertEquals(
            SkipActionType.GESTURE_TAP,
            candidate.actionType
        )
    }

    @Test
    fun protectedAncestor_vetoesOriginalNodeAndGestureFallback() {
        val child = node(
            id = 1,
            parentId = 2,
            clickable = false,
            depth = 2
        )

        val parent = node(
            id = 2,
            text = "跳过登录",
            bounds = ScreenBounds(880, 60, 1060, 170),
            clickable = true,
            depth = 1
        )

        assertGuarded(
            evaluate(
                nodes = listOf(child, parent)
            )
        )
    }

    @Test
    fun cyclicAncestorReferences_areGuardedWithoutInfiniteTraversal() {
        val first = node(
            id = 1,
            parentId = 2,
            clickable = false
        )

        val second = node(
            id = 2,
            parentId = 1,
            text = null,
            clickable = false
        )

        assertGuarded(
            evaluate(
                nodes = listOf(first, second)
            )
        )
    }

    @Test
    fun missingAncestorSnapshot_usesGestureFallback() {
        val candidate = requireHit(
            evaluate(
                nodes = listOf(
                    node(
                        parentId = 999,
                        clickable = false
                    )
                )
            )
        )

        assertEquals(
            SkipActionType.GESTURE_TAP,
            candidate.actionType
        )
    }

    @Test
    fun crossWindowAncestorReference_isGuarded() {
        val child = node(
            id = 1,
            parentId = 2,
            layer = 5,
            clickable = false
        )

        val parent = node(
            id = 2,
            text = null,
            layer = 2,
            clickable = true
        )

        assertGuarded(
            evaluate(
                nodes = listOf(child, parent)
            )
        )
    }

    @Test
    fun nonClickableVisibleNodeWithoutParent_usesGestureCenter() {
        val candidate = requireHit(
            evaluate(
                nodes = listOf(
                    node(
                        clickable = false,
                        visible = true
                    )
                )
            )
        )

        assertEquals(
            SkipActionType.GESTURE_TAP,
            candidate.actionType
        )

        assertEquals(defaultBounds.centerX, candidate.tapX)
        assertEquals(defaultBounds.centerY, candidate.tapY)
        assertEquals(candidate.node.nodeId, candidate.clickTargetNodeId)
    }

    @Test
    fun invisibleNonClickableNode_neverDegradesToGestureTap() {
        assertGuarded(
            evaluate(
                nodes = listOf(
                    node(
                        clickable = false,
                        visible = false
                    )
                )
            )
        )
    }

    @Test
    fun invisibleNodeWithSafeClickableAncestor_stillAllowsAncestorClick() {
        val parent = node(
            id = 2,
            text = null,
            bounds = ScreenBounds(890, 70, 1050, 160),
            clickable = true,
            visible = false,
            depth = 1
        )
        val child = node(
            id = 1,
            parentId = 2,
            clickable = false,
            visible = false,
            depth = 2
        )

        val candidate = requireHit(
            evaluate(nodes = listOf(parent, child))
        )

        assertEquals(SkipActionType.ANCESTOR_CLICK, candidate.actionType)
        assertEquals(2, candidate.clickTargetNodeId)
    }

    @Test
    fun ancestorClick_rejectsContainerWrappingAdRedirectSibling() {
        val parent = node(
            id = 10,
            text = null,
            bounds = ScreenBounds(860, 60, 1060, 200),
            clickable = true,
            depth = 1,
            className = "android.widget.FrameLayout"
        )
        val skipChild = node(
            id = 11,
            parentId = 10,
            text = "跳过 3s",
            bounds = ScreenBounds(900, 80, 1040, 130),
            clickable = false,
            visible = true,
            depth = 2
        )
        val adRedirectSibling = node(
            id = 12,
            parentId = 10,
            text = "点击查看详情",
            bounds = ScreenBounds(880, 140, 1040, 190),
            clickable = false,
            visible = true,
            depth = 2
        )

        val decision = evaluate(
            nodes = listOf(parent, skipChild, adRedirectSibling)
        )

        // 绝不选择父容器执行 ANCESTOR_CLICK（避免反点进广告跳转热区）
        if (decision is SkipDecision.Hit) {
            assertFalse(decision.candidate.actionType == SkipActionType.ANCESTOR_CLICK)
        }

        // 若包含「摇一摇」子孙节点且跳过子节点不可见，直接拦截
        val shakeWrapper = node(
            id = 20,
            parentId = 10,
            text = null,
            bounds = ScreenBounds(880, 140, 1040, 190),
            clickable = false,
            depth = 2
        )
        val shakeText = node(
            id = 21,
            parentId = 20,
            text = "摇一摇",
            bounds = ScreenBounds(880, 140, 1040, 190),
            clickable = false,
            depth = 3
        )
        val invisibleSkipChild = skipChild.copy(isVisibleToUser = false)
        assertGuarded(
            evaluate(nodes = listOf(parent, invisibleSkipChild, shakeWrapper, shakeText))
        )
    }

    @Test
    fun ancestorAreaMultiplier_rejectsOver4xParentAndOver3PercentScreenArea() {
        val child = node(
            id = 1,
            parentId = 2,
            clickable = false,
            visible = true,
            bounds = ScreenBounds(900, 100, 950, 140),
            depth = 2
        )
        // 50x40 = 2000; parent = 100x100 = 10000 (5x > 4x)
        val parentOver4x = node(
            id = 2,
            text = null,
            bounds = ScreenBounds(880, 80, 980, 180),
            clickable = true,
            depth = 1
        )

        val candidate = requireHit(
            evaluate(nodes = listOf(child, parentOver4x))
        )
        assertEquals(SkipActionType.GESTURE_TAP, candidate.actionType)
    }

    @Test
    fun mixedSkipAndRedirectLabels_areBlockedByProtectedTargetPhrases() {
        listOf(
            "跳过摇一摇",
            "扭动跳过",
            "跳过 查看详情",
            "跳过 点击下载",
            "跳过 立即体验",
            "跳过 打开应用",
            "点击跳转"
        ).forEach { mixedLabel ->
            assertNotHit(
                evaluate(
                    nodes = listOf(
                        node(
                            viewId = "$packageName:id/skip_btn",
                            text = mixedLabel
                        )
                    )
                )
            )
        }
    }

    @Test
    fun splashViewId_outranksCornerTextAndPopupViewId() {
        val splashView = node(
            id = 1,
            viewId = "skip_btn",
            text = null,
            bounds = ScreenBounds(450, 1000, 600, 1070),
            clickable = false,
            visible = true,
            layer = 0
        )

        val cornerText = node(
            id = 2,
            text = "跳过广告",
            layer = 100
        )

        val popupView = node(
            id = 3,
            text = null,
            viewId = "popup_ad_close",
            layer = 200
        )

        val candidate = requireHit(
            evaluate(
                nodes = listOf(
                    popupView,
                    cornerText,
                    splashView
                ),
                policy = defaultPolicy.copy(
                    skipPopupAds = true
                )
            )
        )

        assertEquals(1, candidate.node.nodeId)
        assertTrue(candidate.score >= 3000)
    }

    @Test
    fun splashText_outranksPopupRulesEvenWithExtremePriority() {
        val popupRule = SkipRuleSpec(
            id = "test.popup.extreme_priority",
            type = RuleType.POPUP_AD_VIEW_ID,
            pattern = "extreme_popup_close",
            priority = Int.MAX_VALUE
        )

        val splashText = node(
            id = 1,
            text = "跳过",
            bounds = ScreenBounds(450, 1000, 600, 1070),
            clickable = false,
            visible = true,
            layer = 0
        )

        val popup = node(
            id = 2,
            text = null,
            viewId = "extreme_popup_close",
            layer = Int.MAX_VALUE
        )

        val candidate = requireHit(
            evaluate(
                nodes = listOf(popup, splashText),
                policy = defaultPolicy.copy(
                    skipPopupAds = true
                ),
                rules = defaultRules + popupRule
            )
        )

        assertEquals(1, candidate.node.nodeId)
    }

    @Test
    fun cornerWeight_prefersFourScreenCornersOverCenter() {
        val corners = listOf(
            ScreenBounds(30, 60, 150, 120),
            ScreenBounds(900, 60, 1020, 120),
            ScreenBounds(30, 2250, 150, 2310),
            ScreenBounds(900, 2250, 1020, 2310)
        )

        corners.forEach { corner ->
            val centered = node(
                id = 1,
                bounds = ScreenBounds(480, 1100, 600, 1160)
            )

            val cornerNode = node(
                id = 2,
                bounds = corner
            )

            val candidate = requireHit(
                evaluate(
                    nodes = listOf(centered, cornerNode)
                )
            )

            assertEquals(2, candidate.node.nodeId)
        }
    }

    @Test
    fun visibleNode_receivesBonusWithoutDiscardingInvisibleNodes() {
        val visible = node(
            id = 2,
            visible = true
        )

        val invisible = node(
            id = 1,
            visible = false
        )

        val candidate = requireHit(
            evaluate(
                nodes = listOf(invisible, visible)
            )
        )

        assertEquals(2, candidate.node.nodeId)
    }

    @Test
    fun higherWindowLayer_winsForOtherwiseEquivalentCandidates() {
        val lower = node(
            id = 1,
            layer = 1
        )

        val upper = node(
            id = 2,
            layer = 10
        )

        val candidate = requireHit(
            evaluate(
                nodes = listOf(lower, upper)
            )
        )

        assertEquals(2, candidate.node.nodeId)
    }

    @Test
    fun equalCandidates_haveStableResultIndependentOfTraversalOrder() {
        val first = node(id = 1)
        val second = node(id = 2)

        val forward = requireHit(
            evaluate(
                nodes = listOf(first, second)
            )
        )

        val reverse = requireHit(
            evaluate(
                nodes = listOf(second, first)
            )
        )

        assertEquals(1, forward.node.nodeId)
        assertEquals(forward, reverse)
    }

    @Test
    fun popupViewIds_requireExplicitPopupPolicy() {
        val popupViewIds = listOf(
            "close_ad",
            "ad_close",
            "iv_ad_close",
            "popup_ad_close",
            "dialog_ad_close",
            "ad_dialog_close"
        )

        popupViewIds.forEach { viewId ->
            val popup = node(
                viewId = "$packageName:id/$viewId",
                text = null
            )

            assertNotHit(
                evaluate(
                    nodes = listOf(popup),
                    policy = defaultPolicy,
                    inSplashWindow = true
                )
            )

            assertGuarded(
                evaluate(
                    nodes = listOf(popup),
                    policy = defaultPolicy,
                    inSplashWindow = false
                )
            )

            val candidate = requireHit(
                evaluate(
                    nodes = listOf(popup),
                    policy = defaultPolicy.copy(
                        skipPopupAds = true
                    ),
                    inSplashWindow = false
                )
            )

            assertEquals(
                "builtin.popup.view_id.$viewId",
                candidate.matchedRuleId
            )
        }
    }

    @Test
    fun popupCloseTexts_onlyMatchExplicitAdvertisementLabelsOutsideSplash() {
        val popupPolicy = defaultPolicy.copy(
            skipPopupAds = true
        )

        val labels = listOf(
            "关闭广告",
            "关闭此广告",
            "关闭当前广告",
            "Close Ad"
        )

        labels.forEach { label ->
            val candidate = requireHit(
                evaluate(
                    nodes = listOf(node(text = label)),
                    policy = popupPolicy,
                    inSplashWindow = false
                )
            )

            assertTrue(
                candidate.matchedRuleId.startsWith(
                    "builtin.popup.text."
                )
            )
        }

        listOf(
            "关闭",
            "取消",
            "确定",
            "×",
            "X",
            "跳过",
            "Skip"
        ).forEach { label ->
            assertNotHit(
                evaluate(
                    nodes = listOf(node(text = label)),
                    policy = popupPolicy,
                    inSplashWindow = false
                )
            )
        }
    }

    @Test
    fun closeAdText_canMatchSplashRuleWithoutPopupPolicy() {
        val candidate = requireHit(
            evaluate(
                nodes = listOf(
                    node(text = "关闭广告")
                ),
                policy = defaultPolicy,
                inSplashWindow = true
            )
        )

        assertEquals(
            "builtin.splash.text.close_ad",
            candidate.matchedRuleId
        )
    }

    @Test
    fun popupPolicy_doesNotEnableSplashRulesOutsideSplashWindow() {
        val popupPolicy = defaultPolicy.copy(
            skipPopupAds = true
        )

        assertNotHit(
            evaluate(
                nodes = listOf(
                    node(
                        viewId = "tt_splash_skip_btn",
                        text = "跳过"
                    )
                ),
                policy = popupPolicy,
                inSplashWindow = false
            )
        )
    }

    @Test
    fun disabledPolicyAndMismatchedPackage_areGuarded() {
        assertGuarded(
            evaluate(
                nodes = listOf(node()),
                policy = defaultPolicy.copy(
                    enabled = false
                )
            )
        )

        assertGuarded(
            evaluate(
                nodes = listOf(node()),
                policy = defaultPolicy.copy(
                    packageName = "com.example.other"
                )
            )
        )
    }

    @Test
    fun excludedApplication_cannotBeEnabledByPolicy() {
        val excludedPackage = "com.android.systemui"

        val decision = engine.evaluate(
            input = input(
                nodes = listOf(node()),
                targetPackageName = excludedPackage
            ),
            policy = AppSkipPolicy(
                packageName = excludedPackage,
                enabled = true,
                skipPopupAds = true
            ),
            rules = defaultRules
        )

        assertGuarded(decision)
    }

    @Test
    fun expiredOrDisabledSplashWindow_isGuarded() {
        assertGuarded(
            evaluate(
                nodes = listOf(node()),
                inSplashWindow = false
            )
        )

        assertGuarded(
            evaluate(
                nodes = listOf(node()),
                policy = defaultPolicy.copy(
                    splashWindowMs = 0L
                )
            )
        )

        assertGuarded(
            evaluate(
                nodes = listOf(node()),
                policy = defaultPolicy.copy(
                    splashWindowMs = -1L
                )
            )
        )
    }

    @Test
    fun customKeywordsAndViewIds_areScopedToApplicationAndSplashWindow() {
        val customPolicy = defaultPolicy.copy(
            customKeywords = listOf(
                "略过",
                "略过",
                "  略过  "
            ),
            customViewIds = listOf(
                "custom_ad_dismiss"
            )
        )

        val keywordCandidate = requireHit(
            evaluate(
                nodes = listOf(node(text = "略过")),
                policy = customPolicy,
                rules = emptyList()
            )
        )

        assertTrue(
            keywordCandidate.matchedRuleId.startsWith(
                "custom.splash.text."
            )
        )

        val viewIdCandidate = requireHit(
            evaluate(
                nodes = listOf(
                    node(
                        text = null,
                        viewId = "$packageName:id/custom_ad_dismiss"
                    )
                ),
                policy = customPolicy,
                rules = emptyList()
            )
        )

        assertTrue(
            viewIdCandidate.matchedRuleId.startsWith(
                "custom.splash.view_id."
            )
        )

        assertNotHit(
            evaluate(
                nodes = listOf(node(text = "略过")),
                policy = customPolicy.copy(
                    skipPopupAds = true
                ),
                rules = emptyList(),
                inSplashWindow = false
            )
        )
    }

    @Test
    fun customKeyword_isLiteralInsteadOfArbitraryRegex() {
        val policy = defaultPolicy.copy(
            customKeywords = listOf(
                ".*",
                "regex:.*"
            )
        )

        assertNotHit(
            evaluate(
                nodes = listOf(node(text = "普通业务按钮")),
                policy = policy,
                rules = emptyList()
            )
        )

        assertNotHit(
            evaluate(
                nodes = listOf(node(text = "regex:.*")),
                policy = policy,
                rules = emptyList()
            )
        )
    }

    @Test
    fun customViewId_fullResourceNameDoesNotMatchDifferentPackage() {
        val customPolicy = defaultPolicy.copy(
            customViewIds = listOf(
                "$packageName:id/custom_skip"
            )
        )

        requireHit(
            evaluate(
                nodes = listOf(
                    node(
                        text = null,
                        viewId = "$packageName:id/custom_skip"
                    )
                ),
                policy = customPolicy,
                rules = emptyList()
            )
        )

        assertNotHit(
            evaluate(
                nodes = listOf(
                    node(
                        text = null,
                        viewId = "com.other.app:id/custom_skip"
                    )
                ),
                policy = customPolicy,
                rules = emptyList()
            )
        )
    }

    @Test
    fun disabledAndForeignScopedRules_areIgnored() {
        val disabledRule = SkipRuleSpec(
            id = "test.disabled",
            type = RuleType.SPLASH_TEXT,
            pattern = "略过",
            enabled = false
        )

        val foreignRule = SkipRuleSpec(
            id = "test.foreign",
            type = RuleType.SPLASH_TEXT,
            pattern = "略过",
            packageScope = "com.other.app"
        )

        assertNotHit(
            evaluate(
                nodes = listOf(node(text = "略过")),
                rules = listOf(disabledRule, foreignRule)
            )
        )

        val localRule = foreignRule.copy(
            id = "test.local",
            packageScope = packageName
        )

        val candidate = requireHit(
            evaluate(
                nodes = listOf(node(text = "略过")),
                rules = listOf(localRule)
            )
        )

        assertEquals("test.local", candidate.matchedRuleId)
    }

    @Test
    fun customBlocklist_vetoesCustomAndBuiltInRules() {
        val blockRule = SkipRuleSpec(
            id = "test.blocklist",
            type = RuleType.BLOCKLIST_PHRASE,
            pattern = "略过",
            packageScope = packageName,
            isBuiltIn = false
        )

        val customPolicy = defaultPolicy.copy(
            customKeywords = listOf("略过")
        )

        assertGuarded(
            evaluate(
                nodes = listOf(
                    node(
                        text = "略过",
                        viewId = "skip_btn"
                    )
                ),
                policy = customPolicy,
                rules = defaultRules + blockRule
            )
        )
    }

    @Test
    fun invalidRegexRule_doesNotCrashOrMatch() {
        val malformed = SkipRuleSpec(
            id = "test.invalid_regex",
            type = RuleType.SPLASH_TEXT,
            pattern = "regex:[",
            isBuiltIn = false
        )

        val decision = evaluate(
            nodes = listOf(node(text = "跳过")),
            rules = listOf(malformed)
        )

        assertTrue(decision is SkipDecision.NoMatch)
    }

    @Test
    fun emptyNodesAndEmptyRules_returnNoMatch() {
        val emptyNodes = evaluate(
            nodes = emptyList()
        )

        val emptyRules = evaluate(
            nodes = listOf(node()),
            rules = emptyList()
        )

        assertTrue(emptyNodes is SkipDecision.NoMatch)
        assertTrue(emptyRules is SkipDecision.NoMatch)
    }

    @Test
    fun duplicateNodeIds_areGuarded() {
        val decision = evaluate(
            nodes = listOf(
                node(id = 1),
                node(
                    id = 1,
                    text = null,
                    viewId = "skip_btn"
                )
            )
        )

        assertGuarded(decision)
    }

    @Test
    fun invalidCandidate_doesNotSuppressAnotherSafeCandidate() {
        val unsafe = node(
            id = 1,
            viewId = "tt_splash_skip_btn",
            text = "立即支付"
        )

        val safe = node(
            id = 2,
            text = "跳过"
        )

        val candidate = requireHit(
            evaluate(
                nodes = listOf(unsafe, safe)
            )
        )

        assertEquals(2, candidate.node.nodeId)
    }

    @Test
    fun negativeMonotonicTime_isGuarded() {
        val decision = engine.evaluate(
            input = input(
                nodes = listOf(node()),
                nowMs = -1L
            ),
            policy = defaultPolicy,
            rules = defaultRules
        )

        assertGuarded(decision)
    }

    @Test
    fun screenBounds_handlesIntegerOverflowAndInvalidGeometry() {
        val extreme = ScreenBounds(
            left = Int.MIN_VALUE,
            top = Int.MIN_VALUE,
            right = Int.MAX_VALUE,
            bottom = Int.MAX_VALUE
        )

        assertEquals(Int.MAX_VALUE, extreme.width)
        assertEquals(Int.MAX_VALUE, extreme.height)

        assertEquals(
            Int.MAX_VALUE.toLong() * Int.MAX_VALUE.toLong(),
            extreme.area
        )

        assertFalse(
            extreme.isValidIn(
                screenW = Int.MAX_VALUE,
                screenH = Int.MAX_VALUE
            )
        )

        val reversed = ScreenBounds(
            left = 100,
            top = 100,
            right = 20,
            bottom = 20
        )

        assertEquals(0, reversed.width)
        assertEquals(0, reversed.height)
        assertEquals(0L, reversed.area)
    }

    @Test
    fun candidate_keepsOriginalNodeAndShortMatchedLabel() {
        val original = node(
            id = 100,
            text = null,
            viewId = "$packageName:id/tt_splash_skip_btn"
        )

        val candidate = requireHit(
            evaluate(
                nodes = listOf(original)
            )
        )

        assertEquals(original, candidate.node)
        assertNotNull(candidate.matchedRuleId)
        assertTrue(candidate.matchedLabel.length <= 14)
        assertTrue(candidate.matchedLabel.isNotBlank())
    }
}
