package lu.govjobs.monitor.work

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import lu.govjobs.monitor.R
import lu.govjobs.monitor.domain.ProgressMath
import lu.govjobs.monitor.domain.ScanProgress
import lu.govjobs.monitor.i18n.LanguageStore
import lu.govjobs.monitor.ui.MainActivity

/** Local notifications only. Nothing is sent anywhere. Texts follow the chosen app language. */
object Notifications {

    const val CHANNEL_RESULTS = "scan_results"
    const val CHANNEL_PROGRESS = "scan_progress"
    const val EXTRA_OPEN_TAB = "open_tab"
    const val TAB_NEW = "NEW"
    const val ID_PROGRESS = 4710
    private const val ID_NEW_JOBS = 4711

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val text = LanguageStore.wrap(context)
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_RESULTS,
                text.getString(R.string.notification_channel_scan),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = text.getString(R.string.notification_channel_scan_desc)
                setShowBadge(true)
            }
        )
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_PROGRESS,
                text.getString(R.string.notification_channel_progress),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = text.getString(R.string.notification_channel_progress_desc)
                setShowBadge(false)
            }
        )
    }

    private fun openAppIntent(context: Context, tab: String? = null): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (tab != null) putExtra(EXTRA_OPEN_TAB, tab)
        }
        return PendingIntent.getActivity(
            context, if (tab == null) 1 else 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** Ongoing notification of a running scan: percent, elapsed and remaining time, cancel button. */
    fun progress(context: Context, progress: ScanProgress?, cancelIntent: PendingIntent?): Notification {
        ensureChannels(context)
        val text = LanguageStore.wrap(context)
        val fraction = progress?.fraction ?: 0f
        val percent = ProgressMath.percent(fraction)
        val elapsed = System.currentTimeMillis() - (progress?.startedAt ?: System.currentTimeMillis())
        val remaining = ProgressMath.remainingMs(fraction, elapsed)
        val line = listOf(
            text.getString(R.string.progress_percent, percent),
            text.getString(R.string.progress_elapsed, ProgressMath.formatDuration(elapsed)),
            remaining?.let { text.getString(R.string.progress_remaining, ProgressMath.formatDuration(it)) }
                ?: text.getString(R.string.progress_remaining_unknown)
        ).joinToString(" · ")
        val headline = progress?.headline ?: text.getString(R.string.progress_starting)

        return NotificationCompat.Builder(context, CHANNEL_PROGRESS)
            .setSmallIcon(R.drawable.ic_stat_govjobs)
            .setContentTitle(text.getString(R.string.home_scan_running))
            .setContentText(line)
            .setStyle(NotificationCompat.BigTextStyle().bigText("$headline\n$line"))
            .setProgress(100, percent, progress == null)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setContentIntent(openAppIntent(context))
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .apply {
                if (cancelIntent != null) {
                    addAction(0, text.getString(R.string.cancel), cancelIntent)
                }
            }
            .build()
    }

    fun updateProgress(context: Context, notification: Notification) {
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return
        runCatching { NotificationManagerCompat.from(context).notify(ID_PROGRESS, notification) }
    }

    /** Posts "GovJobs: N new jobs found". Never posts when [newCount] is zero. */
    fun notifyNewJobs(context: Context, newCount: Int, changedCount: Int) {
        if (newCount <= 0) return
        if (!canPost(context)) return
        ensureChannels(context)
        val res = LanguageStore.wrap(context)

        val title = res.getString(R.string.notif_new_title, newCount)
        val body = buildString {
            append(res.getString(R.string.notif_new_text))
            if (changedCount > 0) append(" ").append(res.getString(R.string.notif_changed_suffix, changedCount))
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_RESULTS)
            .setSmallIcon(R.drawable.ic_stat_govjobs)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(openAppIntent(context, TAB_NEW))
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .build()

        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return
        runCatching { NotificationManagerCompat.from(context).notify(ID_NEW_JOBS, notification) }
    }

    fun canPost(context: Context): Boolean {
        if (android.os.Build.VERSION.SDK_INT < 33) return true
        return ContextCompat.checkSelfPermission(
            context, android.Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }
}
