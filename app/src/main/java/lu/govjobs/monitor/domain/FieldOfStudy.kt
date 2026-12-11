package lu.govjobs.monitor.domain

import lu.govjobs.monitor.data.parser.TextNorm
import java.util.concurrent.ConcurrentHashMap

/**
 * Derives the required field of study ("Fachrichtung des Abschlussdiploms") from the
 * "Niveau d’études" / "Diplômes" text of a GovJobs detail page.
 *
 * The rules were built from all 310 offers online on 28.10.2026 (126 distinct texts, kept as a
 * test fixture). Almost every text follows the template
 *   "… sanctionnant l’accomplissement avec succès d’un master [FIELD] ou de son équivalent."
 * so the field is whatever subject the diploma sentence names. Without any subject the offer is
 * open to every field of that level ("Allgemeiner Master", "Allgemeiner Bachelor", …).
 *
 * The result is a list: one offer can accept several fields. Pure Kotlin, no Android, cached.
 */
object FieldOfStudy {

    const val GENERAL_MASTER = "Allgemeiner Master"
    const val GENERAL_BACHELOR = "Allgemeiner Bachelor"
    const val GENERAL_SECONDARY = "Allgemeiner Sekundar-/Technikerabschluss"
    const val GENERAL_DAP_OR_5_YEARS = "DAP oder 5 Jahre Sekundarschule (allgemein)"
    const val GENERAL_DAP = "Allgemeiner Berufsabschluss (DAP)"
    const val NONE_REQUIRED = "Keine abgeschlossene Ausbildung erforderlich"
    const val OPEN = "Fachrichtung offen (passend zur Stelle)"
    const val OTHER = "Sonstige Voraussetzung"
    const val NO_INFO = "Keine Angabe auf GovJobs"
    const val NOT_LOADED = "Detailseite nicht geladen"

    private class Subject(val label: String, pattern: String) {
        val regex = Regex(pattern)
    }

    /** Matched against the accent-folded, lower-cased diploma sentences. */
    private val SUBJECTS = listOf(
        Subject("Rechtswissenschaften", "\\bdroits?\\b|juridique|\\blaw\\b|\\bccdl\\b"),
        Subject("Wirtschaftswissenschaften", "econom|\\bcommerce\\b"),
        Subject("Finanzen, Rechnungswesen & Audit", "financ|comptab|\\baudit\\b|actuari"),
        Subject(
            "Management & Betriebswirtschaft",
            "management|\\bgestion\\b|supply.?chain|logistique|\\bachats\\b|\\borganisation\\b|evenementiel"
        ),
        Subject(
            "Politikwissenschaft, Verwaltung & Internationales",
            "sciences politiques|relations internationales|etudes europeennes|etudes internationales|" +
                "\\bcooperation\\b|administration publique|management public"
        ),
        Subject("Personalwesen (HR)", "ressources humaines"),
        Subject("Psychologie", "psycholog"),
        Subject(
            "Pädagogik & Bildungswissenschaften",
            "pedagog|sonderpadagogik|sciences de l'education|sciences educatives|\\beducation\\b|" +
                "formation des adultes|formationsdesign"
        ),
        Subject(
            "Soziale Arbeit & Erziehung",
            "travail social|assistan(ce|t)s? social|educat(eur|rice)|education specialisee|" +
                "sciences educatives et sociales|\\binclusion\\b"
        ),
        Subject("Sozialwissenschaften", "sciences sociales|sciences humaines et sociales|criminolog|sociolog"),
        Subject("Geistes- & Humanwissenschaften", "sciences humaines|\\blettres\\b|linguisti|traduction|philosoph"),
        Subject("Geschichte", "\\bhistoire\\b|historique"),
        Subject("Kommunikation & Journalismus", "\\bcommunication|journalis"),
        Subject(
            "Informatik & Data Science",
            "informatiq|\\bdata\\b|datamgmt|donnees|intelligence artificielle|machine learning|" +
                "technologies? de l'information|information technology|systemes d'information|programmeur|\\bikt\\b"
        ),
        Subject("Telekommunikation & Netzwerke", "telecom|reseaux|electrotechn|electronic|\\bikt\\b"),
        Subject(
            "Ingenieurwesen & Technik",
            "ingenieu|ingenierie|engineering|\\bgenie\\b|systemes industriels|mecani|mecatroni|" +
                "techniques du batiment|eclairage|technique/scientifique"
        ),
        Subject("Architektur & Bauwesen", "architect|batiment|genie civil|ingenierie civile|ingenieur civil|construction"),
        Subject("Kunst, Kultur & Design", "\\barts\\b|\\bcultur|museograph|scenograph|\\bdesign\\b"),
        Subject("Mathematik, Statistik & Physik", "mathemat|statisti|physique|actuari|econometr|quantitati"),
        Subject(
            "Naturwissenschaften & Umwelt",
            "chimie|biolog|zoolog|sciences naturelles|biotechnolog|sciences alimentaires|climatolog|" +
                "meteorolog|atmosphere|geophysik|environnement|discipline scientifique|technique/scientifique"
        ),
        Subject(
            "Medizin & Gesundheit",
            "medecin|medical|medicale|infirmi|kinesither|ergother|psychomotric|orthophon|reeducation|" +
                "professions de sante|aide.?soignant|auxiliaire de vie|veterinaire|anesthesie"
        ),
        Subject(
            "Archiv, Bibliothek & Dokumentation",
            "archivisti|sciences de l'information|docmgmt|bibliothec|documentaliste|gouvernance de l'information"
        ),
        Subject("Geografie & Raumplanung", "geographie|geophysik|amenagement du territoire|urbanis"),
        Subject("Büro & Sekretariat", "assistanat de direction|secretariat"),
        Subject("Handwerk & Kfz-Technik", "serrurer|carrosser|peinture|automobile|mecatroni|mecanique|\\btechnique du batiment"),
        Subject("Gartenbau, Land- & Forstwirtschaft", "paysagiste|pepinier|horticult|sylvicult|viticult|agrono|agricult")
    )

    /** Phrases rewritten before matching so that they don't trigger the wrong subject. */
    private val REWRITES = listOf(
        "etc." to "etc",
        "e.a." to "ea",
        "technologies de l'information et de la communication" to "ikt",
        "data management" to "datamgmt",
        "gestion des donnees" to "datamgmt",
        "gestion documentaire" to "docmgmt",
        "gestion des documents" to "docmgmt",
        "gestion des ressources humaines" to "ressources humaines",
        "ingenierie de la formation" to "formationsdesign",
        "geographie physique" to "geophysik"
    )

    /** A sentence only counts if it talks about a diploma (drops e.g. "connaissances de l'environnement politique"). */
    private val DIPLOMA_MARKER = Regex(
        "master|bachelor|diplome|\\bdap\\b|\\bcatp\\b|\\bbts\\b|\\bgrade\\b|titulaire|detenteur|degree|brevet|" +
            "etudes|formation|aucune|inscrit"
    )
    private val SENTENCE_SPLIT = Regex("(?<=[.;!?])\\s+|\\s*\\|\\s*")

    private val MASTER = Regex("\\bmaster")
    private val BACHELOR = Regex("\\bbachelor")
    private val OPEN_FIELD = Regex("pertinent|en relation avec les missions|domaine de specialisation|tout autre (master|domaine)")
    private val PREFERRED_ONLY = Regex("de preference|idealement")
    private val NONE = Regex("aucune formation|moins de 5 annees|etre inscrit")
    private val FIVE_YEARS = Regex("(?<!moins de )5 annees d'etudes")
    private val ANY_SECONDARY = Regex("fin d'etudes secondaires \\(classiques ou generales\\)")
    private val SECONDARY = Regex("fin d'etudes secondaires|diplome de technicien|brevet de maitrise|\\bbts\\b")
    private val DAP = Regex("\\bdap\\b|\\bcatp\\b|aptitude professionnelle")

    private val cache = ConcurrentHashMap<String, List<String>>()

    /**
     * @param niveauText the "Niveau d’études" (or "Diplômes") text of the detail page
     * @param listStudyLevel the short "Niveau d'études" of the result list, used only as fallback
     */
    fun classify(niveauText: String?, listStudyLevel: String? = null): List<String> {
        val text = TextNorm.clean(niveauText)
        if (text == null) {
            return if (TextNorm.fold(listStudyLevel).contains("aucune formation")) listOf(NONE_REQUIRED)
            else listOf(NO_INFO)
        }
        return cache.getOrPut(text) { classifyText(text) }
    }

    private fun classifyText(raw: String): List<String> {
        var folded = TextNorm.fold(raw)
        REWRITES.forEach { (from, to) -> folded = folded.replace(from, to) }

        val sentences = SENTENCE_SPLIT.split(folded).filter { it.isNotBlank() }
        val relevant = sentences.filter { DIPLOMA_MARKER.containsMatchIn(it) }
        val t = (if (relevant.isEmpty()) sentences else relevant).joinToString(" ")

        val labels = LinkedHashSet<String>()
        SUBJECTS.forEach { if (it.regex.containsMatchIn(t)) labels += it.label }
        val subjects = labels.isNotEmpty()

        val open = OPEN_FIELD.containsMatchIn(t)
        if (open) labels += OPEN

        val generic = when {
            MASTER.containsMatchIn(t) -> GENERAL_MASTER
            BACHELOR.containsMatchIn(t) -> GENERAL_BACHELOR
            NONE.containsMatchIn(t) -> NONE_REQUIRED
            FIVE_YEARS.containsMatchIn(t) -> GENERAL_DAP_OR_5_YEARS
            SECONDARY.containsMatchIn(t) -> GENERAL_SECONDARY
            DAP.containsMatchIn(t) -> GENERAL_DAP
            else -> null
        }

        when {
            // No field named at all: open to every field of that level.
            !subjects && !open -> labels += generic ?: OTHER
            // "bachelor de préférence en droit …" / "Master, idéalement en …": the field is only
            // preferred, any diploma of that level qualifies. But "master en histoire, de préférence
            // en histoire contemporaine" still requires history: only generic if no subject comes first.
            generic != null && onlyPreferred(relevant.ifEmpty { sentences }) -> labels += generic
        }
        // Alternatives that stay open to anyone, e.g. "soit d'un diplôme de fin d'études secondaires
        // (classiques ou générales), soit d'un brevet de maîtrise dans le domaine du paysagiste".
        if (ANY_SECONDARY.containsMatchIn(t)) labels += GENERAL_SECONDARY
        if (FIVE_YEARS.containsMatchIn(t)) labels += GENERAL_DAP_OR_5_YEARS

        return sortLabels(labels)
    }

    private fun onlyPreferred(sentences: List<String>): Boolean {
        val sentence = sentences.firstOrNull { PREFERRED_ONLY.containsMatchIn(it) } ?: return false
        val before = sentence.substring(0, PREFERRED_ONLY.find(sentence)!!.range.first)
        return SUBJECTS.none { it.regex.containsMatchIn(before) }
    }

    private val GENERIC_ORDER = listOf(
        GENERAL_MASTER, GENERAL_BACHELOR, GENERAL_SECONDARY, GENERAL_DAP_OR_5_YEARS, GENERAL_DAP,
        NONE_REQUIRED, OPEN
    )
    private val TRAILING_ORDER = listOf(OTHER, NO_INFO, NOT_LOADED)

    /** Generic labels first, then the subjects alphabetically, then the "no information" buckets. */
    fun sortLabels(labels: Collection<String>): List<String> = labels.distinct().sortedWith(
        compareBy<String>(
            {
                when (it) {
                    in GENERIC_ORDER -> GENERIC_ORDER.indexOf(it)
                    in TRAILING_ORDER -> 1000 + TRAILING_ORDER.indexOf(it)
                    else -> 100
                }
            },
            { TextNorm.fold(it) }
        )
    )
}
