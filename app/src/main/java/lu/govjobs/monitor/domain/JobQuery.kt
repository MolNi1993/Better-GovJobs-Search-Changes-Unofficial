package lu.govjobs.monitor.domain

import androidx.annotation.StringRes
import lu.govjobs.monitor.R
import lu.govjobs.monitor.data.db.JobWithDetail
import lu.govjobs.monitor.data.parser.CareerGroupNormalizer
import lu.govjobs.monitor.data.parser.TextNorm
import java.time.LocalDate
import java.time.format.DateTimeFormatter

enum class JobTab(@param:StringRes val labelRes: Int) {
    NEW(R.string.tab_new),
    CHANGED(R.string.tab_changed),
    REAPPEARED(R.string.tab_reappeared),
    REMOVED(R.string.tab_removed),
    ALL(R.string.tab_all),

    /** The favourites list. Shown as a screen of its own, not as a tab of the job list. */
    FAVORITES(R.string.nav_favorites);

    companion object {
        /** The tabs of the job list. */
        val listTabs: List<JobTab> = entries - FAVORITES
    }
}

enum class JobSort(@param:StringRes val labelRes: Int) {
    DISCOVERED(R.string.sort_discovered),
    DEADLINE(R.string.sort_deadline),
    TITLE(R.string.sort_title),
    ORGANISATION(R.string.sort_organisation),
    CAREER_GROUP(R.string.sort_group),

    /** Most recently marked first. Only offered for the favourites. */
    MARKED(R.string.sort_marked);

    companion object {
        fun optionsFor(favorites: Boolean): List<JobSort> =
            if (favorites) listOf(MARKED) + (entries - MARKED) else entries - MARKED

        fun defaultFor(favorites: Boolean): JobSort = if (favorites) MARKED else DISCOVERED
    }
}

enum class WorkloadKind(@param:StringRes val labelRes: Int) {
    FULL_TIME(R.string.workload_full),
    PART_TIME(R.string.workload_part),
    OTHER(R.string.workload_other);

    companion object {
        fun of(workload: String?): WorkloadKind {
            val folded = TextNorm.fold(workload)
            return when {
                folded.isEmpty() -> OTHER
                folded.contains("partiel") || Regex("\\b\\d{1,3}\\s?%").containsMatchIn(folded) -> PART_TIME
                folded.contains("complet") -> FULL_TIME
                else -> OTHER
            }
        }
    }
}

/** All filters are additive sets; an empty set means "no restriction". Filters combine with AND. */
data class JobFilter(
    val careerGroups: Set<String> = emptySet(),
    val studyLevels: Set<String> = emptySet(),
    val ministries: Set<String> = emptySet(),
    val administrations: Set<String> = emptySet(),
    val categories: Set<String> = emptySet(),
    val statuses: Set<String> = emptySet(),
    val contractTypes: Set<String> = emptySet(),
    val nationalities: Set<String> = emptySet(),
    val regions: Set<String> = emptySet(),
    val workloadKinds: Set<WorkloadKind> = emptySet(),
    val fieldsOfStudy: Set<String> = emptySet()
) {
    val activeCount: Int
        get() = careerGroups.size + studyLevels.size + ministries.size + administrations.size +
            categories.size + statuses.size + contractTypes.size + nationalities.size +
            regions.size + workloadKinds.size + fieldsOfStudy.size

    fun isEmpty(): Boolean = activeCount == 0
}

/** The distinct values currently present in the database, used to build the filter sheet. */
data class FilterOptions(
    val careerGroups: List<String> = emptyList(),
    val studyLevels: List<String> = emptyList(),
    val ministries: List<String> = emptyList(),
    val administrations: List<String> = emptyList(),
    val categories: List<String> = emptyList(),
    val statuses: List<String> = emptyList(),
    val contractTypes: List<String> = emptyList(),
    val nationalities: List<String> = emptyList(),
    val regions: List<String> = emptyList(),
    val fieldsOfStudy: List<String> = emptyList()
)

/**
 * Pure, side-effect free selection of jobs. Everything happens on the local database content; the
 * search never triggers a GovJobs request.
 */
object JobQuery {

    private val DEADLINE_FORMATS = listOf(
        DateTimeFormatter.ofPattern("dd/MM/yyyy"),
        DateTimeFormatter.ofPattern("dd.MM.yyyy"),
        DateTimeFormatter.ofPattern("yyyy-MM-dd")
    )

    fun tabOf(job: JobWithDetail, lastSuccessfulScanId: Long?): JobTab? {
        val state = ChangeState.fromName(job.job.lastChangeState)
        val fromLastScan = lastSuccessfulScanId != null && job.job.lastChangeScanId == lastSuccessfulScanId
        return when {
            !fromLastScan -> null
            state == ChangeState.NEW -> JobTab.NEW
            state == ChangeState.CHANGED -> JobTab.CHANGED
            state == ChangeState.REAPPEARED -> JobTab.REAPPEARED
            state == ChangeState.REMOVED -> JobTab.REMOVED
            else -> null
        }
    }

    fun inTab(job: JobWithDetail, tab: JobTab, lastSuccessfulScanId: Long?): Boolean = when (tab) {
        JobTab.ALL -> job.job.active
        // Favourites stay in the list even after the offer has disappeared from GovJobs.
        JobTab.FAVORITES -> job.favorite != null
        JobTab.REMOVED -> !job.job.active && tabOf(job, lastSuccessfulScanId) == JobTab.REMOVED
        else -> job.job.active && tabOf(job, lastSuccessfulScanId) == tab
    }

    fun apply(
        jobs: List<JobWithDetail>,
        tab: JobTab,
        lastSuccessfulScanId: Long?,
        filter: JobFilter,
        sort: JobSort,
        query: String
    ): List<JobWithDetail> {
        val needle = TextNorm.fold(query)
        val filtered = jobs.asSequence()
            .filter { inTab(it, tab, lastSuccessfulScanId) }
            .filter { matches(it, filter) }
            .filter { needle.isEmpty() || searchBlob(it).contains(needle) }
            .toList()
        val sorted = sort(filtered, sort)
        return if (tab == JobTab.FAVORITES) {
            // Every favourite has usually been seen, so only offers that are gone move to the end.
            sorted.sortedBy { !it.job.active }
        } else {
            sorted.sortedBy { it.job.seenAt != null }
        }
    }

    private fun matches(item: JobWithDetail, f: JobFilter): Boolean {
        val j = item.job
        if (f.careerGroups.isNotEmpty() &&
            CareerGroupNormalizer.bucketOf(j.normalizedCareerGroup) !in f.careerGroups
        ) return false
        if (f.studyLevels.isNotEmpty() && !anyOf(j.studyLevel, f.studyLevels)) return false
        if (f.ministries.isNotEmpty() && !anyOf(j.ministry, f.ministries)) return false
        if (f.administrations.isNotEmpty() &&
            !anyOf(j.administration, f.administrations) && !anyOf(j.municipality, f.administrations)
        ) return false
        if (f.categories.isNotEmpty() && !anyOf(j.jobCategory, f.categories)) return false
        if (f.statuses.isNotEmpty() && !anyOf(j.status, f.statuses)) return false
        if (f.contractTypes.isNotEmpty() && !anyOf(j.contractType, f.contractTypes)) return false
        if (f.nationalities.isNotEmpty() && !anyOf(j.nationality, f.nationalities)) return false
        if (f.regions.isNotEmpty() && !anyOf(j.region, f.regions)) return false
        if (f.workloadKinds.isNotEmpty() && WorkloadKind.of(j.workload) !in f.workloadKinds) return false
        if (f.fieldsOfStudy.isNotEmpty() && fieldsOfStudyOf(item).none { it in f.fieldsOfStudy }) return false
        return true
    }

    /** Required field(s) of study, derived from the detail page (see [FieldOfStudy]). */
    fun fieldsOfStudyOf(item: JobWithDetail): List<String> {
        val detail = item.detail
        return when {
            detail != null -> FieldOfStudy.classify(detail.niveauEtudes, item.job.studyLevel)
            TextNorm.fold(item.job.studyLevel).contains("aucune formation") -> listOf(FieldOfStudy.NONE_REQUIRED)
            else -> listOf(FieldOfStudy.NOT_LOADED)
        }
    }

    /** Multi-valued GovJobs fields such as "Employé de l'État, Fonctionnaire" match on any part. */
    private fun anyOf(value: String?, selected: Set<String>): Boolean {
        if (value == null) return false
        if (value in selected) return true
        return value.split(',').map { it.trim() }.any { it in selected }
    }

    private fun sort(jobs: List<JobWithDetail>, sort: JobSort): List<JobWithDetail> = when (sort) {
        JobSort.DISCOVERED -> jobs.sortedWith(
            compareByDescending<JobWithDetail> { it.job.firstSeenAt }.thenBy { it.job.title }
        )
        JobSort.DEADLINE -> jobs.sortedWith(
            compareBy(
                { deadlineOf(it) == null },
                { deadlineOf(it) ?: LocalDate.MAX },
                { TextNorm.fold(it.job.title) }
            )
        )
        JobSort.TITLE -> jobs.sortedBy { TextNorm.fold(it.job.title) }
        JobSort.ORGANISATION -> jobs.sortedWith(
            compareBy({ TextNorm.fold(organisationOf(it)) }, { TextNorm.fold(it.job.title) })
        )
        JobSort.CAREER_GROUP -> jobs.sortedWith(
            compareBy(
                { it.job.normalizedCareerGroup == null },
                { it.job.normalizedCareerGroup ?: "zzz" },
                { TextNorm.fold(it.job.title) }
            )
        )
        JobSort.MARKED -> jobs.sortedWith(
            compareByDescending<JobWithDetail> { it.favorite?.addedAt ?: 0L }.thenBy { it.job.title }
        )
    }

    fun organisationOf(item: JobWithDetail): String =
        item.job.administration
            ?: item.job.municipality
            ?: item.job.ministry
            ?: "—"

    fun deadlineOf(item: JobWithDetail): LocalDate? = parseDeadline(item.job.applicationDeadline)

    fun parseDeadline(raw: String?): LocalDate? {
        val text = TextNorm.clean(raw) ?: return null
        val candidate = Regex("\\d{1,4}[./-]\\d{1,2}[./-]\\d{1,4}").find(text)?.value ?: return null
        for (fmt in DEADLINE_FORMATS) {
            runCatching { return LocalDate.parse(candidate, fmt) }
        }
        return null
    }

    private fun searchBlob(item: JobWithDetail): String {
        val j = item.job
        val d = item.detail
        return TextNorm.fold(
            listOfNotNull(
                j.title, j.ministry, j.administration, j.municipality, j.jobCategory,
                j.references, j.status, j.contractType, j.region, j.studyLevel,
                j.remunerationRaw, j.normalizedCareerGroup,
                d?.missions, d?.profil, d?.quiRecrute, d?.informationsGenerales,
                d?.competencesTechniques, d?.competencesComportementales, d?.atouts,
                d?.conditionsAdmission, d?.langues, d?.contactName, d?.contactEmail
            ).joinToString(" ")
        )
    }

    fun optionsOf(jobs: List<JobWithDetail>): FilterOptions {
        fun distinct(selector: (JobWithDetail) -> String?): List<String> =
            jobs.asSequence()
                .mapNotNull(selector)
                .flatMap { it.split(',').asSequence() }
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
                .sortedBy { TextNorm.fold(it) }
                .toList()

        val groups = jobs.map { CareerGroupNormalizer.bucketOf(it.job.normalizedCareerGroup) }
            .distinct()
            .sortedBy { if (it == CareerGroupNormalizer.OTHER) "zzz" else it }

        return FilterOptions(
            careerGroups = groups,
            studyLevels = distinct { it.job.studyLevel },
            ministries = distinct { it.job.ministry },
            administrations = (distinct { it.job.administration } + distinct { it.job.municipality })
                .distinct().sortedBy { TextNorm.fold(it) },
            categories = distinct { it.job.jobCategory },
            statuses = distinct { it.job.status },
            contractTypes = distinct { it.job.contractType },
            nationalities = distinct { it.job.nationality },
            regions = distinct { it.job.region },
            fieldsOfStudy = FieldOfStudy.sortLabels(jobs.flatMap { fieldsOfStudyOf(it) })
        )
    }
}
