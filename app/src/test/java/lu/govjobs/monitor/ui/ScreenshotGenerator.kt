package lu.govjobs.monitor.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.core.content.ContextCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import lu.govjobs.monitor.GovJobsApp
import lu.govjobs.monitor.R
import lu.govjobs.monitor.data.db.JobDetailEntity
import lu.govjobs.monitor.data.db.JobEntity
import lu.govjobs.monitor.data.db.ScanEntity
import lu.govjobs.monitor.data.db.SnapshotEntryEntity
import lu.govjobs.monitor.i18n.AppLanguage
import lu.govjobs.monitor.i18n.LanguageStore
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Generates the README screenshots and docs/icon.png. Runs only when the environment variable
 * GOVJOBS_SCREENSHOTS names an output folder. All job data shown is invented sample data.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w400dp-h860dp-xhdpi")
class ScreenshotGenerator {

    @get:Rule
    val rule = createEmptyComposeRule()

    private val out: File? = System.getenv("GOVJOBS_SCREENSHOTS")?.let(::File)
    private val app: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun screenshots() {
        assumeTrue(out != null)
        seed()
        val languages = listOf(AppLanguage.EN, AppLanguage.FR, AppLanguage.DE, AppLanguage.RU, AppLanguage.ZH, AppLanguage.HI)
        languages.forEach { language ->
            val prefs = app.getSharedPreferences("govjobs_settings", Context.MODE_PRIVATE)
            prefs.edit().putBoolean("ui_language_chosen", true).putString("ui_language", language.tag).commit()
            val res = LanguageStore.wrap(app)
            val dir = File(out, language.tag).apply { mkdirs() }
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                fun save(file: File) {
                    rule.waitForIdle()
                    scenario.onActivity { activity ->
                        val view = activity.window.decorView
                        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
                        view.draw(Canvas(bitmap))
                        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    }
                }
                rule.waitUntil(10_000) { rule.onAllNodesWithText("287", substring = true).fetchSemanticsNodes().isNotEmpty() }
                save(File(dir, "1-home.png"))
                rule.onNodeWithText(res.getString(R.string.nav_jobs)).performClick()
                rule.waitUntil(10_000) { rule.onAllNodesWithText(TITLE_1).fetchSemanticsNodes().isNotEmpty() }
                save(File(dir, "2-jobs.png"))
                rule.onNodeWithText(res.getString(R.string.nav_favorites)).performClick()
                rule.waitUntil(10_000) { rule.onAllNodesWithText(TITLE_REMOVED).fetchSemanticsNodes().isNotEmpty() }
                save(File(dir, "3-favorites.png"))
                rule.onNodeWithText(TITLE_1).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
                val open = res.getString(R.string.open_govjobs)
                rule.waitUntil(10_000) { rule.onAllNodesWithText(open, substring = true).fetchSemanticsNodes().isNotEmpty() }
                save(File(dir, "4-detail.png"))
                rule.onNodeWithContentDescription(res.getString(R.string.back)).performClick()
            }
            // Opening the offer marked it as seen; reset so every language shows the same list.
            runBlocking { (app as GovJobsApp).appContainer.repository.markUnseen("ref:X26000101") }
        }
        icon(File(out, "icon.png"))
    }

    /** The launcher icon of the app (background + foreground layer) as a 384 px rounded square. */
    private fun icon(file: File) {
        val size = 384
        val full = (size * 108f / 72f).toInt()
        val layers = Bitmap.createBitmap(full, full, Bitmap.Config.ARGB_8888)
        val c = Canvas(layers)
        listOf(R.drawable.ic_launcher_background, R.drawable.ic_launcher_foreground).forEach { id ->
            ContextCompat.getDrawable(app, id)!!.apply { setBounds(0, 0, full, full); draw(c) }
        }
        val result = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val radius = size * 0.22f
        canvas.drawPath(Path().apply { addRoundRect(RectF(0f, 0f, size.toFloat(), size.toFloat()), radius, radius, Path.Direction.CW) }, paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        val offset = (full - size) / 2f
        canvas.drawBitmap(layers, -offset, -offset, paint)
        file.outputStream().use { result.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun seed() = runBlocking {
        val db = (app as GovJobsApp).appContainer.database
        val now = System.currentTimeMillis()
        val hour = 3_600_000L
        val scanId = db.scanDao().insert(
            ScanEntity(
                startedAt = now - 2 * 60_000, finishedAt = now - 60_000, status = "SUCCESS", trigger = "MANUAL",
                pagesLoaded = 15, jobsParsed = 287, totalReported = 287, newCount = 4, changedCount = 2,
                removedCount = 3, unchangedCount = 281, detailsFetched = 6
            )
        )
        val samples = listOf(
            Sample(TITLE_1, "X26000101", "Ministère des Finances", null, "A1", "15/01/2027", "NEW", now - hour),
            Sample("Gestionnaire administratif (m/f) – Service des marchés publics (X26000102)", "X26000102", "Ministère de la Mobilité et des Travaux publics", "Administration des bâtiments publics", "B1", "22/01/2027", "NEW", now - hour),
            Sample("Informaticien (m/f) – Développement d'applications (X26000103)", "X26000103", "Ministère de la Digitalisation", "Centre des technologies de l'information de l'État", "A2", "29/01/2027", "NEW", now - 2 * hour),
            Sample("Éducateur gradué (m/f) – Maison relais (X26000104)", "X26000104", null, "Commune exemple", "B1", "05/02/2027", "NEW", now - 3 * hour),
            Sample("Agent technique (m/f) – Entretien des espaces verts (X26000105)", "X26000105", "Ministère de l'Environnement, du Climat et de la Biodiversité", "Administration de la nature et des forêts", "C1", "12/02/2027", "CHANGED", now - 50 * hour),
            Sample(TITLE_REMOVED, "X26000106", "Ministère de la Culture", "Archives nationales", "A2", "18/12/2026", "REMOVED", now - 60_000)
        )
        samples.forEach { s ->
            val key = "ref:${s.ref}"
            db.jobDao().upsertAll(
                listOf(
                    JobEntity(
                        identityKey = key, references = s.ref, title = s.title,
                        canonicalUrl = "https://govjobs.public.lu/fr/offres/${s.ref.lowercase()}.html",
                        studyLevel = if (s.group.startsWith("A")) "Master" else "Bachelor",
                        jobCategory = "Administration", status = "Employé de l'État", workload = "Tâche complète (100%)",
                        ministry = s.ministry, administration = s.administration, municipality = null,
                        region = "Centre", applicationDeadline = s.deadline, remunerationType = "Groupe d'indemnité",
                        remunerationRaw = s.group, normalizedCareerGroup = s.group, nationality = "Luxembourgeoise",
                        vacancies = "1", contractType = "CDI", place = "Luxembourg", urlDateHint = null, extraFieldsJson = "{}",
                        firstSeenAt = s.seen, lastSeenAt = now - 60_000, lastChangedAt = s.seen, active = s.state != "REMOVED",
                        contentHash = "sample-${s.ref}", lastChangeState = s.state, lastChangeScanId = scanId,
                        detailFetchedAt = now - 60_000
                    )
                )
            )
            db.jobDao().upsertDetail(
                JobDetailEntity(
                    identityKey = key, sourceUrl = "https://govjobs.public.lu/", fetchedAt = now - 60_000,
                    informationsGenerales = "Poste à pourvoir à durée indéterminée et à tâche complète.",
                    quiRecrute = "Une administration de l'État (exemple).",
                    missions = "• Analyser des dossiers\n• Rédiger des avis et des rapports\n• Coordonner des projets",
                    profil = "Vous faites preuve d'autonomie et d'un sens de l'organisation.",
                    competencesTechniques = null, competencesComportementales = null, atouts = null,
                    conditionsAdmission = null,
                    niveauEtudes = "Vous êtes titulaire d'un master en droit, en économie ou en sciences politiques ou de son équivalent.",
                    langues = "Luxembourgeois, français, allemand", nationalite = null, documentsAFournir = null,
                    contactName = null, contactEmail = null, contactPhone = null, extraFieldsJson = "{}"
                )
            )
            db.scanDao().insertSnapshotEntries(listOf(SnapshotEntryEntity(scanId, key, "sample-${s.ref}")))
        }
        // Three favourites, one of them no longer on GovJobs.
        listOf("X26000106" to 96, "X26000103" to 20, "X26000101" to 1).forEach { (ref, hoursAgo) ->
            db.jobDao().addFavorite("ref:$ref", now - hoursAgo * hour)
        }
    }

    private data class Sample(
        val title: String, val ref: String, val ministry: String?, val administration: String?,
        val group: String, val deadline: String, val state: String, val seen: Long
    )

    private companion object {
        const val TITLE_1 = "Juriste (m/f) – Direction de la fiscalité (X26000101)"
        const val TITLE_REMOVED = "Archiviste (m/f) – Gestion des fonds (X26000106)"
    }
}
