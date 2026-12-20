package space.thefive.hr.mobile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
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
 * EDITING A PERSON, the way the web's record form does it.
 *
 * The same fields, in the same order, with the same rules: a name is required, an email has to look
 * like one, a phone may be an Egyptian mobile or any ordinary number, an Egyptian national ID is 14
 * digits, and a department, a branch, a manager, a bank account and the employment dates are all
 * optional. The manager is picked from the directory rather than typed, so the id that travels is
 * one the server already knows.
 *
 * Back, Cancel and the system gesture all ask before they throw work away, and a save that fails
 * leaves every field exactly as the person left it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MobilePersonEdit(
    api: PeopleDocsApi,
    workplace: String,
    person: PersonRecord,
    onCancel: () -> Unit,
    onSaved: () -> Unit,
    onSessionRejected: () -> Unit,
) {
    val today = remember { LocalDate.now() }
    var name by remember(person.id) { mutableStateOf(person.name) }
    var position by remember(person.id) { mutableStateOf(person.position ?: "") }
    var department by remember(person.id) { mutableStateOf(person.department ?: "") }
    var branch by remember(person.id) { mutableStateOf(person.branch ?: "") }
    var managerId by remember(person.id) { mutableStateOf(person.managerId) }
    var managerName by remember(person.id) { mutableStateOf(person.managerName) }
    var email by remember(person.id) { mutableStateOf(person.email ?: "") }
    var phone by remember(person.id) { mutableStateOf(person.phone ?: "") }
    var nationalId by remember(person.id) { mutableStateOf(person.nationalId ?: "") }
    var code by remember(person.id) { mutableStateOf(person.code ?: "") }
    var startDate by remember(person.id) { mutableStateOf(person.startDate) }
    var birthDate by remember(person.id) { mutableStateOf<LocalDate?>(null) }
    var method by remember(person.id) { mutableStateOf(person.paymentMethod ?: "") }
    var account by remember(person.id) { mutableStateOf(person.account ?: "") }
    var dateTarget by remember(person.id) { mutableStateOf<String?>(null) }
    var pickerManager by remember(person.id) { mutableStateOf(false) }
    var pickerMethod by remember(person.id) { mutableStateOf(false) }
    var showErrors by remember(person.id) { mutableStateOf(false) }
    var saving by remember(person.id) { mutableStateOf(false) }
    var failure by remember(person.id) { mutableIntStateOf(0) }
    var conflict by remember(person.id) { mutableStateOf(false) }
    var discard by remember(person.id) { mutableStateOf(false) }
    var saveKey by remember(person.id) { mutableStateOf<String?>(null) }
    // The workspace's own department and branch lists, the ones the web offers, so a typo cannot
    // invent a third "Sales". Free text stays as the escape hatch.
    var fieldOptions by remember(person.id) { mutableStateOf<PersonFieldOptions?>(null) }
    var pickerField by remember(person.id) { mutableStateOf<String?>(null) }
    val toast = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val original = remember(person.id) { PersonEdit.of(person) }
    LaunchedEffect(person.id) {
        fieldOptions = runCatching {
            val response = api.fieldOptions()
            if (response.status == 200) PersonFieldOptions.parse(response.body) else null
        }.getOrNull()
    }
    val draft = PersonEdit(name, position, department, branch, managerId, email, phone, nationalId, code,
        startDate, birthDate, method, account)
    val errors = draft.errors(today)
    val dirty = draft != original

    fun leave() {
        if (saving) return
        if (dirty) discard = true else onCancel()
    }

    BackHandler { leave() }
    FiveHrScreenScaffold(
        topBar = { FiveHrTopBar(stringResource(R.string.mobile_people_edit_title), { leave() }) },
        bottomBar = {}, toastHostState = toast) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (failure != 0) FiveHrMessage(stringResource(failure), tone = MessageTone.Attention)
            if (conflict) FiveHrMessage(stringResource(R.string.mobile_people_edit_conflict),
                tone = MessageTone.Attention)
            FiveCard {
                FiveField(stringResource(R.string.mobile_people_name), name, { name = it },
                    error = shown(showErrors, errors.name),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    modifier = Modifier.testTag("mobile-person-name"))
                FiveField(stringResource(R.string.mobile_people_position), position, { position = it },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next))
                FiveField(stringResource(R.string.people_department), department, { department = it },
                    hint = stringResource(R.string.mobile_people_edit_free_text),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next))
                if(fieldOptions?.departments?.isNotEmpty() == true)
                    FiveSecondaryButton(stringResource(R.string.mobile_people_edit_pick),
                        { pickerField = "department" }, modifier = Modifier.testTag("mobile-person-department-pick"))
                FiveField(stringResource(R.string.mobile_people_branch), branch, { branch = it },
                    hint = stringResource(R.string.mobile_people_edit_free_text),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next))
                if(fieldOptions?.branches?.isNotEmpty() == true)
                    FiveSecondaryButton(stringResource(R.string.mobile_people_edit_pick),
                        { pickerField = "branch" }, modifier = Modifier.testTag("mobile-person-branch-pick"))
                Text(stringResource(R.string.mobile_people_manager), style = FiveHrTheme.textStyles.smallBold)
                FiveSecondaryButton(managerName ?: stringResource(R.string.mobile_people_edit_choose_manager),
                    { pickerManager = true })
                if (managerId != null) {
                    TextButton(onClick = { managerId = null; managerName = null },
                        modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.mobile_people_edit_clear_manager))
                    }
                }
                FiveField(stringResource(R.string.mobile_people_email), email, { email = it },
                    error = shown(showErrors, errors.email),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next))
                FiveField(stringResource(R.string.mobile_people_phone), phone, { phone = it },
                    error = shown(showErrors, errors.phone),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Next),
                    textDirection = androidx.compose.ui.text.style.TextDirection.Ltr)
                FiveField(stringResource(R.string.mobile_people_national_id), nationalId, { nationalId = it },
                    error = shown(showErrors, errors.nationalId),
                    hint = stringResource(R.string.mobile_people_edit_national_id_hint),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                    textDirection = androidx.compose.ui.text.style.TextDirection.Ltr)
                FiveField(stringResource(R.string.mobile_people_code), code, { code = it },
                    error = shown(showErrors, errors.code),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next))
            }
            FiveCard {
                Text(stringResource(R.string.mobile_people_employment), style = FiveHrTheme.textStyles.smallBold,
                    color = FiveHrTheme.colors.textQuiet)
                DateRow(stringResource(R.string.mobile_people_start_date), startDate,
                    error = shown(showErrors, errors.startDate), tag = "mobile-person-start-date") {
                    dateTarget = "start"
                }
                DateRow(stringResource(R.string.mobile_people_birth_date), birthDate,
                    error = shown(showErrors, errors.birthDate), tag = "mobile-person-birth-date") {
                    dateTarget = "birth"
                }
            }
            FiveCard {
                Text(stringResource(R.string.mobile_people_payment), style = FiveHrTheme.textStyles.smallBold,
                    color = FiveHrTheme.colors.textQuiet)
                Text(stringResource(R.string.mobile_people_payment_method), style = FiveHrTheme.textStyles.smallBold)
                FiveSecondaryButton(
                    if (method.isBlank()) stringResource(R.string.mobile_people_edit_choose_method)
                    else stringResource(paymentMethodLabel(method)),
                    { pickerMethod = true }, modifier = Modifier.testTag("mobile-person-payment-method"))
                if (method.isNotBlank()) {
                    TextButton(onClick = { method = ""; account = "" }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.mobile_people_edit_clear_method))
                    }
                }
                FiveField(stringResource(R.string.mobile_people_account), account, { account = it },
                    error = shown(showErrors, errors.account),
                    hint = stringResource(R.string.mobile_people_edit_account_hint),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done))
                if (errors.paymentMethod != 0) Text(stringResource(errors.paymentMethod),
                    color = FiveHrTheme.colors.failed, style = FiveHrTheme.textStyles.small)
            }
            if (showErrors && !errors.isEmpty) {
                Text(stringResource(R.string.mobile_people_edit_fix_errors), style = FiveHrTheme.textStyles.small,
                    color = FiveHrTheme.colors.failed)
            }
            FivePrimaryButton(stringResource(if (saving) R.string.mobile_people_edit_saving else R.string.mobile_people_edit_save),
                {
                    showErrors = true
                    if (!errors.isEmpty || saving) return@FivePrimaryButton
                    saving = true
                    failure = 0
                    conflict = false
                    val key = saveKey ?: java.util.UUID.randomUUID().toString().also { saveKey = it }
                    scope.launch {
                        try {
                            val response = api.updatePerson(person.id, draft.changes(original))
                            when (response.status) {
                                200 -> { saveKey = null; onSaved() }
                                400 -> failure = R.string.mobile_people_edit_refused
                                401 -> onSessionRejected()
                                403 -> failure = R.string.mobile_access_denied
                                409 -> { saveKey = null; conflict = true }
                                429 -> failure = R.string.mobile_rate_limited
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
                modifier = Modifier.fillMaxWidth().testTag("mobile-person-save"),
                enabled = !saving,
                disabledReason = if (saving) stringResource(R.string.mobile_people_edit_saving) else null,
                status = if (saving) ButtonFeedbackStatus.Busy else ButtonFeedbackStatus.Idle)
            FiveSecondaryButton(stringResource(R.string.mobile_leave_cancel), { leave() }, enabled = !saving,
                disabledReason = if (saving) stringResource(R.string.mobile_people_edit_saving) else null)
            if (!dirty) Text(stringResource(R.string.mobile_people_edit_unchanged),
                style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
        }
    }
    if (dateTarget != null) {
        val initial = (if (dateTarget == "start") startDate else birthDate)
            ?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli() ?: System.currentTimeMillis()
        val state = rememberDatePickerState(initialSelectedDateMillis = initial,
            initialDisplayedMonthMillis = initial)
        DatePickerDialog(onDismissRequest = { dateTarget = null },
            confirmButton = {
                TextButton(onClick = {
                    val picked = state.selectedDateMillis?.let {
                        java.time.Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                    }
                    if (dateTarget == "start") startDate = picked else birthDate = picked
                    dateTarget = null
                }, enabled = state.selectedDateMillis != null,
                    modifier = Modifier.testTag("mobile-person-date-confirm")) {
                    Text(stringResource(R.string.a11y_use_date))
                }
            },
            dismissButton = {
                TextButton(onClick = { dateTarget = null }) { Text(stringResource(R.string.mobile_leave_cancel)) }
            }) {
            FiveHrModalContent { DatePicker(state = state) }
        }
    }
    if (pickerMethod) {
        FiveHrBottomSheet(stringResource(R.string.mobile_people_payment_method), { pickerMethod = false }) {
            personPaymentMethods.forEach { option ->
                FiveHrGroupRow(stringResource(paymentMethodLabel(option)),
                    onClick = { method = option; pickerMethod = false },
                    end = if (option == method) ({ FiveGlyph("check", tint = FiveHrTheme.colors.brand) }) else null)
            }
        }
    }
    val picking = pickerField
    if (picking != null) {
        val values = if (picking == "department") fieldOptions?.departments ?: emptyList()
            else fieldOptions?.branches ?: emptyList()
        FiveHrBottomSheet(stringResource(if (picking == "department") R.string.people_department
            else R.string.mobile_people_branch), { pickerField = null }) {
            FiveHrGroupedList {
                values.forEach { value ->
                    FiveHrGroupRow(value, onClick = {
                        if (picking == "department") department = value else branch = value
                        pickerField = null
                    }, end = if ((if (picking == "department") department else branch) == value)
                        ({ FiveGlyph("check", tint = FiveHrTheme.colors.brand) }) else null)
                }
            }
        }
    }
    if (pickerManager) {
        ManagerPicker(api, workplace, person.id, onDismiss = { pickerManager = false },
            onPicked = { id, chosen -> managerId = id; managerName = chosen; pickerManager = false })
    }
    if (discard) {
        FiveHrDangerConfirm(title = stringResource(R.string.mobile_people_edit_discard),
            question = stringResource(R.string.mobile_people_edit_discard_question),
            confirmLabel = stringResource(R.string.mobile_people_edit_discard_action),
            keepLabel = stringResource(R.string.leave_keep_editing),
            onKeep = { discard = false },
            onConfirm = { discard = false; onCancel() })
    }
}

@Composable
private fun shown(show: Boolean, error: Int): String? =
    if (show && error != 0) stringResource(error) else null

@Composable
private fun DateRow(label: String, value: LocalDate?, error: String?, tag: String, onClick: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = FiveHrTheme.textStyles.smallBold)
        FiveHrGroupedList {
            FiveHrGroupRow(value?.let { personDayLabel(it) } ?: stringResource(R.string.mobile_people_edit_choose_date),
                onClick = onClick, start = { FiveGlyph("calendar") },
                modifier = Modifier.testTag(tag))
        }
        if (error != null) Text(error, style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.failed)
    }
}

/** The manager is chosen from the directory the server already returned, never typed. */
@Composable
private fun ManagerPicker(
    api: PeopleDocsApi, workplace: String, selfId: String, onDismiss: () -> Unit,
    onPicked: (String?, String?) -> Unit,
) {
    var page by remember { mutableIntStateOf(1) }
    var attempt by remember { mutableIntStateOf(0) }
    var rows by remember { mutableStateOf<List<MobilePerson>?>(null) }
    var hasMore by remember { mutableStateOf(false) }
    var error by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    LaunchedEffect(page, attempt) {
        loading = true
        error = 0
        try {
            val response = api.people(page)
            if (response.status == 200) {
                val parsed = MobilePeoplePage.parse(response.body, workplace, page)
                rows = parsed.items.filter { it.id != selfId }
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
    FiveHrBottomSheet(stringResource(R.string.mobile_people_edit_choose_manager), onDismiss) {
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
        if (hasMore) FiveSecondaryButton(stringResource(R.string.mobile_people_next), { page++ }, enabled = !loading,
            disabledReason = if (loading) stringResource(R.string.mobile_connecting) else null)
        FiveSecondaryButton(stringResource(R.string.mobile_leave_cancel), onDismiss)
    }
}
