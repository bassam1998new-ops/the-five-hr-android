package space.thefive.hr.mobile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import space.thefive.hr.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrTheme

/* ONE PAYROLL REQUEST, ON ITS OWN PAGE.
 *
 * The phone's form of the web's `/requests/payroll/[requestId]` (components/payroll/employees/
 * payroll-request-reply.tsx): who raised it and for which period, what kind of question it is, the
 * thread so far, the issued payslip's own lines, and the reply — with "Reply and resolve" beside it,
 * because a payroll question is usually answered and closed in one go. `canReply` is the server's
 * answer, not this screen's guess.
 */
@Composable
internal fun MobilePayrollRequest(session: MobileSession, workspace: String, id: String,
    onBack: () -> Unit, onSessionRejected: () -> Unit) {
    var request by remember(workspace, id) { mutableStateOf<PayrollRequest?>(null) }
    var attempt by remember(workspace, id) { mutableIntStateOf(0) }
    var loading by remember(workspace, id) { mutableStateOf(true) }
    var error by remember(workspace, id) { mutableIntStateOf(0) }
    var text by remember(id) { mutableStateOf("") }
    var busy by remember(id) { mutableStateOf(false) }
    var writeError by remember(id) { mutableIntStateOf(0) }
    var slipOpen by remember(id) { mutableStateOf(false) }
    val toast = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    /* Resolved at composition, so the write below can report it without a composable call. */
    val savedText = stringResource(R.string.mobile_req_saved)

    LaunchedEffect(workspace, id, attempt) {
        loading = request == null
        error = 0
        try {
            val response = session.call("/api/mobile/v1/payroll/requests/" + id)
            when (response.status) {
                200 -> request = PayrollRequest.parse(response.body, workspace)
                401 -> onSessionRejected()
                403 -> error = R.string.mobile_access_denied
                404 -> error = R.string.mobile_req_gone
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

    fun send(resolve: Boolean) {
        if (busy) return
        val problem = if (text.trim().isEmpty()) R.string.mobile_req_reply_required
        else if (text.trim().length > MOBILE_REQUEST_MESSAGE_MAX) R.string.mobile_req_note_long else 0
        if (problem != 0) {
            writeError = problem
            return
        }
        busy = true
        writeError = 0
        val body = payrollReplyBody(resolve, text)
        scope.launch {
            try {
                when (session.call("/api/mobile/v1/payroll/requests/" + id + "/reply", "POST", body).status) {
                    200 -> {
                        text = ""
                        toast.showSnackbar(savedText)
                        attempt++
                    }
                    401 -> onSessionRejected()
                    403 -> writeError = R.string.mobile_access_denied
                    404 -> writeError = R.string.mobile_req_gone
                    409 -> {
                        writeError = R.string.mobile_req_changed
                        attempt++
                    }
                    429 -> writeError = R.string.mobile_rate_limited
                    else -> writeError = R.string.mobile_pay_req_failed
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                /* The write may have landed: read the record back instead of sending it twice. */
                writeError = R.string.mobile_req_lost
                attempt++
            } finally {
                busy = false
            }
        }
    }

    FiveHrScreenScaffold(topBar = {
        FiveHrTopBar(stringResource(R.string.mobile_pay_req_title), onBack)
    }, bottomBar = {}, toastHostState = toast) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            val data = request
            if (loading && data == null) {
                FiveHrStatePanel(StatePanelState.Loading, stringResource(R.string.mobile_connecting))
            } else if (error != 0) {
                FiveHrStatePanel(
                    if (error == R.string.mobile_access_denied) StatePanelState.NoAccess else StatePanelState.Error,
                    stringResource(error),
                    onRetry = if (error == R.string.mobile_access_denied) null else { { attempt++ } })
            } else if (data == null) {
                FiveHrStatePanel(StatePanelState.Error, stringResource(R.string.mobile_unavailable),
                    onRetry = { attempt++ })
            } else {
                FiveCard {
                    Row(verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        FiveHrAvatar(data.employeeName)
                        Column(Modifier.weight(1f)) {
                            Text(data.employeeName, style = FiveHrTheme.textStyles.itemTitle)
                            val sub = listOfNotNull(data.role, data.code).filter { it.isNotBlank() }
                            if (sub.isNotEmpty()) {
                                Text(sub.joinToString(" · "), style = FiveHrTheme.textStyles.small,
                                    color = FiveHrTheme.colors.textQuiet)
                            }
                        }
                        FiveHrStatusDot(stringResource(payrollStatusLabel(data.status)),
                            payrollStatusTone(data.status))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.mobile_pay_req_period),
                                style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
                            Text(monthLabel(data.period), style = FiveHrTheme.textStyles.itemTitle)
                        }
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.mobile_pay_req_type),
                                style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
                            Text(stringResource(payrollCategoryLabel(data.category)),
                                style = FiveHrTheme.textStyles.itemTitle)
                        }
                    }
                    if (data.superseded) {
                        Text(stringResource(R.string.mobile_pay_req_superseded),
                            style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.attentionInk)
                    }
                }

                /* THE THREAD: what was asked and what was answered, oldest first. */
                FiveHrGroupedList(stringResource(R.string.mobile_pay_req_thread)) {
                    if (data.messages.isEmpty()) {
                        FiveHrGroupRow(stringResource(R.string.mobile_pay_req_thread_empty))
                    } else {
                        data.messages.forEachIndexed { index, message ->
                            FiveHrGroupRow(
                                if (message.fromHr) stringResource(R.string.mobile_pay_req_from_hr)
                                else data.employeeName,
                                subtitle = message.text,
                                metadata = message.at?.let { dayText(it, fiveHrDateLocale()) },
                                start = { MessageMark(message.fromHr) },
                                modifier = Modifier.testTag("mobile-payroll-message-$index"),
                            )
                        }
                    }
                }

                FiveCard {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.mobile_pay_req_slip), Modifier.weight(1f),
                            style = FiveHrTheme.textStyles.smallBold)
                        FiveHrIconButton("chevron", stringResource(R.string.mobile_pay_req_slip)) {
                            slipOpen = !slipOpen
                        }
                    }
                    if (slipOpen) {
                        data.earnings.forEach { line ->
                            MoneyRow(line.label, money(line.amount, fiveHrCurrencyLabel(data.currency)))
                        }
                        data.deductions.forEach { line ->
                            MoneyRow(line.label, "\u2212" + money(line.amount, fiveHrCurrencyLabel(data.currency)))
                        }
                        MoneyRow(stringResource(R.string.mobile_pay_req_gross), money(data.gross, fiveHrCurrencyLabel(data.currency)))
                        MoneyRow(stringResource(R.string.mobile_pay_req_deductions),
                            money(data.deductionsTotal, fiveHrCurrencyLabel(data.currency)))
                        MoneyRow(stringResource(R.string.mobile_pay_req_net), money(data.net, fiveHrCurrencyLabel(data.currency)))
                    }
                }

                if (data.canReply) {
                    FiveCard {
                        FiveHrTextareaField(
                            stringResource(R.string.mobile_pay_req_reply_label, firstNameOf(data.employeeName)),
                            text, { text = it })
                        if (writeError != 0) {
                            Text(stringResource(writeError), color = FiveHrTheme.colors.failed,
                                style = FiveHrTheme.textStyles.small)
                        }
                        if (busy) {
                            FivePrimaryButton(stringResource(R.string.mobile_leave_detail_sending), {},
                                enabled = false,
                                disabledReason = stringResource(R.string.mobile_leave_detail_sending),
                                status = ButtonFeedbackStatus.Busy)
                        } else {
                            FivePrimaryButton(stringResource(R.string.mobile_pay_req_send),
                                { send(false) }, modifier = Modifier.testTag("mobile-payroll-reply"))
                            FiveSecondaryButton(stringResource(R.string.mobile_pay_req_send_resolve),
                                { send(true) }, modifier = Modifier.testTag("mobile-payroll-resolve"))
                        }
                    }
                } else {
                    if (writeError != 0) {
                        Text(stringResource(writeError), color = FiveHrTheme.colors.failed,
                            style = FiveHrTheme.textStyles.small)
                    }
                    Text(stringResource(R.string.mobile_pay_req_no_reply),
                        style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
                }
                FiveSecondaryButton(stringResource(R.string.mobile_refresh_access), { attempt++ })
            }
        }
    }
}

@Composable
private fun MoneyRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, Modifier.weight(1f), style = FiveHrTheme.textStyles.small)
        Text(value, style = FiveHrTheme.textStyles.smallBold)
    }
}

@Composable
private fun MessageMark(fromHr: Boolean) {
    Box(Modifier.size(28.dp).background(
        if (fromHr) FiveHrTheme.colors.brandTint else FiveHrTheme.colors.groupSurface,
        FiveHrTheme.shapes.circle), contentAlignment = Alignment.Center) {
        FiveGlyph("people", Modifier.size(16.dp),
            if (fromHr) FiveHrTheme.colors.brand else FiveHrTheme.colors.textQuiet)
    }
}

internal fun payrollStatusLabel(status: String): Int = when (status) {
    "done" -> R.string.mobile_pay_req_resolved
    "closed" -> R.string.mobile_pay_req_closed
    else -> R.string.mobile_pay_req_pending
}

@Composable
internal fun payrollStatusTone(status: String) = when (status) {
    "done" -> FiveHrTheme.colors.done
    "closed" -> FiveHrTheme.colors.textQuiet
    else -> FiveHrTheme.colors.attention
}

internal fun payrollCategoryLabel(category: String?): Int = when (category) {
    "salary" -> R.string.mobile_pay_req_cat_salary
    "bonus" -> R.string.mobile_pay_req_cat_bonus
    "deduction" -> R.string.mobile_pay_req_cat_deduction
    else -> R.string.mobile_pay_req_cat_other
}

internal fun firstNameOf(name: String): String = name.trim().substringBefore(' ').ifBlank { name }
