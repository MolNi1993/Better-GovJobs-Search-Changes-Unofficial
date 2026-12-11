package lu.govjobs.monitor.domain

import androidx.annotation.StringRes
import lu.govjobs.monitor.R
import lu.govjobs.monitor.data.parser.CareerGroupNormalizer
import lu.govjobs.monitor.i18n.TextSource

/**
 * Display names of the field-of-study keys produced by [FieldOfStudy]. The keys themselves stay
 * stable (they are stored in the saved filter), only their display text follows the app language.
 */
object FieldOfStudyLabels {

    private val IDS: Map<String, Int> = mapOf(
        FieldOfStudy.GENERAL_MASTER to R.string.fos_general_master,
        FieldOfStudy.GENERAL_BACHELOR to R.string.fos_general_bachelor,
        FieldOfStudy.GENERAL_SECONDARY to R.string.fos_general_secondary,
        FieldOfStudy.GENERAL_DAP_OR_5_YEARS to R.string.fos_dap_or_5,
        FieldOfStudy.GENERAL_DAP to R.string.fos_general_dap,
        FieldOfStudy.NONE_REQUIRED to R.string.fos_none,
        FieldOfStudy.OPEN to R.string.fos_open,
        FieldOfStudy.OTHER to R.string.fos_other,
        FieldOfStudy.NO_INFO to R.string.fos_no_info,
        FieldOfStudy.NOT_LOADED to R.string.fos_not_loaded,
        "Rechtswissenschaften" to R.string.fos_law,
        "Wirtschaftswissenschaften" to R.string.fos_economics,
        "Finanzen, Rechnungswesen & Audit" to R.string.fos_finance,
        "Management & Betriebswirtschaft" to R.string.fos_management,
        "Politikwissenschaft, Verwaltung & Internationales" to R.string.fos_politics,
        "Personalwesen (HR)" to R.string.fos_hr,
        "Psychologie" to R.string.fos_psychology,
        "Pädagogik & Bildungswissenschaften" to R.string.fos_education,
        "Soziale Arbeit & Erziehung" to R.string.fos_social_work,
        "Sozialwissenschaften" to R.string.fos_social_sciences,
        "Geistes- & Humanwissenschaften" to R.string.fos_humanities,
        "Geschichte" to R.string.fos_history,
        "Kommunikation & Journalismus" to R.string.fos_communication,
        "Informatik & Data Science" to R.string.fos_it,
        "Telekommunikation & Netzwerke" to R.string.fos_telecom,
        "Ingenieurwesen & Technik" to R.string.fos_engineering,
        "Architektur & Bauwesen" to R.string.fos_architecture,
        "Kunst, Kultur & Design" to R.string.fos_arts,
        "Mathematik, Statistik & Physik" to R.string.fos_maths,
        "Naturwissenschaften & Umwelt" to R.string.fos_natural_sciences,
        "Medizin & Gesundheit" to R.string.fos_health,
        "Archiv, Bibliothek & Dokumentation" to R.string.fos_archives,
        "Geografie & Raumplanung" to R.string.fos_geography,
        "Büro & Sekretariat" to R.string.fos_office,
        "Handwerk & Kfz-Technik" to R.string.fos_crafts,
        "Gartenbau, Land- & Forstwirtschaft" to R.string.fos_agriculture
    )

    /** All keys with a display name (used by the tests to check that every key is covered). */
    val keys: Set<String> get() = IDS.keys

    @StringRes
    fun idOf(key: String): Int? = IDS[key]

    fun display(key: String, texts: TextSource): String = IDS[key]?.let { texts.get(it) } ?: key
}

/** Display name of a career-group filter bucket ("A1", …, or the "other" bucket). */
fun careerGroupLabel(bucket: String, texts: TextSource): String =
    if (bucket == CareerGroupNormalizer.OTHER) texts.get(R.string.career_other) else bucket

/** Display name of a scan trigger in the history. */
fun triggerLabel(trigger: String, texts: TextSource): String = when (trigger) {
    ScanTrigger.MANUAL.name -> texts.get(R.string.trigger_manual)
    ScanTrigger.AUTO_ON_OPEN.name -> texts.get(R.string.trigger_auto)
    ScanTrigger.BACKGROUND.name -> texts.get(R.string.trigger_background)
    else -> trigger
}
