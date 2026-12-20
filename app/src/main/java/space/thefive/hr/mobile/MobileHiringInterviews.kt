package space.thefive.hr.mobile

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeParseException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import space.thefive.hr.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrTheme

/* INTERVIEWS, AND DINA'S OWN.
 *
 * The web puts two things behind one dock tab: the interviews the team books with a person, and the
 * interviews Dina runs. The phone keeps both, as two segments of one screen.
 *
 * Booking is a form, and the form refuses a clash it can see: the same candidate, or a panelist the
 * two slots share, in overlapping minutes. That check is the phone's own, over the interviews it
 * has already read — the server still decides, and a refusal comes back as a sentence.
 */

internal fun interviewKindLabel(kind: String): String = when (kind.lowercase()) {
    "hr", "hr screen", "screen" -> "HR screen"
    "technical", "tech" -> "Technical"
    "final", "offer" -> "Final"
    else -> kind
}

internal fun interviewStateLabel(state: String): Int = when (state) {
    "scheduled", "booked", "confirmed" -> R.string.mobile_hiring_interview_state_booked
    "cancelled" -> R.string.mobile_hiring_interview_state_cancelled
    "done", "completed" -> R.string.mobile_hiring_interview_state_done
    else -> R.string.mobile_hiring_interview_state_proposed
}

internal fun dinaStateLabel(state: String): Int = when (state) {
    "live", "running", "in_progress" -> R.string.mobile_hiring_dina_state_live
    "completed", "done" -> R.string.mobile_hiring_dina_state_completed
    "reviewed" -> R.string.mobile_hiring_dina_state_reviewed
    "declined" -> R.string.mobile_hiring_dina_state_declined
    "cancelled", "expired" -> R.string.mobile_hiring_dina_state_cancelled
    else -> R.string.mobile_hiring_dina_state_invited
}

/** The interviews this row clashes with, by the same rule the form uses before it books. */
internal fun clashesWith(row: HiringInterview, rows: List<HiringInterview>): List<HiringInterview> {
    val at = parseHiringInstant(row.startsAt) ?: return emptyList()
    return interviewConflicts(rows.filter { it.id != row.id }, row.candidateName, row.panelists, at, row.minutes)
}

@Composable
internal fun HiringInterviewsTab(gateway: HiringGateway, workplace: String, toast: SnackbarHostState,
    onSessionRejected: () -> Unit) {
    var segment by remember(workplace) { mutableIntStateOf(0) }
    var attempt by remember(workplace) { mutableIntStateOf(0) }
    val interviews = rememberHiringRead(workplace, "interviews", attempt, { gateway.interviews() },
        { HiringInterviewList.parse(it) }, onSessionRejected)
    val dina = rememberHiringRead(workplace, "dina", attempt, { gateway.dina() },
        { DinaInterviewList.parse(it) }, onSessionRejected)
    val board = rememberHiringRead(workplace, "board-for-booking", attempt, { gateway.board() },
        { HiringBoard.parse(it) }, onSessionRejected)
    var open by remember(workplace) { mutableStateOf<HiringInterview?>(null) }
    var openDina by remember(workplace) { mutableStateOf<DinaInterviewRow?>(null) }
    var booking by remember(workplace) { mutableStateOf(false) }
    val scroll = rememberScrollState()

    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        FiveHrSegmentedControl(
            listOf(stringResource(R.string.mobile_hiring_interviews_booked),
                stringResource(R.string.mobile_hiring_interviews_dina)),
            segment) { segment = it }
        if (segment == 0) {
            if (interviews !is HiringRead.Ready) {
                HiringReadPanel(interviews) { attempt++ }
            } else {
                val rows = interviews.value?.items.orEmpty().filter { !it.cancelled }
                    .sortedBy { parseHiringInstant(it.startsAt) ?: LocalDateTime.MAX }
                if (rows.isEmpty()) {
                    FiveHrStatePanel(StatePanelState.Empty, stringResource(R.string.mobile_hiring_interviews_empty))
                } else {
                    FiveHrGroupedList(stringResource(R.string.mobile_hiring_interviews_upcoming)) {
                        rows.forEach { row ->
                            val clash = clashesWith(row, rows)
                            FiveHrGroupRow(
                                title = row.candidateName,
                                subtitle = listOfNotNull(row.roleTitle, interviewKindLabel(row.kind))
                                    .joinToString(" · "),
                                metadata = listOfNotNull(
                                    interviewWhen(row.startsAt),
                                    if (row.panelists.isEmpty()) null
                                    else row.panelists.joinToString(", "),
                                ).joinToString(" · "),
                                end = if (clash.isEmpty()) null else {
                                    { FiveHrStatusDot(stringResource(R.string.mobile_hiring_interview_clash),
                                        FiveHrTheme.colors.attentionInk) }
                                },
                                onClick = { open = row },
                                modifier = Modifier.testTag("mobile-interview-" + row.id))
                        }
                    }
                }
                FivePrimaryButton(stringResource(R.string.mobile_hiring_interview_schedule),
                    { booking = true })
            }
        } else {
            if (dina !is HiringRead.Ready) {
                HiringReadPanel(dina) { attempt++ }
            } else {
                val rows = dina.value?.items.orEmpty()
                if (rows.isEmpty()) {
                    FiveHrStatePanel(StatePanelState.Empty, stringResource(R.string.mobile_hiring_dina_empty))
                } else {
                    FiveHrGroupedList(stringResource(R.string.mobile_hiring_interviews_dina)) {
                        rows.forEach { row ->
                            FiveHrGroupRow(
                                title = row.candidateName,
                                subtitle = row.roleTitle,
                                metadata = listOfNotNull(
                                    row.at?.let { interviewWhen(it) },
                                    row.score?.let { stringResource(R.string.mobile_hiring_dina_score, it) },
                                ).joinToString(" · "),
                                end = { Text(stringResource(dinaStateLabel(row.state)),
                                    style = FiveHrTheme.textStyles.smallBold,
                                    color = FiveHrTheme.colors.textQuiet) },
                                onClick = { openDina = row },
                                modifier = Modifier.testTag("mobile-dina-" + row.id))
                        }
                    }
                }
                Text(stringResource(R.string.mobile_hiring_dina_web_note),
                    style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
            }
        }
        FiveSecondaryButton(stringResource(R.string.mobile_refresh_access), { attempt++ })
    }

    val row = open
    val dinaRow = openDina
    if (dinaRow != null) DinaInterviewSheet(dinaRow) { openDina = null }
    if (row != null) {
        val cancelledMessage = stringResource(R.string.mobile_hiring_interview_cancelled, row.candidateName)
        val scope = rememberCoroutineScope()
        var busy by remember(row.id) { mutableStateOf(false) }
        var error by remember(row.id) { mutableIntStateOf(0) }
        FiveHrBottomSheet(stringResource(R.string.mobile_hiring_interview), { open = null }, canDismiss = { !busy }) {
            Text(row.candidateName, style = FiveHrTheme.textStyles.sectionTitle)
            FiveHrGroupedList {
                row.roleTitle?.let { FiveHrGroupRow(stringResource(R.string.mobile_hiring_role), it) }
                FiveHrGroupRow(stringResource(R.string.mobile_hiring_interview_when), interviewWhen(row.startsAt))
                FiveHrGroupRow(stringResource(R.string.mobile_hiring_interview_kind), interviewKindLabel(row.kind))
                FiveHrGroupRow(stringResource(R.string.mobile_hiring_interview_minutes), row.minutes.toString())
                if (row.panelists.isNotEmpty()) {
                    FiveHrGroupRow(stringResource(R.string.mobile_hiring_interview_panel),
                        row.panelists.joinToString(", "))
                }
                row.location?.let { FiveHrGroupRow(stringResource(R.string.mobile_hiring_interview_location), it) }
                FiveHrGroupRow(stringResource(R.string.mobile_hiring_interview_state),
                    stringResource(interviewStateLabel(row.status)))
            }
            if (error != 0) FiveHrMessage(stringResource(error), MessageTone.Attention)
            FiveSecondaryButton(stringResource(R.string.mobile_hiring_interview_cancel), {
                busy = true; error = 0
                scope.launch {
                    try {
                        val response = gateway.cancelInterview(row.id)
                        when (response.status) {
                            200, 204 -> { toast.showSnackbar(cancelledMessage); open = null; attempt++ }
                            401 -> onSessionRejected()
                            403 -> error = R.string.mobile_access_denied
                            HIRING_ROUTE_MISSING -> error = R.string.mobile_hiring_not_on_phone
                            else -> error = R.string.mobile_hiring_interview_cancel_failed
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        error = R.string.mobile_unavailable
                    } finally {
                        busy = false
                    }
                }
            }, enabled = !busy, disabledReason = stringResource(R.string.mobile_hiring_working))
            Text(stringResource(R.string.mobile_hiring_interview_web_note),
                style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
        }
    }

    if (booking) {
        val candidates = board.value?.candidates.orEmpty().filter { it.applicationId != null }
        HiringBookingSheet(candidates, interviews.value?.items.orEmpty(), gateway, toast,
            onDismiss = { booking = false },
            onBooked = { booking = false; attempt++ },
            onSessionRejected = onSessionRejected)
    }
}

/** The booking form. The clash check runs as the fields fill, so a person sees the clash before
 * they send, not after. */
@Composable
private fun HiringBookingSheet(candidates: List<HiringCandidate>, rows: List<HiringInterview>,
    gateway: HiringGateway, toast: SnackbarHostState, onDismiss: () -> Unit, onBooked: () -> Unit,
    onSessionRejected: () -> Unit) {
    val scope = rememberCoroutineScope()
    val today = remember { LocalDate.now() }
    var candidateIndex by remember { mutableIntStateOf(0) }
    var date by remember { mutableStateOf(today.toString()) }
    var time by remember { mutableStateOf("10:00") }
    var kindIndex by remember { mutableIntStateOf(0) }
    var panel by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableIntStateOf(0) }
    val bookedMessage = stringResource(R.string.mobile_hiring_interview_booked)

    val chosen = candidates.getOrNull(candidateIndex)
    val panelists = panel.split(",").map { it.trim() }.filter { it.isNotEmpty() }
    val start = runCatching { LocalDateTime.of(LocalDate.parse(date), LocalTime.parse(time)) }.getOrNull()
    val clash = if (chosen != null && start != null) {
        interviewConflicts(rows, chosen.name, panelists, start, 30)
    } else emptyList()

    fun book() {
        if (busy || chosen?.applicationId == null) return
        if (start == null) { error = R.string.mobile_hiring_interview_slot_invalid; return }
        busy = true; error = 0
        val body = hiringJson(
            "applicationId" to chosen.applicationId,
            "candidateId" to chosen.id,
            "startsAt" to start.atZone(java.time.ZoneId.systemDefault()).toInstant().toString(),
            "minutes" to 30,
            "kind" to INTERVIEW_KINDS[kindIndex],
            "panelists" to panelists,
        )
        scope.launch {
            try {
                val response = gateway.scheduleInterview(body, hiringKey())
                when (response.status) {
                    200, 201 -> { toast.showSnackbar(bookedMessage); onBooked() }
                    401 -> onSessionRejected()
                    403 -> error = R.string.mobile_access_denied
                    409 -> error = R.string.mobile_hiring_interview_clash_refused
                    HIRING_ROUTE_MISSING -> error = R.string.mobile_hiring_not_on_phone
                    else -> error = R.string.mobile_hiring_interview_book_failed
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                error = R.string.mobile_unavailable
            } finally {
                busy = false
            }
        }
    }

    FiveHrBottomSheet(stringResource(R.string.mobile_hiring_interview_schedule), onDismiss,
        canDismiss = { !busy }) {
        if (candidates.isEmpty()) {
            Text(stringResource(R.string.mobile_hiring_interview_no_candidates),
                style = FiveHrTheme.textStyles.body)
        } else {
            FiveHrSelectField(stringResource(R.string.mobile_hiring_interview_candidate),
                candidates.map { it.name }, candidateIndex) { candidateIndex = it }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FiveField(stringResource(R.string.mobile_hiring_interview_date), date, { date = it },
                    modifier = Modifier.weight(1f), hint = today.toString(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next))
                FiveField(stringResource(R.string.mobile_hiring_interview_time), time, { time = it },
                    modifier = Modifier.weight(1f), hint = "10:00",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done))
            }
            FiveHrSelectField(stringResource(R.string.mobile_hiring_interview_kind), INTERVIEW_KINDS,
                kindIndex) { kindIndex = it }
            FiveField(stringResource(R.string.mobile_hiring_interview_panel), panel, { panel = it },
                hint = stringResource(R.string.mobile_hiring_interview_panel_hint),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done))
            if (start == null) {
                FiveHrMessage(stringResource(R.string.mobile_hiring_interview_slot_invalid), MessageTone.Attention)
            } else if (clash.isNotEmpty()) {
                FiveHrMessage(stringResource(R.string.mobile_hiring_interview_clash,
                    clash.first().candidateName + " · " + interviewWhen(clash.first().startsAt)),
                    MessageTone.Attention)
            }
            if (error != 0) FiveHrMessage(stringResource(error), MessageTone.Attention)
            FivePrimaryButton(stringResource(R.string.mobile_hiring_interview_schedule), { book() },
                enabled = !busy && start != null, disabledReason = stringResource(R.string.mobile_hiring_interview_slot_invalid),
                status = if (busy) ButtonFeedbackStatus.Busy else ButtonFeedbackStatus.Idle)
        }
    }
}

/** Dina's interview: what state it is in and what Dina made of it. The recording, the transcript and
 * the notes are a review room of their own, and they stay on the web. */
@Composable
private fun DinaInterviewSheet(row: DinaInterviewRow, onDismiss: () -> Unit) {
    FiveHrBottomSheet(stringResource(R.string.mobile_hiring_dina_interview), onDismiss) {
        Text(row.candidateName, style = FiveHrTheme.textStyles.sectionTitle)
        FiveHrGroupedList {
            row.roleTitle?.let { FiveHrGroupRow(stringResource(R.string.mobile_hiring_role), it) }
            FiveHrGroupRow(stringResource(R.string.mobile_hiring_interview_state),
                stringResource(dinaStateLabel(row.state)))
            row.score?.let {
                FiveHrGroupRow(stringResource(R.string.mobile_hiring_dina_score, it))
            }
            row.at?.let { FiveHrGroupRow(stringResource(R.string.mobile_hiring_interview_when), interviewWhen(it)) }
        }
        Text(stringResource(R.string.mobile_hiring_dina_web_note), style = FiveHrTheme.textStyles.small,
            color = FiveHrTheme.colors.textQuiet)
    }
}
