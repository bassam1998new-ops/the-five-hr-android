package space.thefive.hr.mobile

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import org.json.JSONObject
import space.thefive.hr.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource

/** A string field, or null when the server sent null. Android's optString answers "null" for a
 * JSON null, which is a value no screen should ever compare against. */
internal fun text(row: JSONObject, name: String): String? =
    if (row.isNull(name)) null else row.optString(name).takeIf { it.isNotBlank() && it != "null" }

internal data class HiringStage(val key: String, val label: String)

internal data class HiringCandidate(val id: String, val name: String, val line: String,
    val stageKey: String?, val daysInStage: Int?)

/** The hiring board as the server answered it: the stages, and who is on each. */
internal data class HiringBoard(val allowed: Boolean, val reason: String?, val stages: List<HiringStage>,
    val candidates: List<HiringCandidate>) {
    companion object {
        fun parse(body: String): HiringBoard {
            val root = JSONObject(body)
            val stages = root.optJSONArray("stages")?.let { rows ->
                (0 until rows.length()).mapNotNull { rows.optJSONObject(it)?.let { stage ->
                    val key = stage.optString("key")
                    if (key.isBlank()) null else HiringStage(key, stage.optString("label").ifBlank { key })
                } }
            } ?: emptyList()
            val candidates = root.optJSONArray("candidates")?.let { rows ->
                (0 until rows.length()).mapNotNull { rows.optJSONObject(it)?.let { row ->
                    val id = row.optString("id")
                    val name = row.optString("name")
                    if (id.isBlank() || name.isBlank()) null else HiringCandidate(
                        id, name,
                        row.optString("roleTitle").ifBlank { row.optString("title") },
                        // Android's optString turns a JSON null into the four letters "null", so a
                        // candidate in the talent pool would vanish from every group. Ask isNull.
                        text(row, "stageKey"),
                        if (row.isNull("daysInStage")) null else row.optInt("daysInStage"))
                } }
            } ?: emptyList()
            return HiringBoard(root.optBoolean("allowed", false), text(root, "reason"), stages, candidates)
        }
    }
}

/** The hiring pipeline, stage by stage, in the order the organisation put its stages in.
 *
 * Reading only: this shows the board the web shows. Moving a candidate, editing a role and the
 * Dina interview room are not part of this slice and the screen does not pretend otherwise. */
@Composable
internal fun MobileHiring(session: MobileSession, workplace: String, userId: String,
    onBack: () -> Unit, onSessionRejected: () -> Unit) {
    var board by remember(workplace) { mutableStateOf<HiringBoard?>(null) }
    var attempt by remember(workplace) { mutableIntStateOf(0) }
    var loading by remember(workplace) { mutableStateOf(true) }
    var error by remember(workplace) { mutableIntStateOf(0) }
    val scroll = rememberScrollState()

    LaunchedEffect(workplace, userId, attempt) {
        loading = true
        error = 0
        try {
            val response = session.hiring()
            when (response.status) {
                200 -> board = HiringBoard.parse(response.body)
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
        FiveHrTopBar(stringResource(R.string.mobile_hiring_title), onBack)
    }, bottomBar = {}, toastHostState = remember { SnackbarHostState() }) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).verticalScroll(scroll).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            val current = board
            if (loading && current == null) {
                FiveHrStatePanel(StatePanelState.Loading, stringResource(R.string.mobile_connecting))
            } else if (error != 0) {
                FiveHrStatePanel(
                    if (error == R.string.mobile_access_denied) StatePanelState.NoAccess else StatePanelState.Error,
                    stringResource(error),
                    onRetry = if (error == R.string.mobile_access_denied) null else {{ attempt++ }})
            } else if (current == null || !current.allowed) {
                FiveHrStatePanel(StatePanelState.NoAccess, stringResource(R.string.mobile_hiring_denied))
            } else if (current.candidates.isEmpty()) {
                FiveHrStatePanel(StatePanelState.Empty, stringResource(R.string.mobile_hiring_empty))
            } else {
                current.stages.forEach { stage ->
                    val inStage = current.candidates.filter { it.stageKey == stage.key }
                    if (inStage.isNotEmpty()) {
                        FiveHrGroupedList(stage.label + " · " + inStage.size) {
                            inStage.forEach { candidate ->
                                FiveHrGroupRow(candidate.name,
                                    candidate.line.ifBlank { stringResource(R.string.mobile_hiring_no_title) },
                                    metadata = candidate.daysInStage?.let { days ->
                                        stringResource(R.string.mobile_hiring_days, days)
                                    },
                                    modifier = Modifier.testTag("mobile-candidate-" + candidate.id))
                            }
                        }
                    }
                }
                // Candidates the org knows but has not put on a board: shown, never given a stage
                // they are not in.
                val pooled = current.candidates.filter { it.stageKey == null }
                if (pooled.isNotEmpty()) {
                    FiveHrGroupedList(stringResource(R.string.mobile_hiring_pool)) {
                        pooled.forEach { candidate ->
                            FiveHrGroupRow(candidate.name,
                                candidate.line.ifBlank { stringResource(R.string.mobile_hiring_no_title) },
                                modifier = Modifier.testTag("mobile-candidate-" + candidate.id))
                        }
                    }
                }
                FiveSecondaryButton(stringResource(R.string.mobile_refresh_access), { attempt++ })
            }
        }
    }
}
