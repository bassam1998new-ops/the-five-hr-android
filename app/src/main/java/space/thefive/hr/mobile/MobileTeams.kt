package space.thefive.hr.mobile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import space.thefive.hr.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrTheme

internal data class TeamLine(val id: String, val body: String?, val at: String?, val mine: Boolean)

internal data class TeamConversation(val id: String, val title: String, val unread: Boolean, val last: TeamLine?) {
    companion object {
        fun parse(row: JSONObject): TeamConversation {
            val id = row.getString("id")
            require(mobilePunchKey.matches(id))
            val title = if (row.isNull("title")) "" else row.optString("title")
            val topic = if (row.isNull("topic")) "" else row.optString("topic")
            val last = row.optJSONObject("lastMessage")?.let { line ->
                TeamLine(line.getString("id"), if (line.isNull("body")) null else line.getString("body"),
                    if (line.isNull("at")) null else line.getString("at"), line.optBoolean("mine", false))
            }
            return TeamConversation(id, title.ifBlank { topic }, row.optBoolean("unread", false), last)
        }
    }
}

internal data class TeamList(val conversations: List<TeamConversation>) {
    companion object {
        fun parse(body: String, workplace: String): TeamList {
            val json = JSONObject(body)
            require(json.getString("orgId") == workplace)
            val rows = json.getJSONArray("conversations")
            require(rows.length() <= 50)
            val items = (0 until rows.length()).map { TeamConversation.parse(rows.getJSONObject(it)) }
            require(items.map { it.id }.distinct().size == items.size)
            return TeamList(items)
        }
    }
}

internal data class TeamMessages(val conversationId: String, val messages: List<TeamLine>) {
    companion object {
        fun parse(body: String, workplace: String, expected: String): TeamMessages {
            val json = JSONObject(body)
            require(json.getString("orgId") == workplace && json.getString("conversationId") == expected)
            val rows: JSONArray = json.getJSONArray("messages")
            require(rows.length() <= 50)
            val messages = (0 until rows.length()).map { index ->
                val row = rows.getJSONObject(index)
                TeamLine(row.getString("id"), if (row.isNull("body")) null else row.getString("body"),
                    if (row.isNull("at")) null else row.getString("at"), row.optBoolean("mine", false))
            }
            return TeamMessages(expected, messages)
        }
    }
}

/** Team chat, read from the phone: the conversations this person is in, then one of them.
 * The server reads with the caller's own session, so the list is exactly what the web shows. */
@Composable
internal fun MobileTeams(session: MobileSession, workplace: String, userId: String,
    onBack: () -> Unit, onSessionRejected: () -> Unit) {
    var open by remember(workplace) { mutableStateOf<TeamConversation?>(null) }
    var list by remember(workplace) { mutableStateOf<TeamList?>(null) }
    var messages by remember(workplace) { mutableStateOf<TeamMessages?>(null) }
    var attempt by remember(workplace) { mutableIntStateOf(0) }
    var loading by remember(workplace) { mutableStateOf(true) }
    var error by remember(workplace) { mutableIntStateOf(0) }
    var draft by remember(workplace) { mutableStateOf("") }
    var sending by remember(workplace) { mutableStateOf(false) }
    var sendError by remember(workplace) { mutableIntStateOf(0) }
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()

    LaunchedEffect(workplace, userId, attempt, open?.id) {
        loading = true
        error = 0
        try {
            if (open == null) {
                val response = session.teams()
                when (response.status) {
                    200 -> list = TeamList.parse(response.body, workplace)
                    401 -> onSessionRejected()
                    403 -> error = R.string.mobile_access_denied
                    429 -> error = R.string.mobile_rate_limited
                    else -> error = R.string.mobile_unavailable
                }
            } else {
                val response = session.teamMessages(checkNotNull(open).id)
                when (response.status) {
                    200 -> messages = TeamMessages.parse(response.body, workplace, checkNotNull(open).id)
                    401 -> onSessionRejected()
                    403 -> error = R.string.mobile_access_denied
                    404 -> error = R.string.mobile_teams_missing
                    else -> error = R.string.mobile_unavailable
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            error = R.string.mobile_unavailable
        } finally {
            loading = false
        }
    }

    val send: (String) -> Unit = { text ->
        val trimmed = text.trim()
        val conversationId = open?.id
        if (trimmed.isEmpty() || sending || conversationId == null) Unit else {
            sending = true
            sendError = 0
            scope.launch {
                try {
                    val response = session.sendTeamMessage(conversationId, trimmed)
                    when (response.status) {
                        200, 201 -> {
                            draft = ""
                            // The sent line is read back from the server rather than assumed,
                            // so what the screen shows is what the conversation holds.
                            messages = null
                            attempt++
                        }
                        401 -> onSessionRejected()
                        403 -> sendError = R.string.mobile_teams_send_denied
                        404 -> sendError = R.string.mobile_teams_missing
                        else -> sendError = R.string.mobile_teams_send_failed
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    sendError = R.string.mobile_teams_send_failed
                } finally {
                    sending = false
                }
            }
        }
    }
    val back: () -> Unit = { if (open != null) open = null else onBack() }
    BackHandler { back() }
    // An open conversation shows its newest line, and a sent message lands in view.
    LaunchedEffect(open?.id, messages?.messages?.size) {
        repeat(2) { withFrameNanos { } }
        scroll.animateScrollTo(scroll.maxValue)
    }
    FiveHrScreenScaffold(topBar = {
        FiveHrTopBar(open?.let { it.title.ifBlank { stringResource(R.string.mobile_teams_title) } }
            ?: stringResource(R.string.mobile_teams_title), back)
    }, bottomBar = {}, toastHostState = remember { SnackbarHostState() }) { insets ->
        // The conversation scrolls and the composer sits under it, riding the keyboard. In the
        // scaffold's bottom slot the composer was dropped as soon as the keyboard opened.
        Column(Modifier.fillMaxSize().padding(insets)) {
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (loading && list == null && messages == null) {
                FiveHrStatePanel(StatePanelState.Loading, stringResource(R.string.mobile_connecting))
            } else if (error != 0) {
                FiveHrStatePanel(
                    if (error == R.string.mobile_access_denied) StatePanelState.NoAccess else StatePanelState.Error,
                    stringResource(error), onRetry = if (error == R.string.mobile_access_denied) null else {{ attempt++ }})
            } else if (open == null) {
                val conversations = list?.conversations ?: emptyList()
                if (conversations.isEmpty()) FiveHrStatePanel(StatePanelState.Empty, stringResource(R.string.mobile_teams_empty))
                else FiveHrGroupedList(stringResource(R.string.mobile_teams_conversations)) {
                    conversations.forEach { conversation ->
                        FiveHrGroupRow(conversation.title.ifBlank { stringResource(R.string.mobile_teams_untitled) },
                            conversation.last?.body?.take(80)?.ifBlank { null }
                                ?: stringResource(R.string.mobile_teams_no_messages),
                            onClick = { messages = null; open = conversation },
                            end = if (conversation.unread) {
                                { FiveHrStatusDot(stringResource(R.string.mobile_teams_unread), FiveHrTheme.colors.brand) }
                            } else null,
                            modifier = Modifier.testTag("mobile-team-" + conversation.id))
                    }
                }
                FiveSecondaryButton(stringResource(R.string.mobile_refresh_access), { attempt++ })
            } else {
                val rows = messages?.messages ?: emptyList()
                if (rows.isEmpty()) FiveHrStatePanel(StatePanelState.Empty, stringResource(R.string.mobile_teams_no_messages))
                else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Oldest first, the way a conversation reads. Sorted rather than reversed:
                    // the order the server sends is not what the screen should depend on.
                    rows.sortedBy { it.at ?: "" }.forEach { line ->
                        Row(Modifier.fillMaxWidth(),
                            horizontalArrangement = if (line.mine) Arrangement.End else Arrangement.Start) {
                            Box(Modifier.fillMaxWidth(0.8f)
                                .clip(FiveHrTheme.shapes.card)
                                .background(if (line.mine) FiveHrTheme.colors.brandTint else FiveHrTheme.colors.surface)
                                .padding(12.dp)) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(line.body ?: stringResource(R.string.mobile_teams_deleted),
                                        style = FiveHrTheme.textStyles.body,
                                        color = if (line.body == null) FiveHrTheme.colors.textQuiet else FiveHrTheme.colors.text)
                                    line.at?.let {
                                        Text(shortDate(it.take(10)) + " " + it.substringAfter('T').take(5),
                                            style = FiveHrTheme.textStyles.small,
                                            color = FiveHrTheme.colors.textQuiet)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            }
            if (open != null) TeamComposer(draft, { draft = it }, sending, sendError, send)
        }
    }
}

/** The composer under a conversation: one line of text and Send.
 *
 * The field and the button share the width so nothing can run past the screen at 360dp, and the
 * failure line sits above them inside the bar rather than under the button. */
@Composable
private fun TeamComposer(draft: String, onDraft: (String) -> Unit, sending: Boolean,
    sendError: Int, onSend: (String) -> Unit) {
    val c = FiveHrTheme.colors
    val hint = stringResource(R.string.mobile_teams_send_hint)
    Column(Modifier.fillMaxWidth().imePadding().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (sendError != 0) {
            Text(stringResource(sendError), style = FiveHrTheme.textStyles.small, color = c.failed)
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = draft, onValueChange = onDraft,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    .semantics { contentDescription = hint },
                enabled = !sending, maxLines = 4, placeholder = { Text(hint) },
                shape = FiveHrTheme.shapes.control, textStyle = FiveHrTheme.textStyles.body,
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.brand,
                    unfocusedBorderColor = c.lineStrong, focusedContainerColor = c.surface,
                    unfocusedContainerColor = c.surface))
            // A fixed width, because the shared button fills the width it is given: inside a row
            // that would starve the field and leave the bar with only a button.
            FivePrimaryButton(
                if (sending) stringResource(R.string.mobile_teams_sending) else stringResource(R.string.mobile_teams_send),
                { onSend(draft) },
                enabled = !sending,
                status = if (sending) ButtonFeedbackStatus.Busy else ButtonFeedbackStatus.Idle,
                modifier = Modifier.width(112.dp).testTag("mobile-team-send"))
        }
    }
}
