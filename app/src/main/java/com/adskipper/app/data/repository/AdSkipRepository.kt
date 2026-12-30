package com.adskipper.app.data.repository

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import androidx.room.withTransaction
import com.adskipper.app.data.db.AdSkipDatabase
import com.adskipper.app.data.db.AppRuleEntity
import com.adskipper.app.data.db.SkipLogEntity
import com.adskipper.app.data.db.SkipRuleEntity
import com.adskipper.app.data.db.toEntity
import com.adskipper.app.data.prefs.UserPreferencesStore
import com.adskipper.app.data.prefs.UserPrefs
import com.adskipper.app.engine.AppSkipPolicy
import com.adskipper.app.engine.DefaultSkipRules
import com.adskipper.app.engine.PopupExterminateMode
import com.adskipper.app.engine.RuleType
import com.adskipper.app.engine.SavedSkipCoordinate
import com.adskipper.app.engine.SkipActionType
import com.adskipper.app.engine.SkipRuleSpec
import com.adskipper.app.engine.SplashShieldPolicy
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import java.util.Collections
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 提供给无障碍服务和匹配引擎的不可变运行时配置快照。
 *
 * 快照不持有数据库实体、Android 平台对象或可变集合。
 *
 * 服务处理高频无障碍事件时只需要读取 StateFlow.value，
 * 不需要执行数据库查询、DataStore 读取或阻塞等待。
 *
 * appPolicies 包含用户保存的应用策略，
 * 其中永久排除包及动态安全排除包不会进入运行时快照。
 *
 * activeRules 仅包含已启用、可正确解析的规则。
 * 保护短语规则同样包含在该集合中。
 */
data class RuntimeConfigSnapshot(
    val masterEnabled: Boolean = true,
    val showSkipToast: Boolean = true,
    val vibrateOnSkip: Boolean = false,
    val defaultSplashWindowMs: Long = 6500L,
    val globalSkipPopupAds: Boolean = false,
    val appPolicies: Map<String, AppSkipPolicy> = emptyMap(),
    val activeRules: List<SkipRuleSpec> = emptyList(),
    // 兼容保留字段：已移除开屏遮罩与坐标记忆能力，始终默认关闭。
    val zeroFlashShieldEnabled: Boolean = false,
    val shieldMaxDurationMs: Long = 1000L,
    val shieldPureSolidOnly: Boolean = true,
    val turboCoordinateMemory: Boolean = false,
    val savedCoordinates: Map<String, SavedSkipCoordinate> = emptyMap(),
    val popupExterminateMode: PopupExterminateMode = PopupExterminateMode.STANDARD
)

/**
 * 瞬跳统一业务仓库。
 *
 * 推荐在 Application 级依赖容器中仅创建一个实例，
 * 并传入生命周期覆盖整个应用进程的 CoroutineScope。
 *
 * 初始化时由应用入口调用 ensureSeedData，
 * 不应在每次无障碍事件到达时执行初始化。
 *
 * 所有数据库写入通过 Room 挂起接口执行。
 * 涉及多个表或读取后修改的业务操作使用 Room 事务，
 * 避免并发更新覆盖用户配置或累计统计。
 */
class AdSkipRepository(
    private val database: AdSkipDatabase,
    private val preferencesStore: UserPreferencesStore,
    private val installedAppsRepository: InstalledAppsRepository,
    private val applicationScope: CoroutineScope
) {

    /**
     * 便捷构造方法。
     *
     * 适用于应用入口直接使用 Context 和应用级协程作用域创建仓库。
     */
    constructor(
        context: Context,
        applicationScope: CoroutineScope
    ) : this(
        database = AdSkipDatabase.getInstance(
            context.applicationContext
        ),
        preferencesStore = UserPreferencesStore(
            context.applicationContext
        ),
        installedAppsRepository = InstalledAppsRepository(
            context.applicationContext
        ),
        applicationScope = applicationScope
    )

    private val appRuleDao = database.appRuleDao()

    private val skipRuleDao = database.skipRuleDao()

    private val skipLogDao = database.skipLogDao()

    /**
     * 全局用户偏好。
     */
    val prefsFlow: Flow<UserPrefs> =
        preferencesStore.prefsFlow

    /**
     * 全部应用配置及累计跳过统计。
     */
    val appRulesFlow: Flow<List<AppRuleEntity>> =
        appRuleDao.observeAll()
            .distinctUntilChanged()

    /**
     * 全部内置规则和用户自定义规则。
     *
     * UI 可以通过此 Flow 展示已关闭的规则。
     */
    val skipRulesFlow: Flow<List<SkipRuleEntity>> =
        skipRuleDao.observeAll()
            .distinctUntilChanged()

    /**
     * 最近 100 条成功跳过记录。
     */
    val recentLogsFlow: Flow<List<SkipLogEntity>> =
        skipLogDao.observeRecent(
            limit = RECENT_LOG_LIMIT
        )
            .distinctUntilChanged()

    /**
     * 今日跳过次数。
     *
     * 使用本地时区的自然日起点。
     * 跨越午夜时自动切换查询条件，
     * 不依赖数据库恰好发生新的写入。
     *
     * 定期重新计算起点，以处理系统时间和时区变化。
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val todaySkipCountFlow: Flow<Int> =
        localDayStartFlow()
            .flatMapLatest { startOfDayMs ->
                skipLogDao.observeCountSince(startOfDayMs)
            }
            .distinctUntilChanged()

    /**
     * 当前数据库中保留的日志总数。
     *
     * 该值遵循 SkipLogDao.observeTotalCount 的语义，
     * 清理历史日志后会相应减少。
     *
     * 每个应用的累计跳过次数独立保存在 app_rules 中，
     * 不受历史日志清理影响。
     */
    val totalSkipCountFlow: Flow<Int> =
        skipLogDao.observeTotalCount()
            .distinctUntilChanged()

    /**
     * 仅提取影响匹配行为的应用策略。
     *
     * 跳过次数或最后跳过时间变化时，
     * 不会将相同应用策略重复发送给运行时配置组合器。
     */
    private val appPoliciesFlow: Flow<Map<String, AppSkipPolicy>> =
        appRulesFlow
            .map { entities ->
                buildAppPolicies(entities)
            }
            .distinctUntilChanged()
            .flowOn(Dispatchers.Default)

    /**
     * 仅提取已保存且有效的开屏跳过坐标记忆。
     */
    private val savedCoordinatesFlow: Flow<Map<String, SavedSkipCoordinate>> =
        appRulesFlow
            .map { entities ->
                buildSavedCoordinates(entities)
            }
            .distinctUntilChanged()
            .flowOn(Dispatchers.Default)

    /**
     * 仅提取可以参与匹配的启用规则。
     */
    private val activeRulesFlow: Flow<List<SkipRuleSpec>> =
        skipRulesFlow
            .map { entities ->
                buildActiveRules(entities)
            }
            .distinctUntilChanged()
            .flowOn(Dispatchers.Default)

    /**
     * 运行时动态安全排除范围。
     *
     * 定期刷新桌面和输入法信息，避免应用长期运行时继续使用
     * 已经过期的动态排除集合。
     *
     * 查询失败时发送 null，运行时快照将进入安全关闭状态，
     * 待后续查询成功后自动恢复。
     *
     * 此查询不扫描全部已安装应用。
     */
    private val excludedPackagesFlow: Flow<Set<String>?> =
        flow<Set<String>?> {
            while (true) {
                val excludedPackages = try {
                    installedAppsRepository.getExcludedPackages()
                } catch (exception: CancellationException) {
                    throw exception
                } catch (_: SecurityException) {
                    null
                } catch (_: IllegalStateException) {
                    null
                }

                emit(excludedPackages)

                delay(
                    if (excludedPackages == null) {
                        EXCLUSION_RETRY_INTERVAL_MS
                    } else {
                        EXCLUSION_REFRESH_INTERVAL_MS
                    }
                )
            }
        }
            .distinctUntilChanged()
            .flowOn(Dispatchers.IO)

    /**
     * 运行时配置的持续组合流。
     *
     * 数据库、用户偏好或者动态排除范围变化时，
     * 自动生成新的完整不可变快照。
     */
    private val runtimeConfigFlow: Flow<RuntimeConfigSnapshot> =
        combine(
            prefsFlow,
            appPoliciesFlow,
            savedCoordinatesFlow,
            activeRulesFlow,
            excludedPackagesFlow
        ) { prefs, appPolicies, savedCoordinates, activeRules, excludedPackages ->
            if (excludedPackages == null) {
                disabledRuntimeSnapshot()
            } else {
                buildRuntimeSnapshot(
                    prefs = prefs,
                    appPolicies = appPolicies,
                    savedCoordinates = savedCoordinates,
                    activeRules = activeRules,
                    excludedPackages = excludedPackages
                )
            }
        }
            .distinctUntilChanged()
            .retryWhen { cause, attempt ->
                if (cause is CancellationException) {
                    throw cause
                }

                if (
                    cause is IOException ||
                    cause is android.database.sqlite.SQLiteException ||
                    cause is SecurityException ||
                    cause is IllegalStateException
                ) {
                    emit(disabledRuntimeSnapshot())

                    val exponent = attempt
                        .coerceIn(0L, 5L)
                        .toInt()

                    delay(
                        (500L shl exponent)
                            .coerceAtMost(15_000L)
                    )

                    true
                } else {
                    false
                }
            }
            .catch { cause ->
                if (cause is CancellationException) {
                    throw cause
                }

                emit(disabledRuntimeSnapshot())
            }
            .flowOn(Dispatchers.Default)

    /**
     * 无障碍服务和 UI 共用的运行时配置 StateFlow。
     *
     * 使用 Eagerly 主动收集，避免依赖界面订阅才能更新。
     *
     * 初始状态采用安全关闭策略：
     * 在 Room、DataStore 和动态排除范围首次全部加载完毕之前，
     * 不允许执行任何自动操作。
     */
    val runtimeSnapshotFlow: StateFlow<RuntimeConfigSnapshot> =
        runtimeConfigFlow.stateIn(
            scope = applicationScope,
            started = SharingStarted.Eagerly,
            initialValue = disabledRuntimeSnapshot()
        )

    /**
     * 高频读取入口。
     *
     * 直接读取 StateFlow.value，不触发挂起、
     * 数据库查询、文件访问或 PackageManager 查询。
     */
    val runtimeSnapshot: RuntimeConfigSnapshot
        get() = runtimeSnapshotFlow.value

    /**
     * 幂等初始化内置规则和首次推荐应用。
     *
     * 初始化顺序：
     *
     * 1. 使用稳定规则 ID 增量补齐内置规则。
     * 2. 检查首次推荐应用初始化标记。
     * 3. 查询实际安装且未被安全排除的应用。
     * 4. 使用 INSERT IGNORE 写入推荐应用。
     * 5. 数据库事务成功提交后再更新 DataStore 标记。
     *
     * 若进程在数据库提交后、偏好标记更新前终止，
     * 下次执行仍然通过 INSERT IGNORE 保留已有配置。
     *
     * 即使多个调用方并发发起初始化，
     * 也不会覆盖用户已经修改的规则或应用策略。
     */
    suspend fun ensureSeedData() {
        seedMutex.withLock {
            val builtInRules = DefaultSkipRules.builtInRules
                .map { rule ->
                    rule.toEntity()
                }

            if (builtInRules.isNotEmpty()) {
                database.withTransaction {
                    skipRuleDao.insertIgnoreAll(
                        entities = builtInRules
                    )
                }
            }

            val prefs = preferencesStore.getCurrentPrefs()

            if (prefs.seededInitialApps) {
                return@withLock
            }

            val installedApps =
                installedAppsRepository.loadInstalledApps(
                    forceRefresh = true
                )

            val nowMs = System.currentTimeMillis()

            val recommendedEntities = installedApps
                .asSequence()
                .filter { app ->
                    DefaultSkipRules.recommendedAdApps.containsKey(
                        app.packageName
                    )
                }
                .filterNot { app ->
                    DefaultSkipRules.isAlwaysExcludedPackage(
                        app.packageName
                    )
                }
                .distinctBy { app ->
                    app.packageName
                }
                .map { app ->
                    createDefaultAppRule(
                        packageName = app.packageName,
                        enabled = true,
                        prefs = prefs,
                        nowMs = nowMs
                    )
                }
                .toList()

            database.withTransaction {
                if (recommendedEntities.isNotEmpty()) {
                    appRuleDao.insertIgnoreAll(
                        entities = recommendedEntities
                    )
                }
            }

            preferencesStore.setSeededInitialApps(true)
        }
    }

    /**
     * 修改单个应用的启用状态。
     *
     * 已存在的应用保留独立时间窗口、弹窗策略、
     * 自定义关键词、资源 ID 和历史统计。
     *
     * 不存在的应用使用当前偏好中的默认开屏窗口创建配置。
     */
    suspend fun setAppEnabled(
        packageName: String,
        enabled: Boolean
    ) {
        val normalizedPackageName = normalizePackageName(
            packageName
        )

        if (enabled) {
            requireAllowedPackage(
                normalizedPackageName
            )
        }

        val prefs = preferencesStore.getCurrentPrefs()

        database.withTransaction {
            val existing = appRuleDao.getByPackage(
                normalizedPackageName
            )

            if (existing != null && existing.enabled == enabled) {
                return@withTransaction
            }

            val nowMs = System.currentTimeMillis()

            val updated = existing?.copy(
                enabled = enabled,
                updatedAt = nowMs
            ) ?: createDefaultAppRule(
                packageName = normalizedPackageName,
                enabled = enabled,
                prefs = prefs,
                nowMs = nowMs
            )

            appRuleDao.upsert(updated)
        }
    }

    /**
     * 更新单个应用的完整跳过策略。
     *
     * 用户输入列表统一清理空白、空项和重复项，
     * 并以换行符作为数据库中的标准分隔符。
     *
     * 读取及写回位于同一个数据库事务，
     * 防止与成功跳过记录的计数更新相互覆盖。
     */
    suspend fun updateAppPolicy(
        packageName: String,
        enabled: Boolean,
        splashWindowMs: Long,
        skipPopupAds: Boolean,
        customKeywords: List<String>,
        customViewIds: List<String>
    ) {
        val normalizedPackageName = normalizePackageName(
            packageName
        )

        require(splashWindowMs >= 0L) {
            "开屏识别时间不能为负数"
        }

        if (enabled) {
            requireAllowedPackage(
                normalizedPackageName
            )
        }

        val storedKeywords = serializeValues(customKeywords)
        val storedViewIds = serializeValues(customViewIds)

        database.withTransaction {
            val existing = appRuleDao.getByPackage(
                normalizedPackageName
            )

            val nowMs = System.currentTimeMillis()

            val updated = existing?.copy(
                enabled = enabled,
                splashWindowMs = splashWindowMs,
                skipPopupAds = skipPopupAds,
                popupExterminateEnabled = skipPopupAds,
                customKeywords = storedKeywords,
                customViewIds = storedViewIds,
                updatedAt = nowMs
            ) ?: AppRuleEntity(
                packageName = normalizedPackageName,
                enabled = enabled,
                splashWindowMs = splashWindowMs,
                skipPopupAds = skipPopupAds,
                popupExterminateEnabled = skipPopupAds,
                customKeywords = storedKeywords,
                customViewIds = storedViewIds,
                updatedAt = nowMs
            )

            appRuleDao.upsert(updated)
        }
    }

    /**
     * 批量修改应用启用状态。
     *
     * 自动忽略空包名和重复包名。
     * 批量启用时过滤永久排除包、自身、桌面和输入法。
     * 批量关闭时允许关闭数据库中遗留的受保护应用配置。
     */
    suspend fun batchSetEnabled(
        packageNames: List<String>,
        enabled: Boolean
    ) {
        val normalizedPackages = packageNames
            .asSequence()
            .map { packageName ->
                packageName.trim()
            }
            .filter { packageName ->
                packageName.isNotEmpty()
            }
            .distinct()
            .toList()

        if (normalizedPackages.isEmpty()) {
            return
        }

        val excludedPackages = if (enabled) {
            installedAppsRepository.getExcludedPackages()
        } else {
            emptySet()
        }

        val targetPackages = normalizedPackages.filter { packageName ->
            !enabled || isAllowedPackage(
                packageName = packageName,
                excludedPackages = excludedPackages
            )
        }

        if (targetPackages.isEmpty()) {
            return
        }

        val prefs = preferencesStore.getCurrentPrefs()

        database.withTransaction {
            val existingRules = appRuleDao.getAllOnce()
                .associateBy { entity ->
                    entity.packageName
                }

            val nowMs = System.currentTimeMillis()

            val updatedRules = targetPackages.mapNotNull { packageName ->
                val existing = existingRules[packageName]

                when {
                    existing == null -> {
                        createDefaultAppRule(
                            packageName = packageName,
                            enabled = enabled,
                            prefs = prefs,
                            nowMs = nowMs
                        )
                    }

                    existing.enabled == enabled -> {
                        null
                    }

                    else -> {
                        existing.copy(
                            enabled = enabled,
                            updatedAt = nowMs
                        )
                    }
                }
            }

            if (updatedRules.isNotEmpty()) {
                appRuleDao.upsertAll(updatedRules)
            }
        }
    }

    /**
     * 执行用户主动发起的“仅启用推荐应用”操作。
     *
     * 与首次初始化不同，此方法属于用户明确发起的批量修改：
     *
     * - 启用传入列表中符合推荐规则且允许配置的应用。
     * - 关闭数据库中其他已启用应用。
     * - 保留所有应用的独立策略及历史统计。
     *
     * 以 DefaultSkipRules 的推荐包名集合为准，
     * 不直接信任调用方传入的推荐标记。
     */
    suspend fun enableOnlyRecommendedApps(
        installedApps: List<InstalledAppInfo>
    ) {
        val excludedPackages =
            installedAppsRepository.getExcludedPackages()

        val recommendedPackages = installedApps
            .asSequence()
            .map { app ->
                app.packageName.trim()
            }
            .filter { packageName ->
                packageName.isNotEmpty()
            }
            .filter { packageName ->
                DefaultSkipRules.recommendedAdApps.containsKey(
                    packageName
                )
            }
            .filter { packageName ->
                isAllowedPackage(
                    packageName = packageName,
                    excludedPackages = excludedPackages
                )
            }
            .toSet()

        val prefs = preferencesStore.getCurrentPrefs()

        database.withTransaction {
            val existingRules = appRuleDao.getAllOnce()
                .associateBy { entity ->
                    entity.packageName
                }

            val allPackages = LinkedHashSet<String>().apply {
                addAll(existingRules.keys)
                addAll(recommendedPackages)
            }

            val nowMs = System.currentTimeMillis()

            val updatedRules = allPackages.mapNotNull { packageName ->
                val shouldEnable =
                    packageName in recommendedPackages

                val existing = existingRules[packageName]

                when {
                    existing == null && shouldEnable -> {
                        createDefaultAppRule(
                            packageName = packageName,
                            enabled = true,
                            prefs = prefs,
                            nowMs = nowMs
                        )
                    }

                    existing != null &&
                        existing.enabled != shouldEnable -> {
                        existing.copy(
                            enabled = shouldEnable,
                            updatedAt = nowMs
                        )
                    }

                    else -> {
                        null
                    }
                }
            }

            if (updatedRules.isNotEmpty()) {
                appRuleDao.upsertAll(updatedRules)
            }
        }
    }

    /**
     * 修改指定规则的启用状态。
     *
     * 内置规则可以关闭，但不会被删除。
     */
    suspend fun toggleRule(
        ruleId: String,
        enabled: Boolean
    ) {
        val normalizedRuleId = ruleId.trim()

        require(normalizedRuleId.isNotEmpty()) {
            "规则标识不能为空"
        }

        skipRuleDao.setEnabled(
            id = normalizedRuleId,
            enabled = enabled,
            nowMs = System.currentTimeMillis()
        )
    }

    /**
     * 新增用户自定义规则。
     *
     * 自定义规则使用独立 ID 前缀和 UUID，
     * 避免与稳定的内置规则 ID 发生冲突。
     *
     * packageScope 为 null 表示全局规则。
     * 空白字符串不能隐式扩大为全局规则。
     */
    suspend fun addCustomRule(
        type: RuleType,
        pattern: String,
        packageScope: String?,
        description: String
    ) {
        val normalizedPattern = pattern.trim()

        require(normalizedPattern.isNotEmpty()) {
            "规则内容不能为空"
        }

        val normalizedPackageScope = packageScope?.trim()

        if (normalizedPackageScope != null) {
            require(normalizedPackageScope.isNotEmpty()) {
                "应用包名不能为空"
            }

            if (type != RuleType.BLOCKLIST_PHRASE) {
                requireAllowedPackage(
                    normalizedPackageScope
                )
            }
        }

        val customRule = SkipRuleEntity(
            id = "custom_${UUID.randomUUID()}",
            type = type.name,
            pattern = normalizedPattern,
            packageScope = normalizedPackageScope,
            enabled = true,
            priority = DEFAULT_CUSTOM_RULE_PRIORITY,
            description = description.trim(),
            isBuiltIn = false,
            updatedAt = System.currentTimeMillis()
        )

        skipRuleDao.upsert(customRule)
    }

    /**
     * 删除用户自定义规则。
     *
     * DAO 层通过 isBuiltIn = 0 再次保证内置规则不可删除。
     */
    suspend fun deleteCustomRule(
        ruleId: String
    ) {
        val normalizedRuleId = ruleId.trim()

        require(normalizedRuleId.isNotEmpty()) {
            "规则标识不能为空"
        }

        skipRuleDao.deleteCustomById(
            id = normalizedRuleId
        )
    }

    /**
     * 记录一次已经执行成功的跳过事件。
     *
     * 调用方只能在实际点击成功或手势成功完成后调用，
     * 不应在匹配引擎仅返回候选目标时提前累计次数。
     *
     * 应用名称查询在数据库事务外完成，
     * 避免 PackageManager 查询长时间占用数据库写事务。
     *
     * 同一个事务内完成：
     *
     * 1. 确认应用统计行存在。
     * 2. 原子递增累计跳过次数。
     * 3. 插入对应事件日志。
     *
     * 任意数据库操作失败时整个事务回滚。
     */
    suspend fun recordSkipEvent(
        packageName: String,
        matchedRuleId: String,
        matchedLabel: String,
        actionType: SkipActionType,
        activityClassName: String?
    ) {
        val normalizedPackageName = normalizePackageName(
            packageName
        )

        val normalizedRuleId = matchedRuleId.trim()

        require(normalizedRuleId.isNotEmpty()) {
            "命中规则标识不能为空"
        }

        val nowMs = System.currentTimeMillis()

        val appName = installedAppsRepository.getAppName(
            normalizedPackageName
        ).ifBlank {
            normalizedPackageName
        }

        val normalizedLabel = matchedLabel
            .replace('\n', ' ')
            .replace('\r', ' ')
            .trim()
            .take(MAX_MATCHED_LABEL_LENGTH)

        val normalizedActivityClassName = activityClassName
            ?.trim()
            ?.takeIf { className ->
                className.isNotEmpty()
            }

        val log = SkipLogEntity(
            packageName = normalizedPackageName,
            appName = appName,
            matchedRuleId = normalizedRuleId,
            matchedLabel = normalizedLabel,
            actionType = actionType.name,
            activityClassName = normalizedActivityClassName,
            timestamp = nowMs
        )

        database.withTransaction {
            val existing = appRuleDao.getByPackage(
                normalizedPackageName
            )

            if (existing == null) {
                val fallbackEntity = AppRuleEntity(
                    packageName = normalizedPackageName,
                    enabled = false,
                    splashWindowMs = runtimeSnapshot
                        .defaultSplashWindowMs,
                    skipPopupAds = false,
                    updatedAt = nowMs
                )

                appRuleDao.insertIgnoreAll(
                    entities = listOf(fallbackEntity)
                )
            }

            appRuleDao.incrementSkipCount(
                packageName = normalizedPackageName,
                nowMs = nowMs
            )

            skipLogDao.insert(log)
        }
    }

    /**
     * 清理早于指定保留天数的日志。
     *
     * 只删除 skip_logs 数据，
     * 保留 app_rules 中的累计跳过次数及最后跳过时间。
     *
     * retentionDays 为 0 时删除当前时间之前的日志。
     */
    suspend fun pruneOldLogs(
        retentionDays: Long = 30L
    ) {
        require(retentionDays >= 0L) {
            "日志保留天数不能为负数"
        }

        val nowMs = System.currentTimeMillis()

        val retentionMs = TimeUnit.DAYS.toMillis(
            retentionDays
        )

        val cutoffMs = if (retentionMs >= nowMs) {
            0L
        } else {
            nowMs - retentionMs
        }

        skipLogDao.deleteOlderThan(
            cutoffMs = cutoffMs
        )
    }

    /**
     * 读取单个应用的持久化配置。
     *
     * 供应用详情页等低频业务场景使用。
     */
    suspend fun getAppRule(
        packageName: String
    ): AppRuleEntity? {
        return appRuleDao.getByPackage(
            normalizePackageName(packageName)
        )
    }

    /**
     * 获取当前完整用户偏好。
     */
    suspend fun getCurrentPrefs(): UserPrefs {
        return preferencesStore.getCurrentPrefs()
    }

    /**
     * 更新自动跳过总开关。
     */
    suspend fun setMasterEnabled(
        enabled: Boolean
    ) {
        preferencesStore.setMasterEnabled(enabled)
    }

    /**
     * 更新跳过成功提示开关。
     */
    suspend fun setShowSkipToast(
        enabled: Boolean
    ) {
        preferencesStore.setShowSkipToast(enabled)
    }

    /**
     * 更新跳过成功轻震开关。
     */
    suspend fun setVibrateOnSkip(
        enabled: Boolean
    ) {
        preferencesStore.setVibrateOnSkip(enabled)
    }

    /**
     * 更新新应用使用的默认开屏识别时间。
     */
    suspend fun setDefaultSplashWindowMs(
        value: Long
    ) {
        preferencesStore.setDefaultSplashWindowMs(value)
    }

    /**
     * 更新全局弹窗广告跳过开关。
     */
    suspend fun setGlobalSkipPopupAds(
        enabled: Boolean
    ) {
        preferencesStore.setGlobalSkipPopupAds(enabled)
    }

    /**
     * 更新系统应用显示开关。
     */
    suspend fun setShowSystemApps(
        enabled: Boolean
    ) {
        preferencesStore.setShowSystemApps(enabled)
    }

    /**
     * 更新零闪遮罩总开关。
     */
    suspend fun setZeroFlashShieldEnabled(
        enabled: Boolean
    ) {
        preferencesStore.setZeroFlashShieldEnabled(enabled)
    }

    /**
     * 更新零闪遮罩最大持续时间。
     */
    suspend fun setShieldMaxDurationMs(
        value: Long
    ) {
        preferencesStore.setShieldMaxDurationMs(value)
    }

    suspend fun setShieldPureSolidOnly(
        pureSolidOnly: Boolean
    ) {
        preferencesStore.setShieldPureSolidOnly(pureSolidOnly)
    }

    /**
     * 更新坐标记忆极速预击开关。
     */
    suspend fun setTurboCoordinateMemory(
        enabled: Boolean
    ) {
        preferencesStore.setTurboCoordinateMemory(enabled)
    }

    /**
     * 更新应用内弹窗广告消杀模式。
     */
    suspend fun setPopupExterminateMode(
        mode: PopupExterminateMode
    ) {
        preferencesStore.setPopupExterminateMode(mode)
    }

    /**
     * 记录应用开屏跳过坐标记忆。
     */
    suspend fun recordSkipCoordinate(
        packageName: String,
        x: Int,
        y: Int,
        screenW: Int,
        screenH: Int,
        activityClassName: String?
    ) {
        val normalizedPackageName = normalizePackageName(packageName)

        if (
            screenW <= 0 ||
            screenH <= 0 ||
            x !in 1 until screenW ||
            y !in 1 until screenH
        ) {
            return
        }

        val activityShortName = SplashShieldPolicy.extractActivityShortName(
            activityClassName
        )

        val nowMs = System.currentTimeMillis()

        database.withTransaction {
            val existing = appRuleDao.getByPackage(
                normalizedPackageName
            )

            if (existing == null) {
                val fallbackEntity = AppRuleEntity(
                    packageName = normalizedPackageName,
                    enabled = false,
                    splashWindowMs = runtimeSnapshot.defaultSplashWindowMs,
                    skipPopupAds = false,
                    updatedAt = nowMs
                )

                appRuleDao.insertIgnoreAll(
                    entities = listOf(fallbackEntity)
                )
            }

            appRuleDao.updateLastSkipCoordinate(
                packageName = normalizedPackageName,
                x = x,
                y = y,
                screenW = screenW,
                screenH = screenH,
                activityShortName = activityShortName,
                nowMs = nowMs
            )
        }
    }

    /**
     * 加载允许配置的本机已安装应用。
     */
    suspend fun loadInstalledApps(
        forceRefresh: Boolean = false
    ): List<InstalledAppInfo> {
        return installedAppsRepository.loadInstalledApps(
            forceRefresh = forceRefresh
        )
    }

    /**
     * 按包名获取应用名称。
     */
    suspend fun getAppName(
        packageName: String
    ): String {
        return installedAppsRepository.getAppName(
            packageName
        )
    }

    /**
     * 按需加载应用图标。
     */
    suspend fun loadAppIcon(
        packageName: String
    ): android.graphics.drawable.Drawable? {
        return installedAppsRepository.loadAppIcon(
            packageName
        )
    }

    /**
     * 将应用配置实体转换为运行时只读策略集合。
     *
     * 使用独立的新集合并包裹不可修改视图，
     * 不共享数据库查询返回的底层集合。
     */
    private fun buildAppPolicies(
        entities: List<AppRuleEntity>
    ): Map<String, AppSkipPolicy> {
        if (entities.isEmpty()) {
            return emptyMap()
        }

        val policies = LinkedHashMap<String, AppSkipPolicy>(
            entities.size
        )

        for (entity in entities) {
            val packageName = entity.packageName

            if (
                packageName.isBlank() ||
                DefaultSkipRules.isAlwaysExcludedPackage(packageName)
            ) {
                continue
            }

            policies[packageName] = entity.toPolicy()
        }

        return Collections.unmodifiableMap(policies)
    }

    /**
     * 提取有效坐标记忆并过滤永久排除包。
     */
    private fun buildSavedCoordinates(
        entities: List<AppRuleEntity>
    ): Map<String, SavedSkipCoordinate> {
        if (entities.isEmpty()) {
            return emptyMap()
        }

        val coordinates = LinkedHashMap<String, SavedSkipCoordinate>(
            entities.size
        )

        for (entity in entities) {
            val packageName = entity.packageName

            if (
                packageName.isBlank() ||
                DefaultSkipRules.isAlwaysExcludedPackage(packageName)
            ) {
                continue
            }

            val saved = entity.toSavedCoordinate() ?: continue
            coordinates[packageName] = saved
        }

        return Collections.unmodifiableMap(coordinates)
    }

    /**
     * 转换已启用的有效规则。
     *
     * 排序遵循优先级降序、稳定规则 ID 升序。
     * 不向运行时传递无法解析或已关闭的规则。
     */
    private fun buildActiveRules(
        entities: List<SkipRuleEntity>
    ): List<SkipRuleSpec> {
        if (entities.isEmpty()) {
            return emptyList()
        }

        val activeRules = entities
            .asSequence()
            .filter { entity ->
                entity.enabled
            }
            .mapNotNull { entity ->
                entity.toSpec()
            }
            .sortedWith(
                compareByDescending<SkipRuleSpec> { rule ->
                    rule.priority
                }.thenBy { rule ->
                    rule.id
                }
            )
            .toList()

        return Collections.unmodifiableList(activeRules)
    }

    /**
     * 将不同持久化来源组合为完整运行时快照。
     *
     * 动态受保护应用不会进入 appPolicies。
     * 不改变数据库中原有的应用策略，避免破坏用户设置。
     */
    private fun buildRuntimeSnapshot(
        prefs: UserPrefs,
        appPolicies: Map<String, AppSkipPolicy>,
        savedCoordinates: Map<String, SavedSkipCoordinate>,
        activeRules: List<SkipRuleSpec>,
        excludedPackages: Set<String>
    ): RuntimeConfigSnapshot {
        val safePolicies = LinkedHashMap<String, AppSkipPolicy>(
            appPolicies.size
        )

        for ((packageName, policy) in appPolicies) {
            if (
                isAllowedPackage(
                    packageName = packageName,
                    excludedPackages = excludedPackages
                )
            ) {
                safePolicies[packageName] = policy
            }
        }

        val safeCoordinates = LinkedHashMap<String, SavedSkipCoordinate>(
            savedCoordinates.size
        )

        for ((packageName, coordinate) in savedCoordinates) {
            if (
                isAllowedPackage(
                    packageName = packageName,
                    excludedPackages = excludedPackages
                )
            ) {
                safeCoordinates[packageName] = coordinate
            }
        }

        return RuntimeConfigSnapshot(
            masterEnabled = prefs.masterEnabled,
            showSkipToast = prefs.showSkipToast,
            vibrateOnSkip = prefs.vibrateOnSkip,
            defaultSplashWindowMs = prefs.defaultSplashWindowMs,
            globalSkipPopupAds = prefs.globalSkipPopupAds,
            appPolicies = Collections.unmodifiableMap(
                safePolicies
            ),
            activeRules = activeRules,
            // 已移除开屏遮罩与坐标记忆能力，运行时快照始终强制关闭。
            zeroFlashShieldEnabled = false,
            shieldMaxDurationMs = prefs.shieldMaxDurationMs,
            shieldPureSolidOnly = prefs.shieldPureSolidOnly,
            turboCoordinateMemory = false,
            savedCoordinates = Collections.unmodifiableMap(
                safeCoordinates
            ),
            popupExterminateMode = prefs.popupExterminateMode
        )
    }

    /**
     * 初始化未完成或配置读取失败时使用的安全快照。
     */
    private fun disabledRuntimeSnapshot(): RuntimeConfigSnapshot {
        return RuntimeConfigSnapshot(
            masterEnabled = false,
            showSkipToast = false,
            vibrateOnSkip = false,
            globalSkipPopupAds = false,
            appPolicies = emptyMap(),
            activeRules = emptyList(),
            zeroFlashShieldEnabled = false,
            turboCoordinateMemory = false,
            savedCoordinates = emptyMap(),
            popupExterminateMode = PopupExterminateMode.OFF
        )
    }

    /**
     * 创建新应用的默认配置。
     *
     * 应用级弹窗跳过始终默认关闭，
     * 不因为全局设置开启而自动修改独立应用策略。
     */
    private fun createDefaultAppRule(
        packageName: String,
        enabled: Boolean,
        prefs: UserPrefs,
        nowMs: Long
    ): AppRuleEntity {
        return AppRuleEntity(
            packageName = packageName,
            enabled = enabled,
            splashWindowMs = prefs.defaultSplashWindowMs,
            skipPopupAds = false,
            popupExterminateEnabled = true,
            customKeywords = "",
            customViewIds = "",
            skipCount = 0,
            lastSkippedAt = 0L,
            updatedAt = nowMs
        )
    }

    /**
     * 验证目标应用是否允许启用自动跳过。
     */
    private suspend fun requireAllowedPackage(
        packageName: String
    ) {
        val excludedPackages =
            installedAppsRepository.getExcludedPackages()

        require(
            isAllowedPackage(
                packageName = packageName,
                excludedPackages = excludedPackages
            )
        ) {
            "该应用属于安全保护范围，不能启用自动跳过"
        }
    }

    /**
     * 统一判断永久排除规则及当前动态排除范围。
     */
    private fun isAllowedPackage(
        packageName: String,
        excludedPackages: Set<String>
    ): Boolean {
        return packageName.isNotBlank() &&
            packageName !in excludedPackages &&
            !DefaultSkipRules.isAlwaysExcludedPackage(packageName)
    }

    /**
     * 统一清理并验证应用包名。
     */
    private fun normalizePackageName(
        packageName: String
    ): String {
        val normalized = packageName.trim()

        require(normalized.isNotEmpty()) {
            "应用包名不能为空"
        }

        return normalized
    }

    /**
     * 将用户输入的多值列表标准化为换行分隔的文本。
     *
     * 与 AppRuleEntity 的解析规则保持一致。
     */
    private fun serializeValues(
        values: List<String>
    ): String {
        return values
            .asSequence()
            .flatMap { value ->
                value.split(
                    '\n',
                    '\r',
                    ',',
                    '，'
                ).asSequence()
            }
            .map { value ->
                value.trim()
            }
            .filter { value ->
                value.isNotEmpty()
            }
            .distinct()
            .joinToString(separator = "\n")
    }

    /**
     * 持续计算当前本地自然日的起始时间戳。
     *
     * 使用 java.time 获取本地自然日边界，
     * 正确处理不同时区及夏令时造成的自然日长度变化。
     *
     * 至少每分钟重新检查一次系统时间，
     * 临近午夜时直接等待至下一个自然日边界。
     */
    private fun localDayStartFlow(): Flow<Long> {
        return flow {
            while (true) {
                val nowMs = System.currentTimeMillis()
                val zoneId = ZoneId.systemDefault()

                val localDate = Instant.ofEpochMilli(nowMs)
                    .atZone(zoneId)
                    .toLocalDate()

                val startOfDayMs = localDate
                    .atStartOfDay(zoneId)
                    .toInstant()
                    .toEpochMilli()

                val nextDayStartMs = localDate
                    .plusDays(1L)
                    .atStartOfDay(zoneId)
                    .toInstant()
                    .toEpochMilli()

                emit(startOfDayMs)

                val waitMs = (nextDayStartMs - nowMs)
                    .coerceIn(
                        1L,
                        DAY_BOUNDARY_CHECK_INTERVAL_MS
                    )

                delay(waitMs)
            }
        }
            .distinctUntilChanged()
            .flowOn(Dispatchers.Default)
    }

    companion object {

        /**
         * 进程内共享初始化互斥锁。
         *
         * 即使应用入口与服务入口意外分别创建仓库，
         * 也不会同时执行首次推荐应用初始化过程。
         */
        private val seedMutex = Mutex()

        private const val RECENT_LOG_LIMIT = 100

        private const val DEFAULT_CUSTOM_RULE_PRIORITY = 100

        private const val MAX_MATCHED_LABEL_LENGTH = 80

        private const val DAY_BOUNDARY_CHECK_INTERVAL_MS = 60_000L

        private const val EXCLUSION_REFRESH_INTERVAL_MS = 30_000L

        private const val EXCLUSION_RETRY_INTERVAL_MS = 5_000L
    }
}
