package lu.govjobs.monitor.data.parser

/**
 * Extracts GovJobs reference numbers ("G26000257", "E26000185", "X26000212") from an offer title.
 *
 * A single offer can carry several references. All of them together form the stable identity key,
 * so that a retitled offer is still recognised as the same offer.
 */
object ReferenceExtractor {

    private val REFERENCE = Regex("\\b([A-Z]{1,2}[0-9]{6,10})\\b")

    fun extract(vararg texts: String?): List<String> {
        val found = LinkedHashSet<String>()
        for (t in texts) {
            val cleaned = TextNorm.clean(t) ?: continue
            REFERENCE.findAll(cleaned.uppercase()).forEach { found.add(it.groupValues[1]) }
        }
        return found.sorted()
    }

    /**
     * Stable identity key. References win over the URL because GovJobs occasionally republishes an
     * offer under a new URL while keeping the reference.
     */
    fun identityKey(references: List<String>, canonicalUrl: String?): String? {
        if (references.isNotEmpty()) return "ref:" + references.sorted().joinToString("+")
        val url = TextNorm.clean(canonicalUrl) ?: return null
        return "url:$url"
    }
}
