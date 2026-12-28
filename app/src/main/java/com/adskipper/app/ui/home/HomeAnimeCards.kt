package com.adskipper.app.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adskipper.app.R
import com.adskipper.app.ui.MainUiState
import com.adskipper.app.ui.components.AnimeStatusPill
import com.adskipper.app.ui.components.MascotSpeechBubble
import com.adskipper.app.ui.components.animeCapsuleShape
import com.adskipper.app.ui.theme.animeAccents

/**
 * 首页顶部状态阶段：判定顺序与重构前 ServiceStatusCard 的标题逻辑完全一致。
 */
internal enum class HeroPhase {
    ACTIVE,
    RECONNECT,
    DISCONNECTED,
    PAUSED,
    SELECT_APP
}

internal fun resolveHeroPhase(state: MainUiState): HeroPhase {
    val connected = state.serviceLiveConnected
    return when {
        state.systemAccessibilityEnabled && !connected -> HeroPhase.RECONNECT
        !connected -> HeroPhase.DISCONNECTED
        !state.prefs.masterEnabled -> HeroPhase.PAUSED
        state.enabledAppCount == 0 && !state.appsLoading -> HeroPhase.SELECT_APP
        else -> HeroPhase.ACTIVE
    }
}

/** 看板娘短句：始终使用真实计数，不虚构战绩。 */
internal fun mascotMessage(state: MainUiState, phase: HeroPhase): String {
    val today = state.todaySkipCount.coerceAtLeast(0)
    val total = state.totalSkipCount.coerceAtLeast(0)
    return when (phase) {
        HeroPhase.RECONNECT ->
            "系统开关开着，但通道还没连上…点我重新接上无障碍服务吧！"
        HeroPhase.DISCONNECTED ->
            "无障碍通道还没接通哦，点我就能一键开启，让我来帮你守住清爽～"
        HeroPhase.PAUSED ->
            "自动跳过暂停中～把上面的「自动跳过」打开，我马上回到岗位！"
        HeroPhase.SELECT_APP ->
            "还没选要守护的应用呢，点我去「应用管理」挑几个常用 App 吧～"
        HeroPhase.ACTIVE -> when {
            today > 0 -> "今天已经帮你拦下 $today 次打扰啦，累计护航 $total 次，继续加油～"
            total > 0 -> "累计护航 $total 次啦！今天的第一份清爽，也交给我吧～"
            state.appsLoading && state.allApps.isEmpty() ->
                "守护已就位！正在读取本机应用，马上就能全速开跑～"
            else -> "守护已就位！遇到开屏广告和弹窗，就放心交给我吧～"
        }
    }
}

@Composable
internal fun HomeHeader(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = "瞬跳",
                style = MaterialTheme.typography.headlineLarge,
                color = colors.onBackground
            )
            Text(
                text = "少一点等待，多一点轻松",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant
            )
        }
        AnimeStatusPill(
            text = "离线守护",
            icon = Icons.Rounded.Shield,
            containerColor = colors.primaryContainer,
            contentColor = colors.onPrimaryContainer
        )
    }
}

@Composable
internal fun HomeSectionTitle(
    text: String,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val accents = animeAccents()

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(18.dp)
                .clip(RoundedCornerShape(50))
                .background(Brush.verticalGradient(listOf(colors.primary, accents.violet)))
        )
        Text(
            text = text,
            style = MaterialTheme.typography.titleLarge,
            color = colors.onBackground
        )
    }
}

private data class HeroVisual(
    val pillText: String,
    val title: String,
    val description: String,
    val pillContainer: Color,
    val pillContent: Color,
    val dotColor: Color,
    val actionText: String
)

@Composable
private fun heroVisual(phase: HeroPhase): HeroVisual {
    val colors = MaterialTheme.colorScheme
    val accents = animeAccents()

    return when (phase) {
        HeroPhase.ACTIVE -> HeroVisual(
            pillText = "运行中",
            title = "守护运行中",
            description = "无障碍服务已连接，正在为你识别广告跳过按钮。",
            pillContainer = colors.primaryContainer,
            pillContent = colors.onPrimaryContainer,
            dotColor = accents.success,
            actionText = ""
        )
        HeroPhase.RECONNECT -> HeroVisual(
            pillText = "待重连",
            title = "通道待连接",
            description = "系统开关已开启，但服务尚未实际连接。请关闭后重新开启瞬跳无障碍服务。",
            pillContainer = colors.errorContainer,
            pillContent = colors.onErrorContainer,
            dotColor = colors.error,
            actionText = "重新开启无障碍"
        )
        HeroPhase.DISCONNECTED -> HeroVisual(
            pillText = "待连接",
            title = "通道待连接",
            description = "开启无障碍服务后，瞬跳才能识别并点击所选应用中的广告跳过按钮。",
            pillContainer = colors.secondaryContainer,
            pillContent = colors.onSecondaryContainer,
            dotColor = accents.amber,
            actionText = "一键开启无障碍"
        )
        HeroPhase.PAUSED -> HeroVisual(
            pillText = "已暂停",
            title = "保护已暂停",
            description = "无障碍服务已连接，开启自动跳过即可恢复保护。",
            pillContainer = colors.tertiaryContainer,
            pillContent = colors.onTertiaryContainer,
            dotColor = colors.tertiary,
            actionText = ""
        )
        HeroPhase.SELECT_APP -> HeroVisual(
            pillText = "待选应用",
            title = "等待选择应用",
            description = "服务已连接，请在应用管理中选择需要保护的应用。",
            pillContainer = colors.secondaryContainer,
            pillContent = colors.onSecondaryContainer,
            dotColor = accents.violet,
            actionText = ""
        )
    }
}

/**
 * 首页看板娘 Hero 大卡。
 *
 * 真正守护中（已连接 + 总开关开启 + 已选应用/加载中）渲染 active 立绘，
 * 其余状态渲染 idle 立绘；左侧水平渐变遮罩保证文字在任意图片细节上可读。
 */
@Composable
internal fun HeroStatusCard(
    state: MainUiState,
    phase: HeroPhase,
    onOpenAccessibility: () -> Unit,
    onToggleMaster: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val accents = animeAccents()
    val visual = heroVisual(phase)
    val shape = RoundedCornerShape(26.dp)
    val scrim = accents.heroScrimStart
    val scrimStops = if (scrim.luminance() > 0.5f) {
        arrayOf(
            0f to scrim,
            0.40f to scrim,
            0.52f to scrim.copy(alpha = 0.68f),
            0.66f to scrim.copy(alpha = 0.16f),
            0.86f to scrim.copy(alpha = 0f),
            1f to scrim.copy(alpha = 0f)
        )
    } else {
        arrayOf(
            0f to scrim,
            0.54f to scrim,
            0.66f to scrim.copy(alpha = 0.78f),
            0.80f to scrim.copy(alpha = 0.20f),
            1f to scrim.copy(alpha = 0f)
        )
    }
    val active = phase == HeroPhase.ACTIVE
    val borderBrush = Brush.linearGradient(
        colors = listOf(
            colors.primary.copy(alpha = if (active) 0.85f else 0.42f),
            colors.primary.copy(alpha = 0.16f),
            accents.violet.copy(alpha = if (active) 0.50f else 0.25f)
        )
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(scrim)
            .border(width = 1.dp, brush = borderBrush, shape = shape)
    ) {
        Image(
            painter = painterResource(
                if (active) R.drawable.anime_hero_active else R.drawable.anime_hero_idle
            ),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alignment = Alignment.CenterEnd,
            modifier = Modifier.matchParentSize()
        )
        // 左侧文案区保持高不透明遮罩；浅色模式下向右更早退场，让右侧能量盾牌与手臂清晰透出。
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(Brush.horizontalGradient(colorStops = scrimStops))
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 208.dp)
                .padding(start = 18.dp, top = 16.dp, end = 14.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                AnimeStatusPill(
                    text = visual.pillText,
                    containerColor = visual.pillContainer,
                    contentColor = visual.pillContent,
                    dotColor = visual.dotColor
                )
                Text(
                    text = visual.title,
                    modifier = Modifier.fillMaxWidth(0.70f),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = visual.description,
                    modifier = Modifier.fillMaxWidth(0.62f),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurface.copy(alpha = 0.82f),
                    lineHeight = 18.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
            HeroPrimaryControl(
                phase = phase,
                masterEnabled = state.prefs.masterEnabled,
                actionText = visual.actionText,
                onOpenAccessibility = onOpenAccessibility,
                onToggleMaster = onToggleMaster
            )
        }
    }
}

@Composable
private fun HeroPrimaryControl(
    phase: HeroPhase,
    masterEnabled: Boolean,
    actionText: String,
    onOpenAccessibility: () -> Unit,
    onToggleMaster: (Boolean) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val connected = phase != HeroPhase.DISCONNECTED && phase != HeroPhase.RECONNECT

    if (!connected) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = onOpenAccessibility,
                shape = animeCapsuleShape(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.inverseSurface,
                    contentColor = colors.inverseOnSurface
                )
            ) {
                Icon(
                    imageVector = Icons.Rounded.Bolt,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = actionText.ifBlank { "一键开启无障碍" },
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1
                )
            }
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(animeCapsuleShape())
                    .background(colors.surfaceContainerLowest.copy(alpha = 0.88f))
                    .border(
                        width = 1.dp,
                        color = colors.outlineVariant.copy(alpha = 0.55f),
                        shape = animeCapsuleShape()
                    )
                    .toggleable(
                        value = masterEnabled,
                        role = Role.Switch,
                        onValueChange = onToggleMaster
                    )
                    .padding(start = 10.dp, end = 0.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "自动跳过",
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.onSurface
                )
                Switch(checked = masterEnabled, onCheckedChange = null)
            }
            Spacer(Modifier.weight(1f))
            Surface(
                onClick = onOpenAccessibility,
                shape = animeCapsuleShape(),
                color = colors.surfaceContainerLowest.copy(alpha = 0.88f),
                contentColor = colors.onSurface,
                border = BorderStroke(
                    width = 1.dp,
                    color = colors.outlineVariant.copy(alpha = 0.55f)
                )
            ) {
                Text(
                    text = "管理无障碍服务",
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * 看板娘一言气泡：未接通无障碍或待选应用时整行可点，直接触发对应动作。
 */
@Composable
internal fun HomeMascotRow(
    state: MainUiState,
    phase: HeroPhase,
    onOpenAccessibility: () -> Unit,
    onNavigateToApps: () -> Unit,
    modifier: Modifier = Modifier
) {
    val message = mascotMessage(state, phase)
    val clickAction: (() -> Unit)? = when (phase) {
        HeroPhase.RECONNECT, HeroPhase.DISCONNECTED -> onOpenAccessibility
        HeroPhase.SELECT_APP -> onNavigateToApps
        else -> null
    }
    val actionLabel: String? = when (phase) {
        HeroPhase.RECONNECT, HeroPhase.DISCONNECTED -> "一键开启无障碍"
        HeroPhase.SELECT_APP -> "前往应用管理"
        else -> null
    }

    val clickModifier = if (clickAction != null) {
        Modifier
            .clip(RoundedCornerShape(22.dp))
            .clickable(
                onClickLabel = actionLabel,
                role = Role.Button,
                onClick = clickAction
            )
    } else {
        Modifier
    }

    MascotSpeechBubble(
        message = message,
        modifier = modifier
            .fillMaxWidth()
            .then(clickModifier)
    )
}

@Composable
internal fun HomePrivacyFooter(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 2.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Rounded.Lock,
            contentDescription = null,
            modifier = Modifier.size(14.dp),
            tint = colors.onSurfaceVariant
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = "纯离线运行 · 数据仅保存在本机",
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant
        )
    }
}
