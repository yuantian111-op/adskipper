package com.adskipper.app.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.adskipper.app.engine.AppSkipPolicy
import com.adskipper.app.engine.RuleType
import com.adskipper.app.engine.SavedSkipCoordinate
import com.adskipper.app.engine.SkipRuleSpec
import java.util.Collections

/**
 * 单个应用的跳过配置及累计统计。
 *
 * 时间字段使用 Unix 时间戳，单位为毫秒。
 * 这些时间戳仅用于持久化、统计和界面展示，
 * 不用于匹配引擎的开屏窗口或点击冷却计算。
 */
@Entity(
    tableName = "app_rules"
)
data class AppRuleEntity(
    @PrimaryKey
    val packageName: String,
    val enabled: Boolean = false,
    val splashWindowMs: Long = 6500L,
    val skipPopupAds: Boolean = false,
    val customKeywords: String = "",
    val customViewIds: String = "",
    val skipCount: Int = 0,
    val lastSkippedAt: Long = 0L,
    val updatedAt: Long = System.currentTimeMillis(),
    val lastSkipX: Int = -1,
    val lastSkipY: Int = -1,
    val lastSkipScreenW: Int = 0,
    val lastSkipScreenH: Int = 0,
    val lastSplashActivity: String? = null,
    val popupExterminateEnabled: Boolean = true
) {

    /**
     * 将持久化的自定义关键词解析为只读列表。
     *
     * 支持换行、英文逗号和中文逗号分隔。
     * 自动清理首尾空白、空项和重复项。
     */
    fun toKeywordList(): List<String> {
        return parseStoredValues(customKeywords)
    }

    /**
     * 将持久化的自定义资源 ID 解析为只读列表。
     */
    fun toViewIdList(): List<String> {
        return parseStoredValues(customViewIds)
    }

    /**
     * 转换为匹配引擎使用的不可变应用策略。
     *
     * 不向引擎传递数据库实体或可变集合。
     */
    fun toPolicy(): AppSkipPolicy {
        return AppSkipPolicy(
            packageName = packageName,
            enabled = enabled,
            splashWindowMs = splashWindowMs.coerceAtLeast(0L),
            skipPopupAds = skipPopupAds,
            allowPopupExterminate = popupExterminateEnabled,
            customKeywords = toKeywordList(),
            customViewIds = toViewIdList()
        )
    }

    /**
     * 当已保存的跳过坐标有效时转换为纯 Kotlin 坐标记忆对象。
     */
    fun toSavedCoordinate(): SavedSkipCoordinate? {
        if (
            lastSkipScreenW <= 0 ||
            lastSkipScreenH <= 0 ||
            lastSkipX !in 1 until lastSkipScreenW ||
            lastSkipY !in 1 until lastSkipScreenH
        ) {
            return null
        }

        return SavedSkipCoordinate(
            x = lastSkipX,
            y = lastSkipY,
            screenWidth = lastSkipScreenW,
            screenHeight = lastSkipScreenH,
            splashActivityShortName = lastSplashActivity
                ?.trim()
                ?.takeIf { shortName -> shortName.isNotEmpty() },
            updatedAtMs = updatedAt
        )
    }
}

/**
 * 广告识别规则及安全保护规则。
 *
 * type 保存 RuleType.name，避免依赖枚举序号。
 * 已发布的枚举成员名称属于持久化兼容性契约。
 */
@Entity(
    tableName = "skip_rules"
)
data class SkipRuleEntity(
    @PrimaryKey
    val id: String,
    val type: String,
    val pattern: String,
    val packageScope: String? = null,
    val enabled: Boolean = true,
    val priority: Int = 100,
    val description: String = "",
    val isBuiltIn: Boolean = true,
    val updatedAt: Long = System.currentTimeMillis()
) {

    /**
     * 将数据库规则转换为纯 Kotlin 引擎规则。
     *
     * 对无法识别的规则类型或无效数据安全返回 null，
     * 避免单条损坏数据导致整个运行时快照无法生成。
     *
     * 不将空白包名自动转换为全局规则，
     * 防止异常数据意外扩大规则的生效范围。
     */
    fun toSpec(): SkipRuleSpec? {
        val ruleType = RuleType.entries.firstOrNull { value ->
            value.name == type
        } ?: return null

        if (id.isBlank() || pattern.isBlank()) {
            return null
        }

        if (packageScope != null && packageScope.isBlank()) {
            return null
        }

        return SkipRuleSpec(
            id = id,
            type = ruleType,
            pattern = pattern,
            packageScope = packageScope,
            enabled = enabled,
            priority = priority,
            description = description,
            isBuiltIn = isBuiltIn
        )
    }
}

/**
 * 将引擎规则转换为 Room 实体。
 */
fun SkipRuleSpec.toEntity(): SkipRuleEntity {
    return SkipRuleEntity(
        id = id,
        type = type.name,
        pattern = pattern,
        packageScope = packageScope,
        enabled = enabled,
        priority = priority,
        description = description,
        isBuiltIn = isBuiltIn,
        updatedAt = System.currentTimeMillis()
    )
}

/**
 * 单次成功跳过事件的本地记录。
 *
 * 只保存必要的规则标识、短标签、应用信息和操作类型，
 * 不保存完整窗口内容、节点树或其他无关界面文本。
 *
 * timestamp 使用 Unix 时间戳，单位为毫秒。
 */
@Entity(
    tableName = "skip_logs",
    indices = [
        Index(value = ["timestamp"]),
        Index(value = ["packageName", "timestamp"])
    ]
)
data class SkipLogEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val packageName: String,
    val appName: String,
    val matchedRuleId: String,
    val matchedLabel: String,
    val actionType: String,
    val activityClassName: String? = null,
    val timestamp: Long = System.currentTimeMillis()
)

/**
 * 统一解析数据库中的多值文本字段。
 *
 * 使用 LinkedHashSet 的顺序去重语义，
 * 保留用户首次输入各条目的顺序。
 */
private fun parseStoredValues(
    rawValue: String
): List<String> {
    if (rawValue.isBlank()) {
        return emptyList()
    }

    val values = rawValue
        .split('\n', '\r', ',', '，')
        .asSequence()
        .map { value -> value.trim() }
        .filter { value -> value.isNotEmpty() }
        .distinct()
        .toList()

    return Collections.unmodifiableList(values)
}
