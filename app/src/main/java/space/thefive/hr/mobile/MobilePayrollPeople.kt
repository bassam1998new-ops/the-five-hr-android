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
import space.thefive.hr.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrTheme

/* EVERYONE ON PAYROLL, AND ONE PERSON'S PAY PROFILE.
 *
 * Read only. A person's salary and bank details are edited in People, which is the screen that owns
 * that record; this one answers the payroll question ("what is this run paying them, and how"), and
 * says where a missing figure is fixed rather than half-editing it here.
 */

@Composable
internal fun MobilePayrollEmployees(gateway: PayrollGateway, workplace: String,
    onOpenPerson: (String) -> Unit, onBack: () -> Unit, onSessionRejected: () -> Unit) {
    var page by remember(workplace) { mutableIntStateOf(1) }
    var rows by remember(workplace) { mutableStateOf<List<PayrollEmployeeRow>>(emptyList()) }
    var hasMore by remember(workplace) { mutableStateOf(false) }
    var loading by remember(workplace) { mutableStateOf(true) }
    var loadingMore by remember(workplace) { mutableStateOf(false) }
    var error by remember(workplace) { mutableIntStateOf(0) }
    var query by remember(workplace) { mutableStateOf("") }
    val scroll = rememberScrollState()

    LaunchedEffect(workplace, page) {
        if (page == 1) loading = true else loadingMore = true
        error = 0
        try {
            val response = gateway.employees(page)
            when (response.status) {
                200 -> {
                    val parsed = PayrollLaneJson.employees(response.body, workplace)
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

    val shown = remember(rows, query) {
        val needle = query.trim().lowercase()
        if (needle.isEmpty()) rows else rows.filter {
            it.name.lowercase().contains(needle) || (it.jobTitle?.lowercase()?.contains(needle) == true)
        }
    }

    FiveHrScreenScaffold(topBar = {
        FiveHrTopBar(stringResource(R.string.payroll_lane_employees_title), onBack)
    }, bottomBar = {}, toastHostState = remember { SnackbarHostState() }) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).verticalScroll(scroll).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            when {
                loading -> FiveHrStatePanel(StatePanelState.Loading, stringResource(R.string.payroll_lane_loading))
                error != 0 -> FiveHrStatePanel(StatePanelState.Error, stringResource(error),
                    onRetry = { page = 1; rows = emptyList() })
                rows.isEmpty() -> FiveHrStatePanel(StatePanelState.Zero, stringResource(R.string.payroll_lane_employees_empty))
                else -> {
                    FiveCard {
                        FiveField(stringResource(R.string.payroll_lane_employees_search), query, { query = it })
                    }
                    if (shown.isEmpty()) {
                        FiveHrStatePanel(StatePanelState.Zero, stringResource(R.string.payroll_lane_employees_nomatch))
                    } else {
                        FiveHrGroupedList {
                            shown.forEach { person ->
                                FiveHrGroupRow(person.name,
                                    subtitle = person.jobTitle ?: person.branch,
                                    metadata = salaryLine(person),
                                    onClick = { onOpenPerson(person.id) },
                                    end = {
                                        if (!person.hasBankAccount && person.payMethod == "bank") {
                                            FiveHrStatusDot(stringResource(R.string.payroll_lane_employee_no_bank),
                                                FiveHrTheme.colors.attention)
                                        }
                                    },
                                    modifier = Modifier.testTag("payroll-person-" + person.id))
                            }
                        }
                    }
                    if (hasMore) {
                        FiveSecondaryButton(stringResource(R.string.payroll_lane_load_more), { page++ },
                            enabled = !loadingMore,
                            disabledReason = if (loadingMore) stringResource(R.string.payroll_lane_loading) else null)
                    } else if (query.isBlank()) {
                        Text(stringResource(R.string.payroll_lane_no_more), style = FiveHrTheme.textStyles.small,
                            color = FiveHrTheme.colors.textQuiet)
                    }
                }
            }
        }
    }
}

@Composable
private fun salaryLine(person: PayrollEmployeeRow): String {
    val salary = person.basicSalary?.let { money(it, fiveHrCurrencyLabel(person.currency ?: "")) }
        ?: "\u2014"
    return salary
}

@Composable
internal fun MobilePayrollPerson(gateway: PayrollGateway, workplace: String, id: String,
    onBack: () -> Unit, onSessionRejected: () -> Unit) {
    var attempt by remember(id) { mutableIntStateOf(0) }
    var person by remember(id) { mutableStateOf<PayrollEmployeeProfile?>(null) }
    var loading by remember(id) { mutableStateOf(true) }
    var error by remember(id) { mutableIntStateOf(0) }
    val scroll = rememberScrollState()

    LaunchedEffect(id, attempt) {
        loading = true
        error = 0
        try {
            val response = gateway.employee(id)
            when (response.status) {
                200 -> person = PayrollLaneJson.employee(response.body, workplace, id)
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
        FiveHrTopBar(person?.name ?: stringResource(R.string.payroll_lane_profile_title), onBack)
    }, bottomBar = {}, toastHostState = remember { SnackbarHostState() }) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).verticalScroll(scroll).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            val data = person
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
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            FiveHrAvatar(data.name, 48.dp)
                            Column {
                                Text(data.name, style = FiveHrTheme.textStyles.itemTitle)
                                Text(listOfNotNull(data.jobTitle, data.branch).joinToString(" · "),
                                    style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
                            }
                        }
                        Text(data.basicSalary?.let { money(it, fiveHrCurrencyLabel(data.currency ?: "")) }
                            ?: stringResource(R.string.payroll_lane_employee_no_salary),
                            style = FiveHrTheme.textStyles.screenTitle)
                        Text(stringResource(R.string.payroll_lane_employee_salary),
                            style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
                    }

                    FiveHrGroupedList(stringResource(R.string.payroll_lane_profile_title)) {
                        FiveHrGroupRow(stringResource(R.string.payroll_lane_profile_calc),
                            end = { Text(stringResource(payrollCalcLabel(data.calcMethod)),
                                style = FiveHrTheme.textStyles.small) })
                        FiveHrGroupRow(stringResource(R.string.payroll_lane_employee_paid_by),
                            end = { Text(stringResource(payrollPayMethodLabel(data.payMethod)),
                                style = FiveHrTheme.textStyles.small) })
                        if (data.payMethod == "bank" || data.bankAccount != null) {
                            FiveHrGroupRow(stringResource(R.string.payroll_lane_profile_bank),
                                subtitle = data.bankName,
                                end = {
                                    Text(data.bankAccount?.let { maskAccount(it) }
                                        ?: stringResource(R.string.payroll_lane_employee_no_bank),
                                        style = FiveHrTheme.textStyles.small,
                                        color = if (data.bankAccount == null) FiveHrTheme.colors.attentionInk
                                            else FiveHrTheme.colors.text)
                                })
                        }
                        data.insuranceNo?.let {
                            FiveHrGroupRow(stringResource(R.string.payroll_lane_profile_insurance),
                                end = { Text(it, style = FiveHrTheme.textStyles.small) })
                        }
                        data.nationalId?.let {
                            FiveHrGroupRow(stringResource(R.string.payroll_lane_profile_national),
                                end = { Text(maskNationalId(it), style = FiveHrTheme.textStyles.small) })
                        }
                    }

                    if (data.earnings.isNotEmpty()) {
                        FiveHrGroupedList(stringResource(R.string.payroll_lane_profile_earnings)) {
                            data.earnings.forEach { line ->
                                FiveHrGroupRow(line.label,
                                    end = { Text(line.amount?.let { money(it, fiveHrCurrencyLabel(data.currency ?: "")) } ?: "\u2014",
                                        style = FiveHrTheme.textStyles.small) })
                            }
                        }
                    }
                    if (data.deductions.isNotEmpty()) {
                        FiveHrGroupedList(stringResource(R.string.payroll_lane_profile_deductions)) {
                            data.deductions.forEach { line ->
                                FiveHrGroupRow(line.label,
                                    end = { Text(line.amount?.let { money(it, fiveHrCurrencyLabel(data.currency ?: "")) } ?: "\u2014",
                                        style = FiveHrTheme.textStyles.small) })
                            }
                        }
                    }
                    FiveHrMessage(stringResource(R.string.payroll_lane_profile_edit_note), MessageTone.Info)
                }
            }
        }
    }
}

/** An account number is a secret in the wrong hands: the last four are enough to recognise it. */
internal fun maskAccount(account: String): String {
    val trimmed = account.trim()
    if (trimmed.length <= 4) return "\u2022\u2022\u2022\u2022"
    return "\u2022\u2022\u2022\u2022 " + trimmed.takeLast(4)
}

internal fun maskNationalId(value: String): String {
    val trimmed = value.trim()
    if (trimmed.length <= 4) return "\u2022\u2022\u2022\u2022"
    return "\u2022\u2022\u2022\u2022 " + trimmed.takeLast(4)
}
