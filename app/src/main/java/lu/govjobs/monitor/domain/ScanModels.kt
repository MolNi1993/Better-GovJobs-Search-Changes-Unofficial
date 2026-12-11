package lu.govjobs.monitor.domain

/** How an offer changed relative to the previous *successful* snapshot. */
enum class ChangeState {
    /** Never seen by this app before. */
    NEW,

    /** Present in the previous snapshot, but its content hash differs. */
    CHANGED,

    /** Known from an earlier scan, absent from the previous snapshot, present again now. */
    REAPPEARED,

    /** Was in the previous snapshot, is gone now. */
    REMOVED,

    /** Present in both snapshots with an identical content hash. */
    UNCHANGED,

    /** Recorded by the very first scan, which only establishes the baseline. */
    BASELINE;

    companion object {
        fun fromName(name: String?): ChangeState =
            entries.firstOrNull { it.name == name } ?: UNCHANGED
    }
}

enum class ScanStatus { RUNNING, SUCCESS, INCOMPLETE, FAILED }

enum class ScanTrigger { MANUAL, AUTO_ON_OPEN, BACKGROUND }

/**
 * Live progress of a running scan, rendered by the progress view and the notification.
 * [fraction] is the overall progress (0..1, never decreasing); [startedAt] drives the elapsed time
 * and the estimated remaining time.
 */
data class ScanProgress(
    val headline: String,
    val detail: String? = null,
    val pagesLoaded: Int = 0,
    val jobsFound: Int = 0,
    val detailsDone: Int = 0,
    val detailsTotal: Int = 0,
    val fraction: Float = 0f,
    val startedAt: Long = System.currentTimeMillis()
)

/** Why a running scan was stopped from outside. */
enum class CancelReason { USER, TIME_LIMIT, APP_EXIT }

/** Outcome of a finished scan. */
data class ScanSummary(
    val scanId: Long,
    val status: ScanStatus,
    val trigger: ScanTrigger,
    val startedAt: Long,
    val finishedAt: Long,
    val pagesLoaded: Int,
    val jobsParsed: Int,
    val totalReported: Int?,
    val newCount: Int,
    val changedCount: Int,
    val reappearedCount: Int,
    val removedCount: Int,
    val unchangedCount: Int,
    val detailsFetched: Int,
    val isBaseline: Boolean,
    val errorMessage: String?,
    val warnings: List<String>,
    val cancelled: Boolean = false
) {
    val isSuccess: Boolean get() = status == ScanStatus.SUCCESS
}

/** What the UI shows about scanning, shared by every screen. */
sealed interface ScanUiState {
    data object Idle : ScanUiState
    data class Running(val progress: ScanProgress) : ScanUiState
    data class Finished(val summary: ScanSummary) : ScanUiState
}
