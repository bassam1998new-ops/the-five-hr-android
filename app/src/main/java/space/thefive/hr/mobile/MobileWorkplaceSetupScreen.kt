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
import kotlinx.coroutines.launch
import space.thefive.hr.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrTheme

/**
 * Office setup on the phone: a room added or changed, where it sits on the floor, what it is for and
 * how many it seats, then the floor published. The phone's version of the web's canvas is a room at a
 * time with its place and size as numbers and nudges: on a phone a drag-handle canvas fights the
 * thumb, and the numbers say exactly where the room will be.
 *
 * Recordings are listed here too, and open in the browser, which can play them.
 */
@Composable
internal fun MobileWorkplaceSetupScreen(api: WorkplaceApi, workplace: String, onBack: () -> Unit,
    onSessionRejected: () -> Unit) {
    var office by remember(workplace) { mutableStateOf<OfficeFloor?>(null) }
    var recordings by remember(workplace) { mutableStateOf<List<OfficeRecording>?>(null) }
    var attempt by remember(workplace) { mutableIntStateOf(0) }
    var loading by remember(workplace) { mutableStateOf(true) }
    var error by remember(workplace) { mutableIntStateOf(0) }
    var editing by remember(workplace) { mutableStateOf<FloorRoom?>(null) }
    var adding by remember(workplace) { mutableStateOf(false) }
    var publishing by remember(workplace) { mutableStateOf(false) }
    var publishFailure by remember(workplace) { mutableIntStateOf(0) }
    val scroll = rememberScrollState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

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
            val list = api.recordings(null)
            if (list.status == 200) {
                recordings = runCatching { OfficeFloor.parse(list.body, workplace).recordings }.getOrNull()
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
                    Text(fiveHrQuantityString(R.plurals.wp2_setup_room_count,
                        current.rooms.size, current.rooms.size.toString()),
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
                                onClick = { editing = room },
                                metadata = stringResource(R.string.wp2_room_place,
                                    room.x.toString(), room.y.toString(), room.width.toString(),
                                    room.height.toString()),
                                end = if (room.restricted) {
                                    { FiveHrStatusDot(stringResource(R.string.wp2_room_restricted),
                                        FiveHrTheme.colors.attention) }
                                } else null,
                                modifier = Modifier.testTag("wp2-setup-room-" + room.id))
                        }
                    }
                }
                FivePrimaryButton(stringResource(R.string.wp2_room_add), { adding = true },
                    modifier = Modifier.fillMaxWidth())
                if (current.rooms.isNotEmpty()) {
                    if (publishFailure != 0) {
                        Text(stringResource(publishFailure), color = FiveHrTheme.colors.failed,
                            style = FiveHrTheme.textStyles.small)
                    }
                    FiveSecondaryButton(stringResource(R.string.wp2_layout_publish), {
                        if (!publishing) {
                            publishing = true
                            publishFailure = 0
                            val width = maxOf(current.floorWidth, current.rooms.maxOf { it.x + it.width })
                            val height = maxOf(current.floorHeight, current.rooms.maxOf { it.y + it.height })
                            scope.launch {
                                try {
                                    val response = api.publishLayout(layoutBody(width, height, current.rooms))
                                    when (response.status) {
                                        200, 201, 204 -> attempt++
                                        401 -> onSessionRejected()
                                        403 -> publishFailure = R.string.mobile_access_denied
                                        else -> publishFailure = R.string.att2_save_failed
                                    }
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (_: Exception) {
                                    publishFailure = R.string.att2_save_failed
                                } finally {
                                    publishing = false
                                }
                            }
                        }
                    }, modifier = Modifier.fillMaxWidth(), enabled = !publishing,
                        status = if (publishing) ButtonFeedbackStatus.Busy else ButtonFeedbackStatus.Idle)
                    Text(stringResource(R.string.wp2_layout_publish_hint), style = FiveHrTheme.textStyles.small,
                        color = FiveHrTheme.colors.textQuiet)
                }
                val rows = recordings ?: emptyList()
                if (rows.isEmpty()) {
                    FiveHrStatePanel(StatePanelState.Empty, stringResource(R.string.wp2_no_recordings))
                } else {
                    FiveHrGroupedList(stringResource(R.string.wp2_recordings)) {
                        rows.forEach { recording ->
                            FiveHrGroupRow(recording.title, recording.room,
                                onClick = if (recording.url != null) ({ runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(recording.url)))
                                } }) else null,
                                metadata = recording.at,
                                modifier = Modifier.testTag("wp2-setup-recording-" + recording.id))
                        }
                    }
                    Text(stringResource(R.string.wp2_recording_hint), style = FiveHrTheme.textStyles.small,
                        color = FiveHrTheme.colors.textQuiet)
                }
                FiveSecondaryButton(stringResource(R.string.mobile_refresh_access), { attempt++ })
            }
        }
    }

    if (adding || editing != null) {
        RoomEditorSheet(api = api, workplace = workplace, room = editing, office = office,
            onDismiss = { adding = false; editing = null },
            onSaved = { adding = false; editing = null; attempt++ },
            onSessionRejected = onSessionRejected)
    }
}

@Composable
private fun RoomEditorSheet(api: WorkplaceApi, workplace: String, room: FloorRoom?, office: OfficeFloor?,
    onDismiss: () -> Unit, onSaved: () -> Unit, onSessionRejected: () -> Unit) {
    var name by remember(room?.id) { mutableStateOf(room?.name ?: "") }
    var description by remember(room?.id) { mutableStateOf(room?.description ?: "") }
    var kind by remember(room?.id) { mutableIntStateOf(listOf("meeting", "focus", "lounge", "open")
        .indexOf(room?.kind ?: "meeting").coerceAtLeast(0)) }
    var privacy by remember(room?.id) { mutableIntStateOf(if (room?.restricted == true) 1 else 0) }
    var capacity by remember(room?.id) { mutableStateOf((room?.capacity ?: 4).toString()) }
    var x by remember(room?.id) { mutableIntStateOf(room?.x ?: 40) }
    var y by remember(room?.id) { mutableIntStateOf(room?.y ?: 40) }
    var width by remember(room?.id) { mutableIntStateOf(room?.width?.takeIf { it > 0 } ?: 180) }
    var height by remember(room?.id) { mutableIntStateOf(room?.height?.takeIf { it > 0 } ?: 120) }
    var busy by remember { mutableStateOf(false) }
    var failure by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val capacityValue = capacity.toIntOrNull()
    val kinds = listOf(stringResource(R.string.mobile_workplace_kind_meeting),
        stringResource(R.string.mobile_workplace_kind_focus),
        stringResource(R.string.mobile_workplace_kind_lounge),
        stringResource(R.string.mobile_workplace_kind_open))
    val privacies = listOf(stringResource(R.string.wp2_room_open), stringResource(R.string.wp2_room_restricted))

    FiveHrBottomSheet(stringResource(if (room == null) R.string.wp2_room_add else R.string.wp2_room_edit),
        onDismiss) {
        FiveField(stringResource(R.string.wp2_room_name), name, { name = it.take(60) })
        FiveHrTextareaField(stringResource(R.string.wp2_room_purpose), description,
            { description = it.take(160) }, maxLines = 3)
        FiveHrSegmentedControl(kinds, kind, { kind = it })
        FiveHrSegmentedControl(privacies, privacy, { privacy = it })
        FiveField(stringResource(R.string.wp2_room_capacity_field), capacity,
            { capacity = it.filter { c -> c.isDigit() }.take(3) },
            error = if (capacityValue != null && capacityValue in 1..200) null
            else stringResource(R.string.wp2_room_capacity_invalid))
        Text(stringResource(R.string.wp2_room_place_field), style = FiveHrTheme.textStyles.smallBold)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Nudge(stringResource(R.string.wp2_room_left), { x = (x - 20).coerceAtLeast(0) }, Modifier.weight(1f))
            Nudge(stringResource(R.string.wp2_room_right), { x += 20 }, Modifier.weight(1f))
            Nudge(stringResource(R.string.wp2_room_up), { y = (y - 20).coerceAtLeast(0) }, Modifier.weight(1f))
            Nudge(stringResource(R.string.wp2_room_down), { y += 20 }, Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Nudge(stringResource(R.string.wp2_room_narrower), { width = (width - 20).coerceAtLeast(60) }, Modifier.weight(1f))
            Nudge(stringResource(R.string.wp2_room_wider), { width += 20 }, Modifier.weight(1f))
            Nudge(stringResource(R.string.wp2_room_shorter), { height = (height - 20).coerceAtLeast(60) }, Modifier.weight(1f))
            Nudge(stringResource(R.string.wp2_room_taller), { height += 20 }, Modifier.weight(1f))
        }
        Text(stringResource(R.string.wp2_room_place_value, x.toString(), y.toString(),
            width.toString(), height.toString()), style = FiveHrTheme.textStyles.small,
            color = FiveHrTheme.colors.textQuiet)
        if (office != null && office.hasLayout) {
            Text(stringResource(R.string.wp2_room_on_floor, office.floorWidth.toString(),
                office.floorHeight.toString()), style = FiveHrTheme.textStyles.small,
                color = FiveHrTheme.colors.textQuiet)
        }
        if (failure != 0) Text(stringResource(failure), color = FiveHrTheme.colors.failed,
            style = FiveHrTheme.textStyles.small)
        FivePrimaryButton(stringResource(R.string.att2_save), {
            if (!busy) {
                busy = true
                failure = 0
                scope.launch {
                    try {
                        val response = api.saveRoom(roomBody(room?.id, name, description,
                            listOf("meeting", "focus", "lounge", "open")[kind], if (privacy == 1) "restricted" else "open",
                            capacityValue ?: 0, x, y, width, height))
                        when (response.status) {
                            200, 201 -> onSaved()
                            401 -> onSessionRejected()
                            403 -> failure = R.string.mobile_access_denied
                            409 -> failure = R.string.wp2_room_name_taken
                            else -> failure = R.string.att2_save_failed
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        failure = R.string.att2_save_failed
                    } finally {
                        busy = false
                    }
                }
            }
        }, modifier = Modifier.fillMaxWidth(),
            enabled = name.isNotBlank() && capacityValue != null && capacityValue in 1..200,
            disabledReason = stringResource(R.string.wp2_room_required),
            status = if (busy) ButtonFeedbackStatus.Busy else ButtonFeedbackStatus.Idle)
        FiveSecondaryButton(stringResource(R.string.att_cancel), onDismiss, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun Nudge(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    FiveSecondaryButton(label, onClick, modifier)
}
