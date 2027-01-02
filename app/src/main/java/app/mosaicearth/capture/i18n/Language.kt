package app.mosaicearth.capture.i18n

import android.app.LocaleManager
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import android.util.AtomicFile
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Language
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import app.mosaicearth.capture.R
import app.mosaicearth.capture.ui.MosaicColors
import java.io.File
import java.util.Locale

internal enum class Language(val tag: String, @StringRes val title: Int) {
    SYSTEM("", R.string.language_system),
    ENGLISH("en", R.string.language_en),
    SIMPLIFIED("zh-CN", R.string.language_zh_cn),
    TRADITIONAL("zh-TW", R.string.language_zh_tw),
    JAPANESE("ja", R.string.language_ja),
    KOREAN("ko", R.string.language_ko),
    SPANISH("es", R.string.language_es),
    FRENCH("fr", R.string.language_fr),
    GERMAN("de", R.string.language_de),
    PORTUGUESE("pt-BR", R.string.language_pt_br),
    RUSSIAN("ru", R.string.language_ru),
    ARABIC("ar", R.string.language_ar),
    HINDI("hi", R.string.language_hi),
    INDONESIAN("id", R.string.language_id),
    VIETNAMESE("vi", R.string.language_vi),
    TURKISH("tr", R.string.language_tr),
    ITALIAN("it", R.string.language_it),
    THAI("th", R.string.language_th),
    POLISH("pl", R.string.language_pl);

    companion object {
        private val byLanguage = mapOf(
            "en" to ENGLISH,
            "ja" to JAPANESE,
            "ko" to KOREAN,
            "es" to SPANISH,
            "fr" to FRENCH,
            "de" to GERMAN,
            "pt" to PORTUGUESE,
            "ru" to RUSSIAN,
            "ar" to ARABIC,
            "hi" to HINDI,
            "id" to INDONESIAN,
            "vi" to VIETNAMESE,
            "tr" to TURKISH,
            "it" to ITALIAN,
            "th" to THAI,
            "pl" to POLISH,
        )

        fun resolve(locale: Locale): Language {
            if (locale.language == "zh") {
                val traditional = locale.script.startsWith("Hant") ||
                    (locale.script.isEmpty() && locale.country in setOf("TW", "HK", "MO"))
                return if (traditional) TRADITIONAL else SIMPLIFIED
            }
            return byLanguage[locale.language] ?: ENGLISH
        }
    }
}

// Before API 33 the isolated Brush process must see changes too. SharedPreferences
// caches per process, so use one atomic file with the main activity as sole writer.
private val Context.languageFile get() = AtomicFile(File(noBackupFilesDir, "app-language"))

internal fun Context.languagePreference(): Language {
    if (Build.VERSION.SDK_INT >= 33) {
        val locales = getSystemService(LocaleManager::class.java).applicationLocales
        return if (locales.isEmpty) Language.SYSTEM else Language.resolve(locales[0])
    }
    val tag = runCatching { languageFile.readFully().decodeToString() }.getOrNull()
    return Language.entries.find { it.tag == tag } ?: Language.SYSTEM
}

internal fun Context.selectLanguage(language: Language) {
    if (Build.VERSION.SDK_INT >= 33) {
        getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.forLanguageTags(language.tag)
    } else {
        val file = languageFile
        val stream = file.startWrite()
        try {
            stream.write(language.tag.toByteArray())
            file.finishWrite(stream)
        } catch (e: Exception) {
            file.failWrite(stream)
            throw e
        }
    }
}

private fun Context.effectiveLanguage(selected: Language): Language {
    if (selected != Language.SYSTEM) return selected
    val locales = if (Build.VERSION.SDK_INT >= 33) {
        getSystemService(LocaleManager::class.java).systemLocales
    } else resources.configuration.locales
    return Language.resolve(locales[0])
}

private fun Context.localized(language: Language): Resources {
    val override = Configuration().apply { setLocale(Locale.forLanguageTag(language.tag)) }
    return createConfigurationContext(override).resources
}

// Resolve afresh for each foreground notification, including those sent by :brush.
internal val Context.uiResources: Resources
    get() = applicationContext.run { localized(effectiveLanguage(languagePreference())) }

private class LanguageContext(base: Context, initial: Resources) : ContextWrapper(base) {
    var current by mutableStateOf(initial)
    override fun getResources(): Resources = current
}

private val LocalChoice = compositionLocalOf { Language.SYSTEM }
private val LocalChoose = compositionLocalOf<(Language) -> Unit> { {} }

@Composable
internal fun ProvideLanguage(content: @Composable () -> Unit) {
    val base = LocalContext.current
    val configuration = LocalConfiguration.current
    var choice by remember(configuration) { mutableStateOf(base.languagePreference()) }
    val language = base.effectiveLanguage(choice)
    val resources = remember(base, language, configuration) { base.localized(language) }
    // CameraX uses remember(context) for its PreviewView. Keep that identity across
    // locale changes, and invalidate only readers of the localized resources.
    val context = remember(base) { LanguageContext(base, resources) }
    SideEffect { context.current = resources }
    val choose: (Language) -> Unit = { value ->
        if (choice != value) {
            base.selectLanguage(value)
            choice = value
        }
    }
    val direction = if (resources.configuration.layoutDirection == android.view.View.LAYOUT_DIRECTION_RTL) {
        LayoutDirection.Rtl
    } else {
        LayoutDirection.Ltr
    }
    CompositionLocalProvider(
        LocalChoice provides choice,
        LocalChoose provides choose,
        LocalConfiguration provides Configuration(resources.configuration),
        LocalContext provides context,
        LocalLayoutDirection provides direction,
        content = content,
    )
}

@Composable
internal fun LanguageMenu() {
    var open by remember { mutableStateOf(false) }
    val choice = LocalChoice.current
    val choose = LocalChoose.current
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Default.Language, stringResource(R.string.language), tint = MosaicColors.Lime)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Language.entries.forEach { value ->
                DropdownMenuItem(
                    text = { Text(stringResource(value.title)) },
                    trailingIcon = {
                        if (choice == value) Icon(Icons.Default.Check, stringResource(R.string.language_selected))
                    },
                    onClick = {
                        open = false
                        choose(value)
                    }
                )
            }
        }
    }
}
