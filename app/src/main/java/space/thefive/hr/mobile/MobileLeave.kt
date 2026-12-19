package space.thefive.hr.mobile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.temporal.ChronoUnit
import java.util.UUID
import space.thefive.hr.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrTheme

internal data class LeaveItem(val id: String, val employeeName: String?, val typeName: String?,
    val startDate: String, val endDate: String, val days: Double, val status: String) {
    val statusLabel: Int get() = when(status) {
        "pending" -> R.string.leave_waiting
        "more_info" -> R.string.mobile_leave_more_info
        "approved" -> R.string.leave_approved
        "rejected" -> R.string.leave_declined
        "cancelled" -> R.string.mobile_leave_cancelled
        else -> R.string.mobile_leave_unknown
    }
}
internal data class LeaveList(val mine: Boolean, val items: List<LeaveItem>, val hasMore: Boolean) {
    companion object {
        fun parse(body: String, expectedOrg: String): LeaveList {
            val json = JSONObject(body)
            require(json.getString("orgId") == expectedOrg)
            val view = json.getString("view")
            require(view == "mine" || view == "board")
            val records = json.getJSONArray("items")
            require(records.length() <= 25)
            val more = json.get("hasMore")
            require(more is Boolean && (!more || records.length() == 25))
            val items = (0 until records.length()).map { i ->
                val row = records.getJSONObject(i)
                fun optional(key: String) = if (row.isNull(key)) null else row.getString(key)
                val start = row.getString("startDate")
                val end = row.getString("endDate")
                require(!LocalDate.parse(end).isBefore(LocalDate.parse(start)))
                val days = row.getDouble("days")
                require(days.isFinite() && days >= 0)
                val id = row.getString("id")
                require(id.isNotBlank())
                LeaveItem(id, optional("employeeName"), optional("typeName"), start, end, days, row.getString("status"))
            }
            require(items.map { it.id }.distinct().size == items.size)
            return LeaveList(view == "mine", items, more)
        }
    }
}

internal enum class LeaveDecision(val code: String) {
    Approve("approve"),
    Decline("decline");
    fun toJson(): String = "{\"decision\":\"" + code + "\"}"
}

internal val mobileLeaveTypes = listOf("annual", "sick", "unpaid")
internal val mobileLeaveDay = DateTimeFormatter.ISO_LOCAL_DATE
internal const val MOBILE_LEAVE_REASON_MAX = 500

internal data class LeaveRequest(val type: String, val start: LocalDate, val end: LocalDate, val reason: String) {
    fun toJson(): String = JSONObject().apply {
        put("type", type)
        put("startDate", start.format(mobileLeaveDay))
        put("endDate", end.format(mobileLeaveDay))
        put("reason", reason)
    }.toString()

    companion object {
        /** 0 when the request may be sent, otherwise the string resource explaining why not. */
        fun validate(type: String, start: LocalDate, end: LocalDate, reason: String, today: LocalDate): Int = when {
            type !in mobileLeaveTypes -> R.string.mobile_leave_type_required
            end.isBefore(start) -> R.string.mobile_leave_end_before_start
            ChronoUnit.DAYS.between(start, end) > 365 -> R.string.mobile_leave_too_long
            start.isBefore(today.minusDays(90)) -> R.string.mobile_leave_too_old
            start.isAfter(today.plusDays(365)) -> R.string.mobile_leave_too_far
            reason.length > MOBILE_LEAVE_REASON_MAX -> R.string.mobile_leave_reason_long
            else -> 0
        }
        fun of(type: String, start: LocalDate, end: LocalDate, reason: String, today: LocalDate): LeaveRequest? {
            val trimmed = reason.trim()
            return if(validate(type, start, end, trimmed, today) == 0) LeaveRequest(type, start, end, trimmed) else null
        }
        fun parseDate(value: String): LocalDate? =
            try { LocalDate.parse(value.trim(), mobileLeaveDay) } catch(_: DateTimeParseException) { null }
    }
}

@Composable
internal fun MobileLeave(session: MobileSession, workspace: String,
    onBack: () -> Unit, onSessionRejected: () -> Unit) {
    var list by remember(workspace) { mutableStateOf<LeaveList?>(null) }
    var attempt by remember(workspace) { mutableIntStateOf(0) }
    var loading by remember(workspace) { mutableStateOf(true) }
    var error by remember(workspace) { mutableIntStateOf(0) }
    val dateLocale = fiveHrDateLocale()
    val toast = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val today = remember { LocalDate.now() }
    var showForm by remember { mutableStateOf(false) }
    var typeIndex by remember { mutableIntStateOf(0) }
    var startText by remember { mutableStateOf(today.toString()) }
    var endText by remember { mutableStateOf(today.toString()) }
    var reason by remember { mutableStateOf("") }
    var formError by remember { mutableIntStateOf(0) }
    var sending by remember { mutableStateOf(false) }
    var sendError by remember { mutableIntStateOf(0) }
    var requestKey by remember { mutableStateOf<String?>(null) }
    var decisionTarget by remember { mutableStateOf<LeaveItem?>(null) }
    var deciding by remember { mutableStateOf(false) }
    var decisionError by remember { mutableIntStateOf(0) }
    var decisionKey by remember { mutableStateOf<String?>(null) }

    fun send() {
        if(sending) return
        val start = LeaveRequest.parseDate(startText)
        val end = LeaveRequest.parseDate(endText)
        if(start == null || end == null) { formError = R.string.mobile_leave_date_format; return }
        val request = LeaveRequest.of(mobileLeaveTypes[typeIndex], start, end, reason, today)
        if(request == null) { formError = LeaveRequest.validate(mobileLeaveTypes[typeIndex], start, end, reason.trim(), today); return }
        formError = 0
        sendError = 0
        sending = true
        val key = requestKey ?: UUID.randomUUID().toString().also { requestKey = it }
        scope.launch {
            try {
                when(session.requestLeave(request, key).status) {
                    200 -> { requestKey = null; showForm = false; reason = ""; attempt++ }
                    401 -> onSessionRejected()
                    403 -> sendError = R.string.mobile_access_denied
                    409 -> { requestKey = null; showForm = false; attempt++ }
                    429 -> sendError = R.string.mobile_rate_limited
                    else -> sendError = R.string.mobile_leave_not_ready
                }
            } catch(e: CancellationException) { throw e }
            catch(_: Exception) { sendError = R.string.mobile_unavailable }
            finally { sending = false }
        }
    }

    fun decide(item: LeaveItem, decision: LeaveDecision) {
        if(deciding) return
        deciding = true
        decisionError = 0
        val key = decisionKey ?: UUID.randomUUID().toString().also { decisionKey = it }
        scope.launch {
            try {
                when(session.decideLeave(item.id, decision, key).status) {
                    200 -> { decisionKey = null; decisionTarget = null; attempt++ }
                    401 -> onSessionRejected()
                    403 -> decisionError = R.string.mobile_access_denied
                    409 -> { decisionKey = null; decisionTarget = null; attempt++ }
                    429 -> decisionError = R.string.mobile_rate_limited
                    else -> decisionError = R.string.mobile_leave_not_ready
                }
            } catch(e: CancellationException) { throw e }
            catch(_: Exception) { decisionError = R.string.mobile_unavailable }
            finally { deciding = false }
        }
    }
    LaunchedEffect(workspace, attempt) {
        list = null; error = 0; loading = true
        try {
            val response = session.leave()
            when(response.status) {
                200 -> list = LeaveList.parse(response.body, workspace)
                401 -> onSessionRejected()
                403 -> error = R.string.mobile_access_denied
                429 -> error = R.string.mobile_rate_limited
                else -> error = R.string.mobile_unavailable
            }
        } catch(e: CancellationException) { throw e }
        catch(_: Exception) { error = R.string.mobile_unavailable }
        finally { loading = false }
    }
    BackHandler { onBack() }
    FiveHrScreenScaffold(topBar = { FiveHrTopBar(stringResource(R.string.review_leave), onBack) },
        bottomBar = {}, toastHostState = toast) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(stringResource(R.string.mobile_leave_read_only), style = FiveHrTheme.textStyles.small)
            if (loading) {
                FiveHrStatePanel(StatePanelState.Loading, stringResource(R.string.mobile_connecting))
            } else if (error != 0) {
                FiveHrStatePanel(if(error == R.string.mobile_access_denied) StatePanelState.NoAccess else StatePanelState.Error,
                    stringResource(error), onRetry = if(error != R.string.mobile_access_denied) {{attempt++}} else null)
            } else {
                list?.let { data ->
                    Text(stringResource(if(data.mine) R.string.mobile_leave_mine else R.string.mobile_leave_board),
                        style = FiveHrTheme.textStyles.screenTitle)
                    if(data.mine && !showForm) FivePrimaryButton(stringResource(R.string.mobile_leave_request),
                        { showForm = true; formError = 0; sendError = 0 }, modifier = Modifier.fillMaxWidth())
                    if(data.mine && showForm) FiveCard {
                        Text(stringResource(R.string.mobile_leave_request), style = FiveHrTheme.textStyles.sectionTitle)
                        FiveHrSelectField(stringResource(R.string.leave_type),
                            mobileLeaveTypes.map { stringResource(leaveTypeLabel(it)) }, typeIndex, { typeIndex = it })
                        FiveField(stringResource(R.string.mobile_leave_start), startText, { startText = it },
                            hint = "YYYY-MM-DD")
                        FiveField(stringResource(R.string.mobile_leave_end), endText, { endText = it },
                            hint = "YYYY-MM-DD")
                        FiveField(stringResource(R.string.mobile_leave_reason), reason, { reason = it },
                            hint = stringResource(R.string.mobile_leave_reason_hint))
                        if(formError != 0) Text(stringResource(formError), color = FiveHrTheme.colors.failed)
                        if(sendError != 0) Text(stringResource(sendError), color = FiveHrTheme.colors.failed)
                        FivePrimaryButton(stringResource(R.string.mobile_leave_send), { send() },
                            modifier = Modifier.fillMaxWidth().testTag("mobile-leave-send"), enabled = !sending,
                            disabledReason = if(sending) stringResource(R.string.mobile_leave_sending) else null,
                            status = if(sending) ButtonFeedbackStatus.Busy else ButtonFeedbackStatus.Idle)
                        FiveSecondaryButton(stringResource(R.string.mobile_leave_cancel), { showForm = false; formError = 0; sendError = 0 })
                    }
                    if(data.items.isEmpty()) FiveHrStatePanel(StatePanelState.Zero, stringResource(R.string.leave_empty))
                    else FiveHrGroupedList {
                        data.items.forEach { item ->
                            val type = item.typeName ?: stringResource(R.string.leave_type)
                            val name = if(data.mine) type else item.employeeName ?: stringResource(R.string.mobile_leave_unknown_employee)
                            FiveHrGroupRow(name, (if(data.mine) "" else "$type / ") +
                                formatPickerDate(LocalDate.parse(item.startDate).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli(), dateLocale) + " - " +
                                formatPickerDate(LocalDate.parse(item.endDate).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli(), dateLocale) + " / " +
                                stringResource(R.string.leave_days_count, item.days.toString()),
                                end = { FiveHrStatusDot(stringResource(item.statusLabel), when(item.status) {
                                    "approved" -> FiveHrTheme.colors.done
                                    "rejected" -> FiveHrTheme.colors.failed
                                    "pending", "more_info" -> FiveHrTheme.colors.attention
                                    else -> FiveHrTheme.colors.textQuiet
                                }) },
                                onClick = if(!data.mine && item.status == "pending") {{ decisionTarget = item; decisionError = 0 }} else null,
                                modifier = Modifier.semantics(mergeDescendants = true) {})
                        }
                    }
                    if(data.hasMore) Text(stringResource(R.string.mobile_leave_more), style = FiveHrTheme.textStyles.small)
                    FiveSecondaryButton(stringResource(R.string.mobile_refresh_access), { attempt++ })
                }
            }
        }
        decisionTarget?.let { item ->
            FiveHrBottomSheet(item.employeeName ?: stringResource(R.string.mobile_leave_unknown_employee),
                { decisionTarget = null }, canDismiss = { !deciding }) {
                Text(item.typeName ?: stringResource(R.string.leave_type))
                Text(item.startDate + " - " + item.endDate, style = FiveHrTheme.textStyles.small)
                if(decisionError != 0) Text(stringResource(decisionError), color = FiveHrTheme.colors.failed)
                FivePrimaryButton(stringResource(R.string.leave_approved), { decide(item, LeaveDecision.Approve) },
                    modifier = Modifier.fillMaxWidth().testTag("mobile-leave-approve"), enabled = !deciding,
                    disabledReason = if(deciding) stringResource(R.string.mobile_leave_sending) else null)
                FiveSecondaryButton(stringResource(R.string.leave_declined), { decide(item, LeaveDecision.Decline) },
                    modifier = Modifier.fillMaxWidth(), enabled = !deciding,
                    disabledReason = if(deciding) stringResource(R.string.mobile_leave_sending) else null)
            }
        }
    }
}

internal fun leaveTypeLabel(code: String): Int = when(code) {
    "annual" -> R.string.mobile_leave_type_annual
    "sick" -> R.string.mobile_leave_type_sick
    else -> R.string.mobile_leave_type_unpaid
}
