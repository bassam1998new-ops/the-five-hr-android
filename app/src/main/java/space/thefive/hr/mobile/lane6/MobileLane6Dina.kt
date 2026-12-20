package space.thefive.hr.mobile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.json.JSONObject
import space.thefive.hr.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrTheme

/**
 * Dina beyond the chat: the automations she runs, the company knowledge she answers from, the
 * files she made and the daybook of what she did. Each is a page of its own, reached from here,
 * so the chat stays the place a person talks and these stay the places a person checks.
 */
@Composable
internal fun Lane6DinaHub(api: Lane6Api, onBack: () -> Unit, onSessionRejected: () -> Unit,
    onChat: () -> Unit, onAutomations: () -> Unit, onKnowledge: () -> Unit, onFiles: () -> Unit,
    onDaybook: () -> Unit) {
    var reload by remember { mutableIntStateOf(0) }
    BackHandler { onBack() }
    Lane6Page(stringResource(R.string.lane6_dina_title), onBack) {
        Lane6Load(key = "dina-home", reload = reload, onSessionRejected = onSessionRejected,
            fetch = { api.read("/api/mobile/v1/dina") },
            parse = { Lane6DinaSummary.parse(it, api.workplace) }) { summary ->
            FiveHrNumberTiles(listOf(
                stringResource(R.string.lane6_dina_running) to summary.activeAutomations.toString(),
                stringResource(R.string.lane6_dina_today) to summary.daybookToday.toString()))
            Lane6Section(stringResource(R.string.lane6_dina_ask)) {
                FiveHrGroupRow(stringResource(R.string.lane6_dina_chat), null, onClick = onChat,
                    start = { FiveHrDinaRowPortrait() })
            }
            Lane6Section(stringResource(R.string.lane6_dina_work)) {
                Lane6NavRow(stringResource(R.string.lane6_dina_automations),
                    if (summary.automationsNeedAttention > 0)
                        fiveHrQuantityString(R.plurals.lane6_dina_automations_attention,
                            summary.automationsNeedAttention, summary.automationsNeedAttention)
                    else stringResource(R.string.lane6_dina_automations_detail),
                    "settings", onAutomations,
                    end = { Lane6Badge(summary.automationsNeedAttention, mention = true) })
                Lane6NavRow(stringResource(R.string.lane6_dina_knowledge),
                    if (summary.knowledgeStale > 0)
                        fiveHrQuantityString(R.plurals.lane6_dina_knowledge_stale,
                            summary.knowledgeStale, summary.knowledgeStale)
                    else fiveHrQuantityString(R.plurals.lane6_dina_knowledge_detail,
                        summary.knowledgeItems, summary.knowledgeItems),
                    "document", onKnowledge)
                Lane6NavRow(stringResource(R.string.lane6_dina_files),
                    fiveHrQuantityString(R.plurals.lane6_dina_files_detail,
                        summary.files, summary.files), "document", onFiles)
                Lane6NavRow(stringResource(R.string.lane6_dina_daybook),
                    stringResource(R.string.lane6_dina_daybook_detail), "clock", onDaybook)
            }
            if (!summary.canManage) {
                FiveHrMessage(stringResource(R.string.lane6_dina_read_only))
            }
            Lane6Caption(stringResource(R.string.lane6_dina_hint))
        }
    }
}

/** The automations, filtered the way the studio filters them. */
@Composable
internal fun Lane6Automations(api: Lane6Api, onBack: () -> Unit, onSessionRejected: () -> Unit,
    onOpen: (Lane6Automation) -> Unit) {
    var filter by remember { mutableIntStateOf(0) }
    var reload by remember { mutableIntStateOf(0) }
    BackHandler { onBack() }
    Lane6Page(stringResource(R.string.lane6_dina_automations), onBack) {
        Lane6Load(key = "automations", reload = reload, onSessionRejected = onSessionRejected,
            fetch = { api.read("/api/mobile/v1/dina/automations") },
            parse = { Lane6Automations.parse(it, api.workplace) }) { list ->
            FiveHrFilterStrip(listOf(
                stringResource(R.string.lane6_dina_filter_all),
                stringResource(R.string.lane6_dina_filter_active),
                stringResource(R.string.lane6_dina_filter_paused),
                stringResource(R.string.lane6_dina_filter_attention)), filter) { filter = it }
            val rows = list.items.filter { item ->
                when (filter) {
                    1 -> item.isActive
                    2 -> !item.isActive
                    3 -> item.needsAttention
                    else -> true
                }
            }
            if (rows.isEmpty()) {
                FiveHrStatePanel(StatePanelState.Empty, stringResource(R.string.lane6_dina_automations_empty))
            } else {
                Lane6Section(stringResource(R.string.lane6_dina_automations)) {
                    rows.forEach { item ->
                        FiveHrGroupRow(item.name,
                            item.trigger.ifBlank { stringResource(R.string.lane6_dina_no_trigger) },
                            onClick = { onOpen(item) },
                            start = { Lane6GlyphTile("settings", if (item.needsAttention) Lane6Tone.Attention else Lane6Tone.Brand) },
                            end = {
                                FiveHrStatusDot(
                                    stringResource(if (item.isActive) R.string.lane6_dina_active
                                    else R.string.lane6_dina_paused),
                                    if (item.isActive) FiveHrTheme.colors.done else FiveHrTheme.colors.textQuiet)
                            },
                            metadata = lane6Stamp(item.lastRunAt)?.let {
                                stringResource(R.string.lane6_dina_last_run, it)
                            },
                            modifier = Modifier.testTag("lane6-automation-" + item.id))
                    }
                }
            }
            Lane6TextAction(stringResource(R.string.lane6_dina_refresh), { reload++ })
        }
    }
}

/** One automation as the studio draws it: the steps in order, and the switch that stops it. */
@Composable
internal fun Lane6AutomationScreen(api: Lane6Api, automation: Lane6Automation, onBack: () -> Unit,
    onSessionRejected: () -> Unit) {
    var reload by remember(automation.id) { mutableIntStateOf(0) }
    var busy by remember(automation.id) { mutableStateOf(false) }
    var actionError by remember(automation.id) { mutableIntStateOf(0) }
    var catalog by remember(automation.id) { mutableStateOf<List<String>>(emptyList()) }
    var addSheet by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun post(path: String, body: JSONObject) {
        if (busy) return
        busy = true
        actionError = 0
        scope.launch {
            try {
                val response = api.write(path, body.toString(), java.util.UUID.randomUUID().toString())
                when (response.status) {
                    200, 201 -> reload++
                    401 -> onSessionRejected()
                    403 -> actionError = R.string.lane6_dina_admin_denied
                    else -> actionError = lane6Error(response.status)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                actionError = R.string.lane6_unavailable
            } finally {
                busy = false
            }
        }
    }

    BackHandler { onBack() }
    Lane6Page(automation.name, onBack) {
        Lane6Load(key = automation.id, reload = reload, onSessionRejected = onSessionRejected,
            fetch = { api.read("/api/mobile/v1/dina/automations/" + automation.id) },
            parse = { Lane6AutomationDetail.parse(it, api.workplace, automation.id) }) { detail ->
            FiveCard {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FiveHrStatusDot(
                        stringResource(if (detail.automation.isActive) R.string.lane6_dina_active
                        else R.string.lane6_dina_paused),
                        if (detail.automation.isActive) FiveHrTheme.colors.done else FiveHrTheme.colors.textQuiet)
                    Spacer(Modifier.weight(1f))
                    Lane6Caption(fiveHrQuantityString(R.plurals.lane6_dina_runs,
                        detail.automation.runs, detail.automation.runs))
                }
                Text(detail.automation.trigger.ifBlank { stringResource(R.string.lane6_dina_no_trigger) },
                    style = FiveHrTheme.textStyles.body)
                lane6Stamp(detail.automation.lastRunAt)?.let {
                    Lane6Caption(stringResource(R.string.lane6_dina_last_run, it))
                }
                if (actionError != 0) {
                    Text(stringResource(actionError), style = FiveHrTheme.textStyles.small,
                        color = FiveHrTheme.colors.failed)
                }
                if (detail.canEdit) {
                    FivePrimaryButton(
                        stringResource(if (detail.automation.isActive) R.string.lane6_dina_pause
                        else R.string.lane6_dina_resume), {
                            post("/api/mobile/v1/dina/automations/" + automation.id + "/status",
                                JSONObject().put("status",
                                    if (detail.automation.isActive) "paused" else "active"))
                        }, enabled = !busy,
                        status = if (busy) ButtonFeedbackStatus.Busy else ButtonFeedbackStatus.Idle)
                    FiveSecondaryButton(stringResource(R.string.lane6_dina_run_now), {
                        post("/api/mobile/v1/dina/automations/" + automation.id + "/run", JSONObject())
                    }, enabled = !busy, tinted = true)
                }
            }
            if (detail.steps.isEmpty()) {
                FiveHrStatePanel(StatePanelState.Empty, stringResource(R.string.lane6_dina_steps_empty))
            } else {
                Lane6Section(stringResource(R.string.lane6_dina_steps)) {
                    detail.steps.forEachIndexed { index, step ->
                        FiveHrGroupRow(step.title,
                            stringResource(R.string.lane6_dina_step, index + 1, step.kind),
                            onClick = if (detail.canEdit) {
                                {
                                    post("/api/mobile/v1/dina/automations/" + automation.id + "/steps/" + step.id,
                                        JSONObject().put("enabled", !step.enabled))
                                }
                            } else null,
                            start = { Lane6GlyphTile("check", if (step.enabled) Lane6Tone.Brand else Lane6Tone.Quiet) },
                            end = {
                                FiveHrStatusDot(
                                    stringResource(if (step.enabled) R.string.lane6_dina_step_on
                                    else R.string.lane6_dina_step_off),
                                    if (step.enabled) FiveHrTheme.colors.done else FiveHrTheme.colors.textQuiet)
                            })
                    }
                }
            }
            if (detail.canEdit) {
                FiveSecondaryButton(stringResource(R.string.lane6_dina_add_step), {
                    addSheet = true
                    scope.launch {
                        try {
                            val response = api.read("/api/mobile/v1/dina/automations/steps")
                            if (response.status == 200) {
                                catalog = Lane6StepCatalog.parse(response.body, api.workplace).steps
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            catalog = emptyList()
                        }
                    }
                }, tinted = true)
            }
        }
    }
    if (addSheet) {
        FiveHrBottomSheet(stringResource(R.string.lane6_dina_add_step), { addSheet = false }) {
            if (catalog.isEmpty()) {
                Lane6Caption(stringResource(R.string.lane6_dina_steps_empty))
            } else {
                catalog.forEach { kind ->
                    FiveHrGroupRow(kind.replace('_', ' '), onClick = {
                        addSheet = false
                        post("/api/mobile/v1/dina/automations/" + automation.id + "/steps",
                            JSONObject().put("kind", kind))
                    }, start = { Lane6GlyphTile("check") })
                }
            }
        }
    }
}

/** What Dina answers from. A stale document is the one worth looking at first. */
@Composable
internal fun Lane6KnowledgeScreen(api: Lane6Api, onBack: () -> Unit, onSessionRejected: () -> Unit) {
    var reload by remember { mutableIntStateOf(0) }
    BackHandler { onBack() }
    Lane6Page(stringResource(R.string.lane6_dina_knowledge), onBack) {
        Lane6Load(key = "knowledge", reload = reload, onSessionRejected = onSessionRejected,
            fetch = { api.read("/api/mobile/v1/dina/knowledge") },
            parse = { Lane6Knowledge.parse(it, api.workplace) }) { knowledge ->
            if (knowledge.items.isEmpty()) {
                FiveHrStatePanel(StatePanelState.Empty, stringResource(R.string.lane6_dina_knowledge_empty))
            } else {
                Lane6Section(stringResource(R.string.lane6_dina_knowledge)) {
                    knowledge.items.forEach { item ->
                        FiveHrGroupRow(item.title,
                            item.owner?.let { stringResource(R.string.lane6_dina_knowledge_owner, it) }
                                ?: stringResource(R.string.lane6_dina_knowledge_document),
                            start = { Lane6GlyphTile("document",
                                if (item.status == "stale") Lane6Tone.Attention else Lane6Tone.Brand) },
                            end = {
                                FiveHrStatusDot(
                                    stringResource(when (item.status) {
                                        "stale" -> R.string.lane6_dina_knowledge_status_stale
                                        "processing" -> R.string.lane6_dina_knowledge_status_processing
                                        else -> R.string.lane6_dina_knowledge_status_fresh
                                    }),
                                    if (item.status == "stale") FiveHrTheme.colors.attention
                                    else if (item.status == "processing") FiveHrTheme.colors.textQuiet
                                    else FiveHrTheme.colors.done)
                            },
                            metadata = lane6Stamp(item.updatedAt))
                    }
                }
            }
            Lane6TextAction(stringResource(R.string.lane6_dina_refresh), { reload++ })
        }
    }
}

/** The files Dina made or read, newest first. */
@Composable
internal fun Lane6DinaFilesScreen(api: Lane6Api, onBack: () -> Unit, onSessionRejected: () -> Unit) {
    var reload by remember { mutableIntStateOf(0) }
    BackHandler { onBack() }
    Lane6Page(stringResource(R.string.lane6_dina_files), onBack) {
        Lane6Load(key = "dina-files", reload = reload, onSessionRejected = onSessionRejected,
            fetch = { api.read("/api/mobile/v1/dina/files") },
            parse = { Lane6DinaFiles.parse(it, api.workplace) }) { files ->
            if (files.items.isEmpty()) {
                FiveHrStatePanel(StatePanelState.Empty, stringResource(R.string.lane6_dina_files_empty))
            } else {
                Lane6Section(stringResource(R.string.lane6_dina_files)) {
                    files.items.forEach { file ->
                        FiveHrGroupRow(file.name,
                            listOfNotNull(file.source, lane6Size(file.size), lane6Stamp(file.createdAt))
                                .joinToString(" · ").ifBlank { null },
                            start = { Lane6GlyphTile("document") })
                    }
                }
            }
            Lane6TextAction(stringResource(R.string.lane6_dina_refresh), { reload++ })
        }
    }
}

/** What Dina did, in the order it happened. */
@Composable
internal fun Lane6DaybookScreen(api: Lane6Api, onBack: () -> Unit, onSessionRejected: () -> Unit) {
    var reload by remember { mutableIntStateOf(0) }
    BackHandler { onBack() }
    Lane6Page(stringResource(R.string.lane6_dina_daybook), onBack) {
        Lane6Load(key = "daybook", reload = reload, onSessionRejected = onSessionRejected,
            fetch = { api.read("/api/mobile/v1/dina/daybook") },
            parse = { Lane6Daybook.parse(it, api.workplace) }) { daybook ->
            if (daybook.items.isEmpty()) {
                FiveHrStatePanel(StatePanelState.Empty, stringResource(R.string.lane6_dina_daybook_empty))
            } else {
                Column(Modifier.fillMaxWidth().clip(FiveHrTheme.shapes.card)
                    .background(FiveHrTheme.colors.surface)) {
                    daybook.items.forEach { entry ->
                        Lane6Record(entry.title, lane6Stamp(entry.at), entry.body,
                            end = {
                                Lane6Chip(stringResource(lane6OutcomeLabel(entry.outcome)),
                                    brand = entry.outcome == "done")
                            })
                    }
                }
            }
            Lane6TextAction(stringResource(R.string.lane6_dina_refresh), { reload++ })
        }
    }
}
