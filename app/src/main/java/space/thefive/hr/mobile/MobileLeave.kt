package space.thefive.hr.mobile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import org.json.JSONObject
import java.time.LocalDate
import space.thefive.hr.foundation.R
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

@Composable
internal fun MobileLeave(session: MobileSession, workspace: String,
    onBack: () -> Unit, onSessionRejected: () -> Unit) {
    var list by remember(workspace) { mutableStateOf<LeaveList?>(null) }
    var attempt by remember(workspace) { mutableIntStateOf(0) }
    var loading by remember(workspace) { mutableStateOf(true) }
    var error by remember(workspace) { mutableIntStateOf(0) }
    val dateLocale = fiveHrDateLocale()
    val toast = remember { SnackbarHostState() }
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
                                }) }, modifier = Modifier.semantics(mergeDescendants = true) {})
                        }
                    }
                    if(data.hasMore) Text(stringResource(R.string.mobile_leave_more), style = FiveHrTheme.textStyles.small)
                    FiveSecondaryButton(stringResource(R.string.mobile_refresh_access), { attempt++ })
                }
            }
        }
    }
}
