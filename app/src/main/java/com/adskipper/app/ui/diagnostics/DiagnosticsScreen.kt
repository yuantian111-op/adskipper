package com.adskipper.app.ui.diagnostics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.adskipper.app.ui.MainUiState
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val traceTimeFormatter = DateTimeFormatter.ofPattern(
    "HH:mm:ss.SSS",
    Locale.SIMPLIFIED_CHINESE
)

private fun formatTraceTime(timestamp: Long): String {
    if (timestamp <= 0L) return "时间未知"

    return runCatching {
        Instant.ofEpochMilli(timestamp)
            .atZone(ZoneId.systemDefault())
            .format(traceTimeFormatter)
    }.getOrDefault("时间未知")
}

@Composable
fun DiagnosticsScreen(
    state: MainUiState,
    onOpenAccessibility: () -> Unit,
    onRequestBatteryWhitelist: () -> Unit,
    onOpenAppDetails: () -> Unit,
    onCopyReport: () -> Unit
) {
    var tracesExpanded by rememberSaveable { mutableStateOf(false) }

    val traces = state.diagnostics.recentTraces
    val enabled = state.systemAccessibilityEnabled
    val connected = state.serviceLiveConnected
    val batteryIgnored = state.batteryOptimizationIgnored

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(
            start = 16.dp,
            top = 16.dp,
            end = 16.dp,
            bottom = 28.dp
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "banner") {
            DiagnosticsBanner()
        }

        item(key = "health") {
            HealthCheckCard(
                enabled = enabled,
                connected = connected,
                batteryIgnored = batteryIgnored,
                onOpenAccessibility = onOpenAccessibility,
                onRequestBatteryWhitelist = onRequestBatteryWhitelist
            )
        }

        item(key = "background_guide") {
            BackgroundGuideCard(onOpenAppDetails = onOpenAppDetails)
        }

        item(key = "report") {
            ReportCard(onCopyReport = onCopyReport)
        }

        item(key = "trace_header") {
            TraceLogHeaderCard(
                traceCount = traces.size,
                expanded = tracesExpanded,
                showEmptyHint = tracesExpanded && traces.isEmpty(),
                onToggle = { tracesExpanded = !tracesExpanded }
            )
        }

        if (tracesExpanded) {
            itemsIndexed(
                items = traces,
                contentType = { _, _ -> "trace" }
            ) { _, trace ->
                TraceCard(
                    time = formatTraceTime(trace.timestampMs),
                    packageName = trace.packageName,
                    activityName = trace.activityShortName
                        ?.substringAfterLast('.')
                        ?.takeIf { it.isNotBlank() }
                        ?: "未知页面",
                    nodeCount = trace.nodeCount,
                    inSplashWindow = trace.inSplashWindow,
                    reason = trace.outcome
                )
            }
        }
    }
}
