package space.thefive.hr.mobile

import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import space.thefive.hr.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrTheme

/* HIRING LINKS, AND THE CV IMPORT.
 *
 * The web's dock calls this tab "Import & Links", and the two belong together: a link is how a
 * person arrives, an imported CV is one who arrived another way. A link's share address, its
 * pause and its resume are here; the printable QR, the careers hub's own page and the full
 * campaign editor stay on the web.
 */

internal fun linkStateLabel(effective: String): Int = when (effective) {
    "active" -> R.string.mobile_hiring_link_live
    "paused" -> R.string.mobile_hiring_link_paused
    "expired" -> R.string.mobile_hiring_link_expired
    "closed" -> R.string.mobile_hiring_link_closed
    "archived" -> R.string.mobile_hiring_link_archived
    "draft" -> R.string.mobile_hiring_link_draft
    else -> R.string.mobile_hiring_link_unavailable
}

@Composable
internal fun HiringLinksTab(gateway: HiringGateway, workplace: String, toast: SnackbarHostState,
    onSessionRejected: () -> Unit) {
    var attempt by remember(workplace) { mutableIntStateOf(0) }
    val links = rememberHiringRead(workplace, "links", attempt, { gateway.links() },
        { HiringLinkList.parse(it) }, onSessionRejected)
    val roles = rememberHiringRead(workplace, "roles-for-links", attempt, { gateway.roles() },
        { HiringRoleList.parse(it) }, onSessionRejected)
    var open by remember(workplace) { mutableStateOf<HiringLinkRow?>(null) }
    var creating by remember(workplace) { mutableStateOf(false) }
    val scroll = rememberScrollState()
    val list = links.value

    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (links !is HiringRead.Ready) {
            HiringReadPanel(links) { attempt++ }
        } else if (list == null || !list.allowed) {
            FiveHrStatePanel(StatePanelState.NoAccess, stringResource(R.string.mobile_hiring_denied))
        } else {
            if (list.links.isEmpty()) {
                FiveHrStatePanel(StatePanelState.Empty, stringResource(R.string.mobile_hiring_links_empty))
            } else {
                FiveHrGroupedList(stringResource(R.string.mobile_hiring_links_title)) {
                    list.links.forEach { link ->
                        FiveHrGroupRow(
                            title = link.label,
                            subtitle = listOfNotNull(link.roleTitle.takeIf { it.isNotBlank() },
                                link.channel.takeIf { it.isNotBlank() })
                                .joinToString(" · "),
                            metadata = fiveHrQuantityString(R.plurals.mobile_hiring_links_applicants, link.applications, link.applications),
                            end = { Text(stringResource(linkStateLabel(link.effective)),
                                style = FiveHrTheme.textStyles.smallBold,
                                color = if (link.live) FiveHrTheme.colors.done else FiveHrTheme.colors.textQuiet) },
                            onClick = { open = link },
                            modifier = Modifier.testTag("mobile-link-" + link.id))
                    }
                }
            }
            val roleRows = roles.value?.roles.orEmpty().filter { it.state != "archived" }
            FivePrimaryButton(stringResource(R.string.mobile_hiring_links_new), { creating = true },
                enabled = roleRows.isNotEmpty(),
                disabledReason = stringResource(R.string.mobile_hiring_links_need_role))
        }

        // The CV import sits under the links, as the web's tab does.
        FiveHrGroupedList(stringResource(R.string.mobile_hiring_import_title)) {
            HiringImportSection(gateway, toast, onSessionRejected)
        }
        FiveSecondaryButton(stringResource(R.string.mobile_refresh_access), { attempt++ })
    }

    val link = open
    if (link != null) {
        HiringLinkSheet(link, gateway, toast, onDismiss = { open = null },
            onChanged = { attempt++; open = null }, onSessionRejected = onSessionRejected)
    }
    if (creating) {
        HiringLinkCreateSheet(roles.value?.roles.orEmpty().filter { it.state != "archived" }, gateway, toast,
            onDismiss = { creating = false },
            onCreated = { creating = false; attempt++ },
            onSessionRejected = onSessionRejected)
    }
}

@Composable
private fun HiringLinkSheet(link: HiringLinkRow, gateway: HiringGateway, toast: SnackbarHostState,
    onDismiss: () -> Unit, onChanged: () -> Unit, onSessionRejected: () -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var busy by remember(link.id) { mutableStateOf(false) }
    var error by remember(link.id) { mutableIntStateOf(0) }
    val url = hiringLinkUrl(link.publicPath)
    val copiedMessage = stringResource(R.string.mobile_hiring_links_copied)
    val copyFailedMessage = stringResource(R.string.mobile_hiring_links_copy_failed)
    val pausedMessage = stringResource(R.string.mobile_hiring_link_now_paused)
    val resumedMessage = stringResource(R.string.mobile_hiring_link_now_live)

    fun setStatus(status: String, done: String) {
        if (busy) return
        busy = true; error = 0
        scope.launch {
            try {
                val response = gateway.setLinkStatus(link.id, status)
                when (response.status) {
                    200, 204 -> { toast.showSnackbar(done); onChanged() }
                    401 -> onSessionRejected()
                    403 -> error = R.string.mobile_access_denied
                    HIRING_ROUTE_MISSING -> error = R.string.mobile_hiring_not_on_phone
                    else -> error = R.string.mobile_hiring_link_update_failed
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

    FiveHrBottomSheet(link.label, onDismiss, canDismiss = { !busy }) {
        FiveHrGroupedList {
            FiveHrGroupRow(stringResource(R.string.mobile_hiring_role), link.roleTitle)
            if (link.channel.isNotBlank()) {
                FiveHrGroupRow(stringResource(R.string.mobile_hiring_links_channel), link.channel)
            }
            FiveHrGroupRow(fiveHrQuantityString(R.plurals.mobile_hiring_links_applicants, link.applications, link.applications))
            FiveHrGroupRow(stringResource(R.string.mobile_hiring_links_state),
                stringResource(linkStateLabel(link.effective)))
        }
        if (url.isNotBlank()) {
            Text(url, style = FiveHrTheme.textStyles.monoSmall, color = FiveHrTheme.colors.textQuiet)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FiveSecondaryButton(stringResource(R.string.mobile_hiring_links_copy), {
                    runCatching { clipboard.setText(AnnotatedString(url)) }
                        .onSuccess { scope.launch { toast.showSnackbar(copiedMessage) } }
                        .onFailure { scope.launch { toast.showSnackbar(copyFailedMessage) } }
                }, modifier = Modifier.weight(1f))
                FiveSecondaryButton(stringResource(R.string.mobile_hiring_links_share), {
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(Intent.EXTRA_TEXT, url)
                    runCatching { context.startActivity(Intent.createChooser(send, null)) }
                }, modifier = Modifier.weight(1f))
            }
        }
        if (error != 0) FiveHrMessage(stringResource(error), MessageTone.Attention)
        if (link.live || link.campaignActive) {
            FiveSecondaryButton(stringResource(if (link.campaignActive)
                R.string.mobile_hiring_link_pause else R.string.mobile_hiring_link_resume), {
                if (link.campaignActive) setStatus("paused", pausedMessage)
                else setStatus("active", resumedMessage)
            }, enabled = !busy, disabledReason = stringResource(R.string.mobile_hiring_working))
        }
        Text(stringResource(R.string.mobile_hiring_links_web_note), style = FiveHrTheme.textStyles.small,
            color = FiveHrTheme.colors.textQuiet)
    }
}

@Composable
private fun HiringLinkCreateSheet(roles: List<HiringRole>, gateway: HiringGateway, toast: SnackbarHostState,
    onDismiss: () -> Unit, onCreated: () -> Unit, onSessionRejected: () -> Unit) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var branch by remember { mutableStateOf("") }
    var roleIndex by remember { mutableIntStateOf(0) }
    var channelIndex by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableIntStateOf(0) }
    val createdMessage = stringResource(R.string.mobile_hiring_links_created)
    val label = listOf(name.trim(), branch.trim()).filter { it.isNotEmpty() }.joinToString(" · ")

    fun create() {
        val role = roles.getOrNull(roleIndex) ?: return
        if (busy) return
        if (name.isBlank()) { error = R.string.mobile_hiring_links_name_required; return }
        busy = true; error = 0
        val body = hiringJson(
            "roleId" to role.id,
            "label" to label,
            "channel" to HIRING_LINK_CHANNELS[channelIndex],
        )
        scope.launch {
            try {
                val response = gateway.createLink(body)
                when (response.status) {
                    200, 201 -> { toast.showSnackbar(createdMessage); onCreated() }
                    401 -> onSessionRejected()
                    403 -> error = R.string.mobile_access_denied
                    409 -> error = R.string.mobile_hiring_links_duplicate
                    HIRING_ROUTE_MISSING -> error = R.string.mobile_hiring_not_on_phone
                    else -> error = R.string.mobile_hiring_link_create_failed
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

    FiveHrBottomSheet(stringResource(R.string.mobile_hiring_links_new), onDismiss, canDismiss = { !busy }) {
        FiveField(stringResource(R.string.mobile_hiring_links_name), name, { name = it },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next))
        FiveField(stringResource(R.string.mobile_hiring_links_branch), branch, { branch = it },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done))
        FiveHrSelectField(stringResource(R.string.mobile_hiring_links_role), roles.map { it.title },
            roleIndex) { roleIndex = it }
        FiveHrSelectField(stringResource(R.string.mobile_hiring_links_channel), HIRING_LINK_CHANNELS,
            channelIndex) { channelIndex = it }
        if (error != 0) FiveHrMessage(stringResource(error), MessageTone.Attention)
        FivePrimaryButton(stringResource(R.string.mobile_hiring_links_create), { create() },
            enabled = !busy && name.isNotBlank(),
            disabledReason = stringResource(R.string.mobile_hiring_links_name_required),
            status = if (busy) ButtonFeedbackStatus.Busy else ButtonFeedbackStatus.Idle)
    }
}

/** Paste a CV, and the server reads it and creates the person in one call — the same parse the web
 * runs behind its preview, without a preview step the phone has no room for. */
@Composable
private fun HiringImportSection(gateway: HiringGateway, toast: SnackbarHostState,
    onSessionRejected: () -> Unit) {
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableIntStateOf(0) }
    var added by remember { mutableStateOf<CvDraft?>(null) }
    val addedMessage = stringResource(R.string.mobile_hiring_import_added)
    val problem = cvTextProblem(text)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(16.dp)) {
        Text(stringResource(R.string.mobile_hiring_import_hint), style = FiveHrTheme.textStyles.small,
            color = FiveHrTheme.colors.textQuiet)
        FiveHrTextareaField(stringResource(R.string.mobile_hiring_import_paste), text, { entered ->
            text = entered.take(CV_TEXT_MAX + 1)
            added = null
            error = 0
        }, maxLines = 6)
        if (text.isNotBlank() && problem != 0) {
            FiveHrMessage(stringResource(problem), MessageTone.Attention)
        }
        if (error != 0) FiveHrMessage(stringResource(error), MessageTone.Attention)
        added?.let { draft ->
            FiveHrMessage(stringResource(R.string.mobile_hiring_import_added_detail,
                draft.name, draft.title ?: "—"), MessageTone.Info)
        }
        FivePrimaryButton(stringResource(R.string.mobile_hiring_import_action), {
            if (busy || problem != 0) return@FivePrimaryButton
            busy = true; error = 0; added = null
            val bytes = text.toByteArray(Charsets.UTF_8)
            scope.launch {
                try {
                    val response = gateway.importCv("pasted-cv.txt", "text/plain", bytes)
                    when (response.status) {
                        200, 201 -> {
                            val draft = runCatching { CvDraft.parse(response.body) }.getOrNull()
                            if (draft == null || draft.name.isBlank()) {
                                error = R.string.mobile_hiring_import_no_name
                            } else {
                                added = draft
                                toast.showSnackbar(addedMessage)
                                text = ""
                            }
                        }
                        401 -> onSessionRejected()
                        403 -> error = R.string.mobile_access_denied
                        422 -> error = R.string.mobile_hiring_import_no_name
                        HIRING_ROUTE_MISSING -> error = R.string.mobile_hiring_not_on_phone
                        else -> error = R.string.mobile_hiring_import_failed
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    error = R.string.mobile_unavailable
                } finally {
                    busy = false
                }
            }
        }, enabled = !busy && problem == 0,
            disabledReason = stringResource(if (problem == 0) R.string.mobile_hiring_working else problem),
            status = if (busy) ButtonFeedbackStatus.Busy else ButtonFeedbackStatus.Idle)
        Text(stringResource(R.string.mobile_hiring_import_file_note), style = FiveHrTheme.textStyles.small,
            color = FiveHrTheme.colors.textQuiet)
    }
}
