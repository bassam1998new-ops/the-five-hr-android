package space.thefive.hr.feature.attendance

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import space.thefive.hr.R
import space.thefive.hr.core.network.AttendanceCorrectionItem
import space.thefive.hr.core.network.AttendanceDayDetailResponse
import space.thefive.hr.core.network.AttendanceDayItem
import space.thefive.hr.core.network.AttendancePersonMonthResponse
import space.thefive.hr.core.network.AttendanceSummary
import space.thefive.hr.core.network.CreateCheckinAttemptResponse
import space.thefive.hr.core.ui.RequestAccessDialog
import space.thefive.hr.ui.components.FiveGlyph
import space.thefive.hr.ui.components.FiveHrAvatar
import space.thefive.hr.ui.components.FiveHrBlueRingMedallion
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import space.thefive.hr.ui.components.FiveHrBottomSheet
import space.thefive.hr.ui.components.FiveHrIconBackButton
import space.thefive.hr.ui.components.FiveHrProgressRing
import space.thefive.hr.ui.components.FiveHrSegmentedRing
import space.thefive.hr.ui.components.FiveProtoButtonVariant
import space.thefive.hr.ui.components.FiveProtoField
import space.thefive.hr.ui.components.FiveProtoPillButton
import space.thefive.hr.ui.components.FiveProtoSearchBar
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrPalette
import space.thefive.hr.ui.theme.FiveHrTheme
import java.util.Locale

/**
 * Employee self-service Attendance & Check-In screen (Slice 3A + Slice 3B hardware capture).
 * Follows `design/screens/04-attendance-and-checkin.md` using Settings V85 light-only tokens,
 * EN (LTR) + AR (RTL) mirroring, and 48dp minimum touch targets.
 */
@OptIn(ExperimentalMaterial3Api::class)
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
    onCorrectionOutTimeChanged: (String) -> Unit = {},
    onSelectMonth: (String) -> Unit = {},
    onRefresh: (() -> Unit)? = null,
    showTeamTabs: Boolean = true,
    onOpenRequestAccessDialog: () -> Unit = {},
    onDismissRequestAccessDialog: () -> Unit = {},
    onSubmitAccessRequest: (String) -> Unit = {},
    onRequestQrScan: () -> Unit = {},
    onQrCodeScanned: (String) -> Unit = {},
    onCancelQrScanner: () -> Unit = {},
    onOpenFaceLiveness: () -> Unit = {},
    onFaceLivenessCompleted: () -> Unit = {},
    onFaceLivenessFailed: (String?) -> Unit = {},
    onCancelFaceLiveness: () -> Unit = {},
    onLaunchLocationPermission: () -> Unit = {},
    onDismissLocationRationale: () -> Unit = {},
    onDismissLocationError: () -> Unit = {},
    onLaunchCameraPermission: () -> Unit = {},
    onDismissCameraRationale: () -> Unit = {},
    onOpenAppSettings: () -> Unit = {},
    onSelectSectionMode: (AttendanceSectionMode) -> Unit = {},
    onSelectTeamDayFilter: (String) -> Unit = {},
    onTeamPeopleQueryChanged: (String) -> Unit = {},
    onOpenPersonMonth: (String) -> Unit = {},
    onDismissPersonMonth: () -> Unit = {},
    onRetryTeamOrSetup: () -> Unit = onRetry,
    qrScannerContent: @Composable (onCodeScanned: (String) -> Unit, onCancel: () -> Unit) -> Unit = { onCode, onCancel ->
        OfficeQrScannerOverlay(
            onCodeScanned = onCode,
            onCancel = onCancel,
        )
    },
    faceLivenessContent: @Composable (
        attempt: CreateCheckinAttemptResponse,
        onComplete: () -> Unit,
        onError: (String?) -> Unit,
        onCancel: () -> Unit,
    ) -> Unit = { attempt, onComplete, onError, onCancel ->
        FaceLivenessOverlay(
            sessionId = attempt.livenessSessionId?.takeIf { it.isNotBlank() } ?: attempt.attemptId,
            region = attempt.livenessRegion,
            accessKeyId = attempt.livenessAccessKeyId,
            secretAccessKey = attempt.livenessSecretAccessKey,
            sessionToken = attempt.livenessSessionToken,
            expiration = attempt.livenessExpiration,
            onComplete = onComplete,
            onError = onError,
            onCancel = onCancel,
        )
    },
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    val isArabic = LocalLayoutDirection.current == LayoutDirection.Rtl
    var showNotWorkingSheet by remember { mutableStateOf(false) }
    var showCheckOutConfirmSheet by remember { mutableStateOf(false) }

    PullToRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = {
            when (state.sectionMode) {
                AttendanceSectionMode.MyAttendance -> onRefresh?.invoke() ?: onRetry()
                else -> onRetryTeamOrSetup()
            }
        },
        modifier = modifier
            .fillMaxSize()
            .background(FiveHrPalette.Page)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("att_pull_refresh"),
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
            // Top bar with interactive Month switcher (`< YYYY-MM >`)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = spacing.MinTouchTarget),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                FiveHrIconBackButton(
                    onClick = onBack,
                    description = stringResource(R.string.att_back),
                    modifier = Modifier.testTag("att_back"),
                )
                Text(
                    text = stringResource(R.string.att_title),
                    style = textStyles.sectionTitle,
                    color = FiveHrPalette.Ink,
                    modifier = Modifier.testTag("att_title"),
                )
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(FiveHrPalette.BrandTint)
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                        .testTag("att_month_pill"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .clickable(role = Role.Button) {
                                onSelectMonth(shiftYearMonth(state.month, -1))
                            }
                            .testTag("att_month_prev"),
                        contentAlignment = Alignment.Center,
                    ) {
                        FiveGlyph("back", Modifier.size(14.dp), FiveHrPalette.Brand)
                    }
                    Text(
                        text = state.month,
                        style = textStyles.smallBold,
                        color = FiveHrPalette.Brand,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .clickable(role = Role.Button) {
                                onSelectMonth(shiftYearMonth(state.month, 1))
                            }
                            .testTag("att_month_next"),
                        contentAlignment = Alignment.Center,
                    ) {
                        FiveGlyph("chevron", Modifier.size(14.dp), FiveHrPalette.Brand)
                    }
                }
            }

            // Prototype v13 Mode Switcher (hidden for EMPLOYEE role who only has My time)
            if (showTeamTabs) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .testTag("att_mode_bar"),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val modes = listOf(
                        AttendanceSectionMode.MyAttendance to Pair(R.string.v13_att_mode_mine, "att_mode_mine"),
                        AttendanceSectionMode.TeamDay to Pair(R.string.v13_att_mode_day, "att_mode_day"),
                        AttendanceSectionMode.ByPerson to Pair(R.string.v13_att_mode_people, "att_mode_people"),
                        AttendanceSectionMode.Setup to Pair(R.string.v13_att_mode_setup, "att_mode_setup"),
                    )
                    modes.forEach { (mode, meta) ->
                        val selected = state.sectionMode == mode
                        Surface(
                            modifier = Modifier
                                .heightIn(min = spacing.MinTouchTarget)
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { onSelectSectionMode(mode) }
                                .testTag(meta.second),
                            shape = RoundedCornerShape(999.dp),
                            color = if (selected) FiveHrPalette.Brand else FiveHrPalette.Surface,
                            border = BorderStroke(
                                FiveHrTheme.elevation.Hairline,
                                if (selected) FiveHrPalette.Brand else FiveHrPalette.Line,
                            ),
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = stringResource(meta.first),
                                    style = textStyles.smallBold,
                                    color = if (selected) FiveHrPalette.Surface else FiveHrPalette.Ink,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }

            if (showTeamTabs && state.sectionMode != AttendanceSectionMode.MyAttendance) {
                when (state.sectionMode) {
                    AttendanceSectionMode.TeamDay -> AttendanceTeamDaySection(
                        state = state,
                        onSelectFilter = onSelectTeamDayFilter,
                        onOpenPersonMonth = onOpenPersonMonth,
                        onRequestAccess = onOpenRequestAccessDialog,
                        onRetry = onRetryTeamOrSetup,
                    )
                    AttendanceSectionMode.ByPerson -> AttendanceTeamPeopleSection(
                        state = state,
                        onQueryChanged = onTeamPeopleQueryChanged,
                        onOpenPersonMonth = onOpenPersonMonth,
                        onRequestAccess = onOpenRequestAccessDialog,
                        onRetry = onRetryTeamOrSetup,
                    )
                    AttendanceSectionMode.Setup -> AttendanceSetupSection(
                        state = state,
                        isArabic = isArabic,
                        onRequestAccess = onOpenRequestAccessDialog,
                        onRetry = onRetryTeamOrSetup,
                    )
                    AttendanceSectionMode.MyAttendance -> Unit
                }
            } else {
            // Today check-in / check-out card
            CheckinActionCard(
                state = state,
                onStartCheckin = { action ->
                    if (action == AttendanceUiState.ACTION_CHECK_OUT) {
                        showCheckOutConfirmSheet = true
                    } else {
                        onStartCheckin(action)
                    }
                },
                onCommitCheckin = onCommitCheckin,
                onRefuseBiometricConsent = onRefuseBiometricConsent,
                onCancelAttempt = onCancelAttempt,
                onOpenCorrectionDialog = { onOpenCorrectionDialog(LocalDate.now().toString()) },
                onRequestQrScan = onRequestQrScan,
                onOpenFaceLiveness = onOpenFaceLiveness,
                onOpenAppSettings = onOpenAppSettings,
                onOpenNotWorkingHelp = { showNotWorkingSheet = true },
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

                    // Colour-coded interactive month calendar grid (`time.js` `myatt`)
                    AttendanceMonthCalendarCard(
                        month = state.month,
                        days = state.days,
                        isArabic = isArabic,
                        onDayClick = onDayClick,
                    )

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
            }

            Spacer(modifier = Modifier.height(spacing.Space4))
        }
    }

    if (state.selectedPersonMonth != null || state.isPersonMonthLoading) {
        PersonMonthDetailDialog(
            data = state.selectedPersonMonth,
            isLoading = state.isPersonMonthLoading,
            onDismiss = onDismissPersonMonth,
        )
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
            onOutTimeChanged = onCorrectionOutTimeChanged,
            onReasonChanged = onCorrectionReasonChanged,
            onSubmit = onSubmitCorrection,
        )
    }

    if (showNotWorkingSheet) {
        CheckinNotWorkingSheet(
            onScanQr = onRequestQrScan,
            onAskHrCorrection = { onOpenCorrectionDialog(LocalDate.now().toString()) },
            onOpenSettings = onOpenAppSettings,
            onDismiss = { showNotWorkingSheet = false },
        )
    }

    if (showCheckOutConfirmSheet) {
        CheckOutConfirmSheet(
            onConfirmCheckOut = { onStartCheckin(AttendanceUiState.ACTION_CHECK_OUT) },
            onDismiss = { showCheckOutConfirmSheet = false },
        )
    }

    if (state.showRequestAccessDialog) {
        RequestAccessDialog(
            sectionTitle = stringResource(R.string.att_title),
            grantorCount = 0,
            isPending = state.accessRequestPending,
            isSubmitting = state.isSubmittingAccessRequest,
            onDismiss = onDismissRequestAccessDialog,
            onSubmit = onSubmitAccessRequest,
        )
    }

    // Location permission rationale dialog
    if (state.showLocationRationale) {
        LocationRationaleDialog(
            onContinue = onLaunchLocationPermission,
            onDismiss = onDismissLocationRationale,
        )
    }

    // Camera permission rationale dialog
    if (state.showCameraRationale) {
        CameraRationaleDialog(
            step = state.pendingCameraStep,
            onContinue = onLaunchCameraPermission,
            onDismiss = onDismissCameraRationale,
        )
    }

    // Fullscreen white hardware capture overlays
    if (state.activeQrScanner) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .testTag("att_qr_scanner_overlay"),
            color = FiveHrPalette.Surface,
        ) {
            qrScannerContent(onQrCodeScanned, onCancelQrScanner)
        }
    } else if (state.activeFaceLiveness && state.activeAttempt != null) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .testTag("att_face_liveness_overlay"),
            color = FiveHrPalette.Surface,
        ) {
            faceLivenessContent(
                state.activeAttempt,
                onFaceLivenessCompleted,
                onFaceLivenessFailed,
                onCancelFaceLiveness,
            )
        }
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
    onRequestQrScan: () -> Unit,
    onOpenFaceLiveness: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onOpenNotWorkingHelp: () -> Unit = {},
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

            if (state.isReadingLocation) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(FiveHrPalette.BrandTint)
                        .padding(spacing.Space3)
                        .testTag("att_reading_location"),
                    horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = FiveHrPalette.Brand,
                    )
                    Text(
                        text = stringResource(R.string.att_hw_reading_location),
                        style = textStyles.smallBold,
                        color = FiveHrPalette.Brand,
                    )
                }
            }

            // Active attempt requiring liveness or ready for commit on a white surface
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
                        if (state.livenessErrorMessage != null) {
                            val livenessErrorText = when (state.livenessErrorMessage) {
                                AttendanceUiState.ERROR_CAMERA_PERMISSION_DENIED ->
                                    stringResource(R.string.att_hw_camera_denied)
                                AttendanceUiState.ERROR_LIVENESS_FAILED ->
                                    stringResource(R.string.att_hw_liveness_failed_default)
                                else -> state.livenessErrorMessage
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(FiveHrPalette.FailedTint)
                                    .padding(spacing.Space2)
                                    .testTag("att_liveness_error"),
                            ) {
                                Text(
                                    text = livenessErrorText,
                                    style = textStyles.small,
                                    color = FiveHrPalette.Failed,
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
                        ) {
                            Button(
                                onClick = {
                                    if (active.requiresLiveness) {
                                        onOpenFaceLiveness()
                                    } else {
                                        onCommitCheckin()
                                    }
                                },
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
                                    text = when {
                                        active.requiresLiveness && state.livenessErrorMessage != null ->
                                            stringResource(R.string.att_hw_retry_face_check)
                                        active.requiresLiveness ->
                                            stringResource(R.string.att_hw_start_face_check)
                                        else ->
                                            stringResource(R.string.att_commit_checkin_cta)
                                    },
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

            // Calm GPS recovery card for hardware location issues or outside-area geofence
            if (state.locationError != null || state.geofenceBlocked) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("att_gps_recovery_card"),
                    shape = RoundedCornerShape(12.dp),
                    color = FiveHrPalette.AttentionTint,
                    border = BorderStroke(1.dp, FiveHrPalette.Attention),
                ) {
                    Column(
                        modifier = Modifier.padding(spacing.Space3),
                        verticalArrangement = Arrangement.spacedBy(spacing.Space2),
                    ) {
                        Text(
                            text = stringResource(R.string.att_hw_gps_recovery_title),
                            style = textStyles.itemTitle,
                            color = FiveHrPalette.AttentionInk,
                        )
                        if (state.locationError != null) {
                            Text(
                                text = when (state.locationError) {
                                    LocationErrorKind.CoarseOnly ->
                                        stringResource(R.string.att_hw_gps_coarse_only)
                                    LocationErrorKind.PermissionDenied ->
                                        stringResource(R.string.att_hw_gps_permission_denied)
                                    LocationErrorKind.Unavailable ->
                                        stringResource(R.string.att_hw_gps_unavailable)
                                },
                                style = textStyles.small,
                                color = FiveHrPalette.AttentionInk,
                                modifier = Modifier.testTag("att_gps_recovery_reason"),
                            )
                        }
                        if (state.geofenceBlocked) {
                            Box(modifier = Modifier.testTag("att_geofence_banner")) {
                                Text(
                                    text = state.checkinErrorMessage
                                        ?: stringResource(R.string.att_geofence_outside_area),
                                    style = textStyles.small,
                                    color = FiveHrPalette.AttentionInk,
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
                        ) {
                            Button(
                                onClick = { onStartCheckin(state.checkinAction) },
                                enabled = !state.isBusy && !state.isReadingLocation,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = spacing.MinTouchTarget)
                                    .testTag("att_gps_retry_cta"),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = FiveHrPalette.Brand,
                                    contentColor = FiveHrPalette.Surface,
                                ),
                            ) {
                                Text(
                                    text = stringResource(R.string.att_hw_retry_gps),
                                    style = textStyles.buttonLabelDense,
                                )
                            }
                            OutlinedButton(
                                onClick = onRequestQrScan,
                                enabled = !state.isBusy,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = spacing.MinTouchTarget)
                                    .testTag("att_gps_scan_qr_cta"),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = FiveHrPalette.Surface,
                                    contentColor = FiveHrPalette.Brand,
                                ),
                            ) {
                                Text(
                                    text = stringResource(R.string.att_hw_scan_office_qr),
                                    style = textStyles.buttonLabelDense,
                                    color = FiveHrPalette.Brand,
                                )
                            }
                        }
                        if (state.locationError == LocationErrorKind.CoarseOnly ||
                            state.locationError == LocationErrorKind.PermissionDenied
                        ) {
                            OutlinedButton(
                                onClick = onOpenAppSettings,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = spacing.MinTouchTarget)
                                    .testTag("att_open_settings_cta"),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = FiveHrPalette.Surface,
                                    contentColor = FiveHrPalette.Ink,
                                ),
                            ) {
                                Text(
                                    text = stringResource(R.string.att_hw_open_settings),
                                    style = textStyles.buttonLabelDense,
                                    color = FiveHrPalette.Ink,
                                )
                            }
                        }
                    }
                }
            }

            // Generic check-in or permission error
            if (state.checkinErrorMessage != null && !state.biometricConsentRequired && !state.geofenceBlocked) {
                val isCameraDenied =
                    state.checkinErrorCode == AttendanceUiState.ERROR_CAMERA_PERMISSION_DENIED ||
                        state.checkinErrorMessage == AttendanceUiState.ERROR_CAMERA_PERMISSION_DENIED
                val displayError = when {
                    isCameraDenied -> stringResource(R.string.att_hw_camera_denied)
                    state.checkinErrorCode == AttendanceUiState.ERROR_INVALID_QR ||
                        state.checkinErrorMessage == AttendanceUiState.ERROR_INVALID_QR ->
                        stringResource(R.string.att_hw_qr_invalid)
                    else -> state.checkinErrorMessage
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(FiveHrPalette.FailedTint)
                        .padding(spacing.Space3)
                        .testTag("att_checkin_error"),
                    verticalArrangement = Arrangement.spacedBy(spacing.Space2),
                ) {
                    Text(
                        text = displayError,
                        style = textStyles.small,
                        color = FiveHrPalette.Failed,
                    )
                    if (isCameraDenied) {
                        OutlinedButton(
                            onClick = onOpenAppSettings,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = spacing.MinTouchTarget)
                                .testTag("att_open_settings_cta"),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = FiveHrPalette.Surface,
                                contentColor = FiveHrPalette.Ink,
                            ),
                        ) {
                            Text(
                                text = stringResource(R.string.att_hw_open_settings),
                                style = textStyles.buttonLabelDense,
                                color = FiveHrPalette.Ink,
                            )
                        }
                    }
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

            CheckinRecoveryGuideCard(
                errorCode = state.checkinErrorCode,
                locationError = state.locationError,
                geofenceBlocked = state.geofenceBlocked,
                onRetryGps = { onStartCheckin(state.checkinAction) },
                onScanQr = onRequestQrScan,
                onOpenSettings = onOpenAppSettings,
                onAskHrCorrection = onOpenCorrectionDialog,
            )

            // Primary Check-in / Check-out button (52dp touch target)
            Button(
                onClick = { onStartCheckin(state.checkinAction) },
                enabled = !state.isBusy && !state.isReadingLocation,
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

            if (active == null && state.locationError == null && !state.geofenceBlocked) {
                OutlinedButton(
                    onClick = onRequestQrScan,
                    enabled = !state.isBusy && !state.isReadingLocation,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = spacing.MinTouchTarget)
                        .testTag("att_scan_qr_cta"),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Text(
                        text = stringResource(R.string.att_hw_scan_office_qr),
                        style = textStyles.buttonLabelDense,
                        color = FiveHrPalette.Brand,
                    )
                }
            }

            TextButton(
                onClick = onOpenNotWorkingHelp,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .testTag("att_not_working_button"),
            ) {
                Text(
                    text = stringResource(R.string.v13_att_not_working_cta),
                    style = textStyles.smallBold,
                    color = FiveHrPalette.TextQuiet,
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
    val totalTrackedDays = (summary.presentDays + summary.lateDays + summary.absentDays + summary.leaveDays)
        .coerceAtLeast(1)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("att_summary_strip"),
        verticalArrangement = Arrangement.spacedBy(spacing.Space2),
    ) {
        // Prototype v13 3-Ring Summary Card (Hours / Late / Leave)
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("att_three_rings"),
            shape = RoundedCornerShape(18.dp),
            color = FiveHrPalette.Surface,
            shadowElevation = FiveHrTheme.elevation.Card,
            border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 14.dp, horizontal = 10.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    FiveHrProgressRing(
                        progress = (hours / 160f).coerceIn(0f, 1f),
                        centerText = "${hours}h",
                        size = 64.dp,
                        activeColor = FiveHrPalette.Brand,
                    )
                    Text(
                        text = stringResource(R.string.v13_att_ring_hours),
                        style = FiveHrTheme.textStyles.smallBold,
                        color = FiveHrPalette.Ink,
                    )
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    FiveHrProgressRing(
                        progress = (summary.lateDays.toFloat() / totalTrackedDays).coerceIn(0f, 1f),
                        centerText = summary.lateDays.toString(),
                        size = 64.dp,
                        activeColor = FiveHrPalette.Attention,
                    )
                    Text(
                        text = stringResource(R.string.v13_att_ring_late),
                        style = FiveHrTheme.textStyles.smallBold,
                        color = FiveHrPalette.Ink,
                    )
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    FiveHrProgressRing(
                        progress = (summary.leaveDays.toFloat() / totalTrackedDays).coerceIn(0f, 1f),
                        centerText = summary.leaveDays.toString(),
                        size = 64.dp,
                        activeColor = FiveHrPalette.Done,
                    )
                    Text(
                        text = stringResource(R.string.v13_att_ring_leave),
                        style = FiveHrTheme.textStyles.smallBold,
                        color = FiveHrPalette.Ink,
                    )
                }
            }
        }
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
private fun AttendanceTeamDaySection(
    state: AttendanceUiState,
    onSelectFilter: (String) -> Unit,
    onOpenPersonMonth: (String) -> Unit,
    onRequestAccess: () -> Unit,
    onRetry: () -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    when {
        state.teamDayLoading -> AttendanceLoadingCard()
        state.teamDayDenied -> AttendanceCard(modifier = Modifier.testTag("att_team_denied")) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(spacing.Space2),
            ) {
                FiveHrBlueRingMedallion(glyph = "lock", size = 72.dp)
                Text(
                    text = stringResource(R.string.v13_att_team_denied),
                    style = textStyles.body,
                    color = FiveHrPalette.TextQuiet,
                    textAlign = TextAlign.Center,
                )
                FiveProtoPillButton(
                    label = stringResource(R.string.v13_att_request_access_cta),
                    onClick = onRequestAccess,
                    variant = FiveProtoButtonVariant.BrandBlue,
                    modifier = Modifier.testTag("att_team_request_access_cta"),
                )
            }
        }
        state.teamDayError != null -> AttendanceErrorCard(message = state.teamDayError, onRetry = onRetry)
        else -> {
            val day = state.teamDay
            val people = day?.people.orEmpty()
            val numbers = day?.numbers
            val presentIn = (numbers?.present ?: people.count { it.state == "present" || it.state == "late" })
            val lateCount = numbers?.late ?: people.count { it.state == "late" }
            val missingCount = numbers?.missing ?: people.count { it.state == "missing" || it.state == "absent" }
            val leaveCount = numbers?.onLeave ?: people.count { it.state == "on_leave" || it.state == "leave" }
            val total = people.size.coerceAtLeast(presentIn + missingCount + leaveCount)

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("att_team_day_summary"),
                shape = RoundedCornerShape(18.dp),
                color = FiveHrPalette.Surface,
                shadowElevation = FiveHrTheme.elevation.Card,
                border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(spacing.CardPadding),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    FiveHrSegmentedRing(
                        segments = List(total.coerceAtMost(12).coerceAtLeast(1)) { idx ->
                            idx < ((presentIn.toFloat() / total.coerceAtLeast(1)) * total.coerceAtMost(12)).toInt()
                        },
                        size = 76.dp,
                        centerText = presentIn.toString(),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = stringResource(R.string.v13_att_in_of_total, presentIn, total),
                            style = textStyles.sectionTitle,
                            color = FiveHrPalette.Ink,
                        )
                        if (!day?.date.isNullOrBlank()) {
                            Text(
                                text = day?.date.orEmpty(),
                                style = textStyles.small,
                                color = FiveHrPalette.TextQuiet,
                            )
                        }
                    }
                }
            }

            // 4 count filter tiles (Everyone / Late / Not in / Away)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("att_team_day_filters"),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val filters = listOf(
                    Triple("all", R.string.v13_att_filter_all, people.size),
                    Triple("late", R.string.v13_att_filter_late, lateCount),
                    Triple("missing", R.string.v13_att_filter_missing, missingCount),
                    Triple("leave", R.string.v13_att_filter_leave, leaveCount),
                )
                filters.forEach { (key, labelRes, count) ->
                    val on = state.teamDayFilter == key
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelectFilter(key) }
                            .testTag("att_team_filter_$key"),
                        shape = RoundedCornerShape(14.dp),
                        color = if (on) FiveHrPalette.BrandTint else FiveHrPalette.Surface,
                        border = BorderStroke(1.dp, if (on) FiveHrPalette.Brand else FiveHrPalette.Line),
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = count.toString(),
                                style = textStyles.itemTitle,
                                color = if (on) FiveHrPalette.Brand else FiveHrPalette.Ink,
                            )
                            Text(
                                text = stringResource(labelRes),
                                style = textStyles.small,
                                color = FiveHrPalette.TextQuiet,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            TeamWhoIsInWall(
                rows = people,
                onOpenPerson = onOpenPersonMonth,
            )

            val filtered = people.filter { p ->
                when (state.teamDayFilter) {
                    "late" -> p.state.equals("late", ignoreCase = true)
                    "missing" -> p.state.equals("missing", ignoreCase = true) || p.state.equals("absent", ignoreCase = true)
                    "leave" -> p.state.contains("leave", ignoreCase = true)
                    else -> true
                }
            }
            if (filtered.isEmpty()) {
                AttendanceCard(modifier = Modifier.testTag("att_team_day_empty")) {
                    Text(
                        text = stringResource(R.string.v13_att_team_empty),
                        style = textStyles.body,
                        color = FiveHrPalette.TextQuiet,
                    )
                }
            } else {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("att_team_day_list"),
                shape = RoundedCornerShape(16.dp),
                color = FiveHrPalette.Surface,
                border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    filtered.forEachIndexed { idx, p ->
                        if (idx > 0) HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .clickable { onOpenPersonMonth(p.employeeId) }
                                .padding(horizontal = spacing.RowPaddingHorizontal, vertical = 10.dp)
                                .testTag("att_team_person_${p.employeeId}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            FiveHrAvatar(name = p.name, size = 38.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = p.name,
                                    style = textStyles.itemTitle,
                                    color = FiveHrPalette.Ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = p.state.replace('_', ' '),
                                    style = textStyles.small,
                                    color = FiveHrPalette.TextQuiet,
                                )
                            }
                            Text(
                                text = p.firstIn ?: "—",
                                style = textStyles.smallBold,
                                color = if (p.state.equals("late", ignoreCase = true)) {
                                    FiveHrPalette.AttentionInk
                                } else {
                                    FiveHrPalette.Ink
                                },
                            )
                        }
                    }
                }
            }
            }
        }
    }
}

@Composable
private fun AttendanceTeamPeopleSection(
    state: AttendanceUiState,
    onQueryChanged: (String) -> Unit,
    onOpenPersonMonth: (String) -> Unit,
    onRequestAccess: () -> Unit,
    onRetry: () -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    when {
        state.teamPeopleLoading -> AttendanceLoadingCard()
        state.teamPeopleDenied -> AttendanceCard(modifier = Modifier.testTag("att_people_denied")) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(spacing.Space2),
            ) {
                FiveHrBlueRingMedallion(glyph = "lock", size = 72.dp)
                Text(
                    text = stringResource(R.string.v13_att_team_denied),
                    style = textStyles.body,
                    color = FiveHrPalette.TextQuiet,
                    textAlign = TextAlign.Center,
                )
                FiveProtoPillButton(
                    label = stringResource(R.string.v13_att_request_access_cta),
                    onClick = onRequestAccess,
                    variant = FiveProtoButtonVariant.BrandBlue,
                    modifier = Modifier.testTag("att_people_request_access_cta"),
                )
            }
        }
        state.teamPeopleError != null -> AttendanceErrorCard(message = state.teamPeopleError, onRetry = onRetry)
        else -> {
            FiveProtoSearchBar(
                query = state.teamPeopleQuery,
                onQueryChange = onQueryChanged,
                placeholder = stringResource(R.string.ppl_search_placeholder),
                clearDescription = stringResource(R.string.ppl_close),
                inputTestTag = "att_people_search",
                modifier = Modifier.fillMaxWidth(),
            )
            val q = state.teamPeopleQuery.trim().lowercase(Locale.US)
            val filtered = state.teamPeople.filter { p ->
                q.isEmpty() || p.name.lowercase(Locale.US).contains(q) ||
                    p.position.orEmpty().lowercase(Locale.US).contains(q)
            }
            if (filtered.isEmpty()) {
                AttendanceCard(modifier = Modifier.testTag("att_team_people_empty")) {
                    Text(
                        text = stringResource(R.string.v13_att_people_empty),
                        style = textStyles.body,
                        color = FiveHrPalette.TextQuiet,
                    )
                }
            } else {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("att_team_people_list"),
                shape = RoundedCornerShape(16.dp),
                color = FiveHrPalette.Surface,
                border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    filtered.forEachIndexed { idx, p ->
                        if (idx > 0) HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .clickable { onOpenPersonMonth(p.employeeId) }
                                .padding(horizontal = spacing.RowPaddingHorizontal, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            FiveHrAvatar(name = p.name, size = 38.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = p.name,
                                    style = textStyles.itemTitle,
                                    color = FiveHrPalette.Ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                p.position?.takeIf { it.isNotBlank() }?.let { pos ->
                                    Text(
                                        text = pos,
                                        style = textStyles.small,
                                        color = FiveHrPalette.TextQuiet,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            }
        }
    }
}

@Composable
private fun AttendanceSetupSection(
    state: AttendanceUiState,
    isArabic: Boolean,
    onRequestAccess: () -> Unit,
    onRetry: () -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    when {
        state.setupLoading -> AttendanceLoadingCard()
        state.setupDenied -> AttendanceCard(modifier = Modifier.testTag("att_setup_denied")) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(spacing.Space2),
            ) {
                FiveHrBlueRingMedallion(glyph = "lock", size = 72.dp)
                Text(
                    text = stringResource(R.string.v13_att_team_denied),
                    style = textStyles.body,
                    color = FiveHrPalette.TextQuiet,
                    textAlign = TextAlign.Center,
                )
                FiveProtoPillButton(
                    label = stringResource(R.string.v13_att_request_access_cta),
                    onClick = onRequestAccess,
                    variant = FiveProtoButtonVariant.BrandBlue,
                    modifier = Modifier.testTag("att_setup_request_access_cta"),
                )
            }
        }
        state.setupError != null -> AttendanceErrorCard(message = state.setupError, onRetry = onRetry)
        else -> {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("att_setup_content"),
                verticalArrangement = Arrangement.spacedBy(spacing.CardGapPhone),
            ) {
                Text(
                    text = stringResource(R.string.v13_att_places_heading),
                    style = textStyles.sectionTitle,
                    color = FiveHrPalette.Ink,
                )
                if (state.setupPlaces.isEmpty()) {
                    AttendanceCard {
                        Text(
                            text = stringResource(R.string.v13_att_places_empty),
                            style = textStyles.body,
                            color = FiveHrPalette.TextQuiet,
                        )
                    }
                } else {
                    state.setupPlaces.forEach { place ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("att_place_${place.id}"),
                            shape = RoundedCornerShape(16.dp),
                            color = FiveHrPalette.Surface,
                            border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
                        ) {
                            Column(
                                modifier = Modifier.padding(spacing.CardPadding),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = place.name,
                                    style = textStyles.itemTitle,
                                    color = FiveHrPalette.Ink,
                                )
                                val radiusM = place.checkpoints.firstOrNull()?.radiusM?.toInt()
                                val sub = buildList {
                                    if (radiusM != null) add(stringResource(R.string.v13_att_place_radius, radiusM))
                                    add(stringResource(R.string.v13_att_place_photos, place.spot.photos))
                                }.joinToString(" · ")
                                Text(
                                    text = sub,
                                    style = textStyles.small,
                                    color = FiveHrPalette.TextQuiet,
                                )
                            }
                        }
                    }
                }

                Text(
                    text = stringResource(R.string.v13_att_shifts_heading),
                    style = textStyles.sectionTitle,
                    color = FiveHrPalette.Ink,
                )
                if (state.setupShifts.isEmpty()) {
                    AttendanceCard {
                        Text(
                            text = stringResource(R.string.v13_att_shifts_empty),
                            style = textStyles.body,
                            color = FiveHrPalette.TextQuiet,
                        )
                    }
                } else {
                    state.setupShifts.forEach { shift ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("att_shift_${shift.id}"),
                            shape = RoundedCornerShape(16.dp),
                            color = FiveHrPalette.Surface,
                            border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(spacing.CardPadding),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = shift.name,
                                        style = textStyles.itemTitle,
                                        color = FiveHrPalette.Ink,
                                    )
                                    val hours = listOfNotNull(shift.start, shift.end).joinToString(" – ")
                                    if (hours.isNotBlank()) {
                                        Text(
                                            text = hours,
                                            style = textStyles.small,
                                            color = FiveHrPalette.TextQuiet,
                                        )
                                    }
                                }
                                Text(
                                    text = stringResource(R.string.v13_att_shift_people, shift.assigned),
                                    style = textStyles.smallBold,
                                    color = FiveHrPalette.Brand,
                                )
                            }
                        }
                    }
                }

                state.workingDays?.let { wd ->
                    if (wd.week.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.v13_att_workweek_heading),
                            style = textStyles.sectionTitle,
                            color = FiveHrPalette.Ink,
                        )
                        AttendanceCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                listOf("sun", "mon", "tue", "wed", "thu", "fri", "sat").forEach { dayKey ->
                                    val isWorking = wd.week[dayKey] == "working"
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(if (isWorking) FiveHrPalette.Brand else FiveHrPalette.ProtoMutedSurface),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = localizedWorkweekDayLabel(dayKey, isArabic = isArabic),
                                            style = textStyles.smallBold,
                                            color = if (isWorking) FiveHrPalette.Surface else FiveHrPalette.TextQuiet,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PersonMonthDetailDialog(
    data: AttendancePersonMonthResponse?,
    isLoading: Boolean,
    onDismiss: () -> Unit,
) {
    FiveHrBottomSheet(
        title = data?.person?.name.orEmpty().ifBlank { stringResource(R.string.att_title) },
        onDismiss = onDismiss,
        modifier = Modifier.testTag("att_person_month_dialog"),
        footer = {
            FiveProtoPillButton(
                label = stringResource(R.string.ppl_close),
                onClick = onDismiss,
                variant = FiveProtoButtonVariant.MutedGrey,
                modifier = Modifier.fillMaxWidth(),
            )
        },
    ) {
        if (isLoading || data == null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = FiveHrPalette.Brand)
            }
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "${stringResource(R.string.v13_att_person_month_hours)}: ${data.summary.hours}",
                    style = FiveHrTheme.textStyles.itemTitle,
                    color = FiveHrPalette.Brand,
                )
                data.days.forEach { day ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = day.date,
                            style = FiveHrTheme.textStyles.smallBold,
                            color = FiveHrPalette.Ink,
                        )
                        Text(
                            text = listOfNotNull(day.firstIn, day.lastOut)
                                .joinToString(" – ")
                                .ifBlank { day.state },
                            style = FiveHrTheme.textStyles.small,
                            color = FiveHrPalette.TextQuiet,
                        )
                    }
                }
            }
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
    FiveHrBottomSheet(
        title = detail?.date ?: stringResource(R.string.att_day_detail_title),
        onDismiss = onDismiss,
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
            ) {
                FiveProtoPillButton(
                    label = stringResource(R.string.att_close),
                    onClick = onDismiss,
                    variant = FiveProtoButtonVariant.MutedGrey,
                    modifier = Modifier.weight(1f),
                )
                if (detail != null) {
                    FiveProtoPillButton(
                        label = stringResource(R.string.att_request_correction_cta),
                        onClick = { onRequestCorrection(detail.date) },
                        variant = FiveProtoButtonVariant.PrimaryBlack,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        },
    ) {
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
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CorrectionRequestDialog(
    state: AttendanceUiState,
    onDismiss: () -> Unit,
    onDateChanged: (String) -> Unit,
    onTypeChanged: (String) -> Unit,
    onTimeChanged: (String) -> Unit,
    onOutTimeChanged: (String) -> Unit,
    onReasonChanged: (String) -> Unit,
    onSubmit: () -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    var showDatePicker by remember { mutableStateOf(false) }
    var timePickerTarget by remember { mutableStateOf<String?>(null) }

    FiveHrBottomSheet(
        title = stringResource(R.string.att_correction_dialog_title),
        onDismiss = onDismiss,
        modifier = Modifier.testTag("att_correction_dialog"),
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
            ) {
                FiveProtoPillButton(
                    label = stringResource(R.string.att_cancel),
                    onClick = onDismiss,
                    variant = FiveProtoButtonVariant.MutedGrey,
                    modifier = Modifier.weight(1f),
                )
                FiveProtoPillButton(
                    label = stringResource(R.string.att_submit_correction_cta),
                    onClick = onSubmit,
                    enabled = !state.isBusy,
                    variant = FiveProtoButtonVariant.PrimaryBlack,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("att_correction_submit"),
                )
            }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.Space3)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FiveProtoField(
                    label = stringResource(R.string.att_correction_date_label),
                    value = state.correctionDate,
                    onValueChange = onDateChanged,
                    singleLine = true,
                    inputTestTag = "att_correction_date_input",
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = { showDatePicker = true },
                    modifier = Modifier.testTag("att_correction_pick_date"),
                ) {
                    Text(
                        text = stringResource(R.string.v13_att_pick_date),
                        style = textStyles.smallBold,
                        color = FiveHrPalette.Brand,
                    )
                }
            }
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FiveProtoField(
                    label = stringResource(R.string.att_correction_time_label),
                    value = state.correctionRequestedTime,
                    onValueChange = onTimeChanged,
                    placeholder = "09:00",
                    singleLine = true,
                    inputTestTag = "att_correction_time_input",
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = { timePickerTarget = "in" },
                    modifier = Modifier.testTag("att_correction_pick_time"),
                ) {
                    Text(
                        text = stringResource(R.string.v13_att_pick_time),
                        style = textStyles.smallBold,
                        color = FiveHrPalette.Brand,
                    )
                }
            }
            if (state.correctionType == AttendanceUiState.CORRECTION_BOTH) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FiveProtoField(
                        label = stringResource(R.string.v13_att_correction_time_out_label),
                        value = state.correctionRequestedOutTime,
                        onValueChange = onOutTimeChanged,
                        placeholder = "17:00",
                        singleLine = true,
                        inputTestTag = "att_correction_time_out_input",
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = { timePickerTarget = "out" },
                        modifier = Modifier.testTag("att_correction_pick_out_time"),
                    ) {
                        Text(
                            text = stringResource(R.string.v13_att_pick_time),
                            style = textStyles.smallBold,
                            color = FiveHrPalette.Brand,
                        )
                    }
                }
            }
            FiveProtoField(
                label = stringResource(R.string.att_correction_reason_label),
                value = state.correctionReason,
                onValueChange = onReasonChanged,
                singleLine = false,
                inputTestTag = "att_correction_reason_input",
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
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            val picked = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                            onDateChanged(picked.toString())
                        }
                        showDatePicker = false
                    },
                ) {
                    Text(stringResource(R.string.v13_home_shortcuts_done))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(stringResource(R.string.att_cancel))
                }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (timePickerTarget != null) {
        val timeState = rememberTimePickerState(
            initialHour = if (timePickerTarget == "out") 17 else 9,
            initialMinute = 0,
            is24Hour = true,
        )
        AlertDialog(
            onDismissRequest = { timePickerTarget = null },
            confirmButton = {
                TextButton(
                    onClick = {
                        val formatted = String.format(Locale.US, "%02d:%02d", timeState.hour, timeState.minute)
                        if (timePickerTarget == "out") onOutTimeChanged(formatted) else onTimeChanged(formatted)
                        timePickerTarget = null
                    },
                ) {
                    Text(stringResource(R.string.v13_home_shortcuts_done))
                }
            },
            dismissButton = {
                TextButton(onClick = { timePickerTarget = null }) {
                    Text(stringResource(R.string.att_cancel))
                }
            },
            text = { TimePicker(state = timeState) },
        )
    }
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
private fun LocationRationaleDialog(
    onContinue: () -> Unit,
    onDismiss: () -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = FiveHrPalette.Surface,
        modifier = Modifier.testTag("att_location_rationale_dialog"),
        title = {
            Text(
                text = stringResource(R.string.att_hw_location_rationale_title),
                style = textStyles.sectionTitle,
                color = FiveHrPalette.Ink,
            )
        },
        text = {
            Text(
                text = stringResource(R.string.att_hw_location_rationale_body),
                style = textStyles.body,
                color = FiveHrPalette.TextQuiet,
            )
        },
        confirmButton = {
            Button(
                onClick = onContinue,
                modifier = Modifier
                    .heightIn(min = spacing.MinTouchTarget)
                    .testTag("att_location_rationale_confirm"),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = FiveHrPalette.Brand,
                    contentColor = FiveHrPalette.Surface,
                ),
            ) {
                Text(
                    text = stringResource(R.string.att_hw_continue),
                    style = textStyles.buttonLabelDense,
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = spacing.MinTouchTarget)
                    .testTag("att_location_rationale_dismiss"),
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
private fun CameraRationaleDialog(
    step: CameraCheckinStep?,
    onContinue: () -> Unit,
    onDismiss: () -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = FiveHrPalette.Surface,
        modifier = Modifier.testTag("att_camera_rationale_dialog"),
        title = {
            Text(
                text = stringResource(R.string.att_hw_camera_rationale_title),
                style = textStyles.sectionTitle,
                color = FiveHrPalette.Ink,
            )
        },
        text = {
            Text(
                text = when (step) {
                    CameraCheckinStep.QrScan -> stringResource(R.string.att_hw_camera_rationale_qr_body)
                    CameraCheckinStep.FaceLiveness, null -> stringResource(R.string.att_hw_camera_rationale_face_body)
                },
                style = textStyles.body,
                color = FiveHrPalette.TextQuiet,
            )
        },
        confirmButton = {
            Button(
                onClick = onContinue,
                modifier = Modifier
                    .heightIn(min = spacing.MinTouchTarget)
                    .testTag("att_camera_rationale_confirm"),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = FiveHrPalette.Brand,
                    contentColor = FiveHrPalette.Surface,
                ),
            ) {
                Text(
                    text = stringResource(R.string.att_hw_continue),
                    style = textStyles.buttonLabelDense,
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = spacing.MinTouchTarget)
                    .testTag("att_camera_rationale_dismiss"),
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
