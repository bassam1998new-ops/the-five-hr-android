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
 * The office's own setup, as much of it as a phone can show: the space, its rooms and what each room
 * is for. Laying the office out (dragging rooms on the plan), adding rooms and publishing a layout
 * stay on the web: they need a canvas and a big screen, and this screen says so instead of offering
 * half a layout editor.
 */
@Composable
internal fun MobileWorkplaceSetupScreen(api: WorkplaceApi, workplace: String, onBack: () -> Unit,
    onSessionRejected: () -> Unit) {
    var office by remember(workplace) { mutableStateOf<OfficeFloor?>(null) }
    var attempt by remember(workplace) { mutableIntStateOf(0) }
    var loading by remember(workplace) { mutableStateOf(true) }
    var error by remember(workplace) { mutableIntStateOf(0) }
    val scroll = rememberScrollState()

    LaunchedEffect(workplace, attempt) {
        loading = true
        error = 0
        try {
            val response = api.office()
            when (response.status) {
                200 -> office = OfficeFloor.parse(response.body, workplace)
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
        FiveHrTopBar(stringResource(R.string.wp2_setup), onBack)
    }, bottomBar = {}, toastHostState = remember { SnackbarHostState() }) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).verticalScroll(scroll).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            val current = office
            if (loading && current == null) {
                FiveHrStatePanel(StatePanelState.Loading, stringResource(R.string.mobile_connecting))
            } else if (error != 0) {
                FiveHrStatePanel(
                    if (error == R.string.mobile_access_denied) StatePanelState.NoAccess else StatePanelState.Error,
                    stringResource(error),
                    onRetry = if (error == R.string.mobile_access_denied) null else {{ attempt++ }})
            } else if (current == null || !current.canSetup) {
                FiveHrStatePanel(StatePanelState.NoAccess, stringResource(R.string.mobile_access_denied))
            } else {
                FiveCard {
                    Text(current.spaceName ?: stringResource(R.string.wp2_setup), style = FiveHrTheme.textStyles.itemTitle)
                    Text(stringResource(R.string.wp2_setup_room_count, current.rooms.size.toString()),
                        style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
                    Text(stringResource(if (current.hasLayout) R.string.wp2_setup_published
                    else R.string.wp2_setup_unpublished), style = FiveHrTheme.textStyles.small,
                        color = FiveHrTheme.colors.textQuiet)
                }
                if (current.rooms.isEmpty()) {
                    FiveHrStatePanel(StatePanelState.Empty, stringResource(R.string.mobile_workplace_no_rooms))
                } else {
                    FiveHrGroupedList(stringResource(R.string.wp2_rooms)) {
                        current.rooms.forEach { room ->
                            FiveHrGroupRow(room.name, room.description.ifBlank { kindLabel(room.kind) },
                                metadata = stringResource(R.string.wp2_room_capacity, room.capacity.toString()),
                                end = if (room.restricted) {
                                    { FiveHrStatusDot(stringResource(R.string.wp2_room_restricted),
                                        FiveHrTheme.colors.attention) }
                                } else null,
                                modifier = Modifier.testTag("wp2-setup-room-" + room.id))
                        }
                    }
                }
                FiveHrMessage(stringResource(R.string.wp2_setup_web_note))
                FiveSecondaryButton(stringResource(R.string.mobile_refresh_access), { attempt++ })
            }
        }
    }
}
