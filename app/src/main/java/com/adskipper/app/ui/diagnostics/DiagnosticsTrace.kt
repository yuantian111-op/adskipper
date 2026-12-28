package com.adskipper.app.ui.diagnostics

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material.icons.outlined.Troubleshoot
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.adskipper.app.ui.components.AnimeIconBadge
import com.adskipper.app.ui.components.AnimeSoftDivider
import com.adskipper.app.ui.components.AnimeStatusPill
import com.adskipper.app.ui.theme.animeAccents

/**
 * 实时扫描采样日志卡片：默认折叠，头部显示采样数量与展开/收起按钮；展开后由外层
 * LazyColumn 的 itemsIndexed 渲染全部 TraceCard。
 */
@Composable
internal fun TraceLogHeaderCard(
    traceCount: Int,
    expanded: Boolean,
    showEmptyHint: Boolean,
    onToggle: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val accents = animeAccents()
    DiagnosticSectionCard(
        title = "实时扫描采样日志",
        icon = Icons.Outlined.MonitorHeart,
        trailing = {
            AnimeStatusPill(
                text = "$traceCount 条",
                containerColor = accents.teal.copy(alpha = 0.14f),
                contentColor = accents.tealInk,
                dotColor = accents.teal
            )
        }
    ) {
        Text(
            text = "最近采样 $traceCount 条，仅用于本机故障排查。",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant
        )

        TextButton(
            onClick = onToggle,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(50),
            colors = ButtonDefaults.textButtonColors(
                containerColor = colors.surfaceContainerLow,
                contentColor = accents.tealInk
            ),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Text(
                text = if (expanded) "收起采样日志" else "展开采样日志",
                style = MaterialTheme.typography.labelLarge
            )
            Spacer(Modifier.width(4.dp))
            Icon(
                imageVector = if (expanded) Icons.Outlined.ExpandLess
                else Icons.Outlined.ExpandMore,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
        }

        AnimatedVisibility(visible = showEmptyHint) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = colors.surfaceContainerLow,
                border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.5f))
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AnimeIconBadge(
                        icon = Icons.Outlined.Troubleshoot,
                        size = 34.dp,
                        iconSize = 18.dp,
                        containerColor = colors.primaryContainer,
                        contentColor = colors.onPrimaryContainer
                    )
                    Text(
                        text = "暂无扫描记录。请确认服务已连接，并打开已启用自动跳过的应用。",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun TerminalDot(color: Color) {
    Box(
        modifier = Modifier
            .size(7.dp)
            .clip(CircleShape)
            .background(color)
    )
}

/**
 * 单条采样记录：极简柔和等宽终端风格卡片。
 * 时间、窗口状态、包名、页面、节点数、判定原因全部保留，双主题使用 surfaceContainer 底色。
 */
@Composable
internal fun TraceCard(
    time: String,
    packageName: String,
    activityName: String,
    nodeCount: Int,
    inSplashWindow: Boolean,
    reason: String
) {
    val colors = MaterialTheme.colorScheme
    val accents = animeAccents()
    val mono = FontFamily.Monospace
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = colors.surfaceContainer,
        border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.55f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TerminalDot(accents.pink)
                    TerminalDot(accents.amber)
                    TerminalDot(accents.success)
                }
                Text(
                    text = time,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = mono,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface,
                    maxLines = 1
                )
                AnimeStatusPill(
                    text = if (inSplashWindow) "开屏窗口内" else "开屏窗口外",
                    containerColor = if (inSplashWindow) colors.primaryContainer
                    else colors.surfaceVariant,
                    contentColor = if (inSplashWindow) colors.onPrimaryContainer
                    else colors.onSurfaceVariant
                )
            }
            Text(
                text = packageName.ifBlank { "未知应用" },
                style = MaterialTheme.typography.titleSmall,
                fontFamily = mono,
                fontWeight = FontWeight.Bold,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "页面：$activityName　节点：$nodeCount",
                style = MaterialTheme.typography.bodySmall,
                fontFamily = mono,
                color = colors.onSurfaceVariant
            )
            AnimeSoftDivider()
            Text(
                text = "判定：${reason.ifBlank { "暂无判定信息" }}",
                style = MaterialTheme.typography.bodySmall,
                fontFamily = mono,
                fontWeight = FontWeight.SemiBold,
                color = colors.onSurface
            )
        }
    }
}
