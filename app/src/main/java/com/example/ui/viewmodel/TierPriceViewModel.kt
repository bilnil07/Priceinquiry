package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.drive.DriveApiDisabledException
import com.example.data.drive.DriveFileEntry
import com.example.data.drive.DriveFolderEntry
import com.example.data.drive.GoogleDriveService
import com.example.data.model.AuditLogEntry
import com.example.data.model.BarcodeScanLogEntry
import com.example.data.model.BranchEntry
import com.example.data.model.DriveSheetConfig
import com.example.data.model.ItemAdjustmentEntry
import com.example.data.model.ProductItem
import com.example.data.model.StaffMember
import com.example.data.model.StaffRole
import com.example.data.model.TransferOutEntry
import com.example.data.model.TransferOutTransaction
import com.example.data.model.UiState
import com.example.data.model.WorkspaceSettings
import com.example.data.repository.TierPriceRepository
import com.example.data.util.AccountColumnMapping
import com.example.data.util.ColumnMapping
import com.example.data.util.ItemAdjustmentReportGenerator
import com.example.data.util.MappedProductRow
import com.example.data.util.ParsedWorkbook
import com.example.data.util.PinSecurity
import com.example.data.util.SheetTabData
import com.example.data.util.SpreadsheetParser
import com.example.data.util.TransferOutReportGenerator
import com.example.data.util.UnfoundReportGenerator
import com.example.data.util.WorksheetImportMode
import com.example.data.util.WorksheetTemplateGenerator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class DriveSyncUiState(
    val isAuthorized: Boolean = false,
    val accessToken: String? = null,
    val isLoading: Boolean = false,
    val syncProgress: String? = null,
    val driveFiles: List<DriveFileEntry> = emptyList(),
    val activeWorkbook: ParsedWorkbook? = null,
    val activeFileId: String = "",
    val activeMimeType: String = "",
    val selectedTabIndex: Int = 0,
    val importMode: WorksheetImportMode = WorksheetImportMode.PRODUCTS,
    val mapping: ColumnMapping = ColumnMapping(),
    val accountMapping: AccountColumnMapping = AccountColumnMapping(),
    val errorMessage: String? = null,
    val activationUrl: String? = null,
)

data class TransferOutDriveUiState(
    val isBusy: Boolean = false,
    val statusMessage: String? = null,
    val folders: List<DriveFolderEntry> = emptyList(),
    val errorMessage: String? = null,
    val activationUrl: String? = null,
)

class TierPriceViewModel(
    private val repository: TierPriceRepository,
    private val driveService: GoogleDriveService,
    private val currentUserId: String,
    ownerDisplayName: String,
) : ViewModel() {

    private companion object {
        const val TAG = "TierPriceVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }

    init {
        viewModelScope.launch {
            repository.ensureDefaultWorkspaceSeeded(currentUserId, ownerDisplayName)
        }
    }

    private fun <T> Flow<T>.toUiStateFlow(errorLabel: String): StateFlow<UiState<T>> =
        map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                if (error is CancellationException) throw error
                Log.w(TAG, errorLabel, error)
                emit(UiState.Error(error.message ?: errorLabel))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading,
            )

    val settingsState: StateFlow<UiState<WorkspaceSettings?>> =
        repository.observeSettings(currentUserId).toUiStateFlow("Failed to load workspace settings")

    val staffState: StateFlow<UiState<List<StaffMember>>> =
        repository.observeStaff(currentUserId).toUiStateFlow("Failed to load staff profiles")

    val productsState: StateFlow<UiState<List<ProductItem>>> =
        repository.observeProducts(currentUserId).toUiStateFlow("Failed to load products")

    val driveConfigsState: StateFlow<UiState<List<DriveSheetConfig>>> =
        repository.observeDriveConfigs(currentUserId).toUiStateFlow("Failed to load Drive sources")

    val auditLogsState: StateFlow<UiState<List<AuditLogEntry>>> =
        repository.observeAuditLogs(currentUserId).toUiStateFlow("Failed to load audit logs")

    val scanLogsState: StateFlow<UiState<List<BarcodeScanLogEntry>>> =
        repository.observeScanLogs().toUiStateFlow("Failed to load barcode scan log")

    val unfoundPendingCountState: StateFlow<Int> = scanLogsState
        .map { ui ->
            val list = (ui as? UiState.Success)?.data ?: return@map 0
            list.count { !it.matched && !it.resolved }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), 0)

    val transferOutEntriesState: StateFlow<UiState<List<TransferOutEntry>>> =
        repository.observeTransferOutEntries().toUiStateFlow("Failed to load transfer out stocks")

    val transferOutCountState: StateFlow<Int> = transferOutEntriesState
        .map { ui -> (ui as? UiState.Success)?.data?.size ?: 0 }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), 0)

    val transferOutTransactionsState: StateFlow<UiState<List<TransferOutTransaction>>> =
        repository.observeTransferOutTransactions().toUiStateFlow("Failed to load saved transfer transactions")

    val unsyncedTransferOutCountState: StateFlow<Int> = transferOutTransactionsState
        .map { ui ->
            val list = (ui as? UiState.Success)?.data ?: return@map 0
            list.count { !it.isSynced }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), 0)

    val branchesState: StateFlow<UiState<List<BranchEntry>>> =
        repository.observeBranches().toUiStateFlow("Failed to load branches")

    val itemAdjustmentsState: StateFlow<UiState<List<ItemAdjustmentEntry>>> =
        repository.observeItemAdjustments().toUiStateFlow("Failed to load item adjustment records")

    val itemAdjustmentCountState: StateFlow<Int> = itemAdjustmentsState
        .map { ui -> (ui as? UiState.Success)?.data?.size ?: 0 }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), 0)

    private val _activeStaffId = MutableStateFlow<String?>(null)
    val activeStaff: StateFlow<StaffMember?> = combine(staffState, _activeStaffId) { staffUi, selectedId ->
        if (selectedId == null) null
        else (staffUi as? UiState.Success)?.data?.firstOrNull { it.id == selectedId && it.active }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedCategory = MutableStateFlow("All")
    val selectedCategory: StateFlow<String> = _selectedCategory.asStateFlow()

    val categoriesState: StateFlow<List<String>> = productsState
        .map { ui ->
            val items = (ui as? UiState.Success)?.data ?: return@map listOf("All")
            listOf("All") + items
                .map { it.category.ifBlank { "General" } }
                .distinct()
                .sorted()
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), listOf("All"))

    val totalProductCountState: StateFlow<Int> = productsState
        .map { ui -> (ui as? UiState.Success)?.data?.size ?: 0 }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), 0)

    val filteredProductsState: StateFlow<UiState<List<ProductItem>>> = combine(
        productsState,
        _searchQuery,
        _selectedCategory,
    ) { ui, query, category ->
        when (ui) {
            is UiState.Loading -> UiState.Loading
            is UiState.Error -> ui
            is UiState.Success -> {
                val q = query.trim().lowercase()
                if (q.isEmpty() && category == "All") {
                    ui
                } else {
                    val filtered = ui.data.filter { item ->
                        val catMatch = category == "All" ||
                            item.category.ifBlank { "General" }.equals(category, ignoreCase = true)
                        val textMatch = q.isEmpty() ||
                            item.name.lowercase().contains(q) ||
                            item.sku.lowercase().contains(q) ||
                            item.barcode.lowercase().contains(q) ||
                            item.category.lowercase().contains(q) ||
                            item.motherCodes.any { it.lowercase().contains(q) }
                        catMatch && textMatch
                    }
                    UiState.Success(filtered)
                }
            }
        }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    // 0 = All 3 tiers, 1 = Price 1, 2 = Price 2, 3 = Price 3
    private val _selectedPriceFocus = MutableStateFlow(0)
    val selectedPriceFocus: StateFlow<Int> = _selectedPriceFocus.asStateFlow()

    private val _driveUi = MutableStateFlow(DriveSyncUiState())
    val driveUi: StateFlow<DriveSyncUiState> = _driveUi.asStateFlow()

    private val _transferOutDriveUi = MutableStateFlow(TransferOutDriveUiState())
    val transferOutDriveUi: StateFlow<TransferOutDriveUiState> = _transferOutDriveUi.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    fun consumeBanner() {
        _statusBanner.value = null
    }

    fun postBanner(message: String) {
        _statusBanner.value = message
    }

    fun attemptStaffLogin(staff: StaffMember, pinInput: String): String? {
        if (!staff.active) return "This staff account is currently disabled."
        if (!staff.hasPinConfigured) return "Password or PIN is required. Sign in with an Admin-configured account."
        if (!PinSecurity.verifyPin(pinInput, staff.pinHash)) {
            return "Incorrect password or PIN. Please try again."
        }
        activateStaffSession(staff, loginMethod = "profile")
        return null
    }

    fun attemptUsernamePasswordLogin(usernameInput: String, passwordInput: String): String? {
        val cleanUsername = usernameInput.trim()
        val cleanPassword = passwordInput.trim()
        if (cleanUsername.isBlank()) return "Enter your username."
        if (cleanPassword.isBlank()) return "Enter your password."

        val staffList = (staffState.value as? UiState.Success)?.data
            ?: return "Account directory is still loading. Please wait."

        val matched = staffList.firstOrNull { member ->
            member.username.trim().equals(cleanUsername, ignoreCase = true) ||
                member.effectiveUsername.equals(cleanUsername.lowercase(), ignoreCase = true)
        } ?: return "Account '$cleanUsername' is not registered. Sync your worksheet or check your username."

        if (!matched.active) {
            return "This account is currently disabled."
        }
        if (!matched.hasPinConfigured) {
            return "No password is set for '$cleanUsername'. Please contact your Administrator."
        }
        if (!PinSecurity.verifyPin(cleanPassword, matched.pinHash)) {
            return "Incorrect username or password."
        }

        activateStaffSession(matched, loginMethod = "username (@${matched.username.ifBlank { matched.effectiveUsername }})")
        return null
    }

    private fun activateStaffSession(staff: StaffMember, loginMethod: String) {
        _activeStaffId.value = staff.id
        // Reset price focus to an allowed tier for Cashiers
        val settings = (settingsState.value as? UiState.Success)?.data
        if (staff.staffRole == StaffRole.CASHIER && settings != null) {
            if (_selectedPriceFocus.value != 0 &&
                !settings.isLevelAllowedForRole(_selectedPriceFocus.value, StaffRole.CASHIER)
            ) {
                _selectedPriceFocus.value = 0
            }
        }
        viewModelScope.launch {
            repository.logAuditEvent(
                userId = currentUserId,
                actorName = staff.displayName,
                actorRole = staff.staffRole,
                action = "STAFF_LOGIN",
                summary = "${staff.displayName} signed in as ${staff.staffRole.displayTitle} via $loginMethod",
            )
        }
    }

    fun switchStaffSession() {
        _activeStaffId.value = null
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setSelectedCategory(category: String) {
        _selectedCategory.value = category
    }

    fun setSelectedPriceFocus(level: Int) {
        _selectedPriceFocus.value = level.coerceIn(0, 3)
    }

    fun saveProduct(
        existingId: String?,
        sku: String,
        barcode: String,
        name: String,
        category: String,
        unit: String,
        price1: Double,
        price2: Double,
        price3: Double,
        stockQty: Long,
        netCost: Double?,
        motherCodes: List<String>,
        notes: String?,
        onDone: (Boolean, String?) -> Unit,
    ) {
        val actor = activeStaff.value
        if (actor == null || !actor.staffRole.canEditPrices) {
            onDone(false, "Only Administrator or Supervisor can edit catalog prices.")
            return
        }
        viewModelScope.launch {
            val result = repository.upsertProduct(
                userId = currentUserId,
                existingId = existingId,
                sku = sku,
                barcode = barcode,
                name = name,
                category = category,
                unit = unit,
                price1 = price1,
                price2 = price2,
                price3 = price3,
                stockQty = stockQty,
                netCost = netCost,
                motherCodes = motherCodes,
                notes = notes,
            )
            result.onSuccess {
                repository.markUnfoundResolvedForCodes(listOf(sku, barcode) + motherCodes)
                repository.logAuditEvent(
                    userId = currentUserId,
                    actorName = actor.displayName,
                    actorRole = actor.staffRole,
                    action = if (existingId == null) "PRODUCT_CREATE" else "PRICE_UPDATE",
                    summary = "${if (existingId == null) "Added" else "Updated"} $sku ($name) — P1:$price1 P2:$price2 P3:$price3",
                )
                postBanner(if (existingId == null) "Product added" else "Prices updated")
                onDone(true, null)
            }.onFailure { err ->
                onDone(false, err.localizedMessage ?: "Failed to save product")
            }
        }
    }

    fun deleteProduct(product: ProductItem) {
        val actor = activeStaff.value ?: return
        if (!actor.staffRole.canManageCatalog) {
            postBanner("Permission denied: Supervisor or Administrator required.")
            return
        }
        viewModelScope.launch {
            repository.deleteProduct(currentUserId, product.id)
                .onSuccess {
                    repository.logAuditEvent(
                        userId = currentUserId,
                        actorName = actor.displayName,
                        actorRole = actor.staffRole,
                        action = "PRODUCT_DELETE",
                        summary = "Removed ${product.sku} (${product.name})",
                    )
                    postBanner("Deleted ${product.sku}")
                }
                .onFailure { err ->
                    postBanner(err.localizedMessage ?: "Delete failed")
                }
        }
    }

    fun recordBarcodeScan(scannedCode: String, matchedProduct: ProductItem?) {
        val clean = scannedCode.trim()
        if (clean.isEmpty()) return
        val reporter = activeStaff.value?.displayName ?: "Staff"
        viewModelScope.launch {
            repository.recordBarcodeScan(
                scannedCode = clean,
                matchedProduct = matchedProduct,
                reportedBy = reporter,
            )
        }
    }

    fun saveUnfoundScanDetails(
        logId: String,
        expectedName: String,
        expectedCategory: String,
        expectedPrice1: Double?,
        expectedPrice2: Double?,
        expectedPrice3: Double?,
        expectedNetCost: Double?,
        expectedQty: Long?,
        notes: String,
        resolved: Boolean,
        onDone: (Boolean, String?) -> Unit,
    ) {
        val reporter = activeStaff.value?.displayName ?: "Staff"
        viewModelScope.launch {
            repository.updateUnfoundScanDetails(
                logId = logId,
                expectedName = expectedName,
                expectedCategory = expectedCategory,
                expectedPrice1 = expectedPrice1,
                expectedPrice2 = expectedPrice2,
                expectedPrice3 = expectedPrice3,
                expectedNetCost = expectedNetCost,
                expectedQty = expectedQty,
                notes = notes,
                reportedBy = reporter,
                resolved = resolved,
            ).onSuccess {
                postBanner("Saved expected details for unfound item")
                onDone(true, null)
            }.onFailure { err ->
                onDone(false, err.localizedMessage ?: "Failed to save unfound details")
            }
        }
    }

    fun promoteUnfoundToCatalog(
        entry: BarcodeScanLogEntry,
        onDone: (Boolean, String?) -> Unit,
    ) {
        val actor = activeStaff.value
        if (actor == null || !actor.staffRole.canManageCatalog) {
            onDone(false, "Administrator or Supervisor required to add items to catalog.")
            return
        }
        val cleanName = entry.expectedName.trim()
        if (cleanName.isEmpty()) {
            onDone(false, "Please input the expected item description before adding to catalog.")
            return
        }
        val price1 = entry.expectedPrice1
        if (price1 == null || price1 < 0.0) {
            onDone(false, "Please input expected Price #1 before adding to catalog.")
            return
        }
        val price2 = entry.expectedPrice2 ?: price1
        val price3 = entry.expectedPrice3 ?: price2
        val qty = entry.expectedQty ?: 0L
        viewModelScope.launch {
            repository.upsertProduct(
                userId = currentUserId,
                existingId = null,
                sku = entry.scannedCode,
                barcode = entry.scannedCode,
                name = cleanName,
                category = entry.expectedCategory.ifBlank { "General" },
                unit = "pc",
                price1 = price1,
                price2 = price2,
                price3 = price3,
                stockQty = qty,
                netCost = entry.expectedNetCost,
                motherCodes = emptyList(),
                notes = entry.notes.takeIf { it.isNotBlank() },
            ).onSuccess {
                repository.markUnfoundResolvedForCodes(listOf(entry.scannedCode))
                repository.logAuditEvent(
                    userId = currentUserId,
                    actorName = actor.displayName,
                    actorRole = actor.staffRole,
                    action = "UNFOUND_PROMOTE",
                    summary = "Added unfound barcode ${entry.scannedCode} as $cleanName",
                )
                postBanner("Added $cleanName to catalog and marked resolved")
                onDone(true, null)
            }.onFailure { err ->
                onDone(false, err.localizedMessage ?: "Failed to add item to catalog")
            }
        }
    }

    fun deleteScanLog(entry: BarcodeScanLogEntry) {
        viewModelScope.launch {
            repository.deleteScanLog(entry.id)
                .onSuccess { postBanner("Removed scan log for ${entry.scannedCode}") }
                .onFailure { err -> postBanner(err.localizedMessage ?: "Failed to remove scan log") }
        }
    }

    fun clearResolvedUnfoundLogs() {
        viewModelScope.launch {
            repository.clearResolvedUnfoundLogs()
                .onSuccess { postBanner("Cleared resolved unfound items") }
                .onFailure { err -> postBanner(err.localizedMessage ?: "Failed to clear resolved items") }
        }
    }

    fun exportUnfoundReportCsv(context: Context, uri: Uri, entries: List<BarcodeScanLogEntry>) {
        val actor = activeStaff.value
        viewModelScope.launch {
            try {
                val unfoundCount = withContext(Dispatchers.IO) {
                    val unfound = entries.filter { !it.matched }
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        UnfoundReportGenerator.writeCsv(out, unfound)
                    } ?: throw IllegalStateException("Could not open output file.")
                    unfound.size
                }
                if (actor != null) {
                    repository.logAuditEvent(
                        userId = currentUserId,
                        actorName = actor.displayName,
                        actorRole = actor.staffRole,
                        action = "UNFOUND_REPORT",
                        summary = "Exported Unfound Items .csv report ($unfoundCount items)",
                    )
                }
                postBanner("Saved unfound items report (.csv, $unfoundCount items)")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                postBanner(e.localizedMessage ?: "Failed to save .csv report")
            }
        }
    }

    fun exportUnfoundReportXlsx(context: Context, uri: Uri, entries: List<BarcodeScanLogEntry>) {
        val actor = activeStaff.value
        viewModelScope.launch {
            try {
                val unfoundCount = withContext(Dispatchers.IO) {
                    val unfound = entries.filter { !it.matched }
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        UnfoundReportGenerator.writeXlsx(out, unfound)
                    } ?: throw IllegalStateException("Could not open output file.")
                    unfound.size
                }
                if (actor != null) {
                    repository.logAuditEvent(
                        userId = currentUserId,
                        actorName = actor.displayName,
                        actorRole = actor.staffRole,
                        action = "UNFOUND_REPORT",
                        summary = "Exported Unfound Items .xlsx report ($unfoundCount items)",
                    )
                }
                postBanner("Saved unfound items report (.xlsx, $unfoundCount items)")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                postBanner(e.localizedMessage ?: "Failed to save .xlsx report")
            }
        }
    }

    fun saveTransferOutEntry(
        existingId: String?,
        ndc: String,
        description: String,
        quantity: Long,
        cost: Double,
        transferToBranchName: String,
        notes: String,
        onDone: (Boolean, String?) -> Unit,
    ) {
        val actor = activeStaff.value
        val staffName = actor?.displayName ?: "Staff"
        viewModelScope.launch {
            repository.upsertTransferOutEntry(
                existingId = existingId,
                ndc = ndc,
                description = description,
                quantity = quantity,
                cost = cost,
                transferToBranchName = transferToBranchName,
                transferredBy = staffName,
                notes = notes,
            ).onSuccess { saved ->
                if (actor != null) {
                    repository.logAuditEvent(
                        userId = currentUserId,
                        actorName = actor.displayName,
                        actorRole = actor.staffRole,
                        action = if (existingId == null) "TRANSFER_OUT_ADD" else "TRANSFER_OUT_EDIT",
                        summary = "${if (existingId == null) "Added" else "Updated"} transfer out ${saved.ndc} (${saved.quantity}x) -> ${saved.transferToBranchName}",
                    )
                }
                postBanner(
                    if (existingId == null) "Added ${saved.description} to Transfer Out Stocks"
                    else "Updated ${saved.description}"
                )
                onDone(true, null)
            }.onFailure { err ->
                onDone(false, err.localizedMessage ?: "Failed to save transfer out entry")
            }
        }
    }

    fun deleteTransferOutEntry(entry: TransferOutEntry) {
        viewModelScope.launch {
            repository.deleteTransferOutEntry(entry.id)
                .onSuccess { postBanner("Removed ${entry.description} from Transfer Out Stocks") }
                .onFailure { err -> postBanner(err.localizedMessage ?: "Failed to remove transfer out entry") }
        }
    }

    fun clearTransferOutEntries() {
        val actor = activeStaff.value
        viewModelScope.launch {
            repository.clearTransferOutEntries()
                .onSuccess {
                    if (actor != null) {
                        repository.logAuditEvent(
                            userId = currentUserId,
                            actorName = actor.displayName,
                            actorRole = actor.staffRole,
                            action = "TRANSFER_OUT_CLEAR",
                            summary = "Cleared all Transfer Out Stocks items",
                        )
                    }
                    postBanner("Cleared Transfer Out Stocks list")
                }
                .onFailure { err -> postBanner(err.localizedMessage ?: "Failed to clear transfer out entries") }
        }
    }

    fun exportTransferOutReportCsv(
        context: Context,
        uri: Uri,
        entries: List<TransferOutEntry>,
    ) {
        val actor = activeStaff.value
        val includeCost = actor?.staffRole?.canViewTransferCost ?: false
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        TransferOutReportGenerator.writeCsv(out, entries, includeCost = includeCost)
                    } ?: throw IllegalStateException("Could not open output file.")
                }
                if (actor != null) {
                    repository.logAuditEvent(
                        userId = currentUserId,
                        actorName = actor.displayName,
                        actorRole = actor.staffRole,
                        action = "TRANSFER_OUT_REPORT",
                        summary = "Exported Transfer Out Stocks .csv report (${entries.size} items)",
                    )
                }
                postBanner("Saved Transfer Out report (.csv, ${entries.size} items)")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                postBanner(e.localizedMessage ?: "Failed to save .csv report")
            }
        }
    }

    fun exportTransferOutReportXlsx(
        context: Context,
        uri: Uri,
        entries: List<TransferOutEntry>,
    ) {
        val actor = activeStaff.value
        val includeCost = actor?.staffRole?.canViewTransferCost ?: false
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        TransferOutReportGenerator.writeXlsx(out, entries, includeCost = includeCost)
                    } ?: throw IllegalStateException("Could not open output file.")
                }
                if (actor != null) {
                    repository.logAuditEvent(
                        userId = currentUserId,
                        actorName = actor.displayName,
                        actorRole = actor.staffRole,
                        action = "TRANSFER_OUT_REPORT",
                        summary = "Exported Transfer Out Stocks .xlsx report (${entries.size} items)",
                    )
                }
                postBanner("Saved Transfer Out report (.xlsx, ${entries.size} items)")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                postBanner(e.localizedMessage ?: "Failed to save .xlsx report")
            }
        }
    }

    private fun extractActivationUrl(error: Throwable): String? =
        (error as? DriveApiDisabledException)?.activationUrl
            ?: GoogleDriveService.parseApiActivationUrl(error.message.orEmpty())

    fun clearTransferOutDriveError() {
        _transferOutDriveUi.update { it.copy(errorMessage = null, activationUrl = null) }
    }

    fun loadTransferOutDriveFoldersWithToken(token: String) {
        _driveUi.update {
            it.copy(isAuthorized = true, accessToken = token, errorMessage = null, activationUrl = null)
        }
        _transferOutDriveUi.update {
            it.copy(
                isBusy = true,
                statusMessage = "Loading Google Drive folders…",
                errorMessage = null,
                activationUrl = null,
            )
        }
        viewModelScope.launch {
            try {
                val folders = driveService.listDriveFolders(token)
                _transferOutDriveUi.update {
                    it.copy(isBusy = false, statusMessage = null, folders = folders, activationUrl = null)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _transferOutDriveUi.update {
                    it.copy(
                        isBusy = false,
                        statusMessage = null,
                        errorMessage = e.localizedMessage ?: "Failed to load Google Drive folders",
                        activationUrl = extractActivationUrl(e),
                    )
                }
            }
        }
    }

    fun selectTransferOutDriveLocation(folderId: String, folderName: String) {
        val actor = activeStaff.value
        _transferOutDriveUi.update { it.copy(errorMessage = null, activationUrl = null) }
        viewModelScope.launch {
            repository.updateTransferOutDriveLocation(
                userId = currentUserId,
                folderId = folderId,
                folderName = folderName,
            ).onSuccess {
                if (actor != null) {
                    repository.logAuditEvent(
                        userId = currentUserId,
                        actorName = actor.displayName,
                        actorRole = actor.staffRole,
                        action = "TRANSFER_OUT_DRIVE_LOC",
                        summary = "Set Transfer Out Google Drive location to '$folderName'",
                    )
                }
                postBanner("Transfer Out Drive location set to '$folderName'")
            }.onFailure { err ->
                postBanner(err.localizedMessage ?: "Failed to save Drive location")
            }
        }
    }

    fun createAndSelectTransferOutDriveFolder(
        token: String,
        folderName: String,
        onDone: (Boolean, String?) -> Unit,
    ) {
        _driveUi.update {
            it.copy(isAuthorized = true, accessToken = token, errorMessage = null, activationUrl = null)
        }
        val cleanName = folderName.trim().ifBlank { "Knopper Transfer Out" }
        _transferOutDriveUi.update {
            it.copy(
                isBusy = true,
                statusMessage = "Creating folder '$cleanName' in Google Drive…",
                errorMessage = null,
                activationUrl = null,
            )
        }
        viewModelScope.launch {
            try {
                val created = driveService.createDriveFolder(token, cleanName)
                val folders = runCatching { driveService.listDriveFolders(token) }.getOrDefault(listOf(created))
                repository.updateTransferOutDriveLocation(currentUserId, created.id, created.name).getOrThrow()
                val actor = activeStaff.value
                if (actor != null) {
                    repository.logAuditEvent(
                        userId = currentUserId,
                        actorName = actor.displayName,
                        actorRole = actor.staffRole,
                        action = "TRANSFER_OUT_DRIVE_LOC",
                        summary = "Created & linked Google Drive folder '${created.name}'",
                    )
                }
                _transferOutDriveUi.update {
                    it.copy(isBusy = false, statusMessage = null, folders = folders, activationUrl = null)
                }
                postBanner("Created & linked Drive folder '${created.name}'")
                onDone(true, null)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = e.localizedMessage ?: "Failed to create Google Drive folder"
                _transferOutDriveUi.update {
                    it.copy(
                        isBusy = false,
                        statusMessage = null,
                        errorMessage = msg,
                        activationUrl = extractActivationUrl(e),
                    )
                }
                onDone(false, msg)
            }
        }
    }

    fun selectTransferOutDriveFolderByLink(
        token: String,
        urlOrId: String,
        onDone: (Boolean, String?) -> Unit,
    ) {
        _driveUi.update {
            it.copy(isAuthorized = true, accessToken = token, errorMessage = null, activationUrl = null)
        }
        val folderId = driveService.extractDriveFolderId(urlOrId)
        if (folderId.isNullOrBlank()) {
            onDone(false, "Could not find a valid Google Drive folder ID in that link.")
            return
        }
        _transferOutDriveUi.update {
            it.copy(
                isBusy = true,
                statusMessage = "Verifying Google Drive folder…",
                errorMessage = null,
                activationUrl = null,
            )
        }
        viewModelScope.launch {
            try {
                val folder = driveService.getFolderMetadata(token, folderId)
                repository.updateTransferOutDriveLocation(currentUserId, folder.id, folder.name).getOrThrow()
                _transferOutDriveUi.update {
                    it.copy(isBusy = false, statusMessage = null, activationUrl = null)
                }
                postBanner("Linked Google Drive location '${folder.name}'")
                onDone(true, null)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = e.localizedMessage ?: "Could not access that Google Drive folder"
                _transferOutDriveUi.update {
                    it.copy(
                        isBusy = false,
                        statusMessage = null,
                        errorMessage = msg,
                        activationUrl = extractActivationUrl(e),
                    )
                }
                onDone(false, msg)
            }
        }
    }

    fun linkTransferOutFolderLocally(
        urlOrId: String,
        onDone: (Boolean, String?) -> Unit,
    ) {
        val folderId = driveService.extractDriveFolderId(urlOrId)
        if (folderId.isNullOrBlank()) {
            onDone(false, "Paste a valid Google Drive folder URL or folder ID first.")
            return
        }
        val label = "Drive Folder (${folderId.take(10)}…)"
        _transferOutDriveUi.update { it.copy(errorMessage = null, activationUrl = null) }
        selectTransferOutDriveLocation(folderId, label)
        onDone(true, null)
    }

    fun saveAndSyncCurrentTransferOutTransaction(
        notes: String = "",
        accessTokenOverride: String? = null,
        onDone: (synced: Boolean, savedTxn: TransferOutTransaction?, errorMsg: String?) -> Unit,
    ) {
        val entries = (transferOutEntriesState.value as? UiState.Success)?.data.orEmpty()
        if (entries.isEmpty()) {
            onDone(false, null, "Add at least one stock item before saving this transaction.")
            return
        }
        val token = accessTokenOverride ?: _driveUi.value.accessToken
        if (token.isNullOrBlank()) {
            onDone(false, null, "Google Drive authorization required to sync this transaction.")
            return
        }
        _driveUi.update { it.copy(isAuthorized = true, accessToken = token, errorMessage = null) }
        val actor = activeStaff.value
        val staffName = actor?.displayName ?: "Staff"
        val includeCost = actor?.staffRole?.canViewTransferCost ?: false
        val settings = (settingsState.value as? UiState.Success)?.data ?: WorkspaceSettings()

        _transferOutDriveUi.update {
            it.copy(
                isBusy = true,
                statusMessage = "Saving & syncing transaction to Google Drive…",
                errorMessage = null,
                activationUrl = null,
            )
        }
        viewModelScope.launch {
            try {
                val now = System.currentTimeMillis()
                val refCode = "TXN-${SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date(now))}"

                var targetFolderId = settings.transferOutDriveFolderId
                    ?.takeUnless { it == GoogleDriveService.SYSTEM_PICKER_FOLDER_ID }
                var targetFolderName = if (targetFolderId == null) null else settings.transferOutDriveFolderName
                if (targetFolderId.isNullOrBlank()) {
                    _transferOutDriveUi.update {
                        it.copy(statusMessage = "Setting up 'Knopper Transfer Out' folder in Google Drive…")
                    }
                    val folder = driveService.getOrCreateDriveFolder(token, "Knopper Transfer Out")
                    targetFolderId = folder.id
                    targetFolderName = folder.name
                    repository.updateTransferOutDriveLocation(currentUserId, targetFolderId, targetFolderName)
                }

                val branchSlug = entries
                    .map { it.transferToBranchName.trim() }
                    .filter { it.isNotEmpty() }
                    .distinct()
                    .firstOrNull()
                    ?.replace(Regex("[^a-zA-Z0-9_-]+"), "_")
                    ?.trim('_')
                    ?.take(28)
                    ?.takeIf { it.isNotEmpty() }

                val fileName = if (branchSlug != null) {
                    "Knopper_Transfer_Out_${refCode}_$branchSlug.xlsx"
                } else {
                    "Knopper_Transfer_Out_$refCode.xlsx"
                }

                val xlsxBytes = withContext(Dispatchers.Default) {
                    TransferOutReportGenerator.buildXlsxBytes(
                        entries = entries,
                        includeCost = includeCost,
                        sheetName = refCode.take(31),
                    )
                }

                _transferOutDriveUi.update {
                    it.copy(statusMessage = "Uploading $fileName to Google Drive…")
                }
                val uploaded = driveService.uploadFileToDriveFolder(
                    accessToken = token,
                    folderId = targetFolderId,
                    fileName = fileName,
                    mimeType = DriveFileEntry.MIME_XLSX,
                    bytes = xlsxBytes,
                )

                val savedTxn = repository.saveTransferOutTransactionFromEntries(
                    referenceCode = refCode,
                    entries = entries,
                    createdBy = staffName,
                    notes = notes,
                    driveFolderId = targetFolderId,
                    driveFolderName = targetFolderName,
                    driveFileId = uploaded.id,
                    driveFileName = uploaded.name,
                    syncStatus = TransferOutTransaction.SYNC_STATUS_SYNCED,
                    syncError = null,
                    syncedAtMillis = now,
                    clearDraftEntries = true,
                    createdAtMillis = now,
                ).getOrThrow()

                if (actor != null) {
                    repository.logAuditEvent(
                        userId = currentUserId,
                        actorName = actor.displayName,
                        actorRole = actor.staffRole,
                        action = "TRANSFER_OUT_SYNC",
                        summary = "Saved & synced $refCode (${savedTxn.itemCount} items, ${savedTxn.totalQuantity} qty) to Drive '${targetFolderName ?: "My Drive"}'",
                    )
                }

                _transferOutDriveUi.update {
                    it.copy(isBusy = false, statusMessage = null, errorMessage = null, activationUrl = null)
                }
                postBanner("Saved & synced $refCode to Google Drive (${targetFolderName ?: "My Drive"})")
                onDone(true, savedTxn, null)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = e.localizedMessage ?: "Failed to sync transaction to Google Drive"
                _transferOutDriveUi.update {
                    it.copy(
                        isBusy = false,
                        statusMessage = null,
                        errorMessage = msg,
                        activationUrl = extractActivationUrl(e),
                    )
                }
                onDone(false, null, msg)
            }
        }
    }

    fun saveAndExportTransactionViaSystemPicker(
        context: Context,
        uri: Uri,
        notes: String = "",
        onDone: (Boolean, TransferOutTransaction?, String?) -> Unit,
    ) {
        val entries = (transferOutEntriesState.value as? UiState.Success)?.data.orEmpty()
        if (entries.isEmpty()) {
            onDone(false, null, "Add at least one stock item before saving this transaction.")
            return
        }
        val actor = activeStaff.value
        val staffName = actor?.displayName ?: "Staff"
        val includeCost = actor?.staffRole?.canViewTransferCost ?: false

        _transferOutDriveUi.update {
            it.copy(
                isBusy = true,
                statusMessage = "Saving Transfer Out spreadsheet to chosen Drive / Files location…",
                errorMessage = null,
                activationUrl = null,
            )
        }
        viewModelScope.launch {
            try {
                val now = System.currentTimeMillis()
                val refCode = "TXN-${SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date(now))}"

                val fileName = withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        TransferOutReportGenerator.writeXlsx(
                            outputStream = out,
                            entries = entries,
                            includeCost = includeCost,
                            sheetName = refCode.take(31),
                        )
                    } ?: throw IllegalStateException("Could not open selected destination file.")
                    resolveDisplayName(context, uri).ifBlank { "Knopper_Transfer_Out_$refCode.xlsx" }
                }

                val savedTxn = repository.saveTransferOutTransactionFromEntries(
                    referenceCode = refCode,
                    entries = entries,
                    createdBy = staffName,
                    notes = notes,
                    driveFolderId = GoogleDriveService.SYSTEM_PICKER_FOLDER_ID,
                    driveFolderName = "Drive / Files Picker",
                    driveFileId = uri.toString(),
                    driveFileName = fileName,
                    syncStatus = TransferOutTransaction.SYNC_STATUS_SYNCED,
                    syncError = null,
                    syncedAtMillis = now,
                    clearDraftEntries = true,
                    createdAtMillis = now,
                ).getOrThrow()

                if (actor != null) {
                    repository.logAuditEvent(
                        userId = currentUserId,
                        actorName = actor.displayName,
                        actorRole = actor.staffRole,
                        action = "TRANSFER_OUT_SYNC",
                        summary = "Saved & exported $refCode (${savedTxn.itemCount} items, ${savedTxn.totalQuantity} qty) as '$fileName'",
                    )
                }
                _transferOutDriveUi.update {
                    it.copy(isBusy = false, statusMessage = null, errorMessage = null, activationUrl = null)
                }
                postBanner("Saved & exported $refCode ($fileName)")
                onDone(true, savedTxn, null)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = e.localizedMessage ?: "Failed to save transaction to selected location"
                _transferOutDriveUi.update {
                    it.copy(isBusy = false, statusMessage = null, errorMessage = msg)
                }
                onDone(false, null, msg)
            }
        }
    }

    fun saveCurrentTransferOutTransactionPending(
        notes: String = "",
        syncError: String? = null,
        onDone: (Boolean, TransferOutTransaction?, String?) -> Unit,
    ) {
        val entries = (transferOutEntriesState.value as? UiState.Success)?.data.orEmpty()
        if (entries.isEmpty()) {
            onDone(false, null, "Add at least one stock item first.")
            return
        }
        val actor = activeStaff.value
        val staffName = actor?.displayName ?: "Staff"
        val settings = (settingsState.value as? UiState.Success)?.data ?: WorkspaceSettings()
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val refCode = "TXN-${SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date(now))}"
            repository.saveTransferOutTransactionFromEntries(
                referenceCode = refCode,
                entries = entries,
                createdBy = staffName,
                notes = notes,
                driveFolderId = settings.transferOutDriveFolderId,
                driveFolderName = settings.transferOutDriveFolderName,
                syncStatus = TransferOutTransaction.SYNC_STATUS_PENDING,
                syncError = syncError ?: "Not synced to Google Drive yet",
                syncedAtMillis = null,
                clearDraftEntries = true,
                createdAtMillis = now,
            ).onSuccess { saved ->
                if (actor != null) {
                    repository.logAuditEvent(
                        userId = currentUserId,
                        actorName = actor.displayName,
                        actorRole = actor.staffRole,
                        action = "TRANSFER_OUT_SAVE_LOCAL",
                        summary = "Saved $refCode locally (pending Google Drive sync)",
                    )
                }
                postBanner("Saved $refCode locally — sync to Google Drive before starting a new transaction")
                onDone(true, saved, null)
            }.onFailure { err ->
                onDone(false, null, err.localizedMessage ?: "Failed to save transaction")
            }
        }
    }

    fun syncSavedTransactionToDrive(
        transaction: TransferOutTransaction,
        accessTokenOverride: String? = null,
        onDone: (Boolean, String?) -> Unit = { _, _ -> },
    ) {
        val token = accessTokenOverride ?: _driveUi.value.accessToken
        if (token.isNullOrBlank()) {
            onDone(false, "Google Drive authorization required.")
            return
        }
        _driveUi.update { it.copy(isAuthorized = true, accessToken = token, errorMessage = null) }
        val actor = activeStaff.value
        val includeCost = actor?.staffRole?.canViewTransferCost ?: false
        val settings = (settingsState.value as? UiState.Success)?.data ?: WorkspaceSettings()

        _transferOutDriveUi.update {
            it.copy(
                isBusy = true,
                statusMessage = "Syncing ${transaction.referenceCode} to Google Drive…",
                errorMessage = null,
                activationUrl = null,
            )
        }
        viewModelScope.launch {
            try {
                var targetFolderId = (settings.transferOutDriveFolderId ?: transaction.driveFolderId)
                    ?.takeUnless { it == GoogleDriveService.SYSTEM_PICKER_FOLDER_ID }
                var targetFolderName = if (targetFolderId == null) {
                    null
                } else {
                    settings.transferOutDriveFolderName ?: transaction.driveFolderName
                }
                if (targetFolderId.isNullOrBlank()) {
                    val folder = driveService.getOrCreateDriveFolder(token, "Knopper Transfer Out")
                    targetFolderId = folder.id
                    targetFolderName = folder.name
                    repository.updateTransferOutDriveLocation(currentUserId, targetFolderId, targetFolderName)
                }

                val fileName = transaction.driveFileName?.takeIf { it.isNotBlank() }
                    ?: "Knopper_Transfer_Out_${transaction.referenceCode}.xlsx"

                val xlsxBytes = withContext(Dispatchers.Default) {
                    TransferOutReportGenerator.buildXlsxBytes(
                        entries = transaction.items,
                        includeCost = includeCost,
                        sheetName = transaction.referenceCode.take(31),
                    )
                }
                val uploaded = driveService.uploadFileToDriveFolder(
                    accessToken = token,
                    folderId = targetFolderId,
                    fileName = fileName,
                    mimeType = DriveFileEntry.MIME_XLSX,
                    bytes = xlsxBytes,
                    existingFileId = transaction.driveFileId,
                )

                val syncedAt = System.currentTimeMillis()
                repository.updateTransferOutTransactionSyncResult(
                    transactionId = transaction.id,
                    syncStatus = TransferOutTransaction.SYNC_STATUS_SYNCED,
                    driveFolderId = targetFolderId,
                    driveFolderName = targetFolderName,
                    driveFileId = uploaded.id,
                    driveFileName = uploaded.name,
                    syncError = null,
                    syncedAtMillis = syncedAt,
                ).getOrThrow()

                if (actor != null) {
                    repository.logAuditEvent(
                        userId = currentUserId,
                        actorName = actor.displayName,
                        actorRole = actor.staffRole,
                        action = "TRANSFER_OUT_SYNC",
                        summary = "Synced ${transaction.referenceCode} to Google Drive '${targetFolderName ?: "My Drive"}'",
                    )
                }
                _transferOutDriveUi.update {
                    it.copy(isBusy = false, statusMessage = null, errorMessage = null, activationUrl = null)
                }
                postBanner("Synced ${transaction.referenceCode} to Google Drive")
                onDone(true, null)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = e.localizedMessage ?: "Failed to sync ${transaction.referenceCode} to Google Drive"
                repository.updateTransferOutTransactionSyncResult(
                    transactionId = transaction.id,
                    syncStatus = TransferOutTransaction.SYNC_STATUS_FAILED,
                    driveFolderId = transaction.driveFolderId,
                    driveFolderName = transaction.driveFolderName,
                    driveFileId = transaction.driveFileId,
                    driveFileName = transaction.driveFileName,
                    syncError = msg,
                    syncedAtMillis = transaction.syncedAtMillis,
                )
                _transferOutDriveUi.update {
                    it.copy(
                        isBusy = false,
                        statusMessage = null,
                        errorMessage = msg,
                        activationUrl = extractActivationUrl(e),
                    )
                }
                onDone(false, msg)
            }
        }
    }

    fun deleteSavedTransferOutTransaction(transaction: TransferOutTransaction) {
        viewModelScope.launch {
            repository.deleteTransferOutTransaction(transaction.id)
                .onSuccess { postBanner("Removed ${transaction.referenceCode} from history") }
                .onFailure { err -> postBanner(err.localizedMessage ?: "Failed to remove transaction") }
        }
    }

    fun saveItemAdjustment(
        existingId: String?,
        nbc: String,
        description: String,
        posQty: Long,
        actualQty: Long,
        branchName: String,
        remarks: String,
        onDone: (Boolean, String?) -> Unit,
    ) {
        val actor = activeStaff.value
        val staffName = actor?.displayName ?: "Staff"
        viewModelScope.launch {
            repository.upsertItemAdjustment(
                existingId = existingId,
                nbc = nbc,
                description = description,
                posQty = posQty,
                actualQty = actualQty,
                branchName = branchName,
                remarks = remarks,
                adjustedBy = staffName,
            ).onSuccess { saved ->
                if (actor != null) {
                    val diff = saved.variance
                    val diffText = if (diff > 0) "+$diff" else diff.toString()
                    repository.logAuditEvent(
                        userId = currentUserId,
                        actorName = actor.displayName,
                        actorRole = actor.staffRole,
                        action = if (existingId == null) "INVENTORY_ADJUST_ADD" else "INVENTORY_ADJUST_EDIT",
                        summary = "${if (existingId == null) "Recorded" else "Updated"} adjustment ${saved.nbc} (${saved.posQty} -> ${saved.actualQty}, $diffText) @ ${saved.branchName}",
                    )
                }
                postBanner(
                    if (existingId == null) "Saved adjustment for ${saved.description}"
                    else "Updated adjustment for ${saved.description}"
                )
                onDone(true, null)
            }.onFailure { err ->
                onDone(false, err.localizedMessage ?: "Failed to save adjustment record")
            }
        }
    }

    fun deleteItemAdjustment(entry: ItemAdjustmentEntry) {
        viewModelScope.launch {
            repository.deleteItemAdjustment(entry.id)
                .onSuccess { postBanner("Removed ${entry.description} from Item Adjustment Record") }
                .onFailure { err -> postBanner(err.localizedMessage ?: "Failed to remove adjustment record") }
        }
    }

    fun clearItemAdjustments() {
        val actor = activeStaff.value
        viewModelScope.launch {
            repository.clearItemAdjustments()
                .onSuccess {
                    if (actor != null) {
                        repository.logAuditEvent(
                            userId = currentUserId,
                            actorName = actor.displayName,
                            actorRole = actor.staffRole,
                            action = "INVENTORY_ADJUST_CLEAR",
                            summary = "Cleared all Item Adjustment Records",
                        )
                    }
                    postBanner("Cleared Item Adjustment Record list")
                }
                .onFailure { err -> postBanner(err.localizedMessage ?: "Failed to clear adjustment records") }
        }
    }

    fun exportItemAdjustmentReportCsv(
        context: Context,
        uri: Uri,
        entries: List<ItemAdjustmentEntry>,
    ) {
        val actor = activeStaff.value
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        ItemAdjustmentReportGenerator.writeCsv(out, entries)
                    } ?: throw IllegalStateException("Could not open output file.")
                }
                if (actor != null) {
                    repository.logAuditEvent(
                        userId = currentUserId,
                        actorName = actor.displayName,
                        actorRole = actor.staffRole,
                        action = "INVENTORY_ADJUST_REPORT",
                        summary = "Exported Item Adjustment Record .csv report (${entries.size} items)",
                    )
                }
                postBanner("Saved Item Adjustment report (.csv, ${entries.size} items)")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                postBanner(e.localizedMessage ?: "Failed to save .csv report")
            }
        }
    }

    fun exportItemAdjustmentReportXlsx(
        context: Context,
        uri: Uri,
        entries: List<ItemAdjustmentEntry>,
    ) {
        val actor = activeStaff.value
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        ItemAdjustmentReportGenerator.writeXlsx(out, entries)
                    } ?: throw IllegalStateException("Could not open output file.")
                }
                if (actor != null) {
                    repository.logAuditEvent(
                        userId = currentUserId,
                        actorName = actor.displayName,
                        actorRole = actor.staffRole,
                        action = "INVENTORY_ADJUST_REPORT",
                        summary = "Exported Item Adjustment Record .xlsx report (${entries.size} items)",
                    )
                }
                postBanner("Saved Item Adjustment report (.xlsx, ${entries.size} items)")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                postBanner(e.localizedMessage ?: "Failed to save .xlsx report")
            }
        }
    }

    fun loadStarterCatalog() {
        val actor = activeStaff.value ?: return
        if (!actor.staffRole.canManageCatalog) {
            postBanner("Administrator or Supervisor required to load catalog items.")
            return
        }
        val starterRows = listOf(
            MappedProductRow("SKU-1001", "480001001001", "Arabica Espresso Beans 1kg", "Beverages", "bag", 24.99, 21.50, 18.75, 42),
            MappedProductRow("SKU-1002", "480001001002", "Oat Barista Milk 1L", "Beverages", "carton", 4.50, 3.95, 3.40, 120),
            MappedProductRow("SKU-1003", "480001001003", "Thermal Receipt Paper 80mm (10pk)", "Supplies", "pack", 19.00, 16.50, 14.20, 65),
            MappedProductRow("SKU-1004", "480001001004", "Matcha Ceremonial Tin 100g", "Beverages", "tin", 32.00, 27.50, 24.00, 18),
            MappedProductRow("SKU-1005", "480001001005", "Compostable Cold Cups 16oz (50ct)", "Packaging", "sleeve", 11.50, 9.80, 8.25, 90),
            MappedProductRow("SKU-1006", "480001001006", "Vanilla Bean Syrup 750ml", "Syrups", "bottle", 14.75, 12.60, 10.90, 34),
        )
        viewModelScope.launch {
            val existingBySku = ((productsState.value as? UiState.Success)?.data ?: emptyList())
                .associate { it.sku.lowercase() to it.id }
            repository.syncWorksheetRows(
                userId = currentUserId,
                rows = starterRows,
                existingProductIdsBySku = existingBySku,
                fileId = "starter_template",
                fileName = "Starter_Price_Template.xlsx",
                mimeType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                sheetName = "PriceList",
                sourceType = "LOCAL_FILE",
                skuColumn = "SKU",
                barcodeColumn = "Barcode",
                nameColumn = "Product Name",
                categoryColumn = "Category",
                unitColumn = "Unit",
                price1Column = "Price 1",
                price2Column = "Price 2",
                price3Column = "Price 3",
                stockColumn = "Stock",
            ).onSuccess { count ->
                repository.logAuditEvent(
                    userId = currentUserId,
                    actorName = actor.displayName,
                    actorRole = actor.staffRole,
                    action = "CATALOG_SEED",
                    summary = "Loaded $count starter price-tier items",
                )
                postBanner("Loaded $count products with Price 1, 2 & 3")
            }.onFailure { err ->
                postBanner(err.localizedMessage ?: "Failed to load starter catalog")
            }
        }
    }

    fun onDriveTokenObtained(token: String) {
        _driveUi.update {
            it.copy(
                isAuthorized = true,
                accessToken = token,
                isLoading = true,
                errorMessage = null,
                activationUrl = null,
            )
        }
        viewModelScope.launch {
            try {
                val files = driveService.listSpreadsheetFiles(token)
                _driveUi.update { it.copy(isLoading = false, driveFiles = files, activationUrl = null) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val keepToken = e is DriveApiDisabledException
                _driveUi.update {
                    it.copy(
                        isAuthorized = keepToken,
                        accessToken = if (keepToken) token else null,
                        isLoading = false,
                        errorMessage = e.localizedMessage ?: "Failed to list Google Drive files",
                        activationUrl = extractActivationUrl(e),
                    )
                }
            }
        }
    }

    fun refreshDriveFiles() {
        val token = _driveUi.value.accessToken ?: return
        onDriveTokenObtained(token)
    }

    fun openDriveFile(file: DriveFileEntry) {
        val token = _driveUi.value.accessToken
        if (token.isNullOrBlank()) {
            _driveUi.update { it.copy(errorMessage = "Connect Google Drive first.", activationUrl = null) }
            return
        }
        _driveUi.update { it.copy(isLoading = true, errorMessage = null, activationUrl = null) }
        viewModelScope.launch {
            try {
                val workbook = driveService.loadWorkbookFromDrive(token, file)
                val firstTab = workbook.sheets.firstOrNull()
                val detected = firstTab?.let { SpreadsheetParser.autoDetectMapping(it.headers) } ?: ColumnMapping()
                val detectedAcct = firstTab?.let { SpreadsheetParser.autoDetectAccountMapping(it.headers) } ?: AccountColumnMapping()
                val allowAccounts = activeStaff.value?.staffRole?.canManageStaffAndSettings == true
                val detectedMode = if (allowAccounts) {
                    firstTab?.let { SpreadsheetParser.detectImportMode(it.headers) } ?: WorksheetImportMode.PRODUCTS
                } else {
                    WorksheetImportMode.PRODUCTS
                }
                _driveUi.update {
                    it.copy(
                        isLoading = false,
                        activeWorkbook = workbook,
                        activeFileId = file.id,
                        activeMimeType = file.mimeType,
                        selectedTabIndex = 0,
                        importMode = detectedMode,
                        mapping = detected,
                        accountMapping = detectedAcct,
                        activationUrl = null,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _driveUi.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = e.localizedMessage ?: "Could not open ${file.name}",
                        activationUrl = extractActivationUrl(e),
                    )
                }
            }
        }
    }

    fun loadPublicSheetUrl(url: String) {
        _driveUi.update { it.copy(isLoading = true, errorMessage = null) }
        viewModelScope.launch {
            try {
                val workbook = driveService.loadPublicGoogleSheetUrl(url)
                val sheetId = driveService.extractGoogleSheetId(url) ?: "public_sheet"
                val firstTab = workbook.sheets.firstOrNull()
                val detected = firstTab?.let { SpreadsheetParser.autoDetectMapping(it.headers) } ?: ColumnMapping()
                val detectedAcct = firstTab?.let { SpreadsheetParser.autoDetectAccountMapping(it.headers) } ?: AccountColumnMapping()
                val allowAccounts = activeStaff.value?.staffRole?.canManageStaffAndSettings == true
                val detectedMode = if (allowAccounts) {
                    firstTab?.let { SpreadsheetParser.detectImportMode(it.headers) } ?: WorksheetImportMode.PRODUCTS
                } else {
                    WorksheetImportMode.PRODUCTS
                }
                _driveUi.update {
                    it.copy(
                        isLoading = false,
                        activeWorkbook = workbook,
                        activeFileId = sheetId,
                        activeMimeType = "application/vnd.google-apps.spreadsheet",
                        selectedTabIndex = 0,
                        importMode = detectedMode,
                        mapping = detected,
                        accountMapping = detectedAcct,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _driveUi.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = e.localizedMessage ?: "Failed to load Google Sheet link",
                    )
                }
            }
        }
    }

    fun loadLocalDocumentUri(context: Context, uri: Uri) {
        _driveUi.update { it.copy(isLoading = true, errorMessage = null) }
        viewModelScope.launch {
            try {
                val workbook = withContext(Dispatchers.IO) {
                    val fileName = resolveDisplayName(context, uri)
                    val mime = context.contentResolver.getType(uri).orEmpty()
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        if (fileName.endsWith(".csv", ignoreCase = true) ||
                            fileName.endsWith(".tsv", ignoreCase = true) ||
                            mime.contains("csv", ignoreCase = true)
                        ) {
                            val text = stream.bufferedReader().readText()
                            SpreadsheetParser.parseCsv(fileName, text, sourceType = "LOCAL_FILE")
                        } else {
                            SpreadsheetParser.parseXlsx(fileName, stream, sourceType = "LOCAL_FILE")
                        }
                    } ?: throw IllegalStateException("Unable to read selected file.")
                }
                val firstTab = workbook.sheets.firstOrNull()
                val detected = firstTab?.let { SpreadsheetParser.autoDetectMapping(it.headers) } ?: ColumnMapping()
                val detectedAcct = firstTab?.let { SpreadsheetParser.autoDetectAccountMapping(it.headers) } ?: AccountColumnMapping()
                val allowAccounts = activeStaff.value?.staffRole?.canManageStaffAndSettings == true
                val detectedMode = if (allowAccounts) {
                    firstTab?.let { SpreadsheetParser.detectImportMode(it.headers) } ?: WorksheetImportMode.PRODUCTS
                } else {
                    WorksheetImportMode.PRODUCTS
                }
                _driveUi.update {
                    it.copy(
                        isLoading = false,
                        activeWorkbook = workbook,
                        activeFileId = "local_${workbook.fileName.hashCode()}",
                        activeMimeType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                        selectedTabIndex = 0,
                        importMode = detectedMode,
                        mapping = detected,
                        accountMapping = detectedAcct,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _driveUi.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = e.localizedMessage ?: "Failed to parse worksheet file",
                    )
                }
            }
        }
    }

    fun selectWorkbookTab(index: Int) {
        val wb = _driveUi.value.activeWorkbook ?: return
        val tab = wb.sheets.getOrNull(index) ?: return
        val allowAccounts = activeStaff.value?.staffRole?.canManageStaffAndSettings == true
        val detectedMode = SpreadsheetParser.detectImportMode(tab.headers)
        _driveUi.update {
            it.copy(
                selectedTabIndex = index,
                importMode = if (allowAccounts) detectedMode else WorksheetImportMode.PRODUCTS,
                mapping = SpreadsheetParser.autoDetectMapping(tab.headers),
                accountMapping = SpreadsheetParser.autoDetectAccountMapping(tab.headers),
            )
        }
    }

    fun setImportMode(mode: WorksheetImportMode) {
        if (mode == WorksheetImportMode.ACCOUNTS &&
            activeStaff.value?.staffRole?.canManageStaffAndSettings != true
        ) {
            _driveUi.update {
                it.copy(
                    importMode = WorksheetImportMode.PRODUCTS,
                    errorMessage = "Cashier accounts are permitted to sync master data for item updates only.",
                )
            }
            return
        }
        _driveUi.update { it.copy(importMode = mode, errorMessage = null) }
    }

    fun updateColumnMapping(transform: (ColumnMapping) -> ColumnMapping) {
        _driveUi.update { it.copy(mapping = transform(it.mapping)) }
    }

    fun updateAccountMapping(transform: (AccountColumnMapping) -> AccountColumnMapping) {
        _driveUi.update { it.copy(accountMapping = transform(it.accountMapping)) }
    }

    fun loadItemUploadFormatTemplate(includeExistingCatalog: Boolean = false) {
        val currentProducts = (productsState.value as? UiState.Success)?.data.orEmpty()
        val rows = WorksheetTemplateGenerator.buildRowsForUpload(currentProducts, includeExistingCatalog)
        val tab = SheetTabData(
            sheetName = "ITEMS",
            headers = WorksheetTemplateGenerator.ITEM_UPLOAD_HEADERS,
            rows = rows,
        )
        val workbook = ParsedWorkbook(
            fileName = "Knopper_Inquiry_Items_Upload.xlsx",
            sourceType = "LOCAL_FILE",
            sheets = listOf(tab),
        )
        _driveUi.update {
            it.copy(
                isLoading = false,
                syncProgress = null,
                activeWorkbook = workbook,
                activeFileId = "item_upload_format",
                activeMimeType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                selectedTabIndex = 0,
                importMode = WorksheetImportMode.PRODUCTS,
                mapping = SpreadsheetParser.autoDetectMapping(tab.headers),
                accountMapping = AccountColumnMapping(),
                errorMessage = null,
            )
        }
    }

    fun exportWorksheetXlsx(context: Context, uri: Uri, useExistingCatalog: Boolean) {
        val actor = activeStaff.value ?: return
        val currentProducts = (productsState.value as? UiState.Success)?.data.orEmpty()
        _driveUi.update { it.copy(isLoading = true, syncProgress = "Generating .xlsx format…", errorMessage = null) }
        viewModelScope.launch {
            try {
                val exportedRows = withContext(Dispatchers.IO) {
                    val rows = WorksheetTemplateGenerator.buildRowsForUpload(currentProducts, useExistingCatalog)
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        WorksheetTemplateGenerator.writeXlsx(
                            outputStream = out,
                            products = currentProducts,
                            useExistingCatalog = useExistingCatalog,
                            sheetName = "ITEMS",
                        )
                    } ?: throw IllegalStateException("Could not open output file.")
                    rows.size
                }
                repository.logAuditEvent(
                    userId = currentUserId,
                    actorName = actor.displayName,
                    actorRole = actor.staffRole,
                    action = "WORKSHEET_EXPORT",
                    summary = "Exported Google Worksheet .xlsx upload format ($exportedRows rows)",
                )
                _driveUi.update { it.copy(isLoading = false, syncProgress = null) }
                postBanner("Saved Google Worksheet .xlsx format ($exportedRows items)")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _driveUi.update {
                    it.copy(
                        isLoading = false,
                        syncProgress = null,
                        errorMessage = e.localizedMessage ?: "Failed to save .xlsx worksheet",
                    )
                }
            }
        }
    }

    fun exportWorksheetCsv(context: Context, uri: Uri, useExistingCatalog: Boolean) {
        val actor = activeStaff.value ?: return
        val currentProducts = (productsState.value as? UiState.Success)?.data.orEmpty()
        _driveUi.update { it.copy(isLoading = true, syncProgress = "Generating .csv format…", errorMessage = null) }
        viewModelScope.launch {
            try {
                val exportedRows = withContext(Dispatchers.IO) {
                    val rows = WorksheetTemplateGenerator.buildRowsForUpload(currentProducts, useExistingCatalog)
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        WorksheetTemplateGenerator.writeCsv(
                            outputStream = out,
                            products = currentProducts,
                            useExistingCatalog = useExistingCatalog,
                        )
                    } ?: throw IllegalStateException("Could not open output file.")
                    rows.size
                }
                repository.logAuditEvent(
                    userId = currentUserId,
                    actorName = actor.displayName,
                    actorRole = actor.staffRole,
                    action = "WORKSHEET_EXPORT",
                    summary = "Exported Google Worksheet .csv upload format ($exportedRows rows)",
                )
                _driveUi.update { it.copy(isLoading = false, syncProgress = null) }
                postBanner("Saved Google Worksheet .csv format ($exportedRows items)")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _driveUi.update {
                    it.copy(
                        isLoading = false,
                        syncProgress = null,
                        errorMessage = e.localizedMessage ?: "Failed to save .csv worksheet",
                    )
                }
            }
        }
    }

    fun clearActiveWorkbook() {
        _driveUi.update { it.copy(activeWorkbook = null, syncProgress = null, errorMessage = null) }
    }

    fun commitWorkbookSync() {
        val actor = activeStaff.value ?: return
        val state = _driveUi.value
        val wb = state.activeWorkbook ?: return
        val tab = wb.sheets.getOrNull(state.selectedTabIndex) ?: return

        if (state.importMode == WorksheetImportMode.ACCOUNTS) {
            if (!actor.staffRole.canManageStaffAndSettings) {
                _driveUi.update {
                    it.copy(errorMessage = "Cashier and Supervisor accounts can sync master data for item updates only.")
                }
                return
            }
            val acctMap = state.accountMapping
            if (acctMap.usernameColumn.isBlank() || acctMap.passwordColumn.isBlank()) {
                _driveUi.update {
                    it.copy(errorMessage = "Please map at least Username and Password columns.")
                }
                return
            }
            val accountRows = SpreadsheetParser.applyAccountMapping(tab, acctMap)
            if (accountRows.isEmpty()) {
                _driveUi.update {
                    it.copy(errorMessage = "No valid account rows with Username and Password found in '${tab.sheetName}'.")
                }
                return
            }

            _driveUi.update { it.copy(isLoading = true, syncProgress = "Syncing ${accountRows.size} accounts…", errorMessage = null) }
            viewModelScope.launch {
                val existingByUsername = ((staffState.value as? UiState.Success)?.data ?: emptyList())
                    .associate { it.effectiveUsername to it.id }

                repository.syncStaffAccountRows(
                    userId = currentUserId,
                    rows = accountRows,
                    existingStaffIdsByUsername = existingByUsername,
                    sourceSheet = "${wb.fileName} (${tab.sheetName})",
                ).onSuccess { count ->
                    repository.logAuditEvent(
                        userId = currentUserId,
                        actorName = actor.displayName,
                        actorRole = actor.staffRole,
                        action = "ACCOUNTS_SYNC",
                        summary = "Registered $count login accounts from ${wb.fileName} (${tab.sheetName})",
                    )
                    _driveUi.update { it.copy(isLoading = false, syncProgress = null, activeWorkbook = null) }
                    postBanner("Registered $count accounts from ${wb.fileName}")
                }.onFailure { err ->
                    _driveUi.update {
                        it.copy(isLoading = false, syncProgress = null, errorMessage = err.localizedMessage ?: "Account sync failed")
                    }
                }
            }
            return
        }

        if (!actor.staffRole.canTriggerExistingSync) {
            postBanner("Administrator or Supervisor required to sync worksheets.")
            return
        }
        val map = state.mapping

        if (map.skuColumn.isBlank() || map.nameColumn.isBlank() || map.price1Column.isBlank()) {
            _driveUi.update {
                it.copy(errorMessage = "Please map at least Code / SKU, Description / Name, and Price #1 columns.")
            }
            return
        }

        _driveUi.update { it.copy(isLoading = true, syncProgress = "Preparing ${tab.rows.size} rows…", errorMessage = null) }
        viewModelScope.launch {
            val mappedRows = withContext(Dispatchers.Default) {
                SpreadsheetParser.applyMapping(tab, map)
            }
            if (mappedRows.isEmpty()) {
                _driveUi.update {
                    it.copy(
                        isLoading = false,
                        syncProgress = null,
                        errorMessage = "No valid rows found in '${tab.sheetName}'.",
                    )
                }
                return@launch
            }

            val existingBySku = withContext(Dispatchers.Default) {
                ((productsState.value as? UiState.Success)?.data ?: emptyList())
                    .associate { it.sku.lowercase() to it.id }
            }

            repository.syncWorksheetRows(
                userId = currentUserId,
                rows = mappedRows,
                existingProductIdsBySku = existingBySku,
                fileId = state.activeFileId.ifBlank { "sheet_${System.currentTimeMillis()}" },
                fileName = wb.fileName,
                mimeType = state.activeMimeType,
                sheetName = tab.sheetName,
                sourceType = wb.sourceType,
                skuColumn = map.skuColumn,
                barcodeColumn = map.barcodeColumn,
                nameColumn = map.nameColumn,
                categoryColumn = map.categoryColumn,
                unitColumn = map.unitColumn,
                price1Column = map.price1Column,
                price2Column = map.price2Column,
                price3Column = map.price3Column,
                stockColumn = map.stockColumn,
                netCostColumn = map.netCostColumn,
                motherCode1Column = map.motherCode1Column,
                motherCode2Column = map.motherCode2Column,
                motherCode3Column = map.motherCode3Column,
                onProgress = { written, total ->
                    _driveUi.update { it.copy(syncProgress = "Saving $written / $total items offline…") }
                },
            ).onSuccess { count ->
                val syncedCodes = mappedRows.flatMap { row ->
                    listOf(row.sku, row.barcode) + row.motherCodes
                }
                repository.markUnfoundResolvedForCodes(syncedCodes)
                repository.logAuditEvent(
                    userId = currentUserId,
                    actorName = actor.displayName,
                    actorRole = actor.staffRole,
                    action = "DRIVE_SYNC",
                    summary = "Synced $count products from ${wb.fileName} (${tab.sheetName})",
                )
                _driveUi.update { it.copy(isLoading = false, syncProgress = null, activeWorkbook = null) }
                postBanner("Synced $count products from ${wb.fileName}")
            }.onFailure { err ->
                _driveUi.update {
                    it.copy(isLoading = false, syncProgress = null, errorMessage = err.localizedMessage ?: "Sync failed")
                }
            }
        }
    }

    fun resyncSavedConfig(config: DriveSheetConfig) {
        val actor = activeStaff.value ?: return
        if (!actor.staffRole.canTriggerExistingSync) {
            postBanner("Supervisor or Administrator required to re-sync.")
            return
        }
        _driveUi.update { it.copy(isLoading = true, syncProgress = "Fetching worksheet…", errorMessage = null) }
        viewModelScope.launch {
            try {
                val workbook = when (config.sourceType) {
                    "PUBLIC_LINK" -> driveService.loadPublicGoogleSheetUrl(config.fileId)
                    "GOOGLE_SHEETS", "EXCEL_DRIVE" -> {
                        val token = _driveUi.value.accessToken
                            ?: throw IllegalStateException("Tap 'Connect Google Drive' first to authorize Drive access.")
                        driveService.loadWorkbookFromDrive(
                            token,
                            DriveFileEntry(
                                id = config.fileId,
                                name = config.fileName,
                                mimeType = config.mimeType,
                                modifiedTime = "",
                            ),
                        )
                    }
                    else -> throw IllegalStateException("Local files must be re-picked from your device.")
                }

                val tab = workbook.sheets.firstOrNull { it.sheetName == config.sheetName }
                    ?: workbook.sheets.firstOrNull()
                    ?: throw IllegalStateException("Worksheet tab '${config.sheetName}' not found.")

                val mapping = ColumnMapping(
                    skuColumn = config.skuColumn,
                    barcodeColumn = config.barcodeColumn,
                    nameColumn = config.nameColumn,
                    categoryColumn = config.categoryColumn,
                    unitColumn = config.unitColumn,
                    price1Column = config.price1Column,
                    price2Column = config.price2Column,
                    price3Column = config.price3Column,
                    stockColumn = config.stockColumn,
                    netCostColumn = config.netCostColumn,
                    motherCode1Column = config.motherCode1Column,
                    motherCode2Column = config.motherCode2Column,
                    motherCode3Column = config.motherCode3Column,
                )
                val rows = withContext(Dispatchers.Default) {
                    SpreadsheetParser.applyMapping(tab, mapping)
                }
                val existingBySku = withContext(Dispatchers.Default) {
                    ((productsState.value as? UiState.Success)?.data ?: emptyList())
                        .associate { it.sku.lowercase() to it.id }
                }

                repository.syncWorksheetRows(
                    userId = currentUserId,
                    rows = rows,
                    existingProductIdsBySku = existingBySku,
                    fileId = config.fileId,
                    fileName = config.fileName,
                    mimeType = config.mimeType,
                    sheetName = tab.sheetName,
                    sourceType = config.sourceType,
                    skuColumn = config.skuColumn,
                    barcodeColumn = config.barcodeColumn,
                    nameColumn = config.nameColumn,
                    categoryColumn = config.categoryColumn,
                    unitColumn = config.unitColumn,
                    price1Column = config.price1Column,
                    price2Column = config.price2Column,
                    price3Column = config.price3Column,
                    stockColumn = config.stockColumn,
                    netCostColumn = config.netCostColumn,
                    motherCode1Column = config.motherCode1Column,
                    motherCode2Column = config.motherCode2Column,
                    motherCode3Column = config.motherCode3Column,
                    onProgress = { written, total ->
                        _driveUi.update { it.copy(syncProgress = "Re-syncing $written / $total items…") }
                    },
                ).onSuccess { count ->
                    val syncedCodes = rows.flatMap { row ->
                        listOf(row.sku, row.barcode) + row.motherCodes
                    }
                    repository.markUnfoundResolvedForCodes(syncedCodes)
                    repository.logAuditEvent(
                        userId = currentUserId,
                        actorName = actor.displayName,
                        actorRole = actor.staffRole,
                        action = "DRIVE_RESYNC",
                        summary = "Re-synced $count rows from ${config.fileName}",
                    )
                    _driveUi.update { it.copy(isLoading = false, syncProgress = null) }
                    postBanner("Re-synced $count products from ${config.fileName}")
                }.onFailure { err ->
                    _driveUi.update {
                        it.copy(isLoading = false, syncProgress = null, errorMessage = err.localizedMessage ?: "Re-sync failed")
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _driveUi.update {
                    it.copy(
                        isLoading = false,
                        syncProgress = null,
                        errorMessage = e.localizedMessage ?: "Re-sync failed",
                        activationUrl = extractActivationUrl(e),
                    )
                }
            }
        }
    }

    fun syncMasterDataWithToken(config: DriveSheetConfig, token: String) {
        _driveUi.update { it.copy(isAuthorized = true, accessToken = token, errorMessage = null) }
        resyncSavedConfig(config)
    }

    fun deleteDriveConfig(config: DriveSheetConfig) {
        val actor = activeStaff.value ?: return
        if (!actor.staffRole.canConfigureDrive) return
        viewModelScope.launch {
            repository.deleteDriveConfig(currentUserId, config.id)
                .onSuccess { postBanner("Removed saved source ${config.fileName}") }
                .onFailure { err -> postBanner(err.localizedMessage ?: "Failed to remove source") }
        }
    }

    fun saveWorkspaceSettings(
        storeName: String,
        currencySymbol: String,
        price1Label: String,
        price2Label: String,
        price3Label: String,
        cashierAllowedLevels: List<String>,
        onDone: (Boolean, String?) -> Unit,
    ) {
        val actor = activeStaff.value
        if (actor == null || !actor.staffRole.canManageStaffAndSettings) {
            onDone(false, "Administrator permission required.")
            return
        }
        viewModelScope.launch {
            repository.updateWorkspaceSettings(
                userId = currentUserId,
                storeName = storeName,
                currencySymbol = currencySymbol,
                price1Label = price1Label,
                price2Label = price2Label,
                price3Label = price3Label,
                cashierAllowedLevels = cashierAllowedLevels,
            ).onSuccess {
                repository.logAuditEvent(
                    userId = currentUserId,
                    actorName = actor.displayName,
                    actorRole = actor.staffRole,
                    action = "SETTINGS_UPDATE",
                    summary = "Updated store '$storeName' price tier configuration",
                )
                postBanner("Store tier settings saved")
                onDone(true, null)
            }.onFailure { err ->
                onDone(false, err.localizedMessage ?: "Failed to update settings")
            }
        }
    }

    fun saveStaffMember(
        existing: StaffMember?,
        username: String,
        displayName: String,
        role: StaffRole,
        newPinPlain: String?,
        clearPin: Boolean,
        active: Boolean,
        onDone: (Boolean, String?) -> Unit,
    ) {
        val actor = activeStaff.value
        if (actor == null || !actor.staffRole.canManageStaffAndSettings) {
            onDone(false, "Administrator permission required.")
            return
        }
        val finalPinHash = when {
            clearPin -> ""
            !newPinPlain.isNullOrBlank() -> PinSecurity.hashPin(newPinPlain)
            else -> existing?.pinHash.orEmpty()
        }
        viewModelScope.launch {
            repository.upsertStaffMember(
                userId = currentUserId,
                existingId = existing?.id,
                username = username,
                displayName = displayName,
                role = role,
                pinHash = finalPinHash,
                active = active,
            ).onSuccess {
                repository.logAuditEvent(
                    userId = currentUserId,
                    actorName = actor.displayName,
                    actorRole = actor.staffRole,
                    action = "STAFF_UPDATE",
                    summary = "${if (existing == null) "Created" else "Updated"} ${role.displayTitle}: $displayName (@${username.trim().lowercase()})",
                )
                postBanner("Saved staff account $displayName")
                onDone(true, null)
            }.onFailure { err ->
                onDone(false, err.localizedMessage ?: "Failed to save staff member")
            }
        }
    }

    fun deleteStaffMember(staff: StaffMember) {
        val actor = activeStaff.value ?: return
        if (!actor.staffRole.canManageStaffAndSettings) return
        if (staff.id == actor.id) {
            postBanner("Cannot delete your currently active staff session.")
            return
        }
        viewModelScope.launch {
            repository.deleteStaffMember(currentUserId, staff.id)
                .onSuccess {
                    repository.logAuditEvent(
                        userId = currentUserId,
                        actorName = actor.displayName,
                        actorRole = actor.staffRole,
                        action = "STAFF_DELETE",
                        summary = "Removed staff account ${staff.displayName}",
                    )
                    postBanner("Removed ${staff.displayName}")
                }
                .onFailure { err ->
                    postBanner(err.localizedMessage ?: "Failed to delete staff account")
                }
        }
    }

    fun saveBranch(
        existing: BranchEntry?,
        branchName: String,
        address: String,
        contactDetails: String,
        notes: String,
        onDone: (Boolean, String?) -> Unit,
    ) {
        val actor = activeStaff.value
        if (actor == null || !actor.staffRole.canManageStaffAndSettings) {
            onDone(false, "Administrator permission required.")
            return
        }
        viewModelScope.launch {
            repository.upsertBranch(
                existingId = existing?.id,
                branchName = branchName,
                address = address,
                contactDetails = contactDetails,
                notes = notes,
            ).onSuccess { saved ->
                repository.logAuditEvent(
                    userId = currentUserId,
                    actorName = actor.displayName,
                    actorRole = actor.staffRole,
                    action = if (existing == null) "BRANCH_ADD" else "BRANCH_UPDATE",
                    summary = "${if (existing == null) "Added" else "Updated"} branch '${saved.branchName}'",
                )
                postBanner(
                    if (existing == null) "Added branch ${saved.branchName}"
                    else "Updated branch ${saved.branchName}"
                )
                onDone(true, null)
            }.onFailure { err ->
                onDone(false, err.localizedMessage ?: "Failed to save branch")
            }
        }
    }

    fun deleteBranch(branch: BranchEntry) {
        val actor = activeStaff.value ?: return
        if (!actor.staffRole.canManageStaffAndSettings) return
        viewModelScope.launch {
            repository.deleteBranch(branch.id)
                .onSuccess {
                    repository.logAuditEvent(
                        userId = currentUserId,
                        actorName = actor.displayName,
                        actorRole = actor.staffRole,
                        action = "BRANCH_DELETE",
                        summary = "Removed branch '${branch.branchName}'",
                    )
                    postBanner("Removed branch ${branch.branchName}")
                }
                .onFailure { err ->
                    postBanner(err.localizedMessage ?: "Failed to remove branch")
                }
        }
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) return cursor.getString(idx) ?: "worksheet.xlsx"
                }
            }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "worksheet.xlsx"
    }
}
