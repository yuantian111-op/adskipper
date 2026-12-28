package com.adskipper.app.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * SplashShieldPolicy 与 SavedSkipCoordinate JVM 单元测试。
 */
class SplashShieldPolicyTest {

    private val pkgA = "com.example.alpha"
    private val pkgB = "com.example.beta"

    @Test
    fun savedSkipCoordinate_checksScreenDimensionsAndBoundsStrictly() {
        val saved = SavedSkipCoordinate(
            x = 960,
            y = 140,
            screenWidth = 1080,
            screenHeight = 2400,
            splashActivityShortName = "SplashActivity",
            updatedAtMs = 1000L
        )

        assertTrue(saved.isCompatibleWith(1080, 2400))
        assertFalse(saved.isCompatibleWith(2400, 1080))
        assertFalse(saved.isCompatibleWith(0, 2400))
        assertFalse(saved.isCompatibleWith(1080, 0))

        assertFalse(
            saved.copy(x = 0).isCompatibleWith(1080, 2400)
        )
        assertFalse(
            saved.copy(x = 1080).isCompatibleWith(1080, 2400)
        )
        assertFalse(
            saved.copy(y = 0).isCompatibleWith(1080, 2400)
        )
        assertFalse(
            saved.copy(y = 2400).isCompatibleWith(1080, 2400)
        )
    }

    @Test
    fun raiseShield_returnsFalseWhenShieldOrPolicyDisabled() {
        val policy = SplashShieldPolicy()

        assertFalse(
            policy.shouldRaiseShieldOnAppEnter(
                packageName = pkgA,
                activityClassName = "com.example.alpha.SplashActivity",
                nowMs = 1000L,
                shieldEnabled = false,
                policyEnabled = true
            )
        )

        assertFalse(
            policy.shouldRaiseShieldOnAppEnter(
                packageName = pkgA,
                activityClassName = "com.example.alpha.SplashActivity",
                nowMs = 1000L,
                shieldEnabled = true,
                policyEnabled = false
            )
        )
    }

    @Test
    fun raiseShield_alwaysTriggersOnExplicitSplashKeywordsEvenOnQuickReentry() {
        val policy = SplashShieldPolicy()
        policy.onPackageBackgrounded(pkgA, nowMs = 5000L)

        val splashActivities = listOf(
            "com.example.alpha.SplashActivity",
            "com.example.alpha.ui.LaunchPage",
            "com.example.alpha.WelcomeActivity",
            "com.example.alpha.BootScreen",
            "com.example.alpha.AdvertPage",
            "com.example.alpha.MyAdActivity",
            "com.example.alpha.GuideActivity",
            "com.example.alpha.StartActivity",
            "com.example.alpha.LoadingActivity",
            "com.example.alpha.EntryActivity",
            "com.example.alpha.InitActivity"
        )

        splashActivities.forEach { activity ->
            assertTrue(
                "Expected shield for splash activity: $activity",
                policy.shouldRaiseShieldOnAppEnter(
                    packageName = pkgA,
                    activityClassName = activity,
                    nowMs = 5200L,
                    shieldEnabled = true,
                    policyEnabled = true
                )
            )
        }
    }

    @Test
    fun raiseShield_suppressesQuickReentryAndSecondaryPages() {
        val policy = SplashShieldPolicy()
        policy.onPackageBackgrounded(pkgA, nowMs = 10_000L)

        assertFalse(
            policy.shouldRaiseShieldOnAppEnter(
                packageName = pkgA,
                activityClassName = "com.example.alpha.MainActivity",
                nowMs = 12_500L,
                shieldEnabled = true,
                policyEnabled = true,
                reentryGapMs = 2500L
            )
        )

        assertTrue(
            policy.shouldRaiseShieldOnAppEnter(
                packageName = pkgA,
                activityClassName = "com.example.alpha.MainActivity",
                nowMs = 12_501L,
                shieldEnabled = true,
                policyEnabled = true,
                reentryGapMs = 2500L
            )
        )

        val secondaryActivities = listOf(
            "com.example.alpha.ChatActivity",
            "com.example.alpha.SettingActivity",
            "com.example.alpha.DetailActivity",
            "com.example.alpha.SearchActivity",
            "com.example.alpha.PayActivity",
            "com.example.alpha.CheckoutActivity",
            "com.example.alpha.OrderActivity",
            "com.example.alpha.LoginActivity",
            "com.example.alpha.VerifyActivity"
        )

        secondaryActivities.forEach { activity ->
            assertFalse(
                "Expected no shield for secondary page after long gap: $activity",
                policy.shouldRaiseShieldOnAppEnter(
                    packageName = pkgA,
                    activityClassName = activity,
                    nowMs = 50_000L,
                    shieldEnabled = true,
                    policyEnabled = true
                )
            )
        }
    }

    @Test
    fun raiseShield_triggersOnFirstColdEnterWhenActivityNullOrUnknown() {
        val policy = SplashShieldPolicy()

        assertTrue(
            policy.shouldRaiseShieldOnAppEnter(
                packageName = pkgB,
                activityClassName = null,
                nowMs = 1000L,
                shieldEnabled = true,
                policyEnabled = true
            )
        )

        assertTrue(
            policy.shouldRaiseShieldOnAppEnter(
                packageName = pkgB,
                activityClassName = "com.example.beta.FeedActivity",
                nowMs = 1000L,
                shieldEnabled = true,
                policyEnabled = true
            )
        )
    }

    @Test
    fun dismissEarly_respectsAdCandidateGuardAndSplashKeywords() {
        val policy = SplashShieldPolicy()

        assertFalse(
            policy.shouldDismissEarly(
                activityClassName = "com.example.alpha.MainActivity",
                nodeCount = 100,
                elapsedSinceShieldMs = 1000L,
                hasAdCandidate = true
            )
        )

        assertFalse(
            policy.shouldDismissEarly(
                activityClassName = "com.example.alpha.SplashMainActivity",
                nodeCount = 80,
                elapsedSinceShieldMs = 1000L,
                hasAdCandidate = false
            )
        )
    }

    @Test
    fun dismissEarly_detectsMainPageAndGenericNodeThresholds() {
        val policy = SplashShieldPolicy()

        assertFalse(
            policy.shouldDismissEarly(
                activityClassName = "com.example.alpha.MainActivity",
                nodeCount = 16,
                elapsedSinceShieldMs = 119L,
                hasAdCandidate = false
            )
        )

        assertFalse(
            policy.shouldDismissEarly(
                activityClassName = "com.example.alpha.MainActivity",
                nodeCount = 15,
                elapsedSinceShieldMs = 120L,
                hasAdCandidate = false
            )
        )

        assertTrue(
            policy.shouldDismissEarly(
                activityClassName = "com.example.alpha.MainActivity",
                nodeCount = 16,
                elapsedSinceShieldMs = 120L,
                hasAdCandidate = false
            )
        )

        assertTrue(
            policy.shouldDismissEarly(
                activityClassName = "com.example.alpha.HomeFragment",
                nodeCount = 20,
                elapsedSinceShieldMs = 200L,
                hasAdCandidate = false
            )
        )

        assertTrue(
            policy.shouldDismissEarly(
                activityClassName = "tv.danmaku.bili.MainActivityV2",
                nodeCount = 10,
                elapsedSinceShieldMs = 0L,
                hasAdCandidate = false,
                hasMainNavigation = true
            )
        )

        assertFalse(
            policy.shouldDismissEarly(
                activityClassName = null,
                nodeCount = 27,
                elapsedSinceShieldMs = 320L,
                hasAdCandidate = false
            )
        )

        assertFalse(
            policy.shouldDismissEarly(
                activityClassName = null,
                nodeCount = 28,
                elapsedSinceShieldMs = 319L,
                hasAdCandidate = false
            )
        )

        assertTrue(
            policy.shouldDismissEarly(
                activityClassName = null,
                nodeCount = 28,
                elapsedSinceShieldMs = 320L,
                hasAdCandidate = false
            )
        )
    }

    @Test
    fun memoryTap_guardsOrientationToggleAndSingleShot() {
        val policy = SplashShieldPolicy()
        val saved = SavedSkipCoordinate(
            x = 950,
            y = 120,
            screenWidth = 1080,
            screenHeight = 2400,
            splashActivityShortName = "SplashActivity",
            updatedAtMs = 5000L
        )

        assertFalse(
            policy.shouldTriggerMemoryTap(
                saved = saved,
                currentActivityClassName = "com.example.alpha.SplashActivity",
                screenWidth = 1080,
                screenHeight = 2400,
                elapsedSinceEnterMs = 300L,
                alreadyMemoryTapped = false,
                turboMemoryEnabled = false
            )
        )

        assertFalse(
            policy.shouldTriggerMemoryTap(
                saved = saved,
                currentActivityClassName = "com.example.alpha.SplashActivity",
                screenWidth = 1080,
                screenHeight = 2400,
                elapsedSinceEnterMs = 300L,
                alreadyMemoryTapped = true,
                turboMemoryEnabled = true
            )
        )

        assertFalse(
            policy.shouldTriggerMemoryTap(
                saved = saved,
                currentActivityClassName = "com.example.alpha.SplashActivity",
                screenWidth = 2400,
                screenHeight = 1080,
                elapsedSinceEnterMs = 300L,
                alreadyMemoryTapped = false,
                turboMemoryEnabled = true
            )
        )
    }

    @Test
    fun memoryTap_checksElapsedWindowAndActivityMatching() {
        val policy = SplashShieldPolicy()
        val savedSplash = SavedSkipCoordinate(
            x = 950,
            y = 120,
            screenWidth = 1080,
            screenHeight = 2400,
            splashActivityShortName = "SplashActivity",
            updatedAtMs = 5000L
        )

        assertFalse(
            policy.shouldTriggerMemoryTap(
                saved = savedSplash,
                currentActivityClassName = "com.example.alpha.SplashActivity",
                screenWidth = 1080,
                screenHeight = 2400,
                elapsedSinceEnterMs = 139L,
                alreadyMemoryTapped = false,
                turboMemoryEnabled = true,
                nodeCount = 3
            )
        )

        assertTrue(
            policy.shouldTriggerMemoryTap(
                saved = savedSplash,
                currentActivityClassName = "com.example.alpha.splashactivity",
                screenWidth = 1080,
                screenHeight = 2400,
                elapsedSinceEnterMs = 140L,
                alreadyMemoryTapped = false,
                turboMemoryEnabled = true,
                nodeCount = 3
            )
        )

        // 绝不允许在 B 站 MainActivityV2 等主页宿主或正常节点多的页面上盲点记忆坐标
        assertFalse(
            policy.shouldTriggerMemoryTap(
                saved = savedSplash.copy(splashActivityShortName = "MainActivityV2"),
                currentActivityClassName = "tv.danmaku.bili.MainActivityV2",
                screenWidth = 1080,
                screenHeight = 2400,
                elapsedSinceEnterMs = 300L,
                alreadyMemoryTapped = false,
                turboMemoryEnabled = true,
                nodeCount = 3
            )
        )

        assertFalse(
            policy.shouldTriggerMemoryTap(
                saved = savedSplash,
                currentActivityClassName = "com.example.alpha.SplashActivity",
                screenWidth = 1080,
                screenHeight = 2400,
                elapsedSinceEnterMs = 300L,
                alreadyMemoryTapped = false,
                turboMemoryEnabled = true,
                nodeCount = 20
            )
        )

        assertFalse(
            policy.shouldTriggerMemoryTap(
                saved = savedSplash,
                currentActivityClassName = "com.example.alpha.SplashActivity",
                screenWidth = 1080,
                screenHeight = 2400,
                elapsedSinceEnterMs = 1201L,
                alreadyMemoryTapped = false,
                turboMemoryEnabled = true,
                nodeCount = 3
            )
        )

        val savedWithoutName = savedSplash.copy(splashActivityShortName = null)
        assertTrue(
            policy.shouldTriggerMemoryTap(
                saved = savedWithoutName,
                currentActivityClassName = "com.example.alpha.LaunchActivity",
                screenWidth = 1080,
                screenHeight = 2400,
                elapsedSinceEnterMs = 500L,
                alreadyMemoryTapped = false,
                turboMemoryEnabled = true,
                nodeCount = 4
            )
        )
    }

    @Test
    fun bilibiliRegression_blocksVideoPageShieldAndDetectsBottomNavTabs() {
        val policy = SplashShieldPolicy()

        assertFalse(
            policy.shouldRaiseShieldOnAppEnter(
                packageName = "tv.danmaku.bili",
                activityClassName = "com.bilibili.video.story.StoryVideoActivity",
                nowMs = 60_000L,
                shieldEnabled = true,
                policyEnabled = true
            )
        )

        val biliBottomTabs = listOf(
            UiNodeSnapshot(
                nodeId = 1,
                parentId = null,
                viewIdResourceName = "tv.danmaku.bili:id/tab_text",
                className = "android.widget.TextView",
                text = "首页",
                contentDescription = null,
                bounds = ScreenBounds(0, 2600, 250, 2800),
                isClickable = false,
                isEnabled = true,
                isVisibleToUser = true,
                windowLayer = 0,
                depth = 5
            ),
            UiNodeSnapshot(
                nodeId = 2,
                parentId = null,
                viewIdResourceName = "tv.danmaku.bili:id/tab_text",
                className = "android.widget.TextView",
                text = "我的",
                contentDescription = "我的,5之5,标签",
                bounds = ScreenBounds(1008, 2567, 1260, 2800),
                isClickable = true,
                isEnabled = true,
                isVisibleToUser = true,
                windowLayer = 0,
                depth = 5
            )
        )

        assertTrue(policy.hasMainNavigationContent(biliBottomTabs))
    }

    @Test
    fun turboSprintPhase_usesInclusiveZeroTo1800msRange() {
        val policy = SplashShieldPolicy()

        assertFalse(policy.isTurboSprintPhase(-1L))
        assertTrue(policy.isTurboSprintPhase(0L))
        assertTrue(policy.isTurboSprintPhase(900L))
        assertTrue(policy.isTurboSprintPhase(1800L))
        assertFalse(policy.isTurboSprintPhase(1801L))
    }

    @Test
    fun extractActivityShortName_normalizesFullAndRelativeNames() {
        assertNull(SplashShieldPolicy.extractActivityShortName(null))
        assertNull(SplashShieldPolicy.extractActivityShortName("   "))
        assertNull(SplashShieldPolicy.extractActivityShortName("com.example."))
        assertEquals(
            "SplashActivity",
            SplashShieldPolicy.extractActivityShortName("com.example.app.SplashActivity")
        )
        assertEquals(
            "SplashActivity",
            SplashShieldPolicy.extractActivityShortName(".SplashActivity")
        )
        assertEquals(
            "SplashActivity",
            SplashShieldPolicy.extractActivityShortName("SplashActivity")
        )
    }
}
