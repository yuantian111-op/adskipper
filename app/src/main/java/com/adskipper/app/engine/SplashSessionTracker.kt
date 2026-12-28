package com.adskipper.app.engine

/**
 * 纯 Kotlin 开屏会话状态机。
 *
 * 时间参数统一使用单调时钟毫秒值。
 *
 * 状态约定：
 *
 * 1. 只有窗口状态变化事件可以开启新的应用会话。
 * 2. 同一包名下的 Activity 切换不会重置开屏起点。
 * 3. 窗口内容变化事件不覆盖 Activity，也不延长开屏窗口。
 * 4. 不同包名之间的内容变化事件不会抢占当前会话。
 * 5. 应用切换后清空上一会话的执行次数和冷却记录。
 * 6. 只有明确执行成功后才调用 recordSkipExecuted。
 *
 * 所有公开状态方法使用同步保护。
 *
 * 调用方仍应串行执行“判断、平台操作、记录”流程，
 * 避免多个执行任务同时通过尚未记录的冷却检查。
 */
class SplashSessionTracker {

    companion object {

        private val ordinaryViewClassPrefixes = listOf(
            "android.view.",
            "android.widget.",
            "android.webkit.",
            "android.app.dialog",
            "android.app.alertdialog",
            "android.inputmethodservice.",
            "androidx.recyclerview.",
            "androidx.constraintlayout.",
            "androidx.coordinatorlayout.",
            "androidx.drawerlayout.",
            "androidx.viewpager.",
            "androidx.viewpager2.",
            "androidx.compose.ui.platform.androidcomposeview",
            "com.google.android.material."
        )

        private val ordinaryViewClassNames = setOf(
            "view",
            "viewgroup",
            "framelayout",
            "linearlayout",
            "relativelayout",
            "constraintlayout",
            "coordinatorlayout",
            "drawerlayout",
            "recyclerview",
            "scrollview",
            "horizontalscrollview",
            "textview",
            "imageview",
            "button",
            "edittext",
            "webview",
            "surfaceview",
            "textureview",
            "decorview",
            "dialog",
            "alertdialog",
            "popupwindow",
            "androidcomposeview"
        )
    }

    private var activePackageName: String? = null

    private var activeActivityName: String? = null

    private var splashStartedAtMs: Long? = null

    private var lastObservedAtMs: Long? = null

    private var lastSkipExecutedAtMs: Long? = null

    private var executedSkipCount: Int = 0

    private val lastExecutionByTarget = mutableMapOf<String, Long>()

    /**
     * 接收窗口状态变化事件。
     *
     * 切换包名时开启新会话。
     * 同一应用收到重复事件时不刷新开屏起点。
     *
     * activityClassName 应优先由平台采集层确认真实性。
     * 本状态机额外过滤常见布局、控件、弹窗类名。
     */
    @Synchronized
    fun onWindowStateChanged(
        packageName: String,
        activityClassName: String?,
        nowMs: Long
    ) {
        if (!isValidPackageName(packageName) || nowMs < 0L) {
            return
        }

        if (isOutOfOrder(nowMs)) {
            return
        }

        val changedPackage = activePackageName != packageName

        if (changedPackage) {
            activePackageName = packageName
            activeActivityName = null
            splashStartedAtMs = nowMs
            lastSkipExecutedAtMs = null
            executedSkipCount = 0
            lastExecutionByTarget.clear()
        }

        val activityName = normalizeActivityName(
            packageName = packageName,
            activityClassName = activityClassName
        )

        if (activityName != null) {
            activeActivityName = activityName
        }

        lastObservedAtMs = nowMs
    }

    /**
     * 接收窗口内容变化事件。
     *
     * 不更改包名，不更改 Activity，
     * 不刷新会话起点，不清除冷却状态。
     *
     * 非当前包名的内容事件可能来自悬浮窗、
     * 系统组件或延迟到达的旧窗口，直接忽略。
     */
    @Synchronized
    fun onWindowContentChanged(
        packageName: String,
        nowMs: Long
    ) {
        if (packageName != activePackageName) {
            return
        }

        if (nowMs < 0L || isOutOfOrder(nowMs)) {
            return
        }

        lastObservedAtMs = nowMs
    }

    /**
     * 当前由窗口状态事件确认的包名。
     */
    @Synchronized
    fun currentPackageName(): String? {
        return activePackageName
    }

    /**
     * 当前可信 Activity 类名。
     *
     * 仅在当前包名内保留，
     * 切换到其他应用后不会泄漏上一应用的 Activity。
     */
    @Synchronized
    fun currentActivityName(): String? {
        return activeActivityName
    }

    /**
     * 判断是否处于有效开屏窗口。
     *
     * 窗口采用左闭右开区间：
     *
     * startedAtMs <= nowMs < startedAtMs + splashWindowMs
     *
     * 使用差值计算，避免起点与时间窗口相加发生 Long 溢出。
     */
    @Synchronized
    fun isInSplashWindow(
        packageName: String,
        splashWindowMs: Long,
        nowMs: Long
    ): Boolean {
        if (packageName != activePackageName) {
            return false
        }

        if (splashWindowMs <= 0L || nowMs < 0L) {
            return false
        }

        if (isOutOfOrder(nowMs)) {
            return false
        }

        val startedAt = splashStartedAtMs ?: return false

        if (nowMs < startedAt) {
            return false
        }

        return nowMs - startedAt < splashWindowMs
    }

    /**
     * 检测到已进入正常应用主页时，提前结束当前会话的开屏识别窗口。
     */
    @Synchronized
    fun endSplashWindow(packageName: String) {
        if (packageName == activePackageName) {
            splashStartedAtMs = null
        }
    }

    /**
     * 判断当前会话是否允许尝试执行跳过。
     *
     * 同时执行以下检查：
     *
     * 1. 包名必须属于当前会话。
     * 2. 永久排除应用不得执行。
     * 3. 时间值和目标标识必须有效。
     * 4. 当前会话执行次数不得达到上限。
     * 5. 同一应用的连续点击必须满足全局冷却。
     * 6. 同一目标必须满足目标级冷却。
     *
     * 此方法只读取状态，不提前消耗执行次数。
     *
     * 默认冷却为 900 毫秒，
     * 默认每次应用会话最多执行两次跳过。
     *
     * 开屏窗口是否有效由 isInSplashWindow 单独判断，
     * 以便调用方对开启弹窗跳过的应用使用独立策略。
     */
    @Synchronized
    fun canExecuteSkip(
        packageName: String,
        targetKey: String,
        nowMs: Long,
        cooldownMs: Long = 900L,
        maxSkipsPerSplash: Int = 2
    ): Boolean {
        if (packageName != activePackageName) {
            return false
        }

        if (DefaultSkipRules.isAlwaysExcludedPackage(packageName)) {
            return false
        }

        if (targetKey.isBlank()) {
            return false
        }

        if (
            nowMs < 0L ||
            cooldownMs < 0L ||
            maxSkipsPerSplash <= 0
        ) {
            return false
        }

        if (isOutOfOrder(nowMs)) {
            return false
        }

        val startedAt = splashStartedAtMs ?: return false

        if (nowMs < startedAt) {
            return false
        }

        if (executedSkipCount >= maxSkipsPerSplash) {
            return false
        }

        val lastAnyExecution = lastSkipExecutedAtMs

        if (
            lastAnyExecution != null &&
            !hasElapsed(
                previousMs = lastAnyExecution,
                nowMs = nowMs,
                requiredMs = cooldownMs
            )
        ) {
            return false
        }

        val lastTargetExecution = lastExecutionByTarget[
            targetKey.trim()
        ]

        if (
            lastTargetExecution != null &&
            !hasElapsed(
                previousMs = lastTargetExecution,
                nowMs = nowMs,
                requiredMs = cooldownMs
            )
        ) {
            return false
        }

        return true
    }

    /**
     * 记录一次已经确认执行成功的操作。
     *
     * 不应在仅匹配成功、计划执行、平台拒绝操作
     * 或手势执行失败时调用本方法。
     *
     * 过期会话、无效标识和倒序时间不会污染当前执行状态。
     */
    @Synchronized
    fun recordSkipExecuted(
        packageName: String,
        targetKey: String,
        nowMs: Long
    ) {
        if (packageName != activePackageName) {
            return
        }

        if (DefaultSkipRules.isAlwaysExcludedPackage(packageName)) {
            return
        }

        if (targetKey.isBlank() || nowMs < 0L) {
            return
        }

        if (isOutOfOrder(nowMs)) {
            return
        }

        val startedAt = splashStartedAtMs ?: return

        if (nowMs < startedAt) {
            return
        }

        val normalizedTargetKey = targetKey.trim()

        if (lastExecutionByTarget[normalizedTargetKey] == nowMs) {
            return
        }

        lastSkipExecutedAtMs = nowMs
        lastObservedAtMs = nowMs
        lastExecutionByTarget[normalizedTargetKey] = nowMs

        if (executedSkipCount < Int.MAX_VALUE) {
            executedSkipCount += 1
        }
    }

    /**
     * 判断是否已达到指定冷却间隔。
     */
    private fun hasElapsed(
        previousMs: Long,
        nowMs: Long,
        requiredMs: Long
    ): Boolean {
        if (nowMs < previousMs) {
            return false
        }

        return nowMs - previousMs >= requiredMs
    }

    /**
     * 防止延迟事件或错误的时间参数回滚当前会话。
     */
    private fun isOutOfOrder(nowMs: Long): Boolean {
        val lastObserved = lastObservedAtMs ?: return false

        return nowMs < lastObserved
    }

    /**
     * 状态机需要观察系统界面的包名切换，
     * 因而这里不直接排除 Launcher 或系统组件。
     *
     * 永久排除检查在实际执行判断阶段完成。
     */
    private fun isValidPackageName(packageName: String): Boolean {
        if (packageName.isBlank()) {
            return false
        }

        if (packageName != packageName.trim()) {
            return false
        }

        if (
            packageName.startsWith('.') ||
            packageName.endsWith('.') ||
            packageName.contains("..")
        ) {
            return false
        }

        return packageName.all { character ->
            character.isLetterOrDigit() ||
                character == '.' ||
                character == '_'
        }
    }

    /**
     * 过滤普通控件类名，并展开相对 Activity 名称。
     *
     * 仅凭字符串无法证明一个任意类是否真实继承 Activity，
     * 因此平台采集层仍应尽可能先确认 Activity 类型。
     */
    private fun normalizeActivityName(
        packageName: String,
        activityClassName: String?
    ): String? {
        val rawName = activityClassName
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: return null

        if (
            rawName.any { character ->
                character.isWhitespace() ||
                    character == '/' ||
                    character == ':'
            }
        ) {
            return null
        }

        val expandedName = if (rawName.startsWith('.')) {
            packageName + rawName
        } else {
            rawName
        }

        val normalizedName = expandedName.lowercase()

        if (
            ordinaryViewClassPrefixes.any { prefix ->
                normalizedName.startsWith(prefix)
            }
        ) {
            return null
        }

        val simpleName = normalizedName.substringAfterLast('.')

        if (simpleName.isBlank()) {
            return null
        }

        if (simpleName in ordinaryViewClassNames) {
            return null
        }

        if (
            simpleName.endsWith("layout") ||
            simpleName.endsWith("view") ||
            simpleName.endsWith("dialog") ||
            simpleName.endsWith("popupwindow") ||
            simpleName.endsWith("fragment") ||
            simpleName.endsWith("widget") ||
            simpleName.endsWith("button") ||
            simpleName.endsWith("adapter")
        ) {
            return null
        }

        if (
            !expandedName.contains('.') &&
            !simpleName.endsWith("activity")
        ) {
            return null
        }

        return expandedName
    }
}

/**
 * 非取消式节流门。
 *
 * 本类只负责计算距离下一次允许执行的剩余时间，
 * 不维护协程任务，不创建线程，不使用系统时钟。
 *
 * 使用约定：
 *
 * 1. 收到事件后调用 nextDelayMs。
 * 2. 如果已有待执行任务，不取消，也不重新推迟该任务。
 * 3. 如果没有待执行任务，按返回值安排执行。
 * 4. 实际开始扫描时调用 markExecuted。
 *
 * nextDelayMs 是纯查询，不会改变后续允许执行的时间。
 * 因此即使倒计时每隔几毫秒更新，也不会因为连续事件而饿死。
 */
class ThrottleGate(
    private val minIntervalMs: Long = 120L
) {

    private var lastExecutedAtMs: Long? = null

    init {
        require(minIntervalMs >= 0L) {
            "节流间隔不能为负数"
        }
    }

    /**
     * 获取剩余等待时间。
     *
     * 返回 0 表示可以立即执行。
     * 第一次有效调用始终允许立即执行。
     */
    @Synchronized
    fun nextDelayMs(nowMs: Long): Long {
        require(nowMs >= 0L) {
            "单调时钟值不能为负数"
        }

        val lastExecuted = lastExecutedAtMs ?: return 0L

        if (minIntervalMs == 0L) {
            return 0L
        }

        if (nowMs < lastExecuted) {
            return minIntervalMs
        }

        val elapsed = nowMs - lastExecuted

        return if (elapsed >= minIntervalMs) {
            0L
        } else {
            minIntervalMs - elapsed
        }
    }

    /**
     * 记录实际执行时间。
     *
     * 仅在实际执行时调用，不能在每次接收事件时调用。
     * 迟到的旧时间值不会覆盖最近一次有效执行时间。
     */
    @Synchronized
    fun markExecuted(nowMs: Long) {
        require(nowMs >= 0L) {
            "单调时钟值不能为负数"
        }

        val previous = lastExecutedAtMs

        if (previous == null || nowMs >= previous) {
            lastExecutedAtMs = nowMs
        }
    }
}
