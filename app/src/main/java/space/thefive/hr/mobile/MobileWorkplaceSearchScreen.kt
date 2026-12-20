package space.thefive.hr.mobile

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import space.thefive.hr.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrTheme

/**
 * Find a person or a room in the office, and open a recording when the office keeps one.
 *
 * A recording plays in the phone's browser: the app carries no player, and a half-built player that
 * shows a black rectangle would be worse than handing the file to something that can play it.
 */
@Composable
internal fun MobileWorkplaceSearchScreen(api: WorkplaceApi, workplace: String, onBack: () -> Unit,
    onSessionRejected: () -> Unit) {
    var office by remember(workplace) { mutableStateOf<OfficeFloor?>(null) }
    var attempt by remember(workplace) { mutableIntStateOf(0) }
    var loading by remember(workplace) { mutableStateOf(true) }
    var error by remember(workplace) { mutableIntStateOf(0) }
    var query by remember(workplace) { mutableStateOf("") }
    var tab by remember(workplace) { mutableIntStateOf(0) }
    var openRoom by remember(workplace) { mutableStateOf<FloorRoom?>(null) }
    val scroll = rememberScrollState()
    val context = LocalContext.current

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
        FiveHrTopBar(stringResource(R.string.wp2_search), onBack)
    }, bottomBar = {}, toastHostState = remember { SnackbarHostState() }) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).verticalScroll(scroll).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            FiveField(stringResource(R.string.wp2_search), query, { query = it },
                hint = stringResource(R.string.wp2_search_hint))
            val current = office
            if (loading && current == null) {
                FiveHrStatePanel(StatePanelState.Loading, stringResource(R.string.mobile_connecting))
            } else if (error != 0) {
                FiveHrStatePanel(
                    if (error == R.string.mobile_access_denied) StatePanelState.NoAccess else StatePanelState.Error,
                    stringResource(error),
                    onRetry = if (error == R.string.mobile_access_denied) null else {{ attempt++ }})
            } else if (current == null || !current.visible) {
                FiveHrStatePanel(StatePanelState.NoAccess, stringResource(officeReason(current?.reason)))
            } else {
                FiveHrSegmentedControl(listOf(stringResource(R.string.wp2_people),
                    stringResource(R.string.wp2_rooms), stringResource(R.string.wp2_recordings)), tab, { tab = it })
                val needle = query.trim()
                when (tab) {
                    1 -> {
                        val rooms = current.rooms.filter {
                            needle.isBlank() || it.name.contains(needle, true) ||
                                it.description.contains(needle, true)
                        }
                        if (rooms.isEmpty()) {
                            FiveHrStatePanel(StatePanelState.Empty, stringResource(R.string.wp2_no_rooms_match))
                        } else FiveHrGroupedList(stringResource(R.string.wp2_rooms)) {
                            rooms.forEach { room ->
                                FiveHrGroupRow(room.name, room.description.ifBlank { kindLabel(room.kind) },
                                    onClick = { openRoom = room },
                                    modifier = Modifier.testTag("wp2-search-room-" + room.id))
                            }
                        }
                    }
                    2 -> {
                        val recordings = current.recordings.filter {
                            needle.isBlank() || it.title.contains(needle, true) ||
                                (it.room ?: "").contains(needle, true)
                        }
                        if (recordings.isEmpty()) {
                            FiveHrStatePanel(StatePanelState.Empty, stringResource(R.string.wp2_no_recordings))
                        } else FiveHrGroupedList(stringResource(R.string.wp2_recordings)) {
                            recordings.forEach { recording ->
                                FiveHrGroupRow(recording.title, recording.room,
                                    onClick = if (recording.url != null) ({ runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(recording.url)))
                                    } }) else null,
                                    metadata = recording.at,
                                    end = if (recording.url != null) {
                                        { FiveGlyph("chevron", tint = FiveHrTheme.colors.textQuiet) }
                                    } else null,
                                    modifier = Modifier.testTag("wp2-recording-" + recording.id))
                            }
                        }
                        Text(stringResource(R.string.wp2_recording_hint), style = FiveHrTheme.textStyles.small,
                            color = FiveHrTheme.colors.textQuiet)
                    }
                    else -> {
                        val people = current.directory.filter {
                            needle.isBlank() || it.name.contains(needle, true)
                        }
                        if (people.isEmpty()) {
                            FiveHrStatePanel(StatePanelState.Empty, stringResource(R.string.wp2_no_people_match))
                        } else FiveHrGroupedList(stringResource(R.string.wp2_people)) {
                            people.forEach { person ->
                                FiveHrGroupRow(person.name,
                                    person.position ?: person.roomId?.let { id ->
                                        current.rooms.firstOrNull { it.id == id }?.name
                                    },
                                    start = { FiveHrAvatar(person.name, 36.dp) },
                                    end = if (current.presenceLive && person.available) {
                                        { FiveHrStatusDot(stringResource(R.string.wp2_available),
                                            FiveHrTheme.colors.done) }
                                    } else null,
                                    modifier = Modifier.testTag("wp2-person-" + person.employeeId))
                            }
                        }
                        if (!current.presenceLive) {
                            Text(stringResource(R.string.wp2_presence_offline),
                                style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
                        }
                    }
                }
            }
        }
    }

    openRoom?.let { room ->
        FiveHrBottomSheet(room.name, { openRoom = null }) {
            if (room.description.isNotBlank()) Text(room.description, style = FiveHrTheme.textStyles.body)
            Text(kindLabel(room.kind), style = FiveHrTheme.textStyles.smallBold,
                color = FiveHrTheme.colors.brand)
            Text(stringResource(if (room.restricted) R.string.wp2_room_restricted else R.string.wp2_room_open),
                style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
            FiveSecondaryButton(stringResource(R.string.att_cancel), { openRoom = null },
                modifier = Modifier.fillMaxWidth())
        }
    }
}
