package space.thefive.hr.mobile

import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxWidth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import space.thefive.hr.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrTheme

/**
 * HR's decision on one correction: approve it, refuse it, or ask the employee for more.
 *
 * A refusal and a question both carry words, because the employee reads them: the button stays
 * disabled until HR has written something. Approving needs no note, the same as the web.
 */
@Composable
internal fun AttendanceDecisionSheet(api: AttendanceApi, workplace: String, request: AttendanceCorrection,
    onDismiss: () -> Unit, onDone: () -> Unit, onSessionRejected: () -> Unit) {
    var decision by remember(request.id) { mutableIntStateOf(0) }
    var note by remember(request.id) { mutableStateOf("") }
    var busy by remember(request.id) { mutableStateOf(false) }
    var failure by remember(request.id) { mutableIntStateOf(0) }
    val options = listOf(stringResource(R.string.att2_verify_approve),
        stringResource(R.string.att2_verify_reject), stringResource(R.string.att2_verify_more))
    val codes = listOf("approve", "reject", "more_info")
    val scope = rememberCoroutineScope()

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
        FiveHrSegmentedControl(options, decision, { decision = it })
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
                            decisionRequestBody(codes[decision], note),
                            java.util.UUID.randomUUID().toString())
                        when (response.status) {
                            200, 201, 204 -> onDone()
                            401 -> onSessionRejected()
                            403 -> failure = R.string.mobile_access_denied
                            409 -> failure = R.string.att2_verify_conflict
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
            enabled = codes[decision] == "approve" || note.isNotBlank(),
            disabledReason = stringResource(R.string.att2_verify_note_required),
            status = if (busy) ButtonFeedbackStatus.Busy else ButtonFeedbackStatus.Idle)
        FiveSecondaryButton(stringResource(R.string.att_cancel), onDismiss, modifier = Modifier.fillMaxWidth())
    }
}
