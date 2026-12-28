package com.adskipper.app.engine

/**
 * 纯 Kotlin 应用内弹窗广告消杀引擎。
 *
 * 零 Android 平台依赖，只基于不可变扫描快照产生决策。
 *
 * 流水线：
 * 1. 模式与策略门禁检查；
 * 2. 敏感页面与敏感业务词一票否决守卫；
 * 3. 三通道识别（通道 A 硬广告规则 1000+；通道 C 悬浮挂件/浮标消杀 960+；通道 B 上下文协同消杀 820–920）；
 * 4. 可点击目标解析（NODE_CLICK -> ANCESTOR_CLICK -> GESTURE_TAP）；
 * 5. 生成稳定弹窗签名并输出命中决策。
 */
class PopupAdExterminatorEngine {

    companion object {

        const val CHANNEL_A_AD_VIEW_ID = "CHANNEL_A_AD_VIEW_ID"
        const val CHANNEL_A_AD_TEXT = "CHANNEL_A_AD_TEXT"
        const val CHANNEL_B1_SEMANTIC_CLOSE = "CHANNEL_B1_SEMANTIC_CLOSE"
        const val CHANNEL_B2_GENERIC_CLOSE_ID = "CHANNEL_B2_GENERIC_CLOSE_ID"
        const val CHANNEL_B3_ICON_GEOMETRY = "CHANNEL_B3_ICON_GEOMETRY"
        const val CHANNEL_C_FLOATING_PENDANT = "FLOATING_PENDANT_CLOSE"

        private const val MIN_TARGET_EDGE_PX = 18
        private const val MAX_TARGET_WIDTH_PERCENT = 38
        private const val MAX_B1_TARGET_WIDTH_PERCENT = 70
        private const val MAX_TARGET_HEIGHT_PERCENT = 14

        private const val FLOATING_CLOSE_MIN_EDGE_PX = 18
        private const val FLOATING_CLOSE_MAX_EDGE_PX = 140
        private const val FLOATING_CONTAINER_MAX_WIDTH_PERCENT = 35
        private const val FLOATING_CONTAINER_MAX_HEIGHT_PERCENT = 25
        private const val FLOATING_CONTAINER_MIN_TOP_PERCENT = 15
        private const val FLOATING_MAX_CLICKABLE_PARENT_EDGE_PX = 180

        private const val MAX_LABEL_LENGTH = 14
        private const val MAX_B1_LABEL_LENGTH = 8
        private const val MAX_RAW_LABEL_LENGTH = 128

        private const val MAX_ANCESTOR_DEPTH = 3
        private const val MAX_ANCESTOR_AREA_MULTIPLIER = 8L
        private const val MAX_ANCESTOR_SCREEN_AREA_PERCENT = 6

        private const val B3_MIN_ICON_EDGE_PX = 28
        private const val B3_MAX_ICON_EDGE_PX = 180
        private const val B3_MIN_ASPECT_RATIO = 0.6f
        private const val B3_MAX_ASPECT_RATIO = 1.65f

        private const val CHANNEL_A_VIEW_ID_BASE_SCORE = 1040
        private const val CHANNEL_A_TEXT_BASE_SCORE = 1000
        private const val CHANNEL_C_BASE_SCORE = 960
        private const val CHANNEL_B1_BASE_SCORE = 900
        private const val CHANNEL_B2_BASE_SCORE = 860
        private const val CHANNEL_B3_BASE_SCORE = 820

        private const val SIGNATURE_GRID_DIVISOR = 20

        private val whitespaceRegex = Regex("""[\s\p{Z}]+""")
        private val invisibleCharactersRegex = Regex("""[\u200B-\u200D\u2060\uFEFF]""")

        /**
         * 敏感页面 Activity 类名关键词。
         */
        private val sensitiveActivityKeywords = listOf(
            "payment",
            "payactivity",
            "cashier",
            "checkout",
            "transfer",
            "wallet",
            "bank",
            "recharge",
            "withdraw",
            "orderconfirm",
            "login",
            "signin",
            "register",
            "password",
            "passwd",
            "auth",
            "permission",
            "grantpermissions",
            "privacy",
            "verify",
            "verification",
            "faceverify",
            "realname",
            "fingerprint",
            "biometric",
            "captcha",
            "settings",
            "settingactivity",
            "preferenceactivity",
            "packageinstaller",
            "installactivity",
            "uninstall",
            "camera",
            "qrcode",
            "scanactivity",
            "videocall",
            "voicecall",
            "audiocall",
            "chatactivity",
            "conversationactivity",
            "imactivity"
        )

        /**
         * 敏感业务词：一旦在当前扫描窗口出现，整窗一票否决。
         */
        private val sensitiveBusinessPhrases = listOf(
            "付款",
            "确认付款",
            "确认支付",
            "立即支付",
            "输入密码",
            "支付密码",
            "转账",
            "确认转账",
            "收银台",
            "环境特征验证",
            "人脸识别",
            "指纹验证",
            "订单确认",
            "提交订单",
            "验证码",
            "实名认证",
            "隐私政策",
            "用户协议",
            "仅在使用中允许",
            "始终允许",
            "授权登录",
            "确认登录",
            "确认删除",
            "删除后无法恢复",
            "清空缓存",
            "退出登录",
            "注销账号",
            "卸载",
            "发送给",
            "语音通话",
            "视频通话"
        )

        /**
         * 目标节点或近亲祖先自身的禁止点击词。
         */
        private val protectedCandidatePhrases = listOf(
            "支付",
            "付款",
            "转账",
            "充值",
            "提现",
            "购买",
            "下单",
            "订阅",
            "续费",
            "扣款",
            "银行卡",
            "验证码",
            "密码",
            "实名",
            "授权",
            "允许",
            "同意",
            "隐私",
            "权限",
            "安装",
            "下载",
            "删除",
            "卸载",
            "立即领取",
            "查看详情",
            "打开应用",
            "立即打开",
            "立即体验",
            "立即进入",
            "立即购买",
            "立即注册"
        )

        private val protectedControlKeywords = listOf(
            "edittext",
            "password",
            "checkbox",
            "radiobutton",
            "togglebutton",
            "switch",
            "seekbar",
            "numberpicker",
            "datepicker",
            "timepicker"
        )

        /**
         * STANDARD 档强广告/营销上下文词。
         */
        private val standardAdContextKeywords = listOf(
            "广告",
            "商业推广",
            "赞助",
            "立即领取",
            "领红包",
            "领现金",
            "限时优惠",
            "限时特惠",
            "新人专享",
            "免费领",
            "免费领取",
            "去看看",
            "立即体验",
            "立即查看",
            "点击下载",
            "下载体验",
            "摇一摇",
            "优惠券",
            "专享福利",
            "惊喜福利",
            "立即抽奖",
            "拆红包",
            "开会员",
            "立即开通",
            "会员专享",
            "超值优惠"
        )

        /**
         * AGGRESSIVE 档额外软广/促活上下文词。
         */
        private val aggressiveExtraContextKeywords = listOf(
            "开启通知",
            "打开通知",
            "开启消息通知",
            "不错过精彩",
            "给个好评",
            "五星好评",
            "去评分",
            "青少年模式",
            "开启青少年",
            "未成年人保护",
            "发现新版本",
            "立即升级",
            "签到领",
            "每日签到",
            "邀请好友"
        )

        /**
         * B1 语义关闭按钮文案集合。
         */
        private val semanticCloseLabels = setOf(
            "关闭",
            "取消",
            "暂不",
            "暂不开启",
            "暂不更新",
            "暂不体验",
            "以后再说",
            "下次再说",
            "残忍拒绝",
            "不用了",
            "不再提醒",
            "我知道了",
            "不了",
            "忽略",
            "跳过",
            "×",
            "✕",
            "✖",
            "x"
        )

        /**
         * B2 通用关闭 ViewId 关键词。
         */
        private val genericCloseIdTokens = listOf(
            "iv_close",
            "btn_close",
            "img_close",
            "dialog_close",
            "popup_close",
            "close",
            "dismiss",
            "cancel"
        )

        /**
         * 搜索框/输入框清空按钮 ViewId 排除词。
         */
        private val excludedInputIdTokens = listOf(
            "search",
            "clear_text",
            "input",
            "edit",
            "query"
        )

        /**
         * 通道 C1 显式悬浮挂件/浮标广告关闭 ViewId 列表（按长度降序，优先匹配更具体前缀）。
         */
        private val floatingPendantCloseIds = listOf(
            "activity_float_close",
            "red_packet_close",
            "iv_pendant_close",
            "btn_float_close",
            "iv_float_close",
            "float_ad_close",
            "ad_float_close",
            "floating_close",
            "pendant_close",
            "close_pendant",
            "suspend_close",
            "hongbao_close",
            "lottery_close",
            "bubble_close",
            "banner_close",
            "close_banner",
            "widget_close",
            "float_close",
            "close_float",
            "promo_close",
            "drag_close"
        )

        private val floatingPendantCloseIdSet = floatingPendantCloseIds.toSet()

        /**
         * 通道 C 画中画/视频/直播/音频/输入/搜索/通话控件排除词。
         */
        private val excludedFloatingMediaOrInputTokens = listOf(
            "mini_player",
            "pip",
            "video",
            "player",
            "live",
            "music",
            "audio",
            "search",
            "input",
            "edit",
            "voice",
            "call",
            "chat"
        )

        /**
         * 通道 C2 悬浮挂件内容兄弟节点 ViewId 关键词。
         */
        private val floatingContentIdTokens = listOf(
            "float",
            "pendant",
            "suspend",
            "promo",
            "lottery",
            "hongbao",
            "redpacket",
            "red_packet",
            "welfare",
            "gift",
            "marketing",
            "coin"
        )

        /**
         * 通道 C2 悬浮挂件关闭兄弟节点 ViewId 关键词。
         */
        private val floatingCloseIdTokens = listOf(
            "close",
            "dismiss",
            "cancel",
            "del"
        )

        /**
         * 通道 C2 悬浮挂件关闭兄弟节点语义文案集合。
         */
        private val floatingCloseLabels = setOf(
            "关闭",
            "×",
            "✕",
            "✖",
            "x"
        )

        /**
         * 主页底部导航栏常见 Tab 文案，用于阻止 B3 误点底栏图标。
         */
        private val bottomNavTabKeywords = setOf(
            "首页",
            "主页",
            "推荐",
            "发现",
            "消息",
            "购物车",
            "我的",
            "关注",
            "朋友",
            "视频",
            "动态",
            "分类",
            "商城",
            "书架",
            "听书",
            "频道"
        )
    }

    private data class ActionTarget(
        val nodeId: Int,
        val actionType: SkipActionType
    )

    private data class CandidateMatch(
        val candidate: SkipCandidate,
        val matchChannel: String,
        val contextEvidence: String
    )

    private data class ContextEvidenceResult(
        val evidenceLabel: String,
        val isStandardTier: Boolean
    )

    /**
     * 评估单次窗口快照是否存在可安全消杀的应用内弹窗广告。
     */
    fun evaluate(
        input: PopupScanInput,
        policy: AppSkipPolicy,
        rules: List<SkipRuleSpec>
    ): PopupExterminateDecision {
        if (input.mode == PopupExterminateMode.OFF) {
            return PopupExterminateDecision.NoMatch("弹窗广告消杀模式处于关闭状态")
        }

        if (DefaultSkipRules.isAlwaysExcludedPackage(input.packageName)) {
            return PopupExterminateDecision.BlockedBySafety("目标应用属于永久排除范围")
        }

        if (policy.packageName != input.packageName) {
            return PopupExterminateDecision.NoMatch("应用策略与当前窗口包名不一致")
        }

        if (!policy.enabled) {
            return PopupExterminateDecision.NoMatch("当前应用未启用自动跳过")
        }

        if (!policy.allowPopupExterminate) {
            return PopupExterminateDecision.NoMatch("当前应用未开启弹窗广告消杀")
        }

        if (input.nodes.isEmpty()) {
            return PopupExterminateDecision.NoMatch("当前窗口没有可用节点")
        }

        if (input.screenWidth <= 0 || input.screenHeight <= 0 || input.nowMs < 0L) {
            return PopupExterminateDecision.NoMatch("屏幕尺寸或时钟参数无效")
        }

        if (isSensitiveActivity(input.activityClassName)) {
            return PopupExterminateDecision.BlockedBySafety("当前页面属于敏感操作页面")
        }

        val sensitivePhrase = findSensitiveBusinessPhrase(input.nodes)
        if (sensitivePhrase != null) {
            return PopupExterminateDecision.BlockedBySafety("检测到敏感业务内容：$sensitivePhrase")
        }

        val nodesById = HashMap<Int, UiNodeSnapshot>(input.nodes.size)
        for (node in input.nodes) {
            if (nodesById.put(node.nodeId, node) != null) {
                return PopupExterminateDecision.NoMatch("当前扫描存在重复节点标识")
            }
        }

        val popupViewIdRules = mutableListOf<SkipRuleSpec>()
        val popupCloseTextRules = mutableListOf<SkipRuleSpec>()
        val blocklistPhrases = linkedSetOf<String>()
        val enabledFloatingRulesByPattern = linkedMapOf<String, SkipRuleSpec>()
        val disabledFloatingPatterns = hashSetOf<String>()

        prepareRules(
            packageName = input.packageName,
            policy = policy,
            rules = rules,
            popupViewIdRules = popupViewIdRules,
            popupCloseTextRules = popupCloseTextRules,
            blocklistPhrases = blocklistPhrases,
            enabledFloatingRulesByPattern = enabledFloatingRulesByPattern,
            disabledFloatingPatterns = disabledFloatingPatterns
        )

        var bestMatch: CandidateMatch? = null

        // 通道 A：硬广告 ViewId / 明确弹窗广告关闭文案（1000+ 分）
        for (node in input.nodes) {
            val match = evaluateChannelA(
                node = node,
                input = input,
                nodesById = nodesById,
                popupViewIdRules = popupViewIdRules,
                popupCloseTextRules = popupCloseTextRules,
                blocklistPhrases = blocklistPhrases
            ) ?: continue

            if (bestMatch == null || isBetterMatch(match, bestMatch)) {
                bestMatch = match
            }
        }

        // 通道 B 与通道 C 聚焦在当前最顶层活动窗口（如有悬浮层则避免穿透点穿到底层窗口）
        val maxWindowLayer = input.nodes.maxOf { it.windowLayer }
        val contextWindowNodes = if (
            input.isOverlayWindowPresent ||
            input.nodes.any { it.windowLayer != maxWindowLayer }
        ) {
            input.nodes.filter { it.windowLayer == maxWindowLayer }
        } else {
            input.nodes
        }

        // 通道 C：悬浮挂件/浮标广告消杀（STANDARD 与 AGGRESSIVE 均生效，基础分 960）
        val floatingMatch = evaluateChannelC(
            windowNodes = contextWindowNodes,
            input = input,
            nodesById = nodesById,
            blocklistPhrases = blocklistPhrases,
            enabledFloatingRulesByPattern = enabledFloatingRulesByPattern,
            disabledFloatingPatterns = disabledFloatingPatterns
        )
        if (floatingMatch != null && (bestMatch == null || isBetterMatch(floatingMatch, bestMatch))) {
            bestMatch = floatingMatch
        }

        // 通道 B：仅在上下文证据命中时协同评估（820–920 分）
        val contextEvidence = detectAdContextEvidence(
            nodes = contextWindowNodes,
            mode = input.mode
        )

        if (contextEvidence != null) {
            val forbidBottomB3 = shouldForbidBottomB3(
                allNodes = input.nodes,
                screenWidth = input.screenWidth,
                screenHeight = input.screenHeight
            )

            for (node in contextWindowNodes) {
                val match = evaluateChannelB(
                    node = node,
                    input = input,
                    nodesById = nodesById,
                    blocklistPhrases = blocklistPhrases,
                    contextEvidence = contextEvidence,
                    forbidBottomB3 = forbidBottomB3
                ) ?: continue

                if (bestMatch == null || isBetterMatch(match, bestMatch)) {
                    bestMatch = match
                }
            }
        }

        val selected = bestMatch
            ?: return PopupExterminateDecision.NoMatch("未发现符合条件的应用内弹窗广告关闭目标")

        val signature = buildPopupSignature(
            input = input,
            candidate = selected.candidate,
            contextEvidence = selected.contextEvidence
        )

        return PopupExterminateDecision.Hit(
            PopupExterminateHit(
                candidate = selected.candidate,
                popupSignature = signature,
                matchChannel = selected.matchChannel,
                contextEvidence = selected.contextEvidence
            )
        )
    }

    private fun prepareRules(
        packageName: String,
        policy: AppSkipPolicy,
        rules: List<SkipRuleSpec>,
        popupViewIdRules: MutableList<SkipRuleSpec>,
        popupCloseTextRules: MutableList<SkipRuleSpec>,
        blocklistPhrases: MutableSet<String>,
        enabledFloatingRulesByPattern: MutableMap<String, SkipRuleSpec>,
        disabledFloatingPatterns: MutableSet<String>
    ) {
        for (rule in rules) {
            if (rule.id.isBlank() || rule.pattern.isBlank()) {
                continue
            }
            if (rule.packageScope != null && rule.packageScope != packageName) {
                continue
            }

            if (rule.type == RuleType.POPUP_AD_VIEW_ID) {
                val normalizedPattern = rule.pattern.trim().lowercase()
                if (rule.isBuiltIn && normalizedPattern in floatingPendantCloseIdSet) {
                    if (rule.enabled) {
                        enabledFloatingRulesByPattern.putIfAbsent(normalizedPattern, rule)
                    } else {
                        disabledFloatingPatterns.add(normalizedPattern)
                    }
                    continue
                }
            }

            if (!rule.enabled) {
                continue
            }

            when (rule.type) {
                RuleType.POPUP_AD_VIEW_ID -> popupViewIdRules.add(rule)
                RuleType.POPUP_AD_CLOSE_TEXT -> popupCloseTextRules.add(rule)
                RuleType.BLOCKLIST_PHRASE -> {
                    val normalized = normalizeForMatch(rule.pattern)
                    if (normalized.isNotBlank()) {
                        blocklistPhrases.add(normalized)
                    }
                }
                RuleType.SPLASH_TEXT,
                RuleType.SPLASH_VIEW_ID -> Unit
            }
        }

        policy.customViewIds
            .asSequence()
            .map { it.trim() }
            .filter { viewId ->
                viewId.isNotBlank() &&
                    viewId.length <= 256 &&
                    (
                        viewId.contains("close", ignoreCase = true) ||
                            viewId.contains("ad", ignoreCase = true)
                        )
            }
            .distinct()
            .forEach { viewId ->
                popupViewIdRules.add(
                    SkipRuleSpec(
                        id = "custom.popup.view_id.$packageName.$viewId",
                        type = RuleType.POPUP_AD_VIEW_ID,
                        pattern = viewId,
                        packageScope = packageName,
                        priority = 240,
                        description = "应用自定义弹窗关闭控件",
                        isBuiltIn = false
                    )
                )
            }

        val comparator = compareByDescending<SkipRuleSpec> { it.priority }.thenBy { it.id }
        popupViewIdRules.sortWith(comparator)
        popupCloseTextRules.sortWith(comparator)
    }

    private fun evaluateChannelA(
        node: UiNodeSnapshot,
        input: PopupScanInput,
        nodesById: Map<Int, UiNodeSnapshot>,
        popupViewIdRules: List<SkipRuleSpec>,
        popupCloseTextRules: List<SkipRuleSpec>,
        blocklistPhrases: Set<String>
    ): CandidateMatch? {
        if (!node.isEnabled || isProtectedControl(node)) {
            return null
        }

        if (!isSafePopupBounds(node.bounds, input)) {
            return null
        }

        val viewId = node.viewIdResourceName?.trim()?.takeIf { it.isNotEmpty() }
        val labels = collectNormalizedLabels(node)

        var matchedRule: SkipRuleSpec? = null
        var matchedChannel: String? = null
        var matchedLabel: String? = null
        var baseScore = 0

        if (viewId != null) {
            val viewIdRule = popupViewIdRules.firstOrNull { rule ->
                matchesViewId(actual = viewId, expected = rule.pattern)
            }
            if (viewIdRule != null) {
                matchedRule = viewIdRule
                matchedChannel = CHANNEL_A_AD_VIEW_ID
                matchedLabel = labels.firstOrNull() ?: viewId.substringAfterLast('/')
                baseScore = CHANNEL_A_VIEW_ID_BASE_SCORE
            }
        }

        if (matchedRule == null && labels.isNotEmpty()) {
            for (rule in popupCloseTextRules) {
                val expected = normalizeLabel(rule.pattern)
                val hitLabel = labels.firstOrNull { label ->
                    label.length <= MAX_LABEL_LENGTH &&
                        label.equals(expected, ignoreCase = true)
                }
                if (hitLabel != null) {
                    matchedRule = rule
                    matchedChannel = CHANNEL_A_AD_TEXT
                    matchedLabel = hitLabel
                    baseScore = CHANNEL_A_TEXT_BASE_SCORE
                    break
                }
            }
        }

        val rule = matchedRule ?: return null
        val channel = matchedChannel ?: return null

        if (hasExcessiveLabelLength(node)) {
            return null
        }

        if (isBlockedCandidateNode(node, blocklistPhrases)) {
            return null
        }

        if (hasUnsafeAncestorContext(node, nodesById, blocklistPhrases)) {
            return null
        }

        val target = resolveActionTarget(
            node = node,
            nodesById = nodesById,
            input = input,
            blocklistPhrases = blocklistPhrases
        )

        val actionBonus = when (target.actionType) {
            SkipActionType.NODE_CLICK -> 12
            SkipActionType.ANCESTOR_CLICK -> 6
            SkipActionType.GESTURE_TAP -> 0
        }
        val visibilityBonus = if (node.isVisibleToUser) 8 else 0
        val layerBonus = node.windowLayer.coerceIn(0, 10)
        val totalScore = baseScore + actionBonus + visibilityBonus + layerBonus

        return CandidateMatch(
            candidate = SkipCandidate(
                node = node,
                clickTargetNodeId = target.nodeId,
                actionType = target.actionType,
                matchedRuleId = rule.id,
                matchedLabel = (matchedLabel ?: rule.pattern).take(MAX_LABEL_LENGTH),
                score = totalScore,
                tapX = node.bounds.centerX,
                tapY = node.bounds.centerY
            ),
            matchChannel = channel,
            contextEvidence = "explicit:${rule.id}"
        )
    }

    private fun evaluateChannelB(
        node: UiNodeSnapshot,
        input: PopupScanInput,
        nodesById: Map<Int, UiNodeSnapshot>,
        blocklistPhrases: Set<String>,
        contextEvidence: ContextEvidenceResult,
        forbidBottomB3: Boolean
    ): CandidateMatch? {
        if (!node.isEnabled || isProtectedControl(node)) {
            return null
        }

        val viewId = node.viewIdResourceName?.trim()?.takeIf { it.isNotEmpty() }
        if (viewId != null && hasExcludedInputId(viewId)) {
            return null
        }

        if (isBlockedCandidateNode(node, blocklistPhrases)) {
            return null
        }

        if (hasUnsafeAncestorContext(node, nodesById, blocklistPhrases)) {
            return null
        }

        // B1: 语义关闭按钮
        val b1Label = findB1SemanticCloseLabel(node)
        if (b1Label != null && isSafePopupBounds(node.bounds, input, MAX_B1_TARGET_WIDTH_PERCENT)) {
            val target = resolveActionTarget(
                node = node,
                nodesById = nodesById,
                input = input,
                blocklistPhrases = blocklistPhrases
            )
            val actionBonus = when (target.actionType) {
                SkipActionType.NODE_CLICK -> 12
                SkipActionType.ANCESTOR_CLICK -> 6
                SkipActionType.GESTURE_TAP -> 0
            }
            val tierBonus = if (contextEvidence.isStandardTier) 8 else 0
            val score = (CHANNEL_B1_BASE_SCORE + actionBonus + tierBonus).coerceIn(820, 920)
            return CandidateMatch(
                candidate = SkipCandidate(
                    node = node,
                    clickTargetNodeId = target.nodeId,
                    actionType = target.actionType,
                    matchedRuleId = "popup.channel_b1.semantic_close",
                    matchedLabel = b1Label.take(MAX_LABEL_LENGTH),
                    score = score,
                    tapX = node.bounds.centerX,
                    tapY = node.bounds.centerY
                ),
                matchChannel = CHANNEL_B1_SEMANTIC_CLOSE,
                contextEvidence = contextEvidence.evidenceLabel
            )
        }

        // B2: 通用关闭 ViewId（非搜索清空键）
        if (
            viewId != null &&
            matchesGenericCloseViewId(viewId) &&
            !hasExcessiveLabelLength(node) &&
            isSafePopupBounds(node.bounds, input)
        ) {
            val target = resolveActionTarget(
                node = node,
                nodesById = nodesById,
                input = input,
                blocklistPhrases = blocklistPhrases
            )
            val actionBonus = when (target.actionType) {
                SkipActionType.NODE_CLICK -> 12
                SkipActionType.ANCESTOR_CLICK -> 6
                SkipActionType.GESTURE_TAP -> 0
            }
            val tierBonus = if (contextEvidence.isStandardTier) 8 else 0
            val score = (CHANNEL_B2_BASE_SCORE + actionBonus + tierBonus).coerceIn(820, 920)
            val shortId = viewId.substringAfterLast('/')
            return CandidateMatch(
                candidate = SkipCandidate(
                    node = node,
                    clickTargetNodeId = target.nodeId,
                    actionType = target.actionType,
                    matchedRuleId = "popup.channel_b2.generic_close_id",
                    matchedLabel = collectNormalizedLabels(node).firstOrNull()?.take(MAX_LABEL_LENGTH)
                        ?: shortId.take(MAX_LABEL_LENGTH),
                    score = score,
                    tapX = node.bounds.centerX,
                    tapY = node.bounds.centerY
                ),
                matchChannel = CHANNEL_B2_GENERIC_CLOSE_ID,
                contextEvidence = contextEvidence.evidenceLabel
            )
        }

        // B3: 无文案纯图标 × 几何识别
        if (
            isChannelB3IconCandidate(
                node = node,
                input = input,
                nodesById = nodesById,
                forbidBottomB3 = forbidBottomB3
            )
        ) {
            val target = resolveActionTarget(
                node = node,
                nodesById = nodesById,
                input = input,
                blocklistPhrases = blocklistPhrases
            )
            if (target.actionType == SkipActionType.GESTURE_TAP) {
                return null
            }
            val actionBonus = if (target.actionType == SkipActionType.NODE_CLICK) 12 else 6
            val tierBonus = if (contextEvidence.isStandardTier) 8 else 0
            val score = (CHANNEL_B3_BASE_SCORE + actionBonus + tierBonus).coerceIn(820, 920)
            return CandidateMatch(
                candidate = SkipCandidate(
                    node = node,
                    clickTargetNodeId = target.nodeId,
                    actionType = target.actionType,
                    matchedRuleId = "popup.channel_b3.icon_geometry",
                    matchedLabel = "×",
                    score = score,
                    tapX = node.bounds.centerX,
                    tapY = node.bounds.centerY
                ),
                matchChannel = CHANNEL_B3_ICON_GEOMETRY,
                contextEvidence = contextEvidence.evidenceLabel
            )
        }

        return null
    }

    private fun evaluateChannelC(
        windowNodes: List<UiNodeSnapshot>,
        input: PopupScanInput,
        nodesById: Map<Int, UiNodeSnapshot>,
        blocklistPhrases: Set<String>,
        enabledFloatingRulesByPattern: Map<String, SkipRuleSpec>,
        disabledFloatingPatterns: Set<String>
    ): CandidateMatch? {
        var best: CandidateMatch? = null

        // C1：显式悬浮挂件关闭 ViewId 直击
        for (node in windowNodes) {
            val match = evaluateChannelC1(
                node = node,
                input = input,
                nodesById = nodesById,
                blocklistPhrases = blocklistPhrases,
                enabledFloatingRulesByPattern = enabledFloatingRulesByPattern,
                disabledFloatingPatterns = disabledFloatingPatterns
            ) ?: continue

            if (best == null || isBetterMatch(match, best)) {
                best = match
            }
        }

        // C2：通用父子兄弟结构识别（覆盖未知命名的浮标挂件）
        val childrenByParentId = HashMap<Int, MutableList<UiNodeSnapshot>>()
        for (node in windowNodes) {
            val parentId = node.parentId ?: continue
            childrenByParentId.getOrPut(parentId) { mutableListOf() }.add(node)
        }

        for (container in windowNodes) {
            val directChildren = childrenByParentId[container.nodeId] ?: continue
            val match = evaluateChannelC2(
                container = container,
                directChildren = directChildren,
                input = input,
                nodesById = nodesById,
                blocklistPhrases = blocklistPhrases
            ) ?: continue

            if (best == null || isBetterMatch(match, best)) {
                best = match
            }
        }

        return best
    }

    private fun evaluateChannelC1(
        node: UiNodeSnapshot,
        input: PopupScanInput,
        nodesById: Map<Int, UiNodeSnapshot>,
        blocklistPhrases: Set<String>,
        enabledFloatingRulesByPattern: Map<String, SkipRuleSpec>,
        disabledFloatingPatterns: Set<String>
    ): CandidateMatch? {
        if (!node.isEnabled || isProtectedControl(node)) {
            return null
        }

        if (!isFloatingCloseButtonBounds(node.bounds, input)) {
            return null
        }

        val shortId = extractShortViewId(node) ?: return null
        if (hasExcludedFloatingOrInputToken(shortId)) {
            return null
        }

        val parentShortId = node.parentId
            ?.let { nodesById[it] }
            ?.takeIf { it.windowLayer == node.windowLayer }
            ?.let { extractShortViewId(it) }
        if (parentShortId != null && hasExcludedFloatingOrInputToken(parentShortId)) {
            return null
        }

        val matchedFloatingId = floatingPendantCloseIds.firstOrNull { id ->
            shortId == id || shortId.contains(id)
        } ?: return null

        if (matchedFloatingId in disabledFloatingPatterns) {
            return null
        }

        if (hasExcessiveLabelLength(node)) {
            return null
        }

        if (isBlockedCandidateNode(node, blocklistPhrases)) {
            return null
        }

        if (hasUnsafeAncestorContext(node, nodesById, blocklistPhrases)) {
            return null
        }

        val target = resolveActionTarget(
            node = node,
            nodesById = nodesById,
            input = input,
            blocklistPhrases = blocklistPhrases
        )

        val actionBonus = when (target.actionType) {
            SkipActionType.NODE_CLICK -> 12
            SkipActionType.ANCESTOR_CLICK -> 6
            SkipActionType.GESTURE_TAP -> 0
        }
        val visibilityBonus = if (node.isVisibleToUser) 8 else 0
        val layerBonus = node.windowLayer.coerceIn(0, 5)
        val totalScore = CHANNEL_C_BASE_SCORE + 4 + actionBonus + visibilityBonus + layerBonus

        val matchedRuleId = enabledFloatingRulesByPattern[matchedFloatingId]?.id
            ?: "popup.channel_c1.floating_close.$matchedFloatingId"
        val label = shortId.take(MAX_LABEL_LENGTH)

        return CandidateMatch(
            candidate = SkipCandidate(
                node = node,
                clickTargetNodeId = target.nodeId,
                actionType = target.actionType,
                matchedRuleId = matchedRuleId,
                matchedLabel = label,
                score = totalScore,
                tapX = node.bounds.centerX,
                tapY = node.bounds.centerY
            ),
            matchChannel = CHANNEL_C_FLOATING_PENDANT,
            contextEvidence = "floating_id:$shortId"
        )
    }

    private fun evaluateChannelC2(
        container: UiNodeSnapshot,
        directChildren: List<UiNodeSnapshot>,
        input: PopupScanInput,
        nodesById: Map<Int, UiNodeSnapshot>,
        blocklistPhrases: Set<String>
    ): CandidateMatch? {
        if (!container.isEnabled || !isFloatingContainerBounds(container.bounds, input)) {
            return null
        }

        val containerShortId = extractShortViewId(container)
        if (containerShortId != null && hasExcludedFloatingOrInputToken(containerShortId)) {
            return null
        }

        if (isBlockedCandidateNode(container, blocklistPhrases)) {
            return null
        }

        val sameLayerChildren = directChildren.filter { child ->
            child.isEnabled && child.windowLayer == container.windowLayer
        }
        if (sameLayerChildren.size < 2) {
            return null
        }

        val contentSiblings = sameLayerChildren.mapNotNull { child ->
            val shortId = extractShortViewId(child) ?: return@mapNotNull null
            if (hasExcludedFloatingOrInputToken(shortId)) {
                return@mapNotNull null
            }
            val isFloatingContent = floatingContentIdTokens.any { token -> shortId.contains(token) }
            if (isFloatingContent) child to shortId else null
        }
        if (contentSiblings.isEmpty()) {
            return null
        }

        var bestMatch: CandidateMatch? = null

        for (closeChild in sameLayerChildren) {
            if (isProtectedControl(closeChild)) {
                continue
            }

            if (!isFloatingCloseButtonBounds(closeChild.bounds, input)) {
                continue
            }

            val closeShortId = extractShortViewId(closeChild)
            if (closeShortId != null && hasExcludedFloatingOrInputToken(closeShortId)) {
                continue
            }

            val isClickableParentFallback = container.isClickable &&
                container.bounds.width <= FLOATING_MAX_CLICKABLE_PARENT_EDGE_PX &&
                container.bounds.height <= FLOATING_MAX_CLICKABLE_PARENT_EDGE_PX

            if (!closeChild.isClickable && !isClickableParentFallback) {
                continue
            }

            val hasCloseId = closeShortId != null &&
                floatingCloseIdTokens.any { token -> closeShortId.contains(token) }
            val hasCloseLabel = collectNormalizedLabels(closeChild).any { label ->
                label.lowercase() in floatingCloseLabels
            }

            if (!hasCloseId && !hasCloseLabel) {
                continue
            }

            val matchingContent = contentSiblings.firstOrNull { (contentNode, _) ->
                contentNode.nodeId != closeChild.nodeId
            } ?: continue

            if (hasExcessiveLabelLength(closeChild)) {
                continue
            }

            if (isBlockedCandidateNode(closeChild, blocklistPhrases)) {
                continue
            }

            if (hasUnsafeAncestorContext(closeChild, nodesById, blocklistPhrases)) {
                continue
            }

            val target = resolveActionTarget(
                node = closeChild,
                nodesById = nodesById,
                input = input,
                blocklistPhrases = blocklistPhrases
            )

            val actionBonus = when (target.actionType) {
                SkipActionType.NODE_CLICK -> 12
                SkipActionType.ANCESTOR_CLICK -> 6
                SkipActionType.GESTURE_TAP -> 0
            }
            val visibilityBonus = if (closeChild.isVisibleToUser) 8 else 0
            val layerBonus = closeChild.windowLayer.coerceIn(0, 5)
            val totalScore = CHANNEL_C_BASE_SCORE + actionBonus + visibilityBonus + layerBonus

            val candidateMatch = CandidateMatch(
                candidate = SkipCandidate(
                    node = closeChild,
                    clickTargetNodeId = target.nodeId,
                    actionType = target.actionType,
                    matchedRuleId = "popup.channel_c2.floating_structure",
                    matchedLabel = "悬浮挂件广告",
                    score = totalScore,
                    tapX = closeChild.bounds.centerX,
                    tapY = closeChild.bounds.centerY
                ),
                matchChannel = CHANNEL_C_FLOATING_PENDANT,
                contextEvidence = "floating_struct:${matchingContent.second}"
            )

            if (bestMatch == null || isBetterMatch(candidateMatch, bestMatch)) {
                bestMatch = candidateMatch
            }
        }

        return bestMatch
    }

    private fun extractShortViewId(node: UiNodeSnapshot): String? {
        val raw = node.viewIdResourceName?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val shortId = raw.substringAfterLast('/').lowercase()
        return shortId.takeIf { it.isNotEmpty() }
    }

    private fun hasExcludedFloatingOrInputToken(shortId: String): Boolean {
        return excludedFloatingMediaOrInputTokens.any { token -> shortId.contains(token) } ||
            excludedInputIdTokens.any { token -> shortId.contains(token) }
    }

    private fun isFloatingCloseButtonBounds(
        bounds: ScreenBounds,
        input: PopupScanInput
    ): Boolean {
        if (!bounds.isValidIn(input.screenWidth, input.screenHeight)) {
            return false
        }
        return bounds.width in FLOATING_CLOSE_MIN_EDGE_PX..FLOATING_CLOSE_MAX_EDGE_PX &&
            bounds.height in FLOATING_CLOSE_MIN_EDGE_PX..FLOATING_CLOSE_MAX_EDGE_PX
    }

    private fun isFloatingContainerBounds(
        bounds: ScreenBounds,
        input: PopupScanInput
    ): Boolean {
        if (!bounds.isValidIn(input.screenWidth, input.screenHeight)) {
            return false
        }
        val widthOk = bounds.width.toLong() * 100L <=
            input.screenWidth.toLong() * FLOATING_CONTAINER_MAX_WIDTH_PERCENT
        val heightOk = bounds.height.toLong() * 100L <=
            input.screenHeight.toLong() * FLOATING_CONTAINER_MAX_HEIGHT_PERCENT
        val topOk = bounds.top.toLong() * 100L >=
            input.screenHeight.toLong() * FLOATING_CONTAINER_MIN_TOP_PERCENT
        return widthOk && heightOk && topOk
    }

    private fun detectAdContextEvidence(
        nodes: List<UiNodeSnapshot>,
        mode: PopupExterminateMode
    ): ContextEvidenceResult? {
        for (node in nodes) {
            val texts = listOfNotNull(node.text, node.contentDescription)
            for (raw in texts) {
                val normalized = normalizeForMatch(raw)
                if (normalized.isEmpty()) {
                    continue
                }
                val standardHit = standardAdContextKeywords.firstOrNull { keyword ->
                    normalized.contains(keyword)
                }
                if (standardHit != null) {
                    return ContextEvidenceResult(
                        evidenceLabel = "standard:$standardHit",
                        isStandardTier = true
                    )
                }
            }
        }

        if (mode == PopupExterminateMode.AGGRESSIVE) {
            for (node in nodes) {
                val texts = listOfNotNull(node.text, node.contentDescription)
                for (raw in texts) {
                    val normalized = normalizeForMatch(raw)
                    if (normalized.isEmpty()) {
                        continue
                    }
                    val aggressiveHit = aggressiveExtraContextKeywords.firstOrNull { keyword ->
                        normalized.contains(keyword)
                    }
                    if (aggressiveHit != null) {
                        return ContextEvidenceResult(
                            evidenceLabel = "aggressive:$aggressiveHit",
                            isStandardTier = false
                        )
                    }
                }
            }
        }

        return null
    }

    private fun findB1SemanticCloseLabel(node: UiNodeSnapshot): String? {
        val rawCandidates = listOfNotNull(node.text, node.contentDescription)
        for (raw in rawCandidates) {
            if (raw.length > MAX_RAW_LABEL_LENGTH) {
                continue
            }
            val normalized = normalizeLabel(raw)
            if (normalized.isEmpty() || normalized.length > MAX_B1_LABEL_LENGTH) {
                continue
            }
            if (normalized.lowercase() in semanticCloseLabels) {
                return normalized
            }
        }
        return null
    }

    private fun matchesGenericCloseViewId(viewId: String): Boolean {
        val shortName = viewId.substringAfterLast('/').lowercase()
        if (shortName.isEmpty() || hasExcludedInputId(viewId)) {
            return false
        }
        return genericCloseIdTokens.any { token -> shortName.contains(token) }
    }

    private fun hasExcludedInputId(viewId: String): Boolean {
        val normalized = viewId.lowercase()
        return excludedInputIdTokens.any { token -> normalized.contains(token) }
    }

    private fun isChannelB3IconCandidate(
        node: UiNodeSnapshot,
        input: PopupScanInput,
        nodesById: Map<Int, UiNodeSnapshot>,
        forbidBottomB3: Boolean
    ): Boolean {
        val bounds = node.bounds
        if (!bounds.isValidIn(input.screenWidth, input.screenHeight)) {
            return false
        }

        if (
            bounds.width !in B3_MIN_ICON_EDGE_PX..B3_MAX_ICON_EDGE_PX ||
            bounds.height !in B3_MIN_ICON_EDGE_PX..B3_MAX_ICON_EDGE_PX
        ) {
            return false
        }

        val aspectRatio = bounds.width.toFloat() / bounds.height.toFloat()
        if (aspectRatio < B3_MIN_ASPECT_RATIO || aspectRatio > B3_MAX_ASPECT_RATIO) {
            return false
        }

        if (!isEmptyOrSymbolOnly(node.text) || !isEmptyOrSymbolOnly(node.contentDescription)) {
            return false
        }

        val hasClickableSelfOrParent = if (node.isClickable && node.isEnabled) {
            true
        } else {
            val parent = node.parentId?.let { nodesById[it] }
            parent != null &&
                parent.windowLayer == node.windowLayer &&
                parent.isEnabled &&
                parent.isClickable &&
                !isProtectedControl(parent)
        }

        if (!hasClickableSelfOrParent) {
            return false
        }

        val screenW = input.screenWidth.toLong()
        val screenH = input.screenHeight.toLong()
        val cx = bounds.centerX.toLong()
        val cy = bounds.centerY.toLong()

        val inBottomCenter =
            cx * 100L in (screenW * 38L)..(screenW * 62L) &&
                cy * 100L in (screenH * 62L)..(screenH * 92L)

        val inTopRight =
            cx * 100L in (screenW * 70L)..(screenW * 97L) &&
                cy * 100L in (screenH * 8L)..(screenH * 38L)

        if (inBottomCenter) {
            if (forbidBottomB3 && node.windowLayer <= 0) {
                return false
            }
            return true
        }

        return inTopRight
    }

    private fun shouldForbidBottomB3(
        allNodes: List<UiNodeSnapshot>,
        screenWidth: Int,
        screenHeight: Int
    ): Boolean {
        val screenW = screenWidth.toLong()
        val screenH = screenHeight.toLong()
        var tabKeywordHits = 0
        var bottomBarClickableCount = 0

        for (node in allNodes) {
            val cy = node.bounds.centerY.toLong()
            if (cy * 100L < screenH * 82L) {
                continue
            }

            if (node.isClickable && cy * 100L >= screenH * 85L && node.bounds.width.toLong() * 2L < screenW) {
                bottomBarClickableCount += 1
            }

            val labels = listOfNotNull(node.text, node.contentDescription)
            val matchesTab = labels.any { raw ->
                val normalized = normalizeLabel(raw)
                normalized in bottomNavTabKeywords
            }
            if (matchesTab) {
                tabKeywordHits += 1
            }
        }

        return tabKeywordHits >= 2 || bottomBarClickableCount >= 4
    }

    private fun isEmptyOrSymbolOnly(raw: String?): Boolean {
        if (raw.isNullOrBlank()) {
            return true
        }
        val cleaned = normalizeLabel(raw)
        if (cleaned.isEmpty()) {
            return true
        }
        if (cleaned.length > 2) {
            return false
        }
        return cleaned.none { ch -> ch.isLetterOrDigit() }
    }

    private fun isSensitiveActivity(activityClassName: String?): Boolean {
        val normalized = activityClassName
            ?.trim()
            ?.lowercase()
            ?.takeIf { it.isNotEmpty() }
            ?: return false

        return sensitiveActivityKeywords.any { keyword -> normalized.contains(keyword) }
    }

    private fun findSensitiveBusinessPhrase(nodes: List<UiNodeSnapshot>): String? {
        for (node in nodes) {
            val rawLabels = listOfNotNull(node.text, node.contentDescription)
            for (raw in rawLabels) {
                if (raw.isBlank()) {
                    continue
                }
                val normalized = normalizeForMatch(raw)
                val hit = sensitiveBusinessPhrases.firstOrNull { phrase ->
                    normalized.contains(phrase)
                }
                if (hit != null) {
                    return hit
                }
            }
        }
        return null
    }

    private fun isSafePopupBounds(
        bounds: ScreenBounds,
        input: PopupScanInput,
        maxWidthPercent: Int = MAX_TARGET_WIDTH_PERCENT
    ): Boolean {
        if (!bounds.isValidIn(input.screenWidth, input.screenHeight)) {
            return false
        }

        if (bounds.width < MIN_TARGET_EDGE_PX || bounds.height < MIN_TARGET_EDGE_PX) {
            return false
        }

        val widthOk = bounds.width.toLong() * 100L <=
            input.screenWidth.toLong() * maxWidthPercent
        val heightOk = bounds.height.toLong() * 100L <=
            input.screenHeight.toLong() * MAX_TARGET_HEIGHT_PERCENT

        return widthOk && heightOk
    }

    private fun isProtectedControl(node: UiNodeSnapshot): Boolean {
        val className = node.className?.lowercase() ?: return false
        return protectedControlKeywords.any { keyword -> className.contains(keyword) }
    }

    private fun hasExcessiveLabelLength(node: UiNodeSnapshot): Boolean {
        return listOfNotNull(node.text, node.contentDescription).any { label ->
            label.length > MAX_RAW_LABEL_LENGTH ||
                normalizeLabel(label).length > MAX_LABEL_LENGTH
        }
    }

    private fun isBlockedCandidateNode(
        node: UiNodeSnapshot,
        blocklistPhrases: Set<String>
    ): Boolean {
        val labels = listOfNotNull(node.text, node.contentDescription)
        for (label in labels) {
            if (label.isBlank()) {
                continue
            }
            if (label.length > MAX_RAW_LABEL_LENGTH) {
                return true
            }
            val normalized = normalizeForMatch(label)
            if (blocklistPhrases.any { phrase -> normalized.contains(phrase) }) {
                return true
            }
            if (protectedCandidatePhrases.any { phrase -> normalized.contains(phrase) }) {
                return true
            }
        }
        return false
    }

    private fun hasUnsafeAncestorContext(
        node: UiNodeSnapshot,
        nodesById: Map<Int, UiNodeSnapshot>,
        blocklistPhrases: Set<String>
    ): Boolean {
        var current = node
        val visited = mutableSetOf(node.nodeId)

        repeat(MAX_ANCESTOR_DEPTH) {
            val parentId = current.parentId ?: return false
            if (!visited.add(parentId)) {
                return true
            }
            val parent = nodesById[parentId] ?: return false
            if (parent.windowLayer != node.windowLayer) {
                return true
            }
            if (isProtectedControl(parent)) {
                return true
            }
            if (isBlockedCandidateNode(parent, blocklistPhrases)) {
                return true
            }
            current = parent
        }
        return false
    }

    private fun resolveActionTarget(
        node: UiNodeSnapshot,
        nodesById: Map<Int, UiNodeSnapshot>,
        input: PopupScanInput,
        blocklistPhrases: Set<String>
    ): ActionTarget {
        if (node.isClickable && node.isEnabled) {
            return ActionTarget(
                nodeId = node.nodeId,
                actionType = SkipActionType.NODE_CLICK
            )
        }

        var current = node
        val visited = mutableSetOf(node.nodeId)

        for (level in 1..MAX_ANCESTOR_DEPTH) {
            val parentId = current.parentId ?: break
            if (!visited.add(parentId)) {
                break
            }
            val parent = nodesById[parentId] ?: break
            if (parent.windowLayer != node.windowLayer || !parent.isEnabled) {
                break
            }
            if (
                parent.isClickable &&
                !isProtectedControl(parent) &&
                !hasExcessiveLabelLength(parent) &&
                !isBlockedCandidateNode(parent, blocklistPhrases) &&
                isSafeAncestorBounds(
                    ancestor = parent.bounds,
                    child = node.bounds,
                    input = input
                )
            ) {
                return ActionTarget(
                    nodeId = parent.nodeId,
                    actionType = SkipActionType.ANCESTOR_CLICK
                )
            }
            current = parent
        }

        return ActionTarget(
            nodeId = node.nodeId,
            actionType = SkipActionType.GESTURE_TAP
        )
    }

    private fun isSafeAncestorBounds(
        ancestor: ScreenBounds,
        child: ScreenBounds,
        input: PopupScanInput
    ): Boolean {
        if (!isSafePopupBounds(ancestor, input)) {
            return false
        }
        if (
            ancestor.left > child.left ||
            ancestor.top > child.top ||
            ancestor.right < child.right ||
            ancestor.bottom < child.bottom
        ) {
            return false
        }
        if (ancestor.area < child.area) {
            return false
        }
        val maxRelativeArea = if (child.area > Long.MAX_VALUE / MAX_ANCESTOR_AREA_MULTIPLIER) {
            Long.MAX_VALUE
        } else {
            child.area * MAX_ANCESTOR_AREA_MULTIPLIER
        }
        if (ancestor.area > maxRelativeArea) {
            return false
        }

        val screenArea = input.screenWidth.toLong() * input.screenHeight.toLong()
        val maxScreenArea =
            screenArea / 100L * MAX_ANCESTOR_SCREEN_AREA_PERCENT +
                screenArea % 100L * MAX_ANCESTOR_SCREEN_AREA_PERCENT / 100L
        return ancestor.area <= maxScreenArea
    }

    private fun matchesViewId(
        actual: String,
        expected: String
    ): Boolean {
        val normalizedExpected = expected.trim()
        if (normalizedExpected.isEmpty()) {
            return false
        }
        if (normalizedExpected.contains('/')) {
            return actual == normalizedExpected
        }
        return actual.substringAfterLast('/') == normalizedExpected
    }

    private fun collectNormalizedLabels(node: UiNodeSnapshot): List<String> {
        return listOfNotNull(node.text, node.contentDescription)
            .asSequence()
            .filter { it.length <= MAX_RAW_LABEL_LENGTH }
            .map { normalizeLabel(it) }
            .filter { it.isNotBlank() }
            .distinct()
            .toList()
    }

    private fun normalizeLabel(value: String): String {
        return value
            .replace(invisibleCharactersRegex, "")
            .replace('（', '(')
            .replace('）', ')')
            .replace('Ｘ', 'X')
            .replace('ｘ', 'x')
            .replace(whitespaceRegex, " ")
            .trim()
    }

    private fun normalizeForMatch(value: String): String {
        return normalizeLabel(value)
            .replace(" ", "")
            .lowercase()
    }

    private fun buildPopupSignature(
        input: PopupScanInput,
        candidate: SkipCandidate,
        contextEvidence: String
    ): String {
        val activity = input.activityClassName
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: "unknown"
        val qx = (candidate.tapX.toLong() * SIGNATURE_GRID_DIVISOR / input.screenWidth)
            .coerceIn(0L, SIGNATURE_GRID_DIVISOR.toLong())
        val qy = (candidate.tapY.toLong() * SIGNATURE_GRID_DIVISOR / input.screenHeight)
            .coerceIn(0L, SIGNATURE_GRID_DIVISOR.toLong())
        return "${input.packageName}|$activity|$contextEvidence|${qx}x${qy}"
    }

    private fun isBetterMatch(
        candidate: CandidateMatch,
        previous: CandidateMatch
    ): Boolean {
        val a = candidate.candidate
        val b = previous.candidate
        if (a.score != b.score) {
            return a.score > b.score
        }
        if (a.node.windowLayer != b.node.windowLayer) {
            return a.node.windowLayer > b.node.windowLayer
        }
        if (a.node.isVisibleToUser != b.node.isVisibleToUser) {
            return a.node.isVisibleToUser
        }
        if (a.node.bounds.area != b.node.bounds.area) {
            return a.node.bounds.area < b.node.bounds.area
        }
        return a.node.nodeId < b.node.nodeId
    }
}

/**
 * 纯 Kotlin 弹窗消杀冷却与防死循环退避追踪器。
 *
 * 所有状态操作通过 @Synchronized 保证线程安全。
 */
class PopupCooldownTracker {

    companion object {
        private const val REPEAT_BACKOFF_WINDOW_MS = 6000L
        private const val REPEAT_BACKOFF_DURATION_MS = 30_000L
    }

    private data class PackageSessionState(
        var hitCount: Int = 0,
        var lastAttemptAtMs: Long? = null,
        var lastObservedAtMs: Long? = null,
        val lastSignatureAttemptAtMs: MutableMap<String, Long> = mutableMapOf(),
        val backoffUntilMs: MutableMap<String, Long> = mutableMapOf()
    )

    private val sessionsByPackage = mutableMapOf<String, PackageSessionState>()

    /**
     * 检查当前弹窗签名是否允许执行消杀。
     */
    @Synchronized
    fun canExterminate(
        packageName: String,
        signature: String,
        nowMs: Long,
        cooldownMs: Long = 2500L,
        maxHitsPerSession: Int = 3
    ): Boolean {
        if (
            packageName.isBlank() ||
            signature.isBlank() ||
            nowMs < 0L ||
            cooldownMs < 0L ||
            maxHitsPerSession <= 0
        ) {
            return false
        }

        if (DefaultSkipRules.isAlwaysExcludedPackage(packageName)) {
            return false
        }

        val state = sessionsByPackage[packageName] ?: return true

        val lastObserved = state.lastObservedAtMs
        if (lastObserved != null && nowMs < lastObserved) {
            return false
        }

        if (state.hitCount >= maxHitsPerSession) {
            return false
        }

        val lastAttempt = state.lastAttemptAtMs
        if (lastAttempt != null && nowMs - lastAttempt < cooldownMs) {
            return false
        }

        val normalizedSig = signature.trim()
        val backoffUntil = state.backoffUntilMs[normalizedSig]
        if (backoffUntil != null && nowMs < backoffUntil) {
            return false
        }

        return true
    }

    /**
     * 记录一次弹窗消杀尝试。
     *
     * 若同一 signature 在 6 秒内连续出现第 2 次，自动将其加入 30 秒静默退避表。
     */
    @Synchronized
    fun recordAttempt(
        packageName: String,
        signature: String,
        nowMs: Long
    ) {
        if (packageName.isBlank() || signature.isBlank() || nowMs < 0L) {
            return
        }

        if (DefaultSkipRules.isAlwaysExcludedPackage(packageName)) {
            return
        }

        val state = sessionsByPackage.getOrPut(packageName) { PackageSessionState() }
        val lastObserved = state.lastObservedAtMs
        if (lastObserved != null && nowMs < lastObserved) {
            return
        }

        val normalizedSig = signature.trim()
        val previousSigAttempt = state.lastSignatureAttemptAtMs[normalizedSig]
        if (previousSigAttempt != null && nowMs - previousSigAttempt <= REPEAT_BACKOFF_WINDOW_MS) {
            state.backoffUntilMs[normalizedSig] = nowMs + REPEAT_BACKOFF_DURATION_MS
        }

        state.lastSignatureAttemptAtMs[normalizedSig] = nowMs
        state.lastAttemptAtMs = nowMs
        state.lastObservedAtMs = nowMs
        if (state.hitCount < Int.MAX_VALUE) {
            state.hitCount += 1
        }
    }

    /**
     * 重置指定应用包名的会话冷却与命中计数状态。
     */
    @Synchronized
    fun resetForPackage(packageName: String) {
        sessionsByPackage.remove(packageName)
    }
}
