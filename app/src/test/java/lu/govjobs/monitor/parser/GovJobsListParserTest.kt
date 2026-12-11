package lu.govjobs.monitor.parser

import lu.govjobs.monitor.data.parser.CareerGroupNormalizer
import lu.govjobs.monitor.data.parser.GovJobsListParser
import lu.govjobs.monitor.data.parser.ReferenceExtractor
import lu.govjobs.monitor.data.parser.TextNorm
import lu.govjobs.monitor.data.parser.UrlNormalizer
import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GovJobsListParserTest {

    private val parser = GovJobsListParser()
    private val baseUrl = "https://govjobs.public.lu/fr/rechercher-parmi-offres-emploi.html?s=date"

    private fun fixture(name: String) =
        checkNotNull(javaClass.classLoader!!.getResourceAsStream(name)) { "Fixture $name fehlt" }
            .bufferedReader().readText()

    private fun parsePage1() = parser.parse(Jsoup.parse(fixture("govjobs_search_page1.html"), baseUrl))

    @Test
    fun `reads all offers, the total count and the next page link`() {
        val result = parsePage1()
        assertEquals(3, result.jobs.size)
        assertEquals(286, result.totalResults)
        assertEquals(
            "https://govjobs.public.lu/content/govjobs/fr/rechercher-parmi-offres-emploi.html?s=date&b=20",
            result.nextPageUrl
        )
        assertNull(result.structureProblem)
    }

    @Test
    fun `maps every documented field by label, not by position`() {
        val job = parsePage1().jobs.first()
        assertEquals("Criminologue (m/f/d) (réf. G26000257)", job.title)
        assertEquals("Master", job.studyLevel)
        assertEquals("Justice", job.jobCategory)
        assertEquals("Employé de l'État, Fonctionnaire", job.status)
        assertEquals("Tâche complète", job.workload)
        assertEquals("Ministère de la Justice", job.ministry)
        assertEquals("Parquet Général", job.administration)
        assertEquals("23/10/2026", job.applicationDeadline)
        assertEquals("Groupe de traitement", job.remunerationType)
        assertEquals("A1", job.remunerationRaw)
        assertEquals("A1", job.normalizedCareerGroup)
        assertEquals("Avoir la nationalité luxembourgeoise", job.nationality)
        assertEquals("1", job.vacancies)
        assertTrue(job.contractType!!.startsWith("CDI (employé)"))
    }

    @Test
    fun `protocol relative links are resolved and tracking parameters plus fragments removed`() {
        val job = parsePage1().jobs.first()
        assertEquals(
            "https://govjobs.public.lu/fr/postuler/postes-ouverts/postes-vacants/fonctionnaires/" +
                "2026/A1/Septembre/20260929-criminologuemfdrfg26000257-506388.html",
            job.canonicalUrl
        )
    }

    @Test
    fun `identity uses every reference in the title`() {
        val jobs = parsePage1().jobs
        assertEquals(listOf("G26000257"), jobs[0].references)
        assertEquals("ref:G26000257", jobs[0].identityKey)
        // Two references in one title must both belong to the identity.
        assertEquals(listOf("E26000140", "E26000141"), jobs[1].references)
        assertEquals("ref:E26000140+E26000141", jobs[1].identityKey)
    }

    @Test
    fun `an offer without a reference falls back to the canonical url`() {
        val job = parsePage1().jobs[2]
        assertTrue(job.references.isEmpty())
        assertEquals(
            "url:https://govjobs.public.lu/fr/postuler/secteur-communal/salaries/ouvrier-communal.html",
            job.identityKey
        )
        assertTrue(job.warnings.any { it.contains("reference number") })
    }

    @Test
    fun `all three remuneration labels are supported and never overwritten by the normalised value`() {
        val jobs = parsePage1().jobs
        assertEquals("Groupe d'indemnité" to "B1", jobs[1].remunerationType to jobs[1].remunerationRaw)
        assertEquals("B1", jobs[1].normalizedCareerGroup)

        assertEquals("Groupe de salaire", jobs[2].remunerationType)
        assertEquals("H3 – salarié à tâche manuelle", jobs[2].remunerationRaw)
        assertEquals("H3", jobs[2].normalizedCareerGroup)
    }

    @Test
    fun `municipality and region are read for communal offers`() {
        val job = parsePage1().jobs[2]
        assertEquals("Commune de Bettembourg", job.municipality)
        assertEquals("Sud", job.region)
    }

    @Test
    fun `region from the meta list and place from the custom list are picked up`() {
        val job = parsePage1().jobs[1]
        assertEquals("Sud", job.region)
        assertEquals("Esch-sur-Alzette", job.place)
        assertEquals("Tâche à temps partiel (50%)", job.workload)
    }

    @Test
    fun `missing fields never fail the parse`() {
        val job = parsePage1().jobs[2]
        assertNull(job.studyLevel)
        assertNull(job.applicationDeadline)
        assertNull(job.nationality)
        assertEquals("Métiers manuels", job.jobCategory)
    }

    @Test
    fun `unknown labels are preserved instead of dropped`() {
        val job = parsePage1().jobs[2]
        assertEquals("Überraschung", job.extraFields["Un tout nouveau champ"])
    }

    @Test
    fun `french apostrophes and accents survive parsing untouched`() {
        val job = parsePage1().jobs[1]
        assertEquals("Ministère de l\u2019Éducation nationale", job.ministry)
        assertEquals("Diplôme de fin d\u2019études secondaires ou diplôme équivalent", job.studyLevel)
    }

    @Test
    fun `a missing next link is derived from the pagination offsets and ends at the last page`() {
        val result = parser.parse(
            Jsoup.parse(
                fixture("govjobs_search_page_last.html"),
                "https://govjobs.public.lu/content/govjobs/fr/rechercher-parmi-offres-emploi.html?s=date&b=280"
            )
        )
        assertEquals(1, result.jobs.size)
        assertNull("Auf der letzten Seite darf es keine Folgeseite geben", result.nextPageUrl)
    }

    @Test
    fun `a changed dom reports a structure problem instead of an empty result`() {
        val result = parser.parse(Jsoup.parse(fixture("govjobs_structure_broken.html"), baseUrl))
        assertTrue(result.jobs.isEmpty())
        assertNotNull("Ein DOM-Umbau muss als Strukturfehler gemeldet werden", result.structureProblem)
        assertTrue(result.structureProblem!!.contains("286"))
    }

    @Test
    fun `content hash changes with content but is stable for identical input`() {
        val first = parsePage1().jobs.first()
        val again = parsePage1().jobs.first()
        assertEquals(first.contentHash, again.contentHash)
        assertEquals(64, first.contentHash.length)

        val modified = Jsoup.parse(
            fixture("govjobs_search_page1.html").replace("<b>23/10/2026</b>", "<b>30/11/2026</b>"),
            baseUrl
        )
        val changed = parser.parse(modified).jobs.first()
        assertEquals(first.identityKey, changed.identityKey)
        assertTrue("Eine geänderte Frist muss den Hash ändern", first.contentHash != changed.contentHash)
    }

    @Test
    fun `url date hint is extracted but only as a hint`() {
        val jobs = parsePage1().jobs
        assertEquals("2026-09-29", jobs[0].urlDateHint)
        assertNull("Ohne Datum in der URL darf kein Hinweis entstehen", jobs[2].urlDateHint)
    }

    @Test
    fun `career group buckets drive the quick filters`() {
        assertEquals("A1", CareerGroupNormalizer.bucketOf("A1"))
        assertEquals("B1", CareerGroupNormalizer.bucketOf("B1"))
        assertEquals(CareerGroupNormalizer.OTHER, CareerGroupNormalizer.bucketOf("H3"))
        assertEquals(CareerGroupNormalizer.OTHER, CareerGroupNormalizer.bucketOf(null))
        assertEquals("B1/B2", CareerGroupNormalizer.normalize("Groupe d'indemnité B1, B2"))
    }

    @Test
    fun `url canonicalisation collapses the internal content prefix and sorts parameters`() {
        assertEquals(
            "https://govjobs.public.lu/fr/rechercher-parmi-offres-emploi.html?b=20&s=date",
            UrlNormalizer.canonicalize("/content/govjobs/fr/rechercher-parmi-offres-emploi.html?s=date&b=20", baseUrl)
        )
        assertEquals(
            UrlNormalizer.canonicalize("//govjobs.public.lu/fr/x.html", baseUrl),
            UrlNormalizer.canonicalize("https://www.govjobs.public.lu/fr/x.html#frag", baseUrl)
        )
        assertEquals(20, UrlNormalizer.offsetOf("https://x/y?s=date&b=20"))
        assertEquals(0, UrlNormalizer.offsetOf("https://x/y?s=date"))
    }

    @Test
    fun `label matching ignores accents apostrophes and spacing`() {
        assertEquals(TextNorm.key("Niveau d'études"), TextNorm.key(" niveau  d\u2019ETUDES "))
        assertEquals(TextNorm.key("Conditions d'admission"), TextNorm.key("Conditions d\u2019admission"))
        assertEquals("ministere de l'education", TextNorm.fold("Ministère de l\u2019Éducation"))
    }

    @Test
    fun `reference extraction finds every govjobs pattern`() {
        assertEquals(
            listOf("E26000185", "G26000257", "X26000212"),
            ReferenceExtractor.extract("Titel (réf. G26000257), (réf. E26000185) und X26000212")
        )
        assertEquals(emptyList<String>(), ReferenceExtractor.extract("Ouvrier communal (m/f/d)"))
    }
}
