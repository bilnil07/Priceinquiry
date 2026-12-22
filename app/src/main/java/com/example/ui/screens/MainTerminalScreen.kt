package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.drive.GoogleDriveService
import com.example.data.model.StaffMember
import com.example.data.model.StaffRole
import com.example.data.model.UiState
import com.example.data.model.WorkspaceSettings
import com.example.ui.components.BarcodeScannerDialog
import com.example.ui.theme.AppThemeMode
import com.example.ui.viewmodel.TierPriceViewModel

enum class TerminalTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    INQUIRY("Inquiry", Icons.Filled.Search, Icons.Outlined.Search),
    SCAN_LOG("Scan Log", Icons.AutoMirrored.Filled.ReceiptLong, Icons.AutoMirrored.Outlined.ReceiptLong),
    TRANSFER_OUT("Transfer", Icons.Filled.LocalShipping, Icons.Outlined.LocalShipping),
    INVENTORY("Inventory", Icons.AutoMirrored.Filled.FactCheck, Icons.AutoMirrored.Outlined.FactCheck),
    DRIVE("Drive", Icons.Filled.CloudSync, Icons.Outlined.CloudSync),
    ADMIN("Admin", Icons.Filled.AdminPanelSettings, Icons.Outlined.AdminPanelSettings),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainTerminalScreen(
    viewModel: TierPriceViewModel,
    driveService: GoogleDriveService,
    activeStaff: StaffMember,
    themeMode: AppThemeMode,
    isDarkTheme: Boolean,
    showAdminUnitCost: Boolean = true,
    onSelectThemeMode: (AppThemeMode) -> Unit,
    onToggleTheme: () -> Unit,
    onSetShowAdminUnitCost: (Boolean) -> Unit = {},
    onToggleAdminUnitCost: () -> Unit = {},
) {
    val context = LocalContext.current
    val settingsState by viewModel.settingsState.collectAsStateWithLifecycle()
    val staffState by viewModel.staffState.collectAsStateWithLifecycle()
    val productsState by viewModel.productsState.collectAsStateWithLifecycle()
    val filteredProductsState by viewModel.filteredProductsState.collectAsStateWithLifecycle()
    val categories by viewModel.categoriesState.collectAsStateWithLifecycle()
    val totalProductCount by viewModel.totalProductCountState.collectAsStateWithLifecycle()
    val driveConfigsState by viewModel.driveConfigsState.collectAsStateWithLifecycle()
    val auditLogsState by viewModel.auditLogsState.collectAsStateWithLifecycle()
    val scanLogsState by viewModel.scanLogsState.collectAsStateWithLifecycle()
    val unfoundPendingCount by viewModel.unfoundPendingCountState.collectAsStateWithLifecycle()
    val transferOutEntriesState by viewModel.transferOutEntriesState.collectAsStateWithLifecycle()
    val transferOutTransactionsState by viewModel.transferOutTransactionsState.collectAsStateWithLifecycle()
    val transferOutCount by viewModel.transferOutCountState.collectAsStateWithLifecycle()
    val itemAdjustmentsState by viewModel.itemAdjustmentsState.collectAsStateWithLifecycle()
    val itemAdjustmentCount by viewModel.itemAdjustmentCountState.collectAsStateWithLifecycle()
    val branchesState by viewModel.branchesState.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val selectedPriceFocus by viewModel.selectedPriceFocus.collectAsStateWithLifecycle()
    val driveUi by viewModel.driveUi.collectAsStateWithLifecycle()
    val transferOutDriveUi by viewModel.transferOutDriveUi.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()

    val settings = (settingsState as? UiState.Success)?.data ?: WorkspaceSettings()
    val role = activeStaff.staffRole

    val availableTabs = remember(role) {
        buildList {
            add(TerminalTab.INQUIRY)
            add(TerminalTab.SCAN_LOG)
            add(TerminalTab.TRANSFER_OUT)
            add(TerminalTab.INVENTORY)
            if (role.canTriggerExistingSync) add(TerminalTab.DRIVE)
            if (role.canManageStaffAndSettings || role.canViewAuditLogs) add(TerminalTab.ADMIN)
        }
    }

    var currentTab by remember(activeStaff.id) { mutableStateOf(TerminalTab.INQUIRY) }
    var showScanner by remember { mutableStateOf(false) }
    var pendingCreateBarcode by remember { mutableStateOf<String?>(null) }
    var pendingEditUnfoundCode by remember { mutableStateOf<String?>(null) }

    if (!availableTabs.contains(currentTab)) {
        currentTab = TerminalTab.INQUIRY
    }

    BackHandler(enabled = currentTab != TerminalTab.INQUIRY) {
        currentTab = TerminalTab.INQUIRY
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusBanner) {
        val msg = statusBanner
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeBanner()
        }
    }

    val (roleBg, roleFg, _) = roleVisuals(role)

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ),
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF003FB6)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.ic_knopper_logo_fg),
                                    contentDescription = stringResource(R.string.app_name),
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .size(28.dp),
                                )
                            }
                            Column {
                                Text(
                                    text = settings.storeName,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Surface(
                                        color = roleBg,
                                        shape = RoundedCornerShape(6.dp),
                                    ) {
                                        Text(
                                            text = role.shortBadge,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = roleFg,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        )
                                    }
                                    Text(
                                        text = activeStaff.displayName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { showScanner = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("topbar_scan_barcode_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.QrCodeScanner,
                                contentDescription = stringResource(R.string.action_scan_barcode),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                        IconButton(
                            onClick = onToggleTheme,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("main_theme_toggle_button"),
                        ) {
                            Icon(
                                imageVector = if (isDarkTheme) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                                contentDescription = stringResource(R.string.action_toggle_theme),
                            )
                        }
                        IconButton(
                            onClick = { viewModel.switchStaffSession() },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("switch_staff_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SwapHoriz,
                                contentDescription = "Switch staff login",
                            )
                        }
                    },
                )
            },
            bottomBar = {
                if (!useRail && availableTabs.size > 1) {
                    NavigationBar {
                        availableTabs.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    ScanTabIcon(
                                        tab = tab,
                                        selected = selected,
                                        unfoundPendingCount = unfoundPendingCount,
                                        transferOutCount = transferOutCount,
                                        itemAdjustmentCount = itemAdjustmentCount,
                                    )
                                },
                                label = {
                                    Text(
                                        text = tab.label,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                modifier = Modifier.testTag("nav_${tab.name.lowercase()}"),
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
                if (useRail && availableTabs.size > 1) {
                    NavigationRail {
                        availableTabs.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    ScanTabIcon(
                                        tab = tab,
                                        selected = selected,
                                        unfoundPendingCount = unfoundPendingCount,
                                        transferOutCount = transferOutCount,
                                        itemAdjustmentCount = itemAdjustmentCount,
                                    )
                                },
                                label = {
                                    Text(
                                        text = tab.label,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 920.dp),
                    ) {
                        when (currentTab) {
                            TerminalTab.INQUIRY -> {
                                InquiryTab(
                                    role = role,
                                    settings = settings,
                                    productsState = filteredProductsState,
                                    categories = categories,
                                    totalProductCount = totalProductCount,
                                    searchQuery = searchQuery,
                                    selectedCategory = selectedCategory,
                                    selectedPriceFocus = selectedPriceFocus,
                                    showAdminUnitCost = showAdminUnitCost && role.canViewUnitCost,
                                    onToggleAdminUnitCost = onToggleAdminUnitCost,
                                    onSearchChange = viewModel::setSearchQuery,
                                    onCategoryChange = viewModel::setSelectedCategory,
                                    onPriceFocusChange = viewModel::setSelectedPriceFocus,
                                    onSaveProduct = viewModel::saveProduct,
                                    onDeleteProduct = viewModel::deleteProduct,
                                    onNavigateToDriveSync = {
                                        if (availableTabs.contains(TerminalTab.DRIVE)) {
                                            currentTab = TerminalTab.DRIVE
                                        }
                                    },
                                    onLoadStarterCatalog = viewModel::loadStarterCatalog,
                                    onOpenScanner = { showScanner = true },
                                    pendingCreateBarcode = pendingCreateBarcode,
                                    onConsumePendingCreateBarcode = { pendingCreateBarcode = null },
                                )
                            }
                            TerminalTab.SCAN_LOG -> {
                                ScanLogTab(
                                    role = role,
                                    settings = settings,
                                    scanLogsState = scanLogsState,
                                    onOpenScanner = { showScanner = true },
                                    onSaveDetails = viewModel::saveUnfoundScanDetails,
                                    onPromoteToCatalog = viewModel::promoteUnfoundToCatalog,
                                    onDeleteLog = viewModel::deleteScanLog,
                                    onClearResolved = viewModel::clearResolvedUnfoundLogs,
                                    onExportReportCsv = { uri, entries ->
                                        viewModel.exportUnfoundReportCsv(context, uri, entries)
                                    },
                                    onExportReportXlsx = { uri, entries ->
                                        viewModel.exportUnfoundReportXlsx(context, uri, entries)
                                    },
                                    pendingEditUnfoundCode = pendingEditUnfoundCode,
                                    onConsumePendingEditUnfoundCode = { pendingEditUnfoundCode = null },
                                )
                            }
                            TerminalTab.TRANSFER_OUT -> {
                                val catalogProducts = (productsState as? UiState.Success)?.data.orEmpty()
                                val savedBranches = (branchesState as? UiState.Success)?.data.orEmpty()
                                TransferOutTab(
                                    role = role,
                                    settings = settings,
                                    transferOutState = transferOutEntriesState,
                                    transactionsState = transferOutTransactionsState,
                                    catalogProducts = catalogProducts,
                                    savedBranches = savedBranches,
                                    driveService = driveService,
                                    driveAccessToken = driveUi.accessToken,
                                    transferOutDriveUi = transferOutDriveUi,
                                    onSaveEntry = viewModel::saveTransferOutEntry,
                                    onDeleteEntry = viewModel::deleteTransferOutEntry,
                                    onClearAllEntries = viewModel::clearTransferOutEntries,
                                    onExportReportCsv = { uri, entries ->
                                        viewModel.exportTransferOutReportCsv(context, uri, entries)
                                    },
                                    onExportReportXlsx = { uri, entries ->
                                        viewModel.exportTransferOutReportXlsx(context, uri, entries)
                                    },
                                    onLoadDriveFoldersWithToken = viewModel::loadTransferOutDriveFoldersWithToken,
                                    onSelectDriveFolder = viewModel::selectTransferOutDriveLocation,
                                    onCreateDriveFolder = viewModel::createAndSelectTransferOutDriveFolder,
                                    onLinkDriveFolderUrl = viewModel::selectTransferOutDriveFolderByLink,
                                    onLinkDriveFolderLocally = viewModel::linkTransferOutFolderLocally,
                                    onSaveAndSyncTransaction = viewModel::saveAndSyncCurrentTransferOutTransaction,
                                    onSaveAndExportViaSystemPicker = { uri, notes, onDone ->
                                        viewModel.saveAndExportTransactionViaSystemPicker(
                                            context = context,
                                            uri = uri,
                                            notes = notes,
                                            onDone = onDone,
                                        )
                                    },
                                    onSaveTransactionPending = { notes, onDone ->
                                        viewModel.saveCurrentTransferOutTransactionPending(
                                            notes = notes,
                                            onDone = onDone,
                                        )
                                    },
                                    onSyncSavedTransaction = viewModel::syncSavedTransactionToDrive,
                                    onDeleteSavedTransaction = viewModel::deleteSavedTransferOutTransaction,
                                    onNotify = viewModel::postBanner,
                                )
                            }
                            TerminalTab.INVENTORY -> {
                                val catalogProducts = (productsState as? UiState.Success)?.data.orEmpty()
                                val savedBranches = (branchesState as? UiState.Success)?.data.orEmpty()
                                InventoryTab(
                                    role = role,
                                    settings = settings,
                                    adjustmentsState = itemAdjustmentsState,
                                    catalogProducts = catalogProducts,
                                    savedBranches = savedBranches,
                                    onSaveEntry = viewModel::saveItemAdjustment,
                                    onDeleteEntry = viewModel::deleteItemAdjustment,
                                    onClearAllEntries = viewModel::clearItemAdjustments,
                                    onExportReportCsv = { uri, entries ->
                                        viewModel.exportItemAdjustmentReportCsv(context, uri, entries)
                                    },
                                    onExportReportXlsx = { uri, entries ->
                                        viewModel.exportItemAdjustmentReportXlsx(context, uri, entries)
                                    },
                                )
                            }
                            TerminalTab.DRIVE -> {
                                DriveSyncTab(
                                    role = role,
                                    settings = settings,
                                    driveUi = driveUi,
                                    totalProductCount = totalProductCount,
                                    savedConfigsState = driveConfigsState,
                                    driveService = driveService,
                                    onDriveTokenObtained = viewModel::onDriveTokenObtained,
                                    onRefreshDriveFiles = viewModel::refreshDriveFiles,
                                    onOpenDriveFile = viewModel::openDriveFile,
                                    onLoadPublicSheetUrl = viewModel::loadPublicSheetUrl,
                                    onOpenLocalDocument = { uri ->
                                        viewModel.loadLocalDocumentUri(context, uri)
                                    },
                                    onSelectWorkbookTab = viewModel::selectWorkbookTab,
                                    onSetImportMode = viewModel::setImportMode,
                                    onUpdateMapping = viewModel::updateColumnMapping,
                                    onUpdateAccountMapping = viewModel::updateAccountMapping,
                                    onCommitSync = viewModel::commitWorkbookSync,
                                    onClearWorkbook = viewModel::clearActiveWorkbook,
                                    onResyncConfig = viewModel::resyncSavedConfig,
                                    onSyncMasterDataWithToken = viewModel::syncMasterDataWithToken,
                                    onDeleteConfig = viewModel::deleteDriveConfig,
                                    onPreviewUploadFormat = viewModel::loadItemUploadFormatTemplate,
                                    onExportXlsx = { uri, includeExisting ->
                                        viewModel.exportWorksheetXlsx(context, uri, includeExisting)
                                    },
                                    onExportCsv = { uri, includeExisting ->
                                        viewModel.exportWorksheetCsv(context, uri, includeExisting)
                                    },
                                    onNotify = viewModel::postBanner,
                                )
                            }
                            TerminalTab.ADMIN -> {
                                AdminTab(
                                    activeStaff = activeStaff,
                                    settings = settings,
                                    totalProductCount = totalProductCount,
                                    themeMode = themeMode,
                                    onSelectThemeMode = onSelectThemeMode,
                                    showAdminUnitCost = showAdminUnitCost,
                                    onSetShowAdminUnitCost = onSetShowAdminUnitCost,
                                    staffState = staffState,
                                    branchesState = branchesState,
                                    auditLogsState = auditLogsState,
                                    driveConfigsState = driveConfigsState,
                                    driveUi = driveUi,
                                    driveService = driveService,
                                    onSyncMasterData = viewModel::resyncSavedConfig,
                                    onSyncMasterDataWithToken = viewModel::syncMasterDataWithToken,
                                    onOpenLocalDocument = { uri ->
                                        viewModel.loadLocalDocumentUri(context, uri)
                                        if (availableTabs.contains(TerminalTab.DRIVE)) {
                                            currentTab = TerminalTab.DRIVE
                                        }
                                    },
                                    onNavigateToDriveSync = {
                                        if (availableTabs.contains(TerminalTab.DRIVE)) {
                                            currentTab = TerminalTab.DRIVE
                                        }
                                    },
                                    onNotify = viewModel::postBanner,
                                    onSaveSettings = viewModel::saveWorkspaceSettings,
                                    onSaveStaff = viewModel::saveStaffMember,
                                    onDeleteStaff = viewModel::deleteStaffMember,
                                    onSaveBranch = viewModel::saveBranch,
                                    onDeleteBranch = viewModel::deleteBranch,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showScanner) {
        val currentProducts = (productsState as? UiState.Success)?.data.orEmpty()
        BarcodeScannerDialog(
            products = currentProducts,
            role = role,
            settings = settings,
            showAdminUnitCost = showAdminUnitCost && role.canViewUnitCost,
            captureOnly = false,
            onBarcodeScanned = viewModel::recordBarcodeScan,
            onApplyToSearch = { query ->
                viewModel.setSearchQuery(query)
                currentTab = TerminalTab.INQUIRY
            },
            onCreateProductWithBarcode = if (role.canManageCatalog) {
                { code ->
                    pendingCreateBarcode = code
                    currentTab = TerminalTab.INQUIRY
                }
            } else {
                null
            },
            onOpenUnfoundLogDetails = { code ->
                pendingEditUnfoundCode = code
                currentTab = TerminalTab.SCAN_LOG
            },
            onDismiss = { showScanner = false },
        )
    }
}

@Composable
private fun ScanTabIcon(
    tab: TerminalTab,
    selected: Boolean,
    unfoundPendingCount: Int,
    transferOutCount: Int = 0,
    itemAdjustmentCount: Int = 0,
) {
    val iconContent: @Composable () -> Unit = {
        Icon(
            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
            contentDescription = tab.label,
            modifier = Modifier.size(24.dp),
        )
    }
    val badgeCount = when (tab) {
        TerminalTab.SCAN_LOG -> unfoundPendingCount
        TerminalTab.TRANSFER_OUT -> transferOutCount
        TerminalTab.INVENTORY -> itemAdjustmentCount
        else -> 0
    }
    if (badgeCount > 0) {
        BadgedBox(
            badge = {
                Badge {
                    Text(if (badgeCount > 99) "99+" else badgeCount.toString())
                }
            },
        ) {
            iconContent()
        }
    } else {
        iconContent()
    }
}
