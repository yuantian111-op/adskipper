package com.adskipper.app.engine

/**
 * 持久化保存的上次成功跳过坐标与屏幕上下文。
 */
data class SavedSkipCoordinate(
    val x: Int,
    val y: Int,
    val screenWidth: Int,
    val screenHeight: Int,
    val splashActivityShortName: String?,
    val updatedAtMs: Long
) {

    fun isCompatibleWith(
        currentWidth: Int,
        currentHeight: Int
    ): Boolean {
        return currentWidth > 0 &&
            currentHeight > 0 &&
            x in 1 until currentWidth &&
            y in 1 until currentHeight &&
            screenWidth == currentWidth &&
            screenHeight == currentHeight
    }
}

enum class ShieldDismissReason {
    SKIP_EXECUTED,
    MAIN_PAGE_DETECTED,
    TIMEOUT,
    APP_SWITCHED,
    DISABLED
}

/**
 * 纯 Kotlin 无感开屏幕布与安全记忆预击决策策略。
 */
class SplashShieldPolicy {

    private val lastBackgroundedAtByPackage = mutableMapOf<String, Long>()

    @Synchronized
    fun onPackageBackgrounded(
        packageName: String,
        nowMs: Long
    ) {
        val normalized = packageName.trim()
        if (normalized.isEmpty() || nowMs < 0L) {
            return
        }
        lastBackgroundedAtByPackage[normalized] = nowMs
    }

    fun isExplicitSplashActivity(activityClassName: String?): Boolean {
        val shortName = extractActivityShortName(activityClassName)
        return containsAnyKeyword(shortName, SPLASH_KEYWORDS)
    }

    /**
     * 判断节点快照中是否已呈现正常应用主页导航特征（如底部多个 Tab 栏）。
     */
    fun hasMainNavigationContent(nodes: List<UiNodeSnapshot>): Boolean {
        if (nodes.isEmpty()) {
            return false
        }

        val matchedTabs = HashSet<String>(4)
        for (node in nodes) {
            val rawText = node.text?.trim().orEmpty()
            val rawDesc = node.contentDescription?.trim().orEmpty()

            val hitFromText = matchMainTabKeyword(rawText)
            if (hitFromText != null) {
                matchedTabs.add(hitFromText)
            } else {
                val hitFromDesc = matchMainTabKeyword(rawDesc)
                if (hitFromDesc != null) {
                    matchedTabs.add(hitFromDesc)
                }
            }

            if (matchedTabs.size >= 2) {
                return true
            }
        }
        return false
    }

    /**
     * 仅在真正跨应用进入目标包名时调用，判断本次切入是否应拉起无感开屏幕布。
     */
    @Synchronized
    fun shouldRaiseShieldOnAppEnter(
        packageName: String,
        activityClassName: String?,
        nowMs: Long,
        shieldEnabled: Boolean,
        policyEnabled: Boolean,
        reentryGapMs: Long = DEFAULT_REENTRY_GAP_MS
    ): Boolean {
        if (!shieldEnabled || !policyEnabled) {
            return false
        }

        val normalizedPackage = packageName.trim()
        if (normalizedPackage.isEmpty() || nowMs < 0L) {
            return false
        }

        val shortName = extractActivityShortName(activityClassName)

        if (containsAnyKeyword(shortName, SPLASH_KEYWORDS)) {
            return true
        }

        val lastBackgroundedAt = lastBackgroundedAtByPackage[normalizedPackage]
        val exceededReentryGap = if (lastBackgroundedAt == null) {
            true
        } else {
            val elapsedSinceBackground = nowMs - lastBackgroundedAt
            elapsedSinceBackground > reentryGapMs
        }

        if (!exceededReentryGap) {
            return false
        }

        return !containsAnyKeyword(shortName, BUSINESS_SECONDARY_KEYWORDS)
    }

    /**
     * 判断无感幕布是否应立即提前撤除（发现主页导航、已加载正常业务内容且无广告候选）。
     */
    fun shouldDismissEarly(
        activityClassName: String?,
        nodeCount: Int,
        elapsedSinceShieldMs: Long,
        hasAdCandidate: Boolean,
        hasMainNavigation: Boolean = false
    ): Boolean {
        if (hasAdCandidate) {
            return false
        }

        val shortName = extractActivityShortName(activityClassName)
        if (containsAnyKeyword(shortName, SPLASH_KEYWORDS)) {
            return false
        }

        if (hasMainNavigation) {
            return true
        }

        if (
            containsAnyKeyword(shortName, MAIN_PAGE_KEYWORDS) &&
            elapsedSinceShieldMs >= MAIN_PAGE_EARLY_DISMISS_MIN_MS &&
            nodeCount >= MAIN_PAGE_EARLY_DISMISS_MIN_NODES
        ) {
            return true
        }

        return elapsedSinceShieldMs >= GENERIC_EARLY_DISMISS_MIN_MS &&
            nodeCount >= GENERIC_EARLY_DISMISS_MIN_NODES
    }

    /**
     * 严格守卫下的坐标记忆预击判定：
     * 仅允许在明确独立的开屏 Activity 且当前为空壳节点（nodeCount <= 8、无主页导航）时触发，
     * 彻底杜绝在 MainActivityV2 等宿主主页误点底部「我的/个人中心」等导航按钮。
     */
    fun shouldTriggerMemoryTap(
        saved: SavedSkipCoordinate?,
        currentActivityClassName: String?,
        screenWidth: Int,
        screenHeight: Int,
        elapsedSinceEnterMs: Long,
        alreadyMemoryTapped: Boolean,
        turboMemoryEnabled: Boolean,
        nodeCount: Int = 0,
        hasMainNavigation: Boolean = false
    ): Boolean {
        if (
            !turboMemoryEnabled ||
            alreadyMemoryTapped ||
            hasMainNavigation ||
            nodeCount > MEMORY_TAP_MAX_NODE_COUNT ||
            saved == null ||
            !saved.isCompatibleWith(screenWidth, screenHeight) ||
            elapsedSinceEnterMs !in MEMORY_TAP_MIN_ELAPSED_MS..MEMORY_TAP_MAX_ELAPSED_MS
        ) {
            return false
        }

        val currentShortName = extractActivityShortName(currentActivityClassName)
        if (!containsAnyKeyword(currentShortName, SPLASH_KEYWORDS)) {
            return false
        }

        val savedShortName = saved.splashActivityShortName
        if (savedShortName.isNullOrBlank()) {
            return true
        }

        return currentShortName != null &&
            currentShortName.equals(savedShortName.trim(), ignoreCase = true)
    }

    fun isTurboSprintPhase(
        elapsedSinceEnterMs: Long
    ): Boolean {
        return elapsedSinceEnterMs in 0L..TURBO_SPRINT_MAX_ELAPSED_MS
    }

    private fun matchMainTabKeyword(raw: String): String? {
        if (raw.isEmpty() || raw.length > 20) {
            return null
        }

        val head = raw.substringBefore(',').substringBefore('，').trim()
        if (head.isEmpty() || head.length > 6) {
            return null
        }

        return MAIN_TAB_LABELS.firstOrNull { it == head }
    }

    private fun containsAnyKeyword(
        text: String?,
        keywords: List<String>
    ): Boolean {
        if (text.isNullOrBlank()) {
            return false
        }

        for (keyword in keywords) {
            if (text.contains(keyword, ignoreCase = true)) {
                return true
            }
        }

        return false
    }

    companion object {

        private const val DEFAULT_REENTRY_GAP_MS = 2500L

        private const val MAIN_PAGE_EARLY_DISMISS_MIN_MS = 120L
        private const val MAIN_PAGE_EARLY_DISMISS_MIN_NODES = 16

        private const val GENERIC_EARLY_DISMISS_MIN_MS = 320L
        private const val GENERIC_EARLY_DISMISS_MIN_NODES = 28

        private const val MEMORY_TAP_MIN_ELAPSED_MS = 140L
        private const val MEMORY_TAP_MAX_ELAPSED_MS = 1200L
        private const val MEMORY_TAP_MAX_NODE_COUNT = 8

        private const val TURBO_SPRINT_MAX_ELAPSED_MS = 1800L

        private val SPLASH_KEYWORDS = listOf(
            "splash",
            "launch",
            "welcome",
            "boot",
            "advert",
            "adactivity",
            "guide",
            "start",
            "loading",
            "entry",
            "init"
        )

        private val BUSINESS_SECONDARY_KEYWORDS = listOf(
            "chat",
            "setting",
            "detail",
            "search",
            "pay",
            "checkout",
            "order",
            "login",
            "verify",
            "video",
            "story",
            "player",
            "live",
            "comment",
            "profile",
            "mine",
            "user",
            "message",
            "browser",
            "webview",
            "article",
            "reader",
            "music",
            "gallery",
            "camera"
        )

        private val MAIN_PAGE_KEYWORDS = listOf(
            "mainactivity",
            "homeactivity",
            "maintab",
            "indexactivity",
            "homefragment"
        )

        private val MAIN_TAB_LABELS = listOf(
            "首页",
            "推荐",
            "动态",
            "发现",
            "消息",
            "我的",
            "购物车",
            "会员购",
            "分类",
            "关注",
            "通讯录",
            "朋友",
            "书架",
            "热门",
            "频道"
        )

        fun extractActivityShortName(
            activityClassName: String?
        ): String? {
            if (activityClassName.isNullOrBlank()) {
                return null
            }

            val trimmed = activityClassName.trim()
            if (trimmed.isEmpty()) {
                return null
            }

            val afterSlash = trimmed.substringAfterLast('/')
            val shortName = afterSlash.substringAfterLast('.').trim()
            return shortName.takeIf { it.isNotEmpty() }
        }
    }
}
