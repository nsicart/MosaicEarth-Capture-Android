package app.mosaicearth.capture.localization

import android.annotation.SuppressLint
import android.content.Context
import androidx.annotation.StringRes
import app.mosaicearth.capture.R

/** Gives code without a Compose scope or an Android context access to the string resources. */
@SuppressLint("StaticFieldLeak") // Only ever holds a context derived from the application.
internal object Strings {
    @Volatile
    private var context: Context? = null

    fun init(applicationContext: Context) {
        context = applicationContext
    }

    fun get(@StringRes id: Int, args: Array<out Any?>): String {
        // Plain JVM unit tests have no Android context.
        val current = context ?: return "string/$id"
        return if (args.isEmpty()) current.getString(id) else current.getString(id, *args)
    }

    /** Resource names, unlike ids, stay valid across app updates. */
    fun name(@StringRes id: Int): String = context?.resources?.getResourceEntryName(id) ?: "string/$id"

    @SuppressLint("DiscouragedApi") // Stored messages refer to resources by name.
    fun find(name: String, args: Array<Any?>): String? {
        val current = context ?: return null
        // Differs from the package name in builds that have an application id suffix.
        val resourcePackage = current.resources.getResourcePackageName(R.string.language_tag)
        val id = current.resources.getIdentifier(name, "string", resourcePackage)
        return if (id == 0) null else get(id, args)
    }
}

/** Resolves [id] outside composables. Prefer `stringResource` in Compose code. */
fun tr(@StringRes id: Int, vararg args: Any?): String = Strings.get(id, args)
