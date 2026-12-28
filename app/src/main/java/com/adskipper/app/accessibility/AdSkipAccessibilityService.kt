package com.adskipper.app.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.app.KeyguardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Path
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.util.DisplayMetrics
import android.util.LruCache
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.Toast
import com.adskipper.app.AdSkipperApp
import com.adskipper.app.data.repository.AdSkipRepository
import com.adskipper.app.data.repository.RuntimeConfigSnapshot
import com.adskipper.app.engine.AdSkipMatcherEngine
import com.adskipper.app.engine.AppSkipPolicy
import com.adskipper.app.engine.DefaultSkipRules
import com.adskipper.app.engine.PopupAdExterminatorEngine
import com.adskipper.app.engine.PopupCooldownTracker
import com.adskipper.app.engine.PopupExterminateDecision
import com.adskipper.app.engine.PopupExterminateMode
import com.adskipper.app.engine.PopupScanInput
import com.adskipper.app.engine.SavedSkipCoordinate
import com.adskipper.app.engine.ScreenBounds
import com.adskipper.app.engine.SkipActionType
import com.adskipper.app.engine.SkipCandidate
import com.adskipper.app.engine.SkipDecision
import com.adskipper.app.engine.SplashSessionTracker
import com.adskipper.app.engine.SplashShieldPolicy
import com.adskipper.app.engine.ThrottleGate
import com.adskipper.app.engine.UiNodeSnapshot
import com.adskipper.app.engine.WindowScanInput
import java.util.Collections
import kotlin.random.Random
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class AdSkipAccessibilityService : AccessibilityService() {

    companion object {
        private const val SPRINT_THROTTLE_MS = 25L
        private const val NORMAL_THROTTLE_MS = 120L
        private const val POPUP_THROTTLE_MS = 220L
        private const val MICRO_POLL_INTERVAL_MS = 55L
        private const val TAIL_SCAN_MS = 260L
        private val ASYNC_POPUP_RESCAN_DELAYS_MS = longArrayOf(900L, 1900L)
        private const val GESTURE_DURATION_MS = 18L
        private const val DISMISS_AFTER_SKIP_MS = 35L
        private const val GESTURE_TIMEOUT_MS = 1500L
        private const val VIBRATION_DURATION_MS = 15L
        private const val APP_INFO_CACHE_SIZE = 32

        private const val FAST_PATH_MAX_SEEDS = 16
        private const val FAST_PATH_MAX_ANCESTORS = 3
        private const val FAST_PATH_MAX_RAW_LABEL_LENGTH = 129
        private const val FAST_PATH_MAX_CLASS_LENGTH = 256
        private const val FAST_PATH_MAX_VIEW_ID_LENGTH = 512

        private val FAST_PATH_TEXTS = listOf("跳过", "Skip")

        private val FAST_PATH_VIEW_IDS = listOf(
            "tt_splash_skip_btn",
            "tt_splash_skip_view",
            "tt_splash_skip_tv",
            "ksad_splash_skip_view",
            "ksad_skip_view",
            "ksad_splash_skip_btn",
            "gdt_splash_skip_btn",
            "gdt_splash_skip",
            "bd_splash_skip_btn",
            "splash_skip_btn",
            "splash_skip_view",
            "splash_skip",
            "skip_btn",
            "btn_skip",
            "tv_skip",
            "ad_skip",
            "count_down",
            "skip",
            "jump_btn"
        )

        private val mutableLiveConnected = MutableStateFlow(false)

        val liveConnected: StateFlow<Boolean> =
            mutableLiveConnected.asStateFlow()

        fun isAccessibilitySettingEnabled(context: Context): Boolean {
            return try {
                val resolver = context.contentResolver

                if (
                    Settings.Secure.getInt(
                        resolver,
                        Settings.Secure.ACCESSIBILITY_ENABLED,
                        0
                    ) != 1
                ) {
                    return false
                }

                val component = ComponentName(
                    context,
                    AdSkipAccessibilityService::class.java
                )

                Settings.Secure.getString(
                    resolver,
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
                )
                    ?.split(':')
                    ?.any { value ->
                        ComponentName.unflattenFromString(value.trim()) == component
                    } == true
            } catch (_: RuntimeException) {
                false
            }
        }

        fun openAccessibilitySettings(context: Context) {
            val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

            try {
                context.startActivity(intent)
            } catch (_: RuntimeException) {
                try {
                    context.startActivity(
                        Intent(Settings.ACTION_SETTINGS)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                } catch (_: RuntimeException) {
                    Toast.makeText(
                        context.applicationContext,
                        "请手动打开系统无障碍设置",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    private data class PendingAction(
        val sessionId: Long,
        val packageName: String,
        val activityName: String?,
        val targetKey: String,
        val ruleId: String,
        val label: String,
        val nodeCount: Int,
        val inSplashWindow: Boolean,
        val snapshot: RuntimeConfigSnapshot,
        val tapX: Int = -1,
        val tapY: Int = -1,
        val isMemoryTap: Boolean = false,
        val isPopupExterminate: Boolean = false,
        val popupSignature: String = "",
        val popupMatchChannel: String = ""
    )

    private data class AppVisualInfo(
        val backgroundColor: Int,
        val icon: Drawable?
    )

    private val handler = Handler(Looper.getMainLooper())
    private val extractor = AccessibilityNodeExtractor()
    private val matcher = AdSkipMatcherEngine()
    private val popupEngine = PopupAdExterminatorEngine()
    private val appVisualCache = LruCache<String, AppVisualInfo>(APP_INFO_CACHE_SIZE)

    private var tracker = SplashSessionTracker()
    private var shieldPolicy = SplashShieldPolicy()
    private var popupCooldown = PopupCooldownTracker()
    private var sprintThrottle = ThrottleGate(SPRINT_THROTTLE_MS)
    private var normalThrottle = ThrottleGate(NORMAL_THROTTLE_MS)
    private var popupThrottle = ThrottleGate(POPUP_THROTTLE_MS)
    private var shieldOverlay: SplashShieldOverlay? = null

    private var connected = false
    private var sessionId = 0L
    private var sessionEnteredAtMs = 0L
    private var sessionSkipped = false
    private var memoryTappedInSession = false
    private var screenWidth = 0
    private var screenHeight = 0
    private var scanQueued = false
    private var tailScheduled = false
    private var microPollScheduled = false
    private var dismissAfterSkipScheduled = false
    private var pendingEvent: AccessibilityEvent? = null
    private var pendingPackage: String? = null
    private var pendingGesture: PendingAction? = null
    private var lastToast: Toast? = null

    private val scanRunnable = Runnable {
        scanQueued = false

        val event = pendingEvent
        val pkg = pendingPackage

        pendingEvent = null
        pendingPackage = null

        try {
            if (connected && pkg != null && pendingGesture == null) {
                scan(pkg, event)
            }
        } finally {
            releaseEvent(event)
        }
    }

    private val microPollRunnable = object : Runnable {
        override fun run() {
            microPollScheduled = false

            val overlay = shieldOverlay ?: return
            if (!connected || !overlay.isShowing || sessionSkipped) {
                return
            }

            val pkg = overlay.showingPackage ?: return
            if (tracker.currentPackageName() != pkg || isKeyguardLocked()) {
                overlay.dismiss(immediate = true)
                return
            }

            if (pendingGesture == null) {
                scheduleScan(pkg, null)
            }

            if (connected && overlay.isShowing && !sessionSkipped) {
                microPollScheduled = handler.postDelayed(this, MICRO_POLL_INTERVAL_MS)
            }
        }
    }

    private val dismissAfterSkipRunnable = Runnable {
        dismissAfterSkipScheduled = false
        shieldOverlay?.dismiss(immediate = false)
    }

    override fun onServiceConnected() {
        super.onServiceConnected()

        resetState()
        shieldOverlay = SplashShieldOverlay(this, handler)
        connected = true
        mutableLiveConnected.value = true

        DiagnosticsHub.markConnected(System.currentTimeMillis())
        updateScreenSize()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        updateScreenSize()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (!connected || event == null) {
            return
        }

        val type = event.eventType

        if (
            type != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            type != AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED &&
            type != AccessibilityEvent.TYPE_WINDOWS_CHANGED &&
            type != AccessibilityEvent.TYPE_VIEW_SCROLLED
        ) {
            return
        }

        val repository = AdSkipperApp.repositoryOrNull() ?: return
        val snapshot = repository.runtimeSnapshotFlow.value

        if (!snapshot.masterEnabled) {
            dismissShieldImmediate()
            return
        }

        if (isKeyguardLocked()) {
            dismissShieldImmediate()
            return
        }

        val pkg = event.packageName?.toString()
            ?.takeIf { it.isNotBlank() } ?: return

        val now = SystemClock.elapsedRealtime()
        val stateChanged = type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED

        if (DefaultSkipRules.isAlwaysExcludedPackage(pkg)) {
            dismissShieldImmediate()
            // 仅切回桌面/主屏时才结束当前应用会话；输入法、音量条、状态栏等瞬态系统浮层不重置应用会话。
            if (stateChanged && isHomeOrLauncherPackage(pkg) && tracker.currentPackageName() != pkg) {
                changeSession(pkg, null, now)
            }
            return
        }

        val policy = snapshot.appPolicies[pkg]

        if (stateChanged) {
            val activity = event.className?.toString()
            val isPackageSwitch = tracker.currentPackageName() != pkg

            if (isPackageSwitch) {
                if (policy?.enabled != true) {
                    dismissShieldImmediate()
                }
                changeSession(pkg, activity, now)

                // 严格仅在跨应用切入目标包名时才允许拉起无感开屏幕布，同应用内切页永不误拉。
                if (policy?.enabled == true) {
                    maybeRaiseShield(
                        pkg = pkg,
                        activity = tracker.currentActivityName() ?: activity,
                        now = now,
                        snapshot = snapshot,
                        policy = policy
                    )
                    if (isPopupExterminateActive(snapshot, policy)) {
                        scheduleAsyncPopupRescans(pkg)
                    }
                }
            } else {
                val prevActivity = tracker.currentActivityName()
                tracker.onWindowStateChanged(pkg, activity, now)
                val currActivity = tracker.currentActivityName()

                if (
                    shieldOverlay?.isShowing == true &&
                    (sessionSkipped || (prevActivity != null && currActivity != null && prevActivity != currActivity))
                ) {
                    dismissShieldSmooth()
                }
            }
        }

        if (policy?.enabled != true) {
            return
        }

        if (tracker.currentPackageName() != pkg) {
            return
        }

        if (type == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) {
            tracker.onWindowContentChanged(pkg, now)
        }

        val inSplash = tracker.isInSplashWindow(pkg, policy.splashWindowMs, now)
        val popupActive = isPopupExterminateActive(snapshot, policy)

        if (type == AccessibilityEvent.TYPE_VIEW_SCROLLED) {
            if (popupActive && !inSplash && pendingGesture == null) {
                scheduleScan(
                    pkg = pkg,
                    event = event,
                    usePopupThrottle = true
                )
            }
            return
        }

        if (
            !inSplash &&
            !(snapshot.globalSkipPopupAds && policy.skipPopupAds) &&
            !popupActive
        ) {
            return
        }

        if (pendingGesture == null) {
            if (
                inSplash &&
                !sessionSkipped &&
                tryFastPathSkip(pkg, event, snapshot, repository, now)
            ) {
                return
            }

            scheduleScan(
                pkg = pkg,
                event = event,
                usePopupThrottle = !inSplash && popupActive
            )
        }
    }

    private fun isPopupExterminateActive(
        snapshot: RuntimeConfigSnapshot,
        policy: AppSkipPolicy
    ): Boolean {
        return snapshot.popupExterminateMode != PopupExterminateMode.OFF &&
            policy.allowPopupExterminate
    }

    private fun changeSession(
        pkg: String,
        activity: String?,
        now: Long
    ) {
        val previousPkg = tracker.currentPackageName()
        if (previousPkg != null && previousPkg != pkg) {
            shieldPolicy.onPackageBackgrounded(previousPkg, now)
        }

        sessionId += 1L
        sessionEnteredAtMs = now
        sessionSkipped = false
        memoryTappedInSession = false
        tailScheduled = false
        popupCooldown.resetForPackage(pkg)
        sprintThrottle = ThrottleGate(SPRINT_THROTTLE_MS)
        normalThrottle = ThrottleGate(NORMAL_THROTTLE_MS)
        popupThrottle = ThrottleGate(POPUP_THROTTLE_MS)

        stopMicroPolling()
        cancelDismissAfterSkip()
        tracker.onWindowStateChanged(pkg, activity, now)

        releaseEvent(pendingEvent)
        pendingEvent = null
        pendingPackage = null
    }

    private fun maybeRaiseShield(
        pkg: String,
        activity: String?,
        now: Long,
        snapshot: RuntimeConfigSnapshot,
        policy: AppSkipPolicy
    ) {
        if (!snapshot.zeroFlashShieldEnabled || sessionSkipped || isKeyguardLocked()) {
            return
        }

        val shouldRaise = shieldPolicy.shouldRaiseShieldOnAppEnter(
            packageName = pkg,
            activityClassName = activity,
            nowMs = now,
            shieldEnabled = snapshot.zeroFlashShieldEnabled,
            policyEnabled = policy.enabled
        )

        if (!shouldRaise) {
            return
        }

        val overlay = shieldOverlay ?: SplashShieldOverlay(this, handler).also {
            shieldOverlay = it
        }

        val pureSolidOnly = snapshot.shieldPureSolidOnly
        val cached = appVisualCache.get(pkg)
        if (cached != null) {
            overlay.show(
                packageName = pkg,
                backgroundColor = cached.backgroundColor,
                appIcon = cached.icon,
                pureSolidOnly = pureSolidOnly,
                maxDurationMs = snapshot.shieldMaxDurationMs
            )
        } else {
            overlay.show(
                packageName = pkg,
                backgroundColor = SplashShieldOverlay.defaultFallbackColor(this),
                appIcon = null,
                pureSolidOnly = pureSolidOnly,
                maxDurationMs = snapshot.shieldMaxDurationMs
            )
            warmAppVisualCacheAndRefresh(pkg, pureSolidOnly, snapshot.shieldMaxDurationMs)
        }

        startMicroPolling()
    }

    private fun warmAppVisualCacheAndRefresh(
        pkg: String,
        pureSolidOnly: Boolean,
        maxDurationMs: Long
    ) {
        val appContext = applicationContext

        AdSkipperApp.launchBackground {
            val resolved = try {
                val bgColor = SplashShieldOverlay.resolveAppSplashBackgroundColor(
                    context = appContext,
                    packageName = pkg
                )
                val icon = try {
                    val pm = appContext.packageManager
                    pm.getApplicationIcon(pm.getApplicationInfo(pkg, 0))
                } catch (_: RuntimeException) {
                    null
                }
                AppVisualInfo(
                    backgroundColor = bgColor,
                    icon = icon
                )
            } catch (_: Exception) {
                null
            } ?: return@launchBackground

            handler.post {
                appVisualCache.put(pkg, resolved)
                val overlay = shieldOverlay
                if (
                    connected &&
                    !sessionSkipped &&
                    overlay != null &&
                    overlay.isShowing &&
                    overlay.showingPackage == pkg
                ) {
                    overlay.show(
                        packageName = pkg,
                        backgroundColor = resolved.backgroundColor,
                        appIcon = resolved.icon,
                        pureSolidOnly = pureSolidOnly,
                        maxDurationMs = maxDurationMs
                    )
                }
            }
        }
    }

    private fun startMicroPolling() {
        if (microPollScheduled || !connected || sessionSkipped) {
            return
        }

        microPollScheduled = handler.postDelayed(
            microPollRunnable,
            MICRO_POLL_INTERVAL_MS
        )
    }

    private fun stopMicroPolling() {
        handler.removeCallbacks(microPollRunnable)
        microPollScheduled = false
    }

    private fun cancelDismissAfterSkip() {
        handler.removeCallbacks(dismissAfterSkipRunnable)
        dismissAfterSkipScheduled = false
    }

    private fun dismissShieldImmediate() {
        stopMicroPolling()
        cancelDismissAfterSkip()
        shieldOverlay?.dismiss(immediate = true)
    }

    private fun dismissShieldSmooth() {
        stopMicroPolling()
        cancelDismissAfterSkip()
        shieldOverlay?.dismiss(immediate = false)
    }

    private fun activeThrottle(nowMs: Long): ThrottleGate {
        val elapsed = (nowMs - sessionEnteredAtMs).coerceAtLeast(0L)
        return if (shieldPolicy.isTurboSprintPhase(elapsed)) {
            sprintThrottle
        } else {
            normalThrottle
        }
    }

    private fun markThrottlesExecuted(nowMs: Long) {
        sprintThrottle.markExecuted(nowMs)
        normalThrottle.markExecuted(nowMs)
    }

    // 0ms 快查路径：优先 event.source，再用系统 C++ 索引检索文本和常用 ViewId。
    private fun tryFastPathSkip(
        pkg: String,
        event: AccessibilityEvent,
        snapshot: RuntimeConfigSnapshot,
        repository: AdSkipRepository,
        now: Long
    ): Boolean {
        val policy = effectivePolicy(pkg, snapshot) ?: return false
        if (!tracker.isInSplashWindow(pkg, policy.splashWindowMs, now)) {
            return false
        }

        if (screenWidth <= 0 || screenHeight <= 0) {
            updateScreenSize()
        }

        if (screenWidth <= 0 || screenHeight <= 0) {
            return false
        }

        val activity = tracker.currentActivityName()

        // 1) 事件源直查（零额外 IPC 检索）
        if (event.packageName?.toString() == pkg) {
            val source = platformValue { event.source }
            if (source != null) {
                if (
                    evaluateAndExecuteFastPath(
                        seedNodes = listOf(source),
                        pkg = pkg,
                        activity = activity,
                        policy = policy,
                        snapshot = snapshot,
                        repository = repository,
                        now = now
                    )
                ) {
                    return true
                }
            }
        }

        // 2) rootInActiveWindow 原生索引直查
        val root = platformValue { rootInActiveWindow } ?: return false
        try {
            if (root.packageName?.toString() != pkg) {
                return false
            }

            for (text in FAST_PATH_TEXTS) {
                val nodes = platformValue {
                    root.findAccessibilityNodeInfosByText(text)
                }.orEmpty()

                if (nodes.isNotEmpty()) {
                    if (
                        evaluateAndExecuteFastPath(
                            seedNodes = nodes,
                            pkg = pkg,
                            activity = activity,
                            policy = policy,
                            snapshot = snapshot,
                            repository = repository,
                            now = now
                        )
                    ) {
                        return true
                    }
                }
            }

            val viewIds = buildFastPathViewIds(pkg, policy)
            for (fullId in viewIds) {
                val nodes = platformValue {
                    root.findAccessibilityNodeInfosByViewId(fullId)
                }.orEmpty()

                if (nodes.isNotEmpty()) {
                    if (
                        evaluateAndExecuteFastPath(
                            seedNodes = nodes,
                            pkg = pkg,
                            activity = activity,
                            policy = policy,
                            snapshot = snapshot,
                            repository = repository,
                            now = now
                        )
                    ) {
                        return true
                    }
                }
            }
        } finally {
            root.releaseSafely()
        }

        return false
    }

    private fun buildFastPathViewIds(
        pkg: String,
        policy: AppSkipPolicy
    ): List<String> {
        val ids = LinkedHashSet<String>(
            FAST_PATH_VIEW_IDS.size + policy.customViewIds.size
        )

        for (raw in policy.customViewIds) {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) continue
            ids.add(
                if (trimmed.contains(":id/")) trimmed else "$pkg:id/$trimmed"
            )
        }

        for (shortId in FAST_PATH_VIEW_IDS) {
            ids.add("$pkg:id/$shortId")
        }

        return ids.toList()
    }

    private fun evaluateAndExecuteFastPath(
        seedNodes: List<AccessibilityNodeInfo>,
        pkg: String,
        activity: String?,
        policy: AppSkipPolicy,
        snapshot: RuntimeConfigSnapshot,
        repository: AdSkipRepository,
        now: Long
    ): Boolean {
        val extracted = buildFastPathData(seedNodes, pkg)
        if (extracted.snapshots.isEmpty()) {
            extracted.recycleAll()
            return false
        }

        try {
            val input = WindowScanInput(
                packageName = pkg,
                activityClassName = activity,
                screenWidth = screenWidth,
                screenHeight = screenHeight,
                nowMs = now,
                nodes = extracted.snapshots,
                inSplashWindow = true
            )

            val decision = matcher.evaluate(
                input,
                policy,
                snapshot.activeRules
            )

            if (decision !is SkipDecision.Hit) {
                return false
            }

            val candidate = decision.candidate
            val action = PendingAction(
                sessionId = sessionId,
                packageName = pkg,
                activityName = activity,
                targetKey = targetKey(candidate),
                ruleId = candidate.matchedRuleId,
                label = candidate.matchedLabel,
                nodeCount = extracted.snapshots.size,
                inSplashWindow = true,
                snapshot = snapshot,
                tapX = candidate.tapX,
                tapY = candidate.tapY
            )

            if (!canExecute(action, repository)) {
                return false
            }

            markThrottlesExecuted(now)
            execute(action, candidate, extracted, repository)
            return true
        } catch (_: RuntimeException) {
            return false
        } finally {
            extracted.recycleAll()
        }
    }

    private fun buildFastPathData(
        seedNodes: List<AccessibilityNodeInfo>,
        packageName: String
    ): ExtractedScanData {
        val snapshots = ArrayList<UiNodeSnapshot>(FAST_PATH_MAX_SEEDS * 2)
        val refs = LinkedHashMap<Int, AccessibilityNodeInfo>(FAST_PATH_MAX_SEEDS * 2)
        val nodeToId = HashMap<AccessibilityNodeInfo, Int>(FAST_PATH_MAX_SEEDS * 2)
        val rect = Rect()

        var processedSeeds = 0
        for (index in seedNodes.indices) {
            val seed = seedNodes[index]
            if (processedSeeds >= FAST_PATH_MAX_SEEDS) {
                seed.releaseSafely()
                continue
            }

            val validPackage = try {
                seed.packageName?.toString() == packageName
            } catch (_: RuntimeException) {
                false
            }

            if (!validPackage) {
                seed.releaseSafely()
                continue
            }

            processedSeeds += 1

            // 收集 [seed, parent, grandparent...]，再自顶向下写入快照以保留完整 parentId 链。
            val chain = ArrayList<AccessibilityNodeInfo>(FAST_PATH_MAX_ANCESTORS + 1)
            chain.add(seed)

            var current = seed
            val seedWindowId = platformValue { seed.windowId } ?: -1
            for (level in 0 until FAST_PATH_MAX_ANCESTORS) {
                val parent = platformValue { current.parent } ?: break
                val usable = try {
                    parent != current &&
                        parent.windowId == seedWindowId &&
                        parent.packageName?.toString() == packageName
                } catch (_: RuntimeException) {
                    false
                }

                if (!usable) {
                    parent.releaseSafely()
                    break
                }

                chain.add(parent)
                current = parent
            }

            var parentId: Int? = null
            for (chainIndex in chain.size - 1 downTo 0) {
                val node = chain[chainIndex]
                val existingId = nodeToId[node]
                if (existingId != null) {
                    parentId = existingId
                    node.releaseSafely()
                    continue
                }

                val newId = snapshots.size + 1
                val snap = try {
                    createFastPathSnapshot(node, newId, parentId, rect)
                } catch (_: RuntimeException) {
                    for (rem in chainIndex downTo 0) {
                        chain[rem].releaseSafely()
                    }
                    break
                }

                snapshots.add(snap)
                refs[newId] = node
                nodeToId[node] = newId
                parentId = newId
            }
        }

        return ExtractedScanData(
            snapshots = Collections.unmodifiableList(snapshots),
            nodeRefs = Collections.unmodifiableMap(refs)
        )
    }

    private fun createFastPathSnapshot(
        node: AccessibilityNodeInfo,
        nodeId: Int,
        parentId: Int?,
        rect: Rect
    ): UiNodeSnapshot {
        rect.setEmpty()
        node.getBoundsInScreen(rect)

        val sensitive = node.isPassword

        return UiNodeSnapshot(
            nodeId = nodeId,
            parentId = parentId,
            viewIdResourceName = if (sensitive) {
                null
            } else {
                node.viewIdResourceName
                    ?.takeIf { it.length <= FAST_PATH_MAX_VIEW_ID_LENGTH }
            },
            className = if (sensitive) {
                "android.widget.EditText"
            } else {
                node.className?.toString()?.take(FAST_PATH_MAX_CLASS_LENGTH)
            },
            text = if (sensitive) null else readFastPathLabel(node.text),
            contentDescription = if (sensitive) {
                null
            } else {
                readFastPathLabel(node.contentDescription)
            },
            bounds = ScreenBounds(
                left = rect.left,
                top = rect.top,
                right = rect.right,
                bottom = rect.bottom
            ),
            isClickable = !sensitive && node.isClickable,
            isEnabled = !sensitive && node.isEnabled,
            isVisibleToUser = node.isVisibleToUser,
            windowLayer = 0,
            depth = 0
        )
    }

    private fun readFastPathLabel(value: CharSequence?): String? {
        if (value == null) {
            return null
        }

        return value.subSequence(
            0,
            minOf(value.length, FAST_PATH_MAX_RAW_LABEL_LENGTH)
        ).toString()
    }

    // 已排队的任务不取消、不延期，仅更新待处理事件。
    private fun scheduleScan(
        pkg: String,
        event: AccessibilityEvent?,
        usePopupThrottle: Boolean = false
    ) {
        if (!connected || pendingGesture != null) {
            return
        }

        if (event != null) {
            val copy = copyEvent(event)

            if (copy != null) {
                releaseEvent(pendingEvent)
                pendingEvent = copy
            }
        }

        pendingPackage = pkg

        if (scanQueued) {
            return
        }

        val now = SystemClock.elapsedRealtime()
        val delayMs = if (usePopupThrottle) {
            popupThrottle.nextDelayMs(now)
        } else {
            activeThrottle(now).nextDelayMs(now)
        }

        scanQueued = handler.postDelayed(scanRunnable, delayMs)

        if (!scanQueued) {
            releaseEvent(pendingEvent)
            pendingEvent = null
            pendingPackage = null
        }
    }

    private fun scheduleTail(pkg: String) {
        if (tailScheduled) {
            return
        }

        tailScheduled = true
        val expectedSession = sessionId

        handler.postDelayed({
            if (
                connected &&
                sessionId == expectedSession &&
                tracker.currentPackageName() == pkg &&
                pendingGesture == null
            ) {
                scheduleScan(pkg, null)
            }
        }, TAIL_SCAN_MS)
    }

    private fun scheduleAsyncPopupRescans(pkg: String) {
        val expectedSession = sessionId

        for (delayMs in ASYNC_POPUP_RESCAN_DELAYS_MS) {
            handler.postDelayed({
                if (
                    connected &&
                    sessionId == expectedSession &&
                    tracker.currentPackageName() == pkg &&
                    pendingGesture == null &&
                    !isKeyguardLocked()
                ) {
                    scheduleScan(pkg, null, usePopupThrottle = true)
                }
            }, delayMs)
        }
    }

    private fun scan(
        pkg: String,
        event: AccessibilityEvent?
    ) {
        if (isKeyguardLocked()) {
            dismissShieldImmediate()
            return
        }

        val repository = AdSkipperApp.repositoryOrNull() ?: return
        val snapshot = repository.runtimeSnapshotFlow.value
        val policy = effectivePolicy(pkg, snapshot) ?: return
        val now = SystemClock.elapsedRealtime()
        val activity = tracker.currentActivityName()
        val inSplash = tracker.isInSplashWindow(
            pkg,
            policy.splashWindowMs,
            now
        )
        val popupActive = isPopupExterminateActive(snapshot, policy)

        if (!inSplash && !policy.skipPopupAds && !popupActive) {
            return
        }

        if (screenWidth <= 0 || screenHeight <= 0) {
            updateScreenSize()
        }

        if (inSplash) {
            markThrottlesExecuted(now)
        } else {
            normalThrottle.markExecuted(now)
            if (popupActive) {
                popupThrottle.markExecuted(now)
            }
        }

        var data: ExtractedScanData? = null
        var nodeCount = 0

        fun trace(outcome: String) {
            recordTrace(pkg, activity, nodeCount, inSplash, outcome, false)
        }

        try {
            val extracted = extractor.extract(
                service = this,
                event = event,
                packageName = pkg,
                screenWidth = screenWidth,
                screenHeight = screenHeight
            )
            data = extracted
            nodeCount = extracted.snapshots.size

            // 仅应用内弹窗消杀模式开启时，直接进入阶段 2（绝不拉起开屏遮罩或坐标盲点）。
            if (!inSplash && !policy.skipPopupAds && popupActive) {
                tryPopupExterminate(
                    pkg = pkg,
                    activity = activity,
                    inSplash = false,
                    extracted = extracted,
                    nodeCount = nodeCount,
                    snapshot = snapshot,
                    policy = policy,
                    repository = repository,
                    now = now
                )
                return
            }

            val input = WindowScanInput(
                packageName = pkg,
                activityClassName = activity,
                screenWidth = screenWidth,
                screenHeight = screenHeight,
                nowMs = now,
                nodes = extracted.snapshots,
                inSplashWindow = inSplash
            )

            // 阶段 1：开屏跳过规则优先。
            when (
                val decision = matcher.evaluate(
                    input,
                    policy,
                    snapshot.activeRules
                )
            ) {
                is SkipDecision.NoMatch -> {
                    trace(decision.reason)

                    val hasMainNav = shieldPolicy.hasMainNavigationContent(extracted.snapshots)
                    if (hasMainNav && inSplash) {
                        tracker.endSplashWindow(pkg)
                        dismissShieldSmooth()

                        // 主页已就绪时，同步检查主页上层是否叠有启动弹窗广告。
                        if (popupActive && !sessionSkipped && pendingGesture == null) {
                            popupThrottle.markExecuted(now)
                            tryPopupExterminate(
                                pkg = pkg,
                                activity = activity,
                                inSplash = false,
                                extracted = extracted,
                                nodeCount = nodeCount,
                                snapshot = snapshot,
                                policy = policy,
                                repository = repository,
                                now = now
                            )
                        }
                        return
                    }

                    val overlay = shieldOverlay
                    if (
                        overlay != null &&
                        overlay.isShowing &&
                        overlay.showingPackage == pkg &&
                        shieldPolicy.shouldDismissEarly(
                            activityClassName = activity,
                            nodeCount = nodeCount,
                            elapsedSinceShieldMs = (now - overlay.shownAtElapsedMs)
                                .coerceAtLeast(0L),
                            hasAdCandidate = false,
                            hasMainNavigation = hasMainNav
                        )
                    ) {
                        dismissShieldSmooth()
                    }

                    val savedCoord = snapshot.savedCoordinates[pkg]
                    if (
                        inSplash &&
                        !sessionSkipped &&
                        pendingGesture == null &&
                        savedCoord != null &&
                        shieldPolicy.shouldTriggerMemoryTap(
                            saved = savedCoord,
                            currentActivityClassName = activity,
                            screenWidth = screenWidth,
                            screenHeight = screenHeight,
                            elapsedSinceEnterMs = (now - sessionEnteredAtMs)
                                .coerceAtLeast(0L),
                            alreadyMemoryTapped = memoryTappedInSession,
                            turboMemoryEnabled = snapshot.turboCoordinateMemory,
                            nodeCount = nodeCount,
                            hasMainNavigation = hasMainNav
                        )
                    ) {
                        memoryTappedInSession = true
                        dispatchMemoryTap(pkg, activity, savedCoord, nodeCount, snapshot)
                    } else {
                        // 阶段 2：开屏未命中且非刚跳完冷却中时，运行应用内弹窗广告消杀引擎。
                        if (
                            popupActive &&
                            pendingGesture == null &&
                            (!inSplash || !sessionSkipped)
                        ) {
                            if (inSplash) {
                                popupThrottle.markExecuted(now)
                            }
                            val popupHandled = tryPopupExterminate(
                                pkg = pkg,
                                activity = activity,
                                inSplash = inSplash,
                                extracted = extracted,
                                nodeCount = nodeCount,
                                snapshot = snapshot,
                                policy = policy,
                                repository = repository,
                                now = now
                            )
                            if (popupHandled) {
                                return
                            }
                        }

                        if (inSplash) {
                            scheduleTail(pkg)
                        }
                    }
                }

                is SkipDecision.SkippedByGuard -> {
                    trace(decision.reason)

                    val overlay = shieldOverlay
                    if (
                        overlay != null &&
                        overlay.isShowing &&
                        overlay.showingPackage == pkg &&
                        !sessionSkipped
                    ) {
                        dismissShieldSmooth()
                    }
                }

                is SkipDecision.Hit -> {
                    val candidate = decision.candidate
                    val action = PendingAction(
                        sessionId = sessionId,
                        packageName = pkg,
                        activityName = activity,
                        targetKey = targetKey(candidate),
                        ruleId = candidate.matchedRuleId,
                        label = candidate.matchedLabel,
                        nodeCount = nodeCount,
                        inSplashWindow = inSplash,
                        snapshot = snapshot,
                        tapX = candidate.tapX,
                        tapY = candidate.tapY
                    )

                    if (!canExecute(action, repository)) {
                        trace("冷却中、达到次数上限或配置已变化")
                        return
                    }

                    execute(action, candidate, extracted, repository)
                }
            }
        } catch (_: RuntimeException) {
            trace("窗口已变化或节点暂不可用")
        } finally {
            data?.recycleAll()
        }
    }

    private fun tryPopupExterminate(
        pkg: String,
        activity: String?,
        inSplash: Boolean,
        extracted: ExtractedScanData,
        nodeCount: Int,
        snapshot: RuntimeConfigSnapshot,
        policy: AppSkipPolicy,
        repository: AdSkipRepository,
        now: Long
    ): Boolean {
        val popupInput = PopupScanInput(
            packageName = pkg,
            activityClassName = activity,
            screenWidth = screenWidth,
            screenHeight = screenHeight,
            nowMs = now,
            nodes = extracted.snapshots,
            mode = snapshot.popupExterminateMode,
            isOverlayWindowPresent = extracted.hasOverlayWindow
        )

        return when (
            val popupDecision = popupEngine.evaluate(
                popupInput,
                policy,
                snapshot.activeRules
            )
        ) {
            is PopupExterminateDecision.BlockedBySafety -> {
                recordTrace(
                    pkg = pkg,
                    activity = activity,
                    nodeCount = nodeCount,
                    inSplash = inSplash,
                    outcome = "弹窗保护 · ${popupDecision.reason}",
                    isSkip = false
                )
                false
            }

            is PopupExterminateDecision.NoMatch -> {
                if (!inSplash && !policy.skipPopupAds) {
                    recordTrace(
                        pkg = pkg,
                        activity = activity,
                        nodeCount = nodeCount,
                        inSplash = false,
                        outcome = popupDecision.reason,
                        isSkip = false
                    )
                }
                false
            }

            is PopupExterminateDecision.Hit -> {
                val hit = popupDecision.hit
                val candidate = hit.candidate
                if (!popupCooldown.canExterminate(pkg, hit.popupSignature, now)) {
                    recordTrace(
                        pkg = pkg,
                        activity = activity,
                        nodeCount = nodeCount,
                        inSplash = inSplash,
                        outcome = "弹窗冷却中或已达上限",
                        isSkip = false
                    )
                    return false
                }

                val action = PendingAction(
                    sessionId = sessionId,
                    packageName = pkg,
                    activityName = activity,
                    targetKey = targetKey(candidate),
                    ruleId = candidate.matchedRuleId,
                    label = "弹窗 · ${candidate.matchedLabel}",
                    nodeCount = nodeCount,
                    inSplashWindow = inSplash,
                    snapshot = snapshot,
                    tapX = candidate.tapX,
                    tapY = candidate.tapY,
                    isPopupExterminate = true,
                    popupSignature = hit.popupSignature,
                    popupMatchChannel = hit.matchChannel
                )

                if (!canExecute(action, repository)) {
                    recordTrace(
                        pkg = pkg,
                        activity = activity,
                        nodeCount = nodeCount,
                        inSplash = inSplash,
                        outcome = "弹窗执行前状态已变化",
                        isSkip = false
                    )
                    return false
                }

                execute(action, candidate, extracted, repository)
                true
            }
        }
    }

    private fun effectivePolicy(
        pkg: String,
        snapshot: RuntimeConfigSnapshot
    ): AppSkipPolicy? {
        if (
            !connected ||
            !snapshot.masterEnabled ||
            tracker.currentPackageName() != pkg ||
            DefaultSkipRules.isAlwaysExcludedPackage(pkg)
        ) {
            return null
        }

        val policy = snapshot.appPolicies[pkg]
            ?.takeIf { it.enabled && it.packageName == pkg }
            ?: return null

        return policy.copy(
            skipPopupAds = snapshot.globalSkipPopupAds && policy.skipPopupAds
        )
    }

    private fun canExecute(
        action: PendingAction,
        repository: AdSkipRepository
    ): Boolean {
        if (
            action.sessionId != sessionId ||
            pendingGesture != null ||
            tracker.currentActivityName() != action.activityName
        ) {
            return false
        }

        val snapshot = repository.runtimeSnapshotFlow.value

        if (snapshot !== action.snapshot) {
            return false
        }

        val policy = effectivePolicy(action.packageName, snapshot)
            ?: return false

        val now = SystemClock.elapsedRealtime()

        if (action.isPopupExterminate) {
            if (!isPopupExterminateActive(snapshot, policy)) {
                return false
            }

            return popupCooldown.canExterminate(
                packageName = action.packageName,
                signature = action.popupSignature,
                nowMs = now
            )
        }

        if (
            action.inSplashWindow &&
            !tracker.isInSplashWindow(
                action.packageName,
                policy.splashWindowMs,
                now
            )
        ) {
            return false
        }

        if (!action.inSplashWindow && !policy.skipPopupAds) {
            return false
        }

        return tracker.canExecuteSkip(
            packageName = action.packageName,
            targetKey = action.targetKey,
            nowMs = now
        )
    }

    private fun execute(
        action: PendingAction,
        candidate: SkipCandidate,
        data: ExtractedScanData,
        repository: AdSkipRepository
    ) {
        val original = data.nodeRefs[candidate.node.nodeId]
        val target = data.nodeRefs[candidate.clickTargetNodeId]
        val targetSnapshot = data.snapshots.firstOrNull {
            it.nodeId == candidate.clickTargetNodeId
        }

        if (
            original == null ||
            target == null ||
            targetSnapshot == null ||
            original.windowId != target.windowId ||
            !isActiveTargetWindow(action.packageName, original.windowId) ||
            !matchesCurrentNode(original, candidate.node, action.packageName) ||
            !matchesCurrentNode(target, targetSnapshot, action.packageName)
        ) {
            finishFailure(action, "目标窗口或节点已变化")
            return
        }

        if (candidate.actionType != SkipActionType.GESTURE_TAP) {
            val clicked = try {
                target.isClickable &&
                    target.isEnabled &&
                    target.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            } catch (_: RuntimeException) {
                false
            }

            if (clicked) {
                finishSuccess(action, candidate.actionType)
                return
            }
        }

        if (
            !canExecute(action, repository) ||
            !matchesCurrentNode(original, candidate.node, action.packageName) ||
            !isActiveTargetWindow(action.packageName, original.windowId)
        ) {
            finishFailure(action, "手势执行前目标已变化")
            return
        }

        dispatchTap(action, candidate)
    }

    private fun matchesCurrentNode(
        node: AccessibilityNodeInfo,
        expected: UiNodeSnapshot,
        pkg: String
    ): Boolean {
        return try {
            if (
                !node.refresh() ||
                node.packageName?.toString() != pkg ||
                !node.isEnabled ||
                node.isPassword ||
                node.className?.toString() != expected.className ||
                node.viewIdResourceName != expected.viewIdResourceName ||
                node.text?.toString() != expected.text ||
                node.contentDescription?.toString() != expected.contentDescription
            ) {
                return false
            }

            val rect = Rect()
            node.getBoundsInScreen(rect)

            val bounds = ScreenBounds(
                rect.left,
                rect.top,
                rect.right,
                rect.bottom
            )

            bounds == expected.bounds &&
                bounds.isValidIn(screenWidth, screenHeight)
        } catch (_: RuntimeException) {
            false
        }
    }

    private fun isHomeOrLauncherPackage(pkg: String): Boolean {
        val lower = pkg.lowercase()
        return lower.contains("launcher") ||
            lower.endsWith(".home") ||
            lower == "com.bbk.launcher2" ||
            lower == "com.miui.home"
    }

    private fun isKeyguardLocked(): Boolean {
        return try {
            getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true
        } catch (_: RuntimeException) {
            false
        }
    }

    private fun isActiveTargetWindow(
        pkg: String,
        expectedWindowId: Int
    ): Boolean {
        if (expectedWindowId < 0 || isKeyguardLocked()) {
            return false
        }

        return try {
            val root = rootInActiveWindow ?: return false

            try {
                if (
                    root.packageName?.toString() != pkg ||
                    root.windowId != expectedWindowId
                ) {
                    return false
                }
            } finally {
                root.releaseSafely()
            }

            val currentWindows = windows

            try {
                if (currentWindows.isEmpty()) {
                    return true
                }

                val active = currentWindows.firstOrNull {
                    it.id == expectedWindowId &&
                        it.type == AccessibilityWindowInfo.TYPE_APPLICATION &&
                        it.isActive
                } ?: return false

                currentWindows.none { window ->
                    window.id != active.id &&
                        window.layer > active.layer &&
                        (
                            window.type == AccessibilityWindowInfo.TYPE_APPLICATION ||
                                window.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD ||
                                window.isFocused
                            )
                }
            } finally {
                currentWindows.forEach { it.releaseSafely() }
            }
        } catch (_: RuntimeException) {
            false
        }
    }

    private fun dispatchTap(
        action: PendingAction,
        candidate: SkipCandidate
    ) {
        val bounds = candidate.node.bounds

        if (!bounds.isValidIn(screenWidth, screenHeight)) {
            finishFailure(action, "轻触坐标无效")
            return
        }

        val x = (candidate.tapX + Random.nextInt(-3, 4))
            .coerceIn(bounds.left, bounds.right - 1)

        val y = (candidate.tapY + Random.nextInt(-3, 4))
            .coerceIn(bounds.top, bounds.bottom - 1)

        sendTapGesture(action, x, y)
    }

    private fun dispatchMemoryTap(
        pkg: String,
        activity: String?,
        saved: SavedSkipCoordinate,
        nodeCount: Int,
        snapshot: RuntimeConfigSnapshot
    ) {
        if (
            isKeyguardLocked() ||
            screenWidth <= 0 ||
            screenHeight <= 0 ||
            !saved.isCompatibleWith(screenWidth, screenHeight)
        ) {
            return
        }

        val x = saved.x.coerceIn(0, screenWidth - 1)
        val y = saved.y.coerceIn(0, screenHeight - 1)

        val action = PendingAction(
            sessionId = sessionId,
            packageName = pkg,
            activityName = activity,
            targetKey = "memory_tap",
            ruleId = "turbo.memory_tap",
            label = "记忆预击",
            nodeCount = nodeCount,
            inSplashWindow = true,
            snapshot = snapshot,
            tapX = x,
            tapY = y,
            isMemoryTap = true
        )

        sendTapGesture(action, x, y)
    }

    private fun sendTapGesture(
        action: PendingAction,
        x: Int,
        y: Int
    ) {
        val path = Path().apply {
            moveTo(x.toFloat(), y.toFloat())
        }

        val gesture = GestureDescription.Builder()
            .addStroke(
                GestureDescription.StrokeDescription(
                    path,
                    0L,
                    GESTURE_DURATION_MS
                )
            )
            .build()

        pendingGesture = action

        val callback = object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                if (pendingGesture !== action) {
                    return
                }

                pendingGesture = null

                if (connected && action.sessionId == sessionId) {
                    finishSuccess(action, SkipActionType.GESTURE_TAP)
                }
            }

            override fun onCancelled(gestureDescription: GestureDescription?) {
                if (pendingGesture !== action) {
                    return
                }

                pendingGesture = null

                if (connected && action.sessionId == sessionId) {
                    finishFailure(action, "系统取消轻触手势")
                }
            }
        }

        val accepted = try {
            dispatchGesture(gesture, callback, handler)
        } catch (_: RuntimeException) {
            false
        }

        if (!accepted) {
            pendingGesture = null
            finishFailure(action, "系统拒绝轻触手势")
            return
        }

        handler.postDelayed({
            if (pendingGesture === action) {
                pendingGesture = null

                if (connected && action.sessionId == sessionId) {
                    finishFailure(action, "轻触手势回调超时")
                }
            }
        }, GESTURE_TIMEOUT_MS)
    }

    private fun finishSuccess(
        action: PendingAction,
        actionType: SkipActionType
    ) {
        if (
            !connected ||
            action.sessionId != sessionId ||
            tracker.currentPackageName() != action.packageName
        ) {
            return
        }

        if (action.isMemoryTap) {
            recordTrace(
                action.packageName,
                action.activityName,
                action.nodeCount,
                action.inSplashWindow,
                "已执行 · 记忆坐标预击",
                false
            )
            return
        }

        if (action.isPopupExterminate) {
            val now = SystemClock.elapsedRealtime()
            popupCooldown.recordAttempt(
                packageName = action.packageName,
                signature = action.popupSignature,
                nowMs = now
            )

            val overlay = shieldOverlay
            if (
                overlay != null &&
                overlay.isShowing &&
                overlay.showingPackage == action.packageName &&
                !dismissAfterSkipScheduled
            ) {
                dismissAfterSkipScheduled = true
                handler.postDelayed(dismissAfterSkipRunnable, DISMISS_AFTER_SKIP_MS)
            }

            val isFloatingPendant = action.popupMatchChannel == "FLOATING_PENDANT_CLOSE"
            val channel = action.popupMatchChannel.ifBlank {
                when (actionType) {
                    SkipActionType.NODE_CLICK -> "节点点击"
                    SkipActionType.ANCESTOR_CLICK -> "父控件点击"
                    SkipActionType.GESTURE_TAP -> "手势轻触"
                }
            }
            val traceOutcome = if (isFloatingPendant) {
                "已消杀挂件 · $channel"
            } else {
                "已消杀弹窗 · $channel"
            }

            recordTrace(
                action.packageName,
                action.activityName,
                action.nodeCount,
                action.inSplashWindow,
                traceOutcome,
                true
            )

            val repository = AdSkipperApp.repositoryOrNull() ?: return
            AdSkipperApp.launchBackground {
                repository.recordSkipEvent(
                    packageName = action.packageName,
                    matchedRuleId = action.ruleId,
                    matchedLabel = action.label,
                    actionType = actionType,
                    activityClassName = action.activityName
                )
            }

            val prefs = repository.runtimeSnapshotFlow.value

            if (prefs.showSkipToast) {
                try {
                    val toastText = if (isFloatingPendant) {
                        "已关闭悬浮广告"
                    } else {
                        "已消杀弹窗广告"
                    }
                    lastToast?.cancel()
                    lastToast = Toast.makeText(
                        applicationContext,
                        toastText,
                        Toast.LENGTH_SHORT
                    ).also { it.show() }
                } catch (_: RuntimeException) {
                    lastToast = null
                }
            }

            if (prefs.vibrateOnSkip) {
                vibrateBriefly()
            }
            return
        }

        sessionSkipped = true
        stopMicroPolling()

        if (shieldOverlay?.isShowing == true && !dismissAfterSkipScheduled) {
            dismissAfterSkipScheduled = true
            handler.postDelayed(dismissAfterSkipRunnable, DISMISS_AFTER_SKIP_MS)
        }

        tracker.recordSkipExecuted(
            packageName = action.packageName,
            targetKey = action.targetKey,
            nowMs = SystemClock.elapsedRealtime()
        )

        val outcome = when (actionType) {
            SkipActionType.NODE_CLICK -> "已跳过 · 节点点击"
            SkipActionType.ANCESTOR_CLICK -> "已跳过 · 父控件点击"
            SkipActionType.GESTURE_TAP -> "已跳过 · 手势轻触"
        }

        recordTrace(
            action.packageName,
            action.activityName,
            action.nodeCount,
            action.inSplashWindow,
            outcome,
            true
        )

        val repository = AdSkipperApp.repositoryOrNull() ?: return
        val shouldRecordCoord = action.inSplashWindow &&
            shieldPolicy.isExplicitSplashActivity(action.activityName) &&
            action.tapX >= 0 &&
            action.tapY >= 0 &&
            screenWidth > 0 &&
            screenHeight > 0
        val recordW = screenWidth
        val recordH = screenHeight

        AdSkipperApp.launchBackground {
            repository.recordSkipEvent(
                packageName = action.packageName,
                matchedRuleId = action.ruleId,
                matchedLabel = action.label,
                actionType = actionType,
                activityClassName = action.activityName
            )

            if (shouldRecordCoord) {
                repository.recordSkipCoordinate(
                    packageName = action.packageName,
                    x = action.tapX,
                    y = action.tapY,
                    screenW = recordW,
                    screenH = recordH,
                    activityClassName = action.activityName
                )
            }
        }

        val prefs = repository.runtimeSnapshotFlow.value

        if (prefs.showSkipToast) {
            try {
                lastToast?.cancel()
                lastToast = Toast.makeText(
                    applicationContext,
                    "已跳过广告",
                    Toast.LENGTH_SHORT
                ).also { it.show() }
            } catch (_: RuntimeException) {
                lastToast = null
            }
        }

        if (prefs.vibrateOnSkip) {
            vibrateBriefly()
        }
    }

    private fun finishFailure(
        action: PendingAction,
        outcome: String
    ) {
        recordTrace(
            action.packageName,
            action.activityName,
            action.nodeCount,
            action.inSplashWindow,
            outcome,
            false
        )
    }

    private fun recordTrace(
        pkg: String,
        activity: String?,
        nodeCount: Int,
        inSplash: Boolean,
        outcome: String,
        isSkip: Boolean
    ) {
        DiagnosticsHub.recordScan(
            packageName = pkg,
            activityClassName = activity,
            nodeCount = nodeCount,
            inSplashWindow = inSplash,
            outcome = outcome,
            isSkip = isSkip,
            nowMs = System.currentTimeMillis()
        )
    }

    private fun targetKey(candidate: SkipCandidate): String {
        val bounds = candidate.node.bounds

        return buildString {
            append(candidate.matchedRuleId)
            append(':')
            append(bounds.centerX / 16)
            append(':')
            append(bounds.centerY / 16)
        }
    }

    @Suppress("DEPRECATION")
    private fun vibrateBriefly() {
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                getSystemService(Vibrator::class.java)
            } ?: return

            if (vibrator.hasVibrator()) {
                vibrator.vibrate(
                    VibrationEffect.createOneShot(
                        VIBRATION_DURATION_MS,
                        VibrationEffect.DEFAULT_AMPLITUDE
                    )
                )
            }
        } catch (_: RuntimeException) {
            // 无振动权限或设备不支持时不影响跳过结果。
        }
    }

    @Suppress("DEPRECATION")
    private fun updateScreenSize() {
        try {
            val manager = getSystemService(WindowManager::class.java)
                ?: return

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val bounds = manager.currentWindowMetrics.bounds
                screenWidth = bounds.width()
                screenHeight = bounds.height()
            } else {
                val metrics = DisplayMetrics()
                manager.defaultDisplay.getRealMetrics(metrics)
                screenWidth = metrics.widthPixels
                screenHeight = metrics.heightPixels
            }
        } catch (_: RuntimeException) {
            screenWidth = 0
            screenHeight = 0
        }
    }

    private inline fun <T> platformValue(
        block: () -> T
    ): T? {
        return try {
            block()
        } catch (_: RuntimeException) {
            null
        }
    }

    @Suppress("DEPRECATION")
    private fun copyEvent(event: AccessibilityEvent): AccessibilityEvent? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                AccessibilityEvent(event)
            } else {
                AccessibilityEvent.obtain(event)
            }
        } catch (_: RuntimeException) {
            null
        }
    }

    @Suppress("DEPRECATION")
    private fun releaseEvent(event: AccessibilityEvent?) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            try {
                event?.recycle()
            } catch (_: RuntimeException) {
                // 仅释放服务自行创建的事件副本。
            }
        }
    }

    override fun onInterrupt() {
        dismissShieldImmediate()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        disconnect()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        disconnect()
        shieldOverlay?.dismiss(immediate = true)
        shieldOverlay = null
        super.onDestroy()
    }

    private fun disconnect() {
        dismissShieldImmediate()
        appVisualCache.evictAll()

        if (!connected) {
            return
        }

        connected = false
        mutableLiveConnected.value = false
        DiagnosticsHub.markDisconnected()
        resetState()
    }

    private fun resetState() {
        handler.removeCallbacksAndMessages(null)
        shieldOverlay?.dismiss(immediate = true)

        releaseEvent(pendingEvent)
        pendingEvent = null
        pendingPackage = null
        pendingGesture = null

        scanQueued = false
        tailScheduled = false
        microPollScheduled = false
        dismissAfterSkipScheduled = false
        sessionId += 1L
        sessionEnteredAtMs = 0L
        sessionSkipped = false
        memoryTappedInSession = false

        tracker = SplashSessionTracker()
        shieldPolicy = SplashShieldPolicy()
        popupCooldown = PopupCooldownTracker()
        sprintThrottle = ThrottleGate(SPRINT_THROTTLE_MS)
        normalThrottle = ThrottleGate(NORMAL_THROTTLE_MS)
        popupThrottle = ThrottleGate(POPUP_THROTTLE_MS)

        screenWidth = 0
        screenHeight = 0

        lastToast?.cancel()
        lastToast = null
    }
}
