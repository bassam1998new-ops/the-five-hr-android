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
import kotlinx.coroutines.CancellationException
import org.json.JSONObject
import space.thefive.hr.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrTheme

internal data class PayrollRunLine(val id: String, val period: String, val status: String,
    val people: Int, val net: Double, val currency: String, val paidAt: String?)

/** The payroll the server answered: the run being prepared and the finished ones. */
internal data class PayrollOverview(val period: String, val current: PayrollRunLine?,
    val completed: List<PayrollRunLine>) {
    companion object {
        fun parse(body: String): PayrollOverview {
            val root = JSONObject(body)
            fun line(row: JSONObject) = PayrollRunLine(
                row.getString("id"), row.optString("period"), row.optString("status"),
                row.optInt("people"), row.optDouble("net", 0.0),
                text(row, "currency") ?: "", text(row, "paidAt"))
            val current = root.optJSONObject("current")?.let { line(it) }
            val completed = root.optJSONArray("completed")?.let { rows ->
                (0 until rows.length()).mapNotNull { rows.optJSONObject(it)?.let { row -> line(row) } }
            } ?: emptyList()
            return PayrollOverview(root.optString("period"), current, completed)
        }
    }
}

/** Money as a person reads it: two decimals and a thousands separator, in the run's own currency.
 *  The digits and the separator are the Latin ones whatever the phone's language is, so a payroll
 *  card never mixes ٣ with 3. The currency itself is the reader's: see [fiveHrCurrencyLabel]. */
internal fun money(value: Double, currency: String): String {
    val whole = String.format(java.util.Locale.US, "%,.2f", value)
    return if (currency.isBlank()) whole else whole + " " + currency
}

/** "2026-08" reads as "August 2026", or the Arabic month on an Arabic screen, the same call every
 *  other date in the app makes. */
@Composable
private fun monthName(period: String): String = payslipMonthLabel(period, fiveHrDateLocale())

/** Payroll for the people who run it: the run being prepared, and what was paid before.
 *
 * Reading only. Starting, approving and paying a run stay on the web, where the guards for each of
 * those steps live. */
@Composable
internal fun MobilePayrollHr(session: MobileSession, workplace: String, userId: String,
    onBack: () -> Unit, onSessionRejected: () -> Unit) {
    var overview by remember(workplace) { mutableStateOf<PayrollOverview?>(null) }
    var attempt by remember(workplace) { mutableIntStateOf(0) }
    var loading by remember(workplace) { mutableStateOf(true) }
    var error by remember(workplace) { mutableIntStateOf(0) }
    val scroll = rememberScrollState()

    LaunchedEffect(workplace, userId, attempt) {
        loading = true
        error = 0
        try {
            val response = session.payrollOverview()
            when (response.status) {
                200 -> overview = PayrollOverview.parse(response.body)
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

    FiveHrScreenScaffold(topBar = {
        FiveHrTopBar(stringResource(R.string.mobile_payroll_hr_title), onBack)
    }, bottomBar = {}, toastHostState = remember { SnackbarHostState() }) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).verticalScroll(scroll).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            val current = overview
            if (loading && current == null) {
                FiveHrStatePanel(StatePanelState.Loading, stringResource(R.string.mobile_connecting))
            } else if (error != 0) {
                FiveHrStatePanel(
                    if (error == R.string.mobile_access_denied) StatePanelState.NoAccess else StatePanelState.Error,
                    stringResource(error),
                    onRetry = if (error == R.string.mobile_access_denied) null else {{ attempt++ }})
            } else if (current == null) {
                FiveHrStatePanel(StatePanelState.Error, stringResource(R.string.mobile_unavailable))
            } else {
                FiveCard {
                    Text(stringResource(R.string.mobile_payroll_hr_preparing), style = FiveHrTheme.textStyles.smallBold,
                        color = FiveHrTheme.colors.textQuiet)
                    val run = current.current
                    if (run == null) {
                        Text(stringResource(R.string.mobile_payroll_hr_no_run),
                            style = FiveHrTheme.textStyles.itemTitle)
                        Text(stringResource(R.string.mobile_payroll_hr_period, monthName(current.period)),
                            style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
                    } else {
                        Text(monthName(run.period), style = FiveHrTheme.textStyles.itemTitle)
                        Text(stringResource(statusCopy(run.status)), style = FiveHrTheme.textStyles.body,
                            color = FiveHrTheme.colors.text)
                        Text(money(run.net, fiveHrCurrencyLabel(run.currency)), style = FiveHrTheme.textStyles.sectionTitle)
                        Text(fiveHrQuantityString(R.plurals.mobile_payroll_hr_people, run.people, run.people),
                            style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
                    }
                }
                if (current.completed.isNotEmpty()) {
                    FiveHrGroupedList(stringResource(R.string.mobile_payroll_hr_paid)) {
                        current.completed.forEach { run ->
                            FiveHrGroupRow(monthName(run.period), money(run.net, fiveHrCurrencyLabel(run.currency)),
                                metadata = run.paidAt?.let { stringResource(R.string.mobile_payroll_hr_paid_on, shortDate(it.take(10))) },
                                modifier = Modifier.testTag("mobile-payroll-run-" + run.id))
                        }
                    }
                } else {
                    FiveHrStatePanel(StatePanelState.Empty, stringResource(R.string.mobile_payroll_hr_none_paid))
                }
                FiveCard {
                    Text(stringResource(R.string.mobile_payroll_hr_web),
                        style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
                }
                FiveSecondaryButton(stringResource(R.string.mobile_refresh_access), { attempt++ })
            }
        }
    }
}

private fun statusCopy(status: String): Int = when (status) {
    "draft" -> R.string.mobile_payroll_hr_status_draft
    "reviewed" -> R.string.mobile_payroll_hr_status_reviewed
    "approved" -> R.string.mobile_payroll_hr_status_approved
    "paid" -> R.string.mobile_payroll_hr_status_paid
    else -> R.string.mobile_payroll_hr_status_draft
}
