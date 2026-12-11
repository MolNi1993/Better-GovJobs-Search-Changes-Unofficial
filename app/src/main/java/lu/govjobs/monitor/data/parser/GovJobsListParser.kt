package lu.govjobs.monitor.data.parser

import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.select.Elements

/**
 * Parses one GovJobs result page.
 *
 * Field values are located by *label*, never by position, so GovJobs can reorder or omit fields
 * without breaking the parser. Every selector used here comes from [GovJobsSelectors].
 */
class GovJobsListParser {

    fun parse(doc: Document): ListPageResult {
        val warnings = mutableListOf<String>()
        val pageUrl = doc.baseUri().ifEmpty { GovJobsSelectors.START_URL }

        val articles = selectWithFallback(
            doc, GovJobsSelectors.JOB_ARTICLE, GovJobsSelectors.JOB_ARTICLE_FALLBACKS,
            "Offer container", warnings
        )

        val totalResults = parseTotalResults(doc, warnings)
        val nextPageUrl = findNextPage(doc, pageUrl, warnings)

        val jobs = ArrayList<ParsedJob>(articles.size)
        articles.forEachIndexed { index, article ->
            try {
                val job = parseArticle(article, pageUrl)
                if (job == null) {
                    warnings += "Offer #${index + 1} without title/link skipped."
                } else {
                    jobs += job
                    job.warnings.forEach { warnings += "Stelle \"${job.title.take(60)}\": $it" }
                }
            } catch (e: Exception) {
                warnings += "Parsing error at offer #${index + 1}: ${e.javaClass.simpleName}: ${e.message}"
            }
        }

        val structureProblem = detectStructureProblem(doc, jobs.size, totalResults)

        return ListPageResult(
            pageUrl = pageUrl,
            jobs = jobs,
            nextPageUrl = nextPageUrl,
            totalResults = totalResults,
            warnings = warnings,
            structureProblem = structureProblem
        )
    }

    // ------------------------------------------------------------------ article

    private fun parseArticle(article: Element, pageUrl: String): ParsedJob? {
        val warnings = mutableListOf<String>()

        val link = article.selectFirst(GovJobsSelectors.TITLE_LINK)
            ?: GovJobsSelectors.TITLE_LINK_FALLBACKS.firstNotNullOfOrNull { sel ->
                article.selectFirst(sel)?.also { warnings += "Title read via fallback selector \"$sel\"." }
            }
            ?: return null

        val title = TextNorm.clean(link.text()) ?: return null
        val canonicalUrl = UrlNormalizer.canonicalize(link.attr("href"), pageUrl) ?: return null

        val values = LinkedHashMap<JobFieldId, String>()
        val remunerationLabels = LinkedHashMap<String, String>()
        val extras = LinkedHashMap<String, String>()

        // footer.article-metas li -> "Label: Value"
        val metaItems = selectWithFallbackOn(
            article, GovJobsSelectors.META_ITEMS, GovJobsSelectors.META_ITEM_FALLBACKS
        )
        metaItems.forEach { li ->
            val pair = TextNorm.splitLabelValue(li.text())
            if (pair == null) {
                TextNorm.clean(li.text())?.let { extras.putIfAbsent("Meta", it) }
                return@forEach
            }
            assign(pair.first, pair.second, values, remunerationLabels, extras)
        }

        // ul.article-custom > li -> <span>Label</span><b>Value</b>
        val customItems = selectWithFallbackOn(
            article, GovJobsSelectors.CUSTOM_ITEMS, GovJobsSelectors.CUSTOM_ITEM_FALLBACKS
        )
        customItems.forEach { li ->
            val label = TextNorm.cleanLabel(li.selectFirst(GovJobsSelectors.CUSTOM_LABEL)?.text())
            val valueEl = li.selectFirst(GovJobsSelectors.CUSTOM_VALUE)
                ?: GovJobsSelectors.CUSTOM_VALUE_FALLBACKS.firstNotNullOfOrNull { li.selectFirst(it) }
            val value = TextNorm.clean(valueEl?.text())
            when {
                label != null && value != null -> assign(label, value, values, remunerationLabels, extras)
                label == null && value == null -> {
                    val pair = TextNorm.splitLabelValue(li.text())
                    if (pair != null) {
                        assign(pair.first, pair.second, values, remunerationLabels, extras)
                    } else {
                        warnings += "Extra field without label/value skipped."
                    }
                }
                label != null -> warnings += "Zusatzfeld \"$label\" ohne Wert."
                else -> {
                    val pair = TextNorm.splitLabelValue(li.text())
                    if (pair != null) assign(pair.first, pair.second, values, remunerationLabels, extras)
                    else warnings += "Extra field without label."
                }
            }
        }

        val references = ReferenceExtractor.extract(title, values[JobFieldId.REFERENCE])
        val identityKey = ReferenceExtractor.identityKey(references, canonicalUrl) ?: return null
        if (references.isEmpty()) {
            warnings += "No reference number found in the title – identity from the canonical URL."
        }

        val remunerationType = remunerationLabels.keys.firstOrNull()
        val remunerationRaw = remunerationType?.let { remunerationLabels[it] }
        remunerationLabels.entries.drop(1).forEach { extras.putIfAbsent(it.key, it.value) }

        val job = ParsedJob(
            identityKey = identityKey,
            references = references,
            title = title,
            canonicalUrl = canonicalUrl,
            studyLevel = values[JobFieldId.STUDY_LEVEL],
            jobCategory = values[JobFieldId.JOB_CATEGORY],
            status = values[JobFieldId.STATUS],
            workload = values[JobFieldId.WORKLOAD],
            ministry = values[JobFieldId.MINISTRY],
            administration = values[JobFieldId.ADMINISTRATION],
            municipality = values[JobFieldId.MUNICIPALITY],
            region = values[JobFieldId.REGION],
            applicationDeadline = values[JobFieldId.DEADLINE],
            remunerationType = remunerationType,
            remunerationRaw = remunerationRaw,
            normalizedCareerGroup = CareerGroupNormalizer.normalize(remunerationRaw),
            nationality = values[JobFieldId.NATIONALITY],
            vacancies = values[JobFieldId.VACANCIES],
            contractType = values[JobFieldId.CONTRACT_TYPE],
            place = values[JobFieldId.PLACE],
            urlDateHint = UrlNormalizer.dateHint(canonicalUrl),
            extraFields = extras,
            warnings = warnings
        )
        return job.copy(contentHash = hashOf(job))
    }

    private fun assign(
        label: String,
        value: String,
        values: MutableMap<JobFieldId, String>,
        remunerationLabels: MutableMap<String, String>,
        extras: MutableMap<String, String>
    ) {
        val field = GovJobsFields.fieldFor(label)
        if (field == null) {
            extras.merge(label, value) { old, new -> if (old.contains(new)) old else "$old; $new" }
            return
        }
        if (field == JobFieldId.REMUNERATION) {
            remunerationLabels.putIfAbsent(label, value)
            return
        }
        val existing = values[field]
        if (existing == null) {
            values[field] = value
        } else if (existing != value && !existing.contains(value)) {
            values[field] = "$existing; $value"
        }
    }

    /** Content hash over everything that identifies the *state* of an offer on the result list. */
    private fun hashOf(job: ParsedJob): String = ContentHasher.hashOf(
        buildMap {
            put("title", job.title)
            put("url", job.canonicalUrl)
            put("references", job.references.joinToString(","))
            put("studyLevel", job.studyLevel)
            put("jobCategory", job.jobCategory)
            put("status", job.status)
            put("workload", job.workload)
            put("ministry", job.ministry)
            put("administration", job.administration)
            put("municipality", job.municipality)
            put("region", job.region)
            put("deadline", job.applicationDeadline)
            put("remunerationType", job.remunerationType)
            put("remunerationRaw", job.remunerationRaw)
            put("nationality", job.nationality)
            put("vacancies", job.vacancies)
            put("contractType", job.contractType)
            put("place", job.place)
            job.extraFields.forEach { (k, v) -> put("extra:$k", v) }
        }
    )

    // --------------------------------------------------------------- page level

    private fun parseTotalResults(doc: Document, warnings: MutableList<String>): Int? {
        var el = doc.selectFirst(GovJobsSelectors.RESULT_COUNT)
        if (el == null) {
            el = GovJobsSelectors.RESULT_COUNT_FALLBACKS.firstNotNullOfOrNull { sel ->
                doc.selectFirst(sel)?.also { warnings += "Result count read via fallback selector \"$sel\"." }
            }
        }
        val text = TextNorm.clean(el?.text()) ?: run {
            warnings += "The total number of results could not be read."
            return null
        }
        val digits = Regex("[0-9][0-9.\\u00A0 ']*").find(text)?.value
            ?.replace(Regex("[^0-9]"), "")
        return digits?.toIntOrNull()
    }

    /**
     * Never relies on hard-coded page numbers: it follows the explicit "next page" link and, only if
     * that is missing, derives the next offset from the pagination links present in the document.
     */
    private fun findNextPage(doc: Document, pageUrl: String, warnings: MutableList<String>): String? {
        doc.selectFirst(GovJobsSelectors.PAGINATION_NEXT)?.let { a ->
            UrlNormalizer.resolve(a.attr("href"), pageUrl)?.let { return it }
        }
        for (sel in GovJobsSelectors.PAGINATION_NEXT_FALLBACKS) {
            val a = doc.selectFirst(sel) ?: continue
            val url = UrlNormalizer.resolve(a.attr("href"), pageUrl) ?: continue
            warnings += "Next page found via fallback selector \"$sel\"."
            return url
        }
        // Last resort: smallest pagination offset that is larger than the current one.
        val current = UrlNormalizer.offsetOf(pageUrl)
        val candidate = doc.select(GovJobsSelectors.PAGINATION_LINKS)
            .mapNotNull { UrlNormalizer.resolve(it.attr("href"), pageUrl) }
            .filter { UrlNormalizer.offsetOf(it) > current }
            .minByOrNull { UrlNormalizer.offsetOf(it) }
        if (candidate != null) warnings += "Next page derived from the pagination offset."
        return candidate
    }

    /**
     * Distinguishes "no results" from "our selectors stopped matching". Only the latter must abort a
     * scan, because otherwise every known offer would be reported as removed.
     */
    private fun detectStructureProblem(doc: Document, parsedJobs: Int, totalResults: Int?): String? {
        if (parsedJobs > 0) return null
        if (totalResults != null && totalResults > 0) {
            return "The page reports $totalResults results, but not a single offer could be read. " +
                "GovJobs has probably changed its HTML structure " +
                "(selector \"${GovJobsSelectors.JOB_ARTICLE}\")."
        }
        if (doc.selectFirst(GovJobsSelectors.TITLE_LINK) != null) {
            return "Offer titles were found, but no offer container " +
                "(\"${GovJobsSelectors.JOB_ARTICLE}\"). Probably a parser/structure error."
        }
        if (doc.selectFirst(GovJobsSelectors.PAGINATION_CONTAINER) != null) {
            return "The page has a pagination but no readable offers. " +
                "Probably a parser/structure error."
        }
        return null
    }

    private fun selectWithFallback(
        doc: Document,
        primary: String,
        fallbacks: List<String>,
        what: String,
        warnings: MutableList<String>
    ): Elements {
        val direct = doc.select(primary)
        if (direct.isNotEmpty()) return direct
        for (sel in fallbacks) {
            val alt = doc.select(sel)
            if (alt.isNotEmpty()) {
                warnings += "$what read via fallback selector \"$sel\" (primary: \"$primary\")."
                return alt
            }
        }
        return direct
    }

    private fun selectWithFallbackOn(root: Element, primary: String, fallbacks: List<String>): Elements {
        val direct = root.select(primary)
        if (direct.isNotEmpty()) return direct
        for (sel in fallbacks) {
            val alt = root.select(sel)
            if (alt.isNotEmpty()) return alt
        }
        return direct
    }
}
