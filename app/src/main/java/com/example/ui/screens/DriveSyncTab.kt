package com.example.ui.screens

import android.app.Activity
import android.net.Uri
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.drive.DriveAuthOutcome
import com.example.data.drive.DriveFileEntry
import com.example.data.drive.GoogleDriveService
import com.example.data.model.DriveSheetConfig
import com.example.data.model.StaffRole
import com.example.data.model.UiState
import com.example.data.model.WorkspaceSettings
import com.example.data.util.AccountColumnMapping
import com.example.data.util.ColumnMapping
import com.example.data.util.SpreadsheetParser
import com.example.data.util.WorksheetImportMode
import com.example.data.util.WorksheetTemplateGenerator
import com.example.ui.theme.LocalTierColors
import com.example.ui.viewmodel.DriveSyncUiState
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DriveSyncTab(
    role: StaffRole,
    settings: WorkspaceSettings,
    driveUi: DriveSyncUiState,
    totalProductCount: Int,
    savedConfigsState: UiState<List<DriveSheetConfig>>,
    driveService: GoogleDriveService,
    onDriveTokenObtained: (String) -> Unit,
    onRefreshDriveFiles: () -> Unit,
    onOpenDriveFile: (DriveFileEntry) -> Unit,
    onLoadPublicSheetUrl: (String) -> Unit,
    onOpenLocalDocument: (Uri) -> Unit,
    onSelectWorkbookTab: (Int) -> Unit,
    onSetImportMode: (WorksheetImportMode) -> Unit,
    onUpdateMapping: ((ColumnMapping) -> ColumnMapping) -> Unit,
    onUpdateAccountMapping: ((AccountColumnMapping) -> AccountColumnMapping) -> Unit,
    onCommitSync: () -> Unit,
    onClearWorkbook: () -> Unit,
    onResyncConfig: (DriveSheetConfig) -> Unit,
    onSyncMasterDataWithToken: (DriveSheetConfig, String) -> Unit = { _, _ -> },
    onDeleteConfig: (DriveSheetConfig) -> Unit,
    onPreviewUploadFormat: (includeExisting: Boolean) -> Unit,
    onExportXlsx: (uri: Uri, includeExisting: Boolean) -> Unit,
    onExportCsv: (uri: Uri, includeExisting: Boolean) -> Unit,
    onNotify: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val tierColors = LocalTierColors.current
    var sheetUrlInput by remember { mutableStateOf("") }
    var includeExistingCatalog by remember(totalProductCount) { mutableStateOf(totalProductCount > 0) }
    var pendingMasterSyncConfig by remember { mutableStateOf<DriveSheetConfig?>(null) }

    val configsList = (savedConfigsState as? UiState.Success)?.data.orEmpty()
    val masterRemoteConfig = remember(configsList, settings.activeDriveFileId) {
        val remote = configsList.filter {
            it.sourceType == "PUBLIC_LINK" || it.sourceType == "GOOGLE_SHEETS" || it.sourceType == "EXCEL_DRIVE"
        }
        remote.firstOrNull { it.fileId == settings.activeDriveFileId }
            ?: remote.maxByOrNull { it.lastSyncedAtMillis ?: it.updatedAtMillis }
    }

    val masterSyncResolutionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { activityResult ->
        val config = pendingMasterSyncConfig
        pendingMasterSyncConfig = null
        if (activityResult.resultCode == Activity.RESULT_OK && activityResult.data != null) {
            try {
                val token = driveService.extractTokenFromResolutionIntent(context, activityResult.data)
                if (!token.isNullOrBlank() && config != null) {
                    onSyncMasterDataWithToken(config, token)
                } else {
                    onNotify("Google Drive authorization did not return an access token.")
                }
            } catch (e: Exception) {
                onNotify(e.localizedMessage ?: "Google Drive authorization failed.")
            }
        } else {
            onNotify("Google Drive access was cancelled.")
        }
    }

    val driveResolutionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { activityResult ->
        if (activityResult.resultCode == Activity.RESULT_OK && activityResult.data != null) {
            try {
                val token = driveService.extractTokenFromResolutionIntent(context, activityResult.data)
                if (!token.isNullOrBlank()) {
                    onDriveTokenObtained(token)
                } else {
                    onNotify("Google Drive authorization did not return an access token.")
                }
            } catch (e: Exception) {
                onNotify(e.localizedMessage ?: "Google Drive authorization failed.")
            }
        } else {
            onNotify("Google Drive access was cancelled.")
        }
    }

    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onOpenLocalDocument(uri)
        }
    }

    val createXlsxLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        )
    ) { uri ->
        if (uri != null) {
            onExportXlsx(uri, includeExistingCatalog)
        }
    }

    val createCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            onExportCsv(uri, includeExistingCatalog)
        }
    }

    if (driveUi.activeWorkbook != null) {
        BackHandler { onClearWorkbook() }
        WorkbookMapperView(
            role = role,
            driveUi = driveUi,
            settings = settings,
            onBack = onClearWorkbook,
            onSelectTab = onSelectWorkbookTab,
            onSetImportMode = onSetImportMode,
            onUpdateMapping = onUpdateMapping,
            onUpdateAccountMapping = onUpdateAccountMapping,
            onCommitSync = onCommitSync,
        )
        return
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 32.dp),
    ) {
        if (driveUi.isLoading) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    if (!driveUi.syncProgress.isNullOrBlank()) {
                        Text(
                            text = driveUi.syncProgress,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }

        if (driveUi.errorMessage != null) {
            item {
                DriveApiErrorBanner(
                    errorMessage = driveUi.errorMessage,
                    activationUrl = driveUi.activationUrl,
                    onRetry = if (driveUi.isAuthorized && !driveUi.isLoading) onRefreshDriveFiles else null,
                )
            }
        }

        // Master Data Management Card (available to Cashier for item updates only, as well as Admin & Supervisor)
        if (role.canTriggerExistingSync) {
            item {
                MasterDataManagementCard(
                    settings = settings,
                    totalProductCount = totalProductCount,
                    masterRemoteConfig = masterRemoteConfig,
                    driveUi = driveUi,
                    showChangeSourceAction = false,
                    subtitleBadge = if (role == StaffRole.CASHIER) "Item Updates Only" else null,
                    syncButtonTag = "drive_sync_master_data_button",
                    onSyncMasterClick = {
                        val config = masterRemoteConfig
                        when {
                            config == null -> {
                                onNotify(
                                    if (role.canConfigureDrive) {
                                        "Connect a Google Drive file or paste a Google Sheet link below first."
                                    } else {
                                        "No master item source linked yet. Ask an Administrator to link a Google Sheet or Drive file."
                                    }
                                )
                            }
                            config.sourceType == "PUBLIC_LINK" -> onResyncConfig(config)
                            !driveUi.accessToken.isNullOrBlank() -> onResyncConfig(config)
                            else -> {
                                val activity = context as? Activity
                                if (activity == null) {
                                    onNotify("Activity context required for Google Drive sign-in.")
                                } else {
                                    scope.launch {
                                        try {
                                            when (val outcome = driveService.authorizeDriveAccess(activity)) {
                                                is DriveAuthOutcome.Authorized -> {
                                                    onSyncMasterDataWithToken(config, outcome.accessToken)
                                                }
                                                is DriveAuthOutcome.NeedsResolution -> {
                                                    pendingMasterSyncConfig = config
                                                    masterSyncResolutionLauncher.launch(
                                                        IntentSenderRequest.Builder(outcome.pendingIntent.intentSender).build()
                                                    )
                                                }
                                            }
                                        } catch (e: Exception) {
                                            onNotify(e.localizedMessage ?: "Failed to authorize Google Drive")
                                        }
                                    }
                                }
                            }
                        }
                    },
                    onChooseSourceClick = {},
                )
            }
        }

        // Active Source Status Card
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, tierColors.cardBorder),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Surface(
                        color = if (settings.activeDriveFileName != null) tierColors.price1Container else MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.size(46.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (settings.activeDriveFileName != null) Icons.Filled.CloudDone else Icons.Filled.TableChart,
                                contentDescription = null,
                                tint = if (settings.activeDriveFileName != null) tierColors.onPrice1Container else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = settings.activeDriveFileName ?: "Offline Catalog Ready",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val syncTimeText = settings.lastSyncedAtMillis?.let { millis ->
                            val fmt = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }
                            " • Synced ${fmt.format(Date(millis))}"
                        }.orEmpty()
                        Text(
                            text = if (settings.activeSheetName != null) {
                                "$totalProductCount items stored offline • ${settings.activeSheetName}$syncTimeText"
                            } else {
                                "$totalProductCount items stored offline. Connect Google Drive or paste a Google Sheet link when online to sync."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        if (role.canConfigureDrive || role.canManageCatalog) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, tierColors.cardBorder),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.worksheet_format_title),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = stringResource(R.string.worksheet_format_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        // Exact 10-column upload header strip matching user's Google Worksheet layout
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            WorksheetTemplateGenerator.ITEM_UPLOAD_HEADERS.forEachIndexed { idx, header ->
                                val isPriceCol = idx in 4..6
                                Surface(
                                    color = if (isPriceCol) tierColors.price1Container else tierColors.price3Container,
                                    shape = RoundedCornerShape(8.dp),
                                ) {
                                    Text(
                                        text = header,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isPriceCol) tierColors.onPrice1Container else tierColors.onPrice3Container,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                    )
                                }
                            }
                        }

                        if (totalProductCount > 0) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "${stringResource(R.string.worksheet_format_include_catalog)} ($totalProductCount)",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f),
                                )
                                Switch(
                                    checked = includeExistingCatalog,
                                    onCheckedChange = { includeExistingCatalog = it },
                                    modifier = Modifier.testTag("worksheet_include_catalog_switch"),
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Button(
                                onClick = { createXlsxLauncher.launch("Knopper_Inquiry_Items_Upload.xlsx") },
                                enabled = !driveUi.isLoading,
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("export_xlsx_format_button"),
                            ) {
                                Icon(Icons.Filled.Download, contentDescription = null, Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.worksheet_save_xlsx), maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { createCsvLauncher.launch("Knopper_Inquiry_Items_Upload.csv") },
                                enabled = !driveUi.isLoading,
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("export_csv_format_button"),
                            ) {
                                Icon(Icons.Filled.Download, contentDescription = null, Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.worksheet_save_csv), maxLines = 1)
                            }
                        }

                        OutlinedButton(
                            onClick = { onPreviewUploadFormat(includeExistingCatalog) },
                            enabled = !driveUi.isLoading,
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("preview_upload_format_button"),
                        ) {
                            Icon(Icons.Filled.Visibility, contentDescription = null, Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.worksheet_preview_format))
                        }
                    }
                }
            }
        }

        if (role.canConfigureDrive) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, tierColors.cardBorder),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = "Connect Worksheet Source",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Button(
                            onClick = {
                                val activity = context as? Activity
                                if (activity == null) {
                                    onNotify("Activity context required for Google Drive sign-in.")
                                    return@Button
                                }
                                scope.launch {
                                    try {
                                        when (val outcome = driveService.authorizeDriveAccess(activity)) {
                                            is DriveAuthOutcome.Authorized -> onDriveTokenObtained(outcome.accessToken)
                                            is DriveAuthOutcome.NeedsResolution -> {
                                                driveResolutionLauncher.launch(
                                                    IntentSenderRequest.Builder(outcome.pendingIntent.intentSender).build()
                                                )
                                            }
                                        }
                                    } catch (e: Exception) {
                                        onNotify(e.localizedMessage ?: "Failed to authorize Google Drive")
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("connect_google_drive_button"),
                        ) {
                            Icon(Icons.Filled.CloudSync, contentDescription = null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (driveUi.isAuthorized) "Browse Google Drive Files"
                                else "Connect Google Drive (.xlsx & Sheets)"
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                documentPickerLauncher.launch(
                                    arrayOf(
                                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                        "text/csv",
                                        "text/comma-separated-values",
                                        "application/vnd.ms-excel",
                                        "*/*",
                                    )
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("import_excel_file_button"),
                        ) {
                            Icon(Icons.Filled.FolderOpen, contentDescription = null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Import Excel (.xlsx) / CSV from Device or Drive")
                        }

                        OutlinedTextField(
                            value = sheetUrlInput,
                            onValueChange = { sheetUrlInput = it },
                            label = { Text("Or paste Google Sheets link / ID") },
                            placeholder = { Text("https://docs.google.com/spreadsheets/d/...") },
                            leadingIcon = { Icon(Icons.Filled.Link, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedButton(
                            onClick = { onLoadPublicSheetUrl(sheetUrlInput) },
                            enabled = sheetUrlInput.isNotBlank() && !driveUi.isLoading,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Load Google Sheet Link")
                        }
                    }
                }
            }
        }

        // Google Drive Files Browser
        if (driveUi.isAuthorized) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Google Drive Worksheets (${driveUi.driveFiles.size})",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    IconButton(onClick = onRefreshDriveFiles) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh Drive files")
                    }
                }
            }
            if (driveUi.driveFiles.isEmpty() && !driveUi.isLoading) {
                item {
                    Text(
                        text = "No .xlsx or Google Sheets spreadsheets found in this Drive account.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                items(driveUi.driveFiles, key = { it.id }) { file ->
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, tierColors.cardBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !driveUi.isLoading) { onOpenDriveFile(file) },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Description,
                                contentDescription = null,
                                tint = if (file.isGoogleSheet) tierColors.price1Accent else tierColors.price2Accent,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = file.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = if (file.isGoogleSheet) "Google Sheets" else "Excel Worksheet (.xlsx)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                text = "Map & Sync",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        }

        // Saved Worksheet Configurations
        item {
            Text(
                text = "Saved Worksheet Connections",
                style = MaterialTheme.typography.titleSmall,
            )
        }
        when (savedConfigsState) {
            is UiState.Loading -> {}
            is UiState.Error -> {
                item {
                    Text(
                        text = savedConfigsState.message,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            is UiState.Success -> {
                val configs = savedConfigsState.data
                if (configs.isEmpty()) {
                    item {
                        Text(
                            text = "Synced Excel or Google Sheets sources will appear here for 1-tap re-sync.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    items(configs, key = { it.id }) { cfg ->
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, tierColors.cardBorder),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = cfg.fileName,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "Tab: ${cfg.sheetName} • ${cfg.lastRowCount} rows",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (role.canTriggerExistingSync && cfg.sourceType != "LOCAL_FILE") {
                                    OutlinedButton(
                                        onClick = { onResyncConfig(cfg) },
                                        modifier = Modifier.minimumInteractiveComponentSize(),
                                    ) {
                                        Icon(Icons.Filled.Refresh, contentDescription = null, Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Re-sync")
                                    }
                                }
                                if (role.canConfigureDrive) {
                                    IconButton(
                                        onClick = { onDeleteConfig(cfg) },
                                        modifier = Modifier.minimumInteractiveComponentSize(),
                                    ) {
                                        Icon(
                                            Icons.Filled.DeleteOutline,
                                            contentDescription = "Delete saved connection",
                                            tint = MaterialTheme.colorScheme.error,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkbookMapperView(
    role: StaffRole,
    driveUi: DriveSyncUiState,
    settings: WorkspaceSettings,
    onBack: () -> Unit,
    onSelectTab: (Int) -> Unit,
    onSetImportMode: (WorksheetImportMode) -> Unit,
    onUpdateMapping: ((ColumnMapping) -> ColumnMapping) -> Unit,
    onUpdateAccountMapping: ((AccountColumnMapping) -> AccountColumnMapping) -> Unit,
    onCommitSync: () -> Unit,
) {
    val wb = driveUi.activeWorkbook ?: return
    val tab = wb.sheets.getOrNull(driveUi.selectedTabIndex) ?: wb.sheets.firstOrNull() ?: return
    val previewProductRows = remember(tab, driveUi.mapping, driveUi.importMode) {
        if (driveUi.importMode == WorksheetImportMode.PRODUCTS) {
            SpreadsheetParser.applyMapping(tab.copy(rows = tab.rows.take(15)), driveUi.mapping).take(3)
        } else emptyList()
    }
    val allAccountRows = remember(tab, driveUi.accountMapping, driveUi.importMode) {
        if (driveUi.importMode == WorksheetImportMode.ACCOUNTS) {
            SpreadsheetParser.applyAccountMapping(tab, driveUi.accountMapping)
        } else emptyList()
    }
    val previewAccountRows = remember(allAccountRows) { allAccountRows.take(3) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = wb.fileName,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${tab.rows.size} data rows detected",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (driveUi.isLoading) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                if (!driveUi.syncProgress.isNullOrBlank()) {
                    Text(
                        text = driveUi.syncProgress,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }

        if (driveUi.errorMessage != null) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = driveUi.errorMessage,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }

        if (wb.sheets.size > 1) {
            Text("Select Worksheet Tab", style = MaterialTheme.typography.titleSmall)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                wb.sheets.forEachIndexed { idx, sheet ->
                    FilterChip(
                        selected = idx == driveUi.selectedTabIndex,
                        onClick = { onSelectTab(idx) },
                        label = { Text(sheet.sheetName) },
                    )
                }
            }
        }

        Text("Import Target", style = MaterialTheme.typography.titleSmall)
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = driveUi.importMode == WorksheetImportMode.PRODUCTS,
                onClick = { onSetImportMode(WorksheetImportMode.PRODUCTS) },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                label = { Text(stringResource(R.string.import_mode_products), maxLines = 1) },
                modifier = Modifier.testTag("import_mode_products_btn"),
            )
            SegmentedButton(
                selected = driveUi.importMode == WorksheetImportMode.ACCOUNTS,
                onClick = { onSetImportMode(WorksheetImportMode.ACCOUNTS) },
                enabled = role.canManageStaffAndSettings,
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                label = { Text(stringResource(R.string.import_mode_accounts), maxLines = 1) },
                modifier = Modifier.testTag("import_mode_accounts_btn"),
            )
        }
        if (!role.canManageStaffAndSettings) {
            Text(
                text = "Only Administrators can register staff accounts from worksheets.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        val headerOptions = listOf("") + tab.headers

        if (driveUi.importMode == WorksheetImportMode.PRODUCTS) {
            Text("Map Product Columns", style = MaterialTheme.typography.titleSmall)
            ColumnDropdownSelector("SKU *", driveUi.mapping.skuColumn, headerOptions) { sel ->
                onUpdateMapping { it.copy(skuColumn = sel) }
            }
            ColumnDropdownSelector("Product Name *", driveUi.mapping.nameColumn, headerOptions) { sel ->
                onUpdateMapping { it.copy(nameColumn = sel) }
            }
            ColumnDropdownSelector("${settings.price1Label} *", driveUi.mapping.price1Column, headerOptions) { sel ->
                onUpdateMapping { it.copy(price1Column = sel) }
            }
            ColumnDropdownSelector(settings.price2Label, driveUi.mapping.price2Column, headerOptions) { sel ->
                onUpdateMapping { it.copy(price2Column = sel) }
            }
            ColumnDropdownSelector(settings.price3Label, driveUi.mapping.price3Column, headerOptions) { sel ->
                onUpdateMapping { it.copy(price3Column = sel) }
            }
            ColumnDropdownSelector("Barcode", driveUi.mapping.barcodeColumn, headerOptions) { sel ->
                onUpdateMapping { it.copy(barcodeColumn = sel) }
            }
            ColumnDropdownSelector("Category", driveUi.mapping.categoryColumn, headerOptions) { sel ->
                onUpdateMapping { it.copy(categoryColumn = sel) }
            }
            ColumnDropdownSelector("Unit", driveUi.mapping.unitColumn, headerOptions) { sel ->
                onUpdateMapping { it.copy(unitColumn = sel) }
            }
            ColumnDropdownSelector("Stock Qty", driveUi.mapping.stockColumn, headerOptions) { sel ->
                onUpdateMapping { it.copy(stockColumn = sel) }
            }
            ColumnDropdownSelector("Net Cost", driveUi.mapping.netCostColumn, headerOptions) { sel ->
                onUpdateMapping { it.copy(netCostColumn = sel) }
            }
            ColumnDropdownSelector("Mother Code (1)", driveUi.mapping.motherCode1Column, headerOptions) { sel ->
                onUpdateMapping { it.copy(motherCode1Column = sel) }
            }
            ColumnDropdownSelector("Mother Code (2)", driveUi.mapping.motherCode2Column, headerOptions) { sel ->
                onUpdateMapping { it.copy(motherCode2Column = sel) }
            }
            ColumnDropdownSelector("Mother Code (3)", driveUi.mapping.motherCode3Column, headerOptions) { sel ->
                onUpdateMapping { it.copy(motherCode3Column = sel) }
            }

            if (previewProductRows.isNotEmpty()) {
                Text("Preview (First ${previewProductRows.size} Rows)", style = MaterialTheme.typography.titleSmall)
                previewProductRows.forEach { row ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = "${row.sku} — ${row.name}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "P1: ${formatCurrency(row.price1, settings.currencySymbol)} | " +
                                    "P2: ${formatCurrency(row.price2, settings.currencySymbol)} | " +
                                    "P3: ${formatCurrency(row.price3, settings.currencySymbol)}" +
                                    if (role.canViewUnitCost && row.netCost != null) {
                                        " | Cost: ${formatCurrency(row.netCost, settings.currencySymbol)}"
                                    } else {
                                        ""
                                    },
                                style = MaterialTheme.typography.bodySmall,
                            )
                            if (row.motherCodes.isNotEmpty()) {
                                Text(
                                    text = "Mother Codes: ${row.motherCodes.joinToString(", ")}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            Button(
                onClick = onCommitSync,
                enabled = !driveUi.isLoading,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("commit_workbook_sync_button"),
            ) {
                Text("Sync ${tab.rows.size} Rows to Catalog")
            }
        } else {
            Text("Map Account Columns", style = MaterialTheme.typography.titleSmall)
            ColumnDropdownSelector("Username *", driveUi.accountMapping.usernameColumn, headerOptions) { sel ->
                onUpdateAccountMapping { it.copy(usernameColumn = sel) }
            }
            ColumnDropdownSelector("Password *", driveUi.accountMapping.passwordColumn, headerOptions) { sel ->
                onUpdateAccountMapping { it.copy(passwordColumn = sel) }
            }
            ColumnDropdownSelector("Display Name", driveUi.accountMapping.displayNameColumn, headerOptions) { sel ->
                onUpdateAccountMapping { it.copy(displayNameColumn = sel) }
            }
            ColumnDropdownSelector("Role (Admin / Supervisor / Cashier)", driveUi.accountMapping.roleColumn, headerOptions) { sel ->
                onUpdateAccountMapping { it.copy(roleColumn = sel) }
            }
            ColumnDropdownSelector("Active Status", driveUi.accountMapping.activeColumn, headerOptions) { sel ->
                onUpdateAccountMapping { it.copy(activeColumn = sel) }
            }

            if (previewAccountRows.isNotEmpty()) {
                Text("Preview (First ${previewAccountRows.size} Accounts)", style = MaterialTheme.typography.titleSmall)
                previewAccountRows.forEach { row ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = "@${row.username} — ${row.displayName}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "Role: ${row.role.displayTitle} • Password: •••••• • ${if (row.active) "Active" else "Disabled"}",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }

            Button(
                onClick = onCommitSync,
                enabled = !driveUi.isLoading && role.canManageStaffAndSettings,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("commit_accounts_sync_button"),
            ) {
                Text("Sync ${allAccountRows.size} Accounts to Staff Logins")
            }
        }
    }
}

@Composable
private fun ColumnDropdownSelector(
    label: String,
    selected: String,
    options: List<String>,
    onSelect: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = selected.ifBlank { "— Not mapped —" },
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = true },
            enabled = false,
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .clickable { expanded = true }
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option.ifBlank { "— Not mapped —" }) },
                    onClick = {
                        onSelect(option)
                        expanded = false
                    },
                )
            }
        }
    }
}
