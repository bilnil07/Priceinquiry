package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.OfflinePin
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.SupervisorAccount
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.StaffMember
import com.example.data.model.StaffRole
import com.example.data.model.UiState
import com.example.data.model.WorkspaceSettings
import com.example.ui.theme.LocalTierColors

@Composable
fun StaffLoginScreen(
    totalProductCount: Int,
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    settingsState: UiState<WorkspaceSettings?>,
    staffState: UiState<List<StaffMember>>,
    onAttemptLogin: (StaffMember, String) -> String?,
    onAttemptCredentialsLogin: (String, String) -> String?,
) {
    val tierColors = LocalTierColors.current
    val storeName = (settingsState as? UiState.Success)?.data?.storeName ?: "Main Store"

    // 0 = Staff Account Sign-In (default opening tab), 1 = Staff Profiles
    var loginTabIndex by rememberSaveable { mutableIntStateOf(0) }
    var usernameInput by remember { mutableStateOf("") }
    var passwordInput by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var credentialsError by remember { mutableStateOf<String?>(null) }

    var selectedForPin by remember { mutableStateOf<StaffMember?>(null) }
    var pinInput by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf<String?>(null) }
    var profileSelectionError by remember { mutableStateOf<String?>(null) }

    val submitCredentials = {
        val err = onAttemptCredentialsLogin(usernameInput, passwordInput)
        if (err == null) {
            credentialsError = null
            passwordInput = ""
        } else {
            credentialsError = err
        }
    }

    Scaffold { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 640.dp)
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF003FB6),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.knopper_header_banner),
                        contentDescription = stringResource(R.string.app_name),
                        contentScale = ContentScale.FillWidth,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = storeName,
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (totalProductCount > 0) {
                                "Offline Mode • $totalProductCount items stored on device"
                            } else {
                                "Offline Mode • Local Store Catalog"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Surface(
                            color = tierColors.price1Container,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("offline_mode_badge"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.OfflinePin,
                                    contentDescription = "Offline Mode",
                                    tint = tierColors.onPrice1Container,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "Offline Ready",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = tierColors.onPrice1Container,
                                )
                            }
                        }
                        IconButton(
                            onClick = onToggleTheme,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("login_theme_toggle_button"),
                        ) {
                            Icon(
                                imageVector = if (isDarkTheme) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                                contentDescription = stringResource(R.string.action_toggle_theme),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = loginTabIndex == 0,
                        onClick = { loginTabIndex = 0 },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        label = { Text(stringResource(R.string.login_tab_credentials), maxLines = 1) },
                        modifier = Modifier.testTag("login_mode_credentials"),
                    )
                    SegmentedButton(
                        selected = loginTabIndex == 1,
                        onClick = { loginTabIndex = 1 },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        label = { Text(stringResource(R.string.login_tab_profiles), maxLines = 1) },
                        modifier = Modifier.testTag("login_mode_profiles"),
                    )
                }

                when (staffState) {
                    is UiState.Loading -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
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
                                text = staffState.message,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                    is UiState.Success -> {
                        val activeStaff = staffState.data
                            .filter { it.active }
                            .sortedBy { it.staffRole.ordinal }

                        if (loginTabIndex == 0) {
                            val passwordReadyCount = activeStaff.count { it.hasPinConfigured }
                            val worksheetSyncedCount = activeStaff.count { !it.sourceSheet.isNullOrBlank() }

                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                Card(
                                    shape = RoundedCornerShape(20.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surface,
                                    ),
                                    border = BorderStroke(1.dp, tierColors.cardBorder),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(20.dp),
                                        verticalArrangement = Arrangement.spacedBy(14.dp),
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        ) {
                                            Surface(
                                                color = MaterialTheme.colorScheme.primaryContainer,
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier.size(44.dp),
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Badge,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    )
                                                }
                                            }
                                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Text(
                                                    text = stringResource(R.string.login_account_title),
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.Bold,
                                                )
                                                Text(
                                                    text = stringResource(R.string.login_account_subtitle),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }

                                        OutlinedTextField(
                                            value = usernameInput,
                                            onValueChange = {
                                                usernameInput = it.replace(" ", "")
                                                credentialsError = null
                                            },
                                            label = { Text(stringResource(R.string.login_username_label)) },
                                            leadingIcon = {
                                                Icon(Icons.Filled.Person, contentDescription = null)
                                            },
                                            singleLine = true,
                                            keyboardOptions = KeyboardOptions(
                                                keyboardType = KeyboardType.Text,
                                                imeAction = ImeAction.Next,
                                            ),
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("login_username_input"),
                                        )

                                        OutlinedTextField(
                                            value = passwordInput,
                                            onValueChange = {
                                                passwordInput = it
                                                credentialsError = null
                                            },
                                            label = { Text(stringResource(R.string.login_password_label)) },
                                            leadingIcon = {
                                                Icon(Icons.Filled.Lock, contentDescription = null)
                                            },
                                            trailingIcon = {
                                                IconButton(
                                                    onClick = { passwordVisible = !passwordVisible },
                                                    modifier = Modifier.minimumInteractiveComponentSize(),
                                                ) {
                                                    Icon(
                                                        imageVector = if (passwordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                                        contentDescription = if (passwordVisible) "Hide password" else "Show password",
                                                    )
                                                }
                                            },
                                            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                            singleLine = true,
                                            keyboardOptions = KeyboardOptions(
                                                keyboardType = KeyboardType.Password,
                                                imeAction = ImeAction.Done,
                                            ),
                                            keyboardActions = KeyboardActions(onDone = { submitCredentials() }),
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("login_password_input"),
                                        )

                                        if (credentialsError != null) {
                                            Surface(
                                                color = MaterialTheme.colorScheme.errorContainer,
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier.fillMaxWidth(),
                                            ) {
                                                Text(
                                                    text = credentialsError!!,
                                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    modifier = Modifier
                                                        .padding(12.dp)
                                                        .testTag("login_error_text"),
                                                )
                                            }
                                        }

                                        Button(
                                            onClick = submitCredentials,
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(50.dp)
                                                .testTag("login_submit_button"),
                                        ) {
                                            Text(stringResource(R.string.login_sign_in_button))
                                        }
                                    }
                                }

                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = if (worksheetSyncedCount > 0) {
                                                "$worksheetSyncedCount worksheet account(s) synced • $passwordReadyCount total with password"
                                            } else {
                                                "$passwordReadyCount account(s) with password configured"
                                            },
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        Text(
                                            text = "Administrators can sync registered accounts (Username, Password, Role) from a Google Sheet or Excel workbook in Drive Sync.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        TextButton(
                                            onClick = { loginTabIndex = 1 },
                                            modifier = Modifier.align(Alignment.End),
                                        ) {
                                            Text("Open Staff Profiles →")
                                        }
                                    }
                                }
                            }
                        } else {
                            if (activeStaff.isEmpty()) {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "Setting up staff profiles…",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            } else {
                                if (profileSelectionError != null) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.errorContainer,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(bottom = 10.dp),
                                    ) {
                                        Text(
                                            text = profileSelectionError!!,
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                            style = MaterialTheme.typography.bodySmall,
                                            modifier = Modifier.padding(12.dp),
                                        )
                                    }
                                }
                                LazyColumn(
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.fillMaxSize(),
                                ) {
                                    items(activeStaff, key = { it.id }) { staff ->
                                        val role = staff.staffRole
                                        val (accentBg, accentFg, icon) = roleVisuals(role)
                                        Card(
                                            shape = RoundedCornerShape(18.dp),
                                            colors = CardDefaults.cardColors(
                                                containerColor = MaterialTheme.colorScheme.surface,
                                            ),
                                            border = BorderStroke(1.dp, tierColors.cardBorder),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .minimumInteractiveComponentSize()
                                                .clip(RoundedCornerShape(18.dp))
                                                .clickable {
                                                    if (staff.hasPinConfigured) {
                                                        profileSelectionError = null
                                                        selectedForPin = staff
                                                        pinInput = ""
                                                        pinError = null
                                                    } else {
                                                        profileSelectionError = "Password required for @${staff.username.ifBlank { staff.effectiveUsername }}. Sign in as Admin to configure credentials."
                                                    }
                                                }
                                                .testTag("staff_role_card_${role.name.lowercase()}"),
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(18.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                            ) {
                                                Surface(
                                                    color = accentBg,
                                                    shape = RoundedCornerShape(14.dp),
                                                    modifier = Modifier.size(52.dp),
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Icon(
                                                            imageVector = icon,
                                                            contentDescription = role.displayTitle,
                                                            tint = accentFg,
                                                            modifier = Modifier.size(26.dp),
                                                        )
                                                    }
                                                }
                                                Column(
                                                    modifier = Modifier.weight(1f),
                                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    ) {
                                                        Text(
                                                            text = staff.displayName,
                                                            style = MaterialTheme.typography.titleMedium,
                                                            color = MaterialTheme.colorScheme.onSurface,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                        Surface(
                                                            color = accentBg,
                                                            shape = RoundedCornerShape(6.dp),
                                                        ) {
                                                            Text(
                                                                text = role.shortBadge,
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = accentFg,
                                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                                            )
                                                        }
                                                    }
                                                    Text(
                                                        text = "@${staff.username.ifBlank { staff.effectiveUsername }} • ${role.summary}",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                                Icon(
                                                    imageVector = if (staff.hasPinConfigured) Icons.Filled.Lock else Icons.Filled.LockOpen,
                                                    contentDescription = if (staff.hasPinConfigured) "Password or PIN required" else "Open access",
                                                    tint = if (staff.hasPinConfigured) accentFg else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(20.dp),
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
    }

    val pendingStaff = selectedForPin
    if (pendingStaff != null) {
        PinEntryDialog(
            staff = pendingStaff,
            pinInput = pinInput,
            errorMessage = pinError,
            onDigit = { digit ->
                if (pinInput.length < 6) {
                    pinInput += digit
                    pinError = null
                }
            },
            onBackspace = {
                if (pinInput.isNotEmpty()) {
                    pinInput = pinInput.dropLast(1)
                    pinError = null
                }
            },
            onPasswordChange = { value ->
                pinInput = value
                pinError = null
            },
            onConfirm = {
                val err = onAttemptLogin(pendingStaff, pinInput)
                if (err == null) {
                    selectedForPin = null
                    pinInput = ""
                    pinError = null
                } else {
                    pinError = err
                    pinInput = ""
                }
            },
            onDismiss = {
                selectedForPin = null
                pinInput = ""
                pinError = null
            },
        )
    }
}

@Composable
private fun PinEntryDialog(
    staff: StaffMember,
    pinInput: String,
    errorMessage: String?,
    onDigit: (String) -> Unit,
    onBackspace: () -> Unit,
    onPasswordChange: (String) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    var useTextPassword by remember(staff.id) { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = if (useTextPassword) "Enter Password — ${staff.displayName}" else "Enter PIN — ${staff.displayName}",
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    text = "@${staff.username.ifBlank { staff.effectiveUsername }} • ${staff.staffRole.displayTitle}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (useTextPassword) {
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = onPasswordChange,
                        label = { Text("Account Password") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(onDone = { if (pinInput.isNotEmpty()) onConfirm() }),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(vertical = 8.dp),
                    ) {
                        repeat(4) { idx ->
                            val filled = idx < pinInput.length
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (filled) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.outlineVariant
                                    )
                            )
                        }
                    }
                    if (pinInput.length > 4) {
                        Text(
                            text = "•".repeat(pinInput.length),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }

                if (errorMessage != null) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center,
                    )
                }

                if (!useTextPassword) {
                    val rows = listOf(
                        listOf("1", "2", "3"),
                        listOf("4", "5", "6"),
                        listOf("7", "8", "9"),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        rows.forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                row.forEach { digit ->
                                    PinKeyButton(label = digit, onClick = { onDigit(digit) })
                                }
                            }
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Spacer(Modifier.size(62.dp, 48.dp))
                            PinKeyButton(label = "0", onClick = { onDigit("0") })
                            IconButton(
                                onClick = onBackspace,
                                modifier = Modifier
                                    .size(62.dp, 48.dp)
                                    .testTag("pin_backspace_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Backspace,
                                    contentDescription = "Backspace",
                                )
                            }
                        }
                    }
                }

                TextButton(
                    onClick = {
                        useTextPassword = !useTextPassword
                        onPasswordChange("")
                    }
                ) {
                    Text(if (useTextPassword) "Use 4-Digit PIN Keypad" else "Use Keyboard Password")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = pinInput.isNotEmpty(),
                modifier = Modifier.testTag("pin_confirm_button"),
            ) {
                Text("Unlock")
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
private fun PinKeyButton(label: String, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier
            .size(62.dp, 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag("pin_key_$label"),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
fun roleVisuals(role: StaffRole): Triple<Color, Color, ImageVector> {
    val tierColors = LocalTierColors.current
    return when (role) {
        StaffRole.ADMINISTRATOR -> Triple(
            tierColors.price2Container,
            tierColors.onPrice2Container,
            Icons.Filled.AdminPanelSettings,
        )
        StaffRole.SUPERVISOR -> Triple(
            tierColors.price3Container,
            tierColors.onPrice3Container,
            Icons.Filled.SupervisorAccount,
        )
        StaffRole.CASHIER -> Triple(
            tierColors.price1Container,
            tierColors.onPrice1Container,
            Icons.Filled.PointOfSale,
        )
    }
}
