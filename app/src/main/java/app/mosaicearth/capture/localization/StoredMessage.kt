package app.mosaicearth.capture.localization

import androidx.annotation.StringRes
import org.json.JSONArray
import org.json.JSONException

/**
 * Statuses are written to disk or kept in long-lived state, so they can outlive a language change.
 * They are stored as a resource name plus arguments and turned into text only when displayed.
 */
internal object StoredMessage {
    private const val PREFIX = "@str"

    fun encode(name: String, args: List<Any?>): String =
        PREFIX + JSONArray().put(name).apply {
            args.forEach { put(if (it is List<*>) JSONArray(it) else it) }
        }

    fun name(text: String): String? = parse(text)?.optString(0)

    /** Plain text, such as statuses saved by earlier versions, is returned unchanged. */
    fun resolve(text: String, lookup: (name: String, args: Array<Any?>) -> String?): String {
        val json = parse(text) ?: return text
        val args = Array(json.length() - 1) { resolveArgument(json.opt(it + 1), lookup) }
        return lookup(json.optString(0), args) ?: text
    }

    private fun resolveArgument(value: Any?, lookup: (String, Array<Any?>) -> String?): Any? = when (value) {
        is String -> resolve(value, lookup)
        is JSONArray -> (0 until value.length()).joinToString(", ") {
            resolveArgument(value.opt(it), lookup).toString()
        }
        else -> value
    }

    private fun parse(text: String): JSONArray? {
        if (!text.startsWith("$PREFIX[")) return null
        return try {
            JSONArray(text.removePrefix(PREFIX)).takeIf { it.length() > 0 }
        } catch (_: JSONException) {
            null
        }
    }
}

/**
 * Creates a language-neutral status to store. Arguments may be other messages or lists of them.
 * Show it with [localized].
 */
fun message(@StringRes id: Int, vararg args: Any?): String =
    StoredMessage.encode(Strings.name(id), args.toList())

/** Text of a status created with [message], in the current language. */
fun String.localized(): String = StoredMessage.resolve(this, Strings::find)

fun String.isMessage(@StringRes id: Int): Boolean = StoredMessage.name(this) == Strings.name(id)
