package space.thefive.hr.mobile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import space.thefive.hr.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrTheme

/* THE PAYROLL LANE, ON THE PHONE.
 *
 * One route in, everything else behind it: the payroll home, a run, the people on payroll, the
 * settings, the payslip list and the payslip help page. The hub owns the little navigation stack so
 * the shared navigation graph needs one call, not seven.
 *
 * `MobileEntry.kt` is not this lane's to edit. The wiring is one line, in the report:
 *
 *   MobilePayrollHub(SessionPayrollGateway(session), onBack = { showPayrollHr = false },
 *       onSessionRejected = { showPayrollHr = false; home = null; message = R.string.mobile_signin_error })
 */

internal sealed interface PayrollRoute {
    data object Home : PayrollRoute
    data class Run(val id: String) : PayrollRoute
    data object Employees : PayrollRoute
    data class Person(val id: String) : PayrollRoute
    data object Settings : PayrollRoute
    data object Payslips : PayrollRoute
    data object History : PayrollRoute
    data object Help : PayrollRoute
}

@Composable
internal fun MobilePayrollHub(gateway: PayrollGateway, workplace: String, onBack: () -> Unit,
    onSessionRejected: () -> Unit) {
    val stack = remember { mutableStateListOf<PayrollRoute>(PayrollRoute.Home) }
    // Bumped whenever a screen may have changed something the home draws: an action on a run, a
    // saved setting. The home reloads on the way back instead of showing what was true before.
    var homeEpoch by remember { mutableIntStateOf(0) }

    fun push(next: PayrollRoute) { stack.add(next) }
    fun pop(): Boolean = if (stack.size > 1) { stack.removeAt(stack.lastIndex); true } else false

    val route = stack.last()
    BackHandler(enabled = true) {
        val closed = pop()
        if (!closed) onBack()
    }

    when (route) {
        PayrollRoute.Home -> MobilePayrollHome(gateway, workplace, homeEpoch,
            onOpenRun = { push(PayrollRoute.Run(it)) },
            onEmployees = { push(PayrollRoute.Employees) },
            onSettings = { push(PayrollRoute.Settings) },
            onPayslips = { push(PayrollRoute.Payslips) },
            onHistory = { push(PayrollRoute.History) },
            onHelp = { push(PayrollRoute.Help) },
            onBack = onBack,
            onSessionRejected = onSessionRejected)

        is PayrollRoute.Run -> MobilePayrollRun(gateway, workplace, route.id,
            onChanged = { homeEpoch++ },
            onOpenPayslips = { push(PayrollRoute.Payslips) },
            onBack = { pop() },
            onSessionRejected = onSessionRejected)

        PayrollRoute.Employees -> MobilePayrollEmployees(gateway, workplace,
            onOpenPerson = { push(PayrollRoute.Person(it)) },
            onBack = { pop() },
            onSessionRejected = onSessionRejected)

        is PayrollRoute.Person -> MobilePayrollPerson(gateway, workplace, route.id,
            onBack = { pop() },
            onSessionRejected = onSessionRejected)

        PayrollRoute.Settings -> MobilePayrollSettings(gateway, workplace,
            onChanged = { homeEpoch++ },
            onBack = { pop() },
            onSessionRejected = onSessionRejected)

        PayrollRoute.Payslips -> MobilePayrollPayslips(gateway, workplace,
            onOpenRun = { push(PayrollRoute.Run(it)) },
            onHelp = { push(PayrollRoute.Help) },
            onBack = { pop() },
            onSessionRejected = onSessionRejected)

        PayrollRoute.History -> MobilePayrollHistory(gateway, workplace,
            onOpenRun = { push(PayrollRoute.Run(it)) },
            onBack = { pop() },
            onSessionRejected = onSessionRejected)

        PayrollRoute.Help -> MobilePayrollHelp(onBack = { pop() })
    }
}

/* ─── the words every screen in the lane shares ─────────────────────────────────────────────── */

internal fun payrollStatusLabel(status: PayrollRunStatus): Int = when (status) {
    PayrollRunStatus.Draft -> R.string.payroll_lane_status_draft
    PayrollRunStatus.Reviewed -> R.string.payroll_lane_status_reviewed
    PayrollRunStatus.Approved -> R.string.payroll_lane_status_approved
    PayrollRunStatus.Paid -> R.string.payroll_lane_status_paid
}

internal fun payrollStepLabel(step: PayrollStep): Int = when (step) {
    PayrollStep.Employees -> R.string.payroll_lane_step_employees
    PayrollStep.Earnings -> R.string.payroll_lane_step_earnings
    PayrollStep.Review -> R.string.payroll_lane_step_review
    PayrollStep.Approve -> R.string.payroll_lane_step_approve
    PayrollStep.Pay -> R.string.payroll_lane_step_pay
}

internal fun payrollDeliveryLabel(delivery: PayrollDelivery): Int = when (delivery) {
    PayrollDelivery.Sent -> R.string.payroll_lane_delivery_sent
    PayrollDelivery.Failed -> R.string.payroll_lane_delivery_failed
    PayrollDelivery.Skipped -> R.string.payroll_lane_delivery_skipped
    PayrollDelivery.Pending -> R.string.payroll_lane_delivery_pending
}

@Composable
internal fun payrollDeliveryColour(delivery: PayrollDelivery) = when (delivery) {
    PayrollDelivery.Sent -> FiveHrTheme.colors.done
    PayrollDelivery.Failed -> FiveHrTheme.colors.failed
    PayrollDelivery.Skipped -> FiveHrTheme.colors.attention
    PayrollDelivery.Pending -> FiveHrTheme.colors.textQuiet
}

internal fun payrollFixerLabel(fix: PayrollFixKind): Int = when (fix) {
    PayrollFixKind.EmployeeRecord -> R.string.payroll_lane_fixer_people
    PayrollFixKind.System -> R.string.payroll_lane_fixer_support
    PayrollFixKind.Permission -> R.string.payroll_lane_fixer_payroll
    else -> R.string.payroll_lane_fixer_payroll
}

internal fun payrollPayMethodLabel(method: String?): Int = when (method) {
    "bank" -> R.string.payroll_lane_pay_method_bank
    "cash" -> R.string.payroll_lane_pay_method_cash
    "wallet" -> R.string.payroll_lane_pay_method_wallet
    "visa" -> R.string.payroll_lane_pay_method_visa
    else -> R.string.payroll_lane_pay_method_unknown
}

internal fun payrollCalcLabel(method: String?): Int = when (method) {
    "daily" -> R.string.payroll_lane_calc_daily
    "hourly" -> R.string.payroll_lane_calc_hourly
    else -> R.string.payroll_lane_calc_monthly
}

@Composable
internal fun payrollMonth(period: String): String = payslipMonthLabel(period, fiveHrDateLocale())

/** A missing amount is the dash the web draws, never a nought. The caller passes the currency as
 *  its reader spells it: [fiveHrCurrencyLabel]. */
internal fun payrollMoney(value: Double?, currency: String): String =
    if (value == null) "\u2014" else money(value, currency)

/** The status chip the web draws as a badge: the run's state, in its own colour, never as a word
 *  buried in a sentence. */
@Composable
internal fun PayrollStatusChip(status: PayrollRunStatus) {
    val c = FiveHrTheme.colors
    val (fill, ink) = when (status) {
        PayrollRunStatus.Draft -> c.groupSurface to c.textQuiet
        PayrollRunStatus.Reviewed -> c.attentionTint to c.attentionInk
        PayrollRunStatus.Approved -> c.brandTint to c.brand
        PayrollRunStatus.Paid -> c.doneTint to c.done
    }
    Box(Modifier.background(fill, CircleShape).padding(horizontal = 10.dp, vertical = 4.dp)) {
        Text(stringResource(payrollStatusLabel(status)), style = FiveHrTheme.textStyles.smallBold, color = ink)
    }
}

@Composable
internal fun PayrollDeliveryList(counts: PayrollDeliveryCounts, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        PayrollDeliveryCell(stringResource(R.string.payroll_lane_delivery_sent), counts.sent,
            FiveHrTheme.colors.done, Modifier.weight(1f))
        PayrollDeliveryCell(stringResource(R.string.payroll_lane_delivery_failed), counts.failed,
            FiveHrTheme.colors.failed, Modifier.weight(1f))
        PayrollDeliveryCell(stringResource(R.string.payroll_lane_delivery_skipped), counts.skipped,
            FiveHrTheme.colors.attention, Modifier.weight(1f))
        PayrollDeliveryCell(stringResource(R.string.payroll_lane_delivery_pending), counts.pending,
            FiveHrTheme.colors.textQuiet, Modifier.weight(1f))
    }
}

@Composable
private fun PayrollDeliveryCell(label: String, value: Int, colour: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(value.toString(), style = FiveHrTheme.textStyles.sectionTitle, color = colour)
        Text(label, style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet, maxLines = 2)
    }
}

/** One blocker or warning, as the home and the run both draw it: what it is, who it touches, and who
 *  can clear it. No action here — the run screen is where a fix is applied. */
@Composable
internal fun PayrollBlockRow(block: PayrollBlock, names: Map<String, String> = emptyMap()) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.padding(top = 5.dp).size(8.dp).background(
            if (block.blocking) FiveHrTheme.colors.failed else FiveHrTheme.colors.attention, CircleShape))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(block.title, style = FiveHrTheme.textStyles.smallBold)
            block.description?.let {
                Text(it, style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
            }
            val affected = affectedLine(block.affected, names)
            if (affected.isNotBlank()) {
                Text(affected, style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
            }
            Text(stringResource(payrollFixerLabel(block.fix)), style = FiveHrTheme.textStyles.small,
                color = FiveHrTheme.colors.textQuiet)
        }
    }
}

internal fun affectedLine(ids: List<String>, names: Map<String, String>): String {
    val known = ids.mapNotNull { names[it] }
    if (known.isEmpty()) return ""
    val head = known.take(3).joinToString(", ")
    return if (known.size > 3) "$head +${known.size - 3}" else head
}

/* ─── the payroll home ──────────────────────────────────────────────────────────────────────── */

@Composable
internal fun MobilePayrollHome(gateway: PayrollGateway, workplace: String, epoch: Int,
    onOpenRun: (String) -> Unit, onEmployees: () -> Unit, onSettings: () -> Unit,
    onPayslips: () -> Unit, onHistory: () -> Unit, onHelp: () -> Unit,
    onBack: () -> Unit, onSessionRejected: () -> Unit) {
    var attempt by remember(workplace, epoch) { mutableIntStateOf(0) }
    var home by remember(workplace, epoch) { mutableStateOf<PayrollHome?>(null) }
    var loading by remember(workplace, epoch) { mutableStateOf(true) }
    var error by remember(workplace, epoch) { mutableIntStateOf(0) }
    val scroll = rememberScrollState()

    LaunchedEffect(workplace, epoch, attempt) {
        loading = true
        error = 0
        try {
            val response = gateway.home()
            when (response.status) {
                200 -> home = PayrollLaneJson.home(response.body, workplace)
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

    FiveHrScreenScaffold(topBar = {
        FiveHrTopBar(stringResource(R.string.payroll_lane_title), onBack) {
            FiveHrIconButton("settings", stringResource(R.string.payroll_lane_settings_link), onSettings)
        }
    }, bottomBar = {}, toastHostState = remember { SnackbarHostState() }) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).verticalScroll(scroll).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            val data = home
            when {
                loading && data == null -> FiveHrStatePanel(StatePanelState.Loading,
                    stringResource(R.string.payroll_lane_loading))
                error != 0 -> FiveHrStatePanel(
                    if (error == R.string.payroll_lane_denied) StatePanelState.NoAccess else StatePanelState.Error,
                    stringResource(error),
                    onRetry = if (error == R.string.payroll_lane_denied) null else ({ attempt++ }))
                data == null -> FiveHrStatePanel(StatePanelState.Error, stringResource(R.string.payroll_lane_unavailable))
                else -> {
                    FiveCard {
                        Text(data.companyName ?: stringResource(R.string.payroll_lane_title),
                            style = FiveHrTheme.textStyles.itemTitle)
                        Text(payrollMonth(data.period), style = FiveHrTheme.textStyles.small,
                            color = FiveHrTheme.colors.textQuiet)
                        val payDate = data.payDate
                        val payDay = data.payDay
                        when {
                            payDate != null -> Text(stringResource(R.string.payroll_lane_home_pay_date, shortDate(payDate.take(10))),
                                style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
                            payDay != null -> Text(stringResource(R.string.payroll_lane_home_pay_day, payDay),
                                style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
                        }
                    }

                    FiveHrNumberTiles(listOf(
                        stringResource(R.string.payroll_lane_kpi_employees) to
                            (data.employees?.toString() ?: stringResource(R.string.payroll_lane_dash)),
                        stringResource(R.string.payroll_lane_kpi_net) to
                            payrollMoney(data.netThisMonth, fiveHrCurrencyLabel(data.currency)),
                        stringResource(R.string.payroll_lane_kpi_runs) to
                            (data.paidRunsThisMonth?.toString() ?: stringResource(R.string.payroll_lane_dash))))

                    // ── the run being prepared ──────────────────────────────────────────────
                    val run = data.nextRun
                    if (run == null) {
                        FiveCard {
                            Text(stringResource(R.string.payroll_lane_next_run),
                                style = FiveHrTheme.textStyles.smallBold, color = FiveHrTheme.colors.textQuiet)
                            Text(stringResource(R.string.payroll_lane_no_run), style = FiveHrTheme.textStyles.itemTitle)
                            Text(stringResource(R.string.payroll_lane_no_run_body),
                                style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
                        }
                    } else {
                        FiveCard {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(stringResource(R.string.payroll_lane_next_run), Modifier.weight(1f),
                                    style = FiveHrTheme.textStyles.smallBold, color = FiveHrTheme.colors.textQuiet)
                                PayrollStatusChip(run.status)
                            }
                            Text(payrollMonth(run.period), style = FiveHrTheme.textStyles.itemTitle)
                            Text(stringResource(R.string.payroll_lane_step_of,
                                payrollStepOrdinal(run.step), stringResource(payrollStepLabel(run.step))),
                                style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                Column(Modifier.weight(1f)) {
                                    Text(stringResource(R.string.payroll_lane_total_net),
                                        style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
                                    Text(payrollMoney(run.net, fiveHrCurrencyLabel(run.currency)), style = FiveHrTheme.textStyles.sectionTitle)
                                }
                                Column {
                                    Text(fiveHrQuantityString(R.plurals.payroll_lane_people_on_run, run.headcount, run.headcount),
                                        style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
                                }
                            }
                            FivePrimaryButton(stringResource(R.string.payroll_lane_open_run), { onOpenRun(run.id) },
                                Modifier.fillMaxWidth().testTag("payroll-open-run"))
                        }

                        // ── what needs fixing ───────────────────────────────────────────────
                        FiveCard {
                            Text(stringResource(R.string.payroll_lane_needs_fixing),
                                style = FiveHrTheme.textStyles.smallBold, color = FiveHrTheme.colors.textQuiet)
                            when {
                                !data.nextRunChecked -> Text(stringResource(R.string.payroll_lane_not_checked),
                                    style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.attentionInk)
                                data.nextRunBlockers.isEmpty() -> Text(stringResource(R.string.payroll_lane_nothing_blocking),
                                    style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
                                else -> {
                                    data.nextRunBlockers.take(3).forEach { block -> PayrollBlockRow(block) }
                                    val rest = data.nextRunBlockers.size - 3
                                    if (rest > 0) Text(stringResource(R.string.payroll_lane_more_checks, rest),
                                        style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
                                }
                            }
                        }
                    }

                    FiveHrGroupedList {
                        FiveHrGroupRow(stringResource(R.string.payroll_lane_runs_link), onClick = onHistory)
                        FiveHrGroupRow(stringResource(R.string.payroll_lane_payslips_link), onClick = onPayslips)
                        FiveHrGroupRow(stringResource(R.string.payroll_lane_employees_link), onClick = onEmployees)
                        FiveHrGroupRow(stringResource(R.string.payroll_lane_settings_link), onClick = onSettings)
                        FiveHrGroupRow(stringResource(R.string.payroll_lane_help_link), onClick = onHelp)
                    }

                    if (data.recentRuns.isNotEmpty()) {
                        FiveHrGroupedList(stringResource(R.string.payroll_lane_recent_runs)) {
                            data.recentRuns.take(5).forEach { row ->
                                FiveHrGroupRow(payrollMonth(row.period),
                                    subtitle = payrollMoney(row.net, fiveHrCurrencyLabel(row.currency)),
                                    metadata = fiveHrQuantityString(R.plurals.payroll_lane_people_on_run, row.headcount, row.headcount),
                                    onClick = { onOpenRun(row.id) },
                                    end = { PayrollStatusChip(row.status) },
                                    modifier = Modifier.testTag("payroll-recent-" + row.id))
                            }
                        }
                    }
                    FiveSecondaryButton(stringResource(R.string.payroll_lane_retry), { attempt++ })
                }
            }
        }
    }
}

internal fun payrollStepOrdinal(step: PayrollStep): Int = when (step) {
    PayrollStep.Employees -> 1
    PayrollStep.Earnings -> 2
    PayrollStep.Review -> 3
    PayrollStep.Approve -> 4
    PayrollStep.Pay -> 5
}

/* ─── every run, in full ────────────────────────────────────────────────────────────────────── */

@Composable
internal fun MobilePayrollHistory(gateway: PayrollGateway, workplace: String,
    onOpenRun: (String) -> Unit, onBack: () -> Unit, onSessionRejected: () -> Unit) {
    var page by remember(workplace) { mutableIntStateOf(1) }
    var rows by remember(workplace) { mutableStateOf<List<PayrollRunSummary>>(emptyList()) }
    var hasMore by remember(workplace) { mutableStateOf(false) }
    var loading by remember(workplace) { mutableStateOf(true) }
    var loadingMore by remember(workplace) { mutableStateOf(false) }
    var error by remember(workplace) { mutableIntStateOf(0) }
    val scroll = rememberScrollState()

    LaunchedEffect(workplace, page) {
        if (page == 1) loading = true else loadingMore = true
        error = 0
        try {
            val response = gateway.history(page)
            when (response.status) {
                200 -> {
                    val parsed = PayrollLaneJson.history(response.body, workplace)
                    rows = if (page == 1) parsed.rows else rows + parsed.rows
                    hasMore = parsed.hasMore
                }
                401 -> onSessionRejected()
                403 -> error = R.string.payroll_lane_denied
                429 -> error = R.string.payroll_lane_rate_limited
                else -> error = R.string.payroll_lane_unavailable
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            error = R.string.payroll_lane_unavailable
        } finally {
            loading = false
            loadingMore = false
        }
    }

    FiveHrScreenScaffold(topBar = {
        FiveHrTopBar(stringResource(R.string.payroll_lane_runs_link), onBack)
    }, bottomBar = {}, toastHostState = remember { SnackbarHostState() }) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).verticalScroll(scroll).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            when {
                loading -> FiveHrStatePanel(StatePanelState.Loading, stringResource(R.string.payroll_lane_loading))
                error != 0 -> FiveHrStatePanel(StatePanelState.Error, stringResource(error),
                    onRetry = { page = 1; rows = emptyList() })
                rows.isEmpty() -> FiveHrStatePanel(StatePanelState.Zero, stringResource(R.string.payroll_lane_payslips_noruns))
                else -> {
                    FiveHrGroupedList {
                        rows.forEach { run ->
                            FiveHrGroupRow(payrollMonth(run.period),
                                subtitle = payrollMoney(run.net, fiveHrCurrencyLabel(run.currency)),
                                metadata = run.paidAt?.let { stringResource(R.string.payroll_lane_paid_on, shortDate(it.take(10))) }
                                    ?: fiveHrQuantityString(R.plurals.payroll_lane_people_on_run, run.headcount, run.headcount),
                                onClick = { onOpenRun(run.id) },
                                end = { PayrollStatusChip(run.status) },
                                modifier = Modifier.testTag("payroll-history-" + run.id))
                        }
                    }
                    if (hasMore) FiveSecondaryButton(stringResource(R.string.payroll_lane_load_more),
                        { page++ }, enabled = !loadingMore,
                        disabledReason = if (loadingMore) stringResource(R.string.payroll_lane_loading) else null)
                    // The runs list ends with runs, not with people.
                    else Text(stringResource(R.string.payroll_lane_no_more_runs),
                        style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
                }
            }
        }
    }
}
