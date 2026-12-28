package com.adskipper.app

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Rule
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.adskipper.app.accessibility.AdSkipAccessibilityService
import com.adskipper.app.ui.AppFilterMode
import com.adskipper.app.ui.MainViewModel
import com.adskipper.app.ui.apps.AppsScreen
import com.adskipper.app.ui.diagnostics.DiagnosticsScreen
import com.adskipper.app.ui.home.HomeScreen
import com.adskipper.app.ui.rules.RulesScreen
import com.adskipper.app.ui.theme.AdSkipperTheme
import com.adskipper.app.ui.theme.animeAccents
import kotlinx.coroutines.launch

private enum class MainTab(
    val title: String,
    val icon: ImageVector
) {
    HOME("首页", Icons.Outlined.Home),
    APPS("应用", Icons.Outlined.Apps),
    RULES("规则", Icons.AutoMirrored.Outlined.Rule),
    DIAGNOSTICS("诊断", Icons.Outlined.MonitorHeart)
}

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    private val snackbarHostState = SnackbarHostState()

    private val batteryRequestLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.refreshSystemStatus(this)

        if (!isBatteryOptimizationIgnored()) {
            openBatteryOptimizationSettings()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge()

        setContent {
            AdSkipperTheme {
                MainContent()
            }
        }
    }

    @Composable
    private fun MainContent() {
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        val lifecycleOwner = LocalLifecycleOwner.current
        val scope = rememberCoroutineScope()
        val stateHolder = rememberSaveableStateHolder()

        var selectedTab by rememberSaveable {
            mutableStateOf(MainTab.HOME)
        }

        DisposableEffect(lifecycleOwner) {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    viewModel.refreshSystemStatus(this@MainActivity)
                }
            }

            lifecycleOwner.lifecycle.addObserver(observer)

            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
            }
        }

        BackHandler(enabled = selectedTab != MainTab.HOME) {
            selectedTab = MainTab.HOME
        }

        val openAccessibility = remember {
            {
                try {
                    AdSkipAccessibilityService.openAccessibilitySettings(
                        this@MainActivity
                    )
                } catch (_: RuntimeException) {
                    if (!tryStartActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))) {
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                "无法打开无障碍设置，请前往系统设置手动开启。"
                            )
                        }
                    }
                }
                Unit
            }
        }

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = {
                SnackbarHost(hostState = snackbarHostState)
            },
            bottomBar = {
                MainNavigationBar(
                    selectedTab = selectedTab,
                    onSelectTab = { tab ->
                        selectedTab = tab
                    }
                )
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
            ) {
                Crossfade(
                    targetState = selectedTab,
                    modifier = Modifier.fillMaxSize(),
                    animationSpec = tween(durationMillis = 220),
                    label = "主页面切换"
                ) { tab ->
                    stateHolder.SaveableStateProvider(key = tab.name) {
                        when (tab) {
                            MainTab.HOME -> {
                                HomeScreen(
                                    state = state,
                                    onOpenAccessibility = openAccessibility,
                                    onNavigateToApps = {
                                        viewModel.setAppSearchQuery("")
                                        viewModel.setAppFilterMode(AppFilterMode.ENABLED)
                                        selectedTab = MainTab.APPS
                                    },
                                    onToggleMaster = viewModel::setMasterEnabled,
                                    onToggleToast = viewModel::setShowSkipToast,
                                    onToggleVibrate = viewModel::setVibrateOnSkip,
                                    onChangeDefaultSplashMs = viewModel::setDefaultSplashWindowMs,
                                    onChangePopupExterminateMode = viewModel::setPopupExterminateMode,
                                    onToggleGlobalPopup = viewModel::setGlobalSkipPopupAds,
                                    onToggleZeroFlashShield = viewModel::setZeroFlashShieldEnabled,
                                    onChangeShieldMaxDurationMs = viewModel::setShieldMaxDurationMs,
                                    onToggleShieldPureSolidOnly = viewModel::setShieldPureSolidOnly,
                                    onToggleTurboCoordinateMemory = viewModel::setTurboCoordinateMemory
                                )
                            }

                            MainTab.APPS -> {
                                AppsScreen(
                                    state = state,
                                    loadIcon = viewModel::getAppIcon,
                                    onSearchChange = viewModel::setAppSearchQuery,
                                    onFilterChange = viewModel::setAppFilterMode,
                                    onToggleShowSystem = viewModel::setShowSystemApps,
                                    onRefresh = {
                                        viewModel.refreshInstalledApps(true)
                                    },
                                    onEnableRecommended = viewModel::enableRecommendedAppsOnly,
                                    onEnableAllFiltered = viewModel::enableAllFilteredApps,
                                    onDisableAll = viewModel::disableAllApps,
                                    onToggleApp = viewModel::toggleAppEnabled,
                                    onUpdateAppPolicy = viewModel::updateAppPolicy
                                )
                            }

                            MainTab.RULES -> {
                                RulesScreen(
                                    rules = state.rules,
                                    onToggleRule = viewModel::toggleRule,
                                    onAddCustomRule = viewModel::addCustomRule,
                                    onDeleteCustomRule = viewModel::deleteCustomRule
                                )
                            }

                            MainTab.DIAGNOSTICS -> {
                                DiagnosticsScreen(
                                    state = state,
                                    onOpenAccessibility = openAccessibility,
                                    onRequestBatteryWhitelist = {
                                        if (!requestBatteryWhitelist()) {
                                            scope.launch {
                                                snackbarHostState.showSnackbar(
                                                    "无法打开电池优化设置，请在系统设置中手动调整。"
                                                )
                                            }
                                        }
                                    },
                                    onOpenAppDetails = {
                                        if (!openAppDetails()) {
                                            scope.launch {
                                                snackbarHostState.showSnackbar(
                                                    "无法打开应用详情，请在系统应用管理中查找瞬跳。"
                                                )
                                            }
                                        }
                                    },
                                    onCopyReport = {
                                        val copied = copyDiagnosticReport()

                                        scope.launch {
                                            snackbarHostState.currentSnackbarData?.dismiss()
                                            snackbarHostState.showSnackbar(
                                                if (copied) {
                                                    "脱敏诊断报告已复制到剪贴板"
                                                } else {
                                                    "复制失败，请稍后重试"
                                                }
                                            )
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    private fun copyDiagnosticReport(): Boolean {
        return try {
            val report = viewModel.buildDiagnosticReport()

            if (report.isBlank()) return false

            val clipboard = getSystemService(
                ClipboardManager::class.java
            ) ?: return false

            val clip = ClipData.newPlainText(
                "瞬跳脱敏诊断报告",
                report
            )

            clipboard.setPrimaryClip(clip)
            true
        } catch (_: RuntimeException) {
            false
        }
    }

    private fun isBatteryOptimizationIgnored(): Boolean {
        return try {
            getSystemService(PowerManager::class.java)
                ?.isIgnoringBatteryOptimizations(packageName)
                ?: false
        } catch (_: RuntimeException) {
            false
        }
    }

    // 部分系统不提供直接申请入口，或要求额外的 Manifest 权限。
    @SuppressLint("BatteryLife", "MissingPermission")
    private fun requestBatteryWhitelist(): Boolean {
        if (isBatteryOptimizationIgnored()) {
            return openBatteryOptimizationSettings()
        }

        val requestIntent = Intent(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            Uri.fromParts("package", packageName, null)
        )

        return try {
            batteryRequestLauncher.launch(requestIntent)
            true
        } catch (_: RuntimeException) {
            openBatteryOptimizationSettings()
        }
    }

    private fun openBatteryOptimizationSettings(): Boolean {
        return tryStartActivity(
            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        ) || openAppDetails()
    }

    private fun openAppDetails(): Boolean {
        val detailIntent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", packageName, null)
        )

        return tryStartActivity(detailIntent) ||
            tryStartActivity(Intent(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS)) ||
            tryStartActivity(Intent(Settings.ACTION_SETTINGS))
    }

    private fun tryStartActivity(intent: Intent): Boolean {
        if (isFinishing || isDestroyed) return false

        return try {
            startActivity(intent)
            true
        } catch (_: RuntimeException) {
            false
        }
    }
}

/**
 * 悬浮胶囊式二次元底部导航。
 *
 * 仍放在 Scaffold 的 bottomBar 槽位中，因此内部 padding 会把整条导航
 * （含导航栏 insets 与悬浮留白）计入底部占位，长列表末尾不会被悬浮胶囊遮挡。
 */
@Composable
private fun MainNavigationBar(
    selectedTab: MainTab,
    onSelectTab: (MainTab) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val accents = animeAccents()
    val capsule = RoundedCornerShape(50)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 10.dp)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = capsule,
            color = accents.navSurface,
            border = BorderStroke(
                width = 1.dp,
                color = accents.softOutline.copy(alpha = 0.92f)
            ),
            shadowElevation = 10.dp,
            tonalElevation = 0.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                MainTab.entries.forEach { tab ->
                    MainNavigationItem(
                        tab = tab,
                        selected = selectedTab == tab,
                        onClick = {
                            if (selectedTab != tab) {
                                onSelectTab(tab)
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun MainNavigationItem(
    tab: MainTab,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val accents = animeAccents()

    val containerColor by animateColorAsState(
        targetValue = if (selected) accents.navSelectedContainer else Color.Transparent,
        animationSpec = tween(durationMillis = 220),
        label = "导航胶囊底色"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) {
            colors.onPrimaryContainer
        } else {
            colors.onSurfaceVariant.copy(alpha = 0.88f)
        },
        animationSpec = tween(durationMillis = 220),
        label = "导航图标文字色"
    )
    val iconScale by animateFloatAsState(
        targetValue = if (selected) 1.08f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "导航图标弹跳"
    )

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(containerColor)
            .selectable(
                selected = selected,
                role = Role.Tab,
                onClick = onClick
            )
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Icon(
            imageVector = tab.icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier
                .size(21.dp)
                .graphicsLayer {
                    scaleX = iconScale
                    scaleY = iconScale
                }
        )
        Text(
            text = tab.title,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = contentColor,
            maxLines = 1
        )
    }
}
