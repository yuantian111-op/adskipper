package com.adskipper.app.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.WebAssetOff
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.adskipper.app.data.prefs.UserPrefs
import com.adskipper.app.engine.PopupExterminateMode
import com.adskipper.app.ui.components.AnimeGlassCard
import com.adskipper.app.ui.components.AnimeIconBadge
import com.adskipper.app.ui.components.AnimeSoftDivider
import com.adskipper.app.ui.theme.animeAccents

/**
 * 快捷设置卡：应用内弹窗与悬浮广告消杀（标准 / 强力芯片与说明）、
 * 跳过成功提示、轻震反馈、默认开屏识别时间入口。
 */
@Composable
internal fun QuickSettingsSection(
    prefs: UserPrefs,
    onChangePopupExterminateMode: (PopupExterminateMode) -> Unit,
    onToggleToast: (Boolean) -> Unit,
    onToggleVibrate: (Boolean) -> Unit,
    onEditDefaultWindow: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val popupEnabled = prefs.popupExterminateMode != PopupExterminateMode.OFF

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        HomeSectionTitle(text = "快捷设置")

        AnimeGlassCard(
            shape = RoundedCornerShape(24.dp),
            contentPadding = PaddingValues(vertical = 6.dp)
        ) {
            Column {
                SettingSwitchRow(
                    icon = Icons.Rounded.WebAssetOff,
                    title = "应用内弹窗与悬浮广告消杀",
                    description = "自动关闭插屏、营销弹窗与悬浮挂件，严防误关支付/登录/删除/权限框",
                    checked = popupEnabled,
                    onChange = { enabled ->
                        onChangePopupExterminateMode(
                            if (enabled) PopupExterminateMode.STANDARD else PopupExterminateMode.OFF
                        )
                    },
                    badgeContainer = colors.secondaryContainer,
                    badgeContent = colors.onSecondaryContainer
                )
                AnimatedVisibility(visible = popupEnabled) {
                    PopupExterminateModeSelector(
                        mode = prefs.popupExterminateMode,
                        onSelectMode = onChangePopupExterminateMode
                    )
                }

                AnimeSoftDivider(modifier = Modifier.padding(horizontal = 16.dp))

                SettingSwitchRow(
                    icon = Icons.Rounded.Notifications,
                    title = "跳过成功提示",
                    description = "成功跳过后显示简短提示",
                    checked = prefs.showSkipToast,
                    onChange = onToggleToast,
                    badgeContainer = colors.primaryContainer,
                    badgeContent = colors.onPrimaryContainer
                )

                AnimeSoftDivider(modifier = Modifier.padding(horizontal = 16.dp))

                SettingSwitchRow(
                    icon = Icons.Rounded.Vibration,
                    title = "轻震反馈",
                    description = "成功跳过时轻微振动",
                    checked = prefs.vibrateOnSkip,
                    onChange = onToggleVibrate,
                    badgeContainer = colors.secondaryContainer,
                    badgeContent = colors.onSecondaryContainer
                )

                AnimeSoftDivider(modifier = Modifier.padding(horizontal = 16.dp))

                DefaultSplashRow(
                    currentMs = prefs.defaultSplashWindowMs,
                    onClick = onEditDefaultWindow
                )
            }
        }
    }
}

/**
 * 设置开关行：整行 toggleable + Role.Switch，Switch 自身不重复接收点击。
 */
@Composable
private fun SettingSwitchRow(
    icon: ImageVector,
    title: String,
    description: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    badgeContainer: Color,
    badgeContent: Color
) {
    val colors = MaterialTheme.colorScheme

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onChange
            )
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        AnimeIconBadge(
            icon = icon,
            size = 38.dp,
            iconSize = 19.dp,
            containerColor = badgeContainer,
            contentColor = badgeContent
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = colors.onSurface
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

/**
 * 胶囊选择芯片：与旧 FilterChip 的单选语义一致，仅统一视觉。
 */
@Composable
private fun ChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    selectedContainerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    selectedContentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer
) {
    val colors = MaterialTheme.colorScheme

    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1
            )
        },
        shape = RoundedCornerShape(50),
        colors = FilterChipDefaults.filterChipColors(
            containerColor = colors.surfaceContainerLow,
            labelColor = colors.onSurfaceVariant,
            selectedContainerColor = selectedContainerColor,
            selectedLabelColor = selectedContentColor
        )
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PopupExterminateModeSelector(
    mode: PopupExterminateMode,
    onSelectMode: (PopupExterminateMode) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val activeMode = if (mode == PopupExterminateMode.AGGRESSIVE) {
        PopupExterminateMode.AGGRESSIVE
    } else {
        PopupExterminateMode.STANDARD
    }
    val scopeDescription = when (activeMode) {
        PopupExterminateMode.AGGRESSIVE ->
            "额外消杀开启通知、好评邀请、青少年模式等软广弹窗"
        else ->
            "仅消杀广告插屏、红包与营销推广弹窗"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 66.dp, end = 16.dp, bottom = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            ChoiceChip(
                label = "标准消杀",
                selected = activeMode == PopupExterminateMode.STANDARD,
                onClick = { onSelectMode(PopupExterminateMode.STANDARD) },
                selectedContainerColor = colors.secondaryContainer,
                selectedContentColor = colors.onSecondaryContainer
            )
            ChoiceChip(
                label = "强力消杀",
                selected = activeMode == PopupExterminateMode.AGGRESSIVE,
                onClick = { onSelectMode(PopupExterminateMode.AGGRESSIVE) },
                selectedContainerColor = colors.secondaryContainer,
                selectedContentColor = colors.onSecondaryContainer
            )
        }
        Text(
            text = scopeDescription,
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant
        )
    }
}

@Composable
private fun DefaultSplashRow(
    currentMs: Long,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val accents = animeAccents()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                onClickLabel = "修改默认开屏识别时间",
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        AnimeIconBadge(
            icon = Icons.Rounded.Timer,
            size = 38.dp,
            iconSize = 19.dp,
            containerColor = colors.tertiaryContainer,
            contentColor = colors.onTertiaryContainer
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = "默认开屏识别时间",
                style = MaterialTheme.typography.titleSmall,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "仅用于新建的应用配置",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = formatWindow(currentMs),
            style = MaterialTheme.typography.labelLarge,
            color = accents.tealInk,
            maxLines = 1
        )
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = colors.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
    }
}
