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
        for (tag in listOf("zh-TW", "zh-Hant", "zh-HK", "zh-MO", "zh-Hant-CN")) {
            assertEquals(tag, Language.TRADITIONAL, Language.resolve(Locale.forLanguageTag(tag)))
        }
        for (tag in listOf("en", "ca", "qu", "eo")) {
            assertEquals(tag, Language.ENGLISH, Language.resolve(Locale.forLanguageTag(tag)))
        }
        assertEquals(Language.JAPANESE, Language.resolve(Locale.forLanguageTag("ja-JP")))
        assertEquals(Language.KOREAN, Language.resolve(Locale.forLanguageTag("ko-KR")))
        assertEquals(Language.SPANISH, Language.resolve(Locale.forLanguageTag("es-MX")))
        assertEquals(Language.FRENCH, Language.resolve(Locale.forLanguageTag("fr-CA")))
        assertEquals(Language.GERMAN, Language.resolve(Locale.forLanguageTag("de-AT")))
        assertEquals(Language.PORTUGUESE, Language.resolve(Locale.forLanguageTag("pt")))
        assertEquals(Language.PORTUGUESE, Language.resolve(Locale.forLanguageTag("pt-BR")))
        assertEquals(Language.RUSSIAN, Language.resolve(Locale.forLanguageTag("ru-RU")))
        assertEquals(Language.ARABIC, Language.resolve(Locale.forLanguageTag("ar-EG")))
        assertEquals(Language.HINDI, Language.resolve(Locale.forLanguageTag("hi-IN")))
        assertEquals(Language.INDONESIAN, Language.resolve(Locale.forLanguageTag("id-ID")))
        assertEquals(Language.VIETNAMESE, Language.resolve(Locale.forLanguageTag("vi-VN")))
        assertEquals(Language.TURKISH, Language.resolve(Locale.forLanguageTag("tr-TR")))
        assertEquals(Language.ITALIAN, Language.resolve(Locale.forLanguageTag("it-IT")))
        assertEquals(Language.THAI, Language.resolve(Locale.forLanguageTag("th-TH")))
        assertEquals(Language.POLISH, Language.resolve(Locale.forLanguageTag("pl-PL")))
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
