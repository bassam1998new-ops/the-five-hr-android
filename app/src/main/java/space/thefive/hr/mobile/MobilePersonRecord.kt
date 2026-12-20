package space.thefive.hr.mobile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import space.thefive.hr.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrTheme

/**
 * ONE PERSON, AS THE WEB'S RECORD SHOWS THEM.
 *
 * The web opens this person's record as a drawer from the directory and as a page from a link; both
 * carry the same four tabs (Overview, Payroll, Documents, Leaves) and the phone adds the person's
 * attendance month, which the web has on the Attendance screen. Each tab reads and fails on its own:
 * a payroll read that is refused never blanks the documents beside it, and the header is drawn from
 * the record read alone.
 *
 * Nothing here is a permission decision. The server decides what a viewer may open and says so on the
 * record (`canEdit`, `canEndEmployment`); this screen draws only the controls the server offered.
 */
@Composable
internal fun MobilePersonRecord(
    api: PeopleDocsApi,
    workplace: String,
    userId: String,
    personId: String,
    onBack: () -> Unit,
    onSessionRejected: () -> Unit,
) {
    var attempt by remember(workplace, personId) { mutableIntStateOf(0) }
    var record by remember(workplace, personId, attempt) { mutableStateOf<PersonRecord?>(null) }
    var loading by remember(workplace, personId, attempt) { mutableStateOf(true) }
    var error by remember(workplace, personId, attempt) { mutableIntStateOf(0) }
    var tab by remember(workplace, personId) { mutableIntStateOf(0) }
    var editing by remember(workplace, personId) { mutableStateOf(false) }
    var sheet by remember(workplace, personId) { mutableStateOf<PersonDocument?>(null) }
    var refresh by remember(workplace, personId) { mutableIntStateOf(0) }
    val toast = remember { SnackbarHostState() }

    LaunchedEffect(workplace, userId, personId, attempt) {
        loading = true
        error = 0
        try {
            val response = api.personRecord(personId)
            when (response.status) {
                200 -> record = runCatching { PersonRecord.parse(response.body, workplace, personId) }
                    .getOrElse { PersonRecord.parseLegacy(response.body, workplace, personId) }
                401 -> onSessionRejected()
                403 -> error = R.string.mobile_access_denied
                404 -> error = R.string.mobile_people_not_found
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

    if (editing) {
        val person = record
        if (person != null) {
            MobilePersonEdit(api, workplace, person, onCancel = { editing = false },
                onSaved = { editing = false; attempt++; refresh++ }, onSessionRejected = onSessionRejected)
            return
        }
        editing = false
    }
    BackHandler { if (sheet != null) sheet = null else onBack() }
    FiveHrScreenScaffold(
        topBar = { FiveHrTopBar(record?.name ?: stringResource(R.string.people_profile), onBack) },
        bottomBar = {}, toastHostState = toast) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            when {
                loading && record == null -> FiveHrStatePanel(StatePanelState.Loading, stringResource(R.string.mobile_connecting))
                error != 0 -> FiveHrStatePanel(
                    if (error == R.string.mobile_access_denied) StatePanelState.NoAccess else StatePanelState.Error,
                    stringResource(error),
                    onRetry = if (error == R.string.mobile_access_denied || error == R.string.mobile_people_not_found) null
                    else ({ attempt++ }))
                record != null -> {
                    val person = record!!
                    PersonHeader(person)
                    val tabs = listOf(R.string.mobile_people_tab_overview, R.string.mobile_people_tab_documents,
                        R.string.mobile_people_tab_payroll, R.string.mobile_people_tab_attendance,
                        R.string.mobile_people_tab_leave)
                    FiveHrTabs(tabs.map { stringResource(it) }, tab) { tab = it }
                    when (tab) {
                        0 -> OverviewTab(person, onEdit = if (person.canEdit) ({ editing = true }) else null)
                        1 -> PersonDocumentsTab(api, workplace, person, refresh, onSessionRejected,
                            onOpen = { sheet = it })
                        2 -> PersonPayrollTab(api, workplace, person.id, refresh, onSessionRejected)
                        3 -> PersonAttendanceTab(api, workplace, person.id, refresh, onSessionRejected)
                        else -> PersonLeaveTab(api, workplace, person.id, refresh, onSessionRejected)
                    }
                }
            }
        }
    }
    sheet?.let { document ->
        PersonDocumentSheet(document, canArchive = record?.canEdit == true,
            onDismiss = { sheet = null },
            onArchive = {
                sheet = null
                refresh++
            },
            api = api, onSessionRejected = onSessionRejected)
    }
}

@Composable
private fun PersonHeader(person: PersonRecord) {
    FiveCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FiveHrAvatar(person.name, 56.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(person.name, style = FiveHrTheme.textStyles.sectionTitle)
                val line = listOfNotNull(person.position, person.department).filter { it.isNotBlank() }
                if (line.isNotEmpty()) Text(line.joinToString(" / "), style = FiveHrTheme.textStyles.small,
                    color = FiveHrTheme.colors.textQuiet)
                PersonStatus(person.status)
            }
        }
        if (person.email != null || person.phone != null) {
            FiveHrGroupedList {
                person.email?.let { FiveHrGroupRow(stringResource(R.string.mobile_people_email), it) }
                person.phone?.let { FiveHrGroupRow(stringResource(R.string.mobile_people_phone), it,
                    subtitleDirection = androidx.compose.ui.text.style.TextDirection.Ltr) }
            }
        }
    }
}

@Composable
private fun PersonStatus(status: String) {
    val label = when (status) {
        "active" -> R.string.mobile_people_active
        "on_leave" -> R.string.mobile_people_on_leave
        else -> R.string.mobile_people_offboarded
    }
    val tone = when (status) {
        "active" -> FiveHrTheme.colors.done
        "on_leave" -> FiveHrTheme.colors.attention
        else -> FiveHrTheme.colors.textQuiet
    }
    FiveHrStatusDot(stringResource(label), tone)
}

/** The web's "About" card, in the same order, with the same dash for an absent value. */
@Composable
private fun OverviewTab(person: PersonRecord, onEdit: (() -> Unit)?) {
    val unset = stringResource(R.string.review_not_set)
    FiveHrGroupedList(stringResource(R.string.mobile_people_about)) {
        FiveHrGroupRow(stringResource(R.string.mobile_people_email), person.email ?: unset)
        FiveHrGroupRow(stringResource(R.string.mobile_people_phone), person.phone ?: unset,
            subtitleDirection = androidx.compose.ui.text.style.TextDirection.Ltr)
        FiveHrGroupRow(stringResource(R.string.mobile_people_national_id), person.nationalId ?: unset,
            subtitleDirection = androidx.compose.ui.text.style.TextDirection.Ltr)
        FiveHrGroupRow(stringResource(R.string.mobile_people_code), person.code ?: unset)
        FiveHrGroupRow(stringResource(R.string.people_department), person.department ?: unset)
        FiveHrGroupRow(stringResource(R.string.mobile_people_position), person.position ?: unset)
        FiveHrGroupRow(stringResource(R.string.mobile_people_branch), person.branch ?: unset)
        FiveHrGroupRow(stringResource(R.string.mobile_people_manager), person.managerName ?: unset)
        FiveHrGroupRow(stringResource(R.string.profile_hire_date), dateLine(person.startDate) ?: unset)
        FiveHrGroupRow(stringResource(R.string.mobile_people_end_date), dateLine(person.endDate) ?: unset)
        if (person.paymentMethod != null || person.account != null) {
            FiveHrGroupRow(stringResource(R.string.mobile_people_payment_method),
                person.paymentMethod?.let { stringResource(paymentMethodLabel(it)) } ?: unset)
            FiveHrGroupRow(stringResource(R.string.mobile_people_account), person.account ?: unset)
        }
    }
    if (onEdit != null) {
        FiveCard {
            Text(stringResource(R.string.mobile_people_employment), style = FiveHrTheme.textStyles.smallBold,
                color = FiveHrTheme.colors.textQuiet)
            if (onEdit != null) {
                FivePrimaryButton(stringResource(R.string.mobile_people_edit), onEdit,
                    modifier = Modifier.fillMaxWidth().testTag("mobile-person-edit"))
            }
        }
    }
}

@Composable
private fun PersonDocumentsTab(
    api: PeopleDocsApi, workplace: String, person: PersonRecord, refresh: Int,
    onSessionRejected: () -> Unit, onOpen: (PersonDocument) -> Unit,
) {
    var attempt by remember(person.id) { mutableIntStateOf(0) }
    var items by remember(person.id, attempt, refresh) { mutableStateOf<List<PersonDocument>?>(null) }
    var loading by remember(person.id, attempt, refresh) { mutableStateOf(true) }
    var error by remember(person.id, attempt, refresh) { mutableIntStateOf(0) }
    LaunchedEffect(person.id, attempt, refresh) {
        loading = true
        error = 0
        try {
            val response = api.personDocuments(person.id)
            when (response.status) {
                200 -> items = PersonDocument.parse(response.body, workplace)
                401 -> onSessionRejected()
                403 -> error = R.string.mobile_access_denied
                404 -> error = R.string.mobile_people_not_found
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
    when {
        loading && items == null -> FiveHrStatePanel(StatePanelState.Loading, stringResource(R.string.mobile_connecting))
        error != 0 -> FiveHrStatePanel(
            if (error == R.string.mobile_access_denied) StatePanelState.NoAccess else StatePanelState.Error,
            stringResource(error),
            onRetry = if (error == R.string.mobile_access_denied) null else ({ attempt++ }))
        items.isNullOrEmpty() -> FiveHrStatePanel(StatePanelState.Empty, stringResource(R.string.mobile_documents_empty))
        else -> {
            FiveHrGroupedList {
                items!!.forEach { document ->
                    FiveHrGroupRow(document.name, documentLine(document), onClick = { onOpen(document) },
                        start = { FiveGlyph("document") },
                        end = { DocumentStatusDot(document.status) },
                        modifier = Modifier.testTag("mobile-person-document-" + document.id))
                }
            }
            FiveSecondaryButton(stringResource(R.string.mobile_people_documents_refresh), { attempt++ })
        }
    }
}

/** The one line under a document: its type and its expiry, or that it has none. */
@Composable
internal fun documentLine(document: PersonDocument): String {
    val date = document.expiresAt?.let {
        formatPickerDate(it.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(), fiveHrDateLocale(), true)
    }
    val type = docTypeLabel(document.docType)
    return type + " · " + when {
        date == null -> stringResource(R.string.mobile_documents_no_expiry).lowercase()
        document.status == "expired" -> stringResource(R.string.mobile_documents_expired_on, date)
        else -> stringResource(R.string.mobile_documents_expires, date)
    }
}

@Composable
internal fun DocumentStatusDot(status: String) {
    val label = when (status) {
        "expired" -> R.string.mobile_documents_expired
        "expiring" -> R.string.mobile_documents_expiring
        "valid" -> R.string.mobile_documents_valid
        else -> R.string.mobile_documents_no_expiry
    }
    val color = when (status) {
        "expired" -> FiveHrTheme.colors.failed
        "expiring" -> FiveHrTheme.colors.attention
        else -> FiveHrTheme.colors.done
    }
    FiveHrStatusDot(stringResource(label), color)
}

@Composable
private fun PersonPayrollTab(api: PeopleDocsApi, workplace: String, personId: String, refresh: Int,
    onSessionRejected: () -> Unit) {
    var attempt by remember(personId) { mutableIntStateOf(0) }
    var data by remember(personId, attempt, refresh) { mutableStateOf<PersonPayroll?>(null) }
    var loading by remember(personId, attempt, refresh) { mutableStateOf(true) }
    var error by remember(personId, attempt, refresh) { mutableIntStateOf(0) }
    LaunchedEffect(personId, attempt, refresh) {
        loading = true
        error = 0
        try {
            val response = api.personPayroll(personId)
            when (response.status) {
                200 -> data = PersonPayroll.parse(response.body, workplace)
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
    when {
        loading && data == null -> FiveHrStatePanel(StatePanelState.Loading, stringResource(R.string.mobile_connecting))
        error != 0 -> FiveHrStatePanel(
            if (error == R.string.mobile_access_denied) StatePanelState.NoAccess else StatePanelState.Error,
            stringResource(error), onRetry = if (error == R.string.mobile_access_denied) null else ({ attempt++ }))
        data == null || data!!.rows.isEmpty() ->
            FiveHrStatePanel(StatePanelState.Empty, stringResource(R.string.mobile_people_not_on_payroll))
        else -> {
            if (!data!!.canSeeMoney) FiveHrMessage(stringResource(R.string.mobile_people_money_redacted))
            FiveHrGroupedList(stringResource(R.string.mobile_people_payroll_company)) {
                data!!.rows.forEach { row ->
                    FiveHrGroupRow(row.company,
                        if (!data!!.canSeeMoney) null else listOfNotNull(
                            row.baseSalary?.let { stringResource(R.string.mobile_people_base_salary) + " " + money(it, fiveHrCurrencyLabel(row.currency)) },
                            row.latestNet?.let { stringResource(R.string.mobile_people_latest_net) + " " + money(it, fiveHrCurrencyLabel(row.currency)) },
                        ).joinToString(" · ").ifBlank { null })
                }
            }
        }
    }
}

@Composable
private fun PersonAttendanceTab(api: PeopleDocsApi, workplace: String, personId: String, refresh: Int,
    onSessionRejected: () -> Unit) {
    var month by remember(personId) { mutableStateOf(YearMonth.now().toString()) }
    var attempt by remember(personId) { mutableIntStateOf(0) }
    var data by remember(personId, month, attempt, refresh) { mutableStateOf<PersonAttendance?>(null) }
    var loading by remember(personId, month, attempt, refresh) { mutableStateOf(true) }
    var error by remember(personId, month, attempt, refresh) { mutableIntStateOf(0) }
    LaunchedEffect(personId, month, attempt, refresh) {
        loading = true
        error = 0
        data = null
        try {
            val response = api.personAttendance(personId, month)
            when (response.status) {
                200 -> data = PersonAttendance.parse(response.body, workplace, month)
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
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween) {
        val current = YearMonth.parse(month)
        TextButton(onClick = { month = current.minusMonths(1).toString() },
            modifier = Modifier.heightIn(min = 48.dp).testTag("mobile-person-attendance-prev")) {
            Text(stringResource(R.string.mobile_people_previous))
        }
        Text(attendanceMonthLabel(month), style = FiveHrTheme.textStyles.smallBold)
        TextButton(onClick = { month = current.plusMonths(1).toString() },
            modifier = Modifier.heightIn(min = 48.dp).testTag("mobile-person-attendance-next")) {
            Text(stringResource(R.string.mobile_people_next))
        }
    }
    when {
        loading && data == null -> FiveHrStatePanel(StatePanelState.Loading, stringResource(R.string.mobile_connecting))
        error != 0 -> FiveHrStatePanel(
            if (error == R.string.mobile_access_denied) StatePanelState.NoAccess else StatePanelState.Error,
            stringResource(error), onRetry = if (error == R.string.mobile_access_denied) null else ({ attempt++ }))
        data == null || data!!.days.isEmpty() ->
            FiveHrStatePanel(StatePanelState.Empty, stringResource(R.string.mobile_people_attendance_empty))
        else -> {
            FiveHrNumberTiles(listOf(
                stringResource(R.string.mobile_people_attendance_present) to data!!.present.toString(),
                stringResource(R.string.mobile_people_attendance_late) to data!!.late.toString(),
                stringResource(R.string.mobile_people_attendance_absent) to data!!.absent.toString()))
            FiveHrGroupedList {
                data!!.days.forEach { day ->
                    FiveHrGroupRow(personDayLabel(day.date), stringResource(personAttendanceStateLabel(day.state)),
                        end = { FiveHrStatusDot("", attendanceStateColor(day.state)) })
                }
            }
        }
    }
}

@Composable
private fun PersonLeaveTab(api: PeopleDocsApi, workplace: String, personId: String, refresh: Int,
    onSessionRejected: () -> Unit) {
    var attempt by remember(personId) { mutableIntStateOf(0) }
    var items by remember(personId, attempt, refresh) { mutableStateOf<List<PersonLeaveRow>?>(null) }
    var loading by remember(personId, attempt, refresh) { mutableStateOf(true) }
    var error by remember(personId, attempt, refresh) { mutableIntStateOf(0) }
    LaunchedEffect(personId, attempt, refresh) {
        loading = true
        error = 0
        try {
            val response = api.personLeave(personId)
            when (response.status) {
                200 -> items = PersonLeaveRow.parse(response.body, workplace)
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
    when {
        loading && items == null -> FiveHrStatePanel(StatePanelState.Loading, stringResource(R.string.mobile_connecting))
        error != 0 -> FiveHrStatePanel(
            if (error == R.string.mobile_access_denied) StatePanelState.NoAccess else StatePanelState.Error,
            stringResource(error), onRetry = if (error == R.string.mobile_access_denied) null else ({ attempt++ }))
        items.isNullOrEmpty() -> FiveHrStatePanel(StatePanelState.Empty, stringResource(R.string.mobile_people_leave_empty))
        else -> FiveHrGroupedList {
            items!!.forEach { row ->
                FiveHrGroupRow(row.type, personDayLabel(row.start) + " - " + personDayLabel(row.end),
                    metadata = fiveHrQuantityString(R.plurals.mobile_people_leave_days, row.days, row.days.toString()),
                    end = { FiveHrStatusDot(stringResource(leaveStateLabel(row.status)), leaveStateColor(row.status)) })
            }
        }
    }
}

@Composable
internal fun attendanceMonthLabel(month: String): String {
    val parsed = runCatching { YearMonth.parse(month) }.getOrNull() ?: return month
    val locale = fiveHrDateLocale()
    val formatter = java.time.format.DateTimeFormatter.ofPattern("MMMM yyyy", locale)
    return parsed.atDay(1).format(formatter)
}

@Composable
internal fun personDayLabel(date: LocalDate): String =
    formatPickerDate(date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(), fiveHrDateLocale(), true)

internal fun paymentMethodLabel(method: String): Int = when (method) {
    "bank" -> R.string.mobile_people_payment_bank
    "cash" -> R.string.mobile_people_payment_cash
    "wallet" -> R.string.mobile_people_payment_wallet
    "visa" -> R.string.mobile_people_payment_visa
    else -> R.string.review_not_set
}

internal fun personAttendanceStateLabel(state: String): Int = when (state) {
    "present" -> R.string.mobile_people_attendance_present
    "late" -> R.string.mobile_people_attendance_late
    "absent" -> R.string.mobile_people_attendance_absent
    "leave" -> R.string.mobile_people_attendance_leave
    "holiday" -> R.string.mobile_people_attendance_holiday
    "pending" -> R.string.mobile_people_attendance_pending
    "identity_review" -> R.string.mobile_people_attendance_identity_review
    "expected" -> R.string.mobile_people_attendance_expected
    "not_started" -> R.string.mobile_people_attendance_not_started
    "left" -> R.string.mobile_people_attendance_left
    "on_leave" -> R.string.mobile_people_attendance_on_leave
    "not_scheduled" -> R.string.mobile_people_attendance_not_scheduled
    "not_applicable" -> R.string.mobile_people_attendance_not_applicable
    "configuration_needed" -> R.string.mobile_people_attendance_configuration_needed
    "future" -> R.string.mobile_people_attendance_future
    else -> R.string.mobile_people_attendance_rest
}

@Composable
internal fun attendanceStateColor(state: String) = when (state) {
    "present" -> FiveHrTheme.colors.done
    "late" -> FiveHrTheme.colors.attention
    "absent" -> FiveHrTheme.colors.failed
    // A day the server has not settled yet, or whose face check is unresolved, is neither a normal
    // day nor an absence: it gets the waiting colour and the app's own brand colour.
    "pending" -> FiveHrTheme.colors.attention
    "identity_review" -> FiveHrTheme.colors.brand
    else -> FiveHrTheme.colors.textQuiet
}

internal fun leaveStateLabel(status: String): Int = when (status) {
    "approved" -> R.string.mobile_people_leave_approved
    "declined" -> R.string.mobile_people_leave_declined
    "cancelled" -> R.string.mobile_people_leave_cancelled
    else -> R.string.mobile_people_leave_pending
}

@Composable
internal fun leaveStateColor(status: String) = when (status) {
    "approved" -> FiveHrTheme.colors.done
    "declined" -> FiveHrTheme.colors.failed
    "cancelled" -> FiveHrTheme.colors.textQuiet
    else -> FiveHrTheme.colors.attention
}

/**
 * ONE DOCUMENT: what it is, and the file itself.
 *
 * The web streams the bytes from a guarded route; the phone asks the server for a short-lived URL and
 * hands that URL to whatever the phone uses for PDFs and images. The URL is never kept: it expires,
 * and a second tap asks again.
 */
@Composable
internal fun PersonDocumentSheet(
    document: PersonDocument,
    canArchive: Boolean,
    api: PeopleDocsApi,
    onDismiss: () -> Unit,
    onArchive: () -> Unit,
    onSessionRejected: () -> Unit,
) {
    val context = LocalContext.current
    var busy by remember(document.id) { mutableStateOf(false) }
    var failure by remember(document.id) { mutableIntStateOf(0) }
    var confirming by remember(document.id) { mutableStateOf(false) }
    var archiveKey by remember(document.id) { mutableStateOf<String?>(null) }
    // An ID document may need a reason before it opens. The server decides: it answers 428 and the
    // sheet asks, then re-sends the request with the reason in the body, never in the URL.
    var askingReason by remember(document.id) { mutableStateOf(false) }
    var reason by remember(document.id) { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    fun openDocument(withReason: String?) {
        if (busy) return
        busy = true
        failure = 0
        scope.launch {
            try {
                val response = if (withReason == null) api.documentFile(document.id)
                    else api.documentFileWithReason(document.id, withReason)
                when (response.status) {
                    200 -> {
                        val url = org.json.JSONObject(response.body).optString("url")
                        if (url.startsWith("https://")) {
                            askingReason = false
                            reason = ""
                            val intent = android.content.Intent(android.content.Intent.ACTION_VIEW,
                                android.net.Uri.parse(url))
                            intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                            try {
                                context.startActivity(intent)
                            } catch (_: android.content.ActivityNotFoundException) {
                                failure = R.string.mobile_documents_open_failed
                            }
                        } else {
                            failure = R.string.mobile_documents_open_failed
                        }
                    }
                    401 -> onSessionRejected()
                    404 -> failure = R.string.mobile_documents_open_missing
                    428 -> {
                        askingReason = true
                        if (withReason != null) failure = R.string.mobile_documents_reason_refused
                    }
                    400 -> failure = R.string.mobile_documents_reason_refused
                    403 -> failure = R.string.mobile_access_denied
                    else -> failure = R.string.mobile_documents_open_failed
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failure = R.string.mobile_documents_open_failed
            } finally {
                busy = false
            }
        }
    }
    FiveHrBottomSheet(document.name, onDismiss, canDismiss = { !busy }) {
        FiveHrGroupedList {
            FiveHrGroupRow(stringResource(R.string.mobile_documents_type), docTypeLabel(document.docType))
            FiveHrGroupRow(stringResource(R.string.doc_expiry),
                document.expiresAt?.let { personDayLabel(it) } ?: stringResource(R.string.review_not_set))
            FiveHrGroupRow(stringResource(R.string.mobile_documents_uploaded),
                document.createdAt?.let { personDayLabel(it) } ?: stringResource(R.string.review_not_set))
            FiveHrGroupRow(stringResource(R.string.mobile_documents_status),
                end = { DocumentStatusDot(document.status) })
        }
        if (failure != 0) {
            FiveHrMessage(stringResource(failure), tone = MessageTone.Attention)
        }
        if (askingReason) {
            FiveCard {
                Text(stringResource(R.string.mobile_documents_reason_title),
                    style = FiveHrTheme.textStyles.itemTitle)
                Text(stringResource(R.string.mobile_documents_reason_help),
                    style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
                FiveHrTextareaField(stringResource(R.string.mobile_documents_reason_label), reason,
                    { entered -> reason = entered.take(DOCUMENT_REASON_MAX) })
                FivePrimaryButton(stringResource(R.string.mobile_documents_reason_open),
                    { openDocument(reason.trim()) },
                    modifier = Modifier.fillMaxWidth().testTag("mobile-document-open-with-reason"),
                    enabled = !busy && reason.trim().length >= DOCUMENT_REASON_MIN,
                    disabledReason = if (reason.trim().length < DOCUMENT_REASON_MIN)
                        stringResource(R.string.mobile_documents_reason_short)
                    else if (busy) stringResource(R.string.mobile_documents_opening) else null,
                    status = if (busy) ButtonFeedbackStatus.Busy else ButtonFeedbackStatus.Idle)
                FiveSecondaryButton(stringResource(R.string.mobile_leave_cancel),
                    { askingReason = false; reason = ""; failure = 0 })
            }
        } else {
            FivePrimaryButton(stringResource(if (busy) R.string.mobile_documents_opening else R.string.mobile_documents_open),
                { openDocument(null) },
                modifier = Modifier.fillMaxWidth().testTag("mobile-document-open"),
                enabled = !busy,
                disabledReason = if (busy) stringResource(R.string.mobile_documents_opening) else null,
                status = if (busy) ButtonFeedbackStatus.Busy else ButtonFeedbackStatus.Idle)
        }
        if (canArchive) {
            if (!confirming) {
                FiveSecondaryButton(stringResource(R.string.mobile_documents_archive),
                    { confirming = true }, modifier = Modifier.fillMaxWidth(),
                    enabled = !busy, disabledReason = if (busy) stringResource(R.string.mobile_documents_opening) else null)
            } else {
                FiveHrInlineConfirm(stringResource(R.string.mobile_documents_archive_question),
                    stringResource(R.string.mobile_documents_archive),
                    stringResource(R.string.mobile_leave_cancel),
                    onKeep = { confirming = false },
                    onConfirm = {
                        if (!busy) {
                            busy = true
                            failure = 0
                            val key = archiveKey ?: java.util.UUID.randomUUID().toString().also { archiveKey = it }
                            scope.launch {
                                try {
                                    val response = api.archiveDocument(document.id, key)
                                    when (response.status) {
                                        200 -> { archiveKey = null; onArchive() }
                                        401 -> onSessionRejected()
                                        403 -> failure = R.string.mobile_documents_archive_denied
                                        else -> failure = R.string.mobile_documents_archive_failed
                                    }
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (_: Exception) {
                                    failure = R.string.mobile_documents_archive_failed
                                } finally {
                                    busy = false
                                }
                            }
                        }
                    },
                    enabled = !busy,
                    disabledReason = if (busy) stringResource(R.string.mobile_documents_opening) else null)
            }
            Text(stringResource(R.string.mobile_documents_archive_hint), style = FiveHrTheme.textStyles.small,
                color = FiveHrTheme.colors.textQuiet)
        }
        FiveSecondaryButton(stringResource(R.string.mobile_leave_cancel), onDismiss, enabled = !busy,
            disabledReason = if (busy) stringResource(R.string.mobile_documents_opening) else null)
    }
}

/** The existing Documents screen lists `MobileDocument`; this opens the same sheet from one. */
@Composable
internal fun MobileDocumentSheet(
    document: MobileDocument,
    canArchive: Boolean,
    api: PeopleDocsApi,
    onDismiss: () -> Unit,
    onArchive: () -> Unit,
    onSessionRejected: () -> Unit,
) = PersonDocumentSheet(
    PersonDocument(document.id, document.name, document.docType, document.expiresAt, document.status,
        document.daysUntil, null),
    canArchive, api, onDismiss, onArchive, onSessionRejected)


/** A stored day, in the phone's own date language, or nothing when the record has none. */
@Composable
private fun dateLine(value: LocalDate?): String? = value?.let { personDayLabel(it) }
