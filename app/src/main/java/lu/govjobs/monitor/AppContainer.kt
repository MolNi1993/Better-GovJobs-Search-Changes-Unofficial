package lu.govjobs.monitor

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import lu.govjobs.monitor.data.db.AppDatabase
import lu.govjobs.monitor.data.export.ExportManager
import lu.govjobs.monitor.data.remote.GovJobsFetcher
import lu.govjobs.monitor.data.remote.NetworkStatus
import lu.govjobs.monitor.data.repo.JobRepository
import lu.govjobs.monitor.data.repo.SettingsRepository
import lu.govjobs.monitor.domain.ScanController
import lu.govjobs.monitor.domain.ScanEngine
import lu.govjobs.monitor.i18n.Localizer
import lu.govjobs.monitor.work.ScanScheduler
import lu.govjobs.monitor.work.ScanService

/** Hand-rolled dependency container: one instance per process, no DI framework needed. */
class AppContainer(context: Context) {

    val appContext: Context = context.applicationContext
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Localised strings for code outside of Compose. */
    val texts: Localizer by lazy { Localizer(appContext) }

    val database: AppDatabase by lazy { AppDatabase.build(appContext) }
    val settings: SettingsRepository by lazy { SettingsRepository(appContext) }
    val repository: JobRepository by lazy { JobRepository(database) }
    val networkStatus: NetworkStatus by lazy { NetworkStatus(appContext) }
    val exportManager: ExportManager by lazy { ExportManager(appContext, settings, texts) }
    val scheduler: ScanScheduler by lazy { ScanScheduler(appContext) }

    private val fetcher: GovJobsFetcher by lazy { GovJobsFetcher() }
    private val engine: ScanEngine by lazy { ScanEngine(database, fetcher, settings, texts) }

    val scanController: ScanController by lazy {
        ScanController(engine, repository, settings, networkStatus, applicationScope, texts).also {
            it.foregroundStarter = { trigger -> ScanService.start(appContext, trigger) }
        }
    }
}
