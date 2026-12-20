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
import kotlinx.coroutines.launch
import space.thefive.hr.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrTheme

/* THE LEAVE BOARD'S HISTORY — closed requests, filtered and paged.
 *
 * The web's `/leaves` has two views of one ledger: Live (what is open, and what was decided inside
 * the window) and History (everything older, 25 at a time, behind five filters). This is the
 * History view on the phone: the same five filters in the same order, the same rows, the same
 * "Show more". Every page is fenced on the server, so a filter narrows a read this viewer already
 * had; it never widens it.
 *
 * A row opens the request itself — the same page the queue opens.
 */
@Composable
internal fun MobileLeaveHistory(session: MobileSession, workspace: String,
    onBack: () -> Unit, onOpen: (String) -> Unit, onSessionRejected: () -> Unit) {
    var filters by remember { mutableStateOf(LeaveHistoryQuery()) }
    var rows by remember { mutableStateOf<List<LeaveHistoryRow>>(emptyList()) }
    var nextCursor by remember { mutableStateOf<String?>(null) }
    var total by remember { mutableStateOf<Int?>(null) }
    var employees by remember { mutableStateOf<List<LeaveHistoryOption>>(emptyList()) }
    var types by remember { mutableStateOf<List<LeaveHistoryOption>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableIntStateOf(0) }
    var more by remember { mutableStateOf(false) }
    var moreFailed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    val toast = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val dateLocale = fiveHrDateLocale()

    LaunchedEffect(filters, attempt) {
        if (filters.rangeInvalid) return@LaunchedEffect
        loading = true
        error = 0
        moreFailed = false
        try {
            val response = session.call("/api/mobile/v1/leave/history" + filters.copy(cursor = null).toQuery())
            when (response.status) {
                200 -> {
                    val page = LeaveHistoryPage.parse(response.body, workspace)
                    rows = page.rows
                    nextCursor = page.nextCursor
                    total = page.total
                    if (page.employees.isNotEmpty()) employees = page.employees
                    if (page.types.isNotEmpty()) types = page.types
                }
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

    fun loadMore() {
        val cursor = nextCursor ?: return
        if (more || loading) return
        more = true
        moreFailed = false
        scope.launch {
            try {
                val response = session.call("/api/mobile/v1/leave/history" + filters.copy(cursor = cursor).toQuery())
                if (response.status == 200) {
                    val page = LeaveHistoryPage.parse(response.body, workspace)
                    val seen = rows.map { it.id }.toSet()
                    rows = rows + page.rows.filter { it.id !in seen }
                    nextCursor = page.nextCursor
                } else if (response.status == 401) {
                    onSessionRejected()
                } else {
                    moreFailed = true
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                moreFailed = true
            } finally {
                more = false
            }
        }
    }

    val employeeNames = listOf(stringResource(R.string.mobile_leave_history_all_employees)) +
        employees.map { it.name }
    val typeNames = listOf(stringResource(R.string.mobile_leave_history_all_types)) + types.map { it.name }
    val statuses = listOf("approved", "rejected", "cancelled")
    val statusNames = listOf(stringResource(R.string.mobile_leave_history_all_statuses)) +
        statuses.map { stringResource(leaveStatusLabel(it)) }
    val filtered = filters.employeeId.isNotBlank() || filters.leaveTypeId.isNotBlank() ||
        filters.status.isNotBlank() || filters.from.isNotBlank() || filters.to.isNotBlank()

    FiveHrScreenScaffold(topBar = {
        FiveHrTopBar(stringResource(R.string.mobile_leave_history_title), onBack)
    }, bottomBar = {}, toastHostState = toast) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(stringResource(R.string.mobile_leave_history_sub), style = FiveHrTheme.textStyles.small,
                color = FiveHrTheme.colors.textQuiet)
            if (employees.isNotEmpty()) {
                FiveHrSelectField(stringResource(R.string.mobile_leave_history_employee), employeeNames,
                    (employees.indexOfFirst { it.id == filters.employeeId } + 1).coerceIn(0, employeeNames.size - 1),
                ) { index ->
                    filters = filters.copy(employeeId = if (index == 0) "" else employees[index - 1].id)
                }
            }
            if (types.isNotEmpty()) {
                FiveHrSelectField(stringResource(R.string.mobile_leave_history_type), typeNames,
                    (types.indexOfFirst { it.id == filters.leaveTypeId } + 1).coerceIn(0, typeNames.size - 1),
                ) { index ->
                    filters = filters.copy(leaveTypeId = if (index == 0) "" else types[index - 1].id)
                }
            }
            FiveHrSelectField(stringResource(R.string.mobile_leave_history_status), statusNames,
                (statuses.indexOf(filters.status) + 1).coerceIn(0, statusNames.size - 1),
            ) { index -> filters = filters.copy(status = if (index == 0) "" else statuses[index - 1]) }
            FiveField(stringResource(R.string.mobile_leave_history_from), filters.from,
                { filters = filters.copy(from = it) }, hint = "YYYY-MM-DD")
            FiveField(stringResource(R.string.mobile_leave_history_to), filters.to,
                { filters = filters.copy(to = it) }, hint = "YYYY-MM-DD",
                error = if (filters.rangeInvalid) stringResource(R.string.mobile_leave_history_range_error) else null)

            if (loading) {
                FiveHrStatePanel(StatePanelState.Loading, stringResource(R.string.mobile_connecting))
            } else if (error != 0) {
                FiveHrStatePanel(
                    if (error == R.string.mobile_access_denied) StatePanelState.NoAccess else StatePanelState.Error,
                    stringResource(error),
                    onRetry = if (error == R.string.mobile_access_denied) null else { { attempt++ } })
            } else {
                total?.let {
                    Text(fiveHrQuantityString(R.plurals.mobile_leave_history_count, it, it),
                        style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
                }
                if (rows.isEmpty()) {
                    FiveHrStatePanel(StatePanelState.Empty,
                        stringResource(if (filtered) R.string.mobile_leave_history_empty
                        else R.string.mobile_req_empty_resolved),
                        actionLabel = if (filtered) stringResource(R.string.mobile_leave_history_clear) else null,
                        onAction = if (filtered) {
                            { filters = LeaveHistoryQuery() }
                        } else null)
                } else {
                    FiveHrGroupedList {
                        rows.forEach { row ->
                            FiveHrGroupRow(
                                title = row.employeeName ?: row.typeName
                                    ?: stringResource(R.string.mobile_leave_unknown_employee),
                                subtitle = listOfNotNull(row.typeName, historyRange(row, dateLocale),
                                    fiveHrQuantityString(R.plurals.mobile_req_days, fiveHrDayQuantity(row.days),
                                        daysLabel(row.days)))
                                    .distinct().joinToString(" · "),
                                end = {
                                    FiveHrStatusDot(stringResource(leaveStatusLabel(row.status)),
                                        leaveStatusTone(row.status))
                                },
                                onClick = { onOpen(row.id) },
                                modifier = Modifier.testTag("mobile-leave-history-" + row.id),
                            )
                        }
                    }
                    if (moreFailed) {
                        FiveHrMessage(stringResource(R.string.mobile_unavailable))
                    }
                    if (nextCursor != null) {
                        if (more) {
                            FivePrimaryButton(stringResource(R.string.mobile_leave_history_loading_more), {},
                                enabled = false,
                                disabledReason = stringResource(R.string.mobile_leave_history_loading_more),
                                status = ButtonFeedbackStatus.Busy)
                        } else {
                            FiveSecondaryButton(stringResource(R.string.mobile_leave_history_more), { loadMore() },
                                modifier = Modifier.testTag("mobile-leave-history-more"))
                        }
                    }
                }
            }
        }
    }
}

private fun historyRange(row: LeaveHistoryRow, locale: java.util.Locale): String {
    val start = runCatching { java.time.LocalDate.parse(row.startDate) }.getOrNull() ?: return row.startDate
    val end = runCatching { java.time.LocalDate.parse(row.endDate) }.getOrNull() ?: return row.startDate
    val pattern = java.time.format.DateTimeFormatter.ofPattern("d MMM uuuu", locale)
    return if (start == end) start.format(pattern) else start.format(pattern) + " \u2013 " + end.format(pattern)
}
