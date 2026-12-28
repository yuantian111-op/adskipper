package com.adskipper.app.accessibility

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Handler
import android.os.SystemClock
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView

/**
 * 极简无感开屏遮罩（零文字、无提示文案）。
 *
 * 支持两种纯净风格：
 * - 原生启动延续：自动匹配目标 App 启动背景色 + 居中原生图标，无缝延续系统冷启动画面；
 * - 极致纯色：仅覆盖与目标 App 启动背景一致的纯色，无任何图标或文字。
 */
class SplashShieldOverlay(
    private val context: Context,
    private val handler: Handler
) {

    companion object {
        private const val FADE_OUT_ICON_MS = 120L
        private const val FADE_OUT_SOLID_MS = 95L
        private const val FADE_BACKUP_EXTRA_MS = 60L
        private const val MIN_DURATION_MS = 500L
        private const val MAX_DURATION_MS = 5000L
        private const val ICON_SIZE_DP = 84f
        private const val EXIT_ICON_SCALE = 1.05f

        private const val LIGHT_FALLBACK_BG = Color.WHITE
        private const val DARK_FALLBACK_BG = Color.BLACK

        fun defaultFallbackColor(context: Context): Int {
            val nightMode =
                context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            return if (nightMode == Configuration.UI_MODE_NIGHT_YES) {
                DARK_FALLBACK_BG
            } else {
                LIGHT_FALLBACK_BG
            }
        }

        /**
         * 尝试从目标 App 的启动 Activity 主题或 Application 主题中读取真实启动背景纯色。
         * 读取失败或背景为非纯色图片时，回退到纯净系统白/黑底色。
         */
        fun resolveAppSplashBackgroundColor(
            context: Context,
            packageName: String
        ): Int {
            val fallback = defaultFallbackColor(context)
            return try {
                val pm = context.packageManager
                val targetContext = context.createPackageContext(packageName, 0)
                val themeResIds = LinkedHashSet<Int>(3)

                pm.getLaunchIntentForPackage(packageName)
                    ?.component
                    ?.let { component ->
                        try {
                            val actInfo = pm.getActivityInfo(component, 0)
                            val actTheme = actInfo.themeResource
                            if (actTheme != 0) {
                                themeResIds.add(actTheme)
                            }
                        } catch (_: Exception) {
                            // 忽略活动主题读取失败。
                        }
                    }

                try {
                    val appInfo = pm.getApplicationInfo(packageName, 0)
                    if (appInfo.theme != 0) {
                        themeResIds.add(appInfo.theme)
                    }
                } catch (_: Exception) {
                    // 忽略应用主题读取失败。
                }

                for (themeId in themeResIds) {
                    val color = extractSplashColorFromTheme(targetContext, themeId)
                    if (color != null) {
                        return color
                    }
                }

                fallback
            } catch (_: Exception) {
                fallback
            }
        }

        private fun extractSplashColorFromTheme(
            targetContext: Context,
            themeResId: Int
        ): Int? {
            val attrs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                intArrayOf(
                    android.R.attr.windowSplashScreenBackground,
                    android.R.attr.windowBackground
                )
            } else {
                intArrayOf(android.R.attr.windowBackground)
            }

            val typedArray = try {
                targetContext.theme.applyStyle(themeResId, true)
                targetContext.obtainStyledAttributes(themeResId, attrs)
            } catch (_: Exception) {
                return null
            }

            return try {
                val tv = TypedValue()
                for (index in attrs.indices) {
                    if (!typedArray.getValue(index, tv)) {
                        continue
                    }

                    if (
                        tv.type >= TypedValue.TYPE_FIRST_COLOR_INT &&
                        tv.type <= TypedValue.TYPE_LAST_COLOR_INT
                    ) {
                        val color = tv.data
                        if (Color.alpha(color) >= 240) {
                            return color or (0xFF shl 24)
                        }
                    }

                    if (tv.type == TypedValue.TYPE_REFERENCE && tv.resourceId != 0) {
                        val drawable = try {
                            typedArray.getDrawable(index)
                        } catch (_: Exception) {
                            null
                        }
                        if (drawable is ColorDrawable) {
                            val color = drawable.color
                            if (Color.alpha(color) >= 240) {
                                return color or (0xFF shl 24)
                            }
                        }
                    }
                }
                null
            } catch (_: Exception) {
                null
            } finally {
                typedArray.recycle()
            }
        }
    }

    private val windowManager: WindowManager? =
        context.getSystemService(WindowManager::class.java)

    private val interpolator = AccelerateDecelerateInterpolator()

    private var rootView: FrameLayout? = null
    private var iconView: ImageView? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    private var attached = false
    private var dismissing = false
    private var currentPackage: String? = null
    private var currentPureSolid = false
    private var shownAtMs = 0L

    private val timeoutRunnable = Runnable {
        dismiss(immediate = false)
    }

    private val fadeBackupRunnable = Runnable {
        if (dismissing && attached) {
            removeViewNow()
        }
    }

    val isShowing: Boolean
        get() = attached && !dismissing

    val showingPackage: String?
        get() = if (attached) currentPackage else null

    val shownAtElapsedMs: Long
        get() = if (attached) shownAtMs else 0L

    fun show(
        packageName: String,
        backgroundColor: Int,
        appIcon: Drawable?,
        pureSolidOnly: Boolean,
        maxDurationMs: Long
    ) {
        val manager = windowManager ?: return
        val safeDuration = maxDurationMs.coerceIn(MIN_DURATION_MS, MAX_DURATION_MS)
        val now = SystemClock.elapsedRealtime()

        handler.removeCallbacks(timeoutRunnable)
        handler.removeCallbacks(fadeBackupRunnable)

        val root = ensureViews()
        val params = ensureLayoutParams()

        root.setBackgroundColor(backgroundColor)
        currentPureSolid = pureSolidOnly

        iconView?.let { icon ->
            icon.animate().cancel()
            icon.scaleX = 1f
            icon.scaleY = 1f
            icon.alpha = 1f
            if (!pureSolidOnly && appIcon != null) {
                icon.setImageDrawable(appIcon)
                icon.visibility = View.VISIBLE
            } else {
                icon.setImageDrawable(null)
                icon.visibility = View.GONE
            }
        }

        root.animate().cancel()
        root.alpha = 1f
        dismissing = false

        if (attached) {
            if (currentPackage != packageName) {
                currentPackage = packageName
                shownAtMs = now
            }
            handler.postDelayed(timeoutRunnable, safeDuration)
            return
        }

        val added = try {
            manager.addView(root, params)
            true
        } catch (_: RuntimeException) {
            false
        }

        if (added) {
            attached = true
            currentPackage = packageName
            shownAtMs = now
            handler.postDelayed(timeoutRunnable, safeDuration)
        } else {
            attached = false
            currentPackage = null
            shownAtMs = 0L
            iconView?.setImageDrawable(null)
        }
    }

    fun dismiss(immediate: Boolean = false) {
        handler.removeCallbacks(timeoutRunnable)

        if (!attached) {
            handler.removeCallbacks(fadeBackupRunnable)
            dismissing = false
            currentPackage = null
            shownAtMs = 0L
            return
        }

        val root = rootView
        if (immediate || root == null) {
            handler.removeCallbacks(fadeBackupRunnable)
            root?.animate()?.cancel()
            iconView?.animate()?.cancel()
            removeViewNow()
            return
        }

        if (dismissing) {
            return
        }

        dismissing = true
        val fadeDuration = if (currentPureSolid) FADE_OUT_SOLID_MS else FADE_OUT_ICON_MS
        root.animate().cancel()
        handler.postDelayed(fadeBackupRunnable, fadeDuration + FADE_BACKUP_EXTRA_MS)

        try {
            if (!currentPureSolid) {
                iconView?.takeIf { it.visibility == View.VISIBLE }?.let { icon ->
                    icon.animate().cancel()
                    icon.animate()
                        .scaleX(EXIT_ICON_SCALE)
                        .scaleY(EXIT_ICON_SCALE)
                        .setDuration(fadeDuration)
                        .setInterpolator(interpolator)
                        .start()
                }
            }

            root.animate()
                .alpha(0f)
                .setDuration(fadeDuration)
                .setInterpolator(interpolator)
                .withEndAction {
                    if (dismissing && attached) {
                        handler.removeCallbacks(fadeBackupRunnable)
                        removeViewNow()
                    }
                }
                .start()
        } catch (_: RuntimeException) {
            handler.removeCallbacks(fadeBackupRunnable)
            removeViewNow()
        }
    }

    private fun removeViewNow() {
        val manager = windowManager
        val root = rootView

        if (manager != null && root != null) {
            try {
                root.animate().cancel()
                iconView?.animate()?.cancel()
            } catch (_: RuntimeException) {
                // 忽略动画取消异常。
            }

            try {
                manager.removeViewImmediate(root)
            } catch (_: RuntimeException) {
                // 视图可能已被系统提前移除。
            }
        }

        iconView?.apply {
            setImageDrawable(null)
            scaleX = 1f
            scaleY = 1f
            visibility = View.GONE
        }
        root?.alpha = 1f
        attached = false
        dismissing = false
        currentPackage = null
        shownAtMs = 0L
    }

    private fun ensureViews(): FrameLayout {
        rootView?.let { return it }

        val frame = FrameLayout(context).apply {
            isClickable = false
            isFocusable = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        }

        val iconSize = dpToPx(ICON_SIZE_DP)
        val icon = ImageView(context).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            visibility = View.GONE
        }
        frame.addView(
            icon,
            FrameLayout.LayoutParams(
                iconSize,
                iconSize,
                Gravity.CENTER
            )
        )

        rootView = frame
        iconView = icon
        return frame
    }

    private fun ensureLayoutParams(): WindowManager.LayoutParams {
        layoutParams?.let { return it }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            windowAnimations = 0
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        layoutParams = params
        return params
    }

    private fun dpToPx(dp: Float): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            dp,
            context.resources.displayMetrics
        ).toInt().coerceAtLeast(1)
    }
}
