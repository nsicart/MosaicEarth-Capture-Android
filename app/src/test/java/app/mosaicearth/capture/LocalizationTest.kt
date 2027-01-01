package app.mosaicearth.capture

import app.mosaicearth.capture.cloud_processing.CloudJob
import app.mosaicearth.capture.local_training.LocalRun
import app.mosaicearth.capture.localization.StoredMessage
import app.mosaicearth.capture.localization.message
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalizationTest {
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
