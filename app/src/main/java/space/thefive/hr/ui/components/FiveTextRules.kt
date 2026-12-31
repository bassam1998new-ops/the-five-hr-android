package space.thefive.hr.ui.components

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.Month
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/**
 * Centralized row-text and short-date rules from Prototype v13 (`TEXTS.md` & `words.js`).
 *
 * Rules enforced:
 * - Time has 4 compact forms: today `10:10`, yesterday `"Yesterday"` / `"أمس"`,
 *   same week short weekday (`"Thu"` / `"الخميس"`), older `"20 Dec"` / `"20 ديسمبر"`.
 * - Never repeat the same word twice in a job + team subtitle (`HR Manager` + `HR` -> `HR Manager`).
 * - Button labels carry the count directly (`"Fix 5"`, `"Finish 12"`).
 */
object FiveTextRules {

    private val TIME_ONLY_REGEX = Regex("""^(?:Today,?\s+)?(\d{1,2}:\d{2})$""", RegexOption.IGNORE_CASE)
    private val ISO_DATE_TIME_REGEX = Regex("""^(\d{4}-\d{2}-\d{2})[ T](\d{2}:\d{2})(?::\d{2})?(?:\.\d+)?(?:Z|[+-]\d{2}:?\d{2})?$""")
    private val ISO_DATE_REGEX = Regex("""^(\d{4}-\d{2}-\d{2})$""")

    private val MONTHS_EN = mapOf(
        Month.JANUARY to "Jan",
        Month.FEBRUARY to "Feb",
        Month.MARCH to "Mar",
        Month.APRIL to "Apr",
        Month.MAY to "May",
        Month.JUNE to "Jun",
        Month.JULY to "Jul",
        Month.AUGUST to "Aug",
        Month.SEPTEMBER to "Sep",
        Month.OCTOBER to "Oct",
        Month.NOVEMBER to "Nov",
        Month.DECEMBER to "Dec",
    )

    private val MONTHS_AR = mapOf(
        Month.JANUARY to "يناير",
        Month.FEBRUARY to "فبراير",
        Month.MARCH to "مارس",
        Month.APRIL to "أبريل",
        Month.MAY to "مايو",
        Month.JUNE to "يونيو",
        Month.JULY to "يوليو",
        Month.AUGUST to "أغسطس",
        Month.SEPTEMBER to "سبتمبر",
        Month.OCTOBER to "أكتوبر",
        Month.NOVEMBER to "نوفمبر",
        Month.DECEMBER to "ديسمبر",
    )

    private val DAYS_EN = mapOf(
        DayOfWeek.MONDAY to "Mon",
        DayOfWeek.TUESDAY to "Tue",
        DayOfWeek.WEDNESDAY to "Wed",
        DayOfWeek.THURSDAY to "Thu",
        DayOfWeek.FRIDAY to "Fri",
        DayOfWeek.SATURDAY to "Sat",
        DayOfWeek.SUNDAY to "Sun",
    )

    private val DAYS_AR = mapOf(
        DayOfWeek.MONDAY to "الإثنين",
        DayOfWeek.TUESDAY to "الثلاثاء",
        DayOfWeek.WEDNESDAY to "الأربعاء",
        DayOfWeek.THURSDAY to "الخميس",
        DayOfWeek.FRIDAY to "الجمعة",
        DayOfWeek.SATURDAY to "السبت",
        DayOfWeek.SUNDAY to "الأحد",
    )

    /**
     * Formats an API timestamp or label into the 4 canonical `TEXTS.md` forms:
     * today (`10:10`), yesterday (`Yesterday`), within the last 6 days (`Thu`), or older (`20 Dec`).
     */
    fun formatShortWhen(
        raw: String?,
        today: LocalDate = LocalDate.now(),
        isArabic: Boolean = false,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return ""

        if (text.equals("now", ignoreCase = true)) {
            return if (isArabic) "الآن" else "Now"
        }
        TIME_ONLY_REGEX.matchEntire(text)?.let { match ->
            return match.groupValues[1]
        }
        if (text.equals("today", ignoreCase = true)) {
            return if (isArabic) "اليوم" else "Today"
        }
        if (text.startsWith("yesterday", ignoreCase = true) || text.startsWith("yest", ignoreCase = true)) {
            return if (isArabic) "أمس" else "Yesterday"
        }

        // Parse full ISO instant/offset first (e.g. 2026-12-26T09:15:00Z or 2026-12-31T03:59:36.579+00:00)
        if (text.endsWith("Z") || Regex("""[+-]\d{2}:\d{2}$""").containsMatchIn(text)) {
            val zoned = runCatching { OffsetDateTime.parse(text).atZoneSameInstant(zoneId) }.getOrNull()
                ?: runCatching { Instant.parse(text).atZone(zoneId) }.getOrNull()
            if (zoned != null) {
                return formatLocalDateTime(
                    date = zoned.toLocalDate(),
                    timeText = zoned.format(DateTimeFormatter.ofPattern("HH:mm")),
                    today = today,
                    isArabic = isArabic,
                )
            }
        }

        ISO_DATE_TIME_REGEX.matchEntire(text)?.let { match ->
            val date = runCatching { LocalDate.parse(match.groupValues[1]) }.getOrNull()
            if (date != null) {
                return formatLocalDateTime(
                    date = date,
                    timeText = match.groupValues[2],
                    today = today,
                    isArabic = isArabic,
                )
            }
        }

        ISO_DATE_REGEX.matchEntire(text)?.let { match ->
            val date = runCatching { LocalDate.parse(match.groupValues[1]) }.getOrNull()
            if (date != null) {
                return formatLocalDateTime(
                    date = date,
                    timeText = null,
                    today = today,
                    isArabic = isArabic,
                )
            }
        }

        return text
    }

    private fun formatLocalDateTime(
        date: LocalDate,
        timeText: String?,
        today: LocalDate,
        isArabic: Boolean,
    ): String {
        val daysAgo = ChronoUnit.DAYS.between(date, today)
        return when {
            daysAgo == 0L -> timeText ?: if (isArabic) "اليوم" else "Today"
            daysAgo == 1L -> if (isArabic) "أمس" else "Yesterday"
            daysAgo in 2L..6L -> (if (isArabic) DAYS_AR[date.dayOfWeek] else DAYS_EN[date.dayOfWeek])
                ?: formatDayMonth(date, isArabic)
            else -> formatDayMonth(date, isArabic)
        }
    }

    fun formatDayMonth(date: LocalDate, isArabic: Boolean = false): String {
        val month = if (isArabic) MONTHS_AR[date.month] else MONTHS_EN[date.month]
        return "${date.dayOfMonth} ${month.orEmpty()}".trim()
    }

    /** Formats ISO date ranges compactly: `29–30 Dec`, `28 Dec – 2 Jan`, or `29 Dec`. */
    fun formatDateRange(
        startIso: String?,
        endIso: String?,
        isArabic: Boolean = false,
    ): String {
        val start = startIso?.trim()?.take(10)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val end = endIso?.trim()?.take(10)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        if (start == null && end == null) {
            return listOfNotNull(startIso?.takeIf { it.isNotBlank() }, endIso?.takeIf { it.isNotBlank() })
                .joinToString(" – ")
        }
        val first = start ?: end!!
        val second = end ?: start!!
        if (first == second) return formatDayMonth(first, isArabic)
        return if (first.month == second.month && first.year == second.year) {
            val month = if (isArabic) MONTHS_AR[first.month] else MONTHS_EN[first.month]
            "${first.dayOfMonth}–${second.dayOfMonth} ${month.orEmpty()}".trim()
        } else {
            "${formatDayMonth(first, isArabic)} – ${formatDayMonth(second, isArabic)}"
        }
    }

    /** Formats minutes into compact duration matching `words.js` `durT()`: `48 min` / `2 h 11 min`. */
    fun formatDuration(minutes: Int, isArabic: Boolean = false): String {
        val safe = minutes.coerceAtLeast(0)
        val hours = safe / 60
        val rem = safe % 60
        return if (isArabic) {
            when {
                hours == 0 -> "$rem د"
                rem == 0 -> "$hours س"
                else -> "$hours س $rem د"
            }
        } else {
            when {
                hours == 0 -> "$rem min"
                rem == 0 -> "$hours h"
                else -> "$hours h $rem min"
            }
        }
    }

    /**
     * Combines job title and team without repeating words (`TEXTS.md` rule 5 / `words.js` `jobT()`).
     * Example: `("HR Manager", "HR")` -> `"HR Manager"`, `("Account manager", "Sales")` -> `"Account manager, Sales"`.
     */
    fun formatJobAndTeam(jobTitle: String?, teamName: String?): String {
        val job = jobTitle?.trim().orEmpty()
        val team = teamName?.trim().orEmpty()
        if (job.isEmpty()) return team
        if (team.isEmpty()) return job
        val jobWords = job.lowercase().split(Regex("""\W+""")).filter { it.isNotEmpty() }.toSet()
        if (team.lowercase() in jobWords || job.equals(team, ignoreCase = true)) {
            return job
        }
        return "$job, $team"
    }

    /** Combines a short action verb and non-zero count (`"Fix 5"`, `"Finish 12"`). */
    fun formatActionCount(actionVerb: String, count: Int): String =
        if (count > 0) "$actionVerb $count" else actionVerb

    /**
     * Converts raw HTTP user-agent strings (such as `Mozilla/5.0 (Windows NT 10.0; ...)`,
     * `ktor-client`, or `node`) into clean, human-readable device labels while preserving
     * already-friendly device names (e.g. `Pixel 8`, `Chrome Desktop`).
     */
    fun formatFriendlyUserAgent(raw: String?, isArabic: Boolean = false): String {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return ""
        val lower = text.lowercase()
        return when {
            lower == "ktor-client" || lower.startsWith("ktor/") || lower.contains("okhttp") ->
                if (isArabic) "تطبيق أندرويد" else "Android App"
            lower == "node" || lower.startsWith("node/") || lower.startsWith("undici") ->
                if (isArabic) "جلسة برمجية (API)" else "API Client"
            lower.startsWith("mozilla/") -> when {
                lower.contains("android") -> if (isArabic) "متصفح أندرويد" else "Android Browser"
                lower.contains("iphone") || lower.contains("ipad") -> if (isArabic) "متصفح آيفون" else "iPhone / iPad"
                lower.contains("windows") -> if (isArabic) "متصفح ويندوز" else "Windows Browser"
                lower.contains("macintosh") || lower.contains("mac os") -> if (isArabic) "متصفح ماك" else "Mac Browser"
                lower.contains("linux") -> if (isArabic) "متصفح لينكس" else "Linux Browser"
                else -> if (isArabic) "متصفح ويب" else "Web Browser"
            }
            else -> text
        }
    }
}
