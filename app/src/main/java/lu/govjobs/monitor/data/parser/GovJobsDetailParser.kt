package lu.govjobs.monitor.data.parser

import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

/**
 * Parses a GovJobs detail page.
 *
 * GovJobs marks its main sections with <h2> and its sub-sections ("Compétences techniques",
 * "Compétences comportementales", "Atouts") with a bold paragraph rather than a real heading, so
 * both are treated as section boundaries. Every section is optional; a missing one is simply null.
 */
class GovJobsDetailParser {

    fun parse(doc: Document): ParsedJobDetail {
        val warnings = mutableListOf<String>()

        var root = doc.selectFirst(GovJobsSelectors.DETAIL_ROOT)
        if (root == null) {
            root = GovJobsSelectors.DETAIL_ROOT_FALLBACKS.firstNotNullOfOrNull { sel ->
                doc.selectFirst(sel)?.also { warnings += "Detail page read via fallback selector \"$sel\"." }
            }
        }
        if (root == null) {
            return ParsedJobDetail(warnings = warnings + "Detail page had no readable content area.")
        }

        val sections = LinkedHashMap<DetailSectionId, StringBuilder>()
        val extras = LinkedHashMap<String, String>()

        val headings = root.select(GovJobsSelectors.DETAIL_SECTION_HEADING)
            .filter { !isInsideBox(it) }

        if (headings.isEmpty()) warnings += "No section headings (h2) found on the detail page."

        for (heading in headings) {
            val sectionId = GovJobsFields.sectionFor(heading.text())
            val headingLabel = TextNorm.clean(heading.text())
            var target = sectionId
            val unknownBuffer = StringBuilder()

            var node: Element? = heading.nextElementSibling()
            while (node != null && !isSectionHeading(node)) {
                val sub = pseudoHeading(node)
                if (sub != null) {
                    val subId = GovJobsFields.sectionFor(sub)
                    if (subId != null) {
                        target = subId
                        node = node.nextElementSibling()
                        continue
                    }
                    // Unknown bold sub-heading ("Expérience", "Aménagements raisonnables", …): it ends the
                    // previous sub-section, so its text must not leak into e.g. "Niveau d'études".
                    // Its content goes back to the enclosing h2 section, heading included as a line.
                    target = sectionId
                }
                val rendered = render(node)
                if (rendered != null) {
                    if (target != null) {
                        sections.getOrPut(target) { StringBuilder() }.appendLine(rendered)
                    } else {
                        unknownBuffer.appendLine(rendered)
                    }
                }
                node = node.nextElementSibling()
            }

            if (sectionId == null && headingLabel != null) {
                val body = unknownBuffer.toString().trim()
                if (body.isNotEmpty()) extras.putIfAbsent(headingLabel, body)
            }
        }

        // Structured fields repeated on the detail page (Lieu, Groupe de traitement, ...).
        root.select(GovJobsSelectors.CUSTOM_ITEMS).forEach { li ->
            val label = TextNorm.cleanLabel(li.selectFirst(GovJobsSelectors.CUSTOM_LABEL)?.text())
            val value = TextNorm.clean(li.selectFirst(GovJobsSelectors.CUSTOM_VALUE)?.text())
            if (label != null && value != null) extras.putIfAbsent(label, value)
        }

        val contact = parseContact(root, warnings)

        fun text(id: DetailSectionId): String? = TextNorm.clean(sections[id]?.toString())

        return ParsedJobDetail(
            informationsGenerales = text(DetailSectionId.INFORMATIONS_GENERALES),
            quiRecrute = text(DetailSectionId.QUI_RECRUTE),
            missions = text(DetailSectionId.MISSIONS),
            profil = text(DetailSectionId.PROFIL),
            competencesTechniques = text(DetailSectionId.COMPETENCES_TECHNIQUES),
            competencesComportementales = text(DetailSectionId.COMPETENCES_COMPORTEMENTALES),
            atouts = text(DetailSectionId.ATOUTS),
            conditionsAdmission = text(DetailSectionId.CONDITIONS_ADMISSION),
            niveauEtudes = text(DetailSectionId.NIVEAU_ETUDES),
            langues = text(DetailSectionId.LANGUES),
            nationalite = text(DetailSectionId.NATIONALITE),
            documentsAFournir = text(DetailSectionId.DOCUMENTS_A_FOURNIR),
            contactName = contact.name,
            contactEmail = contact.email,
            contactPhone = contact.phone,
            extraFields = extras,
            warnings = warnings
        )
    }

    private data class Contact(val name: String?, val email: String?, val phone: String?)

    private fun parseContact(root: Element, warnings: MutableList<String>): Contact {
        val box = root.select(GovJobsSelectors.DETAIL_BOX).firstOrNull { box ->
            GovJobsFields.isContactBox(box.selectFirst(GovJobsSelectors.DETAIL_BOX_TITLE)?.text())
        }
        val scope = box ?: root

        val email = scope.selectFirst(GovJobsSelectors.MAILTO)
            ?.attr("href")?.removePrefix("mailto:")?.substringBefore('?')
            ?.let { TextNorm.clean(it) }
            ?: EMAIL_PATTERN.find(scope.text())?.value

        var phone = scope.selectFirst(GovJobsSelectors.TEL)
            ?.attr("href")?.removePrefix("tel:")
            ?.let { TextNorm.clean(it) }

        var name: String? = null
        if (box != null) {
            val titleEl = box.selectFirst(GovJobsSelectors.DETAIL_BOX_TITLE)
            val titleText = TextNorm.clean(titleEl?.text())
            val lines = box.text()
                .let { if (titleText != null) it.replaceFirst(titleText, "") else it }
                .split('\n', ' ')
                .flatMap { it.split(Regex("\\s{2,}")) }
                .mapNotNull { TextNorm.clean(it) }

            // The plain text of the box reads "<Name> E-mail: <mail> Tél.: <phone>".
            val blob = TextNorm.clean(lines.joinToString(" ")) ?: ""
            if (phone == null) phone = PHONE_LABEL_PATTERN.find(blob)?.groupValues?.get(1)?.let { TextNorm.clean(it) }
            var head = blob
            EMAIL_LABEL_PATTERN.find(head)?.let { head = head.substring(0, it.range.first) }
            PHONE_LABEL_PATTERN.find(head)?.let { head = head.substring(0, it.range.first) }
            if (email != null) head = head.replace(email, "")
            name = TextNorm.clean(head.trim().trim('-', '–', ':'))
            if (name != null && GovJobsFields.isContactBox(name)) name = null
        } else {
            warnings += "Contact box not found on the detail page."
        }

        return Contact(name, email, phone)
    }

    /** A bold paragraph that acts as a sub-heading, e.g. "<p><strong>Atouts</strong></p>". */
    private fun pseudoHeading(el: Element): String? {
        val name = el.normalName()
        if (name == "h3" || name == "h4") return TextNorm.clean(el.text())
        if (name != "p") return null
        val bold = el.selectFirst("strong, b") ?: return null
        val boldText = TextNorm.clean(bold.text()) ?: return null
        val whole = TextNorm.clean(el.text()) ?: return null
        // Only a paragraph that consists solely of the bold run is a heading.
        return if (boldText == whole && boldText.length <= 80) boldText else null
    }

    private fun isSectionHeading(el: Element): Boolean =
        el.normalName() == GovJobsSelectors.DETAIL_SECTION_HEADING && !isInsideBox(el)

    private fun isInsideBox(el: Element): Boolean {
        var p: Element? = el
        while (p != null) {
            if (p.normalName() == "section" && p.hasClass("box")) return true
            p = p.parent()
        }
        return false
    }

    /** Renders an element to plain text, keeping list structure as bullet lines. */
    private fun render(el: Element): String? {
        val name = el.normalName()
        if (name == "script" || name == "style" || name == "br" || name == "hr") return null
        if (isInsideBox(el)) return null
        if (name == "ul" || name == "ol") {
            val items = el.select("> li").mapNotNull { li ->
                TextNorm.clean(li.text())?.let { "• $it" }
            }
            return items.joinToString("\n").ifBlank { null }
        }
        if (name == "table") {
            val rows = el.select("tr").mapNotNull { tr ->
                val cells = tr.select("th, td").mapNotNull { TextNorm.clean(it.text()) }
                if (cells.isEmpty()) null else cells.joinToString(" | ")
            }
            return rows.joinToString("\n").ifBlank { null }
        }
        if (el.selectFirst("ul, ol, table") != null) {
            val parts = el.children().mapNotNull { render(it) }
            if (parts.isNotEmpty()) return parts.joinToString("\n").ifBlank { null }
        }
        return TextNorm.clean(el.text())
    }

    private companion object {
        val EMAIL_PATTERN = Regex("[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}")
        val EMAIL_LABEL_PATTERN = Regex("(?i)(e-?mail|courriel)\\s*:?")
        val PHONE_LABEL_PATTERN = Regex("(?i)(?:t[ée]l\\.?|t[ée]l[ée]phone|phone)\\s*:?\\s*([+0-9][0-9\\s./\\u2013\\-()]{4,})")
    }
}
