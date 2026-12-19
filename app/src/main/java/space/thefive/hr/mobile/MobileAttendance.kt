package space.thefive.hr.mobile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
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

internal enum class PunchKind(val path: String) {
    In("check-in"),
    Out("check-out"),
}

/** A punch is a write. The same idempotency key is reused until the server answers,
 * so a retry after a lost response cannot record a second punch. */
internal data class PunchAttempt(val kind: PunchKind, val key: String) {
    companion object {
        fun new(kind: PunchKind) = PunchAttempt(kind, UUID.randomUUID().toString())
    }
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

internal data class AttendanceDay(val date: LocalDate, val status: String, val clockIn: String?, val clockOut: String?) {
    val statusLabel: Int get() = when(status) {
        "present" -> R.string.mobile_attendance_present
        "pending" -> R.string.mobile_attendance_pending
        "absent" -> R.string.mobile_attendance_absent
        else -> R.string.mobile_attendance_unknown
    }
}

internal data class AttendanceSummary(val present: Int, val late: Int, val absent: Int, val hours: String) {
    companion object {
        fun parse(row: JSONObject): AttendanceSummary {
            fun count(key: String): Int = row.getInt(key).also { require(it in 0..MOBILE_ATTENDANCE_MAX_DAYS) }
            val hours = row.getString("hours")
            require(hours.length <= 16 && hours.none { it.isLetter() && it.code > 127 })
            return AttendanceSummary(count("present"), count("late"), count("absent"), hours)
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
                require(status in setOf("present", "pending", "absent"))
                fun clock(key: String): String? = if(row.isNull(key)) null else row.getString(key).also {
                    require(mobileClockPattern.matches(it))
                }
                AttendanceDay(date, status, clock("in"), clock("out"))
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
internal fun MobileAttendance(session: MobileSession, workplace: String, userId: String,
    onBack: () -> Unit, onSessionRejected: () -> Unit) {
    val month = remember { LocalDate.now().toString().substring(0, 7) }
    var attempt by remember(workplace, userId) { mutableIntStateOf(0) }
    var data by remember(workplace, userId, attempt) { mutableStateOf<AttendanceMonth?>(null) }
    var loading by remember(workplace, userId, attempt) { mutableStateOf(true) }
    var error by remember(workplace, userId, attempt) { mutableIntStateOf(0) }
    var busy by remember(workplace, userId) { mutableStateOf(false) }
    var punchAttempt by remember(workplace, userId) { mutableStateOf<PunchAttempt?>(null) }
    var punchError by remember(workplace, userId) { mutableIntStateOf(0) }
    var retryKey by remember(workplace, userId) { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val scroll = rememberScrollState()

    LaunchedEffect(workplace, userId, attempt, retryKey) {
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

    fun punch(kind: PunchKind) {
        if(busy) return
        val pending = punchAttempt?.takeIf { it.kind == kind } ?: PunchAttempt.new(kind).also { punchAttempt = it }
        busy = true
        punchError = 0
        scope.launch {
            try {
                val response = session.punch(pending, month)
                when(response.status) {
                    200 -> {
                        punchAttempt = null
                        data = AttendanceMonth.parse(response.body, workplace, month)
                    }
                    401 -> onSessionRejected()
                    403 -> punchError = R.string.mobile_access_denied
                    404 -> punchError = R.string.mobile_attendance_not_ready
                    409 -> { punchAttempt = null; punchError = R.string.mobile_attendance_already }
                    429 -> punchError = R.string.mobile_rate_limited
                    else -> punchError = R.string.mobile_unavailable
                }
            } catch(e: CancellationException) { throw e }
            catch(_: Exception) { punchError = R.string.mobile_unavailable }
            finally { busy = false }
        }
    }

    BackHandler { onBack() }
    FiveHrScreenScaffold(topBar = { FiveHrTopBar(stringResource(R.string.attendance_title), onBack) },
        bottomBar = {}, toastHostState = remember { SnackbarHostState() }) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).verticalScroll(scroll).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if(loading) FiveHrStatePanel(StatePanelState.Loading, stringResource(R.string.mobile_connecting))
            else if(error != 0) FiveHrStatePanel(
                if(error == R.string.mobile_access_denied) StatePanelState.NoAccess else StatePanelState.Error,
                stringResource(error),
                onRetry = if(error == R.string.mobile_access_denied || error == R.string.mobile_attendance_not_ready) null else {{ attempt++ }})
            else data?.let { month ->
                FiveCard {
                    Text(month.month, style = FiveHrTheme.textStyles.small)
                    TodayStatus(month.today)
                    val next = month.today.nextPunch
                    if(next == null) Text(stringResource(R.string.mobile_attendance_done_today), style = FiveHrTheme.textStyles.small)
                    else FivePrimaryButton(
                        stringResource(if(next == PunchKind.In) R.string.mobile_attendance_check_in else R.string.mobile_attendance_check_out),
                        { punch(next) },
                        modifier = Modifier.fillMaxWidth().testTag("mobile-attendance-punch"),
                        enabled = !busy,
                        disabledReason = if(busy) stringResource(R.string.mobile_attendance_working) else null,
                        status = if(busy) ButtonFeedbackStatus.Busy else ButtonFeedbackStatus.Idle)
                    if(punchError != 0) Text(stringResource(punchError), color = FiveHrTheme.colors.failed)
                }
                FiveHrNumberTiles(listOf(
                    stringResource(R.string.mobile_attendance_present) to month.summary.present.toString(),
                    stringResource(R.string.mobile_attendance_late) to month.summary.late.toString(),
                    stringResource(R.string.mobile_attendance_absent) to month.summary.absent.toString(),
                    stringResource(R.string.mobile_attendance_hours) to month.summary.hours))
                if(month.days.isEmpty()) FiveHrStatePanel(StatePanelState.Empty, stringResource(R.string.mobile_attendance_empty))
                else FiveHrGroupedList(stringResource(R.string.mobile_attendance_log)) {
                    month.days.forEach { day ->
                        FiveHrGroupRow(day.date.toString(),
                            listOfNotNull(day.clockIn, day.clockOut).joinToString(" - ").ifBlank { null },
                            end = { FiveHrStatusDot(stringResource(day.statusLabel),
                                when(day.status) {
                                    "present" -> FiveHrTheme.colors.done
                                    "pending" -> FiveHrTheme.colors.attention
                                    else -> FiveHrTheme.colors.failed
                                }) })
                    }
                }
                FiveSecondaryButton(stringResource(R.string.mobile_refresh_access), { attempt++ })
            }
        }
    }
}
