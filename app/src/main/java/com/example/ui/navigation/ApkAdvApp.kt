package com.example.ui.navigation

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.ui.ApkAdvViewModel
import com.example.ui.screens.ApkAnalyzerScreen
import com.example.ui.screens.CertificateDetailScreen
import com.example.ui.screens.ComparatorScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DiagnosticsScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.InstalledAppsScreen
import com.example.ui.screens.KeystoreManagerScreen
import com.example.ui.screens.ProcessedFilesScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SignApkScreen
import com.example.ui.screens.ToolsHubScreen

object Routes {
    const val DASHBOARD = "dashboard"
    const val INSTALLED_APPS = "installed_apps"
    const val APP_DETAIL = "app_detail"
    const val ANALYZER = "analyzer"
    const val SIGN_APK = "sign_apk"
    const val TOOLS = "tools"
    const val KEYSTORES = "keystores"
    const val COMPARATOR = "comparator"
    const val HISTORY = "history"
    const val PROCESSED_FILES = "processed_files"
    const val DIAGNOSTICS = "diagnostics"
    const val SETTINGS = "settings"
}

private data class TopLevelTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String,
)

private val topLevelTabs = listOf(
    TopLevelTab(Routes.DASHBOARD, R.string.nav_dashboard, Icons.Filled.Dashboard, Icons.Outlined.Dashboard, "nav_dashboard"),
    TopLevelTab(Routes.INSTALLED_APPS, R.string.nav_apps, Icons.Filled.Apps, Icons.Outlined.Apps, "nav_apps"),
    TopLevelTab(Routes.SIGN_APK, R.string.nav_sign, Icons.Filled.Draw, Icons.Outlined.Draw, "nav_sign"),
    TopLevelTab(Routes.TOOLS, R.string.nav_tools, Icons.Filled.Build, Icons.Outlined.Build, "nav_tools"),
)

@Composable
fun ApkAdvApp(viewModel: ApkAdvViewModel) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val processedFiles by viewModel.processedFiles.collectAsStateWithLifecycle()
    val savedKeystores by viewModel.savedKeystores.collectAsStateWithLifecycle()
    val analyzedCount by viewModel.analyzedCount.collectAsStateWithLifecycle()
    val signedCount by viewModel.signedCount.collectAsStateWithLifecycle()

    LaunchedEffect(uiState.statusBannerMessage) {
        uiState.statusBannerMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeBannerMessage()
        }
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = backStackEntry?.destination
    val isTopLevel = topLevelTabs.any { tab -> currentDest?.hierarchy?.any { it.route == tab.route } == true }

    fun navigateTopLevel(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (isTopLevel && !useRail) {
                    NavigationBar {
                        topLevelTabs.forEach { tab ->
                            val selected = currentDest?.hierarchy?.any { it.route == tab.route } == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTopLevel(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes),
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.tag),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (isTopLevel && useRail) {
                    NavigationRail {
                        topLevelTabs.forEach { tab ->
                            val selected = currentDest?.hierarchy?.any { it.route == tab.route } == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes),
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.tag),
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = Routes.DASHBOARD,
                    modifier = Modifier.weight(1f),
                ) {
                    composable(Routes.DASHBOARD) {
                        DashboardScreen(
                            installedAppsCount = uiState.installedApps.size,
                            analyzedCount = analyzedCount,
                            signedCount = signedCount,
                            recentHistory = history,
                            diagnostics = uiState.diagnostics,
                            onOpenInstalledApps = { navigateTopLevel(Routes.INSTALLED_APPS) },
                            onOpenAnalyzer = { navController.navigate(Routes.ANALYZER) },
                            onOpenKeystores = { navController.navigate(Routes.KEYSTORES) },
                            onOpenSigner = { navigateTopLevel(Routes.SIGN_APK) },
                            onOpenComparator = { navController.navigate(Routes.COMPARATOR) },
                            onOpenHistory = { navController.navigate(Routes.HISTORY) },
                            onOpenProcessedFiles = { navController.navigate(Routes.PROCESSED_FILES) },
                            onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                            onOpenDiagnostics = {
                                viewModel.refreshDiagnostics()
                                navController.navigate(Routes.DIAGNOSTICS)
                            },
                        )
                    }

                    composable(Routes.INSTALLED_APPS) {
                        InstalledAppsScreen(
                            apps = uiState.installedApps,
                            isLoading = uiState.isLoadingApps,
                            searchQuery = uiState.appSearchQuery,
                            showSystemApps = settings.showSystemApps,
                            onSearchQueryChange = viewModel::updateAppSearchQuery,
                            onToggleSystemApps = viewModel::setShowSystemApps,
                            onRefresh = { viewModel.refreshInstalledApps(settings.showSystemApps) },
                            onSelectApp = { app ->
                                viewModel.selectInstalledApp(app.packageName)
                                navController.navigate(Routes.APP_DETAIL)
                            },
                        )
                    }

                    composable(Routes.APP_DETAIL) {
                        CertificateDetailScreen(
                            app = uiState.selectedInstalledApp,
                            isLoading = uiState.isLoadingAppDetail,
                            onBack = { navController.popBackStack() },
                            onUseAsModeAReference = { app ->
                                viewModel.sendInstalledAppToReferenceForSigning(app)
                                navigateTopLevel(Routes.SIGN_APK)
                            },
                            onSendToComparator = { app ->
                                viewModel.setComparatorSlotA("[App] ${app.appName}", app.certificates.firstOrNull())
                                navController.navigate(Routes.COMPARATOR)
                            },
                            onCopied = viewModel::showMessage,
                        )
                    }

                    composable(Routes.ANALYZER) {
                        ApkAnalyzerScreen(
                            analyzedApks = uiState.analyzedApks,
                            activeApk = uiState.activeAnalyzedApk,
                            isAnalyzing = uiState.isAnalyzingApk,
                            onImportApks = { uris, idsigUri ->
                                viewModel.importAndAnalyzeApks(uris, idsigUri, alsoSendToSigner = false)
                            },
                            onAttachIdsig = { apk, idsigUri ->
                                viewModel.reanalyzeWithIdsig(apk, idsigUri)
                            },
                            onSelectApk = viewModel::selectAnalyzedApk,
                            onSendToSigner = { apk ->
                                viewModel.sendApkToSigner(apk)
                                navigateTopLevel(Routes.SIGN_APK)
                            },
                            onSendAllToSigner = { list ->
                                viewModel.sendAnalyzedListToSigner(list)
                                navigateTopLevel(Routes.SIGN_APK)
                            },
                            onSendToComparator = { apk ->
                                viewModel.setComparatorSlotB("[APK] ${apk.displayName}", apk.certificates.firstOrNull())
                                navController.navigate(Routes.COMPARATOR)
                            },
                            onCopied = viewModel::showMessage,
                            onBack = { navController.popBackStack() },
                        )
                    }

                    composable(Routes.SIGN_APK) {
                        SignApkScreen(
                            state = uiState.signState,
                            savedKeystores = savedKeystores,
                            installedApps = uiState.installedApps,
                            analyzedApks = uiState.analyzedApks,
                            onImportApks = { uris ->
                                viewModel.importAndAnalyzeApks(uris, null, alsoSendToSigner = true)
                            },
                            onSetMode = viewModel::setSigningMode,
                            onSetSchemes = viewModel::setSigningSchemes,
                            onSetExpectedReference = viewModel::setExpectedReference,
                            onSelectKeystore = viewModel::selectSavedKeystoreForSigning,
                            onUnlockKeystore = viewModel::unlockSelectedKeystoreForSigning,
                            onSelectAlias = viewModel::selectSigningAlias,
                            onOpenKeystoreManager = { navController.navigate(Routes.KEYSTORES) },
                            onExecuteSign = viewModel::executeSigning,
                            onExportLogged = viewModel::logExportOperation,
                            onMessage = viewModel::showMessage,
                        )
                    }

                    composable(Routes.TOOLS) {
                        ToolsHubScreen(
                            historyCount = history.size,
                            processedCount = processedFiles.size,
                            keystoreCount = savedKeystores.size,
                            onOpenAnalyzer = { navController.navigate(Routes.ANALYZER) },
                            onOpenComparator = { navController.navigate(Routes.COMPARATOR) },
                            onOpenKeystores = { navController.navigate(Routes.KEYSTORES) },
                            onOpenHistory = { navController.navigate(Routes.HISTORY) },
                            onOpenProcessedFiles = { navController.navigate(Routes.PROCESSED_FILES) },
                            onOpenDiagnostics = {
                                viewModel.refreshDiagnostics()
                                navController.navigate(Routes.DIAGNOSTICS)
                            },
                            onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                        )
                    }

                    composable(Routes.KEYSTORES) {
                        KeystoreManagerScreen(
                            savedKeystores = savedKeystores,
                            loadedPreview = uiState.loadedKeystorePreview,
                            isBusy = uiState.isKeystoreBusy,
                            message = uiState.keystoreMessage,
                            error = uiState.keystoreError,
                            onImportKeystore = viewModel::importKeystoreFromUri,
                            onCreateKeystore = viewModel::createNewKeystore,
                            onDeleteKeystore = viewModel::deleteSavedKeystore,
                            onCopied = viewModel::showMessage,
                            onBack = {
                                viewModel.clearKeystoreFeedback()
                                navController.popBackStack()
                            },
                        )
                    }

                    composable(Routes.COMPARATOR) {
                        ComparatorScreen(
                            installedApps = uiState.installedApps,
                            analyzedApks = uiState.analyzedApks,
                            slotA = uiState.comparatorSlotA,
                            slotB = uiState.comparatorSlotB,
                            comparisonResult = uiState.comparisonResult,
                            onSelectSlotA = viewModel::setComparatorSlotA,
                            onSelectSlotB = viewModel::setComparatorSlotB,
                            onRunComparison = viewModel::runComparisonAndLog,
                            onCopied = viewModel::showMessage,
                            onBack = { navController.popBackStack() },
                        )
                    }

                    composable(Routes.HISTORY) {
                        HistoryScreen(
                            records = history,
                            onDeleteItem = viewModel::deleteHistoryItem,
                            onClearAll = viewModel::clearHistory,
                            onBack = { navController.popBackStack() },
                        )
                    }

                    composable(Routes.PROCESSED_FILES) {
                        ProcessedFilesScreen(
                            files = processedFiles,
                            onDeleteFile = viewModel::deleteProcessedFile,
                            onExportLogged = viewModel::logExportOperation,
                            onMessage = viewModel::showMessage,
                            onBack = { navController.popBackStack() },
                        )
                    }

                    composable(Routes.DIAGNOSTICS) {
                        DiagnosticsScreen(
                            report = uiState.diagnostics,
                            isRefreshing = uiState.isRunningDiagnostics,
                            onRefresh = viewModel::refreshDiagnostics,
                            onBack = { navController.popBackStack() },
                        )
                    }

                    composable(Routes.SETTINGS) {
                        SettingsScreen(
                            settings = settings,
                            onSetTheme = viewModel::setTheme,
                            onSetDefaultSchemes = viewModel::setDefaultSchemes,
                            onSetAutoCleanTemp = viewModel::setAutoCleanTemp,
                            onSetShowSystemApps = viewModel::setShowSystemApps,
                            onCleanupTempNow = viewModel::cleanupTempFiles,
                            onOpenDiagnostics = {
                                viewModel.refreshDiagnostics()
                                navController.navigate(Routes.DIAGNOSTICS)
                            },
                            onBack = { navController.popBackStack() },
                        )
                    }
                }
            }
        }
    }
}
