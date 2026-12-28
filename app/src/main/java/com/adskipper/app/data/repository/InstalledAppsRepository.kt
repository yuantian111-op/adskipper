package com.adskipper.app.data.repository

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.SystemClock
import android.view.inputmethod.InputMethod
import android.view.inputmethod.InputMethodManager
import com.adskipper.app.engine.DefaultSkipRules
import java.text.Collator
import java.util.Collections
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * 本机已安装应用的展示信息。
 *
 * 不持有 ApplicationInfo、Drawable 或其他大型 Android 平台对象，
 * 避免应用列表缓存长期占用大量内存。
 */
data class InstalledAppInfo(
    val packageName: String,
    val appName: String,
    val isSystemApp: Boolean,
    val isRecommendedAdApp: Boolean,
    val versionName: String
)

/**
 * 本机已安装应用查询仓库。
 *
 * 所有 PackageManager 和输入法管理器查询均在 IO 调度器执行。
 *
 * 以下目标不进入可配置应用列表：
 *
 * 1. DefaultSkipRules 定义的永久排除包。
 * 2. 瞬跳自身。
 * 3. 当前默认桌面。
 * 4. 已启用或已安装的输入法。
 *
 * 系统应用是否展示由上层结合 UserPrefs.showSystemApps 决定，
 * 此仓库保留未被安全排除的系统应用信息。
 */
class InstalledAppsRepository(
    context: Context
) {

    private val appContext = context.applicationContext

    private val packageManager: PackageManager =
        appContext.packageManager

    private val selfPackageName: String =
        appContext.packageName

    private val inputMethodManager: InputMethodManager? =
        appContext.getSystemService(InputMethodManager::class.java)

    private val cacheMutex = Mutex()

    /**
     * 通过不可变对象整体替换缓存，
     * 支持名称查询在不获取互斥锁的情况下快速读取。
     */
    @Volatile
    private var cachedApps: InstalledAppsCache? = null

    /**
     * 加载本机可配置应用。
     *
     * forceRefresh 为 true 时忽略当前缓存。
     * 普通调用在缓存有效期内复用已有结果。
     *
     * 每次返回缓存前仍重新检查动态排除范围，
     * 防止用户刚刚切换的桌面或输入法继续出现在应用列表。
     */
    suspend fun loadInstalledApps(
        forceRefresh: Boolean = false
    ): List<InstalledAppInfo> = withContext(Dispatchers.IO) {
        cacheMutex.withLock {
            val nowMs = SystemClock.elapsedRealtime()
            val excludedPackages = queryExcludedPackages()
            val existingCache = cachedApps

            if (
                !forceRefresh &&
                existingCache != null &&
                existingCache.excludedPackages == excludedPackages &&
                nowMs >= existingCache.createdAtMs &&
                nowMs - existingCache.createdAtMs < CACHE_VALIDITY_MS
            ) {
                return@withLock existingCache.apps
            }

            val applications = queryInstalledApplications()
            val loadedApps = ArrayList<InstalledAppInfo>(
                applications.size
            )

            for (applicationInfo in applications) {
                currentCoroutineContext().ensureActive()

                val packageName = applicationInfo.packageName

                if (
                    packageName.isBlank() ||
                    packageName in excludedPackages ||
                    DefaultSkipRules.isAlwaysExcludedPackage(packageName)
                ) {
                    continue
                }

                val appName = loadApplicationLabel(
                    applicationInfo = applicationInfo,
                    fallback = packageName
                )

                val versionName = loadVersionName(packageName)

                val isSystemApp =
                    applicationInfo.flags and SYSTEM_APP_FLAGS != 0

                loadedApps.add(
                    InstalledAppInfo(
                        packageName = packageName,
                        appName = appName,
                        isSystemApp = isSystemApp,
                        isRecommendedAdApp =
                            DefaultSkipRules.recommendedAdApps
                                .containsKey(packageName),
                        versionName = versionName
                    )
                )
            }

            currentCoroutineContext().ensureActive()

            sortInstalledApps(loadedApps)

            val immutableApps = Collections.unmodifiableList(
                ArrayList(loadedApps)
            )

            val immutableNameMap = Collections.unmodifiableMap(
                loadedApps.associate { app ->
                    app.packageName to app.appName
                }
            )

            cachedApps = InstalledAppsCache(
                apps = immutableApps,
                appNames = immutableNameMap,
                excludedPackages = excludedPackages,
                createdAtMs = SystemClock.elapsedRealtime()
            )

            immutableApps
        }
    }

    /**
     * 根据包名获取应用显示名称。
     *
     * 优先读取已有应用列表缓存。
     * 当应用已卸载或系统无法提供名称时，
     * 使用推荐应用名称或原始包名作为回退值。
     */
    suspend fun getAppName(
        packageName: String
    ): String {
        val normalizedPackageName = packageName.trim()

        if (normalizedPackageName.isEmpty()) {
            return ""
        }

        val cache = cachedApps
        val nowMs = SystemClock.elapsedRealtime()

        if (
            cache != null &&
            nowMs >= cache.createdAtMs &&
            nowMs - cache.createdAtMs < CACHE_VALIDITY_MS
        ) {
            val cachedName = cache.appNames[normalizedPackageName]

            if (!cachedName.isNullOrBlank()) {
                return cachedName
            }
        }

        return withContext(Dispatchers.IO) {
            val fallback = DefaultSkipRules.recommendedAdApps[
                normalizedPackageName
            ]?.takeIf { name ->
                name.isNotBlank()
            } ?: normalizedPackageName

            try {
                val applicationInfo = queryApplicationInfo(
                    normalizedPackageName
                )

                loadApplicationLabel(
                    applicationInfo = applicationInfo,
                    fallback = fallback
                )
            } catch (_: PackageManager.NameNotFoundException) {
                fallback
            } catch (_: SecurityException) {
                fallback
            }
        }
    }

    /**
     * 按需加载应用图标。
     *
     * 不将 Drawable 放入应用列表缓存，
     * 避免大量应用图标产生不必要的常驻内存占用。
     */
    suspend fun loadAppIcon(
        packageName: String
    ): Drawable? = withContext(Dispatchers.IO) {
        val normalizedPackageName = packageName.trim()

        if (normalizedPackageName.isEmpty()) {
            return@withContext null
        }

        try {
            packageManager.getApplicationIcon(normalizedPackageName)
        } catch (_: PackageManager.NameNotFoundException) {
            null
        } catch (_: SecurityException) {
            null
        } catch (_: android.content.res.Resources.NotFoundException) {
            null
        }
    }

    /**
     * 获取当前动态安全排除包集合。
     *
     * 供统一仓库在生成运行时快照及修改应用配置时使用，
     * 避免仅依赖应用列表层过滤。
     *
     * 永久排除规则仍需通过
     * DefaultSkipRules.isAlwaysExcludedPackage 单独判断。
     */
    suspend fun getExcludedPackages(): Set<String> =
        withContext(Dispatchers.IO) {
            queryExcludedPackages()
        }

    /**
     * 主动使应用列表缓存失效。
     *
     * 可由后续应用安装、卸载、更新或语言变化监听器调用。
     */
    suspend fun invalidateCache() {
        cacheMutex.withLock {
            cachedApps = null
        }
    }

    /**
     * 查询当前 Android 用户可见的全部已安装应用。
     *
     * Android 13 及以上使用 ApplicationInfoFlags 新接口。
     */
    @SuppressLint("QueryPermissionsNeeded")
    @Suppress("DEPRECATION")
    private fun queryInstalledApplications(): List<ApplicationInfo> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.getInstalledApplications(
                PackageManager.ApplicationInfoFlags.of(0L)
            )
        } else {
            packageManager.getInstalledApplications(0)
        }
    }

    /**
     * 查询指定应用的 ApplicationInfo。
     */
    @Suppress("DEPRECATION")
    private fun queryApplicationInfo(
        packageName: String
    ): ApplicationInfo {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.getApplicationInfo(
                packageName,
                PackageManager.ApplicationInfoFlags.of(0L)
            )
        } else {
            packageManager.getApplicationInfo(
                packageName,
                0
            )
        }
    }

    /**
     * 获取应用版本名称。
     *
     * 某个应用在扫描过程中被卸载时，
     * 不影响其他应用的正常加载。
     */
    @Suppress("DEPRECATION")
    private fun loadVersionName(
        packageName: String
    ): String {
        return try {
            val packageInfo =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    packageManager.getPackageInfo(
                        packageName,
                        PackageManager.PackageInfoFlags.of(0L)
                    )
                } else {
                    packageManager.getPackageInfo(
                        packageName,
                        0
                    )
                }

            packageInfo.versionName.orEmpty()
        } catch (_: PackageManager.NameNotFoundException) {
            ""
        } catch (_: SecurityException) {
            ""
        }
    }

    /**
     * 安全加载应用显示名称。
     */
    private fun loadApplicationLabel(
        applicationInfo: ApplicationInfo,
        fallback: String
    ): String {
        return try {
            applicationInfo.loadLabel(packageManager)
                .toString()
                .trim()
                .ifEmpty { fallback }
        } catch (_: android.content.res.Resources.NotFoundException) {
            fallback
        } catch (_: SecurityException) {
            fallback
        }
    }

    /**
     * 查询自身、当前默认桌面及输入法包。
     *
     * 此方法只在 IO 调度器中调用。
     */
    private fun queryExcludedPackages(): Set<String> {
        val excludedPackages = LinkedHashSet<String>()

        excludedPackages.add(selfPackageName)

        queryDefaultLauncherPackage()?.let { launcherPackage ->
            excludedPackages.add(launcherPackage)
        }

        excludedPackages.addAll(
            queryInputMethodPackages()
        )

        return Collections.unmodifiableSet(excludedPackages)
    }

    /**
     * 使用 ACTION_MAIN + CATEGORY_HOME 查询当前默认桌面。
     *
     * 未设置默认桌面时，部分系统可能返回系统选择器。
     * 系统选择器同样不应作为自动跳过目标。
     */
    @Suppress("DEPRECATION")
    private fun queryDefaultLauncherPackage(): String? {
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
        }

        val resolveInfo =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.resolveActivity(
                    homeIntent,
                    PackageManager.ResolveInfoFlags.of(
                        PackageManager.MATCH_DEFAULT_ONLY.toLong()
                    )
                )
            } else {
                packageManager.resolveActivity(
                    homeIntent,
                    PackageManager.MATCH_DEFAULT_ONLY
                )
            }

        return resolveInfo
            ?.activityInfo
            ?.packageName
            ?.takeIf { packageName ->
                packageName.isNotBlank()
            }
    }

    /**
     * 查询系统登记的全部输入法、当前已启用输入法，
     * 并补充查询声明输入法服务的已安装应用。
     *
     * 不仅读取当前默认输入法，避免其他键盘应用被误加入。
     */
    private fun queryInputMethodPackages(): Set<String> {
        val packages = LinkedHashSet<String>()

        inputMethodManager?.let { manager ->
            manager.inputMethodList.forEach { inputMethod ->
                val packageName = inputMethod.packageName

                if (packageName.isNotBlank()) {
                    packages.add(packageName)
                }
            }

            manager.enabledInputMethodList.forEach { inputMethod ->
                val packageName = inputMethod.packageName

                if (packageName.isNotBlank()) {
                    packages.add(packageName)
                }
            }
        }

        queryInstalledInputMethodServices().forEach { resolveInfo ->
            val serviceInfo = resolveInfo.serviceInfo

            if (serviceInfo != null) {
                val packageName = serviceInfo.packageName

                if (packageName.isNotBlank()) {
                    packages.add(packageName)
                }
            }
        }

        return packages
    }

    /**
     * 补充识别已安装但当前未启用的输入法服务。
     */
    @SuppressLint("QueryPermissionsNeeded")
    @Suppress("DEPRECATION")
    private fun queryInstalledInputMethodServices(): List<ResolveInfo> {
        val inputMethodIntent = Intent(
            InputMethod.SERVICE_INTERFACE
        )

        val flags = PackageManager.MATCH_DISABLED_COMPONENTS or
            PackageManager.MATCH_DIRECT_BOOT_AWARE or
            PackageManager.MATCH_DIRECT_BOOT_UNAWARE

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.queryIntentServices(
                inputMethodIntent,
                PackageManager.ResolveInfoFlags.of(flags.toLong())
            )
        } else {
            packageManager.queryIntentServices(
                inputMethodIntent,
                flags
            )
        }
    }

    /**
     * 推荐应用优先，其次按照中文名称排序。
     *
     * 使用本地 Collator 实例，避免跨线程共享非线程安全对象。
     * 名称相同时使用包名保证排序结果稳定。
     */
    private fun sortInstalledApps(
        apps: MutableList<InstalledAppInfo>
    ) {
        val collator = Collator.getInstance(
            Locale.SIMPLIFIED_CHINESE
        ).apply {
            strength = Collator.PRIMARY
        }

        apps.sortWith(
            Comparator { first, second ->
                val recommendedOrder =
                    second.isRecommendedAdApp.compareTo(
                        first.isRecommendedAdApp
                    )

                if (recommendedOrder != 0) {
                    recommendedOrder
                } else {
                    val nameOrder = collator.compare(
                        first.appName,
                        second.appName
                    )

                    if (nameOrder != 0) {
                        nameOrder
                    } else {
                        first.packageName.compareTo(
                            second.packageName
                        )
                    }
                }
            }
        )
    }

    /**
     * 单次完整查询形成的不可变缓存。
     */
    private data class InstalledAppsCache(
        val apps: List<InstalledAppInfo>,
        val appNames: Map<String, String>,
        val excludedPackages: Set<String>,
        val createdAtMs: Long
    )

    companion object {

        private const val CACHE_VALIDITY_MS = 60_000L

        private const val SYSTEM_APP_FLAGS =
            ApplicationInfo.FLAG_SYSTEM or
                ApplicationInfo.FLAG_UPDATED_SYSTEM_APP
    }
}
