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
 * Check-in help: what to do when a punch will not go through, and the way out when it still will
 * not — a correction the person asks for themselves. The open requests are read from the server,
 * so this page never claims "nothing is waiting" when it could not read.
 */
@Composable
internal fun MobileCheckinHelpScreen(api: AttendanceApi, workplace: String, onBack: () -> Unit,
    onSessionRejected: () -> Unit, onOpenRequests: () -> Unit, onAskCorrection: (String) -> Unit) {
    var requests by remember(workplace) { mutableStateOf<MyAttendanceRequests?>(null) }
    var unreadable by remember(workplace) { mutableStateOf(false) }
    var attempt by remember(workplace) { mutableIntStateOf(0) }
    val scroll = rememberScrollState()

    LaunchedEffect(workplace, attempt) {
        unreadable = false
        try {
            val response = api.myRequests()
            when (response.status) {
                200 -> requests = MyAttendanceRequests.parse(response.body, workplace)
                401 -> onSessionRejected()
                else -> unreadable = true
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            unreadable = true
        }
    }

    BackHandler { onBack() }
    FiveHrScreenScaffold(topBar = {
        FiveHrTopBar(stringResource(R.string.att2_help_title), onBack)
    }, bottomBar = {}, toastHostState = remember { SnackbarHostState() }) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).verticalScroll(scroll).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(stringResource(R.string.att2_help_intro), style = FiveHrTheme.textStyles.body)
            listOf(
                R.string.att2_help_step_location_title to R.string.att2_help_step_location_body,
                R.string.att2_help_step_place_title to R.string.att2_help_step_place_body,
                R.string.att2_help_step_qr_title to R.string.att2_help_step_qr_body,
                R.string.att2_help_step_face_title to R.string.att2_help_step_face_body,
            ).forEachIndexed { index, (title, body) ->
                FiveCard {
                    Text((index + 1).toString() + ". " + stringResource(title),
                        style = FiveHrTheme.textStyles.itemTitle)
                    Text(stringResource(body), style = FiveHrTheme.textStyles.small,
                        color = FiveHrTheme.colors.textQuiet)
                }
            }
            if (unreadable) {
                FiveHrMessage(stringResource(R.string.att2_help_requests_unreadable), MessageTone.Attention)
                FiveSecondaryButton(stringResource(R.string.mobile_refresh_access), { attempt++ })
            } else {
                val open = requests?.open ?: emptyList()
                if (open.isNotEmpty()) {
                    FiveHrGroupedList(stringResource(R.string.att2_requests_open)) {
                        open.forEach { request ->
                            FiveHrGroupRow(correctionLine(request), request.question ?: request.note,
                                onClick = onOpenRequests,
                                end = { FiveHrStatusDot(correctionStatusLabel(request.status),
                                    correctionStatusColour(request.status)) },
                                modifier = Modifier.testTag("att2-help-request-" + request.id))
                        }
                    }
                }
            }
            FivePrimaryButton(stringResource(R.string.att2_help_ask), { onAskCorrection("") },
                modifier = Modifier.fillMaxWidth())
            FiveSecondaryButton(stringResource(R.string.att2_help_open_requests), onOpenRequests,
                modifier = Modifier.fillMaxWidth())
        }
    }
}
