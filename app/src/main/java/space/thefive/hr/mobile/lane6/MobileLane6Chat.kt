package space.thefive.hr.mobile

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import space.thefive.hr.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrSpacing
import space.thefive.hr.ui.theme.FiveHrTheme

/**
 * Team chat, as the web draws it and as the phone needs it: the conversations this person is in
 * with what is waiting in them, one conversation with mentions and files, and the administration
 * of who and which rooms exist.
 *
 * The mention and attachment rules live here rather than in the shared session, so the same
 * conversation the web shows reads the same way on the phone.
 */
@Composable
internal fun Lane6Teams(api: Lane6Api, onBack: () -> Unit, onSessionRejected: () -> Unit) {
    var open by remember { mutableStateOf<Lane6Conversation?>(null) }
    var admin by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }

    val conversation = open
    when {
        admin -> Lane6TeamsAdmin(api, onBack = { admin = false; reload++ }, onSessionRejected = onSessionRejected)
        conversation != null -> Lane6ThreadScreen(api, conversation,
            onBack = { open = null; reload++ }, onSessionRejected = onSessionRejected)
        else -> Lane6TeamsList(api, reload, onBack, onSessionRejected,
            onOpen = { open = it }, onAdmin = { admin = true })
    }
}

@Composable
private fun Lane6TeamsList(api: Lane6Api, reload: Int, onBack: () -> Unit, onSessionRejected: () -> Unit,
    onOpen: (Lane6Conversation) -> Unit, onAdmin: () -> Unit) {
    var filter by remember { mutableIntStateOf(0) }
    BackHandler { onBack() }
    Lane6LazyRows(
        title = stringResource(R.string.lane6_chat_title), onBack = onBack,
        loadKey = api.workplace, reload = reload, onSessionRejected = onSessionRejected,
        fetch = { api.read("/api/mobile/v1/teams") },
        parse = { Lane6TeamsOverview.parse(it, api.workplace) },
        rows = { overview ->
            overview.conversations.filter { row ->
                when (filter) {
                    1 -> row.mentions > 0
                    2 -> row.unread > 0
                    else -> true
                }
            }
        },
        rowKey = { it.id },
        empty = if (filter == 1) R.string.lane6_chat_no_mentions
            else if (filter == 2) R.string.lane6_chat_all_read
            else R.string.lane6_chat_empty,
        header = { overview ->
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (overview.unread > 0 || overview.mentions > 0) {
                    FiveHrNumberTiles(listOf(
                        stringResource(R.string.lane6_chat_unread) to overview.unread.toString(),
                        stringResource(R.string.lane6_chat_mentions) to overview.mentions.toString()))
                }
                FiveHrFilterStrip(listOf(
                    stringResource(R.string.lane6_chat_all),
                    stringResource(R.string.lane6_chat_mentions_tab),
                    stringResource(R.string.lane6_chat_unread_tab)), filter) { filter = it }
            }
        },
        footer = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // The team page is offered to everyone: it lists who is in the company, and the
                // rows that change it are the server's answer, not this screen's.
                Lane6Section(stringResource(R.string.lane6_chat_admin_group)) {
                    Lane6NavRow(stringResource(R.string.lane6_chat_admin_members),
                        stringResource(R.string.lane6_chat_admin_members_detail), "people", onAdmin)
                }
                Lane6Caption(stringResource(R.string.lane6_chat_hint))
            }
        },
        row = { row ->
            FiveHrGroupRow(
                title = row.title.ifBlank { stringResource(R.string.lane6_chat_untitled) },
                subtitle = row.last?.take(90) ?: stringResource(R.string.lane6_chat_no_messages),
                onClick = { onOpen(row) },
                start = { Lane6GlyphTile(if (row.isChannel) "people" else "edit") },
                end = {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Lane6Badge(row.mentions, mention = true)
                        Lane6Badge(row.unread)
                    }
                },
                metadata = lane6Stamp(row.lastAt),
                modifier = Modifier.testTag("lane6-chat-" + row.id))
        })
}

/** The loaded thread, kept for the composer and the picker without making the list recompose. */
private class Lane6ThreadHolder { @Volatile var thread: Lane6Thread? = null }

/** A chat attachment above this size is refused before it is read into memory. */
private const val LANE6_MAX_ATTACHMENT_BYTES = 10L * 1024 * 1024

/** One conversation: what was said, who was called out, and what came with it. */
@Composable
private fun Lane6ThreadScreen(api: Lane6Api, conversation: Lane6Conversation, onBack: () -> Unit,
    onSessionRejected: () -> Unit) {
    var draft by remember(conversation.id) { mutableStateOf("") }
    var notifyAll by remember(conversation.id) { mutableStateOf(false) }
    var sending by remember(conversation.id) { mutableStateOf(false) }
    var sendError by remember(conversation.id) { mutableIntStateOf(0) }
    var reload by remember(conversation.id) { mutableIntStateOf(0) }
    var attach by remember(conversation.id) { mutableStateOf<List<Lane6Attachable>>(emptyList()) }
    var attachSheet by remember { mutableStateOf(false) }
    var mentionSheet by remember { mutableStateOf(false) }
    val threadHolder = remember(conversation.id) { Lane6ThreadHolder() }
    var uploading by remember { mutableStateOf(false) }
    var uploaded by remember(conversation.id) { mutableStateOf<Lane6Attachment?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current.applicationContext
    val fallbackName = stringResource(R.string.lane6_chat_attachment)

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        uploading = true
        sendError = 0
        scope.launch {
            try {
                // The size comes from the provider's own descriptor, so a large file is refused
                // before a byte of it is held in memory.
                val size = withContext(Dispatchers.IO) {
                    runCatching { context.contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize } }
                        .getOrNull() ?: -1L
                }
                val name = uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
                    ?: fallbackName
                val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
                if (size > LANE6_MAX_ATTACHMENT_BYTES) {
                    sendError = R.string.lane6_chat_attach_too_large
                } else {
                    val bytes: ByteArray? = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    }
                    if (bytes == null || bytes.isEmpty()) {
                        sendError = R.string.lane6_chat_attach_failed
                    } else if (bytes.size > LANE6_MAX_ATTACHMENT_BYTES) {
                        sendError = R.string.lane6_chat_attach_too_large
                    } else {
                        val response = api.upload("/api/mobile/v1/teams/" + conversation.id + "/attachments",
                            name, mime, bytes)
                        when (response.status) {
                            200 -> uploaded = Lane6Attachment.parse(JSONObject(response.body))
                            // A created attachment has to answer with its body: the message needs
                            // its id. An empty 201 cannot be attached, so say so plainly.
                            201 -> if (response.body.isBlank()) {
                                sendError = R.string.lane6_chat_attach_no_body
                            } else {
                                uploaded = Lane6Attachment.parse(JSONObject(response.body))
                            }
                            401 -> onSessionRejected()
                            413 -> sendError = R.string.lane6_chat_attach_too_large
                            403 -> sendError = R.string.lane6_chat_attach_denied
                            else -> sendError = R.string.lane6_chat_attach_failed
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                sendError = R.string.lane6_chat_attach_failed
            } finally {
                uploading = false
            }
        }
    }

    BackHandler { onBack() }
    val title = conversation.title.ifBlank { stringResource(R.string.lane6_chat_untitled) }
    val members = threadHolder.thread?.members ?: emptyList()
    val pending = uploaded

    val send: () -> Unit = {
        val text = draft.trim()
        if (sending || (text.isEmpty() && pending == null)) Unit else {
            sending = true
            sendError = 0
            scope.launch {
                try {
                    val body = JSONObject()
                        .put("body", text)
                        .put("mentions", JSONArray(mentionedNames(text, members.map { it.name })
                            .map { name -> members.first { it.name == name }.id }))
                        .put("notifyAll", notifyAll)
                    if (pending != null) {
                        body.put("attachments", JSONArray().put(JSONObject()
                            .put("id", pending.id).put("name", pending.name).put("kind", pending.kind)))
                    }
                    val response = api.write("/api/mobile/v1/teams/" + conversation.id + "/messages",
                        body.toString(), java.util.UUID.randomUUID().toString())
                    when (response.status) {
                        200, 201 -> {
                            draft = ""
                            uploaded = null
                            notifyAll = false
                            reload++
                        }
                        401 -> onSessionRejected()
                        403 -> sendError = R.string.lane6_chat_send_denied
                        404 -> sendError = R.string.lane6_chat_missing
                        else -> sendError = R.string.lane6_chat_send_failed
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    sendError = R.string.lane6_chat_send_failed
                } finally {
                    sending = false
                }
            }
        }
    }

    Lane6LazyRows(
        title = title, onBack = onBack, loadKey = conversation.id, reload = reload,
        onSessionRejected = onSessionRejected,
        fetch = { api.read("/api/mobile/v1/teams/" + conversation.id + "/messages") },
        parse = { body -> Lane6Thread.parse(body, api.workplace, conversation.id)
            .also { threadHolder.thread = it } },
        rows = { loaded -> loaded.messages.sortedBy { line -> line.at ?: "" } },
        rowKey = { line -> line.id },
        empty = R.string.lane6_chat_no_messages,
        scrollToEnd = true,
        bottomBar = {
            if (threadHolder.thread?.canPost != false) {
                Lane6Composer(draft, { draft = it }, sending, sendError, uploading, pending,
                    notifyAll, { notifyAll = it },
                    onAttach = { attachSheet = true },
                    onClearAttachment = { uploaded = null },
                    onMention = { mentionSheet = true },
                    onSend = send,
                    suggestions = mentionQuery(draft)?.let { query ->
                        (threadHolder.thread?.members ?: emptyList())
                            .filter { it.name.contains(query, ignoreCase = true) }.take(4)
                    } ?: emptyList(),
                    onPickMention = { member -> draft = insertMention(draft, member.name) })
            }
        },
        header = {
            if (conversation.isChannel) {
                Lane6Caption(stringResource(R.string.lane6_chat_channel_hint, conversation.members))
            }
        },
        row = { line -> Lane6MessageRow(line, conversation.isChannel) })

    if (mentionSheet) {
        FiveHrBottomSheet(stringResource(R.string.lane6_chat_members), { mentionSheet = false }) {
            if (members.isEmpty()) {
                Lane6Caption(stringResource(R.string.lane6_chat_no_members))
            } else {
                members.forEach { member ->
                    FiveHrGroupRow(member.name, lane6RoleLabel(member.role), onClick = {
                        draft = insertMention(draft, member.name)
                        mentionSheet = false
                    }, start = { FiveHrAvatar(member.name, 32.dp) })
                }
            }
        }
    }
    if (attachSheet) {
        FiveHrBottomSheet(stringResource(R.string.lane6_chat_attach_title), { attachSheet = false }) {
            FiveSecondaryButton(stringResource(R.string.lane6_chat_attach_upload), { picker.launch(arrayOf("*/*")) },
                enabled = !uploading, status = if (uploading) ButtonFeedbackStatus.Busy else ButtonFeedbackStatus.Idle)
            val documents = attach
            if (documents.isEmpty()) {
                Lane6Load(key = "attach-" + conversation.id, reload = reload, onSessionRejected = onSessionRejected,
                    fetch = { api.read("/api/mobile/v1/teams/attachments?source=documents") },
                    parse = { Lane6Attachable.parse(it, api.workplace) }) { list ->
                    attach = list
                    if (list.isEmpty()) Lane6Caption(stringResource(R.string.lane6_chat_no_documents))
                    else list.forEach { document ->
                        FiveHrGroupRow(document.name, lane6Size(document.size)
                            ?: stringResource(R.string.lane6_chat_document), onClick = {
                            uploaded = Lane6Attachment(document.id, document.name, document.kind, document.size)
                            attachSheet = false
                        }, start = { Lane6GlyphTile("document") })
                    }
                }
            } else {
                documents.forEach { document ->
                    FiveHrGroupRow(document.name, lane6Size(document.size)
                        ?: stringResource(R.string.lane6_chat_document), onClick = {
                        uploaded = Lane6Attachment(document.id, document.name, document.kind, document.size)
                        attachSheet = false
                    }, start = { Lane6GlyphTile("document") })
                }
            }
        }
    }
}

@Composable
private fun Lane6MessageRow(line: Lane6Message, channel: Boolean) {
    val c = FiveHrTheme.colors
    if (line.system) {
        Text(line.body ?: "", Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            style = FiveHrTheme.textStyles.small, color = c.textQuiet)
        return
    }
    Row(Modifier.fillMaxWidth().background(if (line.mentionsMe) c.brandTint else c.surface)
        .padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        FiveHrAvatar(line.author.ifBlank { stringResource(R.string.lane6_chat_someone) }, 32.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(line.author.ifBlank { stringResource(R.string.lane6_chat_someone) },
                    style = FiveHrTheme.textStyles.smallBold, color = c.ink)
                if (line.mine) Lane6Chip(stringResource(R.string.lane6_chat_you))
                lane6Stamp(line.at)?.let { Lane6Caption(it) }
            }
            Text(line.body ?: stringResource(R.string.lane6_chat_deleted),
                style = FiveHrTheme.textStyles.body,
                color = if (line.body == null) c.textQuiet else c.text)
            if (line.mentionsMe) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Lane6Chip(stringResource(R.string.lane6_chat_mentioned_you))
                }
            }
            if (line.attachments.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    line.attachments.forEach { file ->
                        Row(Modifier.clip(FiveHrTheme.shapes.control).background(c.groupSurface)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FiveGlyph(if (file.isImage) "camera" else "document", Modifier.size(16.dp),
                                c.textQuiet)
                            Text(file.name, style = FiveHrTheme.textStyles.smallBold,
                                color = c.text, maxLines = 1)
                            lane6Size(file.size)?.let { Lane6Caption(it) }
                        }
                    }
                }
            }
        }
    }
    HorizontalDivider(color = FiveHrTheme.colors.lineRow)
}

/** The composer: one field, the attach and mention actions, and a Send that says what it is doing. */
@Composable
private fun Lane6Composer(draft: String, onDraft: (String) -> Unit, sending: Boolean, sendError: Int,
    uploading: Boolean, pending: Lane6Attachment?, notifyAll: Boolean, onNotifyAll: (Boolean) -> Unit,
    onAttach: () -> Unit, onClearAttachment: () -> Unit, onMention: () -> Unit, onSend: () -> Unit,
    suggestions: List<Lane6Member>, onPickMention: (Lane6Member) -> Unit) {
    val c = FiveHrTheme.colors
    // It rides the keyboard: the composer is part of the content now, so the IME inset is its own.
    Column(Modifier.fillMaxWidth().background(c.surface).imePadding()
        .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (sendError != 0) {
            Text(stringResource(sendError), style = FiveHrTheme.textStyles.small, color = c.failed)
        }
        if (suggestions.isNotEmpty()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                suggestions.forEach { member ->
                    TextButton(onClick = { onPickMention(member) }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("@" + member.name, style = FiveHrTheme.textStyles.smallBold,
                            color = c.brand)
                    }
                }
            }
        }
        if (pending != null || uploading) {
            Row(Modifier.fillMaxWidth().clip(FiveHrTheme.shapes.control).background(c.groupSurface)
                .padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FiveGlyph("document", Modifier.size(16.dp), c.textQuiet)
                Text(if (uploading) stringResource(R.string.lane6_chat_uploading) else pending?.name ?: "",
                    Modifier.weight(1f), style = FiveHrTheme.textStyles.smallBold, maxLines = 1)
                Lane6TextAction(stringResource(R.string.lane6_chat_remove), onClearAttachment)
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            FiveHrIconButton("document", stringResource(R.string.lane6_chat_attach), onAttach)
            FiveHrIconButton("people", stringResource(R.string.lane6_chat_mention), onMention)
            OutlinedTextField(value = draft, onValueChange = onDraft,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                enabled = !sending, maxLines = 4,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { onSend() }),
                placeholder = { Text(stringResource(R.string.lane6_chat_hint_field)) },
                shape = FiveHrTheme.shapes.control, textStyle = FiveHrTheme.textStyles.body,
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.brand,
                    unfocusedBorderColor = c.lineStrong, focusedContainerColor = c.surface,
                    unfocusedContainerColor = c.surface))
            FivePrimaryButton(if (sending) stringResource(R.string.lane6_chat_sending)
                else stringResource(R.string.lane6_chat_send), onSend,
                enabled = !sending && (draft.isNotBlank() || pending != null),
                status = if (sending) ButtonFeedbackStatus.Busy else ButtonFeedbackStatus.Idle,
                modifier = Modifier.width(104.dp).testTag("lane6-chat-send"))
        }
        FiveHrToggleRow(stringResource(R.string.lane6_chat_notify_all), notifyAll, onNotifyAll)
    }
}

/** Who is in the company and which rooms exist. The rows that change it are the manager's. */
@Composable
private fun Lane6TeamsAdmin(api: Lane6Api, onBack: () -> Unit, onSessionRejected: () -> Unit) {
    var reload by remember { mutableIntStateOf(0) }
    var tab by remember { mutableIntStateOf(0) }
    var channelName by remember { mutableStateOf("") }
    var creating by remember { mutableStateOf(false) }
    var createError by remember { mutableIntStateOf(0) }
    var addSheet by remember { mutableStateOf(false) }
    var addTarget by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    BackHandler { onBack() }
    Lane6Page(stringResource(R.string.lane6_chat_admin_title), onBack) {
        Lane6Load(key = "teams-admin", reload = reload, onSessionRejected = onSessionRejected,
            fetch = { api.read("/api/mobile/v1/teams/admin") },
            parse = { Lane6TeamsAdmin.parse(it, api.workplace) }) { admin ->
            FiveHrTabs(listOf(stringResource(R.string.lane6_chat_channels),
                stringResource(R.string.lane6_chat_people)), tab) { tab = it }
            if (!admin.canManage) {
                FiveHrMessage(stringResource(R.string.lane6_chat_admin_read_only))
            }
            if (tab == 0) {
                if (admin.channels.isEmpty()) {
                    FiveHrStatePanel(StatePanelState.Empty, stringResource(R.string.lane6_chat_no_channels))
                } else {
                    Lane6Section(stringResource(R.string.lane6_chat_channels)) {
                        admin.channels.forEach { channel ->
                            FiveHrGroupRow(channel.name,
                                if (channel.isPrivate) stringResource(R.string.lane6_chat_private,
                                    channel.members)
                                else stringResource(R.string.lane6_chat_open, channel.members),
                                start = { Lane6GlyphTile("people") },
                                end = if (channel.isPrivate) {
                                    { FiveGlyph("lock", Modifier.size(16.dp), FiveHrTheme.colors.textQuiet) }
                                } else null)
                        }
                    }
                }
                if (admin.canManage) {
                    FiveCard {
                        Text(stringResource(R.string.lane6_chat_new_channel),
                            style = FiveHrTheme.textStyles.smallBold)
                        FiveField(stringResource(R.string.lane6_chat_channel_name), channelName,
                            { channelName = it.take(60) },
                            hint = stringResource(R.string.lane6_chat_channel_hint))
                        if (createError != 0) {
                            Text(stringResource(createError), style = FiveHrTheme.textStyles.small,
                                color = FiveHrTheme.colors.failed)
                        }
                        FivePrimaryButton(stringResource(R.string.lane6_chat_create), {
                            if (!creating) {
                                creating = true
                                createError = 0
                                scope.launch {
                                    try {
                                        val body = JSONObject().put("name", channelName.trim())
                                        val response = api.write("/api/mobile/v1/teams/channels", body.toString(),
                                            java.util.UUID.randomUUID().toString())
                                        when (response.status) {
                                            200, 201 -> { channelName = ""; reload++ }
                                            401 -> onSessionRejected()
                                            403 -> createError = R.string.lane6_chat_admin_denied
                                            409 -> createError = R.string.lane6_chat_channel_exists
                                            else -> createError = R.string.lane6_chat_send_failed
                                        }
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (_: Exception) {
                                        createError = R.string.lane6_chat_send_failed
                                    } finally {
                                        creating = false
                                    }
                                }
                            }
                        }, enabled = channelName.trim().length >= 2 && !creating,
                            disabledReason = stringResource(R.string.lane6_chat_channel_hint),
                            status = if (creating) ButtonFeedbackStatus.Busy else ButtonFeedbackStatus.Idle)
                    }
                }
            } else {
                if (admin.members.isEmpty()) {
                    FiveHrStatePanel(StatePanelState.Empty, stringResource(R.string.lane6_chat_no_members))
                } else {
                    Lane6Section(stringResource(R.string.lane6_chat_people)) {
                        admin.members.forEach { member ->
                            FiveHrGroupRow(member.name, lane6RoleLabel(member.role),
                                start = { FiveHrAvatar(member.name, 32.dp) },
                                end = if (admin.canManage && member.id != api.userId) {
                                    {
                                        Lane6TextAction(
                                            stringResource(R.string.lane6_chat_add_to_channel),
                                            onClick = { addTarget = member.id; addSheet = true })
                                    }
                                } else null)
                        }
                    }
                }
            }
        }
    }
    val target = addTarget
    if (addSheet && target != null) {
        var chosen by remember { mutableStateOf<Lane6Channel?>(null) }
        FiveHrBottomSheet(stringResource(R.string.lane6_chat_add_to_channel), { addSheet = false }) {
            Lane6Load(key = "add-" + target, reload = reload, onSessionRejected = onSessionRejected,
                fetch = { api.read("/api/mobile/v1/teams/admin") },
                parse = { Lane6TeamsAdmin.parse(it, api.workplace) }) { admin ->
                admin.channels.forEach { channel ->
                    FiveHrGroupRow(channel.name, onClick = { chosen = channel },
                        start = { Lane6GlyphTile("people") },
                        end = if (chosen?.id == channel.id) {
                            { FiveGlyph("check", Modifier.size(18.dp), FiveHrTheme.colors.brand) }
                        } else null)
                }
                val channel = chosen
                FivePrimaryButton(stringResource(R.string.lane6_chat_add), {
                    if (channel != null) {
                        scope.launch {
                            try {
                                val body = JSONObject().put("userId", target).put("channelId", channel.id)
                                val response = api.write("/api/mobile/v1/teams/members", body.toString(),
                                    java.util.UUID.randomUUID().toString())
                                when (response.status) {
                                    200, 201 -> { addSheet = false; reload++ }
                                    401 -> onSessionRejected()
                                    else -> createError = lane6Error(response.status)
                                }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                createError = R.string.lane6_unavailable
                            }
                        }
                    }
                }, enabled = channel != null,
                    disabledReason = stringResource(R.string.lane6_chat_pick_channel))
            }
        }
    }
}

@Composable
private fun lane6RoleLabel(role: String): String = when (role) {
    "owner", "admin" -> stringResource(R.string.mobile_role_owner)
    "hr", "accountant" -> stringResource(R.string.mobile_role_hr)
    "manager" -> stringResource(R.string.mobile_role_manager)
    "finance" -> stringResource(R.string.mobile_role_finance)
    "recruiter" -> stringResource(R.string.mobile_role_recruiter)
    else -> stringResource(R.string.mobile_role_employee)
}
