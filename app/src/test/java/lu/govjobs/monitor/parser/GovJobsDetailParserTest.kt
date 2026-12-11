package lu.govjobs.monitor.parser

import lu.govjobs.monitor.data.parser.GovJobsDetailParser
import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GovJobsDetailParserTest {

    private val parser = GovJobsDetailParser()

    private fun detail() = parser.parse(
        Jsoup.parse(
            checkNotNull(javaClass.classLoader!!.getResourceAsStream("govjobs_detail.html"))
                .bufferedReader().readText(),
            "https://govjobs.public.lu/fr/postuler/x.html"
        )
    )

    @Test
    fun `reads the documented h2 sections`() {
        val d = detail()
        assertEquals("Poste à pourvoir au Parquet Général.", d.informationsGenerales)
        assertEquals("Le Service central d\u2019assistance sociale (SCAS).", d.quiRecrute)
        assertNotNull(d.missions)
        assertTrue(d.missions!!.contains("\u2022 Réaliser des enquêtes sociales;"))
        assertTrue(d.documentsAFournir!!.contains("\u2022 Un curriculum vitae;"))
    }

    @Test
    fun `bold paragraphs inside Profil become their own sections`() {
        val d = detail()
        assertNotNull(d.competencesTechniques)
        assertTrue(d.competencesTechniques!!.contains("3 langues administratives"))
        assertTrue(d.competencesComportementales!!.contains("indépendante et en équipe"))
        assertTrue(d.atouts!!.contains("système judiciaire luxembourgeois"))
        // A bold sub-heading must not leak into the value of another section.
        assertTrue(!d.competencesTechniques!!.contains("Compétences comportementales"))
        assertTrue(!d.profil.orEmpty().contains("Atouts"))
    }

    @Test
    fun `sub sections of Conditions d admission are separated`() {
        val d = detail()
        assertEquals(
            "Vous êtes titulaire d’un grade ou diplôme délivré par un établissement d’enseignement supérieur " +
                "reconnu par l’État du siège de l’établissement et sanctionnant l’accomplissement avec succès " +
                "d’un master en criminologie ou de son équivalent. Le grade ou diplôme requis doit correspondre " +
                "au moins au niveau 7 tel que défini par le Cadre luxembourgeois des qualifications.",
            d.niveauEtudes
        )
        assertEquals("Luxembourgeois, français et allemand.", d.langues)
        assertEquals("Avoir la nationalité luxembourgeoise.", d.nationalite)
        // The long bold status sentence is not a heading; it stays in the section itself.
        assertTrue(d.conditionsAdmission!!.startsWith("Ce poste peut être pourvu"))
    }

    @Test
    fun `an unknown sub heading ends the previous sub section instead of leaking into it`() {
        val d = detail()
        // "Expérience" follows "Niveau d'études" on real pages and must not end up in it.
        assertTrue(!d.niveauEtudes!!.contains("expérience professionnelle"))
        assertTrue(d.conditionsAdmission!!.contains("Expérience"))
        assertTrue(d.conditionsAdmission!!.contains("Une expérience professionnelle de 2 ans est souhaitée."))
        // Same for a known sub-section followed by an unknown one.
        assertTrue(!d.nationalite!!.contains("Aménagements"))
        assertTrue(d.conditionsAdmission!!.contains("Des aménagements raisonnables peuvent être mis en place."))
    }

    @Test
    fun `the Diplomes variant is read as the study level text`() {
        val d = parser.parse(
            Jsoup.parse(
                checkNotNull(javaClass.classLoader!!.getResourceAsStream("govjobs_detail_diplomes.html"))
                    .bufferedReader().readText(),
                "https://govjobs.public.lu/fr/postuler/y.html"
            )
        )
        assertTrue(d.niveauEtudes!!.contains("master en économie, commerce, finance, droit ou domaine connexe"))
        assertEquals("Français et anglais.", d.langues)
        assertTrue(d.competencesTechniques!!.contains("Excellente capacité de rédaction."))
    }

    @Test
    fun `contact person, mail and phone are extracted from the info box`() {
        val d = detail()
        assertEquals("contact@example.lu", d.contactEmail)
        assertEquals("123456789", d.contactPhone)
        assertEquals("Jean EXEMPLE", d.contactName)
    }

    @Test
    fun `unknown sections and structured fields are kept in extras`() {
        val d = detail()
        assertEquals("Unbekannter Inhalt der nicht verloren gehen darf.", d.extraFields["Un abschnitt den wir nicht kennen"])
        assertEquals("Luxembourg", d.extraFields["Lieu"])
        assertEquals("A1", d.extraFields["Groupe de traitement"])
    }

    @Test
    fun `a page without any known section does not throw`() {
        val d = parser.parse(Jsoup.parse("<html><body><div>nichts</div></body></html>", "https://govjobs.public.lu/"))
        assertTrue(d.isEmpty() || d.warnings.isNotEmpty())
    }
}
