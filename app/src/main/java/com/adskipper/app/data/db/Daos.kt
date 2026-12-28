package com.adskipper.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * 应用跳过策略及累计统计数据访问接口。
 *
 * 一次性数据库访问均使用 suspend 方法，
 * 持续观察使用 Room 提供的 Flow。
 */
@Dao
interface AppRuleDao {

    /**
     * 持续观察全部应用配置。
     *
     * 已启用应用优先，其余按照包名稳定排序。
     */
    @Query(
        """
        SELECT *
        FROM app_rules
        ORDER BY enabled DESC, packageName COLLATE NOCASE ASC
        """
    )
    fun observeAll(): Flow<List<AppRuleEntity>>

    /**
     * 一次性获取全部应用配置。
     */
    @Query(
        """
        SELECT *
        FROM app_rules
        ORDER BY enabled DESC, packageName COLLATE NOCASE ASC
        """
    )
    suspend fun getAllOnce(): List<AppRuleEntity>

    /**
     * 根据包名获取应用配置。
     */
    @Query(
        """
        SELECT *
        FROM app_rules
        WHERE packageName = :packageName
        LIMIT 1
        """
    )
    suspend fun getByPackage(
        packageName: String
    ): AppRuleEntity?

    /**
     * 新增或更新单个应用配置。
     */
    @Upsert
    suspend fun upsert(
        entity: AppRuleEntity
    )

    /**
     * 批量新增或更新应用配置。
     */
    @Upsert
    suspend fun upsertAll(
        entities: List<AppRuleEntity>
    )

    /**
     * 仅插入尚不存在的应用配置。
     *
     * 用于推荐应用初始化，不覆盖用户已有设置及历史统计。
     */
    @Insert(
        onConflict = OnConflictStrategy.IGNORE
    )
    suspend fun insertIgnoreAll(
        entities: List<AppRuleEntity>
    )

    /**
     * 原子递增累计跳过次数。
     *
     * 不使用读取后再写回的方式，避免并发事件造成计数丢失。
     * 达到 Int 最大值后保持饱和，避免读取时整数溢出。
     *
     * updatedAt 表示应用策略的修改时间，
     * 普通跳过事件只修改统计字段。
     */
    @Query(
        """
        UPDATE app_rules
        SET skipCount = CASE
                WHEN skipCount < 2147483647 THEN skipCount + 1
                ELSE 2147483647
            END,
            lastSkippedAt = CASE
                WHEN lastSkippedAt > :nowMs THEN lastSkippedAt
                ELSE :nowMs
            END
        WHERE packageName = :packageName
        """
    )
    suspend fun incrementSkipCount(
        packageName: String,
        nowMs: Long
    )

    /**
     * 记录应用开屏跳过按钮的成功点击坐标与屏幕上下文。
     */
    @Query("UPDATE app_rules SET lastSkipX = :x, lastSkipY = :y, lastSkipScreenW = :screenW, lastSkipScreenH = :screenH, lastSplashActivity = :activityShortName, updatedAt = :nowMs WHERE packageName = :packageName")
    suspend fun updateLastSkipCoordinate(
        packageName: String,
        x: Int,
        y: Int,
        screenW: Int,
        screenH: Int,
        activityShortName: String?,
        nowMs: Long
    )
}

/**
 * 内置规则与用户自定义规则数据访问接口。
 */
@Dao
interface SkipRuleDao {

    /**
     * 持续观察全部规则。
     *
     * 优先级越高越靠前，相同优先级按照规则 ID 稳定排序。
     */
    @Query(
        """
        SELECT *
        FROM skip_rules
        ORDER BY priority DESC, id ASC
        """
    )
    fun observeAll(): Flow<List<SkipRuleEntity>>

    /**
     * 一次性读取全部规则。
     */
    @Query(
        """
        SELECT *
        FROM skip_rules
        ORDER BY priority DESC, id ASC
        """
    )
    suspend fun getAllOnce(): List<SkipRuleEntity>

    /**
     * 仅插入数据库中尚不存在的规则。
     *
     * 内置规则使用稳定 ID 进行增量补齐。
     * 不覆盖已有规则的启用状态、优先级及其他用户修改。
     */
    @Insert(
        onConflict = OnConflictStrategy.IGNORE
    )
    suspend fun insertIgnoreAll(
        entities: List<SkipRuleEntity>
    )

    /**
     * 新增或更新规则。
     */
    @Upsert
    suspend fun upsert(
        entity: SkipRuleEntity
    )

    /**
     * 修改规则启用状态。
     */
    @Query(
        """
        UPDATE skip_rules
        SET enabled = :enabled,
            updatedAt = :nowMs
        WHERE id = :id
        """
    )
    suspend fun setEnabled(
        id: String,
        enabled: Boolean,
        nowMs: Long
    )

    /**
     * 只允许删除用户自定义规则。
     *
     * 即使调用方传入内置规则 ID，
     * SQL 层也不会删除对应的内置规则。
     */
    @Query(
        """
        DELETE FROM skip_rules
        WHERE id = :id
          AND isBuiltIn = 0
        """
    )
    suspend fun deleteCustomById(
        id: String
    )
}

/**
 * 跳过事件日志数据访问接口。
 */
@Dao
interface SkipLogDao {

    /**
     * 观察最近的跳过事件。
     *
     * 时间戳相同时使用自增 ID 保证稳定的倒序排列。
     * 非正数条数返回空列表，避免 SQLite 负数 LIMIT 取消限制。
     */
    @Query(
        """
        SELECT *
        FROM skip_logs
        ORDER BY timestamp DESC, id DESC
        LIMIT CASE
            WHEN :limit > 0 THEN :limit
            ELSE 0
        END
        """
    )
    fun observeRecent(
        limit: Int = 100
    ): Flow<List<SkipLogEntity>>

    /**
     * 观察指定时间点及之后的事件数量。
     */
    @Query(
        """
        SELECT COUNT(*)
        FROM skip_logs
        WHERE timestamp >= :sinceMs
        """
    )
    fun observeCountSince(
        sinceMs: Long
    ): Flow<Int>

    /**
     * 观察当前数据库中保留的日志总数。
     *
     * 清理历史日志后，该数值会相应减少。
     */
    @Query(
        """
        SELECT COUNT(*)
        FROM skip_logs
        """
    )
    fun observeTotalCount(): Flow<Int>

    /**
     * 插入一条成功跳过事件。
     *
     * 默认冲突策略为 ABORT，确保写入异常能够触发外层事务回滚。
     */
    @Insert(
        onConflict = OnConflictStrategy.ABORT
    )
    suspend fun insert(
        log: SkipLogEntity
    )

    /**
     * 删除指定时间点之前的历史日志。
     *
     * 不影响 app_rules 中保存的应用累计跳过次数。
     */
    @Query(
        """
        DELETE FROM skip_logs
        WHERE timestamp < :cutoffMs
        """
    )
    suspend fun deleteOlderThan(
        cutoffMs: Long
    )
}
