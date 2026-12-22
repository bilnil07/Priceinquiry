package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ProductItem
import com.example.data.model.StaffRole
import com.example.data.model.UiState
import com.example.data.model.WorkspaceSettings
import com.example.ui.components.BarcodeScannerDialog
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalTierColors
import java.text.NumberFormat
import java.util.Locale

@Composable
fun InquiryTab(
    role: StaffRole,
    settings: WorkspaceSettings,
    productsState: UiState<List<ProductItem>>,
    categories: List<String>,
    totalProductCount: Int,
    searchQuery: String,
    selectedCategory: String,
    selectedPriceFocus: Int,
    showAdminUnitCost: Boolean = false,
    onToggleAdminUnitCost: () -> Unit = {},
    onSearchChange: (String) -> Unit,
    onCategoryChange: (String) -> Unit,
    onPriceFocusChange: (Int) -> Unit,
    onSaveProduct: (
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
    ) -> Unit,
    onDeleteProduct: (ProductItem) -> Unit,
    onNavigateToDriveSync: () -> Unit,
    onLoadStarterCatalog: () -> Unit,
    onOpenScanner: () -> Unit,
    pendingCreateBarcode: String? = null,
    onConsumePendingCreateBarcode: () -> Unit = {},
) {
    var editingProduct by remember { mutableStateOf<ProductItem?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var createInitialBarcode by remember { mutableStateOf("") }
    var pendingDelete by remember { mutableStateOf<ProductItem?>(null) }

    LaunchedEffect(pendingCreateBarcode) {
        if (!pendingCreateBarcode.isNullOrBlank() && role.canManageCatalog) {
            createInitialBarcode = pendingCreateBarcode
            showCreateDialog = true
            onConsumePendingCreateBarcode()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Spacer(Modifier.height(4.dp))
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text("Search SKU, barcode, or product name…") },
                leadingIcon = {
                    Icon(Icons.Filled.Search, contentDescription = "Search products")
                },
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { onSearchChange("") },
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            ) {
                                Icon(Icons.Filled.Clear, contentDescription = "Clear search")
                            }
                        }
                        IconButton(
                            onClick = onOpenScanner,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("inquiry_scan_barcode_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.QrCodeScanner,
                                contentDescription = stringResource(R.string.action_scan_barcode),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("inquiry_search_field"),
            )

            // Price Level Focus Filter Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = selectedPriceFocus == 0,
                    onClick = { onPriceFocusChange(0) },
                    label = { Text("All Tiers") },
                    modifier = Modifier.testTag("filter_tier_all"),
                )
                listOf(1, 2, 3).forEach { level ->
                    if (settings.isLevelAllowedForRole(level, role)) {
                        FilterChip(
                            selected = selectedPriceFocus == level,
                            onClick = { onPriceFocusChange(level) },
                            label = { Text(settings.labelForLevel(level)) },
                            modifier = Modifier.testTag("filter_tier_$level"),
                        )
                    }
                }
                if (role.canViewUnitCost) {
                    FilterChip(
                        selected = showAdminUnitCost,
                        onClick = onToggleAdminUnitCost,
                        leadingIcon = {
                            Icon(
                                imageVector = if (showAdminUnitCost) {
                                    Icons.Filled.Visibility
                                } else {
                                    Icons.Filled.VisibilityOff
                                },
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        label = { Text(stringResource(R.string.unit_cost_label)) },
                        modifier = Modifier.testTag("filter_toggle_unit_cost"),
                    )
                }
            }

            when (productsState) {
                is UiState.Loading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                is UiState.Error -> {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = productsState.message,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
                is UiState.Success -> {
                    val filtered = productsState.data

                    if (totalProductCount > 0) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            categories.forEach { cat ->
                                FilterChip(
                                    selected = selectedCategory == cat,
                                    onClick = { onCategoryChange(cat) },
                                    label = { Text(cat) },
                                )
                            }
                        }
                    }

                    if (totalProductCount == 0) {
                        EmptyCatalogState(
                            role = role,
                            onConnectDrive = onNavigateToDriveSync,
                            onAddManual = { showCreateDialog = true },
                            onLoadStarter = onLoadStarterCatalog,
                        )
                    } else if (filtered.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Search,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(44.dp),
                                )
                                Text(
                                    text = "No matching items for \"$searchQuery\"",
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                TextButton(onClick = {
                                    onSearchChange("")
                                    onCategoryChange("All")
                                }) {
                                    Text("Reset Filters")
                                }
                            }
                        }
                    } else {
                        Text(
                            text = "${filtered.size} item${if (filtered.size == 1) "" else "s"}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(bottom = 88.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(filtered, key = { it.id }) { item ->
                                ProductPriceCard(
                                    product = item,
                                    role = role,
                                    settings = settings,
                                    priceFocus = selectedPriceFocus,
                                    showAdminUnitCost = showAdminUnitCost,
                                    onEdit = { editingProduct = item },
                                    onDelete = { pendingDelete = item },
                                )
                            }
                        }
                    }
                }
            }
        }

        if (role.canManageCatalog) {
            FloatingActionButton(
                onClick = { showCreateDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
                    .testTag("add_product_fab"),
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Add product")
            }
        }
    }

    if (showCreateDialog) {
        ProductEditorDialog(
            initial = null,
            initialBarcode = createInitialBarcode,
            role = role,
            settings = settings,
            onSave = { sku, barcode, name, category, unit, p1, p2, p3, stock, netCost, motherCodes, notes, onDone ->
                onSaveProduct(null, sku, barcode, name, category, unit, p1, p2, p3, stock, netCost, motherCodes, notes, onDone)
            },
            onDismiss = {
                showCreateDialog = false
                createInitialBarcode = ""
            },
        )
    }

    val productToEdit = editingProduct
    if (productToEdit != null) {
        ProductEditorDialog(
            initial = productToEdit,
            initialBarcode = productToEdit.barcode,
            role = role,
            settings = settings,
            onSave = { sku, barcode, name, category, unit, p1, p2, p3, stock, netCost, motherCodes, notes, onDone ->
                onSaveProduct(productToEdit.id, sku, barcode, name, category, unit, p1, p2, p3, stock, netCost, motherCodes, notes, onDone)
            },
            onDismiss = { editingProduct = null },
        )
    }

    val productToDelete = pendingDelete
    if (productToDelete != null) {
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete Product?") },
            text = { Text("Remove ${productToDelete.name} (${productToDelete.sku}) from the price catalog?") },
            confirmButton = {
                Button(onClick = {
                    onDeleteProduct(productToDelete)
                    pendingDelete = null
                }) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun ProductPriceCard(
    product: ProductItem,
    role: StaffRole,
    settings: WorkspaceSettings,
    priceFocus: Int,
    showAdminUnitCost: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val tierColors = LocalTierColors.current
    val visibleLevels = remember(priceFocus, role, settings.cashierAllowedLevels) {
        val base = if (priceFocus in 1..3) listOf(priceFocus) else listOf(1, 2, 3)
        base.filter { settings.isLevelAllowedForRole(it, role) }.ifEmpty { listOf(1) }
    }
    val displayBarcode = product.barcode.ifBlank { product.sku }
    val displayCategory = product.category.ifBlank { "General" }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, tierColors.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("product_card_${product.sku}"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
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
                        text = product.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (displayBarcode.isNotBlank()) {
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
                                        contentDescription = "Barcode",
                                        modifier = Modifier.size(14.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = displayBarcode,
                                        fontFamily = JetBrainsMono,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(6.dp),
                        ) {
                            Text(
                                text = displayCategory,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                }

                if (role.canEditPrices) {
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        IconButton(
                            onClick = onEdit,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("edit_product_${product.sku}"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Edit,
                                contentDescription = "Edit prices",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("delete_product_${product.sku}"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = "Delete product",
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }

            // Price 1 / Price 2 / Price 3 Tiles
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                visibleLevels.forEach { level ->
                    val (bg, fg) = when (level) {
                        1 -> tierColors.price1Container to tierColors.onPrice1Container
                        2 -> tierColors.price2Container to tierColors.onPrice2Container
                        else -> tierColors.price3Container to tierColors.onPrice3Container
                    }
                    PriceTierTile(
                        label = settings.labelForLevel(level),
                        formattedPrice = formatCurrency(
                            product.priceForLevel(level),
                            settings.currencySymbol
                        ),
                        containerColor = bg,
                        contentColor = fg,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            if (role.canViewUnitCost && showAdminUnitCost) {
                val formattedCost = product.netCost?.let {
                    formatCurrency(it, settings.currencySymbol)
                } ?: stringResource(R.string.unit_cost_not_set)
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("product_unit_cost_${product.sku}"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.unit_cost_label),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                        Text(
                            text = formattedCost,
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PriceTierTile(
    label: String,
    formattedPrice: String,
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
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = contentColor.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = formattedPrice,
                fontFamily = JetBrainsMono,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium,
                color = contentColor,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun EmptyCatalogState(
    role: StaffRole,
    onConnectDrive: () -> Unit,
    onAddManual: () -> Unit,
    onLoadStarter: () -> Unit,
) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, LocalTierColors.current.cardBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.size(60.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Inventory2,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(30.dp),
                        )
                    }
                }
                Text(
                    text = "No Products in Price Catalog",
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    text = if (role.canManageCatalog) {
                        "Connect a Google Drive Excel or Sheets worksheet, add items manually, or load a starter 3-tier price template."
                    } else {
                        "Sync master data from Drive Sync to load item updates, or ask an Administrator to link a catalog sheet."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (role.canConfigureDrive || role.canTriggerExistingSync) {
                    Button(
                        onClick = onConnectDrive,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("empty_connect_drive_btn"),
                    ) {
                        Icon(Icons.Filled.CloudSync, contentDescription = null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (role.canConfigureDrive) "Connect Google Drive Worksheet"
                            else "Sync Master Data (Item Updates)"
                        )
                    }
                }
                if (role.canManageCatalog) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = onAddManual,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Add Item")
                        }
                        OutlinedButton(
                            onClick = onLoadStarter,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("load_starter_catalog_btn"),
                        ) {
                            Text("Load Starter")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProductEditorDialog(
    initial: ProductItem?,
    initialBarcode: String = initial?.barcode.orEmpty(),
    role: StaffRole,
    settings: WorkspaceSettings,
    onSave: (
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
    ) -> Unit,
    onDismiss: () -> Unit,
) {
    var sku by remember { mutableStateOf(initial?.sku.orEmpty()) }
    var barcode by remember { mutableStateOf(initialBarcode) }
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var category by remember { mutableStateOf(initial?.category.orEmpty()) }
    var unit by remember { mutableStateOf(initial?.unit ?: "pc") }
    var price1Text by remember { mutableStateOf(initial?.price1?.toString().orEmpty()) }
    var price2Text by remember { mutableStateOf(initial?.price2?.toString().orEmpty()) }
    var price3Text by remember { mutableStateOf(initial?.price3?.toString().orEmpty()) }
    var netCostText by remember { mutableStateOf(initial?.netCost?.toString().orEmpty()) }
    var motherCodesText by remember { mutableStateOf(initial?.motherCodes?.joinToString(", ").orEmpty()) }
    var stockText by remember { mutableStateOf(initial?.stockQty?.toString() ?: "0") }
    var notes by remember { mutableStateOf(initial?.notes.orEmpty()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }
    var showBarcodeCapture by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = { Text(if (initial == null) "Add Product & Tier Prices" else "Edit ${initial.sku}") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = sku,
                    onValueChange = { sku = it },
                    label = { Text("SKU / Code *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Description / Name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = barcode,
                        onValueChange = { barcode = it },
                        label = { Text("Barcode") },
                        singleLine = true,
                        trailingIcon = {
                            IconButton(
                                onClick = { showBarcodeCapture = true },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("editor_scan_barcode_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.QrCodeScanner,
                                    contentDescription = stringResource(R.string.action_scan_barcode),
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        },
                        modifier = Modifier.weight(1.15f),
                    )
                    OutlinedTextField(
                        value = unit,
                        onValueChange = { unit = it },
                        label = { Text("Unit") },
                        singleLine = true,
                        modifier = Modifier.weight(0.65f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = category,
                        onValueChange = { category = it },
                        label = { Text("Category") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = stockText,
                        onValueChange = { stockText = it },
                        label = { Text("Stock") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(0.7f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = netCostText,
                        onValueChange = { netCostText = it },
                        label = { Text(stringResource(R.string.net_cost_label)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = price1Text,
                        onValueChange = { price1Text = it },
                        label = { Text("${settings.price1Label} *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = price2Text,
                        onValueChange = { price2Text = it },
                        label = { Text(settings.price2Label) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = price3Text,
                        onValueChange = { price3Text = it },
                        label = { Text(settings.price3Label) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                OutlinedTextField(
                    value = motherCodesText,
                    onValueChange = { motherCodesText = it },
                    label = { Text("Mother Codes (comma-separated)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (errorMsg != null) {
                    Text(
                        text = errorMsg!!,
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
                    val p1 = price1Text.toDoubleOrNull()
                    val p2 = price2Text.toDoubleOrNull() ?: p1
                    val p3 = price3Text.toDoubleOrNull() ?: p2
                    val stock = stockText.toLongOrNull() ?: 0L
                    val trimmedCost = netCostText.trim()
                    val parsedCost = if (trimmedCost.isEmpty()) null else trimmedCost.toDoubleOrNull()
                    if (trimmedCost.isNotEmpty() && (parsedCost == null || parsedCost < 0.0)) {
                        errorMsg = "Enter a valid non-negative Net Cost."
                        return@Button
                    }
                    if (sku.isBlank() || name.isBlank() || p1 == null || p1 < 0) {
                        errorMsg = "Enter a valid SKU, Name, and Price 1."
                        return@Button
                    }
                    val parsedMothers = motherCodesText
                        .split(',', ';', '\n')
                        .map { it.trim().take(64) }
                        .filter { it.isNotEmpty() }
                        .distinct()
                        .take(5)

                    isSaving = true
                    errorMsg = null
                    onSave(
                        sku,
                        barcode,
                        name,
                        category,
                        unit,
                        p1,
                        (p2 ?: p1).coerceAtLeast(0.0),
                        (p3 ?: p1).coerceAtLeast(0.0),
                        stock.coerceAtLeast(0L),
                        parsedCost,
                        parsedMothers,
                        notes,
                    ) { ok, err ->
                        isSaving = false
                        if (ok) onDismiss() else errorMsg = err
                    }
                },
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

    if (showBarcodeCapture) {
        BarcodeScannerDialog(
            products = emptyList(),
            role = role,
            settings = settings,
            captureOnly = true,
            onBarcodeCaptured = { scanned ->
                barcode = scanned
            },
            onDismiss = { showBarcodeCapture = false },
        )
    }
}

fun formatCurrency(amount: Double, symbol: String): String {
    val nf = NumberFormat.getNumberInstance(Locale.US).apply {
        minimumFractionDigits = 2
        maximumFractionDigits = 2
    }
    return "$symbol${nf.format(amount)}"
}
