package lu.govjobs.monitor.work

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.withContext
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import lu.govjobs.monitor.GovJobsApp
import lu.govjobs.monitor.debug.DebugLog
import lu.govjobs.monitor.domain.CancelReason
import lu.govjobs.monitor.domain.ScanTrigger
import lu.govjobs.monitor.domain.ScanUiState

/**
 * Foreground service that runs a manually started scan, so it keeps going when the app is left or
 * the screen turns off. Shows the progress (percent, elapsed and remaining time) with a cancel button.
 *
 * Android 15+ allows "data sync" services at most 6 hours per day. The scan stops itself cleanly
 * shortly before that limit, and [onTimeout] ends it at once if Android signals the limit.
 */
class ScanService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var scanJob: Job? = null
    private var startedAt = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CANCEL -> {
                DebugLog.i("Service", "Cancel from notification")
                GovJobsApp.container(this).scanController.cancel(CancelReason.USER)
                return START_NOT_STICKY
            }
            else -> startScan(intent)
        }
        return START_NOT_STICKY
    }

    private fun startScan(intent: Intent?) {
        val container = GovJobsApp.container(this)
        val notification = Notifications.progress(this, null, cancelIntent())
        val type = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0
        val ok = runCatching {
            ServiceCompat.startForeground(this, Notifications.ID_PROGRESS, notification, type)
        }.onFailure { DebugLog.e("Service", "startForeground failed", it) }.isSuccess
        if (!ok) {
            // Android refused the foreground start: run the scan in the app process instead.
            container.applicationScope.launch { container.scanController.runScan(triggerOf(intent)) }
            stopSelf()
            return
        }
        if (scanJob?.isActive == true) return

        startedAt = System.currentTimeMillis()
        DebugLog.i("Service", "Foreground service started")
        val trigger = triggerOf(intent)
        scanJob = scope.launch {
            val updates = launch { mirrorProgress() }
            val watchdog = launch {
                delay(MAX_RUNTIME_MS)
                DebugLog.w("Service", "Approaching Android's 6-hour limit – stopping the scan")
                container.scanController.cancel(CancelReason.TIME_LIMIT)
            }
            try {
                container.scanController.runScan(trigger)
            } finally {
                withContext(NonCancellable) {
                    updates.cancelAndJoin()
                    watchdog.cancel()
                    finish()
                }
            }
        }
    }

    /** Keeps the notification in step with the scan (throttled, plus a tick for the elapsed time). */
    private suspend fun mirrorProgress() {
        val controller = GovJobsApp.container(this).scanController
        controller.state.collectLatest { state ->
            if (state !is ScanUiState.Running) return@collectLatest
            while (true) {
                Notifications.updateProgress(this, Notifications.progress(this, state.progress, cancelIntent()))
                delay(UPDATE_INTERVAL_MS)
            }
        }
    }

    private fun finish() {
        DebugLog.i("Service", "Foreground service stopped after ${(System.currentTimeMillis() - startedAt) / 1000} s")
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        runCatching { NotificationManagerCompat.from(this).cancel(Notifications.ID_PROGRESS) }
        stopSelf()
    }

    /** Android 15+: the daily time budget for this service type is used up. */
    override fun onTimeout(startId: Int, fgsType: Int) {
        DebugLog.w("Service", "onTimeout from Android (type $fgsType)")
        GovJobsApp.container(this).scanController.cancel(CancelReason.TIME_LIMIT)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun cancelIntent(): PendingIntent = PendingIntent.getService(
        this, 2,
        Intent(this, ScanService::class.java).setAction(ACTION_CANCEL),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun triggerOf(intent: Intent?): ScanTrigger =
        intent?.getStringExtra(EXTRA_TRIGGER)?.let { runCatching { ScanTrigger.valueOf(it) }.getOrNull() }
            ?: ScanTrigger.MANUAL

    companion object {
        private const val ACTION_START = "lu.govjobs.monitor.action.START_SCAN"
        private const val ACTION_CANCEL = "lu.govjobs.monitor.action.CANCEL_SCAN"
        private const val EXTRA_TRIGGER = "trigger"
        private const val UPDATE_INTERVAL_MS = 1_000L

        /** Stop a little before Android's 6-hour budget for data-sync services runs out. */
        const val MAX_RUNTIME_MS = 6L * 60 * 60 * 1000 - 5L * 60 * 1000

        /** Returns false if Android does not allow starting the service right now. */
        fun start(context: Context, trigger: ScanTrigger): Boolean = runCatching {
            val intent = Intent(context, ScanService::class.java)
                .setAction(ACTION_START)
                .putExtra(EXTRA_TRIGGER, trigger.name)
            ContextCompat.startForegroundService(context, intent)
            true
        }.getOrElse {
            DebugLog.e("Service", "startForegroundService refused", it)
            false
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, ScanService::class.java)) }
        }
    }
}
