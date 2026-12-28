package com.adskipper.app.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.adskipper.app.engine.PopupExterminateMode
import com.adskipper.app.ui.MainUiState

/**
 * 首页：二次元清透风格。页面结构只负责列表编排与弹窗状态，
 * 具体卡片实现拆分在 HomeAnimeCards / HomeStatsCards / HomeQuickSettings / HomeRecentLogs。
 *
 * 入参回调与重构前完全一致（含保留的 onToggleGlobalPopup 默认参数）。
 */
@Composable
fun HomeScreen(
    state: MainUiState,
    onOpenAccessibility: () -> Unit,
    onNavigateToApps: () -> Unit,
    onToggleMaster: (Boolean) -> Unit,
    onToggleToast: (Boolean) -> Unit,
    onToggleVibrate: (Boolean) -> Unit,
    onChangeDefaultSplashMs: (Long) -> Unit,
    onChangePopupExterminateMode: (PopupExterminateMode) -> Unit,
    onToggleGlobalPopup: (Boolean) -> Unit = {},
    onToggleZeroFlashShield: (Boolean) -> Unit,
    onChangeShieldMaxDurationMs: (Long) -> Unit,
    onToggleShieldPureSolidOnly: (Boolean) -> Unit,
    onToggleTurboCoordinateMemory: (Boolean) -> Unit
) {
    var showWindowDialog by rememberSaveable { mutableStateOf(false) }
    val prefs = state.prefs
    val phase = resolveHeroPhase(state)
    val recentLogs = state.recentLogs.take(10)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 18.dp,
            top = 18.dp,
            end = 18.dp,
            bottom = 32.dp
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "header") {
            HomeHeader()
        }

        item(key = "hero") {
            HeroStatusCard(
                state = state,
                phase = phase,
                onOpenAccessibility = onOpenAccessibility,
                onToggleMaster = onToggleMaster
            )
        }

        item(key = "mascot") {
            HomeMascotRow(
                state = state,
                phase = phase,
                onOpenAccessibility = onOpenAccessibility,
                onNavigateToApps = onNavigateToApps
            )
        }

        item(key = "stats") {
            BattleStatsSection(
                todayCount = state.todaySkipCount,
                totalCount = state.totalSkipCount
            )
        }

        item(key = "apps") {
            AppEntryCard(
                enabledCount = state.enabledAppCount,
                totalCount = state.allApps.size,
                loading = state.appsLoading && state.allApps.isEmpty(),
                onClick = onNavigateToApps
            )
        }

        item(key = "settings") {
            QuickSettingsSection(
                prefs = prefs,
                onToggleZeroFlashShield = onToggleZeroFlashShield,
                onToggleShieldPureSolidOnly = onToggleShieldPureSolidOnly,
                onChangeShieldMaxDurationMs = onChangeShieldMaxDurationMs,
                onChangePopupExterminateMode = onChangePopupExterminateMode,
                onToggleTurboCoordinateMemory = onToggleTurboCoordinateMemory,
                onToggleToast = onToggleToast,
                onToggleVibrate = onToggleVibrate,
                onEditDefaultWindow = { showWindowDialog = true }
            )
        }

        item(key = "recent_header") {
            HomeSectionTitle(text = "最近跳过")
        }

        if (recentLogs.isEmpty()) {
            item(key = "empty_logs") {
                RecentLogsEmptyCard()
            }
        } else {
            items(
                items = recentLogs,
                key = { "log_${it.id}" }
            ) { log ->
                RecentLogCard(log = log)
            }
        }

        item(key = "privacy") {
            HomePrivacyFooter()
        }
    }

    if (showWindowDialog) {
        DefaultWindowDialog(
            currentMs = prefs.defaultSplashWindowMs,
            onDismiss = { showWindowDialog = false },
            onSave = { value ->
                onChangeDefaultSplashMs(value)
                showWindowDialog = false
            }
        )
    }
}
