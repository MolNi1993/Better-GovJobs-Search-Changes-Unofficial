package lu.govjobs.monitor.data.parser

/**
 * Derives a normalised career / salary group ("A1", "B1", "H3", ...) from the raw GovJobs value.
 *
 * GovJobs labels the same concept in three different ways ("Groupe de traitement",
 * "Groupe d'indemnité", "Groupe de salaire"). The raw value is always kept untouched; this is an
 * additional field so that the user can filter and sort independently of the wording.
 */
object CareerGroupNormalizer {

    private val GROUP = Regex("\\b([A-HS])\\s?([0-9]{1,2})\\b")

    /** Returns e.g. "A1", or "B1/B2" when the raw value mentions several groups. Never destructive. */
    fun normalize(raw: String?): String? {
        val cleaned = TextNorm.clean(raw) ?: return null
        val found = GROUP.findAll(cleaned.uppercase())
            .map { it.groupValues[1] + it.groupValues[2] }
            .distinct()
            .toList()
        return if (found.isEmpty()) null else found.joinToString("/")
    }

    /** The buckets offered as quick filters. Anything else falls into [OTHER]. */
    const val OTHER = "Sonstige"
    val QUICK_FILTERS = listOf("A1", "A2", "B1", "C1")

    fun bucketOf(normalized: String?): String {
        if (normalized == null) return OTHER
        val first = normalized.split('/').firstOrNull() ?: return OTHER
        return if (first in QUICK_FILTERS) first else OTHER
    }
}
