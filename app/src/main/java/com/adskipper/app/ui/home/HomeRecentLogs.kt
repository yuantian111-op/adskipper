package com.adskipper.app.ui.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.WebAssetOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.adskipper.app.R
import com.adskipper.app.data.db.SkipLogEntity
import com.adskipper.app.ui.components.AnimeGlassCard
import com.adskipper.app.ui.components.AnimeIconBadge
import com.adskipper.app.ui.components.AnimeStatusPill
import com.adskipper.app.ui.theme.animeAccents
import java.time.Instant
import java.time.ZoneId

/**
 * 最近跳过空状态：Q 版瞬酱插画按原始比例 Fit 显示，不做拉伸。
 */
@Composable
internal fun RecentLogsEmptyCard(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme

    AnimeGlassCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Image(
                painter = painterResource(R.drawable.anime_empty_logs),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(164.dp)
            )
            Text(
                text = "暂无跳过记录",
                style = MaterialTheme.typography.titleMedium,
                color = colors.onSurface
            )
            Text(
                text = "成功跳过广告后，记录会显示在这里。",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

/**
 * 单条跳过记录：开屏记录用青色系徽章，弹窗记录用蓝紫色系徽章。
 * 分类判断与旧版一致：matchedRuleId 以 popup 开头，或 matchedLabel 以「弹窗」开头。
 */
@Composable
internal fun RecentLogCard(
    log: SkipLogEntity,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val accents = animeAccents()
    val isPopupLog = log.matchedRuleId.startsWith("popup") ||
        log.matchedLabel.startsWith("弹窗")
    val badgeText = if (isPopupLog) "弹窗" else "开屏"
    val badgeContainer = if (isPopupLog) colors.secondaryContainer else colors.primaryContainer
    val badgeContent = if (isPopupLog) colors.onSecondaryContainer else colors.onPrimaryContainer
    val dotColor = if (isPopupLog) accents.violet else accents.teal
    val icon = if (isPopupLog) Icons.Rounded.WebAssetOff else Icons.Rounded.Bolt
    val appLabel = log.appName.ifBlank { log.packageName }
    val time = remember(log.timestamp) {
        Instant.ofEpochMilli(log.timestamp)
            .atZone(ZoneId.systemDefault())
            .format(LOG_TIME_FORMAT)
    }

    AnimeGlassCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AnimeIconBadge(
                icon = icon,
                size = 36.dp,
                iconSize = 18.dp,
                containerColor = badgeContainer,
                contentColor = badgeContent
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = appLabel,
                        modifier = Modifier.weight(1f, fill = false),
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    AnimeStatusPill(
                        text = badgeText,
                        containerColor = badgeContainer,
                        contentColor = badgeContent,
                        dotColor = dotColor
                    )
                }
                Text(
                    text = log.matchedLabel.ifBlank { "已跳过广告" },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = time,
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

/**
 * 默认开屏识别时间弹窗：保留纯数字校验、建议 6500ms、0 关闭、保存 / 取消。
 */
@Composable
internal fun DefaultWindowDialog(
    currentMs: Long,
    onDismiss: () -> Unit,
    onSave: (Long) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    var input by rememberSaveable(currentMs) { mutableStateOf(currentMs.toString()) }
    val value = input.toLongOrNull()?.takeIf { it >= 0L }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(26.dp),
        containerColor = colors.surfaceContainerLowest,
        titleContentColor = colors.onSurface,
        textContentColor = colors.onSurfaceVariant,
        title = {
            Text(
                text = "默认开屏识别时间",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            OutlinedTextField(
                value = input,
                onValueChange = { text ->
                    if (text.length <= 19 && text.all { it in '0'..'9' }) input = text
                },
                label = { Text("识别时间（毫秒）") },
                supportingText = { Text("建议 6500 毫秒，设为 0 可关闭开屏识别。") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                isError = value == null,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                enabled = value != null,
                onClick = { value?.let(onSave) }
            ) {
                Text("保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}
