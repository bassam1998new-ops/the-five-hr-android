package space.thefive.hr.mobile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.time.LocalDate
import java.util.UUID
import space.thefive.hr.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrTheme

internal val mobileMonthPattern = Regex("[0-9]{4}-(0[1-9]|1[0-2])")
internal val mobileClockPattern = Regex("([01][0-9]|2[0-3]):[0-5][0-9]")
internal const val MOBILE_ATTENDANCE_MAX_DAYS = 31
internal val mobilePunchKey = Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")

internal enum class PunchKind(val code: String) {
    In("in"),
    Out("out"),
}

internal data class AttendanceToday(val status: String, val checkedInAt: String?, val checkedOutAt: String?) {
    companion object {
        fun parse(row: JSONObject): AttendanceToday {
            val status = row.getString("status")
            require(status in setOf("not_started", "checked_in", "checked_out", "pending"))
            fun clock(key: String): String? = if(row.isNull(key)) null else row.getString(key).also {
                require(mobileClockPattern.matches(it))
            }
            val inAt = clock("checkedInAt")
            val outAt = clock("checkedOutAt")
            require(status != "checked_in" || inAt != null)
            require(status != "checked_out" || (inAt != null && outAt != null))
            require(status != "not_started" || inAt == null)
            return AttendanceToday(status, inAt, outAt)
        }
    }
    val nextPunch: PunchKind? get() = when(status) {
        "not_started" -> PunchKind.In
        "checked_in" -> PunchKind.Out
        else -> null
    }
}

internal val mobileAttendanceDayStatuses = setOf("present", "absent", "leave", "weekend", "upcoming",
    "not_recorded", "unverified", "remote", "not_started")

internal data class AttendanceDay(val date: LocalDate, val status: String, val clockIn: String?,
    val clockOut: String?, val minutes: Int?) {
    val statusLabel: Int get() = when(status) {
        "present" -> R.string.mobile_attendance_present
        "absent" -> R.string.mobile_attendance_absent
        "leave" -> R.string.mobile_attendance_leave
        "weekend" -> R.string.mobile_attendance_weekend
        "unverified" -> R.string.mobile_attendance_pending
        "remote" -> R.string.mobile_attendance_remote
        "upcoming" -> R.string.mobile_attendance_upcoming
        "not_recorded" -> R.string.mobile_attendance_not_recorded
        "not_started" -> R.string.mobile_attendance_not_started
        else -> R.string.mobile_attendance_unknown
    }
}

internal data class AttendanceSummary(val present: Int, val absent: Int, val leave: Int,
    val unverified: Int, val hours: String) {
    companion object {
        fun parse(row: JSONObject): AttendanceSummary {
            fun count(key: String): Int = row.getInt(key).also { require(it in 0..MOBILE_ATTENDANCE_MAX_DAYS) }
            val hours = row.getString("hours")
            require(hours.length <= 16 && hours.none { it.isLetter() && it.code > 127 })
            return AttendanceSummary(count("present"), count("absent"), count("leave"), count("unverified"), hours)
        }
    }
}

internal data class AttendanceMonth(val month: String, val today: AttendanceToday,
    val summary: AttendanceSummary, val days: List<AttendanceDay>) {
    companion object {
        fun parse(body: String, workplace: String, expectedMonth: String): AttendanceMonth {
            val json = JSONObject(body)
            require(json.getString("orgId") == workplace)
            val month = json.getString("month")
            require(month == expectedMonth && mobileMonthPattern.matches(month))
            val today = AttendanceToday.parse(json.getJSONObject("today"))
            val summary = AttendanceSummary.parse(json.getJSONObject("summary"))
            val records = json.getJSONArray("days")
            require(records.length() <= MOBILE_ATTENDANCE_MAX_DAYS)
            val days = (0 until records.length()).map { index ->
                val row = records.getJSONObject(index)
                val date = LocalDate.parse(row.getString("date")).also {
                    require(it.toString().startsWith(month))
                }
                val status = row.getString("status")
                require(status in mobileAttendanceDayStatuses)
                fun clock(key: String): String? = if(row.isNull(key)) null else row.getString(key).also {
                    require(mobileClockPattern.matches(it))
                }
                val minutes = if(row.isNull("minutes")) null else row.getInt("minutes").also { require(it in 0..1440) }
                AttendanceDay(date, status, clock("in"), clock("out"), minutes)
            }
            require(days.map { it.date }.distinct().size == days.size)
            require(days.zipWithNext().all { (a, b) -> a.date.isAfter(b.date) })
            return AttendanceMonth(month, today, summary, days)
        }
    }
}

@Composable
private fun TodayStatus(today: AttendanceToday) {
    when(today.status) {
        "checked_in" -> FiveHrStatusDot(stringResource(R.string.mobile_attendance_checked_in_at, today.checkedInAt ?: ""))
        "checked_out" -> FiveHrStatusDot(stringResource(R.string.mobile_attendance_checked_out_at, today.checkedOutAt ?: ""))
        "pending" -> FiveHrStatusDot(stringResource(R.string.mobile_attendance_pending_not_counted), FiveHrTheme.colors.attention)
        else -> FiveHrStatusDot(stringResource(R.string.mobile_attendance_not_started), FiveHrTheme.colors.textQuiet)
    }
}

@Composable
private fun statusColour(status: String): androidx.compose.ui.graphics.Color = when(status) {
    "present" -> FiveHrTheme.colors.done
    "absent" -> FiveHrTheme.colors.failed
    "leave" -> FiveHrTheme.colors.brand
    "unverified", "remote" -> FiveHrTheme.colors.attention
    else -> FiveHrTheme.colors.textQuiet
}

/** "09:04" plus minutes reads as "8:06" on the row, the same as the web. */
private fun durationLabel(minutes: Int): String = (minutes / 60).toString() + ":" +
    (minutes % 60).toString().padStart(2, '0')

@Composable
internal fun MobileAttendance(session: MobileSession, workplace: String, userId: String,
    onBack: () -> Unit, onSessionRejected: () -> Unit, onCheckin: (PunchKind) -> Unit,
    onOpenDay: (String) -> Unit = {}, onVerify: () -> Unit = {}, onRequests: () -> Unit = {},
    onHelp: () -> Unit = {}, canManage: Boolean = false) {
    val thisMonth = remember { LocalDate.now().toString().substring(0, 7) }
    var month by remember(workplace) { mutableStateOf(thisMonth) }
    var attempt by remember(workplace) { mutableIntStateOf(0) }
    var data by remember(workplace) { mutableStateOf<AttendanceMonth?>(null) }
    var loading by remember(workplace) { mutableStateOf(true) }
    var error by remember(workplace) { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val scroll = rememberScrollState()

    LaunchedEffect(workplace, userId, month, attempt) {
        loading = true
        error = 0
        try {
            val response = session.attendance(month)
            when(response.status) {
                200 -> data = AttendanceMonth.parse(response.body, workplace, month)
                401 -> onSessionRejected()
                403 -> error = R.string.mobile_access_denied
                404 -> error = R.string.mobile_attendance_not_ready
                429 -> error = R.string.mobile_rate_limited
                else -> error = R.string.mobile_unavailable
            }
        } catch(e: CancellationException) { throw e }
        catch(_: Exception) { error = R.string.mobile_unavailable }
        finally { loading = false }
    }

    BackHandler { onBack() }
    FiveHrScreenScaffold(topBar = { FiveHrTopBar(stringResource(R.string.attendance_title), onBack) },
        bottomBar = {}, toastHostState = remember { SnackbarHostState() }) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).verticalScroll(scroll).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            MonthSwitcher(month, thisMonth == month,
                onPrevious = { month = shiftMonth(month, -1) },
                onNext = { month = shiftMonth(month, 1) })
            if(loading && data == null) FiveHrStatePanel(StatePanelState.Loading, stringResource(R.string.mobile_connecting))
            else if(error != 0) FiveHrStatePanel(
                if(error == R.string.mobile_access_denied) StatePanelState.NoAccess else StatePanelState.Error,
                stringResource(error),
                onRetry = if(error == R.string.mobile_access_denied || error == R.string.mobile_attendance_not_ready) null else {{ attempt++ }})
            else data?.let { month ->
                FiveCard {
                    Text(stringResource(R.string.mobile_home_today), style = FiveHrTheme.textStyles.smallBold,
                        color = FiveHrTheme.colors.textQuiet)
                    TodayStatus(month.today)
                    val next = month.today.nextPunch
                    if(next == null) Text(stringResource(R.string.mobile_attendance_done_today),
                        style = FiveHrTheme.textStyles.small)
                    else FivePrimaryButton(
                        stringResource(if(next == PunchKind.In) R.string.mobile_attendance_check_in else R.string.mobile_attendance_check_out),
                        { onCheckin(next) },
                        modifier = Modifier.fillMaxWidth().testTag("mobile-attendance-checkin"))
                }
                if(month.month == thisMonth || month.days.isNotEmpty()) {
                    AttendanceCalendar(month)
                    AttendanceLegend()
                }
                /* The numbers count the very days the calendar draws, so the two can never
                 * disagree: a day with a dot is a day in the count. */
                FiveHrNumberTiles(listOf(
                    stringResource(R.string.mobile_attendance_present) to
                        month.days.count { it.status == "present" }.toString(),
                    stringResource(R.string.mobile_attendance_absent) to
                        month.days.count { it.status == "absent" }.toString(),
                    stringResource(R.string.mobile_attendance_leave) to
                        month.days.count { it.status == "leave" }.toString(),
                    stringResource(R.string.mobile_attendance_hours) to month.summary.hours))
                if(month.days.isEmpty()) FiveHrStatePanel(StatePanelState.Empty, stringResource(R.string.mobile_attendance_empty))
                else FiveHrGroupedList(stringResource(R.string.mobile_attendance_log)) {
                    month.days.forEach { day ->
                        val clocks = listOfNotNull(day.clockIn, day.clockOut)
                        FiveHrGroupRow(dayLabel(day.date),
                            when {
                                clocks.isNotEmpty() -> clocks.joinToString(" - ") +
                                    (day.minutes?.let { "  ·  " + durationLabel(it) } ?: "")
                                day.minutes != null && day.minutes > 0 -> durationLabel(day.minutes)
                                else -> null
                            },
                            end = { FiveHrStatusDot(stringResource(day.statusLabel), statusColour(day.status)) },
                            onClick = { onOpenDay(day.date.toString()) })
                    }
                }
                // A day that looks wrong has three ways forward, and each has its own page: the
                // person asks for a correction, HR clears the flagged punches, and the help page
                // explains what to do when the phone refused the check-in.
                FiveSecondaryButton(stringResource(R.string.att2_requests_title), onRequests)
                if (canManage) FiveSecondaryButton(stringResource(R.string.att2_verify_title), onVerify)
                FiveSecondaryButton(stringResource(R.string.att2_help_title), onHelp)
                FiveSecondaryButton(stringResource(R.string.mobile_refresh_access), { attempt++ })
            }
        }
    }
}

/** "‹ August" and "September ›", with the month in the middle. */
@Composable
private fun MonthSwitcher(month: String, atThisMonth: Boolean, onPrevious: () -> Unit, onNext: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        TextButton(onClick = onPrevious, modifier = Modifier.heightIn(min = 48.dp)) {
            Text("\u2039 " + monthName(shiftMonth(month, -1), short = true))
        }
        Text(monthName(month, short = false), Modifier.weight(1f),
            style = FiveHrTheme.textStyles.itemTitle,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        TextButton(onClick = onNext, enabled = !atThisMonth, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(if(atThisMonth) "" else monthName(shiftMonth(month, 1), short = true) + " \u203a")
        }
    }
}

/** The month's days as the web draws them: Saturday first, a dot per state. */
@Composable
private fun AttendanceCalendar(month: AttendanceMonth) {
    val first = runCatching { java.time.LocalDate.parse(month.month + "-01") }.getOrNull() ?: return
    val byDate: Map<String, AttendanceDay> = month.days.associateBy { it.date.toString() }
    val leading = (first.dayOfWeek.value - java.time.DayOfWeek.SATURDAY.value + 7) % 7
    val cells: List<java.time.LocalDate?> = List(leading) { null } +
        (0 until first.lengthOfMonth()).map { first.plusDays(it.toLong()) }
    Column(Modifier.fillMaxWidth().clip(FiveHrTheme.shapes.card)
        .background(FiveHrTheme.colors.surface).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth()) {
            weekdayHeaders().forEach { label ->
                Text(label, Modifier.weight(1f), style = FiveHrTheme.textStyles.small,
                    color = FiveHrTheme.colors.textQuiet,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
        cells.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                week.forEach { date ->
                    Box(Modifier.weight(1f).heightIn(min = 34.dp), contentAlignment = androidx.compose.ui.Alignment.Center) {
                        if(date != null) {
                            val status = byDate[date.toString()]?.status
                            Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                                Text(date.dayOfMonth.toString(), style = FiveHrTheme.textStyles.small,
                                    color = FiveHrTheme.colors.text)
                                /* A day with nothing recorded still shows a ring, so a quiet day is
                                 * not mistaken for a missing one. */
                                if (status == null) {
                                    Spacer(Modifier.size(5.dp))
                                } else if (status == "weekend" || status == "not_recorded" ||
                                    status == "upcoming" || status == "not_started") {
                                    Box(Modifier.size(5.dp).clip(androidx.compose.foundation.shape.CircleShape)
                                        .background(androidx.compose.ui.graphics.Color.Transparent,
                                            androidx.compose.foundation.shape.CircleShape)
                                        .then(Modifier.border(1.dp, FiveHrTheme.colors.lineStrong,
                                            androidx.compose.foundation.shape.CircleShape)))
                                } else {
                                    Box(Modifier.size(5.dp).clip(androidx.compose.foundation.shape.CircleShape)
                                        .background(statusColour(status)))
                                }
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
private fun AttendanceLegend() {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        listOf(
            stringResource(R.string.mobile_attendance_present) to "present",
            stringResource(R.string.mobile_attendance_absent) to "absent",
            stringResource(R.string.mobile_attendance_leave) to "leave",
            stringResource(R.string.mobile_attendance_weekend) to "weekend",
        ).forEach { (label, status) ->
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.size(6.dp).clip(androidx.compose.foundation.shape.CircleShape).background(statusColour(status)))
                Text(label, style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
            }
        }
    }
}

internal fun shiftMonth(month: String, delta: Long): String =
    runCatching { java.time.YearMonth.parse(month).plusMonths(delta).toString() }.getOrDefault(month)

@Composable
internal fun monthName(month: String, short: Boolean): String = runCatching {
    java.time.YearMonth.parse(month).format(java.time.format.DateTimeFormatter.ofPattern(
        if(short) "MMMM" else "MMMM yyyy", fiveHrDateLocale()))
}.getOrDefault(month)

@Composable
private fun dayLabel(date: java.time.LocalDate): String =
    date.format(java.time.format.DateTimeFormatter.ofPattern("EEE d", fiveHrDateLocale()))

@Composable
private fun weekdayHeaders(): List<String> {
    val locale = fiveHrDateLocale()
    val start = java.time.DayOfWeek.SATURDAY
    return (0L until 7L).map {
        start.plus(it).getDisplayName(java.time.format.TextStyle.SHORT, locale)
    }
}
