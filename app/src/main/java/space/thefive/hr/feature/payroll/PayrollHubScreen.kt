package space.thefive.hr.feature.payroll

import android.text.BidiFormatter
import android.text.TextDirectionHeuristics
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import space.thefive.hr.R
import space.thefive.hr.core.network.PayrollBlocker
import space.thefive.hr.core.network.PayrollRunDetailResponse
import space.thefive.hr.core.network.PayrollRunEmployeeItem
import space.thefive.hr.core.network.PayrollRunSummary
import space.thefive.hr.core.network.PayrollSettingsData
import space.thefive.hr.core.network.formatMinorUnits
import space.thefive.hr.core.network.sanitizePayslipNotes
import space.thefive.hr.core.ui.RequestAccessDialog
import space.thefive.hr.ui.components.ButtonFeedbackStatus
import space.thefive.hr.ui.components.FiveGlyph
import space.thefive.hr.ui.components.FiveHrAvatar
import space.thefive.hr.ui.components.FiveHrModalContent
import space.thefive.hr.ui.components.FiveHrSafeConfirmButton
import space.thefive.hr.ui.components.FiveHrSkeleton
import space.thefive.hr.ui.components.FiveHrStatusMark
import space.thefive.hr.ui.components.FivePrimaryButton
import space.thefive.hr.ui.components.FiveHrIconBackButton
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrPalette
import space.thefive.hr.ui.theme.FiveHrTheme
import java.util.Locale

/**
 * Slice 5B HR Payroll Hub screen:
 * period picker, period totals tiles (with `—` for null server values), partial notice banner,
 * readiness/blockers grouped card with Reopen to draft CTA, employee list & breakdown modal
 * (add adjustment + inline remove confirm for draft runs), two-step irreversible critical confirm
 * dialog for Approve / Mark Paid / Reopen, workspace Payroll Settings modal, and 403 Request Access.
 *
 * Uses Settings V85 light-only tokens, tabular Latin digits (`0-9`) with LTR bidi isolation on
 * monetary amounts, EN (LTR) + AR (RTL) parity, and zero Dina artwork on errors or money confirmations.
 */
@Composable
fun PayrollHubScreen(
    state: PayrollHubUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onOpenPeriodPicker: () -> Unit,
    onDismissPeriodPicker: () -> Unit,
    onSelectRun: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onDismissSettings: () -> Unit,
    onToggleAutoEmailPayslips: (Boolean) -> Unit,
    onToggleRequireAttendanceSync: (Boolean) -> Unit,
    onUpdatePaydayOfMonth: (Int) -> Unit,
    onRequestCriticalAction: (PayrollCriticalAction) -> Unit,
    onDismissCriticalAction: () -> Unit,
    onConfirmCriticalAction: (savedMessage: String) -> Unit,
    onSelectEmployee: (PayrollRunEmployeeItem) -> Unit,
    onDismissEmployee: () -> Unit,
    onOpenAdjustmentDialog: () -> Unit,
    onDismissAdjustmentDialog: () -> Unit,
    onAdjustmentKindChanged: (String) -> Unit,
    onAdjustmentLabelChanged: (String) -> Unit,
    onAdjustmentAmountChanged: (String) -> Unit,
    onSubmitAdjustment: (savedMessage: String) -> Unit,
    onRemoveSelectedEmployee: (savedMessage: String) -> Unit,
    onOpenRequestAccessDialog: () -> Unit,
    onDismissRequestAccessDialog: () -> Unit,
    onSubmitAccessRequest: (String) -> Unit,
    onCalculateRun: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles

    val toastApproved = stringResource(R.string.phr_toast_approved)
    val toastPaid = stringResource(R.string.phr_toast_paid)
    val toastReopened = stringResource(R.string.phr_toast_reopened)
    val toastAdjustmentSaved = stringResource(R.string.phr_toast_adjustment_saved)
    val toastEmployeeRemoved = stringResource(R.string.phr_toast_employee_removed)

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
            // Top bar: Back, Title, Period selector pill, Settings button
            PayrollHubTopBar(
                periodLabel = state.runDetail?.run?.period
                    ?.takeIf { it.isNotBlank() }
                    ?: state.runs.firstOrNull { it.id == state.selectedRunId }?.period
                    ?.takeIf { it.isNotBlank() },
                hasRuns = state.runs.isNotEmpty(),
                onBack = onBack,
                onOpenPeriodPicker = onOpenPeriodPicker,
                onOpenSettings = onOpenSettings,
            )

            when {
                state.isLoading -> PayrollHubLoadingCard()
                state.isDenied -> PayrollHubDeniedCard(
                    onRequestAccess = onOpenRequestAccessDialog,
                )
                state.errorMessage != null && state.runDetail == null -> PayrollHubErrorCard(
                    message = resolvePayrollHubErrorText(state.errorMessage),
                    onRetry = onRetry,
                )
                state.runDetail == null -> PayrollHubEmptyCard(onRetry = onRetry)
                else -> PayrollHubLoadedContent(
                    state = state,
                    detail = state.runDetail,
                    onRequestCriticalAction = onRequestCriticalAction,
                    onSelectEmployee = onSelectEmployee,
                    onCalculateRun = onCalculateRun,
                )
            }

            Spacer(modifier = Modifier.height(spacing.Space4))
        }
    }

    if (state.showPeriodPicker) {
        PeriodPickerDialog(
            runs = state.runs,
            selectedRunId = state.selectedRunId,
            onSelectRun = onSelectRun,
            onDismiss = onDismissPeriodPicker,
        )
    }

    val criticalAction = state.pendingCriticalAction
    val currentDetail = state.runDetail
    if (criticalAction != null && currentDetail != null) {
        val savedMessage = when (criticalAction) {
            PayrollCriticalAction.Approve -> toastApproved
            PayrollCriticalAction.MarkPaid -> toastPaid
            PayrollCriticalAction.Reopen -> toastReopened
        }
        CriticalConfirmDialog(
            action = criticalAction,
            detail = currentDetail,
            isBusy = state.isBusy,
            onDismiss = onDismissCriticalAction,
            onConfirm = { onConfirmCriticalAction(savedMessage) },
        )
    }

    val selectedEmployee = state.selectedEmployee
    if (selectedEmployee != null && currentDetail != null) {
        EmployeeBreakdownDialog(
            employee = selectedEmployee,
            canEditDraftItems = state.canEditDraftItems,
            isBusy = state.isBusy,
            onDismiss = onDismissEmployee,
            onOpenAdjustment = onOpenAdjustmentDialog,
            onConfirmRemove = { onRemoveSelectedEmployee(toastEmployeeRemoved) },
        )
    }

    if (state.showAdjustmentDialog && selectedEmployee != null && currentDetail != null) {
        AddAdjustmentDialog(
            currency = selectedEmployee.currency.ifBlank { currentDetail.run.currency },
            kind = state.adjustmentKind,
            label = state.adjustmentLabel,
            amountInput = state.adjustmentAmountInput,
            validationError = state.adjustmentValidationError?.let { resolvePayrollHubErrorText(it) },
            isBusy = state.isBusy,
            onKindChanged = onAdjustmentKindChanged,
            onLabelChanged = onAdjustmentLabelChanged,
            onAmountChanged = onAdjustmentAmountChanged,
            onDismiss = onDismissAdjustmentDialog,
            onSubmit = { onSubmitAdjustment(toastAdjustmentSaved) },
        )
    }

    if (state.showSettingsSheet) {
        PayrollSettingsDialog(
            settings = state.settings,
            isLoading = state.isLoadingSettings,
            isSaving = state.isSavingSettings,
            errorText = state.settingsError?.let { resolvePayrollHubErrorText(it) },
            onRetry = onOpenSettings,
            onDismiss = onDismissSettings,
            onToggleAutoEmailPayslips = onToggleAutoEmailPayslips,
            onToggleRequireAttendanceSync = onToggleRequireAttendanceSync,
            onUpdatePaydayOfMonth = onUpdatePaydayOfMonth,
        )
    }

    if (state.showRequestAccessDialog) {
        RequestAccessDialog(
            sectionTitle = stringResource(R.string.phr_title),
            grantorCount = state.grantorCount,
            onDismiss = onDismissRequestAccessDialog,
            onSubmit = onSubmitAccessRequest,
            isPending = state.accessRequestPending,
            isSubmitting = state.isSubmittingAccessRequest,
        )
    }
}

@Composable
private fun PayrollHubTopBar(
    periodLabel: String?,
    hasRuns: Boolean,
    onBack: () -> Unit,
    onOpenPeriodPicker: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    val settingsCd = stringResource(R.string.phr_settings_cd)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = spacing.MinTouchTarget),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.Space1),
        ) {
            FiveHrIconBackButton(
                onClick = onBack,
                description = stringResource(R.string.phr_back),
                modifier = Modifier.testTag("phr_back"),
            )
            Text(
                text = stringResource(R.string.phr_title),
                style = textStyles.sectionTitle,
                color = FiveHrPalette.Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("phr_title"),
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.Space1),
        ) {
            if (!periodLabel.isNullOrBlank()) {
                Surface(
                    modifier = Modifier
                        .heightIn(min = spacing.MinTouchTarget)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = hasRuns, role = Role.Button, onClick = onOpenPeriodPicker)
                        .testTag("phr_period_pill"),
                    shape = RoundedCornerShape(12.dp),
                    color = FiveHrPalette.Surface,
                    border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.LineStrong),
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = spacing.Space3, vertical = spacing.Space2),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = periodLabel,
                            style = textStyles.buttonLabelDense.copy(textDirection = TextDirection.Ltr),
                            color = FiveHrPalette.BrandInk,
                            maxLines = 1,
                        )
                    }
                }
            }
            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier
                    .size(spacing.MinTouchTarget)
                    .semantics { contentDescription = settingsCd }
                    .testTag("phr_settings_button"),
            ) {
                FiveGlyph(
                    name = "settings",
                    modifier = Modifier.size(22.dp),
                    tint = FiveHrPalette.Ink,
                )
            }
        }
    }
}

@Composable
private fun PayrollHubLoadedContent(
    state: PayrollHubUiState,
    detail: PayrollRunDetailResponse,
    onRequestCriticalAction: (PayrollCriticalAction) -> Unit,
    onSelectEmployee: (PayrollRunEmployeeItem) -> Unit,
    onCalculateRun: () -> Unit = {},
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    val run = detail.run

    // Prototype v13 5-Step Payroll Progress Bar (People -> Earnings -> Review -> Approve -> Pay)
    PayrollFiveStepStepper(
        status = run.status,
        hasEmployees = detail.employees.isNotEmpty(),
        hasBlockers = state.hasBlockingBlockers,
    )

    // Run period & status pill row
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = run.period.ifBlank { run.id },
            style = textStyles.itemTitle.copy(textDirection = TextDirection.Ltr),
            color = FiveHrPalette.Ink,
            modifier = Modifier.testTag("phr_run_period"),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (state.canEditDraftItems) {
                OutlinedButton(
                    onClick = onCalculateRun,
                    enabled = !state.isBusy && !state.isCalculating,
                    modifier = Modifier
                        .heightIn(min = 36.dp)
                        .testTag("phr_calculate_cta"),
                    shape = RoundedCornerShape(999.dp),
                ) {
                    Text(
                        text = stringResource(
                            if (state.isCalculating) R.string.v13_phr_calculating else R.string.v13_phr_calculate_cta,
                        ),
                        style = textStyles.smallBold,
                        color = FiveHrPalette.Brand,
                    )
                }
            }
            PayrollRunStatusPill(
                status = run.status,
                modifier = Modifier.testTag("phr_run_status"),
            )
        }
    }

    // Inline error banner (e.g., 409 conflict after refresh)
    if (!state.errorMessage.isNullOrBlank()) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .semantics { liveRegion = LiveRegionMode.Polite }
                .testTag("phr_inline_error"),
            shape = RoundedCornerShape(12.dp),
            color = FiveHrPalette.FailedTint,
            border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Failed),
        ) {
            Text(
                text = resolvePayrollHubErrorText(state.errorMessage),
                style = textStyles.smallBold,
                color = FiveHrPalette.DangerInk,
                modifier = Modifier.padding(spacing.Space3),
            )
        }
    }

    // Partial amber notice banner
    val partialNotice = detail.partialNotice?.trim()?.takeIf { it.isNotEmpty() }
    if (partialNotice != null) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .semantics { liveRegion = LiveRegionMode.Polite }
                .testTag("phr_partial_banner"),
            shape = RoundedCornerShape(12.dp),
            color = FiveHrPalette.AttentionTint,
            border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Attention),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(spacing.Space3),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
            ) {
                FiveGlyph(
                    name = "alert",
                    modifier = Modifier.size(18.dp),
                    tint = FiveHrPalette.AttentionInk,
                )
                Text(
                    text = partialNotice,
                    style = textStyles.smallBold,
                    color = FiveHrPalette.AttentionInk,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }

    // Period Totals Card (strictly `—` when server returns null)
    PeriodTotalsCard(run = run)

    // Readiness & Blockers Grouped Card
    ReadinessCard(
        blockers = detail.blockers,
        canReopen = state.canReopen,
        hasDraftOnlyBlockers = state.hasDraftOnlyBlockers,
        isBusy = state.isBusy,
        onReopen = { onRequestCriticalAction(PayrollCriticalAction.Reopen) },
    )

    // Employees in Run Grouped Card
    EmployeesInRunCard(
        employees = detail.employees,
        fallbackCurrency = run.currency,
        onSelectEmployee = onSelectEmployee,
    )

    // Primary Run Action (>= 52dp)
    val normalizedStatus = run.status.trim().lowercase(Locale.US)
    when (normalizedStatus) {
        PayrollHubUiState.STATUS_DRAFT,
        PayrollHubUiState.STATUS_REVIEWED,
        -> {
            val disabledReason = if (state.hasBlockingBlockers) {
                stringResource(R.string.phr_approve_blocked_reason)
            } else {
                null
            }
            FivePrimaryButton(
                label = stringResource(R.string.phr_approve_cta),
                onClick = { onRequestCriticalAction(PayrollCriticalAction.Approve) },
                enabled = state.canApprove && !state.isBusy,
                disabledReason = disabledReason,
                status = if (state.isBusy) ButtonFeedbackStatus.Busy else ButtonFeedbackStatus.Idle,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("phr_primary_action_cta"),
            )
        }
        PayrollHubUiState.STATUS_APPROVED -> {
            val disabledReason = if (state.hasBlockingBlockers) {
                stringResource(R.string.phr_pay_blocked_reason)
            } else {
                null
            }
            FivePrimaryButton(
                label = stringResource(R.string.phr_mark_paid_cta),
                onClick = { onRequestCriticalAction(PayrollCriticalAction.MarkPaid) },
                enabled = state.canMarkPaid && !state.isBusy,
                disabledReason = disabledReason,
                status = if (state.isBusy) ButtonFeedbackStatus.Busy else ButtonFeedbackStatus.Idle,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("phr_primary_action_cta"),
            )
        }
        PayrollHubUiState.STATUS_PAID -> {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("phr_paid_badge"),
                shape = RoundedCornerShape(14.dp),
                color = FiveHrPalette.DoneTint,
                border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Done),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(spacing.Space4),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
                ) {
                    FiveHrStatusMark(done = true)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = stringResource(R.string.phr_paid_summary),
                            style = textStyles.itemTitle,
                            color = FiveHrPalette.OkInk,
                        )
                        val paidAt = run.paidAt?.trim()?.takeIf { it.isNotEmpty() }
                        if (paidAt != null) {
                            Text(
                                text = stringResource(R.string.phr_paid_on, paidAt),
                                style = textStyles.small,
                                color = FiveHrPalette.OkInk,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PeriodTotalsCard(run: PayrollRunSummary) {
    val spacing = FiveHrTheme.spacing
    val netPayText = run.netMinor?.let { formatMinorUnits(it, run.currency) } ?: "—"
    val headcountText = run.headcount?.toString() ?: "—"
    val adjustmentsText = run.adjustmentsCount?.toString() ?: "—"
    val paydayText = run.payday?.trim()?.takeIf { it.isNotEmpty() } ?: "—"

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("phr_totals_card"),
        shape = RoundedCornerShape(16.dp),
        color = FiveHrPalette.Surface,
        shadowElevation = FiveHrTheme.elevation.Card,
        border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(spacing.CardPadding),
            verticalArrangement = Arrangement.spacedBy(spacing.Space3),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.Space3),
            ) {
                TotalsMetricTile(
                    label = stringResource(R.string.phr_tile_net_pay),
                    value = netPayText,
                    isLtrValue = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("phr_tile_net_pay"),
                )
                TotalsMetricTile(
                    label = stringResource(R.string.phr_tile_headcount),
                    value = headcountText,
                    isLtrValue = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("phr_tile_headcount"),
                )
            }
            HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.Space3),
            ) {
                TotalsMetricTile(
                    label = stringResource(R.string.phr_tile_adjustments),
                    value = adjustmentsText,
                    isLtrValue = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("phr_tile_adjustments"),
                )
                TotalsMetricTile(
                    label = stringResource(R.string.phr_tile_payday),
                    value = paydayText,
                    isLtrValue = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("phr_tile_payday"),
                )
            }
        }
    }
}

@Composable
private fun TotalsMetricTile(
    label: String,
    value: String,
    isLtrValue: Boolean,
    modifier: Modifier = Modifier,
) {
    val textStyles = FiveHrTheme.textStyles
    Column(
        modifier = modifier.semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(FiveHrTheme.spacing.Space1),
    ) {
        Text(
            text = label,
            style = textStyles.small,
            color = FiveHrPalette.TextQuiet,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = value,
            style = textStyles.itemTitle.copy(
                fontSize = 16.sp,
                lineHeight = 22.sp,
                textDirection = if (isLtrValue) TextDirection.Ltr else TextDirection.Unspecified,
            ),
            color = FiveHrPalette.Ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ReadinessCard(
    blockers: List<PayrollBlocker>,
    canReopen: Boolean,
    hasDraftOnlyBlockers: Boolean,
    isBusy: Boolean,
    onReopen: () -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(FiveHrPalette.Group)
            .padding(spacing.GroupPadding)
            .testTag("phr_readiness_card"),
        verticalArrangement = Arrangement.spacedBy(spacing.Space2),
    ) {
        Text(
            text = stringResource(R.string.phr_readiness_heading),
            style = textStyles.smallBold,
            color = FiveHrPalette.Ink,
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = FiveHrPalette.Surface,
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (blockers.isEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = spacing.RowMinHeight)
                            .padding(horizontal = spacing.RowPaddingHorizontal, vertical = spacing.RowPaddingVertical)
                            .testTag("phr_readiness_clear"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.Space3),
                    ) {
                        FiveHrStatusMark(done = true)
                        Text(
                            text = stringResource(R.string.phr_readiness_all_clear),
                            style = textStyles.itemTitle,
                            color = FiveHrPalette.Ink,
                        )
                    }
                } else {
                    blockers.forEachIndexed { index, blocker ->
                        if (index > 0) {
                            HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                        }
                        BlockerRow(blocker = blocker)
                    }
                }
            }
        }

        if (canReopen) {
            OutlinedButton(
                onClick = onReopen,
                enabled = !isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = spacing.MinTouchTarget)
                    .testTag("phr_reopen_cta"),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(
                    width = 1.dp,
                    color = if (hasDraftOnlyBlockers) FiveHrPalette.Attention else FiveHrPalette.LineStrong,
                ),
            ) {
                Text(
                    text = stringResource(R.string.phr_reopen_cta),
                    style = textStyles.buttonLabelDense,
                    color = if (hasDraftOnlyBlockers) FiveHrPalette.AttentionInk else FiveHrPalette.Brand,
                )
            }
        }
    }
}

@Composable
private fun BlockerRow(blocker: PayrollBlocker) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = spacing.RowMinHeight)
            .padding(horizontal = spacing.RowPaddingHorizontal, vertical = spacing.RowPaddingVertical)
            .testTag("phr_blocker_${blocker.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.Space3),
    ) {
        FiveHrStatusMark(done = !blocker.blocking)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = blocker.title.ifBlank { blocker.id },
                style = textStyles.itemTitle,
                color = FiveHrPalette.Ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!blocker.description.isNullOrBlank()) {
                Text(
                    text = blocker.description,
                    style = textStyles.small,
                    color = FiveHrPalette.TextQuiet,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (blocker.affectedCount > 0) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (blocker.blocking) FiveHrPalette.AttentionTint else FiveHrPalette.BrandTint)
                    .padding(horizontal = spacing.Space2, vertical = 2.dp),
            ) {
                Text(
                    text = stringResource(R.string.phr_affected_count, blocker.affectedCount),
                    style = textStyles.smallBold,
                    color = if (blocker.blocking) FiveHrPalette.AttentionInk else FiveHrPalette.BrandInk,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun EmployeesInRunCard(
    employees: List<PayrollRunEmployeeItem>,
    fallbackCurrency: String,
    onSelectEmployee: (PayrollRunEmployeeItem) -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(FiveHrPalette.Group)
            .padding(spacing.GroupPadding)
            .testTag("phr_employees_card"),
        verticalArrangement = Arrangement.spacedBy(spacing.Space2),
    ) {
        Text(
            text = stringResource(R.string.phr_employees_heading),
            style = textStyles.smallBold,
            color = FiveHrPalette.Ink,
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = FiveHrPalette.Surface,
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (employees.isEmpty()) {
                    Text(
                        text = stringResource(R.string.phr_employees_empty),
                        style = textStyles.body,
                        color = FiveHrPalette.TextQuiet,
                        modifier = Modifier
                            .padding(spacing.Space4)
                            .testTag("phr_employees_empty"),
                    )
                } else {
                    employees.forEachIndexed { index, emp ->
                        if (index > 0) {
                            HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                        }
                        EmployeeRunRow(
                            employee = emp,
                            fallbackCurrency = fallbackCurrency,
                            onClick = { onSelectEmployee(emp) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmployeeRunRow(
    employee: PayrollRunEmployeeItem,
    fallbackCurrency: String,
    onClick: () -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    val currency = employee.currency.ifBlank { fallbackCurrency }
    val netText = employee.netMinor?.let { formatMinorUnits(it, currency) } ?: "—"
    val statusNormalized = employee.status.trim().lowercase(Locale.US)
    val dotColor = when (statusNormalized) {
        "ready", "paid", "approved" -> FiveHrPalette.Done
        "attention", "pending" -> FiveHrPalette.Attention
        else -> FiveHrPalette.Failed
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = spacing.RowMinHeight)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = spacing.Space3, vertical = spacing.RowPaddingVertical)
            .testTag("phr_employee_${employee.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
    ) {
        FiveHrAvatar(name = employee.name.ifBlank { employee.id }, size = 34.dp)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = employee.name.ifBlank { employee.id },
                style = textStyles.itemTitle,
                color = FiveHrPalette.Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!employee.role.isNullOrBlank()) {
                Text(
                    text = employee.role,
                    style = textStyles.small,
                    color = FiveHrPalette.TextQuiet,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = netText,
                style = textStyles.smallBold.copy(
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    textDirection = TextDirection.Ltr,
                ),
                color = FiveHrPalette.BrandInk,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.testTag("phr_employee_net_${employee.id}"),
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(dotColor),
                )
                Text(
                    text = employeeStatusLabel(employee.status),
                    style = textStyles.small,
                    color = FiveHrPalette.TextQuiet,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun PayrollRunStatusPill(
    status: String,
    modifier: Modifier = Modifier,
) {
    val normalized = status.trim().lowercase(Locale.US)
    val (bg, fg, labelRes) = when (normalized) {
        PayrollHubUiState.STATUS_PAID -> Triple(FiveHrPalette.DoneTint, FiveHrPalette.OkInk, R.string.phr_status_paid)
        PayrollHubUiState.STATUS_APPROVED -> Triple(FiveHrPalette.BrandTint, FiveHrPalette.BrandInk, R.string.phr_status_approved)
        PayrollHubUiState.STATUS_REVIEWED -> Triple(FiveHrPalette.AttentionTint, FiveHrPalette.AttentionInk, R.string.phr_status_reviewed)
        else -> Triple(FiveHrPalette.OffFill, FiveHrPalette.OffText, R.string.phr_status_draft)
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .padding(horizontal = FiveHrTheme.spacing.Space2, vertical = 4.dp),
    ) {
        Text(
            text = stringResource(labelRes),
            style = FiveHrTheme.textStyles.smallBold,
            color = fg,
            maxLines = 1,
        )
    }
}

@Composable
private fun PeriodPickerDialog(
    runs: List<PayrollRunSummary>,
    selectedRunId: String?,
    onSelectRun: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = FiveHrPalette.Surface,
        modifier = Modifier.testTag("phr_period_picker_dialog"),
        title = {
            FiveHrModalContent {
                Text(
                    text = stringResource(R.string.phr_period_picker_title),
                    style = textStyles.sectionTitle,
                    color = FiveHrPalette.Ink,
                )
            }
        },
        text = {
            FiveHrModalContent {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    runs.forEachIndexed { index, run ->
                        if (index > 0) {
                            HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                        }
                        val isSelected = run.id == selectedRunId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = spacing.RowMinHeight)
                                .clickable(role = Role.Button, onClick = { onSelectRun(run.id) })
                                .padding(horizontal = spacing.Space2, vertical = spacing.Space2)
                                .testTag("phr_period_option_${run.id}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = run.period.ifBlank { run.id },
                                    style = textStyles.itemTitle.copy(textDirection = TextDirection.Ltr),
                                    color = FiveHrPalette.Ink,
                                )
                                run.netMinor?.let { net ->
                                    Text(
                                        text = formatMinorUnits(net, run.currency),
                                        style = textStyles.small.copy(textDirection = TextDirection.Ltr),
                                        color = FiveHrPalette.TextQuiet,
                                    )
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
                            ) {
                                PayrollRunStatusPill(status = run.status)
                                if (isSelected) {
                                    FiveGlyph(
                                        name = "check",
                                        modifier = Modifier.size(18.dp),
                                        tint = FiveHrPalette.Brand,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            FiveHrModalContent {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .heightIn(min = spacing.MinTouchTarget)
                        .testTag("phr_period_picker_close"),
                ) {
                    Text(
                        text = stringResource(R.string.phr_close),
                        style = textStyles.buttonLabelDense,
                        color = FiveHrPalette.Brand,
                    )
                }
            }
        },
    )
}

@Composable
private fun CriticalConfirmDialog(
    action: PayrollCriticalAction,
    detail: PayrollRunDetailResponse,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    val run = detail.run
    val headcountText = run.headcount?.toString()
        ?: detail.employees.takeIf { it.isNotEmpty() }?.size?.toString()
        ?: "—"
    val rawNetPayText = run.netMinor?.let { formatMinorUnits(it, run.currency) } ?: "—"
    val bidiNetPayText = BidiFormatter.getInstance(Locale.US)
        .unicodeWrap(rawNetPayText, TextDirectionHeuristics.LTR)

    val (titleRes, bodyRes, confirmRes) = when (action) {
        PayrollCriticalAction.Approve -> Triple(
            R.string.phr_critical_approve_title,
            R.string.phr_critical_approve_body,
            R.string.phr_critical_approve_confirm,
        )
        PayrollCriticalAction.MarkPaid -> Triple(
            R.string.phr_critical_pay_title,
            R.string.phr_critical_pay_body,
            R.string.phr_critical_pay_confirm,
        )
        PayrollCriticalAction.Reopen -> Triple(
            R.string.phr_critical_reopen_title,
            R.string.phr_critical_reopen_body,
            R.string.phr_critical_reopen_confirm,
        )
    }

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        containerColor = FiveHrPalette.Surface,
        modifier = Modifier.testTag("phr_critical_confirm_dialog"),
        title = {
            FiveHrModalContent {
                Text(
                    text = stringResource(titleRes),
                    style = textStyles.sectionTitle,
                    color = FiveHrPalette.Ink,
                )
            }
        },
        text = {
            FiveHrModalContent {
                Text(
                    text = stringResource(bodyRes, headcountText, bidiNetPayText),
                    style = textStyles.body,
                    color = FiveHrPalette.Text,
                    modifier = Modifier
                        .semantics { liveRegion = LiveRegionMode.Assertive }
                        .testTag("phr_critical_body"),
                )
            }
        },
        confirmButton = {
            FiveHrModalContent {
                Button(
                    onClick = onConfirm,
                    enabled = !isBusy,
                    modifier = Modifier
                        .heightIn(min = spacing.MinTouchTarget)
                        .testTag("phr_critical_confirm"),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (action == PayrollCriticalAction.Reopen) FiveHrPalette.Brand else FiveHrPalette.Failed,
                        contentColor = FiveHrPalette.Surface,
                    ),
                ) {
                    Text(
                        text = stringResource(confirmRes),
                        style = textStyles.buttonLabelDense,
                    )
                }
            }
        },
        dismissButton = {
            FiveHrModalContent {
                Box(modifier = Modifier.testTag("phr_critical_cancel")) {
                    FiveHrSafeConfirmButton(
                        label = stringResource(R.string.phr_cancel),
                        onClick = { if (!isBusy) onDismiss() },
                    )
                }
            }
        },
    )
}

@Composable
private fun EmployeeBreakdownDialog(
    employee: PayrollRunEmployeeItem,
    canEditDraftItems: Boolean,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onOpenAdjustment: () -> Unit,
    onConfirmRemove: () -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    val currency = employee.currency.ifBlank { "SAR" }
    val cleanNotes = sanitizePayslipNotes(employee.notes)
    var showRemoveInlineConfirm by remember(employee.id) { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        containerColor = FiveHrPalette.Surface,
        modifier = Modifier.testTag("phr_employee_dialog"),
        title = {
            FiveHrModalContent {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = employee.name.ifBlank { employee.id },
                        style = textStyles.sectionTitle,
                        color = FiveHrPalette.Ink,
                    )
                    if (!employee.role.isNullOrBlank()) {
                        Text(
                            text = employee.role,
                            style = textStyles.small,
                            color = FiveHrPalette.TextQuiet,
                        )
                    }
                }
            }
        },
        text = {
            FiveHrModalContent {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(spacing.Space3),
                ) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = FiveHrPalette.Page,
                        border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(spacing.Space3),
                            verticalArrangement = Arrangement.spacedBy(spacing.Space2),
                        ) {
                            BreakdownLineRow(
                                label = stringResource(R.string.phr_emp_base),
                                value = employee.baseMinor?.let { formatMinorUnits(it, currency) } ?: "—",
                                emphasized = false,
                                isDeduction = false,
                            )
                            BreakdownLineRow(
                                label = stringResource(R.string.phr_emp_bonuses),
                                value = employee.bonusesMinor?.let { formatMinorUnits(it, currency) } ?: "—",
                                emphasized = false,
                                isDeduction = false,
                            )
                            BreakdownLineRow(
                                label = stringResource(R.string.phr_emp_deductions),
                                value = employee.deductionsMinor?.let { minor ->
                                    val signed = if (minor > 0L) -minor else minor
                                    formatMinorUnits(signed, currency)
                                } ?: "—",
                                emphasized = false,
                                isDeduction = (employee.deductionsMinor ?: 0L) > 0L,
                            )
                            BreakdownLineRow(
                                label = stringResource(R.string.phr_emp_loans),
                                value = employee.loansMinor?.let { minor ->
                                    val signed = if (minor > 0L) -minor else minor
                                    formatMinorUnits(signed, currency)
                                } ?: "—",
                                emphasized = false,
                                isDeduction = (employee.loansMinor ?: 0L) > 0L,
                            )
                            HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                            BreakdownLineRow(
                                label = stringResource(R.string.phr_emp_net),
                                value = employee.netMinor?.let { formatMinorUnits(it, currency) } ?: "—",
                                emphasized = true,
                                isDeduction = false,
                            )
                        }
                    }

                    if (employee.deliveryStatus.isNotBlank()) {
                        Text(
                            text = stringResource(R.string.phr_emp_delivery, employee.deliveryStatus),
                            style = textStyles.small,
                            color = FiveHrPalette.TextQuiet,
                        )
                    }

                    if (cleanNotes != null) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = stringResource(R.string.phr_emp_notes),
                                style = textStyles.smallBold,
                                color = FiveHrPalette.Ink,
                            )
                            Text(
                                text = cleanNotes,
                                style = textStyles.small,
                                color = FiveHrPalette.TextQuiet,
                            )
                        }
                    }

                    if (canEditDraftItems) {
                        Button(
                            onClick = onOpenAdjustment,
                            enabled = !isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = spacing.MinTouchTarget)
                                .testTag("phr_add_adjustment_cta"),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = FiveHrPalette.Brand,
                                contentColor = FiveHrPalette.Surface,
                            ),
                        ) {
                            Text(
                                text = stringResource(R.string.phr_add_adjustment_cta),
                                style = textStyles.buttonLabelDense,
                            )
                        }

                        if (!showRemoveInlineConfirm) {
                            OutlinedButton(
                                onClick = { showRemoveInlineConfirm = true },
                                enabled = !isBusy,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = spacing.MinTouchTarget)
                                    .testTag("phr_remove_employee_cta"),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, FiveHrPalette.Failed),
                            ) {
                                Text(
                                    text = stringResource(R.string.phr_remove_employee_cta),
                                    style = textStyles.buttonLabelDense,
                                    color = FiveHrPalette.Failed,
                                )
                            }
                        } else {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("phr_remove_inline_confirm"),
                                shape = RoundedCornerShape(12.dp),
                                color = FiveHrPalette.FailedTint,
                                border = BorderStroke(1.dp, FiveHrPalette.Failed),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(spacing.Space3),
                                    verticalArrangement = Arrangement.spacedBy(spacing.Space2),
                                ) {
                                    Text(
                                        text = stringResource(
                                            R.string.phr_remove_confirm_question,
                                            employee.name.ifBlank { employee.id },
                                        ),
                                        style = textStyles.smallBold,
                                        color = FiveHrPalette.DangerInk,
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(spacing.Space2, Alignment.End),
                                    ) {
                                        TextButton(
                                            onClick = { showRemoveInlineConfirm = false },
                                            enabled = !isBusy,
                                            modifier = Modifier
                                                .heightIn(min = spacing.MinTouchTarget)
                                                .testTag("phr_remove_confirm_no"),
                                        ) {
                                            Text(
                                                text = stringResource(R.string.phr_remove_confirm_no),
                                                style = textStyles.buttonLabelDense,
                                                color = FiveHrPalette.Ink,
                                            )
                                        }
                                        Button(
                                            onClick = onConfirmRemove,
                                            enabled = !isBusy,
                                            modifier = Modifier
                                                .heightIn(min = spacing.MinTouchTarget)
                                                .testTag("phr_remove_confirm_yes"),
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = FiveHrPalette.Failed,
                                                contentColor = FiveHrPalette.Surface,
                                            ),
                                        ) {
                                            Text(
                                                text = stringResource(R.string.phr_remove_confirm_yes),
                                                style = textStyles.buttonLabelDense,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            FiveHrModalContent {
                TextButton(
                    onClick = onDismiss,
                    enabled = !isBusy,
                    modifier = Modifier
                        .heightIn(min = spacing.MinTouchTarget)
                        .testTag("phr_employee_close"),
                ) {
                    Text(
                        text = stringResource(R.string.phr_close),
                        style = textStyles.buttonLabelDense,
                        color = FiveHrPalette.Brand,
                    )
                }
            }
        },
    )
}

@Composable
private fun BreakdownLineRow(
    label: String,
    value: String,
    emphasized: Boolean,
    isDeduction: Boolean,
) {
    val textStyles = FiveHrTheme.textStyles
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = if (emphasized) textStyles.smallBold else textStyles.small,
            color = if (emphasized) FiveHrPalette.Ink else FiveHrPalette.TextQuiet,
        )
        Text(
            text = value,
            style = (if (emphasized) textStyles.itemTitle else textStyles.smallBold).copy(
                textDirection = TextDirection.Ltr,
            ),
            color = when {
                isDeduction -> FiveHrPalette.Failed
                emphasized -> FiveHrPalette.BrandInk
                else -> FiveHrPalette.Ink
            },
        )
    }
}

@Composable
private fun AddAdjustmentDialog(
    currency: String,
    kind: String,
    label: String,
    amountInput: String,
    validationError: String?,
    isBusy: Boolean,
    onKindChanged: (String) -> Unit,
    onLabelChanged: (String) -> Unit,
    onAmountChanged: (String) -> Unit,
    onDismiss: () -> Unit,
    onSubmit: () -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        containerColor = FiveHrPalette.Surface,
        modifier = Modifier.testTag("phr_adjustment_dialog"),
        title = {
            FiveHrModalContent {
                Text(
                    text = stringResource(R.string.phr_adj_dialog_title),
                    style = textStyles.sectionTitle,
                    color = FiveHrPalette.Ink,
                )
            }
        },
        text = {
            FiveHrModalContent {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(spacing.Space3),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
                    ) {
                        AdjustmentKindPill(
                            label = stringResource(R.string.phr_adj_kind_bonus),
                            selected = kind == PayrollHubUiState.KIND_BONUS,
                            enabled = !isBusy,
                            testTag = "phr_adj_kind_bonus",
                            onClick = { onKindChanged(PayrollHubUiState.KIND_BONUS) },
                            modifier = Modifier.weight(1f),
                        )
                        AdjustmentKindPill(
                            label = stringResource(R.string.phr_adj_kind_deduction),
                            selected = kind == PayrollHubUiState.KIND_DEDUCTION,
                            enabled = !isBusy,
                            testTag = "phr_adj_kind_deduction",
                            onClick = { onKindChanged(PayrollHubUiState.KIND_DEDUCTION) },
                            modifier = Modifier.weight(1f),
                        )
                    }

                    OutlinedTextField(
                        value = label,
                        onValueChange = onLabelChanged,
                        enabled = !isBusy,
                        singleLine = true,
                        label = {
                            Text(
                                text = stringResource(R.string.phr_adj_label_field),
                                style = textStyles.small,
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = spacing.FieldHeight)
                            .testTag("phr_adj_label_input"),
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = FiveHrPalette.Brand,
                            unfocusedBorderColor = FiveHrPalette.LineStrong,
                            focusedContainerColor = FiveHrPalette.Surface,
                            unfocusedContainerColor = FiveHrPalette.Surface,
                        ),
                    )

                    OutlinedTextField(
                        value = amountInput,
                        onValueChange = onAmountChanged,
                        enabled = !isBusy,
                        singleLine = true,
                        textStyle = textStyles.body.copy(textDirection = TextDirection.Ltr),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        label = {
                            Text(
                                text = stringResource(R.string.phr_adj_amount_field, currency),
                                style = textStyles.small,
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = spacing.FieldHeight)
                            .testTag("phr_adj_amount_input"),
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = FiveHrPalette.Brand,
                            unfocusedBorderColor = FiveHrPalette.LineStrong,
                            focusedContainerColor = FiveHrPalette.Surface,
                            unfocusedContainerColor = FiveHrPalette.Surface,
                        ),
                    )

                    if (!validationError.isNullOrBlank()) {
                        Text(
                            text = validationError,
                            style = textStyles.smallBold,
                            color = FiveHrPalette.Failed,
                            modifier = Modifier.testTag("phr_adj_error"),
                        )
                    }
                }
            }
        },
        confirmButton = {
            FiveHrModalContent {
                Button(
                    onClick = onSubmit,
                    enabled = !isBusy,
                    modifier = Modifier
                        .heightIn(min = spacing.MinTouchTarget)
                        .testTag("phr_adj_submit"),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = FiveHrPalette.Brand,
                        contentColor = FiveHrPalette.Surface,
                    ),
                ) {
                    Text(
                        text = stringResource(R.string.phr_adj_submit),
                        style = textStyles.buttonLabelDense,
                    )
                }
            }
        },
        dismissButton = {
            FiveHrModalContent {
                TextButton(
                    onClick = onDismiss,
                    enabled = !isBusy,
                    modifier = Modifier
                        .heightIn(min = spacing.MinTouchTarget)
                        .testTag("phr_adj_cancel"),
                ) {
                    Text(
                        text = stringResource(R.string.phr_cancel),
                        style = textStyles.buttonLabelDense,
                        color = FiveHrPalette.TextQuiet,
                    )
                }
            }
        },
    )
}

@Composable
private fun AdjustmentKindPill(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    Box(
        modifier = modifier
            .heightIn(min = spacing.MinTouchTarget)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) FiveHrPalette.Brand else FiveHrPalette.Group)
            .clickable(enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = spacing.Space2, vertical = spacing.Space1)
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = textStyles.smallBold,
            color = if (selected) FiveHrPalette.Surface else FiveHrPalette.Ink,
            maxLines = 1,
        )
    }
}

@Composable
private fun PayrollSettingsDialog(
    settings: PayrollSettingsData?,
    isLoading: Boolean,
    isSaving: Boolean,
    errorText: String?,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    onToggleAutoEmailPayslips: (Boolean) -> Unit,
    onToggleRequireAttendanceSync: (Boolean) -> Unit,
    onUpdatePaydayOfMonth: (Int) -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = FiveHrPalette.Surface,
        modifier = Modifier.testTag("phr_settings_dialog"),
        title = {
            FiveHrModalContent {
                Text(
                    text = stringResource(R.string.phr_settings_title),
                    style = textStyles.sectionTitle,
                    color = FiveHrPalette.Ink,
                )
            }
        },
        text = {
            FiveHrModalContent {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(spacing.Space3),
                ) {
                    if (!errorText.isNullOrBlank()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(FiveHrPalette.FailedTint)
                                .padding(spacing.Space2)
                                .testTag("phr_settings_error"),
                        ) {
                            Text(
                                text = errorText,
                                style = textStyles.smallBold,
                                color = FiveHrPalette.DangerInk,
                            )
                        }
                    }

                    when {
                        isLoading && settings == null -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = spacing.Space3)
                                    .testTag("phr_settings_loading"),
                                horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = FiveHrPalette.Brand,
                                )
                                Text(
                                    text = stringResource(R.string.phr_settings_loading),
                                    style = textStyles.body,
                                    color = FiveHrPalette.TextQuiet,
                                )
                            }
                        }
                        settings == null -> {
                            OutlinedButton(
                                onClick = onRetry,
                                modifier = Modifier.heightIn(min = spacing.MinTouchTarget),
                            ) {
                                Text(
                                    text = stringResource(R.string.phr_retry),
                                    style = textStyles.buttonLabelDense,
                                    color = FiveHrPalette.Brand,
                                )
                            }
                        }
                        else -> {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                color = FiveHrPalette.Group,
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(spacing.Space3),
                                    verticalArrangement = Arrangement.spacedBy(spacing.Space2),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = spacing.MinTouchTarget),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = stringResource(R.string.phr_settings_currency),
                                            style = textStyles.body,
                                            color = FiveHrPalette.Ink,
                                        )
                                        Text(
                                            text = settings.defaultCurrency,
                                            style = textStyles.itemTitle,
                                            color = FiveHrPalette.BrandInk,
                                            modifier = Modifier.testTag("phr_settings_currency"),
                                        )
                                    }

                                    HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = spacing.MinTouchTarget),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = stringResource(R.string.phr_settings_payday),
                                            style = textStyles.body,
                                            color = FiveHrPalette.Ink,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(spacing.Space1),
                                        ) {
                                            val decCd = stringResource(R.string.phr_settings_payday_dec)
                                            val incCd = stringResource(R.string.phr_settings_payday_inc)
                                            OutlinedButton(
                                                onClick = { onUpdatePaydayOfMonth(settings.paydayOfMonth - 1) },
                                                enabled = !isSaving && settings.paydayOfMonth > PayrollHubUiState.MIN_PAYDAY_OF_MONTH,
                                                modifier = Modifier
                                                    .size(spacing.MinTouchTarget)
                                                    .semantics { contentDescription = decCd }
                                                    .testTag("phr_settings_payday_dec"),
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                                            ) {
                                                Text(text = "-", style = textStyles.itemTitle)
                                            }
                                            Text(
                                                text = settings.paydayOfMonth.toString(),
                                                style = textStyles.itemTitle.copy(textDirection = TextDirection.Ltr),
                                                color = FiveHrPalette.Ink,
                                                modifier = Modifier
                                                    .padding(horizontal = spacing.Space2)
                                                    .testTag("phr_settings_payday_value"),
                                            )
                                            OutlinedButton(
                                                onClick = { onUpdatePaydayOfMonth(settings.paydayOfMonth + 1) },
                                                enabled = !isSaving && settings.paydayOfMonth < PayrollHubUiState.MAX_PAYDAY_OF_MONTH,
                                                modifier = Modifier
                                                    .size(spacing.MinTouchTarget)
                                                    .semantics { contentDescription = incCd }
                                                    .testTag("phr_settings_payday_inc"),
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                                            ) {
                                                Text(text = "+", style = textStyles.itemTitle)
                                            }
                                        }
                                    }

                                    HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)

                                    PayrollSettingSwitchRow(
                                        label = stringResource(R.string.phr_settings_auto_email),
                                        checked = settings.autoEmailPayslips,
                                        enabled = !isSaving,
                                        testTag = "phr_settings_auto_email",
                                        onCheckedChange = onToggleAutoEmailPayslips,
                                    )

                                    HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)

                                    PayrollSettingSwitchRow(
                                        label = stringResource(R.string.phr_settings_attendance_sync),
                                        checked = settings.requireAttendanceSync,
                                        enabled = !isSaving,
                                        testTag = "phr_settings_attendance_sync",
                                        onCheckedChange = onToggleRequireAttendanceSync,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            FiveHrModalContent {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .heightIn(min = spacing.MinTouchTarget)
                        .testTag("phr_settings_close"),
                ) {
                    Text(
                        text = stringResource(R.string.phr_close),
                        style = textStyles.buttonLabelDense,
                        color = FiveHrPalette.Brand,
                    )
                }
            }
        },
    )
}

@Composable
private fun PayrollSettingSwitchRow(
    label: String,
    checked: Boolean,
    enabled: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = spacing.MinTouchTarget)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .padding(vertical = spacing.Space1)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
    ) {
        Text(
            text = label,
            style = textStyles.body,
            color = FiveHrPalette.Ink,
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
        )
    }
}

@Composable
private fun PayrollHubLoadingCard() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("phr_loading"),
        verticalArrangement = Arrangement.spacedBy(FiveHrTheme.spacing.Space3),
    ) {
        Text(
            text = stringResource(R.string.phr_loading),
            style = FiveHrTheme.textStyles.small,
            color = FiveHrPalette.TextQuiet,
        )
        FiveHrSkeleton()
    }
}

@Composable
private fun PayrollHubErrorCard(
    message: String,
    onRetry: () -> Unit,
) {
    PayrollHubCard(modifier = Modifier.testTag("phr_error")) {
        Column(verticalArrangement = Arrangement.spacedBy(FiveHrTheme.spacing.Space3)) {
            Text(
                text = stringResource(R.string.phr_error_title),
                style = FiveHrTheme.textStyles.sectionTitle,
                color = FiveHrPalette.Failed,
            )
            Text(
                text = message.ifBlank { stringResource(R.string.phr_error_generic) },
                style = FiveHrTheme.textStyles.body,
                color = FiveHrPalette.TextQuiet,
            )
            Button(
                onClick = onRetry,
                modifier = Modifier
                    .heightIn(min = FiveHrTheme.spacing.MinTouchTarget)
                    .testTag("phr_retry_button"),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = FiveHrPalette.Brand,
                    contentColor = FiveHrPalette.Surface,
                ),
            ) {
                Text(
                    text = stringResource(R.string.phr_retry),
                    style = FiveHrTheme.textStyles.buttonLabelDense,
                )
            }
        }
    }
}

@Composable
private fun PayrollHubEmptyCard(onRetry: () -> Unit) {
    PayrollHubCard(modifier = Modifier.testTag("phr_empty")) {
        Column(verticalArrangement = Arrangement.spacedBy(FiveHrTheme.spacing.Space3)) {
            Text(
                text = stringResource(R.string.phr_empty_title),
                style = FiveHrTheme.textStyles.sectionTitle,
                color = FiveHrPalette.Ink,
            )
            Text(
                text = stringResource(R.string.phr_empty_body),
                style = FiveHrTheme.textStyles.body,
                color = FiveHrPalette.TextQuiet,
            )
            OutlinedButton(
                onClick = onRetry,
                modifier = Modifier.heightIn(min = FiveHrTheme.spacing.MinTouchTarget),
                shape = RoundedCornerShape(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.phr_retry),
                    style = FiveHrTheme.textStyles.buttonLabelDense,
                    color = FiveHrPalette.Brand,
                )
            }
        }
    }
}

@Composable
private fun PayrollHubDeniedCard(onRequestAccess: () -> Unit) {
    PayrollHubCard(modifier = Modifier.testTag("phr_denied_card")) {
        Column(verticalArrangement = Arrangement.spacedBy(FiveHrTheme.spacing.Space3)) {
            Text(
                text = stringResource(R.string.phr_denied_title),
                style = FiveHrTheme.textStyles.sectionTitle,
                color = FiveHrPalette.Ink,
            )
            Text(
                text = stringResource(R.string.phr_denied_body),
                style = FiveHrTheme.textStyles.body,
                color = FiveHrPalette.TextQuiet,
            )
            Button(
                onClick = onRequestAccess,
                modifier = Modifier
                    .heightIn(min = FiveHrTheme.spacing.MinTouchTarget)
                    .testTag("phr_request_access_cta"),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = FiveHrPalette.Brand,
                    contentColor = FiveHrPalette.Surface,
                ),
            ) {
                Text(
                    text = stringResource(R.string.phr_request_access_cta),
                    style = FiveHrTheme.textStyles.buttonLabelDense,
                )
            }
        }
    }
}

@Composable
private fun PayrollHubCard(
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

@Composable
private fun employeeStatusLabel(status: String): String = when (status.trim().lowercase(Locale.US)) {
    "ready", "paid", "approved" -> stringResource(R.string.phr_emp_status_ready)
    "excluded", "removed" -> stringResource(R.string.phr_emp_status_excluded)
    else -> stringResource(R.string.phr_emp_status_attention)
}

@Composable
private fun resolvePayrollHubErrorText(markerOrMessage: String): String = when (markerOrMessage) {
    PayrollHubUiState.ERROR_CONFLICT -> stringResource(R.string.phr_error_conflict)
    PayrollHubUiState.ERROR_NETWORK -> stringResource(R.string.phr_error_network)
    PayrollHubUiState.ERROR_GENERIC -> stringResource(R.string.phr_error_generic)
    PayrollHubUiState.ERROR_ADJUSTMENT_LABEL_REQUIRED -> stringResource(R.string.phr_adj_error_label)
    PayrollHubUiState.ERROR_ADJUSTMENT_AMOUNT_INVALID -> stringResource(R.string.phr_adj_error_amount)
    PayrollHubUiState.ERROR_PAYDAY_INVALID -> stringResource(R.string.phr_settings_payday_invalid)
    else -> markerOrMessage
}

@Composable
private fun PayrollFiveStepStepper(
    status: String,
    hasEmployees: Boolean,
    hasBlockers: Boolean,
) {
    val normalized = status.trim().lowercase(Locale.US)
    val completedSteps = when (normalized) {
        PayrollHubUiState.STATUS_PAID -> 5
        PayrollHubUiState.STATUS_APPROVED -> 4
        PayrollHubUiState.STATUS_REVIEWED -> 3
        else -> when {
            !hasEmployees -> 0
            hasBlockers -> 1
            else -> 2
        }
    }
    val steps = listOf(
        R.string.v13_phr_step_people,
        R.string.v13_phr_step_earnings,
        R.string.v13_phr_step_review,
        R.string.v13_phr_step_approve,
        R.string.v13_phr_step_pay,
    )
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("phr_five_step_bar"),
        shape = RoundedCornerShape(16.dp),
        color = FiveHrPalette.Surface,
        border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            steps.forEachIndexed { index, labelRes ->
                val done = index < completedSteps
                val active = index == completedSteps
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    done -> FiveHrPalette.Brand
                                    active -> FiveHrPalette.BrandTint
                                    else -> FiveHrPalette.ProtoMutedSurface
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (done) "✓" else "${index + 1}",
                            style = FiveHrTheme.textStyles.smallBold.copy(fontSize = 11.sp),
                            color = when {
                                done -> FiveHrPalette.Surface
                                active -> FiveHrPalette.Brand
                                else -> FiveHrPalette.TextQuiet
                            },
                        )
                    }
                    Text(
                        text = stringResource(labelRes),
                        style = FiveHrTheme.textStyles.small.copy(fontSize = 11.sp),
                        color = if (done || active) FiveHrPalette.Ink else FiveHrPalette.TextQuiet,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
