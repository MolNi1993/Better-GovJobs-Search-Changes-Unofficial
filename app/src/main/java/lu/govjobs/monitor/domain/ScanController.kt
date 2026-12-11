package lu.govjobs.monitor.domain

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import lu.govjobs.monitor.R
import lu.govjobs.monitor.data.remote.NetworkStatus
import lu.govjobs.monitor.data.repo.JobRepository
import lu.govjobs.monitor.data.repo.SettingsRepository
import lu.govjobs.monitor.debug.DebugLog
import lu.govjobs.monitor.i18n.TextSource

/**
 * Single place that owns "is a scan running". Shared by every screen, the foreground service and
 * the background worker, so a manual scan and the daily worker can never run at the same time.
 */
class ScanController(
    private val engine: ScanEngine,
    private val repository: JobRepository,
    private val settings: SettingsRepository,
    private val network: NetworkStatus,
    private val scope: CoroutineScope,
    private val texts: TextSource
) {

    /**
     * Starts the scan inside the foreground service so it keeps running in the background
     * (installed by the app container). Returns false if Android refused, then the scan runs in the
     * app process directly.
     */
    var foregroundStarter: ((ScanTrigger) -> Boolean)? = null

    private val mutex = Mutex()
    private val _state = MutableStateFlow<ScanUiState>(ScanUiState.Idle)
    val state: StateFlow<ScanUiState> = _state.asStateFlow()

    private val _offlineNotice = MutableStateFlow<String?>(null)
    val offlineNotice: StateFlow<String?> = _offlineNotice.asStateFlow()

    @Volatile private var currentJob: Job? = null
    @Volatile private var cancelReason: CancelReason? = null

    val isRunning: Boolean get() = _state.value is ScanUiState.Running

    /** "Jetzt prüfen" / "Check now". */
    fun requestScan(trigger: ScanTrigger = ScanTrigger.MANUAL) {
        if (isRunning) return
        if (!network.isOnline()) {
            _offlineNotice.value = texts.get(R.string.offline_notice)
            DebugLog.w("Scan", "Scan request ignored: offline")
            return
        }
        start(trigger)
    }

    private fun start(trigger: ScanTrigger) {
        // Show "starting" at once, so the button cannot be pressed twice while the service starts.
        _state.value = ScanUiState.Running(ScanProgress(headline = texts.get(R.string.progress_starting)))
        DebugLog.i("Scan", "Scan requested (${trigger.name})")
        val inService = runCatching { foregroundStarter?.invoke(trigger) ?: false }
            .onFailure { DebugLog.e("Scan", "Foreground service could not be started", it) }
            .getOrDefault(false)
        if (!inService) {
            DebugLog.w("Scan", "Running scan without foreground service")
            scope.launch { runScan(trigger) }
        }
    }

    /**
     * Called when the app is opened: scans only if enabled, online, not already running and no
     * successful scan happened today.
     */
    fun maybeAutoScan() {
        scope.launch {
            if (!isRunning) repository.recoverInterruptedScans(texts.get(R.string.err_interrupted))
            if (!settings.current.autoScanOnOpen) return@launch
            if (isRunning) return@launch
            if (repository.hasSuccessfulScanToday()) return@launch
            if (!network.isOnline()) return@launch
            start(ScanTrigger.AUTO_ON_OPEN)
        }
    }

    /** Runs the scan in the calling coroutine (service, worker or fallback). Null if one is already running. */
    suspend fun runScan(trigger: ScanTrigger): ScanSummary? {
        if (!mutex.tryLock()) return null
        return try {
            currentJob = currentCoroutineContext()[Job]
            cancelReason = null
            _offlineNotice.value = null
            _state.value = ScanUiState.Running(ScanProgress(headline = texts.get(R.string.progress_starting)))
            val summary = engine.runScan(trigger, cancelReason = { cancelReason }) { progress ->
                _state.value = ScanUiState.Running(progress)
            }
            _state.value = ScanUiState.Finished(summary)
            DebugLog.i("Scan", "Scan #${summary.scanId} ended: ${summary.status}${if (summary.cancelled) " (cancelled)" else ""}")
            summary
        } catch (t: Throwable) {
            // Should never happen (the engine reports every failure as a summary), but the UI must
            // never stay in "running" forever.
            if (_state.value is ScanUiState.Running) _state.value = ScanUiState.Idle
            throw t
        } finally {
            currentJob = null
            mutex.unlock()
        }
    }

    /** Stops a running scan; the local data stays untouched. */
    fun cancel(reason: CancelReason = CancelReason.USER) {
        val job = currentJob ?: return
        DebugLog.i("Scan", "Cancel requested (${reason.name})")
        cancelReason = reason
        job.cancel()
    }

    /** Used by "Exit app": cancel and give the engine a moment to record the cancelled scan. */
    suspend fun cancelAndWait(reason: CancelReason, timeoutMs: Long = 2_500) {
        if (!isRunning) return
        cancel(reason)
        withTimeoutOrNull(timeoutMs) { state.first { it !is ScanUiState.Running } }
    }

    fun dismissResult() {
        if (_state.value is ScanUiState.Finished) _state.value = ScanUiState.Idle
    }

    fun dismissOfflineNotice() {
        _offlineNotice.value = null
    }

    /** Part of "reset inputs". */
    fun clearMessages() {
        dismissResult()
        dismissOfflineNotice()
    }
}
