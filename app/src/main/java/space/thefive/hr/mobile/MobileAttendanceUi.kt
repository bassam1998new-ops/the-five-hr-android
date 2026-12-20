package space.thefive.hr.mobile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import space.thefive.hr.R
import space.thefive.hr.ui.components.fiveHrDateLocale
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrTheme

/** The day's word, in the app's own language, for every state the server may answer. */
internal fun attendanceStateLabel(state: String): Int = when (state) {
    "present" -> R.string.mobile_attendance_present
    "late" -> R.string.att2_state_late
    "absent" -> R.string.mobile_attendance_absent
    "leave" -> R.string.mobile_attendance_leave
    "weekend" -> R.string.mobile_attendance_weekend
    "pending" -> R.string.mobile_attendance_pending
    "identity_review" -> R.string.mobile_attendance_identity_review
    "expected" -> R.string.mobile_attendance_expected
    "left" -> R.string.mobile_attendance_left
    "on_leave" -> R.string.mobile_attendance_on_leave
    "not_applicable" -> R.string.mobile_attendance_not_applicable
    "configuration_needed" -> R.string.mobile_attendance_configuration_needed
    "missing_out" -> R.string.att2_state_missing_out
    "not_scheduled" -> R.string.att2_state_not_scheduled
    "future" -> R.string.att2_state_future
    "not_started" -> R.string.mobile_attendance_not_started
    else -> R.string.mobile_attendance_unknown
}

@Composable
internal fun attendanceStateColour(state: String): Color = when (state) {
    "present" -> FiveHrTheme.colors.done
    "late", "pending", "missing_out" -> FiveHrTheme.colors.attention
    "identity_review" -> FiveHrTheme.colors.brand
    "absent" -> FiveHrTheme.colors.failed
    "leave" -> FiveHrTheme.colors.brand
    else -> FiveHrTheme.colors.textQuiet
}

/** "8:06" from the minutes the server counted. Never a guess: null stays null. */
internal fun attendanceDuration(minutes: Int): String =
    (minutes / 60).toString() + ":" + (minutes % 60).toString().padStart(2, '0')

@Composable
internal fun dayHeading(date: String): String = runCatching {
    LocalDate.parse(date).format(java.time.format.DateTimeFormatter.ofPattern("EEEE d MMMM", fiveHrDateLocale()))
}.getOrDefault(date)

@Composable
internal fun monthHeading(month: String): String = runCatching {
    YearMonth.parse(month).format(java.time.format.DateTimeFormatter.ofPattern("MMMM yyyy", fiveHrDateLocale()))
}.getOrDefault(month)

internal fun shiftMonthBy(month: String, delta: Long): String =
    runCatching { YearMonth.parse(month).plusMonths(delta).toString() }.getOrDefault(month)

internal fun shiftDayBy(date: String, delta: Long): String =
    runCatching { LocalDate.parse(date).plusDays(delta).toString() }.getOrDefault(date)

/** The month as a grid, Saturday first as the web draws it, a dot per state, a tap per day. */
@Composable
internal fun AttendanceMonthGrid(month: String, days: List<Pair<String, String>>, today: String,
    onOpen: (String) -> Unit) {
    val first = runCatching { LocalDate.parse(month + "-01") }.getOrNull() ?: return
    val byDate: Map<String, String> = days.associate { it.first to it.second }
    val leading = (first.dayOfWeek.value - DayOfWeek.SATURDAY.value + 7) % 7
    val cells: List<LocalDate?> = List(leading) { null } +
        (0 until first.lengthOfMonth()).map { first.plusDays(it.toLong()) }
    Column(Modifier.fillMaxWidth().clip(FiveHrTheme.shapes.card)
        .background(FiveHrTheme.colors.surface).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth()) {
            weekdays().forEach { label ->
                Text(label, Modifier.weight(1f), style = FiveHrTheme.textStyles.small,
                    color = FiveHrTheme.colors.textQuiet, textAlign = TextAlign.Center)
            }
        }
        cells.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                week.forEach { date ->
                    Box(Modifier.weight(1f).heightIn(min = 40.dp), contentAlignment = Alignment.Center) {
                        if (date != null) {
                            val key = date.toString()
                            val state = byDate[key]
                            Column(Modifier.fillMaxWidth().heightIn(min = 40.dp)
                                .clickable(role = Role.Button) { onOpen(key) }
                                .then(if (key == today) Modifier.testTag("att2-today") else Modifier)
                                .padding(vertical = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(date.dayOfMonth.toString(), style = FiveHrTheme.textStyles.small,
                                    color = if (key == today) FiveHrTheme.colors.brand else FiveHrTheme.colors.text)
                                Box(Modifier.size(5.dp).clip(CircleShape).background(
                                    if (state == null) Color.Transparent else attendanceStateColour(state)))
                            }
                        }
                    }
                }
                repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun weekdays(): List<String> {
    val locale = fiveHrDateLocale()
    return (0L until 7L).map {
        DayOfWeek.SATURDAY.plus(it).getDisplayName(java.time.format.TextStyle.SHORT, locale)
    }
}

/** A small legend so a dot's colour is never the only thing that says what a day was. */
@Composable
internal fun AttendanceLegend(states: List<String>) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        states.forEach { state ->
            Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(attendanceStateColour(state)))
                Text(stringResource(attendanceStateLabel(state)), style = FiveHrTheme.textStyles.small,
                    color = FiveHrTheme.colors.textQuiet)
            }
        }
    }
}

/** The correction's own word, so "with HR" and "waiting on you" never look the same. */
@Composable
internal fun correctionStatusLabel(status: String): String = stringResource(when (status) {
    "pending" -> R.string.att2_request_pending
    "more_info" -> R.string.att2_request_more_info
    "rejected" -> R.string.att2_request_rejected
    else -> R.string.att2_request_approved
})

@Composable
internal fun correctionStatusColour(status: String): Color = when (status) {
    "approved" -> FiveHrTheme.colors.done
    "rejected" -> FiveHrTheme.colors.failed
    else -> FiveHrTheme.colors.attention
}

/** "Check in  09:04  ·  the reason" — one line for a correction, wherever it is listed. */
@Composable
internal fun correctionLine(request: AttendanceCorrection): String =
    (if (request.kind == "in") stringResource(R.string.att2_punch_in)
    else stringResource(R.string.att2_punch_out)) + "  " + request.time +
        (request.note?.let { "  ·  " + it.take(60) } ?: "")
