package com.adskipper.app.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 应用内弹窗广告消杀引擎与冷却追踪器纯 JVM 单元测试。
 */
class PopupAdExterminatorEngineTest {

    private val engine = PopupAdExterminatorEngine()
    private val defaultRules = DefaultSkipRules.builtInRules
    private val packageName = "com.example.shopapp"

    private val defaultPolicy = AppSkipPolicy(
        packageName = packageName,
        enabled = true,
        allowPopupExterminate = true
    )

    private fun node(
        id: Int,
        parentId: Int? = null,
        viewId: String? = null,
        text: String? = null,
        description: String? = null,
        bounds: ScreenBounds = ScreenBounds(880, 320, 960, 400),
        clickable: Boolean = true,
        enabled: Boolean = true,
        visible: Boolean = true,
        layer: Int = 1,
        depth: Int = 2,
        className: String? = "android.widget.ImageView"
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

    private fun scanInput(
        nodes: List<UiNodeSnapshot>,
        mode: PopupExterminateMode = PopupExterminateMode.STANDARD,
        activityName: String? = "com.example.shopapp.MainActivity",
        isOverlayWindowPresent: Boolean = false,
        screenWidth: Int = 1080,
        screenHeight: Int = 2400,
        nowMs: Long = 5000L
    ): PopupScanInput {
        return PopupScanInput(
            packageName = packageName,
            activityClassName = activityName,
            screenWidth = screenWidth,
            screenHeight = screenHeight,
            nowMs = nowMs,
            nodes = nodes,
            mode = mode,
            isOverlayWindowPresent = isOverlayWindowPresent
        )
    }

    private fun requireHit(decision: PopupExterminateDecision): PopupExterminateHit {
        assertTrue(
            "预期命中弹窗消杀，实际决策为：$decision",
            decision is PopupExterminateDecision.Hit
        )
        return (decision as PopupExterminateDecision.Hit).hit
    }

    private fun requireBlocked(decision: PopupExterminateDecision): PopupExterminateDecision.BlockedBySafety {
        assertTrue(
            "预期被安全守卫拦截，实际决策为：$decision",
            decision is PopupExterminateDecision.BlockedBySafety
        )
        return decision as PopupExterminateDecision.BlockedBySafety
    }

    @Test
    fun offMode_returnsNoMatchEvenWithHardAdViewId() {
        val nodes = listOf(
            node(
                id = 1,
                viewId = "$packageName:id/tt_insert_dislike_icon_img"
            )
        )

        val decision = engine.evaluate(
            input = scanInput(nodes = nodes, mode = PopupExterminateMode.OFF),
            policy = defaultPolicy,
            rules = defaultRules
        )

        assertTrue(decision is PopupExterminateDecision.NoMatch)
    }

    @Test
    fun allowPopupExterminateFalse_returnsNoMatch() {
        val nodes = listOf(
            node(
                id = 1,
                viewId = "$packageName:id/ksad_interstitial_close"
            )
        )

        val decision = engine.evaluate(
            input = scanInput(nodes = nodes, mode = PopupExterminateMode.STANDARD),
            policy = defaultPolicy.copy(allowPopupExterminate = false),
            rules = defaultRules
        )

        assertTrue(decision is PopupExterminateDecision.NoMatch)
    }

    @Test
    fun channelA_pangleInsertDislikeViewId_hitsDirectlyWithHighScore() {
        val nodes = listOf(
            node(
                id = 10,
                viewId = "$packageName:id/tt_insert_dislike_icon_img"
            )
        )

        val hit = requireHit(
            engine.evaluate(
                input = scanInput(nodes = nodes),
                policy = defaultPolicy,
                rules = defaultRules
            )
        )

        assertEquals(PopupAdExterminatorEngine.CHANNEL_A_AD_VIEW_ID, hit.matchChannel)
        assertEquals("builtin.popup.view_id.tt_insert_dislike_icon_img", hit.candidate.matchedRuleId)
        assertTrue(hit.candidate.score >= 1000)
        assertEquals(10, hit.candidate.clickTargetNodeId)
    }

    @Test
    fun channelA_kuaishouInterstitialCloseViewId_hitsDirectly() {
        val nodes = listOf(
            node(
                id = 11,
                viewId = "$packageName:id/ksad_interstitial_close"
            )
        )

        val hit = requireHit(
            engine.evaluate(
                input = scanInput(nodes = nodes),
                policy = defaultPolicy,
                rules = defaultRules
            )
        )

        assertEquals(PopupAdExterminatorEngine.CHANNEL_A_AD_VIEW_ID, hit.matchChannel)
        assertEquals("builtin.popup.view_id.ksad_interstitial_close", hit.candidate.matchedRuleId)
        assertTrue(hit.candidate.score >= 1000)
    }

    @Test
    fun channelA_explicitPopupCloseTexts_hitDirectly() {
        listOf("关闭广告", "跳过此广告", "屏蔽广告", "不看此广告", "残忍离开").forEach { label ->
            val nodes = listOf(
                node(
                    id = 20,
                    text = label,
                    bounds = ScreenBounds(780, 260, 1000, 340),
                    className = "android.widget.TextView"
                )
            )
            val hit = requireHit(
                engine.evaluate(
                    input = scanInput(nodes = nodes),
                    policy = defaultPolicy,
                    rules = defaultRules
                )
            )
            assertEquals(PopupAdExterminatorEngine.CHANNEL_A_AD_TEXT, hit.matchChannel)
            assertTrue(hit.candidate.score >= 1000)
        }
    }

    @Test
    fun channelB1_redPacketContextWithLaterText_hitsIn820To920Range() {
        val nodes = listOf(
            node(
                id = 1,
                text = "恭喜获得新人红包，立即领取88元",
                bounds = ScreenBounds(120, 600, 960, 1200),
                clickable = false,
                layer = 2,
                className = "android.widget.TextView"
            ),
            node(
                id = 2,
                text = "以后再说",
                bounds = ScreenBounds(420, 1320, 660, 1410),
                clickable = true,
                layer = 2,
                className = "android.widget.TextView"
            )
        )

        val hit = requireHit(
            engine.evaluate(
                input = scanInput(nodes = nodes, isOverlayWindowPresent = true),
                policy = defaultPolicy,
                rules = defaultRules
            )
        )

        assertEquals(PopupAdExterminatorEngine.CHANNEL_B1_SEMANTIC_CLOSE, hit.matchChannel)
        assertTrue(hit.candidate.score in 820..920)
        assertEquals(2, hit.candidate.clickTargetNodeId)
        assertTrue(hit.contextEvidence.contains("领红包") || hit.contextEvidence.contains("立即领取"))
    }

    @Test
    fun channelB1_couponContextWithMultiplySymbol_hits() {
        val nodes = listOf(
            node(
                id = 1,
                text = "限时优惠券专享福利",
                bounds = ScreenBounds(140, 500, 940, 1300),
                clickable = false,
                layer = 2,
                className = "android.widget.TextView"
            ),
            node(
                id = 2,
                text = "×",
                bounds = ScreenBounds(490, 1460, 590, 1560),
                clickable = true,
                layer = 2,
                className = "android.widget.TextView"
            )
        )

        val hit = requireHit(
            engine.evaluate(
                input = scanInput(nodes = nodes, isOverlayWindowPresent = true),
                policy = defaultPolicy,
                rules = defaultRules
            )
        )

        assertEquals(PopupAdExterminatorEngine.CHANNEL_B1_SEMANTIC_CLOSE, hit.matchChannel)
        assertTrue(hit.candidate.score in 820..920)
    }

    @Test
    fun channelB2_genericIvClose_hitsWithAdContext_andNeverHitsNormalPageWithoutContext() {
        val closeButton = node(
            id = 2,
            viewId = "$packageName:id/iv_close",
            bounds = ScreenBounds(880, 340, 960, 420),
            layer = 1
        )
        val normalHeader = node(
            id = 1,
            text = "我的订单列表",
            bounds = ScreenBounds(100, 120, 600, 200),
            clickable = false,
            layer = 1,
            className = "android.widget.TextView"
        )

        val normalDecision = engine.evaluate(
            input = scanInput(nodes = listOf(normalHeader, closeButton)),
            policy = defaultPolicy,
            rules = defaultRules
        )
        assertTrue(normalDecision is PopupExterminateDecision.NoMatch)

        val adBanner = node(
            id = 1,
            text = "限时特惠 会员专享",
            bounds = ScreenBounds(150, 500, 930, 1200),
            clickable = false,
            layer = 2,
            className = "android.widget.TextView"
        )
        val overlayCloseButton = closeButton.copy(windowLayer = 2)
        val hit = requireHit(
            engine.evaluate(
                input = scanInput(
                    nodes = listOf(adBanner, overlayCloseButton),
                    isOverlayWindowPresent = true
                ),
                policy = defaultPolicy,
                rules = defaultRules
            )
        )
        assertEquals(PopupAdExterminatorEngine.CHANNEL_B2_GENERIC_CLOSE_ID, hit.matchChannel)
        assertTrue(hit.candidate.score in 820..920)
    }

    @Test
    fun searchClearButtons_areNeverMisclickedEvenWhenAdContextExists() {
        val nodes = listOf(
            node(
                id = 1,
                text = "优惠券大放送",
                bounds = ScreenBounds(120, 500, 960, 900),
                clickable = false,
                className = "android.widget.TextView"
            ),
            node(
                id = 2,
                viewId = "$packageName:id/clear_search",
                description = "×",
                bounds = ScreenBounds(900, 140, 970, 210),
                clickable = true
            ),
            node(
                id = 3,
                viewId = "$packageName:id/search_close",
                bounds = ScreenBounds(900, 230, 970, 300),
                clickable = true
            ),
            node(
                id = 4,
                viewId = "$packageName:id/et_clear_text",
                bounds = ScreenBounds(900, 320, 970, 390),
                clickable = true
            )
        )

        val decision = engine.evaluate(
            input = scanInput(nodes = nodes),
            policy = defaultPolicy,
            rules = defaultRules
        )

        assertTrue(decision is PopupExterminateDecision.NoMatch)
    }

    @Test
    fun channelB3_abolished_bilibiliHomeAndVideoPageNoTextIconNeverTriggers() {
        // 1:1 复刻 B 站首页/视频页含推广文案与右上角无文案小图标的真机误触场景：必须绝不触发
        val bilibiliHomeNodes = listOf(
            node(
                id = 1,
                text = "商业推广 惊喜福利 立即领取",
                bounds = ScreenBounds(60, 420, 980, 760),
                clickable = false,
                layer = 0,
                className = "android.widget.TextView"
            ),
            node(
                id = 2,
                viewId = null,
                text = null,
                description = null,
                bounds = ScreenBounds(940, 260, 1020, 340),
                clickable = true,
                layer = 0,
                className = "android.widget.ImageView"
            ),
            node(
                id = 3,
                viewId = null,
                text = null,
                description = null,
                bounds = ScreenBounds(492, 1680, 588, 1776),
                clickable = true,
                layer = 0,
                className = "android.widget.ImageView"
            )
        )

        val homeDecision = engine.evaluate(
            input = scanInput(
                nodes = bilibiliHomeNodes,
                activityName = "tv.danmaku.bili.MainActivityV2",
                isOverlayWindowPresent = false
            ),
            policy = defaultPolicy,
            rules = defaultRules
        )
        assertTrue(homeDecision is PopupExterminateDecision.NoMatch)

        // 即使在独立浮层中，无文案且无关闭 ID 的未知纯图标也绝不进行 B3 几何盲猜
        val overlayNoTextNodes = bilibiliHomeNodes.map { it.copy(windowLayer = 2) }
        val overlayDecision = engine.evaluate(
            input = scanInput(
                nodes = overlayNoTextNodes,
                activityName = "tv.danmaku.bili.videov2.VideoDetailsActivity",
                isOverlayWindowPresent = true
            ),
            policy = defaultPolicy,
            rules = defaultRules
        )
        assertTrue(overlayDecision is PopupExterminateDecision.NoMatch)
    }

    @Test
    fun channelB_singleWindowHomeFeed_neverTriggersWithCloseOrCancelText() {
        val nodes = listOf(
            node(
                id = 1,
                text = "新人专享 立即领取88元",
                bounds = ScreenBounds(120, 500, 960, 900),
                clickable = false,
                layer = 0,
                className = "android.widget.TextView"
            ),
            node(
                id = 2,
                text = "关闭",
                bounds = ScreenBounds(880, 320, 980, 400),
                clickable = true,
                layer = 0,
                className = "android.widget.TextView"
            ),
            node(
                id = 3,
                text = "取消",
                bounds = ScreenBounds(200, 1200, 420, 1300),
                clickable = true,
                layer = 0,
                className = "android.widget.TextView"
            ),
            node(
                id = 4,
                text = "以后再说",
                bounds = ScreenBounds(560, 1200, 820, 1300),
                clickable = true,
                layer = 0,
                className = "android.widget.TextView"
            )
        )

        val decision = engine.evaluate(
            input = scanInput(nodes = nodes, isOverlayWindowPresent = false),
            policy = defaultPolicy,
            rules = defaultRules
        )

        assertTrue(decision is PopupExterminateDecision.NoMatch)
    }

    @Test
    fun channelB3_bottomNavBarTabExclusion_blocksBlindMatchWhenNotOverlay() {
        val nodes = listOf(
            node(
                id = 1,
                text = "猜你喜欢 优惠券",
                bounds = ScreenBounds(60, 300, 980, 500),
                clickable = false,
                layer = 0,
                className = "android.widget.TextView"
            ),
            node(
                id = 2,
                text = null,
                bounds = ScreenBounds(490, 2080, 590, 2180),
                clickable = true,
                layer = 0
            ),
            node(
                id = 3,
                text = "首页",
                bounds = ScreenBounds(40, 2240, 200, 2360),
                clickable = true,
                layer = 0,
                className = "android.widget.TextView"
            ),
            node(
                id = 4,
                text = "我的",
                bounds = ScreenBounds(880, 2240, 1040, 2360),
                clickable = true,
                layer = 0,
                className = "android.widget.TextView"
            )
        )

        val decision = engine.evaluate(
            input = scanInput(nodes = nodes, isOverlayWindowPresent = false),
            policy = defaultPolicy,
            rules = defaultRules
        )

        assertTrue(decision is PopupExterminateDecision.NoMatch)
    }

    @Test
    fun standardMode_ignoresTeenModeAndNotificationPopups_whileAggressiveModeExterminatesThem() {
        val teenModeNodes = listOf(
            node(
                id = 1,
                text = "青少年模式功能提示",
                bounds = ScreenBounds(150, 700, 930, 1100),
                clickable = false,
                layer = 2,
                className = "android.widget.TextView"
            ),
            node(
                id = 2,
                text = "我知道了",
                bounds = ScreenBounds(320, 1260, 760, 1360),
                clickable = true,
                layer = 2,
                className = "android.widget.Button"
            )
        )

        val teenStandard = engine.evaluate(
            input = scanInput(
                nodes = teenModeNodes,
                mode = PopupExterminateMode.STANDARD,
                isOverlayWindowPresent = true
            ),
            policy = defaultPolicy,
            rules = defaultRules
        )
        assertTrue(teenStandard is PopupExterminateDecision.NoMatch)

        val teenAggressive = requireHit(
            engine.evaluate(
                input = scanInput(
                    nodes = teenModeNodes,
                    mode = PopupExterminateMode.AGGRESSIVE,
                    isOverlayWindowPresent = true
                ),
                policy = defaultPolicy,
                rules = defaultRules
            )
        )
        assertEquals(PopupAdExterminatorEngine.CHANNEL_B1_SEMANTIC_CLOSE, teenAggressive.matchChannel)
        assertEquals("我知道了", teenAggressive.candidate.matchedLabel)

        val notifyNodes = listOf(
            node(
                id = 10,
                text = "开启通知，不错过精彩优惠",
                bounds = ScreenBounds(150, 700, 930, 1100),
                clickable = false,
                layer = 2,
                className = "android.widget.TextView"
            ),
            node(
                id = 11,
                text = "暂不开启",
                bounds = ScreenBounds(220, 1260, 480, 1360),
                clickable = true,
                layer = 2,
                className = "android.widget.Button"
            )
        )

        val notifyStandard = engine.evaluate(
            input = scanInput(
                nodes = notifyNodes,
                mode = PopupExterminateMode.STANDARD,
                isOverlayWindowPresent = true
            ),
            policy = defaultPolicy,
            rules = defaultRules
        )
        assertTrue(notifyStandard is PopupExterminateDecision.NoMatch)

        val notifyAggressive = requireHit(
            engine.evaluate(
                input = scanInput(
                    nodes = notifyNodes,
                    mode = PopupExterminateMode.AGGRESSIVE,
                    isOverlayWindowPresent = true
                ),
                policy = defaultPolicy,
                rules = defaultRules
            )
        )
        assertEquals("暂不开启", notifyAggressive.candidate.matchedLabel)
    }

    @Test
    fun safetyGuard_blocksPaymentPasswordVerificationDeleteAndPrivacyDialogs() {
        val sensitivePrompts = listOf(
            "确认付款 ￥199.00",
            "请输入支付密码",
            "请输入短信验证码完成登录",
            "确认删除选中文件，删除后无法恢复",
            "请阅读并同意隐私政策与用户协议",
            "仅在使用中允许访问位置信息"
        )

        sensitivePrompts.forEach { sensitiveText ->
            val nodes = listOf(
                node(
                    id = 1,
                    text = sensitiveText,
                    bounds = ScreenBounds(120, 600, 960, 1100),
                    clickable = false,
                    layer = 2,
                    className = "android.widget.TextView"
                ),
                node(
                    id = 2,
                    viewId = "$packageName:id/tt_insert_dislike_icon_img",
                    text = "取消",
                    bounds = ScreenBounds(880, 320, 960, 400),
                    clickable = true,
                    layer = 2
                )
            )

            requireBlocked(
                engine.evaluate(
                    input = scanInput(
                        nodes = nodes,
                        mode = PopupExterminateMode.AGGRESSIVE,
                        isOverlayWindowPresent = true
                    ),
                    policy = defaultPolicy,
                    rules = defaultRules
                )
            )
        }
    }

    @Test
    fun safetyGuard_blocksSensitiveActivityClassName() {
        val nodes = listOf(
            node(
                id = 1,
                viewId = "$packageName:id/tt_insert_dislike_icon_img"
            )
        )

        requireBlocked(
            engine.evaluate(
                input = scanInput(
                    nodes = nodes,
                    activityName = "com.example.shopapp.CashierPaymentActivity"
                ),
                policy = defaultPolicy,
                rules = defaultRules
            )
        )
    }

    @Test
    fun clickableAncestorResolution_selectsParentContainerForNonClickableSemanticClose() {
        val parent = node(
            id = 10,
            parentId = null,
            bounds = ScreenBounds(440, 1680, 640, 1780),
            clickable = true,
            layer = 2,
            depth = 1,
            className = "android.widget.FrameLayout"
        )
        val childCloseLabel = node(
            id = 11,
            parentId = 10,
            text = "关闭",
            bounds = ScreenBounds(490, 1700, 590, 1760),
            clickable = false,
            layer = 2,
            depth = 2,
            className = "android.widget.TextView"
        )
        val contextNode = node(
            id = 12,
            text = "新人专享 拆红包",
            bounds = ScreenBounds(150, 600, 930, 1400),
            clickable = false,
            layer = 2,
            className = "android.widget.TextView"
        )

        val hit = requireHit(
            engine.evaluate(
                input = scanInput(
                    nodes = listOf(parent, childCloseLabel, contextNode),
                    isOverlayWindowPresent = true
                ),
                policy = defaultPolicy,
                rules = defaultRules
            )
        )

        assertEquals(PopupAdExterminatorEngine.CHANNEL_B1_SEMANTIC_CLOSE, hit.matchChannel)
        assertEquals(SkipActionType.ANCESTOR_CLICK, hit.candidate.actionType)
        assertEquals(10, hit.candidate.clickTargetNodeId)
    }

    @Test
    fun cooldownTracker_enforcesCooldownSessionCapAndSticky30sBackoff() {
        val tracker = PopupCooldownTracker()
        val sigA = "com.example.shopapp|MainActivity|standard:立即领取|10x15"
        val sigB = "com.example.shopapp|MainActivity|standard:领红包|18x4"
        val sigC = "com.example.shopapp|MainActivity|standard:超值优惠|10x10"

        // 1. 首次允许，记录后进入 4000ms 应用级冷却（即使签名变化也拒绝）
        assertTrue(tracker.canExterminate(packageName, sigA, nowMs = 1000L))
        tracker.recordAttempt(packageName, sigA, nowMs = 1000L)
        assertFalse(tracker.canExterminate(packageName, sigA, nowMs = 4999L))
        assertFalse(tracker.canExterminate(packageName, sigB, nowMs = 4999L))
        assertTrue(tracker.canExterminate(packageName, sigA, nowMs = 5000L))

        // 2. 6 秒内同一签名再次出现并尝试 -> 自动进入 30 秒静默退避
        tracker.recordAttempt(packageName, sigA, nowMs = 5000L)
        assertFalse(tracker.canExterminate(packageName, sigA, nowMs = 10_000L))
        assertFalse(tracker.canExterminate(packageName, sigA, nowMs = 34_999L))
        assertTrue(tracker.canExterminate(packageName, sigA, nowMs = 35_000L))

        // 3. 会话上限 3 次
        tracker.recordAttempt(packageName, sigB, nowMs = 35_000L)
        assertFalse(tracker.canExterminate(packageName, sigC, nowMs = 40_000L))

        // 4. resetForPackage 后恢复可用
        tracker.resetForPackage(packageName)
        assertTrue(tracker.canExterminate(packageName, sigA, nowMs = 40_000L))
    }

    @Test
    fun cooldownTracker_blocksDifferentSignaturesWithin4000msGlobalAppCooldown() {
        val tracker = PopupCooldownTracker()
        val sig1 = "tv.danmaku.bili|MainActivity|standard:商业推广|10x10"
        val sig2 = "tv.danmaku.bili|MainActivity|standard:商业推广|11x12"

        assertTrue(tracker.canExterminate("tv.danmaku.bili", sig1, nowMs = 10_000L))
        tracker.recordAttempt("tv.danmaku.bili", sig1, nowMs = 10_000L)

        // 4000ms 内坐标抖动换了不同签名也必须拦截
        assertFalse(tracker.canExterminate("tv.danmaku.bili", sig2, nowMs = 11_000L))
        assertFalse(tracker.canExterminate("tv.danmaku.bili", sig2, nowMs = 13_999L))
        // 4000ms 后放行
        assertTrue(tracker.canExterminate("tv.danmaku.bili", sig2, nowMs = 14_000L))
    }

    @Test
    fun channelA_customViewIdsContainingCloseOrAd_matchWithoutAdContext() {
        val customPolicy = defaultPolicy.copy(
            customViewIds = listOf("my_custom_ad_btn", "regular_action_btn")
        )

        val adHit = requireHit(
            engine.evaluate(
                input = scanInput(nodes = listOf(node(id = 1, viewId = "$packageName:id/my_custom_ad_btn"))),
                policy = customPolicy,
                rules = defaultRules
            )
        )
        assertEquals(PopupAdExterminatorEngine.CHANNEL_A_AD_VIEW_ID, adHit.matchChannel)

        val nonAdDecision = engine.evaluate(
            input = scanInput(nodes = listOf(node(id = 2, viewId = "$packageName:id/regular_action_btn"))),
            policy = customPolicy,
            rules = defaultRules
        )
        assertTrue(nonAdDecision is PopupExterminateDecision.NoMatch)
    }

    @Test
    fun overlayWindowFocus_picksOverlayCloseAndIgnoresBackgroundWindow() {
        val nodes = listOf(
            node(
                id = 1,
                text = "普通商品详情",
                bounds = ScreenBounds(80, 300, 960, 600),
                clickable = false,
                layer = 0,
                className = "android.widget.TextView"
            ),
            node(
                id = 2,
                viewId = "$packageName:id/iv_close",
                bounds = ScreenBounds(880, 200, 960, 280),
                clickable = true,
                layer = 0
            ),
            node(
                id = 3,
                text = "会员专享 立即开通",
                bounds = ScreenBounds(120, 600, 960, 1400),
                clickable = false,
                layer = 2,
                className = "android.widget.TextView"
            ),
            node(
                id = 4,
                text = "残忍拒绝",
                bounds = ScreenBounds(380, 1500, 700, 1600),
                clickable = true,
                layer = 2,
                className = "android.widget.TextView"
            )
        )

        val hit = requireHit(
            engine.evaluate(
                input = scanInput(nodes = nodes, isOverlayWindowPresent = true),
                policy = defaultPolicy,
                rules = defaultRules
            )
        )

        assertEquals(4, hit.candidate.clickTargetNodeId)
        assertEquals(PopupAdExterminatorEngine.CHANNEL_B1_SEMANTIC_CLOSE, hit.matchChannel)
    }

    @Test
    fun popupSignature_remainsStableUnderMinorJitter() {
        val firstNodes = listOf(
            node(id = 1, text = "立即领取优惠券", clickable = false, layer = 2, className = "android.widget.TextView"),
            node(id = 2, text = "关闭", bounds = ScreenBounds(880, 320, 960, 400), layer = 2)
        )
        val jitteredNodes = listOf(
            node(id = 1, text = "立即领取优惠券", clickable = false, layer = 2, className = "android.widget.TextView"),
            node(id = 2, text = "关闭", bounds = ScreenBounds(883, 322, 963, 402), layer = 2)
        )

        val hit1 = requireHit(
            engine.evaluate(
                input = scanInput(nodes = firstNodes, isOverlayWindowPresent = true),
                policy = defaultPolicy,
                rules = defaultRules
            )
        )
        val hit2 = requireHit(
            engine.evaluate(
                input = scanInput(nodes = jitteredNodes, isOverlayWindowPresent = true),
                policy = defaultPolicy,
                rules = defaultRules
            )
        )

        assertEquals(hit1.popupSignature, hit2.popupSignature)
    }

    @Test
    fun channelC1_dianpingHomeFloatingPendant_hitsFloatCloseDirectlyInStandardMode() {
        val dianpingPackage = "com.dianping.v1"
        val dianpingPolicy = AppSkipPolicy(
            packageName = dianpingPackage,
            enabled = true,
            allowPopupExterminate = true
        )

        val nodes = listOf(
            // 顶部搜索栏（绝不能误判或触发安全守卫）
            node(
                id = 1,
                viewId = "$dianpingPackage:id/search_bar_text",
                text = "搜索",
                bounds = ScreenBounds(120, 120, 980, 210),
                clickable = true,
                layer = 0,
                depth = 3,
                className = "android.widget.TextView"
            ),
            // 1:1 复刻大众点评真机抓包「天天抽」悬浮挂件父容器及两个子节点
            node(
                id = 10,
                parentId = null,
                viewId = null,
                bounds = ScreenBounds(1076, 2061, 1260, 2274),
                clickable = false,
                layer = 0,
                depth = 14,
                className = "android.widget.FrameLayout"
            ),
            node(
                id = 11,
                parentId = 10,
                viewId = "$dianpingPackage:id/float_close",
                text = "",
                description = "",
                bounds = ScreenBounds(1202, 2061, 1244, 2103),
                clickable = true,
                layer = 0,
                depth = 15,
                className = "android.widget.ImageView"
            ),
            node(
                id = 12,
                parentId = 10,
                viewId = "$dianpingPackage:id/float_image",
                text = "",
                description = "",
                bounds = ScreenBounds(1076, 2106, 1244, 2274),
                clickable = true,
                layer = 0,
                depth = 15,
                className = "android.widget.ImageView"
            ),
            // 底部「地图/打卡/消息/我的」Tab（消息/我的 绝不能误触发 BlockedBySafety）
            node(
                id = 20,
                text = "地图",
                bounds = ScreenBounds(40, 2600, 240, 2740),
                clickable = true,
                layer = 0,
                className = "android.widget.TextView"
            ),
            node(
                id = 21,
                text = "打卡",
                bounds = ScreenBounds(320, 2600, 520, 2740),
                clickable = true,
                layer = 0,
                className = "android.widget.TextView"
            ),
            node(
                id = 22,
                text = "消息",
                bounds = ScreenBounds(640, 2600, 840, 2740),
                clickable = true,
                layer = 0,
                className = "android.widget.TextView"
            ),
            node(
                id = 23,
                text = "我的",
                bounds = ScreenBounds(960, 2600, 1200, 2740),
                clickable = true,
                layer = 0,
                className = "android.widget.TextView"
            )
        )

        val input = PopupScanInput(
            packageName = dianpingPackage,
            activityClassName = "com.dianping.v1.NovaMainActivity",
            screenWidth = 1280,
            screenHeight = 2800,
            nowMs = 5000L,
            nodes = nodes,
            mode = PopupExterminateMode.STANDARD,
            isOverlayWindowPresent = false
        )

        val hit = requireHit(
            engine.evaluate(
                input = input,
                policy = dianpingPolicy,
                rules = defaultRules
            )
        )

        assertEquals(PopupAdExterminatorEngine.CHANNEL_C_FLOATING_PENDANT, hit.matchChannel)
        assertEquals(11, hit.candidate.clickTargetNodeId)
        assertEquals(SkipActionType.NODE_CLICK, hit.candidate.actionType)
        assertTrue(hit.candidate.score in 960..999)
        assertEquals(1223, hit.candidate.tapX)
        assertEquals(2082, hit.candidate.tapY)
    }

    @Test
    fun channelC2_genericUnknownFloatingPendantStructure_hitsIvCloseWithoutText() {
        val nodes = listOf(
            node(
                id = 100,
                parentId = null,
                viewId = null,
                bounds = ScreenBounds(860, 1650, 1060, 1920),
                clickable = false,
                layer = 0,
                depth = 8,
                className = "android.widget.FrameLayout"
            ),
            node(
                id = 101,
                parentId = 100,
                viewId = "$packageName:id/pendant_banner_img",
                text = null,
                description = null,
                bounds = ScreenBounds(860, 1700, 1050, 1920),
                clickable = true,
                layer = 0,
                depth = 9,
                className = "android.widget.ImageView"
            ),
            node(
                id = 102,
                parentId = 100,
                viewId = "$packageName:id/iv_close",
                text = null,
                description = null,
                bounds = ScreenBounds(1005, 1650, 1055, 1700),
                clickable = true,
                layer = 0,
                depth = 9,
                className = "android.widget.ImageView"
            )
        )

        val hit = requireHit(
            engine.evaluate(
                input = scanInput(nodes = nodes, mode = PopupExterminateMode.STANDARD),
                policy = defaultPolicy,
                rules = defaultRules
            )
        )

        assertEquals(PopupAdExterminatorEngine.CHANNEL_C_FLOATING_PENDANT, hit.matchChannel)
        assertEquals("popup.channel_c2.floating_structure", hit.candidate.matchedRuleId)
        assertEquals("悬浮挂件广告", hit.candidate.matchedLabel)
        assertEquals(102, hit.candidate.clickTargetNodeId)
        assertTrue(hit.candidate.score in 960..999)
    }

    @Test
    fun channelC_mediaMiniPlayers_pipVideoAndMusicFloatCloseAreNeverMisclicked() {
        listOf(
            "pip_float_close",
            "video_float_close",
            "music_float_close"
        ).forEach { mediaCloseId ->
            val nodes = listOf(
                node(
                    id = 200,
                    parentId = null,
                    bounds = ScreenBounds(760, 1600, 1060, 1900),
                    clickable = false,
                    layer = 0,
                    className = "android.widget.FrameLayout"
                ),
                node(
                    id = 201,
                    parentId = 200,
                    viewId = "$packageName:id/float_content_view",
                    bounds = ScreenBounds(760, 1640, 1060, 1900),
                    clickable = true,
                    layer = 0
                ),
                node(
                    id = 202,
                    parentId = 200,
                    viewId = "$packageName:id/$mediaCloseId",
                    bounds = ScreenBounds(1000, 1600, 1050, 1650),
                    clickable = true,
                    layer = 0
                )
            )

            val decision = engine.evaluate(
                input = scanInput(nodes = nodes, mode = PopupExterminateMode.AGGRESSIVE),
                policy = defaultPolicy,
                rules = defaultRules
            )

            assertTrue(
                "媒体/画中画关闭按钮 $mediaCloseId 不应误触发消杀，实际：$decision",
                decision is PopupExterminateDecision.NoMatch
            )
        }
    }

    @Test
    fun channelC_searchFloatClose_isNeverMisclicked() {
        val nodes = listOf(
            node(
                id = 300,
                parentId = null,
                bounds = ScreenBounds(760, 420, 1060, 520),
                clickable = false,
                layer = 0,
                className = "android.widget.FrameLayout"
            ),
            node(
                id = 301,
                parentId = 300,
                viewId = "$packageName:id/float_input_box",
                bounds = ScreenBounds(760, 420, 1000, 520),
                clickable = true,
                layer = 0
            ),
            node(
                id = 302,
                parentId = 300,
                viewId = "$packageName:id/search_float_close",
                bounds = ScreenBounds(1005, 440, 1055, 490),
                clickable = true,
                layer = 0
            )
        )

        val decision = engine.evaluate(
            input = scanInput(nodes = nodes, mode = PopupExterminateMode.AGGRESSIVE),
            policy = defaultPolicy,
            rules = defaultRules
        )

        assertTrue(decision is PopupExterminateDecision.NoMatch)
    }

    @Test
    fun channelC_safetyGuard_stillVetoesFloatCloseOnSensitivePaymentOrLoginPage() {
        val paymentNodes = listOf(
            node(
                id = 400,
                text = "确认支付 ￥68.00",
                bounds = ScreenBounds(120, 500, 960, 700),
                clickable = false,
                className = "android.widget.TextView"
            ),
            node(
                id = 401,
                viewId = "$packageName:id/float_close",
                bounds = ScreenBounds(980, 1800, 1030, 1850),
                clickable = true
            )
        )

        requireBlocked(
            engine.evaluate(
                input = scanInput(nodes = paymentNodes, mode = PopupExterminateMode.AGGRESSIVE),
                policy = defaultPolicy,
                rules = defaultRules
            )
        )

        val loginNodes = listOf(
            node(
                id = 402,
                viewId = "$packageName:id/float_close",
                bounds = ScreenBounds(980, 1800, 1030, 1850),
                clickable = true
            )
        )

        requireBlocked(
            engine.evaluate(
                input = scanInput(
                    nodes = loginNodes,
                    activityName = "com.example.shopapp.LoginActivity",
                    mode = PopupExterminateMode.STANDARD
                ),
                policy = defaultPolicy,
                rules = defaultRules
            )
        )
    }

    @Test
    fun invisibleNodes_neverTriggerAcrossChannelsA_B_and_C() {
        val invisibleChannelA = listOf(
            node(
                id = 1,
                viewId = "$packageName:id/tt_insert_dislike_icon_img",
                visible = false,
                clickable = true
            )
        )
        assertTrue(
            engine.evaluate(
                input = scanInput(nodes = invisibleChannelA),
                policy = defaultPolicy,
                rules = defaultRules
            ) is PopupExterminateDecision.NoMatch
        )

        val invisibleFloatClose = listOf(
            node(
                id = 2,
                viewId = "com.dianping.v1:id/float_close",
                bounds = ScreenBounds(980, 1800, 1030, 1850),
                visible = false,
                clickable = true
            )
        )
        assertTrue(
            engine.evaluate(
                input = scanInput(nodes = invisibleFloatClose),
                policy = defaultPolicy,
                rules = defaultRules
            ) is PopupExterminateDecision.NoMatch
        )

        val invisibleChannelB1 = listOf(
            node(
                id = 3,
                text = "新人专享 领红包",
                bounds = ScreenBounds(120, 600, 960, 1200),
                clickable = false,
                layer = 2,
                className = "android.widget.TextView"
            ),
            node(
                id = 4,
                text = "关闭",
                bounds = ScreenBounds(420, 1320, 660, 1410),
                clickable = true,
                visible = false,
                layer = 2,
                className = "android.widget.TextView"
            )
        )
        assertTrue(
            engine.evaluate(
                input = scanInput(nodes = invisibleChannelB1, isOverlayWindowPresent = true),
                policy = defaultPolicy,
                rules = defaultRules
            ) is PopupExterminateDecision.NoMatch
        )
    }

    @Test
    fun nonSemanticClickableCloseButton_neverDegradesToGestureTap() {
        // 通道 B1 不可语义点击（clickable = false 且无可点击小父容器）-> 不降级手势，返回 NoMatch
        val b1Nodes = listOf(
            node(
                id = 1,
                text = "限时特惠 领红包",
                bounds = ScreenBounds(120, 600, 960, 1200),
                clickable = false,
                layer = 2,
                className = "android.widget.TextView"
            ),
            node(
                id = 2,
                text = "以后再说",
                bounds = ScreenBounds(420, 1320, 660, 1410),
                clickable = false,
                visible = true,
                layer = 2,
                className = "android.widget.TextView"
            )
        )
        assertTrue(
            engine.evaluate(
                input = scanInput(nodes = b1Nodes, isOverlayWindowPresent = true),
                policy = defaultPolicy,
                rules = defaultRules
            ) is PopupExterminateDecision.NoMatch
        )

        // 通道 A 不可语义点击 -> 不降级手势，返回 NoMatch
        val aNodes = listOf(
            node(
                id = 3,
                viewId = "$packageName:id/tt_insert_dislike_icon_img",
                clickable = false,
                visible = true
            )
        )
        assertTrue(
            engine.evaluate(
                input = scanInput(nodes = aNodes),
                policy = defaultPolicy,
                rules = defaultRules
            ) is PopupExterminateDecision.NoMatch
        )

        // 通道 C1 不可语义点击 -> 不降级手势，返回 NoMatch
        val c1Nodes = listOf(
            node(
                id = 4,
                viewId = "com.dianping.v1:id/float_close",
                bounds = ScreenBounds(980, 1800, 1030, 1850),
                clickable = false,
                visible = true
            )
        )
        assertTrue(
            engine.evaluate(
                input = scanInput(nodes = c1Nodes),
                policy = defaultPolicy,
                rules = defaultRules
            ) is PopupExterminateDecision.NoMatch
        )
    }

    @Test
    fun channelB_modalGate_blocksOverlayWithOver48NodesOrBottomNavTabs() {
        val manyNodes = buildList {
            add(
                node(
                    id = 1,
                    text = "限时特惠 领红包",
                    bounds = ScreenBounds(120, 500, 960, 900),
                    clickable = false,
                    layer = 2,
                    className = "android.widget.TextView"
                )
            )
            add(
                node(
                    id = 2,
                    text = "关闭",
                    bounds = ScreenBounds(880, 320, 980, 400),
                    clickable = true,
                    layer = 2,
                    className = "android.widget.TextView"
                )
            )
            for (i in 3..50) {
                add(
                    node(
                        id = i,
                        text = "列表项$i",
                        bounds = ScreenBounds(100, 950, 900, 1050),
                        clickable = false,
                        layer = 2,
                        className = "android.widget.TextView"
                    )
                )
            }
        }
        assertTrue(
            engine.evaluate(
                input = scanInput(nodes = manyNodes, isOverlayWindowPresent = true),
                policy = defaultPolicy,
                rules = defaultRules
            ) is PopupExterminateDecision.NoMatch
        )

        val nodesWithTabs = listOf(
            node(
                id = 1,
                text = "限时特惠 领红包",
                bounds = ScreenBounds(120, 500, 960, 900),
                clickable = false,
                layer = 2,
                className = "android.widget.TextView"
            ),
            node(
                id = 2,
                text = "关闭",
                bounds = ScreenBounds(880, 320, 980, 400),
                clickable = true,
                layer = 2,
                className = "android.widget.TextView"
            ),
            node(
                id = 3,
                text = "首页",
                bounds = ScreenBounds(40, 2240, 200, 2360),
                clickable = true,
                layer = 2,
                className = "android.widget.TextView"
            ),
            node(
                id = 4,
                text = "我的",
                bounds = ScreenBounds(880, 2240, 1040, 2360),
                clickable = true,
                layer = 2,
                className = "android.widget.TextView"
            )
        )
        assertTrue(
            engine.evaluate(
                input = scanInput(nodes = nodesWithTabs, isOverlayWindowPresent = true),
                policy = defaultPolicy,
                rules = defaultRules
            ) is PopupExterminateDecision.NoMatch
        )
    }

    @Test
    fun channelB1_standardMode_rejectsCancelSkipAndIknowLabels() {
        listOf("取消", "跳过", "我知道了").forEach { riskyLabel ->
            val nodes = listOf(
                node(
                    id = 1,
                    text = "限时特惠 领红包",
                    bounds = ScreenBounds(120, 600, 960, 1200),
                    clickable = false,
                    layer = 2,
                    className = "android.widget.TextView"
                ),
                node(
                    id = 2,
                    text = riskyLabel,
                    bounds = ScreenBounds(380, 1320, 700, 1410),
                    clickable = true,
                    layer = 2,
                    className = "android.widget.TextView"
                )
            )
            assertTrue(
                "STANDARD 档不应误点「$riskyLabel」",
                engine.evaluate(
                    input = scanInput(
                        nodes = nodes,
                        mode = PopupExterminateMode.STANDARD,
                        isOverlayWindowPresent = true
                    ),
                    policy = defaultPolicy,
                    rules = defaultRules
                ) is PopupExterminateDecision.NoMatch
            )
        }
    }

    @Test
    fun channelC1_strictBoundaryMatch_rejectsSubstringPollution() {
        listOf("weird_float_close_container", "xfloat_close").forEach { pollutedId ->
            val nodes = listOf(
                node(
                    id = 1,
                    viewId = "$packageName:id/$pollutedId",
                    bounds = ScreenBounds(980, 1800, 1030, 1850),
                    clickable = true,
                    visible = true
                )
            )
            assertTrue(
                engine.evaluate(
                    input = scanInput(nodes = nodes),
                    policy = defaultPolicy,
                    rules = defaultRules
                ) is PopupExterminateDecision.NoMatch
            )
        }
    }

    @Test
    fun channelC2_rejectsJumpPhraseContainerAndOversizedCloseButton() {
        val jumpPhraseNodes = listOf(
            node(
                id = 100,
                parentId = null,
                text = "点击下载",
                bounds = ScreenBounds(860, 1650, 1060, 1920),
                clickable = false,
                layer = 0,
                className = "android.widget.FrameLayout"
            ),
            node(
                id = 101,
                parentId = 100,
                viewId = "$packageName:id/pendant_banner_img",
                bounds = ScreenBounds(860, 1700, 1050, 1920),
                clickable = true,
                layer = 0
            ),
            node(
                id = 102,
                parentId = 100,
                viewId = "$packageName:id/iv_close",
                bounds = ScreenBounds(1005, 1650, 1055, 1700),
                clickable = true,
                layer = 0
            )
        )
        assertTrue(
            engine.evaluate(
                input = scanInput(nodes = jumpPhraseNodes),
                policy = defaultPolicy,
                rules = defaultRules
            ) is PopupExterminateDecision.NoMatch
        )

        val oversizedCloseNodes = listOf(
            node(
                id = 200,
                parentId = null,
                bounds = ScreenBounds(860, 1650, 1060, 1920),
                clickable = false,
                layer = 0,
                className = "android.widget.FrameLayout"
            ),
            node(
                id = 201,
                parentId = 200,
                viewId = "$packageName:id/pendant_banner_img",
                bounds = ScreenBounds(960, 1800, 1000, 1840),
                clickable = true,
                layer = 0
            ),
            node(
                id = 202,
                parentId = 200,
                viewId = "$packageName:id/iv_close",
                bounds = ScreenBounds(920, 1650, 1040, 1770),
                clickable = true,
                layer = 0
            )
        )
        assertTrue(
            engine.evaluate(
                input = scanInput(nodes = oversizedCloseNodes),
                policy = defaultPolicy,
                rules = defaultRules
            ) is PopupExterminateDecision.NoMatch
        )
    }
}
