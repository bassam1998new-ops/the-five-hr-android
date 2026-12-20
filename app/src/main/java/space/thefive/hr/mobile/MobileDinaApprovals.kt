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

/* DINA'S APPROVALS, WITH THE THREE DECISIONS ON THEM.
 *
 * The phone used to show these three lists and nothing else. The web's page
 * (components/ai/dina-workspace/approvals-view.tsx) lets the person confirm a waiting change,
 * decline it, or ask for more before deciding — and the confirm is what makes the change happen, so
 * a list without it was a list of things the person could not act on.
 *
 * The three lists are the server's own (`/approvals`, the route the phone already read): Waiting,
 * To check, History. Only a waiting request opens a decision, and only when the saved run still
 * offers it (`canConfirm`) — AI-001: nothing writes without a confirm, and never on a stale
 * proposal.
 */
@Composable
internal fun MobileDinaApprovals(session: MobileSession, workspace: String, userId: String,
    onBack: () -> Unit, onOpen: (String) -> Unit, onSessionRejected: () -> Unit) {
    var lists by remember(workspace, userId) { mutableStateOf<ApprovalLists?>(null) }
    var attempt by remember(workspace, userId) { mutableIntStateOf(0) }
    var tab by remember(workspace, userId) { mutableIntStateOf(0) }
    var loading by remember(workspace, userId) { mutableStateOf(true) }
    var error by remember(workspace, userId) { mutableIntStateOf(0) }
    val toast = remember { SnackbarHostState() }
    val dateLocale = fiveHrDateLocale()

    LaunchedEffect(workspace, userId, attempt) {
        loading = lists == null
        error = 0
        try {
            val response = session.call("/api/mobile/v1/approvals")
            when (response.status) {
                200 -> lists = ApprovalLists.parse(response.body, workspace, userId)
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
        FiveHrTopBar(stringResource(R.string.mobile_appr_title), onBack)
    }, bottomBar = {}, toastHostState = toast) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(stringResource(R.string.mobile_appr_sub), style = FiveHrTheme.textStyles.small,
                color = FiveHrTheme.colors.textQuiet)
            val data = lists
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
                FiveHrSegmentedControl(listOf(
                    stringResource(R.string.approval_waiting),
                    stringResource(R.string.approval_to_check),
                    stringResource(R.string.leave_history),
                ), tab) { tab = it }
                val rows = data.buckets[tab]
                if (rows.isEmpty()) {
                    FiveHrStatePanel(StatePanelState.Zero, stringResource(R.string.mobile_approval_empty))
                } else {
                    FiveHrGroupedList {
                        rows.forEach { row ->
                            val waiting = tab == 0
                            FiveHrGroupRow(
                                title = row.action.replace('_', ' '),
                                subtitle = listOfNotNull(
                                    formatPickerDate(requestInstant(row.requestedAt) ?: 0L, dateLocale),
                                    stringResource(riskLabel(row.risk)),
                                ).joinToString(" · "),
                                end = {
                                    Column(horizontalAlignment = Alignment.End) {
                                        FiveHrStatusDot(stringResource(approvalStatusLabel(row.status)),
                                            approvalTone(row.status))
                                        row.check?.let {
                                            Text(stringResource(approvalStatusLabel(it)),
                                                style = FiveHrTheme.textStyles.small)
                                        }
                                    }
                                },
                                onClick = if (waiting) {
                                    { onOpen(row.id) }
                                } else null,
                                modifier = Modifier.testTag("mobile-approval-" + row.id),
                            )
                        }
                    }
                    if (tab == 0) {
                        Text(stringResource(R.string.mobile_appr_waiting_hint),
                            style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
                    }
                }
                Text(stringResource(R.string.mobile_approval_limit), style = FiveHrTheme.textStyles.small,
                    color = FiveHrTheme.colors.textQuiet)
                FiveSecondaryButton(stringResource(R.string.mobile_refresh_access), { attempt++ })
            }
        }
    }
}

/* ONE APPROVAL, AND WHAT IT WOULD CHANGE. */
@Composable
internal fun MobileDinaApproval(session: MobileSession, workspace: String, userId: String, id: String,
    onBack: () -> Unit, onDecided: () -> Unit, onSessionRejected: () -> Unit) {
    var approval by remember(workspace, id) { mutableStateOf<DinaApproval?>(null) }
    var attempt by remember(workspace, id) { mutableIntStateOf(0) }
    var loading by remember(workspace, id) { mutableStateOf(true) }
    var error by remember(workspace, id) { mutableIntStateOf(0) }
    var action by remember(id) { mutableStateOf<ApprovalAction?>(null) }
    var text by remember(id) { mutableStateOf("") }
    var busy by remember(id) { mutableStateOf(false) }
    var actionError by remember(id) { mutableIntStateOf(0) }
    val toast = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val dateLocale = fiveHrDateLocale()
    /* Resolved at composition, so the write below can report it without a composable call. */
    val savedText = stringResource(R.string.mobile_appr_saved)

    LaunchedEffect(workspace, id, attempt) {
        loading = approval == null
        error = 0
        try {
            val response = session.call("/api/mobile/v1/approvals/" + id)
            when (response.status) {
                200 -> approval = DinaApproval.parse(response.body, workspace, userId)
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

    fun submit(chosen: ApprovalAction) {
        if (busy) return
        val problem = approvalActionError(chosen, text)
        if (problem != 0) {
            actionError = problem
            return
        }
        busy = true
        actionError = 0
        val body = approvalDecisionBody(chosen, text)
        scope.launch {
            try {
                when (session.call("/api/mobile/v1/approvals/" + id + "/decision", "POST", body).status) {
                    200 -> {
                        text = ""
                        action = null
                        toast.showSnackbar(savedText)
                        onDecided()
                    }
                    401 -> onSessionRejected()
                    403 -> actionError = R.string.mobile_access_denied
                    404 -> actionError = R.string.mobile_req_gone
                    409 -> {
                        actionError = R.string.mobile_appr_stale
                        attempt++
                    }
                    429 -> actionError = R.string.mobile_rate_limited
                    else -> actionError = R.string.mobile_appr_failed
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                /* The decision may have landed: read the record back instead of sending it twice. */
                actionError = R.string.mobile_req_lost
                attempt++
            } finally {
                busy = false
            }
        }
    }

    FiveHrScreenScaffold(topBar = {
        FiveHrTopBar(stringResource(R.string.mobile_appr_one_title), onBack)
    }, bottomBar = {}, toastHostState = toast) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            val data = approval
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
                    Text(data.action.replace('_', ' '), style = FiveHrTheme.textStyles.sectionTitle)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        FiveHrStatusDot(stringResource(riskLabel(data.risk)), riskTone(data.risk))
                        Text(formatPickerDate(requestInstant(data.requestedAt) ?: 0L, dateLocale),
                            style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
                    }
                    data.summary?.let { Text(it, style = FiveHrTheme.textStyles.body) }
                }
                if (data.changes.isNotEmpty()) {
                    FiveHrGroupedList(stringResource(R.string.mobile_appr_changes)) {
                        data.changes.forEachIndexed { index, change ->
                            FiveHrGroupRow(
                                change.field,
                                subtitle = stringResource(R.string.mobile_appr_before) + ": " + change.before,
                                metadata = stringResource(R.string.mobile_appr_after) + ": " + change.after,
                                modifier = Modifier.testTag("mobile-approval-change-$index"),
                            )
                        }
                    }
                }
                data.consequences?.let {
                    FiveHrMessage(it, MessageTone.Attention)
                }
                if (actionError != 0) {
                    Text(stringResource(actionError), color = FiveHrTheme.colors.failed,
                        style = FiveHrTheme.textStyles.small)
                }
                when (action) {
                    ApprovalAction.Approve -> FiveHrInlineConfirm(
                        stringResource(R.string.mobile_appr_confirm_approve),
                        stringResource(R.string.mobile_appr_approve),
                        stringResource(R.string.mobile_leave_detail_keep),
                        onKeep = { action = null },
                        onConfirm = { submit(ApprovalAction.Approve) },
                        enabled = !busy,
                        disabledReason = if (busy) stringResource(R.string.mobile_leave_detail_sending) else null)
                    ApprovalAction.Decline, ApprovalAction.Ask -> FiveCard {
                        FiveHrTextareaField(
                            stringResource(if (action == ApprovalAction.Decline) R.string.mobile_leave_detail_note_label
                            else R.string.mobile_appr_ask_label),
                            text, { text = it })
                        if (busy) {
                            FivePrimaryButton(stringResource(R.string.mobile_leave_detail_sending), {},
                                enabled = false,
                                disabledReason = stringResource(R.string.mobile_leave_detail_sending),
                                status = ButtonFeedbackStatus.Busy)
                        } else {
                            FivePrimaryButton(
                                stringResource(if (action == ApprovalAction.Decline) R.string.mobile_appr_decline
                                else R.string.mobile_appr_ask),
                                { submit(checkNotNull(action)) },
                                modifier = Modifier.testTag("mobile-approval-send"))
                        }
                        FiveSecondaryButton(stringResource(R.string.mobile_leave_detail_keep),
                            { action = null; text = ""; actionError = 0 })
                    }
                    null -> {
                        if (data.canConfirm) {
                            FivePrimaryButton(stringResource(R.string.mobile_appr_approve),
                                { action = ApprovalAction.Approve; actionError = 0 },
                                modifier = Modifier.testTag("mobile-approval-approve"))
                            FiveSecondaryButton(stringResource(R.string.mobile_appr_decline),
                                { action = ApprovalAction.Decline; text = ""; actionError = 0 })
                            FiveSecondaryButton(stringResource(R.string.mobile_appr_ask),
                                { action = ApprovalAction.Ask; text = ""; actionError = 0 })
                        } else {
                            FiveHrMessage(stringResource(R.string.mobile_appr_stale))
                        }
                    }
                }
                FiveSecondaryButton(stringResource(R.string.mobile_refresh_access), { attempt++ })
            }
        }
    }
}

private fun riskLabel(risk: String): Int = when (risk) {
    "critical" -> R.string.mobile_approval_critical
    "high_impact" -> R.string.mobile_approval_high
    else -> R.string.mobile_approval_standard
}

@Composable
private fun riskTone(risk: String) = when (risk) {
    "critical" -> FiveHrTheme.colors.failed
    "high_impact" -> FiveHrTheme.colors.attention
    else -> FiveHrTheme.colors.textQuiet
}

internal fun approvalStatusLabel(status: String): Int = when (status) {
    "waiting" -> R.string.approval_waiting
    "result_unknown" -> R.string.mobile_approval_unknown
    "needs_review" -> R.string.approval_to_check
    "approved" -> R.string.leave_approved
    "declined" -> R.string.leave_declined
    "expired" -> R.string.mobile_approval_expired
    "cancelled" -> R.string.mobile_leave_cancelled
    "verified" -> R.string.mobile_approval_verified
    "in_progress" -> R.string.mobile_approval_progress
    "checked_by_hand" -> R.string.mobile_approval_hand
    else -> R.string.mobile_approval_unknown
}

@Composable
internal fun approvalTone(status: String) = when (status) {
    "approved", "verified" -> FiveHrTheme.colors.done
    "declined", "expired" -> FiveHrTheme.colors.failed
    "waiting", "needs_review", "result_unknown" -> FiveHrTheme.colors.attention
    else -> FiveHrTheme.colors.textQuiet
}
