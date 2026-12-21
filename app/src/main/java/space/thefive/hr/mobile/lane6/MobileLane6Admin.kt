package space.thefive.hr.mobile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.json.JSONObject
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
    // The write ops' own fields, in the web's camelCase; the lookup converts them to these slugs.
    "title" to R.string.lane6_field_title,
    "notes" to R.string.lane6_field_notes,
    "due" to R.string.lane6_field_due,
    "due_date" to R.string.lane6_field_due_date,
    "start_date" to R.string.lane6_field_start_date,
    "priority" to R.string.lane6_field_priority,
    "status" to R.string.lane6_field_status,
    "description" to R.string.lane6_field_description,
    // Assets and developer keys.
    "code" to R.string.lane6_field_code,
    "category" to R.string.lane6_field_category,
    "location" to R.string.lane6_field_location,
    "employee_id" to R.string.lane6_field_employee_id,
    "note" to R.string.lane6_field_note,
    "condition" to R.string.lane6_field_condition,
)

/**
 * The write ops the phone has words for, keyed by the op id the server declares. An op that is
 * not here draws the server's own label, so a new op reads in English rather than as a raw id.
 */
private val LANE6_ADMIN_OP_LABELS: Map<String, Int> = mapOf(
    "task.create" to R.string.lane6_op_task_create,
    "task.complete" to R.string.lane6_op_task_complete,
    "task.reopen" to R.string.lane6_op_task_reopen,
    "task.archive" to R.string.lane6_op_task_archive,
    "company.update" to R.string.lane6_op_company_update,
    "project.create" to R.string.lane6_op_project_create,
    "project.status" to R.string.lane6_op_project_status,
    "project.archive" to R.string.lane6_op_project_archive,
    "asset.create" to R.string.lane6_op_asset_create,
    "asset.assign" to R.string.lane6_op_asset_assign,
    "asset.return" to R.string.lane6_op_asset_return,
    "developer.key.revoke" to R.string.lane6_op_developer_key_revoke,
    "developer.webhook.pause" to R.string.lane6_op_developer_webhook_pause,
    "developer.webhook.resume" to R.string.lane6_op_developer_webhook_resume,
    "developer.webhook.archive" to R.string.lane6_op_developer_webhook_archive,
)

/** An op's own label: the app's words when it has them, the server's when it does not. */
@Composable
private fun lane6AdminOpLabel(op: Lane6WriteOp): String {
    val known = LANE6_ADMIN_OP_LABELS[op.id]
    return if (known != null) stringResource(known) else op.label
}

/**
 * A label in the app's language when the server sent a slug the app knows, and the server's own
 * label when it did not. Field names arrive in the web's camelCase (legalName) while the map is
 * keyed by the read's slugs (legal_name), so both spellings are tried before falling back.
 */
@Composable
private fun lane6AdminLabel(key: String?, fallback: String): String {
    val slug = key?.let { name ->
        LANE6_ADMIN_FIELD_LABELS[name]
            ?: LANE6_ADMIN_FIELD_LABELS[name.replace(Regex("([a-z0-9])([A-Z])"), "$1_$2").lowercase()]
    }
    return if (slug != null) stringResource(slug) else fallback
}

/** The row's own line, in the app's language when the server sent a slug the app knows. */
@Composable
private fun lane6AdminRowTitle(row: Lane6AdminRow): String = lane6AdminLabel(row.fieldKey, row.title)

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
    var compose by remember { mutableStateOf(false) }
    var subject by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf<Int?>(null) }
    var severity by remember { mutableStateOf<Int?>(null) }
    var category by remember { mutableStateOf<Int?>(null) }
    // The page itself, and the row being edited. Only the company area is editable, and only
    // when its payload says canWrite - billing stays read only whatever the payload says.
    var loadedPage by remember { mutableStateOf<Lane6AdminArea?>(null) }
    var editing by remember { mutableStateOf<Lane6AdminRow?>(null) }
    var editingOp by remember { mutableStateOf<Lane6WriteOp?>(null) }
    var choosingOpFor by remember { mutableStateOf<Lane6AdminRow?>(null) }
    val scope = rememberCoroutineScope()

    BackHandler { onBack() }
    val path = "/api/mobile/v1/admin/" + area.key +
        (filter?.let { "?filter=" + Lane6Api.query(it) } ?: "") +
        (if (applied.isBlank()) "" else (if (filter == null) "?" else "&") + "q=" + Lane6Api.query(applied))

    Lane6LazyRows(title = stringResource(area.label), onBack = onBack,
        loadKey = area.key + "|" + filter + "|" + applied, reload = reload,
        onSessionRejected = onSessionRejected,
        fetch = { api.read(path) },
        parse = { Lane6AdminArea.parse(it, api.workplace) },
        rows = { it.rows }, rowKey = { it.id },
        empty = R.string.lane6_admin_empty,
        emptyExplainedBy = { it.note != null },
        onData = { loadedPage = it },
        header = { page ->
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (page.note != null) FiveHrMessage(page.note)
                if (actionError != 0) FiveHrMessage(stringResource(actionError), MessageTone.Attention)
                if (actionDone) FiveHrMessage(stringResource(R.string.lane6_admin_done))
                if (page.searchable) {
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
                if (page.filters.isNotEmpty()) {
                    val labels = listOf(stringResource(R.string.lane6_admin_filter_all)) +
                        page.filters.map { it.label + if (it.count > 0) " (" + it.count + ")" else "" }
                    val selected = page.filters.indexOfFirst { it.id == filter } + 1
                    FiveHrFilterStrip(labels, selected) { index ->
                        filter = if (index == 0) null else page.filters[index - 1].id
                    }
                }
            }
        },
        footer = { page ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (page.canWrite) {
                    page.writes.filter { it.target == "page" }.forEach { op ->
                        FiveSecondaryButton(lane6AdminOpLabel(op), {
                            editing = null
                            editingOp = op
                        }, tinted = true)
                    }
                }
                when (area) {
                    Lane6AdminAreaKey.Support -> if (page.canWrite) {
                        FiveSecondaryButton(stringResource(R.string.lane6_admin_support_new), { compose = true },
                            tinted = true)
                    } else Unit
                    else -> Lane6TextAction(stringResource(R.string.lane6_admin_refresh), { reload++ })
                }
            }
        },
        row = { row ->
            val rowOps = loadedPage?.writes.orEmpty().filter { it.target == "row" && it.id in row.actions }
            val editable = loadedPage?.canWrite == true && rowOps.isNotEmpty()
            FiveHrGroupRow(lane6AdminRowTitle(row),
                listOfNotNull(row.subtitle, row.value).joinToString(" · ").ifBlank { null },
                onClick = if (editable) ({
                    if (rowOps.size == 1) {
                        editing = row
                        editingOp = rowOps.first()
                    } else {
                        choosingOpFor = row
                    }
                }) else null,
                start = { Lane6GlyphTile(row.glyph ?: area.glyph) },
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

    /* One sheet for every area. The page declares its ops and their fields, so the sheet draws
     * itself from that declaration instead of a screen's own idea of a form - and the server
     * refuses an unknown op, an unknown field, a missing required field, an over-length value or
     * a choice outside its options before any handler runs, so the declaration is the contract.
     *
     * A field marked present is sent even when it is empty, because the write core nulls what it
     * is not given and a partial body would clear fields the sheet never showed. A field that is
     * only required must not be empty, and the sheet will not submit until it is filled. */
    val op = editingOp
    if (op != null) {
        val target = editing
        val initial = if (op.target == "page") loadedPage?.form.orEmpty()
        else (target?.values ?: emptyMap()).ifEmpty { loadedPage?.form.orEmpty() }
        val values = remember(op.id, target?.id) {
            mutableStateMapOf<String, String>().apply {
                op.fields.forEach { field -> put(field.name, initial[field.name] ?: "") }
            }
        }
        var saving by remember(op.id, target?.id) { mutableStateOf(false) }
        var editError by remember(op.id, target?.id) { mutableStateOf("") }
        val failedText = stringResource(R.string.lane6_admin_edit_failed)
        val ready = op.fields.none { it.required && (values[it.name] ?: "").isBlank() }
        val changed = op.fields.any { (values[it.name] ?: "") != (initial[it.name] ?: "") }
        FiveHrBottomSheet(lane6AdminOpLabel(op), {
            if (!saving) {
                editingOp = null
                editing = null
            }
        }, canDismiss = { !saving }) {
            op.fields.filter { !it.carried }.forEach { field ->
                val label = lane6AdminLabel(field.name, field.label)
                if (field.isChoice) {
                    val selected = field.options.indexOf(values[field.name] ?: "").takeIf { it >= 0 }
                    Lane6ChoiceRow(label, field.options, selected) { index ->
                        values[field.name] = field.options.getOrNull(index) ?: ""
                    }
                } else {
                    FiveField(label, values[field.name] ?: "",
                        { values[field.name] = it.take(field.max ?: 2000) }, enabled = !saving)
                }
            }
            if (editError.isNotBlank()) FiveHrMessage(editError, MessageTone.Attention)
            FivePrimaryButton(stringResource(R.string.lane6_admin_edit_save), {
                if (!saving && ready && changed) {
                    saving = true
                    editError = ""
                    val sent = JSONObject()
                    op.fields.forEach { field ->
                        val value = values[field.name] ?: ""
                        if (field.present || value.isNotBlank()) sent.put(field.name, value)
                    }
                    val body = JSONObject().put("op", op.id).put("values", sent)
                    if (op.target == "row" && target != null) {
                        body.put("rowId", target.id)
                        // The web's fence for a versioned write (a project's archive): the exact
                        // version the row was read at, sent back untouched.
                        target.version?.let { body.put("rowVersion", it) }
                    }
                    scope.launch {
                        try {
                            val response = api.write(
                                "/api/mobile/v1/admin/" + area.key + "/write", body.toString(),
                                java.util.UUID.randomUUID().toString())
                            when (response.status) {
                                200, 201 -> {
                                    // The row redraws from the server: a write the server refused
                                    // must never look accepted.
                                    editingOp = null
                                    editing = null
                                    actionDone = true
                                    reload++
                                }
                                401 -> onSessionRejected()
                                else -> editError = lane6ServerMessage(response.body) ?: failedText
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            editError = failedText
                        } finally {
                            saving = false
                        }
                    }
                }
            }, enabled = !saving && ready && changed,
                disabledReason = when {
                    !ready -> stringResource(R.string.lane6_admin_edit_required)
                    !changed -> stringResource(R.string.lane6_admin_edit_unchanged)
                    else -> null
                },
                status = if (saving) ButtonFeedbackStatus.Busy else ButtonFeedbackStatus.Idle)
            FiveSecondaryButton(stringResource(R.string.lane6_admin_edit_cancel), {
                if (!saving) {
                    editingOp = null
                    editing = null
                }
            })
        }
    }

    /* A row that accepts more than one op asks which one, instead of guessing. */
    val chooser = choosingOpFor
    if (chooser != null) {
        val ops = loadedPage?.writes.orEmpty().filter { it.target == "row" && it.id in chooser.actions }
        FiveHrBottomSheet(chooser.title, { choosingOpFor = null }) {
            ops.forEach { op ->
                FiveHrGroupRow(lane6AdminOpLabel(op), onClick = {
                    choosingOpFor = null
                    editing = chooser
                    editingOp = op
                })
            }
        }
    }
}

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
