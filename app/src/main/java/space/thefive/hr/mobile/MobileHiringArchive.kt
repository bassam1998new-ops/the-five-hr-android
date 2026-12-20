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
import kotlinx.coroutines.launch
import space.thefive.hr.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrTheme

/* THE ARCHIVE.
 *
 * The web's Archive holds the candidates and the roles somebody put away. The phone shows both,
 * with the one action that belongs here: putting a row back. Deleting is not on the phone, and
 * neither is reading a person's history from the archive — a restore is enough to undo a mistake.
 */

@Composable
internal fun HiringArchiveTab(gateway: HiringGateway, workplace: String, toast: SnackbarHostState,
    onSessionRejected: () -> Unit) {
    var attempt by remember(workplace) { mutableIntStateOf(0) }
    val read = rememberHiringRead(workplace, "archive", attempt, { gateway.archive() },
        { HiringArchive.parse(it) }, onSessionRejected)
    var busy by remember(workplace) { mutableStateOf<String?>(null) }
    var error by remember(workplace) { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val scroll = rememberScrollState()
    val archive = read.value
    val restoredMessage = stringResource(R.string.mobile_hiring_restored)
    val restoreFailedMessage = stringResource(R.string.mobile_hiring_restore_failed)

    fun restoreCandidate(id: String) {
        if (busy != null) return
        busy = id; error = 0
        scope.launch {
            try {
                val response = gateway.archiveCandidate(id, true)
                when (response.status) {
                    200, 204 -> { toast.showSnackbar(restoredMessage); attempt++ }
                    401 -> onSessionRejected()
                    403 -> error = R.string.mobile_access_denied
                    HIRING_ROUTE_MISSING -> error = R.string.mobile_hiring_not_on_phone
                    else -> error = R.string.mobile_hiring_restore_failed
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                error = R.string.mobile_unavailable
            } finally {
                busy = null
            }
        }
    }

    fun restoreRole(id: String) {
        if (busy != null) return
        busy = id; error = 0
        scope.launch {
            try {
                val response = gateway.roleState(id, "restore", null)
                when (response.status) {
                    200, 204 -> { toast.showSnackbar(restoredMessage); attempt++ }
                    401 -> onSessionRejected()
                    403 -> error = R.string.mobile_access_denied
                    HIRING_ROUTE_MISSING -> error = R.string.mobile_hiring_not_on_phone
                    else -> error = R.string.mobile_hiring_restore_failed
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                error = R.string.mobile_unavailable
            } finally {
                busy = null
            }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (read !is HiringRead.Ready) {
            HiringReadPanel(read) { attempt++ }
        } else if (archive == null || !archive.allowed) {
            FiveHrStatePanel(StatePanelNoAccessOrEmpty(archive), stringResource(R.string.mobile_hiring_denied))
        } else if (archive.candidates.isEmpty() && archive.roles.isEmpty()) {
            FiveHrStatePanel(StatePanelState.Empty, stringResource(R.string.mobile_hiring_archive_empty))
        } else {
            if (error != 0) FiveHrMessage(stringResource(error), MessageTone.Attention)
            if (archive.candidates.isNotEmpty()) {
                FiveHrGroupedList(stringResource(R.string.mobile_hiring_archive_candidates)) {
                    archive.candidates.forEach { row ->
                        FiveHrGroupRow(
                            title = row.name,
                            subtitle = row.roleTitle,
                            metadata = row.archivedAt?.let {
                                stringResource(R.string.mobile_hiring_archived_on, shortDate(it.take(10)))
                            },
                            end = {
                                Text(stringResource(R.string.mobile_hiring_restore),
                                    style = FiveHrTheme.textStyles.smallBold,
                                    color = if (busy == row.id) FiveHrTheme.colors.disabledText
                                    else FiveHrTheme.colors.brand)
                            },
                            onClick = if (busy == null) ({ restoreCandidate(row.id) }) else null,
                            modifier = Modifier.testTag("mobile-archived-candidate-" + row.id))
                    }
                }
            }
            if (archive.roles.isNotEmpty()) {
                FiveHrGroupedList(stringResource(R.string.mobile_hiring_archive_roles)) {
                    archive.roles.forEach { row ->
                        FiveHrGroupRow(
                            title = row.title,
                            metadata = row.archivedAt?.let {
                                stringResource(R.string.mobile_hiring_archived_on, shortDate(it.take(10)))
                            },
                            end = {
                                Text(stringResource(R.string.mobile_hiring_restore),
                                    style = FiveHrTheme.textStyles.smallBold,
                                    color = if (busy == row.id) FiveHrTheme.colors.disabledText
                                    else FiveHrTheme.colors.brand)
                            },
                            onClick = if (busy == null) ({ restoreRole(row.id) }) else null,
                            modifier = Modifier.testTag("mobile-archived-role-" + row.id))
                    }
                }
            }
            FiveSecondaryButton(stringResource(R.string.mobile_refresh_access), { attempt++ })
        }
    }
}

/** The archive's refusal and its empty state read differently; `allowed=false` is a refusal. */
private fun StatePanelNoAccessOrEmpty(archive: HiringArchive?): StatePanelState =
    if (archive != null && !archive.allowed) StatePanelState.NoAccess else StatePanelState.Empty
