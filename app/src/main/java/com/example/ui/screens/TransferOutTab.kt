package com.example.ui.screens

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Store
import androidx.compose.material.icons.filled.TableView
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.drive.DriveAuthOutcome
import com.example.data.drive.GoogleDriveService
import com.example.data.model.BranchEntry
import com.example.data.model.ProductItem
import com.example.data.model.StaffRole
import com.example.data.model.TransferOutEntry
import com.example.data.model.TransferOutTransaction
import com.example.data.model.UiState
import com.example.data.model.WorkspaceSettings
import com.example.data.util.TransferOutReportGenerator
import com.example.ui.components.BarcodeScannerDialog
import com.example.ui.components.findProductByScannedCode
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalTierColors
import com.example.ui.viewmodel.TransferOutDriveUiState
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun TransferOutTab(
    role: StaffRole,
    settings: WorkspaceSettings,
    transferOutState: UiState<List<TransferOutEntry>>,
    transactionsState: UiState<List<TransferOutTransaction>> = UiState.Success(emptyList()),
    catalogProducts: List<ProductItem>,
    savedBranches: List<BranchEntry> = emptyList(),
    driveService: GoogleDriveService? = null,
    driveAccessToken: String? = null,
    transferOutDriveUi: TransferOutDriveUiState = TransferOutDriveUiState(),
    onSaveEntry: (
        existingId: String?,
        ndc: String,
        description: String,
        quantity: Long,
        cost: Double,
        transferToBranchName: String,
        notes: String,
        onDone: (Boolean, String?) -> Unit,
    ) -> Unit,
    onDeleteEntry: (TransferOutEntry) -> Unit,
    onClearAllEntries: () -> Unit,
    onExportReportCsv: (Uri, List<TransferOutEntry>) -> Unit,
    onExportReportXlsx: (Uri, List<TransferOutEntry>) -> Unit,
    onLoadDriveFoldersWithToken: (String) -> Unit = {},
    onSelectDriveFolder: (folderId: String, folderName: String) -> Unit = { _, _ -> },
    onCreateDriveFolder: (token: String, folderName: String, onDone: (Boolean, String?) -> Unit) -> Unit = { _, _, onDone -> onDone(false, null) },
    onLinkDriveFolderUrl: (token: String, urlOrId: String, onDone: (Boolean, String?) -> Unit) -> Unit = { _, _, onDone -> onDone(false, null) },
    onLinkDriveFolderLocally: (urlOrId: String, onDone: (Boolean, String?) -> Unit) -> Unit = { _, onDone -> onDone(false, null) },
    onSaveAndSyncTransaction: (notes: String, tokenOverride: String?, onDone: (Boolean, TransferOutTransaction?, String?) -> Unit) -> Unit = { _, _, onDone -> onDone(false, null, null) },
    onSaveAndExportViaSystemPicker: (uri: Uri, notes: String, onDone: (Boolean, TransferOutTransaction?, String?) -> Unit) -> Unit = { _, _, onDone -> onDone(false, null, null) },
    onSaveTransactionPending: (notes: String, onDone: (Boolean, TransferOutTransaction?, String?) -> Unit) -> Unit = { _, onDone -> onDone(false, null, null) },
    onSyncSavedTransaction: (TransferOutTransaction, tokenOverride: String?, onDone: (Boolean, String?) -> Unit) -> Unit = { _, _, onDone -> onDone(false, null) },
    onDeleteSavedTransaction: (TransferOutTransaction) -> Unit = {},
    onNotify: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val tierColors = LocalTierColors.current
    val canViewCost = role.canViewTransferCost

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedBranch by rememberSaveable { mutableStateOf("All Branches") }
    var selectedSection by rememberSaveable { mutableIntStateOf(0) } // 0 = Current Transaction, 1 = Saved Transactions
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingEntry by remember { mutableStateOf<TransferOutEntry?>(null) }
    var pendingDelete by remember { mutableStateOf<TransferOutEntry?>(null) }
    var pendingDeleteTxn by remember { mutableStateOf<TransferOutTransaction?>(null) }
    var showClearAllDialog by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }
    var reportOverrideEntries by remember { mutableStateOf<List<TransferOutEntry>?>(null) }
    var reportOverrideBranchLabel by remember { mutableStateOf<String?>(null) }
    var showDriveLocationDialog by remember { mutableStateOf(false) }
    var showSaveSyncDialog by remember { mutableStateOf(false) }
    var showNewTransactionGuardDialog by remember { mutableStateOf(false) }
    var pendingTokenAction by remember { mutableStateOf<((String) -> Unit)?>(null) }
    var pendingTokenCancel by remember { mutableStateOf<(() -> Unit)?>(null) }

    val driveResolutionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { activityResult ->
        val action = pendingTokenAction
        val onCancel = pendingTokenCancel
        pendingTokenAction = null
        pendingTokenCancel = null
        if (activityResult.resultCode == Activity.RESULT_OK && activityResult.data != null && driveService != null) {
            try {
                val token = driveService.extractTokenFromResolutionIntent(context, activityResult.data)
                if (!token.isNullOrBlank()) {
                    action?.invoke(token)
                } else {
                    val msg = "Google Drive authorization did not return an access token."
                    onNotify(msg)
                    onCancel?.invoke()
                }
            } catch (e: Exception) {
                onNotify(e.localizedMessage ?: "Google Drive authorization failed.")
                onCancel?.invoke()
            }
        } else {
            onNotify("Google Drive sign-in was cancelled.")
            onCancel?.invoke()
        }
    }

    fun executeWithDriveToken(
        onCancelOrError: ((String) -> Unit)? = null,
        onAuthorized: (String) -> Unit,
    ) {
        val existingToken = driveAccessToken
        if (!existingToken.isNullOrBlank()) {
            onAuthorized(existingToken)
            return
        }
        val service = driveService
        val activity = context as? Activity
        if (service == null || activity == null) {
            val msg = "Google Drive authorization is unavailable right now."
            onNotify(msg)
            onCancelOrError?.invoke(msg)
            return
        }
        scope.launch {
            try {
                when (val outcome = service.authorizeDriveAccess(activity)) {
                    is DriveAuthOutcome.Authorized -> onAuthorized(outcome.accessToken)
                    is DriveAuthOutcome.NeedsResolution -> {
                        pendingTokenAction = onAuthorized
                        pendingTokenCancel = { onCancelOrError?.invoke("Google Drive authorization was cancelled.") }
                        driveResolutionLauncher.launch(
                            IntentSenderRequest.Builder(outcome.pendingIntent.intentSender).build()
                        )
                    }
                }
            } catch (e: Exception) {
                val msg = e.localizedMessage ?: "Failed to authorize Google Drive"
                onNotify(msg)
                onCancelOrError?.invoke(msg)
            }
        }
    }

    val allEntries = (transferOutState as? UiState.Success)?.data.orEmpty()
    val savedTransactions = (transactionsState as? UiState.Success)?.data.orEmpty()
    val pendingSyncTransactions = remember(savedTransactions) {
        savedTransactions.filter { !it.isSynced }
    }
    val branchNames = remember(allEntries) {
        allEntries.map { it.transferToBranchName.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .sorted()
    }
    val branchSuggestions = remember(branchNames, savedBranches) {
        (savedBranches.map { it.branchName.trim() } + branchNames)
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
            .sorted()
    }
    if (selectedBranch != "All Branches" && !branchNames.contains(selectedBranch)) {
        selectedBranch = "All Branches"
    }

    val filteredEntries = remember(allEntries, selectedBranch, searchQuery) {
        val byBranch = if (selectedBranch == "All Branches") {
            allEntries
        } else {
            allEntries.filter { it.transferToBranchName.equals(selectedBranch, ignoreCase = true) }
        }
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) {
            byBranch
        } else {
            byBranch.filter { entry ->
                entry.ndc.lowercase().contains(q) ||
                    entry.description.lowercase().contains(q) ||
                    entry.transferToBranchName.lowercase().contains(q) ||
                    entry.notes.lowercase().contains(q)
            }
        }
    }

    val reportTargetEntries = reportOverrideEntries
        ?: if (selectedBranch == "All Branches") allEntries else filteredEntries
    val totalLineItems = filteredEntries.size
    val totalQty = remember(filteredEntries) { filteredEntries.sumOf { it.quantity } }
    val grandTotalCost = remember(filteredEntries) { filteredEntries.sumOf { it.totalCost } }

    val xlsxLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        )
    ) { uri ->
        if (uri != null) {
            onExportReportXlsx(uri, reportTargetEntries)
        }
    }

    val csvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            onExportReportCsv(uri, reportTargetEntries)
        }
    }

    var pendingSystemPickerNotes by remember { mutableStateOf("") }
    var pendingSystemPickerError by remember { mutableStateOf<((String) -> Unit)?>(null) }
    val systemPickerTxnLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        )
    ) { uri ->
        val errCallback = pendingSystemPickerError
        pendingSystemPickerError = null
        if (uri != null) {
            onSaveAndExportViaSystemPicker(uri, pendingSystemPickerNotes) { ok, _, err ->
                if (ok) {
                    showSaveSyncDialog = false
                    selectedSection = 1
                } else {
                    errCallback?.invoke(err ?: "Failed to export transaction.")
                }
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("transfer_out_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, tierColors.cardBorder),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.size(42.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.LocalShipping,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.transfer_out_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = if (canViewCost) {
                                    "Log items to transfer out by NDC, quantity, cost, and destination branch."
                                } else {
                                    "Log items to transfer out by NDC, quantity, and destination branch."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TransferSummaryPill(
                            label = "Items",
                            value = totalLineItems.toString(),
                            containerColor = tierColors.price2Container,
                            contentColor = tierColors.onPrice2Container,
                            modifier = Modifier.weight(if (canViewCost) 0.7f else 1f),
                        )
                        TransferSummaryPill(
                            label = "Total Qty",
                            value = totalQty.toString(),
                            containerColor = tierColors.price3Container,
                            contentColor = tierColors.onPrice3Container,
                            modifier = Modifier.weight(if (canViewCost) 0.8f else 1f),
                        )
                        if (canViewCost) {
                            TransferSummaryPill(
                                label = "Total Cost",
                                value = formatCurrency(grandTotalCost, settings.currencySymbol),
                                containerColor = tierColors.price1Container,
                                contentColor = tierColors.onPrice1Container,
                                modifier = Modifier.weight(1.3f),
                            )
                        }
                    }

                    TransferOutDriveLocationBar(
                        settings = settings,
                        isBusy = transferOutDriveUi.isBusy,
                        onOpenLocationPicker = {
                            showDriveLocationDialog = true
                            if (!driveAccessToken.isNullOrBlank() && transferOutDriveUi.folders.isEmpty()) {
                                onLoadDriveFoldersWithToken(driveAccessToken)
                            }
                        },
                    )

                    if (transferOutDriveUi.isBusy) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            if (!transferOutDriveUi.statusMessage.isNullOrBlank()) {
                                Text(
                                    text = transferOutDriveUi.statusMessage,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = { showCreateDialog = true },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("transfer_out_add_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.transfer_out_add_stock),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                reportOverrideEntries = null
                                reportOverrideBranchLabel = null
                                showReportDialog = true
                            },
                            enabled = reportTargetEntries.isNotEmpty() && allEntries.isNotEmpty(),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("transfer_out_generate_report_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Assessment,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.transfer_out_generate_report),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = { showSaveSyncDialog = true },
                            enabled = allEntries.isNotEmpty() && !transferOutDriveUi.isBusy,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("transfer_out_save_sync_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CloudUpload,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.transfer_out_save_sync),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                if (allEntries.isNotEmpty() || pendingSyncTransactions.isNotEmpty()) {
                                    showNewTransactionGuardDialog = true
                                } else {
                                    selectedSection = 0
                                    showCreateDialog = true
                                }
                            },
                            enabled = !transferOutDriveUi.isBusy,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("transfer_out_new_transaction_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AddCircleOutline,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.transfer_out_new_transaction),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        item {
            val sectionLabels = listOf(
                "Current (${allEntries.size})",
                if (pendingSyncTransactions.isNotEmpty()) {
                    "Saved (${savedTransactions.size}) • ${pendingSyncTransactions.size} Pending"
                } else {
                    "Saved (${savedTransactions.size})"
                },
            )
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                sectionLabels.forEachIndexed { idx, label ->
                    SegmentedButton(
                        selected = selectedSection == idx,
                        onClick = { selectedSection = idx },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = sectionLabels.size),
                        modifier = Modifier.testTag(
                            if (idx == 0) "transfer_out_tab_current" else "transfer_out_tab_saved"
                        ),
                    ) {
                        Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        if (selectedSection == 0) {
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search NDC, description, or branch name…") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { searchQuery = "" },
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            ) {
                                Icon(Icons.Filled.Clear, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("transfer_out_search_field"),
                )
            }

            if (allEntries.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FilterChip(
                            selected = selectedBranch == "All Branches",
                            onClick = { selectedBranch = "All Branches" },
                            label = { Text("All Branches (${allEntries.size})") },
                            modifier = Modifier.testTag("transfer_out_filter_all"),
                        )
                        branchNames.forEach { branch ->
                            val count = allEntries.count {
                                it.transferToBranchName.equals(branch, ignoreCase = true)
                            }
                            FilterChip(
                                selected = selectedBranch.equals(branch, ignoreCase = true),
                                onClick = { selectedBranch = branch },
                                label = { Text("$branch ($count)") },
                            )
                        }
                        TextButton(
                            onClick = { showClearAllDialog = true },
                            modifier = Modifier.testTag("transfer_out_clear_all_button"),
                        ) {
                            Text("Clear All")
                        }
                    }
                }
            }

            when (transferOutState) {
                is UiState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 40.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                }

                is UiState.Error -> {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                            shape = RoundedCornerShape(16.dp),
                        ) {
                            Text(
                                text = transferOutState.message,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                }

                is UiState.Success -> {
                    if (filteredEntries.isEmpty()) {
                        item {
                            Card(
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, tierColors.cardBorder),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.LocalShipping,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(38.dp),
                                    )
                                    Text(
                                        text = if (allEntries.isEmpty()) {
                                            "Ready for Transfer Out Transaction"
                                        } else {
                                            "No matching transfer out items"
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = "Tap Add Stock to add items by NDC/barcode, then Save & Sync the transaction to Google Drive before creating a new transaction.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    if (allEntries.isEmpty()) {
                                        Button(
                                            onClick = { showCreateDialog = true },
                                            modifier = Modifier.testTag("transfer_out_empty_add_button"),
                                        ) {
                                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Add Stock to Transfer")
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        items(filteredEntries, key = { it.id }) { entry ->
                            TransferOutItemCard(
                                entry = entry,
                                settings = settings,
                                canViewCost = canViewCost,
                                onEdit = { editingEntry = entry },
                                onDelete = { pendingDelete = entry },
                            )
                        }
                    }
                }
            }
        } else {
            when (transactionsState) {
                is UiState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 40.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                }
                is UiState.Error -> {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                            shape = RoundedCornerShape(16.dp),
                        ) {
                            Text(
                                text = transactionsState.message,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                }
                is UiState.Success -> {
                    if (savedTransactions.isEmpty()) {
                        item {
                            Card(
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, tierColors.cardBorder),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.CloudUpload,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(36.dp),
                                    )
                                    Text(
                                        text = "No Saved Transactions Yet",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = "Add items in Current and tap Save & Sync to upload each Transfer Out transaction to your Google Drive location.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    } else {
                        items(savedTransactions, key = { it.id }) { txn ->
                            SavedTransferOutTransactionCard(
                                transaction = txn,
                                settings = settings,
                                canViewCost = canViewCost,
                                isBusy = transferOutDriveUi.isBusy,
                                onSyncToDrive = {
                                    executeWithDriveToken { token ->
                                        onSyncSavedTransaction(txn, token) { _, _ -> }
                                    }
                                },
                                onOpenReport = {
                                    reportOverrideEntries = txn.items
                                    reportOverrideBranchLabel = "${txn.referenceCode} (${txn.branchNamesSummary})"
                                    showReportDialog = true
                                },
                                onDelete = { pendingDeleteTxn = txn },
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }

    if (showCreateDialog) {
        TransferOutEditorDialog(
            initial = null,
            role = role,
            settings = settings,
            catalogProducts = catalogProducts,
            recentBranches = branchSuggestions,
            onDismiss = { showCreateDialog = false },
            onSave = { ndc, desc, qty, cost, branch, notes, onError ->
                onSaveEntry(null, ndc, desc, qty, cost, branch, notes) { ok, err ->
                    if (ok) showCreateDialog = false else onError(err ?: "Failed to save item")
                }
            },
        )
    }

    editingEntry?.let { entry ->
        TransferOutEditorDialog(
            initial = entry,
            role = role,
            settings = settings,
            catalogProducts = catalogProducts,
            recentBranches = branchSuggestions,
            onDismiss = { editingEntry = null },
            onSave = { ndc, desc, qty, cost, branch, notes, onError ->
                onSaveEntry(entry.id, ndc, desc, qty, cost, branch, notes) { ok, err ->
                    if (ok) editingEntry = null else onError(err ?: "Failed to update item")
                }
            },
        )
    }

    pendingDelete?.let { entry ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Remove Transfer Item?") },
            text = { Text("Remove ${entry.description} (NDC ${entry.ndc}) from Transfer Out Stocks?") },
            confirmButton = {
                Button(onClick = {
                    onDeleteEntry(entry)
                    pendingDelete = null
                }) {
                    Text("Remove")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Cancel")
                }
            },
        )
    }

    if (showClearAllDialog) {
        AlertDialog(
            onDismissRequest = { showClearAllDialog = false },
            title = { Text("Clear All Transfer Out Items?") },
            text = { Text("Remove all ${allEntries.size} Transfer Out Stock entries from this device?") },
            confirmButton = {
                Button(onClick = {
                    onClearAllEntries()
                    showClearAllDialog = false
                }) {
                    Text("Clear All")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearAllDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    if (showReportDialog) {
        TransferOutReportDialog(
            settings = settings,
            entries = reportTargetEntries,
            includeCost = canViewCost,
            branchFilterLabel = reportOverrideBranchLabel ?: selectedBranch,
            onDismiss = {
                showReportDialog = false
                reportOverrideEntries = null
                reportOverrideBranchLabel = null
            },
            onShareText = { reportText ->
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "${settings.storeName} — Transfer Out Stocks Report")
                    putExtra(Intent.EXTRA_TEXT, reportText)
                }
                context.startActivity(Intent.createChooser(sendIntent, "Share Transfer Out Report"))
            },
            onSaveXlsx = {
                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                xlsxLauncher.launch("Knopper_Inquiry_Transfer_Out_Report_$stamp.xlsx")
            },
            onSaveCsv = {
                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                csvLauncher.launch("Knopper_Inquiry_Transfer_Out_Report_$stamp.csv")
            },
        )
    }

    if (showDriveLocationDialog) {
        TransferOutDriveLocationDialog(
            settings = settings,
            isDriveAuthorized = !driveAccessToken.isNullOrBlank(),
            transferOutDriveUi = transferOutDriveUi,
            onAuthorizeAndRefresh = {
                executeWithDriveToken { token ->
                    onLoadDriveFoldersWithToken(token)
                }
            },
            onSelectFolder = { folderId, folderName ->
                onSelectDriveFolder(folderId, folderName)
            },
            onCreateFolder = { folderName, onDone ->
                executeWithDriveToken(
                    onCancelOrError = { err -> onDone(false, err) },
                ) { token ->
                    onCreateDriveFolder(token, folderName, onDone)
                }
            },
            onLinkFolderUrl = { urlOrId, onDone ->
                executeWithDriveToken(
                    onCancelOrError = { err -> onDone(false, err) },
                ) { token ->
                    onLinkDriveFolderUrl(token, urlOrId, onDone)
                }
            },
            onSaveFolderLocally = { urlOrId, onDone ->
                onLinkDriveFolderLocally(urlOrId, onDone)
            },
            onUseSystemPickerMode = {
                onSelectDriveFolder(
                    GoogleDriveService.SYSTEM_PICKER_FOLDER_ID,
                    "System Drive / Files Picker",
                )
            },
            onDismiss = { showDriveLocationDialog = false },
        )
    }

    if (showSaveSyncDialog) {
        TransferOutSaveAndSyncDialog(
            settings = settings,
            entries = allEntries,
            canViewCost = canViewCost,
            isBusy = transferOutDriveUi.isBusy,
            statusMessage = transferOutDriveUi.statusMessage,
            activationUrl = transferOutDriveUi.activationUrl,
            onSaveAndSync = { notes, onError ->
                executeWithDriveToken(
                    onCancelOrError = { err -> onError(err) },
                ) { token ->
                    onSaveAndSyncTransaction(notes, token) { ok, _, err ->
                        if (ok) {
                            showSaveSyncDialog = false
                            selectedSection = 1
                        } else {
                            onError(err ?: "Failed to save & sync transaction.")
                        }
                    }
                }
            },
            onSaveViaSystemPicker = { notes, onError ->
                pendingSystemPickerNotes = notes
                pendingSystemPickerError = onError
                val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                systemPickerTxnLauncher.launch("Knopper_Transfer_Out_TXN-$stamp.xlsx")
            },
            onSaveOfflinePending = { notes, onError ->
                onSaveTransactionPending(notes) { ok, _, err ->
                    if (ok) {
                        showSaveSyncDialog = false
                        selectedSection = 1
                    } else {
                        onError(err ?: "Failed to save transaction locally.")
                    }
                }
            },
            onDismiss = { showSaveSyncDialog = false },
        )
    }

    if (showNewTransactionGuardDialog) {
        TransferOutNewTransactionGuardDialog(
            hasUnsavedDraftItems = allEntries.isNotEmpty(),
            draftItemCount = allEntries.size,
            draftTotalQty = allEntries.sumOf { it.quantity },
            pendingSyncCount = pendingSyncTransactions.size,
            driveFolderName = settings.transferOutDriveFolderName,
            onSaveAndSyncDraft = {
                showNewTransactionGuardDialog = false
                showSaveSyncDialog = true
            },
            onSyncPendingTransactions = {
                showNewTransactionGuardDialog = false
                selectedSection = 1
                val firstPending = pendingSyncTransactions.firstOrNull()
                if (firstPending != null) {
                    executeWithDriveToken { token ->
                        onSyncSavedTransaction(firstPending, token) { _, _ -> }
                    }
                }
            },
            onDismiss = { showNewTransactionGuardDialog = false },
        )
    }

    pendingDeleteTxn?.let { txn ->
        AlertDialog(
            onDismissRequest = { pendingDeleteTxn = null },
            title = { Text("Delete Saved Transaction?") },
            text = { Text("Remove ${txn.referenceCode} (${txn.itemCount} items) from saved history on this device? Files already uploaded to Google Drive will remain in Drive.") },
            confirmButton = {
                Button(onClick = {
                    onDeleteSavedTransaction(txn)
                    pendingDeleteTxn = null
                }) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteTxn = null }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun TransferSummaryPill(
    label: String,
    value: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = containerColor,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = value,
                fontFamily = JetBrainsMono,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun TransferOutItemCard(
    entry: TransferOutEntry,
    settings: WorkspaceSettings,
    canViewCost: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val tierColors = LocalTierColors.current
    val dateFmt = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, tierColors.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("transfer_out_card_${entry.ndc}"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = entry.description,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(6.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.QrCode2,
                                    contentDescription = "NDC",
                                    modifier = Modifier.size(13.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = "NDC: ${entry.ndc}",
                                    fontFamily = JetBrainsMono,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(6.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Store,
                                    contentDescription = "Destination branch",
                                    modifier = Modifier.size(13.dp),
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                                Text(
                                    text = entry.transferToBranchName,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("transfer_out_edit_${entry.ndc}"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = "Edit transfer item",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("transfer_out_delete_${entry.ndc}"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "Delete transfer item",
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TransferMetricTile(
                    label = "Quantity",
                    value = entry.quantity.toString(),
                    containerColor = tierColors.price2Container,
                    contentColor = tierColors.onPrice2Container,
                    modifier = Modifier.weight(if (canViewCost) 0.8f else 1f),
                )
                if (canViewCost) {
                    TransferMetricTile(
                        label = "Cost",
                        value = formatCurrency(entry.cost, settings.currencySymbol),
                        containerColor = tierColors.price3Container,
                        contentColor = tierColors.onPrice3Container,
                        modifier = Modifier.weight(1f),
                    )
                    TransferMetricTile(
                        label = "Total Cost",
                        value = formatCurrency(entry.totalCost, settings.currencySymbol),
                        containerColor = tierColors.price1Container,
                        contentColor = tierColors.onPrice1Container,
                        modifier = Modifier.weight(1.2f),
                    )
                }
            }

            val metaLine = buildString {
                if (entry.transferredBy.isNotBlank()) {
                    append("By ${entry.transferredBy} • ")
                }
                append(dateFmt.format(Date(entry.updatedAtMillis)))
                if (entry.notes.isNotBlank()) {
                    append(" • ${entry.notes}")
                }
            }
            Text(
                text = metaLine,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun TransferMetricTile(
    label: String,
    value: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = containerColor,
        shape = RoundedCornerShape(10.dp),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = value,
                fontFamily = JetBrainsMono,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun TransferOutEditorDialog(
    initial: TransferOutEntry?,
    role: StaffRole,
    settings: WorkspaceSettings,
    catalogProducts: List<ProductItem>,
    recentBranches: List<String>,
    onDismiss: () -> Unit,
    onSave: (
        ndc: String,
        description: String,
        quantity: Long,
        cost: Double,
        transferToBranchName: String,
        notes: String,
        onError: (String) -> Unit,
    ) -> Unit,
) {
    var ndc by remember { mutableStateOf(initial?.ndc.orEmpty()) }
    var description by remember { mutableStateOf(initial?.description.orEmpty()) }
    var quantityText by remember { mutableStateOf(initial?.quantity?.toString() ?: "1") }
    var costText by remember {
        mutableStateOf(
            initial?.cost?.let { String.format(Locale.US, "%.2f", it) }.orEmpty()
        )
    }
    var branchName by remember { mutableStateOf(initial?.transferToBranchName.orEmpty()) }
    var notes by remember { mutableStateOf(initial?.notes.orEmpty()) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }
    var showCatalogPicker by remember { mutableStateOf(false) }
    var showScanner by remember { mutableStateOf(false) }

    val canViewCost = role.canViewTransferCost
    val liveQty = quantityText.trim().toLongOrNull()?.coerceAtLeast(0L) ?: 0L
    val liveCost = costText.trim().toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val liveTotalCost = liveQty * liveCost

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = {
            Text(
                if (initial == null) "Add Transfer Out Stock"
                else "Edit Transfer Out Item"
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = { showCatalogPicker = true },
                        enabled = catalogProducts.isNotEmpty(),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("transfer_out_pick_catalog_button"),
                    ) {
                        Icon(Icons.Filled.Inventory2, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Pick Item", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { showScanner = true },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("transfer_out_scan_barcode_button"),
                    ) {
                        Icon(Icons.Filled.QrCodeScanner, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Scan NDC", maxLines = 1)
                    }
                }

                OutlinedTextField(
                    value = ndc,
                    onValueChange = { ndc = it; errorText = null },
                    label = { Text("NDC *") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("transfer_out_ndc_input"),
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it; errorText = null },
                    label = { Text("Description *") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("transfer_out_description_input"),
                )
                if (canViewCost) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = quantityText,
                            onValueChange = { quantityText = it; errorText = null },
                            label = { Text("Quantity *") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .weight(0.9f)
                                .testTag("transfer_out_quantity_input"),
                        )
                        OutlinedTextField(
                            value = costText,
                            onValueChange = { costText = it; errorText = null },
                            label = { Text("Cost (${settings.currencySymbol}) *") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1.1f)
                                .testTag("transfer_out_cost_input"),
                        )
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Total Cost",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                            )
                            Text(
                                text = formatCurrency(liveTotalCost, settings.currencySymbol),
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                            )
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = quantityText,
                        onValueChange = { quantityText = it; errorText = null },
                        label = { Text("Quantity *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("transfer_out_quantity_input"),
                    )
                }

                OutlinedTextField(
                    value = branchName,
                    onValueChange = { branchName = it; errorText = null },
                    label = { Text("Transfer to Branch Name *") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("transfer_out_branch_input"),
                )

                if (recentBranches.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        recentBranches.forEach { suggestion ->
                            FilterChip(
                                selected = branchName.equals(suggestion, ignoreCase = true),
                                onClick = { branchName = suggestion; errorText = null },
                                label = { Text(suggestion, maxLines = 1) },
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                if (errorText != null) {
                    Text(
                        text = errorText.orEmpty(),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isSaving,
                onClick = {
                    if (ndc.isBlank()) {
                        errorText = "NDC is required."
                        return@Button
                    }
                    if (description.isBlank()) {
                        errorText = "Description is required."
                        return@Button
                    }
                    val qty = quantityText.trim().toLongOrNull()
                    if (qty == null || qty <= 0L) {
                        errorText = "Quantity must be greater than 0."
                        return@Button
                    }
                    val cost = if (canViewCost) {
                        val parsed = costText.trim().toDoubleOrNull()
                        if (parsed == null || parsed < 0.0) {
                            errorText = "Enter a valid non-negative Cost."
                            return@Button
                        }
                        parsed
                    } else {
                        costText.trim().toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                    }
                    if (branchName.isBlank()) {
                        errorText = "Transfer to Branch Name is required."
                        return@Button
                    }
                    isSaving = true
                    errorText = null
                    onSave(ndc, description, qty, cost, branchName, notes) { msg ->
                        isSaving = false
                        errorText = msg
                    }
                },
                modifier = Modifier.testTag("transfer_out_save_button"),
            ) {
                Text(if (isSaving) "Saving…" else "Save")
            }
        },
        dismissButton = {
            TextButton(enabled = !isSaving, onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )

    if (showCatalogPicker) {
        CatalogItemPickerDialog(
            products = catalogProducts,
            settings = settings,
            canViewCost = canViewCost,
            onSelect = { product ->
                ndc = product.barcode.ifBlank { product.sku }
                description = product.name
                val defaultCost = product.netCost ?: product.price1
                costText = String.format(Locale.US, "%.2f", defaultCost)
                errorText = null
                showCatalogPicker = false
            },
            onDismiss = { showCatalogPicker = false },
        )
    }

    if (showScanner) {
        BarcodeScannerDialog(
            products = catalogProducts,
            role = role,
            settings = settings,
            captureOnly = true,
            onBarcodeCaptured = { code ->
                val matched = findProductByScannedCode(catalogProducts, code)
                if (matched != null) {
                    ndc = matched.barcode.ifBlank { matched.sku }
                    description = matched.name
                    val defaultCost = matched.netCost ?: matched.price1
                    costText = String.format(Locale.US, "%.2f", defaultCost)
                } else {
                    ndc = code
                }
                errorText = null
            },
            onDismiss = { showScanner = false },
        )
    }
}

@Composable
private fun CatalogItemPickerDialog(
    products: List<ProductItem>,
    settings: WorkspaceSettings,
    canViewCost: Boolean,
    onSelect: (ProductItem) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(products, query) {
        val q = query.trim().lowercase()
        val list = if (q.isEmpty()) {
            products
        } else {
            products.filter { item ->
                item.name.lowercase().contains(q) ||
                    item.sku.lowercase().contains(q) ||
                    item.barcode.lowercase().contains(q) ||
                    item.motherCodes.any { it.lowercase().contains(q) }
            }
        }
        list.take(60)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pick Catalog Item") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search SKU, barcode, or item name…") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 300.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(filtered, key = { it.id }) { item ->
                        val effectiveCost = item.netCost ?: item.price1
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelect(item) },
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = item.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = item.barcode.ifBlank { item.sku },
                                        fontFamily = JetBrainsMono,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    if (canViewCost) {
                                        Text(
                                            text = "Cost: ${formatCurrency(effectiveCost, settings.currencySymbol)}",
                                            fontFamily = JetBrainsMono,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    } else {
                                        Text(
                                            text = item.category.ifBlank { "General" },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        },
    )
}

@Composable
private fun TransferOutReportDialog(
    settings: WorkspaceSettings,
    entries: List<TransferOutEntry>,
    includeCost: Boolean,
    branchFilterLabel: String,
    onDismiss: () -> Unit,
    onShareText: (String) -> Unit,
    onSaveXlsx: () -> Unit,
    onSaveCsv: () -> Unit,
) {
    val reportText = remember(settings.storeName, settings.currencySymbol, entries, includeCost) {
        TransferOutReportGenerator.buildSummaryText(
            sourceStoreName = settings.storeName,
            currencySymbol = settings.currencySymbol,
            entries = entries,
            includeCost = includeCost,
        )
    }
    val headers = if (includeCost) {
        TransferOutReportGenerator.REPORT_HEADERS
    } else {
        TransferOutReportGenerator.CASHIER_REPORT_HEADERS
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (branchFilterLabel == "All Branches") "Transfer Out Stocks Report"
                else "Transfer Out Report — $branchFilterLabel"
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Columns: ${headers.joinToString(", ")}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp),
                ) {
                    Text(
                        text = reportText,
                        fontFamily = JetBrainsMono,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = onSaveXlsx,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("transfer_out_report_save_xlsx_button"),
                    ) {
                        Icon(Icons.Filled.TableView, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Save .xlsx", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onSaveCsv,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("transfer_out_report_save_csv_button"),
                    ) {
                        Icon(Icons.Filled.TableView, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Save .csv", maxLines = 1)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onShareText(reportText) },
                modifier = Modifier.testTag("transfer_out_report_share_text_button"),
            ) {
                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Share Report")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        },
    )
}
