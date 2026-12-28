package com.adskipper.app.ui.apps

import android.graphics.drawable.Drawable
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.adskipper.app.ui.AppItemUi
import com.adskipper.app.ui.components.AnimeStatusPill
import com.adskipper.app.ui.theme.animeAccents
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 应用卡片：20dp 圆角；已启用时 1dp 青色高亮描边 + 极淡青色渐变底，未启用为纯底色 + 柔光描边。
 * 整卡点击进入精细设置，右侧 Checkbox 直接切换开关。
 */
@Composable
internal fun AppListCard(
    app: AppItemUi,
    loadIcon: suspend (String) -> Drawable?,
    iconCache: LruCache<String, ImageBitmap>,
    iconGeneration: Int,
    onOpen: () -> Unit,
    onToggle: (Boolean) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(20.dp)
    val borderColor = if (app.enabled) {
        colors.primary.copy(alpha = 0.75f)
    } else {
        colors.outlineVariant.copy(alpha = 0.58f)
    }
    val selectedTint = if (app.enabled) {
        Modifier.background(
            brush = Brush.verticalGradient(
                colors = listOf(
                    colors.primaryContainer.copy(alpha = 0.46f),
                    colors.primaryContainer.copy(alpha = 0.07f)
                )
            ),
            shape = shape
        )
    } else {
        Modifier
    }
    val hasTags = app.isRecommendedAdApp ||
        app.isSystemApp ||
        (app.enabled && app.skipPopupAds) ||
        app.skipCount > 0

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.surfaceContainerLowest, shape)
            .then(selectedTint)
            .border(1.dp, borderColor, shape)
            .clickable(onClick = onOpen)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        AppIcon(
            app = app,
            loadIcon = loadIcon,
            cache = iconCache,
            generation = iconGeneration
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = app.appName,
                style = MaterialTheme.typography.titleMedium,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = app.packageName,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (hasTags) {
                AppTagFlow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalSpacing = 6.dp,
                    verticalSpacing = 6.dp
                ) {
                    AppStatusPills(app = app)
                }
            }
        }
        Checkbox(
            checked = app.enabled,
            onCheckedChange = onToggle
        )
    }
}

/**
 * 角标胶囊组：推荐=樱粉、弹窗消杀=星辉紫、系统应用=中性、已跳过=青色弱化。
 */
@Composable
private fun AppStatusPills(app: AppItemUi) {
    val colors = MaterialTheme.colorScheme
    val accents = animeAccents()

    if (app.isRecommendedAdApp) {
        AnimeStatusPill(
            text = "推荐",
            containerColor = colors.tertiaryContainer,
            contentColor = colors.onTertiaryContainer,
            icon = Icons.Rounded.Star
        )
    }
    if (app.isSystemApp) {
        AnimeStatusPill(
            text = "系统应用",
            containerColor = colors.surfaceContainerHigh,
            contentColor = colors.onSurfaceVariant
        )
    }
    if (app.enabled && app.skipPopupAds) {
        AnimeStatusPill(
            text = "弹窗消杀",
            containerColor = colors.secondaryContainer,
            contentColor = colors.onSecondaryContainer,
            dotColor = accents.violet
        )
    }
    if (app.skipCount > 0) {
        AnimeStatusPill(
            text = "已跳过 ${app.skipCount} 次",
            containerColor = colors.primaryContainer.copy(alpha = 0.62f),
            contentColor = accents.tealInk,
            dotColor = accents.teal
        )
    }
}

/**
 * 轻量换行布局（不依赖实验性 FlowRow）：角标超宽时自动折行，最多按可用宽度排布。
 */
@Composable
internal fun AppTagFlow(
    modifier: Modifier = Modifier,
    horizontalSpacing: Dp = 6.dp,
    verticalSpacing: Dp = 6.dp,
    content: @Composable () -> Unit
) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        val hGap = horizontalSpacing.roundToPx()
        val vGap = verticalSpacing.roundToPx()
        val childConstraints = Constraints(maxWidth = constraints.maxWidth)
        val placeables = measurables.map { it.measure(childConstraints) }
        if (placeables.isEmpty()) {
            return@Layout layout(constraints.minWidth, constraints.minHeight) {}
        }

        val positions = ArrayList<Pair<Int, Int>>(placeables.size)
        var x = 0
        var y = 0
        var lineHeight = 0
        var maxLineWidth = 0
        placeables.forEach { placeable ->
            if (x > 0 && placeable.width > constraints.maxWidth - x) {
                x = 0
                y += lineHeight + vGap
                lineHeight = 0
            }
            positions.add(x to y)
            val lineEnd = x + placeable.width
            x = lineEnd + hGap
            lineHeight = maxOf(lineHeight, placeable.height)
            maxLineWidth = maxOf(maxLineWidth, lineEnd)
        }

        val totalHeight = y + lineHeight
        val width = maxLineWidth.coerceIn(constraints.minWidth, constraints.maxWidth)
        val height = totalHeight.coerceIn(constraints.minHeight, constraints.maxHeight)
        layout(width, height) {
            placeables.forEachIndexed { index, placeable ->
                val position = positions[index]
                placeable.placeRelative(position.first, position.second)
            }
        }
    }
}

/**
 * 44dp 圆角应用图标：LruCache + produceState 异步加载，失败/加载中显示主题色占位图。
 */
@Composable
private fun AppIcon(
    app: AppItemUi,
    loadIcon: suspend (String) -> Drawable?,
    cache: LruCache<String, ImageBitmap>,
    generation: Int
) {
    val size = with(LocalDensity.current) { 44.dp.roundToPx().coerceIn(1, 192) }
    val cacheKey = "${app.packageName}:${app.versionName}:$size:$generation"
    val currentLoader by rememberUpdatedState(loadIcon)
    val iconShape = RoundedCornerShape(14.dp)

    key(cacheKey) {
        val bitmap by produceState<ImageBitmap?>(
            initialValue = cache.get(cacheKey),
            key1 = cacheKey
        ) {
            if (value != null) return@produceState

            val loaded = try {
                withContext(Dispatchers.IO) {
                    currentLoader(app.packageName)
                        ?.toBitmap(width = size, height = size)
                        ?.asImageBitmap()
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                null
            }

            loaded?.let { cache.put(cacheKey, it) }
            value = loaded
        }

        val image = bitmap
        val modifier = Modifier
            .size(44.dp)
            .clip(iconShape)
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = null,
                modifier = modifier,
                contentScale = ContentScale.Fit
            )
        } else {
            Surface(
                modifier = modifier,
                shape = iconShape,
                color = MaterialTheme.colorScheme.secondaryContainer
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Android,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
        }
    }
}
