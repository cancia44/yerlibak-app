package com.example

import android.app.Activity
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.YerliBakRepository
import com.example.ui.ScannerTarget
import com.example.ui.YerliBakViewModel
import com.example.ui.components.AdminReportReviewDialog
import com.example.ui.components.BarcodeScannerDialog
import com.example.ui.components.BrandDetailModalSheet
import com.example.ui.screens.CategoriesScreen
import com.example.ui.screens.ReportScreen
import com.example.ui.screens.SearchScanScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.YerliBakTheme

private const val ROUTE_SEARCH_SCAN = "search_scan"
private const val ROUTE_CATEGORIES = "categories"
private const val ROUTE_REPORT = "report"
private const val ROUTE_SETTINGS = "settings"

private data class NavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val YerliBakTabs = listOf(
    NavTab(
        route = ROUTE_SEARCH_SCAN,
        label = "Ara & Tara",
        selectedIcon = Icons.Rounded.QrCodeScanner,
        unselectedIcon = Icons.Outlined.QrCodeScanner
    ),
    NavTab(
        route = ROUTE_CATEGORIES,
        label = "Kategoriler",
        selectedIcon = Icons.Rounded.Category,
        unselectedIcon = Icons.Outlined.Category
    ),
    NavTab(
        route = ROUTE_REPORT,
        label = "Ürün Bildir",
        selectedIcon = Icons.Rounded.Flag,
        unselectedIcon = Icons.Outlined.Flag
    ),
    NavTab(
        route = ROUTE_SETTINGS,
        label = "Ayarlar & Bilgi",
        selectedIcon = Icons.Rounded.Settings,
        unselectedIcon = Icons.Outlined.Settings
    )
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val context = LocalContext.current.applicationContext
            val repository = remember { YerliBakRepository(context) }
            val viewModel: YerliBakViewModel = viewModel(
                factory = YerliBakViewModel.Factory(repository)
            )
            YerliBakApp(viewModel = viewModel)
        }
    }
}

@Composable
fun YerliBakApp(viewModel: YerliBakViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_SEARCH_SCAN

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !uiState.isDarkTheme
                controller.isAppearanceLightNavigationBars = !uiState.isDarkTheme
            }
        }
    }

    val navigateToTab: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    YerliBakTheme(darkTheme = uiState.isDarkTheme) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavigationRail = maxWidth >= 600.dp

            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                bottomBar = {
                    if (!useNavigationRail) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 2.dp
                        ) {
                            YerliBakTabs.forEach { tab ->
                                val selected = currentRoute == tab.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateToTab(tab.route) },
                                    modifier = Modifier.testTag("nav_tab_${tab.route}"),
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = tab.label,
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                    )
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
                    if (useNavigationRail) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            YerliBakTabs.forEach { tab ->
                                val selected = currentRoute == tab.route
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateToTab(tab.route) },
                                    modifier = Modifier.testTag("nav_rail_${tab.route}"),
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = tab.label,
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 1
                                        )
                                    },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                    )
                                )
                            }
                        }
                    }

                    if (uiState.isLoading) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    } else {
                        NavHost(
                            navController = navController,
                            startDestination = ROUTE_SEARCH_SCAN,
                            modifier = Modifier.weight(1f)
                        ) {
                            composable(ROUTE_SEARCH_SCAN) {
                                val filtered = remember(
                                    uiState.database,
                                    uiState.searchQuery,
                                    uiState.selectedSearchCategory
                                ) {
                                    viewModel.filteredSearchBrands()
                                }
                                SearchScanScreen(
                                    uiState = uiState,
                                    filteredBrands = filtered,
                                    onToggleTheme = viewModel::toggleTheme,
                                    onSearchQueryChange = viewModel::updateSearchQuery,
                                    onSelectCategory = viewModel::selectSearchCategory,
                                    onOpenCameraScanner = {
                                        viewModel.openScanner(ScannerTarget.SEARCH_AND_OPEN_DETAIL)
                                    },
                                    onManualBarcodeChange = viewModel::updateManualBarcodeInput,
                                    onLookupManualBarcode = {
                                        viewModel.lookupBarcode(uiState.manualBarcodeInput)
                                    },
                                    onSelectBrand = viewModel::openBrandDetail,
                                    onReportMissingProduct = { textOrBarcode, isBarcode ->
                                        viewModel.prefillReportFromNotFound(textOrBarcode, isBarcode)
                                        navigateToTab(ROUTE_REPORT)
                                    }
                                )
                            }

                            composable(ROUTE_CATEGORIES) {
                                val filtered = remember(
                                    uiState.database,
                                    uiState.selectedCategoryTabFilter,
                                    uiState.selectedStatusFilter
                                ) {
                                    viewModel.filteredCategoryBrands()
                                }
                                CategoriesScreen(
                                    uiState = uiState,
                                    filteredBrands = filtered,
                                    onSelectStatusFilter = viewModel::selectStatusFilter,
                                    onSelectCategoryFilter = viewModel::selectCategoryTabFilter,
                                    onSelectBrand = viewModel::openBrandDetail
                                )
                            }

                            composable(ROUTE_REPORT) {
                                val incorrectSuggestions = remember(
                                    uiState.database,
                                    uiState.incorrectSearchQuery,
                                    uiState.incorrectBarcode,
                                    uiState.selectedIncorrectBrand
                                ) {
                                    viewModel.filteredIncorrectBrandSuggestions()
                                }
                                ReportScreen(
                                    uiState = uiState,
                                    onSelectReportTabMode = viewModel::selectReportTabMode,
                                    onSelectReportType = viewModel::updateReportType,
                                    onBrandNameChange = viewModel::updateReportBrandName,
                                    onBarcodeChange = viewModel::updateReportBarcode,
                                    onAddBarcodes = viewModel::addReportBarcodesFromInput,
                                    onRemoveBarcode = viewModel::removeReportBarcode,
                                    onOpenBarcodeScanner = {
                                        viewModel.openScanner(ScannerTarget.FILL_REPORT_BARCODE)
                                    },
                                    onSelectCategory = viewModel::updateReportCategory,
                                    onNotesChange = viewModel::updateReportNotes,
                                    incorrectBrandSuggestions = incorrectSuggestions,
                                    onIncorrectSearchQueryChange = viewModel::updateIncorrectSearchQuery,
                                    onSelectIncorrectBrand = viewModel::selectIncorrectBrand,
                                    onClearIncorrectBrand = viewModel::clearSelectedIncorrectBrand,
                                    onIncorrectBarcodeChange = viewModel::updateIncorrectBarcode,
                                    onOpenIncorrectBarcodeScanner = {
                                        viewModel.openScanner(ScannerTarget.FILL_INCORRECT_BARCODE)
                                    },
                                    onSelectIncorrectErrorType = viewModel::updateIncorrectErrorType,
                                    onIncorrectCorrectInfoChange = viewModel::updateIncorrectCorrectInfo,
                                    onIncorrectNotesChange = viewModel::updateIncorrectNotes,
                                    onSelectFeedbackType = viewModel::updateFeedbackType,
                                    onFeedbackTitleChange = viewModel::updateFeedbackTitle,
                                    onFeedbackDetailsChange = viewModel::updateFeedbackDetails,
                                    onSubmitReport = viewModel::submitUserReport,
                                    onDismissMailBanner = viewModel::dismissLastSubmittedMailBanner,
                                    onSyncReportStatuses = viewModel::refreshIncomingReports,
                                    onAdminInspectReport = viewModel::openAdminReportReview,
                                    onPublishNow = {
                                        viewModel.publishChangesToGithub(uiState.githubToken)
                                    }
                                )
                            }

                            composable(ROUTE_SETTINGS) {
                                SettingsScreen(
                                    uiState = uiState,
                                    onToggleTheme = viewModel::toggleTheme,
                                    onCheckUpdates = viewModel::checkForUpdatesManually,
                                    onSaveDeveloperUrls = viewModel::saveDeveloperUrls,
                                    onSaveGithubToken = viewModel::saveGithubToken,
                                    onPublishToGithub = viewModel::publishChangesToGithub,
                                    onDeveloperUnlocked = viewModel::unlockDeveloperMode,
                                    onLockDeveloperMode = viewModel::lockDeveloperMode,
                                    onRefreshIncomingReports = viewModel::refreshIncomingReports,
                                    onOpenAdminReportReview = viewModel::openAdminReportReview,
                                    onToggleBrandStatusForTesting = viewModel::toggleBrandStatusForTesting,
                                    onResetLocalCache = viewModel::resetLocalCache,
                                    onAddCustomBrand = viewModel::addCustomBrand,
                                    onAddBarcodesToBrand = viewModel::addBarcodesToBrand,
                                    onExportJson = viewModel::exportCurrentDatabaseJson
                                )
                            }
                        }
                    }
                }
            }

            // Shared Product / Brand Detail Modal Sheet
            uiState.activeDetailBrand?.let { brand ->
                val alternatives = remember(brand, uiState.database) {
                    viewModel.getAlternativesFor(brand)
                }
                BrandDetailModalSheet(
                    brand = brand,
                    alternatives = alternatives,
                    onDismiss = viewModel::closeBrandDetail,
                    onSelectAlternative = viewModel::openBrandDetail
                )
            }

            // Admin-only User Report Review Dialog
            val activeReviewReport = uiState.activeReportForAdminReview
            if (uiState.isDeveloperModeUnlocked && activeReviewReport != null) {
                AdminReportReviewDialog(
                    report = activeReviewReport,
                    pendingConflictApproval = uiState.pendingApprovalConflictRequest,
                    isPublishingToGithub = uiState.isPublishingToGithub,
                    githubPublishMessage = uiState.githubPublishMessage,
                    githubPublishSuccess = uiState.githubPublishSuccess,
                    onDismiss = viewModel::closeAdminReportReview,
                    onMarkInReview = viewModel::markReportInReview,
                    onRejectOrDelete = viewModel::rejectOrDeleteReport,
                    onMarkFeedbackApproved = viewModel::markFeedbackApproved,
                    onRequestApproveAndAddBrand = viewModel::requestApproveReportAndAddBrand,
                    onConfirmConflictApproval = viewModel::confirmPendingApprovalDespiteConflict,
                    onDismissConflictApproval = viewModel::dismissPendingApprovalConflict,
                    onPublishNow = {
                        viewModel.publishChangesToGithub(uiState.githubToken)
                    }
                )
            }

            // Shared CameraX + ML Kit Barcode Scanner Modal
            if (uiState.scannerTarget != null) {
                BarcodeScannerDialog(
                    onBarcodeDetected = viewModel::onBarcodeScannedFromCamera,
                    onDismiss = viewModel::closeScanner
                )
            }
        }
    }
}
