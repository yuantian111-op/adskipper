package com.adskipper.app.accessibility

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.os.Build
import android.util.DisplayMetrics
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.adskipper.app.engine.DefaultSkipRules
import com.adskipper.app.engine.ScreenBounds
import com.adskipper.app.engine.UiNodeSnapshot
import java.util.ArrayDeque
import java.util.Collections
import java.util.concurrent.atomic.AtomicBoolean

data class ExtractedScanData(
    val snapshots: List<UiNodeSnapshot>,
    val nodeRefs: Map<Int, AccessibilityNodeInfo>,
    val hasOverlayWindow: Boolean = false
) {

    private val released = AtomicBoolean(false)

    fun recycleAll() {
        if (!released.compareAndSet(false, true)) {
            return
        }

        nodeRefs.values.forEach { node ->
            node.releaseSafely()
        }
    }
}

class AccessibilityNodeExtractor {

    companion object {
        private const val MAX_NODES = 320
        private const val MAX_DEPTH = 28
        private const val MAX_PARENT_LEVELS = 24
        private const val MAX_ROOTS = 32
        private const val MAX_CHILD_REQUESTS = 640
        private const val MAX_RAW_LABEL_LENGTH = 129
        private const val MAX_CLASS_LENGTH = 256
        private const val MAX_VIEW_ID_LENGTH = 512
        private const val SUB_FULLSCREEN_WIDTH_PERCENT = 88
        private const val SUB_FULLSCREEN_HEIGHT_PERCENT = 78
    }

    private data class WindowMeta(
        val window: AccessibilityWindowInfo,
        val id: Int,
        val layer: Int,
        val isFocused: Boolean,
        val isActive: Boolean
    )

    private data class PendingNode(
        val node: AccessibilityNodeInfo,
        val parentId: Int?,
        val depth: Int,
        val layer: Int
    )

    fun extract(
        service: AccessibilityService,
        event: AccessibilityEvent?,
        packageName: String,
        screenWidth: Int = 0,
        screenHeight: Int = 0
    ): ExtractedScanData {
        if (DefaultSkipRules.isAlwaysExcludedPackage(packageName)) {
            return ExtractedScanData(emptyList(), emptyMap())
        }

        val (effScreenW, effScreenH) = resolveScreenSize(service, screenWidth, screenHeight)
        val snapshots = ArrayList<UiNodeSnapshot>(MAX_NODES)
        val refs = LinkedHashMap<Int, AccessibilityNodeInfo>(MAX_NODES)
        val pending = ArrayDeque<PendingNode>()
        val discovered = HashSet<AccessibilityNodeInfo>()
        val windowLayers = HashMap<Int, Int>()
        val rect = Rect()
        val windowRect = Rect()

        var completed = false
        var childRequests = 0
        var hasOverlayWindow = false

        fun enqueue(
            node: AccessibilityNodeInfo,
            parentId: Int?,
            depth: Int,
            layer: Int
        ) {
            var retained = false

            try {
                if (discovered.size >= MAX_NODES || depth > MAX_DEPTH) {
                    return
                }

                if (node.packageName?.toString() != packageName) {
                    return
                }

                if (!discovered.add(node)) {
                    return
                }

                pending.addLast(
                    PendingNode(
                        node = node,
                        parentId = parentId,
                        depth = depth,
                        layer = layer
                    )
                )

                retained = true
            } catch (_: RuntimeException) {
                // 节点可能已随窗口切换失效。
            } finally {
                if (!retained) {
                    node.releaseSafely()
                }
            }
        }

        try {
            // 第一条路径：按 layer 降序 + isFocused/isActive 优先采集应用窗口，并识别弹窗浮层窗口。
            val windows = platformValue {
                service.windows
            }.orEmpty()

            try {
                val appWindows = ArrayList<WindowMeta>(windows.size)

                for (window in windows) {
                    val type = platformValue { window.type } ?: continue
                    if (type != AccessibilityWindowInfo.TYPE_APPLICATION) {
                        continue
                    }

                    val layer = platformValue { window.layer } ?: continue
                    val windowId = platformValue { window.id } ?: continue
                    val isFocused = platformValue { window.isFocused } == true
                    val isActive = platformValue { window.isActive } == true

                    windowLayers[windowId] = layer
                    appWindows.add(
                        WindowMeta(
                            window = window,
                            id = windowId,
                            layer = layer,
                            isFocused = isFocused,
                            isActive = isActive
                        )
                    )
                }

                val orderedWindows = appWindows.sortedWith(
                    compareByDescending<WindowMeta> { it.layer }
                        .thenByDescending { it.isFocused }
                        .thenByDescending { it.isActive }
                )

                val visiblePackageLayers = HashSet<Int>()
                var topVisibleWindowFound = false
                var topVisibleIsFocusedOrActive = false
                var topPackageWindowIsSubFullscreen = false
                var topActivePackageWindowFound = false

                for (meta in orderedWindows) {
                    val root = platformValue { meta.window.root } ?: continue
                    val rootPkg = platformValue { root.packageName?.toString() }

                    if (rootPkg != packageName) {
                        root.releaseSafely()
                        continue
                    }

                    // 仅统计可见且有有效面积的同包 TYPE_APPLICATION 窗口，排除后台残影与同层双窗口误判。
                    windowRect.setEmpty()
                    val boundsRead = platformValue {
                        meta.window.getBoundsInScreen(windowRect)
                        true
                    } == true
                    val hasValidArea = boundsRead && windowRect.width() > 0 && windowRect.height() > 0
                    val isRootVisible = platformValue { root.isVisibleToUser } == true

                    if (hasValidArea && isRootVisible) {
                        visiblePackageLayers.add(meta.layer)

                        val isFocusedOrActive = meta.isFocused || meta.isActive
                        if (!topVisibleWindowFound) {
                            topVisibleWindowFound = true
                            topVisibleIsFocusedOrActive = isFocusedOrActive
                        }

                        if (
                            effScreenW > 0 &&
                            effScreenH > 0 &&
                            isFocusedOrActive &&
                            !topActivePackageWindowFound
                        ) {
                            topActivePackageWindowFound = true
                            topPackageWindowIsSubFullscreen =
                                windowRect.width() < (effScreenW * SUB_FULLSCREEN_WIDTH_PERCENT / 100) ||
                                    windowRect.height() < (effScreenH * SUB_FULLSCREEN_HEIGHT_PERCENT / 100)
                        }
                    }

                    if (pending.size >= MAX_ROOTS - 2) {
                        root.releaseSafely()
                        continue
                    }

                    enqueue(
                        node = root,
                        parentId = null,
                        depth = 0,
                        layer = meta.layer
                    )
                }

                val hasMultiLayerActiveOverlay =
                    visiblePackageLayers.size >= 2 &&
                        topVisibleWindowFound &&
                        topVisibleIsFocusedOrActive
                hasOverlayWindow = topPackageWindowIsSubFullscreen || hasMultiLayerActiveOverlay
            } finally {
                windows.forEach { window ->
                    window.releaseSafely()
                }
            }

            // 第二条路径：活动窗口根节点。
            platformValue { service.rootInActiveWindow }?.let { root ->
                val windowId = platformValue { root.windowId }

                enqueue(
                    node = root,
                    parentId = null,
                    depth = 0,
                    layer = windowLayers[windowId] ?: 0
                )
            }

            // 第三条路径：从事件来源沿父链寻找根节点。
            if (event?.packageName?.toString() == packageName) {
                val source = platformValue { event.source }

                if (source != null) {
                    val root = ascendToRoot(source, packageName)

                    if (root != null) {
                        val windowId = platformValue { root.windowId }

                        enqueue(
                            node = root,
                            parentId = null,
                            depth = 0,
                            layer = windowLayers[windowId] ?: 0
                        )
                    }
                }
            }

            // 广度优先遍历，多个根节点共享同一预算并去重。
            while (pending.isNotEmpty() && snapshots.size < MAX_NODES) {
                val entry = pending.removeFirst()
                val node = entry.node
                var retained = false

                try {
                    val id = snapshots.size + 1

                    val snapshot = createSnapshot(
                        node = node,
                        nodeId = id,
                        parentId = entry.parentId,
                        depth = entry.depth,
                        layer = entry.layer,
                        rect = rect
                    )

                    snapshots.add(snapshot)
                    refs[id] = node
                    retained = true

                    if (
                        entry.depth >= MAX_DEPTH ||
                        discovered.size >= MAX_NODES ||
                        childRequests >= MAX_CHILD_REQUESTS ||
                        node.isPassword
                    ) {
                        continue
                    }

                    val childCount = node.childCount.coerceIn(
                        0,
                        MAX_CHILD_REQUESTS - childRequests
                    )

                    for (index in 0 until childCount) {
                        if (discovered.size >= MAX_NODES) {
                            break
                        }

                        childRequests += 1

                        val child = platformValue {
                            node.getChild(index)
                        } ?: continue

                        enqueue(
                            node = child,
                            parentId = id,
                            depth = entry.depth + 1,
                            layer = entry.layer
                        )
                    }
                } catch (_: RuntimeException) {
                    // 单个失效节点不影响其他窗口的采集。
                } finally {
                    if (!retained) {
                        node.releaseSafely()
                    }
                }
            }

            val result = ExtractedScanData(
                snapshots = Collections.unmodifiableList(snapshots),
                nodeRefs = Collections.unmodifiableMap(refs),
                hasOverlayWindow = hasOverlayWindow
            )

            completed = true
            return result
        } finally {
            while (pending.isNotEmpty()) {
                pending.removeFirst().node.releaseSafely()
            }

            if (!completed) {
                refs.values.forEach { node ->
                    node.releaseSafely()
                }
            }

            discovered.clear()
        }
    }

    private fun ascendToRoot(
        source: AccessibilityNodeInfo,
        packageName: String
    ): AccessibilityNodeInfo? {
        var current = source
        var transferred = false

        try {
            if (current.packageName?.toString() != packageName) {
                return null
            }

            val sourceWindowId = current.windowId

            for (level in 0 until MAX_PARENT_LEVELS) {
                val parent = platformValue { current.parent } ?: break
                var accepted = false

                try {
                    if (
                        parent == current ||
                        parent.windowId != sourceWindowId ||
                        parent.packageName?.toString() != packageName
                    ) {
                        break
                    }

                    val previous = current
                    current = parent
                    accepted = true
                    previous.releaseSafely()
                } finally {
                    if (!accepted) {
                        parent.releaseSafely()
                    }
                }
            }

            transferred = true
            return current
        } catch (_: RuntimeException) {
            return null
        } finally {
            if (!transferred) {
                current.releaseSafely()
            }
        }
    }

    private fun createSnapshot(
        node: AccessibilityNodeInfo,
        nodeId: Int,
        parentId: Int?,
        depth: Int,
        layer: Int,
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
                    ?.takeIf { it.length <= MAX_VIEW_ID_LENGTH }
            },
            className = if (sensitive) {
                "android.widget.EditText"
            } else {
                node.className?.toString()?.take(MAX_CLASS_LENGTH)
            },
            text = if (sensitive) null else readLabel(node.text),
            contentDescription = if (sensitive) {
                null
            } else {
                readLabel(node.contentDescription)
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
            windowLayer = layer,
            depth = depth
        )
    }

    // 保留超长标记所需的第 129 个字符，避免截断后绕过引擎长度守卫。
    private fun readLabel(value: CharSequence?): String? {
        if (value == null) {
            return null
        }

        return value.subSequence(
            0,
            minOf(value.length, MAX_RAW_LABEL_LENGTH)
        ).toString()
    }

    @Suppress("DEPRECATION")
    private fun resolveScreenSize(
        service: AccessibilityService,
        providedWidth: Int,
        providedHeight: Int
    ): Pair<Int, Int> {
        if (providedWidth > 0 && providedHeight > 0) {
            return providedWidth to providedHeight
        }

        return try {
            val manager = service.getSystemService(WindowManager::class.java)
                ?: return 0 to 0

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val bounds = manager.currentWindowMetrics.bounds
                bounds.width() to bounds.height()
            } else {
                val metrics = DisplayMetrics()
                manager.defaultDisplay.getRealMetrics(metrics)
                metrics.widthPixels to metrics.heightPixels
            }
        } catch (_: RuntimeException) {
            0 to 0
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
}

@Suppress("DEPRECATION")
internal fun AccessibilityNodeInfo.releaseSafely() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        return
    }

    try {
        recycle()
    } catch (_: RuntimeException) {
        // 兼容部分系统实现中已经失效的节点。
    }
}

@Suppress("DEPRECATION")
internal fun AccessibilityWindowInfo.releaseSafely() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        return
    }

    try {
        recycle()
    } catch (_: RuntimeException) {
        // 窗口可能已经被系统移除。
    }
}
