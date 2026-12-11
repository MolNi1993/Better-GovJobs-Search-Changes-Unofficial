package lu.govjobs.monitor.ui.home

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import lu.govjobs.monitor.work.Notifications
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import lu.govjobs.monitor.R
import lu.govjobs.monitor.data.export.Dates
import lu.govjobs.monitor.domain.JobTab
import lu.govjobs.monitor.domain.ScanStatus
import lu.govjobs.monitor.domain.ScanUiState
import lu.govjobs.monitor.ui.common.Gap
import lu.govjobs.monitor.ui.common.ScanProgressView
import lu.govjobs.monitor.ui.common.SectionCard
import lu.govjobs.monitor.ui.common.StatTile

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onOpenTab: (JobTab) -> Unit
) {
    val state by viewModel.state.collectAsState()
    val lastScan = state.lastSuccessfulScan
    val scanning = state.scanState is ScanUiState.Running
    val context = LocalContext.current
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 16.dp)
    ) {
        Text(
            stringResource(R.string.home_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Gap(18)

        SectionCard(stringResource(R.string.home_last_scan)) {
            Text(
                lastScan?.finishedAt?.let { Dates.dateTime(it) } ?: stringResource(R.string.home_no_scan_yet),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
            if (lastScan != null) {
                Text(
                    stringResource(R.string.home_last_scan_stats, lastScan.pagesLoaded, lastScan.jobsParsed) +
                        (lastScan.totalReported?.let { " " + stringResource(R.string.home_reported_suffix, it) } ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Gap(14)
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatTile(
                    value = state.activeJobs.toString(),
                    label = stringResource(R.string.stat_current),
                    modifier = Modifier.weight(1f)
                )
                StatTile(
                    value = (lastScan?.newCount ?: 0).toString(),
                    label = stringResource(R.string.stat_new),
                    modifier = Modifier.weight(1f),
                    emphasise = (lastScan?.newCount ?: 0) > 0
                )
                StatTile(
                    value = (lastScan?.changedCount ?: 0).toString(),
                    label = stringResource(R.string.stat_changed),
                    modifier = Modifier.weight(1f)
                )
                StatTile(
                    value = (lastScan?.removedCount ?: 0).toString(),
                    label = stringResource(R.string.stat_removed),
                    modifier = Modifier.weight(1f)
                )
            }
            if ((lastScan?.reappearedCount ?: 0) > 0) {
                Gap(8)
                Text(
                    stringResource(R.string.home_reappeared, lastScan?.reappearedCount ?: 0),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        Gap(16)
        Button(
            onClick = {
                // The progress notification of the background scan needs this permission (Android 13+).
                if (Build.VERSION.SDK_INT >= 33 && !Notifications.canPost(context)) {
                    notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                }
                viewModel.scanNow()
            },
            enabled = !scanning,
            modifier = Modifier.fillMaxWidth().height(56.dp),
            colors = ButtonDefaults.buttonColors()
        ) {
            Icon(painterResource(R.drawable.ic_refresh), contentDescription = null)
            Text(
                "  " + stringResource(if (scanning) R.string.home_scan_running else R.string.home_scan_now),
                style = MaterialTheme.typography.titleMedium
            )
        }

        val offline = state.offlineNotice
        if (offline != null) {
            Gap(14)
            SectionCard {
                Text(offline, style = MaterialTheme.typography.bodyMedium)
                Gap(6)
                TextButton(onClick = viewModel::dismissOffline) { Text(stringResource(R.string.ok_understood)) }
            }
        }

        when (val scanState = state.scanState) {
            is ScanUiState.Running -> {
                Gap(16)
                ScanProgressView(scanState.progress, onCancel = viewModel::cancelScan)
            }

            is ScanUiState.Finished -> {
                Gap(16)
                val s = scanState.summary
                SectionCard(
                    stringResource(
                        when {
                            s.cancelled -> R.string.result_cancelled_title
                            s.status == ScanStatus.SUCCESS -> if (s.isBaseline) R.string.result_baseline_title else R.string.result_done_title
                            s.status == ScanStatus.INCOMPLETE -> R.string.result_incomplete_title
                            else -> R.string.result_failed_title
                        }
                    )
                ) {
                    if (s.status == ScanStatus.SUCCESS) {
                        if (s.isBaseline) {
                            Text(stringResource(R.string.result_baseline_created), style = MaterialTheme.typography.bodyLarge)
                            Gap(6)
                            Text(
                                stringResource(R.string.result_baseline_text, s.jobsParsed),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Text(
                                stringResource(R.string.result_counts, s.newCount, s.changedCount, s.reappearedCount, s.removedCount),
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Gap(6)
                            Text(
                                stringResource(R.string.result_details, s.jobsParsed, s.pagesLoaded, s.detailsFetched, s.unchangedCount),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        Text(
                            s.errorMessage ?: stringResource(R.string.result_unknown_error),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    if (s.warnings.isNotEmpty()) {
                        Gap(8)
                        Text(
                            stringResource(R.string.result_warnings, s.warnings.size),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Gap(8)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (s.status == ScanStatus.SUCCESS && s.newCount > 0) {
                            TextButton(onClick = { onOpenTab(JobTab.NEW) }) { Text(stringResource(R.string.result_show_new)) }
                        }
                        TextButton(onClick = viewModel::dismissResult) { Text(stringResource(R.string.result_hide)) }
                    }
                }
            }

            ScanUiState.Idle -> Unit
        }

        Gap(16)
        SectionCard(stringResource(R.string.home_hint_title)) {
            Text(
                stringResource(R.string.home_hint_text),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Gap(24)
    }
}
