package com.example.ui.screens

import android.app.Activity
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Store
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.drive.DriveAuthOutcome
import com.example.data.drive.GoogleDriveService
import com.example.data.model.AuditLogEntry
import com.example.data.model.BranchEntry
import com.example.data.model.DriveSheetConfig
import com.example.data.model.StaffMember
import com.example.data.model.StaffRole
import com.example.data.model.UiState
import com.example.data.model.WorkspaceSettings
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalTierColors
import com.example.ui.viewmodel.DriveSyncUiState
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AdminTab(
    activeStaff: StaffMember,
    settings: WorkspaceSettings,
    totalProductCount: Int,
    themeMode: AppThemeMode,
    onSelectThemeMode: (AppThemeMode) -> Unit,
    showAdminUnitCost: Boolean = true,
    onSetShowAdminUnitCost: (Boolean) -> Unit = {},
    staffState: UiState<List<StaffMember>>,
    branchesState: UiState<List<BranchEntry>> = UiState.Success(emptyList()),
    auditLogsState: UiState<List<AuditLogEntry>>,
    driveConfigsState: UiState<List<DriveSheetConfig>>,
    driveUi: DriveSyncUiState,
    driveService: GoogleDriveService,
    onSyncMasterData: (DriveSheetConfig) -> Unit,
    onSyncMasterDataWithToken: (DriveSheetConfig, String) -> Unit,
    onOpenLocalDocument: (Uri) -> Unit,
    onNavigateToDriveSync: () -> Unit,
    onNotify: (String) -> Unit,
    onSaveSettings: (
        storeName: String,
        currencySymbol: String,
        price1Label: String,
        price2Label: String,
        price3Label: String,
        cashierAllowedLevels: List<String>,
        onDone: (Boolean, String?) -> Unit,
    ) -> Unit,
    onSaveStaff: (
        existing: StaffMember?,
        username: String,
        displayName: String,
        role: StaffRole,
        newPinPlain: String?,
        clearPin: Boolean,
        active: Boolean,
        onDone: (Boolean, String?) -> Unit,
    ) -> Unit,
    onDeleteStaff: (StaffMember) -> Unit,
    onSaveBranch: (
        existing: BranchEntry?,
        branchName: String,
        address: String,
        contactDetails: String,
        notes: String,
        onDone: (Boolean, String?) -> Unit,
    ) -> Unit = { _, _, _, _, _, onDone -> onDone(true, null) },
    onDeleteBranch: (BranchEntry) -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isAdmin = activeStaff.staffRole.canManageStaffAndSettings
    val canSyncMaster = activeStaff.staffRole.canTriggerExistingSync
    val sections = remember(isAdmin) {
        if (isAdmin) listOf("Staff", "Branches", "Settings", "Audit Log")
        else listOf("Audit Log", "Settings")
    }
    var selectedSection by remember { mutableIntStateOf(0) }
    var editingStaff by remember { mutableStateOf<StaffMember?>(null) }
    var showCreateStaff by remember { mutableStateOf(false) }
    var editingBranch by remember { mutableStateOf<BranchEntry?>(null) }
    var showCreateBranch by remember { mutableStateOf(false) }
    var showMasterSourceDialog by remember { mutableStateOf(false) }
    var pendingDriveSyncConfig by remember { mutableStateOf<DriveSheetConfig?>(null) }

    val savedConfigs = (driveConfigsState as? UiState.Success)?.data.orEmpty()
    val masterRemoteConfig = remember(savedConfigs, settings.activeDriveFileId) {
        val remote = savedConfigs.filter {
            it.sourceType == "PUBLIC_LINK" || it.sourceType == "GOOGLE_SHEETS" || it.sourceType == "EXCEL_DRIVE"
        }
        remote.firstOrNull { it.fileId == settings.activeDriveFileId }
            ?: remote.maxByOrNull { it.lastSyncedAtMillis ?: it.updatedAtMillis }
    }

    val driveResolutionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { activityResult ->
        val config = pendingDriveSyncConfig
        pendingDriveSyncConfig = null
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

    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onOpenLocalDocument(uri)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (canSyncMaster) {
            MasterDataManagementCard(
                settings = settings,
                totalProductCount = totalProductCount,
                masterRemoteConfig = masterRemoteConfig,
                driveUi = driveUi,
                onSyncMasterClick = {
                    val config = masterRemoteConfig
                    when {
                        config == null -> showMasterSourceDialog = true
                        config.sourceType == "PUBLIC_LINK" -> onSyncMasterData(config)
                        !driveUi.accessToken.isNullOrBlank() -> onSyncMasterData(config)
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
                                                pendingDriveSyncConfig = config
                                                driveResolutionLauncher.launch(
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
                onChooseSourceClick = { showMasterSourceDialog = true },
            )
        }

        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            sections.forEachIndexed { idx, label ->
                SegmentedButton(
                    selected = selectedSection == idx,
                    onClick = { selectedSection = idx },
                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = sections.size),
                    label = {
                        Text(
                            text = label,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelMedium,
                        )
                    },
                    modifier = Modifier.testTag("admin_section_${label.lowercase().replace(" ", "_")}"),
                )
            }
        }

        val currentSectionName = sections.getOrElse(selectedSection) { sections.first() }
        val branchCount = (branchesState as? UiState.Success)?.data?.size ?: 0
        when (currentSectionName) {
            "Staff" -> {
                StaffManagementSection(
                    activeStaffId = activeStaff.id,
                    staffState = staffState,
                    onAddClick = { showCreateStaff = true },
                    onEditClick = { editingStaff = it },
                    onDeleteClick = onDeleteStaff,
                )
            }
            "Branches" -> {
                BranchManagementSection(
                    branchesState = branchesState,
                    onAddClick = { showCreateBranch = true },
                    onEditClick = { editingBranch = it },
                    onDeleteClick = onDeleteBranch,
                )
            }
            "Settings" -> {
                PriceTierSettingsSection(
                    settings = settings,
                    themeMode = themeMode,
                    onSelectThemeMode = onSelectThemeMode,
                    showAdminUnitCost = showAdminUnitCost,
                    onSetShowAdminUnitCost = onSetShowAdminUnitCost,
                    branchCount = branchCount,
                    onAddBranchClick = { showCreateBranch = true },
                    onViewBranchesClick = {
                        val idx = sections.indexOf("Branches")
                        if (idx >= 0) selectedSection = idx
                    },
                    canEdit = isAdmin,
                    onSaveSettings = onSaveSettings,
                )
            }
            "Audit Log" -> {
                AuditLogSection(auditLogsState = auditLogsState)
            }
        }
    }

    if (showMasterSourceDialog) {
        AlertDialog(
            onDismissRequest = { showMasterSourceDialog = false },
            title = { Text(stringResource(R.string.master_data_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (masterRemoteConfig != null) {
                            "Choose how to update your master catalog (${masterRemoteConfig.fileName}):"
                        } else {
                            "No live Google Sheet or Drive file is linked for 1-tap sync yet. Import an updated worksheet file or link your Google Sheet in Drive Sync."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                        onClick = {
                            showMasterSourceDialog = false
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
                            .minimumInteractiveComponentSize()
                            .testTag("admin_master_pick_file_button"),
                    ) {
                        Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Import .xlsx / .csv File")
                    }
                    OutlinedButton(
                        onClick = {
                            showMasterSourceDialog = false
                            onNavigateToDriveSync()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("admin_master_open_drive_sync_button"),
                    ) {
                        Icon(Icons.Filled.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Connect Google Drive / Sheet")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showMasterSourceDialog = false }) {
                    Text("Close")
                }
            },
        )
    }

    if (showCreateStaff) {
        StaffEditorDialog(
            initial = null,
            onSave = { username, name, role, pin, clearPin, active, onDone ->
                onSaveStaff(null, username, name, role, pin, clearPin, active, onDone)
            },
            onDismiss = { showCreateStaff = false },
        )
    }

    val staffToEdit = editingStaff
    if (staffToEdit != null) {
        StaffEditorDialog(
            initial = staffToEdit,
            onSave = { username, name, role, pin, clearPin, active, onDone ->
                onSaveStaff(staffToEdit, username, name, role, pin, clearPin, active, onDone)
            },
            onDismiss = { editingStaff = null },
        )
    }

    if (showCreateBranch) {
        BranchEditorDialog(
            initial = null,
            onSave = { branchName, address, contactDetails, notes, onDone ->
                onSaveBranch(null, branchName, address, contactDetails, notes, onDone)
            },
            onDismiss = { showCreateBranch = false },
        )
    }

    val branchToEdit = editingBranch
    if (branchToEdit != null) {
        BranchEditorDialog(
            initial = branchToEdit,
            onSave = { branchName, address, contactDetails, notes, onDone ->
                onSaveBranch(branchToEdit, branchName, address, contactDetails, notes, onDone)
            },
            onDismiss = { editingBranch = null },
        )
    }
}

@Composable
internal fun MasterDataManagementCard(
    settings: WorkspaceSettings,
    totalProductCount: Int,
    masterRemoteConfig: DriveSheetConfig?,
    driveUi: DriveSyncUiState,
    onSyncMasterClick: () -> Unit,
    onChooseSourceClick: () -> Unit,
    showChangeSourceAction: Boolean = true,
    subtitleBadge: String? = null,
    syncButtonTag: String = "admin_sync_master_data_button",
) {
    val tierColors = LocalTierColors.current
    val syncFormatter = remember { SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US) }
    val lastSyncedLabel = settings.lastSyncedAtMillis?.let { millis ->
        "LAST SYNCED: ${syncFormatter.format(Date(millis))}"
    } ?: stringResource(R.string.master_data_never_synced).uppercase()

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, tierColors.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("master_data_management_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.master_data_title).uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                if (subtitleBadge != null) {
                    Surface(
                        color = tierColors.price1Container,
                        shape = RoundedCornerShape(6.dp),
                    ) {
                        Text(
                            text = subtitleBadge,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = tierColors.onPrice1Container,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
                if (showChangeSourceAction) {
                    TextButton(
                        onClick = onChooseSourceClick,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = if (masterRemoteConfig != null) "Change Source" else "Setup Source",
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }

            Text(
                text = lastSyncedLabel,
                fontFamily = JetBrainsMono,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag("master_data_last_synced_text"),
            )

            val sourceSummary = buildString {
                val sourceName = masterRemoteConfig?.fileName ?: settings.activeDriveFileName
                if (!sourceName.isNullOrBlank()) {
                    append(sourceName)
                    append(" • ")
                }
                append("$totalProductCount items stored offline")
            }
            Text(
                text = sourceSummary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            if (driveUi.isLoading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                if (!driveUi.syncProgress.isNullOrBlank()) {
                    Text(
                        text = driveUi.syncProgress,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            if (!driveUi.errorMessage.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = driveUi.errorMessage,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(10.dp),
                    )
                }
            }

            Button(
                onClick = onSyncMasterClick,
                enabled = !driveUi.isLoading,
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag(syncButtonTag),
            ) {
                Icon(
                    imageVector = Icons.Filled.Sync,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (driveUi.isLoading) "SYNCING MASTER DATA…"
                    else stringResource(R.string.master_data_sync_button).uppercase(),
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun StaffManagementSection(
    activeStaffId: String,
    staffState: UiState<List<StaffMember>>,
    onAddClick: () -> Unit,
    onEditClick: (StaffMember) -> Unit,
    onDeleteClick: (StaffMember) -> Unit,
) {
    val tierColors = LocalTierColors.current
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Administrator, Supervisor & Cashier Accounts",
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            OutlinedButton(
                onClick = onAddClick,
                modifier = Modifier.testTag("add_staff_button"),
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Add Staff")
            }
        }

        when (staffState) {
            is UiState.Loading -> {}
            is UiState.Error -> {
                Text(staffState.message, color = MaterialTheme.colorScheme.error)
            }
            is UiState.Success -> {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    items(staffState.data.sortedBy { it.staffRole.ordinal }, key = { it.id }) { member ->
                        val (bg, fg, icon) = roleVisuals(member.staffRole)
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, tierColors.cardBorder),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Surface(
                                    color = bg,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.size(40.dp),
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = member.staffRole.displayTitle,
                                        tint = fg,
                                        modifier = Modifier.padding(8.dp),
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${member.displayName} (@${member.username.ifBlank { member.effectiveUsername }})",
                                        style = MaterialTheme.typography.titleSmall,
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = member.staffRole.displayTitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Icon(
                                            imageVector = if (member.hasPinConfigured) Icons.Filled.Lock else Icons.Filled.LockOpen,
                                            contentDescription = null,
                                            modifier = Modifier.size(13.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Text(
                                            text = if (member.hasPinConfigured) "Password set" else "No password",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        if (!member.active) {
                                            Text(
                                                text = "• Disabled",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.error,
                                            )
                                        }
                                    }
                                    if (!member.sourceSheet.isNullOrBlank()) {
                                        Text(
                                            text = "Synced from ${member.sourceSheet}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { onEditClick(member) },
                                    modifier = Modifier.minimumInteractiveComponentSize(),
                                ) {
                                    Icon(Icons.Filled.Edit, contentDescription = "Edit staff member")
                                }
                                if (member.id != activeStaffId) {
                                    IconButton(
                                        onClick = { onDeleteClick(member) },
                                        modifier = Modifier.minimumInteractiveComponentSize(),
                                    ) {
                                        Icon(
                                            Icons.Filled.DeleteOutline,
                                            contentDescription = "Delete staff member",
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
private fun PriceTierSettingsSection(
    settings: WorkspaceSettings,
    themeMode: AppThemeMode,
    onSelectThemeMode: (AppThemeMode) -> Unit,
    showAdminUnitCost: Boolean,
    onSetShowAdminUnitCost: (Boolean) -> Unit,
    branchCount: Int,
    onAddBranchClick: () -> Unit,
    onViewBranchesClick: () -> Unit,
    canEdit: Boolean,
    onSaveSettings: (
        storeName: String,
        currencySymbol: String,
        price1Label: String,
        price2Label: String,
        price3Label: String,
        cashierAllowedLevels: List<String>,
        onDone: (Boolean, String?) -> Unit,
    ) -> Unit,
) {
    var storeName by remember(settings.storeName) { mutableStateOf(settings.storeName) }
    var currency by remember(settings.currencySymbol) { mutableStateOf(settings.currencySymbol) }
    var p1Label by remember(settings.price1Label) { mutableStateOf(settings.price1Label) }
    var p2Label by remember(settings.price2Label) { mutableStateOf(settings.price2Label) }
    var p3Label by remember(settings.price3Label) { mutableStateOf(settings.price3Label) }
    var cashierLevels by remember(settings.cashierAllowedLevels) {
        mutableStateOf(settings.cashierAllowedLevels.toSet())
    }
    var isSaving by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, LocalTierColors.current.cardBorder),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.theme_mode_title),
                    style = MaterialTheme.typography.titleSmall,
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    AppThemeMode.entries.forEachIndexed { idx, mode ->
                        val labelRes = when (mode) {
                            AppThemeMode.SYSTEM -> R.string.theme_mode_system
                            AppThemeMode.LIGHT -> R.string.theme_mode_light
                            AppThemeMode.DARK -> R.string.theme_mode_dark
                        }
                        SegmentedButton(
                            selected = themeMode == mode,
                            onClick = { onSelectThemeMode(mode) },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = idx,
                                count = AppThemeMode.entries.size,
                            ),
                            label = { Text(stringResource(labelRes), maxLines = 1) },
                            modifier = Modifier.testTag("theme_mode_${mode.name.lowercase()}"),
                        )
                    }
                }
            }
        }
        if (canEdit) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, LocalTierColors.current.cardBorder),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.unit_cost_toggle_title),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = stringResource(R.string.unit_cost_toggle_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = showAdminUnitCost,
                        onCheckedChange = onSetShowAdminUnitCost,
                        modifier = Modifier.testTag("admin_unit_cost_switch"),
                    )
                }
            }
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, LocalTierColors.current.cardBorder),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.admin_branches_title),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = "$branchCount saved branch${if (branchCount == 1) "" else "es"} for store & transfer out",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(
                            onClick = onViewBranchesClick,
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Text("Manage")
                        }
                        OutlinedButton(
                            onClick = onAddBranchClick,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("settings_add_branch_button"),
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add")
                        }
                    }
                }
            }
        }
        OutlinedTextField(
            value = storeName,
            onValueChange = { storeName = it },
            label = { Text("Store / Branch Name") },
            enabled = canEdit,
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = currency,
            onValueChange = { currency = it.take(4) },
            label = { Text("Currency Symbol (e.g., ₱, $, €)") },
            enabled = canEdit,
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = p1Label,
            onValueChange = { p1Label = it },
            label = { Text("Price 1 Tier Label") },
            enabled = canEdit,
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = p2Label,
            onValueChange = { p2Label = it },
            label = { Text("Price 2 Tier Label") },
            enabled = canEdit,
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = p3Label,
            onValueChange = { p3Label = it },
            label = { Text("Price 3 Tier Label") },
            enabled = canEdit,
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, LocalTierColors.current.cardBorder),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "Cashier Visible Price Levels",
                    style = MaterialTheme.typography.titleSmall,
                )
                listOf("1" to p1Label, "2" to p2Label, "3" to p3Label).forEach { (lvl, label) ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Checkbox(
                            checked = cashierLevels.contains(lvl),
                            enabled = canEdit,
                            onCheckedChange = { checked ->
                                val updated = if (checked) cashierLevels + lvl else cashierLevels - lvl
                                if (updated.isNotEmpty()) cashierLevels = updated
                            },
                        )
                        Text(text = label, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }

        if (errorMsg != null) {
            Text(
                text = errorMsg!!,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }

        if (canEdit) {
            Button(
                onClick = {
                    isSaving = true
                    errorMsg = null
                    onSaveSettings(
                        storeName,
                        currency,
                        p1Label,
                        p2Label,
                        p3Label,
                        cashierLevels.sorted(),
                    ) { ok, err ->
                        isSaving = false
                        if (!ok) errorMsg = err
                    }
                },
                enabled = !isSaving,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("save_tier_settings_button"),
            ) {
                Text(if (isSaving) "Saving…" else "Save Store & Tier Settings")
            }
        }
    }
}

@Composable
private fun AuditLogSection(auditLogsState: UiState<List<AuditLogEntry>>) {
    val tierColors = LocalTierColors.current
    val fmt = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }

    when (auditLogsState) {
        is UiState.Loading -> {}
        is UiState.Error -> {
            Text(auditLogsState.message, color = MaterialTheme.colorScheme.error)
        }
        is UiState.Success -> {
            val logs = auditLogsState.data
            if (logs.isEmpty()) {
                Text(
                    text = "No activity recorded yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    items(logs, key = { it.id }) { log ->
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, tierColors.cardBorder),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "${log.actorName} (${log.staffRole.shortBadge})",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    val dateStr = fmt.format(Date(log.createdAtMillis))
                                    Text(
                                        text = dateStr,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    text = log.summary,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StaffEditorDialog(
    initial: StaffMember?,
    onSave: (
        username: String,
        displayName: String,
        role: StaffRole,
        newPinPlain: String?,
        clearPin: Boolean,
        active: Boolean,
        onDone: (Boolean, String?) -> Unit,
    ) -> Unit,
    onDismiss: () -> Unit,
) {
    var username by remember { mutableStateOf(initial?.username?.ifBlank { initial.effectiveUsername }.orEmpty()) }
    var displayName by remember { mutableStateOf(initial?.displayName.orEmpty()) }
    var selectedRole by remember { mutableStateOf(initial?.staffRole ?: StaffRole.CASHIER) }
    var pinInput by remember { mutableStateOf("") }
    var active by remember { mutableStateOf(initial?.active ?: true) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = { Text(if (initial == null) "Add Staff Login" else "Edit ${initial.displayName}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it.replace(" ", "") },
                    label = { Text("Username *") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("staff_username_input"),
                )
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text("Display Name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("Role", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StaffRole.entries.forEach { role ->
                        FilterChip(
                            selected = selectedRole == role,
                            onClick = { selectedRole = role },
                            label = { Text(role.shortBadge) },
                        )
                    }
                }
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = { if (it.length <= 64) pinInput = it },
                    label = {
                        Text(
                            if (initial?.hasPinConfigured == true) "New Password / PIN (leave blank to keep)"
                            else "Password or 4+ Digit PIN *"
                        )
                    },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("staff_password_input"),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Account Active", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = active, onCheckedChange = { active = it })
                }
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
                    if (username.isBlank()) {
                        errorMsg = "Username is required."
                        return@Button
                    }
                    if (displayName.isBlank()) {
                        errorMsg = "Display name is required."
                        return@Button
                    }
                    if (initial?.hasPinConfigured != true && pinInput.trim().length < 4) {
                        errorMsg = "Password or PIN must be at least 4 characters."
                        return@Button
                    }
                    if (pinInput.isNotEmpty() && pinInput.trim().length < 4) {
                        errorMsg = "Password or PIN must be at least 4 characters."
                        return@Button
                    }
                    isSaving = true
                    errorMsg = null
                    onSave(
                        username,
                        displayName,
                        selectedRole,
                        pinInput.ifBlank { null },
                        false,
                        active,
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
}

@Composable
private fun BranchManagementSection(
    branchesState: UiState<List<BranchEntry>>,
    onAddClick: () -> Unit,
    onEditClick: (BranchEntry) -> Unit,
    onDeleteClick: (BranchEntry) -> Unit,
) {
    val tierColors = LocalTierColors.current
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.admin_branches_title),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            Button(
                onClick = onAddClick,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("admin_add_branch_button"),
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.admin_add_branch))
            }
        }

        when (branchesState) {
            is UiState.Loading -> {}
            is UiState.Error -> {
                Text(branchesState.message, color = MaterialTheme.colorScheme.error)
            }
            is UiState.Success -> {
                val branches = branchesState.data
                if (branches.isEmpty()) {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, tierColors.cardBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Store,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(34.dp),
                            )
                            Text(
                                text = "No Branches Added Yet",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "Add store branches with their address and optional details for quick selection during stock transfers.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 24.dp),
                    ) {
                        items(branches, key = { it.id }) { branch ->
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, tierColors.cardBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("branch_card_${branch.branchName}"),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.size(40.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Store,
                                            contentDescription = branch.branchName,
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(8.dp),
                                        )
                                    }
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(
                                            text = branch.branchName,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        if (branch.address.isNotBlank()) {
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.LocationOn,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(14.dp),
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                                Text(
                                                    text = branch.address,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                        if (branch.contactDetails.isNotBlank()) {
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Phone,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(14.dp),
                                                    tint = MaterialTheme.colorScheme.primary,
                                                )
                                                Text(
                                                    text = branch.contactDetails,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.primary,
                                                )
                                            }
                                        }
                                        if (branch.notes.isNotBlank()) {
                                            Text(
                                                text = branch.notes,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = { onEditClick(branch) },
                                        modifier = Modifier.minimumInteractiveComponentSize(),
                                    ) {
                                        Icon(Icons.Filled.Edit, contentDescription = "Edit branch")
                                    }
                                    IconButton(
                                        onClick = { onDeleteClick(branch) },
                                        modifier = Modifier.minimumInteractiveComponentSize(),
                                    ) {
                                        Icon(
                                            Icons.Filled.DeleteOutline,
                                            contentDescription = "Delete branch",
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
private fun BranchEditorDialog(
    initial: BranchEntry?,
    onSave: (
        branchName: String,
        address: String,
        contactDetails: String,
        notes: String,
        onDone: (Boolean, String?) -> Unit,
    ) -> Unit,
    onDismiss: () -> Unit,
) {
    var branchName by remember { mutableStateOf(initial?.branchName.orEmpty()) }
    var address by remember { mutableStateOf(initial?.address.orEmpty()) }
    var contactDetails by remember { mutableStateOf(initial?.contactDetails.orEmpty()) }
    var notes by remember { mutableStateOf(initial?.notes.orEmpty()) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = {
            Text(
                if (initial == null) stringResource(R.string.admin_add_branch)
                else "Edit ${initial.branchName}"
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = branchName,
                    onValueChange = { branchName = it; errorMsg = null },
                    label = { Text(stringResource(R.string.branch_name_label)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("branch_name_input"),
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it; errorMsg = null },
                    label = { Text(stringResource(R.string.branch_address_label)) },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("branch_address_input"),
                )
                OutlinedTextField(
                    value = contactDetails,
                    onValueChange = { contactDetails = it; errorMsg = null },
                    label = { Text(stringResource(R.string.branch_contact_label)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("branch_contact_input"),
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it; errorMsg = null },
                    label = { Text(stringResource(R.string.branch_notes_label)) },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("branch_notes_input"),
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
                    if (branchName.isBlank()) {
                        errorMsg = "Branch Name is required."
                        return@Button
                    }
                    isSaving = true
                    errorMsg = null
                    onSave(branchName, address, contactDetails, notes) { ok, err ->
                        isSaving = false
                        if (ok) onDismiss() else errorMsg = err
                    }
                },
                modifier = Modifier.testTag("save_branch_button"),
            ) {
                Text(if (isSaving) "Saving…" else "Save Branch")
            }
        },
        dismissButton = {
            TextButton(enabled = !isSaving, onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}
