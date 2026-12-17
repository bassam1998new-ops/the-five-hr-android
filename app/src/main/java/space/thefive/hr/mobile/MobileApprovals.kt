package space.thefive.hr.mobile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import org.json.JSONObject
import java.time.Instant
import space.thefive.hr.foundation.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrTheme

internal data class ApprovalSummary(val id: String, val action: String, val risk: String,
    val requestedAt: String, val status: String, val check: String?)
internal data class ApprovalLists(val buckets: List<List<ApprovalSummary>>) {
    companion object {
        fun parse(body: String, org: String, user: String): ApprovalLists {
            val json = JSONObject(body)
            require(json.getString("orgId") == org && json.getString("userId") == user)
            require(json.getInt("limit") == 15)
            val buckets = listOf("waiting", "toCheck", "history").map { bucket ->
                val rows = json.getJSONArray(bucket)
                require(rows.length() <= 15)
                (0 until rows.length()).map { i ->
                    val r = rows.getJSONObject(i)
                    val id = r.getString("id")
                    val action = r.getString("action")
                    val risk = r.getString("risk")
                    val date = r.getString("requestedAt")
                    require(id.isNotBlank() && action.matches(Regex("[a-zA-Z0-9_.-]{1,100}")))
                    require(risk in listOf("standard", "high_impact", "critical"))
                    Instant.parse(date)
                    val status = when(bucket) {
                        "waiting" -> "waiting"
                        "toCheck" -> r.getString("reason").also { require(it in listOf("result_unknown","needs_review")) }
                        else -> r.getString("outcome").also { require(it in listOf("approved","declined","expired","cancelled")) }
                    }
                    val check = if(bucket == "history" && !r.isNull("check")) r.getString("check") else null
                    require(check == null || (status == "approved" && check in listOf("verified","in_progress","unknown","checked_by_hand")))
                    ApprovalSummary(id, action, risk, date, status, check)
                }
            }
            val ids = buckets.flatten().map { it.id }
            require(ids.distinct().size == ids.size)
            return ApprovalLists(buckets)
        }
    }
}

private fun statusLabel(value: String): Int = when(value) {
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
internal fun MobileApprovals(session: MobileSession, workplace: String, userId: String,
    onBack: () -> Unit, onSessionRejected: () -> Unit) {
    var data by remember(workplace, userId) { mutableStateOf<ApprovalLists?>(null) }
    var attempt by remember(workplace, userId) { mutableIntStateOf(0) }
    var tab by remember(workplace, userId) { mutableIntStateOf(0) }
    var loading by remember(workplace, userId) { mutableStateOf(true) }
    var error by remember(workplace, userId) { mutableIntStateOf(0) }
    val dateLocale = fiveHrDateLocale()
    val toast = remember { SnackbarHostState() }
    LaunchedEffect(workplace, userId, attempt) {
        data = null; error = 0; loading = true
        try {
            val response = session.approvals()
            when(response.status) {
                200 -> data = ApprovalLists.parse(response.body, workplace, userId)
                401 -> onSessionRejected()
                403 -> error = R.string.mobile_access_denied
                429 -> error = R.string.mobile_rate_limited
                else -> error = R.string.mobile_unavailable
            }
        } catch(e: CancellationException) { throw e }
        catch(_: Exception) { error = R.string.mobile_unavailable }
        finally { loading = false }
    }
    val pendingLabel = stringResource(R.string.approval_waiting)
    BackHandler { onBack() }
    FiveHrScreenScaffold(topBar = { FiveHrTopBar(stringResource(R.string.approval_title), onBack) {
        data?.buckets?.firstOrNull()?.size?.takeIf { it > 0 }?.let { count ->
            Badge(containerColor = FiveHrTheme.colors.brand, contentColor = FiveHrTheme.colors.surface) {
                Text(if (count == 15) "15+" else count.toString(), modifier = Modifier.padding(horizontal = 4.dp).semantics { contentDescription = pendingLabel })
            }
        }
    } },
        bottomBar = {}, toastHostState = toast) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(stringResource(R.string.mobile_approvals_read_only), style = FiveHrTheme.textStyles.small)
            if(loading) {
                FiveHrStatePanel(StatePanelState.Loading, stringResource(R.string.mobile_connecting))
            } else if(error != 0) {
                FiveHrStatePanel(if(error == R.string.mobile_access_denied) StatePanelState.NoAccess else StatePanelState.Error,
                    stringResource(error), onRetry = if(error != R.string.mobile_access_denied) {{attempt++}} else null)
            } else data?.let { lists ->
                FiveHrSegmentedControl(listOf(stringResource(R.string.approval_waiting),stringResource(R.string.approval_to_check),
                    stringResource(R.string.leave_history)),tab){tab=it}
                val rows = lists.buckets[tab]
                if(rows.isEmpty()) FiveHrStatePanel(StatePanelState.Zero, stringResource(R.string.mobile_approval_empty))
                else FiveHrGroupedList {
                    rows.forEach { row ->
                        val risk = when(row.risk) {
                            "critical" -> R.string.mobile_approval_critical
                            "high_impact" -> R.string.mobile_approval_high
                            else -> R.string.mobile_approval_standard
                        }
                        // Stable server action identifier, not model-generated description.
                        FiveHrGroupRow(row.action.replace('_',' '),
                            formatPickerDate(Instant.parse(row.requestedAt).toEpochMilli(), dateLocale) + " / " + stringResource(risk),
                            end = { Column {
                                FiveHrStatusDot(stringResource(statusLabel(row.status)), when(row.status) {
                                    "approved" -> FiveHrTheme.colors.done
                                    "declined" -> FiveHrTheme.colors.failed
                                    "waiting", "needs_review", "result_unknown" -> FiveHrTheme.colors.attention
                                    else -> FiveHrTheme.colors.textQuiet
                                })
                                if(row.check != null) Text(stringResource(statusLabel(row.check)),style=FiveHrTheme.textStyles.small)
                            } })
                    }
                }
                Text(stringResource(R.string.mobile_approval_limit),style=FiveHrTheme.textStyles.small)
                FiveSecondaryButton(stringResource(R.string.mobile_refresh_access), { attempt++ })
            }
        }
    }
}
