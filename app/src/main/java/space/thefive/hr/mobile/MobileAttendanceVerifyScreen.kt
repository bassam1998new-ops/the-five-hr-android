package space.thefive.hr.mobile

import androidx.activity.compose.BackHandler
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

/**
 * HR's verify queue: every correction still open in the workspace, whoever raised it, and whether
 * it is waiting on HR or on the employee's answer. Opening a row decides nothing; the decision is
 * its own sheet.
 */
@Composable
internal fun AttendanceVerifyScreen(api: AttendanceApi, workplace: String, onBack: () -> Unit,
    onSessionRejected: () -> Unit, onOpenDay: (String, String) -> Unit) {
    var queue by remember(workplace) { mutableStateOf<AttendanceVerifyQueue?>(null) }
    var attempt by remember(workplace) { mutableIntStateOf(0) }
    var loading by remember(workplace) { mutableStateOf(true) }
    var error by remember(workplace) { mutableIntStateOf(0) }
    var filter by remember(workplace) { mutableIntStateOf(0) }
    var deciding by remember(workplace) { mutableStateOf<AttendanceCorrection?>(null) }
    val scroll = rememberScrollState()

    LaunchedEffect(workplace, attempt) {
        loading = true
        error = 0
        try {
            val response = api.verifyQueue()
            when (response.status) {
                200 -> queue = AttendanceVerifyQueue.parse(response.body, workplace)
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

    BackHandler { onBack() }
    FiveHrScreenScaffold(topBar = {
        FiveHrTopBar(stringResource(R.string.att2_verify_title), onBack)
    }, bottomBar = {}, toastHostState = remember { SnackbarHostState() }) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).verticalScroll(scroll).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            val current = queue
            if (loading && current == null) {
                FiveHrStatePanel(StatePanelState.Loading, stringResource(R.string.mobile_connecting))
            } else if (error != 0) {
                FiveHrStatePanel(
                    if (error == R.string.mobile_access_denied) StatePanelState.NoAccess else StatePanelState.Error,
                    stringResource(error),
                    onRetry = if (error == R.string.mobile_access_denied) null else {{ attempt++ }})
            } else {
                val all = current?.requests ?: emptyList()
                val waiting = current?.waitingOnWorkspace ?: emptyList()
                val asked = current?.waitingOnEmployee ?: emptyList()
                FiveHrSegmentedControl(listOf(
                    stringResource(R.string.att2_verify_all) + " (" + all.size + ")",
                    stringResource(R.string.att2_verify_waiting_workspace) + " (" + waiting.size + ")",
                    stringResource(R.string.att2_verify_waiting_employee) + " (" + asked.size + ")"),
                    filter, { filter = it })
                val rows = when (filter) { 1 -> waiting; 2 -> asked; else -> all }
                if (rows.isEmpty()) {
                    FiveHrStatePanel(StatePanelState.Empty, stringResource(R.string.att2_verify_empty))
                } else {
                    FiveHrGroupedList(stringResource(R.string.att2_verify_title)) {
                        rows.forEach { request ->
                            FiveHrGroupRow(request.employeeName ?: stringResource(R.string.att2_someone),
                                correctionLine(request),
                                onClick = { deciding = request },
                                end = { FiveHrStatusDot(correctionStatusLabel(request.status),
                                    correctionStatusColour(request.status)) },
                                metadata = request.date?.let { dayHeading(it) },
                                modifier = Modifier.testTag("att2-verify-" + request.id))
                        }
                    }
                }
                if (rows.isNotEmpty()) {
                    Text(stringResource(R.string.att2_verify_open_day_hint), style = FiveHrTheme.textStyles.small,
                        color = FiveHrTheme.colors.textQuiet)
                    FiveSecondaryButton(stringResource(R.string.att2_verify_open_day), {
                        rows.firstOrNull()?.let { first ->
                            first.date?.let { onOpenDay(it, first.employeeId ?: "") }
                        }
                    }, modifier = Modifier.fillMaxWidth(), enabled = rows.firstOrNull()?.date != null,
                        disabledReason = stringResource(R.string.att2_verify_open_day_hint))
                }
                FiveSecondaryButton(stringResource(R.string.mobile_refresh_access), { attempt++ })
            }
        }
    }

    deciding?.let { request ->
        AttendanceDecisionSheet(api = api, workplace = workplace, request = request,
            onDismiss = { deciding = null },
            onDone = { deciding = null; attempt++ },
            onSessionRejected = onSessionRejected)
    }
}
