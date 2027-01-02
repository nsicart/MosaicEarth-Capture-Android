package app.mosaicearth.capture

import app.mosaicearth.capture.i18n.Language
import app.mosaicearth.capture.i18n.Report
import app.mosaicearth.capture.local_training.LocalRun
import org.junit.Assert.*
import org.junit.Test
import java.util.Locale

class LanguageTest {
    @Test fun resolvesScriptAndSystemFallback() {
        for (tag in listOf("zh", "zh-CN", "zh-SG", "zh-Hans", "zh-Hans-TW")) {
            assertEquals(tag, Language.SIMPLIFIED, Language.resolve(Locale.forLanguageTag(tag)))
        }
        for (tag in listOf("en", "fr", "ca", "zh-TW", "zh-Hant", "zh-HK", "zh-MO", "zh-Hant-CN")) {
            assertEquals(tag, Language.ENGLISH, Language.resolve(Locale.forLanguageTag(tag)))
        }
    }

    @Test fun preservesExistingRunAndCloudState() {
        for (stage in listOf("Preparat", "Carregant el conjunt", "Entrenant")) {
            val run = LocalRun("run", stage, 35, 300, 0)
            assertTrue(run.active)
            assertEquals(stage, Report.decode(stage)?.first?.wire)
        }
        val done = "Gaussian Splat desat (300 iteracions)"
        assertTrue(Report.TRAINING_DONE.matches(done))
        assertFalse(LocalRun("run", done, 300, 300, 0).active)
        assertEquals(Report.CLOUD_READY, Report.decode("Resultat aprovat i descarregat")?.first)
        assertEquals(Report.NATIVE_SFM, Report.decode("Registrant càmeres (SfM)")?.first)
        assertEquals(Report.NATIVE_CV, Report.decode("OpenCV error: failure")?.first)
        assertNull(Report.decode("Entrenant", model = true))
    }

    @Test fun roundTripsEveryStatusWithoutInterpretingArguments() {
        for (item in Report.entries) {
            val args = Regex("@[1-9]").findAll(item.wire).mapIndexed { i, _ -> "value $i" }.toList()
            val event = item.encode(*args.toTypedArray())
            val decoded = Report.decode(event)
            assertEquals(item.name, item, decoded?.first)
            assertEquals(item.name, args, decoded?.second)
        }
        val title = "Test: 100% @1\n测量"
        val value = Report.POINT_MODEL.encode(title, 129)
        assertEquals(listOf(title, "129"), Report.decode(value, model = true)?.second)
    }
}
