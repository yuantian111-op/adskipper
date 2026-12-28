package com.adskipper.app.ui.apps

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.adskipper.app.ui.MainUiState
import com.adskipper.app.ui.components.AnimeDot
import com.adskipper.app.ui.components.AnimeIconBadge
import com.adskipper.app.ui.components.AnimeStatusPill
import com.adskipper.app.ui.theme.animeAccents

/**
 * 看板娘的一句动态短语：跟随已保护数量变化，加载中 / 空列表也有温柔提示。
 */
internal fun appsMascotLine(state: MainUiState): String {
    val total = state.allApps.size
    val enabled = state.enabledAppCount
    return when {
        state.appsLoading && total == 0 -> "正在翻应用清单，稍等一下下～"
        total == 0 -> "还没找到可以守护的应用，点右上角刷新试试吧。"
        enabled == 0 -> "还没有启用守护，先从「仅启用推荐」开始吧！"
        enabled >= total -> "全部 $total 个应用都在守护中，太可靠啦！"
        else -> "已经守护了 $enabled 个应用，继续保持！"
    }
}

/**
 * 页面顶部非常克制的柔和渐变氛围：青色纵向淡出 + 两枚低透明度光晕。
 * 仅作背景装饰，不参与点击与布局，不遮挡内容。
 */
@Composable
internal fun AppsTopAtmosphere(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val accents = animeAccents()
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(280.dp)
            .drawBehind {
                drawRect(
                    brush = Brush.verticalGradient(
                        colorStops = arrayOf(
                            0f to colors.primaryContainer.copy(alpha = 0.62f),
                            0.46f to colors.primaryContainer.copy(alpha = 0.18f),
                            1f to Color.Transparent
                        )
                    )
                )
                val violetCenter = Offset(size.width * 0.88f, size.height * 0.12f)
                val violetRadius = size.width * 0.44f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(accents.violet.copy(alpha = 0.14f), Color.Transparent),
                        center = violetCenter,
                        radius = violetRadius
                    ),
                    radius = violetRadius,
                    center = violetCenter
                )
                val tealCenter = Offset(size.width * 0.08f, size.height * 0.32f)
                val tealRadius = size.width * 0.36f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(accents.teal.copy(alpha = 0.10f), Color.Transparent),
                        center = tealCenter,
                        radius = tealRadius
                    ),
                    radius = tealRadius,
                    center = tealCenter
                )
            }
    )
}

/**
 * 二次元标题条：小标签 + 图标徽章 + 大标题 + 副文案 + 已保护进度胶囊 + 圆底刷新徽章。
 */
@Composable
internal fun AppsHeader(
    state: MainUiState,
    onRefresh: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val accents = animeAccents()
    val total = state.allApps.size
    val progressText = when {
        state.appsLoading && total == 0 -> "守护中 · 正在读取应用"
        total == 0 -> "暂未发现可守护应用"
        else -> "守护中 ${state.enabledAppCount} / $total"
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AnimeIconBadge(
                icon = Icons.Rounded.Apps,
                containerColor = colors.primaryContainer,
                contentColor = colors.onPrimaryContainer,
                size = 46.dp,
                iconSize = 23.dp
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AnimeDot(color = accents.teal, size = 6.dp)
                    Text(
                        text = "应用守护台",
                        style = MaterialTheme.typography.labelSmall,
                        color = accents.tealInk,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = "应用管理",
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.onBackground
                )
                Text(
                    text = "逐个应用定制，让每次开屏都清爽",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
            }
            RefreshBadge(
                enabled = !state.appsLoading,
                onClick = onRefresh
            )
        }
        AnimeStatusPill(
            text = progressText,
            modifier = Modifier.padding(start = 2.dp),
            containerColor = colors.primaryContainer.copy(alpha = 0.92f),
            contentColor = colors.onPrimaryContainer,
            icon = Icons.Rounded.VerifiedUser
        )
    }
}

/**
 * 圆底徽章式刷新按钮：保留 contentDescription 与加载中禁用态。
 */
@Composable
private fun RefreshBadge(
    enabled: Boolean,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val accents = animeAccents()
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(44.dp),
        shape = CircleShape,
        color = colors.surfaceContainerLowest.copy(alpha = 0.94f),
        contentColor = accents.tealInk,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        border = BorderStroke(
            width = 1.dp,
            color = colors.primary.copy(alpha = if (enabled) 0.32f else 0.14f)
        )
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = "刷新应用列表",
                modifier = Modifier.size(21.dp),
                tint = if (enabled) accents.tealInk else colors.onSurfaceVariant.copy(alpha = 0.45f)
            )
        }
    }
}
