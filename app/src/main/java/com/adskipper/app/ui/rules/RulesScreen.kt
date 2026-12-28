package com.adskipper.app.ui.rules

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import com.adskipper.app.data.db.SkipRuleEntity
import com.adskipper.app.engine.RuleType

internal enum class RuleGroup(
    val title: String,
    val chipLabel: String,
    val types: Set<RuleType>
) {
    SPLASH_TEXT(
        "开屏跳过文案", "开屏文案",
        setOf(RuleType.SPLASH_TEXT)
    ),
    SPLASH_VIEW_ID(
        "开屏控件 ViewId", "开屏控件",
        setOf(RuleType.SPLASH_VIEW_ID)
    ),
    BLOCKLIST(
        "防误触黑名单", "防误触",
        setOf(RuleType.BLOCKLIST_PHRASE)
    ),
    POPUP(
        "页内弹窗规则", "页内弹窗",
        setOf(RuleType.POPUP_AD_VIEW_ID, RuleType.POPUP_AD_CLOSE_TEXT)
    )
}

internal val packagePattern = Regex(
    """[A-Za-z][A-Za-z0-9_]*(?:\.[A-Za-z][A-Za-z0-9_]*)+"""
)

internal val viewIdPattern = Regex(
    """(?:[A-Za-z][A-Za-z0-9_.]*:id/)?[A-Za-z_][A-Za-z0-9_]*"""
)

internal fun RuleType.displayName(): String = when (this) {
    RuleType.SPLASH_TEXT -> "开屏跳过文案"
    RuleType.SPLASH_VIEW_ID -> "开屏控件 ViewId"
    RuleType.BLOCKLIST_PHRASE -> "防误触黑名单"
    RuleType.POPUP_AD_VIEW_ID -> "弹窗关闭控件 ViewId"
    RuleType.POPUP_AD_CLOSE_TEXT -> "弹窗关闭文案"
}

internal fun RuleType.patternHint(): String = when (this) {
    RuleType.SPLASH_TEXT -> "例如：略过广告，按完整文案匹配"
    RuleType.SPLASH_VIEW_ID -> "例如：splash_skip_btn"
    RuleType.BLOCKLIST_PHRASE -> "例如：跳过认证，包含该短语时拦截"
    RuleType.POPUP_AD_VIEW_ID -> "例如：popup_ad_close"
    RuleType.POPUP_AD_CLOSE_TEXT -> "例如：关闭此广告，按完整文案匹配"
}

internal fun RuleType.group(): RuleGroup? =
    RuleGroup.entries.firstOrNull { candidate -> this in candidate.types }

internal fun validatePattern(type: RuleType, value: String): String? {
    val pattern = value.trim()
    return when {
        pattern.isBlank() -> "请输入匹配内容"
        pattern.length > 256 -> "匹配内容不能超过 256 个字符"
        pattern.any { it == '\n' || it == '\r' } -> "每条规则只能填写一个匹配内容"
        type == RuleType.BLOCKLIST_PHRASE -> null
        type == RuleType.SPLASH_VIEW_ID ||
            type == RuleType.POPUP_AD_VIEW_ID -> {
            if (viewIdPattern.matches(pattern)) null else "请输入有效的短资源 ID 或完整资源 ID"
        }
        pattern.startsWith("regex:", ignoreCase = true) -> "自定义文案不支持正则表达式"
        pattern.length > 14 -> "匹配文案不能超过 14 个字符"
        else -> null
    }
}

@Composable
fun RulesScreen(
    rules: List<SkipRuleEntity>,
    onToggleRule: (String, Boolean) -> Unit,
    onAddCustomRule: (RuleType, String, String?, String) -> Unit,
    onDeleteCustomRule: (String) -> Unit
) {
    var selectedGroup by rememberSaveable { mutableStateOf<RuleGroup?>(null) }
    var showAddDialog by rememberSaveable { mutableStateOf(false) }
    var deleteId by rememberSaveable { mutableStateOf<String?>(null) }

    val groupedRules = remember(rules) {
        RuleGroup.entries.associateWith { group ->
            val names = group.types.map { it.name }.toSet()
            rules.filter { it.type in names }
                .sortedWith(
                    compareBy<SkipRuleEntity> { it.isBuiltIn }
                        .thenByDescending { it.priority }
                        .thenBy { it.id }
                )
        }
    }

    val visibleGroups = RuleGroup.entries.filter {
        selectedGroup == null || selectedGroup == it
    }
    val deleteTarget = rules.firstOrNull { it.id == deleteId && !it.isBuiltIn }
    val colors = MaterialTheme.colorScheme

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            RuleHeaderCard(
                totalCount = rules.size,
                enabledCount = rules.count { it.enabled },
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp)
            )

            RuleFilterRow(
                selectedGroup = selectedGroup,
                onSelect = { selectedGroup = it }
            )

            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(
                    start = 16.dp, end = 16.dp, top = 4.dp, bottom = 104.dp
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (visibleGroups.all { groupedRules[it].isNullOrEmpty() }) {
                    item(key = "empty") {
                        RuleEmptyState()
                    }
                }

                visibleGroups.forEach { group ->
                    val groupRules = groupedRules[group].orEmpty()
                    if (groupRules.isNotEmpty()) {
                        item(key = "group_${group.name}") {
                            RuleGroupHeader(group = group, count = groupRules.size)
                        }

                        items(
                            items = groupRules,
                            key = { "rule_${it.id}" },
                            contentType = { "rule" }
                        ) { rule ->
                            RuleCard(
                                rule = rule,
                                onToggle = { onToggleRule(rule.id, it) },
                                onDelete = { deleteId = rule.id }
                            )
                        }
                    }
                }
            }
        }

        ExtendedFloatingActionButton(
            onClick = { showAddDialog = true },
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
            shape = RoundedCornerShape(50),
            containerColor = colors.primaryContainer,
            contentColor = colors.onPrimaryContainer,
            elevation = FloatingActionButtonDefaults.elevation(
                defaultElevation = 3.dp,
                pressedElevation = 1.dp
            ),
            icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
            text = {
                Text("新增规则", fontWeight = FontWeight.SemiBold)
            }
        )
    }

    if (showAddDialog) {
        AddCustomRuleDialog(
            initialType = selectedGroup?.types?.firstOrNull() ?: RuleType.SPLASH_TEXT,
            onDismiss = { showAddDialog = false },
            onConfirm = { type, pattern, scope, description ->
                onAddCustomRule(type, pattern, scope, description)
                selectedGroup = type.group()
                showAddDialog = false
            }
        )
    }

    if (deleteTarget != null) {
        DeleteRuleConfirmDialog(
            pattern = deleteTarget.pattern,
            onDismiss = { deleteId = null },
            onConfirm = {
                onDeleteCustomRule(deleteTarget.id)
                deleteId = null
            }
        )
    }
}
