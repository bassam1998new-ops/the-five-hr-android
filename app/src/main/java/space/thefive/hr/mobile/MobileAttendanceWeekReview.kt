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
 * The working week is a company-wide change, so it takes two steps, the way the web does it: review
 * what it would do, then apply it.
 *
 * The review is the server's own preview — how many people it covers, how many it moves, how many
 * keep their own week, and what each day does to the counts — and the apply carries that preview's
 * token and hash under an operation id a retry reuses. A change with no effect, a week that moved
 * underneath, or a week nobody previewed cannot be applied: the preview says so and offers nothing.
 */
@Composable
internal fun WeekReviewAndApply(api: AttendanceApi, workplace: String, draft: Map<String, String>,
    saved: Map<String, String>, onSaved: (Map<String, String>) -> Unit, onSessionRejected: () -> Unit) {
    var busy by remember { mutableIntStateOf(0) }
    var failure by remember { mutableIntStateOf(0) }
    var preview by remember { mutableStateOf<WeekPreview?>(null) }
    var previewedDraft by remember { mutableStateOf<Map<String, String>?>(null) }
    var operationId by remember { mutableStateOf<String?>(null) }
    var customUnderstood by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val changed = draft != saved
    val current = preview?.takeIf { previewedDraft == draft }

    fun review() {
        busy = 1
        failure = 0
        customUnderstood = false
        scope.launch {
            try {
                val response = api.previewWeek(weekBody(draft))
                when (response.status) {
                    200 -> {
                        preview = WeekPreview.parse(response.body, workplace)
                        previewedDraft = draft
                        operationId = java.util.UUID.randomUUID().toString()
                    }
                    400 -> {
                        /* The days themselves were refused; there is nothing to review. */
                        preview = null
                        failure = when (refusalReason(response.body)) {
                            "no_changes" -> R.string.att2_week_nothing
                            else -> R.string.att2_week_invalid
                        }
                    }
                    401 -> onSessionRejected()
                    403 -> failure = R.string.mobile_access_denied
                    429 -> failure = R.string.mobile_rate_limited
                    else -> failure = R.string.att2_week_preview_failed
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failure = R.string.att2_week_preview_failed
            } finally {
                busy = 0
            }
        }
    }

    fun apply(read: WeekPreview) {
        val id = operationId
        if (id == null || weekPreviewExpired(read.expiresAt)) {
            /* An expired preview is reviewed again, never applied on its old token. */
            failure = R.string.att2_week_expired
            preview = null
            return
        }
        busy = 2
        failure = 0
        scope.launch {
            try {
                val custom = if (customUnderstood && read.customCount > 0) read.customCount else null
                val response = api.saveWeek(weekApplyBody(read.week, id, read.token, read.requestHash, custom))
                when (response.status) {
                    200, 201, 204 -> {
                        val week = WeekSaved.parse(response.body, workplace).week
                        preview = null
                        previewedDraft = null
                        operationId = null
                        customUnderstood = false
                        onSaved(week)
                    }
                    401 -> onSessionRejected()
                    403 -> {
                        /* `operation_key_mismatch` is this phone reusing an id for another week. */
                        failure = when (refusalReason(response.body)) {
                            "operation_key_mismatch" -> R.string.att2_week_key_mismatch
                            else -> R.string.mobile_access_denied
                        }
                        preview = null
                    }
                    400 -> {
                        failure = when (refusalReason(response.body)) {
                            "no_changes" -> R.string.att2_week_nothing
                            else -> R.string.att2_week_invalid
                        }
                        preview = null
                    }
                    409 -> {
                        failure = when (refusalReason(response.body)) {
                            "payroll_review_required" -> R.string.att2_week_hold_payroll
                            "leave_review_required" -> R.string.att2_week_hold_leave
                            else -> R.string.att2_week_stale
                        }
                        preview = null
                    }
                    429 -> failure = R.string.mobile_rate_limited
                    503 -> failure = R.string.att2_week_unreachable
                    else -> failure = R.string.att2_week_refused
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                /* The write may have landed: the preview is kept so a retry reuses its operation id. */
                failure = R.string.att2_week_unreachable
            } finally {
                busy = 0
            }
        }
    }

    if (failure != 0) Text(stringResource(failure), color = FiveHrTheme.colors.failed,
        style = FiveHrTheme.textStyles.small)
    FivePrimaryButton(stringResource(R.string.att2_week_review), { if (busy == 0) review() },
        modifier = Modifier.fillMaxWidth(), enabled = changed && busy == 0,
        disabledReason = stringResource(R.string.att2_week_unchanged),
        status = if (busy == 1) ButtonFeedbackStatus.Busy else ButtonFeedbackStatus.Idle)
    Text(stringResource(R.string.att2_week_review_hint), style = FiveHrTheme.textStyles.small,
        color = FiveHrTheme.colors.textQuiet)

    current?.let { read ->
        WeekPreviewBlock(read)
        if (read.canApply) {
            if (read.customCount > 0) {
                FiveHrToggleRow(stringResource(R.string.att2_week_custom_confirm, read.customCount.toString()),
                    customUnderstood, { customUnderstood = it })
            }
            val ready = read.customCount == 0 || customUnderstood
            FivePrimaryButton(stringResource(R.string.att2_week_apply), { if (busy == 0) apply(read) },
                modifier = Modifier.fillMaxWidth(), enabled = busy == 0 && ready,
                disabledReason = stringResource(R.string.att2_week_custom_required),
                status = if (busy == 2) ButtonFeedbackStatus.Busy else ButtonFeedbackStatus.Idle)
        }
    }
}

/** What the preview answered, in plain words: who it covers and moves, and what each day does. */
@Composable
private fun WeekPreviewBlock(preview: WeekPreview) {
    FiveHrGroupedList(stringResource(R.string.att2_week_preview_title)) {
        FiveHrGroupRow(stringResource(R.string.att2_week_affected, preview.affectedCount.toString(),
            preview.targetCount.toString()), modifier = Modifier.fillMaxWidth())
        if (preview.protectedCount > 0) {
            FiveHrGroupRow(stringResource(R.string.att2_week_protected, preview.protectedCount.toString()))
        }
        if (preview.customCount > 0) {
            FiveHrGroupRow(stringResource(R.string.att2_week_custom, preview.customCount.toString()))
        }
        if (preview.defaultMissingHours) {
            FiveHrGroupRow(stringResource(R.string.att2_week_missing_hours))
        }
    }
    if (preview.days.isNotEmpty()) {
        FiveHrGroupedList(stringResource(R.string.att2_week_days_title)) {
            preview.days.take(WEEK_PREVIEW_DAYS).forEach { day ->
                FiveHrGroupRow(dayHeading(day.date), subtitle = weekDayLine(day))
            }
        }
        if (preview.days.size > WEEK_PREVIEW_DAYS) {
            Text(stringResource(R.string.att2_week_days_more, WEEK_PREVIEW_DAYS.toString(),
                preview.days.size.toString()), style = FiveHrTheme.textStyles.small,
                color = FiveHrTheme.colors.textQuiet)
        }
    }
    if (preview.people.isNotEmpty()) {
        FiveHrGroupedList(stringResource(R.string.att2_week_people_title)) {
            preview.people.forEach { person ->
                FiveHrGroupRow(person.name,
                    subtitle = if (person.changed) null else stringResource(R.string.att2_week_person_same))
            }
        }
        if (preview.affectedCount > preview.people.count { it.changed }) {
            Text(stringResource(R.string.att2_week_people_more,
                preview.people.count { it.changed }.toString(), preview.affectedCount.toString()),
                style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
        }
    }
    if (!preview.canApply) {
        Text(stringResource(when (preview.reason) {
            "no_changes" -> R.string.att2_week_nothing
            "payroll_review_required" -> R.string.att2_week_hold_payroll
            "leave_review_required" -> R.string.att2_week_hold_leave
            else -> R.string.att2_week_refused
        }), style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.attentionInk)
    }
}

/** How many days of the preview the screen draws; the rest are named, never silently dropped. */
private const val WEEK_PREVIEW_DAYS = 10

/** One day's move, naming only the states whose counts change: "working 40 → 0 · off 0 → 40". */
@Composable
private fun weekDayLine(day: WeekDayChange): String {
    val parts = buildList {
        if (day.beforeWorking != day.afterWorking) add(stringResource(R.string.att2_week_day_working,
            day.beforeWorking.toString(), day.afterWorking.toString()))
        if (day.beforeOff != day.afterOff) add(stringResource(R.string.att2_week_day_off,
            day.beforeOff.toString(), day.afterOff.toString()))
        if (day.beforeUnknown != day.afterUnknown) add(stringResource(R.string.att2_week_day_unknown,
            day.beforeUnknown.toString(), day.afterUnknown.toString()))
    }
    return if (parts.isEmpty()) stringResource(R.string.att2_week_day_same) else parts.joinToString(" · ")
}

/** Whether the preview the server handed out has already run out. An expiry this phone cannot read is
 *  left to the server, which refuses a stale token with its own word. */
internal fun weekPreviewExpired(expiresAt: String): Boolean = runCatching {
    java.time.Instant.parse(expiresAt).isBefore(java.time.Instant.now())
}.getOrDefault(false)
