package lu.govjobs.monitor.data.parser

/** Canonical field of a job offer, independent of the French label GovJobs currently uses. */
enum class JobFieldId {
    STUDY_LEVEL,
    JOB_CATEGORY,
    STATUS,
    WORKLOAD,
    MINISTRY,
    ADMINISTRATION,
    MUNICIPALITY,
    REGION,
    DEADLINE,
    REMUNERATION,
    NATIONALITY,
    VACANCIES,
    CONTRACT_TYPE,
    PLACE,
    REFERENCE
}

/** Canonical section of a detail page. */
enum class DetailSectionId {
    INFORMATIONS_GENERALES,
    QUI_RECRUTE,
    MISSIONS,
    PROFIL,
    COMPETENCES_TECHNIQUES,
    COMPETENCES_COMPORTEMENTALES,
    ATOUTS,
    CONDITIONS_ADMISSION,
    NIVEAU_ETUDES,
    LANGUES,
    NATIONALITE,
    DOCUMENTS_A_FOURNIR
}

/**
 * Mapping of the French labels used by GovJobs onto canonical ids.
 *
 * Matching happens on [TextNorm.key], so accents, apostrophe variants and spacing do not matter.
 * Unknown labels are never dropped: the parsers keep them verbatim in an "extra fields" map.
 */
object GovJobsFields {

    private val FIELD_BY_KEY: Map<String, JobFieldId> = buildMap {
        fun put(id: JobFieldId, vararg labels: String) {
            labels.forEach { put(TextNorm.key(it), id) }
        }
        put(JobFieldId.STUDY_LEVEL, "Niveau d'études", "Niveau d'etudes", "Niveau d'étude")
        put(JobFieldId.JOB_CATEGORY, "Catégorie de métiers", "Catégorie de métier", "Catégorie")
        put(JobFieldId.STATUS, "Statut")
        put(JobFieldId.WORKLOAD, "Tâche", "Taux d'occupation")
        put(JobFieldId.MINISTRY, "Ministère")
        put(JobFieldId.ADMINISTRATION, "Administration/Organisme", "Administration / Organisme", "Administration", "Organisme")
        put(JobFieldId.MUNICIPALITY, "Commune/Syndicat de communes", "Commune / Syndicat de communes", "Commune", "Syndicat de communes")
        put(JobFieldId.REGION, "Région")
        put(JobFieldId.DEADLINE, "Date limite de candidature", "Date limite")
        put(JobFieldId.REMUNERATION, "Groupe de traitement", "Groupe d'indemnité", "Groupe de salaire", "Groupe d'indemnite", "Carrière")
        put(JobFieldId.NATIONALITY, "Nationalité")
        put(JobFieldId.VACANCIES, "Nombre de postes vacants", "Postes vacants", "Nombre de postes")
        put(JobFieldId.CONTRACT_TYPE, "Type de contrat", "Contrat")
        put(JobFieldId.PLACE, "Lieu", "Lieu de travail")
        put(JobFieldId.REFERENCE, "Référence", "Références", "Référence(s)", "Réf.")
    }

    private val SECTION_BY_KEY: Map<String, DetailSectionId> = buildMap {
        fun put(id: DetailSectionId, vararg labels: String) {
            labels.forEach { put(TextNorm.key(it), id) }
        }
        put(DetailSectionId.INFORMATIONS_GENERALES, "Informations générales", "Information générale")
        put(DetailSectionId.QUI_RECRUTE, "Qui recrute ?", "Qui recrute", "Qui recrute?")
        put(DetailSectionId.MISSIONS, "Missions", "Mission", "Vos missions")
        put(DetailSectionId.PROFIL, "Profil", "Votre profil")
        put(DetailSectionId.COMPETENCES_TECHNIQUES, "Compétences techniques", "Compétence technique")
        put(DetailSectionId.COMPETENCES_COMPORTEMENTALES, "Compétences comportementales", "Compétence comportementale")
        put(DetailSectionId.ATOUTS, "Atouts", "Atout")
        put(DetailSectionId.CONDITIONS_ADMISSION, "Conditions d'admission", "Condition d'admission")
        // Some offers (e.g. BCL, POST) label the diploma requirement "Diplômes" instead.
        put(DetailSectionId.NIVEAU_ETUDES, "Niveau d'études", "Niveau d'etudes", "Diplômes", "Diplôme", "Diplôme requis", "Diplômes requis")
        put(DetailSectionId.LANGUES, "Langues", "Langue", "Connaissances linguistiques")
        put(DetailSectionId.NATIONALITE, "Nationalité")
        put(DetailSectionId.DOCUMENTS_A_FOURNIR, "Documents à fournir", "Document à fournir", "Pièces à fournir")
    }

    /** Keys of boxes on the detail page that carry the contact person. */
    private val CONTACT_BOX_KEYS = listOf(
        TextNorm.key("Plus d'informations sur la fonction ?"),
        TextNorm.key("Plus d'informations"),
        TextNorm.key("Contact")
    )

    fun fieldFor(label: String?): JobFieldId? = FIELD_BY_KEY[TextNorm.key(label)]

    fun sectionFor(heading: String?): DetailSectionId? = SECTION_BY_KEY[TextNorm.key(heading)]

    fun isContactBox(title: String?): Boolean {
        val k = TextNorm.key(title)
        if (k.isEmpty()) return false
        return CONTACT_BOX_KEYS.any { k == it || k.startsWith(it) }
    }

    /** Labels that introduce an e-mail / phone value inside the contact box. */
    val EMAIL_LABEL_KEYS = setOf(TextNorm.key("E-mail"), TextNorm.key("Email"), TextNorm.key("Mail"), TextNorm.key("Courriel"))
    val PHONE_LABEL_KEYS = setOf(TextNorm.key("Tél."), TextNorm.key("Tel"), TextNorm.key("Téléphone"), TextNorm.key("Phone"))
}
