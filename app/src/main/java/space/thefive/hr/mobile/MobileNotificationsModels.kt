package space.thefive.hr.mobile

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.json.JSONObject

internal data class NotificationRow(
    val id: String,
    val title: String,
    val body: String?,
    val link: String?,
    val tone: String?,
    val read: Boolean,
    val createdAt: String,
)

internal class NotificationList(val unread: Int, val rows: List<NotificationRow>) {
    companion object {
        /** The caller's own inbox, exactly as the server ordered it. A list that
         * arrives out of order is refused rather than quietly re-sorted. */
        fun parse(body: String, org: String): NotificationList {
            val root = JSONObject(body)
            require(root.getString("orgId") == org)
            val rows = root.getJSONArray("rows")
            val parsed = (0 until rows.length()).map { index ->
                val row = rows.getJSONObject(index)
                NotificationRow(
                    id = row.getString("id"),
                    title = row.getString("title"),
                    body = if (row.isNull("body")) null else row.optString("body").takeIf { it.isNotBlank() },
                    link = if (row.isNull("link")) null else row.optString("link").takeIf { it.isNotBlank() },
                    tone = if (row.isNull("tone")) null else row.optString("tone").takeIf { it.isNotBlank() },
                    read = row.optBoolean("read", false),
                    createdAt = row.getString("createdAt"),
                )
            }
            require(parsed.zipWithNext().all { (newer, older) -> newer.createdAt >= older.createdAt })
            return NotificationList(root.optInt("unread", 0).coerceAtLeast(0), parsed)
        }
    }
}

private val NOTIFICATION_MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun",
    "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

/** Relative time in the design's shape: minutes, hours and days up to a week,
 * then a short date. Numbers stay Latin in both languages. */
internal fun notificationAge(createdAt: String, now: Instant, zone: ZoneId): String {
    val at = runCatching { Instant.parse(createdAt) }.getOrNull() ?: return ""
    val minutes = Duration.between(at, now).toMinutes()
    return when {
        minutes < 1L -> "now"
        minutes < 60L -> minutes.toString() + " min"
        minutes < 60L * 24L -> (minutes / 60L).toString() + " h"
        minutes < 60L * 24L * 7L -> (minutes / (60L * 24L)).toString() + " d"
        else -> {
            val date = at.atZone(zone).toLocalDate()
            date.dayOfMonth.toString() + " " + NOTIFICATION_MONTHS[date.monthValue - 1]
        }
    }
}

internal fun notificationIsToday(createdAt: String, today: LocalDate, zone: ZoneId): Boolean {
    val at = runCatching { Instant.parse(createdAt) }.getOrNull() ?: return false
    return at.atZone(zone).toLocalDate() == today
}

/** Where a notification's own link belongs inside this app. A link this build
 * cannot open returns null, so the row never offers a button that goes nowhere. */
/** A notification that points at one request opens that request in the queue, the way the
 * web's link does, instead of dropping the person on the section that holds it. */
internal fun requestsRouteFor(link: String?): RequestsRoute? {
    val path = link?.trim()?.trimStart('/')?.lowercase() ?: return null
    if (path.isEmpty()) return null
    if (path == "requests" || path == "requests/queue") return RequestsRoute.Queue()
    val kind = path.substringBefore(':')
    val known = setOf("leave", "leaves", "attendance", "payroll", "approval", "approvals")
    return if (path.contains(':') && kind in known) RequestsRoute.Queue(path) else null
}

internal fun notificationTarget(link: String?): HomeSection? {
    val path = link?.trim()?.trimStart('/')?.lowercase() ?: return null
    if (path.isEmpty()) return null
    return when {
        path.startsWith("leaves") || path.startsWith("leave") -> HomeSection.Leave
        path.startsWith("ai/approvals") || path.startsWith("approvals") -> HomeSection.Approvals
        path.startsWith("payslips") || path.startsWith("payroll") -> HomeSection.Payroll
        path.startsWith("attendance") || path.startsWith("checkin") -> HomeSection.Attendance
        path.startsWith("people") || path.startsWith("employees") -> HomeSection.People
        path.startsWith("documents") -> HomeSection.Documents
        else -> null
    }
}
