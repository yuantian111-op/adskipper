package com.adskipper.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.adskipper.app.ui.components.AnimeGlassCard
import com.adskipper.app.ui.components.AnimeIconBadge
import com.adskipper.app.ui.theme.animeAccents

/**
 * 今日 / 累计双徽章战绩区：完整保留今日、累计、跳过次数与省时信息。
 */
@Composable
internal fun BattleStatsSection(
    todayCount: Int,
    totalCount: Int,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val accents = animeAccents()

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            StatBadgeCard(
                title = "今日跳过",
                count = todayCount,
                icon = Icons.Rounded.Today,
                accent = accents.teal,
                accentInk = accents.tealInk,
                badgeContainer = colors.primaryContainer,
                badgeContent = colors.onPrimaryContainer,
                modifier = Modifier.weight(1f)
            )
            StatBadgeCard(
                title = "累计护航",
                count = totalCount,
                icon = Icons.Rounded.Schedule,
                accent = accents.violet,
                accentInk = accents.violetInk,
                badgeContainer = colors.secondaryContainer,
                badgeContent = colors.onSecondaryContainer,
                modifier = Modifier.weight(1f)
            )
        }
        Text(
            text = "按每次跳过节省 5 秒估算",
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant
        )
    }
}

@Composable
private fun StatBadgeCard(
    title: String,
    count: Int,
    icon: ImageVector,
    accent: Color,
    accentInk: Color,
    badgeContainer: Color,
    badgeContent: Color,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val safeCount = count.coerceAtLeast(0)

    AnimeGlassCard(
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        contentPadding = PaddingValues(14.dp)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            // 柔和渐变角饰：只做低透明度点缀，不干扰数字阅读。
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 26.dp, y = (-26).dp)
                    .size(82.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                accent.copy(alpha = 0.24f),
                                accent.copy(alpha = 0f)
                            )
                        )
                    )
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AnimeIconBadge(
                        icon = icon,
                        size = 32.dp,
                        iconSize = 17.dp,
                        containerColor = badgeContainer,
                        contentColor = badgeContent
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = safeCount.toString(),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = colors.onSurface,
                        maxLines = 1
                    )
                    Spacer(Modifier.width(3.dp))
                    Text(
                        text = "次",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }
                Text(
                    text = "省时 ${formatSavedTime(safeCount)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = accentInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * 应用管理入口：保留「已启用 X 个应用 / 正在读取本机应用」信息，新增启用进度条。
 */
@Composable
internal fun AppEntryCard(
    enabledCount: Int,
    totalCount: Int,
    loading: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val accents = animeAccents()
    val progress = if (totalCount > 0) {
        (enabledCount.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    AnimeGlassCard(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AnimeIconBadge(
                icon = Icons.Rounded.Apps,
                size = 42.dp,
                iconSize = 21.dp,
                containerColor = colors.secondaryContainer,
                contentColor = colors.onSecondaryContainer
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = "应用管理",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onSurface
                )
                Text(
                    text = if (loading) {
                        "正在读取本机应用"
                    } else {
                        "已启用 $enabledCount 个应用"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!loading && totalCount > 0) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(50))
                            .background(colors.primary.copy(alpha = 0.14f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progress)
                                .height(4.dp)
                                .clip(RoundedCornerShape(50))
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(colors.primary, accents.violet)
                                    )
                                )
                        )
                    }
                }
            }
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(colors.surfaceContainerLow),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = "管理应用",
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}
