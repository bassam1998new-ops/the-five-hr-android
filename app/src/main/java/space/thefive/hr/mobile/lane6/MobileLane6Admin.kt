package space.thefive.hr.mobile

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import space.thefive.hr.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrTheme

/**
 * The company's own pages: settings, billing, hiring, Dina's limits, reports, the audit trail,
 * developer keys, an import, money in and out, tasks, the calendar, projects, equipment, release
 * notes, support and the search across all of it.
 *
 * One surface draws them all, because on the web they are the same shape - a title, what the page
 * is, filters, and rows - and because the phone must show whatever the server says the person may
 * see rather than a second opinion about it.
 */
@Composable
internal fun Lane6AdminHub(api: Lane6Api, onBack: () -> Unit, onOpen: (Lane6AdminAreaKey) -> Unit) {
    BackHandler { onBack() }
    Lane6Page(stringResource(R.string.lane6_admin_title), onBack) {
        FiveHrMessage(stringResource(R.string.lane6_admin_note))
        val groups = listOf(
            stringResource(R.string.lane6_admin_group_company) to listOf(
                Lane6AdminAreaKey.Company, Lane6AdminAreaKey.Billing, Lane6AdminAreaKey.Hiring,
                Lane6AdminAreaKey.DinaLimits),
            stringResource(R.string.lane6_admin_group_work) to listOf(
                Lane6AdminAreaKey.Tasks, Lane6AdminAreaKey.Calendar, Lane6AdminAreaKey.Projects,
                Lane6AdminAreaKey.Assets, Lane6AdminAreaKey.Finance),
            stringResource(R.string.lane6_admin_group_records) to listOf(
                Lane6AdminAreaKey.Reports, Lane6AdminAreaKey.Audit, Lane6AdminAreaKey.Import,
                Lane6AdminAreaKey.Developer),
            stringResource(R.string.lane6_admin_group_help) to listOf(
                Lane6AdminAreaKey.Updates, Lane6AdminAreaKey.Support, Lane6AdminAreaKey.Search),
        )
        groups.forEach { (title, areas) ->
            Lane6Section(title) {
                areas.forEach { area ->
                    Lane6NavRow(stringResource(area.label), stringResource(area.detail), area.glyph,
                        onClick = { onOpen(area) },
                        end = null)
                }
            }
        }
        Lane6Caption(stringResource(R.string.lane6_admin_hint))
    }
}

/** An import larger than this is refused before it is read into memory. */
private const val LANE6_MAX_IMPORT_BYTES = 4L * 1024 * 1024

/** One area. The same page for all of them, filled by the server. */
@Composable
internal fun Lane6AdminAreaScreen(api: Lane6Api, area: Lane6AdminAreaKey, onBack: () -> Unit,
    onSessionRejected: () -> Unit) {
    var filter by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var applied by remember { mutableStateOf("") }
    var reload by remember { mutableIntStateOf(0) }
    var sending by remember { mutableStateOf(false) }
    var actionError by remember { mutableIntStateOf(0) }
    var actionDone by remember { mutableStateOf(false) }
    var compose by remember { mutableStateOf(false) }
    var subject by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current.applicationContext
    val importName = stringResource(R.string.lane6_admin_import_pick)

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        sending = true
        actionError = 0
        actionDone = false
        scope.launch {
            try {
                // The provider's own size decides first: a huge file is refused before it is read.
                val size = withContext(Dispatchers.IO) {
                    runCatching { context.contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize } }
                        .getOrNull() ?: -1L
                }
                val text: String? = if (size > LANE6_MAX_IMPORT_BYTES) null else withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use {
                        it.readBytes().toString(Charsets.UTF_8)
                    }
                }
                if (size > LANE6_MAX_IMPORT_BYTES || (text?.length ?: 0) > 2_000_000) {
                    actionError = R.string.lane6_admin_import_too_large
                } else if (text.isNullOrBlank()) {
                    actionError = R.string.lane6_admin_import_failed
                } else {
                    val body = JSONObject().put("csv", text)
                        .put("filename", uri.lastPathSegment ?: importName)
                    val response = api.write("/api/mobile/v1/admin/import", body.toString(),
                        java.util.UUID.randomUUID().toString())
                    when (response.status) {
                        200, 201 -> { actionDone = true; reload++ }
                        401 -> onSessionRejected()
                        403 -> actionError = R.string.lane6_denied
                        422 -> actionError = R.string.lane6_admin_import_invalid
                        else -> actionError = lane6Error(response.status)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                actionError = R.string.lane6_admin_import_failed
            } finally {
                sending = false
            }
        }
    }

    BackHandler { onBack() }
    val path = "/api/mobile/v1/admin/" + area.key +
        (filter?.let { "?filter=" + Lane6Api.query(it) } ?: "") +
        (if (applied.isBlank()) "" else (if (filter == null) "?" else "&") + "q=" + Lane6Api.query(applied))

    Lane6LazyRows(title = stringResource(area.label), onBack = onBack,
        loadKey = area.key + "|" + filter + "|" + applied, reload = reload,
        onSessionRejected = onSessionRejected,
        fetch = { api.read(path) },
        parse = { Lane6AdminArea.parse(it, api.workplace) },
        rows = { it.rows }, rowKey = { it.id },
        empty = R.string.lane6_admin_empty,
        header = { page ->
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (page.note != null) FiveHrMessage(page.note)
                if (actionError != 0) FiveHrMessage(stringResource(actionError), MessageTone.Attention)
                if (actionDone) FiveHrMessage(stringResource(R.string.lane6_admin_done))
                if (page.searchable) {
                    Row(Modifier.fillMaxWidth(),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FiveField(stringResource(R.string.lane6_admin_search_field), query,
                            { query = it.take(80) }, modifier = Modifier.weight(1f),
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                                imeAction = androidx.compose.ui.text.input.ImeAction.Search))
                        FiveSecondaryButton(stringResource(R.string.lane6_admin_search_go), {
                            applied = query.trim()
                        }, modifier = Modifier.width(96.dp), enabled = !sending)
                    }
                }
                if (page.filters.isNotEmpty()) {
                    val labels = listOf(stringResource(R.string.lane6_admin_filter_all)) +
                        page.filters.map { it.label + if (it.count > 0) " (" + it.count + ")" else "" }
                    val selected = page.filters.indexOfFirst { it.id == filter } + 1
                    FiveHrFilterStrip(labels, selected) { index ->
                        filter = if (index == 0) null else page.filters[index - 1].id
                    }
                }
            }
        },
        footer = { page ->
            when (area) {
                Lane6AdminAreaKey.Import -> if (page.canWrite) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        FivePrimaryButton(stringResource(R.string.lane6_admin_import_pick), {
                            picker.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain"))
                        }, enabled = !sending,
                            status = if (sending) ButtonFeedbackStatus.Busy else ButtonFeedbackStatus.Idle)
                        Lane6Caption(stringResource(R.string.lane6_admin_import_hint))
                    }
                } else Unit
                Lane6AdminAreaKey.Support -> if (page.canWrite) {
                    FiveSecondaryButton(stringResource(R.string.lane6_admin_support_new), { compose = true },
                        tinted = true)
                } else Unit
                else -> Lane6TextAction(stringResource(R.string.lane6_admin_refresh), { reload++ })
            }
        },
        row = { row ->
            FiveHrGroupRow(row.title,
                listOfNotNull(row.subtitle, row.value).joinToString(" · ").ifBlank { null },
                start = { Lane6GlyphTile(row.glyph ?: area.glyph) },
                end = row.status?.let { status ->
                    {
                        Lane6Chip(status,
                            brand = status.lowercase() in
                                setOf("paid", "active", "done", "approved", "delivered"))
                    }
                },
                metadata = null,
                modifier = Modifier.testTag("lane6-admin-" + row.id))
        })

    if (compose) {
        FiveHrBottomSheet(stringResource(R.string.lane6_admin_support_new), { compose = false },
            canDismiss = { !sending }) {
            FiveField(stringResource(R.string.lane6_admin_support_subject), subject, { subject = it.take(120) },
                enabled = !sending)
            FiveHrTextareaField(stringResource(R.string.lane6_admin_support_message), message,
                { message = it.take(4000) })
            if (actionError != 0) FiveHrMessage(stringResource(actionError), MessageTone.Attention)
            FivePrimaryButton(stringResource(R.string.lane6_admin_support_send), {
                if (!sending) {
                    sending = true
                    actionError = 0
                    scope.launch {
                        try {
                            val body = JSONObject().put("subject", subject.trim())
                                .put("body", message.trim())
                            val response = api.write("/api/mobile/v1/admin/support", body.toString(),
                                java.util.UUID.randomUUID().toString())
                            when (response.status) {
                                200, 201 -> { compose = false; subject = ""; message = ""; actionDone = true; reload++ }
                                401 -> onSessionRejected()
                                403 -> actionError = R.string.lane6_denied
                                else -> actionError = lane6Error(response.status)
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            actionError = R.string.lane6_unavailable
                        } finally {
                            sending = false
                        }
                    }
                }
            }, enabled = subject.trim().length >= 4 && message.trim().length >= 10 && !sending,
                disabledReason = stringResource(R.string.lane6_admin_support_hint),
                status = if (sending) ButtonFeedbackStatus.Busy else ButtonFeedbackStatus.Idle)
        }
    }
}
