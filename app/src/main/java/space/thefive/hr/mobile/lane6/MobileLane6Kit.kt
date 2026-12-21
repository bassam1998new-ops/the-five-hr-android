package space.thefive.hr.mobile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import space.thefive.hr.BuildConfig
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import org.json.JSONObject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import space.thefive.hr.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrSpacing
import space.thefive.hr.ui.theme.FiveHrTheme

/**
 * The one seam these screens use to reach the server.
 *
 * A screen never holds a token: the app's API client keeps the session, refreshes it and attaches
 * the workplace header. This interface is bound to that client once, at the integrator's route,
 * and a fake stands in for it in the unit tests.
 */
internal interface Lane6Transport {
    suspend fun read(path: String): MobileHttpResult
    suspend fun write(path: String, body: String, idempotencyKey: String? = null): MobileHttpResult

    /** Multipart. Only chat attachments need it, so a transport that does not offer uploads
     * fails that one action instead of every screen. */
    suspend fun upload(path: String, filename: String, mime: String, bytes: ByteArray): MobileHttpResult =
        error("lane6_upload_unavailable")
}

/** The signed-in person these screens speak for, plus the paths they read and write. */
internal class Lane6Api(
    val transport: Lane6Transport,
    val workplace: String,
    val userId: String,
) {
    // No role names here on purpose: the web decides from capabilities and grants, so these
    // screens ask the server - each payload carries its own canManage or canWrite - instead of
    // reading a role label and guessing what it is allowed to do.

    suspend fun read(path: String): MobileHttpResult = transport.read(path)

    suspend fun write(path: String, body: String, idempotencyKey: String? = null): MobileHttpResult =
        transport.write(path, body, idempotencyKey)

    suspend fun upload(path: String, filename: String, mime: String, bytes: ByteArray): MobileHttpResult =
        transport.upload(path, filename, mime, bytes)

    companion object {
        fun query(value: String): String = java.net.URLEncoder.encode(value, "UTF-8")
    }
}

/** Every status a lane screen can meet, said in words a person can act on. */
internal fun lane6Error(status: Int): Int = when (status) {
    403 -> R.string.lane6_denied
    404 -> R.string.lane6_missing
    429 -> R.string.lane6_rate_limited
    else -> R.string.lane6_unavailable
}

/** A pushed work page: top bar with back, one scrolling column, no bottom bar. */
@Composable
internal fun Lane6Page(title: String, onBack: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit) {
    FiveHrScreenScaffold(topBar = { FiveHrTopBar(title, onBack, actions) }, bottomBar = {},
        toastHostState = remember { SnackbarHostState() }) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).verticalScroll(rememberScrollState())
            .padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp), content = content)
    }
}

/** Read once, then show the page. [key] decides which read this is; bump [reload] to read again. */
@Composable
internal fun <T : Any> Lane6Load(key: Any?, reload: Int, onSessionRejected: () -> Unit,
    fetch: suspend () -> MobileHttpResult, parse: (String) -> T,
    content: @Composable (T) -> Unit) {
    var data by remember(key) { mutableStateOf<T?>(null) }
    var attempt by remember(key) { mutableIntStateOf(0) }
    var error by remember(key) { mutableIntStateOf(0) }
    var loading by remember(key) { mutableStateOf(true) }
    LaunchedEffect(key, reload, attempt) {
        loading = true
        error = 0
        try {
            val response = fetch()
            when (response.status) {
                200 -> data = withContext(Dispatchers.Default) { parse(response.body) }
                401 -> onSessionRejected()
                else -> error = lane6Error(response.status)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            error = R.string.lane6_unavailable
        } finally {
            loading = false
        }
    }
    val loaded = data
    if (loaded != null) content(loaded)
    else if (loading) FiveHrStatePanel(StatePanelState.Loading, stringResource(R.string.mobile_connecting))
    else FiveHrStatePanel(
        if (error == R.string.lane6_denied) StatePanelState.NoAccess else StatePanelState.Error,
        stringResource(if (error != 0) error else R.string.lane6_unavailable),
        onRetry = { attempt++ })
}

/** A section title over a grouped list, the shape every Settings page uses. */
@Composable
internal fun Lane6Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = FiveHrTheme.textStyles.smallBold, color = FiveHrTheme.colors.textQuiet,
            modifier = Modifier.padding(start = 4.dp))
        FiveHrGroupedList(title = null, content = content)
    }
}

/** A quiet number or word at the end of a row. */
@Composable
internal fun Lane6Value(text: String, attention: Boolean = false) {
    Text(text, style = FiveHrTheme.textStyles.smallBold,
        color = if (attention) FiveHrTheme.colors.attentionInk else FiveHrTheme.colors.textQuiet,
        maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** The count pill the web puts on a conversation or a queue. */
@Composable
internal fun Lane6Badge(count: Int, mention: Boolean = false) {
    if (count <= 0) return
    Box(Modifier.clip(FiveHrTheme.shapes.pill)
        .background(if (mention) FiveHrTheme.colors.attentionTint else FiveHrTheme.colors.brandTint)
        .padding(horizontal = 8.dp, vertical = 2.dp)) {
        Text(if (mention) "@" + count else count.toString(), style = FiveHrTheme.textStyles.smallBold,
            color = if (mention) FiveHrTheme.colors.attentionInk else FiveHrTheme.colors.brand)
    }
}

/** One line of text that belongs to a record rather than to a control. */
@Composable
internal fun Lane6Caption(text: String) {
    Text(text, style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
}

/** A small tinted chip, used for mentions, file kinds and audit actions. */
@Composable
internal fun Lane6Chip(text: String, brand: Boolean = true) {
    Box(Modifier.clip(FiveHrTheme.shapes.pill)
        .background(if (brand) FiveHrTheme.colors.brandTint else FiveHrTheme.colors.groupSurface)
        .padding(horizontal = 10.dp, vertical = 4.dp)) {
        Text(text, style = FiveHrTheme.textStyles.smallBold,
            color = if (brand) FiveHrTheme.colors.brand else FiveHrTheme.colors.textQuiet)
    }
}

/** A labelled value pair, for detail blocks that are read rather than edited. */
@Composable
internal fun Lane6DetailRow(label: String, value: String?) {
    if (value.isNullOrBlank()) return
    Row(Modifier.fillMaxWidth().heightIn(min = FiveHrSpacing.RowMinHeight)
        .padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, Modifier.weight(1f), style = FiveHrTheme.textStyles.small,
            color = FiveHrTheme.colors.textQuiet)
        Text(value, style = FiveHrTheme.textStyles.smallBold, color = FiveHrTheme.colors.ink,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
    HorizontalDivider(color = FiveHrTheme.colors.lineRow)
}

/** A row that opens something, with a leading glyph tile like Settings V85. */
@Composable
internal fun Lane6NavRow(title: String, subtitle: String?, glyph: String, onClick: () -> Unit,
    end: (@Composable () -> Unit)? = null) {
    FiveHrGroupRow(title, subtitle, onClick = onClick,
        start = { Lane6GlyphTile(glyph) }, end = end)
}

/** The 30dp solid colour tile the web puts at the start of a settings row. */
@Composable
internal fun Lane6GlyphTile(glyph: String, tone: Lane6Tone = Lane6Tone.Brand) {
    val c = FiveHrTheme.colors
    val fill = when (tone) {
        Lane6Tone.Brand -> c.brandTint
        Lane6Tone.Attention -> c.attentionTint
        Lane6Tone.Danger -> c.failedTint
        Lane6Tone.Quiet -> c.groupSurface
    }
    val ink = when (tone) {
        Lane6Tone.Brand -> c.brand
        Lane6Tone.Attention -> c.attentionInk
        Lane6Tone.Danger -> c.failed
        Lane6Tone.Quiet -> c.textQuiet
    }
    Box(Modifier.size(30.dp).clip(FiveHrTheme.shapes.control).background(fill),
        contentAlignment = Alignment.Center) {
        FiveGlyph(glyph, Modifier.size(18.dp), ink)
    }
}

internal enum class Lane6Tone { Brand, Attention, Danger, Quiet }

/** A quiet text button that sits under a list instead of competing with its rows. */
@Composable
internal fun Lane6TextAction(label: String, onClick: () -> Unit, enabled: Boolean = true) {
    TextButton(onClick, enabled = enabled, modifier = Modifier.heightIn(min = 48.dp)) {
        Text(label, style = FiveHrTheme.textStyles.smallBold,
            color = if (enabled) FiveHrTheme.colors.brand else FiveHrTheme.colors.disabledText)
    }
}

/** A block of text that reads as one record, used for daybook entries and audit lines. */
@Composable
internal fun Lane6Record(title: String, meta: String?, body: String?, onClick: (() -> Unit)? = null,
    end: (@Composable () -> Unit)? = null) {
    Column(Modifier.fillMaxWidth()
        .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
        .padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, Modifier.weight(1f), style = FiveHrTheme.textStyles.itemTitle.copy(
                fontWeight = FontWeight.SemiBold), maxLines = 2, overflow = TextOverflow.Ellipsis)
            end?.invoke()
        }
        if (meta != null) Lane6Caption(meta)
        if (body != null) Text(body, style = FiveHrTheme.textStyles.body,
            color = FiveHrTheme.colors.text, maxLines = 4, overflow = TextOverflow.Ellipsis)
    }
    HorizontalDivider(color = FiveHrTheme.colors.lineRow)
}

/** "2026-12-18T09:04:00Z" reads as "18 Dec, 09:04" on the phone, in the app's language. */
@Composable
internal fun lane6Stamp(value: String?): String? {
    if (value.isNullOrBlank()) return null
    val locale = fiveHrDateLocale()
    return runCatching {
        java.time.OffsetDateTime.parse(value).atZoneSameInstant(java.time.ZoneId.systemDefault())
            .format(java.time.format.DateTimeFormatter.ofPattern("d MMM, HH:mm", locale))
    }.recoverCatching {
        java.time.LocalDateTime.parse(value)
            .format(java.time.format.DateTimeFormatter.ofPattern("d MMM, HH:mm", locale))
    }.getOrNull() ?: value
}

/**
 * Binds the lane's seam to the app's session. The session owns the token, the refresh, the
 * workplace header, the idempotency header and the multipart writer; these screens only name a
 * path and the file.
 */
internal fun lane6Api(session: MobileSession, workplace: String, userId: String): Lane6Api =
    Lane6Api(object : Lane6Transport {
        override suspend fun read(path: String): MobileHttpResult = session.call(path)
        override suspend fun write(path: String, body: String, idempotencyKey: String?): MobileHttpResult =
            session.call(path, "POST", body, idempotencyKey)

        /** The file part travels as "file", the field name every mobile upload route reads. */
        override suspend fun upload(path: String, filename: String, mime: String,
            bytes: ByteArray): MobileHttpResult =
            session.upload(path, emptyMap(), filename, mime, bytes)
    }, workplace, userId)

/**
 * A page whose rows are lazy. The rows a phone must not compose in full - a fifty-message thread,
 * a hundred audit lines - are items of a LazyColumn with their own keys, so scrolling stays smooth
 * and a refresh does not rebuild the list.
 */
@Composable
internal fun <T : Any, R> Lane6LazyRows(
    title: String, onBack: () -> Unit, loadKey: Any?, reload: Int,
    onSessionRejected: () -> Unit,
    fetch: suspend () -> MobileHttpResult, parse: (String) -> T,
    rows: (T) -> List<R>, rowKey: (R) -> Any, empty: Int,
    bottomBar: @Composable () -> Unit = {},
    scrollToEnd: Boolean = false,
    header: @Composable (T) -> Unit = {},
    footer: @Composable (T) -> Unit = {},
    // A page whose own note already says why it is empty (Finance hides pay from someone who may
    // open the page but not read pay) must not also draw "nothing to show" under it, because the
    // two read as one message: that there is nothing there.
    emptyExplainedBy: (T) -> Boolean = { false },
    // The parsed page itself, for a screen that needs more than the rows to draw them - an edit
    // sheet needs every field the page holds, not only the one that was tapped.
    onData: (T?) -> Unit = {},
    row: @Composable (R) -> Unit,
) {
    var data by remember(loadKey) { mutableStateOf<T?>(null) }
    var attempt by remember(loadKey) { mutableIntStateOf(0) }
    var error by remember(loadKey) { mutableIntStateOf(0) }
    var loading by remember(loadKey) { mutableStateOf(true) }
    val state = rememberLazyListState()
    LaunchedEffect(loadKey, reload, attempt) {
        loading = true
        error = 0
        try {
            val response = fetch()
            when (response.status) {
                200 -> data = withContext(Dispatchers.Default) { parse(response.body) }
                401 -> onSessionRejected()
                else -> error = lane6Error(response.status)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            error = R.string.lane6_unavailable
        } finally {
            loading = false
        }
    }
    val loaded = data
    LaunchedEffect(loaded) { onData(loaded) }
    LaunchedEffect(loaded, scrollToEnd) {
        if (loaded != null && scrollToEnd) {
            val count = rows(loaded).size
            if (count > 0) state.scrollToItem(count)
        }
    }
    // The bottom slot of the scaffold is dropped while the keyboard is up, which took a chat's
    // composer away the moment it was tapped. The bar lives in the content instead, lifted by the
    // keyboard's own inset, so typing never hides the thing being typed into.
    FiveHrScreenScaffold(topBar = { FiveHrTopBar(title, onBack) }, bottomBar = {},
        toastHostState = remember { SnackbarHostState() }) { insets ->
        Column(Modifier.fillMaxSize().padding(insets)) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = state,
            contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(0.dp)) {
            if (loaded == null) {
                item(key = "state") {
                    if (loading) FiveHrStatePanel(StatePanelState.Loading, stringResource(R.string.mobile_connecting))
                    else FiveHrStatePanel(
                        if (error == R.string.lane6_denied) StatePanelState.NoAccess else StatePanelState.Error,
                        stringResource(if (error != 0) error else R.string.lane6_unavailable),
                        onRetry = { attempt++ })
                }
            } else {
                item(key = "header") {
                    Column(Modifier.fillMaxWidth().padding(bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)) { header(loaded) }
                }
                val list = rows(loaded)
                if (list.isEmpty()) {
                    if (!emptyExplainedBy(loaded)) {
                        item(key = "empty") {
                            FiveHrStatePanel(StatePanelState.Empty, stringResource(empty))
                        }
                    }
                } else {
                    items(list, key = { rowKey(it) }) { one ->
                        Box(Modifier.fillMaxWidth().background(FiveHrTheme.colors.surface)) { row(one) }
                    }
                }
                item(key = "footer") {
                    Column(Modifier.fillMaxWidth().padding(top = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)) { footer(loaded) }
                }
            }
        }
        // The bar sits under the list and above the keyboard, in the content where it cannot be
        // dropped: a chat's composer has to stay reachable while it is being typed into.
        Column(Modifier.fillMaxWidth().imePadding()) { bottomBar() }
        }
    }
}

/**
 * Opens one of the web app's own pages in the browser - signup and password reset are the web's
 * flows with the web's protections, so the phone hands the person to them rather than
 * reimplementing them in Kotlin.
 *
 * The host is the environment this build is pointed at, not a constant: a staging build opens
 * staging and a production build opens production. A hardcoded host would send someone to the
 * wrong workspace, and their account would look as if it had vanished.
 */
internal fun lane6OpenWeb(context: android.content.Context, path: String) {
    val url = BuildConfig.FIVEHR_API_BASE_URL.trimEnd('/') + path
    val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}

/**
 * The sentence the server sent with a refusal. The web's write actions each carry their own
 * wording for a refused write, and the phone shows it rather than inventing a second opinion;
 * null when the body carries none, and the caller falls back to its own line.
 */
internal fun lane6ServerMessage(body: String): String? = try {
    val json = JSONObject(body)
    listOf("message", "error", "detail").firstNotNullOfOrNull { key ->
        if (json.isNull(key)) null else json.optString(key).trim().ifBlank { null }
    }?.take(300)
} catch (_: Exception) { null }
