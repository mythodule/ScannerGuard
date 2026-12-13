package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.SampleGuardViewModel
import com.example.ui.screens.ActivityScreen
import com.example.ui.screens.ScannerScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SheetSyncScreen
import com.example.ui.theme.SampleGuardTheme

sealed class SampleGuardRoute(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    data object Scanner : SampleGuardRoute(
        route = "scanner",
        label = "Scan",
        selectedIcon = Icons.Rounded.QrCodeScanner,
        unselectedIcon = Icons.Outlined.QrCodeScanner,
        testTag = "nav_tab_scan"
    )

    data object Activity : SampleGuardRoute(
        route = "activity",
        label = "Activity",
        selectedIcon = Icons.Rounded.History,
        unselectedIcon = Icons.Outlined.History,
        testTag = "nav_tab_activity"
    )

    data object SheetSync : SampleGuardRoute(
        route = "sheet_sync",
        label = "Sheet Sync",
        selectedIcon = Icons.Rounded.CloudSync,
        unselectedIcon = Icons.Outlined.CloudSync,
        testTag = "nav_tab_sheet"
    )

    data object Settings : SampleGuardRoute(
        route = "settings",
        label = "Settings",
        selectedIcon = Icons.Rounded.Tune,
        unselectedIcon = Icons.Outlined.Tune,
        testTag = "nav_tab_settings"
    )
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SampleGuardApp()
        }
    }
}

@Composable
fun SampleGuardApp(
    viewModel: SampleGuardViewModel = viewModel()
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val scans by viewModel.allScans.collectAsStateWithLifecycle()
    val syncStatus by viewModel.syncStatus.collectAsStateWithLifecycle()
    val scannerState by viewModel.scannerState.collectAsStateWithLifecycle()
    val sheetSetupState by viewModel.sheetSetupState.collectAsStateWithLifecycle()
    val nowTickMs by viewModel.nowTickMs.collectAsStateWithLifecycle()
    val accessToken by viewModel.accessToken.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: SampleGuardRoute.Scanner.route

    val authIntentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        viewModel.onGoogleAuthIntentResult(result.data)
    }

    LaunchedEffect(Unit) {
        viewModel.pendingAuthIntent.collect { pendingIntent ->
            authIntentLauncher.launch(
                IntentSenderRequest.Builder(pendingIntent.intentSender).build()
            )
        }
    }

    LaunchedEffect(Unit) {
        viewModel.toastMessages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val routes = remember {
        listOf(
            SampleGuardRoute.Scanner,
            SampleGuardRoute.Activity,
            SampleGuardRoute.SheetSync,
            SampleGuardRoute.Settings
        )
    }

    val navigateToRoute: (String) -> Unit = { target ->
        navController.navigate(target) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    SampleGuardTheme(darkTheme = settings.darkTheme) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavigationRail = maxWidth >= 600.dp

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                bottomBar = {
                    if (!useNavigationRail) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            routes.forEach { item ->
                                val selected = currentRoute == item.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateToRoute(item.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                            contentDescription = item.label
                                        )
                                    },
                                    label = { Text(item.label) },
                                    modifier = Modifier.testTag(item.testTag)
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useNavigationRail) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            routes.forEach { item ->
                                val selected = currentRoute == item.route
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateToRoute(item.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                            contentDescription = item.label
                                        )
                                    },
                                    label = { Text(item.label) },
                                    modifier = Modifier.testTag(item.testTag)
                                )
                            }
                        }
                    }

                    NavHost(
                        navController = navController,
                        startDestination = SampleGuardRoute.Scanner.route,
                        modifier = Modifier.weight(1f)
                    ) {
                        composable(SampleGuardRoute.Scanner.route) {
                            val context = androidx.compose.ui.platform.LocalContext.current
                            ScannerScreen(
                                scannerState = scannerState,
                                settings = settings,
                                syncStatus = syncStatus,
                                nowTickMs = nowTickMs,
                                onBarcodeDetected = viewModel::onCameraBarcodeDetected,
                                onManualVerify = viewModel::verifyMembershipId,
                                onPickGalleryImage = { uri ->
                                    viewModel.scanFromGalleryImage(context, uri)
                                },
                                onResetScanner = viewModel::resetScannerToReady,
                                onCrewOverride = viewModel::grantCrewOverride,
                                onOpenSheetTab = { navigateToRoute(SampleGuardRoute.SheetSync.route) },
                                onSyncNow = viewModel::triggerManualSync
                            )
                        }
                        composable(SampleGuardRoute.Activity.route) {
                            ActivityScreen(
                                scans = scans,
                                settings = settings,
                                nowTickMs = nowTickMs
                            )
                        }
                        composable(SampleGuardRoute.SheetSync.route) {
                            SheetSyncScreen(
                                settings = settings,
                                syncStatus = syncStatus,
                                setupState = sheetSetupState,
                                hasGoogleToken = !accessToken.isNullOrBlank(),
                                onAuthorizeGoogle = viewModel::authorizeGoogleSheets,
                                onCreateNewSheet = viewModel::createNewSampleGuardSheet,
                                onConnectExistingSheet = viewModel::connectExistingSheet,
                                onConnectAppsScriptBridge = viewModel::connectAppsScriptBridge,
                                onSyncNow = viewModel::triggerManualSync,
                                onDisconnectSheet = viewModel::disconnectSheet
                            )
                        }
                        composable(SampleGuardRoute.Settings.route) {
                            SettingsScreen(
                                settings = settings,
                                onUpdateCooldownMinutes = viewModel::updateCooldownMinutes,
                                onUpdateBoothName = viewModel::updateBoothName,
                                onUpdateLogBlocked = viewModel::updateLogBlockedAttempts,
                                onUpdateSound = viewModel::updateSoundEnabled,
                                onUpdateHaptic = viewModel::updateHapticEnabled,
                                onUpdateAutoResetSeconds = viewModel::updateAutoResetSeconds,
                                onUpdateDarkTheme = viewModel::updateDarkTheme,
                                onClearLocalCache = viewModel::clearLocalCache
                            )
                        }
                    }
                }
            }
        }
    }
}
