package lu.govjobs.monitor.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import lu.govjobs.monitor.AppContainer
import lu.govjobs.monitor.data.db.ScanEntity
import lu.govjobs.monitor.domain.ScanTrigger
import lu.govjobs.monitor.domain.ScanUiState

data class HomeUiState(
    val lastSuccessfulScan: ScanEntity? = null,
    val activeJobs: Int = 0,
    val scanState: ScanUiState = ScanUiState.Idle,
    val offlineNotice: String? = null
)

class HomeViewModel(private val container: AppContainer) : ViewModel() {

    val state: StateFlow<HomeUiState> = combine(
        container.repository.observeLastSuccessfulScan(),
        container.repository.observeActiveCount(),
        container.scanController.state,
        container.scanController.offlineNotice
    ) { lastScan, count, scanState, offline ->
        HomeUiState(lastScan, count, scanState, offline)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    fun scanNow() = container.scanController.requestScan(ScanTrigger.MANUAL)
    fun cancelScan() = container.scanController.cancel()
    fun dismissResult() = container.scanController.dismissResult()
    fun dismissOffline() = container.scanController.dismissOfflineNotice()
}
