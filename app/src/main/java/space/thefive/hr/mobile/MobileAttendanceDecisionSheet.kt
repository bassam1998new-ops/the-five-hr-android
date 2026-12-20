package space.thefive.hr.mobile

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import space.thefive.hr.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrTheme

/**
 * HR's decision on one correction: approve it, refuse it, or ask the employee for more.
 *
 * AN APPROVAL OF A WITNESS REQUEST IS NOT A TAP. When the employee asked HR to witness their
 * attendance in person, the web counts it only when HR enters the short-lived code the employee
 * shows them: the code is the proof somebody was there, and it is consumed once, in the same
 * transaction that approves. So this sheet asks for that code on such a request, sends it with the
 * approval, and repeats the server's own reason when it refuses one — expired, already used, the
 * reviewer's own attendance, or a request that is no longer open. A plain time correction has no
 * code to give, so it keeps its one-tap approval.
 *
 * A refusal and a question both carry words, because the employee reads them: the button stays
 * disabled until HR has written something. Neither counts attendance, so neither takes a code.
 */
@Composable
internal fun AttendanceDecisionSheet(api: AttendanceApi, workplace: String, request: AttendanceCorrection,
    onDismiss: () -> Unit, onDone: () -> Unit, onSessionRejected: () -> Unit) {
    var decision by remember(request.id) { mutableIntStateOf(0) }
    var note by remember(request.id) { mutableStateOf("") }
    var code by remember(request.id) { mutableStateOf("") }
    var busy by remember(request.id) { mutableStateOf(false) }
    var failure by remember(request.id) { mutableIntStateOf(0) }
    val options = listOf(stringResource(R.string.att2_verify_approve),
        stringResource(R.string.att2_verify_reject), stringResource(R.string.att2_verify_more))
    val codes = listOf("approve", "reject", "more_info")
    val scope = rememberCoroutineScope()
    val approving = codes[decision] == "approve"
    val needsCode = approving && request.witnessRequest

    FiveHrBottomSheet(stringResource(R.string.att2_verify_decide), onDismiss) {
        Text(request.employeeName ?: "", style = FiveHrTheme.textStyles.itemTitle)
        Text(correctionLine(request), style = FiveHrTheme.textStyles.small)
        request.date?.let {
            Text(dayHeading(it), style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
        }
        request.question?.let {
            Text(stringResource(R.string.att2_request_question, it), style = FiveHrTheme.textStyles.small,
                color = FiveHrTheme.colors.attentionInk)
        }
        FiveHrSegmentedControl(options, decision, { decision = it; failure = 0 })
        if (needsCode) {
            FiveField(stringResource(R.string.att2_witness_code), code, { code = it.take(128) },
                hint = stringResource(R.string.att2_witness_code_hint))
            Text(stringResource(R.string.att2_witness_caution), style = FiveHrTheme.textStyles.small,
                color = FiveHrTheme.colors.attentionInk)
        }
        FiveHrTextareaField(stringResource(R.string.att2_verify_note), note, { note = it.take(500) })
        if (failure != 0) Text(stringResource(failure), color = FiveHrTheme.colors.failed,
            style = FiveHrTheme.textStyles.small)
        FivePrimaryButton(stringResource(R.string.att2_verify_send), {
            if (!busy) {
                busy = true
                failure = 0
                scope.launch {
                    try {
                        val response = api.decideCorrection(request.id,
                            decisionRequestBody(codes[decision], note, code, request.witnessRequest),
                            java.util.UUID.randomUUID().toString())
                        when (response.status) {
                            200, 201, 204 -> onDone()
                            401 -> onSessionRejected()
                            403 -> failure = R.string.mobile_access_denied
                            429 -> failure = R.string.mobile_rate_limited
                            409 -> failure = if (needsCode) witnessRefusal(response.body)
                                else R.string.att2_verify_conflict
                            400, 422 -> failure = if (needsCode) witnessRefusal(response.body)
                                else R.string.att2_verify_failed
                            else -> failure = R.string.att2_verify_failed
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        failure = R.string.att2_verify_failed
                    } finally {
                        busy = false
                    }
                }
            }
        }, modifier = Modifier.fillMaxWidth(),
            enabled = when {
                needsCode -> code.isNotBlank()
                approving -> true
                else -> note.isNotBlank()
            },
            disabledReason = stringResource(if (needsCode) R.string.att2_witness_code_required
                else R.string.att2_verify_note_required),
            status = if (busy) ButtonFeedbackStatus.Busy else ButtonFeedbackStatus.Idle)
        FiveSecondaryButton(stringResource(R.string.att_cancel), onDismiss, modifier = Modifier.fillMaxWidth())
    }
}

/** The server's own reason for refusing an approval, in words HR can act on. Every one of them keeps
 *  the witness physical: the answer is a fresh code and the employee present, never a picture or a
 *  forwarded code. */
private fun witnessRefusal(body: String): Int = when (refusalWord(body)) {
    "expired" -> R.string.att2_witness_expired
    "used" -> R.string.att2_witness_used
    "self" -> R.string.att2_witness_self
    "correction_unavailable" -> R.string.att2_witness_gone
    "unknown", "not_allowed" -> R.string.att2_witness_unknown
    "busy" -> R.string.att2_witness_busy
    else -> R.string.att2_witness_refused
}
