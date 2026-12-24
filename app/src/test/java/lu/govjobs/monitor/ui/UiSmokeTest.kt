package lu.govjobs.monitor.ui

import android.content.Context
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import lu.govjobs.monitor.BuildConfig
import lu.govjobs.monitor.R
import lu.govjobs.monitor.i18n.AppLanguage
import lu.govjobs.monitor.i18n.LanguageStore
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Starts the real activity on the JVM: first start of each edition and every interface language. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class UiSmokeTest {

    @get:Rule
    val rule = createEmptyComposeRule()

    private val app: Context = ApplicationProvider.getApplicationContext()
    private val prefs get() = app.getSharedPreferences("govjobs_settings", Context.MODE_PRIVATE)

    private fun text(language: AppLanguage, id: Int): String {
        LanguageStore.set(app, language)
        return LanguageStore.wrap(app).getString(id)
    }

    @Test
    fun `first start uses the edition's default language`() {
        prefs.edit().clear().commit()
        ActivityScenario.launch(MainActivity::class.java).use {
            if (BuildConfig.SHOW_LANGUAGE_PICKER) {
                // GitHub edition: English language picker first.
                assertEquals(AppLanguage.EN, LanguageStore.current(app))
                rule.onNodeWithText("Choose your language", substring = true).assertExists()
                rule.onNodeWithText("Continue").performClick()
                rule.onNodeWithText("Check now", substring = true).assertExists()
            } else {
                // Private edition: straight into the German app.
                assertEquals(AppLanguage.DE, LanguageStore.current(app))
                rule.onNodeWithText("Jetzt prüfen", substring = true).assertExists()
            }
        }
    }

    @Test
    fun `every language renders home and settings`() {
        AppLanguage.entries.forEach { language ->
            prefs.edit().clear().putBoolean("ui_language_chosen", true).commit()
            val checkNow = text(language, R.string.home_scan_now)
            val settings = text(language, R.string.nav_settings)
            val languageSection = text(language, R.string.section_language)
            ActivityScenario.launch(MainActivity::class.java).use {
                rule.onNodeWithText(checkNow, substring = true).assertExists()
                rule.onAllNodesWithText(text(language, R.string.nav_favorites))[0].performClick()
                rule.waitUntil(5_000) {
                    rule.onAllNodesWithText(text(language, R.string.empty_favorites)).fetchSemanticsNodes().isNotEmpty()
                }
                rule.onAllNodesWithText(settings)[0].performClick()
                rule.onNodeWithText(languageSection).assertExists()
                rule.onNodeWithText(text(language, R.string.action_debug_log)).assertExists()
            }
        }
    }

    @Test
    fun `reset button, debug log menu and exit dialog are reachable`() {
        prefs.edit().clear().putBoolean("ui_language_chosen", true).putString("ui_language", "en")
            .putBoolean("auto_scan_on_open", true).commit()
        ActivityScenario.launch(MainActivity::class.java).use {
            // 1.5 reset: top bar button -> confirmation -> settings back to defaults
            rule.onNodeWithContentDescription("Reset inputs").performClick()
            rule.onNodeWithText("Reset inputs?").assertExists()
            rule.onNodeWithText("Reset").performClick()
            rule.waitForIdle()
            assertEquals(false, prefs.getBoolean("auto_scan_on_open", true))

            // 1.2 debug log: menu -> debug log screen
            rule.onNodeWithContentDescription("More options").performClick()
            rule.onNodeWithText("Debug log").performClick()
            rule.onNodeWithText("Debug logs").assertExists()
            rule.onNodeWithContentDescription("Back").performClick()

            // 1.6 exit button exists in the top bar
            rule.onNodeWithContentDescription("Exit app").assertExists()
        }
    }
}

/** Favourites through the real interface: star in the list, favourites screen, undo, star in the details. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h860dp")
class FavoritesUiTest {
    @get:Rule
    val rule = createEmptyComposeRule()

    private val app: Context = ApplicationProvider.getApplicationContext()

    private fun count(text: String) = rule.onAllNodesWithText(text).fetchSemanticsNodes().size
    private fun waitFor(text: String) = rule.waitUntil(5_000) { count(text) > 0 }
    private fun waitGone(text: String) = rule.waitUntil(5_000) { count(text) == 0 }
    private fun stars(description: String) = rule.onAllNodesWithContentDescription(description)

    @Test
    fun `mark in the list, find under favourites, remove, undo and unmark in the details`() {
        app.getSharedPreferences("govjobs_settings", Context.MODE_PRIVATE).edit().clear()
            .putBoolean("ui_language_chosen", true).putString("ui_language", "en").commit()
        val dao = (app as lu.govjobs.monitor.GovJobsApp).appContainer.database.jobDao()
        fun marks() = kotlinx.coroutines.runBlocking {
            listOf("a", "b").mapNotNull { dao.findOne(it)?.favorite }
        }
        kotlinx.coroutines.runBlocking {
            dao.upsertAll(listOf(sample("a", "First job"), sample("b", "Second job")))
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            rule.onNodeWithText("Jobs").performClick()
            rule.onNodeWithText("All current", substring = true).performClick()
            waitFor("First job")
            stars("Add to favorites")[0].performClick()
            rule.waitUntil(5_000) { stars("Remove from favorites").fetchSemanticsNodes().size == 1 }
            val mark = marks().single()

            // Only the marked offer is on the favourites screen.
            rule.onNodeWithText("Favorites").performClick()
            waitFor("First job")
            assertEquals(0, count("Second job"))

            // Accidental removal can be undone and keeps the original date.
            stars("Remove from favorites")[0].performClick()
            waitGone("First job")
            waitFor("Undo")
            rule.onNodeWithText("Undo").performClick()
            waitFor("First job")
            assertEquals(mark, marks().single())

            // The details show the mark; the star there removes it.
            rule.onNodeWithText("First job").performClick()
            rule.waitUntil(5_000) {
                rule.onAllNodesWithText("Favorite since", substring = true).fetchSemanticsNodes().isNotEmpty()
            }
            stars("Remove from favorites")[0].performClick()
            rule.waitUntil(5_000) { stars("Add to favorites").fetchSemanticsNodes().size == 1 }
            rule.onNodeWithContentDescription("Back").performClick()
            rule.waitUntil(5_000) {
                rule.onAllNodesWithText("No favorites yet", substring = true).fetchSemanticsNodes().isNotEmpty()
            }
            assertEquals(0, marks().size)
        }
    }

    private fun sample(key: String, title: String) = lu.govjobs.monitor.data.db.JobEntity(
        identityKey = key, references = "", title = title, canonicalUrl = "https://x/$key",
        studyLevel = null, jobCategory = null, status = null, workload = null, ministry = null,
        administration = null, municipality = null, region = null, applicationDeadline = null,
        remunerationType = null, remunerationRaw = null, normalizedCareerGroup = null,
        nationality = null, vacancies = null, contractType = null, place = null, urlDateHint = null,
        extraFieldsJson = "{}", firstSeenAt = if (key == "a") 2 else 1, lastSeenAt = 1, lastChangedAt = 1, active = true,
        contentHash = key, lastChangeState = "UNCHANGED", lastChangeScanId = 1, detailFetchedAt = null
    )
}

/** 1.1: the progress card shows percent, elapsed and remaining time and a cancel button. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProgressViewTest {
    @get:Rule
    val rule = androidx.compose.ui.test.junit4.createComposeRule()

    @Test
    fun `progress card shows percent, times and cancel`() {
        val app: Context = ApplicationProvider.getApplicationContext()
        LanguageStore.set(app, AppLanguage.EN)
        var cancelled = false
        val progress = lu.govjobs.monitor.domain.ScanProgress(
            headline = "Result page 3 of at least 15",
            pagesLoaded = 2, jobsFound = 40, fraction = 0.25f,
            startedAt = System.currentTimeMillis() - 30_000
        )
        rule.setContent {
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalContext provides LanguageStore.wrap(app)
            ) {
                lu.govjobs.monitor.ui.common.ScanProgressView(progress, onCancel = { cancelled = true })
            }
        }
        rule.onNodeWithText("25%").assertExists()
        // 30 seconds plus whatever a slow machine needs to draw the first frame.
        rule.onNodeWithText("Elapsed: 0:3", substring = true).assertExists()
        rule.onNodeWithText("Remaining: about", substring = true).assertExists()
        rule.onNodeWithText("Cancel scan").performClick()
        assertEquals(true, cancelled)
    }
}
