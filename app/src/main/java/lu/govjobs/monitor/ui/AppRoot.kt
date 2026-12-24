package lu.govjobs.monitor.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import lu.govjobs.monitor.AppContainer
import lu.govjobs.monitor.R
import lu.govjobs.monitor.debug.DebugLog
import lu.govjobs.monitor.domain.JobTab
import lu.govjobs.monitor.ui.common.ConfirmDialog
import lu.govjobs.monitor.ui.debug.DebugLogScreen
import lu.govjobs.monitor.ui.detail.JobDetailScreen
import lu.govjobs.monitor.ui.history.HistoryScreen
import lu.govjobs.monitor.ui.home.HomeScreen
import lu.govjobs.monitor.ui.home.HomeViewModel
import lu.govjobs.monitor.ui.jobs.JobsScreen
import lu.govjobs.monitor.ui.jobs.JobsViewModel
import lu.govjobs.monitor.ui.logs.LogsScreen
import lu.govjobs.monitor.ui.settings.SettingsScreen
import lu.govjobs.monitor.ui.settings.SettingsViewModel
import lu.govjobs.monitor.work.Notifications

enum class Destination(@param:StringRes val label: Int, @param:DrawableRes val icon: Int) {
    HOME(R.string.nav_home, R.drawable.ic_home),
    JOBS(R.string.nav_jobs, R.drawable.ic_list),
    FAVORITES(R.string.nav_favorites, R.drawable.ic_star),
    HISTORY(R.string.nav_history, R.drawable.ic_history),
    SETTINGS(R.string.nav_settings, R.drawable.ic_settings)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppRoot(
    container: AppContainer,
    requestedTab: String?,
    onTabConsumed: () -> Unit,
    onExitApp: () -> Unit
) {
    val factory = remember(container) { AppViewModelFactory(container) }
    val homeViewModel: HomeViewModel = viewModel(factory = factory)
    val jobsViewModel: JobsViewModel = viewModel(factory = factory)
    val favoritesFactory = remember(container) { AppViewModelFactory(container, favorites = true) }
    val favoritesViewModel: JobsViewModel = viewModel(key = "favorites", factory = favoritesFactory)
    val settingsViewModel: SettingsViewModel = viewModel(factory = factory)

    // Saveable, so returning from the browser lands on the same screen even if Android had to
    // recreate the app in the meantime (and after a language change).
    var destination by rememberSaveable { mutableStateOf(Destination.HOME) }
    var detailKey by rememberSaveable { mutableStateOf<String?>(null) }
    var logsScanId by rememberSaveable { mutableStateOf<Long?>(null) }
    var debugOpen by rememberSaveable { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    var confirmExit by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val resetDone = stringResource(R.string.reset_done)

    LaunchedEffect(requestedTab) {
        if (requestedTab == Notifications.TAB_NEW) {
            jobsViewModel.selectTab(JobTab.NEW)
            destination = Destination.JOBS
            onTabConsumed()
        }
    }
    LaunchedEffect(destination, detailKey, logsScanId, debugOpen) {
        DebugLog.d("UI", "Screen: ${destination.name}" +
            (if (detailKey != null) " › detail" else "") +
            (if (logsScanId != null) " › scan log #$logsScanId" else "") +
            (if (debugOpen) " › debug log" else ""))
    }

    fun resetInputs() {
        DebugLog.i("UI", "Reset inputs")
        jobsViewModel.resetInputs()
        favoritesViewModel.resetInputs()
        settingsViewModel.resetInputs()
        container.scanController.clearMessages()
        detailKey = null
        logsScanId = null
        debugOpen = false
        destination = Destination.HOME
        scope.launch { snackbarHostState.showSnackbar(resetDone) }
    }

    fun requestExit() {
        if (container.scanController.isRunning) confirmExit = true else onExitApp()
    }

    val overlayOpen = detailKey != null || logsScanId != null || debugOpen
    BackHandler(enabled = overlayOpen) {
        when {
            detailKey != null -> detailKey = null
            logsScanId != null -> logsScanId = null
            debugOpen -> debugOpen = false
        }
    }
    BackHandler(enabled = !overlayOpen && destination != Destination.HOME) {
        destination = Destination.HOME
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(R.string.app_name),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                actions = {
                    IconButton(onClick = { confirmReset = true }) {
                        Icon(painterResource(R.drawable.ic_restart), contentDescription = stringResource(R.string.action_reset))
                    }
                    IconButton(onClick = ::requestExit) {
                        Icon(painterResource(R.drawable.ic_power), contentDescription = stringResource(R.string.action_exit))
                    }
                    Box {
                        IconButton(onClick = { showMenu = true }) {
                            Icon(painterResource(R.drawable.ic_more_vert), contentDescription = stringResource(R.string.action_more))
                        }
                        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_debug_log)) },
                                leadingIcon = { Icon(painterResource(R.drawable.ic_bug), contentDescription = null) },
                                onClick = { showMenu = false; detailKey = null; logsScanId = null; debugOpen = true }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.nav_settings)) },
                                leadingIcon = { Icon(painterResource(R.drawable.ic_settings), contentDescription = null) },
                                onClick = {
                                    showMenu = false; detailKey = null; logsScanId = null; debugOpen = false
                                    destination = Destination.SETTINGS
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_reset)) },
                                leadingIcon = { Icon(painterResource(R.drawable.ic_restart), contentDescription = null) },
                                onClick = { showMenu = false; confirmReset = true }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_exit)) },
                                leadingIcon = { Icon(painterResource(R.drawable.ic_power), contentDescription = null) },
                                onClick = { showMenu = false; requestExit() }
                            )
                        }
                    }
                }
            )
        },
        bottomBar = {
            if (!overlayOpen) {
                NavigationBar {
                    Destination.entries.forEach { entry ->
                        val label = stringResource(entry.label)
                        NavigationBarItem(
                            selected = destination == entry,
                            onClick = { destination = entry },
                            icon = { Icon(painterResource(entry.icon), contentDescription = label) },
                            label = {
                                // Five entries leave little room: long labels shrink before they are cut.
                                Text(
                                    label,
                                    modifier = Modifier.padding(horizontal = 2.dp),
                                    letterSpacing = 0.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 12.sp, stepSize = 0.5.sp)
                                )
                            }
                        )
                    }
                }
            }
        }
    ) { insets ->
        Box(Modifier.padding(insets)) {
            when {
                detailKey != null -> JobDetailScreen(
                    container = container,
                    identityKey = detailKey!!,
                    onBack = { detailKey = null }
                )

                logsScanId != null -> LogsScreen(
                    container = container,
                    scanId = logsScanId!!,
                    onBack = { logsScanId = null }
                )

                debugOpen -> DebugLogScreen(
                    container = container,
                    snackbarHostState = snackbarHostState,
                    onBack = { debugOpen = false }
                )

                else -> when (destination) {
                    Destination.HOME -> HomeScreen(
                        viewModel = homeViewModel,
                        onOpenTab = { tab ->
                            jobsViewModel.selectTab(tab)
                            destination = Destination.JOBS
                        }
                    )

                    Destination.JOBS -> JobsScreen(
                        viewModel = jobsViewModel,
                        snackbarHostState = snackbarHostState,
                        onOpenJob = { detailKey = it }
                    )

                    Destination.FAVORITES -> JobsScreen(
                        viewModel = favoritesViewModel,
                        snackbarHostState = snackbarHostState,
                        onOpenJob = { detailKey = it }
                    )

                    Destination.HISTORY -> HistoryScreen(
                        container = container,
                        onOpenLogs = { logsScanId = it }
                    )

                    Destination.SETTINGS -> SettingsScreen(
                        viewModel = settingsViewModel,
                        container = container,
                        snackbarHostState = snackbarHostState,
                        onOpenLogs = { logsScanId = it },
                        onOpenDebugLog = { debugOpen = true },
                        onResetInputs = { confirmReset = true },
                        onExitApp = ::requestExit
                    )
                }
            }
        }
    }

    if (confirmReset) {
        ConfirmDialog(
            title = stringResource(R.string.reset_dialog_title),
            text = stringResource(R.string.reset_dialog_text),
            confirmLabel = stringResource(R.string.reset_confirm),
            onConfirm = { confirmReset = false; resetInputs() },
            onDismiss = { confirmReset = false }
        )
    }
    if (confirmExit) {
        ConfirmDialog(
            title = stringResource(R.string.exit_dialog_title),
            text = stringResource(R.string.exit_dialog_text_running),
            confirmLabel = stringResource(R.string.exit_confirm),
            onConfirm = { confirmExit = false; onExitApp() },
            onDismiss = { confirmExit = false }
        )
    }
}
