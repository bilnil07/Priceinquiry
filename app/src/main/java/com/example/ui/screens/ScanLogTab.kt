package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TableView
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.BarcodeScanLogEntry
import com.example.data.model.StaffRole
import com.example.data.model.UiState
import com.example.data.model.WorkspaceSettings
import com.example.data.util.UnfoundReportGenerator
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalTierColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class ScanLogFilter(val label: String) {
    UNFOUND("Unfound"),
    NEEDS_DETAILS("Needs Details"),
    DETAILS_READY("Details Ready"),
    ALL_SCANS("All Scans"),
}

@Composable
fun ScanLogTab(
    role: StaffRole,
    settings: WorkspaceSettings,
    scanLogsState: UiState<List<BarcodeScanLogEntry>>,
    onOpenScanner: () -> Unit,
    onSaveDetails: (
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
    ) -> Unit,
    onPromoteToCatalog: (BarcodeScanLogEntry, (Boolean, String?) -> Unit) -> Unit,
    onDeleteLog: (BarcodeScanLogEntry) -> Unit,
    onClearResolved: () -> Unit,
    onExportReportCsv: (Uri, List<BarcodeScanLogEntry>) -> Unit,
    onExportReportXlsx: (Uri, List<BarcodeScanLogEntry>) -> Unit,
    pendingEditUnfoundCode: String? = null,
    onConsumePendingEditUnfoundCode: () -> Unit = {},
) {
    val context = LocalContext.current
    val tierColors = LocalTierColors.current

    var selectedFilter by rememberSaveable { mutableStateOf(ScanLogFilter.UNFOUND) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var editingEntry by remember { mutableStateOf<BarcodeScanLogEntry?>(null) }
    var showReportDialog by remember { mutableStateOf(false) }

    val allLogs = (scanLogsState as? UiState.Success)?.data.orEmpty()
    val unfoundLogs = remember(allLogs) { allLogs.filter { !it.matched } }
    val pendingUnfoundCount = remember(unfoundLogs) { unfoundLogs.count { !it.resolved } }
    val needsDetailsCount = remember(unfoundLogs) { unfoundLogs.count { !it.resolved && !it.hasDetailsInput } }
    val detailsReadyCount = remember(unfoundLogs) { unfoundLogs.count { !it.resolved && it.hasDetailsInput } }
    val resolvedUnfoundCount = remember(unfoundLogs) { unfoundLogs.count { it.resolved } }

    LaunchedEffect(pendingEditUnfoundCode, allLogs) {
        val targetCode = pendingEditUnfoundCode?.trim()
        if (!targetCode.isNullOrEmpty() && scanLogsState is UiState.Success) {
            val found = allLogs.firstOrNull {
                !it.matched && it.scannedCode.equals(targetCode, ignoreCase = true)
            }
            if (found != null) {
                selectedFilter = ScanLogFilter.UNFOUND
                editingEntry = found
                onConsumePendingEditUnfoundCode()
            }
        }
    }

    val filteredLogs = remember(allLogs, selectedFilter, searchQuery) {
        val byFilter = when (selectedFilter) {
            ScanLogFilter.UNFOUND -> allLogs.filter { !it.matched }
            ScanLogFilter.NEEDS_DETAILS -> allLogs.filter { !it.matched && !it.resolved && !it.hasDetailsInput }
            ScanLogFilter.DETAILS_READY -> allLogs.filter { !it.matched && !it.resolved && it.hasDetailsInput }
            ScanLogFilter.ALL_SCANS -> allLogs
        }
        val q = searchQuery.trim().lowercase()
        val searched = if (q.isEmpty()) {
            byFilter
        } else {
            byFilter.filter { entry ->
                entry.scannedCode.lowercase().contains(q) ||
                    entry.expectedName.lowercase().contains(q) ||
                    entry.expectedCategory.lowercase().contains(q) ||
                    entry.notes.lowercase().contains(q) ||
                    entry.matchedProductName.orEmpty().lowercase().contains(q) ||
                    entry.reportedBy.lowercase().contains(q)
            }
        }
        searched.sortedWith(
            compareBy<BarcodeScanLogEntry> { it.matched }
                .thenBy { it.resolved }
                .thenByDescending { it.lastScannedAtMillis }
        )
    }

    val xlsxReportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        )
    ) { uri ->
        if (uri != null) {
            onExportReportXlsx(uri, unfoundLogs)
        }
    }

    val csvReportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            onExportReportCsv(uri, unfoundLogs)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("scan_log_list"),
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
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Barcode Scanner Log",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "Track unfound barcodes, record what each item is supposed to be, and generate audit reports.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ScanSummaryPill(
                            label = "Pending",
                            value = pendingUnfoundCount.toString(),
                            containerColor = tierColors.price3Container,
                            contentColor = tierColors.onPrice3Container,
                            modifier = Modifier.weight(1f),
                        )
                        ScanSummaryPill(
                            label = "Needs Details",
                            value = needsDetailsCount.toString(),
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f),
                        )
                        ScanSummaryPill(
                            label = "Ready",
                            value = detailsReadyCount.toString(),
                            containerColor = tierColors.price1Container,
                            contentColor = tierColors.onPrice1Container,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = onOpenScanner,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("scan_log_scan_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.QrCodeScanner,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Scan Barcode", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Button(
                            onClick = { showReportDialog = true },
                            enabled = unfoundLogs.isNotEmpty(),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("scan_log_generate_report_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Assessment,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.scan_log_generate_report),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search unfound barcode, expected item, notes…") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Filled.Clear, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("scan_log_search_field"),
            )
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ScanLogFilter.entries.forEach { filter ->
                    val countSuffix = when (filter) {
                        ScanLogFilter.UNFOUND -> " (${unfoundLogs.size})"
                        ScanLogFilter.NEEDS_DETAILS -> " ($needsDetailsCount)"
                        ScanLogFilter.DETAILS_READY -> " ($detailsReadyCount)"
                        ScanLogFilter.ALL_SCANS -> " (${allLogs.size})"
                    }
                    FilterChip(
                        selected = selectedFilter == filter,
                        onClick = { selectedFilter = filter },
                        label = { Text("${filter.label}$countSuffix") },
                        modifier = Modifier.testTag("scan_log_filter_${filter.name.lowercase()}"),
                    )
                }
                if (resolvedUnfoundCount > 0) {
                    TextButton(
                        onClick = onClearResolved,
                        modifier = Modifier.testTag("scan_log_clear_resolved_button"),
                    ) {
                        Text("Clear Resolved ($resolvedUnfoundCount)")
                    }
                }
            }
        }

        when (scanLogsState) {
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
                            text = scanLogsState.message,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
            }

            is UiState.Success -> {
                if (filteredLogs.isEmpty()) {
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
                                    imageVector = Icons.Filled.QrCodeScanner,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(36.dp),
                                )
                                Text(
                                    text = if (allLogs.isEmpty()) {
                                        "No barcodes logged yet"
                                    } else {
                                        "No items match this filter"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = "Whenever a scanned barcode is not in your catalog, it appears here automatically so staff can input what it is supposed to be.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                } else {
                    items(filteredLogs, key = { it.id }) { entry ->
                        ScanLogItemCard(
                            entry = entry,
                            role = role,
                            settings = settings,
                            onEditDetails = { editingEntry = entry },
                            onPromoteToCatalog = {
                                onPromoteToCatalog(entry) { _, err ->
                                    if (err != null) {
                                        editingEntry = entry
                                    }
                                }
                            },
                            onDelete = { onDeleteLog(entry) },
                        )
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }

    editingEntry?.let { entry ->
        UnfoundDetailsDialog(
            entry = entry,
            settings = settings,
            onDismiss = { editingEntry = null },
            onSave = { name, category, p1, p2, p3, netCost, qty, notes, resolved, onError ->
                onSaveDetails(
                    entry.id,
                    name,
                    category,
                    p1,
                    p2,
                    p3,
                    netCost,
                    qty,
                    notes,
                    resolved,
                ) { ok, err ->
                    if (ok) {
                        editingEntry = null
                    } else {
                        onError(err ?: "Failed to save item details")
                    }
                }
            },
        )
    }

    if (showReportDialog) {
        UnfoundReportDialog(
            settings = settings,
            unfoundEntries = unfoundLogs,
            onDismiss = { showReportDialog = false },
            onShareText = { reportText ->
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "${settings.storeName} — Unfound Barcode Items Report")
                    putExtra(Intent.EXTRA_TEXT, reportText)
                }
                context.startActivity(Intent.createChooser(sendIntent, "Share Unfound Items Report"))
            },
            onSaveXlsx = {
                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                xlsxReportLauncher.launch("Knopper_Inquiry_Unfound_Report_$stamp.xlsx")
            },
            onSaveCsv = {
                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                csvReportLauncher.launch("Knopper_Inquiry_Unfound_Report_$stamp.csv")
            },
        )
    }
}

@Composable
private fun ScanSummaryPill(
    label: String,
    value: String,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color,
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
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = contentColor,
            )
        }
    }
}

@Composable
private fun ScanLogItemCard(
    entry: BarcodeScanLogEntry,
    role: StaffRole,
    settings: WorkspaceSettings,
    onEditDetails: () -> Unit,
    onPromoteToCatalog: () -> Unit,
    onDelete: () -> Unit,
) {
    val tierColors = LocalTierColors.current
    val dateFmt = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }

    val (statusLabel, statusBg, statusFg) = when {
        entry.matched -> Triple(
            "Found in Catalog",
            tierColors.price1Container,
            tierColors.onPrice1Container,
        )
        entry.resolved -> Triple(
            "Resolved",
            tierColors.price1Container,
            tierColors.onPrice1Container,
        )
        entry.hasDetailsInput -> Triple(
            "Details Ready",
            tierColors.price2Container,
            tierColors.onPrice2Container,
        )
        else -> Triple(
            "Needs Details",
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
        )
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, tierColors.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("scan_log_card_${entry.scannedCode}"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.QrCode2,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = entry.scannedCode,
                                fontFamily = JetBrainsMono,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Surface(
                        color = tierColors.price3Container,
                        shape = RoundedCornerShape(6.dp),
                    ) {
                        Text(
                            text = "${entry.scanCount}x",
                            fontFamily = JetBrainsMono,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = tierColors.onPrice3Container,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                        )
                    }
                }

                Surface(
                    color = statusBg,
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = if (entry.matched || entry.resolved) {
                                Icons.Filled.CheckCircle
                            } else {
                                Icons.Filled.ErrorOutline
                            },
                            contentDescription = null,
                            tint = statusFg,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = statusFg,
                        )
                    }
                }
            }

            if (entry.matched) {
                Text(
                    text = entry.matchedProductName.orEmpty().ifBlank { "Matched Catalog Product" },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
            } else if (entry.hasDetailsInput) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = entry.expectedName.ifBlank { "(Category/Price notes saved — add item name)" },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    if (entry.expectedCategory.isNotBlank()) {
                        Text(
                            text = "Category: ${entry.expectedCategory}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    val pricingSummary = buildList {
                        entry.expectedPrice1?.let { add("P1 ${formatCurrency(it, settings.currencySymbol)}") }
                        entry.expectedPrice2?.let { add("P2 ${formatCurrency(it, settings.currencySymbol)}") }
                        entry.expectedPrice3?.let { add("P3 ${formatCurrency(it, settings.currencySymbol)}") }
                        entry.expectedNetCost?.let { add("Cost ${formatCurrency(it, settings.currencySymbol)}") }
                        entry.expectedQty?.let { add("Qty $it") }
                    }
                    if (pricingSummary.isNotEmpty()) {
                        Text(
                            text = pricingSummary.joinToString("  •  "),
                            fontFamily = JetBrainsMono,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    if (entry.notes.isNotBlank()) {
                        Text(
                            text = "Notes: ${entry.notes}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                Text(
                    text = "Not found in catalog — tap 'Input Details' to record what this item is supposed to be.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Last: ${dateFmt.format(Date(entry.lastScannedAtMillis))}" +
                        if (entry.reportedBy.isNotBlank()) " • ${entry.reportedBy}" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (!entry.matched) {
                        OutlinedButton(
                            onClick = onEditDetails,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("scan_log_edit_button_${entry.scannedCode}"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.EditNote,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (entry.hasDetailsInput) "Edit Details" else "Input Details",
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }

                    if (!entry.matched &&
                        !entry.resolved &&
                        role.canManageCatalog &&
                        entry.expectedName.isNotBlank() &&
                        entry.expectedPrice1 != null
                    ) {
                        Button(
                            onClick = onPromoteToCatalog,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("scan_log_promote_button_${entry.scannedCode}"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AddCircleOutline,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Add Item", style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("scan_log_delete_button_${entry.scannedCode}"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "Delete scan log entry",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun UnfoundDetailsDialog(
    entry: BarcodeScanLogEntry,
    settings: WorkspaceSettings,
    onDismiss: () -> Unit,
    onSave: (
        expectedName: String,
        expectedCategory: String,
        expectedPrice1: Double?,
        expectedPrice2: Double?,
        expectedPrice3: Double?,
        expectedNetCost: Double?,
        expectedQty: Long?,
        notes: String,
        resolved: Boolean,
        onError: (String) -> Unit,
    ) -> Unit,
) {
    var expectedName by remember(entry.id) { mutableStateOf(entry.expectedName) }
    var expectedCategory by remember(entry.id) { mutableStateOf(entry.expectedCategory) }
    var price1Text by remember(entry.id) {
        mutableStateOf(entry.expectedPrice1?.let { String.format(Locale.US, "%.2f", it) }.orEmpty())
    }
    var price2Text by remember(entry.id) {
        mutableStateOf(entry.expectedPrice2?.let { String.format(Locale.US, "%.2f", it) }.orEmpty())
    }
    var price3Text by remember(entry.id) {
        mutableStateOf(entry.expectedPrice3?.let { String.format(Locale.US, "%.2f", it) }.orEmpty())
    }
    var netCostText by remember(entry.id) {
        mutableStateOf(entry.expectedNetCost?.let { String.format(Locale.US, "%.2f", it) }.orEmpty())
    }
    var qtyText by remember(entry.id) {
        mutableStateOf(entry.expectedQty?.toString().orEmpty())
    }
    var notes by remember(entry.id) { mutableStateOf(entry.notes) }
    var resolved by remember(entry.id) { mutableStateOf(entry.resolved) }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Expected Item Details")
                Text(
                    text = "Barcode: ${entry.scannedCode}",
                    fontFamily = JetBrainsMono,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = expectedName,
                    onValueChange = { expectedName = it; errorText = null },
                    label = { Text("Supposed Item Description *") },
                    placeholder = { Text("e.g. 10CC Syringe (Terumo) 100's") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("unfound_expected_name_field"),
                )
                OutlinedTextField(
                    value = expectedCategory,
                    onValueChange = { expectedCategory = it },
                    label = { Text("Category") },
                    placeholder = { Text("e.g. Medical Supplies") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("unfound_expected_category_field"),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = price1Text,
                        onValueChange = { price1Text = it; errorText = null },
                        label = { Text("Price #1 (${settings.currencySymbol})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("unfound_expected_price1_field"),
                    )
                    OutlinedTextField(
                        value = price2Text,
                        onValueChange = { price2Text = it; errorText = null },
                        label = { Text("Price #2 (${settings.currencySymbol})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("unfound_expected_price2_field"),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = price3Text,
                        onValueChange = { price3Text = it; errorText = null },
                        label = { Text("Price #3 (${settings.currencySymbol})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("unfound_expected_price3_field"),
                    )
                    OutlinedTextField(
                        value = netCostText,
                        onValueChange = { netCostText = it; errorText = null },
                        label = { Text("Net Cost (${settings.currencySymbol})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("unfound_expected_netcost_field"),
                    )
                }
                OutlinedTextField(
                    value = qtyText,
                    onValueChange = { qtyText = it; errorText = null },
                    label = { Text("Counted / Expected Qty") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("unfound_expected_qty_field"),
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes / Shelf Location / Supplier") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("unfound_notes_field"),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Mark as Resolved",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = "Toggle on once verified or added to your sheet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = resolved,
                        onCheckedChange = { resolved = it },
                    )
                }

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
                onClick = {
                    if (expectedName.trim().isEmpty()) {
                        errorText = "Enter what the item is supposed to be."
                        return@Button
                    }
                    val p1 = price1Text.trim().takeIf { it.isNotEmpty() }?.let { raw ->
                        raw.toDoubleOrNull()?.takeIf { it >= 0.0 }
                            ?: run { errorText = "Invalid Price #1 amount."; return@Button }
                    }
                    val p2 = price2Text.trim().takeIf { it.isNotEmpty() }?.let { raw ->
                        raw.toDoubleOrNull()?.takeIf { it >= 0.0 }
                            ?: run { errorText = "Invalid Price #2 amount."; return@Button }
                    }
                    val p3 = price3Text.trim().takeIf { it.isNotEmpty() }?.let { raw ->
                        raw.toDoubleOrNull()?.takeIf { it >= 0.0 }
                            ?: run { errorText = "Invalid Price #3 amount."; return@Button }
                    }
                    val cost = netCostText.trim().takeIf { it.isNotEmpty() }?.let { raw ->
                        raw.toDoubleOrNull()?.takeIf { it >= 0.0 }
                            ?: run { errorText = "Invalid Net Cost amount."; return@Button }
                    }
                    val qty = qtyText.trim().takeIf { it.isNotEmpty() }?.let { raw ->
                        raw.toLongOrNull()?.takeIf { it >= 0L }
                            ?: run { errorText = "Invalid quantity."; return@Button }
                    }
                    onSave(
                        expectedName,
                        expectedCategory,
                        p1,
                        p2,
                        p3,
                        cost,
                        qty,
                        notes,
                        resolved,
                    ) { msg -> errorText = msg }
                },
                modifier = Modifier.testTag("save_unfound_details_button"),
            ) {
                Text("Save Details")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

@Composable
private fun UnfoundReportDialog(
    settings: WorkspaceSettings,
    unfoundEntries: List<BarcodeScanLogEntry>,
    onDismiss: () -> Unit,
    onShareText: (String) -> Unit,
    onSaveXlsx: () -> Unit,
    onSaveCsv: () -> Unit,
) {
    val reportText = remember(settings.storeName, settings.currencySymbol, unfoundEntries) {
        UnfoundReportGenerator.buildSummaryText(
            storeName = settings.storeName,
            currencySymbol = settings.currencySymbol,
            entries = unfoundEntries,
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Unfound Items Report") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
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
                            .testTag("report_save_xlsx_button"),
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
                            .testTag("report_save_csv_button"),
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
                modifier = Modifier.testTag("report_share_text_button"),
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
