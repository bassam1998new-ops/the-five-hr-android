package space.thefive.hr.mobile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import space.thefive.hr.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrTheme

/**
 * One person's month, opened from the directory: the same calendar HR reads on the web, for anybody
 * in the workspace and not only the viewer. The day a person taps opens that person's day.
 */
@Composable
internal fun AttendancePersonMonthScreen(api: AttendanceApi, workplace: String, startEmployeeId: String?,
    onBack: () -> Unit, onSessionRejected: () -> Unit, onOpenDay: (String, String) -> Unit) {
    var directory by remember(workplace) { mutableStateOf<AttendanceDirectory?>(null) }
    var month by remember(workplace) { mutableStateOf(LocalDate.now().toString().substring(0, 7)) }
    var selected by remember(workplace) { mutableStateOf<AttendancePerson?>(null) }
    var personMonth by remember(workplace) { mutableStateOf<PersonMonth?>(null) }
    var query by remember(workplace) { mutableStateOf("") }
    var attempt by remember(workplace) { mutableIntStateOf(0) }
    var loading by remember(workplace) { mutableStateOf(true) }
    var error by remember(workplace) { mutableIntStateOf(0) }
    val scroll = rememberScrollState()
    val thisMonth = remember { LocalDate.now().toString().substring(0, 7) }

    LaunchedEffect(workplace, attempt) {
        loading = true
        error = 0
        try {
            val response = api.directory()
            when (response.status) {
                200 -> {
                    val parsed = AttendanceDirectory.parse(response.body, workplace)
                    directory = parsed
                    if (selected == null && startEmployeeId != null) {
                        selected = parsed.people.firstOrNull { it.employeeId == startEmployeeId }
                    }
                }
                401 -> onSessionRejected()
                403 -> error = R.string.mobile_access_denied
                429 -> error = R.string.mobile_rate_limited
                else -> error = R.string.mobile_unavailable
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            error = R.string.mobile_unavailable
        } finally {
            loading = false
        }
    }

    LaunchedEffect(workplace, selected?.employeeId, month) {
        val person = selected ?: return@LaunchedEffect
        loading = true
        error = 0
        try {
            val response = api.month(month, person.employeeId)
            when (response.status) {
                200 -> personMonth = PersonMonth.parse(response.body, workplace, month)
                401 -> onSessionRejected()
                403 -> error = R.string.mobile_access_denied
                404 -> error = R.string.att2_person_month_missing
                429 -> error = R.string.mobile_rate_limited
                else -> error = R.string.mobile_unavailable
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            error = R.string.mobile_unavailable
        } finally {
            loading = false
        }
    }

    BackHandler { if (selected != null) { selected = null; personMonth = null } else onBack() }
    FiveHrScreenScaffold(topBar = {
        FiveHrTopBar(selected?.name ?: stringResource(R.string.att2_person_title), {
            if (selected != null) { selected = null; personMonth = null } else onBack()
        })
    }, bottomBar = {}, toastHostState = remember { SnackbarHostState() }) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).verticalScroll(scroll).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (selected == null) {
                FiveField(stringResource(R.string.att2_person_search), query, { query = it })
                if (loading && directory == null) {
                    FiveHrStatePanel(StatePanelState.Loading, stringResource(R.string.mobile_connecting))
                } else if (error != 0) {
                    FiveHrStatePanel(
                        if (error == R.string.mobile_access_denied) StatePanelState.NoAccess else StatePanelState.Error,
                        stringResource(error),
                        onRetry = if (error == R.string.mobile_access_denied) null else {{ attempt++ }})
                } else {
                    val people = (directory?.people ?: emptyList())
                        .filter { query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) }
                    if (people.isEmpty()) {
                        FiveHrStatePanel(StatePanelState.Empty, stringResource(R.string.att2_person_empty))
                    } else {
                        FiveHrGroupedList(stringResource(R.string.att2_person_title)) {
                            people.forEach { person ->
                                FiveHrGroupRow(person.name, person.position, onClick = {
                                    personMonth = null
                                    selected = person
                                }, start = { FiveHrAvatar(person.name, 36.dp) },
                                    modifier = Modifier.testTag("att2-directory-" + person.employeeId))
                            }
                        }
                    }
                }
            } else {
                Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    FiveSecondaryButton("\u2039", { month = shiftMonthBy(month, -1) }, Modifier.weight(1f))
                    Text(monthHeading(month), Modifier.weight(2f), style = FiveHrTheme.textStyles.itemTitle,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    FiveSecondaryButton("\u203a", { month = shiftMonthBy(month, 1) }, Modifier.weight(1f),
                        enabled = month < thisMonth,
                        disabledReason = stringResource(R.string.att2_person_month_ahead))
                }
                val current = personMonth
                if (loading && current == null) {
                    FiveHrStatePanel(StatePanelState.Loading, stringResource(R.string.mobile_connecting))
                } else if (error != 0) {
                    FiveHrStatePanel(
                        if (error == R.string.mobile_access_denied) StatePanelState.NoAccess else StatePanelState.Error,
                        stringResource(error),
                        onRetry = if (error == R.string.mobile_access_denied) null else {{ attempt++ }})
                } else if (current != null) {
                    FiveHrNumberTiles(listOf(
                        stringResource(R.string.mobile_attendance_present) to current.present.toString(),
                        stringResource(R.string.mobile_attendance_absent) to current.absent.toString(),
                        stringResource(R.string.mobile_attendance_leave) to current.leave.toString(),
                        stringResource(R.string.mobile_attendance_hours) to current.hours))
                    AttendanceMonthGrid(month, current.days.map { it.date to it.state },
                        LocalDate.now().toString()) { date -> onOpenDay(date, current.person.employeeId) }
                    AttendanceLegend(listOf("present", "late", "absent", "leave", "weekend"))
                    if (current.days.isEmpty()) {
                        FiveHrStatePanel(StatePanelState.Empty, stringResource(R.string.att2_person_no_days))
                    } else {
                        FiveHrGroupedList(stringResource(R.string.mobile_attendance_log)) {
                            current.days.forEach { row ->
                                FiveHrGroupRow(dayHeading(row.date),
                                    listOfNotNull(row.firstIn, row.lastOut,
                                        row.minutes?.let { attendanceDuration(it) }).joinToString("  ·  "),
                                    onClick = { onOpenDay(row.date, current.person.employeeId) },
                                    end = { FiveHrStatusDot(stringResource(attendanceStateLabel(row.state)),
                                        attendanceStateColour(row.state)) })
                            }
                        }
                    }
                    FiveSecondaryButton(stringResource(R.string.mobile_refresh_access), { attempt++ })
                }
            }
        }
    }
}
