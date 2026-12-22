package com.example

import android.graphics.Color
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.drive.GoogleDriveService
import com.example.data.local.TierPriceDatabase
import com.example.data.repository.TierPriceRepository
import com.example.ui.screens.MainTerminalScreen
import com.example.ui.screens.StaffLoginScreen
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.ThemePreferenceStore
import com.example.ui.theme.TierPriceTheme
import com.example.ui.viewmodel.TierPriceViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val context = LocalContext.current
            val themeStore = remember(context) { ThemePreferenceStore(context) }
            val themeMode by themeStore.themeMode.collectAsStateWithLifecycle()
            val showAdminUnitCost by themeStore.showAdminUnitCost.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val isDarkTheme = AppThemeMode.resolveDarkTheme(themeMode, systemDark)

            LaunchedEffect(isDarkTheme) {
                if (isDarkTheme) {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
                        navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
                    )
                } else {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
                        navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
                    )
                }
            }

            TierPriceTheme(darkTheme = isDarkTheme) {
                TierPriceAppNavigation(
                    themeMode = themeMode,
                    isDarkTheme = isDarkTheme,
                    showAdminUnitCost = showAdminUnitCost,
                    onSelectThemeMode = themeStore::setThemeMode,
                    onToggleTheme = { themeStore.toggleLightDark(isDarkTheme) },
                    onSetShowAdminUnitCost = themeStore::setShowAdminUnitCost,
                    onToggleAdminUnitCost = themeStore::toggleAdminUnitCost,
                    onBlockScreenshotsChanged = { block ->
                        if (block) {
                            window.setFlags(
                                WindowManager.LayoutParams.FLAG_SECURE,
                                WindowManager.LayoutParams.FLAG_SECURE,
                            )
                        } else {
                            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                        }
                    },
                )
            }
        }
    }
}

@Composable
fun TierPriceAppNavigation(
    themeMode: AppThemeMode,
    isDarkTheme: Boolean,
    showAdminUnitCost: Boolean,
    onSelectThemeMode: (AppThemeMode) -> Unit,
    onToggleTheme: () -> Unit,
    onSetShowAdminUnitCost: (Boolean) -> Unit,
    onToggleAdminUnitCost: () -> Unit,
    onBlockScreenshotsChanged: (Boolean) -> Unit = {},
) {
    val driveService = remember { GoogleDriveService() }
    val viewModel: TierPriceViewModel = viewModel(
        key = "local_store",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val db = TierPriceDatabase.getInstance(app)
                TierPriceViewModel(
                    repository = TierPriceRepository(db),
                    driveService = driveService,
                    currentUserId = "local_store",
                    ownerDisplayName = "Knopper",
                )
            }
        }
    )

    val settingsState by viewModel.settingsState.collectAsStateWithLifecycle()
    val staffState by viewModel.staffState.collectAsStateWithLifecycle()
    val totalProductCount by viewModel.totalProductCountState.collectAsStateWithLifecycle()
    val activeStaff by viewModel.activeStaff.collectAsStateWithLifecycle()

    val staff = activeStaff
    val blockScreenshots = staff?.staffRole?.blockScreenshots == true
    DisposableEffect(blockScreenshots) {
        onBlockScreenshotsChanged(blockScreenshots)
        onDispose {
            onBlockScreenshotsChanged(false)
        }
    }

    if (staff == null) {
        StaffLoginScreen(
            totalProductCount = totalProductCount,
            isDarkTheme = isDarkTheme,
            onToggleTheme = onToggleTheme,
            settingsState = settingsState,
            staffState = staffState,
            onAttemptLogin = viewModel::attemptStaffLogin,
            onAttemptCredentialsLogin = viewModel::attemptUsernamePasswordLogin,
        )
    } else {
        MainTerminalScreen(
            viewModel = viewModel,
            driveService = driveService,
            activeStaff = staff,
            themeMode = themeMode,
            isDarkTheme = isDarkTheme,
            showAdminUnitCost = showAdminUnitCost,
            onSelectThemeMode = onSelectThemeMode,
            onToggleTheme = onToggleTheme,
            onSetShowAdminUnitCost = onSetShowAdminUnitCost,
            onToggleAdminUnitCost = onToggleAdminUnitCost,
        )
    }
}
