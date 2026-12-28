package com.adskipper.app.ui

import android.content.Context
import android.graphics.drawable.Drawable
import android.os.PowerManager
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.adskipper.app.AdSkipperApp
import com.adskipper.app.BuildConfig
import com.adskipper.app.accessibility.AdSkipAccessibilityService
import com.adskipper.app.accessibility.DiagnosticsHub
import com.adskipper.app.accessibility.DiagnosticsState
import com.adskipper.app.data.db.AppRuleEntity
import com.adskipper.app.data.db.SkipLogEntity
import com.adskipper.app.data.db.SkipRuleEntity
import com.adskipper.app.data.prefs.UserPrefs
import com.adskipper.app.data.repository.AdSkipRepository
import com.adskipper.app.data.repository.InstalledAppInfo
import com.adskipper.app.engine.PopupExterminateMode
import com.adskipper.app.engine.RuleType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

enum class AppFilterMode {
    ALL,
    ENABLED,
    RECOMMENDED
}

data class AppItemUi(
    val packageName: String,
    val appName: String,
    val versionName: String,
    val isSystemApp: Boolean,
    val isRecommendedAdApp: Boolean,
    val enabled: Boolean,
    val splashWindowMs: Long,
    val skipPopupAds: Boolean,
    val customKeywords: List<String>,
    val customViewIds: List<String>,
    val skipCount: Int
)

data class MainUiState(
    val prefs: UserPrefs = UserPrefs(),
    val systemAccessibilityEnabled: Boolean = false,
    val serviceLiveConnected: Boolean = false,
    val batteryOptimizationIgnored: Boolean = false,
    val todaySkipCount: Int = 0,
    val totalSkipCount: Int = 0,
    val recentLogs: List<SkipLogEntity> = emptyList(),
    val allApps: List<AppItemUi> = emptyList(),
    val filteredApps: List<AppItemUi> = emptyList(),
    val enabledAppCount: Int = 0,
    val appsLoading: Boolean = true,
    val appSearchQuery: String = "",
    val appFilterMode: AppFilterMode = AppFilterMode.ALL,
    val rules: List<SkipRuleEntity> = emptyList(),
    val diagnostics: DiagnosticsState = DiagnosticsState()
)

class MainViewModel(
    private val repository: AdSkipRepository = AdSkipperApp.requireRepository()
) : ViewModel() {

    private val mutableUiState = MutableStateFlow(MainUiState())

    val uiState: StateFlow<MainUiState> = mutableUiState.asStateFlow()

    private val installedApps = MutableStateFlow<List<InstalledAppInfo>?>(null)
    private val searchQuery = MutableStateFlow("")
    private val filterMode = MutableStateFlow(AppFilterMode.ALL)
    private val writeMutex = Mutex()

    private var refreshJob: Job? = null
    private var systemStatusJob: Job? = null

    private data class AppCatalog(
        val apps: List<AppItemUi>,
        val enabledCount: Int,
        val totalSkipCount: Int
    )

    private data class AppListState(
        val catalog: AppCatalog,
        val filtered: List<AppItemUi>,
        val query: String,
        val mode: AppFilterMode
    )

    init {
        observe(repository.prefsFlow) { prefs ->
            mutableUiState.update { it.copy(prefs = prefs) }
        }

        observe(repository.todaySkipCountFlow) { count ->
            mutableUiState.update { it.copy(todaySkipCount = count) }
        }

        observe(repository.recentLogsFlow) { logs ->
            mutableUiState.update { it.copy(recentLogs = logs) }
        }

        observe(repository.skipRulesFlow) { rules ->
            mutableUiState.update { it.copy(rules = rules) }
        }

        observe(DiagnosticsHub.state) { diagnostics ->
            mutableUiState.update {
                it.copy(
                    diagnostics = diagnostics,
                    serviceLiveConnected = diagnostics.serviceLiveConnected
                )
            }
        }

        observeAppList()
        refreshInstalledApps(force = false)
    }

    private fun observeAppList() {
        val catalogFlow = combine(
            installedApps,
            repository.appRulesFlow,
            repository.prefsFlow
                .map { it.defaultSplashWindowMs }
                .distinctUntilChanged()
        ) { installed, entities, defaultWindow ->
            val policies = entities.associateBy { it.packageName }

            val apps = installed.orEmpty()
                .distinctBy { it.packageName }
                .map { app ->
                    app.toUiItem(policies[app.packageName], defaultWindow)
                }

            // 累计次数使用独立持久化统计，不受历史日志清理影响。
            val total = entities.sumOf { it.skipCount.coerceAtLeast(0).toLong() }

            AppCatalog(
                apps = apps,
                enabledCount = apps.count { it.enabled },
                totalSkipCount = total.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
            )
        }.distinctUntilChanged()

        val appListFlow = combine(
            catalogFlow,
            searchQuery,
            filterMode,
            repository.prefsFlow
                .map { it.showSystemApps }
                .distinctUntilChanged()
        ) { catalog, query, mode, showSystemApps ->
            val keyword = query.trim()

            val filtered = catalog.apps.filter { app ->
                val matchesMode = when (mode) {
                    AppFilterMode.ALL -> true
                    AppFilterMode.ENABLED -> app.enabled
                    AppFilterMode.RECOMMENDED -> app.isRecommendedAdApp
                }

                (showSystemApps || !app.isSystemApp) &&
                    matchesMode &&
                    (
                        keyword.isEmpty() ||
                            app.appName.contains(keyword, ignoreCase = true) ||
                            app.packageName.contains(keyword, ignoreCase = true)
                        )
            }

            AppListState(catalog, filtered, query, mode)
        }.flowOn(Dispatchers.Default)

        observe(appListFlow) { result ->
            if (result.query != searchQuery.value || result.mode != filterMode.value) {
                return@observe
            }

            mutableUiState.update {
                it.copy(
                    allApps = result.catalog.apps,
                    filteredApps = result.filtered,
                    enabledAppCount = result.catalog.enabledCount,
                    totalSkipCount = result.catalog.totalSkipCount,
                    appSearchQuery = result.query,
                    appFilterMode = result.mode
                )
            }
        }
    }

    private fun InstalledAppInfo.toUiItem(
        entity: AppRuleEntity?,
        defaultWindow: Long
    ): AppItemUi = AppItemUi(
        packageName = packageName,
        appName = appName,
        versionName = versionName,
        isSystemApp = isSystemApp,
        isRecommendedAdApp = isRecommendedAdApp,
        enabled = entity?.enabled ?: false,
        splashWindowMs = entity?.splashWindowMs?.coerceAtLeast(0L) ?: defaultWindow,
        skipPopupAds = entity?.popupExterminateEnabled ?: true,
        customKeywords = entity?.toKeywordList().orEmpty(),
        customViewIds = entity?.toViewIdList().orEmpty(),
        skipCount = entity?.skipCount?.coerceAtLeast(0) ?: 0
    )

    fun refreshSystemStatus(context: Context) {
        val appContext = context.applicationContext

        systemStatusJob?.cancel()
        systemStatusJob = viewModelScope.launch {
            val (settingEnabled, batteryIgnored) = withContext(Dispatchers.IO) {
                val enabled = try {
                    AdSkipAccessibilityService.isAccessibilitySettingEnabled(appContext)
                } catch (_: RuntimeException) {
                    false
                }

                val ignored = try {
                    appContext.getSystemService(PowerManager::class.java)
                        ?.isIgnoringBatteryOptimizations(appContext.packageName) == true
                } catch (_: RuntimeException) {
                    false
                }

                enabled to ignored
            }

            mutableUiState.update {
                it.copy(
                    systemAccessibilityEnabled = settingEnabled,
                    batteryOptimizationIgnored = batteryIgnored
                )
            }
        }
    }

    fun refreshInstalledApps(force: Boolean) {
        if (refreshJob?.isActive == true) {
            if (!force) return
            refreshJob?.cancel()
        }

        mutableUiState.update { it.copy(appsLoading = true) }

        refreshJob = viewModelScope.launch {
            try {
                installedApps.value = repository.loadInstalledApps(forceRefresh = force)
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                Log.w(TAG, "加载应用列表失败", exception)
            } finally {
                if (coroutineContext[Job]?.isActive == true) {
                    mutableUiState.update { it.copy(appsLoading = false) }
                }
            }
        }
    }

    fun refreshInstalledApps() {
        refreshInstalledApps(force = true)
    }

    suspend fun getAppIcon(packageName: String): Drawable? {
        return try {
            repository.loadAppIcon(packageName)
        } catch (exception: CancellationException) {
            throw exception
        } catch (_: Exception) {
            null
        }
    }

    fun setMasterEnabled(enabled: Boolean) =
        write { repository.setMasterEnabled(enabled) }

    fun setShowSkipToast(enabled: Boolean) =
        write { repository.setShowSkipToast(enabled) }

    fun setVibrateOnSkip(enabled: Boolean) =
        write { repository.setVibrateOnSkip(enabled) }

    fun setDefaultSplashWindowMs(ms: Long) =
        write { repository.setDefaultSplashWindowMs(ms.coerceAtLeast(0L)) }

    fun setPopupExterminateMode(mode: PopupExterminateMode) =
        write { repository.setPopupExterminateMode(mode) }

    fun setGlobalSkipPopupAds(enabled: Boolean) =
        setPopupExterminateMode(
            if (enabled) PopupExterminateMode.STANDARD else PopupExterminateMode.OFF
        )

    fun setZeroFlashShieldEnabled(enabled: Boolean) =
        write { repository.setZeroFlashShieldEnabled(enabled) }

    fun setShieldMaxDurationMs(ms: Long) =
        write { repository.setShieldMaxDurationMs(ms.coerceIn(1000L, 3000L)) }

    fun setShieldPureSolidOnly(pureSolidOnly: Boolean) =
        write { repository.setShieldPureSolidOnly(pureSolidOnly) }

    fun setTurboCoordinateMemory(enabled: Boolean) =
        write { repository.setTurboCoordinateMemory(enabled) }

    fun setShowSystemApps(show: Boolean) =
        write { repository.setShowSystemApps(show) }

    fun setAppSearchQuery(query: String) {
        searchQuery.value = query
        mutableUiState.update { it.copy(appSearchQuery = query) }
    }

    fun setAppFilterMode(mode: AppFilterMode) {
        filterMode.value = mode
        mutableUiState.update { it.copy(appFilterMode = mode) }
    }

    fun toggleAppEnabled(packageName: String, enabled: Boolean) =
        write { repository.setAppEnabled(packageName, enabled) }

    fun updateAppPolicy(
        packageName: String,
        enabled: Boolean,
        splashWindowMs: Long,
        skipPopupAds: Boolean,
        customKeywords: List<String>,
        customViewIds: List<String>
    ) {
        val keywords = customKeywords.toList()
        val viewIds = customViewIds.toList()

        write {
            repository.updateAppPolicy(
                packageName = packageName,
                enabled = enabled,
                splashWindowMs = splashWindowMs.coerceAtLeast(0L),
                skipPopupAds = skipPopupAds,
                customKeywords = keywords,
                customViewIds = viewIds
            )
        }
    }

    fun enableAllFilteredApps() {
        val state = uiState.value
        if (state.appsLoading) return

        val packages = state.filteredApps.map { it.packageName }
        if (packages.isNotEmpty()) {
            write { repository.batchSetEnabled(packages, true) }
        }
    }

    fun disableAllApps() {
        write {
            val packages = repository.runtimeSnapshot.appPolicies.values
                .filter { it.enabled }
                .map { it.packageName }
                .plus(uiState.value.allApps.filter { it.enabled }.map { it.packageName })
                .distinct()

            repository.batchSetEnabled(packages, false)
        }
    }

    fun enableRecommendedAppsOnly() {
        val apps = installedApps.value ?: return
        if (uiState.value.appsLoading || apps.isEmpty()) return

        write { repository.enableOnlyRecommendedApps(apps) }
    }

    fun toggleRule(ruleId: String, enabled: Boolean) =
        write { repository.toggleRule(ruleId, enabled) }

    fun addCustomRule(
        type: RuleType,
        pattern: String,
        packageScope: String?,
        description: String
    ) = write {
        repository.addCustomRule(type, pattern, packageScope, description)
    }

    fun deleteCustomRule(ruleId: String) =
        write { repository.deleteCustomRule(ruleId) }

    fun buildDiagnosticReport(): String {
        val state = uiState.value

        return DiagnosticsHub.buildReportText(
            systemSettingEnabled = state.systemAccessibilityEnabled,
            enabledAppCount = state.enabledAppCount,
            activeRuleCount = state.rules.count { it.enabled && it.toSpec() != null },
            batteryIgnored = state.batteryOptimizationIgnored,
            appVersion = BuildConfig.VERSION_NAME
        )
    }

    private fun write(action: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                writeMutex.withLock { action() }
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                Log.w(TAG, "更新本地配置失败", exception)
            }
        }
    }

    private fun <T> observe(flow: Flow<T>, collectValue: (T) -> Unit) {
        viewModelScope.launch {
            flow.retryWhen { cause, attempt ->
                if (cause is CancellationException || cause !is Exception) {
                    return@retryWhen false
                }

                Log.w(TAG, "读取本地状态失败，稍后重试", cause)
                delay((500L shl attempt.coerceIn(0L, 5L).toInt()).coerceAtMost(15_000L))
                true
            }.collect { value ->
                collectValue(value)
            }
        }
    }

    private companion object {
        const val TAG = "MainViewModel"
    }
}
