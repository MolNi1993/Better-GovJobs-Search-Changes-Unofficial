package lu.govjobs.monitor.data.parser

/** One offer as it appears on a result page. All values are the untouched French originals. */
data class ParsedJob(
    val identityKey: String,
    val references: List<String>,
    val title: String,
    val canonicalUrl: String,
    val studyLevel: String? = null,
    val jobCategory: String? = null,
    val status: String? = null,
    val workload: String? = null,
    val ministry: String? = null,
    val administration: String? = null,
    val municipality: String? = null,
    val region: String? = null,
    val applicationDeadline: String? = null,
    val remunerationType: String? = null,
    val remunerationRaw: String? = null,
    val normalizedCareerGroup: String? = null,
    val nationality: String? = null,
    val vacancies: String? = null,
    val contractType: String? = null,
    val place: String? = null,
    val urlDateHint: String? = null,
    val extraFields: Map<String, String> = emptyMap(),
    val contentHash: String = "",
    val warnings: List<String> = emptyList()
)

/** Result of parsing exactly one result page. */
data class ListPageResult(
    val pageUrl: String,
    val jobs: List<ParsedJob>,
    val nextPageUrl: String?,
    val totalResults: Int?,
    val warnings: List<String> = emptyList(),
    /**
     * Non-null when the page clearly *is* a result page but no offer could be extracted.
     * The scan must then abort with a parser/website-structure error instead of reporting every
     * known offer as removed.
     */
    val structureProblem: String? = null
)

/** Extra content pulled from the detail page of a new / changed offer. */
data class ParsedJobDetail(
    val informationsGenerales: String? = null,
    val quiRecrute: String? = null,
    val missions: String? = null,
    val profil: String? = null,
    val competencesTechniques: String? = null,
    val competencesComportementales: String? = null,
    val atouts: String? = null,
    val conditionsAdmission: String? = null,
    val niveauEtudes: String? = null,
    val langues: String? = null,
    val nationalite: String? = null,
    val documentsAFournir: String? = null,
    val contactName: String? = null,
    val contactEmail: String? = null,
    val contactPhone: String? = null,
    val extraFields: Map<String, String> = emptyMap(),
    val warnings: List<String> = emptyList()
) {
    fun isEmpty(): Boolean = listOf(
        informationsGenerales, quiRecrute, missions, profil, competencesTechniques,
        competencesComportementales, atouts, conditionsAdmission, niveauEtudes, langues,
        nationalite, documentsAFournir, contactName, contactEmail, contactPhone
    ).all { it == null } && extraFields.isEmpty()
}
