package space.thefive.hr.mobile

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
import org.json.JSONObject
import space.thefive.hr.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrTheme

internal data class OfficeRoom(val id: String, val name: String, val description: String, val kind: String)

/** What the office door answered: whether this person may enter, why not, and the rooms. */
internal data class Office(val visible: Boolean, val reason: String?, val spaces: List<String>,
    val rooms: List<OfficeRoom>) {
    companion object {
        fun parse(body: String): Office {
            val root = JSONObject(body)
            val spaces = root.optJSONArray("spaces")?.let { rows ->
                (0 until rows.length()).mapNotNull { rows.optJSONObject(it)?.optString("name") }
                    .filter { it.isNotBlank() }
            } ?: emptyList()
            val rooms = root.optJSONArray("rooms")?.let { rows ->
                (0 until rows.length()).mapNotNull { rows.optJSONObject(it)?.let { room ->
                    val id = room.optString("id")
                    val name = room.optString("name")
                    if (id.isBlank() || name.isBlank()) null
                    else OfficeRoom(id, name, room.optString("description"), room.optString("kind"))
                } }
            } ?: emptyList()
            return Office(root.optBoolean("visible", false),
                root.optString("reason").takeIf { it.isNotBlank() }, spaces, rooms)
        }
    }
}

/** The office, as far as the phone can honestly show it: the door, the spaces and the rooms.
 *
 * There is no live room here and nobody is shown as present. The office's live floor, voice and
 * media need the realtime runtime the browser uses; a list of rooms and a plain line about it is
 * the truthful version rather than a room that pretends to hold people. */
@Composable
internal fun MobileWorkplace(session: MobileSession, workplace: String, userId: String,
    onBack: () -> Unit, onSessionRejected: () -> Unit) {
    var office by remember(workplace) { mutableStateOf<Office?>(null) }
    var attempt by remember(workplace) { mutableIntStateOf(0) }
    var loading by remember(workplace) { mutableStateOf(true) }
    var error by remember(workplace) { mutableIntStateOf(0) }
    val scroll = rememberScrollState()

    LaunchedEffect(workplace, userId, attempt) {
        loading = true
        error = 0
        try {
            val response = session.workplace()
            when (response.status) {
                200 -> office = Office.parse(response.body)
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
        FiveHrTopBar(stringResource(R.string.mobile_workplace_title), onBack)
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
                // A shut door says which door it is, never an empty office that looks like a bug.
                FiveHrStatePanel(StatePanelState.NoAccess, stringResource(reasonCopy(current?.reason)))
            } else {
                if (current.spaces.isNotEmpty()) {
                    Text(current.spaces.joinToString(", "), style = FiveHrTheme.textStyles.sectionTitle)
                }
                if (current.rooms.isEmpty()) {
                    FiveHrStatePanel(StatePanelState.Empty, stringResource(R.string.mobile_workplace_no_rooms))
                } else {
                    FiveHrGroupedList(stringResource(R.string.mobile_workplace_rooms)) {
                        current.rooms.forEach { room ->
                            FiveHrGroupRow(room.name,
                                room.description.ifBlank { stringResource(kindCopy(room.kind)) },
                                modifier = Modifier.testTag("mobile-room-" + room.id))
                        }
                    }
                }
                FiveCard {
                    Text(stringResource(R.string.mobile_workplace_not_live),
                        style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
                }
                FiveSecondaryButton(stringResource(R.string.mobile_refresh_access), { attempt++ })
            }
        }
    }
}

private fun reasonCopy(reason: String?): Int = when (reason) {
    "not_set_up" -> R.string.mobile_workplace_not_set_up
    "workplace_disabled" -> R.string.mobile_workplace_disabled
    "workplace_archived" -> R.string.mobile_workplace_archived
    "org_suspended" -> R.string.mobile_workplace_org_suspended
    "archived_profile", "not_permitted", "no_profile", "no_org", "unauthenticated" -> R.string.mobile_access_denied
    else -> R.string.mobile_unavailable
}

private fun kindCopy(kind: String): Int = when (kind) {
    "meeting" -> R.string.mobile_workplace_kind_meeting
    "focus" -> R.string.mobile_workplace_kind_focus
    "lounge" -> R.string.mobile_workplace_kind_lounge
    else -> R.string.mobile_workplace_kind_open
}
