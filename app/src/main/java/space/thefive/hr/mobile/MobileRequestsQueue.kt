package space.thefive.hr.mobile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import space.thefive.hr.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrTheme

/* THE REQUESTS QUEUE — leave, attendance and payroll requests in one list.
 *
 * This is the phone's form of the web's /requests page: one searchable list, the same four parts
 * ("Needs you", "Waiting", "All", "Resolved"), the same kind filter, and every row carrying its own
 * domain's status word. A row opens the record itself — the leave request's own page, the payslip
 * question's own page, or the attendance request's own card — and opening a request is not deciding
 * it: the decisions live on the record, behind their own guards.
 *
 * The four parts and the row's own part are computed from the record's state and from who is
 * looking (MobileRequestsModels.requestBucket), never from a notification: a notification is an
 * event, a request is a record.
 */
@Composable
internal fun MobileRequestsQueue(session: MobileSession, workspace: String, userId: String,
    focus: String?, onBack: () -> Unit, onOpen: (RequestsRoute) -> Unit,
    onSessionRejected: () -> Unit) {
    var queue by remember(workspace, userId) { mutableStateOf<RequestsQueue?>(null) }
    var attempt by remember(workspace, userId) { mutableIntStateOf(0) }
    var loading by remember(workspace, userId) { mutableStateOf(true) }
    var error by remember(workspace, userId) { mutableIntStateOf(0) }
    var bucket by remember { mutableStateOf<RequestBucket?>(null) }
    var kind by remember { mutableStateOf<RequestKind?>(null) }
    var query by remember { mutableStateOf("") }
    var openedFocus by remember(focus) { mutableStateOf(false) }
    val toast = remember { SnackbarHostState() }

    LaunchedEffect(workspace, userId, attempt) {
        loading = true
        error = 0
        try {
            val response = session.call("/api/mobile/v1/requests")
            when (response.status) {
                200 -> queue = RequestsQueue.parse(response.body, workspace, userId)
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

    val data = queue
    /* A deep link opens the record it names, once, and only when this viewer's own list holds it. */
    LaunchedEffect(data, focus) {
        if (focus == null || openedFocus || data == null) return@LaunchedEffect
        val row = data.rows.firstOrNull { it.key == focus } ?: return@LaunchedEffect
        openedFocus = true
        onOpen(routeOf(row))
    }

    val counts = queueCounts(data?.rows ?: emptyList())
    val shown = filterRequestRows(data?.rows ?: emptyList(), bucket, kind, query)
    val parts = listOf(RequestBucket.NeedsYou, RequestBucket.Waiting, null, RequestBucket.Resolved)
    val kinds = listOf(null, RequestKind.Leave, RequestKind.Attendance, RequestKind.Payroll)
    val employee = data?.side == QueueSide.Employee

    FiveHrScreenScaffold(topBar = {
        FiveHrTopBar(stringResource(if (employee) R.string.mobile_req_title_employee
            else R.string.mobile_req_title_workspace), onBack)
    }, bottomBar = {}, toastHostState = toast) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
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
                Text(stringResource(R.string.mobile_req_subtitle), style = FiveHrTheme.textStyles.small,
                    color = FiveHrTheme.colors.textQuiet)
                FiveCard(Modifier.clickable {
                    bucket = if (bucket == RequestBucket.NeedsYou) null else RequestBucket.NeedsYou
                }.testTag("mobile-requests-waiting")) {
                    Row(verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.size(36.dp).background(FiveHrTheme.colors.attentionTint,
                            FiveHrTheme.shapes.control), contentAlignment = Alignment.Center) {
                            FiveGlyph("clock", Modifier.size(20.dp), FiveHrTheme.colors.attentionInk)
                        }
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.mobile_req_waiting_for_you),
                                style = FiveHrTheme.textStyles.itemTitle)
                            Text(stringResource(R.string.mobile_req_waiting_for_you_sub),
                                style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
                        }
                        Text(counts.needsYou.toString(), style = FiveHrTheme.textStyles.metricNumber)
                    }
                }
                FiveHrSegmentedControl(
                    listOf(
                        stringResource(R.string.mobile_req_count_needs_you, counts.needsYou),
                        stringResource(R.string.mobile_req_count_waiting, counts.waiting),
                        stringResource(R.string.mobile_req_count_all, counts.all),
                        stringResource(R.string.mobile_req_count_resolved, counts.resolved),
                    ),
                    parts.indexOf(bucket).coerceAtLeast(0),
                ) { index -> bucket = parts[index] }
                FiveField(stringResource(R.string.mobile_req_search), query, { query = it },
                    hint = stringResource(R.string.mobile_req_search_hint),
                    modifier = Modifier.testTag("mobile-requests-search"))
                FiveHrFilterStrip(
                    kinds.map { option ->
                        when (option) {
                            null -> stringResource(R.string.mobile_req_kind_all)
                            RequestKind.Leave -> stringResource(R.string.mobile_req_kind_leave)
                            RequestKind.Attendance -> stringResource(R.string.mobile_req_kind_attendance)
                            RequestKind.Payroll -> stringResource(R.string.mobile_req_kind_payroll)
                        }
                    },
                    kinds.indexOf(kind).coerceAtLeast(0),
                ) { index -> kind = kinds[index] }

                data.notices.forEach { notice ->
                    FiveHrMessage(stringResource(noticeCopy(notice)))
                }
                if (focus != null && !openedFocus && data.rows.none { it.key == focus }) {
                    FiveHrMessage(stringResource(R.string.mobile_req_focus_missing))
                }

                if (shown.isEmpty()) {
                    val filtered = bucket != null || kind != null || query.isNotBlank()
                    if (filtered) {
                        FiveHrStatePanel(StatePanelState.Empty, stringResource(R.string.mobile_req_no_match),
                            actionLabel = stringResource(R.string.mobile_req_show_all),
                            onAction = { bucket = null; kind = null; query = "" })
                    } else {
                        FiveHrStatePanel(StatePanelState.Zero, stringResource(emptyCopy(bucket)))
                    }
                } else {
                    FiveHrGroupedList {
                        shown.forEach { row ->
                            FiveHrGroupRow(
                                title = row.title,
                                subtitle = identityLine(row),
                                metadata = metadataLine(row),
                                start = { RequestKindGlyph(row.kind) },
                                end = {
                                    FiveHrStatusDot(stringResource(requestStatusLabel(row)),
                                        statusTone(row))
                                },
                                onClick = { onOpen(routeOf(row)) },
                                modifier = Modifier.testTag("mobile-requests-row-" + row.key),
                            )
                        }
                    }
                    /* Said once for the list, where it is true (the web queue's own rule). */
                    if (shown.any { it.status == "pending" || it.status == "more_info" }) {
                        Text(stringResource(R.string.mobile_req_truth_pending),
                            style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
                    }
                    if (shown.any { it.status == "rejected" }) {
                        Text(stringResource(R.string.mobile_req_truth_rejected),
                            style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
                    }
                }
                if (data.hasMore) {
                    Text(stringResource(R.string.mobile_req_more), style = FiveHrTheme.textStyles.small,
                        color = FiveHrTheme.colors.textQuiet)
                }
                FiveSecondaryButton(stringResource(R.string.mobile_refresh_access), { attempt++ })
            }
        }
    }
}

private fun routeOf(row: RequestRow): RequestsRoute = when (row.kind) {
    RequestKind.Leave -> RequestsRoute.Leave(row.id)
    RequestKind.Attendance -> RequestsRoute.Attendance(row.id)
    RequestKind.Payroll -> RequestsRoute.Payroll(row.id)
}

/** "LV-1A2B3C · Nour Hassan", or nothing at all for the viewer's own request. */
private fun identityLine(row: RequestRow): String? {
    val parts = listOfNotNull(row.number, row.person).filter { it.isNotBlank() }
    return if (parts.isEmpty()) null else parts.joinToString(" · ")
}

private fun metadataLine(row: RequestRow): String? {
    val parts = listOfNotNull(row.detail, row.reason).filter { it.isNotBlank() }
    return if (parts.isEmpty()) null else parts.joinToString(" · ")
}

private fun noticeCopy(notice: String): Int = when (notice) {
    "leave_unavailable" -> R.string.mobile_req_notice_leave_unavailable
    "attendance_unavailable" -> R.string.mobile_req_notice_attendance_unavailable
    "payroll_unavailable" -> R.string.mobile_req_notice_payroll_unavailable
    else -> R.string.mobile_req_notice_attendance_truncated
}

private fun emptyCopy(bucket: RequestBucket?): Int = when (bucket) {
    RequestBucket.NeedsYou -> R.string.mobile_req_empty_needs_you
    RequestBucket.Waiting -> R.string.mobile_req_empty_waiting
    RequestBucket.Resolved -> R.string.mobile_req_empty_resolved
    null -> R.string.mobile_req_empty_all
}

@Composable
private fun statusTone(row: RequestRow): Color = when {
    row.bucket == RequestBucket.NeedsYou -> FiveHrTheme.colors.attention
    row.status == "approved" || row.status == "done" -> FiveHrTheme.colors.done
    row.status == "rejected" -> FiveHrTheme.colors.failed
    else -> FiveHrTheme.colors.textQuiet
}

@Composable
private fun RequestKindGlyph(kind: RequestKind) {
    Box(Modifier.size(36.dp).background(FiveHrTheme.colors.brandTint, FiveHrTheme.shapes.control),
        contentAlignment = Alignment.Center) {
        FiveGlyph(when (kind) {
            RequestKind.Leave -> "calendar"
            RequestKind.Attendance -> "clock"
            RequestKind.Payroll -> "payroll"
        }, Modifier.size(18.dp), FiveHrTheme.colors.brand)
    }
}
