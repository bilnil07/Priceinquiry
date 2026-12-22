package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Store
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import com.example.data.drive.GoogleDriveService
import com.example.data.model.TransferOutEntry
import com.example.data.model.TransferOutTransaction
import com.example.data.model.WorkspaceSettings
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalTierColors
import com.example.ui.viewmodel.TransferOutDriveUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun TransferOutDriveLocationBar(
    settings: WorkspaceSettings,
    isBusy: Boolean,
    onOpenLocationPicker: () -> Unit,
) {
    val tierColors = LocalTierColors.current
    val hasFolder = !settings.transferOutDriveFolderId.isNullOrBlank()
    Surface(
        color = if (hasFolder) tierColors.price1Container else MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !isBusy, onClick = onOpenLocationPicker)
            .testTag("transfer_out_drive_location_bar"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (hasFolder) Icons.Filled.CloudDone else Icons.Filled.FolderOpen,
                contentDescription = stringResource(R.string.transfer_out_drive_location),
                tint = if (hasFolder) tierColors.onPrice1Container else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Text(
                    text = stringResource(R.string.transfer_out_drive_location),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (hasFolder) {
                        tierColors.onPrice1Container.copy(alpha = 0.85f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
                Text(
                    text = settings.transferOutDriveFolderName?.takeIf { it.isNotBlank() }
                        ?: "Auto-create 'Knopper Transfer Out' or tap to choose folder",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = if (hasFolder) {
                        tierColors.onPrice1Container
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            OutlinedButton(
                onClick = onOpenLocationPicker,
                enabled = !isBusy,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("transfer_out_set_drive_location_button"),
            ) {
                Text(
                    text = if (hasFolder) "Change" else stringResource(R.string.transfer_out_set_location),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
internal fun DriveApiErrorBanner(
    errorMessage: String,
    activationUrl: String? = null,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val resolvedUrl = remember(errorMessage, activationUrl) {
        activationUrl?.takeIf { it.isNotBlank() }
            ?: GoogleDriveService.parseApiActivationUrl(errorMessage)
            ?: if (GoogleDriveService.isApiDisabledError(403, errorMessage)) {
                if (errorMessage.contains("sheets.googleapis.com", ignoreCase = true)) {
                    GoogleDriveService.DEFAULT_SHEETS_API_ACTIVATION_URL
                } else {
                    GoogleDriveService.DEFAULT_DRIVE_API_ACTIVATION_URL
                }
            } else {
                null
            }
    }
    val apiLabel = if (resolvedUrl?.contains("sheets.googleapis.com", ignoreCase = true) == true) {
        "Enable Google Sheets API"
    } else {
        "Enable Google Drive API"
    }

    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Icon(
                    imageVector = Icons.Filled.WarningAmber,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = errorMessage,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f),
                )
            }
            if (!resolvedUrl.isNullOrBlank()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(resolvedUrl)))
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("drive_api_enable_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(apiLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (onRetry != null) {
                        OutlinedButton(
                            onClick = onRetry,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("drive_api_retry_button"),
                        ) {
                            Text("Retry")
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun TransferOutDriveLocationDialog(
    settings: WorkspaceSettings,
    isDriveAuthorized: Boolean,
    transferOutDriveUi: TransferOutDriveUiState,
    onAuthorizeAndRefresh: () -> Unit,
    onSelectFolder: (folderId: String, folderName: String) -> Unit,
    onCreateFolder: (folderName: String, onDone: (Boolean, String?) -> Unit) -> Unit,
    onLinkFolderUrl: (urlOrId: String, onDone: (Boolean, String?) -> Unit) -> Unit,
    onSaveFolderLocally: (urlOrId: String, onDone: (Boolean, String?) -> Unit) -> Unit = { _, onDone -> onDone(false, null) },
    onUseSystemPickerMode: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    var newFolderName by remember { mutableStateOf("Knopper Transfer Out") }
    var folderLinkInput by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!transferOutDriveUi.isBusy) onDismiss() },
        title = { Text("Google Drive Sync Location") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Choose or create the Google Drive folder where each Transfer Out transaction (.xlsx) will be saved and synced.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                if (!settings.transferOutDriveFolderName.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Folder,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "Current: ${settings.transferOutDriveFolderName}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                if (transferOutDriveUi.isBusy) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    if (!transferOutDriveUi.statusMessage.isNullOrBlank()) {
                        Text(
                            text = transferOutDriveUi.statusMessage,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }

                Button(
                    onClick = onAuthorizeAndRefresh,
                    enabled = !transferOutDriveUi.isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("transfer_out_load_drive_folders_button"),
                ) {
                    Icon(
                        imageVector = if (isDriveAuthorized) Icons.Filled.Refresh else Icons.Filled.CloudSync,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (isDriveAuthorized) "Refresh Google Drive Folders"
                        else "Connect Google Drive & Load Folders"
                    )
                }

                OutlinedButton(
                    onClick = {
                        onUseSystemPickerMode()
                        onDismiss()
                    },
                    enabled = !transferOutDriveUi.isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("transfer_out_use_system_picker_button"),
                ) {
                    Icon(Icons.Filled.SaveAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Use System Drive / Files Picker (.xlsx)")
                }

                if (transferOutDriveUi.folders.isNotEmpty()) {
                    Text(
                        text = "Select Existing Google Drive Folder",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 170.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(transferOutDriveUi.folders, key = { it.id }) { folder ->
                            val isSelected = folder.id == settings.transferOutDriveFolderId
                            Surface(
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !transferOutDriveUi.isBusy) {
                                        onSelectFolder(folder.id, folder.name)
                                        onDismiss()
                                    }
                                    .testTag("transfer_out_drive_folder_${folder.id}"),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Folder,
                                        contentDescription = null,
                                        tint = if (isSelected) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.primary
                                        },
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = folder.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Filled.CheckCircle,
                                            contentDescription = "Selected",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it; localError = null },
                    label = { Text("Create New Google Drive Folder") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("transfer_out_new_folder_name_input"),
                )
                OutlinedButton(
                    onClick = {
                        localError = null
                        onCreateFolder(newFolderName) { ok, err ->
                            if (ok) onDismiss() else localError = err
                        }
                    },
                    enabled = !transferOutDriveUi.isBusy && newFolderName.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("transfer_out_create_folder_button"),
                ) {
                    Icon(Icons.Filled.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Create & Select Folder in Drive")
                }

                OutlinedTextField(
                    value = folderLinkInput,
                    onValueChange = { folderLinkInput = it; localError = null },
                    label = { Text("Or Paste Drive Folder URL / ID") },
                    placeholder = { Text("https://drive.google.com/drive/folders/…") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("transfer_out_folder_link_input"),
                )
                OutlinedButton(
                    onClick = {
                        localError = null
                        onLinkFolderUrl(folderLinkInput) { ok, err ->
                            if (ok) onDismiss() else localError = err
                        }
                    },
                    enabled = !transferOutDriveUi.isBusy && folderLinkInput.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("transfer_out_link_folder_button"),
                ) {
                    Icon(Icons.Filled.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Link Folder by URL")
                }

                val shownError = localError ?: transferOutDriveUi.errorMessage
                val resolvedActivationUrl = transferOutDriveUi.activationUrl
                    ?: shownError?.let { GoogleDriveService.parseApiActivationUrl(it) }
                if (!shownError.isNullOrBlank()) {
                    DriveApiErrorBanner(
                        errorMessage = shownError,
                        activationUrl = resolvedActivationUrl,
                        onRetry = if (!transferOutDriveUi.isBusy) onAuthorizeAndRefresh else null,
                    )
                    if (folderLinkInput.isNotBlank() && resolvedActivationUrl != null) {
                        OutlinedButton(
                            onClick = {
                                localError = null
                                onSaveFolderLocally(folderLinkInput) { ok, err ->
                                    if (ok) onDismiss() else localError = err
                                }
                            },
                            enabled = !transferOutDriveUi.isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("transfer_out_save_folder_locally_button"),
                        ) {
                            Text("Save Pasted Folder Link Without Verifying")
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !transferOutDriveUi.isBusy,
                onClick = onDismiss,
            ) {
                Text("Close")
            }
        },
    )
}

@Composable
internal fun TransferOutSaveAndSyncDialog(
    settings: WorkspaceSettings,
    entries: List<TransferOutEntry>,
    canViewCost: Boolean,
    isBusy: Boolean,
    statusMessage: String?,
    activationUrl: String? = null,
    onSaveAndSync: (notes: String, onError: (String) -> Unit) -> Unit,
    onSaveViaSystemPicker: (notes: String, onError: (String) -> Unit) -> Unit = { _, onError -> onError("System picker unavailable.") },
    onSaveOfflinePending: (notes: String, onError: (String) -> Unit) -> Unit,
    onDismiss: () -> Unit,
) {
    var notes by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }
    val totalQty = remember(entries) { entries.sumOf { it.quantity } }
    val totalCost = remember(entries) { entries.sumOf { it.totalCost } }
    val branches = remember(entries) {
        entries.map { it.transferToBranchName.trim() }.filter { it.isNotEmpty() }.distinct()
    }

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        title = { Text("Save & Sync Transaction") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Save this Transfer Out transaction and upload its spreadsheet to your Google Drive location before creating a new transaction.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "${entries.size} item(s) • Total Qty: $totalQty",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        if (canViewCost) {
                            Text(
                                text = "Total Cost: ${formatCurrency(totalCost, settings.currencySymbol)}",
                                fontFamily = JetBrainsMono,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Text(
                            text = "Branch(es): ${branches.joinToString(", ").ifBlank { "Unspecified" }}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Text(
                            text = "Google Drive: ${settings.transferOutDriveFolderName?.takeIf { it.isNotBlank() } ?: "Knopper Transfer Out (auto-create)"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Transaction Remarks / Reference (optional)") },
                    singleLine = true,
                    enabled = !isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("transfer_out_txn_notes_input"),
                )

                if (isBusy) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    if (!statusMessage.isNullOrBlank()) {
                        Text(
                            text = statusMessage,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }

                OutlinedButton(
                    onClick = {
                        errorText = null
                        onSaveViaSystemPicker(notes) { err -> errorText = err }
                    },
                    enabled = !isBusy && entries.isNotEmpty(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("transfer_out_system_picker_sync_button"),
                ) {
                    Icon(Icons.Filled.SaveAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save via System Drive / Files Picker (.xlsx)")
                }

                if (!errorText.isNullOrBlank()) {
                    DriveApiErrorBanner(
                        errorMessage = errorText.orEmpty(),
                        activationUrl = activationUrl,
                    )
                    OutlinedButton(
                        onClick = {
                            errorText = null
                            onSaveOfflinePending(notes) { err -> errorText = err }
                        },
                        enabled = !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("transfer_out_save_offline_pending_button"),
                    ) {
                        Text("Save Offline (Pending Drive Sync)")
                    }
                }
            }
        },
        confirmButton = {
            val usePickerPrimary = settings.transferOutDriveFolderId == GoogleDriveService.SYSTEM_PICKER_FOLDER_ID
            Button(
                enabled = !isBusy && entries.isNotEmpty(),
                onClick = {
                    errorText = null
                    if (usePickerPrimary) {
                        onSaveViaSystemPicker(notes) { err -> errorText = err }
                    } else {
                        onSaveAndSync(notes) { err -> errorText = err }
                    }
                },
                modifier = Modifier.testTag("transfer_out_confirm_save_sync_button"),
            ) {
                Icon(
                    imageVector = if (usePickerPrimary) Icons.Filled.SaveAlt else Icons.Filled.CloudUpload,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    when {
                        isBusy -> "Syncing…"
                        usePickerPrimary -> "Save to Drive Picker"
                        else -> "Save & Sync to Drive"
                    }
                )
            }
        },
        dismissButton = {
            TextButton(enabled = !isBusy, onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

@Composable
internal fun TransferOutNewTransactionGuardDialog(
    hasUnsavedDraftItems: Boolean,
    draftItemCount: Int,
    draftTotalQty: Long,
    pendingSyncCount: Int,
    driveFolderName: String?,
    onSaveAndSyncDraft: () -> Unit,
    onSyncPendingTransactions: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Filled.WarningAmber,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        title = {
            Text(
                if (hasUnsavedDraftItems) "Save & Sync Current Transaction First"
                else "Sync Pending Transaction Before New"
            )
        },
        text = {
            val locationLabel = driveFolderName?.takeIf { it.isNotBlank() } ?: "Google Drive location"
            Text(
                text = if (hasUnsavedDraftItems) {
                    "You currently have $draftItemCount item(s) ($draftTotalQty qty) in this Transfer Out transaction. " +
                        "Please save and sync it to $locationLabel before creating a new Transfer Out transaction."
                } else {
                    "You have $pendingSyncCount saved transaction(s) waiting to sync to $locationLabel. " +
                        "Sync pending transactions to Google Drive before starting a new one."
                },
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    if (hasUnsavedDraftItems) onSaveAndSyncDraft() else onSyncPendingTransactions()
                },
                modifier = Modifier.testTag("transfer_out_guard_proceed_button"),
            ) {
                Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    if (hasUnsavedDraftItems) "Save & Sync Now"
                    else "Sync Pending Now"
                )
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
internal fun SavedTransferOutTransactionCard(
    transaction: TransferOutTransaction,
    settings: WorkspaceSettings,
    canViewCost: Boolean,
    isBusy: Boolean,
    onSyncToDrive: () -> Unit,
    onOpenReport: () -> Unit,
    onDelete: () -> Unit,
) {
    val tierColors = LocalTierColors.current
    val dateFmt = remember { SimpleDateFormat("MMM d, yyyy HH:mm", Locale.getDefault()) }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, tierColors.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("transfer_out_txn_card_${transaction.referenceCode}"),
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
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = transaction.referenceCode,
                        fontFamily = JetBrainsMono,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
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
                                    text = transaction.branchNamesSummary,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        val isSynced = transaction.isSynced
                        Surface(
                            color = if (isSynced) tierColors.price1Container else MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(6.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            ) {
                                Icon(
                                    imageVector = if (isSynced) Icons.Filled.CloudDone else Icons.Filled.WarningAmber,
                                    contentDescription = if (isSynced) "Synced to Google Drive" else "Pending Drive sync",
                                    modifier = Modifier.size(13.dp),
                                    tint = if (isSynced) tierColors.onPrice1Container else MaterialTheme.colorScheme.onErrorContainer,
                                )
                                Text(
                                    text = if (isSynced) "Synced to Drive" else "Pending Sync",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSynced) tierColors.onPrice1Container else MaterialTheme.colorScheme.onErrorContainer,
                                )
                            }
                        }
                    }
                }

                IconButton(
                    onClick = onDelete,
                    enabled = !isBusy,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("transfer_out_txn_delete_${transaction.referenceCode}"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "Delete saved transaction",
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    color = tierColors.price2Container,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                        Text(
                            text = "Items / Qty",
                            style = MaterialTheme.typography.labelSmall,
                            color = tierColors.onPrice2Container.copy(alpha = 0.85f),
                        )
                        Text(
                            text = "${transaction.itemCount} / ${transaction.totalQuantity}",
                            fontFamily = JetBrainsMono,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = tierColors.onPrice2Container,
                        )
                    }
                }
                if (canViewCost) {
                    Surface(
                        color = tierColors.price1Container,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                            Text(
                                text = "Total Cost",
                                style = MaterialTheme.typography.labelSmall,
                                color = tierColors.onPrice1Container.copy(alpha = 0.85f),
                            )
                            Text(
                                text = formatCurrency(transaction.totalCost, settings.currencySymbol),
                                fontFamily = JetBrainsMono,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = tierColors.onPrice1Container,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            val meta = buildString {
                if (transaction.createdBy.isNotBlank()) {
                    append("By ${transaction.createdBy} • ")
                }
                append(dateFmt.format(Date(transaction.createdAtMillis)))
                if (!transaction.driveFileName.isNullOrBlank()) {
                    append(" • Drive: ${transaction.driveFolderName ?: "My Drive"}/${transaction.driveFileName}")
                }
                if (transaction.notes.isNotBlank()) {
                    append(" • ${transaction.notes}")
                }
            }
            Text(
                text = meta,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            if (!transaction.syncError.isNullOrBlank() && !transaction.isSynced) {
                Text(
                    text = transaction.syncError,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onOpenReport,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("transfer_out_txn_report_${transaction.referenceCode}"),
                ) {
                    Icon(Icons.Filled.Assessment, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("View Report", maxLines = 1)
                }
                Button(
                    onClick = onSyncToDrive,
                    enabled = !isBusy,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("transfer_out_txn_sync_${transaction.referenceCode}"),
                ) {
                    Icon(
                        imageVector = if (transaction.isSynced) Icons.Filled.Refresh else Icons.Filled.CloudUpload,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (transaction.isSynced) "Re-sync Drive" else "Sync to Drive", maxLines = 1)
                }
            }
        }
    }
}
