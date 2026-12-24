package lu.govjobs.monitor.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.CreationExtras
import lu.govjobs.monitor.AppContainer
import lu.govjobs.monitor.ui.home.HomeViewModel
import lu.govjobs.monitor.ui.jobs.JobsViewModel
import lu.govjobs.monitor.ui.settings.SettingsViewModel

class AppViewModelFactory(
    private val container: AppContainer,
    /** True for the [JobsViewModel] behind the favourites screen. */
    private val favorites: Boolean = false
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T = when {
        modelClass.isAssignableFrom(HomeViewModel::class.java) -> HomeViewModel(container) as T
        modelClass.isAssignableFrom(JobsViewModel::class.java) ->
            JobsViewModel(container, extras.createSavedStateHandle(), favorites) as T
        modelClass.isAssignableFrom(SettingsViewModel::class.java) -> SettingsViewModel(container, container.appContext) as T
        else -> throw IllegalArgumentException("Unknown ViewModel: ${modelClass.name}")
    }
}
