package lu.govjobs.monitor

import lu.govjobs.monitor.data.export.ExportManager
import lu.govjobs.monitor.i18n.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Checks the eleven interface languages on the resource files themselves: every language has every
 * text, with the same placeholders, and nothing is left untranslated by accident.
 */
class LocalizationTest {

    private val resDir: File = listOf("src/main/res", "app/src/main/res").map(::File).first { it.isDirectory }

    private fun strings(folder: String): Map<String, String> {
        val file = File(resDir, "$folder/strings.xml")
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val nodes = doc.getElementsByTagName("string")
        return (0 until nodes.length).associate { i ->
            val n = nodes.item(i)
            n.attributes.getNamedItem("name").nodeValue to n.textContent
        }
    }

    private val placeholder = Regex("%(\\d+\\$)?[ds]")
    private fun placeholders(text: String) = placeholder.findAll(text).map { it.value }.sorted().toList()

    private val folders = AppLanguage.entries.associateWith { if (it == AppLanguage.DE) "values" else "values-${it.tag}" }

    @Test
    fun `there are exactly eleven languages in the required order`() {
        assertEquals(
            listOf("de", "en", "zh", "hi", "es", "fr", "ar", "bn", "pt", "ru", "ur"),
            AppLanguage.entries.map { it.tag }
        )
    }

    @Test
    fun `every language has every text with the same placeholders`() {
        val base = strings("values")
        assertTrue(base.size > 250)
        folders.forEach { (language, folder) ->
            val other = strings(folder)
            assertEquals("Keys of $language", base.keys, other.keys)
            base.forEach { (key, text) ->
                assertEquals("Placeholders of $key in $language", placeholders(text), placeholders(other.getValue(key)))
                assertTrue("Empty text $key in $language", other.getValue(key).isNotBlank())
            }
        }
    }

    @Test
    fun `non-latin languages are really translated`() {
        val english = strings("values-en")
        listOf(AppLanguage.ZH, AppLanguage.HI, AppLanguage.AR, AppLanguage.BN, AppLanguage.RU, AppLanguage.UR).forEach { lang ->
            val texts = strings(folders.getValue(lang))
            val same = texts.count { (key, value) -> value == english[key] && value.any { it.isLetter() } }
            // Only a handful of names such as "GovJobs", "TXT", "PDF" or "Scan: %1$s" may stay identical.
            assertTrue("$lang has $same untranslated texts", same < 12)
        }
    }

    @Test
    fun `export file names stay ascii`() {
        assertEquals("Geaendert", ExportManager.fileKind("CHANGED", AppLanguage.DE))
        assertEquals("Changed", ExportManager.fileKind("CHANGED", AppLanguage.EN))
        AppLanguage.entries.forEach { lang ->
            listOf("NEW", "CHANGED", "REAPPEARED", "REMOVED", "ALL", "FAVORITES", "LOG").forEach { kind ->
                assertTrue(ExportManager.fileKind(kind, lang).all { it in 'A'..'Z' || it in 'a'..'z' })
            }
        }
    }
}
