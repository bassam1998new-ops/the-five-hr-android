package space.thefive.hr.telemetry

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import org.json.JSONObject

/**
 * The fixed vocabulary the phone may report. Everything here is closed on purpose: a name,
 * a screen or an attribute key that is not on these lists is dropped on the device, and the
 * receiving route refuses it too. Nothing free-form travels: no messages, no identifiers,
 * no business figures.
 */
internal object TelemetryNames {
    const val APP_START = "app_start"
    const val SCREEN_FAILED = "screen_failed"
    const val CRASH = "crash"
    const val NETWORK_FAILED = "network_failed"
    const val NETWORK_SLOW = "network_slow"
    const val PARSE_FAILED = "parse_failed"
    const val AUTH_FAILED = "auth_failed"
    const val QUEUE_DROPPED = "queue_dropped"
    const val SESSION_REJECTED = "session_rejected"

    val all: Set<String> = setOf(
        APP_START, SCREEN_FAILED, CRASH, NETWORK_FAILED, NETWORK_SLOW, PARSE_FAILED,
        AUTH_FAILED, QUEUE_DROPPED, SESSION_REJECTED,
    )
}

internal object TelemetryScreens {
    val all: Set<String> = setOf(
        "app", "entry", "home", "people", "person", "person_edit", "documents", "attendance",
        "attendance_day", "attendance_setup", "attendance_requests", "checkin", "checkin_help",
        "leave", "leave_history", "approvals", "payroll", "payroll_run", "payroll_hr", "payslips",
        "hiring", "hiring_candidate", "hiring_roles", "teams", "team_messages", "dina",
        "dina_hub", "dina_automations", "dina_knowledge", "dina_files", "dina_daybook",
        "admin", "admin_area", "account", "notifications", "requests", "workplace",
        "workplace_search", "workplace_setup", "profile", "other",
    )
}

internal object TelemetryErrorTypes {
    val all: Set<String> = setOf(
        "timeout", "unreachable", "tls", "io", "http_4xx", "http_5xx", "parse_json",
        "invalid_shape", "illegal_state", "null_pointer", "out_of_memory", "security",
        "cancelled", "unknown",
    )
}

internal object TelemetryStages {
    val all: Set<String> = setOf(
        "app_start", "sign_in", "refresh", "mfa", "sign_out", "config", "session", "buffer", "flush",
    )
}

internal enum class TelemetryLevel(val wire: String) {
    DEBUG("debug"), INFO("info"), WARN("warn"), ERROR("error"), FATAL("fatal");

    companion object {
        val all: Set<String> = entries.map { it.wire }.toSet()
    }
}

/** How one attribute value may be shaped. A value that does not match is dropped, not fixed up. */
internal enum class TelemetryAttrKind {
    ROUTE, METHOD, STATUS, DURATION, COUNT, ERROR_TYPE, ERROR_CLASS, HASH, SCREEN, STAGE
}

internal val telemetryAttributes: Map<String, TelemetryAttrKind> = mapOf(
    "route" to TelemetryAttrKind.ROUTE,
    "method" to TelemetryAttrKind.METHOD,
    "status" to TelemetryAttrKind.STATUS,
    "duration_ms" to TelemetryAttrKind.DURATION,
    "attempt" to TelemetryAttrKind.COUNT,
    "queue_depth" to TelemetryAttrKind.COUNT,
    "dropped" to TelemetryAttrKind.COUNT,
    "batch_size" to TelemetryAttrKind.COUNT,
    "error_type" to TelemetryAttrKind.ERROR_TYPE,
    "error_class" to TelemetryAttrKind.ERROR_CLASS,
    "message_hash" to TelemetryAttrKind.HASH,
    "screen" to TelemetryAttrKind.SCREEN,
    "stage" to TelemetryAttrKind.STAGE,
)

/** The facts a phone knows about itself. None of them identifies the person using it. */
internal data class TelemetryDevice(
    val installId: String,
    val appVersion: String,
    val versionCode: Int,
    val deviceModel: String,
    val androidRelease: String,
    val sdkInt: Int,
    val locale: String,
    val debug: Boolean,
)

/** One event as it sits in the queue, before the envelope is added at send time. */
internal data class TelemetryRecord(
    val id: String,
    val name: String,
    val level: TelemetryLevel,
    val screen: String?,
    val occurredAt: Long,
    val correlationId: String,
    val attributes: Map<String, Any>,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("name", name)
        .put("level", level.wire)
        .put("screen", screen ?: JSONObject.NULL)
        .put("at", TelemetryWire.time(occurredAt))
        .put("correlationId", correlationId)
        .put("attributes", JSONObject(attributes as Map<*, *>))

    companion object {
        /** A stored line back into a record, or null when the line cannot be trusted. */
        fun fromJson(line: String): TelemetryRecord? = runCatching {
            val json = JSONObject(line)
            val name = json.getString("name")
            if (name !in TelemetryNames.all) return null
            val level = TelemetryLevel.entries.firstOrNull { it.wire == json.getString("level") } ?: return null
            val screen = if (json.isNull("screen")) null else json.getString("screen")
            if (screen != null && screen !in TelemetryScreens.all) return null
            val raw = json.optJSONObject("attributes") ?: JSONObject()
            val attributes = LinkedHashMap<String, Any>()
            raw.keys().forEach { key ->
                val kind = telemetryAttributes[key] ?: return@forEach
                when (kind) {
                    TelemetryAttrKind.ROUTE, TelemetryAttrKind.METHOD, TelemetryAttrKind.ERROR_TYPE,
                    TelemetryAttrKind.ERROR_CLASS, TelemetryAttrKind.HASH, TelemetryAttrKind.SCREEN,
                    TelemetryAttrKind.STAGE -> attributes[key] = raw.getString(key)
                    else -> attributes[key] = raw.getInt(key)
                }
            }
            TelemetryRecord(
                id = json.getString("id"), name = name, level = level, screen = screen,
                occurredAt = TelemetryWire.parseTime(json.getString("at")),
                correlationId = json.getString("correlationId"), attributes = attributes,
            )
        }.getOrNull()
    }
}

internal object TelemetryWire {
    /** ISO-8601 in UTC, milliseconds, exactly what the route accepts. */
    fun time(at: Long): String {
        val format = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
        format.timeZone = TimeZone.getTimeZone("UTC")
        return format.format(Date(at))
    }

    fun parseTime(value: String): Long {
        val format = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
        format.timeZone = TimeZone.getTimeZone("UTC")
        return format.parse(value)?.time ?: 0L
    }

    /** The batch body. The envelope repeats on every batch so a single event stands alone. */
    fun batch(records: List<TelemetryRecord>, device: TelemetryDevice, sessionId: String?): String {
        val events = org.json.JSONArray()
        records.forEach { events.put(it.toJson()) }
        return JSONObject()
            .put("schema", SCHEMA)
            .put("installId", device.installId)
            .put("appVersion", device.appVersion)
            .put("versionCode", device.versionCode)
            .put("deviceModel", device.deviceModel)
            .put("androidRelease", device.androidRelease)
            .put("sdkInt", device.sdkInt)
            .put("locale", device.locale)
            .put("debug", device.debug)
            .put("sessionId", sessionId ?: JSONObject.NULL)
            .put("events", events)
            .toString()
    }

    const val SCHEMA = 1
    const val MAX_BATCH_EVENTS = 40
    const val MAX_BATCH_BYTES = 24_000
}
