package lu.govjobs.monitor

import lu.govjobs.monitor.data.db.JobEntity
import lu.govjobs.monitor.data.db.JobWithDetail
import lu.govjobs.monitor.domain.ChangeState
import lu.govjobs.monitor.domain.JobFilter
import lu.govjobs.monitor.domain.JobQuery
import lu.govjobs.monitor.domain.JobSort
import lu.govjobs.monitor.domain.JobTab
import lu.govjobs.monitor.domain.WorkloadKind
import lu.govjobs.monitor.ui.jobs.JobsViewModel
import org.junit.Assert.assertEquals
import org.junit.Test

class SeenOrderingTest {

    private val scanId = 7L

    private fun job(key: String, title: String, firstSeen: Long, seenAt: Long? = null, deadline: String? = null) =
        JobWithDetail(
            job = JobEntity(
                identityKey = key, references = "", title = title, canonicalUrl = "https://x/$key",
                studyLevel = null, jobCategory = null, status = null, workload = null, ministry = null,
                administration = null, municipality = null, region = null, applicationDeadline = deadline,
                remunerationType = null, remunerationRaw = null, normalizedCareerGroup = null,
                nationality = null, vacancies = null, contractType = null, place = null, urlDateHint = null,
                extraFieldsJson = "{}", firstSeenAt = firstSeen, lastSeenAt = firstSeen,
                lastChangedAt = firstSeen, active = true, contentHash = key,
                lastChangeState = ChangeState.NEW.name, lastChangeScanId = scanId,
                detailFetchedAt = null, seenAt = seenAt
            ),
            detail = null
        )

    private fun titles(jobs: List<JobWithDetail>, sort: JobSort) =
        JobQuery.apply(jobs, JobTab.NEW, scanId, JobFilter(), sort, "").map { it.job.title }

    @Test
    fun `seen offers move to the end and keep the chosen sort among themselves`() {
        val jobs = listOf(
            job("a", "A", firstSeen = 400),
            job("b", "B", firstSeen = 300, seenAt = 1),
            job("c", "C", firstSeen = 200),
            job("d", "D", firstSeen = 100, seenAt = 2)
        )
        // newest first, but seen ones (B, D) after all unseen ones
        assertEquals(listOf("A", "C", "B", "D"), titles(jobs, JobSort.DISCOVERED))
        assertEquals(listOf("A", "C", "B", "D"), titles(jobs, JobSort.TITLE))
    }

    @Test
    fun `seen ordering also applies to deadline sorting`() {
        val jobs = listOf(
            job("a", "A", 1, seenAt = 5, deadline = "01/11/2026"),
            job("b", "B", 1, deadline = "20/11/2026"),
            job("c", "C", 1, deadline = "10/11/2026")
        )
        assertEquals(listOf("C", "B", "A"), titles(jobs, JobSort.DEADLINE))
    }

    @Test
    fun `filters survive the saved-state round trip`() {
        val filter = JobFilter(
            careerGroups = setOf("A1", "B1"),
            ministries = setOf("Ministère de l’Éducation nationale"),
            statuses = setOf("Employé de l'État"),
            workloadKinds = setOf(WorkloadKind.PART_TIME)
        )
        assertEquals(filter, JobsViewModel.decodeFilter(JobsViewModel.encodeFilter(filter)))
        assertEquals(JobFilter(), JobsViewModel.decodeFilter(null))
    }
}
