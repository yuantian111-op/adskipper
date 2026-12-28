package com.adskipper.app.ui.rules

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.adskipper.app.engine.DefaultSkipRules
import com.adskipper.app.engine.RuleType
import com.adskipper.app.ui.components.AnimeIconBadge
import com.adskipper.app.ui.theme.animeAccents

private val DialogShape = RoundedCornerShape(24.dp)

@Composable
private fun ruleFieldColors(): TextFieldColors {
    val colors = MaterialTheme.colorScheme
    val accents = animeAccents()
    return OutlinedTextFieldDefaults.colors(
        focusedTextColor = colors.onSurface,
        unfocusedTextColor = colors.onSurface,
        errorTextColor = colors.onSurface,
        cursorColor = colors.primary,
        focusedBorderColor = colors.primary,
        unfocusedBorderColor = colors.outline.copy(alpha = 0.55f),
        errorBorderColor = accents.danger,
        focusedLabelColor = accents.tealInk,
        unfocusedLabelColor = colors.onSurfaceVariant,
        errorLabelColor = accents.danger,
        focusedSupportingTextColor = colors.onSurfaceVariant,
        unfocusedSupportingTextColor = colors.onSurfaceVariant,
        errorSupportingTextColor = accents.danger
    )
}

@Composable
private fun RuleDialogShell(
    onDismissRequest: () -> Unit,
    content: @Composable () -> Unit
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        // safeDrawing 同时覆盖状态栏、导航栏与输入法（IME）区域，长表单不会被键盘遮挡。
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 20.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            content()
        }
    }
}

@Composable
internal fun AddCustomRuleDialog(
    initialType: RuleType,
    onDismiss: () -> Unit,
    onConfirm: (RuleType, String, String?, String) -> Unit
) {
    var type by rememberSaveable { mutableStateOf(initialType) }
    var expanded by remember { mutableStateOf(false) }
    var pattern by rememberSaveable { mutableStateOf("") }
    var packageName by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }

    val patternError = validatePattern(type, pattern)
    val scope = packageName.trim().ifEmpty { null }
    val packageError = when {
        scope == null -> null
        !packagePattern.matches(scope) -> "请输入有效的应用包名"
        type != RuleType.BLOCKLIST_PHRASE &&
            DefaultSkipRules.isAlwaysExcludedPackage(scope) -> "该应用属于安全保护范围"
        else -> null
    }
    val colors = MaterialTheme.colorScheme
    val accents = animeAccents()
    val fieldColors = ruleFieldColors()

    RuleDialogShell(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = DialogShape,
            color = colors.surfaceContainerLowest,
            border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.6f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AnimeIconBadge(
                        icon = Icons.Outlined.Add,
                        size = 42.dp,
                        iconSize = 22.dp,
                        containerColor = colors.primaryContainer,
                        contentColor = colors.onPrimaryContainer
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "新增自定义规则",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = colors.onSurface
                        )
                        Text(
                            text = "仅保存在本机，可随时停用或删除",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box {
                        OutlinedButton(
                            onClick = { expanded = true },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = colors.onSurface
                            ),
                            border = BorderStroke(1.dp, colors.outline.copy(alpha = 0.55f))
                        ) {
                            Text(
                                text = type.displayName(),
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Icon(
                                imageVector = Icons.Outlined.ArrowDropDown,
                                contentDescription = "选择规则类型"
                            )
                        }
                        DropdownMenu(
                            expanded = expanded,
                            onDismissRequest = { expanded = false }
                        ) {
                            RuleType.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(option.displayName()) },
                                    onClick = {
                                        type = option
                                        expanded = false
                                    }
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = pattern,
                        onValueChange = { pattern = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("匹配模式") },
                        singleLine = true,
                        isError = pattern.isNotEmpty() && patternError != null,
                        supportingText = {
                            Text(
                                if (pattern.isNotEmpty()) {
                                    patternError ?: type.patternHint()
                                } else {
                                    type.patternHint()
                                }
                            )
                        },
                        colors = fieldColors
                    )
                    OutlinedTextField(
                        value = packageName,
                        onValueChange = { packageName = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("限定应用包名（可选）") },
                        placeholder = { Text("com.example.app") },
                        singleLine = true,
                        isError = packageError != null,
                        supportingText = {
                            Text(packageError ?: "留空则适用于所有已启用应用")
                        },
                        colors = fieldColors
                    )
                    OutlinedTextField(
                        value = description,
                        onValueChange = { if (it.length <= 120) description = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("备注说明（可选）") },
                        minLines = 2,
                        maxLines = 4,
                        supportingText = { Text("${description.length}/120") },
                        colors = fieldColors
                    )
                    Text(
                        text = "建议限定应用包名，并使用明确的广告跳过文案或控件 ID，避免误触普通业务按钮。",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = accents.tealInk
                        )
                    ) {
                        Text("取消")
                    }
                    Button(
                        enabled = patternError == null && packageError == null,
                        onClick = {
                            onConfirm(type, pattern.trim(), scope, description.trim())
                        },
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accents.tealInk,
                            contentColor = colors.surfaceContainerLowest
                        )
                    ) {
                        Text("添加")
                    }
                }
            }
        }
    }
}

@Composable
internal fun DeleteRuleConfirmDialog(
    pattern: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val accents = animeAccents()
    RuleDialogShell(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            shape = DialogShape,
            color = colors.surfaceContainerLowest,
            border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.6f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AnimeIconBadge(
                        icon = Icons.Outlined.Delete,
                        size = 42.dp,
                        iconSize = 22.dp,
                        containerColor = accents.danger.copy(alpha = 0.14f),
                        contentColor = accents.danger
                    )
                    Text(
                        text = "删除自定义规则？",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = colors.onSurface
                    )
                }
                Text(
                    text = "确定删除“${pattern.take(60)}”吗？删除后无法恢复。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = accents.tealInk
                        )
                    ) {
                        Text("取消")
                    }
                    Button(
                        onClick = onConfirm,
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accents.danger,
                            contentColor = colors.surfaceContainerLowest
                        )
                    ) {
                        Text("删除")
                    }
                }
            }
        }
    }
}
