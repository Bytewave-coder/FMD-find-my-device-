package com.example.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SyncAlt
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.SyncAlt
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.permissions.FmdAppPermission
import com.example.services.CustomServerSyncService
import com.example.stolen.StolenModeManager
import com.example.ui.screens.AboutScreen
import com.example.ui.screens.AccessControlScreen
import com.example.ui.screens.AppearanceScreen
import com.example.ui.screens.CellLocationScreen
import com.example.ui.screens.CommandsScreen
import com.example.ui.screens.CustomServerScreen
import com.example.ui.screens.FmdServerScreen
import com.example.ui.screens.GeneralSettingsScreen
import com.example.ui.screens.LogsScreen
import com.example.ui.screens.ProtectScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SetupWarningsScreen
import com.example.ui.screens.StolenConfigScreen
import com.example.ui.screens.TransportsScreen
import com.example.ui.screens.TroubleshootingScreen
import com.example.ui.theme.AlertAmber
import com.example.ui.theme.FmdTheme

private data class TopLevelTab(
    val route: FmdRoute,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
)

private val topLevelTabs = listOf(
    TopLevelTab(FmdRoute.Protect, R.string.nav_protect, Icons.Filled.Shield, Icons.Outlined.Shield, "nav_protect"),
    TopLevelTab(FmdRoute.Commands, R.string.nav_commands, Icons.Filled.Code, Icons.Outlined.Code, "nav_commands"),
    TopLevelTab(FmdRoute.Transports, R.string.nav_transports, Icons.Filled.SyncAlt, Icons.Outlined.SyncAlt, "nav_transports"),
    TopLevelTab(FmdRoute.Settings, R.string.nav_settings, Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings")
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: MainViewModel = viewModel()
            val state by vm.settingsState.collectAsStateWithLifecycle()

            LaunchedEffect(state.stolenModeActive) {
                if (state.stolenModeActive) {
                    StolenModeManager.launchAlertScreen(this@MainActivity)
                }
            }

            LaunchedEffect(Unit) {
                if (state.customServerEnabled && state.customServerUrl.isNotBlank() && state.customHasDeviceToken) {
                    CustomServerSyncService.start(this@MainActivity)
                }
            }

            FmdTheme(
                themeMode = state.themeMode,
                dynamicColors = state.dynamicColors
            ) {
                FmdAppRoot(vm)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FmdAppRoot(vm: MainViewModel) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentDest = backStack?.destination
    val state by vm.settingsState.collectAsStateWithLifecycle()
    val lastOutput by vm.lastCommandOutput.collectAsStateWithLifecycle()
    val isRunning by vm.commandRunning.collectAsStateWithLifecycle()
    val statusMsg by vm.statusMessage.collectAsStateWithLifecycle()
    val serverBusy by vm.serverBusy.collectAsStateWithLifecycle()
    val serverResult by vm.serverResult.collectAsStateWithLifecycle()
    val customServerBusy by vm.customServerBusy.collectAsStateWithLifecycle()
    val customServerResult by vm.customServerResult.collectAsStateWithLifecycle()
    val logs by vm.logsState.collectAsStateWithLifecycle()
    val phones by vm.phoneNumbers.collectAsStateWithLifecycle(initialValue = emptyList())
    val smsPws by vm.smsPasswords.collectAsStateWithLifecycle(initialValue = emptyList())
    val notifPws by vm.notifPasswords.collectAsStateWithLifecycle(initialValue = emptyList())

    val snackbarHostState = remember { SnackbarHostState() }
    var permRefreshTick by remember { mutableIntStateOf(0) }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        permRefreshTick++
    }

    LaunchedEffect(statusMsg) {
        statusMsg?.let {
            snackbarHostState.showSnackbar(it)
            vm.clearStatusMessage()
        }
    }

    val isTopLevel = topLevelTabs.any { tab -> currentDest?.hasRoute(tab.route::class) == true } || currentDest == null

    val titleText = when {
        currentDest?.hasRoute<FmdRoute.Protect>() == true || currentDest == null -> "FMD"
        currentDest.hasRoute<FmdRoute.Commands>() -> stringResource(R.string.nav_commands)
        currentDest.hasRoute<FmdRoute.Transports>() -> stringResource(R.string.nav_transports)
        currentDest.hasRoute<FmdRoute.Settings>() -> stringResource(R.string.nav_settings)
        currentDest.hasRoute<FmdRoute.StolenConfig>() -> "Stolen / Lost Mode"
        currentDest.hasRoute<FmdRoute.CustomServer>() -> stringResource(R.string.settings_custom_server)
        currentDest.hasRoute<FmdRoute.GeneralSettings>() -> stringResource(R.string.settings_general)
        currentDest.hasRoute<FmdRoute.FmdServer>() -> stringResource(R.string.settings_server)
        currentDest.hasRoute<FmdRoute.AccessControl>() -> stringResource(R.string.settings_access)
        currentDest.hasRoute<FmdRoute.CellLocation>() -> stringResource(R.string.settings_cell)
        currentDest.hasRoute<FmdRoute.Appearance>() -> stringResource(R.string.settings_appearance)
        currentDest.hasRoute<FmdRoute.Logs>() -> stringResource(R.string.settings_logs)
        currentDest.hasRoute<FmdRoute.Troubleshooting>() -> stringResource(R.string.settings_troubleshooting)
        currentDest.hasRoute<FmdRoute.SetupWarnings>() -> stringResource(R.string.setup_warnings_title)
        currentDest.hasRoute<FmdRoute.About>() -> stringResource(R.string.settings_about)
        else -> "FMD"
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = { Text(titleText) },
                    navigationIcon = {
                        if (!isTopLevel) {
                            IconButton(
                                onClick = { navController.popBackStack() },
                                modifier = Modifier.testTag("topbar_back_button")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                            }
                        }
                    },
                    actions = {
                        if (isTopLevel) {
                            IconButton(
                                onClick = { navController.navigate(FmdRoute.SetupWarnings) },
                                modifier = Modifier.testTag("setup_warnings_button")
                            ) {
                                Icon(
                                    Icons.Filled.Warning,
                                    contentDescription = stringResource(R.string.setup_warnings_cd),
                                    tint = AlertAmber
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = MaterialTheme.colorScheme.onBackground
                    )
                )
            },
            bottomBar = {
                if (!useRail && isTopLevel) {
                    NavigationBar {
                        topLevelTabs.forEach { tab ->
                            val selected = currentDest?.hasRoute(tab.route::class) == true ||
                                (currentDest == null && tab.route is FmdRoute.Protect)
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(FmdRoute.Protect) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.tag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                if (useRail && isTopLevel) {
                    NavigationRail {
                        topLevelTabs.forEach { tab ->
                            val selected = currentDest?.hasRoute(tab.route::class) == true ||
                                (currentDest == null && tab.route is FmdRoute.Protect)
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(FmdRoute.Protect) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) }
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    NavHost(
                        navController = navController,
                        startDestination = FmdRoute.Protect
                    ) {
                        composable<FmdRoute.Protect> {
                            // Touch permRefreshTick to re-evaluate readiness after permission grant
                            @Suppress("UNUSED_EXPRESSION") permRefreshTick
                            ProtectScreen(
                                state = state,
                                onActivateStolenMode = { vm.activateStolenMode() },
                                onSyncLocationNow = { vm.syncLocationNow() },
                                onOpenStolenConfig = { navController.navigate(FmdRoute.StolenConfig) },
                                onOpenCustomServer = { navController.navigate(FmdRoute.CustomServer) },
                                onOpenServerConfig = { navController.navigate(FmdRoute.FmdServer) },
                                onOpenWarnings = { navController.navigate(FmdRoute.SetupWarnings) },
                                onRequestLocation = {
                                    permLauncher.launch(FmdAppPermission.LOCATION.runtimePermissions.toTypedArray())
                                }
                            )
                        }
                        composable<FmdRoute.Commands> {
                            CommandsScreen(
                                triggerWord = state.triggerWord,
                                lastOutput = lastOutput,
                                isRunning = isRunning,
                                onRunCommand = { vm.executeInAppCommand(it) },
                                onClearOutput = { vm.clearCommandOutput() },
                                onOpenWarnings = { navController.navigate(FmdRoute.SetupWarnings) }
                            )
                        }
                        composable<FmdRoute.Transports> {
                            TransportsScreen(
                                state = state,
                                onOpenAccessControl = { navController.navigate(FmdRoute.AccessControl) },
                                onOpenFmdServer = { navController.navigate(FmdRoute.FmdServer) },
                                onOpenWarnings = { navController.navigate(FmdRoute.SetupWarnings) },
                                onOpenCommands = {
                                    navController.navigate(FmdRoute.Commands) {
                                        popUpTo(FmdRoute.Protect) { saveState = true }
                                        launchSingleTop = true
                                    }
                                }
                            )
                        }
                        composable<FmdRoute.Settings> {
                            SettingsScreen(
                                onOpenStolenConfig = { navController.navigate(FmdRoute.StolenConfig) },
                                onOpenCustomServer = { navController.navigate(FmdRoute.CustomServer) },
                                onOpenGeneral = { navController.navigate(FmdRoute.GeneralSettings) },
                                onOpenServer = { navController.navigate(FmdRoute.FmdServer) },
                                onOpenAccessControl = { navController.navigate(FmdRoute.AccessControl) },
                                onOpenCell = { navController.navigate(FmdRoute.CellLocation) },
                                onOpenAppearance = { navController.navigate(FmdRoute.Appearance) },
                                onOpenLogs = { navController.navigate(FmdRoute.Logs) },
                                onOpenTroubleshooting = { navController.navigate(FmdRoute.Troubleshooting) },
                                onOpenAbout = { navController.navigate(FmdRoute.About) },
                                onExport = { uri, pw -> vm.exportSettings(uri, pw) },
                                onImport = { uri, pw -> vm.importSettings(uri, pw) },
                                isBackupEncrypted = { uri -> vm.isBackupEncrypted(uri) }
                            )
                        }
                        composable<FmdRoute.StolenConfig> {
                            StolenConfigScreen(
                                state = state,
                                onSave = { phone, msg, alwaysSplash, pw, voice, vol, lock, interval ->
                                    vm.saveStolenConfig(phone, msg, alwaysSplash, pw, voice, vol, lock, interval)
                                },
                                onPickAudio1 = { uri -> vm.importStolenAudio(1, uri) },
                                onPickAudio2 = { uri -> vm.importStolenAudio(2, uri) },
                                onClearAudio1 = { vm.clearStolenAudio(1) },
                                onClearAudio2 = { vm.clearStolenAudio(2) },
                                onTestAlert = { vm.activateStolenMode("Settings test") }
                            )
                        }
                        composable<FmdRoute.CustomServer> {
                            @Suppress("UNUSED_EXPRESSION") permRefreshTick
                            CustomServerScreen(
                                state = state,
                                isBusy = customServerBusy,
                                statusText = customServerResult,
                                onSave = { url, devId, token, interval, enabled ->
                                    vm.saveCustomServerConfig(url, devId, token, interval, enabled)
                                },
                                onTestConnection = { vm.testCustomServerConnection(it) },
                                onPollNow = { vm.pollCustomServerNow() },
                                onRequestCameraPermission = {
                                    permLauncher.launch(FmdAppPermission.CAMERA.runtimePermissions.toTypedArray())
                                }
                            )
                        }
                        composable<FmdRoute.GeneralSettings> {
                            GeneralSettingsScreen(
                                state = state,
                                onSave = { word, msg, wipe, pw, ringtone ->
                                    vm.saveGeneralSettings(word, msg, wipe, pw, ringtone)
                                }
                            )
                        }
                        composable<FmdRoute.FmdServer> {
                            FmdServerScreen(
                                state = state,
                                isBusy = serverBusy,
                                statusText = serverResult,
                                onCheckConnection = { vm.checkServerConnection(it) },
                                onLogin = { url, user, pw -> vm.loginServer(url, user, pw) },
                                onRegister = { url, user, pw, token -> vm.registerServer(url, user, pw, token) },
                                onLogout = { vm.logoutServer() },
                                onDeleteAccount = { vm.deleteServerAccount() },
                                onSaveSync = { url, mins, type, lowBat, checkHrs, notifyHrs ->
                                    vm.updateServerSyncSettings(url, mins, type, lowBat, checkHrs, notifyHrs)
                                }
                            )
                        }
                        composable<FmdRoute.AccessControl> {
                            AccessControlScreen(
                                phoneNumbers = phones,
                                smsPasswords = smsPws,
                                notifPasswords = notifPws,
                                serverPermissions = state.serverPermissions,
                                onAddPhone = { n, num -> vm.addPhoneNumber(n, num) },
                                onUpdatePhone = { vm.updatePhoneNumber(it) },
                                onDeletePhone = { vm.deletePhoneNumber(it) },
                                onAddSmsPw = { l, p -> vm.addSmsPassword(l, p) },
                                onUpdateSmsPw = { vm.updateSmsPassword(it) },
                                onDeleteSmsPw = { vm.deleteSmsPassword(it) },
                                onAddNotifPw = { l, p -> vm.addNotifPassword(l, p) },
                                onUpdateNotifPw = { vm.updateNotifPassword(it) },
                                onDeleteNotifPw = { vm.deleteNotifPassword(it) },
                                onUpdateServerPerms = { vm.updateServerPermissions(it) }
                            )
                        }
                        composable<FmdRoute.CellLocation> {
                            CellLocationScreen(
                                state = state,
                                onSave = { key, beacon -> vm.saveCellSettings(key, beacon) }
                            )
                        }
                        composable<FmdRoute.Appearance> {
                            AppearanceScreen(
                                state = state,
                                onSetThemeMode = { vm.setThemeMode(it) },
                                onSetDynamicColors = { vm.setDynamicColors(it) }
                            )
                        }
                        composable<FmdRoute.Logs> {
                            LogsScreen(
                                logs = logs,
                                onClear = { vm.logRepo.clear() },
                                exportText = { vm.logRepo.exportAsText() }
                            )
                        }
                        composable<FmdRoute.Troubleshooting> {
                            TroubleshootingScreen(
                                onOpenWarnings = { navController.navigate(FmdRoute.SetupWarnings) }
                            )
                        }
                        composable<FmdRoute.SetupWarnings> {
                            @Suppress("UNUSED_EXPRESSION") permRefreshTick
                            SetupWarningsScreen(
                                onRequestRuntimePermissions = { perms -> permLauncher.launch(perms.toTypedArray()) },
                                onRefresh = { permRefreshTick++ }
                            )
                        }
                        composable<FmdRoute.About> {
                            AboutScreen()
                        }
                    }
                }
            }
        }
    }
}
