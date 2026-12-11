package lu.govjobs.monitor.domain

import java.util.Locale
import kotlin.math.ceil
import kotlin.math.max

/** Percent, remaining time and duration formatting for the progress bar. Pure and unit-tested. */
object ProgressMath {

    /** Below this share of work done, an estimate of the remaining time would be pure guesswork. */
    const val MIN_FRACTION_FOR_ESTIMATE = 0.02f
    const val MIN_ELAPSED_FOR_ESTIMATE_MS = 2_000L

    fun percent(fraction: Float): Int = (fraction.coerceIn(0f, 1f) * 100f).toInt()

    /** Linear extrapolation from the time spent so far; null while there is too little to go on. */
    fun remainingMs(fraction: Float, elapsedMs: Long): Long? {
        if (fraction < MIN_FRACTION_FOR_ESTIMATE || elapsedMs < MIN_ELAPSED_FOR_ESTIMATE_MS) return null
        if (fraction >= 1f) return 0L
        return ceil(elapsedMs * (1.0 - fraction) / fraction).toLong()
    }

    /** "0:07", "12:34" or "1:02:03". */
    fun formatDuration(ms: Long): String {
        val totalSeconds = max(0L, ms) / 1000
        val h = totalSeconds / 3600
        val m = (totalSeconds % 3600) / 60
        val s = totalSeconds % 60
        return if (h > 0) String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s)
        else String.format(Locale.ROOT, "%d:%02d", m, s)
    }
}

/**
 * Overall progress of a scan in work units: every result page and every detail page counts as one
 * unit (both cost one request plus the polite pause), saving counts as one more.
 *
 * The number of pages is estimated from the result count of the first page, the number of detail
 * pages from what is known before the scan; both are replaced by the real numbers once known. The
 * reported fraction never goes backwards.
 */
class ProgressTracker {
    /** Estimated or actual number of result pages; null until the first page told the total. */
    var pagesTotal: Int? = null
    /** Estimated, later actual number of detail pages. */
    var detailsTotal: Int = 0

    private var last = 0f

    fun fraction(pagesDone: Int, detailsDone: Int = 0, finishing: Boolean = false): Float {
        val pages = pagesTotal ?: return last
        val total = max(pages, pagesDone) + max(detailsTotal, detailsDone) + FINAL_UNITS
        val done = pagesDone + detailsDone + if (finishing) FINAL_UNITS else 0
        val value = (done.toFloat() / total).coerceIn(0f, MAX_BEFORE_DONE)
        if (value > last) last = value
        return last
    }

    companion object {
        const val FINAL_UNITS = 1
        const val MAX_BEFORE_DONE = 0.99f
        const val PAGE_SIZE = 20

        fun estimatedPages(totalResults: Int): Int = max(1, (totalResults + PAGE_SIZE - 1) / PAGE_SIZE)
    }
}
