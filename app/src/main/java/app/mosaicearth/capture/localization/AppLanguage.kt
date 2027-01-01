package app.mosaicearth.capture.localization

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import androidx.annotation.RequiresApi
import androidx.core.content.edit

/** Languages the user can pick. Keep in sync with `res/xml/locales_config.xml`. */
enum class AppLanguage(val tag: String?, val displayName: String?) {
    SYSTEM(null, null),
    CATALAN("ca", "Català"),
    ENGLISH("en", "English"),
    POLISH("pl", "Polski");

    companion object {
        private const val PREFERENCES = "language"
        private const val KEY = "tag"

        fun current(context: Context): AppLanguage {
            val tag = if (Build.VERSION.SDK_INT >= 33) {
                localeManager(context).applicationLocales.takeUnless { it.isEmpty }?.get(0)?.language
            } else {
                preferences(context).getString(KEY, null)
            }
            return fromTag(tag)
        }

        internal fun fromTag(tag: String?): AppLanguage = entries.firstOrNull { it.tag == tag } ?: SYSTEM

        /** Changes the language and recreates [activity]. Android 13+ also shows it in the system settings. */
        fun select(activity: Activity, language: AppLanguage) {
            if (language == current(activity)) return
            if (Build.VERSION.SDK_INT >= 33) {
                store(activity, language)
            } else {
                preferences(activity).edit { putString(KEY, language.tag) }
                Strings.init(wrap(activity.applicationContext))
                activity.recreate()
            }
        }

        /** Applies the choice made in the app on Android 12 and older. */
        fun wrap(context: Context): Context {
            if (Build.VERSION.SDK_INT >= 33) return context
            val tag = current(context).tag ?: return context
            val configuration = Configuration().apply { setLocales(LocaleList.forLanguageTags(tag)) }
            return context.createConfigurationContext(configuration)
        }

        /** Hands a choice made before an upgrade to Android 13 over to the system. */
        fun migrate(context: Context) {
            if (Build.VERSION.SDK_INT < 33) return
            val stored = preferences(context).getString(KEY, null) ?: return
            if (localeManager(context).applicationLocales.isEmpty) store(context, fromTag(stored))
            preferences(context).edit { remove(KEY) }
        }

        @RequiresApi(33)
        private fun store(context: Context, language: AppLanguage) {
            localeManager(context).applicationLocales = LocaleList.forLanguageTags(language.tag.orEmpty())
        }

        @RequiresApi(33)
        private fun localeManager(context: Context) = context.getSystemService(LocaleManager::class.java)

        private fun preferences(context: Context) =
            context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
    }
}
