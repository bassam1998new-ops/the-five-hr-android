package space.thefive.hr.mobile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.json.JSONObject
import space.thefive.hr.R
import space.thefive.hr.ui.components.ButtonFeedbackStatus
import space.thefive.hr.ui.components.FiveCard
import space.thefive.hr.ui.components.FiveField
import space.thefive.hr.ui.components.FiveHrMessage
import space.thefive.hr.ui.components.FiveHrStatePanel
import space.thefive.hr.ui.components.FivePrimaryButton
import space.thefive.hr.ui.components.FiveSecondaryButton
import space.thefive.hr.ui.components.MessageTone
import space.thefive.hr.ui.components.StatePanelState
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrTheme

/** What the server says would happen, and whether it is allowed at all. */
internal data class Lane6DeleteAccountState(
    val workspace: String,
    val canDelete: Boolean,
    val blocked: String?,
    val confirmation: String,
    val removes: List<String>,
    val keeps: List<String>,
) {
    companion object {
        fun parse(body: String): Lane6DeleteAccountState {
            val json = JSONObject(body)
            fun keys(name: String): List<String> {
                val array = json.optJSONArray(name) ?: return emptyList()
                return (0 until array.length()).mapNotNull { index ->
                    array.optString(index).takeIf { it.isNotBlank() }
                }
            }
            return Lane6DeleteAccountState(
                workspace = json.optString("workspace"),
                canDelete = json.optBoolean("canDelete"),
                blocked = if (json.isNull("blocked")) null else json.optString("blocked").takeIf { it.isNotBlank() },
                confirmation = json.optString("confirmation").ifBlank { "DELETE" },
                removes = keys("removes"),
                keeps = keys("keeps"),
            )
        }
    }
}

/**
 * Deleting your own account, from Account and security.
 *
 * The consequences are drawn in full before the button exists, the word is typed rather than
 * tapped, and the result says what happened. A blocked workspace explains itself and offers no
 * button at all: the rules live on the server (lib/account/deletion.ts) so the phone, the web
 * page and the API can never disagree about who may delete what.
 */
@Composable
internal fun Lane6DeleteAccountScreen(api: Lane6Api, onBack: () -> Unit, onDeleted: () -> Unit,
    onSessionRejected: () -> Unit) {
    var attempt by remember { mutableIntStateOf(0) }
    var state by remember { mutableStateOf<Lane6DeleteAccountState?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableIntStateOf(0) }
    var blocked by remember { mutableStateOf<String?>(null) }
    var typed by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }
    var actionError by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(attempt) {
        loading = true
        error = 0
        try {
            val response = api.read("/api/mobile/v1/account/deletion")
            when (response.status) {
                200 -> state = Lane6DeleteAccountState.parse(response.body)
                401 -> onSessionRejected()
                403 -> error = R.string.lane6_denied
                429 -> error = R.string.lane6_rate_limited
                else -> error = R.string.lane6_unavailable
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            error = R.string.lane6_unavailable
        } finally {
            loading = false
        }
    }

    fun submit() {
        val current = state ?: return
        if (busy) return
        busy = true
        actionError = 0
        scope.launch {
            try {
                val body = JSONObject().put("confirm", current.confirmation)
                val response = api.write("/api/mobile/v1/account/deletion", body.toString(),
                    java.util.UUID.randomUUID().toString())
                when (response.status) {
                    200 -> done = true
                    400 -> actionError = R.string.mobile_delete_account_error_confirmation
                    401 -> onSessionRejected()
                    403 -> actionError = R.string.lane6_denied
                    409 -> blocked = runCatching { JSONObject(response.body).optString("code") }
                        .getOrNull()?.takeIf { it.isNotBlank() } ?: "unavailable"
                    else -> actionError = R.string.mobile_delete_account_unavailable
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                actionError = R.string.mobile_delete_account_unavailable
            } finally {
                busy = false
            }
        }
    }

    BackHandler(onBack = onBack)

    if (done) {
        Lane6Page(stringResource(R.string.mobile_delete_account_done_title), onBack) {
            FiveCard {
                Text(stringResource(R.string.mobile_delete_account_done_body),
                    style = FiveHrTheme.textStyles.body)
            }
            FivePrimaryButton(stringResource(R.string.mobile_delete_account_done_button), onDeleted,
                modifier = Modifier.testTag("delete-account-done"))
        }
        return
    }

    Lane6Page(stringResource(R.string.mobile_delete_account_title), onBack) {
        if (loading) {
            FiveHrStatePanel(StatePanelState.Loading, stringResource(R.string.mobile_connecting))
        } else if (error != 0) {
            FiveHrStatePanel(
                if (error == R.string.lane6_denied) StatePanelState.NoAccess else StatePanelState.Error,
                stringResource(error),
                onRetry = if (error == R.string.lane6_denied) null else ({ attempt++ }))
        } else state?.let { current ->
            val block = blocked ?: current.blocked
            if (block != null) {
                FiveCard {
                    Text(stringResource(R.string.mobile_delete_account_title),
                        style = FiveHrTheme.textStyles.itemTitle)
                    Text(blockText(block, current.workspace), style = FiveHrTheme.textStyles.body)
                }
                FiveSecondaryButton(stringResource(R.string.mobile_delete_account_keep), onBack)
            } else {
                FiveCard {
                    Text(stringResource(R.string.mobile_delete_account_lead, current.workspace),
                        style = FiveHrTheme.textStyles.body)
                }
                val removed = current.removes.mapNotNull { key ->
                    when (key) {
                        "sign_in" -> stringResource(R.string.mobile_delete_account_remove_sign_in)
                        "profile" -> stringResource(R.string.mobile_delete_account_remove_profile)
                        "personal_details" -> stringResource(R.string.mobile_delete_account_remove_personal)
                        "dina" -> stringResource(R.string.mobile_delete_account_remove_dina)
                        else -> null
                    }
                }
                val kept = current.keeps.mapNotNull { key ->
                    when (key) {
                        "payroll" -> stringResource(R.string.mobile_delete_account_keep_payroll)
                        "payslips" -> stringResource(R.string.mobile_delete_account_keep_payslips)
                        "attendance" -> stringResource(R.string.mobile_delete_account_keep_attendance)
                        "leave" -> stringResource(R.string.mobile_delete_account_keep_leave)
                        "documents" -> stringResource(R.string.mobile_delete_account_keep_documents)
                        "audit" -> stringResource(R.string.mobile_delete_account_keep_audit)
                        else -> null
                    }
                }
                if (removed.isNotEmpty()) {
                    Lane6Section(stringResource(R.string.mobile_delete_account_removes_title)) {
                        Bullets(removed)
                    }
                }
                if (kept.isNotEmpty()) {
                    Text(stringResource(R.string.mobile_delete_account_keeps_lead),
                        style = FiveHrTheme.textStyles.small,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp))
                    Lane6Section(stringResource(R.string.mobile_delete_account_keeps_title)) {
                        Bullets(kept)
                    }
                }
                FiveField(
                    stringResource(R.string.mobile_delete_account_confirm_label), typed, { typed = it },
                    hint = stringResource(R.string.mobile_delete_account_confirm_hint),
                    enabled = !busy,
                    modifier = Modifier.testTag("delete-account-confirm"))
                if (actionError != 0) FiveHrMessage(stringResource(actionError), MessageTone.Attention)
                val ready = typed == current.confirmation
                FivePrimaryButton(
                    stringResource(if (busy) R.string.mobile_delete_account_busy else R.string.mobile_delete_account_submit),
                    { submit() },
                    modifier = Modifier.testTag("delete-account-submit"),
                    enabled = ready && !busy,
                    disabledReason = stringResource(R.string.mobile_delete_account_confirm_hint),
                    status = if (busy) ButtonFeedbackStatus.Busy else ButtonFeedbackStatus.Idle)
                FiveSecondaryButton(stringResource(R.string.mobile_delete_account_keep), onBack,
                    enabled = !busy, disabledReason = stringResource(R.string.mobile_delete_account_busy))
            }
        }
    }
}

@Composable
private fun Bullets(lines: List<String>) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        lines.forEach { line ->
            Text("• " + line, style = FiveHrTheme.textStyles.small)
        }
    }
}

@Composable
private fun blockText(code: String, workspace: String): String = when (code) {
    "founder" -> stringResource(R.string.mobile_delete_account_blocked_founder)
    "last_admin" -> stringResource(R.string.mobile_delete_account_blocked_last_admin, workspace)
    "last_member" -> stringResource(R.string.mobile_delete_account_blocked_last_member, workspace)
    else -> stringResource(R.string.mobile_delete_account_unavailable)
}
