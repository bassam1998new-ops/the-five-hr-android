package space.thefive.hr.mobile

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import space.thefive.hr.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrTheme

/* ONE RUN, AND THE WAY OUT OF IT.
 *
 * The five steps, the totals, every check with the person who can clear it, the people on the run,
 * the files a manager takes to the bank, and the one transition this run is waiting for.
 *
 * THE ESCAPE. A run that has left draft can carry a check whose fix changes the run's inputs, and a
 * non-draft run refuses those. The web leaves that person standing on a disabled button. Here the
 * screen says which of three things is true (`payrollEscape`) and offers the one action that can
 * move: recalculate a draft, reopen a reviewed or approved run, or name who has to act. A paid run
 * says it is final instead of pretending there is a way back.
 */

@Composable
internal fun MobilePayrollRun(gateway: PayrollGateway, workplace: String, runId: String,
    onChanged: () -> Unit, onOpenPayslips: () -> Unit, onBack: () -> Unit,
    onSessionRejected: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var attempt by remember(runId) { mutableIntStateOf(0) }
    var run by remember(runId) { mutableStateOf<PayrollRunDetail?>(null) }
    var loading by remember(runId) { mutableStateOf(true) }
    var error by remember(runId) { mutableIntStateOf(0) }
    var filter by remember(runId) { mutableIntStateOf(0) }
    var acknowledged by remember(runId) { mutableStateOf<Set<String>>(emptySet()) }
    var pending by remember(runId) { mutableStateOf<PayrollRunAction?>(null) }
    var confirming by remember(runId) { mutableStateOf<PayrollRunAction?>(null) }
    var actionError by remember(runId) { mutableIntStateOf(0) }
    var actionDone by remember(runId) { mutableIntStateOf(0) }
    // A write can answer 200 and still have refused: a locked screen comes back that way, with the
    // server's own sentence. Showing "done" for it would tell the person money moved when it did not.
    var actionNote by remember(runId) { mutableStateOf<String?>(null) }
    var exporting by remember(runId) { mutableStateOf<String?>(null) }
    var release by remember(runId) { mutableStateOf<PayrollRelease?>(null) }
    var releaseLoading by remember(runId) { mutableStateOf(false) }
    var releaseError by remember(runId) { mutableIntStateOf(0) }
    var choice by remember(runId) { mutableStateOf(PayrollReleaseChoice.Now) }
    var dueDay by remember(runId) { mutableStateOf<LocalDate?>(null) }
    var pickDay by remember(runId) { mutableStateOf(false) }
    var releaseAttempt by remember(runId) { mutableIntStateOf(0) }
    var exportNote by remember(runId) { mutableIntStateOf(0) }
    // The approver has to be able to see who they are paying: the list starts at a screenful and
    // grows, instead of stopping at twelve with a sentence where a control should be.
    var shownPeople by remember(runId) { mutableIntStateOf(12) }
    val scroll = rememberScrollState()

    LaunchedEffect(runId, attempt) {
        loading = true
        error = 0
        release = null
        try {
            val response = gateway.run(runId)
            when (response.status) {
                200 -> {
                    val parsed = PayrollLaneJson.run(response.body, workplace, runId)
                    run = parsed
                    // An acknowledgement is about the checks on screen. When the checks change, the
                    // ticks are stale, so they go.
                    acknowledged = acknowledged.intersect(parsed.blocks.filter { it.acknowledgement }.map { it.id }.toSet())
                }
                401 -> onSessionRejected()
                403 -> error = R.string.payroll_lane_denied
                404 -> error = R.string.payroll_lane_missing
                429 -> error = R.string.payroll_lane_rate_limited
                else -> error = R.string.payroll_lane_unavailable
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            error = R.string.payroll_lane_unavailable
        } finally {
            loading = false
        }
    }

    LaunchedEffect(runId, confirming, releaseAttempt) {
        if (confirming != PayrollRunAction.Approve || release != null) return@LaunchedEffect
        releaseLoading = true
        releaseError = 0
        try {
            val response = gateway.release(runId)
            when (response.status) {
                200 -> {
                    val parsed = PayrollLaneJson.release(response.body, workplace, runId)
                    release = parsed
                    choice = parsed.choice ?: PayrollReleaseChoice.Now
                    dueDay = parsed.dueAt?.let { runCatching { LocalDate.parse(it.take(10)) }.getOrNull() }
                }
                401 -> onSessionRejected()
                403 -> releaseError = R.string.payroll_lane_denied
                404 -> releaseError = R.string.payroll_lane_missing
                409 -> releaseError = R.string.payroll_lane_release_not_reviewed
                429 -> releaseError = R.string.payroll_lane_rate_limited
                else -> releaseError = R.string.payroll_lane_release_failed
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            releaseError = R.string.payroll_lane_release_failed
        } finally {
            releaseLoading = false
        }
    }

    fun act(action: PayrollRunAction, bodyOverride: String? = null) {
        if (pending != null) return
        pending = action
        actionError = 0
        actionDone = 0
        actionNote = null
        val key = UUID.randomUUID().toString()
        val body = bodyOverride ?: action.body(acknowledged.toList())
        scope.launch {
            try {
                val response = gateway.act(runId, action.wire, body, key)
                when (response.status) {
                    200 -> {
                        val refused = payrollWriteRefusal(response.body)
                        if (refused != null) { actionNote = refused; attempt++ }
                        else { actionDone = R.string.payroll_lane_action_done; onChanged(); attempt++ }
                    }
                    401 -> onSessionRejected()
                    409 -> { actionError = R.string.payroll_lane_action_unknown; attempt++ }
                    422 -> { actionError = R.string.payroll_lane_action_failed; attempt++ }
                    else -> actionError = R.string.payroll_lane_action_failed
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                actionError = R.string.payroll_lane_action_unknown
            } finally {
                pending = null
            }
        }
    }

    fun export(kind: PayrollExport, month: String) {
        if (exporting != null) return
        exporting = kind.wire
        exportNote = 0
        scope.launch {
            try {
                val response = gateway.export(kind.wire, runId)
                if (response.status == 401) { onSessionRejected(); return@launch }
                if (response.status != 200 || response.bytes.isEmpty()) {
                    exportNote = R.string.payroll_lane_export_failed
                    return@launch
                }
                // Inside the one directory the app's own file provider already shares, so no
                // manifest change and nothing outside the app's cache.
                val file = withContext(Dispatchers.IO) {
                    val dir = File(context.cacheDir, "payslips").apply { mkdirs() }
                    val target = File(dir, "payroll-" + kind.wire + "-" + month + "." + kind.extension)
                    target.writeBytes(response.bytes)
                    target
                }
                val uri = FileProvider.getUriForFile(context, context.packageName + ".payslips", file)
                val view = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, kind.mime)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                runCatching { context.startActivity(view) }
                    .onSuccess { exportNote = R.string.payroll_lane_export_ready }
                    .onFailure { exportNote = R.string.payroll_lane_export_no_viewer }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                exportNote = R.string.payroll_lane_export_failed
            } finally {
                exporting = null
            }
        }
    }

    val current = run
    FiveHrScreenScaffold(topBar = {
        FiveHrTopBar(current?.let { stringResource(R.string.payroll_lane_run_title, payrollMonth(it.period)) }
            ?: stringResource(R.string.payroll_lane_title), onBack)
    }, bottomBar = {}, toastHostState = remember { SnackbarHostState() }) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).verticalScroll(scroll).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            when {
                loading && current == null -> FiveHrStatePanel(StatePanelState.Loading,
                    stringResource(R.string.payroll_lane_loading))
                error != 0 -> FiveHrStatePanel(
                    if (error == R.string.payroll_lane_denied) StatePanelState.NoAccess else StatePanelState.Error,
                    stringResource(error),
                    onRetry = if (error == R.string.payroll_lane_denied) null else ({ attempt++ }))
                current == null -> FiveHrStatePanel(StatePanelState.Error, stringResource(R.string.payroll_lane_unavailable))
                else -> {
                    val data = current
                    val escape = payrollEscape(data)

                    FiveCard {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Column(Modifier.weight(1f)) {
                                Text(data.companyName ?: payrollMonth(data.period),
                                    style = FiveHrTheme.textStyles.itemTitle)
                                Text(payrollMonth(data.period), style = FiveHrTheme.textStyles.small,
                                    color = FiveHrTheme.colors.textQuiet)
                            }
                            PayrollStatusChip(data.status)
                        }
                        data.paidAt?.let {
                            Text(stringResource(R.string.payroll_lane_paid_on, shortDate(it.take(10))),
                                style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
                        }
                        FiveHrWizardStepper(
                            steps = listOf(PayrollStep.Employees, PayrollStep.Earnings, PayrollStep.Review,
                                PayrollStep.Approve, PayrollStep.Pay).map { stringResource(payrollStepLabel(it)) },
                            current = payrollStepOrdinal(data.current) - 1,
                            blocked = data.blockers.isNotEmpty(),
                            caption = stringResource(R.string.payroll_lane_run_progress))
                    }

                    FiveCard {
                        PayrollTotalRow(stringResource(R.string.payroll_lane_total_gross),
                            payrollMoney(data.gross, fiveHrCurrencyLabel(data.currency)))
                        PayrollTotalRow(stringResource(R.string.payroll_lane_total_net),
                            payrollMoney(data.net, fiveHrCurrencyLabel(data.currency)), emphasized = true)
                        PayrollTotalRow(stringResource(R.string.payroll_lane_total_employer),
                            payrollMoney(data.employerCost, fiveHrCurrencyLabel(data.currency)))
                        Text(fiveHrQuantityString(R.plurals.payroll_lane_people_on_run,
                            data.headcount ?: data.itemCount, data.headcount ?: data.itemCount),
                            style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
                        data.calculationNote?.let {
                            Text(it, style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
                        }
                    }

                    // ── the way out, or the reason there is none ─────────────────────────────
                    when (escape) {
                        PayrollEscapeKind.Final -> FiveHrMessage(
                            stringResource(R.string.payroll_lane_final_title) + " · " +
                                stringResource(R.string.payroll_lane_final_body), MessageTone.Info)
                        PayrollEscapeKind.NotChecked -> FiveHrMessage(
                            stringResource(R.string.payroll_lane_not_checked_title) + " · " +
                                stringResource(R.string.payroll_lane_not_checked_body), MessageTone.Attention)
                        PayrollEscapeKind.Recalculate -> FiveCard {
                            Text(stringResource(R.string.payroll_lane_stuck_title),
                                style = FiveHrTheme.textStyles.itemTitle)
                            Text(stringResource(R.string.payroll_lane_stuck_recalculate),
                                style = FiveHrTheme.textStyles.small)
                            FivePrimaryButton(stringResource(R.string.payroll_lane_fix_recalculate),
                                { confirming = PayrollRunAction.Recalculate },
                                Modifier.fillMaxWidth().testTag("payroll-recalculate"),
                                enabled = pending == null && data.canManage,
                                disabledReason = when {
                                    !data.canManage -> stringResource(R.string.payroll_lane_fixer_payroll)
                                    pending != null -> stringResource(R.string.foundation_button_busy)
                                    else -> null
                                },
                                status = if (pending == PayrollRunAction.Recalculate) ButtonFeedbackStatus.Busy else ButtonFeedbackStatus.Idle)
                        }
                        PayrollEscapeKind.Reopen -> FiveCard {
                            Text(stringResource(R.string.payroll_lane_stuck_title),
                                style = FiveHrTheme.textStyles.itemTitle)
                            Text(stringResource(R.string.payroll_lane_stuck_reopen),
                                style = FiveHrTheme.textStyles.small)
                            FivePrimaryButton(stringResource(R.string.payroll_lane_fix_reopen),
                                { confirming = PayrollRunAction.Reopen },
                                Modifier.fillMaxWidth().testTag("payroll-reopen-from-banner"),
                                enabled = pending == null && data.canManage,
                                disabledReason = when {
                                    !data.canManage -> stringResource(R.string.payroll_lane_fixer_payroll)
                                    pending != null -> stringResource(R.string.foundation_button_busy)
                                    else -> null
                                },
                                status = if (pending == PayrollRunAction.Reopen) ButtonFeedbackStatus.Busy else ButtonFeedbackStatus.Idle)
                        }
                        PayrollEscapeKind.AskManager -> FiveHrMessage(
                            stringResource(R.string.payroll_lane_stuck_title) + " · " +
                                stringResource(R.string.payroll_lane_stuck_ask) + " " +
                                stringResource(payrollFixerLabel(data.blockers.firstOrNull()?.fix ?: PayrollFixKind.Unknown)),
                            MessageTone.Attention)
                        PayrollEscapeKind.None -> Unit
                    }

                    if (actionError != 0) Text(stringResource(actionError), color = FiveHrTheme.colors.failed)
                    actionNote?.let { Text(it, color = FiveHrTheme.colors.failed) }
                    if (actionDone != 0) Text(stringResource(actionDone), color = FiveHrTheme.colors.done)
                    if (exportNote != 0) Text(stringResource(exportNote),
                        color = if (exportNote == R.string.payroll_lane_export_failed) FiveHrTheme.colors.failed
                            else FiveHrTheme.colors.textQuiet)

                    // ── the checks ──────────────────────────────────────────────────────────
                    if (data.status != PayrollRunStatus.Paid) {
                        FiveCard {
                            Text(stringResource(R.string.payroll_lane_checks),
                                style = FiveHrTheme.textStyles.smallBold, color = FiveHrTheme.colors.textQuiet)
                            FiveHrSegmentedControl(
                                options = listOf(stringResource(R.string.payroll_lane_checks_all),
                                    stringResource(R.string.payroll_lane_checks_blockers),
                                    stringResource(R.string.payroll_lane_checks_warnings)),
                                selected = filter, onSelect = { filter = it })
                            val shown = when (filter) {
                                1 -> data.blockers
                                2 -> data.warnings
                                else -> data.blocks
                            }
                            if (shown.isEmpty()) {
                                Text(stringResource(R.string.payroll_lane_no_checks),
                                    style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
                            } else {
                                shown.forEach { block ->
                                    Column(Modifier.fillMaxWidth()) {
                                        Row(verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Box(Modifier.size(8.dp).background(
                                                if (block.blocking) FiveHrTheme.colors.failed else FiveHrTheme.colors.attention,
                                                CircleShape))
                                            Text(stringResource(if (block.blocking) R.string.payroll_lane_blocks_the_run
                                                else R.string.payroll_lane_needs_a_look),
                                                style = FiveHrTheme.textStyles.smallBold,
                                                color = if (block.blocking) FiveHrTheme.colors.failed
                                                    else FiveHrTheme.colors.attentionInk)
                                        }
                                        PayrollBlockRow(block)
                                        if (block.acknowledgement) {
                                            FiveHrToggleRow(stringResource(R.string.payroll_lane_ack),
                                                acknowledged.contains(block.id)) { checked ->
                                                acknowledged = if (checked) acknowledged + block.id
                                                    else acknowledged - block.id
                                            }
                                        }
                                    }
                                }
                            }
                            // A fix that changes inputs needs a draft. In a draft that is the
                            // recalculate button; out of draft the banner above carries the reopen.
                            if (data.status == PayrollRunStatus.Draft && data.blockers.any { it.fix.draftOnly }) {
                                FiveSecondaryButton(stringResource(R.string.payroll_lane_fix_recalculate),
                                    { confirming = PayrollRunAction.Recalculate },
                                    Modifier.fillMaxWidth(),
                                    enabled = pending == null && data.canManage,
                                    disabledReason = when {
                                        !data.canManage -> stringResource(R.string.payroll_lane_fixer_payroll)
                                        pending != null -> stringResource(R.string.foundation_button_busy)
                                        else -> null
                                    })
                            }
                        }
                    }

                    // ── the people ──────────────────────────────────────────────────────────
                    if (data.items.isNotEmpty()) {
                        FiveHrGroupedList(stringResource(R.string.payroll_lane_items)) {
                            data.items.take(shownPeople).forEach { item ->
                                FiveHrGroupRow(item.name,
                                    subtitle = payrollMoney(item.net, fiveHrCurrencyLabel(data.currency)),
                                    end = { FiveHrStatusDot(stringResource(payrollDeliveryLabel(item.delivery)),
                                        payrollDeliveryColour(item.delivery)) },
                                    modifier = Modifier.testTag("payroll-item-" + item.id))
                            }
                        }
                        if (data.items.size > shownPeople) {
                            Text(fiveHrQuantityString(R.plurals.payroll_lane_items_more,
                                data.items.size - shownPeople, data.items.size - shownPeople),
                                style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
                            FiveSecondaryButton(
                                stringResource(R.string.payroll_lane_items_show, data.items.size - shownPeople),
                                { shownPeople = minOf(data.items.size, shownPeople + 50) },
                                modifier = Modifier.testTag("payroll-items-more"))
                        }
                        FiveSecondaryButton(stringResource(R.string.payroll_lane_payslips_link), onOpenPayslips,
                            Modifier.fillMaxWidth())
                    } else if (data.status != PayrollRunStatus.Draft) {
                        Text(stringResource(R.string.payroll_lane_items_empty),
                            style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
                    }

                    data.delivery?.let { delivery ->
                        FiveCard {
                            Text(stringResource(R.string.payroll_lane_delivery),
                                style = FiveHrTheme.textStyles.smallBold, color = FiveHrTheme.colors.textQuiet)
                            PayrollDeliveryList(delivery)
                        }
                    }

                    // ── the files ────────────────────────────────────────────────────────────
                    if (data.canManage) {
                        FiveHrGroupedList(stringResource(R.string.payroll_lane_files)) {
                            PayrollExport.entries.forEach { kind ->
                                val label = when (kind) {
                                    PayrollExport.BankFile -> R.string.payroll_lane_export_bank
                                    PayrollExport.EtaFile -> R.string.payroll_lane_export_eta
                                    PayrollExport.Sheet -> R.string.payroll_lane_export_sheet
                                }
                                val hint = when (kind) {
                                    PayrollExport.BankFile -> R.string.payroll_lane_export_bank_hint
                                    PayrollExport.EtaFile -> R.string.payroll_lane_export_eta_hint
                                    PayrollExport.Sheet -> R.string.payroll_lane_export_sheet_hint
                                }
                                FiveHrGroupRow(stringResource(label), subtitle = stringResource(hint),
                                    onClick = { export(kind, data.period) },
                                    modifier = Modifier.testTag("payroll-export-" + kind.wire),
                                    end = {
                                        if (exporting == kind.wire) {
                                            Text(stringResource(R.string.payroll_lane_loading),
                                                style = FiveHrTheme.textStyles.small,
                                                color = FiveHrTheme.colors.textQuiet)
                                        }
                                    })
                            }
                        }
                    }

                    // ── the one transition this run is waiting for ───────────────────────────
                    if (data.canManage) {
                        val needsAck = data.blockers.filter { it.acknowledgement }.map { it.id }
                        val ackMissing = needsAck.any { !acknowledged.contains(it) }
                        val clear = data.checked && data.blockers.isEmpty()
                        when (data.status) {
                            PayrollRunStatus.Draft -> FivePrimaryButton(
                                stringResource(R.string.payroll_lane_action_review),
                                { confirming = PayrollRunAction.Review },
                                Modifier.fillMaxWidth().testTag("payroll-action-review"),
                                enabled = clear && pending == null,
                                disabledReason = when {
                                    !data.checked -> stringResource(R.string.payroll_lane_not_checked)
                                    data.blockers.isNotEmpty() -> data.blockers.first().title
                                    else -> null
                                },
                                status = if (pending == PayrollRunAction.Review) ButtonFeedbackStatus.Busy else ButtonFeedbackStatus.Idle)
                            PayrollRunStatus.Reviewed -> FivePrimaryButton(
                                stringResource(R.string.payroll_lane_action_approve),
                                { confirming = PayrollRunAction.Approve },
                                Modifier.fillMaxWidth().testTag("payroll-action-approve"),
                                enabled = clear && !ackMissing && pending == null,
                                disabledReason = when {
                                    !data.checked -> stringResource(R.string.payroll_lane_not_checked)
                                    data.blockers.isNotEmpty() -> data.blockers.first().title
                                    ackMissing -> stringResource(R.string.payroll_lane_ack_required)
                                    else -> null
                                },
                                status = if (pending == PayrollRunAction.Approve) ButtonFeedbackStatus.Busy else ButtonFeedbackStatus.Idle)
                            PayrollRunStatus.Approved -> FivePrimaryButton(
                                stringResource(R.string.payroll_lane_action_pay),
                                { confirming = PayrollRunAction.Pay },
                                Modifier.fillMaxWidth().testTag("payroll-action-pay"),
                                enabled = clear && !ackMissing && pending == null,
                                disabledReason = when {
                                    !data.checked -> stringResource(R.string.payroll_lane_not_checked)
                                    data.blockers.isNotEmpty() -> data.blockers.first().title
                                    ackMissing -> stringResource(R.string.payroll_lane_ack_required)
                                    else -> null
                                },
                                status = if (pending == PayrollRunAction.Pay) ButtonFeedbackStatus.Busy else ButtonFeedbackStatus.Idle)
                            PayrollRunStatus.Paid -> Unit
                        }
                        if (data.status.mayReopen) {
                            FiveSecondaryButton(stringResource(R.string.payroll_lane_action_reopen),
                                { confirming = PayrollRunAction.Reopen }, Modifier.fillMaxWidth().testTag("payroll-action-reopen"),
                                enabled = pending == null)
                        }
                    }
                }
            }
        }
    }

    // The confirmations. Pay and reopen are irreversible, so they are confirmed before, never undone
    // after. The words are the run's own: what it is about to become.
    val data = current
    val asked = confirming
    if (data != null && asked == PayrollRunAction.Approve) {
        // Approving is also the release. The sheet asks when the payslips go out and who receives
        // them, and sends that answer with the approval.
        PayrollReleaseSheet(
            release = release,
            loading = releaseLoading,
            errorCode = releaseError,
            choice = choice,
            dueDay = dueDay,
            approving = pending == PayrollRunAction.Approve,
            onChoice = { choice = it },
            onDay = { dueDay = it },
            onRetry = { release = null; releaseAttempt++ },
            onDismiss = { confirming = null },
            onApprove = {
                val plan = release
                if (plan != null) {
                    confirming = null
                    act(PayrollRunAction.Approve,
                        approveBody(acknowledged.toList(), choice, dueDay?.toString(), plan.emailing))
                }
            })
    } else if (data != null && asked != null) {
        val question = when (asked) {
            PayrollRunAction.Review -> stringResource(R.string.payroll_lane_review_question)
            PayrollRunAction.Approve -> stringResource(R.string.payroll_lane_approve_question)
            PayrollRunAction.Pay -> stringResource(R.string.payroll_lane_pay_question)
            PayrollRunAction.Reopen -> stringResource(R.string.payroll_lane_reopen_question)
            PayrollRunAction.Recalculate -> stringResource(R.string.payroll_lane_stuck_recalculate)
        }
        val label = when (asked) {
            PayrollRunAction.Review -> stringResource(R.string.payroll_lane_action_review)
            PayrollRunAction.Approve -> stringResource(R.string.payroll_lane_action_approve)
            PayrollRunAction.Pay -> stringResource(R.string.payroll_lane_action_pay)
            PayrollRunAction.Reopen -> stringResource(R.string.payroll_lane_action_reopen)
            PayrollRunAction.Recalculate -> stringResource(R.string.payroll_lane_fix_recalculate)
        }
        FiveHrAlertDialog(
            onDismissRequest = { confirming = null },
            title = { Text(payrollMonth(data.period) + " · " + stringResource(payrollStatusLabel(data.status))) },
            text = { Text(question) },
            dismissButton = { FiveHrSafeConfirmButton(stringResource(R.string.payroll_lane_keep), onClick = { confirming = null }) },
            confirmButton = {
                if (asked == PayrollRunAction.Pay || asked == PayrollRunAction.Reopen) {
                    FiveHrDangerAction(label, { confirming = null; act(asked) })
                } else {
                    FivePrimaryButton(label, { confirming = null; act(asked) })
                }
            })
    }
}


/* THE RELEASE STEP.
 *
 * Who gets emailed, and when. "Now" and "on a date" and "remind me later" are the web's three
 * answers, and the phone asks the same three in the same order. A workspace that does not allow
 * scheduling is offered the two it does allow, rather than a date field that would be refused.
 */
@Composable
private fun PayrollReleaseSheet(
    release: PayrollRelease?,
    loading: Boolean,
    errorCode: Int,
    choice: PayrollReleaseChoice,
    dueDay: LocalDate?,
    approving: Boolean,
    onChoice: (PayrollReleaseChoice) -> Unit,
    onDay: (LocalDate) -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    onApprove: () -> Unit,
) {
    var pickDay by remember { mutableStateOf(false) }
    FiveHrBottomSheet(stringResource(R.string.payroll_lane_release_title), onDismiss) {
        Text(stringResource(R.string.payroll_lane_release_intro), style = FiveHrTheme.textStyles.small,
            color = FiveHrTheme.colors.textQuiet)
        when {
            loading -> FiveHrStatePanel(StatePanelState.Loading, stringResource(R.string.payroll_lane_loading))
            errorCode != 0 -> {
                Text(stringResource(errorCode), color = FiveHrTheme.colors.failed,
                    style = FiveHrTheme.textStyles.small)
                FiveSecondaryButton(stringResource(R.string.payroll_lane_retry), onRetry)
            }
            release == null -> Text(stringResource(R.string.payroll_lane_release_failed),
                color = FiveHrTheme.colors.failed, style = FiveHrTheme.textStyles.small)
            else -> {
                Text(stringResource(R.string.payroll_lane_release_who), style = FiveHrTheme.textStyles.smallBold)
                if (release.emailing.isEmpty()) {
                    Text(stringResource(R.string.payroll_lane_release_none),
                        style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
                } else {
                    FiveHrGroupedList {
                        release.emailing.take(6).forEach { person ->
                            FiveHrGroupRow(person.name, subtitle = person.email,
                                end = { FiveHrStatusDot(stringResource(payrollDeliveryLabel(person.delivery)),
                                    payrollDeliveryColour(person.delivery)) })
                        }
                    }
                    if (release.emailing.size > 6) {
                        Text(fiveHrQuantityString(R.plurals.payroll_lane_items_more,
                            release.emailing.size - 6, release.emailing.size - 6),
                            style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
                    }
                }
                if (release.missing.isNotEmpty()) {
                    Text(fiveHrQuantityString(R.plurals.payroll_lane_release_missing,
                        release.missing.size, release.missing.size),
                        style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.attentionInk)
                }

                val options = release.choices
                FiveHrSegmentedControl(
                    options = options.map { releaseChoiceLabel(it) },
                    selected = options.indexOf(choice).coerceAtLeast(0),
                    onSelect = { index -> options.getOrNull(index)?.let(onChoice) })
                if (!release.scheduleAccess) {
                    Text(stringResource(R.string.payroll_lane_release_no_schedule),
                        style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
                }
                if (choice == PayrollReleaseChoice.Scheduled) {
                    FiveHrGroupRow(
                        stringResource(R.string.payroll_lane_release_pick),
                        subtitle = dueDay?.let {
                            stringResource(R.string.payroll_lane_release_date,
                                formatPickerDate(it.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
                                    fiveHrDateLocale(), true))
                        },
                        onClick = { pickDay = true })
                }
                FivePrimaryButton(
                    stringResource(when (choice) {
                        PayrollReleaseChoice.Now -> R.string.payroll_lane_release_approve_now
                        PayrollReleaseChoice.Scheduled -> R.string.payroll_lane_release_approve_scheduled
                        PayrollReleaseChoice.Remind -> R.string.payroll_lane_release_approve_remind
                    }),
                    onApprove,
                    Modifier.fillMaxWidth().testTag("payroll-release-approve"),
                    enabled = !approving && (choice != PayrollReleaseChoice.Scheduled || dueDay != null),
                    disabledReason = when {
                        approving -> stringResource(R.string.foundation_button_busy)
                        choice == PayrollReleaseChoice.Scheduled && dueDay == null ->
                            stringResource(R.string.payroll_lane_release_due_missing)
                        else -> null
                    },
                    status = if (approving) ButtonFeedbackStatus.Busy else ButtonFeedbackStatus.Idle)
                FiveSecondaryButton(stringResource(R.string.payroll_lane_keep), onDismiss, Modifier.fillMaxWidth())
            }
        }
    }
    if (pickDay) {
        val initial = (dueDay ?: LocalDate.now()).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val state = rememberDatePickerState(initialSelectedDateMillis = initial,
            initialDisplayedMonthMillis = initial)
        DatePickerDialog(onDismissRequest = { pickDay = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let {
                        onDay(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate())
                    }
                    pickDay = false
                }, enabled = state.selectedDateMillis != null) {
                    Text(stringResource(R.string.a11y_use_date))
                }
            },
            dismissButton = {
                TextButton(onClick = { pickDay = false }) { Text(stringResource(R.string.payroll_lane_cancel)) }
            }) { FiveHrModalContent { DatePicker(state = state) } }
    }
}

@Composable
private fun releaseChoiceLabel(choice: PayrollReleaseChoice): String = stringResource(when (choice) {
    PayrollReleaseChoice.Now -> R.string.payroll_lane_release_now
    PayrollReleaseChoice.Scheduled -> R.string.payroll_lane_release_scheduled
    PayrollReleaseChoice.Remind -> R.string.payroll_lane_release_remind
})

@Composable
private fun PayrollTotalRow(label: String, value: String, emphasized: Boolean = false) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = FiveHrTheme.textStyles.small,
            color = FiveHrTheme.colors.textQuiet)
        Text(value, style = if (emphasized) FiveHrTheme.textStyles.sectionTitle else FiveHrTheme.textStyles.itemTitle)
    }
}
