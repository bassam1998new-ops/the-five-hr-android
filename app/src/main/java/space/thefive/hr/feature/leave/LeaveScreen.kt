package space.thefive.hr.feature.leave

import android.provider.OpenableColumns
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import space.thefive.hr.R
import space.thefive.hr.core.network.LeaveBalanceItem
import space.thefive.hr.core.network.LeaveRequestItem
import space.thefive.hr.core.ui.RequestAccessDialog
import space.thefive.hr.ui.components.FiveHrBottomSheet
import space.thefive.hr.ui.components.FiveHrIconBackButton
import space.thefive.hr.ui.components.FiveHrProgressRing
import space.thefive.hr.ui.components.FiveProtoButtonVariant
import space.thefive.hr.ui.components.FiveProtoField
import space.thefive.hr.ui.components.FiveProtoPillButton
import space.thefive.hr.ui.components.FiveTextRules
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrPalette
import space.thefive.hr.ui.theme.FiveHrTheme
import java.util.Locale

/**
 * Slice 4 Leave screen: balance summary cards, Mine/Team scope chips,
 * status filter pills, request list with detail + Cancel (Undo toast),
 * Request Leave form with live server workdays preview, and HR/manager
 * Approve/Reject decision dialog. Uses Settings V85 light-only tokens,
 * EN (LTR) + AR (RTL) mirroring, and 48dp minimum touch targets.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LeaveScreen(
    state: LeaveUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onSelectScope: (String) -> Unit,
    onSelectStatusFilter: (String) -> Unit,
    onOpenRequestDialog: () -> Unit,
    onDismissRequestDialog: () -> Unit,
    onFormTypeChanged: (String) -> Unit,
    onFormFromDateChanged: (String) -> Unit,
    onFormToDateChanged: (String) -> Unit,
    onFormReasonChanged: (String) -> Unit,
    onSubmitLeaveRequest: () -> Unit,
    onRequestClick: (LeaveRequestItem) -> Unit,
    onDismissRequestDetail: () -> Unit,
    onCancelLeaveRequest: (String) -> Unit,
    onOpenDecisionSheet: (LeaveRequestItem) -> Unit,
    onDismissDecisionSheet: () -> Unit,
    onDecisionNoteChanged: (String) -> Unit,
    onSubmitDecision: (String, String) -> Unit,
    onOpenRequestAccessDialog: () -> Unit,
    onDismissRequestAccessDialog: () -> Unit,
    onSubmitAccessRequest: (String) -> Unit,
    onAskQuestion: (String, String) -> Unit = { _, _ -> },
    onReplyQuestion: (String, String) -> Unit = { _, _ -> },
    onUnapproveRequest: (String) -> Unit = {},
    onRefresh: (() -> Unit)? = null,
    onFormDateRangeSelected: ((String, String) -> Unit)? = null,
    onUploadAttachment: ((fileName: String, contentType: String, bytes: ByteArray) -> Unit)? = null,
    onClearAttachment: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    var teamSubView by remember(state.activeScope) { mutableStateOf("requests") }

    PullToRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = { onRefresh?.invoke() ?: onRetry() },
        modifier = modifier
            .fillMaxSize()
            .background(FiveHrPalette.Page)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("lv_pull_refresh"),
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
                FiveHrIconBackButton(
                    onClick = onBack,
                    description = stringResource(R.string.lv_back),
                    modifier = Modifier.testTag("lv_back"),
                )
                Text(
                    text = stringResource(R.string.lv_title),
                    style = textStyles.sectionTitle,
                    color = FiveHrPalette.Ink,
                    modifier = Modifier.testTag("lv_title"),
                )
                Button(
                    onClick = onOpenRequestDialog,
                    enabled = !state.isBusy,
                    modifier = Modifier
                        .heightIn(min = spacing.MinTouchTarget)
                        .testTag("lv_new_request_cta"),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = FiveHrPalette.Brand,
                        contentColor = FiveHrPalette.Surface,
                    ),
                ) {
                    Text(
                        text = stringResource(R.string.lv_new_request_cta),
                        style = textStyles.buttonLabelDense,
                    )
                }
            }

            when {
                state.isLoading -> LeaveLoadingCard()
                state.errorMessage != null -> LeaveErrorCard(
                    message = state.errorMessage,
                    onRetry = onRetry,
                )
                else -> {
                    // Balances section
                    Text(
                        text = stringResource(R.string.lv_balances_heading),
                        style = textStyles.sectionTitle,
                        color = FiveHrPalette.Ink,
                    )
                    if (state.balances.isEmpty()) {
                        LeaveCard(modifier = Modifier.testTag("lv_balances_empty")) {
                            Text(
                                text = stringResource(R.string.lv_balances_empty),
                                style = textStyles.body,
                                color = FiveHrPalette.TextQuiet,
                            )
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("lv_balances_section"),
                            verticalArrangement = Arrangement.spacedBy(spacing.Space2),
                        ) {
                            state.balances.forEach { balance ->
                                BalanceSummaryCard(balance = balance, isRtl = isRtl)
                            }
                        }
                    }

                    // Scope toggle (Mine / Team)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("lv_scope_row"),
                        horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
                    ) {
                        LeaveFilterChip(
                            label = stringResource(R.string.lv_scope_me),
                            selected = state.activeScope == LeaveUiState.SCOPE_ME,
                            testTag = "lv_scope_me",
                            onClick = { onSelectScope(LeaveUiState.SCOPE_ME) },
                            modifier = Modifier.weight(1f),
                        )
                        LeaveFilterChip(
                            label = stringResource(R.string.lv_scope_team),
                            selected = state.activeScope == LeaveUiState.SCOPE_TEAM,
                            testTag = "lv_scope_team",
                            onClick = { onSelectScope(LeaveUiState.SCOPE_TEAM) },
                            modifier = Modifier.weight(1f),
                        )
                    }

                    // Team sub-view tabs: Requests | Who is away (2-week Gantt) | Days left (balance rings)
                    if (state.activeScope == LeaveUiState.SCOPE_TEAM && !state.teamAccessDenied) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("lv_team_subview_row"),
                            horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
                        ) {
                            LeaveFilterChip(
                                label = stringResource(R.string.v13_lv_team_view_requests),
                                selected = teamSubView == "requests",
                                testTag = "lv_team_view_requests",
                                onClick = { teamSubView = "requests" },
                                modifier = Modifier.weight(1f),
                            )
                            LeaveFilterChip(
                                label = stringResource(R.string.v13_lv_team_view_gantt),
                                selected = teamSubView == "gantt",
                                testTag = "lv_team_view_gantt",
                                onClick = { teamSubView = "gantt" },
                                modifier = Modifier.weight(1f),
                            )
                            LeaveFilterChip(
                                label = stringResource(R.string.v13_lv_team_view_balances),
                                selected = teamSubView == "balances",
                                testTag = "lv_team_view_balances",
                                onClick = { teamSubView = "balances" },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    if (state.activeScope == LeaveUiState.SCOPE_TEAM && !state.teamAccessDenied && teamSubView == "gantt") {
                        LeaveWhoIsAwayGanttCard(
                            requests = state.requests,
                            onRequestClick = onRequestClick,
                        )
                    } else if (state.activeScope == LeaveUiState.SCOPE_TEAM && !state.teamAccessDenied && teamSubView == "balances") {
                        if (state.isTeamBalancesLoading) {
                            LeaveLoadingCard()
                        } else {
                            LeaveTeamBalancesRingsCard(people = state.teamBalances)
                        }
                    } else {
                    // Status filter chips (including Needs reply & Cancelled)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
                    ) {
                        LeaveFilterChip(
                            label = stringResource(R.string.lv_filter_all),
                            selected = state.statusFilter == LeaveUiState.FILTER_ALL,
                            testTag = "lv_filter_all",
                            onClick = { onSelectStatusFilter(LeaveUiState.FILTER_ALL) },
                        )
                        LeaveFilterChip(
                            label = stringResource(R.string.lv_filter_pending),
                            selected = state.statusFilter == LeaveUiState.FILTER_PENDING,
                            testTag = "lv_filter_pending",
                            onClick = { onSelectStatusFilter(LeaveUiState.FILTER_PENDING) },
                        )
                        LeaveFilterChip(
                            label = stringResource(R.string.v13_lv_filter_more_info),
                            selected = state.statusFilter == LeaveUiState.FILTER_MORE_INFO,
                            testTag = "lv_filter_more_info",
                            onClick = { onSelectStatusFilter(LeaveUiState.FILTER_MORE_INFO) },
                        )
                        LeaveFilterChip(
                            label = stringResource(R.string.lv_filter_approved),
                            selected = state.statusFilter == LeaveUiState.FILTER_APPROVED,
                            testTag = "lv_filter_approved",
                            onClick = { onSelectStatusFilter(LeaveUiState.FILTER_APPROVED) },
                        )
                        LeaveFilterChip(
                            label = stringResource(R.string.lv_filter_rejected),
                            selected = state.statusFilter == LeaveUiState.FILTER_REJECTED,
                            testTag = "lv_filter_rejected",
                            onClick = { onSelectStatusFilter(LeaveUiState.FILTER_REJECTED) },
                        )
                        LeaveFilterChip(
                            label = stringResource(R.string.v13_lv_filter_cancelled),
                            selected = state.statusFilter == LeaveUiState.FILTER_CANCELLED,
                            testTag = "lv_filter_cancelled",
                            onClick = { onSelectStatusFilter(LeaveUiState.FILTER_CANCELLED) },
                        )
                    }

                    // Requests heading & content
                    Text(
                        text = stringResource(R.string.lv_requests_heading),
                        style = textStyles.sectionTitle,
                        color = FiveHrPalette.Ink,
                    )

                    if (state.activeScope == LeaveUiState.SCOPE_TEAM && state.teamAccessDenied) {
                        LeaveCard(modifier = Modifier.testTag("lv_team_denied_card")) {
                            Column(verticalArrangement = Arrangement.spacedBy(spacing.Space3)) {
                                Text(
                                    text = stringResource(R.string.lv_team_denied_title),
                                    style = textStyles.itemTitle,
                                    color = FiveHrPalette.Ink,
                                )
                                Text(
                                    text = stringResource(R.string.lv_team_denied_body),
                                    style = textStyles.body,
                                    color = FiveHrPalette.TextQuiet,
                                )
                                Button(
                                    onClick = onOpenRequestAccessDialog,
                                    modifier = Modifier
                                        .heightIn(min = spacing.MinTouchTarget)
                                        .testTag("lv_request_access_cta"),
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = FiveHrPalette.Brand,
                                        contentColor = FiveHrPalette.Surface,
                                    ),
                                ) {
                                    Text(
                                        text = stringResource(R.string.lv_request_access_cta),
                                        style = textStyles.buttonLabelDense,
                                    )
                                }
                            }
                        }
                    } else if (state.filteredRequests.isEmpty()) {
                        LeaveCard(modifier = Modifier.testTag("lv_requests_empty")) {
                            Text(
                                text = stringResource(R.string.lv_requests_empty),
                                style = textStyles.body,
                                color = FiveHrPalette.TextQuiet,
                            )
                        }
                    } else {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("lv_requests_list"),
                            shape = RoundedCornerShape(16.dp),
                            color = FiveHrPalette.Surface,
                            shadowElevation = FiveHrTheme.elevation.Card,
                            border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                state.filteredRequests.forEachIndexed { index, item ->
                                    if (index > 0) {
                                        HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                                    }
                                    LeaveRequestRow(
                                        item = item,
                                        showEmployeeName = state.activeScope == LeaveUiState.SCOPE_TEAM,
                                        isRtl = isRtl,
                                        onClick = { onRequestClick(item) },
                                    )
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

    // Request detail dialog
    val selected = state.selectedRequest
    if (selected != null && !state.showDecisionSheet) {
        LeaveRequestDetailDialog(
            item = selected,
            isRtl = isRtl,
            canReview = state.activeScope == LeaveUiState.SCOPE_TEAM && state.canReviewTeam,
            selfApprovalBlocked = state.selfApprovalBlocked,
            isBusy = state.isBusy,
            onAskQuestion = { msg -> onAskQuestion(selected.id, msg) },
            onReplyQuestion = { msg -> onReplyQuestion(selected.id, msg) },
            onUnapprove = { onUnapproveRequest(selected.id) },
            onDismiss = onDismissRequestDetail,
            onCancel = { onCancelLeaveRequest(selected.id) },
            onReview = { onOpenDecisionSheet(selected) },
        )
    }

    // Create leave request dialog
    if (state.showRequestDialog) {
        LeaveRequestFormDialog(
            state = state,
            isRtl = isRtl,
            onDismiss = onDismissRequestDialog,
            onTypeChanged = onFormTypeChanged,
            onFromDateChanged = onFormFromDateChanged,
            onToDateChanged = onFormToDateChanged,
            onDateRangeSelected = { from, to ->
                if (onFormDateRangeSelected != null) {
                    onFormDateRangeSelected(from, to)
                } else {
                    onFormFromDateChanged(from)
                    onFormToDateChanged(to)
                }
            },
            onReasonChanged = onFormReasonChanged,
            onUploadAttachment = onUploadAttachment,
            onClearAttachment = onClearAttachment,
            onSubmit = onSubmitLeaveRequest,
        )
    }

    // HR/manager decision dialog
    if (state.showDecisionSheet && selected != null) {
        LeaveDecisionDialog(
            item = selected,
            note = state.decisionNote,
            errorMessage = state.decisionError,
            selfApprovalBlocked = state.selfApprovalBlocked,
            isBusy = state.isBusy,
            onDismiss = onDismissDecisionSheet,
            onNoteChanged = onDecisionNoteChanged,
            onApprove = { onSubmitDecision(selected.id, LeaveUiState.DECISION_APPROVE) },
            onReject = { onSubmitDecision(selected.id, LeaveUiState.DECISION_REJECT) },
        )
    }

    // Shared RequestAccessDialog for denied team scope
    if (state.showRequestAccessDialog) {
        RequestAccessDialog(
            sectionTitle = stringResource(R.string.lv_scope_team),
            grantorCount = state.grantorCount,
            isPending = state.accessRequestPending,
            isSubmitting = state.isSubmittingAccessRequest,
            onDismiss = onDismissRequestAccessDialog,
            onSubmit = onSubmitAccessRequest,
        )
    }
}

@Composable
private fun BalanceSummaryCard(
    balance: LeaveBalanceItem,
    isRtl: Boolean,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    val title = if (isRtl && !balance.leaveTypeNameAr.isNullOrBlank()) {
        balance.leaveTypeNameAr
    } else {
        balance.leaveTypeName.ifBlank { balance.leaveTypeCode }
    }
    val totalAllowance = balance.entitledDays.takeIf { it > 0.0 }
        ?: (balance.usedDays + balance.pendingDays + balance.remainingDays).coerceAtLeast(1.0)
    val remainingProgress = (balance.remainingDays / totalAllowance).toFloat().coerceIn(0f, 1f)
    LeaveCard(modifier = Modifier.testTag("lv_balance_${balance.leaveTypeCode.ifBlank { balance.leaveTypeId }}")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            FiveHrProgressRing(
                progress = remainingProgress,
                centerText = formatDays(balance.remainingDays),
                size = 64.dp,
                activeColor = FiveHrPalette.Brand,
                modifier = Modifier.testTag("lv_balance_dial_${balance.leaveTypeCode.ifBlank { balance.leaveTypeId }}"),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(spacing.Space2),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = title,
                        style = textStyles.itemTitle,
                        color = FiveHrPalette.Ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = stringResource(R.string.v13_lv_of_left, formatDays(totalAllowance)),
                        style = textStyles.small,
                        color = FiveHrPalette.TextQuiet,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
                ) {
                    BalanceStat(
                        label = stringResource(R.string.lv_balance_used),
                        value = formatDays(balance.usedDays),
                        modifier = Modifier.weight(1f),
                    )
                    BalanceStat(
                        label = stringResource(R.string.lv_balance_pending),
                        value = formatDays(balance.pendingDays),
                        modifier = Modifier.weight(1f),
                    )
                    BalanceStat(
                        label = stringResource(R.string.lv_balance_remaining),
                        value = formatDays(balance.remainingDays),
                        accent = true,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun BalanceStat(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    accent: Boolean = false,
) {
    val textStyles = FiveHrTheme.textStyles
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = value,
            style = textStyles.sectionTitle,
            color = if (accent) FiveHrPalette.Brand else FiveHrPalette.Ink,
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

@Composable
private fun LeaveRequestRow(
    item: LeaveRequestItem,
    showEmployeeName: Boolean,
    isRtl: Boolean,
    onClick: () -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    val typeLabel = if (isRtl && !item.leaveTypeNameAr.isNullOrBlank()) {
        item.leaveTypeNameAr
    } else {
        item.leaveTypeName.ifBlank { item.leaveTypeCode }
    }
    val heading = if (showEmployeeName && !item.employeeName.isNullOrBlank()) {
        "${item.employeeName} • $typeLabel"
    } else {
        typeLabel
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = spacing.RowPaddingHorizontal, vertical = spacing.Space3)
            .testTag("lv_request_${item.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = heading,
                style = textStyles.itemTitle,
                color = FiveHrPalette.Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val compactRange = FiveTextRules.formatDateRange(item.fromDate, item.toDate, isArabic = isRtl)
            Text(
                text = "$compactRange • ${stringResource(R.string.lv_workdays_count, formatDays(item.workdays))}",
                style = textStyles.small,
                color = FiveHrPalette.TextQuiet,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        StatusBadge(
            status = item.status,
            modifier = Modifier.testTag("lv_status_${item.id}"),
        )
    }
}

@Composable
private fun StatusBadge(
    status: String,
    modifier: Modifier = Modifier,
) {
    val textStyles = FiveHrTheme.textStyles
    val normalized = status.lowercase(Locale.US)
    val (bg, fg, label) = when (normalized) {
        "approved" -> Triple(FiveHrPalette.BrandTint, FiveHrPalette.Brand, stringResource(R.string.lv_status_approved))
        "rejected" -> Triple(FiveHrPalette.FailedTint, FiveHrPalette.Failed, stringResource(R.string.lv_status_rejected))
        "cancelled" -> Triple(FiveHrPalette.OffFill, FiveHrPalette.OffText, stringResource(R.string.lv_status_cancelled))
        else -> Triple(FiveHrPalette.AttentionTint, FiveHrPalette.AttentionInk, stringResource(R.string.lv_status_pending))
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .padding(horizontal = FiveHrTheme.spacing.Space2, vertical = FiveHrTheme.spacing.Space1),
    ) {
        Text(
            text = label,
            style = textStyles.smallBold,
            color = fg,
        )
    }
}

@Composable
private fun LeaveFilterChip(
    label: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val textStyles = FiveHrTheme.textStyles
    Surface(
        modifier = modifier
            .heightIn(min = FiveHrTheme.spacing.MinTouchTarget)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(10.dp),
        color = if (selected) FiveHrPalette.BrandTint else FiveHrPalette.Surface,
        border = BorderStroke(
            1.dp,
            if (selected) FiveHrPalette.Brand else FiveHrPalette.Line,
        ),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = FiveHrTheme.spacing.Space3, vertical = FiveHrTheme.spacing.Space2),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = textStyles.buttonLabelDense,
                color = if (selected) FiveHrPalette.Brand else FiveHrPalette.Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun LeaveRequestDetailDialog(
    item: LeaveRequestItem,
    isRtl: Boolean,
    canReview: Boolean,
    selfApprovalBlocked: Boolean,
    isBusy: Boolean,
    onAskQuestion: (String) -> Unit = {},
    onReplyQuestion: (String) -> Unit = {},
    onUnapprove: () -> Unit = {},
    onDismiss: () -> Unit,
    onCancel: () -> Unit,
    onReview: () -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    val typeLabel = if (isRtl && !item.leaveTypeNameAr.isNullOrBlank()) {
        item.leaveTypeNameAr
    } else {
        item.leaveTypeName.ifBlank { item.leaveTypeCode }
    }
    val isPending = item.status.equals(LeaveUiState.FILTER_PENDING, ignoreCase = true)
    val isMoreInfo = item.status.equals("more_info", ignoreCase = true)
    var messageDraft by remember(item.id) { mutableStateOf("") }

    FiveHrBottomSheet(
        title = stringResource(R.string.lv_detail_title),
        onDismiss = onDismiss,
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
            ) {
                FiveProtoPillButton(
                    label = stringResource(R.string.lv_close),
                    onClick = onDismiss,
                    variant = FiveProtoButtonVariant.MutedGrey,
                    modifier = Modifier.weight(1f),
                )
                when {
                    canReview && isPending && !selfApprovalBlocked -> {
                        FiveProtoPillButton(
                            label = stringResource(R.string.lv_open_decision_cta),
                            onClick = onReview,
                            enabled = !isBusy,
                            variant = FiveProtoButtonVariant.PrimaryBlack,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("lv_open_decision_cta"),
                        )
                    }
                    item.isOwn && isPending -> {
                        FiveProtoPillButton(
                            label = stringResource(R.string.lv_cancel_request_cta),
                            onClick = onCancel,
                            enabled = !isBusy,
                            variant = FiveProtoButtonVariant.Danger,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("lv_cancel_request_cta"),
                        )
                    }
                    else -> Unit
                }
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("lv_detail_dialog"),
            verticalArrangement = Arrangement.spacedBy(spacing.Space2),
        ) {
            Text(
                text = typeLabel,
                style = textStyles.itemTitle,
                color = FiveHrPalette.Ink,
            )
            Text(
                text = "${item.fromDate} – ${item.toDate}",
                style = textStyles.body,
                color = FiveHrPalette.TextQuiet,
            )
            Text(
                text = stringResource(R.string.lv_workdays_count, formatDays(item.workdays)),
                style = textStyles.smallBold,
                color = FiveHrPalette.Brand,
            )
            StatusBadge(status = item.status)
            LeaveThreeStepTracker(status = item.status)
            if (item.reason.isNotBlank()) {
                Text(
                    text = "${stringResource(R.string.lv_detail_reason_label)}: ${item.reason}",
                    style = textStyles.small,
                    color = FiveHrPalette.Ink,
                )
            }
            if (!item.decisionNote.isNullOrBlank()) {
                Text(
                    text = "${stringResource(R.string.lv_detail_decision_note_label)}: ${item.decisionNote}",
                    style = textStyles.small,
                    color = FiveHrPalette.TextQuiet,
                )
            }
            if (canReview && isPending && selfApprovalBlocked) {
                Text(
                    text = stringResource(R.string.lv_self_approval_blocked),
                    style = textStyles.smallBold,
                    color = FiveHrPalette.AttentionInk,
                    modifier = Modifier.testTag("lv_detail_self_blocked"),
                )
            }
            if (item.messages.isNotEmpty()) {
                HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                Text(
                    text = stringResource(R.string.v13_lv_qa_heading),
                    style = textStyles.smallBold,
                    color = FiveHrPalette.Ink,
                )
                Column(
                    modifier = Modifier.testTag("lv_qa_thread"),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    item.messages.forEach { msg ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (msg.kind == "question") FiveHrPalette.BrandTint else FiveHrPalette.ProtoMutedSurface,
                        ) {
                            Text(
                                text = msg.text,
                                style = textStyles.small,
                                color = FiveHrPalette.Ink,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
            }
            val isReviewerAsking = canReview && isPending && !selfApprovalBlocked && !item.isOwn
            if (isReviewerAsking || (item.isOwn && (isPending || isMoreInfo))) {
                FiveProtoField(
                    value = messageDraft,
                    onValueChange = { messageDraft = it },
                    placeholder = stringResource(
                        if (isReviewerAsking) R.string.v13_lv_question_placeholder else R.string.v13_lv_reply_placeholder,
                    ),
                    inputTestTag = "lv_qa_input",
                )
                FiveProtoPillButton(
                    label = stringResource(
                        if (isReviewerAsking) R.string.v13_lv_send_question else R.string.v13_lv_send_reply,
                    ),
                    onClick = {
                        val trimmed = messageDraft.trim()
                        if (trimmed.isNotEmpty()) {
                            if (isReviewerAsking) onAskQuestion(trimmed) else onReplyQuestion(trimmed)
                            messageDraft = ""
                        }
                    },
                    enabled = !isBusy && messageDraft.isNotBlank(),
                    variant = FiveProtoButtonVariant.BrandBlue,
                    modifier = Modifier.testTag("lv_qa_send"),
                )
            }
            if (item.canUndo && canReview && item.status.equals(LeaveUiState.FILTER_APPROVED, ignoreCase = true)) {
                FiveProtoPillButton(
                    label = stringResource(R.string.v13_lv_unapprove_cta),
                    onClick = onUnapprove,
                    enabled = !isBusy,
                    variant = FiveProtoButtonVariant.Danger,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("lv_unapprove_cta"),
                )
            }
        }
    }
}

@Composable
private fun LeaveRequestFormDialog(
    state: LeaveUiState,
    isRtl: Boolean,
    onDismiss: () -> Unit,
    onTypeChanged: (String) -> Unit,
    onFromDateChanged: (String) -> Unit,
    onToDateChanged: (String) -> Unit,
    onDateRangeSelected: (String, String) -> Unit = { f, t ->
        onFromDateChanged(f)
        onToDateChanged(t)
    },
    onReasonChanged: (String) -> Unit,
    onUploadAttachment: ((fileName: String, contentType: String, bytes: ByteArray) -> Unit)? = null,
    onClearAttachment: () -> Unit = {},
    onSubmit: () -> Unit,
) {
    val context = LocalContext.current
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles

    val hasActivityResultRegistry = LocalActivityResultRegistryOwner.current != null
    val filePicker = if (hasActivityResultRegistry) {
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument(),
        ) { uri ->
            if (uri != null && onUploadAttachment != null) {
                val mime = context.contentResolver.getType(uri) ?: "application/pdf"
                var fileName = "attachment"
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) fileName = cursor.getString(idx) ?: fileName
                    }
                }
                val bytes = runCatching {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                }.getOrNull()
                if (bytes != null && bytes.isNotEmpty()) {
                    onUploadAttachment(fileName, mime, bytes)
                }
            }
        }
    } else {
        null
    }

    // Smart validation warnings: weekend-only, over-balance, overlap, teammates already away
    val selectedBalance = state.balances.firstOrNull { it.leaveTypeId == state.formTypeId }
    val previewDays = state.workdaysPreview?.workdays
    val parsedFrom = remember(state.formFromDate) { runCatching { LocalDate.parse(state.formFromDate) }.getOrNull() }
    val parsedTo = remember(state.formToDate) { runCatching { LocalDate.parse(state.formToDate) }.getOrNull() }
    val overlappingOwn = remember(state.requests, parsedFrom, parsedTo) {
        if (parsedFrom == null || parsedTo == null) false
        else state.requests.any { r ->
            r.isOwn && r.status.lowercase(Locale.US) in setOf("pending", "approved", "more_info") &&
                runCatching {
                    val rf = LocalDate.parse(r.fromDate)
                    val rt = LocalDate.parse(r.toDate)
                    !parsedTo.isBefore(rf) && !parsedFrom.isAfter(rt)
                }.getOrDefault(false)
        }
    }
    val teammatesAway = remember(state.requests, parsedFrom, parsedTo) {
        if (parsedFrom == null || parsedTo == null) emptyList()
        else state.requests.filter { r ->
            !r.isOwn && r.status.equals("approved", ignoreCase = true) &&
                runCatching {
                    val rf = LocalDate.parse(r.fromDate)
                    val rt = LocalDate.parse(r.toDate)
                    !parsedTo.isBefore(rf) && !parsedFrom.isAfter(rt)
                }.getOrDefault(false)
        }.mapNotNull { it.employeeName?.takeIf { n -> n.isNotBlank() } }.distinct().take(3)
    }

    FiveHrBottomSheet(
        title = stringResource(R.string.lv_request_dialog_title),
        onDismiss = onDismiss,
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
            ) {
                FiveProtoPillButton(
                    label = stringResource(R.string.lv_close),
                    onClick = onDismiss,
                    variant = FiveProtoButtonVariant.MutedGrey,
                    modifier = Modifier.weight(1f),
                )
                FiveProtoPillButton(
                    label = stringResource(R.string.lv_submit_request_cta),
                    onClick = onSubmit,
                    enabled = !state.isBusy,
                    variant = FiveProtoButtonVariant.PrimaryBlack,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("lv_submit_request_cta"),
                )
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("lv_request_dialog"),
            verticalArrangement = Arrangement.spacedBy(spacing.Space3),
        ) {
            if (state.types.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.lv_type_label),
                    style = textStyles.smallBold,
                    color = FiveHrPalette.TextQuiet,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
                ) {
                    state.types.forEach { leaveType ->
                        val label = if (isRtl && !leaveType.nameAr.isNullOrBlank()) {
                            leaveType.nameAr
                        } else {
                            leaveType.name.ifBlank { leaveType.code }
                        }
                        LeaveFilterChip(
                            label = label,
                            selected = state.formTypeId == leaveType.id,
                            testTag = "lv_type_${leaveType.code.ifBlank { leaveType.id }}",
                            onClick = { onTypeChanged(leaveType.id) },
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
            ) {
                FiveProtoField(
                    value = state.formFromDate,
                    onValueChange = onFromDateChanged,
                    label = stringResource(R.string.lv_from_date_label),
                    inputTestTag = "lv_from_date",
                    modifier = Modifier.weight(1f),
                )
                FiveProtoField(
                    value = state.formToDate,
                    onValueChange = onToDateChanged,
                    label = stringResource(R.string.lv_to_date_label),
                    inputTestTag = "lv_to_date",
                    modifier = Modifier.weight(1f),
                )
            }

            // Smart validation warning banners
            if (previewDays != null && previewDays <= 0.0) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = FiveHrPalette.AttentionTint,
                    modifier = Modifier.fillMaxWidth().testTag("lv_warn_weekend"),
                ) {
                    Text(
                        text = stringResource(R.string.v13_lv_warn_weekend_only),
                        style = textStyles.smallBold,
                        color = FiveHrPalette.AttentionInk,
                        modifier = Modifier.padding(10.dp),
                    )
                }
            }
            if (previewDays != null && selectedBalance != null && previewDays > selectedBalance.remainingDays) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = FiveHrPalette.AttentionTint,
                    modifier = Modifier.fillMaxWidth().testTag("lv_warn_over_balance"),
                ) {
                    Text(
                        text = stringResource(
                            R.string.v13_lv_warn_over_balance,
                            formatDays(previewDays),
                            formatDays(selectedBalance.remainingDays),
                        ),
                        style = textStyles.smallBold,
                        color = FiveHrPalette.AttentionInk,
                        modifier = Modifier.padding(10.dp),
                    )
                }
            }
            if (overlappingOwn) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = FiveHrPalette.FailedTint,
                    modifier = Modifier.fillMaxWidth().testTag("lv_warn_overlap"),
                ) {
                    Text(
                        text = stringResource(R.string.v13_lv_warn_overlap),
                        style = textStyles.smallBold,
                        color = FiveHrPalette.Failed,
                        modifier = Modifier.padding(10.dp),
                    )
                }
            }
            if (teammatesAway.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = FiveHrPalette.BrandTint,
                    modifier = Modifier.fillMaxWidth().testTag("lv_warn_teammates"),
                ) {
                    Text(
                        text = stringResource(
                            R.string.v13_lv_warn_teammates_away,
                            teammatesAway.joinToString(", "),
                        ),
                        style = textStyles.small,
                        color = FiveHrPalette.Brand,
                        modifier = Modifier.padding(10.dp),
                    )
                }
            }

            when {
                state.isWorkdaysLoading -> {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = FiveHrPalette.Brand,
                        )
                        Text(
                            text = stringResource(R.string.lv_workdays_loading),
                            style = textStyles.small,
                            color = FiveHrPalette.TextQuiet,
                        )
                    }
                }
                state.workdaysPreview != null -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(FiveHrPalette.BrandTint)
                            .padding(horizontal = spacing.Space3, vertical = spacing.Space2)
                            .testTag("lv_workdays_preview"),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = stringResource(
                                    R.string.lv_workdays_preview_pill,
                                    formatDays(state.workdaysPreview.workdays),
                                ),
                                style = textStyles.smallBold,
                                color = FiveHrPalette.Brand,
                            )
                            Text(
                                text = stringResource(R.string.lv_workdays_weekend_note),
                                style = textStyles.small,
                                color = FiveHrPalette.BrandInk,
                            )
                        }
                    }
                }
                state.workdaysError != null -> {
                    Text(
                        text = state.workdaysError,
                        style = textStyles.small,
                        color = FiveHrPalette.Failed,
                    )
                }
            }

            // Interactive inline calendar range picker (`time.js` `lvnew`)
            LeaveRangeCalendarPicker(
                fromDateIso = state.formFromDate,
                toDateIso = state.formToDate,
                isArabic = isRtl,
                onRangeSelected = onDateRangeSelected,
            )

            FiveProtoField(
                value = state.formReason,
                onValueChange = onReasonChanged,
                label = stringResource(R.string.lv_reason_label),
                singleLine = false,
                inputTestTag = "lv_reason_input",
            )

            // Doctor's note / supporting file attachment picker
            if (state.isUploadingAttachment) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = FiveHrPalette.Brand,
                    )
                    Text(
                        text = stringResource(R.string.v13_lv_attach_uploading),
                        style = textStyles.small,
                        color = FiveHrPalette.TextQuiet,
                    )
                }
            } else if (!state.formAttachmentPath.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(FiveHrPalette.BrandTint)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("lv_attachment_badge"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = state.formAttachmentName ?: stringResource(R.string.lv_attachment_label),
                        style = textStyles.smallBold,
                        color = FiveHrPalette.Brand,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onClearAttachment) {
                        Text(
                            text = stringResource(R.string.v13_lv_attach_remove),
                            style = textStyles.smallBold,
                            color = FiveHrPalette.Failed,
                        )
                    }
                }
            } else if (onUploadAttachment != null) {
                OutlinedButton(
                    onClick = { filePicker?.launch(arrayOf("application/pdf", "image/*")) },
                    enabled = !state.isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = spacing.MinTouchTarget)
                        .testTag("lv_attach_file_cta"),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(
                        text = stringResource(R.string.v13_lv_attach_cta),
                        style = textStyles.smallBold,
                        color = FiveHrPalette.Brand,
                    )
                }
            }
            if (!state.formAttachmentError.isNullOrBlank()) {
                Text(
                    text = state.formAttachmentError,
                    style = textStyles.small,
                    color = FiveHrPalette.Failed,
                    modifier = Modifier.testTag("lv_attachment_error"),
                )
            }

            if (state.formValidationError != null) {
                Text(
                    text = stringResource(R.string.lv_form_validation_error),
                    style = textStyles.smallBold,
                    color = FiveHrPalette.Failed,
                    modifier = Modifier.testTag("lv_form_validation_error"),
                )
            }
            if (state.formSubmitError != null) {
                Text(
                    text = state.formSubmitError,
                    style = textStyles.smallBold,
                    color = FiveHrPalette.Failed,
                    modifier = Modifier.testTag("lv_form_submit_error"),
                )
            }
        }
    }
}

@Composable
private fun LeaveDecisionDialog(
    item: LeaveRequestItem,
    note: String,
    errorMessage: String?,
    selfApprovalBlocked: Boolean,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onNoteChanged: (String) -> Unit,
    onApprove: () -> Unit,
    onReject: () -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles

    FiveHrBottomSheet(
        title = stringResource(R.string.lv_decision_dialog_title),
        onDismiss = onDismiss,
        footer = {
            if (!selfApprovalBlocked) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
                ) {
                    FiveProtoPillButton(
                        label = stringResource(R.string.lv_reject_cta),
                        onClick = onReject,
                        enabled = !isBusy,
                        variant = FiveProtoButtonVariant.Danger,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("lv_reject_cta"),
                    )
                    FiveProtoPillButton(
                        label = stringResource(R.string.lv_approve_cta),
                        onClick = onApprove,
                        enabled = !isBusy,
                        variant = FiveProtoButtonVariant.PrimaryBlack,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("lv_approve_cta"),
                    )
                }
            } else {
                FiveProtoPillButton(
                    label = stringResource(R.string.lv_close),
                    onClick = onDismiss,
                    variant = FiveProtoButtonVariant.MutedGrey,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("lv_decision_dialog"),
            verticalArrangement = Arrangement.spacedBy(spacing.Space3),
        ) {
            if (!item.employeeName.isNullOrBlank()) {
                Text(
                    text = item.employeeName,
                    style = textStyles.itemTitle,
                    color = FiveHrPalette.Ink,
                )
            }
            Text(
                text = "${item.fromDate} – ${item.toDate} • ${stringResource(R.string.lv_workdays_count, formatDays(item.workdays))}",
                style = textStyles.small,
                color = FiveHrPalette.TextQuiet,
            )
            if (selfApprovalBlocked) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(FiveHrPalette.AttentionTint)
                        .padding(spacing.Space3)
                        .testTag("lv_self_approval_blocked"),
                ) {
                    Text(
                        text = stringResource(R.string.lv_self_approval_blocked),
                        style = textStyles.smallBold,
                        color = FiveHrPalette.AttentionInk,
                    )
                }
            } else {
                FiveProtoField(
                    value = note,
                    onValueChange = onNoteChanged,
                    label = stringResource(R.string.lv_decision_note_label),
                    singleLine = false,
                    inputTestTag = "lv_decision_note",
                )
            }
            if (errorMessage != null && !selfApprovalBlocked) {
                Text(
                    text = errorMessage,
                    style = textStyles.smallBold,
                    color = FiveHrPalette.Failed,
                )
            }
        }
    }
}

@Composable
private fun LeaveLoadingCard() {
    LeaveCard(modifier = Modifier.testTag("lv_loading")) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(FiveHrTheme.spacing.Space3),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
                color = FiveHrPalette.Brand,
            )
            Text(
                text = stringResource(R.string.lv_loading),
                style = FiveHrTheme.textStyles.body,
                color = FiveHrPalette.TextQuiet,
            )
        }
    }
}

@Composable
private fun LeaveErrorCard(
    message: String,
    onRetry: () -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    LeaveCard(modifier = Modifier.testTag("lv_error")) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.Space3)) {
            Text(
                text = stringResource(R.string.lv_error_title),
                style = FiveHrTheme.textStyles.itemTitle,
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
                    .heightIn(min = spacing.MinTouchTarget)
                    .testTag("lv_retry_button"),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = FiveHrPalette.Brand,
                    contentColor = FiveHrPalette.Surface,
                ),
            ) {
                Text(
                    text = stringResource(R.string.lv_retry),
                    style = FiveHrTheme.textStyles.buttonLabelDense,
                )
            }
        }
    }
}

@Composable
private fun LeaveCard(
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

private fun formatDays(value: Double): String =
    if (value % 1.0 == 0.0) {
        value.toInt().toString()
    } else {
        String.format(Locale.US, "%.1f", value)
    }
