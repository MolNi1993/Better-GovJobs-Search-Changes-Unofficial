package lu.govjobs.monitor.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Process
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import lu.govjobs.monitor.GovJobsApp
import lu.govjobs.monitor.debug.DebugLog
import lu.govjobs.monitor.domain.CancelReason
import lu.govjobs.monitor.i18n.AppLanguage
import lu.govjobs.monitor.i18n.LanguageStore
import lu.govjobs.monitor.ui.language.LanguagePickerScreen
import lu.govjobs.monitor.ui.theme.GovJobsTheme
import lu.govjobs.monitor.work.Notifications
import lu.govjobs.monitor.work.ScanService

class MainActivity : ComponentActivity() {

    private val requestedTab = MutableStateFlow<String?>(null)

    /** Every screen uses the language chosen in the app, independent of the system language. */
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LanguageStore.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = GovJobsApp.container(this)
        requestedTab.value = intent?.getStringExtra(Notifications.EXTRA_OPEN_TAB)
        DebugLog.i("UI", "Activity created (language ${LanguageStore.current(this).tag})")

        setContent {
            GovJobsTheme {
                var languageChosen by remember { mutableStateOf(LanguageStore.isChosen(this)) }
                if (!languageChosen) {
                    // GitHub edition, first start: pick the interface language (English preselected).
                    LanguagePickerScreen(
                        current = LanguageStore.current(this),
                        onSelect = { changeLanguage(it) },
                        onContinue = {
                            LanguageStore.markChosen(this)
                            DebugLog.i("UI", "First-start language confirmed: ${LanguageStore.current(this).tag}")
                            languageChosen = true
                        }
                    )
                } else {
                    val tab by requestedTab.collectAsState()
                    AppRoot(
                        container = container,
                        requestedTab = tab,
                        onTabConsumed = { requestedTab.value = null },
                        onExitApp = ::exitApp
                    )
                }
            }
        }

        // Scan automatically when enabled and today has no successful scan yet.
        container.scanController.maybeAutoScan()
    }

    override fun onResume() {
        super.onResume()
        DebugLog.d("UI", "Activity resumed")
    }

    override fun onPause() {
        DebugLog.d("UI", "Activity paused")
        super.onPause()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        requestedTab.value = intent.getStringExtra(Notifications.EXTRA_OPEN_TAB)
    }

    /** Stores the language and rebuilds the screen in it; the current screen is kept. */
    fun changeLanguage(language: AppLanguage) {
        if (language == LanguageStore.current(this)) return
        DebugLog.i("UI", "Language changed to ${language.tag}")
        LanguageStore.set(this, language)
        Notifications.ensureChannels(applicationContext)
        recreate()
    }

    /** "Exit app": cancels a running scan, stops the service and ends the app completely. */
    private fun exitApp() {
        DebugLog.i("UI", "Exit app")
        val container = GovJobsApp.container(this)
        lifecycleScope.launch {
            container.scanController.cancelAndWait(CancelReason.APP_EXIT)
            ScanService.stop(applicationContext)
            DebugLog.flush()
            finishAndRemoveTask()
            // The activity scope ends with the activity, so the final step runs in the app scope.
            container.applicationScope.launch {
                delay(300)
                Process.killProcess(Process.myPid())
            }
        }
    }
}
