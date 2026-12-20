package space.thefive.hr.mobile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import space.thefive.hr.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrTheme

/**
 * The office floor, drawn from the published layout: every room where the layout puts it, at the
 * size the layout gives it. Tapping a room opens what the room is for and who may enter it.
 *
 * Presence is shown only when the server says it is live. Today it does not, on the web either, so
 * the floor says so in words instead of placing people in rooms nobody told us about.
 *
 * What the phone leaves out, and why: voice and media in a room. They need the realtime runtime the
 * browser runs (WebRTC capture and playback); a phone build without it would be a room that looks
 * live and carries no sound, which is worse than a floor that says what it is.
 */
@Composable
internal fun MobileWorkplaceFloorScreen(api: WorkplaceApi, workplace: String, onBack: () -> Unit,
    onSessionRejected: () -> Unit, onSearch: () -> Unit, onSetup: () -> Unit) {
    var office by remember(workplace) { mutableStateOf<OfficeFloor?>(null) }
    var attempt by remember(workplace) { mutableIntStateOf(0) }
    var loading by remember(workplace) { mutableStateOf(true) }
    var error by remember(workplace) { mutableIntStateOf(0) }
    var openRoom by remember(workplace) { mutableStateOf<FloorRoom?>(null) }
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
        FiveHrTopBar(stringResource(R.string.wp2_title), onBack, actions = {
            FiveHrIconButton("search", stringResource(R.string.wp2_search), onSearch)
            if (office?.canSetup == true) {
                FiveHrIconButton("settings", stringResource(R.string.wp2_setup), onSetup)
            }
        })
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
            } else if (current == null || !current.visible) {
                FiveHrStatePanel(StatePanelState.NoAccess, stringResource(officeReason(current?.reason)))
            } else {
                if (current.spaceName != null) {
                    Text(current.spaceName, style = FiveHrTheme.textStyles.sectionTitle)
                }
                if (current.rooms.isEmpty()) {
                    FiveHrStatePanel(StatePanelState.Empty, stringResource(R.string.mobile_workplace_no_rooms))
                } else {
                    OfficeFloorPlan(current, onOpen = { openRoom = it })
                    FiveHrMessage(stringResource(if (current.presenceLive) R.string.wp2_presence_live
                        else R.string.wp2_presence_offline))
                }
                FiveSecondaryButton(stringResource(R.string.mobile_refresh_access), { attempt++ })
            }
        }
    }

    openRoom?.let { room ->
        val live = office?.presenceLive == true
        FiveHrBottomSheet(room.name, { openRoom = null }) {
            if (room.description.isNotBlank()) {
                Text(room.description, style = FiveHrTheme.textStyles.body)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(kindLabel(room.kind), style = FiveHrTheme.textStyles.smallBold,
                    color = FiveHrTheme.colors.brand)
                Text(stringResource(if (room.restricted) R.string.wp2_room_restricted else R.string.wp2_room_open),
                    style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
                Text(fiveHrQuantityString(R.plurals.wp2_room_capacity,
                    room.capacity, room.capacity.toString()),
                    style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
            }
            Text(stringResource(R.string.wp2_room_people), style = FiveHrTheme.textStyles.smallBold)
            if (!live) {
                Text(stringResource(R.string.wp2_presence_offline), style = FiveHrTheme.textStyles.small,
                    color = FiveHrTheme.colors.textQuiet)
            } else if (room.occupants.isEmpty()) {
                Text(stringResource(R.string.wp2_room_empty), style = FiveHrTheme.textStyles.small,
                    color = FiveHrTheme.colors.textQuiet)
            } else {
                room.occupants.forEach { name ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        FiveHrAvatar(name, 32.dp)
                        Text(name, style = FiveHrTheme.textStyles.itemTitle)
                    }
                }
            }
            FiveSecondaryButton(stringResource(R.string.att_cancel), { openRoom = null },
                modifier = Modifier.fillMaxWidth())
        }
    }
}

/** The floor itself: rooms at their layout coordinates, or a plain grid when no layout is published. */
@Composable
private fun OfficeFloorPlan(office: OfficeFloor, onOpen: (FloorRoom) -> Unit) {
    Column(Modifier.fillMaxWidth().clip(FiveHrTheme.shapes.card)
        .background(FiveHrTheme.colors.surface)
        .border(1.dp, FiveHrTheme.colors.line, FiveHrTheme.shapes.card)
        .padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (office.hasLayout) {
            val width = maxOf(office.floorWidth, office.rooms.maxOf { it.x + it.width })
            val height = maxOf(office.floorHeight, office.rooms.maxOf { it.y + it.height })
            // One scale for both axes: the plan keeps the floor's own shape, and its height follows
            // from the width it is given. Two scales made the rooms drift apart and pushed the
            // bottom of the plan out of the card, where it was clipped away.
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val widest = maxWidth / width.toFloat()
                val tallest = 360.dp / height.toFloat()
                val unit = if (widest < tallest) widest else tallest
                Box(Modifier.fillMaxWidth().height(unit * height.toFloat())) {
                office.rooms.forEach { room ->
                    // A floor plan is a claim about the building, so its coordinates are absolute: Modifier.offset
                    // is layout-direction aware and would mirror the whole plan in Arabic.
                    Box(Modifier.absoluteOffset(x = unit * room.x, y = unit * room.y)
                        .width((unit * room.width).coerceAtLeast(44.dp))
                        .height((unit * room.height).coerceAtLeast(40.dp))
                        .clip(FiveHrTheme.shapes.control)
                        .background(if (room.restricted) FiveHrTheme.colors.groupSurface else FiveHrTheme.colors.brandTint)
                        .border(1.dp, FiveHrTheme.colors.line, FiveHrTheme.shapes.control)
                        .clickable(role = Role.Button) { onOpen(room) }
                        .testTag("wp2-room-" + room.id)
                        .padding(4.dp), contentAlignment = Alignment.Center) {
                        Text(room.name, style = FiveHrTheme.textStyles.smallBold, maxLines = 2,
                            overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                    }
                }
                }
            }
        } else {
            office.rooms.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { room ->
                        Box(Modifier.weight(1f).heightIn(min = 64.dp).clip(FiveHrTheme.shapes.control)
                            .background(FiveHrTheme.colors.brandTint)
                            .clickable(role = Role.Button) { onOpen(room) }
                            .testTag("wp2-room-" + room.id).padding(8.dp),
                            contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(room.name, style = FiveHrTheme.textStyles.smallBold, maxLines = 2,
                                    overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                                Text(kindLabel(room.kind), style = FiveHrTheme.textStyles.small,
                                    color = FiveHrTheme.colors.textQuiet)
                            }
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
internal fun kindLabel(kind: String): String = stringResource(when (kind) {
    "meeting" -> R.string.mobile_workplace_kind_meeting
    "focus" -> R.string.mobile_workplace_kind_focus
    "lounge" -> R.string.mobile_workplace_kind_lounge
    else -> R.string.mobile_workplace_kind_open
})

/** The door's own words, shared by every workplace screen. */
internal fun officeReason(reason: String?): Int = when (reason) {
    "not_set_up" -> R.string.mobile_workplace_not_set_up
    "workplace_disabled" -> R.string.mobile_workplace_disabled
    "workplace_archived" -> R.string.mobile_workplace_archived
    "org_suspended" -> R.string.mobile_workplace_org_suspended
    else -> R.string.mobile_access_denied
}
