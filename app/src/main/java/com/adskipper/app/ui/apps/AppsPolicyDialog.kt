package com.adskipper.app.ui.apps

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.adskipper.app.ui.AppItemUi
import com.adskipper.app.ui.components.AnimeIconBadge
import com.adskipper.app.ui.components.AnimeStatusPill
import com.adskipper.app.ui.theme.animeAccents

/**
 * 单应用精细设置弹窗：字段、校验、自定义规则解析与保存回调与原实现完全一致。
 * 头部/底部固定，中间表单可垂直滚动，键盘弹起时由外层 AnimeDialogCard 的 imePadding 自动让位。
 */
@Composable
internal fun AppPolicyDialog(
    app: AppItemUi,
    globalPopupEnabled: Boolean,
    onDismiss: () -> Unit,
    onSave: (Boolean, Long, Boolean, List<String>, List<String>) -> Unit
) {
    var enabled by rememberSaveable { mutableStateOf(app.enabled) }
    var popup by rememberSaveable { mutableStateOf(app.skipPopupAds) }
    var window by rememberSaveable { mutableStateOf(app.splashWindowMs.toString()) }
    var keywords by rememberSaveable { mutableStateOf(app.customKeywords.joinToString("\n")) }
    var viewIds by rememberSaveable { mutableStateOf(app.customViewIds.joinToString("\n")) }

    val windowMs = window.toLongOrNull()?.takeIf { it >= 0L }
    val colors = MaterialTheme.colorScheme
    val accents = animeAccents()

    AnimeDialogCard(onDismissRequest = onDismiss) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "应用精细设置",
                    style = MaterialTheme.typography.labelSmall,
                    color = accents.tealInk,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = app.appName,
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = app.packageName,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.size(10.dp))
            AnimeIconBadge(
                icon = Icons.Rounded.Tune,
                containerColor = colors.primaryContainer,
                contentColor = colors.onPrimaryContainer,
                size = 40.dp,
                iconSize = 20.dp
            )
        }
        Spacer(Modifier.height(8.dp))
        AppTagFlow(
            modifier = Modifier.fillMaxWidth(),
            horizontalSpacing = 6.dp,
            verticalSpacing = 6.dp
        ) {
            AnimeStatusPill(
                text = "版本 ${app.versionName.ifBlank { "未知" }}",
                containerColor = colors.surfaceContainerHigh,
                contentColor = colors.onSurfaceVariant
            )
            AnimeStatusPill(
                text = "累计跳过 ${app.skipCount} 次",
                containerColor = colors.primaryContainer.copy(alpha = 0.62f),
                contentColor = accents.tealInk,
                dotColor = accents.teal
            )
        }
        Spacer(Modifier.height(12.dp))
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PolicySwitch(
                title = "启用自动跳过",
                checked = enabled
            ) { enabled = it }

            OutlinedTextField(
                value = window,
                onValueChange = { text ->
                    if (text.length <= 19 && text.all { it in '0'..'9' }) window = text
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("开屏识别时间（毫秒）") },
                supportingText = { Text("建议 6500 毫秒，0 表示关闭开屏识别。") },
                singleLine = true,
                isError = windowMs == null,
                shape = RoundedCornerShape(16.dp),
                colors = animeOutlinedFieldColors(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
            )

            PolicySwitch(
                title = "应用内弹窗广告消杀",
                description = "关闭该应用中的插屏与营销弹窗广告（需首页开启总开关）",
                checked = popup
            ) { popup = it }

            if (!globalPopupEnabled) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = colors.tertiaryContainer,
                    contentColor = colors.onTertiaryContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.size(8.dp))
                        Text(
                            text = "首页总开关尚未开启，开启「应用内弹窗广告消杀」后生效。",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            OutlinedTextField(
                value = keywords,
                onValueChange = { keywords = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("自定义跳过关键词") },
                placeholder = { Text("例如：略过") },
                supportingText = { Text("每行一个，完整匹配，不支持正则表达式。") },
                minLines = 2,
                maxLines = 5,
                shape = RoundedCornerShape(16.dp),
                colors = animeOutlinedFieldColors()
            )

            OutlinedTextField(
                value = viewIds,
                onValueChange = { viewIds = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("自定义控件资源 ID") },
                placeholder = { Text("例如：splash_skip_btn") },
                supportingText = { Text("每行一个，支持短名称和完整资源 ID。") },
                minLines = 2,
                maxLines = 5,
                shape = RoundedCornerShape(16.dp),
                colors = animeOutlinedFieldColors()
            )

            Text(
                text = "自定义规则仅用于此应用的开屏识别，请避免添加通用业务按钮。",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )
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
                onClick = {
                    windowMs?.let { ms ->
                        onSave(enabled, ms, popup, parseValues(keywords), parseValues(viewIds))
                    }
                },
                enabled = windowMs != null,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.primary,
                    contentColor = colors.onPrimary,
                    disabledContainerColor = colors.surfaceContainerHigh,
                    disabledContentColor = colors.onSurfaceVariant.copy(alpha = 0.6f)
                )
            ) {
                Text("保存")
            }
        }
    }
}

@Composable
private fun PolicySwitch(
    title: String,
    checked: Boolean,
    description: String? = null,
    onChange: (Boolean) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        color = if (checked) colors.primaryContainer.copy(alpha = 0.42f) else colors.surfaceContainerLow,
        contentColor = colors.onSurface,
        border = BorderStroke(
            width = 1.dp,
            color = if (checked) {
                colors.primary.copy(alpha = 0.28f)
            } else {
                colors.outlineVariant.copy(alpha = 0.45f)
            }
        ),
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
                    onValueChange = onChange
                )
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.onSurface
                )
                if (!description.isNullOrBlank()) {
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.size(12.dp))
            Switch(
                checked = checked,
                onCheckedChange = null
            )
        }
    }
}

private fun parseValues(value: String): List<String> =
    value.split('\n', '\r', ',', '，')
        .asSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinct()
        .toList()
