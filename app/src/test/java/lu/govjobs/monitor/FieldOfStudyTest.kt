package lu.govjobs.monitor

import lu.govjobs.monitor.domain.FieldOfStudy
import lu.govjobs.monitor.domain.FieldOfStudy.GENERAL_BACHELOR
import lu.govjobs.monitor.domain.FieldOfStudy.GENERAL_DAP
import lu.govjobs.monitor.domain.FieldOfStudy.GENERAL_DAP_OR_5_YEARS
import lu.govjobs.monitor.domain.FieldOfStudy.GENERAL_MASTER
import lu.govjobs.monitor.domain.FieldOfStudy.GENERAL_SECONDARY
import lu.govjobs.monitor.domain.FieldOfStudy.NONE_REQUIRED
import lu.govjobs.monitor.domain.FieldOfStudy.OPEN
import lu.govjobs.monitor.domain.FieldOfStudy.OTHER
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Runs the classifier over every distinct "Niveau d’études"/"Diplômes" text that was online on
 * GovJobs on 28.10.2026 (126 texts from 310 offers).
 */
class FieldOfStudyTest {

    private val law = "Rechtswissenschaften"
    private val eco = "Wirtschaftswissenschaften"
    private val fin = "Finanzen, Rechnungswesen & Audit"
    private val mgmt = "Management & Betriebswirtschaft"
    private val pol = "Politikwissenschaft, Verwaltung & Internationales"
    private val psy = "Psychologie"
    private val ped = "Pädagogik & Bildungswissenschaften"
    private val soc = "Sozialwissenschaften"
    private val hist = "Geschichte"
    private val comm = "Kommunikation & Journalismus"
    private val it = "Informatik & Data Science"
    private val tel = "Telekommunikation & Netzwerke"
    private val eng = "Ingenieurwesen & Technik"
    private val math = "Mathematik, Statistik & Physik"
    private val nat = "Naturwissenschaften & Umwelt"
    private val med = "Medizin & Gesundheit"
    private val arch = "Archiv, Bibliothek & Dokumentation"
    private val geo = "Geografie & Raumplanung"
    private val craft = "Handwerk & Kfz-Technik"
    private val garden = "Gartenbau, Land- & Forstwirtschaft"

    private val std = "Vous êtes titulaire d’un grade ou diplôme délivré par un établissement d’enseignement " +
        "supérieur reconnu par l’État du siège de l’établissement et sanctionnant l’accomplissement avec succès d’un "
    private val sec = "Vous êtes détenteur soit d’un diplôme de fin d’études secondaires (classiques ou générales), " +
        "soit d’un diplôme de technicien, soit d’un brevet de maîtrise, soit d’un certificat sanctionnant des " +
        "études reconnues équivalentes."

    private fun expand(t: String) = t
        .replace("«STD»", std)
        .replace("«SEC»", sec)
        .replace("«AUT»", "Vous disposez de l’autorisation d’exercer la profession.")
        .replace(Regex("«N(\\d)»")) {
            "Le grade ou diplôme requis doit correspondre au moins au niveau ${it.groupValues[1]} " +
                "tel que défini par le Cadre luxembourgeois des qualifications."
        }

    /** (list level, expanded detail text) for every distinct real text. */
    private val rows: List<Pair<String, String>> by lazy {
        val json = checkNotNull(javaClass.classLoader!!.getResourceAsStream("govjobs_niveau_etudes_2026-10-28.json"))
            .bufferedReader().readText()
        Regex("\\[\"([^\"]*)\",\"([^\"]*)\"\\]").findAll(json).map { it.groupValues[1] to expand(it.groupValues[2]) }.toList()
    }

    private fun labelsFor(fragment: String): List<String> {
        val matches = rows.filter { it.second.contains(fragment) }
        assertEquals("Fragment muss genau einen echten Text treffen: $fragment", 1, matches.size)
        return FieldOfStudy.classify(matches.single().second, matches.single().first)
    }

    @Test
    fun `every label that can occur has a translated display text`() {
        val produced = rows.flatMap { (level, text) -> FieldOfStudy.classify(text, level) }.toSet() +
            listOf(FieldOfStudy.NO_INFO, FieldOfStudy.NOT_LOADED, FieldOfStudy.NONE_REQUIRED, FieldOfStudy.OTHER)
        val missing = produced - lu.govjobs.monitor.domain.FieldOfStudyLabels.keys
        assertTrue("No display text for $missing", missing.isEmpty())
    }

    @Test
    fun `fixture contains all distinct real texts`() {
        assertEquals(126, rows.size)
    }

    @Test
    fun `every real text gets a classification, only the two director rules stay unclassified`() {
        rows.forEach { (level, text) ->
            val labels = FieldOfStudy.classify(text, level)
            assertTrue("Keine Einordnung für: $text", labels.isNotEmpty())
            if (OTHER in labels) {
                assertTrue("Unerwartet nicht erkannt: $text", text.startsWith("Le directeur"))
            }
        }
        assertEquals(2, rows.count { OTHER in FieldOfStudy.classify(it.second, it.first) })
    }

    @Test
    fun `the example from the request is a general master`() {
        val text = "Vous êtes titulaire d’un grade ou diplôme délivré par un établissement d’enseignement " +
            "supérieur reconnu par l’État du siège de l’établissement et sanctionnant l’accomplissement avec " +
            "succès d’un master ou de son équivalent."
        assertEquals(listOf(GENERAL_MASTER), FieldOfStudy.classify(text))
        assertEquals(listOf(GENERAL_MASTER), labelsFor("${std}master ou de son équivalent."))
        assertEquals(listOf(GENERAL_BACHELOR), labelsFor("${std}bachelor ou de son équivalent."))
    }

    @Test
    fun `generic lower levels`() {
        assertEquals(listOf(GENERAL_SECONDARY), FieldOfStudy.classify(expand("«SEC» «N4»")))
        assertEquals(listOf(NONE_REQUIRED), labelsFor("Aucune formation particulière exigée."))
        assertEquals(listOf(NONE_REQUIRED), labelsFor("moins de 5 années"))
        assertEquals(listOf(NONE_REQUIRED), labelsFor("Être inscrit"))
        assertEquals(listOf(GENERAL_DAP), labelsFor("Vous avez : | obtenu un diplôme DAP."))
        assertEquals(listOf(GENERAL_DAP), labelsFor("(DAP) ou équivalent correspondant"))
        assertEquals(
            listOf(GENERAL_DAP_OR_5_YEARS),
            FieldOfStudy.classify(rows.first { it.second.contains("Soit obtenu un diplôme DAP. |") }.second)
        )
    }

    @Test
    fun `open field and only preferred field`() {
        assertEquals(listOf(OPEN), labelsFor("en relation avec les missions précitées"))
        assertEquals(listOf(OPEN), labelsFor("domaine de spécialisation"))
        assertEquals(setOf(OPEN, soc), labelsFor("de tout autre master pertinent").toSet())
        // "de préférence" without a required field before it: any bachelor qualifies.
        assertEquals(setOf(GENERAL_BACHELOR, law, eco, fin), labelsFor("bachelor de préférence en droit").toSet())
        assertEquals(setOf(GENERAL_MASTER, arch), labelsFor("idéalement en gouvernance").toSet())
        // ...but here history is required, contemporary history only preferred.
        val history = labelsFor("master en histoire, de préférence")
        assertTrue(hist in history)
        assertFalse(GENERAL_MASTER in history)
        assertFalse("Folgesätze über Kenntnisse dürfen nicht zählen", nat in history)
        assertFalse(GENERAL_MASTER in labelsFor("master en droit de préférence en droit administratif"))
    }

    @Test
    fun `typical subjects`() {
        assertEquals(setOf(law, pol), labelsFor("master en droit ou sciences politiques").toSet())
        assertEquals(setOf(eco, geo, pol, law), labelsFor("de la géographie, de l’aménagement du territoire").toSet())
        assertEquals(listOf(psy), labelsFor("${std}master en psychologie ou de son équivalent. Le grade"))
        assertEquals(setOf(eco, fin, law), labelsFor("économie, commerce, finance, droit ou domaine connexe").toSet())
        assertEquals(setOf(tel, it, eng), labelsFor("master's degree in Telecommunications").toSet())
        assertEquals(listOf(med), labelsFor("Infirmier/ière (Niveau 4)"))
        assertEquals(listOf(ped), labelsFor("ingénierie de la formation, formation des adultes"))
        assertEquals(listOf(arch), labelsFor("archivistique, sciences de l’information"))
        assertEquals(setOf(nat, math, fin, eco), labelsFor("sciences (chimie, physique, etc.)").toSet())
        assertEquals(setOf(law, mgmt, eco, fin, pol), labelsFor("en achats, droits, gestion").toSet())
    }

    @Test
    fun `tricky phrases do not trigger the wrong subject`() {
        val data = labelsFor("data management, gouvernance des systèmes")
        assertEquals(setOf(it, math), data.toSet())
        val ict = labelsFor("technologies de l’information et de la communication")
        assertTrue(it in ict)
        assertFalse("TIC ist keine Kommunikationswissenschaft", comm in ict)
        assertFalse(mgmt in labelsFor("en sciences des données, en gestion des données"))
        assertFalse(eng in labelsFor("dans un domaine de la technique du bâtiment"))
    }

    @Test
    fun `alternatives open to any secondary diploma keep the generic label`() {
        assertEquals(setOf(GENERAL_SECONDARY, garden, nat), labelsFor("paysagiste-pépiniériste").toSet())
        val mechanic = labelsFor("technicien en mécanique")
        assertTrue(GENERAL_SECONDARY in mechanic)
        assertTrue(craft in mechanic)
        val locksmith = labelsFor("DAP en serrurerie")
        assertEquals(setOf(GENERAL_DAP_OR_5_YEARS, craft), locksmith.toSet())
    }

    @Test
    fun `missing text falls back to the list level`() {
        assertEquals(listOf(FieldOfStudy.NO_INFO), FieldOfStudy.classify(null, "Bachelor"))
        assertEquals(listOf(NONE_REQUIRED), FieldOfStudy.classify("", "Aucune formation particulière exigée"))
    }

    @Test
    fun `generic labels come first in the filter`() {
        val sorted = FieldOfStudy.sortLabels(listOf(law, FieldOfStudy.NOT_LOADED, GENERAL_BACHELOR, eco, GENERAL_MASTER, OPEN))
        assertEquals(listOf(GENERAL_MASTER, GENERAL_BACHELOR, OPEN, law, eco, FieldOfStudy.NOT_LOADED), sorted)
    }
}
