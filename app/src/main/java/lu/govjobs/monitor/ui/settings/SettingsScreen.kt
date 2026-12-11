package lu.govjobs.monitor.ui.settings

import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import lu.govjobs.monitor.AppContainer
import lu.govjobs.monitor.BuildConfig
import lu.govjobs.monitor.R
import lu.govjobs.monitor.data.export.ExportManager
import lu.govjobs.monitor.debug.DebugLogPolicy
import lu.govjobs.monitor.i18n.LanguageStore
import lu.govjobs.monitor.ui.MainActivity
import lu.govjobs.monitor.ui.common.ConfirmDialog
import lu.govjobs.monitor.ui.common.Gap
import lu.govjobs.monitor.ui.common.SectionCard
import lu.govjobs.monitor.ui.common.findActivity
import lu.govjobs.monitor.ui.debug.debugStatusText
import lu.govjobs.monitor.ui.language.LanguageSection

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    container: AppContainer,
    snackbarHostState: SnackbarHostState,
    onOpenLogs: (Long) -> Unit,
    onOpenDebugLog: () -> Unit,
    onResetInputs: () -> Unit,
    onExitApp: () -> Unit
) {
    val settings by viewModel.settings.collectAsState()
    val debug by viewModel.debug.collectAsState()
    val message by viewModel.message.collectAsState()
    val context = LocalContext.current
    var showResetDialog by remember { mutableStateOf(false) }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    val lastScanFlow = remember { container.repository.observeRecentScans(1) }
    val lastScans by lastScanFlow.collectAsState(initial = emptyList())

    LaunchedEffect(message) {
        val m = message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(m)
        viewModel.dismissMessage()
    }

    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* the scan works regardless; only the notification needs the grant */ }

    val folderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            viewModel.setOutputTree(uri.toString())
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
    ) {
        Gap(16)
        Text(stringResource(R.string.nav_settings), style = MaterialTheme.typography.headlineSmall)
        Gap(14)

        SectionCard(stringResource(R.string.section_language)) {
            LanguageSection(
                current = LanguageStore.current(context),
                onSelect = { language -> (context.findActivity() as? MainActivity)?.changeLanguage(language) }
            )
        }

        Gap(12)
        SectionCard(stringResource(R.string.section_scan)) {
            SwitchRow(
                title = stringResource(R.string.set_auto_scan),
                subtitle = stringResource(R.string.set_auto_scan_sub),
                checked = settings.autoScanOnOpen,
                onCheckedChange = viewModel::setAutoScanOnOpen
            )
            SwitchRow(
                title = stringResource(R.string.set_mark_new),
                subtitle = stringResource(R.string.set_mark_new_sub),
                checked = settings.markAllNewOnFirstImport,
                onCheckedChange = viewModel::setMarkAllNewOnFirstImport
            )
            SwitchRow(
                title = stringResource(R.string.set_details_baseline),
                subtitle = stringResource(R.string.set_details_baseline_sub),
                checked = settings.fetchDetailsOnBaseline,
                onCheckedChange = viewModel::setFetchDetailsOnBaseline
            )
            Gap(8)
            Text(stringResource(R.string.set_delay, settings.politeDelayMs), style = MaterialTheme.typography.bodyMedium)
            Slider(
                value = settings.politeDelayMs.toFloat(),
                onValueChange = { viewModel.setPoliteDelay(it.toInt()) },
                valueRange = 300f..3000f,
                steps = 8
            )
            Text(stringResource(R.string.set_delay_sub), style = MaterialTheme.typography.bodySmall, color = muted)
        }

        Gap(12)
        SectionCard(stringResource(R.string.section_automation)) {
            SwitchRow(
                title = stringResource(R.string.set_daily),
                subtitle = stringResource(R.string.set_daily_sub),
                checked = settings.dailyBackgroundScan,
                onCheckedChange = { enabled ->
                    viewModel.setDailyBackgroundScan(enabled)
                    if (enabled && Build.VERSION.SDK_INT >= 33) {
                        notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            )
        }

        Gap(12)
        SectionCard(stringResource(R.string.section_output)) {
            Text(
                stringResource(if (settings.outputTreeUri != null) R.string.output_set else R.string.output_none),
                style = MaterialTheme.typography.bodyMedium
            )
            Gap(4)
            Text(
                stringResource(
                    R.string.output_pattern,
                    "GovJobs_" + ExportManager.fileKind("NEW", LanguageStore.current(context)) + "_2026-09-30_0730.txt / .pdf"
                ),
                style = MaterialTheme.typography.bodySmall,
                color = muted
            )
            Gap(10)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { folderPicker.launch(null) }) { Text(stringResource(R.string.choose_folder)) }
                if (settings.outputTreeUri != null) {
                    TextButton(onClick = { viewModel.setOutputTree(null) }) { Text(stringResource(R.string.reset_confirm)) }
                }
            }
        }

        Gap(12)
        SectionCard(stringResource(R.string.action_debug_log)) {
            Text(stringResource(R.string.debug_intro), style = MaterialTheme.typography.bodySmall, color = muted)
            Gap(6)
            Text(debugStatusText(), style = MaterialTheme.typography.bodyMedium)
            SwitchRow(
                title = stringResource(R.string.debug_now),
                subtitle = stringResource(R.string.debug_now_sub),
                checked = debug.manual,
                onCheckedChange = viewModel::setDebugManual
            )
            MinutesField(
                minutes = debug.minutes,
                enabled = !debug.permanent,
                onChange = viewModel::setDebugMinutes
            )
            SwitchRow(
                title = stringResource(R.string.debug_permanent),
                subtitle = stringResource(R.string.debug_permanent_sub),
                checked = debug.permanent,
                onCheckedChange = viewModel::setDebugPermanent
            )
            Gap(6)
            OutlinedButton(onClick = onOpenDebugLog) {
                Icon(painterResource(R.drawable.ic_bug), contentDescription = null)
                Text("  " + stringResource(R.string.debug_open))
            }
        }

        Gap(12)
        SectionCard(stringResource(R.string.section_logs)) {
            Text(stringResource(R.string.logs_intro), style = MaterialTheme.typography.bodySmall, color = muted)
            Gap(10)
            val latest = lastScans.firstOrNull()
            if (latest != null) {
                OutlinedButton(onClick = { onOpenLogs(latest.scanId) }) {
                    Text(stringResource(R.string.open_last_log, latest.scanId))
                }
                Gap(4)
                Text(stringResource(R.string.older_logs_hint), style = MaterialTheme.typography.bodySmall, color = muted)
            } else {
                Text(stringResource(R.string.no_logs), style = MaterialTheme.typography.bodySmall)
            }
        }

        Gap(12)
        SectionCard(stringResource(R.string.section_privacy)) {
            Text(stringResource(R.string.privacy_text), style = MaterialTheme.typography.bodySmall, color = muted)
        }

        Gap(12)
        SectionCard(stringResource(R.string.section_database)) {
            Text(stringResource(R.string.db_text), style = MaterialTheme.typography.bodySmall, color = muted)
            Gap(10)
            OutlinedButton(onClick = { showResetDialog = true }) { Text(stringResource(R.string.db_reset)) }
        }

        Gap(12)
        SectionCard(stringResource(R.string.section_app)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onResetInputs) {
                    Icon(painterResource(R.drawable.ic_restart), contentDescription = null)
                    Text("  " + stringResource(R.string.action_reset))
                }
                Button(onClick = onExitApp) {
                    Icon(painterResource(R.drawable.ic_power), contentDescription = null)
                    Text("  " + stringResource(R.string.action_exit))
                }
            }
        }

        Gap(12)
        SectionCard(stringResource(R.string.section_about)) {
            Text(
                stringResource(R.string.about_version, stringResource(R.string.app_name), BuildConfig.VERSION_NAME),
                style = MaterialTheme.typography.bodyMedium
            )
            Text(stringResource(R.string.about_text), style = MaterialTheme.typography.bodySmall, color = muted)
        }
        Gap(28)
    }

    if (showResetDialog) {
        ConfirmDialog(
            title = stringResource(R.string.db_dialog_title),
            text = stringResource(R.string.db_dialog_text),
            confirmLabel = stringResource(R.string.db_confirm),
            onConfirm = {
                showResetDialog = false
                viewModel.resetDatabase()
            },
            onDismiss = { showResetDialog = false }
        )
    }
}

/** Number field for "minutes after each start"; invalid input is simply not applied. */
@Composable
private fun MinutesField(minutes: Int, enabled: Boolean, onChange: (Int) -> Unit) {
    var text by remember(minutes) { mutableStateOf(minutes.toString()) }
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.debug_minutes), style = MaterialTheme.typography.bodyLarge)
            Text(
                stringResource(R.string.debug_minutes_sub, DebugLogPolicy.MAX_MINUTES),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        OutlinedTextField(
            value = text,
            onValueChange = { value ->
                val digits = value.filter { it.isDigit() }.take(6)
                text = digits
                digits.toIntOrNull()?.let { if (it <= DebugLogPolicy.MAX_MINUTES) onChange(it) }
            },
            enabled = enabled,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.width(110.dp)
        )
    }
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
