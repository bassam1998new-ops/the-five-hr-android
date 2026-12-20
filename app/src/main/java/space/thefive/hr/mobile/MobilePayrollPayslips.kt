package space.thefive.hr.mobile

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import space.thefive.hr.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrTheme

/* EVERY PAYSLIP OF A MONTH, AND WHAT HAPPENED TO IT.
 *
 * One month at a time, the way the web does it: the month's run, every payslip on it, and whether
 * its email went. Sending one again is offered where it can help — a payslip that failed, or has no
 * address on file yet — and it says first that the earlier link stops working, because that is what
 * the person at the other end will experience.
 *
 * A RESEND NAMES THE ADDRESS IT SHOWED. The server refuses a resend that does not carry the
 * recipient list the person was shown, because that list is the only thing standing between a
 * payslip and an address nobody reviewed. So the address comes from the run's own recipient list
 * (`gateway.release`), the confirm draws that exact string, and the request carries that exact
 * string back. When the run lists no address for the payslip, nothing is sent and the screen says so.
 */

/** A resend waiting on a yes: the row, and the one address the dialog drew. The body is built from
 *  this email, never from the row, so what is sent is what was read. */
private data class PayslipResend(val row: PayslipAdminRow, val email: String)

@Composable
internal fun MobilePayrollPayslips(gateway: PayrollGateway, workplace: String,
    onOpenRun: (String) -> Unit, onHelp: () -> Unit, onBack: () -> Unit,
    onSessionRejected: () -> Unit) {
    val scope = rememberCoroutineScope()
    var runId by remember(workplace) { mutableStateOf<String?>(null) }
    var page by remember(workplace) { mutableStateOf<PayslipAdminPage?>(null) }
    var loading by remember(workplace) { mutableStateOf(true) }
    var error by remember(workplace) { mutableIntStateOf(0) }
    var reload by remember(workplace) { mutableIntStateOf(0) }
    var asking by remember(workplace) { mutableStateOf<PayslipResend?>(null) }
    var checking by remember(workplace) { mutableStateOf<String?>(null) }
    var sending by remember(workplace) { mutableStateOf<String?>(null) }
    var note by remember(workplace) { mutableIntStateOf(0) }
    val scroll = rememberScrollState()

    LaunchedEffect(workplace, runId, reload) {
        loading = true
        error = 0
        try {
            val response = gateway.payslips(runId)
            when (response.status) {
                200 -> {
                    val parsed = PayrollLaneJson.payslips(response.body, workplace)
                    page = parsed
                    if (runId == null) runId = parsed.runId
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

    // Tapping a payslip reads the run's recipient list first, so the address the person is asked
    // about is one the server listed for this very item. No address, or a list that could not be
    // read, means no resend: the screen says why instead of sending to a guess.
    fun beginResend(row: PayslipAdminRow) {
        if (checking != null || sending != null || asking != null) return
        val id = runId
        if (id == null) { note = R.string.payroll_lane_resend_address_failed; return }
        checking = row.id
        note = 0
        scope.launch {
            try {
                val response = gateway.release(id)
                when (response.status) {
                    200 -> {
                        val address = PayrollLaneJson.release(response.body, workplace, id).addressFor(row.id)
                        if (address == null) note = R.string.payroll_lane_resend_no_address
                        else asking = PayslipResend(row, address)
                    }
                    401 -> onSessionRejected()
                    else -> note = R.string.payroll_lane_resend_address_failed
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                note = R.string.payroll_lane_resend_address_failed
            } finally {
                checking = null
            }
        }
    }

    fun resend(target: PayslipResend) {
        if (sending != null) return
        sending = target.row.id
        note = 0
        val key = UUID.randomUUID().toString()
        scope.launch {
            try {
                val response = gateway.resendPayslip(target.row.id, target.email, key)
                when (response.status) {
                    200 -> { note = R.string.payroll_lane_resend_sent; reload++ }
                    401 -> onSessionRejected()
                    429 -> note = R.string.payroll_lane_rate_limited
                    else -> note = R.string.payroll_lane_resend_failed
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                note = R.string.payroll_lane_resend_failed
            } finally {
                sending = null
            }
        }
    }

    FiveHrScreenScaffold(topBar = {
        FiveHrTopBar(stringResource(R.string.payroll_lane_payslips_title), onBack) {
            FiveHrIconButton("document", stringResource(R.string.payroll_lane_help_link), onHelp)
        }
    }, bottomBar = {}, toastHostState = remember { SnackbarHostState() }) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).verticalScroll(scroll).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            val data = page
            when {
                loading && data == null -> FiveHrStatePanel(StatePanelState.Loading,
                    stringResource(R.string.payroll_lane_loading))
                error != 0 -> FiveHrStatePanel(
                    if (error == R.string.payroll_lane_denied) StatePanelState.NoAccess else StatePanelState.Error,
                    stringResource(error),
                    onRetry = if (error == R.string.payroll_lane_denied) null else ({ reload++ }))
                data == null -> FiveHrStatePanel(StatePanelState.Error, stringResource(R.string.payroll_lane_unavailable))
                else -> {
                    if (note != 0) Text(stringResource(note),
                        color = if (note == R.string.payroll_lane_resend_sent) FiveHrTheme.colors.done
                            else FiveHrTheme.colors.failed)
                    if (data.runs.isEmpty()) {
                        FiveHrStatePanel(StatePanelState.Zero, stringResource(R.string.payroll_lane_payslips_noruns))
                    } else {
                        FiveHrSegmentedControl(
                            options = data.runs.take(6).map { payrollMonth(it.second) },
                            selected = data.runs.take(6).indexOfFirst { it.first == data.runId }.coerceAtLeast(0),
                            onSelect = { index -> data.runs.take(6).getOrNull(index)?.let { runId = it.first } })
                        FiveCard {
                            Text(payrollMonth(data.runs.firstOrNull { it.first == data.runId }?.second ?: ""),
                                style = FiveHrTheme.textStyles.itemTitle)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                data.runStatus?.let { PayrollStatusChip(it) }
                                Text(fiveHrQuantityString(R.plurals.payroll_lane_payslips_count, data.rows.size, data.rows.size),
                                    style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
                            }
                            data.runId?.let { id ->
                                FiveSecondaryButton(stringResource(R.string.payroll_lane_open_run), { onOpenRun(id) },
                                    Modifier.fillMaxWidth())
                            }
                        }
                        if (data.rows.isEmpty()) {
                            FiveHrStatePanel(StatePanelState.Zero, stringResource(R.string.payroll_lane_payslips_none))
                        } else {
                            FiveHrGroupedList {
                                data.rows.forEach { row ->
                                    FiveHrGroupRow(row.name,
                                        subtitle = payrollMoney(row.net, fiveHrCurrencyLabel(data.currency)),
                                        metadata = row.emailedAt?.let {
                                            stringResource(R.string.payroll_lane_paid_on, shortDate(it.take(10)))
                                        },
                                        onClick = if (data.canManage && row.delivery != PayrollDelivery.Sent)
                                            ({ beginResend(row) }) else null,
                                        end = {
                                            Column(horizontalAlignment = androidx.compose.ui.Alignment.End) {
                                                FiveHrStatusDot(stringResource(payrollDeliveryLabel(row.delivery)),
                                                    payrollDeliveryColour(row.delivery))
                                                if (sending == row.id) {
                                                    Text(stringResource(R.string.payroll_lane_loading),
                                                        style = FiveHrTheme.textStyles.small,
                                                        color = FiveHrTheme.colors.textQuiet)
                                                } else if (checking == row.id) {
                                                    Text(stringResource(R.string.payroll_lane_resend_checking),
                                                        style = FiveHrTheme.textStyles.small,
                                                        color = FiveHrTheme.colors.textQuiet)
                                                }
                                            }
                                        },
                                        modifier = Modifier.testTag("payroll-payslip-" + row.id))
                                }
                            }
                            if (data.canManage) FiveHrMessage(stringResource(R.string.payroll_lane_payslips_hint),
                                MessageTone.Info)
                        }
                    }
                    FiveSecondaryButton(stringResource(R.string.payroll_lane_help_link), onHelp, Modifier.fillMaxWidth())
                }
            }
        }
    }

    // The yes. The address the request will name is on the screen in full, above the two buttons,
    // so nobody confirms a destination they have not read.
    asking?.let { target ->
        FiveHrAlertDialog(
            onDismissRequest = { asking = null },
            title = { Text(stringResource(R.string.payroll_lane_resend)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.payroll_lane_resend_question, target.row.name))
                    Text(stringResource(R.string.payroll_lane_resend_to, target.email),
                        style = FiveHrTheme.textStyles.itemTitle,
                        modifier = Modifier.testTag("payroll-resend-address"))
                }
            },
            dismissButton = {
                FiveHrSafeConfirmButton(stringResource(R.string.payroll_lane_keep),
                    onClick = { asking = null })
            },
            confirmButton = {
                FiveHrDangerAction(stringResource(R.string.payroll_lane_resend),
                    { asking = null; resend(target) })
            })
    }
}

/* THE HELP PAGE. The web has one behind the payslip list; the phone had none, which is the one gap
 * in this lane that is about words rather than data. Everything here is the same answer the web
 * gives, in the order a person asks it. */
@Composable
internal fun MobilePayrollHelp(onBack: () -> Unit) {
    val scroll = rememberScrollState()
    val sections = listOf(
        R.string.payroll_lane_help_what_title to R.string.payroll_lane_help_what_body,
        R.string.payroll_lane_help_net_title to R.string.payroll_lane_help_net_body,
        R.string.payroll_lane_help_when_title to R.string.payroll_lane_help_when_body,
        R.string.payroll_lane_help_wrong_title to R.string.payroll_lane_help_wrong_body,
        R.string.payroll_lane_help_link_title to R.string.payroll_lane_help_link_body,
        R.string.payroll_lane_help_pdf_title to R.string.payroll_lane_help_pdf_body,
    )
    FiveHrScreenScaffold(topBar = {
        FiveHrTopBar(stringResource(R.string.payroll_lane_help_title), onBack)
    }, bottomBar = {}, toastHostState = remember { SnackbarHostState() }) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).verticalScroll(scroll).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(stringResource(R.string.payroll_lane_help_intro), style = FiveHrTheme.textStyles.small,
                color = FiveHrTheme.colors.textQuiet)
            sections.forEach { (title, body) ->
                FiveCard {
                    Text(stringResource(title), style = FiveHrTheme.textStyles.itemTitle)
                    Text(stringResource(body), style = FiveHrTheme.textStyles.body)
                }
            }
        }
    }
}
