package com.adskipper.app.ui.home

import java.math.BigDecimal
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * 首页纯展示格式化工具：行为与重构前 HomeScreen 内的实现保持一致。
 */

/** 按每次跳过节省 5 秒估算省时。 */
internal fun formatSavedTime(count: Int): String {
    val seconds = count.coerceAtLeast(0).toLong() * 5L
    return when {
        seconds < 60L -> "$seconds 秒"
        seconds < 3600L -> String.format(Locale.CHINA, "%.1f 分钟", seconds / 60.0)
        else -> String.format(Locale.CHINA, "%.1f 小时", seconds / 3600.0)
    }
}

/** 默认开屏识别时间：0 展示为已关闭，整秒不带小数，其余保留有效小数。 */
internal fun formatWindow(ms: Long): String = when {
    ms == 0L -> "已关闭"
    ms % 1000L == 0L -> "${ms / 1000L} 秒"
    else -> "${BigDecimal.valueOf(ms, 3).stripTrailingZeros().toPlainString()} 秒"
}

/** 跳过记录时间展示格式：MM-dd HH:mm。 */
internal val LOG_TIME_FORMAT: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MM-dd HH:mm", Locale.CHINA)
