package com.adskipper.app.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 开屏会话状态机与非取消式节流门 JVM 单元测试。
 *
 * 使用人工推进的单调时间值，
 * 所有测试均不需要真实时间等待。
 */
class SplashSessionTrackerTest {

    private val packageA = "com.example.alpha"

    private val packageB = "com.example.beta"

    private val activityA = "com.example.alpha.SplashActivity"

    private val activityB = "com.example.beta.MainActivity"

    private val targetA = "splash_skip:970:115"

    private val targetB = "splash_close:950:120"

    @Test
    fun initialState_hasNoPackageActivityOrActiveSplash() {
        val tracker = SplashSessionTracker()

        assertNull(tracker.currentPackageName())
        assertNull(tracker.currentActivityName())

        assertFalse(
            tracker.isInSplashWindow(
                packageName = packageA,
                splashWindowMs = 6500L,
                nowMs = 0L
            )
        )

        assertFalse(
            tracker.canExecuteSkip(
                packageName = packageA,
                targetKey = targetA,
                nowMs = 0L
            )
        )
    }

    @Test
    fun firstWindowStateEvent_opensSplashAndStoresActivity() {
        val tracker = SplashSessionTracker()

        tracker.onWindowStateChanged(
            packageName = packageA,
            activityClassName = activityA,
            nowMs = 1000L
        )

        assertEquals(packageA, tracker.currentPackageName())
        assertEquals(activityA, tracker.currentActivityName())

        assertTrue(
            tracker.isInSplashWindow(
                packageName = packageA,
                splashWindowMs = 6500L,
                nowMs = 1000L
            )
        )

        assertTrue(
            tracker.canExecuteSkip(
                packageName = packageA,
                targetKey = targetA,
                nowMs = 1000L
            )
        )
    }

    @Test
    fun splashWindow_usesStartInclusiveEndExclusiveBoundary() {
        val tracker = SplashSessionTracker()

        tracker.onWindowStateChanged(
            packageName = packageA,
            activityClassName = activityA,
            nowMs = 1000L
        )

        assertFalse(
            tracker.isInSplashWindow(
                packageName = packageA,
                splashWindowMs = 6500L,
                nowMs = 999L
            )
        )

        assertTrue(
            tracker.isInSplashWindow(
                packageName = packageA,
                splashWindowMs = 6500L,
                nowMs = 1000L
            )
        )

        assertTrue(
            tracker.isInSplashWindow(
                packageName = packageA,
                splashWindowMs = 6500L,
                nowMs = 7499L
            )
        )

        assertFalse(
            tracker.isInSplashWindow(
                packageName = packageA,
                splashWindowMs = 6500L,
                nowMs = 7500L
            )
        )

        assertFalse(
            tracker.isInSplashWindow(
                packageName = packageA,
                splashWindowMs = 6500L,
                nowMs = 7501L
            )
        )
    }

    @Test
    fun repeatedWindowStateEvents_doNotRestartSplashWindow() {
        val tracker = SplashSessionTracker()

        tracker.onWindowStateChanged(
            packageName = packageA,
            activityClassName = activityA,
            nowMs = 1000L
        )

        tracker.onWindowStateChanged(
            packageName = packageA,
            activityClassName = activityA,
            nowMs = 4000L
        )

        tracker.onWindowStateChanged(
            packageName = packageA,
            activityClassName = "com.example.alpha.MainActivity",
            nowMs = 7000L
        )

        assertEquals(
            "com.example.alpha.MainActivity",
            tracker.currentActivityName()
        )

        assertFalse(
            tracker.isInSplashWindow(
                packageName = packageA,
                splashWindowMs = 6500L,
                nowMs = 7500L
            )
        )
    }

    @Test
    fun highFrequencyContentEvents_doNotExtendSplashWindowOrOverwriteActivity() {
        val tracker = SplashSessionTracker()

        tracker.onWindowStateChanged(
            packageName = packageA,
            activityClassName = activityA,
            nowMs = 1000L
        )

        for (time in 1010L..8000L step 10L) {
            tracker.onWindowContentChanged(
                packageName = packageA,
                nowMs = time
            )
        }

        assertEquals(packageA, tracker.currentPackageName())
        assertEquals(activityA, tracker.currentActivityName())

        assertFalse(
            tracker.isInSplashWindow(
                packageName = packageA,
                splashWindowMs = 6500L,
                nowMs = 8000L
            )
        )
    }

    @Test
    fun contentEventBeforeStateEvent_doesNotCreateUnconfirmedSession() {
        val tracker = SplashSessionTracker()

        tracker.onWindowContentChanged(
            packageName = packageA,
            nowMs = 1000L
        )

        assertNull(tracker.currentPackageName())
        assertNull(tracker.currentActivityName())

        assertFalse(
            tracker.isInSplashWindow(
                packageName = packageA,
                splashWindowMs = 6500L,
                nowMs = 1000L
            )
        )
    }

    @Test
    fun foreignContentEvents_doNotHijackCurrentSession() {
        val tracker = SplashSessionTracker()

        tracker.onWindowStateChanged(
            packageName = packageA,
            activityClassName = activityA,
            nowMs = 1000L
        )

        tracker.onWindowContentChanged(
            packageName = packageB,
            nowMs = 1100L
        )

        tracker.onWindowContentChanged(
            packageName = "com.android.systemui",
            nowMs = 1200L
        )

        assertEquals(packageA, tracker.currentPackageName())
        assertEquals(activityA, tracker.currentActivityName())

        assertTrue(
            tracker.isInSplashWindow(
                packageName = packageA,
                splashWindowMs = 6500L,
                nowMs = 1200L
            )
        )

        assertFalse(
            tracker.isInSplashWindow(
                packageName = packageB,
                splashWindowMs = 6500L,
                nowMs = 1200L
            )
        )
    }

    @Test
    fun layoutAndControlClassNames_doNotOverwriteRealActivity() {
        val tracker = SplashSessionTracker()

        tracker.onWindowStateChanged(
            packageName = packageA,
            activityClassName = activityA,
            nowMs = 1000L
        )

        val invalidClassNames = listOf(
            "android.widget.FrameLayout",
            "android.widget.LinearLayout",
            "android.widget.TextView",
            "android.view.ViewGroup",
            "android.view.View",
            "android.webkit.WebView",
            "android.app.Dialog",
            "android.app.AlertDialog",
            "androidx.recyclerview.widget.RecyclerView",
            "androidx.constraintlayout.widget.ConstraintLayout",
            "androidx.compose.ui.platform.AndroidComposeView",
            "com.example.alpha.CustomLayout",
            "com.example.alpha.CustomView",
            "com.example.alpha.CustomDialog",
            "com.example.alpha.CustomFragment",
            "FrameLayout",
            "TextView",
            "",
            " "
        )

        invalidClassNames.forEachIndexed { index, name ->
            tracker.onWindowStateChanged(
                packageName = packageA,
                activityClassName = name,
                nowMs = 1100L + index
            )

            assertEquals(
                "普通控件类名不应覆盖真实 Activity：$name",
                activityA,
                tracker.currentActivityName()
            )
        }

        tracker.onWindowStateChanged(
            packageName = packageA,
            activityClassName = null,
            nowMs = 1500L
        )

        assertEquals(activityA, tracker.currentActivityName())
    }

    @Test
    fun relativeActivityName_isExpandedUsingCurrentPackage() {
        val tracker = SplashSessionTracker()

        tracker.onWindowStateChanged(
            packageName = packageA,
            activityClassName = ".SplashActivity",
            nowMs = 1000L
        )

        assertEquals(
            "com.example.alpha.SplashActivity",
            tracker.currentActivityName()
        )
    }

    @Test
    fun packageSwitch_resetsSplashAndClearsPreviousActivity() {
        val tracker = SplashSessionTracker()

        tracker.onWindowStateChanged(
            packageName = packageA,
            activityClassName = activityA,
            nowMs = 1000L
        )

        tracker.onWindowStateChanged(
            packageName = packageB,
            activityClassName = "android.widget.FrameLayout",
            nowMs = 9000L
        )

        assertEquals(packageB, tracker.currentPackageName())
        assertNull(tracker.currentActivityName())

        assertFalse(
            tracker.isInSplashWindow(
                packageName = packageA,
                splashWindowMs = 6500L,
                nowMs = 9000L
            )
        )

        assertTrue(
            tracker.isInSplashWindow(
                packageName = packageB,
                splashWindowMs = 6500L,
                nowMs = 9000L
            )
        )

        tracker.onWindowStateChanged(
            packageName = packageB,
            activityClassName = activityB,
            nowMs = 9200L
        )

        assertEquals(activityB, tracker.currentActivityName())

        assertFalse(
            tracker.isInSplashWindow(
                packageName = packageB,
                splashWindowMs = 6500L,
                nowMs = 15500L
            )
        )
    }

    @Test
    fun returningToPreviousApplication_startsNewSession() {
        val tracker = SplashSessionTracker()

        tracker.onWindowStateChanged(
            packageName = packageA,
            activityClassName = activityA,
            nowMs = 1000L
        )

        tracker.recordSkipExecuted(
            packageName = packageA,
            targetKey = targetA,
            nowMs = 1100L
        )

        tracker.onWindowStateChanged(
            packageName = packageB,
            activityClassName = activityB,
            nowMs = 1200L
        )

        tracker.onWindowStateChanged(
            packageName = packageA,
            activityClassName = activityA,
            nowMs = 1300L
        )

        assertTrue(
            tracker.isInSplashWindow(
                packageName = packageA,
                splashWindowMs = 6500L,
                nowMs = 1300L
            )
        )

        assertTrue(
            tracker.canExecuteSkip(
                packageName = packageA,
                targetKey = targetA,
                nowMs = 1300L
            )
        )
    }

    @Test
    fun cooldown_rejectsDuplicateUntilExactBoundary() {
        val tracker = SplashSessionTracker()

        tracker.onWindowStateChanged(
            packageName = packageA,
            activityClassName = activityA,
            nowMs = 1000L
        )

        assertTrue(
            tracker.canExecuteSkip(
                packageName = packageA,
                targetKey = targetA,
                nowMs = 1100L
            )
        )

        tracker.recordSkipExecuted(
            packageName = packageA,
            targetKey = targetA,
            nowMs = 1100L
        )

        assertFalse(
            tracker.canExecuteSkip(
                packageName = packageA,
                targetKey = targetA,
                nowMs = 1100L
            )
        )

        assertFalse(
            tracker.canExecuteSkip(
                packageName = packageA,
                targetKey = targetA,
                nowMs = 1999L
            )
        )

        assertTrue(
            tracker.canExecuteSkip(
                packageName = packageA,
                targetKey = targetA,
                nowMs = 2000L
            )
        )
    }

    @Test
    fun globalCooldown_preventsImmediateClickOnDifferentTarget() {
        val tracker = SplashSessionTracker()

        tracker.onWindowStateChanged(
            packageName = packageA,
            activityClassName = activityA,
            nowMs = 1000L
        )

        tracker.recordSkipExecuted(
            packageName = packageA,
            targetKey = targetA,
            nowMs = 1100L
        )

        assertFalse(
            tracker.canExecuteSkip(
                packageName = packageA,
                targetKey = targetB,
                nowMs = 1101L
            )
        )

        assertFalse(
            tracker.canExecuteSkip(
                packageName = packageA,
                targetKey = targetB,
                nowMs = 1999L
            )
        )

        assertTrue(
            tracker.canExecuteSkip(
                packageName = packageA,
                targetKey = targetB,
                nowMs = 2000L
            )
        )
    }

    @Test
    fun defaultMaximum_allowsOnlyTwoSuccessfulSkipsPerSession() {
        val tracker = SplashSessionTracker()

        tracker.onWindowStateChanged(
            packageName = packageA,
            activityClassName = activityA,
            nowMs = 1000L
        )

        tracker.recordSkipExecuted(
            packageName = packageA,
            targetKey = targetA,
            nowMs = 1100L
        )

        assertTrue(
            tracker.canExecuteSkip(
                packageName = packageA,
                targetKey = targetB,
                nowMs = 2000L
            )
        )

        tracker.recordSkipExecuted(
            packageName = packageA,
            targetKey = targetB,
            nowMs = 2000L
        )

        assertFalse(
            tracker.canExecuteSkip(
                packageName = packageA,
                targetKey = targetA,
                nowMs = 2900L
            )
        )

        assertFalse(
            tracker.canExecuteSkip(
                packageName = packageA,
                targetKey = "third_target",
                nowMs = 9000L
            )
        )

        tracker.onWindowStateChanged(
            packageName = packageA,
            activityClassName = "com.example.alpha.MainActivity",
            nowMs = 9100L
        )

        assertFalse(
            tracker.canExecuteSkip(
                packageName = packageA,
                targetKey = "third_target",
                nowMs = 9200L
            )
        )
    }

    @Test
    fun customMaximumAndCooldown_areRespected() {
        val tracker = SplashSessionTracker()

        tracker.onWindowStateChanged(
            packageName = packageA,
            activityClassName = activityA,
            nowMs = 0L
        )

        tracker.recordSkipExecuted(
            packageName = packageA,
            targetKey = targetA,
            nowMs = 0L
        )

        assertFalse(
            tracker.canExecuteSkip(
                packageName = packageA,
                targetKey = targetA,
                nowMs = 99L,
                cooldownMs = 100L,
                maxSkipsPerSplash = 3
            )
        )

        assertTrue(
            tracker.canExecuteSkip(
                packageName = packageA,
                targetKey = targetA,
                nowMs = 100L,
                cooldownMs = 100L,
                maxSkipsPerSplash = 3
            )
        )

        tracker.recordSkipExecuted(
            packageName = packageA,
            targetKey = targetA,
            nowMs = 100L
        )

        assertTrue(
            tracker.canExecuteSkip(
                packageName = packageA,
                targetKey = targetB,
                nowMs = 200L,
                cooldownMs = 100L,
                maxSkipsPerSplash = 3
            )
        )

        tracker.recordSkipExecuted(
            packageName = packageA,
            targetKey = targetB,
            nowMs = 200L
        )

        assertFalse(
            tracker.canExecuteSkip(
                packageName = packageA,
                targetKey = targetB,
                nowMs = 300L,
                cooldownMs = 100L,
                maxSkipsPerSplash = 3
            )
        )
    }

    @Test
    fun eligibilityChecks_doNotConsumeExecutionQuota() {
        val tracker = SplashSessionTracker()

        tracker.onWindowStateChanged(
            packageName = packageA,
            activityClassName = activityA,
            nowMs = 1000L
        )

        repeat(100) { index ->
            assertTrue(
                tracker.canExecuteSkip(
                    packageName = packageA,
                    targetKey = targetA,
                    nowMs = 1000L + index,
                    maxSkipsPerSplash = 1
                )
            )
        }

        tracker.recordSkipExecuted(
            packageName = packageA,
            targetKey = targetA,
            nowMs = 1200L
        )

        assertFalse(
            tracker.canExecuteSkip(
                packageName = packageA,
                targetKey = targetA,
                nowMs = 3000L,
                maxSkipsPerSplash = 1
            )
        )
    }

    @Test
    fun duplicateExecutionRecordAtSameTime_isIdempotent() {
        val tracker = SplashSessionTracker()

        tracker.onWindowStateChanged(
            packageName = packageA,
            activityClassName = activityA,
            nowMs = 1000L
        )

        repeat(3) {
            tracker.recordSkipExecuted(
                packageName = packageA,
                targetKey = targetA,
                nowMs = 1100L
            )
        }

        assertTrue(
            tracker.canExecuteSkip(
                packageName = packageA,
                targetKey = targetB,
                nowMs = 2000L,
                maxSkipsPerSplash = 2
            )
        )
    }

    @Test
    fun invalidExecutionRecord_doesNotPolluteCurrentSession() {
        val tracker = SplashSessionTracker()

        tracker.onWindowStateChanged(
            packageName = packageA,
            activityClassName = activityA,
            nowMs = 1000L
        )

        tracker.recordSkipExecuted(
            packageName = packageB,
            targetKey = targetA,
            nowMs = 1100L
        )

        tracker.recordSkipExecuted(
            packageName = packageA,
            targetKey = "",
            nowMs = 1100L
        )

        tracker.recordSkipExecuted(
            packageName = packageA,
            targetKey = targetA,
            nowMs = 999L
        )

        tracker.recordSkipExecuted(
            packageName = packageA,
            targetKey = targetA,
            nowMs = -1L
        )

        assertTrue(
            tracker.canExecuteSkip(
                packageName = packageA,
                targetKey = targetA,
                nowMs = 1100L,
                maxSkipsPerSplash = 1
            )
        )
    }

    @Test
    fun invalidArguments_areRejectedWithoutChangingSessionState() {
        val tracker = SplashSessionTracker()

        tracker.onWindowStateChanged(
            packageName = packageA,
            activityClassName = activityA,
            nowMs = 1000L
        )

        assertFalse(
            tracker.canExecuteSkip(
                packageName = packageB,
                targetKey = targetA,
                nowMs = 1100L
            )
        )

        assertFalse(
            tracker.canExecuteSkip(
                packageName = packageA,
                targetKey = " ",
                nowMs = 1100L
            )
        )

        assertFalse(
            tracker.canExecuteSkip(
                packageName = packageA,
                targetKey = targetA,
                nowMs = 1100L,
                cooldownMs = -1L
            )
        )

        assertFalse(
            tracker.canExecuteSkip(
                packageName = packageA,
                targetKey = targetA,
                nowMs = 1100L,
                maxSkipsPerSplash = 0
            )
        )

        assertFalse(
            tracker.canExecuteSkip(
                packageName = packageA,
                targetKey = targetA,
                nowMs = 1100L,
                maxSkipsPerSplash = -1
            )
        )

        assertFalse(
            tracker.isInSplashWindow(
                packageName = packageA,
                splashWindowMs = 0L,
                nowMs = 1100L
            )
        )

        assertFalse(
            tracker.isInSplashWindow(
                packageName = packageA,
                splashWindowMs = -1L,
                nowMs = 1100L
            )
        )

        assertEquals(packageA, tracker.currentPackageName())
        assertEquals(activityA, tracker.currentActivityName())
    }

    @Test
    fun staleEvents_doNotRollbackPackageActivityOrCooldown() {
        val tracker = SplashSessionTracker()

        tracker.onWindowStateChanged(
            packageName = packageA,
            activityClassName = activityA,
            nowMs = 1000L
        )

        tracker.onWindowContentChanged(
            packageName = packageA,
            nowMs = 2000L
        )

        tracker.onWindowStateChanged(
            packageName = packageB,
            activityClassName = activityB,
            nowMs = 1500L
        )

        tracker.onWindowStateChanged(
            packageName = packageA,
            activityClassName = "com.example.alpha.OldActivity",
            nowMs = 1800L
        )

        tracker.recordSkipExecuted(
            packageName = packageA,
            targetKey = targetA,
            nowMs = 1900L
        )

        assertEquals(packageA, tracker.currentPackageName())
        assertEquals(activityA, tracker.currentActivityName())

        assertFalse(
            tracker.canExecuteSkip(
                packageName = packageA,
                targetKey = targetA,
                nowMs = 1999L
            )
        )

        assertTrue(
            tracker.canExecuteSkip(
                packageName = packageA,
                targetKey = targetA,
                nowMs = 2000L
            )
        )
    }

    @Test
    fun invalidPackageEvents_doNotReplaceCurrentApplication() {
        val tracker = SplashSessionTracker()

        tracker.onWindowStateChanged(
            packageName = packageA,
            activityClassName = activityA,
            nowMs = 1000L
        )

        val invalidPackages = listOf(
            "",
            " ",
            ".invalid.package",
            "invalid.package.",
            "invalid..package",
            "invalid package",
            " package.with.space",
            "package/with/slash"
        )

        invalidPackages.forEachIndexed { index, invalid ->
            tracker.onWindowStateChanged(
                packageName = invalid,
                activityClassName = activityB,
                nowMs = 1100L + index
            )
        }

        assertEquals(packageA, tracker.currentPackageName())
        assertEquals(activityA, tracker.currentActivityName())
    }

    @Test
    fun excludedPackage_canBeObservedButNeverExecuted() {
        val tracker = SplashSessionTracker()

        val systemPackage = "com.android.systemui"

        tracker.onWindowStateChanged(
            packageName = systemPackage,
            activityClassName = null,
            nowMs = 1000L
        )

        assertEquals(systemPackage, tracker.currentPackageName())

        assertFalse(
            tracker.canExecuteSkip(
                packageName = systemPackage,
                targetKey = targetA,
                nowMs = 1100L
            )
        )

        tracker.recordSkipExecuted(
            packageName = systemPackage,
            targetKey = targetA,
            nowMs = 1100L
        )

        tracker.onWindowStateChanged(
            packageName = packageA,
            activityClassName = activityA,
            nowMs = 1200L
        )

        assertTrue(
            tracker.canExecuteSkip(
                packageName = packageA,
                targetKey = targetA,
                nowMs = 1200L
            )
        )
    }

    @Test
    fun largeMonotonicValues_doNotOverflowSplashOrCooldownCalculations() {
        val tracker = SplashSessionTracker()

        val startedAt = Long.MAX_VALUE - 2000L

        tracker.onWindowStateChanged(
            packageName = packageA,
            activityClassName = activityA,
            nowMs = startedAt
        )

        assertTrue(
            tracker.isInSplashWindow(
                packageName = packageA,
                splashWindowMs = 6500L,
                nowMs = Long.MAX_VALUE
            )
        )

        tracker.recordSkipExecuted(
            packageName = packageA,
            targetKey = targetA,
            nowMs = Long.MAX_VALUE - 900L
        )

        assertFalse(
            tracker.canExecuteSkip(
                packageName = packageA,
                targetKey = targetA,
                nowMs = Long.MAX_VALUE - 1L
            )
        )

        assertTrue(
            tracker.canExecuteSkip(
                packageName = packageA,
                targetKey = targetA,
                nowMs = Long.MAX_VALUE
            )
        )
    }

    @Test
    fun throttleGate_firstRequestCanExecuteImmediately() {
        val gate = ThrottleGate()

        assertEquals(0L, gate.nextDelayMs(0L))
        assertEquals(0L, gate.nextDelayMs(1000L))
        assertEquals(0L, gate.nextDelayMs(2000L))
    }

    @Test
    fun throttleGate_returnsExactRemainingDelay() {
        val gate = ThrottleGate(
            minIntervalMs = 120L
        )

        gate.markExecuted(1000L)

        assertEquals(120L, gate.nextDelayMs(1000L))
        assertEquals(119L, gate.nextDelayMs(1001L))
        assertEquals(100L, gate.nextDelayMs(1020L))
        assertEquals(60L, gate.nextDelayMs(1060L))
        assertEquals(1L, gate.nextDelayMs(1119L))
        assertEquals(0L, gate.nextDelayMs(1120L))
        assertEquals(0L, gate.nextDelayMs(1121L))
        assertEquals(0L, gate.nextDelayMs(5000L))
    }

    @Test
    fun throttleGate_queriesDoNotPostponeExecutionDeadline() {
        val gate = ThrottleGate(
            minIntervalMs = 120L
        )

        gate.markExecuted(1000L)

        for (nowMs in 1001L..1119L) {
            val delay = gate.nextDelayMs(nowMs)

            assertEquals(
                "连续查询不得推迟计划执行时刻",
                1120L,
                nowMs + delay
            )
        }

        assertEquals(0L, gate.nextDelayMs(1120L))

        gate.markExecuted(1120L)

        assertEquals(120L, gate.nextDelayMs(1120L))
        assertEquals(0L, gate.nextDelayMs(1240L))
    }

    @Test
    fun throttleGate_highFrequencyEventsNeverCauseStarvation() {
        val gate = ThrottleGate(
            minIntervalMs = 120L
        )

        val actualExecutionTimes = mutableListOf<Long>()

        var pendingExecutionAtMs: Long? = null

        for (nowMs in 0L..1200L step 5L) {
            val pending = pendingExecutionAtMs

            if (pending != null && nowMs >= pending) {
                gate.markExecuted(nowMs)
                actualExecutionTimes.add(nowMs)
                pendingExecutionAtMs = null
            }

            if (pendingExecutionAtMs == null) {
                val delay = gate.nextDelayMs(nowMs)

                if (delay == 0L) {
                    gate.markExecuted(nowMs)
                    actualExecutionTimes.add(nowMs)
                } else {
                    pendingExecutionAtMs = nowMs + delay
                }
            }
        }

        val expectedExecutionTimes = listOf(
            0L,
            120L,
            240L,
            360L,
            480L,
            600L,
            720L,
            840L,
            960L,
            1080L,
            1200L
        )

        assertEquals(
            expectedExecutionTimes,
            actualExecutionTimes
        )
    }

    @Test
    fun throttleGate_repeatedQueriesAtSameTimeAreIdempotent() {
        val gate = ThrottleGate(
            minIntervalMs = 120L
        )

        gate.markExecuted(1000L)

        repeat(1000) {
            assertEquals(
                70L,
                gate.nextDelayMs(1050L)
            )
        }

        assertEquals(0L, gate.nextDelayMs(1120L))
    }

    @Test
    fun throttleGate_zeroIntervalNeverDelaysValidEvents() {
        val gate = ThrottleGate(
            minIntervalMs = 0L
        )

        assertEquals(0L, gate.nextDelayMs(0L))

        gate.markExecuted(1000L)

        assertEquals(0L, gate.nextDelayMs(1000L))
        assertEquals(0L, gate.nextDelayMs(1001L))
        assertEquals(0L, gate.nextDelayMs(999L))
    }

    @Test
    fun throttleGate_outOfOrderExecutionDoesNotRollbackLastExecution() {
        val gate = ThrottleGate(
            minIntervalMs = 120L
        )

        gate.markExecuted(1000L)
        gate.markExecuted(900L)

        assertEquals(120L, gate.nextDelayMs(999L))
        assertEquals(120L, gate.nextDelayMs(1000L))
        assertEquals(70L, gate.nextDelayMs(1050L))
        assertEquals(0L, gate.nextDelayMs(1120L))
    }

    @Test
    fun throttleGate_rejectsNegativeIntervalAndClockValues() {
        assertThrows(
            IllegalArgumentException::class.java
        ) {
            ThrottleGate(
                minIntervalMs = -1L
            )
        }

        val gate = ThrottleGate()

        assertThrows(
            IllegalArgumentException::class.java
        ) {
            gate.nextDelayMs(-1L)
        }

        assertThrows(
            IllegalArgumentException::class.java
        ) {
            gate.markExecuted(-1L)
        }

        assertEquals(0L, gate.nextDelayMs(0L))
    }

    @Test
    fun throttleGate_largeClockValuesDoNotOverflow() {
        val gate = ThrottleGate(
            minIntervalMs = 120L
        )

        gate.markExecuted(Long.MAX_VALUE - 120L)

        assertEquals(
            120L,
            gate.nextDelayMs(Long.MAX_VALUE - 120L)
        )

        assertEquals(
            1L,
            gate.nextDelayMs(Long.MAX_VALUE - 1L)
        )

        assertEquals(
            0L,
            gate.nextDelayMs(Long.MAX_VALUE)
        )
    }
}
