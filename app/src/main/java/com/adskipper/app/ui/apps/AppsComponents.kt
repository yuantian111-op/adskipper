package com.adskipper.app.ui.apps

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.adskipper.app.R
import com.adskipper.app.ui.AppFilterMode
import com.adskipper.app.ui.MainUiState
import com.adskipper.app.ui.components.AnimeDot
import com.adskipper.app.ui.components.AnimeGlassCard
import com.adskipper.app.ui.components.AnimeIconBadge
import com.adskipper.app.ui.theme.animeAccents

/**
 * 搜索框与精细设置弹窗共用的输入框配色：随主题切换，保持高对比与柔和描边。
 */
@Composable
internal fun animeOutlinedFieldColors(): TextFieldColors {
    val colors = MaterialTheme.colorScheme
    return OutlinedTextFieldDefaults.colors(
        focusedTextColor = colors.onSurface,
        unfocusedTextColor = colors.onSurface,
        disabledTextColor = colors.onSurfaceVariant.copy(alpha = 0.55f),
        errorTextColor = colors.onSurface,
        focusedContainerColor = colors.surfaceContainerLowest,
        unfocusedContainerColor = colors.surfaceContainerLowest,
        disabledContainerColor = colors.surfaceContainerLow,
        errorContainerColor = colors.surfaceContainerLowest,
        cursorColor = colors.primary,
        errorCursorColor = colors.error,
        focusedBorderColor = colors.primary.copy(alpha = 0.72f),
        unfocusedBorderColor = colors.outlineVariant.copy(alpha = 0.95f),
        disabledBorderColor = colors.outlineVariant.copy(alpha = 0.45f),
        errorBorderColor = colors.error.copy(alpha = 0.85f),
        focusedLabelColor = colors.primary,
        unfocusedLabelColor = colors.onSurfaceVariant,
        disabledLabelColor = colors.onSurfaceVariant.copy(alpha = 0.55f),
        errorLabelColor = colors.error,
        focusedPlaceholderColor = colors.onSurfaceVariant.copy(alpha = 0.85f),
        unfocusedPlaceholderColor = colors.onSurfaceVariant.copy(alpha = 0.85f),
        focusedSupportingTextColor = colors.onSurfaceVariant,
        unfocusedSupportingTextColor = colors.onSurfaceVariant,
        errorSupportingTextColor = colors.error,
        focusedLeadingIconColor = colors.onSurfaceVariant,
        unfocusedLeadingIconColor = colors.onSurfaceVariant,
        focusedTrailingIconColor = colors.onSurfaceVariant,
        unfocusedTrailingIconColor = colors.onSurfaceVariant
    )
}

/**
 * 胶囊搜索框：柔和底色 + 细描边，放大镜、清除按钮、单行与 ImeAction.Done 与原逻辑一致。
 */
@Composable
internal fun AppsSearchField(
    query: String,
    onQueryChange: (String) -> Unit
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier.fillMaxWidth(),
        placeholder = {
            Text(
                text = "搜索应用名称或包名",
                style = MaterialTheme.typography.bodyMedium
            )
        },
        leadingIcon = {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
        },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "清空搜索",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        },
        shape = RoundedCornerShape(50),
        colors = animeOutlinedFieldColors(),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        singleLine = true
    )
}

/**
 * 筛选芯片：全部应用 / 已启用 / 推荐应用。选中态分别使用青色与蓝紫色调。
 */
@Composable
internal fun AppsFilterRow(
    selected: AppFilterMode,
    onFilterChange: (AppFilterMode) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AppFilterMode.entries.forEach { mode ->
            val isSelected = mode == selected
            val isRecommended = mode == AppFilterMode.RECOMMENDED
            val selectedContainer = if (isRecommended) {
                colors.secondaryContainer
            } else {
                colors.primaryContainer
            }
            val selectedContent = if (isRecommended) {
                colors.onSecondaryContainer
            } else {
                colors.onPrimaryContainer
            }
            val label = when (mode) {
                AppFilterMode.ALL -> "全部应用"
                AppFilterMode.ENABLED -> "已启用"
                AppFilterMode.RECOMMENDED -> "推荐应用"
            }

            FilterChip(
                selected = isSelected,
                onClick = { onFilterChange(mode) },
                label = {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge
                    )
                },
                leadingIcon = if (isSelected) {
                    {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            modifier = Modifier.size(FilterChipDefaults.IconSize)
                        )
                    }
                } else {
                    null
                },
                shape = RoundedCornerShape(50),
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = colors.surfaceContainerLowest.copy(alpha = 0.82f),
                    labelColor = colors.onSurfaceVariant,
                    selectedContainerColor = selectedContainer,
                    selectedLabelColor = selectedContent,
                    selectedLeadingIconColor = selectedContent
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = isSelected,
                    borderColor = colors.outlineVariant.copy(alpha = 0.75f),
                    selectedBorderColor = selectedContent.copy(alpha = 0.35f)
                )
            )
        }
    }
}

/**
 * 「显示系统应用」轻量卡片：整行可点，保留说明与 Switch。
 */
@Composable
internal fun SystemAppsToggleCard(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(20.dp)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        color = colors.surfaceContainerLowest.copy(alpha = 0.86f),
        contentColor = colors.onSurface,
        border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.55f)),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .toggleable(
                    value = checked,
                    role = Role.Switch,
                    onValueChange = onCheckedChange
                )
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            AnimeIconBadge(
                icon = Icons.Rounded.PhoneAndroid,
                containerColor = colors.surfaceContainerHigh,
                contentColor = colors.onSurfaceVariant,
                size = 36.dp,
                iconSize = 18.dp
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "显示系统应用",
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.onSurface
                )
                Text(
                    text = "桌面、输入法及敏感系统组件始终排除",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
            }
            Switch(
                checked = checked,
                onCheckedChange = null
            )
        }
    }
}

/**
 * 批量操作胶囊按钮行：仅启用推荐 / 启用筛选结果 / 全部关闭，可横向滚动。
 */
@Composable
internal fun BatchActionRow(
    state: MainUiState,
    onAction: (BatchAction) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val accents = animeAccents()
    val loading = state.appsLoading
    val canEnableRecommended = !loading && state.allApps.any { it.isRecommendedAdApp }
    val canEnableFiltered = !loading && state.filteredApps.any { !it.enabled }
    val canDisableAll = !loading && state.enabledAppCount > 0
    val capsule = RoundedCornerShape(50)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FilledTonalButton(
            onClick = { onAction(BatchAction.RECOMMENDED) },
            enabled = canEnableRecommended,
            shape = capsule,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = colors.primaryContainer,
                contentColor = colors.onPrimaryContainer,
                disabledContainerColor = colors.surfaceContainerHigh.copy(alpha = 0.6f),
                disabledContentColor = colors.onSurfaceVariant.copy(alpha = 0.55f)
            )
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text("仅启用推荐", style = MaterialTheme.typography.labelLarge)
        }

        OutlinedButton(
            onClick = { onAction(BatchAction.ENABLE_FILTERED) },
            enabled = canEnableFiltered,
            shape = capsule,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            border = BorderStroke(
                width = 1.dp,
                color = if (canEnableFiltered) {
                    colors.primary.copy(alpha = 0.42f)
                } else {
                    colors.outlineVariant.copy(alpha = 0.5f)
                }
            ),
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = accents.tealInk,
                disabledContentColor = colors.onSurfaceVariant.copy(alpha = 0.55f)
            )
        ) {
            Text("启用筛选结果", style = MaterialTheme.typography.labelLarge)
        }

        OutlinedButton(
            onClick = { onAction(BatchAction.DISABLE_ALL) },
            enabled = canDisableAll,
            shape = capsule,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            border = BorderStroke(
                width = 1.dp,
                color = if (canDisableAll) {
                    colors.error.copy(alpha = 0.42f)
                } else {
                    colors.outlineVariant.copy(alpha = 0.5f)
                }
            ),
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = colors.error,
                disabledContentColor = colors.onSurfaceVariant.copy(alpha = 0.55f)
            )
        ) {
            Text("全部关闭", style = MaterialTheme.typography.labelLarge)
        }
    }
}

/**
 * 列表计数文案：保留完整文案与青色小圆点提示。
 */
@Composable
internal fun AppsCountLabel(count: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        AnimeDot(color = animeAccents().teal, size = 6.dp)
        Text(
            text = "当前显示 $count 个应用 · 点击应用可精细设置",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * 加载中进度条：主题色 + 圆角轨道与圆头。
 */
@Composable
internal fun AppsLoadingBar() {
    val colors = MaterialTheme.colorScheme
    LinearProgressIndicator(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(50)),
        color = colors.primary,
        trackColor = colors.primaryContainer.copy(alpha = 0.55f),
        strokeCap = StrokeCap.Round
    )
}

/**
 * 空状态：看板娘小头像 + 温柔文案 + 原有的重新加载 / 清除搜索与筛选逻辑。
 */
@Composable
internal fun AppsEmptyState(
    allAppsEmpty: Boolean,
    onReload: () -> Unit,
    onClearFilters: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val accents = animeAccents()
    AnimeGlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 24.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                modifier = Modifier.size(76.dp),
                shape = CircleShape,
                color = colors.primaryContainer,
                border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.30f))
            ) {
                Image(
                    painter = painterResource(R.drawable.anime_avatar_mascot),
                    contentDescription = "看板娘瞬酱",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(76.dp)
                )
            }
            Text(
                text = if (allAppsEmpty) "暂无可配置的应用" else "没有符合条件的应用",
                style = MaterialTheme.typography.titleMedium,
                color = colors.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = if (allAppsEmpty) {
                    "应用清单还是空的，点一下重新加载，或稍后刷新再试试。"
                } else {
                    "换个关键词，或者清除筛选条件，就能看到更多应用啦。"
                },
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(2.dp))
            if (allAppsEmpty) {
                FilledTonalButton(
                    onClick = onReload,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = colors.primaryContainer,
                        contentColor = colors.onPrimaryContainer
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("重新加载")
                }
            } else {
                OutlinedButton(
                    onClick = onClearFilters,
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.42f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = accents.tealInk)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("清除搜索与筛选")
                }
            }
        }
    }
}
