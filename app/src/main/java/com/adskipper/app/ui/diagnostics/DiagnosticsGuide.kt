package com.adskipper.app.ui.diagnostics

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Troubleshoot
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.adskipper.app.ui.components.AnimeSoftDivider
import com.adskipper.app.ui.theme.animeAccents

@Composable
internal fun BackgroundGuideCard(onOpenAppDetails: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val accents = animeAccents()
    DiagnosticSectionCard(
        title = "国产系统后台保活指南",
        icon = Icons.Outlined.Settings
    ) {
        Text(
            text = "适用于 OriginOS、HyperOS、ColorOS 和支持运行本应用的 HarmonyOS 系统。具体菜单名称可能因系统版本而不同。",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant
        )

        GuideStep(
            number = "1",
            title = "允许应用自启动",
            description = "进入应用管理或手机管家，找到“自启动管理”或“启动管理”，允许瞬跳自启动和后台启动。",
            accent = accents.teal,
            ink = accents.tealInk
        )

        GuideStep(
            number = "2",
            title = "允许后台运行",
            description = "进入电池管理，将瞬跳设置为“不限制”或“允许后台高耗电”。必要时关闭针对瞬跳的自动优化。",
            accent = accents.violet,
            ink = accents.violetInk
        )

        GuideStep(
            number = "3",
            title = "在最近任务中加锁",
            description = "打开最近任务列表，长按瞬跳卡片或点击卡片菜单，选择加锁，减少一键清理时被关闭的情况。",
            accent = accents.teal,
            ink = accents.tealInk
        )

        AnimeSoftDivider()

        SoftOutlinedButton(
            text = "打开瞬跳应用详情",
            icon = Icons.AutoMirrored.Outlined.OpenInNew,
            onClick = onOpenAppDetails
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Info,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = accents.tealInk
            )
            Text(
                text = "以上设置只能减少后台中断，无法保证服务永远运行。系统更新或重启后，请重新检查真实绑定状态。",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )
        }
    }
}

@Composable
internal fun GuideStep(
    number: String,
    title: String,
    description: String,
    accent: Color,
    ink: Color
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = number,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.ExtraBold,
                color = ink
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = colors.onSurface
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant
            )
        }
    }
}

@Composable
internal fun ReportCard(onCopyReport: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    DiagnosticSectionCard(
        title = "诊断报告",
        icon = Icons.Outlined.Troubleshoot
    ) {
        Text(
            text = "生成完整脱敏诊断报告，便于排查服务未连接、规则未命中或后台运行异常等问题。",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant
        )

        GradientActionButton(
            text = "复制完整脱敏诊断报告",
            icon = Icons.Outlined.ContentCopy,
            onClick = onCopyReport
        )

        Text(
            text = "报告仅复制到本机剪贴板，不会自动发送。分享前请再次检查报告内容。",
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant
        )
    }
}

/**
 * 高对比主按钮：浅色主题为深青→蓝紫渐变配浅色文字，深色主题为亮青→亮蓝紫渐变配深色文字。
 * 两端颜色的对比度均 ≥ 5:1。
 */
@Composable
internal fun GradientActionButton(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val accents = animeAccents()
    val contentColor = colors.surfaceContainerLowest
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(50),
        color = Color.Transparent,
        contentColor = contentColor
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        0f to accents.tealInk,
                        1f to accents.violetInk
                    )
                )
                .padding(horizontal = 18.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = contentColor
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = contentColor
            )
        }
    }
}
