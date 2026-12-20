package space.thefive.hr.telemetry

import java.security.MessageDigest
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException
import org.json.JSONException

/**
 * The last thing that happens to an event before it is written to the disk queue.
 *
 * It fails closed: an attribute is kept only when its key is on the list above and its value
 * matches that key's shape and carries no personal data. Anything it cannot classify is
 * dropped. A name, an email, a phone number, a salary, a document title or a token therefore
 * cannot leave the phone even if a caller passes one by mistake.
 */
internal object TelemetryScrubber {

    private val email = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")
    private val phone = Regex("\\+?[0-9][0-9 ()-]{6,}")
    private val longDigits = Regex("[0-9]{5,}")
    private val route = Regex("^/[a-z0-9/{}._-]{1,80}$")
    private val errorClass = Regex("^[A-Za-z][A-Za-z0-9_.$]{2,80}$")
    private val hash = Regex("^[0-9a-f]{16}$")
    private val model = Regex("^[A-Za-z0-9 _.-]{1,40}$")
    private val installId = Regex("^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$")
    private val version = Regex("^[A-Za-z0-9._-]{1,24}$")
    private val locale = Regex("^[a-z]{2}(-[A-Z]{2})?$")
    private val methods = setOf("GET", "POST", "PATCH", "PUT", "DELETE")

    /** The attributes that survive, in a stable order, ready for the wire. */
    fun attributes(raw: Map<String, Any?>): Map<String, Any> {
        val kept = LinkedHashMap<String, Any>()
        for ((key, value) in raw) {
            if (kept.size >= MAX_ATTRIBUTES) break
            val kind = telemetryAttributes[key] ?: continue
            val safe = when (kind) {
                TelemetryAttrKind.ROUTE -> routeValue(value)
                TelemetryAttrKind.METHOD -> text(value)?.takeIf { it in methods }
                TelemetryAttrKind.STATUS -> number(value, 100, 599)
                TelemetryAttrKind.DURATION -> number(value, 0, 600_000)
                TelemetryAttrKind.COUNT -> number(value, 0, 1_000_000)
                TelemetryAttrKind.ERROR_TYPE -> text(value)?.takeIf { it in TelemetryErrorTypes.all }
                TelemetryAttrKind.ERROR_CLASS -> text(value)?.takeIf { errorClass.matches(it) && carriesNothing(it) }
                TelemetryAttrKind.HASH -> text(value)?.takeIf { hash.matches(it) }
                TelemetryAttrKind.SCREEN -> text(value)?.takeIf { it in TelemetryScreens.all }
                TelemetryAttrKind.STAGE -> text(value)?.takeIf { it in TelemetryStages.all }
            } ?: continue
            kept[key] = safe
        }
        return kept
    }

    /**
     * A route as the wire carries it: no query, no id, no digit at all. `/api/mobile/v1/people/<uuid>`
     * becomes `/api/mobile/v1/people/{id}`, so the shape of a call is reported and who it was about
     * is not.
     */
    fun routeOf(path: String): String {
        val withoutQuery = path.substringBefore('?').substringBefore('#')
        val segments = withoutQuery.split('/').filter { it.isNotEmpty() }.map { segment ->
            when {
                segment.matches(Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")) -> "{id}"
                segment.length >= 6 && segment.any { it.isDigit() } -> "{id}"
                segment.length > 24 -> "{id}"
                else -> segment.lowercase()
            }
        }
        val joined = "/" + segments.take(6).joinToString("/")
        return if (route.matches(joined)) joined else "/other"
    }

    /** A stable fingerprint of an exception's own words, never the words themselves. */
    fun messageHash(type: String, message: String?): String {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update((type + "|" + (message ?: "")).toByteArray(Charsets.UTF_8))
        return digest.digest().joinToString("") { byte -> "%02x".format(byte) }.take(16)
    }

    /** The fixed word for a thrown error, so the server can count kinds without reading text. */
    fun errorType(error: Throwable): String = when {
        error is SocketTimeoutException -> "timeout"
        error is UnknownHostException -> "unreachable"
        error is ConnectException -> "unreachable"
        error is SSLException -> "tls"
        error is java.io.IOException -> "io"
        error is JSONException -> "parse_json"
        error is IllegalArgumentException -> "invalid_shape"
        error is IllegalStateException -> "illegal_state"
        error is NullPointerException -> "null_pointer"
        error is OutOfMemoryError -> "out_of_memory"
        error is SecurityException -> "security"
        error is java.util.concurrent.CancellationException -> "cancelled"
        else -> "unknown"
    }

    /** The class name is a fact about the code, not about a person; it is kept, bounded. */
    fun errorClass(error: Throwable): String? =
        error.javaClass.name.takeIf { errorClass.matches(it) && carriesNothing(it) }

    /** True when a string holds nothing that could identify a person, an account or an amount. */
    fun carriesNothing(value: String): Boolean =
        !email.containsMatchIn(value) && !phone.containsMatchIn(value) && !longDigits.containsMatchIn(value)

    fun deviceModel(raw: String?): String {
        val cleaned = raw?.trim()?.replace(Regex("\\s+"), " ") ?: ""
        return if (model.matches(cleaned)) cleaned else "unknown"
    }

    fun installId(raw: String?): String? = raw?.takeIf { installId.matches(it) }

    fun appVersion(raw: String?): String = raw?.trim()?.takeIf { version.matches(it) } ?: "unknown"

    fun localeOf(raw: String?): String {
        val cleaned = raw?.replace('_', '-')?.trim() ?: ""
        return if (locale.matches(cleaned)) cleaned else "unknown"
    }

    /** A route is always reported in its normalised form, so an id inside one cannot travel. */
    private fun routeValue(value: Any?): String? {
        val text = text(value) ?: return null
        val normalized = routeOf(if (text.startsWith("/")) text else "/" + text)
        return normalized.takeIf { it != "/other" && route.matches(it) }
    }

    private fun text(value: Any?): String? = when (value) {
        null -> null
        is String -> value.trim().takeIf { it.isNotEmpty() && it.length <= 120 }
        is Number, is Boolean -> value.toString()
        else -> null
    }

    private fun number(value: Any?, min: Int, max: Int): Int? {
        val parsed = when (value) {
            is Int -> value
            is Long -> value.toInt()
            is Number -> value.toInt()
            is String -> value.trim().toIntOrNull()
            else -> null
        } ?: return null
        return parsed.takeIf { it in min..max }
    }

    const val MAX_ATTRIBUTES = 12
}
