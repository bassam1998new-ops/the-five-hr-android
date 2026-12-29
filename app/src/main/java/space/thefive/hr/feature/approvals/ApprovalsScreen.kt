package space.thefive.hr.feature.approvals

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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import space.thefive.hr.R
import space.thefive.hr.core.network.ApprovalQueueItem
import space.thefive.hr.core.ui.RequestAccessDialog
import space.thefive.hr.ui.components.FiveGlyph
import space.thefive.hr.ui.components.FiveHrAvatar
import space.thefive.hr.ui.components.FiveHrBlueRingMedallion
import space.thefive.hr.ui.components.FiveHrBottomSheet
import space.thefive.hr.ui.components.FiveHrDinaRowPortrait
import space.thefive.hr.ui.components.FiveHrModalContent
import space.thefive.hr.ui.components.FiveHrStatusMark
import space.thefive.hr.ui.components.FiveHrIconBackButton
import space.thefive.hr.ui.components.FiveProtoButtonVariant
import space.thefive.hr.ui.components.FiveProtoField
import space.thefive.hr.ui.components.FiveProtoPillButton
import space.thefive.hr.ui.components.FiveTextRules
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrPalette
import space.thefive.hr.ui.theme.FiveHrTheme
import java.util.Locale

/**
 * Slice 7 Unified Approvals Inbox & My Requests screen.
 *
 * Uses Settings V85 light-only tokens (`FiveHrPalette`, `FiveHrTheme`),
 * `fiveHrStringResource` for EN LTR & AR RTL parity with Latin digits `0-9`,
 * >= 56dp approval rows, >= 48dp controls, live detail re-validation,
 * and strict AI-001 stale-proposal protection (hides Confirm/Approve/Decline).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ApprovalsScreen(
    state: ApprovalsUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onSelectBucket: (ApprovalsBucket) -> Unit,
    onSelectKind: (ApprovalsKindFilter) -> Unit,
    onItemClick: (ApprovalQueueItem) -> Unit,
    onDismissDetail: () -> Unit,
    onDecisionNoteChanged: (String) -> Unit,
    onSubmitDecision: (String) -> Unit,
    onMarkReceiptChecked: () -> Unit,
    onOpenRequestAccessDialog: () -> Unit,
    onDismissRequestAccessDialog: () -> Unit,
    onSubmitAccessRequest: (String) -> Unit,
    onRefresh: (() -> Unit)? = null,
    onToggleBatchMode: () -> Unit = {},
    onToggleBatchItem: (String) -> Unit = {},
    onApproveSelectedBatch: () -> Unit = {},
    onOpenRelatedSection: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    var openDeclineReasonOnDetail by remember { mutableStateOf(false) }

    PullToRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = { onRefresh?.invoke() ?: onRetry() },
        modifier = modifier
            .fillMaxSize()
            .background(FiveHrPalette.Page)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("appr_pull_refresh"),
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
                    description = stringResource(R.string.appr_back),
                    modifier = Modifier.testTag("appr_back"),
                )
                Text(
                    text = stringResource(R.string.appr_title),
                    style = textStyles.sectionTitle,
                    color = FiveHrPalette.Ink,
                    modifier = Modifier.testTag("appr_title"),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val canBatch = state.selectedBucket == ApprovalsBucket.NeedsYou &&
                        state.batchEligibleItems.size >= 2 &&
                        !state.isLoading &&
                        state.errorMessage == null &&
                        !state.isDenied
                    if (canBatch || state.isBatchMode) {
                        TextButton(
                            onClick = onToggleBatchMode,
                            modifier = Modifier.testTag("appr_batch_toggle"),
                        ) {
                            Text(
                                text = stringResource(
                                    if (state.isBatchMode) R.string.v13_appr_cancel_select else R.string.v13_appr_select,
                                ),
                                style = textStyles.smallBold,
                                color = FiveHrPalette.Brand,
                            )
                        }
                    } else if (state.pendingCount > 0) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(FiveHrPalette.AttentionTint)
                                .padding(horizontal = spacing.Space2, vertical = spacing.Space1)
                                .testTag("appr_pending_badge"),
                        ) {
                            Text(
                                text = stringResource(R.string.appr_pending_count, state.pendingCount),
                                style = textStyles.smallBold,
                                color = FiveHrPalette.AttentionInk,
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.size(spacing.MinTouchTarget))
                    }
                }
            }

            // Segmented bucket switcher
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("appr_bucket_switcher"),
                shape = RoundedCornerShape(12.dp),
                color = FiveHrPalette.Surface,
                border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(spacing.Space1),
                    horizontalArrangement = Arrangement.spacedBy(spacing.Space1),
                ) {
                    ApprovalsBucketTab(
                        label = stringResource(R.string.appr_bucket_needs_you),
                        selected = state.selectedBucket == ApprovalsBucket.NeedsYou,
                        testTag = "appr_bucket_needs_you",
                        onClick = { onSelectBucket(ApprovalsBucket.NeedsYou) },
                        modifier = Modifier.weight(1f),
                    )
                    ApprovalsBucketTab(
                        label = stringResource(R.string.appr_bucket_waiting),
                        selected = state.selectedBucket == ApprovalsBucket.Waiting,
                        testTag = "appr_bucket_waiting",
                        onClick = { onSelectBucket(ApprovalsBucket.Waiting) },
                        modifier = Modifier.weight(1f),
                    )
                    ApprovalsBucketTab(
                        label = stringResource(R.string.appr_bucket_resolved),
                        selected = state.selectedBucket == ApprovalsBucket.Resolved,
                        testTag = "appr_bucket_resolved",
                        onClick = { onSelectBucket(ApprovalsBucket.Resolved) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // Horizontal category filter chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .testTag("appr_kind_filters"),
                horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
            ) {
                ApprovalsKindFilter.entries.forEach { kindFilter ->
                    ApprovalsFilterChip(
                        label = kindFilterLabel(kindFilter),
                        selected = state.selectedKind == kindFilter,
                        testTag = "appr_kind_${kindFilter.name.lowercase(Locale.US)}",
                        onClick = { onSelectKind(kindFilter) },
                    )
                }
            }

            // Partial-failure amber notice banner
            if (state.notices.isNotEmpty() && !state.isLoading && state.errorMessage == null && !state.isDenied) {
                ApprovalsPartialBanner(
                    notices = state.notices,
                    onRetry = onRetry,
                )
            }

            // Main state body
            when {
                state.isLoading -> ApprovalsLoadingCard()
                state.errorMessage != null -> ApprovalsErrorCard(
                    message = state.errorMessage,
                    onRetry = onRetry,
                )
                state.isDenied -> ApprovalsDeniedCard(
                    onRequestAccess = onOpenRequestAccessDialog,
                )
                state.filteredItems.isEmpty() -> ApprovalsZeroCard()
                else -> {
                    if (state.isBatchMode) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("appr_batch_banner"),
                            shape = RoundedCornerShape(14.dp),
                            color = FiveHrPalette.BrandTint,
                            border = BorderStroke(1.dp, FiveHrPalette.Brand.copy(alpha = 0.25f)),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.v13_appr_batch_title),
                                    style = textStyles.itemTitle,
                                    color = FiveHrPalette.Ink,
                                )
                                Text(
                                    text = stringResource(R.string.v13_appr_batch_note),
                                    style = textStyles.small,
                                    color = FiveHrPalette.TextQuiet,
                                )
                            }
                        }
                    }

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("appr_list"),
                        shape = RoundedCornerShape(16.dp),
                        color = FiveHrPalette.Surface,
                        shadowElevation = FiveHrTheme.elevation.Card,
                        border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            state.filteredItems.forEachIndexed { index, item ->
                                if (index > 0) {
                                    HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                                }
                                val eligibleForBatch = ApprovalsUiState.isBatchEligible(item)
                                val swipeAllowed = !state.isBatchMode &&
                                    state.selectedBucket == ApprovalsBucket.NeedsYou &&
                                    !item.isStale &&
                                    item.canDecide
                                if (swipeAllowed) {
                                    val dismissState = rememberSwipeToDismissBoxState(
                                        confirmValueChange = { value ->
                                            when (value) {
                                                SwipeToDismissBoxValue.StartToEnd -> {
                                                    openDeclineReasonOnDetail = false
                                                    onItemClick(item)
                                                }
                                                SwipeToDismissBoxValue.EndToStart -> {
                                                    openDeclineReasonOnDetail = true
                                                    onItemClick(item)
                                                }
                                                SwipeToDismissBoxValue.Settled -> Unit
                                            }
                                            false // Always bounce back after opening live-validated detail (AI-001)
                                        },
                                    )
                                    SwipeToDismissBox(
                                        state = dismissState,
                                        backgroundContent = {
                                            val isApproveSwipe = dismissState.dismissDirection == SwipeToDismissBoxValue.StartToEnd
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .background(
                                                        if (isApproveSwipe) FiveHrPalette.DoneTint else FiveHrPalette.FailedTint,
                                                    )
                                                    .padding(horizontal = 20.dp),
                                                contentAlignment = if (isApproveSwipe) Alignment.CenterStart else Alignment.CenterEnd,
                                            ) {
                                                Text(
                                                    text = stringResource(
                                                        if (isApproveSwipe) R.string.v13_appr_swipe_approve else R.string.v13_appr_swipe_decline,
                                                    ),
                                                    style = textStyles.smallBold,
                                                    color = if (isApproveSwipe) FiveHrPalette.Done else FiveHrPalette.Failed,
                                                )
                                            }
                                        },
                                    ) {
                                        ApprovalQueueRow(
                                            item = item,
                                            isBatchMode = false,
                                            isBatchEligible = eligibleForBatch,
                                            isBatchSelected = false,
                                            onClick = {
                                                openDeclineReasonOnDetail = false
                                                onItemClick(item)
                                            },
                                        )
                                    }
                                } else {
                                    ApprovalQueueRow(
                                        item = item,
                                        isBatchMode = state.isBatchMode,
                                        isBatchEligible = eligibleForBatch,
                                        isBatchSelected = item.id in state.selectedBatchIds,
                                        onClick = {
                                            if (state.isBatchMode && eligibleForBatch) {
                                                onToggleBatchItem(item.id)
                                            } else {
                                                openDeclineReasonOnDetail = false
                                                onItemClick(item)
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }

                    if (state.isBatchMode) {
                        FiveProtoPillButton(
                            label = stringResource(R.string.v13_appr_batch_cta, state.selectedBatchIds.size),
                            onClick = onApproveSelectedBatch,
                            enabled = state.selectedBatchIds.isNotEmpty() && !state.isBusy,
                            variant = FiveProtoButtonVariant.PrimaryBlack,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("appr_batch_approve_cta"),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(spacing.Space4))
        }
    }

    // Detail modal dialog
    val detail = state.selectedDetail
    if (detail != null) {
        ApprovalDetailDialog(
            item = detail,
            isDetailLoading = state.isDetailLoading,
            isDetailValidated = state.isDetailValidated,
            isBusy = state.isBusy,
            decisionNote = state.decisionNote,
            detailError = state.detailError,
            startWithDeclinePicker = openDeclineReasonOnDetail,
            onDismiss = {
                openDeclineReasonOnDetail = false
                onDismissDetail()
            },
            onRetryValidation = { onItemClick(detail) },
            onNoteChanged = onDecisionNoteChanged,
            onSubmitDecision = { decision ->
                openDeclineReasonOnDetail = false
                onSubmitDecision(decision)
            },
            onMarkReceiptChecked = onMarkReceiptChecked,
            onOpenRelatedSection = onOpenRelatedSection,
        )
    }

    // Shared RequestAccessDialog on 403
    if (state.showRequestAccessDialog) {
        RequestAccessDialog(
            sectionTitle = stringResource(R.string.appr_title),
            grantorCount = state.grantorCount,
            isPending = state.accessRequestPending,
            isSubmitting = state.isSubmittingAccessRequest,
            onDismiss = onDismissRequestAccessDialog,
            onSubmit = onSubmitAccessRequest,
        )
    }
}

@Composable
private fun ApprovalsBucketTab(
    label: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val textStyles = FiveHrTheme.textStyles
    Box(
        modifier = modifier
            .heightIn(min = FiveHrTheme.spacing.MinTouchTarget)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) FiveHrPalette.Brand else FiveHrPalette.Surface)
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = FiveHrTheme.spacing.Space2, vertical = FiveHrTheme.spacing.Space2)
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = textStyles.buttonLabelDense,
            color = if (selected) FiveHrPalette.Surface else FiveHrPalette.Ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ApprovalsFilterChip(
    label: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    val textStyles = FiveHrTheme.textStyles
    Surface(
        modifier = Modifier
            .heightIn(min = FiveHrTheme.spacing.MinTouchTarget)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(10.dp),
        color = if (selected) FiveHrPalette.BrandTint else FiveHrPalette.Surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) FiveHrPalette.Brand else FiveHrPalette.Line,
        ),
    ) {
        Box(
            modifier = Modifier.padding(
                horizontal = FiveHrTheme.spacing.Space3,
                vertical = FiveHrTheme.spacing.Space2,
            ),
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
private fun ApprovalsPartialBanner(
    notices: List<String>,
    onRetry: () -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("appr_partial_banner")
            .semantics { liveRegion = LiveRegionMode.Polite },
        shape = RoundedCornerShape(12.dp),
        color = FiveHrPalette.AttentionTint,
        border = BorderStroke(1.dp, FiveHrPalette.AttentionInk.copy(alpha = 0.25f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.Space3, vertical = spacing.Space2),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = stringResource(R.string.appr_partial_banner),
                    style = textStyles.smallBold,
                    color = FiveHrPalette.AttentionInk,
                )
                Text(
                    text = notices.joinToString(" • "),
                    style = textStyles.small,
                    color = FiveHrPalette.AttentionInk,
                )
            }
            TextButton(
                onClick = onRetry,
                modifier = Modifier
                    .heightIn(min = spacing.MinTouchTarget)
                    .testTag("appr_partial_retry"),
            ) {
                Text(
                    text = stringResource(R.string.appr_retry),
                    style = textStyles.buttonLabelDense,
                    color = FiveHrPalette.AttentionInk,
                )
            }
        }
    }
}

@Composable
private fun ApprovalQueueRow(
    item: ApprovalQueueItem,
    isBatchMode: Boolean = false,
    isBatchEligible: Boolean = false,
    isBatchSelected: Boolean = false,
    onClick: () -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    val isDina = item.kind.equals("dina", ignoreCase = true)
    val isResolved = item.bucket.equals(ApprovalsBucket.Resolved.apiValue, ignoreCase = true)

    val shortWhen = FiveTextRules.formatShortWhen(item.raisedAt)
    val metadataParts = buildList {
        add(kindBadgeLabel(item.kind))
        item.requesterName?.takeIf { it.isNotBlank() }?.let { add(it) }
        shortWhen.takeIf { it.isNotBlank() }?.let { add(it) }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(FiveHrPalette.Surface)
            .heightIn(min = 56.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = spacing.RowPaddingHorizontal, vertical = spacing.Space3)
            .testTag("appr_item_${item.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.Space3),
    ) {
        if (isBatchMode) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            !isBatchEligible -> FiveHrPalette.ProtoMutedSurface
                            isBatchSelected -> FiveHrPalette.Brand
                            else -> FiveHrPalette.Surface
                        },
                    )
                    .then(
                        if (!isBatchSelected) {
                            Modifier.clip(CircleShape)
                        } else {
                            Modifier
                        },
                    )
                    .testTag("appr_batch_check_${item.id}"),
                contentAlignment = Alignment.Center,
            ) {
                if (isBatchSelected) {
                    FiveGlyph("check", Modifier.size(14.dp), Color.White)
                } else if (!isBatchEligible) {
                    FiveGlyph("lock", Modifier.size(12.dp), FiveHrPalette.TextQuiet)
                }
            }
        }
        if (isDina) {
            FiveHrDinaRowPortrait()
        } else {
            val avatarSeed = item.requesterName?.takeIf { it.isNotBlank() } ?: kindBadgeLabel(item.kind)
            FiveHrAvatar(name = avatarSeed, size = 36.dp)
        }

        val kindLabel = kindBadgeLabel(item.kind)
        val displayTitle = item.title.takeIf { it.isNotBlank() }
            ?: item.detail?.takeIf { it.isNotBlank() }
            ?: item.requesterName?.takeIf { it.isNotBlank() }?.let { "$it • $kindLabel" }
            ?: item.number?.takeIf { it.isNotBlank() }?.let { "$kindLabel #$it" }
            ?: kindLabel

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = displayTitle,
                style = textStyles.itemTitle,
                color = FiveHrPalette.Ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = metadataParts.joinToString(" • "),
                style = textStyles.small.copy(textDirection = TextDirection.Content),
                color = FiveHrPalette.TextQuiet,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
        ) {
            if (item.isStale) {
                ApprovalStatusPill(
                    status = "stale",
                    isStale = true,
                    modifier = Modifier.testTag("appr_stale_badge_${item.id}"),
                )
            } else {
                FiveHrStatusMark(done = isResolved)
            }
            FiveGlyph(
                name = "chevron",
                modifier = Modifier.size(18.dp),
                tint = FiveHrPalette.TextQuiet,
            )
        }
    }
}

@Composable
private fun ApprovalDetailDialog(
    item: ApprovalQueueItem,
    isDetailLoading: Boolean,
    isDetailValidated: Boolean,
    isBusy: Boolean,
    decisionNote: String,
    detailError: String?,
    startWithDeclinePicker: Boolean = false,
    onDismiss: () -> Unit,
    onRetryValidation: () -> Unit,
    onNoteChanged: (String) -> Unit,
    onSubmitDecision: (String) -> Unit,
    onMarkReceiptChecked: () -> Unit,
    onOpenRelatedSection: ((String) -> Unit)? = null,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    val isDina = item.kind.equals("dina", ignoreCase = true)
    val isResolved = item.bucket.equals(ApprovalsBucket.Resolved.apiValue, ignoreCase = true)
    val isActionable = isDetailValidated && !item.isStale && item.canDecide && !isResolved
    var showDeclineReasons by remember(item.id, startWithDeclinePicker) {
        mutableStateOf(startWithDeclinePicker)
    }
    val presetReasons = listOf(
        stringResource(R.string.v13_appr_decline_reason_busy),
        stringResource(R.string.v13_appr_decline_reason_coverage),
        stringResource(R.string.v13_appr_decline_reason_details),
        stringResource(R.string.v13_appr_decline_reason_policy),
    )

    FiveHrBottomSheet(
        title = item.title,
        onDismiss = onDismiss,
        modifier = Modifier.testTag("appr_detail_dialog"),
        footer = {
            if (!isDetailValidated && !isDetailLoading && !item.isStale && item.canDecide && !isResolved) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
                ) {
                    FiveProtoPillButton(
                        label = stringResource(R.string.appr_close),
                        onClick = onDismiss,
                        variant = FiveProtoButtonVariant.MutedGrey,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("appr_close_cta"),
                    )
                    FiveProtoPillButton(
                        label = stringResource(R.string.appr_retry),
                        onClick = onRetryValidation,
                        enabled = !isBusy,
                        variant = FiveProtoButtonVariant.BrandBlue,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("appr_retry_detail_cta"),
                    )
                }
            } else if (isActionable) {
                if (item.requiresManualCheck) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
                    ) {
                        FiveProtoPillButton(
                            label = stringResource(R.string.appr_close),
                            onClick = onDismiss,
                            variant = FiveProtoButtonVariant.MutedGrey,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("appr_close_cta"),
                        )
                        FiveProtoPillButton(
                            label = stringResource(R.string.appr_manual_check_cta),
                            onClick = onMarkReceiptChecked,
                            enabled = !isBusy && !isDetailLoading,
                            variant = FiveProtoButtonVariant.PrimaryBlack,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("appr_manual_check_cta"),
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(spacing.Space2),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
                        ) {
                            FiveProtoPillButton(
                                label = stringResource(R.string.appr_decline_cta),
                                onClick = { onSubmitDecision("declined") },
                                enabled = !isBusy && !isDetailLoading,
                                variant = FiveProtoButtonVariant.Danger,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("appr_decline_cta"),
                            )
                            FiveProtoPillButton(
                                label = stringResource(
                                    if (isDina) R.string.appr_confirm_cta else R.string.appr_approve_cta,
                                ),
                                onClick = {
                                    onSubmitDecision(if (isDina) "confirmed" else "approved")
                                },
                                enabled = !isBusy && !isDetailLoading,
                                variant = FiveProtoButtonVariant.PrimaryBlack,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("appr_confirm_cta"),
                            )
                        }
                        FiveProtoPillButton(
                            label = stringResource(R.string.appr_close),
                            onClick = onDismiss,
                            variant = FiveProtoButtonVariant.MutedGrey,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("appr_close_cta"),
                        )
                    }
                }
            } else {
                FiveProtoPillButton(
                    label = stringResource(R.string.appr_close),
                    onClick = onDismiss,
                    variant = FiveProtoButtonVariant.MutedGrey,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("appr_close_cta"),
                )
            }
        },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(spacing.Space2),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(FiveHrPalette.BrandTint)
                        .padding(horizontal = spacing.Space2, vertical = 2.dp),
                ) {
                    Text(
                        text = kindBadgeLabel(item.kind),
                        style = textStyles.smallBold,
                        color = FiveHrPalette.Brand,
                    )
                }
                ApprovalStatusPill(status = item.status, isStale = item.isStale)
            }

            if (detailError != null) {
                if (detailError == ApprovalsUiState.CONFLICT_MARKER) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { liveRegion = LiveRegionMode.Polite }
                            .testTag("appr_detail_error"),
                        shape = RoundedCornerShape(12.dp),
                        color = FiveHrPalette.AttentionTint,
                        border = BorderStroke(1.dp, FiveHrPalette.AttentionInk.copy(alpha = 0.25f)),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.v13_appr_answered_first_title),
                                style = textStyles.smallBold,
                                color = FiveHrPalette.AttentionInk,
                            )
                            Text(
                                text = stringResource(R.string.v13_appr_answered_first_body),
                                style = textStyles.small,
                                color = FiveHrPalette.AttentionInk,
                            )
                        }
                    }
                } else {
                    Text(
                        text = detailError,
                        style = textStyles.smallBold,
                        color = FiveHrPalette.Failed,
                        modifier = Modifier
                            .semantics { liveRegion = LiveRegionMode.Polite }
                            .testTag("appr_detail_error"),
                    )
                }
            } else if (!isDetailValidated && !isDetailLoading && !item.isStale && item.canDecide && !isResolved) {
                Text(
                    text = stringResource(R.string.appr_detail_unvalidated),
                    style = textStyles.smallBold,
                    color = FiveHrPalette.AttentionInk,
                    modifier = Modifier
                        .semantics { liveRegion = LiveRegionMode.Polite }
                        .testTag("appr_detail_unvalidated"),
                )
            }

            if (isDetailLoading) {
                Row(
                    modifier = Modifier.testTag("appr_detail_loading"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = FiveHrPalette.Brand,
                    )
                    Text(
                        text = stringResource(R.string.appr_detail_loading),
                        style = textStyles.small,
                        color = FiveHrPalette.TextQuiet,
                    )
                }
            }

            val meta = listOfNotNull(
                item.requesterName?.takeIf { it.isNotBlank() },
                item.number?.takeIf { it.isNotBlank() },
                FiveTextRules.formatShortWhen(item.raisedAt).takeIf { it.isNotBlank() },
            ).joinToString(" • ")
            if (meta.isNotEmpty()) {
                Text(
                    text = meta,
                    style = textStyles.small.copy(textDirection = TextDirection.Content),
                    color = FiveHrPalette.TextQuiet,
                )
            }

            item.detail?.takeIf { it.isNotBlank() }?.let { detailText ->
                Text(
                    text = detailText,
                    style = textStyles.body,
                    color = FiveHrPalette.Ink,
                )
            }

            item.reason?.takeIf { it.isNotBlank() }?.let { reasonText ->
                Text(
                    text = "${stringResource(R.string.appr_detail_reason_label)}: $reasonText",
                    style = textStyles.small,
                    color = FiveHrPalette.Ink,
                )
            }

            if (!item.beforeSummary.isNullOrBlank() || !item.afterSummary.isNullOrBlank()) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("appr_detail_diff"),
                    shape = RoundedCornerShape(12.dp),
                    color = FiveHrPalette.Group,
                    border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(spacing.Space3),
                        verticalArrangement = Arrangement.spacedBy(spacing.Space2),
                    ) {
                        Text(
                            text = stringResource(R.string.appr_diff_heading),
                            style = textStyles.smallBold,
                            color = FiveHrPalette.Ink,
                        )
                        item.beforeSummary?.takeIf { it.isNotBlank() }?.let { before ->
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = stringResource(R.string.appr_diff_before),
                                    style = textStyles.smallBold,
                                    color = FiveHrPalette.TextQuiet,
                                )
                                Text(
                                    text = before,
                                    style = textStyles.small,
                                    color = FiveHrPalette.Ink,
                                )
                            }
                        }
                        item.afterSummary?.takeIf { it.isNotBlank() }?.let { after ->
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = stringResource(R.string.appr_diff_after),
                                    style = textStyles.smallBold,
                                    color = FiveHrPalette.Brand,
                                )
                                Text(
                                    text = after,
                                    style = textStyles.smallBold,
                                    color = FiveHrPalette.Ink,
                                )
                            }
                        }
                    }
                }
            }

            if (item.isStale) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(FiveHrPalette.AttentionTint)
                        .padding(spacing.Space3)
                        .semantics { liveRegion = LiveRegionMode.Polite }
                        .testTag("appr_detail_stale_warning"),
                ) {
                    Text(
                        text = stringResource(R.string.appr_stale_warning),
                        style = textStyles.smallBold,
                        color = FiveHrPalette.AttentionInk,
                    )
                }
            } else if (isActionable) {
                // Quick preset decline reason chips (`home.js` / `appr`)
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (showDeclineReasons) {
                        Text(
                            text = stringResource(R.string.v13_appr_decline_reason_title),
                            style = textStyles.smallBold,
                            color = FiveHrPalette.Ink,
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .testTag("appr_decline_preset_chips"),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        presetReasons.forEachIndexed { idx, preset ->
                            val selected = decisionNote.trim() == preset
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable(enabled = !isBusy) { onNoteChanged(preset) }
                                    .testTag("appr_decline_preset_$idx"),
                                shape = RoundedCornerShape(16.dp),
                                color = if (selected) FiveHrPalette.BrandTint else FiveHrPalette.ProtoMutedSurface,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) FiveHrPalette.Brand else FiveHrPalette.Line,
                                ),
                            ) {
                                Text(
                                    text = preset,
                                    style = textStyles.small,
                                    color = if (selected) FiveHrPalette.Brand else FiveHrPalette.Ink,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                    FiveProtoField(
                        value = decisionNote,
                        onValueChange = onNoteChanged,
                        label = stringResource(R.string.appr_note_label),
                        helperText = "${decisionNote.length}/${ApprovalsUiState.MAX_NOTE_LENGTH}",
                        singleLine = false,
                        enabled = !isBusy,
                        inputTestTag = "appr_decision_note",
                    )
                }
            }

            if (onOpenRelatedSection != null && item.kind.lowercase(Locale.US) in setOf("leave", "attendance", "payroll")) {
                TextButton(
                    onClick = {
                        onDismiss()
                        onOpenRelatedSection(item.kind.lowercase(Locale.US))
                    },
                    modifier = Modifier.testTag("appr_open_related_section"),
                ) {
                    Text(
                        text = stringResource(R.string.v13_appr_open_related, kindBadgeLabel(item.kind)),
                        style = textStyles.smallBold,
                        color = FiveHrPalette.Brand,
                    )
                }
            }
        }
    }
}

@Composable
private fun ApprovalStatusPill(
    status: String,
    isStale: Boolean,
    modifier: Modifier = Modifier,
) {
    val textStyles = FiveHrTheme.textStyles
    val normalized = status.trim().lowercase(Locale.US)
    val (bg, fg, label) = when {
        isStale -> Triple(
            FiveHrPalette.AttentionTint,
            FiveHrPalette.AttentionInk,
            stringResource(R.string.appr_status_stale),
        )
        normalized == "approved" -> Triple(
            FiveHrPalette.BrandTint,
            FiveHrPalette.Brand,
            stringResource(R.string.appr_status_approved),
        )
        normalized == "confirmed" -> Triple(
            FiveHrPalette.BrandTint,
            FiveHrPalette.Brand,
            stringResource(R.string.appr_status_confirmed),
        )
        normalized == "checked" -> Triple(
            FiveHrPalette.BrandTint,
            FiveHrPalette.Brand,
            stringResource(R.string.appr_status_checked),
        )
        normalized == "declined" || normalized == "rejected" -> Triple(
            FiveHrPalette.FailedTint,
            FiveHrPalette.Failed,
            stringResource(R.string.appr_status_declined),
        )
        else -> Triple(
            FiveHrPalette.AttentionTint,
            FiveHrPalette.AttentionInk,
            stringResource(R.string.appr_status_pending),
        )
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .padding(horizontal = FiveHrTheme.spacing.Space2, vertical = 2.dp),
    ) {
        Text(
            text = label,
            style = textStyles.smallBold,
            color = fg,
        )
    }
}

@Composable
private fun kindFilterLabel(filter: ApprovalsKindFilter): String = when (filter) {
    ApprovalsKindFilter.All -> stringResource(R.string.appr_kind_all)
    ApprovalsKindFilter.Leave -> stringResource(R.string.appr_kind_leave)
    ApprovalsKindFilter.Attendance -> stringResource(R.string.appr_kind_attendance)
    ApprovalsKindFilter.Dina -> stringResource(R.string.appr_kind_dina)
    ApprovalsKindFilter.Access -> stringResource(R.string.appr_kind_access)
    ApprovalsKindFilter.Payroll -> stringResource(R.string.appr_kind_payroll)
}

@Composable
private fun kindBadgeLabel(kind: String): String = when (kind.trim().lowercase(Locale.US)) {
    "leave" -> stringResource(R.string.appr_kind_leave)
    "attendance" -> stringResource(R.string.appr_kind_attendance)
    "dina" -> stringResource(R.string.appr_kind_dina)
    "access" -> stringResource(R.string.appr_kind_access)
    "payroll" -> stringResource(R.string.appr_kind_payroll)
    else -> kind
}

@Composable
private fun ApprovalsLoadingCard() {
    ApprovalsCard(modifier = Modifier.testTag("appr_loading")) {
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
                text = stringResource(R.string.appr_loading),
                style = FiveHrTheme.textStyles.body,
                color = FiveHrPalette.TextQuiet,
            )
        }
    }
}

@Composable
private fun ApprovalsErrorCard(
    message: String,
    onRetry: () -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    ApprovalsCard(modifier = Modifier.testTag("appr_error")) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(spacing.Space3),
        ) {
            FiveHrBlueRingMedallion(glyph = "alert", isError = true, size = 76.dp)
            Text(
                text = stringResource(R.string.appr_error_title),
                style = FiveHrTheme.textStyles.itemTitle,
                color = FiveHrPalette.Failed,
                textAlign = TextAlign.Center,
            )
            Text(
                text = message,
                style = FiveHrTheme.textStyles.body,
                color = FiveHrPalette.TextQuiet,
                textAlign = TextAlign.Center,
            )
            Button(
                onClick = onRetry,
                modifier = Modifier
                    .heightIn(min = spacing.MinTouchTarget)
                    .testTag("appr_retry_button"),
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = FiveHrPalette.Brand,
                    contentColor = FiveHrPalette.Surface,
                ),
            ) {
                Text(
                    text = stringResource(R.string.appr_retry),
                    style = FiveHrTheme.textStyles.buttonLabelDense,
                )
            }
        }
    }
}

@Composable
private fun ApprovalsDeniedCard(
    onRequestAccess: () -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    ApprovalsCard(modifier = Modifier.testTag("appr_denied_card")) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(spacing.Space3),
        ) {
            FiveHrBlueRingMedallion(glyph = "lock", size = 76.dp)
            Text(
                text = stringResource(R.string.appr_denied_title),
                style = FiveHrTheme.textStyles.itemTitle,
                color = FiveHrPalette.Ink,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.appr_denied_body),
                style = FiveHrTheme.textStyles.body,
                color = FiveHrPalette.TextQuiet,
                textAlign = TextAlign.Center,
            )
            Button(
                onClick = onRequestAccess,
                modifier = Modifier
                    .heightIn(min = spacing.MinTouchTarget)
                    .testTag("appr_request_access_cta"),
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = FiveHrPalette.Brand,
                    contentColor = FiveHrPalette.Surface,
                ),
            ) {
                Text(
                    text = stringResource(R.string.appr_request_access_cta),
                    style = FiveHrTheme.textStyles.buttonLabelDense,
                )
            }
        }
    }
}

@Composable
private fun ApprovalsZeroCard() {
    val spacing = FiveHrTheme.spacing
    ApprovalsCard(modifier = Modifier.testTag("appr_zero_state")) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(spacing.Space2),
        ) {
            FiveHrBlueRingMedallion(glyph = "check", size = 76.dp)
            Text(
                text = stringResource(R.string.appr_zero_title),
                style = FiveHrTheme.textStyles.itemTitle,
                color = FiveHrPalette.Ink,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.appr_zero_body),
                style = FiveHrTheme.textStyles.body,
                color = FiveHrPalette.TextQuiet,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun ApprovalsCard(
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
