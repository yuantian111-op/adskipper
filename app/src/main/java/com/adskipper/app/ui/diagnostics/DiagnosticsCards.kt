package com.adskipper.app.ui.diagnostics

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccessibilityNew
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.adskipper.app.R
import com.adskipper.app.ui.components.AnimeGlassCard
import com.adskipper.app.ui.components.AnimeIconBadge
import com.adskipper.app.ui.components.AnimeSoftDivider
import com.adskipper.app.ui.components.AnimeStatusPill
import com.adskipper.app.ui.theme.animeAccents

/**
 * 顶部横幅：源图 960×656，人物在右、左侧留空。
 * 左侧使用与主题联动的横向渐变遮罩（浅色 #F6FCFF / 深色 #10192A），文字限定在左侧 60% 宽度内，
 * 右侧人物不被文字遮挡，图片以 Crop + CenterEnd 贴合，不拉伸。
 */
@Composable
internal fun DiagnosticsBanner(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val accents = animeAccents()
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        color = colors.surfaceContainerLow,
        border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.55f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 168.dp)
        ) {
            Image(
                painter = painterResource(R.drawable.anime_diag_banner),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = Alignment.CenterEnd,
                modifier = Modifier.matchParentSize()
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.horizontalGradient(
                            0f to accents.heroScrimStart.copy(alpha = 0.98f),
                            0.42f to accents.heroScrimStart.copy(alpha = 0.96f),
                            0.58f to accents.heroScrimStart.copy(alpha = 0.86f),
                            0.72f to accents.heroScrimStart.copy(alpha = 0.34f),
                            0.86f to accents.heroScrimStart.copy(alpha = 0f),
                            1f to accents.heroScrimStart.copy(alpha = 0f)
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth(0.60f)
                    .padding(start = 18.dp, top = 16.dp, bottom = 16.dp, end = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AnimeStatusPill(
                    text = "诊断与保活",
                    dotColor = accents.teal,
                    containerColor = colors.surfaceContainerLowest.copy(alpha = 0.92f),
                    contentColor = colors.onSurface
                )
                Text(
                    text = "系统通道体检",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "检查服务状态，减少后台运行中断。",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                AnimeStatusPill(
                    text = "纯离线 · 零联网权限",
                    icon = Icons.Outlined.Lock,
                    containerColor = colors.primaryContainer,
                    contentColor = colors.onPrimaryContainer
                )
            }
        }
    }
}

@Composable
internal fun DiagnosticSectionCard(
    title: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = MaterialTheme.colorScheme
    AnimeGlassCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        contentPadding = PaddingValues(18.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AnimeIconBadge(
                icon = icon,
                size = 38.dp,
                iconSize = 20.dp,
                containerColor = colors.primaryContainer,
                contentColor = colors.onPrimaryContainer
            )
            Text(
                text = title,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = colors.onSurface
            )
            trailing?.invoke()
        }
        content()
    }
}

@Composable
internal fun HealthCheckCard(
    enabled: Boolean,
    connected: Boolean,
    batteryIgnored: Boolean,
    onOpenAccessibility: () -> Unit,
    onRequestBatteryWhitelist: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val accents = animeAccents()
    val allHealthy = enabled && connected && batteryIgnored
    val coreHealthy = enabled && connected
    val summaryColor = when {
        allHealthy -> accents.success
        coreHealthy -> accents.warning
        else -> accents.danger
    }
    val summaryText = when {
        allHealthy -> "全部正常"
        coreHealthy -> "建议优化"
        else -> "待处理"
    }

    DiagnosticSectionCard(
        title = "运行状态体检",
        icon = Icons.Outlined.MonitorHeart,
        trailing = {
            AnimeStatusPill(
                text = summaryText,
                containerColor = summaryColor.copy(alpha = 0.14f),
                contentColor = colors.onSurface,
                dotColor = summaryColor
            )
        }
    ) {
        StatusItem(
            title = "无障碍系统开关",
            healthy = enabled,
            positive = "已开启",
            negative = "未开启",
            unhealthyColor = accents.danger
        )
        StatusItem(
            title = "服务真实绑定状态",
            healthy = connected,
            positive = "已连接",
            negative = "未连接",
            unhealthyColor = accents.danger
        )

        val serviceMessage = when {
            connected && enabled -> "系统开关已开启，服务已完成真实绑定。"
            connected -> "服务已连接，但系统开关状态不一致，请检查系统设置。"
            enabled -> "系统开关已开启，但服务尚未绑定。请尝试关闭后重新开启无障碍服务，并检查后台限制。"
            else -> "请在系统无障碍设置中找到“瞬跳”，手动开启服务。"
        }

        Text(
            text = serviceMessage,
            style = MaterialTheme.typography.bodySmall,
            color = if (connected && enabled) colors.onSurfaceVariant else accents.danger
        )

        PrimaryActionButton(
            text = "打开无障碍设置",
            icon = Icons.Outlined.AccessibilityNew,
            onClick = onOpenAccessibility
        )

        AnimeSoftDivider()

        StatusItem(
            title = "电池优化白名单",
            healthy = batteryIgnored,
            positive = "已加入",
            negative = "未加入",
            unhealthyColor = accents.warning
        )

        Text(
            text = if (batteryIgnored) {
                "系统电池优化已豁免，仍建议检查厂商后台管理设置。"
            } else {
                "允许瞬跳不受电池优化限制，有助于降低后台服务被系统中断的概率。"
            },
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant
        )

        SoftOutlinedButton(
            text = if (batteryIgnored) "查看电池优化设置" else "设置电池优化白名单",
            icon = Icons.Outlined.BatteryChargingFull,
            onClick = onRequestBatteryWhitelist
        )

        AnimeSoftDivider()

        OfflineBadge()
    }
}

@Composable
internal fun StatusItem(
    title: String,
    healthy: Boolean,
    positive: String,
    negative: String,
    unhealthyColor: Color,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val accents = animeAccents()
    val statusColor = if (healthy) accents.success else unhealthyColor
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        StatusLight(color = statusColor, lit = healthy)
        Text(
            text = title,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            color = colors.onSurface
        )
        AnimeStatusPill(
            text = if (healthy) positive else negative,
            containerColor = statusColor.copy(alpha = 0.14f),
            contentColor = colors.onSurface,
            dotColor = statusColor
        )
    }
}

@Composable
internal fun StatusLight(
    color: Color,
    lit: Boolean,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(18.dp)
            .clip(CircleShape)
            .background(color.copy(alpha = if (lit) 0.24f else 0.16f)),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(if (lit) 9.dp else 8.dp)
                .clip(CircleShape)
                .background(color)
        )
    }
}

@Composable
internal fun OfflineBadge(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val accents = animeAccents()
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = colors.primaryContainer.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.25f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(colors.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Shield,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = colors.onPrimaryContainer
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = "纯离线 · 零联网权限",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.onSurface
                )
                Text(
                    text = "界面识别、规则匹配和日志存储均在本机完成。",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.Outlined.Lock,
                contentDescription = "离线隐私保护",
                modifier = Modifier.size(18.dp),
                tint = accents.tealInk
            )
        }
    }
}

@Composable
internal fun PrimaryActionButton(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val accents = animeAccents()
    Button(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(50),
        colors = ButtonDefaults.buttonColors(
            containerColor = accents.tealInk,
            contentColor = colors.surfaceContainerLowest
        ),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp)
    ) {
        Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(text = text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
internal fun SoftOutlinedButton(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val accents = animeAccents()
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(50),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = accents.tealInk),
        border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.55f)),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp)
    ) {
        Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(text = text, style = MaterialTheme.typography.labelLarge)
    }
}
