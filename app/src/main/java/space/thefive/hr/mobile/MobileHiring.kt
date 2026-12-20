package space.thefive.hr.mobile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.json.JSONObject
import space.thefive.hr.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrTheme

/* HIRING, ON THE PHONE.
 *
 * The web's hiring dock has six rooms; a phone bar holds five, so the bar is Pipeline, Roles,
 * Interviews, Links and Archive, and the two rooms the dock gives a tab of their own live inside
 * them: the CV import sits with the links (the dock calls that tab "Import & Links"), and Dina's
 * interviews are the second segment of Interviews.
 *
 * Every screen reads through [HiringGateway]. Nothing here builds a URL, parses a body or decides
 * what a person may see: the server does that, with the caller's own session, and a refusal is
 * drawn as a refusal.
 */

/** One tab's read: loading, the parsed answer, a refusal, or a failure with its sentence. The
 * answer rides on the base class so a screen reads `read.value` without a cast. */
internal sealed class HiringRead<out T>(val value: T? = null) {
    object Loading : HiringRead<Nothing>()
    class Ready<T>(value: T) : HiringRead<T>(value)
    class Failed(val message: Int, val notOnThePhone: Boolean = false) : HiringRead<Nothing>()
    object NoAccess : HiringRead<Nothing>()
}

/** Read one hiring route and keep the last answer while the next one is in flight. A 401 leaves the
 * decision to the caller (it clears the session); a 403 is the server's refusal, never an empty
 * list; a route that has not landed says so instead of asking the person to try again. */
@Composable
internal fun <T> rememberHiringRead(
    workplace: String,
    key: Any?,
    attempt: Int,
    read: suspend () -> MobileHttpResult,
    parse: (String) -> T,
    onSessionRejected: () -> Unit,
): HiringRead<T> {
    var state by remember(workplace, key) { mutableStateOf<HiringRead<T>>(HiringRead.Loading) }
    LaunchedEffect(workplace, key, attempt) {
        state = HiringRead.Loading
        try {
            val response = read()
            state = when (response.status) {
                200 -> {
                    val parsed = runCatching { parse(response.body) }
                    if (parsed.isSuccess) HiringRead.Ready(parsed.getOrThrow())
                    else HiringRead.Failed(R.string.mobile_unavailable)
                }
                401 -> { onSessionRejected(); HiringRead.Loading }
                403 -> HiringRead.NoAccess
                404 -> HiringRead.Failed(R.string.mobile_hiring_gone)
                HIRING_ROUTE_MISSING -> HiringRead.Failed(R.string.mobile_hiring_not_on_phone, true)
                429 -> HiringRead.Failed(R.string.mobile_rate_limited)
                else -> HiringRead.Failed(R.string.mobile_unavailable)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            state = HiringRead.Failed(R.string.mobile_unavailable)
        }
    }
    return state
}

/** The shared panel for a failed read, so every hiring tab answers the same way. */
@Composable
internal fun HiringReadPanel(state: HiringRead<*>, onRetry: () -> Unit) {
    when (state) {
        is HiringRead.Failed -> FiveHrStatePanel(
            if (state.notOnThePhone) StatePanelState.Empty else StatePanelState.Error,
            stringResource(state.message),
            onRetry = if (state.notOnThePhone) null else onRetry)
        HiringRead.NoAccess -> FiveHrStatePanel(StatePanelState.NoAccess, stringResource(R.string.mobile_hiring_denied))
        else -> Unit
    }
}

internal enum class HiringTab(val id: String, val label: Int, val glyph: String) {
    Pipeline("pipeline", R.string.mobile_hiring_tab_pipeline, "people"),
    Roles("roles", R.string.mobile_hiring_tab_roles, "document"),
    Interviews("interviews", R.string.mobile_hiring_tab_interviews, "calendar"),
    Links("links", R.string.mobile_hiring_tab_links, "office"),
    Archive("archive", R.string.mobile_hiring_tab_archive, "empty"),
}

/** Hiring, wired to the shared client. The integrator owns the call site; this keeps the shape it
 * already has, so the navigation graph does not change. */
@Composable
internal fun MobileHiring(session: MobileSession, workplace: String, userId: String,
    onBack: () -> Unit, onSessionRejected: () -> Unit) {
    HiringFlow(SessionHiringGateway(session), workplace, onBack, onSessionRejected)
}

@Composable
internal fun HiringFlow(gateway: HiringGateway, workplace: String,
    onBack: () -> Unit, onSessionRejected: () -> Unit) {
    var tab by remember(workplace) { mutableStateOf(HiringTab.Pipeline) }
    var rolesAttempt by remember(workplace) { mutableIntStateOf(0) }
    var creatingRole by remember(workplace) { mutableStateOf(false) }
    var editingRole by remember(workplace) { mutableStateOf<HiringRole?>(null) }
    val toast = remember { SnackbarHostState() }

    // The role form is a screen of its own: it takes the whole window, with one bar, so the tab bar
    // and the Hiring bar are not stacked under a second back arrow.
    if (creatingRole || editingRole != null) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            HiringRoleEditor(gateway, workplace, editingRole, toast,
                onClose = { creatingRole = false; editingRole = null },
                onSaved = { creatingRole = false; editingRole = null; rolesAttempt++ },
                onSessionRejected = onSessionRejected)
        }
        return
    }

    // Back returns to the pipeline from any other tab, and leaves Hiring from the pipeline. The
    // old form disabled the handler on the pipeline tab, so back closed the whole app.
    BackHandler { if (tab != HiringTab.Pipeline) tab = HiringTab.Pipeline else onBack() }
    FiveHrScreenScaffold(topBar = {
        FiveHrTopBar(stringResource(R.string.mobile_hiring_title), onBack)
    }, bottomBar = {
        FiveHrBottomBar(HiringTab.entries.map { NavDestination(it.id, stringResource(it.label), it.glyph) },
            tab.id) { id -> tab = HiringTab.entries.firstOrNull { it.id == id } ?: HiringTab.Pipeline }
    }, toastHostState = toast) { insets ->
        Box(Modifier.fillMaxSize().padding(insets)) {
            when (tab) {
                HiringTab.Pipeline -> HiringPipelineTab(gateway, workplace, toast, onSessionRejected)
                HiringTab.Roles -> HiringRolesTab(gateway, workplace, toast, rolesAttempt,
                    onNew = { creatingRole = true }, onEdit = { editingRole = it },
                    onSessionRejected = onSessionRejected)
                HiringTab.Interviews -> HiringInterviewsTab(gateway, workplace, toast, onSessionRejected)
                HiringTab.Links -> HiringLinksTab(gateway, workplace, toast, onSessionRejected)
                HiringTab.Archive -> HiringArchiveTab(gateway, workplace, toast, onSessionRejected)
            }
        }
    }
}

/** The board: the org's own stages, in its own order, and who is on each.
 *
 * A candidate with no application sits in the talent pool below the board. They are shown, because
 * the workspace knows them, and no stage is invented for them. */
@Composable
private fun HiringPipelineTab(gateway: HiringGateway, workplace: String, toast: SnackbarHostState,
    onSessionRejected: () -> Unit) {
    var attempt by remember(workplace) { mutableIntStateOf(0) }
    val read = rememberHiringRead(workplace, "board", attempt, { gateway.board() },
        { HiringBoard.parse(it) }, onSessionRejected)
    var query by remember(workplace) { mutableStateOf("") }
    var stageKey by remember(workplace) { mutableStateOf<String?>(null) }
    var open by remember(workplace) { mutableStateOf<HiringCandidate?>(null) }
    val scroll = rememberScrollState()

    val board = read.value
    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (read !is HiringRead.Ready) {
            HiringReadPanel(read) { attempt++ }
        } else if (board == null || !board.allowed) {
            FiveHrStatePanel(StatePanelState.NoAccess, stringResource(R.string.mobile_hiring_denied))
        } else {
            FiveField(stringResource(R.string.mobile_hiring_search), query, { query = it },
                hint = stringResource(R.string.mobile_hiring_search_hint),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search))
            val filters = HiringFilters(query = query, stageKey = stageKey)
            val shown = filterCandidates(board.candidates, filters)
            if (board.candidates.isEmpty()) {
                FiveHrStatePanel(StatePanelState.Empty, stringResource(R.string.mobile_hiring_empty))
            } else {
                val options = buildList {
                    add(stringResource(R.string.mobile_hiring_all) + " · " + board.candidates.size)
                    board.stages.forEach { stage ->
                        add(stage.label + " · " + board.candidates.count { it.stageKey == stage.key })
                    }
                }
                val selected = board.stages.indexOfFirst { it.key == stageKey } + 1
                FiveHrFilterStrip(options, if (selected < 0) 0 else selected) { index ->
                    stageKey = if (index <= 0) null else board.stages.getOrNull(index - 1)?.key
                }
                if (shown.isEmpty()) {
                    FiveHrStatePanel(StatePanelState.Empty,
                        stringResource(R.string.mobile_hiring_no_match),
                        actionLabel = stringResource(R.string.mobile_hiring_clear),
                        onAction = { query = ""; stageKey = null })
                }
                board.stages.forEach { stage ->
                    val inStage = shown.filter { it.stageKey == stage.key }
                    if (inStage.isNotEmpty()) {
                        FiveHrGroupedList(stage.label + " · " + inStage.size) {
                            inStage.forEach { candidate ->
                                HiringCandidateRow(candidate) { open = candidate }
                            }
                        }
                    }
                }
                val pooled = shown.filter { it.inPool }
                if (pooled.isNotEmpty()) {
                    FiveHrGroupedList(stringResource(R.string.mobile_hiring_pool)) {
                        pooled.forEach { candidate -> HiringCandidateRow(candidate) { open = candidate } }
                    }
                }
            }
            FiveSecondaryButton(stringResource(R.string.mobile_refresh_access), { attempt++ })
        }
    }

    val candidate = open
    if (candidate != null) {
        HiringCandidateSheet(candidate, board, gateway, workplace, toast,
            onDismiss = { open = null },
            onMoved = { attempt++ },
            onSessionRejected = onSessionRejected)
    }
}

@Composable
private fun HiringCandidateRow(candidate: HiringCandidate, onOpen: () -> Unit) {
    FiveHrGroupRow(
        title = candidate.name,
        subtitle = candidate.line.ifBlank { stringResource(R.string.mobile_hiring_no_title) },
        metadata = candidate.daysInStage?.let { fiveHrQuantityString(R.plurals.mobile_hiring_days_plural, it, it) },
        start = { FiveHrAvatar(candidate.name) },
        onClick = onOpen,
        modifier = Modifier.testTag("mobile-candidate-" + candidate.id))
}

/** The drawer the board opens: who this is, and the two things a phone can do about them — move
 * them to another stage, or take them off the board. Offers, notes and the CV stay on the web. */
@Composable
private fun HiringCandidateSheet(candidate: HiringCandidate, board: HiringBoard?, gateway: HiringGateway,
    workplace: String, toast: SnackbarHostState, onDismiss: () -> Unit, onMoved: () -> Unit,
    onSessionRejected: () -> Unit) {
    val scope = rememberCoroutineScope()
    var busy by remember(candidate.id) { mutableStateOf(false) }
    var error by remember(candidate.id) { mutableIntStateOf(0) }
    var movedSince by remember(candidate.id) { mutableStateOf(false) }
    var confirmingArchive by remember(candidate.id) { mutableStateOf(false) }
    val applicationId = candidate.applicationId
    val targets = if (applicationId == null) emptyList() else moveTargets(board?.stages ?: emptyList(), candidate.stageKey)
    // The words a move or an archive will confirm with are built here: a click lambda is not a
    // composable, so the sentence is resolved while the sheet draws, not when the finger lands.
    val movedMessages = targets.associate { it.key to stringResource(R.string.mobile_hiring_moved, candidate.name, it.label) }
    val archivedMessage = stringResource(R.string.mobile_hiring_archived, candidate.name)

    fun move(to: HiringStage, done: String) {
        if (applicationId == null || busy) return
        busy = true; error = 0; movedSince = false
        scope.launch {
            try {
                val response = gateway.moveCandidate(applicationId, to.key, candidate.stageKey,
                    candidate.version, hiringKey())
                when (response.status) {
                    200, 204 -> {
                        toast.showSnackbar(done)
                        onMoved()
                        onDismiss()
                    }
                    401 -> onSessionRejected()
                    403 -> error = R.string.mobile_access_denied
                    409 -> movedSince = true
                    429 -> error = R.string.mobile_rate_limited
                    HIRING_ROUTE_MISSING -> error = R.string.mobile_hiring_not_on_phone
                    else -> error = R.string.mobile_hiring_move_failed
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                error = R.string.mobile_unavailable
            } finally {
                busy = false
            }
        }
    }

    fun archive() {
        busy = true; error = 0
        scope.launch {
            try {
                val response = gateway.archiveCandidate(candidate.id, false)
                when (response.status) {
                    200, 204 -> {
                        toast.showSnackbar(archivedMessage)
                        onMoved()
                        onDismiss()
                    }
                    401 -> onSessionRejected()
                    403 -> error = R.string.mobile_access_denied
                    HIRING_ROUTE_MISSING -> error = R.string.mobile_hiring_not_on_phone
                    else -> error = R.string.mobile_hiring_archive_failed
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                error = R.string.mobile_unavailable
            } finally {
                busy = false
            }
        }
    }

    FiveHrBottomSheet(stringResource(R.string.mobile_hiring_candidate), onDismiss,
        canDismiss = { !busy }) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FiveHrAvatar(candidate.name, 48.dp)
            Column(Modifier.weight(1f)) {
                Text(candidate.name, style = FiveHrTheme.textStyles.itemTitle)
                Text(candidate.line.ifBlank { stringResource(R.string.mobile_hiring_no_title) },
                    style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
            }
        }
        FiveHrGroupedList {
            FiveHrGroupRow(stringResource(R.string.mobile_hiring_stage),
                candidate.stageLabel.ifBlank {
                    if (candidate.inPool) stringResource(R.string.mobile_hiring_pool) else "—"
                })
            candidate.roleTitle?.let { FiveHrGroupRow(stringResource(R.string.mobile_hiring_role), it) }
            candidate.source?.let { FiveHrGroupRow(stringResource(R.string.mobile_hiring_source), it) }
            candidate.daysInStage?.let {
                FiveHrGroupRow(stringResource(R.string.mobile_hiring_in_stage),
                    fiveHrQuantityString(R.plurals.mobile_hiring_days_plural, it, it))
            }
            candidate.match?.let {
                FiveHrGroupRow(stringResource(R.string.mobile_hiring_match), it.toString() + "%")
            }
        }
        if (targets.isNotEmpty()) {
            Text(stringResource(R.string.mobile_hiring_move_to), style = FiveHrTheme.textStyles.smallBold)
            FiveHrGroupedList {
                targets.forEach { stage ->
                    FiveHrGroupRow(stage.label, onClick = if (busy) null else ({ move(stage, movedMessages.getValue(stage.key)) }),
                        modifier = Modifier.testTag("mobile-move-" + stage.key))
                }
            }
        } else if (candidate.inPool) {
            Text(stringResource(R.string.mobile_hiring_pool_note), style = FiveHrTheme.textStyles.small,
                color = FiveHrTheme.colors.textQuiet)
        }
        if (movedSince) {
            FiveHrMessage(stringResource(R.string.mobile_hiring_moved_since), MessageTone.Attention)
        }
        if (error != 0) FiveHrMessage(stringResource(error), MessageTone.Attention)
        if (busy) FiveHrStatePanel(StatePanelState.Loading, stringResource(R.string.mobile_hiring_working))
        FiveSecondaryButton(stringResource(R.string.mobile_hiring_archive_candidate),
            { confirmingArchive = true }, enabled = !busy,
            disabledReason = stringResource(R.string.mobile_hiring_working))
        Text(stringResource(R.string.mobile_hiring_web_note), style = FiveHrTheme.textStyles.small,
            color = FiveHrTheme.colors.textQuiet)
    }
    if (confirmingArchive) {
        FiveHrDangerConfirm(
            title = stringResource(R.string.mobile_hiring_archive_candidate),
            question = stringResource(R.string.mobile_hiring_archive_question, candidate.name),
            confirmLabel = stringResource(R.string.mobile_hiring_archive_candidate),
            keepLabel = stringResource(R.string.att_cancel),
            onKeep = { confirmingArchive = false },
            onConfirm = { confirmingArchive = false; archive() })
    }
}

/** A JSON body for one write, built where the screen knows the fields. Kept out of the screens that
 * only read, so a typo in a key is one line to find. */
internal fun hiringJson(vararg pairs: Pair<String, Any?>): String {
    val json = JSONObject()
    pairs.forEach { (key, value) ->
        when (value) {
            null -> json.put(key, JSONObject.NULL)
            is Int, is Long, is Boolean, is Double -> json.put(key, value)
            is String -> json.put(key, value)
            is List<*> -> json.put(key, org.json.JSONArray(value))
            else -> json.put(key, value.toString())
        }
    }
    return json.toString()
}
