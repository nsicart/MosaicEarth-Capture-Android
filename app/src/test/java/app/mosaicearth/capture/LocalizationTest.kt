package app.mosaicearth.capture

import app.mosaicearth.capture.cloud_processing.CloudJob
import app.mosaicearth.capture.local_training.LocalRun
import app.mosaicearth.capture.localization.AppLanguage
import app.mosaicearth.capture.localization.StoredMessage
import app.mosaicearth.capture.localization.message
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class LocalizationTest {
    private val res = File("src/main/res")
    private val placeholder = Regex("""%\d+\$[\d.]*[a-z]""")

    private fun elements(path: String): List<Element> {
        val root = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File(res, path)).documentElement
        return (0 until root.childNodes.length).mapNotNull { root.childNodes.item(it) as? Element }
    }

    private fun strings(folder: String) = elements("$folder/strings.xml")
        .filter { it.tagName == "string" }
        .associate { it.getAttribute("name") to it.textContent }

    private fun plurals(folder: String) = elements("$folder/strings.xml")
        .filter { it.tagName == "plurals" }
        .associate { plural ->
            val items = plural.getElementsByTagName("item")
            plural.getAttribute("name") to (0 until items.length).map { (items.item(it) as Element).getAttribute("quantity") }
        }

    @Test
    fun translationsHaveTheSameKeysAndPlaceholders() {
        val base = strings("values")
        for (folder in listOf("values-en", "values-pl")) {
            val translated = strings(folder)
            assertEquals(folder, base.keys, translated.keys)
            for ((key, text) in base) {
                fun found(value: String) = placeholder.findAll(value).map { it.value }.sorted().toList()
                assertEquals("$folder/$key", found(text), found(translated.getValue(key)))
                assertTrue("$folder/$key", translated.getValue(key).isNotBlank())
            }
            assertEquals(folder, plurals("values").keys, plurals(folder).keys)
        }
        for ((key, quantities) in plurals("values-pl")) {
            assertEquals(key, listOf("one", "few", "many", "other"), quantities)
        }
    }

    @Test
    fun viewerTranslationsHaveTheSameKeys() {
        val source = File("../viewer-web/strings.js").readText()
        val keys = Regex("""(?ms)^ {4}(\w\w): \{(.*?)^ {4}\}""").findAll(source).associate { block ->
            block.groupValues[1] to Regex("""(?m)^ {8}(\w+):""").findAll(block.groupValues[2]).map { it.groupValues[1] }.toList()
        }
        assertEquals(setOf("ca", "en", "pl"), keys.keys)
        assertTrue(keys.getValue("ca").isNotEmpty())
        assertEquals(keys["ca"], keys["en"])
        assertEquals(keys["ca"], keys["pl"])
    }

    @Test
    fun selectorMatchesTheLanguagesDeclaredToAndroid() {
        val declared = elements("xml/locales_config.xml").map { it.getAttribute("android:name") }
        assertEquals(declared, AppLanguage.entries.mapNotNull { it.tag })
        assertEquals(AppLanguage.POLISH, AppLanguage.fromTag("pl"))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromTag("de"))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromTag(null))
    }

    @Test
    fun storedMessagesFollowTheCurrentLanguage() {
        val nested = StoredMessage.encode("cloud", emptyList())
        val stored = StoredMessage.encode("done", listOf(3, "a \"quoted\" [title]", listOf(nested, nested)))
        fun show(language: Map<String, String>) =
            StoredMessage.resolve(stored) { name, args -> language[name]?.format(*args) }

        assertEquals(
            "3 done: a \"quoted\" [title] (cloud, cloud)",
            show(mapOf("done" to "%1\$d done: %2\$s (%3\$s)", "cloud" to "cloud")),
        )
        assertEquals(
            "Gotowe a \"quoted\" [title] (chmura, chmura): 3",
            show(mapOf("done" to "Gotowe %2\$s (%3\$s): %1\$d", "cloud" to "chmura")),
        )
        assertEquals(stored, show(emptyMap()))
    }

    @Test
    fun textSavedByEarlierVersionsIsKept() {
        for (text in listOf("Entrenant", "", "@str", "@str[broken", "@str[]")) {
            assertEquals(text, StoredMessage.resolve(text) { _, _ -> error("Not a stored message") })
        }
    }

    @Test
    fun runStateDoesNotDependOnTheLanguage() {
        fun run(stage: String) = LocalRun("id", stage, 0, updated = 0)
        assertTrue(run(message(R.string.training_running)).active)
        assertTrue(run("Entrenant").active)
        assertFalse(run(message(R.string.training_done, 1500)).active)
        assertTrue(run(message(R.string.training_done, 1500)).saved)
        assertTrue(run("Gaussian Splat desat (1500 iteracions)").saved)
        assertFalse(run(message(R.string.training_interrupted)).saved)

        fun job(status: String) = CloudJob("id", "project", "owner", "{}", 0, 0, status = status)
        assertTrue(job(message(R.string.cloud_status_ready)).resultReady)
        assertTrue(job("Resultat aprovat i descarregat").resultReady)
        assertFalse(job(message(R.string.cloud_status_failed)).resultReady)
    }
}
