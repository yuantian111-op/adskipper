package com.adskipper.app.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.adskipper.app.engine.PopupExterminateMode
import com.adskipper.app.ui.MainUiState

/**
 * 首页：二次元清透风格。页面结构只负责列表编排与弹窗状态，
 * 具体卡片实现拆分在 HomeAnimeCards / HomeStatsCards / HomeQuickSettings / HomeRecentLogs。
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
    onToggleGlobalPopup: (Boolean) -> Unit = {}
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
                onChangePopupExterminateMode = onChangePopupExterminateMode,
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
            HomeLocalProcessingFooter()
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

@Composable
private fun HomeLocalProcessingFooter(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 2.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Rounded.Lock,
            contentDescription = null,
            modifier = Modifier.size(14.dp),
            tint = colors.onSurfaceVariant
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = "本机规则处理 · 零数据上传",
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant
        )
    }
}
