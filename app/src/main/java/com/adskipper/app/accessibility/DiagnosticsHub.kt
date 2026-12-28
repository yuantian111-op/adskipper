package com.adskipper.app.accessibility

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.ArrayDeque
import java.util.Collections
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class DiagnosticTraceItem(
    val timestampMs: Long,
    val packageName: String,
    val activityShortName: String?,
    val nodeCount: Int,
    val inSplashWindow: Boolean,
    val outcome: String
)

data class DiagnosticsState(
    val serviceLiveConnected: Boolean = false,
    val serviceConnectedAtMs: Long? = null,
    val lastEventAtMs: Long? = null,
    val lastPackageName: String? = null,
    val lastActivityShortName: String? = null,
    val lastDecisionSummary: String = "等待事件",
    val totalScansInSession: Long = 0L,
    val totalSkipsInSession: Long = 0L,
    val recentTraces: List<DiagnosticTraceItem> = emptyList()
)

object DiagnosticsHub {

    private const val MAX_TRACES = 30
    private const val MAX_OUTCOME_LENGTH = 100
    private const val MAX_PACKAGE_LENGTH = 200
    private const val MAX_ACTIVITY_LENGTH = 100

    private val lock = Any()

    private val traces = ArrayDeque<DiagnosticTraceItem>(MAX_TRACES)

    private val mutableState = MutableStateFlow(DiagnosticsState())

    val state: StateFlow<DiagnosticsState> = mutableState.asStateFlow()

    private val dateFormatter = DateTimeFormatter.ofPattern(
        "yyyy-MM-dd HH:mm:ss",
        Locale.SIMPLIFIED_CHINESE
    )

    private val timeFormatter = DateTimeFormatter.ofPattern(
        "HH:mm:ss.SSS",
        Locale.SIMPLIFIED_CHINESE
    )

    // 诊断时间统一使用 Unix 毫秒时间戳，不参与引擎冷却计算。
    fun markConnected(nowMs: Long) {
        synchronized(lock) {
            traces.clear()

            mutableState.value = DiagnosticsState(
                serviceLiveConnected = true,
                serviceConnectedAtMs = nowMs,
                lastDecisionSummary = "服务已连接，等待事件"
            )
        }
    }

    fun markDisconnected() {
        synchronized(lock) {
            val previous = mutableState.value

            if (!previous.serviceLiveConnected) {
                return
            }

            mutableState.value = previous.copy(
                serviceLiveConnected = false,
                serviceConnectedAtMs = null,
                lastDecisionSummary = "服务已断开"
            )
        }
    }

    fun recordScan(
        packageName: String,
        activityClassName: String?,
        nodeCount: Int,
        inSplashWindow: Boolean,
        outcome: String,
        isSkip: Boolean,
        nowMs: Long
    ) {
        val safePackageName = sanitize(
            packageName,
            MAX_PACKAGE_LENGTH
        ).ifBlank { "未知应用" }

        val shortActivity = activityClassName
            ?.substringAfterLast('.')
            ?.let { sanitize(it, MAX_ACTIVITY_LENGTH) }
            ?.takeIf { it.isNotBlank() }

        val summary = sanitize(
            outcome,
            MAX_OUTCOME_LENGTH
        ).ifBlank { "无匹配结果" }

        val item = DiagnosticTraceItem(
            timestampMs = nowMs,
            packageName = safePackageName,
            activityShortName = shortActivity,
            nodeCount = nodeCount.coerceAtLeast(0),
            inSplashWindow = inSplashWindow,
            outcome = summary
        )

        synchronized(lock) {
            val previous = mutableState.value

            if (!previous.serviceLiveConnected) {
                return
            }

            if (traces.size >= MAX_TRACES) {
                traces.removeLast()
            }

            traces.addFirst(item)

            mutableState.value = previous.copy(
                lastEventAtMs = nowMs,
                lastPackageName = safePackageName,
                lastActivityShortName = shortActivity,
                lastDecisionSummary = summary,
                totalScansInSession = increment(
                    previous.totalScansInSession
                ),
                totalSkipsInSession = if (isSkip) {
                    increment(previous.totalSkipsInSession)
                } else {
                    previous.totalSkipsInSession
                },
                recentTraces = Collections.unmodifiableList(
                    ArrayList(traces)
                )
            )
        }
    }

    fun buildReportText(
        systemSettingEnabled: Boolean,
        enabledAppCount: Int,
        activeRuleCount: Int,
        batteryIgnored: Boolean,
        appVersion: String
    ): String {
        val snapshot = state.value
        val zone = ZoneId.systemDefault()
        val nowMs = System.currentTimeMillis()

        val serviceStatus = when {
            snapshot.serviceLiveConnected -> "已连接"
            systemSettingEnabled -> "开关已开，但服务未连接"
            else -> "未连接"
        }

        return buildString {
            appendLine("瞬跳 · 故障诊断报告")
            appendLine("服务状态：$serviceStatus")
            appendLine("系统无障碍开关：${enabledText(systemSettingEnabled)}")
            appendLine("真实服务连接：${yesNo(snapshot.serviceLiveConnected)}")
            appendLine("已启用应用：${enabledAppCount.coerceAtLeast(0)}")
            appendLine("生效规则：${activeRuleCount.coerceAtLeast(0)}")
            appendLine("已忽略电池优化：${yesNo(batteryIgnored)}")
            appendLine("最近决策：${snapshot.lastDecisionSummary}")
            appendLine()

            appendLine("【本次服务会话】")
            appendLine(
                "连接时间：${formatTime(snapshot.serviceConnectedAtMs, zone)}"
            )
            appendLine(
                "最近扫描：${formatTime(snapshot.lastEventAtMs, zone)}"
            )
            appendLine("扫描次数：${snapshot.totalScansInSession}")
            appendLine("跳过次数：${snapshot.totalSkipsInSession}")
            appendLine("最近应用：${snapshot.lastPackageName ?: "暂无"}")
            appendLine(
                "最近页面：${snapshot.lastActivityShortName ?: "未知"}"
            )
            appendLine()

            appendLine("【运行环境】")
            appendLine("应用版本：${sanitize(appVersion, 40)}")
            appendLine("Android 版本：${android.os.Build.VERSION.RELEASE}")
            appendLine("SDK：${android.os.Build.VERSION.SDK_INT}")
            appendLine("设备品牌：${sanitize(android.os.Build.BRAND, 40)}")
            appendLine("设备型号：${sanitize(android.os.Build.MODEL, 80)}")
            appendLine("生成时间：${formatTime(nowMs, zone)}")
            appendLine()

            if (systemSettingEnabled && !snapshot.serviceLiveConnected) {
                appendLine("【检查建议】")
                appendLine("请尝试关闭并重新开启瞬跳无障碍服务。")
                appendLine("检查系统后台运行限制及省电策略。")
                appendLine()
            } else if (!systemSettingEnabled) {
                appendLine("【检查建议】")
                appendLine("请在系统无障碍设置中开启瞬跳。")
                appendLine()
            } else if (enabledAppCount <= 0 || activeRuleCount <= 0) {
                appendLine("【检查建议】")
                appendLine("请检查应用启用状态及广告识别规则。")
                appendLine()
            }

            appendLine("【最近扫描记录】")

            if (snapshot.recentTraces.isEmpty()) {
                appendLine("暂无扫描记录")
            } else {
                snapshot.recentTraces.forEach { item ->
                    val timestamp = formatTime(
                        item.timestampMs,
                        zone,
                        timeFormatter
                    )

                    val stage = if (item.inSplashWindow) {
                        "开屏"
                    } else {
                        "常规"
                    }

                    append(timestamp)
                    append(" | ")
                    append(item.packageName)
                    append(" | ")
                    append(item.activityShortName ?: "-")
                    append(" | ")
                    append(stage)
                    append(" | 节点 ")
                    append(item.nodeCount)
                    append(" | ")
                    appendLine(item.outcome)
                }
            }

            appendLine()
            append("报告不包含界面正文、节点树或设备唯一标识；")
            append("分享前请检查应用包名及页面名称。")
        }
    }

    private fun increment(value: Long): Long {
        return if (value < Long.MAX_VALUE) value + 1L else value
    }

    private fun sanitize(
        value: String,
        maxLength: Int
    ): String {
        return value
            .take(maxLength)
            .map { character ->
                if (character.isISOControl()) ' ' else character
            }
            .joinToString("")
            .trim()
    }

    private fun enabledText(enabled: Boolean): String {
        return if (enabled) "已开启" else "已关闭"
    }

    private fun yesNo(value: Boolean): String {
        return if (value) "是" else "否"
    }

    private fun formatTime(
        timestampMs: Long?,
        zone: ZoneId,
        formatter: DateTimeFormatter = dateFormatter
    ): String {
        if (timestampMs == null || timestampMs < 0L) {
            return "暂无"
        }

        return formatter.format(
            Instant.ofEpochMilli(timestampMs).atZone(zone)
        )
    }
}
