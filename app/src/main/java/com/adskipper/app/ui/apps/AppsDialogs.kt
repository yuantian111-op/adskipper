package com.adskipper.app.ui.apps

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.adskipper.app.ui.AppItemUi
import com.adskipper.app.ui.components.AnimeIconBadge
import com.adskipper.app.ui.theme.animeAccents

internal enum class BatchAction {
    RECOMMENDED,
    ENABLE_FILTERED,
    DISABLE_ALL
}

/**
 * 统一的大圆角弹窗容器：24dp 卡片、全屏点击外部关闭、safeDrawing 避让系统栏并显式 imePadding 避让键盘。
 * 头部与底部固定，中部内容由调用方用 weight(1f, fill = false) + verticalScroll 滚动。
 */
@Composable
internal fun AnimeDialogCard(
    onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val currentOnDismiss by rememberUpdatedState(onDismissRequest)
    val safeInsets = WindowInsets.safeDrawing.exclude(WindowInsets.ime)

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.scrim.copy(alpha = 0.45f))
                .pointerInput(Unit) {
                    detectTapGestures { currentOnDismiss() }
                }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(safeInsets)
                    .imePadding()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 620.dp)
                        .pointerInput(Unit) {
                            detectTapGestures { }
                        },
                    shape = RoundedCornerShape(24.dp),
                    color = colors.surfaceContainerLowest,
                    contentColor = colors.onSurface,
                    border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.65f)),
                    tonalElevation = 0.dp,
                    shadowElevation = 0.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        content = content
                    )
                }
            }
        }
    }
}

/**
 * 批量修改确认弹窗：保留三种操作的原始文案、取消/确定按钮与加载中禁用逻辑。
 */
@Composable
internal fun BatchConfirmDialog(
    action: BatchAction,
    filteredApps: List<AppItemUi>,
    confirmEnabled: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val accents = animeAccents()
    val description = when (action) {
        BatchAction.RECOMMENDED ->
            "将启用所有已安装的推荐应用，并关闭其他应用。此操作不受当前筛选条件限制。"
        BatchAction.ENABLE_FILTERED ->
            "将启用当前筛选结果中的 ${filteredApps.count { !it.enabled }} 个未启用应用。"
        BatchAction.DISABLE_ALL ->
            "将关闭所有应用的自动跳过功能，包括当前未显示的应用。"
    }
    val badgeIcon = when (action) {
        BatchAction.RECOMMENDED -> Icons.Rounded.AutoAwesome
        BatchAction.ENABLE_FILTERED -> Icons.Rounded.Check
        BatchAction.DISABLE_ALL -> Icons.Rounded.WarningAmber
    }
    val badgeContainer = when (action) {
        BatchAction.RECOMMENDED -> colors.secondaryContainer
        BatchAction.ENABLE_FILTERED -> colors.primaryContainer
        BatchAction.DISABLE_ALL -> colors.errorContainer
    }
    val badgeContent = when (action) {
        BatchAction.RECOMMENDED -> colors.onSecondaryContainer
        BatchAction.ENABLE_FILTERED -> colors.onPrimaryContainer
        BatchAction.DISABLE_ALL -> colors.onErrorContainer
    }

    AnimeDialogCard(onDismissRequest = onDismiss) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AnimeIconBadge(
                icon = badgeIcon,
                containerColor = badgeContainer,
                contentColor = badgeContent,
                size = 42.dp,
                iconSize = 21.dp
            )
            Spacer(Modifier.size(12.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "批量操作",
                    style = MaterialTheme.typography.labelSmall,
                    color = accents.tealInk,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "确认批量修改",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.onSurface
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurface
            )
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = colors.surfaceContainerLow,
                border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = accents.tealInk
                    )
                    Spacer(Modifier.size(8.dp))
                    Text(
                        text = "已有的独立设置和跳过统计将保留。",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, colors.outlineVariant),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.onSurfaceVariant)
            ) {
                Text("取消")
            }
            Button(
                onClick = onConfirm,
                enabled = confirmEnabled,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.primary,
                    contentColor = colors.onPrimary,
                    disabledContainerColor = colors.surfaceContainerHigh,
                    disabledContentColor = colors.onSurfaceVariant.copy(alpha = 0.6f)
                )
            ) {
                Text("确定")
            }
        }
    }
}
