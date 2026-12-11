package lu.govjobs.monitor.data.parser

/**
 * Every GovJobs specific CSS selector lives here and nowhere else.
 *
 * The network, database and UI layers never reference a selector. If GovJobs changes its markup,
 * this file (plus [GovJobsFields]) is the only place that needs an update.
 *
 * Each entry has a primary selector plus looser fallbacks. A fallback hit is reported as a parser
 * warning so that silent drift becomes visible in the scan log.
 */
object GovJobsSelectors {

    const val START_URL = "https://govjobs.public.lu/fr/rechercher-parmi-offres-emploi.html?s=date"
    const val SITE_ORIGIN = "https://govjobs.public.lu"

    // ---- result list -------------------------------------------------------
    const val JOB_ARTICLE = "article.search-result--job"
    val JOB_ARTICLE_FALLBACKS = listOf(
        "article.search-result",
        "article.article:has(h2.article-title)",
        "li.search-result"
    )

    const val TITLE_LINK = "h2.article-title a"
    val TITLE_LINK_FALLBACKS = listOf("h2 a[href]", "h3 a[href]", "a.article-title", "a[href]")

    const val META_ITEMS = "footer.article-metas li"
    val META_ITEM_FALLBACKS = listOf(".article-metas li", "footer li")

    const val CUSTOM_ITEMS = "ul.article-custom > li"
    val CUSTOM_ITEM_FALLBACKS = listOf(".article-custom > li", "ul.nude > li")
    const val CUSTOM_LABEL = "span"
    const val CUSTOM_VALUE = "b"
    val CUSTOM_VALUE_FALLBACKS = listOf("strong", "b, strong")

    // ---- pagination --------------------------------------------------------
    const val PAGINATION_NEXT = "li.pagination-next a[href]"
    val PAGINATION_NEXT_FALLBACKS = listOf(
        "a[rel=next]",
        ".pagination a[title*=suivante]",
        ".pagination-next a[href]"
    )
    const val PAGINATION_CONTAINER = ".pagination"
    const val PAGINATION_LINKS = ".pagination a[href]"

    /** Offset query parameter used by GovJobs ("&b=20", "&b=40", ...). */
    const val OFFSET_PARAM = "b"

    // ---- result counter ----------------------------------------------------
    const val RESULT_COUNT = "span.search-meta-count"
    val RESULT_COUNT_FALLBACKS = listOf(".search-meta-count", ".search-meta", ".results-count")

    // ---- detail page -------------------------------------------------------
    const val DETAIL_ROOT = "main.page-main article"
    val DETAIL_ROOT_FALLBACKS = listOf("main article", "article", "main", "body")
    const val DETAIL_CONTENT = ".page-content"
    const val DETAIL_SECTION_HEADING = "h2"
    /** Sub-headings inside a section are plain bold paragraphs on GovJobs. */
    const val DETAIL_SUBHEADING = "p > strong, p > b, h3, h4"
    const val DETAIL_BOX = "section.box"
    const val DETAIL_BOX_TITLE = ".box-title, h2, h3"
    const val MAILTO = "a[href^=mailto:]"
    const val TEL = "a[href^=tel:]"
}
