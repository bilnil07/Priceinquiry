package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Inventory2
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.example.data.model.BranchEntry
import com.example.data.model.ItemAdjustmentEntry
import com.example.data.model.ProductItem
import com.example.data.model.StaffRole
import com.example.data.model.UiState
import com.example.data.model.WorkspaceSettings
import com.example.data.util.ItemAdjustmentReportGenerator
import com.example.ui.components.BarcodeScannerDialog
import com.example.ui.components.findProductByScannedCode
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalTierColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val REMARK_PRESETS = listOf(
    "Counting Error",
    "Damaged",
    "Expired",
    "Missing / Shrinkage",
    "Unposted Sale",
    "Receiving Discrepancy",
)

@Composable
fun InventoryTab(
    role: StaffRole,
    settings: WorkspaceSettings,
    adjustmentsState: UiState<List<ItemAdjustmentEntry>>,
    catalogProducts: List<ProductItem>,
    savedBranches: List<BranchEntry> = emptyList(),
    onSaveEntry: (
        existingId: String?,
        nbc: String,
        description: String,
        posQty: Long,
        actualQty: Long,
        branchName: String,
        remarks: String,
        onDone: (Boolean, String?) -> Unit,
    ) -> Unit,
    onDeleteEntry: (ItemAdjustmentEntry) -> Unit,
    onClearAllEntries: () -> Unit,
    onExportReportCsv: (Uri, List<ItemAdjustmentEntry>) -> Unit,
    onExportReportXlsx: (Uri, List<ItemAdjustmentEntry>) -> Unit,
) {
    val context = LocalContext.current
    val tierColors = LocalTierColors.current

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedBranch by rememberSaveable { mutableStateOf("All Branches") }
    var varianceFilter by rememberSaveable { mutableStateOf("All") } // All, Short, Over
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingEntry by remember { mutableStateOf<ItemAdjustmentEntry?>(null) }
    var pendingDelete by remember { mutableStateOf<ItemAdjustmentEntry?>(null) }
    var showClearAllDialog by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }

    val allEntries = (adjustmentsState as? UiState.Success)?.data.orEmpty()
    val branchNames = remember(allEntries) {
        allEntries.map { it.branchName.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .sorted()
    }
    val branchSuggestions = remember(branchNames, savedBranches, settings.storeName) {
        (savedBranches.map { it.branchName.trim() } + branchNames + listOf(settings.storeName.trim()))
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
            .sorted()
    }
    if (selectedBranch != "All Branches" && branchNames.none { it.equals(selectedBranch, ignoreCase = true) }) {
        selectedBranch = "All Branches"
    }

    val filteredEntries = remember(allEntries, selectedBranch, varianceFilter, searchQuery) {
        val byBranch = if (selectedBranch == "All Branches") {
            allEntries
        } else {
            allEntries.filter { it.branchName.equals(selectedBranch, ignoreCase = true) }
        }
        val byVariance = when (varianceFilter) {
            "Short" -> byBranch.filter { it.variance < 0L }
            "Over" -> byBranch.filter { it.variance > 0L }
            else -> byBranch
        }
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) {
            byVariance
        } else {
            byVariance.filter { entry ->
                entry.nbc.lowercase().contains(q) ||
                    entry.description.lowercase().contains(q) ||
                    entry.branchName.lowercase().contains(q) ||
                    entry.remarks.lowercase().contains(q)
            }
        }
    }

    val reportTargetEntries = if (selectedBranch == "All Branches" && varianceFilter == "All" && searchQuery.isBlank()) {
        allEntries
    } else {
        filteredEntries
    }
    val totalPosQty = remember(filteredEntries) { filteredEntries.sumOf { it.posQty } }
    val totalActualQty = remember(filteredEntries) { filteredEntries.sumOf { it.actualQty } }
    val netVariance = totalActualQty - totalPosQty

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

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("inventory_list"),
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
                                    imageVector = Icons.AutoMirrored.Filled.FactCheck,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.inventory_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "Log items that did not tally between POS Qty and Actual Qty, then generate reports.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        InventorySummaryPill(
                            label = "Adjusted",
                            value = filteredEntries.size.toString(),
                            containerColor = tierColors.price2Container,
                            contentColor = tierColors.onPrice2Container,
                            modifier = Modifier.weight(0.9f),
                        )
                        InventorySummaryPill(
                            label = "POS Qty",
                            value = totalPosQty.toString(),
                            containerColor = tierColors.price3Container,
                            contentColor = tierColors.onPrice3Container,
                            modifier = Modifier.weight(1f),
                        )
                        InventorySummaryPill(
                            label = "Actual Qty",
                            value = totalActualQty.toString(),
                            containerColor = tierColors.price1Container,
                            contentColor = tierColors.onPrice1Container,
                            modifier = Modifier.weight(1f),
                        )
                        InventorySummaryPill(
                            label = "Net Diff",
                            value = if (netVariance > 0) "+$netVariance" else netVariance.toString(),
                            containerColor = when {
                                netVariance < 0 -> MaterialTheme.colorScheme.errorContainer
                                netVariance > 0 -> MaterialTheme.colorScheme.tertiaryContainer
                                else -> MaterialTheme.colorScheme.surfaceVariant
                            },
                            contentColor = when {
                                netVariance < 0 -> MaterialTheme.colorScheme.onErrorContainer
                                netVariance > 0 -> MaterialTheme.colorScheme.onTertiaryContainer
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.weight(0.9f),
                        )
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
                                .testTag("inventory_add_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.inventory_add_item),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Button(
                            onClick = { showReportDialog = true },
                            enabled = reportTargetEntries.isNotEmpty(),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("inventory_generate_report_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Assessment,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.inventory_generate_report),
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
                placeholder = { Text("Search NBC, description, branch, or remarks…") },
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
                    .testTag("inventory_search_field"),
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
                        selected = selectedBranch == "All Branches" && varianceFilter == "All",
                        onClick = {
                            selectedBranch = "All Branches"
                            varianceFilter = "All"
                        },
                        label = { Text("All (${allEntries.size})") },
                        modifier = Modifier.testTag("inventory_filter_all"),
                    )
                    val shortCount = allEntries.count { it.variance < 0L }
                    val overCount = allEntries.count { it.variance > 0L }
                    FilterChip(
                        selected = varianceFilter == "Short",
                        onClick = {
                            varianceFilter = if (varianceFilter == "Short") "All" else "Short"
                        },
                        label = { Text("Short (-) ($shortCount)") },
                    )
                    FilterChip(
                        selected = varianceFilter == "Over",
                        onClick = {
                            varianceFilter = if (varianceFilter == "Over") "All" else "Over"
                        },
                        label = { Text("Over (+) ($overCount)") },
                    )
                    branchNames.forEach { branch ->
                        val count = allEntries.count { it.branchName.equals(branch, ignoreCase = true) }
                        FilterChip(
                            selected = selectedBranch.equals(branch, ignoreCase = true),
                            onClick = {
                                selectedBranch = if (selectedBranch.equals(branch, ignoreCase = true)) {
                                    "All Branches"
                                } else {
                                    branch
                                }
                            },
                            label = { Text("$branch ($count)") },
                        )
                    }
                    TextButton(
                        onClick = { showClearAllDialog = true },
                        modifier = Modifier.testTag("inventory_clear_all_button"),
                    ) {
                        Text("Clear All")
                    }
                }
            }
        }

        when (adjustmentsState) {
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
                            text = adjustmentsState.message,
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
                                    imageVector = Icons.AutoMirrored.Filled.FactCheck,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(38.dp),
                                )
                                Text(
                                    text = if (allEntries.isEmpty()) {
                                        "No Item Adjustment Records Yet"
                                    } else {
                                        "No matching adjustment records"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = "Tap Add Adjustment to pick an item or scan its NBC, enter POS Qty and Actual Qty, select the branch, and note the remarks.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (allEntries.isEmpty()) {
                                    Button(
                                        onClick = { showCreateDialog = true },
                                        modifier = Modifier.testTag("inventory_empty_add_button"),
                                    ) {
                                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Record Adjustment")
                                    }
                                }
                            }
                        }
                    }
                } else {
                    items(filteredEntries, key = { it.id }) { entry ->
                        ItemAdjustmentCard(
                            entry = entry,
                            onEdit = { editingEntry = entry },
                            onDelete = { pendingDelete = entry },
                        )
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }

    if (showCreateDialog) {
        ItemAdjustmentEditorDialog(
            initial = null,
            role = role,
            settings = settings,
            catalogProducts = catalogProducts,
            branchSuggestions = branchSuggestions,
            onDismiss = { showCreateDialog = false },
            onSave = { nbc, desc, posQty, actualQty, branch, remarks, onError ->
                onSaveEntry(null, nbc, desc, posQty, actualQty, branch, remarks) { ok, err ->
                    if (ok) showCreateDialog = false else onError(err ?: "Failed to save adjustment")
                }
            },
        )
    }

    editingEntry?.let { entry ->
        ItemAdjustmentEditorDialog(
            initial = entry,
            role = role,
            settings = settings,
            catalogProducts = catalogProducts,
            branchSuggestions = branchSuggestions,
            onDismiss = { editingEntry = null },
            onSave = { nbc, desc, posQty, actualQty, branch, remarks, onError ->
                onSaveEntry(entry.id, nbc, desc, posQty, actualQty, branch, remarks) { ok, err ->
                    if (ok) editingEntry = null else onError(err ?: "Failed to update adjustment")
                }
            },
        )
    }

    pendingDelete?.let { entry ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Remove Adjustment Record?") },
            text = { Text("Remove ${entry.description} (NBC ${entry.nbc}) from Item Adjustment Record?") },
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
            title = { Text("Clear All Adjustment Records?") },
            text = { Text("Remove all ${allEntries.size} Item Adjustment Record entries from this device?") },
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
        ItemAdjustmentReportDialog(
            settings = settings,
            entries = reportTargetEntries,
            branchFilterLabel = selectedBranch,
            onDismiss = { showReportDialog = false },
            onShareText = { reportText ->
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "${settings.storeName} — Item Adjustment Record Report")
                    putExtra(Intent.EXTRA_TEXT, reportText)
                }
                context.startActivity(Intent.createChooser(sendIntent, "Share Item Adjustment Report"))
            },
            onSaveXlsx = {
                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                xlsxLauncher.launch("Knopper_Inquiry_Item_Adjustment_Record_$stamp.xlsx")
            },
            onSaveCsv = {
                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                csvLauncher.launch("Knopper_Inquiry_Item_Adjustment_Record_$stamp.csv")
            },
        )
    }
}

@Composable
private fun InventorySummaryPill(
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
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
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
private fun ItemAdjustmentCard(
    entry: ItemAdjustmentEntry,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val tierColors = LocalTierColors.current
    val dateFmt = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }
    val diff = entry.variance
    val diffLabel = when {
        diff > 0L -> "+$diff"
        else -> diff.toString()
    }
    val diffContainer = when {
        diff < 0L -> MaterialTheme.colorScheme.errorContainer
        diff > 0L -> MaterialTheme.colorScheme.tertiaryContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val diffContent = when {
        diff < 0L -> MaterialTheme.colorScheme.onErrorContainer
        diff > 0L -> MaterialTheme.colorScheme.onTertiaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, tierColors.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("inventory_card_${entry.nbc}"),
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
                                    contentDescription = "NBC",
                                    modifier = Modifier.size(13.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = "NBC: ${entry.nbc}",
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
                                    contentDescription = "Branch Name",
                                    modifier = Modifier.size(13.dp),
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                                Text(
                                    text = entry.branchName,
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
                            .testTag("inventory_edit_${entry.nbc}"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = "Edit adjustment record",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("inventory_delete_${entry.nbc}"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "Delete adjustment record",
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                InventoryMetricTile(
                    label = "POS Qty",
                    value = entry.posQty.toString(),
                    containerColor = tierColors.price2Container,
                    contentColor = tierColors.onPrice2Container,
                    modifier = Modifier.weight(1f),
                )
                InventoryMetricTile(
                    label = "Actual Qty",
                    value = entry.actualQty.toString(),
                    containerColor = tierColors.price1Container,
                    contentColor = tierColors.onPrice1Container,
                    modifier = Modifier.weight(1f),
                )
                InventoryMetricTile(
                    label = "Variance",
                    value = diffLabel,
                    containerColor = diffContainer,
                    contentColor = diffContent,
                    modifier = Modifier.weight(1f),
                )
            }

            if (entry.remarks.isNotBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Remarks: ${entry.remarks}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }

            val metaLine = buildString {
                if (entry.adjustedBy.isNotBlank()) {
                    append("By ${entry.adjustedBy} • ")
                }
                append(dateFmt.format(Date(entry.updatedAtMillis)))
            }
            Text(
                text = metaLine,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun InventoryMetricTile(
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
private fun ItemAdjustmentEditorDialog(
    initial: ItemAdjustmentEntry?,
    role: StaffRole,
    settings: WorkspaceSettings,
    catalogProducts: List<ProductItem>,
    branchSuggestions: List<String>,
    onDismiss: () -> Unit,
    onSave: (
        nbc: String,
        description: String,
        posQty: Long,
        actualQty: Long,
        branchName: String,
        remarks: String,
        onError: (String) -> Unit,
    ) -> Unit,
) {
    var nbc by remember { mutableStateOf(initial?.nbc.orEmpty()) }
    var description by remember { mutableStateOf(initial?.description.orEmpty()) }
    var posQtyText by remember { mutableStateOf(initial?.posQty?.toString() ?: "") }
    var actualQtyText by remember { mutableStateOf(initial?.actualQty?.toString() ?: "") }
    var branchName by remember {
        mutableStateOf(
            initial?.branchName?.ifBlank { settings.storeName } ?: settings.storeName
        )
    }
    var remarks by remember { mutableStateOf(initial?.remarks.orEmpty()) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }
    var showCatalogPicker by remember { mutableStateOf(false) }
    var showScanner by remember { mutableStateOf(false) }

    val parsedPos = posQtyText.trim().toLongOrNull()
    val parsedActual = actualQtyText.trim().toLongOrNull()
    val liveVariance = if (parsedPos != null && parsedActual != null) parsedActual - parsedPos else null

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = {
            Text(
                if (initial == null) "Add Item Adjustment Record"
                else "Edit Item Adjustment Record"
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
                            .testTag("inventory_pick_catalog_button"),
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
                            .testTag("inventory_scan_nbc_button"),
                    ) {
                        Icon(Icons.Filled.QrCodeScanner, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Scan NBC", maxLines = 1)
                    }
                }

                OutlinedTextField(
                    value = nbc,
                    onValueChange = { nbc = it; errorText = null },
                    label = { Text("NBC *") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("inventory_nbc_input"),
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it; errorText = null },
                    label = { Text("Description *") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("inventory_description_input"),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = posQtyText,
                        onValueChange = { posQtyText = it; errorText = null },
                        label = { Text("POS Qty *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("inventory_pos_qty_input"),
                    )
                    OutlinedTextField(
                        value = actualQtyText,
                        onValueChange = { actualQtyText = it; errorText = null },
                        label = { Text("Actual Qty *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("inventory_actual_qty_input"),
                    )
                }

                if (liveVariance != null) {
                    val statusColorBg = when {
                        liveVariance < 0L -> MaterialTheme.colorScheme.errorContainer
                        liveVariance > 0L -> MaterialTheme.colorScheme.tertiaryContainer
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    }
                    val statusColorFg = when {
                        liveVariance < 0L -> MaterialTheme.colorScheme.onErrorContainer
                        liveVariance > 0L -> MaterialTheme.colorScheme.onTertiaryContainer
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    val varianceDesc = when {
                        liveVariance < 0L -> "$liveVariance (Short)"
                        liveVariance > 0L -> "+$liveVariance (Over)"
                        else -> "0 (Tallied)"
                    }
                    Surface(
                        color = statusColorBg,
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
                                text = "Discrepancy / Adjustment",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = statusColorFg,
                            )
                            Text(
                                text = varianceDesc,
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleSmall,
                                color = statusColorFg,
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = branchName,
                    onValueChange = { branchName = it; errorText = null },
                    label = { Text("Branch Name *") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("inventory_branch_input"),
                )

                if (branchSuggestions.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        branchSuggestions.forEach { suggestion ->
                            FilterChip(
                                selected = branchName.equals(suggestion, ignoreCase = true),
                                onClick = { branchName = suggestion; errorText = null },
                                label = { Text(suggestion, maxLines = 1) },
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = remarks,
                    onValueChange = { remarks = it; errorText = null },
                    label = { Text("Remarks") },
                    placeholder = { Text("Reason for adjustment (e.g., Damaged, Counting Error)") },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("inventory_remarks_input"),
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    REMARK_PRESETS.forEach { preset ->
                        FilterChip(
                            selected = remarks.equals(preset, ignoreCase = true),
                            onClick = { remarks = preset; errorText = null },
                            label = { Text(preset, maxLines = 1) },
                        )
                    }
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
                enabled = !isSaving,
                onClick = {
                    if (nbc.isBlank()) {
                        errorText = "NBC is required."
                        return@Button
                    }
                    if (description.isBlank()) {
                        errorText = "Description is required."
                        return@Button
                    }
                    val posQty = posQtyText.trim().toLongOrNull()
                    if (posQty == null || posQty < 0L) {
                        errorText = "Enter a valid non-negative POS Qty."
                        return@Button
                    }
                    val actualQty = actualQtyText.trim().toLongOrNull()
                    if (actualQty == null || actualQty < 0L) {
                        errorText = "Enter a valid non-negative Actual Qty."
                        return@Button
                    }
                    if (branchName.isBlank()) {
                        errorText = "Branch Name is required."
                        return@Button
                    }
                    isSaving = true
                    errorText = null
                    onSave(nbc, description, posQty, actualQty, branchName, remarks) { msg ->
                        isSaving = false
                        errorText = msg
                    }
                },
                modifier = Modifier.testTag("inventory_save_button"),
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
        AdjustmentCatalogPickerDialog(
            products = catalogProducts,
            onSelect = { product ->
                nbc = product.barcode.ifBlank { product.sku }
                description = product.name
                posQtyText = product.stockQty.toString()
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
                    nbc = matched.barcode.ifBlank { matched.sku }
                    description = matched.name
                    posQtyText = matched.stockQty.toString()
                } else {
                    nbc = code
                }
                errorText = null
            },
            onDismiss = { showScanner = false },
        )
    }
}

@Composable
private fun AdjustmentCatalogPickerDialog(
    products: List<ProductItem>,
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
                    placeholder = { Text("Search NBC, SKU, barcode, or item name…") },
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
                                    Text(
                                        text = "POS Qty: ${item.stockQty}",
                                        fontFamily = JetBrainsMono,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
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
private fun ItemAdjustmentReportDialog(
    settings: WorkspaceSettings,
    entries: List<ItemAdjustmentEntry>,
    branchFilterLabel: String,
    onDismiss: () -> Unit,
    onShareText: (String) -> Unit,
    onSaveXlsx: () -> Unit,
    onSaveCsv: () -> Unit,
) {
    val reportText = remember(settings.storeName, entries) {
        ItemAdjustmentReportGenerator.buildSummaryText(
            sourceStoreName = settings.storeName,
            entries = entries,
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (branchFilterLabel == "All Branches") "Item Adjustment Record Report"
                else "Item Adjustment Report — $branchFilterLabel"
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Columns: ${ItemAdjustmentReportGenerator.REPORT_HEADERS.joinToString(", ")}",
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
                            .testTag("inventory_report_save_xlsx_button"),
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
                            .testTag("inventory_report_save_csv_button"),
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
                modifier = Modifier.testTag("inventory_report_share_text_button"),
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
