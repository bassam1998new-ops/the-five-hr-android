package space.thefive.hr.mobile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.time.LocalDate
import java.time.ZoneOffset
import space.thefive.hr.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrTheme

/**
 * The company's own pages: settings, billing, hiring, Dina's limits, reports, the audit trail,
 * developer keys, money in and out, tasks, the calendar, projects, equipment, release notes,
 * support and the search across all of it.
 *
 * One surface draws them all, because on the web they are the same shape - a title, what the page
 * is, filters, and rows - and because the phone must show whatever the server says the person may
 * see rather than a second opinion about it.
 *
 * There is no import here on purpose. The web's import is a preview that writes a batch, a commit
 * that decides create or update from its own reading of the file, and an undo fenced on each row.
 * A phone screen that posts raw CSV would skip that whole gate, so the screen is not offered
 * rather than the gate being dropped.
 */
@Composable
internal fun Lane6AdminHub(api: Lane6Api, onBack: () -> Unit, onOpen: (Lane6AdminAreaKey) -> Unit) {
    BackHandler { onBack() }
    Lane6Page(stringResource(R.string.lane6_admin_title), onBack) {
        FiveHrMessage(stringResource(R.string.lane6_admin_note))
        val groups = listOf(
            stringResource(R.string.lane6_admin_group_company) to listOf(
                Lane6AdminAreaKey.Company, Lane6AdminAreaKey.Billing, Lane6AdminAreaKey.Hiring,
                Lane6AdminAreaKey.DinaLimits),
            stringResource(R.string.lane6_admin_group_work) to listOf(
                Lane6AdminAreaKey.Tasks, Lane6AdminAreaKey.Calendar, Lane6AdminAreaKey.Projects,
                Lane6AdminAreaKey.Assets, Lane6AdminAreaKey.Finance),
            stringResource(R.string.lane6_admin_group_records) to listOf(
                Lane6AdminAreaKey.Reports, Lane6AdminAreaKey.Audit, Lane6AdminAreaKey.Developer),
            stringResource(R.string.lane6_admin_group_help) to listOf(
                Lane6AdminAreaKey.Updates, Lane6AdminAreaKey.Support, Lane6AdminAreaKey.Search),
        )
        groups.forEach { (title, areas) ->
            Lane6Section(title) {
                areas.forEach { area ->
                    Lane6NavRow(stringResource(area.label), stringResource(area.detail), area.glyph,
                        onClick = { onOpen(area) },
                        end = null)
                }
            }
        }
        Lane6Caption(stringResource(R.string.lane6_admin_hint))
    }
}

/**
 * The field labels the phone translates itself, keyed by the slug the server sends beside a
 * label. A slug that is not here falls back to the label the server sent - English rather than a
 * raw key - so an area can ship before its slugs are covered, and covering one is a line each.
 *
 * The keys are the web's own org column names, sent by lane 7, so they are stable. Only areas
 * whose row title is a label carry them: audit, reports and tasks send none and draw as sent.
 */
private val LANE6_ADMIN_FIELD_LABELS: Map<String, Int> = mapOf(
    // Company - lane 7 sends the org column names themselves.
    "name" to R.string.lane6_field_name,
    "legal_name" to R.string.lane6_field_legal_name,
    "legal_name_ar" to R.string.lane6_field_legal_name_ar,
    "reg_no" to R.string.lane6_field_reg_no,
    "tax_id" to R.string.lane6_field_tax_id,
    "address" to R.string.lane6_field_address,
    "address_en" to R.string.lane6_field_address_en,
    "address_ar" to R.string.lane6_field_address_ar,
    "phone" to R.string.lane6_field_phone,
    "email" to R.string.lane6_field_email,
    "currency" to R.string.lane6_field_currency,
    "country" to R.string.lane6_field_country,
    "financial_year_start" to R.string.lane6_field_financial_year_start,
    // Billing.
    "plan" to R.string.lane6_field_plan,
    "amount" to R.string.lane6_field_amount,
    "billing_interval" to R.string.lane6_field_billing_interval,
    "usage" to R.string.lane6_field_usage,
    // Dina limits - the plan's own limits, one row each.
    "max_employees" to R.string.lane6_field_max_employees,
    "max_active_roles" to R.string.lane6_field_max_active_roles,
    "max_payroll_employees" to R.string.lane6_field_max_payroll_employees,
    "max_face_locations" to R.string.lane6_field_max_face_locations,
    "max_api_keys" to R.string.lane6_field_max_api_keys,
    "max_webhook_endpoints" to R.string.lane6_field_max_webhook_endpoints,
    // Finance - labels only; the amounts arrive already formatted in the reader's language.
    "net_pay" to R.string.lane6_field_net_pay,
    "employer_cost" to R.string.lane6_field_employer_cost,
    "payslips" to R.string.lane6_field_payslips,
)

/** The row's own line, in the app's language when the server sent a slug the app knows. */
@Composable
private fun lane6AdminRowTitle(row: Lane6AdminRow): String {
    val known = row.fieldKey?.let { LANE6_ADMIN_FIELD_LABELS[it] }
    return if (known != null) stringResource(known) else row.title
}

/** The values the web's support action accepts, in the order the phone offers them. */
private val LANE6_SUPPORT_KINDS = listOf("bug", "improvement", "question")
private val LANE6_SUPPORT_SEVERITIES = listOf("low", "normal", "high")
private val LANE6_SUPPORT_CATEGORIES = listOf("billing", "access", "product", "other")

/** One area. The same page for all of them, filled by the server. */
@Composable
internal fun Lane6AdminAreaScreen(api: Lane6Api, area: Lane6AdminAreaKey, onBack: () -> Unit,
    onSessionRejected: () -> Unit) {
    var filter by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var applied by remember { mutableStateOf("") }
    var reload by remember { mutableIntStateOf(0) }
    var sending by remember { mutableStateOf(false) }
    var actionError by remember { mutableIntStateOf(0) }
    var actionDone by remember { mutableStateOf(false) }
    // The web's own sentence for a refused write, shown instead of a second wording.
    var refused by remember { mutableStateOf<String?>(null) }
    var page by remember { mutableStateOf<Lane6AdminArea?>(null) }
    var actionTarget by remember { mutableStateOf<Lane6AdminRow?>(null) }
    var draft by remember { mutableStateOf<Lane6AdminDraft?>(null) }
    var compose by remember { mutableStateOf(false) }
    var subject by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf<Int?>(null) }
    var severity by remember { mutableStateOf<Int?>(null) }
    var category by remember { mutableStateOf<Int?>(null) }
    val scope = rememberCoroutineScope()

    BackHandler { onBack() }
    val path = "/api/mobile/v1/admin/" + area.key +
        (filter?.let { "?filter=" + Lane6Api.query(it) } ?: "") +
        (if (applied.isBlank()) "" else (if (filter == null) "?" else "&") + "q=" + Lane6Api.query(applied))

    // One write, sent where the web's own action would run it: the op, the row it is about, and the
    // values the person typed. A refusal carries the web's sentence, so the phone repeats it.
    fun send(write: Lane6AdminWrite, rowId: String?, rowVersion: String?, values: Map<String, String>) {
        if (sending) return
        sending = true
        actionError = 0
        refused = null
        scope.launch {
            try {
                val body = JSONObject().put("op", write.id)
                if (rowId != null) body.put("rowId", rowId)
                // The web's fence for a versioned write (a project's archive): the exact version the
                // row was read at, sent back untouched.
                if (rowVersion != null) body.put("rowVersion", rowVersion)
                if (values.isNotEmpty()) body.put("values", JSONObject(values as Map<*, *>))
                val response = api.write("/api/mobile/v1/admin/" + area.key + "/write", body.toString(),
                    java.util.UUID.randomUUID().toString())
                when (response.status) {
                    200, 201 -> {
                        draft = null
                        actionTarget = null
                        actionDone = true
                        reload++
                    }
                    401 -> onSessionRejected()
                    403 -> actionError = R.string.lane6_denied
                    else -> {
                        val word = runCatching { JSONObject(response.body).optString("message") }
                            .getOrNull()?.takeIf { it.isNotBlank() }
                        if (word != null) refused = word else actionError = lane6Error(response.status)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                actionError = R.string.lane6_unavailable
            } finally {
                sending = false
            }
        }
    }

    Lane6LazyRows(title = stringResource(area.label), onBack = onBack,
        loadKey = area.key + "|" + filter + "|" + applied, reload = reload,
        onSessionRejected = onSessionRejected,
        fetch = { api.read(path) },
        parse = { Lane6AdminArea.parse(it, api.workplace) },
        rows = { it.rows }, rowKey = { it.id },
        empty = R.string.lane6_admin_empty,
        emptyExplainedBy = { it.note != null },
        header = { loaded ->
            // The sheets below are drawn outside the list, so they read the page the list loaded.
            SideEffect { if (page !== loaded) page = loaded }
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (loaded.note != null) FiveHrMessage(loaded.note)
                if (actionError != 0) FiveHrMessage(stringResource(actionError), MessageTone.Attention)
                if (actionDone) FiveHrMessage(stringResource(R.string.lane6_admin_done))
                if (loaded.searchable) {
                    Row(Modifier.fillMaxWidth(),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FiveField(stringResource(R.string.lane6_admin_search_field), query,
                            { query = it.take(80) }, modifier = Modifier.weight(1f),
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                                imeAction = androidx.compose.ui.text.input.ImeAction.Search))
                        FiveSecondaryButton(stringResource(R.string.lane6_admin_search_go), {
                            applied = query.trim()
                        }, modifier = Modifier.width(96.dp), enabled = !sending)
                    }
                }
                if (loaded.filters.isNotEmpty()) {
                    val labels = listOf(stringResource(R.string.lane6_admin_filter_all)) +
                        loaded.filters.map { it.label + if (it.count > 0) " (" + it.count + ")" else "" }
                    val selected = loaded.filters.indexOfFirst { it.id == filter } + 1
                    FiveHrFilterStrip(labels, selected) { index ->
                        filter = if (index == 0) null else loaded.filters[index - 1].id
                    }
                }
            }
        },
        footer = { loaded ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (area == Lane6AdminAreaKey.Support && loaded.canWrite) {
                    FiveSecondaryButton(stringResource(R.string.lane6_admin_support_new), { compose = true },
                        tinted = true)
                }
                // A page write: something new, drawn from the server's own declaration.
                if (loaded.canWrite) {
                    loaded.writes.filter { !it.onRow }.forEach { write ->
                        FiveSecondaryButton(lane6AdminWriteLabel(write), {
                            refused = null
                            draft = Lane6AdminDraft(write, null, null, emptyMap())
                        }, tinted = true, enabled = !sending)
                    }
                }
                Lane6TextAction(stringResource(R.string.lane6_admin_refresh), { reload++ })
            }
        },
        row = { row ->
            // A row the server gave actions to opens them; a row it did not stays a line of text.
            val rowClick: (() -> Unit)? = if (row.actions.isEmpty()) null
                else ({ refused = null; actionTarget = row })
            FiveHrGroupRow(lane6AdminRowTitle(row),
                listOfNotNull(row.subtitle, row.value).joinToString(" · ").ifBlank { null },
                start = { Lane6GlyphTile(row.glyph ?: area.glyph) },
                onClick = rowClick,
                end = row.status?.let { status ->
                    {
                        Lane6Chip(status,
                            brand = status.lowercase() in
                                setOf("paid", "active", "done", "approved", "delivered"))
                    }
                },
                metadata = row.detail,
                modifier = Modifier.testTag("lane6-admin-" + row.id))
        })

    // What this row may have done to it: the ops the server named on it, by their own labels.
    actionTarget?.let { row ->
        val writes = page?.writes.orEmpty().filter { it.id in row.actions }
        FiveHrBottomSheet(lane6AdminRowTitle(row), { actionTarget = null }, canDismiss = { !sending }) {
            if (refused != null) FiveHrMessage(refused!!, MessageTone.Attention)
            if (actionError != 0) FiveHrMessage(stringResource(actionError), MessageTone.Attention)
            writes.forEach { write ->
                FiveHrGroupRow(lane6AdminWriteLabel(write), onClick = {
                    if (write.fields.isEmpty()) send(write, row.id, row.version, emptyMap())
                    else { refused = null; draft = Lane6AdminDraft(write, row.id, row.version, emptyMap()) }
                })
            }
        }
    }

    // The write's own fields, in the order the server declared them.
    draft?.let { open ->
        FiveHrBottomSheet(lane6AdminWriteLabel(open.write), { draft = null }, canDismiss = { !sending }) {
            var values by remember(open) { mutableStateOf(open.values) }
            var picking by remember(open) { mutableStateOf<Lane6AdminWriteField?>(null) }
            open.write.fields.forEach { field ->
                when (field.type) {
                    "longtext" -> FiveHrTextareaField(lane6AdminFieldLabel(field), values[field.name] ?: "",
                        { values = values + (field.name to it.take(field.max)) })
                    "choice" -> Lane6ChoiceRow(lane6AdminFieldLabel(field), field.options.map { option ->
                        LANE6_ADMIN_WRITE_FIELD_LABELS[option.value]?.let { stringResource(it) } ?: option.label
                    },
                        field.options.indexOfFirst { it.value == values[field.name] }.takeIf { it >= 0 }) { index ->
                        values = values + (field.name to field.options[index].value)
                    }
                    "date" -> FiveHrGroupRow(lane6AdminFieldLabel(field),
                        values[field.name] ?: stringResource(R.string.lane6_admin_write_pick_date),
                        onClick = { picking = field })
                    else -> FiveField(lane6AdminFieldLabel(field), values[field.name] ?: "",
                        { values = values + (field.name to it.take(field.max)) }, enabled = !sending)
                }
            }
            if (refused != null) FiveHrMessage(refused!!, MessageTone.Attention)
            if (actionError != 0) FiveHrMessage(stringResource(actionError), MessageTone.Attention)
            val ready = !sending && open.write.fields.all { field ->
                !field.required || (values[field.name] ?: "").isNotBlank()
            }
            FivePrimaryButton(stringResource(R.string.lane6_admin_write_save), {
                send(open.write, open.rowId, open.rowVersion, values)
            }, enabled = ready,
                disabledReason = stringResource(R.string.lane6_admin_write_hint),
                status = if (sending) ButtonFeedbackStatus.Busy else ButtonFeedbackStatus.Idle)

            val picked = picking
            if (picked != null) {
                val initial = (values[picked.name]?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                    ?: LocalDate.now()).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
                val state = rememberDatePickerState(initialSelectedDateMillis = initial,
                    initialDisplayedMonthMillis = initial)
                DatePickerDialog(onDismissRequest = { picking = null },
                    confirmButton = {
                        TextButton(onClick = {
                            val date = state.selectedDateMillis?.let {
                                java.time.Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                            }
                            if (date != null) values = values + (picked.name to date.toString())
                            picking = null
                        }, enabled = state.selectedDateMillis != null,
                            modifier = Modifier.testTag("lane6-admin-date-confirm")) {
                            Text(stringResource(R.string.a11y_use_date))
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { picking = null }) { Text(stringResource(R.string.mobile_leave_cancel)) }
                    }) {
                    FiveHrModalContent { DatePicker(state = state) }
                }
            }
        }
    }

    if (compose) {
        FiveHrBottomSheet(stringResource(R.string.lane6_admin_support_new), { compose = false },
            canDismiss = { !sending }) {
            FiveField(stringResource(R.string.lane6_admin_support_subject), subject,
                { subject = it.take(160) }, enabled = !sending)
            FiveHrTextareaField(stringResource(R.string.lane6_admin_support_message), message,
                { message = it.take(5000) })
            // The person says what kind it is and how bad; the phone does not choose for them.
            Lane6ChoiceRow(stringResource(R.string.lane6_admin_support_kind),
                listOf(R.string.lane6_admin_support_kind_bug, R.string.lane6_admin_support_kind_improvement,
                    R.string.lane6_admin_support_kind_question).map { stringResource(it) }, kind) { kind = it }
            Lane6ChoiceRow(stringResource(R.string.lane6_admin_support_severity),
                listOf(R.string.lane6_admin_support_severity_low, R.string.lane6_admin_support_severity_normal,
                    R.string.lane6_admin_support_severity_high).map { stringResource(it) }, severity) {
                severity = it
            }
            Lane6ChoiceRow(stringResource(R.string.lane6_admin_support_category),
                listOf(R.string.lane6_admin_support_category_billing, R.string.lane6_admin_support_category_access,
                    R.string.lane6_admin_support_category_product, R.string.lane6_admin_support_category_other)
                    .map { stringResource(it) }, category) { category = it }
            if (actionError != 0) FiveHrMessage(stringResource(actionError), MessageTone.Attention)
            FivePrimaryButton(stringResource(R.string.lane6_admin_support_send), {
                if (!sending) {
                    sending = true
                    actionError = 0
                    scope.launch {
                        try {
                            val body = JSONObject().put("subject", subject.trim())
                                .put("body", message.trim())
                                .put("kind", LANE6_SUPPORT_KINDS[requireNotNull(kind)])
                                .put("severity", LANE6_SUPPORT_SEVERITIES[requireNotNull(severity)])
                                .put("category", LANE6_SUPPORT_CATEGORIES[requireNotNull(category)])
                            val response = api.write("/api/mobile/v1/admin/support", body.toString(),
                                java.util.UUID.randomUUID().toString())
                            when (response.status) {
                                200, 201 -> {
                                    compose = false
                                    subject = ""
                                    message = ""
                                    kind = null
                                    severity = null
                                    category = null
                                    actionDone = true
                                    reload++
                                }
                                401 -> onSessionRejected()
                                403 -> actionError = R.string.lane6_denied
                                else -> actionError = lane6Error(response.status)
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            actionError = R.string.lane6_unavailable
                        } finally {
                            sending = false
                        }
                    }
                }
            }, enabled = subject.trim().isNotEmpty() && subject.trim().length <= 160 &&
                message.trim().length >= 10 && message.trim().length <= 5000 &&
                kind != null && severity != null && category != null && !sending,
                disabledReason = stringResource(R.string.lane6_admin_support_hint),
                status = if (sending) ButtonFeedbackStatus.Busy else ButtonFeedbackStatus.Idle)
        }
    }
}

/** One write in flight: which op, about which row (null for a page write), and the values so far. */
private data class Lane6AdminDraft(
    val write: Lane6AdminWrite, val rowId: String?, val rowVersion: String?, val values: Map<String, String>,
)

/**
 * The op's own label, in the app's language when it knows the id and the server's English when it
 * does not - so a new write on the web reaches the phone before anyone has translated it.
 */
@Composable
private fun lane6AdminWriteLabel(write: Lane6AdminWrite): String {
    val known = LANE6_ADMIN_WRITE_LABELS[write.id]
    return if (known != null) stringResource(known) else write.label
}

@Composable
private fun lane6AdminFieldLabel(field: Lane6AdminWriteField): String {
    val known = LANE6_ADMIN_WRITE_FIELD_LABELS[field.name]
    return if (known != null) stringResource(known) else field.label
}

/** The ops the phone has its own words for. An id that is not here falls back to the label the
 *  server sent, which is the same fallback a field uses. */
private val LANE6_ADMIN_WRITE_LABELS: Map<String, Int> = mapOf(
    "task.create" to R.string.lane6_admin_task_new,
    "task.complete" to R.string.lane6_admin_task_complete,
    "task.reopen" to R.string.lane6_admin_task_reopen,
    "task.archive" to R.string.lane6_admin_task_archive,
    "project.create" to R.string.lane6_admin_project_new,
    "project.status" to R.string.lane6_admin_project_status,
    "project.archive" to R.string.lane6_admin_project_archive,
)

private val LANE6_ADMIN_WRITE_FIELD_LABELS: Map<String, Int> = mapOf(
    "title" to R.string.lane6_admin_write_title,
    "notes" to R.string.lane6_admin_write_notes,
    "due" to R.string.lane6_admin_write_due,
    "priority" to R.string.lane6_admin_write_priority,
    "low" to R.string.lane6_admin_write_priority_low,
    "normal" to R.string.lane6_admin_write_priority_normal,
    "high" to R.string.lane6_admin_write_priority_high,
    "name" to R.string.lane6_field_name,
    "startDate" to R.string.lane6_admin_write_start_date,
    "dueDate" to R.string.lane6_admin_write_due_date,
    "status" to R.string.lane6_admin_write_status,
    "active" to R.string.lane6_admin_project_active,
    "on_hold" to R.string.lane6_admin_project_on_hold,
    "done" to R.string.lane6_admin_project_done,
)

/** A required pick: the row says what was chosen, or asks, and never defaults. */
@Composable
private fun Lane6ChoiceRow(label: String, options: List<String>, selected: Int?, onSelect: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    FiveHrGroupRow(label, selected?.let { options.getOrNull(it) }
        ?: stringResource(R.string.lane6_admin_support_choose), onClick = { open = true })
    if (open) {
        FiveHrBottomSheet(label, { open = false }) {
            options.forEachIndexed { index, option ->
                FiveHrGroupRow(option, onClick = { onSelect(index); open = false },
                    end = if (index == selected) {
                        { FiveGlyph("check", Modifier.size(18.dp), FiveHrTheme.colors.brand) }
                    } else null)
            }
        }
    }
}
