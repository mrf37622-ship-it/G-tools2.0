package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.AccountCheckResult
import com.example.core.AccountStatus
import com.example.core.BridgeConnectionState
import com.example.core.RunMode
import com.example.core.RunState
import com.example.ui.GToolsUiState
import com.example.ui.components.ConsoleSectionCard
import com.example.ui.components.KpiCounterCard
import com.example.ui.components.LiveDotIndicator
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.ElectricBlueContainer
import com.example.ui.theme.ElectricBlueOnContainer
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianBase
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianBorderSubtle
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated
import com.example.ui.theme.StatusAvailable
import com.example.ui.theme.StatusCyan
import com.example.ui.theme.StatusUnavailable
import com.example.ui.theme.StatusUnknown
import com.example.ui.theme.StatusUnknownBg
import com.example.ui.theme.StatusUnknownBorder
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun DashboardScreen(
    state: GToolsUiState,
    onSelectMode: (RunMode) -> Unit,
    onStartOrResume: () -> Unit,
    onPause: () -> Unit,
    onStop: () -> Unit,
    onClear: () -> Unit,
    onFilterChange: (AccountStatus?) -> Unit,
    onSelectResult: (AccountCheckResult) -> Unit,
    onOpenFinalReport: () -> Unit,
    onExportCsv: () -> Unit,
    onOpenBridgeTab: () -> Unit,
    modifier: Modifier = Modifier
) {
    val animatedProgress by animateFloatAsState(
        targetValue = state.progressFraction,
        animationSpec = spring(stiffness = 260f, dampingRatio = 0.85f),
        label = "workflow_progress"
    )

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Hero Header Banner with subtle atmospheric blue glow
        item {
            DashboardHeaderCard(
                state = state,
                onSelectMode = onSelectMode,
                onOpenBridgeTab = onOpenBridgeTab
            )
        }

        // Safety Pause Alert Banner
        item {
            AnimatedVisibility(visible = state.runState == RunState.PAUSED_SAFETY) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = StatusUnknownBg,
                    border = BorderStroke(1.dp, StatusUnknownBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.WarningAmber,
                            contentDescription = null,
                            tint = StatusUnknown,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = state.pauseReason?.label ?: stringResource(R.string.status_paused_safety),
                                style = MaterialTheme.typography.titleSmall.copy(
                                    color = StatusUnknown,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                            Text(
                                text = stringResource(R.string.security_pause_banner),
                                style = MaterialTheme.typography.bodySmall.copy(color = TextPrimary)
                            )
                        }
                    }
                }
            }
        }

        // Primary Control Strip: START / PAUSE / STOP
        item {
            ControlStrip(
                state = state,
                onStartOrResume = onStartOrResume,
                onPause = onPause,
                onStop = onStop
            )
        }

        // 4 KPI Counters: Total, AVAILABLE, UNAVAILABLE, UNKNOWN
        item {
            KpiCountersGrid(state = state)
        }

        // Progress Indicator Card
        item {
            WorkflowProgressCard(
                state = state,
                animatedProgress = animatedProgress
            )
        }

        // Mode & Integrity Notice
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = ObsidianSurfaceElevated.copy(alpha = 0.7f),
                border = BorderStroke(1.dp, ObsidianBorderSubtle)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (state.runMode == RunMode.DEMO_LOCAL) Icons.Outlined.Info else Icons.Outlined.Extension,
                        contentDescription = null,
                        tint = ElectricBlueBright,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (state.runMode == RunMode.DEMO_LOCAL) {
                            stringResource(R.string.demo_disclaimer)
                        } else {
                            stringResource(R.string.live_offline_notice)
                        },
                        style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary)
                    )
                }
            }
        }

        // Results Section Header + Filter Chips + Clear
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(
                    title = stringResource(R.string.section_results_table),
                    trailing = {
                        if (state.results.isNotEmpty() && state.runState != RunState.RUNNING) {
                            IconButton(
                                onClick = onClear,
                                modifier = Modifier.testTag("clear_results_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = stringResource(R.string.cd_clear_results),
                                    tint = TextSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = state.statusFilter == null,
                        onClick = { onFilterChange(null) },
                        label = { Text("${stringResource(R.string.filter_all)} (${state.totalCount})") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ElectricBlueContainer,
                            selectedLabelColor = ElectricBlueOnContainer
                        ),
                        modifier = Modifier.testTag("filter_all_chip")
                    )
                    FilterChip(
                        selected = state.statusFilter == AccountStatus.AVAILABLE,
                        onClick = { onFilterChange(AccountStatus.AVAILABLE) },
                        label = { Text("${AccountStatus.AVAILABLE.label} (${state.availableCount})") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = StatusAvailable.copy(alpha = 0.2f),
                            selectedLabelColor = StatusAvailable
                        ),
                        modifier = Modifier.testTag("filter_available_chip")
                    )
                    FilterChip(
                        selected = state.statusFilter == AccountStatus.UNAVAILABLE,
                        onClick = { onFilterChange(AccountStatus.UNAVAILABLE) },
                        label = { Text("${AccountStatus.UNAVAILABLE.label} (${state.unavailableCount})") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = StatusUnavailable.copy(alpha = 0.2f),
                            selectedLabelColor = StatusUnavailable
                        ),
                        modifier = Modifier.testTag("filter_unavailable_chip")
                    )
                    FilterChip(
                        selected = state.statusFilter == AccountStatus.UNKNOWN,
                        onClick = { onFilterChange(AccountStatus.UNKNOWN) },
                        label = { Text("${AccountStatus.UNKNOWN.label} (${state.unknownCount})") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = StatusUnknown.copy(alpha = 0.2f),
                            selectedLabelColor = StatusUnknown
                        ),
                        modifier = Modifier.testTag("filter_unknown_chip")
                    )
                }
            }
        }

        // Results Table Card
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
                color = ObsidianSurfaceElevated,
                border = BorderStroke(1.dp, ObsidianBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.table_col_gmail),
                        style = MaterialTheme.typography.labelLarge.copy(color = TextSecondary),
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = stringResource(R.string.table_col_status),
                        style = MaterialTheme.typography.labelLarge.copy(color = TextSecondary)
                    )
                    Spacer(modifier = Modifier.width(24.dp))
                }
            }
        }

        val displayed = state.filteredResults
        if (state.results.isEmpty()) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp),
                    color = ObsidianSurface,
                    border = BorderStroke(1.dp, ObsidianBorder)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Inbox,
                            contentDescription = null,
                            tint = TextMuted,
                            modifier = Modifier.size(34.dp)
                        )
                        Text(
                            text = stringResource(R.string.empty_results_title),
                            style = MaterialTheme.typography.titleMedium.copy(color = TextPrimary)
                        )
                        Text(
                            text = stringResource(R.string.empty_results_subtitle),
                            style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary)
                        )
                    }
                }
            }
        } else if (displayed.isEmpty()) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp),
                    color = ObsidianSurface,
                    border = BorderStroke(1.dp, ObsidianBorder)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.no_filter_matches),
                            style = MaterialTheme.typography.bodyMedium.copy(color = TextSecondary)
                        )
                    }
                }
            }
        } else {
            itemsIndexed(displayed, key = { _, item -> item.id }) { index, row ->
                val isLast = index == displayed.lastIndex
                val shape = if (isLast) {
                    RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp)
                } else {
                    RoundedCornerShape(0.dp)
                }
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("result_row_$index"),
                    shape = shape,
                    color = ObsidianSurface,
                    border = BorderStroke(1.dp, ObsidianBorder)
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .clickable { onSelectResult(row) }
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = row.gmailId,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        color = TextPrimary,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (row.isDemo) "Demo · ${row.ruleCode}" else row.ruleCode,
                                    style = MaterialTheme.typography.labelSmall.copy(color = TextMuted),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            StatusPill(status = row.status)
                            Icon(
                                imageVector = Icons.Outlined.ChevronRight,
                                contentDescription = stringResource(R.string.cd_view_details),
                                tint = TextMuted,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        if (!isLast) {
                            HorizontalDivider(color = ObsidianBorderSubtle)
                        }
                    }
                }
            }
        }

        // Final Report & CSV Export Bar
        item {
            Spacer(modifier = Modifier.height(2.dp))
            ConsoleSectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.section_final_report),
                                style = MaterialTheme.typography.titleMedium.copy(color = TextPrimary)
                            )
                            Text(
                                text = "${state.totalCount} recorded · ${state.availableCount} available · ${state.unavailableCount} unavailable · ${state.unknownCount} unknown",
                                style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FilledTonalButton(
                            onClick = onOpenFinalReport,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("final_report_button"),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = ElectricBlueContainer,
                                contentColor = ElectricBlueOnContainer
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Assessment,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.action_view_report),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = onExportCsv,
                            enabled = state.results.isNotEmpty(),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("export_csv_button"),
                            border = BorderStroke(
                                1.dp,
                                if (state.results.isNotEmpty()) ElectricBlue else ObsidianBorder
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Download,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.action_export_csv),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(8.dp)) }
    }
}

@Composable
private fun DashboardHeaderCard(
    state: GToolsUiState,
    onSelectMode: (RunMode) -> Unit,
    onOpenBridgeTab: () -> Unit
) {
    val badgeColor = when (state.bridgeConnectionState) {
        BridgeConnectionState.CONNECTED -> StatusAvailable
        BridgeConnectionState.CONNECTING -> StatusCyan
        BridgeConnectionState.ERROR -> StatusUnavailable
        BridgeConnectionState.DISCONNECTED -> StatusUnknown
    }
    val badgeLabel = when (state.bridgeConnectionState) {
        BridgeConnectionState.CONNECTED -> stringResource(R.string.status_bridge_connected)
        BridgeConnectionState.CONNECTING -> stringResource(R.string.status_bridge_connecting)
        BridgeConnectionState.ERROR -> stringResource(R.string.status_bridge_error)
        BridgeConnectionState.DISCONNECTED -> stringResource(R.string.status_bridge_disconnected)
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.dp, ObsidianBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                ElectricBlue.copy(alpha = 0.22f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.9f, 0f),
                            radius = size.width * 0.85f
                        )
                    )
                }
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(ElectricBlueContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Shield,
                            contentDescription = stringResource(R.string.cd_app_logo),
                            tint = ElectricBlueBright,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.headlineSmall.copy(color = TextPrimary)
                        )
                        Text(
                            text = stringResource(R.string.app_tagline),
                            style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { onOpenBridgeTab() }
                ) {
                    LiveDotIndicator(
                        color = badgeColor,
                        label = badgeLabel
                    )
                }
            }

            // Mode Toggle Pill (Demo Mode vs Live Extension)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(ObsidianBase)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                RunMode.entries.forEach { mode ->
                    val selected = state.runMode == mode
                    val tag = if (mode == RunMode.DEMO_LOCAL) "mode_demo_button" else "mode_live_button"
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag(tag)
                            .clickable(enabled = state.runState != RunState.RUNNING) {
                                onSelectMode(mode)
                            },
                        shape = RoundedCornerShape(9.dp),
                        color = if (selected) ElectricBlueContainer else Color.Transparent,
                        border = if (selected) BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.6f)) else null
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
                            Text(
                                text = mode.label,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    color = if (selected) ElectricBlueOnContainer else TextSecondary
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ControlStrip(
    state: GToolsUiState,
    onStartOrResume: () -> Unit,
    onPause: () -> Unit,
    onStop: () -> Unit
) {
    val isRunning = state.runState == RunState.RUNNING
    val isPaused = state.runState == RunState.PAUSED || state.runState == RunState.PAUSED_SAFETY
    val canStop = isRunning || isPaused

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Button(
            onClick = onStartOrResume,
            enabled = !isRunning,
            modifier = Modifier
                .weight(1.15f)
                .heightIn(min = 50.dp)
                .testTag("start_button"),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = ElectricBlue,
                contentColor = TextPrimary,
                disabledContainerColor = ElectricBlueContainer.copy(alpha = 0.45f),
                disabledContentColor = TextMuted
            )
        ) {
            Icon(
                imageVector = Icons.Outlined.PlayArrow,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = if (isPaused) stringResource(R.string.action_resume)
                else stringResource(R.string.action_start),
                maxLines = 1,
                fontWeight = FontWeight.Bold
            )
        }

        FilledTonalButton(
            onClick = onPause,
            enabled = isRunning,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 50.dp)
                .testTag("pause_button"),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = StatusUnknownBg,
                contentColor = StatusUnknown,
                disabledContainerColor = ObsidianSurface,
                disabledContentColor = TextMuted
            ),
            border = BorderStroke(1.dp, if (isRunning) StatusUnknownBorder else ObsidianBorderSubtle)
        ) {
            Icon(
                imageVector = Icons.Outlined.Pause,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = stringResource(R.string.action_pause),
                maxLines = 1,
                fontWeight = FontWeight.Bold
            )
        }

        OutlinedButton(
            onClick = onStop,
            enabled = canStop,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 50.dp)
                .testTag("stop_button"),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = StatusUnavailable,
                disabledContentColor = TextMuted
            ),
            border = BorderStroke(1.dp, if (canStop) StatusUnavailable.copy(alpha = 0.7f) else ObsidianBorderSubtle)
        ) {
            Icon(
                imageVector = Icons.Outlined.Stop,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = stringResource(R.string.action_stop),
                maxLines = 1,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun KpiCountersGrid(state: GToolsUiState) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val isWide = maxWidth >= 600.dp
        if (isWide) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                KpiCounterCard(
                    label = stringResource(R.string.kpi_total),
                    count = state.totalCount,
                    accentColor = ElectricBlueBright,
                    subtitle = if (state.runMode == RunMode.DEMO_LOCAL) "of ${state.totalPlanned}" else "checked",
                    modifier = Modifier.weight(1f).testTag("kpi_total")
                )
                KpiCounterCard(
                    label = stringResource(R.string.kpi_available),
                    count = state.availableCount,
                    accentColor = StatusAvailable,
                    subtitle = "exact boundary",
                    modifier = Modifier.weight(1f).testTag("kpi_available")
                )
                KpiCounterCard(
                    label = stringResource(R.string.kpi_unavailable),
                    count = state.unavailableCount,
                    accentColor = StatusUnavailable,
                    subtitle = "exact verbatim",
                    modifier = Modifier.weight(1f).testTag("kpi_unavailable")
                )
                KpiCounterCard(
                    label = stringResource(R.string.kpi_unknown),
                    count = state.unknownCount,
                    accentColor = StatusUnknown,
                    subtitle = "guard / other",
                    modifier = Modifier.weight(1f).testTag("kpi_unknown")
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    KpiCounterCard(
                        label = stringResource(R.string.kpi_total),
                        count = state.totalCount,
                        accentColor = ElectricBlueBright,
                        subtitle = if (state.runMode == RunMode.DEMO_LOCAL) "of ${state.totalPlanned}" else "checked",
                        modifier = Modifier.weight(1f).testTag("kpi_total")
                    )
                    KpiCounterCard(
                        label = stringResource(R.string.kpi_available),
                        count = state.availableCount,
                        accentColor = StatusAvailable,
                        subtitle = "exact boundary",
                        modifier = Modifier.weight(1f).testTag("kpi_available")
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    KpiCounterCard(
                        label = stringResource(R.string.kpi_unavailable),
                        count = state.unavailableCount,
                        accentColor = StatusUnavailable,
                        subtitle = "exact verbatim",
                        modifier = Modifier.weight(1f).testTag("kpi_unavailable")
                    )
                    KpiCounterCard(
                        label = stringResource(R.string.kpi_unknown),
                        count = state.unknownCount,
                        accentColor = StatusUnknown,
                        subtitle = "guard / other",
                        modifier = Modifier.weight(1f).testTag("kpi_unknown")
                    )
                }
            }
        }
    }
}

@Composable
private fun WorkflowProgressCard(
    state: GToolsUiState,
    animatedProgress: Float
) {
    val stateLabel = when (state.runState) {
        RunState.IDLE -> stringResource(R.string.status_idle)
        RunState.RUNNING -> stringResource(R.string.status_running)
        RunState.PAUSED -> stringResource(R.string.status_paused)
        RunState.PAUSED_SAFETY -> stringResource(R.string.status_paused_safety)
        RunState.STOPPED -> stringResource(R.string.status_stopped)
        RunState.COMPLETED -> stringResource(R.string.status_completed)
    }
    val stateColor = when (state.runState) {
        RunState.RUNNING -> ElectricBlueBright
        RunState.COMPLETED -> StatusAvailable
        RunState.PAUSED, RunState.PAUSED_SAFETY -> StatusUnknown
        RunState.STOPPED -> StatusUnavailable
        RunState.IDLE -> TextSecondary
    }
    val percent = (animatedProgress * 100).toInt()

    ConsoleSectionCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.section_workflow_progress),
                    style = MaterialTheme.typography.titleMedium.copy(color = TextPrimary)
                )
                Text(
                    text = "$stateLabel · $percent%",
                    style = MaterialTheme.typography.labelLarge.copy(
                        color = stateColor,
                        fontFeatureSettings = "tnum"
                    )
                )
            }

            LinearProgressIndicator(
                progress = { animatedProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .testTag("workflow_progress_bar"),
                color = if (state.runState == RunState.PAUSED_SAFETY) StatusUnknown else ElectricBlueBright,
                trackColor = ObsidianBase,
                strokeCap = StrokeCap.Round
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Step ${state.currentStep.stepNumber}/8 · ${state.currentStep.title}",
                    style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (state.activeGmailId != null) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = state.activeGmailId,
                        style = MaterialTheme.typography.labelSmall.copy(color = ElectricBlueBright),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
