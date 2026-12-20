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
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import space.thefive.hr.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrTheme

/* ONE LEAVE REQUEST, ON ITS OWN PAGE — the detail the phone did not have.
 *
 * The same record the web opens from its queue (`components/employee/leave-request-detail.tsx`):
 * the dates and the working days, the note that was sent, HR's question and the employee's reply,
 * the outcome with the reason it was decided, and the whole Activity oldest first. The actions a
 * viewer may take are the ones the server says they may take (`canDecide`, `canAsk`, `canReply`,
 * `canCancel`) — this screen never decides who may decide.
 *
 * Nobody approves their own leave: the server answers `canDecide` false for the request's own
 * employee, and this screen draws no Approve for them.
 */
@Composable
internal fun MobileLeaveRequest(session: MobileSession, workspace: String, id: String,
    onBack: () -> Unit, onSessionRejected: () -> Unit) {
    var page by remember(workspace, id) { mutableStateOf<LeaveDetailPage?>(null) }
    var attempt by remember(workspace, id) { mutableIntStateOf(0) }
    var loading by remember(workspace, id) { mutableStateOf(true) }
    var error by remember(workspace, id) { mutableIntStateOf(0) }
    var action by remember(id) { mutableStateOf<LeaveAction?>(null) }
    var text by remember(id) { mutableStateOf("") }
    var busy by remember(id) { mutableStateOf(false) }
    var actionError by remember(id) { mutableIntStateOf(0) }
    val toast = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val dateLocale = fiveHrDateLocale()
    /* Resolved at composition, so the write below can report it without a composable call. */
    val savedText = stringResource(R.string.mobile_req_saved)

    LaunchedEffect(workspace, id, attempt) {
        loading = page == null
        error = 0
        try {
            val response = session.call("/api/mobile/v1/leave/" + id)
            when (response.status) {
                200 -> page = LeaveDetailPage.parse(response.body, workspace)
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

    fun submit(chosen: LeaveAction) {
        if (busy) return
        val problem = leaveActionError(chosen, text)
        if (problem != 0) {
            actionError = problem
            return
        }
        busy = true
        actionError = 0
        /* No retry of its own: a lost answer is read back from the record, never guessed at. */
        val messaging = chosen == LeaveAction.Ask || chosen == LeaveAction.Reply
        /* Withdrawing is its own route; a decision and a message are each their own too. */
        val path = when {
            chosen == LeaveAction.Cancel -> "/api/mobile/v1/leave/" + id + "/cancel"
            messaging -> "/api/mobile/v1/leave/" + id + "/message"
            else -> "/api/mobile/v1/leave/" + id + "/decision"
        }
        val body = when {
            chosen == LeaveAction.Cancel -> "{}"
            messaging -> leaveMessageBody(chosen, text)
            else -> leaveDecisionBody(chosen, text)
        }
        scope.launch {
            try {
                val response = session.call(path, "POST", body)
                when (response.status) {
                    200 -> {
                        text = ""
                        action = null
                        toast.showSnackbar(savedText)
                        attempt++
                    }
                    401 -> onSessionRejected()
                    403 -> actionError = R.string.mobile_access_denied
                    404 -> actionError = R.string.mobile_req_gone
                    409 -> {
                        /* Somebody moved it first: the answer is the record, not a retry. */
                        action = null
                        actionError = R.string.mobile_req_changed
                        attempt++
                    }
                    429 -> actionError = R.string.mobile_rate_limited
                    else -> actionError = R.string.mobile_req_failed
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                /* The write may have landed: read the record back instead of sending it twice. */
                actionError = R.string.mobile_req_lost
                attempt++
            } finally {
                busy = false
            }
        }
    }

    FiveHrScreenScaffold(topBar = {
        FiveHrTopBar(stringResource(R.string.mobile_leave_detail_title), onBack)
    }, bottomBar = {}, toastHostState = toast) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            val data = page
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
                val request = data.request
                val hr = data.canDecide || data.canAsk
                FiveCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(request.typeName.ifBlank { stringResource(R.string.leave_type) },
                                style = FiveHrTheme.textStyles.sectionTitle)
                            if (hr && request.employeeName != null) {
                                Text(request.employeeName, style = FiveHrTheme.textStyles.small,
                                    color = FiveHrTheme.colors.textQuiet)
                            }
                        }
                        FiveHrStatusDot(stringResource(leaveStatusLabel(request.status)),
                            leaveStatusTone(request.status))
                    }
                    Text(rangeText(request, dateLocale), style = FiveHrTheme.textStyles.itemTitle)
                    Text(fiveHrQuantityString(R.plurals.mobile_req_days, fiveHrDayQuantity(request.days),
                        daysLabel(request.days)),
                        style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
                    Text(stringResource(R.string.mobile_leave_detail_sent, dayText(request.sentAt, dateLocale)),
                        style = FiveHrTheme.textStyles.small)
                    if (request.decidedByName != null && request.decidedAt != null) {
                        Text(stringResource(R.string.mobile_leave_detail_decided_by,
                            request.decidedByName, dayText(request.decidedAt, dateLocale)),
                            style = FiveHrTheme.textStyles.small)
                    }
                    request.requestNote?.let { note ->
                        Text(stringResource(if (hr) R.string.mobile_leave_detail_employee_note
                            else R.string.mobile_leave_detail_your_note),
                            style = FiveHrTheme.textStyles.smallBold)
                        Text(note, style = FiveHrTheme.textStyles.body)
                    }
                    if (request.status == "rejected") {
                        Text(stringResource(R.string.mobile_leave_detail_reason),
                            style = FiveHrTheme.textStyles.smallBold)
                        Text(request.decisionNote ?: stringResource(R.string.mobile_leave_detail_no_reason),
                            style = FiveHrTheme.textStyles.body)
                    }
                }

                /* HR's question, and the reply that answers it: the thread with HR. */
                request.latestQuestion()?.let { question ->
                    FiveHrMessage(question.text,
                        if (request.status == "more_info") MessageTone.Attention else MessageTone.Info)
                    if (request.status == "more_info") {
                        Text(stringResource(if (data.canReply) R.string.mobile_leave_detail_waiting_you
                            else R.string.mobile_leave_detail_waiting_employee),
                            style = FiveHrTheme.textStyles.smallBold,
                            color = FiveHrTheme.colors.attentionInk)
                    }
                    request.latestReplyAfterQuestion()?.let { reply ->
                        FiveCard {
                            Text(stringResource(R.string.mobile_leave_detail_reply),
                                style = FiveHrTheme.textStyles.smallBold)
                            Text(reply.text, style = FiveHrTheme.textStyles.body)
                        }
                    }
                }
                if (request.status == "approved" && request.paid != null) {
                    Text(stringResource(if (request.paid) R.string.mobile_leave_detail_balance_used
                        else R.string.mobile_leave_detail_balance_kept),
                        style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
                }
                if (request.status == "rejected" || request.status == "cancelled") {
                    Text(stringResource(R.string.mobile_leave_detail_balance_kept),
                        style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
                }

                /* ACTIVITY, oldest first: sent, every question and reply, then the outcome. */
                FiveHrGroupedList(stringResource(R.string.mobile_leave_detail_activity)) {
                    FiveHrGroupRow(stringResource(R.string.mobile_leave_detail_event_sent),
                        subtitle = dayText(request.sentAt, dateLocale),
                        start = { ActivityMark() })
                    request.thread.forEachIndexed { index, entry ->
                        FiveHrGroupRow(
                            stringResource(if (entry.kind == "question") R.string.mobile_leave_detail_event_question
                                else R.string.mobile_leave_detail_event_reply),
                            subtitle = entry.text,
                            metadata = listOfNotNull(entry.actorName, entry.at?.let { dayText(it, dateLocale) })
                                .joinToString(" · ").ifBlank { null },
                            start = { ActivityMark() },
                            modifier = Modifier.testTag("mobile-leave-activity-$index"))
                    }
                    val outcome = when (request.status) {
                        "approved" -> R.string.mobile_leave_detail_event_approved
                        "rejected" -> R.string.mobile_leave_detail_event_rejected
                        "cancelled" -> R.string.mobile_leave_detail_event_cancelled
                        else -> 0
                    }
                    if (outcome != 0) {
                        FiveHrGroupRow(stringResource(outcome),
                            subtitle = if (request.status == "rejected") request.decisionNote else null,
                            metadata = request.decidedByName,
                            start = { ActivityMark() })
                    }
                }

                if (actionError != 0) {
                    Text(stringResource(actionError), color = FiveHrTheme.colors.failed,
                        style = FiveHrTheme.textStyles.small)
                }

                /* THE ACTIONS, one open at a time. A decision asks before it writes. */
                when (action) {
                    LeaveAction.Approve -> FiveHrInlineConfirm(
                        stringResource(R.string.mobile_leave_detail_confirm_approve),
                        stringResource(R.string.leave_approved),
                        stringResource(R.string.mobile_leave_detail_keep),
                        onKeep = { action = null },
                        onConfirm = { submit(LeaveAction.Approve) },
                        enabled = !busy,
                        disabledReason = if (busy) stringResource(R.string.mobile_leave_detail_sending) else null)
                    LeaveAction.Cancel -> FiveHrInlineConfirm(
                        stringResource(R.string.mobile_leave_detail_confirm_cancel),
                        stringResource(R.string.mobile_leave_detail_cancel),
                        stringResource(R.string.mobile_leave_detail_keep),
                        onKeep = { action = null },
                        onConfirm = { submit(LeaveAction.Cancel) },
                        enabled = !busy,
                        disabledReason = if (busy) stringResource(R.string.mobile_leave_detail_sending) else null)
                    LeaveAction.Decline, LeaveAction.Ask, LeaveAction.Reply -> FiveCard {
                        FiveHrTextareaField(
                            stringResource(when (action) {
                                LeaveAction.Decline -> R.string.mobile_leave_detail_note_label
                                LeaveAction.Ask -> R.string.mobile_leave_detail_question_label
                                else -> R.string.mobile_leave_detail_reply_label
                            }), text, { text = it })
                        if (busy) {
                            FivePrimaryButton(stringResource(R.string.mobile_leave_detail_sending), {},
                                enabled = false,
                                disabledReason = stringResource(R.string.mobile_leave_detail_sending),
                                status = ButtonFeedbackStatus.Busy)
                        } else {
                            FivePrimaryButton(stringResource(R.string.mobile_leave_detail_send),
                                { submit(checkNotNull(action)) },
                                modifier = Modifier.testTag("mobile-leave-send"))
                        }
                        FiveSecondaryButton(stringResource(R.string.mobile_leave_detail_keep),
                            { action = null; text = ""; actionError = 0 })
                    }
                    null -> {
                        val open = request.status == "pending" || request.status == "more_info"
                        if (open && data.canReply) {
                            FivePrimaryButton(stringResource(R.string.mobile_leave_detail_reply_action),
                                { action = LeaveAction.Reply; text = ""; actionError = 0 },
                                modifier = Modifier.testTag("mobile-leave-reply"))
                        }
                        if (open && data.canDecide) {
                            FivePrimaryButton(stringResource(R.string.mobile_leave_detail_approve),
                                { action = LeaveAction.Approve; actionError = 0 },
                                modifier = Modifier.testTag("mobile-leave-approve"))
                            FiveSecondaryButton(stringResource(R.string.mobile_leave_detail_decline),
                                { action = LeaveAction.Decline; text = ""; actionError = 0 })
                        }
                        if (open && data.canAsk) {
                            FiveSecondaryButton(stringResource(R.string.mobile_leave_detail_ask),
                                { action = LeaveAction.Ask; text = ""; actionError = 0 })
                        }
                        if (open && data.canCancel) {
                            FiveSecondaryButton(stringResource(R.string.mobile_leave_detail_cancel),
                                { action = LeaveAction.Cancel; actionError = 0 })
                        }
                    }
                }
                FiveSecondaryButton(stringResource(R.string.mobile_refresh_access), { attempt++ })
            }
        }
    }
}

@Composable
private fun ActivityMark() {
    Box(Modifier.size(28.dp).background(FiveHrTheme.colors.brandTint, FiveHrTheme.shapes.circle),
        contentAlignment = Alignment.Center) {
        FiveGlyph("check", Modifier.size(16.dp), FiveHrTheme.colors.brand)
    }
}

internal fun leaveStatusLabel(status: String): Int = when (status) {
    "pending" -> R.string.mobile_req_status_pending
    "more_info" -> R.string.mobile_leave_more_info
    "approved" -> R.string.leave_approved
    "rejected" -> R.string.leave_declined
    else -> R.string.mobile_leave_cancelled
}

@Composable
internal fun leaveStatusTone(status: String) = when (status) {
    "approved" -> FiveHrTheme.colors.done
    "rejected" -> FiveHrTheme.colors.failed
    "pending", "more_info" -> FiveHrTheme.colors.attention
    else -> FiveHrTheme.colors.textQuiet
}

/** "14 – 16 Sep" for one request, the same shape the web shows. */
internal fun rangeText(request: LeaveDetail, locale: Locale): String {
    val start = runCatching { LocalDate.parse(request.startDate) }.getOrNull() ?: return request.startDate
    val end = runCatching { LocalDate.parse(request.endDate) }.getOrNull() ?: return request.startDate
    val pattern = DateTimeFormatter.ofPattern("d MMM", locale)
    return if (start == end) start.format(pattern) else start.format(pattern) + " \u2013 " + end.format(pattern)
}

/** A stored day (YYYY-MM-DD) or a stored moment, as the Cairo day it happened on. */
internal fun dayText(value: String, locale: Locale): String {
    val date = runCatching { LocalDate.parse(value) }.getOrNull()
        ?: runCatching {
            Instant.parse(value).atZone(ZoneId.of("Africa/Cairo")).toLocalDate()
        }.getOrNull()
        ?: return value
    return date.format(DateTimeFormatter.ofPattern("d MMM uuuu", locale))
}
