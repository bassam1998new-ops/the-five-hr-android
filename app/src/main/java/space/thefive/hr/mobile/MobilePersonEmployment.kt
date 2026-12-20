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
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import space.thefive.hr.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrTheme

/**
 * ENDING SOMEBODY'S EMPLOYMENT.
 *
 * The web asks the same three things — the last working day, a reason, and, for "other", the reason
 * in words — states what happens next, and only then takes the decision. The phone keeps that order:
 * the form, the consequences in plain words, and a confirmation that names the day and the reason
 * before anything is written. The final settlement itself is a payroll document and stays on the web.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MobileEndEmployment(
    api: PeopleDocsApi,
    person: PersonRecord,
    onCancel: () -> Unit,
    onEnded: () -> Unit,
    onSessionRejected: () -> Unit,
) {
    val today = remember { LocalDate.now() }
    var day by remember(person.id) { mutableStateOf<LocalDate?>(today) }
    var reason by remember(person.id) { mutableStateOf("resignation") }
    var note by remember(person.id) { mutableStateOf("") }
    var pickDay by remember(person.id) { mutableStateOf(false) }
    var pickReason by remember(person.id) { mutableStateOf(false) }
    var showErrors by remember(person.id) { mutableStateOf(false) }
    var confirming by remember(person.id) { mutableStateOf(false) }
    var saving by remember(person.id) { mutableStateOf(false) }
    var failure by remember(person.id) { mutableIntStateOf(0) }
    var done by remember(person.id) { mutableStateOf(false) }
    var endKey by remember(person.id) { mutableStateOf<String?>(null) }
    val toast = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val draft = EmploymentEnd(day ?: today, reason, note)
    val errors = draft.errors(person.startDate, today)
    fun leave() { if (!saving) onCancel() }

    BackHandler { leave() }
    FiveHrScreenScaffold(
        topBar = { FiveHrTopBar(stringResource(R.string.mobile_people_end_title), { leave() }) },
        bottomBar = {}, toastHostState = toast) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (done) {
                FiveCard {
                    Text(stringResource(R.string.mobile_people_end_done), style = FiveHrTheme.textStyles.sectionTitle)
                    Text(stringResource(R.string.mobile_people_end_done_body, person.name),
                        style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
                }
                FivePrimaryButton(stringResource(R.string.mobile_people_end_back), onEnded)
            } else {
            FiveCard {
                Text(person.name, style = FiveHrTheme.textStyles.sectionTitle)
                val line = listOfNotNull(person.position, person.department).filter { it.isNotBlank() }
                if (line.isNotEmpty()) Text(line.joinToString(" / "), style = FiveHrTheme.textStyles.small,
                    color = FiveHrTheme.colors.textQuiet)
            }
            if (failure != 0) FiveHrMessage(stringResource(failure), tone = MessageTone.Attention)
            FiveCard {
                Text(stringResource(R.string.mobile_people_end_last_day), style = FiveHrTheme.textStyles.smallBold)
                FiveHrGroupedList {
                    FiveHrGroupRow(day?.let { personDayLabel(it) } ?: stringResource(R.string.mobile_people_edit_choose_date),
                        onClick = { pickDay = true }, start = { FiveGlyph("calendar") },
                        modifier = Modifier.testTag("mobile-end-last-day"))
                }
                if (showErrors && errors.lastWorkingDay != 0) {
                    Text(stringResource(errors.lastWorkingDay), style = FiveHrTheme.textStyles.small,
                        color = FiveHrTheme.colors.failed)
                }
                Text(stringResource(R.string.mobile_people_end_reason), style = FiveHrTheme.textStyles.smallBold)
                FiveSecondaryButton(stringResource(employmentReasonLabel(reason)), { pickReason = true },
                    modifier = Modifier.testTag("mobile-end-reason"))
                FiveHrTextareaField(stringResource(R.string.mobile_people_end_note), note, { note = it })
                if (showErrors && errors.note != 0) {
                    Text(stringResource(errors.note), style = FiveHrTheme.textStyles.small,
                        color = FiveHrTheme.colors.failed)
                } else {
                    Text(stringResource(R.string.mobile_people_end_note_hint), style = FiveHrTheme.textStyles.small,
                        color = FiveHrTheme.colors.textQuiet)
                }
            }
            FiveHrGroupedList(stringResource(R.string.mobile_people_end_consequences)) {
                FiveHrGroupRow(stringResource(R.string.mobile_people_end_consequence_access),
                    start = { FiveGlyph("lock") })
                FiveHrGroupRow(stringResource(R.string.mobile_people_end_consequence_directory),
                    start = { FiveGlyph("people") })
                FiveHrGroupRow(stringResource(R.string.mobile_people_end_consequence_documents),
                    start = { FiveGlyph("document") })
                FiveHrGroupRow(stringResource(R.string.mobile_people_end_consequence_settlement),
                    start = { FiveGlyph("wallet") })
            }
            FivePrimaryButton(stringResource(R.string.mobile_people_end_confirm),
                { showErrors = true; if (errors.isEmpty) confirming = true },
                modifier = Modifier.fillMaxWidth().testTag("mobile-end-confirm"))
            FiveSecondaryButton(stringResource(R.string.mobile_leave_cancel), { leave() })
            }
        }
    }
    if (pickDay) {
        val initial = (day ?: today).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val state = rememberDatePickerState(initialSelectedDateMillis = initial,
            initialDisplayedMonthMillis = initial)
        DatePickerDialog(onDismissRequest = { pickDay = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let {
                        day = java.time.Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                    }
                    pickDay = false
                }, enabled = state.selectedDateMillis != null,
                    modifier = Modifier.testTag("mobile-end-day-confirm")) {
                    Text(stringResource(R.string.a11y_use_date))
                }
            },
            dismissButton = {
                TextButton(onClick = { pickDay = false }) { Text(stringResource(R.string.mobile_leave_cancel)) }
            }) { FiveHrModalContent { DatePicker(state = state) } }
    }
    if (pickReason) {
        FiveHrBottomSheet(stringResource(R.string.mobile_people_end_reason), { pickReason = false }) {
            employmentReasons.forEach { option ->
                FiveHrGroupRow(stringResource(employmentReasonLabel(option)),
                    onClick = { reason = option; pickReason = false },
                    end = if (option == reason) ({ FiveGlyph("check", tint = FiveHrTheme.colors.brand) }) else null)
            }
        }
    }
    if (confirming) {
        FiveHrDangerConfirm(
            title = stringResource(R.string.mobile_people_end_title),
            question = stringResource(R.string.mobile_people_end_question,
                day?.let { personDayLabel(it) } ?: "", stringResource(employmentReasonLabel(reason))),
            confirmLabel = stringResource(R.string.mobile_people_end_action),
            keepLabel = stringResource(R.string.leave_keep_editing),
            onKeep = { confirming = false },
            onConfirm = {
                if (!saving) {
                    saving = true
                    failure = 0
                    val key = endKey ?: java.util.UUID.randomUUID().toString().also { endKey = it }
                    scope.launch {
                        try {
                            val response = api.endEmployment(person.id, draft.toJson(), key)
                            when (response.status) {
                                200 -> { endKey = null; confirming = false; done = true }
                                400 -> { confirming = false; failure = R.string.mobile_people_end_refused }
                                401 -> onSessionRejected()
                                403 -> { confirming = false; failure = R.string.mobile_access_denied }
                                409 -> { confirming = false; failure = R.string.mobile_people_end_conflict }
                                429 -> { confirming = false; failure = R.string.mobile_rate_limited }
                                else -> { confirming = false; failure = R.string.mobile_unavailable }
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            confirming = false
                            failure = R.string.mobile_unavailable
                        } finally {
                            saving = false
                        }
                    }
                }
            })
    }
}

internal fun employmentReasonLabel(reason: String): Int = when (reason) {
    "resignation" -> R.string.mobile_people_end_reason_resignation
    "termination" -> R.string.mobile_people_end_reason_termination
    "contract_end" -> R.string.mobile_people_end_reason_contract
    else -> R.string.mobile_people_end_reason_other
}
