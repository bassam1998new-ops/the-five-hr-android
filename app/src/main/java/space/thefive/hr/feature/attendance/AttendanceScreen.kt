package space.thefive.hr.feature.attendance

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import space.thefive.hr.R
import space.thefive.hr.core.network.AttendanceCorrectionItem
import space.thefive.hr.core.network.AttendanceDayDetailResponse
import space.thefive.hr.core.network.AttendanceDayItem
import space.thefive.hr.core.network.AttendanceSummary
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrPalette
import space.thefive.hr.ui.theme.FiveHrTheme
import java.util.Locale

/**
 * Employee self-service Attendance & Check-In screen (Slice 3A).
 * Follows `design/screens/04-attendance-and-checkin.md` using Settings V85 light-only tokens,
 * EN (LTR) + AR (RTL) mirroring, and 48dp minimum touch targets.
 */
@Composable
fun AttendanceScreen(
    state: AttendanceUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onStartCheckin: (String) -> Unit,
    onCommitCheckin: () -> Unit,
    onRefuseBiometricConsent: () -> Unit,
    onCancelAttempt: () -> Unit,
    onDayClick: (String) -> Unit,
    onDismissDayDetail: () -> Unit,
    onOpenCorrectionDialog: (String) -> Unit,
    onDismissCorrectionDialog: () -> Unit,
    onCorrectionDateChanged: (String) -> Unit,
    onCorrectionTypeChanged: (String) -> Unit,
    onCorrectionTimeChanged: (String) -> Unit,
    onCorrectionReasonChanged: (String) -> Unit,
    onSubmitCorrection: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(FiveHrPalette.Page)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.PageEdgePhone, vertical = spacing.Space4),
            verticalArrangement = Arrangement.spacedBy(spacing.CardGapPhone),
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = spacing.MinTouchTarget),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                TextButton(
                    onClick = onBack,
                    modifier = Modifier
                        .heightIn(min = spacing.MinTouchTarget)
                        .testTag("att_back"),
                ) {
                    Text(
                        text = stringResource(R.string.att_back),
                        style = textStyles.buttonLabelDense,
                        color = FiveHrPalette.Brand,
                    )
                }
                Text(
                    text = stringResource(R.string.att_title),
                    style = textStyles.sectionTitle,
                    color = FiveHrPalette.Ink,
                    modifier = Modifier.testTag("att_title"),
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(FiveHrPalette.BrandTint)
                        .padding(horizontal = spacing.Space3, vertical = spacing.Space1)
                        .testTag("att_month_pill"),
                ) {
                    Text(
                        text = state.month,
                        style = textStyles.smallBold,
                        color = FiveHrPalette.Brand,
                    )
                }
            }

            // Today check-in / check-out card
            CheckinActionCard(
                state = state,
                onStartCheckin = onStartCheckin,
                onCommitCheckin = onCommitCheckin,
                onRefuseBiometricConsent = onRefuseBiometricConsent,
                onCancelAttempt = onCancelAttempt,
                onOpenCorrectionDialog = { onOpenCorrectionDialog("") },
            )

            // Main content states
            when {
                state.isLoading -> AttendanceLoadingCard()
                state.errorMessage != null -> AttendanceErrorCard(
                    message = state.errorMessage,
                    onRetry = onRetry,
                )
                else -> {
                    val summary = state.summary
                    if (summary != null) {
                        AttendanceSummaryStrip(summary = summary)
                    }

                    // Daily log section
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.att_daily_log_heading),
                            style = textStyles.sectionTitle,
                            color = FiveHrPalette.Ink,
                        )
                        TextButton(
                            onClick = { onOpenCorrectionDialog("") },
                            modifier = Modifier
                                .heightIn(min = spacing.MinTouchTarget)
                                .testTag("att_open_correction_button"),
                        ) {
                            Text(
                                text = stringResource(R.string.att_request_correction_cta),
                                style = textStyles.buttonLabelDense,
                                color = FiveHrPalette.Brand,
                            )
                        }
                    }

                    if (state.days.isEmpty()) {
                        AttendanceCard(modifier = Modifier.testTag("att_empty")) {
                            Text(
                                text = stringResource(R.string.att_empty_month),
                                style = textStyles.body,
                                color = FiveHrPalette.TextQuiet,
                            )
                        }
                    } else {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("att_days_list"),
                            shape = RoundedCornerShape(16.dp),
                            color = FiveHrPalette.Surface,
                            shadowElevation = FiveHrTheme.elevation.Card,
                            border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                state.days.forEachIndexed { index, day ->
                                    if (index > 0) {
                                        HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                                    }
                                    AttendanceDayRow(
                                        day = day,
                                        onClick = { onDayClick(day.date) },
                                    )
                                }
                            }
                        }
                    }

                    // Pending corrections list
                    if (state.corrections.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.att_corrections_heading),
                            style = textStyles.sectionTitle,
                            color = FiveHrPalette.Ink,
                        )
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("att_corrections_list"),
                            shape = RoundedCornerShape(16.dp),
                            color = FiveHrPalette.Surface,
                            shadowElevation = FiveHrTheme.elevation.Card,
                            border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                state.corrections.forEachIndexed { index, item ->
                                    if (index > 0) {
                                        HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                                    }
                                    CorrectionRow(item = item)
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(spacing.Space4))
        }
    }

    // Day detail dialog
    if (state.selectedDay != null || state.isDayDetailLoading || state.dayDetailError != null) {
        DayDetailDialog(
            detail = state.selectedDay,
            isLoading = state.isDayDetailLoading,
            errorMessage = state.dayDetailError,
            onDismiss = onDismissDayDetail,
            onRequestCorrection = { date ->
                onDismissDayDetail()
                onOpenCorrectionDialog(date)
            },
        )
    }

    // Correction request dialog
    if (state.showCorrectionDialog) {
        CorrectionRequestDialog(
            state = state,
            onDismiss = onDismissCorrectionDialog,
            onDateChanged = onCorrectionDateChanged,
            onTypeChanged = onCorrectionTypeChanged,
            onTimeChanged = onCorrectionTimeChanged,
            onReasonChanged = onCorrectionReasonChanged,
            onSubmit = onSubmitCorrection,
        )
    }
}

@Composable
private fun CheckinActionCard(
    state: AttendanceUiState,
    onStartCheckin: (String) -> Unit,
    onCommitCheckin: () -> Unit,
    onRefuseBiometricConsent: () -> Unit,
    onCancelAttempt: () -> Unit,
    onOpenCorrectionDialog: () -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    val isCheckOut = state.checkinAction == AttendanceUiState.ACTION_CHECK_OUT

    AttendanceCard(modifier = Modifier.testTag("att_checkin_card")) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.Space3)) {
            Text(
                text = stringResource(R.string.att_today_heading),
                style = textStyles.smallBold,
                color = FiveHrPalette.TextQuiet,
            )

            // Active attempt requiring liveness on a white surface
            val active = state.activeAttempt
            if (active != null) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("att_liveness_panel"),
                    shape = RoundedCornerShape(12.dp),
                    color = FiveHrPalette.Surface,
                    border = BorderStroke(1.dp, FiveHrPalette.Brand),
                ) {
                    Column(
                        modifier = Modifier.padding(spacing.Space3),
                        verticalArrangement = Arrangement.spacedBy(spacing.Space2),
                    ) {
                        Text(
                            text = if (active.requiresLiveness) {
                                stringResource(R.string.att_liveness_required_title)
                            } else {
                                stringResource(R.string.att_attempt_ready_title)
                            },
                            style = textStyles.itemTitle,
                            color = FiveHrPalette.Brand,
                        )
                        Text(
                            text = if (active.requiresLiveness) {
                                stringResource(R.string.att_liveness_required_body)
                            } else {
                                stringResource(R.string.att_attempt_ready_body)
                            },
                            style = textStyles.small,
                            color = FiveHrPalette.Ink,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
                        ) {
                            Button(
                                onClick = onCommitCheckin,
                                enabled = !state.isBusy && !state.biometricConsentRequired && !state.geofenceBlocked,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = spacing.MinTouchTarget)
                                    .testTag("att_commit_checkin_cta"),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = FiveHrPalette.Brand,
                                    contentColor = FiveHrPalette.Surface,
                                ),
                            ) {
                                Text(
                                    text = stringResource(R.string.att_commit_checkin_cta),
                                    style = textStyles.buttonLabelDense,
                                )
                            }
                            OutlinedButton(
                                onClick = onCancelAttempt,
                                enabled = !state.isBusy,
                                modifier = Modifier
                                    .heightIn(min = spacing.MinTouchTarget)
                                    .testTag("att_cancel_attempt_cta"),
                                shape = RoundedCornerShape(10.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.att_cancel),
                                    style = textStyles.buttonLabelDense,
                                    color = FiveHrPalette.Ink,
                                )
                            }
                        }
                        if (active.requiresLiveness || active.requiresConsent) {
                            TextButton(
                                onClick = onRefuseBiometricConsent,
                                modifier = Modifier
                                    .heightIn(min = spacing.MinTouchTarget)
                                    .testTag("att_refuse_consent_cta"),
                            ) {
                                Text(
                                    text = stringResource(R.string.att_refuse_consent_cta),
                                    style = textStyles.smallBold,
                                    color = FiveHrPalette.Failed,
                                )
                            }
                        }
                    }
                }
            }

            // Biometric consent refusal state
            if (state.biometricConsentRequired) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(FiveHrPalette.AttentionTint)
                        .padding(spacing.Space3)
                        .testTag("att_consent_refusal_banner"),
                ) {
                    Text(
                        text = state.checkinErrorMessage
                            ?: stringResource(R.string.att_biometric_consent_refused),
                        style = textStyles.small,
                        color = FiveHrPalette.AttentionInk,
                    )
                }
            }

            // Geofence outside-area refusal state
            if (state.geofenceBlocked) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(FiveHrPalette.AttentionTint)
                        .padding(spacing.Space3)
                        .testTag("att_geofence_banner"),
                ) {
                    Text(
                        text = state.checkinErrorMessage
                            ?: stringResource(R.string.att_geofence_outside_area),
                        style = textStyles.small,
                        color = FiveHrPalette.AttentionInk,
                    )
                }
            }

            // Generic check-in error
            if (state.checkinErrorMessage != null && !state.biometricConsentRequired && !state.geofenceBlocked) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(FiveHrPalette.FailedTint)
                        .padding(spacing.Space3)
                        .testTag("att_checkin_error"),
                ) {
                    Text(
                        text = state.checkinErrorMessage,
                        style = textStyles.small,
                        color = FiveHrPalette.Failed,
                    )
                }
            }

            // Last committed confirmation
            val commit = state.lastCommit
            if (commit != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(FiveHrPalette.BrandTint)
                        .padding(spacing.Space3)
                        .testTag("att_commit_confirmation"),
                ) {
                    Text(
                        text = if (commit.counted) {
                            stringResource(R.string.att_commit_counted)
                        } else {
                            stringResource(R.string.att_pending_hr_review)
                        },
                        style = textStyles.smallBold,
                        color = FiveHrPalette.Brand,
                    )
                }
            }

            // Primary Check-in / Check-out button (52dp touch target)
            Button(
                onClick = { onStartCheckin(state.checkinAction) },
                enabled = !state.isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("att_checkin_cta"),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = FiveHrPalette.Brand,
                    contentColor = FiveHrPalette.Surface,
                ),
            ) {
                Text(
                    text = if (isCheckOut) {
                        stringResource(R.string.att_check_out_cta)
                    } else {
                        stringResource(R.string.att_check_in_cta)
                    },
                    style = textStyles.buttonLabelDense,
                )
            }

            if (state.geofenceBlocked || state.biometricConsentRequired) {
                OutlinedButton(
                    onClick = onOpenCorrectionDialog,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = spacing.MinTouchTarget)
                        .testTag("att_fallback_correction_cta"),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Text(
                        text = stringResource(R.string.att_request_correction_cta),
                        style = textStyles.buttonLabelDense,
                        color = FiveHrPalette.Brand,
                    )
                }
            }
        }
    }
}

@Composable
private fun AttendanceSummaryStrip(summary: AttendanceSummary) {
    val spacing = FiveHrTheme.spacing
    val hours = summary.totalMinutes / 60
    val minutes = summary.totalMinutes % 60
    val totalFormatted = String.format(Locale.US, "%dh %02dm", hours, minutes)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("att_summary_strip"),
        verticalArrangement = Arrangement.spacedBy(spacing.Space2),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
        ) {
            SummaryTile(
                label = stringResource(R.string.att_summary_present),
                value = summary.presentDays.toString(),
                modifier = Modifier.weight(1f),
            )
            SummaryTile(
                label = stringResource(R.string.att_summary_late),
                value = summary.lateDays.toString(),
                modifier = Modifier.weight(1f),
            )
            SummaryTile(
                label = stringResource(R.string.att_summary_absent),
                value = summary.absentDays.toString(),
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
        ) {
            SummaryTile(
                label = stringResource(R.string.att_summary_leave),
                value = summary.leaveDays.toString(),
                modifier = Modifier.weight(1f),
            )
            SummaryTile(
                label = stringResource(R.string.att_summary_total_time),
                value = totalFormatted,
                modifier = Modifier.weight(2f),
            )
        }
    }
}

@Composable
private fun SummaryTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = FiveHrPalette.Surface,
        border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
    ) {
        Column(
            modifier = Modifier.padding(spacing.Space3),
            verticalArrangement = Arrangement.spacedBy(spacing.Space1),
        ) {
            Text(
                text = value,
                style = textStyles.sectionTitle,
                color = FiveHrPalette.Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = label,
                style = textStyles.small,
                color = FiveHrPalette.TextQuiet,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun AttendanceDayRow(
    day: AttendanceDayItem,
    onClick: () -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    val dotColor = when (day.status.lowercase(Locale.US)) {
        "present" -> FiveHrPalette.Done
        "late", "pending", "pending_review" -> FiveHrPalette.Attention
        "absent" -> FiveHrPalette.Failed
        else -> FiveHrPalette.Brand
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = spacing.RowPaddingHorizontal, vertical = spacing.Space3)
            .testTag("att_day_${day.date}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.Space3),
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(dotColor),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = day.date,
                style = textStyles.itemTitle,
                color = FiveHrPalette.Ink,
            )
            val times = listOfNotNull(
                day.checkInTime?.takeIf { it.isNotBlank() },
                day.checkOutTime?.takeIf { it.isNotBlank() },
            ).joinToString(" - ")
            Text(
                text = times.ifBlank { day.status },
                style = textStyles.small,
                color = FiveHrPalette.TextQuiet,
            )
        }
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(spacing.Space1),
        ) {
            Text(
                text = day.status,
                style = textStyles.smallBold,
                color = FiveHrPalette.Ink,
            )
            if (day.correctionPending) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(FiveHrPalette.AttentionTint)
                        .padding(horizontal = spacing.Space2, vertical = 2.dp)
                        .testTag("att_correction_pending_${day.date}"),
                ) {
                    Text(
                        text = stringResource(R.string.att_correction_pending_badge),
                        style = textStyles.smallBold,
                        color = FiveHrPalette.AttentionInk,
                    )
                }
            } else if (day.pendingReview) {
                Text(
                    text = stringResource(R.string.att_pending_hr_review),
                    style = textStyles.small,
                    color = FiveHrPalette.AttentionInk,
                )
            }
        }
    }
}

@Composable
private fun CorrectionRow(item: AttendanceCorrectionItem) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = spacing.RowMinHeight)
            .padding(horizontal = spacing.RowPaddingHorizontal, vertical = spacing.Space3)
            .testTag("att_correction_row_${item.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "${item.date} • ${item.requestedTime}",
                style = textStyles.itemTitle,
                color = FiveHrPalette.Ink,
            )
            Text(
                text = item.reason,
                style = textStyles.small,
                color = FiveHrPalette.TextQuiet,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(FiveHrPalette.AttentionTint)
                .padding(horizontal = spacing.Space2, vertical = spacing.Space1),
        ) {
            Text(
                text = item.status,
                style = textStyles.smallBold,
                color = FiveHrPalette.AttentionInk,
            )
        }
    }
}

@Composable
private fun DayDetailDialog(
    detail: AttendanceDayDetailResponse?,
    isLoading: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onRequestCorrection: (String) -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = FiveHrPalette.Surface,
        title = {
            Text(
                text = detail?.date ?: stringResource(R.string.att_day_detail_title),
                style = textStyles.sectionTitle,
                color = FiveHrPalette.Ink,
            )
        },
        text = {
            when {
                isLoading -> {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = FiveHrPalette.Brand,
                        )
                        Text(
                            text = stringResource(R.string.att_loading),
                            style = textStyles.body,
                            color = FiveHrPalette.TextQuiet,
                        )
                    }
                }
                errorMessage != null -> {
                    Text(
                        text = errorMessage,
                        style = textStyles.body,
                        color = FiveHrPalette.Failed,
                    )
                }
                detail != null -> {
                    Column(verticalArrangement = Arrangement.spacedBy(spacing.Space2)) {
                        Text(
                            text = "${stringResource(R.string.att_status_label)}: ${detail.status}",
                            style = textStyles.body,
                            color = FiveHrPalette.Ink,
                        )
                        if (detail.correctionPending) {
                            Text(
                                text = stringResource(R.string.att_correction_pending_badge),
                                style = textStyles.smallBold,
                                color = FiveHrPalette.AttentionInk,
                                modifier = Modifier.testTag("att_detail_correction_pending"),
                            )
                        }
                        if (detail.events.isEmpty()) {
                            Text(
                                text = stringResource(R.string.att_no_events),
                                style = textStyles.small,
                                color = FiveHrPalette.TextQuiet,
                            )
                        } else {
                            detail.events.forEach { ev ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = ev.type,
                                        style = textStyles.smallBold,
                                        color = FiveHrPalette.Ink,
                                    )
                                    Text(
                                        text = ev.timestamp,
                                        style = textStyles.small,
                                        color = FiveHrPalette.TextQuiet,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (detail != null) {
                TextButton(
                    onClick = { onRequestCorrection(detail.date) },
                    modifier = Modifier.heightIn(min = spacing.MinTouchTarget),
                ) {
                    Text(
                        text = stringResource(R.string.att_request_correction_cta),
                        style = textStyles.buttonLabelDense,
                        color = FiveHrPalette.Brand,
                    )
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = spacing.MinTouchTarget),
            ) {
                Text(
                    text = stringResource(R.string.att_close),
                    style = textStyles.buttonLabelDense,
                    color = FiveHrPalette.TextQuiet,
                )
            }
        },
    )
}

@Composable
private fun CorrectionRequestDialog(
    state: AttendanceUiState,
    onDismiss: () -> Unit,
    onDateChanged: (String) -> Unit,
    onTypeChanged: (String) -> Unit,
    onTimeChanged: (String) -> Unit,
    onReasonChanged: (String) -> Unit,
    onSubmit: () -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = FiveHrPalette.Surface,
        modifier = Modifier.testTag("att_correction_dialog"),
        title = {
            Text(
                text = stringResource(R.string.att_correction_dialog_title),
                style = textStyles.sectionTitle,
                color = FiveHrPalette.Ink,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.Space2)) {
                OutlinedTextField(
                    value = state.correctionDate,
                    onValueChange = onDateChanged,
                    label = { Text(stringResource(R.string.att_correction_date_label)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("att_correction_date_input"),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.Space1),
                ) {
                    listOf(
                        AttendanceUiState.CORRECTION_CHECK_IN to R.string.att_type_check_in,
                        AttendanceUiState.CORRECTION_CHECK_OUT to R.string.att_type_check_out,
                        AttendanceUiState.CORRECTION_BOTH to R.string.att_type_both,
                    ).forEach { (typeValue, labelRes) ->
                        val selected = state.correctionType == typeValue
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = spacing.MinTouchTarget)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onTypeChanged(typeValue) }
                                .testTag("att_type_$typeValue"),
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) FiveHrPalette.BrandTint else FiveHrPalette.Surface,
                            border = BorderStroke(
                                1.dp,
                                if (selected) FiveHrPalette.Brand else FiveHrPalette.Line,
                            ),
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(spacing.Space1)) {
                                Text(
                                    text = stringResource(labelRes),
                                    style = textStyles.smallBold,
                                    color = if (selected) FiveHrPalette.Brand else FiveHrPalette.TextQuiet,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = state.correctionRequestedTime,
                    onValueChange = onTimeChanged,
                    label = { Text(stringResource(R.string.att_correction_time_label)) },
                    placeholder = { Text("09:00") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("att_correction_time_input"),
                )
                OutlinedTextField(
                    value = state.correctionReason,
                    onValueChange = onReasonChanged,
                    label = { Text(stringResource(R.string.att_correction_reason_label)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("att_correction_reason_input"),
                )
                if (state.correctionValidationError != null) {
                    Text(
                        text = stringResource(R.string.att_correction_validation_error),
                        style = textStyles.small,
                        color = FiveHrPalette.Failed,
                        modifier = Modifier.testTag("att_correction_validation_error"),
                    )
                }
                if (state.correctionSubmitError != null) {
                    Text(
                        text = state.correctionSubmitError,
                        style = textStyles.small,
                        color = FiveHrPalette.Failed,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onSubmit,
                enabled = !state.isBusy,
                modifier = Modifier
                    .heightIn(min = spacing.MinTouchTarget)
                    .testTag("att_correction_submit"),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = FiveHrPalette.Brand,
                    contentColor = FiveHrPalette.Surface,
                ),
            ) {
                Text(
                    text = stringResource(R.string.att_submit_correction_cta),
                    style = textStyles.buttonLabelDense,
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = spacing.MinTouchTarget),
            ) {
                Text(
                    text = stringResource(R.string.att_cancel),
                    style = textStyles.buttonLabelDense,
                    color = FiveHrPalette.TextQuiet,
                )
            }
        },
    )
}

@Composable
private fun AttendanceLoadingCard() {
    AttendanceCard(modifier = Modifier.testTag("att_loading")) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = FiveHrTheme.spacing.Space3),
            horizontalArrangement = Arrangement.spacedBy(FiveHrTheme.spacing.Space3, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
                color = FiveHrPalette.Brand,
            )
            Text(
                text = stringResource(R.string.att_loading),
                style = FiveHrTheme.textStyles.body,
                color = FiveHrPalette.TextQuiet,
            )
        }
    }
}

@Composable
private fun AttendanceErrorCard(
    message: String,
    onRetry: () -> Unit,
) {
    AttendanceCard(modifier = Modifier.testTag("att_error")) {
        Column(verticalArrangement = Arrangement.spacedBy(FiveHrTheme.spacing.Space3)) {
            Text(
                text = stringResource(R.string.att_error_title),
                style = FiveHrTheme.textStyles.sectionTitle,
                color = FiveHrPalette.Failed,
            )
            Text(
                text = message,
                style = FiveHrTheme.textStyles.body,
                color = FiveHrPalette.TextQuiet,
            )
            Button(
                onClick = onRetry,
                modifier = Modifier
                    .heightIn(min = FiveHrTheme.spacing.MinTouchTarget)
                    .testTag("att_retry_button"),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = FiveHrPalette.Brand,
                    contentColor = FiveHrPalette.Surface,
                ),
            ) {
                Text(
                    text = stringResource(R.string.att_retry),
                    style = FiveHrTheme.textStyles.buttonLabelDense,
                )
            }
        }
    }
}

@Composable
private fun AttendanceCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = FiveHrPalette.Surface,
        shadowElevation = FiveHrTheme.elevation.Card,
        border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
    ) {
        Box(modifier = Modifier.padding(FiveHrTheme.spacing.CardPadding)) {
            content()
        }
    }
}
