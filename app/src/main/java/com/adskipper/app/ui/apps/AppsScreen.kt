package com.adskipper.app.ui.apps

import android.graphics.drawable.Drawable
import android.util.LruCache
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.dp
import com.adskipper.app.engine.PopupExterminateMode
import com.adskipper.app.ui.AppFilterMode
import com.adskipper.app.ui.MainUiState
import com.adskipper.app.ui.components.MascotSpeechBubble

/**
 * 应用管理页：二次元视觉外壳 + 原有全部筛选 / 搜索 / 批量 / 单应用编辑逻辑。
 * 公共签名与 MainActivity 的调用保持完全兼容。
 */
@Composable
fun AppsScreen(
    state: MainUiState,
    loadIcon: suspend (String) -> Drawable?,
    onSearchChange: (String) -> Unit,
    onFilterChange: (AppFilterMode) -> Unit,
    onToggleShowSystem: (Boolean) -> Unit,
    onRefresh: () -> Unit,
    onEnableRecommended: () -> Unit,
    onEnableAllFiltered: () -> Unit,
    onDisableAll: () -> Unit,
    onToggleApp: (String, Boolean) -> Unit,
    onUpdateAppPolicy: (String, Boolean, Long, Boolean, List<String>, List<String>) -> Unit
) {
    var editingPackage by rememberSaveable { mutableStateOf<String?>(null) }
    var batchAction by rememberSaveable { mutableStateOf<BatchAction?>(null) }
    var iconGeneration by rememberSaveable { mutableIntStateOf(0) }

    val iconCache = remember { LruCache<String, ImageBitmap>(96) }
    val listState = rememberLazyListState()
    val editingApp = state.allApps.firstOrNull { it.packageName == editingPackage }

    LaunchedEffect(state.appSearchQuery, state.appFilterMode, state.prefs.showSystemApps) {
        listState.scrollToItem(0)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AppsTopAtmosphere(modifier = Modifier.align(Alignment.TopCenter))

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                top = 14.dp,
                end = 16.dp,
                bottom = 32.dp
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "header") {
                AppsHeader(
                    state = state,
                    onRefresh = {
                        iconCache.evictAll()
                        iconGeneration++
                        onRefresh()
                    }
                )
            }

            item(key = "mascot") {
                MascotSpeechBubble(
                    message = appsMascotLine(state),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            item(key = "search") {
                AppsSearchField(
                    query = state.appSearchQuery,
                    onQueryChange = onSearchChange
                )
            }

            item(key = "filters") {
                AppsFilterRow(
                    selected = state.appFilterMode,
                    onFilterChange = onFilterChange
                )
            }

            item(key = "system_apps") {
                SystemAppsToggleCard(
                    checked = state.prefs.showSystemApps,
                    onCheckedChange = onToggleShowSystem
                )
            }

            item(key = "batch") {
                BatchActionRow(
                    state = state,
                    onAction = { action -> batchAction = action }
                )
            }

            item(key = "count") {
                AppsCountLabel(count = state.filteredApps.size)
            }

            if (state.appsLoading) {
                item(key = "loading") {
                    AppsLoadingBar()
                }
            }

            if (!state.appsLoading && state.filteredApps.isEmpty()) {
                item(key = "empty") {
                    AppsEmptyState(
                        allAppsEmpty = state.allApps.isEmpty(),
                        onReload = onRefresh,
                        onClearFilters = {
                            onSearchChange("")
                            onFilterChange(AppFilterMode.ALL)
                        }
                    )
                }
            }

            items(
                items = state.filteredApps,
                key = { "app_${it.packageName}" },
                contentType = { "app" }
            ) { app ->
                AppListCard(
                    app = app,
                    loadIcon = loadIcon,
                    iconCache = iconCache,
                    iconGeneration = iconGeneration,
                    onOpen = { editingPackage = app.packageName },
                    onToggle = { enabled -> onToggleApp(app.packageName, enabled) }
                )
            }
        }
    }

    editingApp?.let { app ->
        key(app.packageName) {
            AppPolicyDialog(
                app = app,
                globalPopupEnabled = state.prefs.popupExterminateMode != PopupExterminateMode.OFF,
                onDismiss = { editingPackage = null },
                onSave = { enabled, window, popup, keywords, viewIds ->
                    onUpdateAppPolicy(app.packageName, enabled, window, popup, keywords, viewIds)
                    editingPackage = null
                }
            )
        }
    }

    batchAction?.let { action ->
        BatchConfirmDialog(
            action = action,
            filteredApps = state.filteredApps,
            confirmEnabled = !state.appsLoading,
            onConfirm = {
                when (action) {
                    BatchAction.RECOMMENDED -> onEnableRecommended()
                    BatchAction.ENABLE_FILTERED -> onEnableAllFiltered()
                    BatchAction.DISABLE_ALL -> onDisableAll()
                }
                batchAction = null
            },
            onDismiss = { batchAction = null }
        )
    }
}
