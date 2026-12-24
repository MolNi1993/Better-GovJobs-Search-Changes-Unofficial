package lu.govjobs.monitor.data.repo

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AppSettings(
    /** Start a scan automatically when the app is opened and today has no successful scan yet. Off by default. */
    val autoScanOnOpen: Boolean = false,
    /** Show the whole first import as "new". On by default. */
    val markAllNewOnFirstImport: Boolean = true,
    /** Load every detail page already during the first import (needed e.g. for the field-of-study filter). On by default. */
    val fetchDetailsOnBaseline: Boolean = true,
    val dailyBackgroundScan: Boolean = false,
    /** Polite pause between two result pages, in milliseconds. */
    val politeDelayMs: Int = 700,
    /** Persisted SAF tree uri of the user's export folder. */
    val outputTreeUri: String? = null
)

/** Plain SharedPreferences backed settings; no account, no cloud, nothing leaves the device. */
class SettingsRepository(context: Context) {

    private val prefs = context.getSharedPreferences("govjobs_settings", Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(read())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    val current: AppSettings get() = _settings.value

    private fun read(): AppSettings = AppSettings(
        autoScanOnOpen = prefs.getBoolean(KEY_AUTO_SCAN, false),
        markAllNewOnFirstImport = prefs.getBoolean(KEY_MARK_ALL_NEW, true),
        fetchDetailsOnBaseline = prefs.getBoolean(KEY_DETAILS_BASELINE, true),
        dailyBackgroundScan = prefs.getBoolean(KEY_DAILY_SCAN, false),
        politeDelayMs = prefs.getInt(KEY_POLITE_DELAY, 700),
        outputTreeUri = prefs.getString(KEY_OUTPUT_TREE, null)
    )

    fun update(transform: (AppSettings) -> AppSettings) {
        val next = transform(_settings.value)
        prefs.edit()
            .putBoolean(KEY_AUTO_SCAN, next.autoScanOnOpen)
            .putBoolean(KEY_MARK_ALL_NEW, next.markAllNewOnFirstImport)
            .putBoolean(KEY_DETAILS_BASELINE, next.fetchDetailsOnBaseline)
            .putBoolean(KEY_DAILY_SCAN, next.dailyBackgroundScan)
            .putInt(KEY_POLITE_DELAY, next.politeDelayMs)
            .putString(KEY_OUTPUT_TREE, next.outputTreeUri)
            .apply()
        _settings.value = next
    }

    /** Part of "reset inputs": every setting back to its installation default, stored list state cleared. */
    fun resetToDefaults() {
        prefs.edit()
            .remove(KEY_LIST_FILTER)
            .remove(KEY_LIST_SORT)
            .remove(KEY_FAVORITES_FILTER)
            .remove(KEY_FAVORITES_SORT)
            .apply()
        update { AppSettings() }
    }

    /**
     * Last filter selection, flattened to "field<SEP>value" strings. Kept until the user changes it.
     * The favourites have their own filter and sort order, so a filter set in the job list never
     * hides a favourite.
     */
    fun loadListFilter(favorites: Boolean): List<String> =
        prefs.getStringSet(filterKey(favorites), null)?.toList().orEmpty()

    fun saveListFilter(favorites: Boolean, entries: Collection<String>) {
        prefs.edit().putStringSet(filterKey(favorites), HashSet(entries)).apply()
    }

    fun loadListSort(favorites: Boolean): String? = prefs.getString(sortKey(favorites), null)

    fun saveListSort(favorites: Boolean, name: String) {
        prefs.edit().putString(sortKey(favorites), name).apply()
    }

    private fun filterKey(favorites: Boolean) = if (favorites) KEY_FAVORITES_FILTER else KEY_LIST_FILTER
    private fun sortKey(favorites: Boolean) = if (favorites) KEY_FAVORITES_SORT else KEY_LIST_SORT

    private companion object {
        const val KEY_LIST_FILTER = "list_filter"
        const val KEY_LIST_SORT = "list_sort"
        const val KEY_FAVORITES_FILTER = "favorites_filter"
        const val KEY_FAVORITES_SORT = "favorites_sort"
        const val KEY_AUTO_SCAN = "auto_scan_on_open"
        const val KEY_MARK_ALL_NEW = "mark_all_new_first_import"
        const val KEY_DETAILS_BASELINE = "details_on_baseline"
        const val KEY_DAILY_SCAN = "daily_background_scan"
        const val KEY_POLITE_DELAY = "polite_delay_ms"
        const val KEY_OUTPUT_TREE = "output_tree_uri"
    }
}
