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
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import space.thefive.hr.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrTheme

/**
 * The viewer's own attendance requests: the ones with HR, the ones waiting on them, and the ones
 * already decided with HR's reason. Asking for a new correction happens from here.
 */
@Composable
internal fun AttendanceRequestsScreen(api: AttendanceApi, workplace: String, openOn: String?,
    onBack: () -> Unit, onSessionRejected: () -> Unit) {
    var data by remember(workplace) { mutableStateOf<MyAttendanceRequests?>(null) }
    var attempt by remember(workplace) { mutableIntStateOf(0) }
    var loading by remember(workplace) { mutableStateOf(true) }
    var error by remember(workplace) { mutableIntStateOf(0) }
    var formFor by remember(workplace, openOn) { mutableStateOf(openOn) }
    var tab by remember(workplace) { mutableIntStateOf(0) }
    val scroll = rememberScrollState()

    LaunchedEffect(workplace, attempt) {
        loading = true
        error = 0
        try {
            val response = api.myRequests()
            when (response.status) {
                200 -> data = MyAttendanceRequests.parse(response.body, workplace)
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

    BackHandler { onBack() }
    FiveHrScreenScaffold(topBar = {
        FiveHrTopBar(stringResource(R.string.att2_requests_title), onBack)
    }, bottomBar = {}, toastHostState = remember { SnackbarHostState() }) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).verticalScroll(scroll).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            val current = data
            if (loading && current == null) {
                FiveHrStatePanel(StatePanelState.Loading, stringResource(R.string.mobile_connecting))
            } else if (error != 0) {
                FiveHrStatePanel(
                    if (error == R.string.mobile_access_denied) StatePanelState.NoAccess else StatePanelState.Error,
                    stringResource(error),
                    onRetry = if (error == R.string.mobile_access_denied) null else {{ attempt++ }})
            } else {
                val open = current?.open ?: emptyList()
                val decided = current?.decided ?: emptyList()
                FiveHrSegmentedControl(
                    listOf(stringResource(R.string.att2_requests_open) + " (" + open.size + ")",
                        stringResource(R.string.att2_requests_decided) + " (" + decided.size + ")"),
                    tab, { tab = it })
                val rows = if (tab == 0) open else decided
                if (rows.isEmpty()) {
                    FiveHrStatePanel(StatePanelState.Empty,
                        stringResource(if (tab == 0) R.string.att2_requests_empty else R.string.att2_requests_no_history))
                } else {
                    FiveHrGroupedList(if (tab == 0) stringResource(R.string.att2_requests_open)
                        else stringResource(R.string.att2_requests_decided)) {
                        rows.forEach { request ->
                            FiveHrGroupRow(
                                correctionLine(request),
                                request.note ?: request.question,
                                onClick = if (request.status == "more_info") ({ formFor = request.id }) else null,
                                end = { FiveHrStatusDot(correctionStatusLabel(request.status),
                                    correctionStatusColour(request.status)) },
                                metadata = request.decisionNote?.let {
                                    stringResource(R.string.att2_request_hr_note, it)
                                },
                                modifier = Modifier.testTag("att2-request-" + request.id))
                        }
                    }
                }
                if (current?.requests?.any { it.status == "more_info" } == true) {
                    FiveHrMessage(stringResource(R.string.att2_requests_more_info_hint), MessageTone.Attention)
                }
                FivePrimaryButton(stringResource(R.string.att2_ask_correction), { formFor = openOn ?: "" },
                    modifier = Modifier.fillMaxWidth())
                FiveSecondaryButton(stringResource(R.string.mobile_refresh_access), { attempt++ })
            }
        }
    }

    formFor?.let { seed ->
        val existing = data?.requests?.firstOrNull { it.id == seed }
        AskCorrectionSheet(api = api, workplace = workplace,
            initialDate = existing?.date ?: seed.ifBlank { LocalDate.now().toString() },
            initialKind = existing?.kind ?: "in",
            initialTime = existing?.time ?: LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")),
            onDismiss = { formFor = null },
            onSent = { formFor = null; attempt++ },
            onSessionRejected = onSessionRejected)
    }
}

/** Ask for one correction. Nothing is sent until the person has said what they want and why. */
@Composable
private fun AskCorrectionSheet(api: AttendanceApi, workplace: String, initialDate: String,
    initialKind: String, initialTime: String, onDismiss: () -> Unit, onSent: () -> Unit,
    onSessionRejected: () -> Unit) {
    var kind by remember { mutableIntStateOf(if (initialKind == "out") 1 else 0) }
    var date by remember { mutableStateOf(initialDate) }
    var time by remember { mutableStateOf(initialTime) }
    var note by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var failure by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val dateOk = attendanceDayPattern.matches(date)
    val timeOk = Regex("([01][0-9]|2[0-3]):[0-5][0-9]").matches(time)
    val noteOk = note.isNotBlank() && note.length <= 500

    FiveHrBottomSheet(stringResource(R.string.att2_form_title), onDismiss) {
        FiveHrSegmentedControl(listOf(stringResource(R.string.att2_form_in),
            stringResource(R.string.att2_form_out)), kind, { kind = it })
        FiveField(stringResource(R.string.att2_form_date), date, { date = it.take(10) },
            hint = stringResource(R.string.att2_form_date_hint),
            error = if (dateOk) null else stringResource(R.string.att2_form_date_invalid))
        FiveField(stringResource(R.string.att2_form_time), time, { time = it.take(5) },
            hint = stringResource(R.string.att2_form_time_hint),
            error = if (timeOk) null else stringResource(R.string.att2_form_time_invalid))
        FiveHrTextareaField(stringResource(R.string.att2_form_note), note, { note = it.take(500) })
        Text(stringResource(R.string.att2_form_note_hint), style = FiveHrTheme.textStyles.small,
            color = FiveHrTheme.colors.textQuiet)
        if (failure != 0) Text(stringResource(failure), color = FiveHrTheme.colors.failed,
            style = FiveHrTheme.textStyles.small)
        FivePrimaryButton(stringResource(R.string.att2_form_submit), {
            if (!busy) {
                busy = true
                failure = 0
                scope.launch {
                    try {
                        val body = correctionRequestBody(if (kind == 0) "in" else "out", date, time, note, null)
                        val response = api.askCorrection(body, java.util.UUID.randomUUID().toString())
                        when (response.status) {
                            200, 201, 204 -> onSent()
                            401 -> onSessionRejected()
                            403 -> failure = R.string.mobile_access_denied
                            409 -> failure = R.string.att2_form_conflict
                            else -> failure = R.string.att2_form_failed
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        failure = R.string.att2_form_failed
                    } finally {
                        busy = false
                    }
                }
            }
        }, modifier = Modifier.fillMaxWidth(), enabled = dateOk && timeOk && noteOk,
            disabledReason = stringResource(R.string.att2_form_required),
            status = if (busy) ButtonFeedbackStatus.Busy else ButtonFeedbackStatus.Idle)
        FiveSecondaryButton(stringResource(R.string.att_cancel), onDismiss, modifier = Modifier.fillMaxWidth())
    }
}
