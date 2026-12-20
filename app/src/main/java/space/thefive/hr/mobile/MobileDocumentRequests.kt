package space.thefive.hr.mobile

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import space.thefive.hr.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrTheme

/**
 * DOCUMENT REQUESTS.
 *
 * The web lets HR ask one person for one document and lets that person answer with a file. The phone
 * shows the same two sides of the same list: HR sees what it asked for and who has not answered yet,
 * the person sees what was asked of them and answers with the phone's own file picker. The list is
 * filtered to what is still open, because that is the only part anybody has to act on.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MobileDocumentRequests(
    api: PeopleDocsApi,
    workplace: String,
    userId: String,
    onBack: () -> Unit,
    onSessionRejected: () -> Unit,
) {
    var attempt by remember(workplace) { mutableIntStateOf(0) }
    var data by remember(workplace, attempt) { mutableStateOf<DocumentRequests?>(null) }
    var loading by remember(workplace, attempt) { mutableStateOf(true) }
    var error by remember(workplace, attempt) { mutableIntStateOf(0) }
    var filter by remember(workplace) { mutableIntStateOf(0) }
    var composing by remember(workplace) { mutableStateOf(false) }
    var answering by remember(workplace) { mutableStateOf<DocumentRequest?>(null) }
    var answeringBusy by remember(workplace) { mutableStateOf(false) }
    var answeringFailure by remember(workplace) { mutableIntStateOf(0) }
    var answerKey by remember(workplace) { mutableStateOf<String?>(null) }
    var pickRequest by remember(workplace) { mutableStateOf<DocumentRequest?>(null) }
    val toast = remember { SnackbarHostState() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(workplace, userId, attempt) {
        loading = true
        error = 0
        try {
            val response = api.documentRequests()
            when (response.status) {
                200 -> data = DocumentRequests.parse(response.body, workplace)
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

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val target = pickRequest
        if (uri == null || target == null) return@rememberLauncherForActivityResult
        answering = target
        answeringBusy = true
        answeringFailure = 0
        scope.launch {
            try {
                val bytes: ByteArray? = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                }
                val name = uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: "document"
                val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
                val file = DocumentFile(name, mime, bytes ?: ByteArray(0))
                if (!file.isSendable()) {
                    answeringFailure = R.string.mobile_documents_upload_failed
                    return@launch
                }
                val key = answerKey ?: java.util.UUID.randomUUID().toString().also { answerKey = it }
                val response = api.answerDocumentRequest(target.id, file, key)
                when (response.status) {
                    200 -> {
                        answerKey = null
                        answering = null
                        pickRequest = null
                        attempt++
                    }
                    401 -> onSessionRejected()
                    403 -> answeringFailure = R.string.mobile_access_denied
                    400 -> answeringFailure = R.string.mobile_documents_upload_refused
                    else -> answeringFailure = R.string.mobile_documents_upload_failed
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                answeringFailure = R.string.mobile_documents_upload_failed
            } finally {
                answeringBusy = false
            }
        }
    }

    BackHandler(onBack = onBack)
    FiveHrScreenScaffold(
        topBar = {
            FiveHrTopBar(stringResource(R.string.mobile_documents_requests_title), onBack, actions = {
                if (data?.canRequest == true) {
                    FiveHrTopBarAction(stringResource(R.string.mobile_documents_requests_new), { composing = true })
                }
            })
        },
        bottomBar = {}, toastHostState = toast) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            when {
                loading && data == null -> FiveHrStatePanel(StatePanelState.Loading, stringResource(R.string.mobile_connecting))
                error != 0 -> FiveHrStatePanel(
                    if (error == R.string.mobile_access_denied) StatePanelState.NoAccess else StatePanelState.Error,
                    stringResource(error), onRetry = if (error == R.string.mobile_access_denied) null else ({ attempt++ }))
                data != null -> {
                    val all = data!!.items
                    FiveHrFilterStrip(listOf(
                        stringResource(R.string.mobile_documents_requests_open),
                        stringResource(R.string.mobile_documents_requests_answered),
                        stringResource(R.string.review_all)), filter) { filter = it }
                    val visible = when (filter) {
                        0 -> all.filter { it.status == "open" }
                        1 -> all.filter { it.status == "answered" }
                        else -> all
                    }
                    if (visible.isEmpty()) {
                        FiveHrStatePanel(StatePanelState.Empty, stringResource(
                            if (filter == 0) R.string.mobile_documents_requests_empty_open
                            else R.string.mobile_documents_requests_empty))
                    } else {
                        FiveHrGroupedList {
                            visible.forEach { request ->
                                FiveHrGroupRow(request.docTypeLabel(),
                                    subtitle = listOfNotNull(request.employeeName.takeIf { it.isNotBlank() },
                                        request.dueAt?.let { stringResource(R.string.mobile_documents_requests_due, personDayLabel(it)) }
                                    ).joinToString(" · "),
                                    metadata = request.note,
                                    onClick = { if (request.status == "open") { pickRequest = request } },
                                    start = { FiveGlyph("document") },
                                    end = { FiveHrStatusDot(stringResource(requestStateLabel(request.status)),
                                        requestStateColor(request.status)) },
                                    modifier = Modifier.testTag("mobile-request-" + request.id))
                            }
                        }
                    }
                    if (data!!.canRequest) {
                        FivePrimaryButton(stringResource(R.string.mobile_documents_requests_new), { composing = true },
                            modifier = Modifier.fillMaxWidth().testTag("mobile-requests-new"))
                    }
                    FiveSecondaryButton(stringResource(R.string.mobile_refresh_access), { attempt++ })
                }
            }
        }
    }
    if (composing) {
        NewDocumentRequestSheet(api, workplace, onDismiss = { composing = false },
            onCreated = { composing = false; attempt++ }, onSessionRejected = onSessionRejected)
    }
    answering?.let { request ->
        FiveHrBottomSheet(request.docTypeLabel(), onDismiss = { if (!answeringBusy) { answering = null; pickRequest = null } },
            canDismiss = { !answeringBusy }) {
            if (request.note != null) Text(request.note!!, style = FiveHrTheme.textStyles.body)
            request.dueAt?.let {
                Text(stringResource(R.string.mobile_documents_requests_due, personDayLabel(it)),
                    style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
            }
            if (answeringFailure != 0) FiveHrMessage(stringResource(answeringFailure), tone = MessageTone.Attention)
            FivePrimaryButton(
                stringResource(if (answeringBusy) R.string.mobile_documents_uploading else R.string.mobile_documents_requests_answer),
                { picker.launch(arrayOf("application/pdf", "image/*")) },
                modifier = Modifier.fillMaxWidth().testTag("mobile-request-answer"),
                enabled = !answeringBusy,
                disabledReason = if (answeringBusy) stringResource(R.string.mobile_documents_uploading) else null,
                status = if (answeringBusy) ButtonFeedbackStatus.Busy else ButtonFeedbackStatus.Idle)
            FiveSecondaryButton(stringResource(R.string.mobile_leave_cancel),
                { if (!answeringBusy) { answering = null; pickRequest = null } },
                enabled = !answeringBusy,
                disabledReason = if (answeringBusy) stringResource(R.string.mobile_documents_uploading) else null)
        }
    }
}

@Composable
private fun DocumentRequest.docTypeLabel(): String = docTypeLabel(docType)

internal fun requestStateLabel(status: String): Int = when (status) {
    "answered" -> R.string.mobile_documents_requests_answered
    "cancelled" -> R.string.mobile_documents_requests_cancelled
    else -> R.string.mobile_documents_requests_open
}

@Composable
internal fun requestStateColor(status: String) = when (status) {
    "answered" -> FiveHrTheme.colors.done
    "cancelled" -> FiveHrTheme.colors.textQuiet
    else -> FiveHrTheme.colors.attention
}

/** HR's half: who, what, by when, and why. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NewDocumentRequestSheet(
    api: PeopleDocsApi,
    workplace: String,
    onDismiss: () -> Unit,
    onCreated: () -> Unit,
    onSessionRejected: () -> Unit,
) {
    val today = remember { LocalDate.now() }
    var employeeId by remember { mutableStateOf<String?>(null) }
    var employeeName by remember { mutableStateOf<String?>(null) }
    var docType by remember { mutableStateOf("national_id") }
    var note by remember { mutableStateOf("") }
    var dueAt by remember { mutableStateOf<LocalDate?>(null) }
    var pickPerson by remember { mutableStateOf(false) }
    var pickType by remember { mutableStateOf(false) }
    var pickDue by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var failure by remember { mutableIntStateOf(0) }
    var showErrors by remember { mutableStateOf(false) }
    var requestKey by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val draft = DocumentRequestDraft(employeeId ?: "", docType, note, dueAt)
    val problem = draft.error(today)

    FiveHrBottomSheet(stringResource(R.string.mobile_documents_requests_new), onDismiss, canDismiss = { !saving }) {
        if (failure != 0) FiveHrMessage(stringResource(failure), tone = MessageTone.Attention)
        Text(stringResource(R.string.people_title), style = FiveHrTheme.textStyles.smallBold)
        FiveSecondaryButton(employeeName ?: stringResource(R.string.mobile_documents_requests_choose_person),
            { pickPerson = true }, modifier = Modifier.testTag("mobile-request-person"))
        Text(stringResource(R.string.mobile_documents_type), style = FiveHrTheme.textStyles.smallBold)
        FiveSecondaryButton(docTypeLabel(docType), { pickType = true },
            modifier = Modifier.testTag("mobile-request-type"))
        FiveHrGroupedList {
            FiveHrGroupRow(dueAt?.let { personDayLabel(it) } ?: stringResource(R.string.mobile_documents_requests_no_due),
                onClick = { pickDue = true }, start = { FiveGlyph("calendar") },
                modifier = Modifier.testTag("mobile-request-due"))
        }
        FiveHrTextareaField(stringResource(R.string.mobile_documents_requests_note), note, { note = it })
        if (showErrors && problem != 0) {
            Text(stringResource(problem), style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.failed)
        }
        FivePrimaryButton(stringResource(R.string.mobile_documents_requests_send),
            {
                showErrors = true
                if (problem != 0 || saving) return@FivePrimaryButton
                saving = true
                failure = 0
                val key = requestKey ?: java.util.UUID.randomUUID().toString().also { requestKey = it }
                scope.launch {
                    try {
                        val response = api.requestDocument(draft.toJson(), key)
                        when (response.status) {
                            200 -> { requestKey = null; onCreated() }
                            400 -> failure = R.string.mobile_documents_requests_refused
                            401 -> onSessionRejected()
                            403 -> failure = R.string.mobile_access_denied
                            409 -> { requestKey = null; failure = R.string.mobile_documents_requests_duplicate }
                            else -> failure = R.string.mobile_unavailable
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        failure = R.string.mobile_unavailable
                    } finally {
                        saving = false
                    }
                }
            },
            modifier = Modifier.fillMaxWidth().testTag("mobile-request-send"),
            enabled = !saving,
            disabledReason = if (saving) stringResource(R.string.mobile_documents_requests_sending) else null,
            status = if (saving) ButtonFeedbackStatus.Busy else ButtonFeedbackStatus.Idle)
        FiveSecondaryButton(stringResource(R.string.mobile_leave_cancel), onDismiss, enabled = !saving,
            disabledReason = if (saving) stringResource(R.string.mobile_documents_requests_sending) else null)
    }
    if (pickPerson) {
        RequestPersonPicker(api, workplace, onDismiss = { pickPerson = false }) { id, name ->
            employeeId = id
            employeeName = name
            pickPerson = false
        }
    }
    if (pickType) {
        FiveHrBottomSheet(stringResource(R.string.mobile_documents_type), { pickType = false }) {
            personDocumentTypes.forEach { option ->
                FiveHrGroupRow(docTypeLabel(option), onClick = { docType = option; pickType = false },
                    end = if (option == docType) ({ FiveGlyph("check", tint = FiveHrTheme.colors.brand) }) else null)
            }
        }
    }
    if (pickDue) {
        val initial = (dueAt ?: today).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val state = rememberDatePickerState(initialSelectedDateMillis = initial,
            initialDisplayedMonthMillis = initial)
        DatePickerDialog(onDismissRequest = { pickDue = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let {
                        dueAt = java.time.Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                    }
                    pickDue = false
                }, enabled = state.selectedDateMillis != null) { Text(stringResource(R.string.a11y_use_date)) }
            },
            dismissButton = {
                TextButton(onClick = { pickDue = false }) { Text(stringResource(R.string.mobile_leave_cancel)) }
            }) { FiveHrModalContent { DatePicker(state = state) } }
    }
}

@Composable
private fun RequestPersonPicker(
    api: PeopleDocsApi, workplace: String, onDismiss: () -> Unit, onPicked: (String, String) -> Unit,
) {
    var page by remember { mutableIntStateOf(1) }
    var attempt by remember { mutableIntStateOf(0) }
    var rows by remember { mutableStateOf<List<MobilePerson>?>(null) }
    var hasMore by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableIntStateOf(0) }
    LaunchedEffect(page, attempt) {
        loading = true
        error = 0
        try {
            val response = api.people(page)
            if (response.status == 200) {
                val parsed = MobilePeoplePage.parse(response.body, workplace, page)
                rows = parsed.items
                hasMore = parsed.hasMore
            } else error = R.string.mobile_unavailable
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            error = R.string.mobile_unavailable
        } finally {
            loading = false
        }
    }
    FiveHrBottomSheet(stringResource(R.string.mobile_documents_requests_choose_person), onDismiss) {
        when {
            loading -> FiveHrStatePanel(StatePanelState.Loading, stringResource(R.string.mobile_connecting))
            error != 0 -> FiveHrStatePanel(StatePanelState.Error, stringResource(error), onRetry = { attempt++ })
            rows.isNullOrEmpty() -> FiveHrStatePanel(StatePanelState.Empty, stringResource(R.string.people_empty))
            else -> FiveHrGroupedList {
                rows!!.forEach { person ->
                    FiveHrGroupRow(person.name, person.position ?: person.department,
                        onClick = { onPicked(person.id, person.name) }, start = { FiveHrAvatar(person.name) })
                }
            }
        }
        if (hasMore) FiveSecondaryButton(stringResource(R.string.mobile_people_next), { page++ })
        FiveSecondaryButton(stringResource(R.string.mobile_leave_cancel), onDismiss)
    }
}
