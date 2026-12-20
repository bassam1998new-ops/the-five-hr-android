package space.thefive.hr.mobile

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import space.thefive.hr.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrTheme

/**
 * One day of attendance, as the web's day review draws it: the day's numbers, the corrections that
 * need a person, and one person's punches with the evidence behind them, their corrections and who
 * changed what. HR may also open anybody on the day from here.
 *
 * [employeeId] null is the viewer's own day. [canManage] is the server's answer, not a guess from a
 * role name: the decision actions only exist when it is true, and the server refuses them anyway.
 */
@Composable
internal fun AttendanceDayScreen(api: AttendanceApi, workplace: String, date: String,
    employeeId: String?, canManage: Boolean, onBack: () -> Unit, onSessionRejected: () -> Unit,
    onAskCorrection: (String) -> Unit) {
    val context = LocalContext.current
    var day by remember(workplace) { mutableStateOf(date) }
    var person by remember(workplace, date) { mutableStateOf(employeeId) }
    var data by remember(workplace) { mutableStateOf<AttendanceDayBundle?>(null) }
    var attempt by remember(workplace) { mutableIntStateOf(0) }
    var loading by remember(workplace) { mutableStateOf(true) }
    var error by remember(workplace) { mutableIntStateOf(0) }
    var evidence by remember(workplace) { mutableStateOf<AttendancePunch?>(null) }
    var deciding by remember(workplace) { mutableStateOf<AttendanceCorrection?>(null) }
    val scroll = rememberScrollState()

    LaunchedEffect(workplace, day, person, attempt) {
        loading = true
        error = 0
        try {
            val response = api.day(day, person)
            when (response.status) {
                200 -> data = AttendanceDayBundle.parse(response.body, workplace, day)
                401 -> onSessionRejected()
                403 -> error = R.string.mobile_access_denied
                404 -> error = R.string.att2_day_not_ready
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

    fun open(uri: String?) {
        if (uri == null) return
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uri))) }
    }

    BackHandler { onBack() }
    FiveHrScreenScaffold(topBar = {
        FiveHrTopBar(stringResource(R.string.att2_day_title), onBack)
    }, bottomBar = {}, toastHostState = remember { SnackbarHostState() }) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).verticalScroll(scroll).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FiveSecondaryButton("\u2039", { day = shiftDayBy(day, -1) }, Modifier.weight(1f))
                FiveSecondaryButton(stringResource(R.string.att2_day_today), {
                    day = data?.today ?: java.time.LocalDate.now().toString()
                }, Modifier.weight(1f))
                FiveSecondaryButton("\u203a", { day = shiftDayBy(day, 1) }, Modifier.weight(1f))
            }
            Text(dayHeading(day), style = FiveHrTheme.textStyles.sectionTitle)

            val current = data
            if (loading && current == null) {
                FiveHrStatePanel(StatePanelState.Loading, stringResource(R.string.mobile_connecting))
            } else if (error != 0) {
                FiveHrStatePanel(
                    if (error == R.string.mobile_access_denied) StatePanelState.NoAccess else StatePanelState.Error,
                    stringResource(error),
                    onRetry = if (error == R.string.mobile_access_denied) null else {{ attempt++ }})
            } else if (current != null) {
                val manage = canManage || current.canManage
                if (current.people.isNotEmpty() || current.numbers.present + current.numbers.late +
                    current.numbers.missing + current.numbers.pending > 0) {
                    FiveHrNumberTiles(listOf(
                        stringResource(R.string.att2_numbers_present) to current.numbers.present.toString(),
                        stringResource(R.string.att2_numbers_late) to current.numbers.late.toString(),
                        stringResource(R.string.att2_numbers_missing) to current.numbers.missing.toString(),
                        stringResource(R.string.att2_numbers_pending) to current.numbers.pending.toString()))
                }
                if (manage) {
                    if (current.needsYou.isEmpty()) {
                        FiveCard {
                            Text(stringResource(R.string.att2_needs_you), style = FiveHrTheme.textStyles.smallBold)
                            Text(stringResource(R.string.att2_needs_you_empty), style = FiveHrTheme.textStyles.small,
                                color = FiveHrTheme.colors.textQuiet)
                        }
                    } else {
                        FiveHrGroupedList(stringResource(R.string.att2_needs_you)) {
                            current.needsYou.forEach { request ->
                                FiveHrGroupRow(request.employeeName ?: stringResource(R.string.att2_someone),
                                    correctionLine(request),
                                    onClick = { deciding = request },
                                    end = { FiveHrStatusDot(correctionStatusLabel(request.status),
                                        correctionStatusColor(request.status)) },
                                    modifier = Modifier.testTag("att2-needs-" + request.id))
                            }
                        }
                    }
                }
                current.person?.let { detail ->
                    PersonDayCard(detail)
                    if (detail.punches.isEmpty()) {
                        FiveHrStatePanel(StatePanelState.Empty, stringResource(R.string.att2_punches_empty))
                    } else {
                        FiveHrGroupedList(stringResource(R.string.att2_punches)) {
                            detail.punches.forEach { punch ->
                                FiveHrGroupRow(
                                    (if (punch.kind == "in") stringResource(R.string.att2_punch_in)
                                        else stringResource(R.string.att2_punch_out)) + "  " + punch.at,
                                    punch.place ?: punch.method,
                                    onClick = if (punch.evidence != null) ({ evidence = punch }) else null,
                                    end = if (punch.evidence != null) {
                                        { FiveGlyph("camera", tint = FiveHrTheme.colors.textQuiet) }
                                    } else null,
                                    modifier = Modifier.testTag("att2-punch-" + punch.id))
                            }
                        }
                    }
                    if (detail.corrections.isNotEmpty()) {
                        FiveHrGroupedList(stringResource(R.string.att2_corrections)) {
                            detail.corrections.forEach { request ->
                                FiveHrGroupRow(correctionLine(request), request.decisionNote ?: request.question,
                                    onClick = if (manage && request.status != "approved" && request.status != "rejected")
                                        ({ deciding = request }) else null,
                                    end = { FiveHrStatusDot(correctionStatusLabel(request.status),
                                        correctionStatusColor(request.status)) })
                            }
                        }
                    }
                    if (detail.changes.isNotEmpty()) {
                        FiveHrGroupedList(stringResource(R.string.att2_changes)) {
                            detail.changes.forEach { change ->
                                FiveHrGroupRow(change.what, change.by, metadata = change.at)
                            }
                        }
                    }
                }
                if (current.people.isNotEmpty()) {
                    FiveHrGroupedList(stringResource(R.string.att2_people_today)) {
                        current.people.forEach { row ->
                            FiveHrGroupRow(row.name,
                                listOfNotNull(row.firstIn?.let { stringResource(R.string.att2_first_in, it) },
                                    row.lastOut?.let { stringResource(R.string.att2_last_out, it) },
                                    row.minutes?.let { attendanceDuration(it) }).joinToString("  ·  "),
                                onClick = { person = row.employeeId },
                                end = { FiveHrStatusDot(stringResource(attendanceStateLabel(row.state)),
                                    attendanceStateColour(row.state)) },
                                modifier = Modifier.testTag("att2-person-" + row.employeeId))
                        }
                    }
                }
                if (person == null) {
                    FivePrimaryButton(stringResource(R.string.att2_ask_correction), { onAskCorrection(day) },
                        modifier = Modifier.fillMaxWidth())
                }
                FiveSecondaryButton(stringResource(R.string.mobile_refresh_access), { attempt++ })
            }
        }
    }

    evidence?.let { punch ->
        FiveHrBottomSheet(stringResource(R.string.att2_evidence), { evidence = null }) {
            Text((if (punch.kind == "in") stringResource(R.string.att2_punch_in)
                else stringResource(R.string.att2_punch_out)) + "  " + punch.at,
                style = FiveHrTheme.textStyles.itemTitle)
            punch.place?.let { Text(it, style = FiveHrTheme.textStyles.small) }
            val proof = punch.evidence
            if (proof == null) {
                Text(stringResource(R.string.att2_evidence_no_photo), style = FiveHrTheme.textStyles.small,
                    color = FiveHrTheme.colors.textQuiet)
            } else {
                if (proof.hasPhoto) {
                    FiveSecondaryButton(stringResource(R.string.att2_evidence_open_photo),
                        { open(proof.photoUrl) }, modifier = Modifier.fillMaxWidth())
                } else {
                    Text(stringResource(R.string.att2_evidence_no_photo), style = FiveHrTheme.textStyles.small,
                        color = FiveHrTheme.colors.textQuiet)
                }
                if (proof.hasPoint) {
                    Text(stringResource(R.string.att2_evidence_where, proof.lat.toString(), proof.lng.toString()),
                        style = FiveHrTheme.textStyles.small)
                    proof.accuracyM?.let {
                        Text(stringResource(R.string.att2_evidence_accuracy, it.toInt().toString()),
                            style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
                    }
                    FiveSecondaryButton(stringResource(R.string.att2_evidence_open_map),
                        { open(proof.mapUri) }, modifier = Modifier.fillMaxWidth())
                }
                proof.capturedAt?.let {
                    Text(it, style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
                }
            }
        }
    }

    deciding?.let { request ->
        AttendanceDecisionSheet(api = api, workplace = workplace, request = request,
            onDismiss = { deciding = null },
            onDone = { deciding = null; attempt++ },
            onSessionRejected = onSessionRejected)
    }
}

@Composable
private fun PersonDayCard(detail: AttendancePersonDay) {
    FiveCard {
        Text(detail.name, style = FiveHrTheme.textStyles.itemTitle)
        FiveHrStatusDot(stringResource(attendanceStateLabel(detail.state)),
            attendanceStateColour(detail.state))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.att2_first_in), style = FiveHrTheme.textStyles.small,
                    color = FiveHrTheme.colors.textQuiet)
                Text(detail.firstIn ?: "\u2014", style = FiveHrTheme.textStyles.body)
            }
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.att2_last_out), style = FiveHrTheme.textStyles.small,
                    color = FiveHrTheme.colors.textQuiet)
                Text(detail.lastOut ?: "\u2014", style = FiveHrTheme.textStyles.body)
            }
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.att2_worked), style = FiveHrTheme.textStyles.small,
                    color = FiveHrTheme.colors.textQuiet)
                Text(detail.minutes?.let { attendanceDuration(it) } ?: "\u2014",
                    style = FiveHrTheme.textStyles.body)
            }
        }
        detail.lateMin?.takeIf { it > 0 }?.let {
            FiveHrStatusDot(stringResource(R.string.att2_late_by, it.toString()), FiveHrTheme.colors.attention)
        }
        if (detail.missingCheckout || detail.autoCloseNeedsReview) {
            FiveHrMessage(stringResource(R.string.att2_missing_checkout_notice), MessageTone.Attention)
        }
        if (detail.manualCorrected) {
            Text(stringResource(R.string.att2_manual_corrected), style = FiveHrTheme.textStyles.small,
                color = FiveHrTheme.colors.textQuiet)
        }
    }
}

@Composable
private fun correctionStatusColor(status: String) = correctionStatusColour(status)
