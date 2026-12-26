package space.thefive.hr.core.telemetry

/**
 * Pure, fail-closed privacy scrubber for crash reports, breadcrumbs, and analytics payloads.
 *
 * Guarantees that Bearer/JWT tokens, emails, phone numbers, national IDs, salaries,
 * biometric payloads, and unapproved attribute keys never leave the device.
 */
object TelemetryPiiScrubber {

    const val MAX_ATTRIBUTE_STRING_LENGTH = 128

    val ALLOWED_ATTRIBUTE_KEYS: Set<String> = setOf(
        "method",
        "path_template",
        "status_code",
        "request_id",
        "duration_ms",
        "screen",
        "outcome",
        "error_code",
        "app_version",
        "environment",
        "locale",
    )

    private val UUID_SEGMENT_REGEX = Regex(
        "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$",
    )
    private val NUMERIC_SEGMENT_REGEX = Regex("^[0-9]+$")
    private val HEX_ID_SEGMENT_REGEX = Regex("^[0-9a-fA-F]{12,}$")
    private val VERSION_SEGMENT_REGEX = Regex("^v[0-9]+$", RegexOption.IGNORE_CASE)

    private val BEARER_REGEX = Regex("(?i)\\bbearer\\s+[A-Za-z0-9._~+/=-]+")
    private val JWT_REGEX = Regex("\\beyJ[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]*")
    private val PREFIXED_SECRET_REGEX = Regex("(?i)\\b(?:sk|pk|rk|tok|sb|ghp|gho|pat)_[A-Za-z0-9_-]{8,}")
    private val SENSITIVE_KV_REGEX = Regex(
        "(?i)\\b(password|passwd|secret|refresh_?token|access_?token|id_?token|token|api_?key|authorization|cookie|salary|gross_?pay|net_?pay|biometric|face_?template|national_?id|iqama|iban)\\s*[:=]\\s*(\"[^\"]*\"|'[^']*'|[^\\s,;})\\]]+)",
    )
    private val EMAIL_REGEX = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")
    private val FORMATTED_NATIONAL_ID_REGEX = Regex("(?<![0-9a-fA-F-])\\d{3,4}-\\d{2,4}-\\d{4}(?![0-9a-fA-F-])")
    private val PHONE_REGEX = Regex("(?<![0-9a-fA-F-])(?:\\+\\d{1,3}[\\s.-]?)?(?:\\(?\\d{2,4}\\)?[\\s.-]?)\\d{3,4}[\\s.-]?\\d{3,4}(?![0-9a-fA-F-])")
    private val COMPACT_PHONE_OR_ID_REGEX = Regex("(?<![0-9a-fA-F-])\\+?\\d{8,15}(?![0-9a-fA-F-])")

    private val ALLOWED_HTTP_METHODS = setOf("GET", "POST", "PUT", "PATCH", "DELETE", "HEAD", "OPTIONS")

    /**
     * Normalizes an API path or URL by stripping query/fragment and replacing UUID,
     * numeric, and long ID path segments with `{id}`.
     */
    fun normalizePathTemplate(path: String): String {
        val trimmed = path.trim()
        if (trimmed.isEmpty()) return "/"

        val pathPart = if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            val afterScheme = trimmed.substringAfter("://")
            val slashIdx = afterScheme.indexOf('/')
            if (slashIdx >= 0) afterScheme.substring(slashIdx) else "/"
        } else {
            trimmed
        }

        val withoutQuery = pathPart.substringBefore('?').substringBefore('#')
        val segments = withoutQuery
            .split('/')
            .filter { it.isNotEmpty() }
            .map { segment ->
                when {
                    UUID_SEGMENT_REGEX.matches(segment) -> "{id}"
                    NUMERIC_SEGMENT_REGEX.matches(segment) -> "{id}"
                    HEX_ID_SEGMENT_REGEX.matches(segment) -> "{id}"
                    segment.contains('@') -> "{id}"
                    segment.length >= 20 -> "{id}"
                    segment.any { it.isDigit() } && !VERSION_SEGMENT_REGEX.matches(segment) -> "{id}"
                    else -> segment.lowercase()
                }
            }

        return if (segments.isEmpty()) "/" else "/" + segments.joinToString("/")
    }

    /**
     * Redacts Bearer/JWT tokens, emails, phone numbers, national IDs, and sensitive
     * key=value pairs (`password`, `secret`, `token`, `salary`, `biometric`, etc.).
     */
    fun scrubText(raw: String?): String? {
        if (raw == null) return null
        var text = raw.trim()
        if (text.isEmpty()) return ""

        text = BEARER_REGEX.replace(text, "Bearer [REDACTED]")
        text = JWT_REGEX.replace(text, "[REDACTED_JWT]")
        text = PREFIXED_SECRET_REGEX.replace(text, "[REDACTED_TOKEN]")
        text = SENSITIVE_KV_REGEX.replace(text) { match ->
            "${match.groupValues[1]}=[REDACTED]"
        }
        text = EMAIL_REGEX.replace(text, "[REDACTED_EMAIL]")
        text = FORMATTED_NATIONAL_ID_REGEX.replace(text, "[REDACTED_ID]")
        text = PHONE_REGEX.replace(text, "[REDACTED_PHONE]")
        text = COMPACT_PHONE_OR_ID_REGEX.replace(text, "[REDACTED_ID]")
        return text
    }

    /**
     * Fail-closed allowlist filter for telemetry attributes.
     * Drops every unknown or sensitive key and scrubs + bounds all retained strings to 128 chars.
     */
    fun scrubAttributes(input: Map<String, Any?>): Map<String, Any> {
        val result = LinkedHashMap<String, Any>()
        for ((rawKey, rawValue) in input) {
            val key = rawKey.trim()
            if (key !in ALLOWED_ATTRIBUTE_KEYS) continue
            if (rawValue == null) continue

            val sanitized: Any? = when (key) {
                "status_code" -> parseIntInRange(rawValue, 0, 599)
                "duration_ms" -> parseLongInRange(rawValue, 0L, 600_000L)
                "path_template" -> {
                    val text = rawValue.toString().trim()
                    if (text.isEmpty()) {
                        null
                    } else {
                        normalizePathTemplate(text).take(MAX_ATTRIBUTE_STRING_LENGTH)
                    }
                }
                "method" -> {
                    val method = rawValue.toString().trim().uppercase()
                    method.takeIf { it in ALLOWED_HTTP_METHODS }
                }
                else -> {
                    val rawStr = when (rawValue) {
                        is String -> rawValue
                        is Number, is Boolean -> rawValue.toString()
                        else -> null
                    }
                    val scrubbed = scrubText(rawStr)?.trim()
                    scrubbed?.takeIf { it.isNotEmpty() }?.take(MAX_ATTRIBUTE_STRING_LENGTH)
                }
            }

            if (sanitized != null) {
                result[key] = sanitized
            }
        }
        return result
    }

    private fun parseIntInRange(value: Any, min: Int, max: Int): Int? {
        val parsed = when (value) {
            is Int -> value
            is Long -> value.toInt()
            is Number -> value.toInt()
            is String -> value.trim().toIntOrNull()
            else -> null
        } ?: return null
        return parsed.takeIf { it in min..max }
    }

    private fun parseLongInRange(value: Any, min: Long, max: Long): Long? {
        val parsed = when (value) {
            is Long -> value
            is Int -> value.toLong()
            is Number -> value.toLong()
            is String -> value.trim().toLongOrNull()
            else -> null
        } ?: return null
        return parsed.takeIf { it in min..max }
    }
}
