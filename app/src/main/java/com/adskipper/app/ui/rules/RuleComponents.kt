package com.adskipper.app.ui.rules

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Rule
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.adskipper.app.data.db.SkipRuleEntity
import com.adskipper.app.engine.RuleType
import com.adskipper.app.ui.components.AnimeDot
import com.adskipper.app.ui.components.AnimeGlassCard
import com.adskipper.app.ui.components.AnimeIconBadge
import com.adskipper.app.ui.components.AnimeStatusPill
import com.adskipper.app.ui.components.MascotSpeechBubble
import com.adskipper.app.ui.theme.animeAccents

internal data class RulePalette(
    val accent: Color,
    val ink: Color
)

/**
 * 规则分类的统一色标：开屏文案=青、开屏 ViewId=蓝紫、弹窗规则=樱粉、防误触保护=琥珀。
 * accent 用于圆点/细色条，ink 在双主题的浅底上均保持高对比度。
 */
@Composable
internal fun rulePalette(group: RuleGroup): RulePalette {
    val accents = animeAccents()
    return when (group) {
        RuleGroup.SPLASH_TEXT -> RulePalette(accents.teal, accents.tealInk)
        RuleGroup.SPLASH_VIEW_ID -> RulePalette(accents.violet, accents.violetInk)
        RuleGroup.POPUP -> RulePalette(accents.pink, accents.pinkInk)
        RuleGroup.BLOCKLIST -> RulePalette(accents.amber, accents.amberInk)
    }
}

@Composable
internal fun RuleHeaderCard(
    totalCount: Int,
    enabledCount: Int,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        color = colors.surfaceContainerLowest,
        border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.55f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        0f to colors.primary.copy(alpha = 0.16f),
                        0.55f to colors.secondary.copy(alpha = 0.10f),
                        1f to colors.tertiary.copy(alpha = 0.16f)
                    )
                )
                .padding(horizontal = 18.dp, vertical = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AnimeStatusPill(
                        text = "规则管理",
                        icon = Icons.AutoMirrored.Outlined.Rule,
                        containerColor = colors.primaryContainer,
                        contentColor = colors.onPrimaryContainer
                    )
                    Text(
                        text = "规则库",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.onSurface
                    )
                    Text(
                        text = "共 $totalCount 条规则，已启用 $enabledCount 条",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = colors.primaryContainer,
                    border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.25f))
                ) {
                    Box(
                        modifier = Modifier.size(56.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(0.dp)
                        ) {
                            Text(
                                text = "$enabledCount",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = colors.onPrimaryContainer
                            )
                            Text(
                                text = "已启用",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onPrimaryContainer
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun RuleFilterRow(
    selectedGroup: RuleGroup?,
    onSelect: (RuleGroup?) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val accents = animeAccents()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RuleFilterChip(
            label = "全部",
            selected = selectedGroup == null,
            accent = colors.primary,
            unselectedContainer = colors.primary.copy(alpha = 0.10f),
            unselectedContent = accents.tealInk,
            selectedContainer = colors.primary,
            // onSecondary 在双主题中均为深墨色，配 primary 底色的对比度 ≥ 5:1。
            selectedContent = colors.onSecondary,
            selectedBorder = colors.primary,
            onClick = { onSelect(null) }
        )
        RuleGroup.entries.forEach { group ->
            val palette = rulePalette(group)
            RuleFilterChip(
                label = group.chipLabel,
                selected = selectedGroup == group,
                accent = palette.accent,
                unselectedContainer = palette.accent.copy(alpha = 0.10f),
                unselectedContent = palette.ink,
                selectedContainer = palette.ink,
                selectedContent = colors.surfaceContainerLowest,
                selectedBorder = palette.ink,
                onClick = { onSelect(group) }
            )
        }
    }
}

@Composable
private fun RuleFilterChip(
    label: String,
    selected: Boolean,
    accent: Color,
    unselectedContainer: Color,
    unselectedContent: Color,
    selectedContainer: Color,
    selectedContent: Color,
    selectedBorder: Color,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(50)
    val container = if (selected) selectedContainer else unselectedContainer
    val content = if (selected) selectedContent else unselectedContent
    val border = BorderStroke(
        width = 1.dp,
        color = if (selected) selectedBorder else accent.copy(alpha = 0.28f)
    )
    Surface(
        modifier = Modifier
            .clip(shape)
            .selectable(selected = selected, onClick = onClick, role = Role.Tab),
        shape = shape,
        color = container,
        contentColor = content,
        border = border
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AnimeDot(
                color = if (selected) content else accent,
                size = 6.dp
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

@Composable
internal fun RuleGroupHeader(
    group: RuleGroup,
    count: Int
) {
    val colors = MaterialTheme.colorScheme
    val palette = rulePalette(group)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 4.dp, top = 8.dp, bottom = 2.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(16.dp)
                    .clip(RoundedCornerShape(50))
                    .background(palette.accent)
            )
            Text(
                text = "${group.title}（$count）",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.onSurface
            )
        }
        if (group == RuleGroup.BLOCKLIST) {
            Text(
                text = "建议保持开启，避免误触登录、支付等业务按钮。",
                modifier = Modifier.padding(start = 11.dp),
                style = MaterialTheme.typography.bodySmall,
                color = animeAccents().warning
            )
        } else if (group == RuleGroup.POPUP) {
            Text(
                text = "仅在启用弹窗跳过策略后生效。",
                modifier = Modifier.padding(start = 11.dp),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )
        }
    }
}

@Composable
internal fun RuleCard(
    rule: SkipRuleEntity,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val accents = animeAccents()
    val type = RuleType.entries.firstOrNull { it.name == rule.type }
    val group = type?.group()
    val accent = if (group != null) rulePalette(group).accent else colors.onSurfaceVariant
    val stripColor = if (rule.enabled) accent else colors.onSurfaceVariant.copy(alpha = 0.32f)
    val statusColor = if (rule.enabled) accents.success else colors.onSurfaceVariant

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = if (rule.enabled) colors.surfaceContainerLowest else colors.surfaceContainerLow,
        border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.55f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .background(stripColor)
            )
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 13.dp, end = 4.dp, top = 13.dp, bottom = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .alpha(if (rule.enabled) 1f else 0.88f),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AnimeDot(
                            color = if (rule.enabled) accent else colors.onSurfaceVariant.copy(alpha = 0.55f),
                            size = 7.dp
                        )
                        Text(
                            text = type?.displayName().orEmpty(),
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        BuiltInBadge(isBuiltIn = rule.isBuiltIn)
                    }
                    if (rule.description.isNotBlank()) {
                        Text(
                            text = rule.description,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = colors.surfaceContainerHigh.copy(alpha = 0.65f)
                        ) {
                            Text(
                                text = rule.pattern,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                color = colors.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else {
                        Text(
                            text = rule.pattern,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = colors.onSurface,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = rule.packageScope?.let { "限定应用：$it" } ?: "适用于所有已启用应用",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Switch(
                        checked = rule.enabled,
                        onCheckedChange = onToggle,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = colors.onPrimary,
                            checkedTrackColor = colors.primary,
                            checkedBorderColor = colors.primary,
                            uncheckedThumbColor = colors.outline,
                            uncheckedTrackColor = colors.surfaceContainerHigh,
                            uncheckedBorderColor = colors.outlineVariant
                        )
                    )
                    Text(
                        text = if (rule.enabled) "已启用" else "已停用",
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor
                    )
                    if (!rule.isBuiltIn) {
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Delete,
                                contentDescription = "删除自定义规则",
                                modifier = Modifier.size(20.dp),
                                tint = accents.danger
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BuiltInBadge(isBuiltIn: Boolean) {
    val colors = MaterialTheme.colorScheme
    val accents = animeAccents()
    if (isBuiltIn) {
        AnimeStatusPill(
            text = "内置",
            containerColor = colors.secondaryContainer,
            contentColor = colors.onSecondaryContainer,
            dotColor = accents.violet
        )
    } else {
        AnimeStatusPill(
            text = "自定义",
            containerColor = accents.pink.copy(alpha = 0.16f),
            contentColor = accents.pinkInk,
            dotColor = accents.pink
        )
    }
}

@Composable
internal fun RuleEmptyState() {
    val colors = MaterialTheme.colorScheme
    AnimeGlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        shape = RoundedCornerShape(24.dp),
        contentPadding = PaddingValues(22.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AnimeIconBadge(
                icon = Icons.AutoMirrored.Outlined.Rule,
                size = 56.dp,
                iconSize = 28.dp,
                containerColor = colors.primaryContainer,
                contentColor = colors.onPrimaryContainer
            )
            Text(
                text = "暂无规则",
                style = MaterialTheme.typography.titleMedium,
                color = colors.onSurface
            )
            Text(
                text = "点击下方按钮添加自定义规则",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )
            MascotSpeechBubble(
                message = "还没有符合条件的规则，点右下角「新增规则」试试看吧～",
                modifier = Modifier.padding(top = 2.dp)
            )
        }
    }
}
