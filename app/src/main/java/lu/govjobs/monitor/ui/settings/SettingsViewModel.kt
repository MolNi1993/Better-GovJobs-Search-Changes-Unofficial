package lu.govjobs.monitor.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import lu.govjobs.monitor.AppContainer
import lu.govjobs.monitor.R
import lu.govjobs.monitor.data.repo.AppSettings
import lu.govjobs.monitor.debug.DebugLog
import lu.govjobs.monitor.debug.DebugLogPolicy

/** State of the debug-log settings block (the policy itself lives in [DebugLog]). */
data class DebugSettings(val manual: Boolean, val minutes: Int, val permanent: Boolean)

class SettingsViewModel(
    private val container: AppContainer,
    private val appContext: android.content.Context
) : ViewModel() {

    val settings: StateFlow<AppSettings> = container.settings.settings

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _debug = MutableStateFlow(readDebug())
    val debug: StateFlow<DebugSettings> = _debug.asStateFlow()

    private fun readDebug(): DebugSettings = DebugLog.currentPolicy.let {
        DebugSettings(manual = it.manualSession, minutes = it.minutesAfterStart, permanent = it.permanent)
    }

    private fun log(message: String) = DebugLog.i("Settings", message)

    fun setAutoScanOnOpen(value: Boolean) {
        container.settings.update { it.copy(autoScanOnOpen = value) }
        log("Auto scan on open = $value")
    }

    fun setMarkAllNewOnFirstImport(value: Boolean) {
        container.settings.update { it.copy(markAllNewOnFirstImport = value) }
        log("Mark all new on first import = $value")
    }

    fun setFetchDetailsOnBaseline(value: Boolean) {
        container.settings.update { it.copy(fetchDetailsOnBaseline = value) }
        log("Fetch details on first import = $value")
    }

    fun setPoliteDelay(value: Int) =
        container.settings.update { it.copy(politeDelayMs = value.coerceIn(300, 3000)) }

    fun setDailyBackgroundScan(value: Boolean) {
        container.settings.update { it.copy(dailyBackgroundScan = value) }
        container.scheduler.setDailyScanEnabled(value)
        log("Daily background scan = $value")
        _message.value = container.texts.get(if (value) R.string.msg_daily_on else R.string.msg_daily_off)
    }

    fun setOutputTree(uri: String?) {
        if (uri == null) releaseFolderPermission()
        container.settings.update { it.copy(outputTreeUri = uri) }
        log(if (uri == null) "Output folder reset" else "Output folder set")
        _message.value = container.texts.get(if (uri == null) R.string.msg_folder_reset else R.string.msg_folder_saved)
    }

    private fun releaseFolderPermission() {
        val old = container.settings.current.outputTreeUri ?: return
        runCatching {
            appContext.contentResolver.releasePersistableUriPermission(
                Uri.parse(old),
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        }
    }

    fun resetDatabase() {
        viewModelScope.launch {
            container.repository.resetEverything()
            log("Database reset")
            _message.value = container.texts.get(R.string.msg_db_reset)
        }
    }

    // ------------------------------------------------------------- debug log

    fun setDebugManual(value: Boolean) {
        DebugLog.setManual(value)
        _debug.value = readDebug()
    }

    fun setDebugMinutes(value: Int) {
        DebugLog.setMinutes(value.coerceIn(0, DebugLogPolicy.MAX_MINUTES))
        _debug.value = readDebug()
    }

    fun setDebugPermanent(value: Boolean) {
        DebugLog.setPermanent(value)
        _debug.value = readDebug()
    }

    /** Part of "reset inputs": all settings back to their defaults (data and language stay). */
    fun resetInputs() {
        releaseFolderPermission()
        container.settings.resetToDefaults()
        container.scheduler.setDailyScanEnabled(false)
        DebugLog.resetSettings()
        _debug.value = readDebug()
        _message.value = null
    }

    fun dismissMessage() { _message.value = null }
}
