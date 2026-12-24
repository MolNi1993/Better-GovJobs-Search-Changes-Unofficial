package lu.govjobs.monitor

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import lu.govjobs.monitor.data.db.AppDatabase
import lu.govjobs.monitor.data.db.FavoriteEntity
import lu.govjobs.monitor.data.db.JobEntity
import lu.govjobs.monitor.data.db.JobWithDetail
import lu.govjobs.monitor.data.export.ExportContent
import lu.govjobs.monitor.data.repo.JobRepository
import lu.govjobs.monitor.domain.ChangeState
import lu.govjobs.monitor.domain.JobFilter
import lu.govjobs.monitor.domain.JobQuery
import lu.govjobs.monitor.domain.JobSort
import lu.govjobs.monitor.domain.JobTab
import lu.govjobs.monitor.i18n.TextSource
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

private const val SCAN = 7L

private fun job(
    key: String,
    active: Boolean = true,
    state: ChangeState = ChangeState.UNCHANGED,
    seenAt: Long? = null,
    deadline: String? = null,
    group: String? = null
) = JobEntity(
    identityKey = key, references = "", title = key.uppercase(), canonicalUrl = "https://x/$key",
    studyLevel = null, jobCategory = null, status = null, workload = null, ministry = null,
    administration = null, municipality = null, region = null, applicationDeadline = deadline,
    remunerationType = null, remunerationRaw = null, normalizedCareerGroup = group,
    nationality = null, vacancies = null, contractType = null, place = null, urlDateHint = null,
    extraFieldsJson = "{}", firstSeenAt = 1, lastSeenAt = 1, lastChangedAt = 1, active = active,
    contentHash = key, lastChangeState = state.name, lastChangeScanId = SCAN, detailFetchedAt = null, seenAt = seenAt
)

/** Selection and order of the favourites list (pure logic). */
class FavoritesQueryTest {

    private fun item(job: JobEntity, markedAt: Long?) =
        JobWithDetail(job, null, markedAt?.let { FavoriteEntity(job.identityKey, it) })

    private val jobs = listOf(
        item(job("a", deadline = "20/01/2027", group = "A1"), 100),
        item(job("b", active = false, state = ChangeState.REMOVED, deadline = "01/01/2027", group = "A1"), 400),
        item(job("c", state = ChangeState.NEW, group = "B1"), null),
        item(job("d", seenAt = 5, deadline = "10/01/2027", group = "B1"), 300)
    )

    private fun titles(tab: JobTab, sort: JobSort, filter: JobFilter = JobFilter(), query: String = "") =
        JobQuery.apply(jobs, tab, SCAN, filter, sort, query).map { it.job.title }

    @Test
    fun `favourites contain exactly the marked offers, those gone from GovJobs last`() {
        assertEquals(listOf("D", "A", "B"), titles(JobTab.FAVORITES, JobSort.MARKED))
        assertEquals(listOf("D", "A", "B"), titles(JobTab.FAVORITES, JobSort.DEADLINE))
        assertEquals(listOf("A", "D", "B"), titles(JobTab.FAVORITES, JobSort.TITLE))
    }

    @Test
    fun `search and filters work on favourites`() {
        assertEquals(listOf("A", "B"), titles(JobTab.FAVORITES, JobSort.MARKED, JobFilter(careerGroups = setOf("A1"))))
        assertEquals(listOf("D"), titles(JobTab.FAVORITES, JobSort.MARKED, query = "d"))
    }

    @Test
    fun `the job list keeps its five tabs and sort orders`() {
        assertEquals(
            listOf(JobTab.NEW, JobTab.CHANGED, JobTab.REAPPEARED, JobTab.REMOVED, JobTab.ALL), JobTab.listTabs
        )
        assertFalse(JobSort.MARKED in JobSort.optionsFor(favorites = false))
        assertEquals(JobSort.entries.toSet(), JobSort.optionsFor(favorites = true).toSet())
        assertEquals(listOf("C"), titles(JobTab.NEW, JobSort.DISCOVERED))
        assertEquals(listOf("B"), titles(JobTab.REMOVED, JobSort.DISCOVERED))
        assertEquals(listOf("A", "C", "D"), titles(JobTab.ALL, JobSort.TITLE))
    }

    @Test
    fun `the export names the date of the mark`() {
        val texts = TextSource { id, _ -> if (id == R.string.ex_favorite) "FAV" else "x" }
        fun labels(item: JobWithDetail) =
            ExportContent.build("t", null, listOf(item), detailed = false, texts = texts).jobs.single().compactFields.map { it.label }
        assertTrue("FAV" in labels(jobs[0]))
        assertFalse("FAV" in labels(jobs[2]))
    }
}

/** Favourites in the real database: update from version 5, scans, reset. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FavoritesDatabaseTest {

    private val app: Context = ApplicationProvider.getApplicationContext()
    private val name = "favorites-test.db"
    private var db: AppDatabase? = null

    private fun open() = AppDatabase.build(app, name).also { db = it }

    @After
    fun close() {
        db?.close()
        app.deleteDatabase(name)
    }

    /** Creates the database exactly as version 5 of the app left it (exported Room schema 2). */
    private fun createVersion2() {
        val schema = listOf("schemas", "app/schemas").map(::File).first { it.isDirectory }
        val json = JSONObject(File(schema, "lu.govjobs.monitor.data.db.AppDatabase/2.json").readText()).getJSONObject("database")
        app.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use { old ->
            val entities = json.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val entity = entities.getJSONObject(i)
                fun run(sql: String) = old.execSQL(sql.replace("\${TABLE_NAME}", entity.getString("tableName")))
                run(entity.getString("createSql"))
                val indices = entity.optJSONArray("indices") ?: continue
                for (k in 0 until indices.length()) run(indices.getJSONObject(k).getString("createSql"))
            }
            val setup = json.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) old.execSQL(setup.getString(i))
            old.execSQL(
                "INSERT INTO jobs (identityKey, `references`, title, canonicalUrl, extraFieldsJson, firstSeenAt, lastSeenAt, " +
                    "lastChangedAt, active, contentHash, lastChangeState, lastChangeScanId, seenAt) " +
                    "VALUES ('old', '', 'Old job', 'https://x/old', '{}', 11, 12, 13, 1, 'h', 'NEW', 7, 42)"
            )
            old.version = 2
        }
    }

    @Test
    fun `updating from version 5 keeps every job and adds favourites`() = runBlocking {
        createVersion2()
        val dao = open().jobDao()
        val before = dao.findOne("old")!!
        assertEquals("Old job", before.job.title)
        assertEquals(42L, before.job.seenAt)
        assertNull(before.favorite)
        dao.addFavorite("old", 99)
        assertEquals(99L, dao.findOne("old")!!.favorite?.addedAt)
    }

    @Test
    fun `a mark set while a scan is running survives the scan and the removal of the offer`() = runBlocking {
        val database = open()
        val dao = database.jobDao()
        dao.upsertAll(listOf(job("a"), job("b")))
        val readAtScanStart = dao.allJobs()
        dao.addFavorite("a", 50)
        dao.upsertAll(readAtScanStart.map { it.copy(lastSeenAt = 60) })
        dao.markRemoved(listOf("a"), ChangeState.REMOVED.name, 8, 61)
        val a = dao.findOne("a")!!
        assertFalse(a.job.active)
        assertEquals(50L, a.favorite?.addedAt)
        assertNull(dao.findOne("b")!!.favorite)
    }

    @Test
    fun `marking twice keeps the first date, unmarking and undo restore it, unknown offers are ignored`() = runBlocking {
        val database = open()
        val repository = JobRepository(database)
        database.jobDao().upsertAll(listOf(job("a")))
        repository.addFavorite("a", 10)
        repository.addFavorite("a", 20)
        assertEquals(10L, repository.observeJob("a").first()?.favorite?.addedAt)
        repository.removeFavorite("a")
        assertNull(repository.observeJob("a").first()?.favorite)
        repository.addFavorite("a", 10)
        assertEquals(10L, repository.observeJob("a").first()?.favorite?.addedAt)
        repository.addFavorite("missing", 10)
        assertEquals(1, repository.observeJobs().first().count { it.favorite != null })
    }

    @Test
    fun `resetting the database removes the marks too`() = runBlocking {
        val database = open()
        val repository = JobRepository(database)
        database.jobDao().upsertAll(listOf(job("a")))
        repository.addFavorite("a", 10)
        repository.resetEverything()
        database.jobDao().upsertAll(listOf(job("a")))
        val again = repository.observeJob("a").first()
        assertNotNull(again)
        assertNull(again?.favorite)
    }
}
