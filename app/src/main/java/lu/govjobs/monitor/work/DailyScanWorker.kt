package lu.govjobs.monitor.work

import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import lu.govjobs.monitor.GovJobsApp
import lu.govjobs.monitor.debug.DebugLog
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import lu.govjobs.monitor.domain.ScanProgress
import lu.govjobs.monitor.domain.ScanStatus
import lu.govjobs.monitor.domain.ScanUiState
import lu.govjobs.monitor.domain.ScanTrigger

/**
 * Optional daily background scan. Android decides when this actually runs, so the app never
 * promises an exact time. Where Android allows it, the worker runs as a foreground job with the
 * progress notification (WorkManager handles Android's 6-hour limit for such jobs).
 */
class DailyScanWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val container = GovJobsApp.container(applicationContext)
        if (!container.settings.current.dailyBackgroundScan) return Result.success()
        DebugLog.i("Worker", "Daily background scan started (attempt ${runAttemptCount + 1})")

        // Long scans (first import with all detail pages) need more than the normal job window.
        val inForeground = runCatching { setForeground(foregroundInfo(null)) }
            .onFailure { DebugLog.w("Worker", "Running without foreground notification: ${it.message}") }
            .isSuccess

        val summary = coroutineScope {
            // Keep the notification in step with the scan: percent, elapsed and remaining time.
            val updates = if (!inForeground) null else launch {
                container.scanController.state.collectLatest { state ->
                    if (state !is ScanUiState.Running) return@collectLatest
                    while (true) {
                        runCatching { setForeground(foregroundInfo(state.progress)) }
                        delay(2_000)
                    }
                }
            }
            try {
                container.scanController.runScan(ScanTrigger.BACKGROUND)
            } finally {
                updates?.cancel()
            }
        } ?: return Result.success() // a scan was already running

        return when (summary.status) {
            ScanStatus.SUCCESS -> {
                Notifications.notifyNewJobs(applicationContext, summary.newCount, summary.changedCount)
                Result.success()
            }
            // Retry later; the local dataset was left untouched.
            ScanStatus.FAILED, ScanStatus.INCOMPLETE ->
                if (!summary.cancelled && runAttemptCount < 3) Result.retry() else Result.success()
            ScanStatus.RUNNING -> Result.success()
        }
    }

    override suspend fun getForegroundInfo(): ForegroundInfo = foregroundInfo(null)

    private fun foregroundInfo(progress: ScanProgress?): ForegroundInfo {
        val notification = Notifications.progress(applicationContext, progress, null)
        return if (Build.VERSION.SDK_INT >= 29) {
            ForegroundInfo(Notifications.ID_PROGRESS + 1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(Notifications.ID_PROGRESS + 1, notification)
        }
    }
}
