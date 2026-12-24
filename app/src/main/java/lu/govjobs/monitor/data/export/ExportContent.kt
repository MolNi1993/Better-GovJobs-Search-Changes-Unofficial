package lu.govjobs.monitor.data.export

import lu.govjobs.monitor.data.MapJson
import lu.govjobs.monitor.R
import lu.govjobs.monitor.data.db.JobWithDetail
import lu.govjobs.monitor.domain.FieldOfStudyLabels
import lu.govjobs.monitor.i18n.TextSource
import lu.govjobs.monitor.domain.JobQuery

/** One labelled line of an exported offer. */
data class ExportField(val label: String, val value: String)

/** One offer prepared for export, shared by the TXT and the PDF writer. */
data class ExportJob(
    val index: Int,
    val title: String,
    val url: String,
    val compactFields: List<ExportField>,
    val detailSections: List<ExportField>
)

data class ExportDocument(
    val title: String,
    val headerLines: List<String>,
    val jobs: List<ExportJob>,
    val emptyText: String = "",
    /** Page footer with %1$d for the page number. */
    val pageLabel: String = "%1\$d"
)

/** Turns the currently displayed list into the structure both exporters render. */
object ExportContent {

    fun build(
        title: String,
        scanTimestamp: Long?,
        jobs: List<JobWithDetail>,
        detailed: Boolean,
        texts: TextSource
    ): ExportDocument {
        val header = buildList {
            if (scanTimestamp != null) add(texts.get(R.string.ex_scan, Dates.dateTime(scanTimestamp)))
            add(texts.get(R.string.ex_count, jobs.size))
            add(texts.get(R.string.ex_created, Dates.dateTime(System.currentTimeMillis())))
            add(texts.get(R.string.ex_source))
        }
        return ExportDocument(
            title = title,
            headerLines = header,
            jobs = jobs.mapIndexed { i, item -> toExportJob(i + 1, item, detailed, texts) },
            emptyText = texts.get(R.string.ex_no_jobs),
            pageLabel = texts.get(R.string.ex_page)
        )
    }

    private fun toExportJob(index: Int, item: JobWithDetail, detailed: Boolean, texts: TextSource): ExportJob {
        val j = item.job
        val compact = buildList {
            j.references.takeIf { it.isNotBlank() }?.let { add(ExportField(texts.get(R.string.ex_reference), it.replace(",", ", "))) }
            j.ministry?.let { add(ExportField("Ministère", it)) }
            j.administration?.let { add(ExportField("Administration/Organisme", it)) }
            j.municipality?.let { add(ExportField("Commune/Syndicat de communes", it)) }
            val group = j.remunerationRaw?.let { raw ->
                val label = j.remunerationType ?: texts.get(R.string.ex_group)
                if (j.normalizedCareerGroup != null && j.normalizedCareerGroup != raw) {
                    texts.get(R.string.ex_normalized, label, raw, j.normalizedCareerGroup)
                } else "$label: $raw"
            }
            group?.let { add(ExportField(texts.get(R.string.ex_group), it)) }
            j.status?.let { add(ExportField("Statut", it)) }
            j.applicationDeadline?.let { add(ExportField("Date limite de candidature", it)) }
            j.contractType?.let { add(ExportField("Type de contrat", it)) }
            j.workload?.let { add(ExportField("Tâche", it)) }
            j.studyLevel?.let { add(ExportField("Niveau d'études", it)) }
            add(ExportField(texts.get(R.string.ex_field), JobQuery.fieldsOfStudyOf(item).joinToString(" · ") { FieldOfStudyLabels.display(it, texts) }))
            j.jobCategory?.let { add(ExportField("Catégorie de métiers", it)) }
            j.region?.let { add(ExportField("Région", it)) }
            j.nationality?.let { add(ExportField("Nationalité", it)) }
            j.vacancies?.let { add(ExportField("Nombre de postes vacants", it)) }
            add(ExportField(texts.get(R.string.sort_discovered), Dates.dateTime(j.firstSeenAt)))
            add(ExportField(texts.get(R.string.ex_last_seen), Dates.dateTime(j.lastSeenAt)))
            j.seenAt?.let { add(ExportField(texts.get(R.string.ex_viewed), Dates.dateTime(it))) }
            item.favorite?.let { add(ExportField(texts.get(R.string.ex_favorite), Dates.dateTime(it.addedAt))) }
        }

        val sections = if (!detailed) emptyList() else buildList {
            j.place?.let { add(ExportField("Lieu", it)) }
            j.urlDateHint?.let { add(ExportField(texts.get(R.string.ex_url_hint), it)) }
            MapJson.decode(j.extraFieldsJson).forEach { (k, v) -> add(ExportField(k, v)) }
            item.detail?.let { d ->
                d.informationsGenerales?.let { add(ExportField("Informations générales", it)) }
                d.quiRecrute?.let { add(ExportField("Qui recrute ?", it)) }
                d.missions?.let { add(ExportField("Missions", it)) }
                d.profil?.let { add(ExportField("Profil", it)) }
                d.competencesTechniques?.let { add(ExportField("Compétences techniques", it)) }
                d.competencesComportementales?.let { add(ExportField("Compétences comportementales", it)) }
                d.atouts?.let { add(ExportField("Atouts", it)) }
                d.conditionsAdmission?.let { add(ExportField("Conditions d'admission", it)) }
                d.niveauEtudes?.let { add(ExportField("Niveau d'études", it)) }
                d.langues?.let { add(ExportField("Langues", it)) }
                d.nationalite?.let { add(ExportField("Nationalité", it)) }
                d.documentsAFournir?.let { add(ExportField("Documents à fournir", it)) }
                d.contactName?.let { add(ExportField(texts.get(R.string.label_contact_person), it)) }
                d.contactEmail?.let { add(ExportField(texts.get(R.string.label_email), it)) }
                d.contactPhone?.let { add(ExportField(texts.get(R.string.label_phone), it)) }
            }
        }

        return ExportJob(
            index = index,
            title = j.title,
            url = j.canonicalUrl,
            compactFields = compact,
            detailSections = sections
        )
    }

    fun organisationLine(item: JobWithDetail): String = JobQuery.organisationOf(item)
}
