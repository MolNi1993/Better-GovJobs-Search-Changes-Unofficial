package lu.govjobs.monitor.work

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import lu.govjobs.monitor.debug.DebugLog
import java.util.concurrent.TimeUnit

class ScanScheduler(private val context: Context) {

    fun setDailyScanEnabled(enabled: Boolean) {
        // A WorkManager problem must never take the whole app down; the daily scan is optional.
        val wm = runCatching { WorkManager.getInstance(context) }
            .onFailure { DebugLog.e("Scheduler", "WorkManager not available", it) }
            .getOrNull() ?: return
        if (!enabled) {
            wm.cancelUniqueWork(UNIQUE_NAME)
            return
        }
        val request = PeriodicWorkRequestBuilder<DailyScanWorker>(1, TimeUnit.DAYS, 4, TimeUnit.HOURS)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
            .addTag(UNIQUE_NAME)
            .build()
        wm.enqueueUniquePeriodicWork(UNIQUE_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    private companion object {
        const val UNIQUE_NAME = "govjobs-daily-scan"
    }
}
