package space.thefive.hr.mobile

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import space.thefive.hr.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrTheme

/* ATTENDANCE REQUESTS, AND THEIR OUTCOMES.
 *
 * The web's `/requests` carries two halves of this domain: the person's own evidence requests
 * ("Pending HR", "More information needed", "Approved · counted", "Rejected · not counted") and,
 * for a reviewer, the workspace's open corrections. This screen draws the rows in the attendance
 * domain's own words and opens one request's own card — the day and time it is about, what was
 * asked, and HR's answer with the reason it was decided.
 *
 * Reading only, on purpose: answering a request for more evidence is the evidence screen's write
 * (photos, location, the check-in attempt), which is another lane's screen. This one tells the
 * truth about where each request stands and never pretends a decision happened.
 */
@Composable
internal fun MobileAttendanceRequests(session: MobileSession, workspace: String, focus: String?,
    onBack: () -> Unit, onSessionRejected: () -> Unit) {
    var page by remember(workspace) { mutableStateOf<AttendanceRequestsPage?>(null) }
    var attempt by remember(workspace) { mutableIntStateOf(0) }
    var loading by remember(workspace) { mutableStateOf(true) }
    var error by remember(workspace) { mutableIntStateOf(0) }
    var opened by remember(focus) { mutableStateOf<AttendanceRequestRow?>(null) }
    val toast = remember { SnackbarHostState() }
    val dateLocale = fiveHrDateLocale()

    LaunchedEffect(workspace, attempt) {
        loading = page == null
        error = 0
        try {
            val response = session.call("/api/mobile/v1/attendance/requests")
            when (response.status) {
                200 -> page = AttendanceRequestsPage.parse(response.body, workspace)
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

    /* A deep link opens the request it names, once, and only from this viewer's own rows. */
    LaunchedEffect(page, focus) {
        if (focus == null || opened != null) return@LaunchedEffect
        val row = page?.rows?.firstOrNull { it.id == focus } ?: return@LaunchedEffect
        opened = row
    }

    FiveHrScreenScaffold(topBar = {
        FiveHrTopBar(stringResource(R.string.mobile_att_req_title), onBack)
    }, bottomBar = {}, toastHostState = toast) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(stringResource(R.string.mobile_att_req_sub), style = FiveHrTheme.textStyles.small,
                color = FiveHrTheme.colors.textQuiet)
            val data = page
            if (loading && data == null) {
                FiveHrStatePanel(StatePanelState.Loading, stringResource(R.string.mobile_connecting))
            } else if (error != 0) {
                FiveHrStatePanel(
                    if (error == R.string.mobile_access_denied) StatePanelState.NoAccess else StatePanelState.Error,
                    stringResource(error),
                    onRetry = if (error == R.string.mobile_access_denied) null else { { attempt++ } })
            } else if (data == null) {
                FiveHrStatePanel(StatePanelState.Error, stringResource(R.string.mobile_unavailable),
                    onRetry = { attempt++ })
            } else if (data.rows.isEmpty()) {
                FiveHrStatePanel(StatePanelState.Zero, stringResource(R.string.mobile_att_req_empty))
            } else {
                FiveHrGroupedList {
                    data.rows.forEach { row ->
                        FiveHrGroupRow(
                            title = attendanceRequestTitle(row, dateLocale),
                            subtitle = row.employeeName,
                            metadata = row.decisionNote ?: row.note,
                            end = {
                                FiveHrStatusDot(stringResource(attendanceRequestStatusLabel(row.status)),
                                    attendanceRequestTone(row.status))
                            },
                            onClick = { opened = row },
                            modifier = Modifier.testTag("mobile-attendance-request-" + row.id),
                        )
                    }
                }
                if (data.rows.any { it.status == "pending" || it.status == "more_info" }) {
                    Text(stringResource(R.string.mobile_att_req_truth), style = FiveHrTheme.textStyles.small,
                        color = FiveHrTheme.colors.textQuiet)
                }
                FiveSecondaryButton(stringResource(R.string.mobile_refresh_access), { attempt++ })
            }
        }
        opened?.let { row ->
            FiveHrBottomSheet(attendanceRequestTitle(row, dateLocale), { opened = null }) {
                if (row.employeeName != null) {
                    Text(row.employeeName, style = FiveHrTheme.textStyles.itemTitle)
                }
                FiveHrStatusDot(stringResource(attendanceRequestStatusLabel(row.status)),
                    attendanceRequestTone(row.status))
                Text(stringResource(R.string.mobile_att_req_number,
                    requestNumber(RequestKind.Attendance, row.id) ?: row.id),
                    style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
                if (row.requestedMedia.isNotEmpty()) {
                    val media = row.requestedMedia.map { mediaLabel(it) }.joinToString(", ")
                    Text(stringResource(R.string.mobile_att_req_media, media),
                        style = FiveHrTheme.textStyles.small)
                }
                row.note?.let {
                    Text(stringResource(R.string.mobile_att_req_said), style = FiveHrTheme.textStyles.smallBold)
                    Text(it, style = FiveHrTheme.textStyles.body)
                }
                Text(stringResource(R.string.mobile_att_req_decision), style = FiveHrTheme.textStyles.smallBold)
                Text(row.decisionNote ?: stringResource(R.string.mobile_att_req_no_decision),
                    style = FiveHrTheme.textStyles.body)
            }
        }
    }
}

@Composable
private fun mediaLabel(media: String): String = when (media) {
    "photo" -> stringResource(R.string.mobile_att_req_media_photo)
    "location" -> stringResource(R.string.mobile_att_req_media_location)
    else -> media
}

@Composable
private fun attendanceRequestTitle(row: AttendanceRequestRow, locale: java.util.Locale): String {
    val kind = stringResource(if (row.kind == "out") R.string.mobile_att_req_check_out
        else R.string.mobile_att_req_check_in)
    val day = dayText(row.date, locale)
    return if (row.time.isBlank()) kind + " · " + day else kind + " · " + day + " · " + row.time
}

@Composable
private fun attendanceRequestTone(status: String) = when (status) {
    "approved" -> FiveHrTheme.colors.done
    "rejected" -> FiveHrTheme.colors.failed
    "pending", "more_info" -> FiveHrTheme.colors.attention
    else -> FiveHrTheme.colors.textQuiet
}
