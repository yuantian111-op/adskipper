package com.adskipper.app.engine

/**
 * 屏幕坐标系中的矩形边界。
 *
 * 坐标单位为物理像素。
 *
 * 边界采用左闭右开、上闭下开约定：
 *
 * - left <= x < right
 * - top <= y < bottom
 *
 * 该数据类允许保存不完整或无效的节点边界，
 * 以便匹配引擎继续分析节点的文本、资源 ID 和祖先关系。
 *
 * 在进行坐标点击前，必须调用 [isValidIn] 校验实际屏幕边界。
 */
data class ScreenBounds(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {

    /**
     * 矩形宽度。
     *
     * 对于无效或反向边界返回 0。
     * 使用 Long 中间计算，避免 Int 减法溢出。
     */
    val width: Int
        get() = (right.toLong() - left.toLong())
            .coerceIn(0L, Int.MAX_VALUE.toLong())
            .toInt()

    /**
     * 矩形高度。
     *
     * 对于无效或反向边界返回 0。
     */
    val height: Int
        get() = (bottom.toLong() - top.toLong())
            .coerceIn(0L, Int.MAX_VALUE.toLong())
            .toInt()

    /**
     * 矩形水平中心坐标。
     *
     * 此属性仅计算几何中心，不负责屏幕有效性判断。
     */
    val centerX: Int
        get() = (
            (left.toLong() + right.toLong()) / 2L
        ).toInt()

    /**
     * 矩形垂直中心坐标。
     *
     * 此属性仅计算几何中心，不负责屏幕有效性判断。
     */
    val centerY: Int
        get() = (
            (top.toLong() + bottom.toLong()) / 2L
        ).toInt()

    /**
     * 矩形面积，单位为平方像素。
     *
     * 使用 Long 避免宽度与高度相乘产生 Int 溢出。
     */
    val area: Long
        get() = width.toLong() * height.toLong()

    /**
     * 判断当前矩形是否完全位于有效屏幕范围内。
     *
     * 有效条件：
     *
     * - 屏幕宽高必须大于 0。
     * - 左上角坐标不得为负数。
     * - 右边界不得超过屏幕宽度。
     * - 下边界不得超过屏幕高度。
     * - 矩形宽高必须大于 0。
     *
     * 本方法只判断几何有效性，不判断节点是否属于安全点击目标。
     */
    fun isValidIn(
        screenW: Int,
        screenH: Int
    ): Boolean {
        if (screenW <= 0 || screenH <= 0) {
            return false
        }

        if (left < 0 || top < 0) {
            return false
        }

        if (right <= left || bottom <= top) {
            return false
        }

        if (right > screenW || bottom > screenH) {
            return false
        }

        return true
    }
}

/**
 * 单次窗口扫描中的 UI 节点不可变快照。
 *
 * 不持有任何 Android 平台对象。
 *
 * nodeId 由节点采集层为当前扫描周期分配，
 * 仅在同一次扫描产生的节点集合中具有唯一性。
 *
 * parentId 为 null 表示当前节点没有可用的父节点快照。
 *
 * windowLayer 数值越大，通常表示窗口层级越靠上。
 *
 * depth 表示当前节点相对于所属窗口根节点的深度。
 *
 * isVisibleToUser 仅作为匹配与评分信号，
 * 不应作为直接丢弃节点的唯一依据。
 */
data class UiNodeSnapshot(
    val nodeId: Int,
    val parentId: Int?,
    val viewIdResourceName: String?,
    val className: String?,
    val text: String?,
    val contentDescription: String?,
    val bounds: ScreenBounds,
    val isClickable: Boolean,
    val isEnabled: Boolean,
    val isVisibleToUser: Boolean,
    val windowLayer: Int,
    val depth: Int
)

/**
 * 广告识别与安全守卫规则类型。
 *
 * 枚举名称属于持久化契约。
 * 后续版本不得直接修改已发布枚举成员的名称。
 */
enum class RuleType {

    /**
     * 开屏广告跳过文本规则。
     */
    SPLASH_TEXT,

    /**
     * 开屏广告跳过控件资源 ID 规则。
     */
    SPLASH_VIEW_ID,

    /**
     * 弹窗广告关闭控件资源 ID 规则。
     */
    POPUP_AD_VIEW_ID,

    /**
     * 弹窗广告关闭文本规则。
     */
    POPUP_AD_CLOSE_TEXT,

    /**
     * 禁止自动操作的保护短语规则。
     *
     * 用于阻止误触支付、授权、隐私确认等敏感操作。
     */
    BLOCKLIST_PHRASE
}

/**
 * 单条跳过规则的不可变定义。
 *
 * id:
 * 稳定且唯一的规则标识，用于数据库增量初始化和命中记录。
 *
 * type:
 * 规则所属类别。
 *
 * pattern:
 * 匹配内容。具体匹配语义由对应规则引擎实现。
 *
 * packageScope:
 * 为 null 时表示全局规则；
 * 非 null 时仅适用于对应应用包名。
 *
 * enabled:
 * 是否启用该规则。
 *
 * priority:
 * 数值越大，匹配优先级越高。
 *
 * description:
 * 用户可读的规则说明。
 *
 * isBuiltIn:
 * 是否为系统内置规则。
 */
data class SkipRuleSpec(
    val id: String,
    val type: RuleType,
    val pattern: String,
    val packageScope: String? = null,
    val enabled: Boolean = true,
    val priority: Int = 100,
    val description: String = "",
    val isBuiltIn: Boolean = true
)

/**
 * 单个目标应用的跳过策略。
 *
 * packageName:
 * Android 应用包名。
 *
 * enabled:
 * 用户是否允许对该应用执行自动跳过。
 *
 * splashWindowMs:
 * 应用进入开屏识别阶段后的最大有效时间窗口，单位为毫秒。
 *
 * skipPopupAds:
 * 是否允许在开屏窗口之外识别并关闭广告弹窗。
 * 默认关闭，以降低误操作风险。
 *
 * customKeywords:
 * 用户针对当前应用添加的跳过关键词。
 *
 * customViewIds:
 * 用户针对当前应用添加的资源 ID。
 *
 * 集合应由调用方在构造快照时完成防御性复制，
 * 不得在跨层交付之后继续修改底层可变集合。
 */
enum class PopupExterminateMode {
    OFF,
    STANDARD,
    AGGRESSIVE
}

data class AppSkipPolicy(
    val packageName: String,
    val enabled: Boolean,
    val splashWindowMs: Long = 6500L,
    val skipPopupAds: Boolean = false,
    val customKeywords: List<String> = emptyList(),
    val customViewIds: List<String> = emptyList(),
    val allowPopupExterminate: Boolean = true
)

/**
 * 点击动作类型。
 *
 * 默认优先顺序：
 *
 * 1. 对命中节点直接执行点击。
 * 2. 对符合安全约束的最近可点击祖先执行点击。
 * 3. 在有效边界内执行手势轻触。
 */
enum class SkipActionType {

    /**
     * 命中节点自身的语义点击。
     */
    NODE_CLICK,

    /**
     * 符合面积、层级等安全约束的祖先节点点击。
     */
    ANCESTOR_CLICK,

    /**
     * 在有效目标边界中的坐标轻触。
     */
    GESTURE_TAP
}

/**
 * 经过规则匹配及安全评估后的候选操作。
 *
 * node:
 * 原始命中的 UI 节点。
 *
 * clickTargetNodeId:
 * 当前动作实际使用的点击目标节点 ID。
 * 当动作类型为 ANCESTOR_CLICK 时，
 * 该 ID 可以不同于 node.nodeId。
 *
 * actionType:
 * 首选点击动作。
 *
 * matchedRuleId:
 * 命中的稳定规则 ID。
 *
 * matchedLabel:
 * 命中的简短标签，用于本地界面展示和调试。
 * 不应保存完整的无关窗口内容。
 *
 * score:
 * 候选评分，数值越高优先级越高。
 *
 * tapX、tapY:
 * 建议使用的屏幕绝对坐标，单位为物理像素。
 * 执行手势之前，仍需重新确认坐标有效性和目标窗口一致性。
 */
data class SkipCandidate(
    val node: UiNodeSnapshot,
    val clickTargetNodeId: Int,
    val actionType: SkipActionType,
    val matchedRuleId: String,
    val matchedLabel: String,
    val score: Int,
    val tapX: Int,
    val tapY: Int
)

/**
 * 单次窗口扫描产生的最终决策。
 *
 * 匹配引擎只返回决策，不直接执行 Android 平台操作。
 *
 * 调用方应使用穷尽式 when 表达式处理所有决策类型。
 */
sealed interface SkipDecision {

    /**
     * 找到符合规则及安全约束的候选目标。
     *
     * Hit 仅表示允许尝试执行，
     * 不表示对应点击动作已经成功。
     */
    data class Hit(
        val candidate: SkipCandidate
    ) : SkipDecision

    /**
     * 当前窗口未发现符合条件的候选目标。
     */
    data class NoMatch(
        val reason: String
    ) : SkipDecision

    /**
     * 当前扫描被安全守卫主动拦截。
     *
     * 例如应用未启用、目标不安全、敏感界面、
     * 冷却期内重复命中或不满足有效时间窗口等。
     */
    data class SkippedByGuard(
        val reason: String
    ) : SkipDecision
}

/**
 * 单次窗口扫描输入。
 *
 * packageName:
 * 当前目标应用包名。
 *
 * activityClassName:
 * 可确认的真实 Activity 类名。
 * 无法确认时为 null，不应使用普通布局控件类名替代。
 *
 * screenWidth、screenHeight:
 * 本次扫描采用的屏幕坐标系宽高，单位为物理像素。
 *
 * nowMs:
 * 单调时钟毫秒值。
 * Android 平台层建议使用 SystemClock.elapsedRealtime()。
 * 不得混用系统墙上时间进行窗口期或冷却计算。
 *
 * nodes:
 * 当前扫描生成的只读节点快照集合。
 *
 * inSplashWindow:
 * 当前是否处于目标应用的有效开屏识别时间窗口内。
 */
data class WindowScanInput(
    val packageName: String,
    val activityClassName: String?,
    val screenWidth: Int,
    val screenHeight: Int,
    val nowMs: Long,
    val nodes: List<UiNodeSnapshot>,
    val inSplashWindow: Boolean
)

data class PopupScanInput(
    val packageName: String,
    val activityClassName: String?,
    val screenWidth: Int,
    val screenHeight: Int,
    val nowMs: Long,
    val nodes: List<UiNodeSnapshot>,
    val mode: PopupExterminateMode,
    val isOverlayWindowPresent: Boolean = false
)

data class PopupExterminateHit(
    val candidate: SkipCandidate,
    val popupSignature: String,
    val matchChannel: String,
    val contextEvidence: String
)

sealed interface PopupExterminateDecision {
    data class Hit(val hit: PopupExterminateHit) : PopupExterminateDecision
    data class NoMatch(val reason: String) : PopupExterminateDecision
    data class BlockedBySafety(val reason: String) : PopupExterminateDecision
}
