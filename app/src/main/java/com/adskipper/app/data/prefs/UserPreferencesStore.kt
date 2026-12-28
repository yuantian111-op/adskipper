package com.adskipper.app.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.adskipper.app.engine.PopupExterminateMode
import java.io.IOException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen

/**
 * 瞬跳全局用户偏好。
 *
 * 所有字段均具有明确的初始默认值。
 * 此类只包含不可变数据，不持有 Android 平台对象。
 */
data class UserPrefs(
    val masterEnabled: Boolean = true,
    val showSkipToast: Boolean = true,
    val vibrateOnSkip: Boolean = false,
    val defaultSplashWindowMs: Long = 6500L,
    val globalSkipPopupAds: Boolean = false,
    val showSystemApps: Boolean = false,
    val seededInitialApps: Boolean = false,
    val zeroFlashShieldEnabled: Boolean = true,
    val shieldMaxDurationMs: Long = 1000L,
    val shieldPureSolidOnly: Boolean = true,
    val turboCoordinateMemory: Boolean = false,
    val popupExterminateMode: PopupExterminateMode = PopupExterminateMode.STANDARD
)

/**
 * 同一个文件在应用进程中只能存在一个 DataStore 实例。
 *
 * 使用顶层 Context 属性委托统一管理实例，
 * 即使多个组件分别构造 UserPreferencesStore，
 * 也不会重复打开相同的偏好文件。
 *
 * 当 DataStore 检测到文件损坏时，使用空偏好替换损坏文件，
 * 后续通过 UserPrefs 默认值恢复正常运行。
 */
private val Context.adSkipperPreferencesDataStore: DataStore<Preferences>
    by preferencesDataStore(
        name = "ad_skipper_preferences",
        corruptionHandler = ReplaceFileCorruptionHandler {
            emptyPreferences()
        }
    )

/**
 * 用户偏好持久化仓库。
 *
 * 所有更新使用 DataStore.edit 原子完成，
 * 不通过读取完整偏好再整体写回的方式修改单个字段。
 */
class UserPreferencesStore(
    context: Context
) {

    private val dataStore: DataStore<Preferences> =
        context.applicationContext.adSkipperPreferencesDataStore

    private object Keys {

        val MASTER_ENABLED = booleanPreferencesKey(
            "master_enabled"
        )

        val SHOW_SKIP_TOAST = booleanPreferencesKey(
            "show_skip_toast"
        )

        val VIBRATE_ON_SKIP = booleanPreferencesKey(
            "vibrate_on_skip"
        )

        val DEFAULT_SPLASH_WINDOW_MS = longPreferencesKey(
            "default_splash_window_ms"
        )

        val GLOBAL_SKIP_POPUP_ADS = booleanPreferencesKey(
            "global_skip_popup_ads"
        )

        val SHOW_SYSTEM_APPS = booleanPreferencesKey(
            "show_system_apps"
        )

        val SEEDED_INITIAL_APPS = booleanPreferencesKey(
            "seeded_initial_apps"
        )

        val ZERO_FLASH_SHIELD_ENABLED = booleanPreferencesKey(
            "zero_flash_shield_enabled"
        )

        val SHIELD_MAX_DURATION_MS = longPreferencesKey(
            "shield_max_duration_ms"
        )

        val SHIELD_PURE_SOLID_ONLY = booleanPreferencesKey(
            "shield_pure_solid_only"
        )

        val TURBO_COORDINATE_MEMORY = booleanPreferencesKey(
            "turbo_coordinate_memory"
        )

        val POPUP_EXTERMINATE_MODE = stringPreferencesKey(
            "popup_exterminate_mode"
        )
    }

    /**
     * 持续观察用户偏好。
     *
     * 文件损坏由 ReplaceFileCorruptionHandler 处理。
     *
     * 临时 I/O 错误使用有上限的退避等待后重新订阅，
     * 不将读取失败伪装成用户开启了总开关，
     * 也不将读取失败误判为首次安装。
     *
     * 非 I/O 异常及协程取消继续向上传递。
     */
    val prefsFlow: Flow<UserPrefs> = dataStore.data
        .retryWhen { cause, attempt ->
            if (cause is IOException) {
                delay(retryDelayMs(attempt))
                true
            } else {
                false
            }
        }
        .map { preferences ->
            preferences.toUserPrefs()
        }
        .distinctUntilChanged()

    /**
     * 获取当前完整偏好。
     *
     * 适用于初始化和普通业务写入。
     * 服务高频事件应读取仓库的运行时快照，
     * 不应逐次调用此方法。
     */
    suspend fun getCurrentPrefs(): UserPrefs {
        return prefsFlow.first()
    }

    /**
     * 更新自动跳过总开关。
     */
    suspend fun setMasterEnabled(
        enabled: Boolean
    ) {
        dataStore.edit { preferences ->
            preferences[Keys.MASTER_ENABLED] = enabled
        }
    }

    /**
     * 更新跳过成功提示开关。
     */
    suspend fun setShowSkipToast(
        enabled: Boolean
    ) {
        dataStore.edit { preferences ->
            preferences[Keys.SHOW_SKIP_TOAST] = enabled
        }
    }

    /**
     * 更新跳过成功轻震反馈开关。
     */
    suspend fun setVibrateOnSkip(
        enabled: Boolean
    ) {
        dataStore.edit { preferences ->
            preferences[Keys.VIBRATE_ON_SKIP] = enabled
        }
    }

    /**
     * 更新新应用策略使用的默认开屏识别时间窗口。
     *
     * 不自动覆盖已有应用的独立时间窗口设置。
     */
    suspend fun setDefaultSplashWindowMs(
        value: Long
    ) {
        require(value >= 0L) {
            "默认开屏识别时间不能为负数"
        }

        dataStore.edit { preferences ->
            preferences[Keys.DEFAULT_SPLASH_WINDOW_MS] = value
        }
    }

    /**
     * 更新全局弹窗广告跳过开关。
     *
     * 应用独立弹窗策略仍由对应的 AppRuleEntity 保存。
     */
    suspend fun setGlobalSkipPopupAds(
        enabled: Boolean
    ) {
        dataStore.edit { preferences ->
            preferences[Keys.GLOBAL_SKIP_POPUP_ADS] = enabled
        }
    }

    /**
     * 更新应用列表是否显示系统应用。
     *
     * 此开关仅控制列表展示，不解除安全排除范围。
     */
    suspend fun setShowSystemApps(
        enabled: Boolean
    ) {
        dataStore.edit { preferences ->
            preferences[Keys.SHOW_SYSTEM_APPS] = enabled
        }
    }

    /**
     * 更新首次推荐应用初始化完成标记。
     *
     * 正常初始化流程应在推荐应用数据库事务完成之后写入 true。
     */
    suspend fun setSeededInitialApps(
        seeded: Boolean
    ) {
        dataStore.edit { preferences ->
            preferences[Keys.SEEDED_INITIAL_APPS] = seeded
        }
    }

    /**
     * 更新零闪遮罩总开关。
     */
    suspend fun setZeroFlashShieldEnabled(
        enabled: Boolean
    ) {
        dataStore.edit { preferences ->
            preferences[Keys.ZERO_FLASH_SHIELD_ENABLED] = enabled
        }
    }

    /**
     * 更新零闪遮罩最大持续时间（限制在 800ms..3200ms）。
     */
    suspend fun setShieldMaxDurationMs(
        value: Long
    ) {
        val clamped = value.coerceIn(
            MIN_SHIELD_MAX_DURATION_MS,
            MAX_SHIELD_MAX_DURATION_MS
        )

        dataStore.edit { preferences ->
            preferences[Keys.SHIELD_MAX_DURATION_MS] = clamped
        }
    }

    suspend fun setShieldPureSolidOnly(
        pureSolidOnly: Boolean
    ) {
        dataStore.edit { preferences ->
            preferences[Keys.SHIELD_PURE_SOLID_ONLY] = pureSolidOnly
        }
    }

    /**
     * 更新坐标记忆极速预击开关。
     */
    suspend fun setTurboCoordinateMemory(
        enabled: Boolean
    ) {
        dataStore.edit { preferences ->
            preferences[Keys.TURBO_COORDINATE_MEMORY] = enabled
        }
    }

    /**
     * 更新应用内弹窗广告消杀模式。
     *
     * 同步更新 GLOBAL_SKIP_POPUP_ADS 以保持旧字段语义一致。
     */
    suspend fun setPopupExterminateMode(
        mode: PopupExterminateMode
    ) {
        dataStore.edit { preferences ->
            preferences[Keys.POPUP_EXTERMINATE_MODE] = mode.name
            preferences[Keys.GLOBAL_SKIP_POPUP_ADS] =
                mode != PopupExterminateMode.OFF
        }
    }

    /**
     * 将 Preferences 映射为稳定的业务数据对象。
     */
    private fun Preferences.toUserPrefs(): UserPrefs {
        val defaults = UserPrefs()

        return UserPrefs(
            masterEnabled = this[Keys.MASTER_ENABLED]
                ?: defaults.masterEnabled,
            showSkipToast = this[Keys.SHOW_SKIP_TOAST]
                ?: defaults.showSkipToast,
            vibrateOnSkip = this[Keys.VIBRATE_ON_SKIP]
                ?: defaults.vibrateOnSkip,
            defaultSplashWindowMs = this[Keys.DEFAULT_SPLASH_WINDOW_MS]
                ?.takeIf { value -> value >= 0L }
                ?: defaults.defaultSplashWindowMs,
            globalSkipPopupAds = this[Keys.GLOBAL_SKIP_POPUP_ADS]
                ?: defaults.globalSkipPopupAds,
            showSystemApps = this[Keys.SHOW_SYSTEM_APPS]
                ?: defaults.showSystemApps,
            seededInitialApps = this[Keys.SEEDED_INITIAL_APPS]
                ?: defaults.seededInitialApps,
            zeroFlashShieldEnabled = this[Keys.ZERO_FLASH_SHIELD_ENABLED]
                ?: defaults.zeroFlashShieldEnabled,
            shieldMaxDurationMs = this[Keys.SHIELD_MAX_DURATION_MS]
                ?.coerceIn(
                    MIN_SHIELD_MAX_DURATION_MS,
                    MAX_SHIELD_MAX_DURATION_MS
                )
                ?: defaults.shieldMaxDurationMs,
            shieldPureSolidOnly = this[Keys.SHIELD_PURE_SOLID_ONLY]
                ?: defaults.shieldPureSolidOnly,
            turboCoordinateMemory = this[Keys.TURBO_COORDINATE_MEMORY]
                ?: defaults.turboCoordinateMemory,
            popupExterminateMode = this[Keys.POPUP_EXTERMINATE_MODE]?.let { raw ->
                PopupExterminateMode.entries.firstOrNull { it.name == raw }
            } ?: defaults.popupExterminateMode
        )
    }

    companion object {
        private const val MIN_SHIELD_MAX_DURATION_MS = 800L
        private const val MAX_SHIELD_MAX_DURATION_MS = 3200L
    }

    /**
     * 读取异常时采用逐步增加的重试间隔，
     * 避免存储暂时不可用时产生高频空转。
     */
    private fun retryDelayMs(
        attempt: Long
    ): Long {
        val exponent = attempt.coerceIn(0L, 5L).toInt()

        return (500L shl exponent).coerceAtMost(15_000L)
    }
}
