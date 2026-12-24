package lu.govjobs.monitor.ui.jobs

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import lu.govjobs.monitor.AppContainer
import lu.govjobs.monitor.R
import lu.govjobs.monitor.data.db.JobWithDetail
import lu.govjobs.monitor.data.export.ExportContent
import lu.govjobs.monitor.data.export.ExportManager
import lu.govjobs.monitor.data.export.ExportResult
import lu.govjobs.monitor.data.export.PdfExporter
import lu.govjobs.monitor.data.export.TxtExporter
import lu.govjobs.monitor.debug.DebugLog
import lu.govjobs.monitor.domain.FilterOptions
import lu.govjobs.monitor.domain.JobFilter
import lu.govjobs.monitor.domain.JobQuery
import lu.govjobs.monitor.domain.JobSort
import lu.govjobs.monitor.domain.JobTab
import lu.govjobs.monitor.domain.WorkloadKind

data class JobsUiState(
    val tab: JobTab = JobTab.NEW,
    val sort: JobSort = JobSort.DISCOVERED,
    val filter: JobFilter = JobFilter(),
    val query: String = "",
    val jobs: List<JobWithDetail> = emptyList(),
    val options: FilterOptions = FilterOptions(),
    val counts: Map<JobTab, Int> = emptyMap(),
    val lastScanFinishedAt: Long? = null,
    /** False until the first database emission, so no "empty list" flashes up on return. */
    val loaded: Boolean = false
)

/** Saved scroll position of one tab's list. */
data class ScrollPosition(val index: Int = 0, val offset: Int = 0)

data class ExportFeedback(val message: String, val uri: Uri?, val mime: String)

/**
 * Tab, sort, search, filters and the scroll position of every tab are kept in the
 * [SavedStateHandle], so they survive leaving the list (detail view, browser) and even Android
 * killing the app process in the background.
 *
 * With [favorites] = true the same list logic (search, sort, filter, export) serves the favourites
 * screen: it stays on [JobTab.FAVORITES] and keeps its own sort order and filters.
 */
class JobsViewModel(
    private val container: AppContainer,
    private val saved: SavedStateHandle,
    val favorites: Boolean = false
) : ViewModel() {

    private val homeTab = if (favorites) JobTab.FAVORITES else JobTab.NEW
    private val defaultSort = JobSort.defaultFor(favorites)

    private val tab = MutableStateFlow(
        saved.get<String>(KEY_TAB)?.let { runCatching { JobTab.valueOf(it) }.getOrNull() } ?: homeTab
    )
    // Sort and filters are also stored permanently, so they stay as the user left them across
    // scans and app restarts until the user changes them.
    private val sort = MutableStateFlow(
        (saved.get<String>(KEY_SORT) ?: container.settings.loadListSort(favorites))
            ?.let { runCatching { JobSort.valueOf(it) }.getOrNull() } ?: defaultSort
    )
    private val filter = MutableStateFlow(
        decodeFilter(saved.get<ArrayList<String>>(KEY_FILTER) ?: container.settings.loadListFilter(favorites))
    )
    private val query = MutableStateFlow(saved.get<String>(KEY_QUERY) ?: "")

    private val _exportFeedback = MutableStateFlow<ExportFeedback?>(null)
    val exportFeedback: StateFlow<ExportFeedback?> = _exportFeedback.asStateFlow()

    private val _exporting = MutableStateFlow(false)
    val exporting: StateFlow<Boolean> = _exporting.asStateFlow()

    private val inputs = combine(tab, sort, filter, query) { t, s, f, q -> Inputs(t, s, f, q) }

    val state: StateFlow<JobsUiState> = combine(
        container.repository.observeJobs(),
        container.repository.observeLastSuccessfulScan(),
        inputs
    ) { allJobs, lastScan, input ->
        val lastScanId = lastScan?.scanId
        JobsUiState(
            tab = input.tab,
            sort = input.sort,
            filter = input.filter,
            query = input.query,
            jobs = JobQuery.apply(allJobs, input.tab, lastScanId, input.filter, input.sort, input.query),
            options = JobQuery.optionsOf(allJobs.filter { if (favorites) it.favorite != null else it.job.active }),
            counts = JobTab.entries.associateWith { t ->
                allJobs.count { JobQuery.inTab(it, t, lastScanId) }
            },
            lastScanFinishedAt = lastScan?.finishedAt,
            loaded = true
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), JobsUiState(tab = homeTab, sort = defaultSort))

    private data class Inputs(val tab: JobTab, val sort: JobSort, val filter: JobFilter, val query: String)

    fun selectTab(value: JobTab) { tab.value = value; saved[KEY_TAB] = value.name }
    fun selectSort(value: JobSort) {
        sort.value = value
        saved[KEY_SORT] = value.name
        container.settings.saveListSort(favorites, value.name)
    }

    fun updateFilter(value: JobFilter) {
        filter.value = value
        val encoded = encodeFilter(value)
        saved[KEY_FILTER] = encoded
        container.settings.saveListFilter(favorites, encoded)
    }
    fun clearFilter() = updateFilter(JobFilter())
    fun updateQuery(value: String) { query.value = value; saved[KEY_QUERY] = value }

    fun addFavorite(identityKey: String, addedAt: Long = System.currentTimeMillis()) {
        viewModelScope.launch {
            container.repository.addFavorite(identityKey, addedAt)
            DebugLog.i("UI", "Favourite added: $identityKey")
        }
    }

    fun removeFavorite(identityKey: String) {
        viewModelScope.launch {
            container.repository.removeFavorite(identityKey)
            DebugLog.i("UI", "Favourite removed: $identityKey")
        }
    }

    /** Part of "reset inputs": tab, sort, filters, search and scroll positions back to the start. */
    fun resetInputs() {
        tab.value = homeTab
        sort.value = defaultSort
        filter.value = JobFilter()
        query.value = ""
        saved.keys().filter { it.startsWith("jobs_") }.forEach { saved.remove<Any>(it) }
    }

    fun scrollPositionOf(tab: JobTab): ScrollPosition = ScrollPosition(
        index = saved.get<Int>("$KEY_SCROLL_INDEX${tab.name}") ?: 0,
        offset = saved.get<Int>("$KEY_SCROLL_OFFSET${tab.name}") ?: 0
    )

    fun saveScrollPosition(tab: JobTab, position: ScrollPosition) {
        saved["$KEY_SCROLL_INDEX${tab.name}"] = position.index
        saved["$KEY_SCROLL_OFFSET${tab.name}"] = position.offset
    }

    fun dismissExportFeedback() { _exportFeedback.value = null }

    fun exportTxt(detailed: Boolean) = export(detailed, pdf = false)
    fun exportPdf(detailed: Boolean) = export(detailed, pdf = true)

    private fun export(detailed: Boolean, pdf: Boolean) {
        if (_exporting.value) return
        viewModelScope.launch {
            _exporting.value = true
            try {
                val snapshot = state.value
                val timestamp = System.currentTimeMillis()
                val texts = container.texts
                val tabLabel = texts.get(snapshot.tab.labelRes)
                val document = ExportContent.build(
                    title = texts.get(if (detailed) R.string.export_title_full else R.string.export_title_compact, tabLabel),
                    scanTimestamp = snapshot.lastScanFinishedAt,
                    jobs = snapshot.jobs,
                    detailed = detailed,
                    texts = texts
                )
                val kind = kindOf(snapshot.tab)
                val result = if (pdf) {
                    container.exportManager.writePdf(
                        ExportManager.fileName(kind, timestamp, "pdf"),
                        PdfExporter.render(document)
                    )
                } else {
                    container.exportManager.writeText(
                        ExportManager.fileName(kind, timestamp, "txt"),
                        TxtExporter.render(document)
                    )
                }
                _exportFeedback.value = when (result) {
                    is ExportResult.Success -> ExportFeedback(
                        container.texts.get(R.string.export_saved, result.displayName, result.location),
                        result.uri,
                        if (pdf) "application/pdf" else "text/plain"
                    )
                    is ExportResult.Failure -> ExportFeedback(result.message, null, "text/plain")
                }
            } finally {
                _exporting.value = false
            }
        }
    }

    /** File names stay ASCII: German names in German, English names in every other language. */
    private fun kindOf(tab: JobTab): String = ExportManager.fileKind(tab.name, container.texts.language())

    fun shareIntentFor(feedback: ExportFeedback) =
        feedback.uri?.let { container.exportManager.shareIntent(it, feedback.mime, "GovJobs export") }

    fun openIntentFor(feedback: ExportFeedback) =
        feedback.uri?.let { container.exportManager.openIntent(it, feedback.mime) }

    internal companion object {
        const val KEY_TAB = "jobs_tab"
        const val KEY_SORT = "jobs_sort"
        const val KEY_QUERY = "jobs_query"
        const val KEY_FILTER = "jobs_filter"
        const val KEY_SCROLL_INDEX = "jobs_scroll_index_"
        const val KEY_SCROLL_OFFSET = "jobs_scroll_offset_"
        const val SEP = "\u0001"

        /** Flattens the filter into "field<SEP>value" strings that a Bundle can hold. */
        fun encodeFilter(f: JobFilter): ArrayList<String> {
            val out = ArrayList<String>()
            fun add(field: String, values: Collection<String>) = values.forEach { out += field + SEP + it }
            add("g", f.careerGroups); add("s", f.studyLevels); add("m", f.ministries)
            add("a", f.administrations); add("c", f.categories); add("st", f.statuses)
            add("t", f.contractTypes); add("n", f.nationalities); add("r", f.regions)
            add("w", f.workloadKinds.map { it.name })
            add("f", f.fieldsOfStudy)
            return out
        }

        fun decodeFilter(list: List<String>?): JobFilter {
            if (list.isNullOrEmpty()) return JobFilter()
            val byField = list.mapNotNull { entry ->
                val i = entry.indexOf(SEP)
                if (i <= 0) null else entry.substring(0, i) to entry.substring(i + SEP.length)
            }.groupBy({ it.first }, { it.second })
            fun set(field: String) = byField[field].orEmpty().toSet()
            return JobFilter(
                careerGroups = set("g"), studyLevels = set("s"), ministries = set("m"),
                administrations = set("a"), categories = set("c"), statuses = set("st"),
                contractTypes = set("t"), nationalities = set("n"), regions = set("r"),
                workloadKinds = set("w").mapNotNull { runCatching { WorkloadKind.valueOf(it) }.getOrNull() }.toSet(),
                fieldsOfStudy = set("f")
            )
        }
    }
}
