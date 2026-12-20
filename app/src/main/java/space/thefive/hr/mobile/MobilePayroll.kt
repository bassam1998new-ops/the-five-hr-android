package space.thefive.hr.mobile

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import space.thefive.hr.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrTheme

@Composable
internal fun MobilePayroll(session: MobileSession, workplace: String, userId: String,
    onBack: () -> Unit, onSessionRejected: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var attempt by remember(workplace, userId) { mutableIntStateOf(0) }
    var list by remember(workplace, userId, attempt) { mutableStateOf<PayslipList?>(null) }
    var selected by remember(workplace, userId) { mutableStateOf<String?>(null) }
    var detail by remember(workplace, userId, selected) { mutableStateOf<PayslipDetail?>(null) }
    var loading by remember(workplace, userId, attempt, selected) { mutableStateOf(true) }
    var error by remember(workplace, userId, attempt, selected) { mutableIntStateOf(0) }
    var opening by remember(workplace, userId) { mutableStateOf(false) }
    var openError by remember(workplace, userId) { mutableIntStateOf(0) }
    val scroll = rememberScrollState()

    LaunchedEffect(workplace, userId, attempt, selected) {
        loading = true
        error = 0
        try {
            val period = selected
            if(period == null) {
                val response = session.payslips()
                when(response.status) {
                    200 -> list = PayslipList.parse(response.body, workplace)
                    401 -> onSessionRejected()
                    403 -> error = R.string.mobile_access_denied
                    429 -> error = R.string.mobile_rate_limited
                    else -> error = R.string.mobile_unavailable
                }
            } else {
                val response = session.payslipDetail(period)
                when(response.status) {
                    200 -> detail = PayslipDetail.parse(response.body, workplace, period)
                    401 -> onSessionRejected()
                    403 -> error = R.string.mobile_access_denied
                    404 -> error = R.string.mobile_payslip_missing
                    429 -> error = R.string.mobile_rate_limited
                    else -> error = R.string.mobile_unavailable
                }
            }
        } catch(e: CancellationException) { throw e }
        catch(_: Exception) { error = R.string.mobile_unavailable }
        finally { loading = false }
    }

    fun openPdf(period: String) {
        if(opening) return
        opening = true
        openError = 0
        scope.launch {
            try {
                val response = session.payslipPdf(period)
                if(response.status == 401) { onSessionRejected(); return@launch }
                if(response.status == 429) { openError = R.string.mobile_rate_limited; return@launch }
                if(response.status != 200) { openError = R.string.mobile_payslip_unavailable; return@launch }
                val file = withContext(Dispatchers.IO) {
                    val dir = File(context.cacheDir, "payslips").apply { mkdirs() }
                    val target = File(dir, "payslip-$period.pdf")
                    target.writeBytes(response.bytes)
                    target
                }
                val uri = FileProvider.getUriForFile(context, context.packageName + ".payslips", file)
                val view = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "application/pdf")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                runCatching { context.startActivity(view) }
                    .onFailure { openError = R.string.mobile_payslip_no_viewer }
            } catch(e: CancellationException) { throw e }
            catch(_: Exception) { openError = R.string.mobile_payslip_unavailable }
            finally { opening = false }
        }
    }

    val back: () -> Unit = { if(selected != null) selected = null else onBack() }
    BackHandler { back() }
    FiveHrScreenScaffold(topBar = {
        FiveHrTopBar(stringResource(if(selected == null) R.string.mobile_payslips_title else R.string.mobile_payslip_title), back)
    }, bottomBar = {}, toastHostState = remember { SnackbarHostState() }) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).verticalScroll(scroll).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if(loading) FiveHrStatePanel(StatePanelState.Loading, stringResource(R.string.mobile_connecting))
            else if(error != 0) FiveHrStatePanel(
                if(error == R.string.mobile_access_denied) StatePanelState.NoAccess else StatePanelState.Error,
                stringResource(error),
                onRetry = if(error == R.string.mobile_access_denied) null else {{ attempt++ }})
            else if(selected == null) list?.let { data ->
                
                data.preparing?.let { period ->
                    FiveCard {
                        Text(stringResource(R.string.mobile_payslip_next), style = FiveHrTheme.textStyles.smallBold,
                            color = FiveHrTheme.colors.textQuiet)
                        Text(stringResource(R.string.mobile_payroll_preparing, payslipMonthLabel(period, fiveHrDateLocale())),
                            style = FiveHrTheme.textStyles.itemTitle)
                        Text(data.payDay?.let { stringResource(R.string.mobile_payslip_ready_by, it.toString()) }
                            ?: stringResource(R.string.mobile_payslip_ready_soon),
                            style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
                    }
                }
                if(data.paid.isEmpty()) FiveHrStatePanel(StatePanelState.Zero, stringResource(R.string.mobile_payroll_empty))
                else FiveHrGroupedList(stringResource(R.string.mobile_payroll_paid)) {
                    data.paid.forEach { month ->
                        FiveHrGroupRow(payslipMonthLabel(month.period, fiveHrDateLocale()),
                            stringResource(R.string.mobile_payslip_net_pay) + " · " + fiveHrCurrencyLabel(month.currency) + " " + money(month.net),
                            onClick = { selected = month.period },
                            end = { FiveHrStatusDot(stringResource(R.string.mobile_payslip_paid), FiveHrTheme.colors.done) },
                            modifier = Modifier.testTag("mobile-payslip-" + month.period))
                    }
                }
                RefreshAccessLink { attempt++ }
            } else detail?.let { row ->
                FiveCard {
                    Text(payslipMonthLabel(row.period, fiveHrDateLocale()), style = FiveHrTheme.textStyles.smallBold,
                        color = FiveHrTheme.colors.textQuiet)
                    Text(fiveHrCurrencyLabel(row.currency) + " " + money(row.net), style = FiveHrTheme.textStyles.screenTitle)
                    Text(stringResource(R.string.mobile_payslip_net_pay) + " · " + payslipMonthLabel(row.period, fiveHrDateLocale()),
                        style = FiveHrTheme.textStyles.small)
                    row.paidAt?.let {
                        Text(stringResource(R.string.mobile_payslip_paid_on, shortDate(it)),
                            style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
                    }
                    row.paymentMethod?.let {
                        Text(it, style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
                    }
                }
                if(openError != 0) Text(stringResource(openError), color = FiveHrTheme.colors.failed)
                FivePrimaryButton(stringResource(R.string.mobile_payslip_open), { openPdf(row.period) },
                    modifier = Modifier.fillMaxWidth().testTag("mobile-payslip-open"),
                    enabled = !opening,
                    disabledReason = if(opening) stringResource(R.string.mobile_payslip_opening) else null,
                    status = if(opening) ButtonFeedbackStatus.Busy else ButtonFeedbackStatus.Idle)
                if(row.earnings.isNotEmpty()) {
                    FiveHrGroupedList(stringResource(R.string.mobile_payslip_earnings)) {
                        row.earnings.forEach { line -> FiveHrGroupRow(line.label, line.amount.ifBlank { null }) }
                    }
                }
                if(row.deductions.isNotEmpty()) {
                    FiveHrGroupedList(stringResource(R.string.mobile_payslip_deductions)) {
                        row.deductions.forEach { line -> FiveHrGroupRow(line.label, line.amount.ifBlank { null }) }
                    }
                }
                if(row.earnings.isEmpty() && row.deductions.isEmpty() && row.lines.isNotEmpty()) {
                    FiveHrGroupedList(stringResource(R.string.mobile_payslip_lines)) {
                        row.lines.forEach { line -> FiveHrGroupRow(line.label, line.amount.ifBlank { null }) }
                    }
                }
                Text(stringResource(R.string.mobile_payslip_question), style = FiveHrTheme.textStyles.small,
                    color = FiveHrTheme.colors.textQuiet)
            }
        }
    }
}

/** Plain grouped amount, no currency symbol: the code travels next to it. */
internal fun money(value: Double): String {
    val rounded = Math.round(value * 100.0) / 100.0
    val whole = rounded.toLong()
    val cents = Math.round((rounded - whole) * 100).toInt()
    val grouped = whole.toString().reversed().chunked(3).joinToString(",").reversed()
    return if(cents == 0) grouped else grouped + "." + cents.toString().padStart(2, '0')
}

/** Money as a person reads it: two decimals and a thousands separator, in the run's own currency.
 *  The digits and the separator are the Latin ones whatever the phone's language is, so a payroll
 *  card never mixes ٣ with 3. The currency itself is the reader's: see [fiveHrCurrencyLabel].
 *  This lived in MobilePayrollHr.kt, which was a dead screen but held this live function. */
internal fun money(value: Double, currency: String): String {
    val whole = String.format(java.util.Locale.US, "%,.2f", value)
    return if (currency.isBlank()) whole else whole + " " + currency
}
