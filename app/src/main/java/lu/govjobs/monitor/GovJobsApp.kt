package lu.govjobs.monitor

import android.app.Application
import android.content.Context
import lu.govjobs.monitor.debug.DebugLog
import lu.govjobs.monitor.i18n.LanguageStore
import lu.govjobs.monitor.work.Notifications

class GovJobsApp : Application() {

    lateinit var appContainer: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        DebugLog.init(
            this,
            listOf(
                "App: ${getString(R.string.app_name)} ${BuildConfig.VERSION_NAME} " +
                    "(versionCode ${BuildConfig.VERSION_CODE}, ${BuildConfig.FLAVOR}, ${BuildConfig.BUILD_TYPE})",
                "Package: $packageName"
            )
        )
        DebugLog.i("App", "Process started · language ${LanguageStore.current(this).tag}")
        appContainer = AppContainer(this)
        Notifications.ensureChannels(this)
        // Keep the WorkManager schedule in sync with the stored preference.
        appContainer.scheduler.setDailyScanEnabled(appContainer.settings.current.dailyBackgroundScan)
    }

    companion object {
        fun container(context: Context): AppContainer =
            (context.applicationContext as GovJobsApp).appContainer
    }
}
