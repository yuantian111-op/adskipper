package com.adskipper.app.engine

import java.util.regex.PatternSyntaxException

/**
 * 纯 Kotlin 广告跳过匹配引擎。
 *
 * 引擎仅负责从不可变快照中产生决策，
 * 不读取平台节点，不持有 Android 对象，也不执行点击。
 *
 * 决策优先级：
 *
 * 1. 开屏广告 ViewId。
 * 2. 开屏广告完整文案及倒计时文案。
 * 3. 明确的广告弹窗关闭 ViewId 或关闭文案。
 *
 * 所有匹配方式都必须通过相同的几何、黑名单和应用策略守卫。
 *
 * 点击动作优先级：
 *
 * 1. 命中节点自身。
 * 2. 最多三层内符合安全约束的最近可点击祖先。
 * 3. 原始命中节点有效边界的中心坐标。
 *
 * 时间窗口、冷却及执行次数由 SplashSessionTracker 管理。
 */
class AdSkipMatcherEngine {

    companion object {

        private const val MIN_TARGET_EDGE_PX = 18

        private const val MAX_TARGET_WIDTH_PERCENT = 50

        private const val MAX_TARGET_HEIGHT_PERCENT = 16

        private const val MAX_LABEL_LENGTH = 14

        private const val MAX_ANCESTOR_DEPTH = 3

        private const val MAX_ANCESTOR_AREA_MULTIPLIER = 4L

        private const val MAX_ANCESTOR_SCREEN_AREA_PERCENT = 3

        private const val CORNER_HORIZONTAL_PERCENT = 30

        private const val CORNER_VERTICAL_PERCENT = 25

        private const val MAX_RULE_PRIORITY_BONUS = 300

        private const val SPLASH_VIEW_ID_BASE_SCORE = 3000

        private const val SPLASH_TEXT_BASE_SCORE = 2000

        private const val POPUP_VIEW_ID_BASE_SCORE = 1200

        private const val POPUP_TEXT_BASE_SCORE = 1000

        private const val CORNER_BONUS = 180

        private const val VISIBLE_BONUS = 35

        private const val NODE_CLICK_BONUS = 60

        private const val ANCESTOR_CLICK_BONUS = 35

        private const val MAX_WINDOW_LAYER_BONUS = 80

        private const val MAX_REGEX_LENGTH = 256

        private const val MAX_RAW_LABEL_LENGTH = 128

        private val whitespaceRegex = Regex("""[\s\p{Z}]+""")

        private val invisibleCharactersRegex = Regex(
            """[\u200B-\u200D\u2060\uFEFF]"""
        )

        /**
         * 仅允许使用内置、已审核的正则表达式。
         *
         * 用户自定义关键词始终按普通完整文本处理，
         * 不允许将其解释成任意正则表达式。
         */
        private val approvedRegexPatterns: Set<String> =
            DefaultSkipRules.builtInRules
                .asSequence()
                .filter { rule ->
                    rule.type == RuleType.SPLASH_TEXT &&
                        rule.pattern.startsWith(
                            DefaultSkipRules.REGEX_PREFIX
                        )
                }
                .map { rule -> rule.pattern }
                .toSet()

        /**
         * 内置正则只编译一次，避免高频扫描重复编译。
         */
        private val compiledRegexPatterns: Map<String, Regex> =
            buildMap {
                approvedRegexPatterns.forEach { pattern ->
                    val expression = pattern.removePrefix(
                        DefaultSkipRules.REGEX_PREFIX
                    )

                    if (expression.length <= MAX_REGEX_LENGTH) {
                        try {
                            put(
                                pattern,
                                Regex(
                                    expression,
                                    RegexOption.IGNORE_CASE
                                )
                            )
                        } catch (_: PatternSyntaxException) {
                            // 无效规则不参与匹配。
                        }
                    }
                }
            }

        /**
         * 即使资源 ID 匹配，也不允许自动点击的明确敏感文案。
         *
         * 这些词只用于目标节点及其祖先，不做全窗口模糊否决。
         */
        private val protectedTargetPhrases = listOf(
            "支付",
            "付款",
            "转账",
            "收款",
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
            "人脸识别",
            "指纹验证",
            "确认登录",
            "授权",
            "允许",
            "同意",
            "隐私",
            "权限",
            "安装",
            "下载",
            "删除",
            "卸载",
            "恢复出厂",
            "立即领取",
            "查看详情",
            "点击跳转",
            "点击下载",
            "摇一摇",
            "打开应用",
            "立即打开",
            "立即体验",
            "立即进入",
            "立即购买",
            "立即注册",
            "前往",
            "了解详情",
            "扭动",
            "滑动进入",
            "跳转"
        )

        /**
         * 高风险页面的类名关键词。
         *
         * 仅依据明确 Activity 名称进行判断，
         * 不使用普通布局类名推断 Activity。
         */
        private val protectedActivityKeywords = listOf(
            "paymentactivity",
            "payactivity",
            "cashieractivity",
            "checkoutactivity",
            "transferactivity",
            "passwordactivity",
            "permissionactivity",
            "grantpermissionsactivity",
            "authorizationactivity",
            "authactivity",
            "loginactivity",
            "signinactivity",
            "registeractivity",
            "privacyactivity",
            "verificationactivity",
            "verifyactivity",
            "faceverifyactivity",
            "realnameactivity",
            "installactivity",
            "packageinstalleractivity",
            "fingerprintactivity"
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
    }

    /**
     * 规则匹配结果。
     *
     * baseScore 决定规则所属的优先级层级，
     * 不直接使用规则 priority 作为最终分值，
     * 避免异常配置破坏三级评分顺序。
     */
    private data class RuleMatch(
        val ruleId: String,
        val label: String,
        val baseScore: Int,
        val priority: Int
    )

    /**
     * 已选定的动作及其实际目标。
     */
    private data class ActionTarget(
        val nodeId: Int,
        val actionType: SkipActionType
    )

    /**
     * 单次扫描预处理后的规则集合。
     */
    private data class PreparedRules(
        val splashTextRules: List<SkipRuleSpec>,
        val splashViewIdRules: List<SkipRuleSpec>,
        val popupTextRules: List<SkipRuleSpec>,
        val popupViewIdRules: List<SkipRuleSpec>,
        val blocklistPhrases: List<String>
    )

    /**
     * 对本次窗口扫描进行评估。
     *
     * @param input 单次扫描快照。
     * @param policy 当前应用策略。
     * @param rules 当前生效的规则集合。
     */
    fun evaluate(
        input: WindowScanInput,
        policy: AppSkipPolicy,
        rules: List<SkipRuleSpec>
    ): SkipDecision {
        if (DefaultSkipRules.isAlwaysExcludedPackage(input.packageName)) {
            return SkipDecision.SkippedByGuard(
                reason = "目标应用属于永久排除范围"
            )
        }

        if (policy.packageName != input.packageName) {
            return SkipDecision.SkippedByGuard(
                reason = "应用策略与当前窗口包名不一致"
            )
        }

        if (!policy.enabled) {
            return SkipDecision.SkippedByGuard(
                reason = "当前应用未启用自动跳过"
            )
        }

        if (input.screenWidth <= 0 || input.screenHeight <= 0) {
            return SkipDecision.SkippedByGuard(
                reason = "屏幕尺寸无效"
            )
        }

        if (input.nowMs < 0L) {
            return SkipDecision.SkippedByGuard(
                reason = "单调时钟值无效"
            )
        }

        if (isProtectedActivity(input.activityClassName)) {
            return SkipDecision.SkippedByGuard(
                reason = "当前页面属于敏感操作页面"
            )
        }

        val splashEnabled = input.inSplashWindow &&
            policy.splashWindowMs > 0L

        if (!splashEnabled && !policy.skipPopupAds) {
            return SkipDecision.SkippedByGuard(
                reason = "已超出开屏时间窗口且未启用广告弹窗跳过"
            )
        }

        if (input.nodes.isEmpty()) {
            return SkipDecision.NoMatch(
                reason = "当前窗口没有可用节点"
            )
        }

        val preparedRules = prepareRules(
            packageName = input.packageName,
            policy = policy,
            rules = rules,
            splashEnabled = splashEnabled
        )

        val nodesById = HashMap<Int, UiNodeSnapshot>(
            input.nodes.size
        )
        val childrenByParentId = HashMap<Int, MutableList<UiNodeSnapshot>>()

        for (node in input.nodes) {
            if (nodesById.put(node.nodeId, node) != null) {
                return SkipDecision.SkippedByGuard(
                    reason = "当前扫描存在重复节点标识"
                )
            }

            val parentId = node.parentId
            if (parentId != null) {
                childrenByParentId
                    .getOrPut(parentId) { mutableListOf() }
                    .add(node)
            }
        }

        var bestCandidate: SkipCandidate? = null
        var rejectedByGuard = false

        for (node in input.nodes) {
            val normalizedLabels = collectNormalizedLabels(node)

            val match = findBestRuleMatch(
                node = node,
                normalizedLabels = normalizedLabels,
                preparedRules = preparedRules
            ) ?: continue

            if (!node.isEnabled) {
                rejectedByGuard = true
                continue
            }

            if (isProtectedControl(node)) {
                rejectedByGuard = true
                continue
            }

            if (hasExcessiveLabelLength(node)) {
                rejectedByGuard = true
                continue
            }

            if (!isSafeTargetBounds(node.bounds, input)) {
                rejectedByGuard = true
                continue
            }

            if (
                isBlockedNode(
                    node = node,
                    blocklistPhrases = preparedRules.blocklistPhrases
                )
            ) {
                rejectedByGuard = true
                continue
            }

            if (
                hasUnsafeAncestorContext(
                    node = node,
                    nodesById = nodesById,
                    blocklistPhrases = preparedRules.blocklistPhrases
                )
            ) {
                rejectedByGuard = true
                continue
            }

            val actionTarget = resolveActionTarget(
                node = node,
                nodesById = nodesById,
                childrenByParentId = childrenByParentId,
                input = input,
                blocklistPhrases = preparedRules.blocklistPhrases
            )

            if (
                actionTarget.actionType == SkipActionType.GESTURE_TAP &&
                !node.isVisibleToUser
            ) {
                rejectedByGuard = true
                continue
            }

            val score = calculateScore(
                node = node,
                match = match,
                actionType = actionTarget.actionType,
                input = input
            )

            val candidate = SkipCandidate(
                node = node,
                clickTargetNodeId = actionTarget.nodeId,
                actionType = actionTarget.actionType,
                matchedRuleId = match.ruleId,
                matchedLabel = match.label.take(MAX_LABEL_LENGTH),
                score = score,
                tapX = node.bounds.centerX,
                tapY = node.bounds.centerY
            )

            val previous = bestCandidate

            if (
                previous == null ||
                isBetterCandidate(candidate, previous)
            ) {
                bestCandidate = candidate
            }
        }

        val selected = bestCandidate

        return when {
            selected != null -> {
                SkipDecision.Hit(selected)
            }

            rejectedByGuard -> {
                SkipDecision.SkippedByGuard(
                    reason = "匹配目标未通过防误触安全校验"
                )
            }

            else -> {
                SkipDecision.NoMatch(
                    reason = "未发现符合规则的广告跳过目标"
                )
            }
        }
    }

    /**
     * 过滤停用规则和不属于当前应用的规则，
     * 同时合并应用级自定义关键词与资源 ID。
     */
    private fun prepareRules(
        packageName: String,
        policy: AppSkipPolicy,
        rules: List<SkipRuleSpec>,
        splashEnabled: Boolean
    ): PreparedRules {
        val splashTextRules = mutableListOf<SkipRuleSpec>()
        val splashViewIdRules = mutableListOf<SkipRuleSpec>()
        val popupTextRules = mutableListOf<SkipRuleSpec>()
        val popupViewIdRules = mutableListOf<SkipRuleSpec>()
        val blocklistPhrases = linkedSetOf<String>()

        for (rule in rules) {
            if (!rule.enabled) {
                continue
            }

            if (rule.id.isBlank() || rule.pattern.isBlank()) {
                continue
            }

            if (
                rule.packageScope != null &&
                rule.packageScope != packageName
            ) {
                continue
            }

            when (rule.type) {
                RuleType.SPLASH_TEXT -> {
                    if (splashEnabled) {
                        splashTextRules.add(rule)
                    }
                }

                RuleType.SPLASH_VIEW_ID -> {
                    if (splashEnabled) {
                        splashViewIdRules.add(rule)
                    }
                }

                RuleType.POPUP_AD_VIEW_ID -> {
                    if (policy.skipPopupAds) {
                        popupViewIdRules.add(rule)
                    }
                }

                RuleType.POPUP_AD_CLOSE_TEXT -> {
                    if (policy.skipPopupAds) {
                        popupTextRules.add(rule)
                    }
                }

                RuleType.BLOCKLIST_PHRASE -> {
                    val phrase = normalizeForBlocklist(rule.pattern)

                    if (phrase.isNotBlank()) {
                        blocklistPhrases.add(phrase)
                    }
                }
            }
        }

        if (splashEnabled) {
            policy.customKeywords
                .asSequence()
                .map { keyword -> normalizeLabel(keyword) }
                .filter { keyword ->
                    keyword.isNotBlank() &&
                        keyword.length <= MAX_LABEL_LENGTH &&
                        !keyword.startsWith(
                            DefaultSkipRules.REGEX_PREFIX,
                            ignoreCase = true
                        )
                }
                .distinct()
                .forEach { keyword ->
                    splashTextRules.add(
                        SkipRuleSpec(
                            id = "custom.splash.text.$packageName.$keyword",
                            type = RuleType.SPLASH_TEXT,
                            pattern = keyword,
                            packageScope = packageName,
                            priority = 250,
                            description = "应用自定义跳过关键词",
                            isBuiltIn = false
                        )
                    )
                }

            policy.customViewIds
                .asSequence()
                .map { viewId -> viewId.trim() }
                .filter { viewId ->
                    viewId.isNotBlank() &&
                        viewId.length <= 256
                }
                .distinct()
                .forEach { viewId ->
                    splashViewIdRules.add(
                        SkipRuleSpec(
                            id = "custom.splash.view_id.$packageName.$viewId",
                            type = RuleType.SPLASH_VIEW_ID,
                            pattern = viewId,
                            packageScope = packageName,
                            priority = 260,
                            description = "应用自定义跳过控件",
                            isBuiltIn = false
                        )
                    )
                }
        }

        val ruleComparator = compareByDescending<SkipRuleSpec> {
            it.priority
        }.thenBy {
            it.id
        }

        return PreparedRules(
            splashTextRules = splashTextRules.sortedWith(
                ruleComparator
            ),
            splashViewIdRules = splashViewIdRules.sortedWith(
                ruleComparator
            ),
            popupTextRules = popupTextRules.sortedWith(
                ruleComparator
            ),
            popupViewIdRules = popupViewIdRules.sortedWith(
                ruleComparator
            ),
            blocklistPhrases = blocklistPhrases.toList()
        )
    }

    /**
     * 按规则层级寻找当前节点的最高优先级命中。
     */
    private fun findBestRuleMatch(
        node: UiNodeSnapshot,
        normalizedLabels: List<String>,
        preparedRules: PreparedRules
    ): RuleMatch? {
        val viewId = node.viewIdResourceName
            ?.trim()
            ?.takeIf { it.isNotEmpty() }

        if (viewId != null) {
            val splashViewIdRule = preparedRules.splashViewIdRules
                .firstOrNull { rule ->
                    matchesViewId(
                        actual = viewId,
                        expected = rule.pattern
                    )
                }

            if (splashViewIdRule != null) {
                return RuleMatch(
                    ruleId = splashViewIdRule.id,
                    label = normalizedLabels.firstOrNull()
                        ?: viewId.substringAfterLast('/'),
                    baseScore = SPLASH_VIEW_ID_BASE_SCORE,
                    priority = splashViewIdRule.priority
                )
            }
        }

        findTextMatch(
            labels = normalizedLabels,
            rules = preparedRules.splashTextRules,
            baseScore = SPLASH_TEXT_BASE_SCORE
        )?.let { match ->
            return match
        }

        if (viewId != null) {
            val popupViewIdRule = preparedRules.popupViewIdRules
                .firstOrNull { rule ->
                    matchesViewId(
                        actual = viewId,
                        expected = rule.pattern
                    )
                }

            if (popupViewIdRule != null) {
                return RuleMatch(
                    ruleId = popupViewIdRule.id,
                    label = normalizedLabels.firstOrNull()
                        ?: viewId.substringAfterLast('/'),
                    baseScore = POPUP_VIEW_ID_BASE_SCORE,
                    priority = popupViewIdRule.priority
                )
            }
        }

        return findTextMatch(
            labels = normalizedLabels,
            rules = preparedRules.popupTextRules,
            baseScore = POPUP_TEXT_BASE_SCORE
        )
    }

    /**
     * 普通文本采用完整匹配，避免把包含“跳过”的整句说明
     * 或其他业务按钮误认为广告跳过按钮。
     */
    private fun findTextMatch(
        labels: List<String>,
        rules: List<SkipRuleSpec>,
        baseScore: Int
    ): RuleMatch? {
        if (labels.isEmpty() || rules.isEmpty()) {
            return null
        }

        for (rule in rules) {
            for (label in labels) {
                if (label.length > MAX_LABEL_LENGTH) {
                    continue
                }

                val matched = if (
                    rule.pattern.startsWith(
                        DefaultSkipRules.REGEX_PREFIX
                    )
                ) {
                    val regex = compiledRegexPatterns[rule.pattern]

                    rule.isBuiltIn &&
                        regex != null &&
                        regex.matches(label)
                } else {
                    normalizeLabel(rule.pattern).equals(
                        other = label,
                        ignoreCase = true
                    )
                }

                if (matched) {
                    return RuleMatch(
                        ruleId = rule.id,
                        label = label,
                        baseScore = baseScore,
                        priority = rule.priority
                    )
                }
            }
        }

        return null
    }

    /**
     * 资源 ID 使用精确匹配。
     *
     * 短 ID：
     * skip_btn 可以匹配 com.example:id/skip_btn。
     *
     * 完整 ID：
     * com.example:id/skip_btn 只能匹配对应完整 ID。
     *
     * 不使用 contains 或 endsWith 进行模糊匹配，
     * 避免 not_skip_btn、skip_btn_banner 等控件误命中。
     */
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

    /**
     * 从 text 与 contentDescription 中提取规范化文案。
     *
     * 任一字段可以独立命中规则，
     * 任一字段中的敏感文案也可以独立否决目标。
     */
    private fun collectNormalizedLabels(
        node: UiNodeSnapshot
    ): List<String> {
        return listOfNotNull(
            node.text,
            node.contentDescription
        )
            .asSequence()
            .filter { label ->
                label.length <= MAX_RAW_LABEL_LENGTH
            }
            .map { label -> normalizeLabel(label) }
            .filter { label -> label.isNotBlank() }
            .distinct()
            .toList()
    }

    /**
     * 规范化空白字符、常见全角字符及不可见字符。
     */
    private fun normalizeLabel(value: String): String {
        return value
            .replace(invisibleCharactersRegex, "")
            .replace('（', '(')
            .replace('）', ')')
            .replace('Ｓ', 'S')
            .replace('ｓ', 's')
            .map { character ->
                if (character in '０'..'９') {
                    '0' + (character - '０')
                } else {
                    character
                }
            }
            .joinToString(separator = "")
            .replace(whitespaceRegex, " ")
            .trim()
    }

    /**
     * 黑名单额外忽略空白字符，避免通过插入空格绕过保护短语。
     */
    private fun normalizeForBlocklist(value: String): String {
        return normalizeLabel(value)
            .replace(" ", "")
            .lowercase()
    }

    /**
     * 对目标节点的两个文本字段分别进行长度限制。
     *
     * 资源 ID 命中不会绕过长度守卫。
     */
    private fun hasExcessiveLabelLength(
        node: UiNodeSnapshot
    ): Boolean {
        return listOfNotNull(
            node.text,
            node.contentDescription
        ).any { label ->
            label.length > MAX_RAW_LABEL_LENGTH ||
                normalizeLabel(label).length > MAX_LABEL_LENGTH
        }
    }

    /**
     * 目标必须满足屏幕内、小按钮尺寸及非空边界要求。
     *
     * 使用 Long 进行百分比计算，避免 Int 乘法溢出。
     */
    private fun isSafeTargetBounds(
        bounds: ScreenBounds,
        input: WindowScanInput
    ): Boolean {
        if (
            !bounds.isValidIn(
                screenW = input.screenWidth,
                screenH = input.screenHeight
            )
        ) {
            return false
        }

        if (
            bounds.width < MIN_TARGET_EDGE_PX ||
            bounds.height < MIN_TARGET_EDGE_PX
        ) {
            return false
        }

        val widthWithinLimit =
            bounds.width.toLong() * 100L <=
                input.screenWidth.toLong() * MAX_TARGET_WIDTH_PERCENT

        val heightWithinLimit =
            bounds.height.toLong() * 100L <=
                input.screenHeight.toLong() * MAX_TARGET_HEIGHT_PERCENT

        return widthWithinLimit && heightWithinLimit
    }

    /**
     * 敏感 Activity 守卫。
     */
    private fun isProtectedActivity(
        activityClassName: String?
    ): Boolean {
        val className = activityClassName
            ?.trim()
            ?.lowercase()
            ?.takeIf { it.isNotEmpty() }
            ?: return false

        return protectedActivityKeywords.any { keyword ->
            className.contains(keyword)
        }
    }

    /**
     * 不允许将输入框、开关、选择框等交互控件作为广告按钮。
     */
    private fun isProtectedControl(
        node: UiNodeSnapshot
    ): Boolean {
        val className = node.className
            ?.lowercase()
            ?: return false

        return protectedControlKeywords.any { keyword ->
            className.contains(keyword)
        }
    }

    /**
     * 对目标自身的文本及无障碍描述执行保护短语检查。
     */
    private fun isBlockedNode(
        node: UiNodeSnapshot,
        blocklistPhrases: List<String>
    ): Boolean {
        val labels = listOfNotNull(
            node.text,
            node.contentDescription
        )

        for (label in labels) {
            if (label.isBlank()) {
                continue
            }

            if (label.length > MAX_RAW_LABEL_LENGTH) {
                return true
            }

            val normalized = normalizeForBlocklist(label)

            if (
                blocklistPhrases.any { phrase ->
                    normalized.contains(phrase)
                }
            ) {
                return true
            }

            if (
                protectedTargetPhrases.any { phrase ->
                    normalized.contains(phrase)
                }
            ) {
                return true
            }
        }

        return false
    }

    /**
     * 检查原始节点周围的祖先语义。
     *
     * 即使原始节点自身可点击，也不能绕过父容器中的保护文案。
     *
     * 遇到跨窗口、循环引用等异常关系时采用安全失败策略。
     * 对缺失的父节点快照则停止上溯，不假设父节点存在。
     */
    private fun hasUnsafeAncestorContext(
        node: UiNodeSnapshot,
        nodesById: Map<Int, UiNodeSnapshot>,
        blocklistPhrases: List<String>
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

            if (
                isBlockedNode(
                    node = parent,
                    blocklistPhrases = blocklistPhrases
                )
            ) {
                return true
            }

            current = parent
        }

        return false
    }

    /**
     * 优先使用节点语义点击。
     *
     * 原始节点不可点击时，寻找最近的安全可点击祖先。
     * 找不到时使用原始目标边界中心作为手势候选。
     */
    private fun resolveActionTarget(
        node: UiNodeSnapshot,
        nodesById: Map<Int, UiNodeSnapshot>,
        childrenByParentId: Map<Int, List<UiNodeSnapshot>>,
        input: WindowScanInput,
        blocklistPhrases: List<String>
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

            if (parent.windowLayer != node.windowLayer) {
                break
            }

            if (!parent.isEnabled) {
                break
            }

            if (
                parent.isClickable &&
                !isProtectedControl(parent) &&
                !hasExcessiveLabelLength(parent) &&
                !isBlockedNode(
                    node = parent,
                    blocklistPhrases = blocklistPhrases
                ) &&
                isSafeAncestorBounds(
                    ancestor = parent.bounds,
                    child = node.bounds,
                    input = input
                ) &&
                !hasUnsafeDescendantRedirectContext(
                    ancestor = parent,
                    excludedNodeId = node.nodeId,
                    childrenByParentId = childrenByParentId,
                    blocklistPhrases = blocklistPhrases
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

    /**
     * 校验可点击祖先子树内是否混杂广告跳转引导文案，
     * 防止点击跳过按钮父容器时反点进广告复合热区。
     */
    private fun hasUnsafeDescendantRedirectContext(
        ancestor: UiNodeSnapshot,
        excludedNodeId: Int,
        childrenByParentId: Map<Int, List<UiNodeSnapshot>>,
        blocklistPhrases: List<String>
    ): Boolean {
        val queue = ArrayList<UiNodeSnapshot>()
        val visited = HashSet<Int>()
        visited.add(ancestor.nodeId)
        queue.add(ancestor)

        var index = 0
        while (index < queue.size) {
            val current = queue[index++]
            val children = childrenByParentId[current.nodeId] ?: continue

            for (child in children) {
                if (!visited.add(child.nodeId)) {
                    return true
                }

                if (child.windowLayer != ancestor.windowLayer) {
                    return true
                }

                if (
                    child.nodeId != excludedNodeId &&
                    isBlockedNode(
                        node = child,
                        blocklistPhrases = blocklistPhrases
                    )
                ) {
                    return true
                }

                queue.add(child)
            }
        }

        return false
    }

    /**
     * 祖先节点额外受到包含关系、面积比例及屏幕占比约束，
     * 防止将整张广告、整屏容器或商品卡片作为点击目标。
     */
    private fun isSafeAncestorBounds(
        ancestor: ScreenBounds,
        child: ScreenBounds,
        input: WindowScanInput
    ): Boolean {
        if (!isSafeTargetBounds(ancestor, input)) {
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

        val maximumRelativeArea = if (
            child.area > Long.MAX_VALUE / MAX_ANCESTOR_AREA_MULTIPLIER
        ) {
            Long.MAX_VALUE
        } else {
            child.area * MAX_ANCESTOR_AREA_MULTIPLIER
        }

        if (ancestor.area > maximumRelativeArea) {
            return false
        }

        val screenArea =
            input.screenWidth.toLong() * input.screenHeight.toLong()

        val maximumScreenArea =
            screenArea / 100L * MAX_ANCESTOR_SCREEN_AREA_PERCENT +
                screenArea % 100L *
                MAX_ANCESTOR_SCREEN_AREA_PERCENT / 100L

        return ancestor.area <= maximumScreenArea
    }

    /**
     * 分层评分。
     *
     * 各项奖励均具有明确上限，
     * 确保不会因为规则优先级、窗口层级或角落奖励
     * 破坏开屏资源 ID、开屏文案、弹窗关闭的总体顺序。
     */
    private fun calculateScore(
        node: UiNodeSnapshot,
        match: RuleMatch,
        actionType: SkipActionType,
        input: WindowScanInput
    ): Int {
        var score = match.baseScore

        score += match.priority.coerceIn(
            minimumValue = 0,
            maximumValue = MAX_RULE_PRIORITY_BONUS
        )

        if (isInCorner(node.bounds, input)) {
            score += CORNER_BONUS
        }

        if (node.isVisibleToUser) {
            score += VISIBLE_BONUS
        }

        score += when (actionType) {
            SkipActionType.NODE_CLICK -> NODE_CLICK_BONUS
            SkipActionType.ANCESTOR_CLICK -> ANCESTOR_CLICK_BONUS
            SkipActionType.GESTURE_TAP -> 0
        }

        score += node.windowLayer.coerceIn(
            minimumValue = 0,
            maximumValue = MAX_WINDOW_LAYER_BONUS
        )

        return score
    }

    /**
     * 判断目标中心是否位于屏幕四角区域。
     *
     * 四角仅用于评分加权，不作为强制命中条件。
     */
    private fun isInCorner(
        bounds: ScreenBounds,
        input: WindowScanInput
    ): Boolean {
        val centerX = bounds.centerX.toLong()
        val centerY = bounds.centerY.toLong()

        val screenWidth = input.screenWidth.toLong()
        val screenHeight = input.screenHeight.toLong()

        val nearHorizontalEdge =
            centerX * 100L <=
                screenWidth * CORNER_HORIZONTAL_PERCENT ||
                centerX * 100L >=
                screenWidth * (100 - CORNER_HORIZONTAL_PERCENT)

        val nearVerticalEdge =
            centerY * 100L <=
                screenHeight * CORNER_VERTICAL_PERCENT ||
                centerY * 100L >=
                screenHeight * (100 - CORNER_VERTICAL_PERCENT)

        return nearHorizontalEdge && nearVerticalEdge
    }

    /**
     * 同分候选采用稳定且可重复的决胜顺序。
     *
     * 避免节点遍历顺序变化导致候选目标反复切换。
     */
    private fun isBetterCandidate(
        candidate: SkipCandidate,
        previous: SkipCandidate
    ): Boolean {
        if (candidate.score != previous.score) {
            return candidate.score > previous.score
        }

        if (candidate.node.windowLayer != previous.node.windowLayer) {
            return candidate.node.windowLayer > previous.node.windowLayer
        }

        if (
            candidate.node.isVisibleToUser !=
            previous.node.isVisibleToUser
        ) {
            return candidate.node.isVisibleToUser
        }

        if (candidate.node.bounds.area != previous.node.bounds.area) {
            return candidate.node.bounds.area < previous.node.bounds.area
        }

        if (candidate.node.depth != previous.node.depth) {
            return candidate.node.depth > previous.node.depth
        }

        return candidate.node.nodeId < previous.node.nodeId
    }
}
