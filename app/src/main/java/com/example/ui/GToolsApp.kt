package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.ui.screens.BridgeScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.RulesScreen
import com.example.ui.sheets.FinalReportBottomSheet
import com.example.ui.sheets.ResultDetailBottomSheet
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.ElectricBlueContainer
import com.example.ui.theme.ObsidianBase
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class GToolsTab(
    val routeId: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    DASHBOARD("dashboard", R.string.nav_dashboard, Icons.Filled.Dashboard, Icons.Outlined.Dashboard),
    BRIDGE("bridge", R.string.nav_bridge, Icons.Filled.Extension, Icons.Outlined.Extension),
    RULES("rules", R.string.nav_rules, Icons.Filled.Gavel, Icons.Outlined.Gavel)
}

@Composable
fun GToolsApp(
    viewModel: GToolsViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var currentTab by rememberSaveable { mutableStateOf(GToolsTab.DASHBOARD) }

    // Return to Dashboard on system Back from secondary tabs
    BackHandler(enabled = currentTab != GToolsTab.DASHBOARD) {
        currentTab = GToolsTab.DASHBOARD
    }

    val csvSavedMsg = stringResource(R.string.csv_saved)
    val csvFailedMsg = stringResource(R.string.csv_export_failed)
    val noResultsMsg = stringResource(R.string.no_results_to_export)
    val copiedMsg = stringResource(R.string.copied_to_clipboard)

    // Zero-permission SAF CreateDocument CSV exporter
    val createCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val csv = viewModel.buildCsvContent()
        val ok = runCatching {
            context.contentResolver.openOutputStream(uri)?.use { stream ->
                stream.write(csv.toByteArray(Charsets.UTF_8))
                stream.flush()
            } ?: error("OutputStream null")
        }.isSuccess
        scope.launch {
            snackbarHostState.showSnackbar(if (ok) csvSavedMsg else csvFailedMsg)
        }
    }

    val triggerExportCsv: () -> Unit = {
        if (state.results.isEmpty()) {
            scope.launch { snackbarHostState.showSnackbar(noResultsMsg) }
        } else {
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            createCsvLauncher.launch("g_tools_report_$stamp.csv")
        }
    }

    val triggerShareCsv: () -> Unit = {
        if (state.results.isEmpty()) {
            scope.launch { snackbarHostState.showSnackbar(noResultsMsg) }
        } else {
            val csv = viewModel.buildCsvContent()
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/csv"
                putExtra(Intent.EXTRA_SUBJECT, "G Tools Report")
                putExtra(Intent.EXTRA_TEXT, csv)
            }
            context.startActivity(Intent.createChooser(sendIntent, "Share G Tools CSV"))
        }
    }

    val copyToClipboard: (String) -> Unit = { text ->
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("G Tools", text))
        scope.launch { snackbarHostState.showSnackbar(copiedMsg) }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBase)
    ) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = ObsidianBase,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = ObsidianSurface,
                        modifier = Modifier.navigationBarsPadding()
                    ) {
                        GToolsTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(tab.labelRes),
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = ElectricBlueBright,
                                    selectedTextColor = TextPrimary,
                                    indicatorColor = ElectricBlueContainer,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                ),
                                modifier = Modifier.testTag("nav_${tab.routeId}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = ObsidianSurface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        GToolsTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(tab.labelRes),
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = ElectricBlueBright,
                                    selectedTextColor = TextPrimary,
                                    indicatorColor = ElectricBlueContainer,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                ),
                                modifier = Modifier.testTag("rail_${tab.routeId}")
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .widthIn(max = 820.dp)
                    ) {
                        Crossfade(targetState = currentTab, label = "gtools_tab") { tab ->
                            when (tab) {
                                GToolsTab.DASHBOARD -> DashboardScreen(
                                    state = state,
                                    onSelectMode = viewModel::selectMode,
                                    onStartOrResume = viewModel::startOrResume,
                                    onPause = viewModel::pause,
                                    onStop = viewModel::stop,
                                    onClear = viewModel::clearResults,
                                    onFilterChange = viewModel::setStatusFilter,
                                    onSelectResult = viewModel::selectResult,
                                    onOpenFinalReport = { viewModel.setFinalReportVisible(true) },
                                    onExportCsv = triggerExportCsv,
                                    onOpenBridgeTab = { currentTab = GToolsTab.BRIDGE }
                                )

                                GToolsTab.BRIDGE -> BridgeScreen(
                                    state = state,
                                    onEndpointChange = viewModel::updateBridgeEndpoint,
                                    onConnect = viewModel::connectBridge,
                                    onDisconnect = viewModel::disconnectBridge,
                                    onCopySpec = copyToClipboard
                                )

                                GToolsTab.RULES -> RulesScreen(
                                    state = state,
                                    onSandboxTextChange = viewModel::updateSandboxText,
                                    onToggleIdentityVerified = {
                                        viewModel.updateSandboxFlags(identityVerified = it)
                                    },
                                    onToggleCaptcha = {
                                        viewModel.updateSandboxFlags(captchaDetected = it)
                                    },
                                    onToggleTwoFactor = {
                                        viewModel.updateSandboxFlags(twoFactorDetected = it)
                                    },
                                    onToggleRedirect = {
                                        viewModel.updateSandboxFlags(unexpectedRedirect = it)
                                    },
                                    onToggleConflict = {
                                        viewModel.updateSandboxFlags(conflictingSignals = it)
                                    },
                                    onEvaluateSandbox = viewModel::evaluateSandbox,
                                    onLoadPreset = viewModel::loadSandboxPreset,
                                    onCopyText = copyToClipboard
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (state.showFinalReportSheet) {
        FinalReportBottomSheet(
            summary = state.toFinalReport(),
            results = state.results,
            onExportCsv = triggerExportCsv,
            onShareCsv = triggerShareCsv,
            onDismiss = { viewModel.setFinalReportVisible(false) }
        )
    }

    val selected = state.selectedResult
    if (selected != null) {
        ResultDetailBottomSheet(
            result = selected,
            onDismiss = { viewModel.selectResult(null) }
        )
    }
}
