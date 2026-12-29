package space.thefive.hr.feature.hiring

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import space.thefive.hr.R
import space.thefive.hr.core.network.HiringCandidateItem
import space.thefive.hr.core.network.HiringCandidateNoteItem
import space.thefive.hr.core.network.HiringInterviewItem
import space.thefive.hr.core.network.HiringLinkItem
import space.thefive.hr.core.network.HiringRoleItem
import space.thefive.hr.core.network.HiringStageItem
import space.thefive.hr.core.network.isSafeHiringLinkUrl
import space.thefive.hr.core.ui.RequestAccessDialog
import space.thefive.hr.ui.components.FiveHrAvatar
import space.thefive.hr.ui.components.FiveHrIconButton
import space.thefive.hr.ui.components.FiveHrModalContent
import space.thefive.hr.ui.components.FiveHrSkeleton
import space.thefive.hr.ui.components.FiveHrIconBackButton
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrPalette
import space.thefive.hr.ui.theme.FiveHrTheme
import java.util.Locale

/**
 * Slice 9 Hiring screen:
 * Pipeline (stage filter chips, search, candidate detail, move stage with Undo, archive confirm),
 * Roles, Interviews, Links, Archive (restore), and 403 Request Access flow.
 *
 * Uses Settings V85 light-only tokens, tabular Latin digits (`0-9`) with LTR direction on numbers,
 * >= 48.dp touch targets, >= 56.dp candidate rows, and EN (LTR) + AR (RTL) parity.
 */
@Composable
fun HiringScreen(
    state: HiringUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onSelectTab: (HiringSectionTab) -> Unit,
    onSearchQueryChanged: (String) -> Unit,
    onSelectStage: (String?) -> Unit,
    onCandidateClick: (HiringCandidateItem) -> Unit,
    onDismissCandidate: () -> Unit,
    onOpenMoveStageSheet: () -> Unit,
    onDismissMoveStageSheet: () -> Unit,
    onMoveNoteChanged: (String) -> Unit,
    onMoveCandidateToStage: (candidate: HiringCandidateItem, targetStageKey: String, savedMessage: String) -> Unit,
    onRequestArchiveCandidate: (HiringCandidateItem) -> Unit,
    onDismissArchiveCandidate: () -> Unit,
    onArchiveReasonChanged: (String) -> Unit,
    onConfirmArchiveCandidate: (savedMessage: String) -> Unit,
    onRestoreCandidate: (candidate: HiringCandidateItem, savedMessage: String) -> Unit,
    onOpenExternalUrl: (String) -> Unit = {},
    onCopyLinkUrl: ((String) -> Unit)? = null,
    onOpenRequestAccessDialog: () -> Unit,
    onDismissRequestAccessDialog: () -> Unit,
    onSubmitAccessRequest: (String) -> Unit,
    onOpenAddCandidate: () -> Unit = {},
    onDismissAddCandidate: () -> Unit = {},
    onSubmitAddCandidate: (name: String, headline: String?, source: String?) -> Unit = { _, _, _ -> },
    onAddCandidateNote: (String) -> Unit = {},
    onOpenCandidateCv: () -> Unit = {},
    onCvUrlConsumed: () -> Unit = {},
    onDismissSharedCv: () -> Unit = {},
    onAttachSharedCvToSelectedCandidate: (attachedMessage: String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    val isArabic = LocalLayoutDirection.current == LayoutDirection.Rtl
    val clipboard = LocalClipboardManager.current

    LaunchedEffect(state.pendingCvUrl) {
        val url = state.pendingCvUrl ?: return@LaunchedEffect
        onOpenExternalUrl(url)
        onCvUrlConsumed()
    }

    val toastStageMoved = stringResource(R.string.hir_toast_stage_moved)
    val toastArchived = stringResource(R.string.hir_toast_archived)
    val toastRestored = stringResource(R.string.hir_toast_restored)
    val toastCvAttached = stringResource(R.string.v13_hir_cv_attached_toast)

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
                FiveHrIconBackButton(
                    onClick = onBack,
                    description = stringResource(R.string.hir_back),
                    modifier = Modifier.testTag("hir_back"),
                )
                Text(
                    text = stringResource(R.string.hir_title),
                    style = textStyles.sectionTitle,
                    color = FiveHrPalette.Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("hir_title"),
                )
                if (!state.isDenied) {
                    FiveHrIconButton(
                        glyph = "plus",
                        description = stringResource(R.string.v13_hir_add_candidate),
                        onClick = onOpenAddCandidate,
                        enabled = true,
                        modifier = Modifier.testTag("hir_add_candidate_cta"),
                    )
                } else {
                    Spacer(modifier = Modifier.size(spacing.MinTouchTarget))
                }
            }

            // Preserved shared CV banner (`ACTION_SEND` PDF/DOCX)
            val sharedCv = state.pendingSharedCv
            if (sharedCv != null && !state.isDenied) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("hir_shared_cv_banner"),
                    shape = RoundedCornerShape(14.dp),
                    color = FiveHrPalette.BrandTint,
                    border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Brand.copy(alpha = 0.25f)),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.v13_hir_shared_cv_title, sharedCv.fileName),
                                style = textStyles.smallBold,
                                color = FiveHrPalette.Brand,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = stringResource(R.string.v13_hir_shared_cv_hint),
                                style = textStyles.small,
                                color = FiveHrPalette.TextQuiet,
                            )
                        }
                        TextButton(
                            onClick = onDismissSharedCv,
                            modifier = Modifier
                                .heightIn(min = spacing.MinTouchTarget)
                                .testTag("hir_shared_cv_dismiss"),
                        ) {
                            Text(
                                text = stringResource(R.string.hir_cancel),
                                style = textStyles.smallBold,
                                color = FiveHrPalette.Brand,
                            )
                        }
                    }
                }
            }

            // Horizontal section switcher
            HiringSectionTabBar(
                activeTab = state.activeTab,
                onSelectTab = onSelectTab,
            )

            // Search input on Pipeline and Archive tabs
            val showSearch = !state.isDenied &&
                (state.activeTab == HiringSectionTab.Pipeline || state.activeTab == HiringSectionTab.Archive)
            if (showSearch) {
                OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = onSearchQueryChanged,
                    singleLine = true,
                    placeholder = {
                        Text(
                            text = stringResource(R.string.hir_search_placeholder),
                            style = textStyles.small,
                            color = FiveHrPalette.TextQuiet,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = FiveHrPalette.Brand,
                        unfocusedBorderColor = FiveHrPalette.LineStrong,
                        focusedContainerColor = FiveHrPalette.Surface,
                        unfocusedContainerColor = FiveHrPalette.Surface,
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = spacing.FieldHeight)
                        .testTag("hir_search_input"),
                )
            }

            if (!state.errorMessage.isNullOrBlank() &&
                !state.isLoading &&
                !state.isTabLoading &&
                !state.isDenied &&
                hasActiveTabData(state)
            ) {
                HiringInlineErrorBanner(
                    message = resolveHiringErrorText(state.errorMessage),
                )
            }

            when {
                state.isLoading || state.isTabLoading -> HiringLoadingCard()
                state.isDenied -> HiringDeniedCard(onRequestAccess = onOpenRequestAccessDialog)
                state.errorMessage != null && !hasActiveTabData(state) -> HiringErrorCard(
                    message = resolveHiringErrorText(state.errorMessage),
                    onRetry = onRetry,
                )
                else -> when (state.activeTab) {
                    HiringSectionTab.Pipeline -> PipelineTabContent(
                        state = state,
                        isArabic = isArabic,
                        onSelectStage = onSelectStage,
                        onCandidateClick = onCandidateClick,
                    )
                    HiringSectionTab.Roles -> RolesTabContent(
                        roles = state.roles,
                        onOpenExternalUrl = onOpenExternalUrl,
                    )
                    HiringSectionTab.Interviews -> InterviewsTabContent(
                        interviews = state.interviews,
                        onOpenExternalUrl = onOpenExternalUrl,
                    )
                    HiringSectionTab.Links -> LinksTabContent(
                        links = state.links,
                        onOpenExternalUrl = onOpenExternalUrl,
                        onCopyUrl = { url ->
                            if (onCopyLinkUrl != null) {
                                onCopyLinkUrl(url)
                            } else {
                                clipboard.setText(AnnotatedString(url))
                            }
                        },
                    )
                    HiringSectionTab.Archive -> ArchiveTabContent(
                        candidates = state.filteredArchivedCandidates,
                        isBusy = state.isBusy,
                        onRestoreCandidate = { candidate ->
                            onRestoreCandidate(candidate, toastRestored)
                        },
                    )
                }
            }

            Spacer(modifier = Modifier.height(spacing.Space4))
        }
    }

    val selectedCandidate = state.selectedCandidate
    if (selectedCandidate != null) {
        CandidateDetailDialog(
            candidate = selectedCandidate,
            stages = state.stages,
            availableTargets = state.availableMoveTargets(selectedCandidate),
            teamNotes = state.candidateNotes,
            offerStatusText = state.offerStatusText,
            isSavingNote = state.isSavingNote,
            isOpeningCv = state.isOpeningCv,
            pendingSharedCv = state.pendingSharedCv,
            isUploadingCv = state.isUploadingCv,
            isCheckingCvRights = state.isCheckingCvRights,
            canUploadCv = state.selectedCandidateCanUploadCv,
            cvRightsChecked = state.selectedCandidateCvRightsChecked,
            showMoveStageSheet = state.showMoveStageSheet,
            moveNote = state.moveNote,
            actionErrorText = state.actionErrorMessage?.let { resolveHiringErrorText(it) },
            isBusy = state.isBusy,
            isArabic = isArabic,
            onDismiss = onDismissCandidate,
            onOpenMoveStageSheet = onOpenMoveStageSheet,
            onDismissMoveStageSheet = onDismissMoveStageSheet,
            onMoveNoteChanged = onMoveNoteChanged,
            onMoveToStage = { stageKey ->
                onMoveCandidateToStage(selectedCandidate, stageKey, toastStageMoved)
            },
            onRequestArchive = { onRequestArchiveCandidate(selectedCandidate) },
            onAddNote = onAddCandidateNote,
            onOpenCv = onOpenCandidateCv,
            onAttachSharedCv = { onAttachSharedCvToSelectedCandidate(toastCvAttached) },
        )
    }

    if (state.showAddCandidateDialog) {
        AddCandidateDialog(
            isSaving = state.isCreatingCandidate,
            errorMessage = state.addCandidateError,
            onDismiss = onDismissAddCandidate,
            onSubmit = onSubmitAddCandidate,
        )
    }

    val pendingArchive = state.pendingArchiveCandidate
    if (pendingArchive != null) {
        ArchiveConfirmDialog(
            candidate = pendingArchive,
            reason = state.archiveReason,
            actionErrorText = state.actionErrorMessage?.let { resolveHiringErrorText(it) },
            isBusy = state.isBusy,
            onReasonChanged = onArchiveReasonChanged,
            onDismiss = onDismissArchiveCandidate,
            onConfirm = { onConfirmArchiveCandidate(toastArchived) },
        )
    }

    if (state.showRequestAccessDialog) {
        RequestAccessDialog(
            sectionTitle = stringResource(R.string.hir_title),
            grantorCount = state.grantorCount,
            onDismiss = onDismissRequestAccessDialog,
            onSubmit = onSubmitAccessRequest,
            isPending = state.accessRequestPending,
            isSubmitting = state.isSubmittingAccessRequest,
        )
    }
}

private fun hasActiveTabData(state: HiringUiState): Boolean = when (state.activeTab) {
    HiringSectionTab.Pipeline -> state.stages.isNotEmpty() || state.candidates.isNotEmpty()
    HiringSectionTab.Roles -> state.rolesLoaded
    HiringSectionTab.Interviews -> state.interviewsLoaded
    HiringSectionTab.Links -> state.linksLoaded
    HiringSectionTab.Archive -> state.archiveLoaded || state.archivedCandidates.isNotEmpty()
}

@Composable
private fun HiringSectionTabBar(
    activeTab: HiringSectionTab,
    onSelectTab: (HiringSectionTab) -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    val tabs = listOf(
        Triple(HiringSectionTab.Pipeline, R.string.hir_tab_pipeline, "hir_tab_pipeline"),
        Triple(HiringSectionTab.Roles, R.string.hir_tab_roles, "hir_tab_roles"),
        Triple(HiringSectionTab.Interviews, R.string.hir_tab_interviews, "hir_tab_interviews"),
        Triple(HiringSectionTab.Links, R.string.hir_tab_links, "hir_tab_links"),
        Triple(HiringSectionTab.Archive, R.string.hir_tab_archive, "hir_tab_archive"),
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("hir_tab_bar"),
        shape = RoundedCornerShape(12.dp),
        color = FiveHrPalette.Surface,
        border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            tabs.forEach { (tab, labelRes, tag) ->
                val selected = activeTab == tab
                Box(
                    modifier = Modifier
                        .heightIn(min = spacing.MinTouchTarget)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) FiveHrPalette.Brand else FiveHrPalette.Surface)
                        .clickable(role = Role.Tab) { onSelectTab(tab) }
                        .padding(horizontal = 10.dp, vertical = spacing.Space2)
                        .testTag(tag),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(labelRes),
                        style = textStyles.smallBold.copy(fontSize = 12.sp, lineHeight = 16.sp),
                        color = if (selected) FiveHrPalette.Surface else FiveHrPalette.TextQuiet,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

@Composable
private fun PipelineTabContent(
    state: HiringUiState,
    isArabic: Boolean,
    onSelectStage: (String?) -> Unit,
    onCandidateClick: (HiringCandidateItem) -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val filtered = state.filteredCandidates

    // Stage filter chips
    if (state.stages.isNotEmpty()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .testTag("hir_stage_filter_strip"),
            horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
        ) {
            FilterChip(
                selected = state.selectedStageKey == null,
                onClick = { onSelectStage(null) },
                label = {
                    Text(
                        text = stringResource(R.string.hir_stage_all),
                        style = FiveHrTheme.textStyles.smallBold,
                    )
                },
                modifier = Modifier
                    .heightIn(min = spacing.MinTouchTarget)
                    .testTag("hir_stage_all"),
                shape = CircleShape,
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = FiveHrPalette.Brand,
                    selectedLabelColor = FiveHrPalette.Surface,
                    containerColor = FiveHrPalette.Surface,
                    labelColor = FiveHrPalette.Ink,
                ),
            )
            state.stages.forEach { stage ->
                FilterChip(
                    selected = state.selectedStageKey == stage.key,
                    onClick = { onSelectStage(stage.key) },
                    label = {
                        Text(
                            text = localizedStageLabel(stage, isArabic),
                            style = FiveHrTheme.textStyles.smallBold,
                        )
                    },
                    modifier = Modifier
                        .heightIn(min = spacing.MinTouchTarget)
                        .testTag("hir_stage_${stage.key}"),
                    shape = CircleShape,
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = FiveHrPalette.Brand,
                        selectedLabelColor = FiveHrPalette.Surface,
                        containerColor = FiveHrPalette.Surface,
                        labelColor = FiveHrPalette.Ink,
                    ),
                )
            }
        }
    }

    if (filtered.isEmpty()) {
        HiringEmptyCard(
            title = stringResource(R.string.hir_pipeline_empty_title),
            body = stringResource(R.string.hir_pipeline_empty_body),
        )
    } else {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("hir_pipeline_list"),
            shape = RoundedCornerShape(16.dp),
            color = FiveHrPalette.Surface,
            shadowElevation = FiveHrTheme.elevation.Card,
            border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                filtered.forEachIndexed { index, candidate ->
                    if (index > 0) {
                        HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                    }
                    CandidateRow(
                        candidate = candidate,
                        stages = state.stages,
                        isArabic = isArabic,
                        onClick = { onCandidateClick(candidate) },
                    )
                }
            }
        }
    }
}

@Composable
private fun CandidateRow(
    candidate: HiringCandidateItem,
    stages: List<HiringStageItem>,
    isArabic: Boolean,
    onClick: () -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    val stageBadgeText = resolveCandidateStageBadge(candidate, stages, isArabic)
    val subtitleParts = buildList {
        candidate.roleTitle?.takeIf { it.isNotBlank() }?.let { add(it) }
        candidate.headline?.takeIf { it.isNotBlank() && it != candidate.roleTitle }?.let { add(it) }
        candidate.source?.takeIf { it.isNotBlank() }?.let { add(it) }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = spacing.RowMinHeight)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = spacing.RowPaddingHorizontal, vertical = spacing.RowPaddingVertical)
            .testTag("hir_candidate_${candidate.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.Space3),
    ) {
        FiveHrAvatar(name = candidate.name.ifBlank { candidate.id })
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = candidate.name.ifBlank { candidate.id },
                style = textStyles.itemTitle,
                color = FiveHrPalette.Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitleParts.isNotEmpty()) {
                Text(
                    text = subtitleParts.joinToString(" · "),
                    style = textStyles.small,
                    color = FiveHrPalette.TextQuiet,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
            ) {
                candidate.daysInStage?.let { days ->
                    Text(
                        text = stringResource(R.string.hir_days_in_stage, formatLatinInt(days)),
                        style = textStyles.small.copy(textDirection = TextDirection.Ltr),
                        color = FiveHrPalette.TextQuiet,
                        maxLines = 1,
                    )
                }
            }
        }

        if (stageBadgeText.isNotBlank() || candidate.warm) {
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(spacing.Space1),
            ) {
                if (stageBadgeText.isNotBlank()) {
                    HiringStatusPill(
                        label = stageBadgeText,
                        bg = if (candidate.inPool) FiveHrPalette.OffFill else FiveHrPalette.BrandTint,
                        fg = if (candidate.inPool) FiveHrPalette.OffText else FiveHrPalette.BrandInk,
                        modifier = Modifier.testTag("hir_candidate_stage_${candidate.id}"),
                    )
                }
                if (candidate.warm) {
                    HiringStatusPill(
                        label = stringResource(R.string.hir_warm_badge),
                        bg = FiveHrPalette.AttentionTint,
                        fg = FiveHrPalette.AttentionInk,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RolesTabContent(
    roles: List<HiringRoleItem>,
    onOpenExternalUrl: (String) -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles

    if (roles.isEmpty()) {
        HiringEmptyCard(
            title = stringResource(R.string.hir_roles_empty_title),
            body = stringResource(R.string.hir_roles_empty_body),
        )
        return
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("hir_roles_list"),
        verticalArrangement = Arrangement.spacedBy(spacing.Space2),
    ) {
        roles.forEach { role ->
            HiringCard(modifier = Modifier.testTag("hir_role_${role.id}")) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(spacing.Space2),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = role.title.ifBlank { role.id },
                            style = textStyles.itemTitle,
                            color = FiveHrPalette.Ink,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        RoleStatusPill(status = role.status)
                    }

                    val meta = listOfNotNull(
                        role.department?.takeIf { it.isNotBlank() },
                        role.city?.takeIf { it.isNotBlank() },
                        role.seniority?.takeIf { it.isNotBlank() },
                    ).joinToString(" · ")
                    if (meta.isNotEmpty()) {
                        Text(
                            text = meta,
                            style = textStyles.small,
                            color = FiveHrPalette.TextQuiet,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
                        verticalArrangement = Arrangement.spacedBy(spacing.Space1),
                    ) {
                        HiringMetricChip(
                            text = stringResource(R.string.hir_role_vacancies, formatLatinInt(role.vacancies)),
                        )
                        HiringMetricChip(
                            text = stringResource(R.string.hir_role_applicants, formatLatinInt(role.applicantsCount)),
                        )
                        HiringMetricChip(
                            text = stringResource(R.string.hir_role_offers, formatLatinInt(role.inOfferCount)),
                        )
                        HiringMetricChip(
                            text = stringResource(R.string.hir_role_filled, formatLatinInt(role.filledCount)),
                        )
                    }

                    val deadline = role.deadline?.trim()?.takeIf { it.isNotEmpty() }
                    if (deadline != null) {
                        Text(
                            text = stringResource(R.string.hir_role_deadline, deadline),
                            style = textStyles.small.copy(textDirection = TextDirection.Ltr),
                            color = FiveHrPalette.TextQuiet,
                        )
                    }

                    val applyUrl = role.publicApplyUrl
                    if (isSafeHiringLinkUrl(applyUrl) && applyUrl != null) {
                        OutlinedButton(
                            onClick = { onOpenExternalUrl(applyUrl) },
                            modifier = Modifier
                                .heightIn(min = spacing.MinTouchTarget)
                                .testTag("hir_role_open_${role.id}"),
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.hir_role_open_apply),
                                style = textStyles.buttonLabelDense,
                                color = FiveHrPalette.Brand,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InterviewsTabContent(
    interviews: List<HiringInterviewItem>,
    onOpenExternalUrl: (String) -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles

    if (interviews.isEmpty()) {
        HiringEmptyCard(
            title = stringResource(R.string.hir_interviews_empty_title),
            body = stringResource(R.string.hir_interviews_empty_body),
        )
        return
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("hir_interviews_list"),
        verticalArrangement = Arrangement.spacedBy(spacing.Space2),
    ) {
        interviews.forEach { interview ->
            val isCancelled = interview.status.equals("cancelled", ignoreCase = true)
            HiringCard(modifier = Modifier.testTag("hir_interview_${interview.id}")) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(spacing.Space2),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = interview.candidateName.ifBlank { interview.candidateId },
                                style = textStyles.itemTitle,
                                color = FiveHrPalette.Ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (!interview.roleTitle.isNullOrBlank()) {
                                Text(
                                    text = interview.roleTitle,
                                    style = textStyles.small,
                                    color = FiveHrPalette.TextQuiet,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(spacing.Space1)) {
                            HiringStatusPill(
                                label = interviewModeLabel(interview.mode),
                                bg = FiveHrPalette.BrandTint,
                                fg = FiveHrPalette.BrandInk,
                            )
                            InterviewStatusPill(status = interview.status)
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
                    ) {
                        Text(
                            text = interview.scheduledAt,
                            style = textStyles.smallBold.copy(textDirection = TextDirection.Ltr),
                            color = FiveHrPalette.Ink,
                        )
                        interview.durationMinutes?.let { mins ->
                            Text(
                                text = stringResource(R.string.hir_interview_duration, formatLatinInt(mins)),
                                style = textStyles.small.copy(textDirection = TextDirection.Ltr),
                                color = FiveHrPalette.TextQuiet,
                            )
                        }
                    }

                    val interviewer = interview.interviewerName?.trim()?.takeIf { it.isNotEmpty() }
                    if (interviewer != null) {
                        Text(
                            text = stringResource(R.string.hir_interview_interviewer, interviewer),
                            style = textStyles.small,
                            color = FiveHrPalette.TextQuiet,
                        )
                    }

                    val notes = interview.notes?.trim()?.takeIf { it.isNotEmpty() }
                    if (notes != null) {
                        Text(
                            text = notes,
                            style = textStyles.small,
                            color = FiveHrPalette.TextQuiet,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    val meetingUrl = interview.meetingUrl
                    if (!isCancelled && isSafeHiringLinkUrl(meetingUrl) && meetingUrl != null) {
                        Button(
                            onClick = { onOpenExternalUrl(meetingUrl) },
                            modifier = Modifier
                                .heightIn(min = spacing.MinTouchTarget)
                                .testTag("hir_interview_join_${interview.id}"),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = FiveHrPalette.Brand,
                                contentColor = FiveHrPalette.Surface,
                            ),
                        ) {
                            Text(
                                text = stringResource(R.string.hir_interview_join),
                                style = textStyles.buttonLabelDense,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LinksTabContent(
    links: List<HiringLinkItem>,
    onOpenExternalUrl: (String) -> Unit,
    onCopyUrl: (String) -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles

    if (links.isEmpty()) {
        HiringEmptyCard(
            title = stringResource(R.string.hir_links_empty_title),
            body = stringResource(R.string.hir_links_empty_body),
        )
        return
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("hir_links_list"),
        verticalArrangement = Arrangement.spacedBy(spacing.Space2),
    ) {
        links.forEach { link ->
            val safeUrl = isSafeHiringLinkUrl(link.url)
            HiringCard(modifier = Modifier.testTag("hir_link_${link.id}")) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(spacing.Space2),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = link.label.ifBlank { link.roleTitle ?: link.id },
                                style = textStyles.itemTitle,
                                color = FiveHrPalette.Ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (!link.roleTitle.isNullOrBlank()) {
                                Text(
                                    text = link.roleTitle,
                                    style = textStyles.small,
                                    color = FiveHrPalette.TextQuiet,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        HiringStatusPill(
                            label = stringResource(
                                if (link.active) R.string.hir_link_active else R.string.hir_link_inactive,
                            ),
                            bg = if (link.active) FiveHrPalette.DoneTint else FiveHrPalette.OffFill,
                            fg = if (link.active) FiveHrPalette.OkInk else FiveHrPalette.OffText,
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        HiringMetricChip(
                            text = stringResource(R.string.hir_link_views, formatLatinInt(link.viewsCount)),
                        )
                        HiringMetricChip(
                            text = stringResource(R.string.hir_link_applications, formatLatinInt(link.applicationsCount)),
                        )
                    }

                    val expiresAt = link.expiresAt?.trim()?.takeIf { it.isNotEmpty() }
                    if (expiresAt != null) {
                        Text(
                            text = stringResource(R.string.hir_link_expires, expiresAt),
                            style = textStyles.small.copy(textDirection = TextDirection.Ltr),
                            color = FiveHrPalette.TextQuiet,
                        )
                    }

                    if (safeUrl) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
                        ) {
                            Button(
                                onClick = { onOpenExternalUrl(link.url) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = spacing.MinTouchTarget)
                                    .testTag("hir_link_open_${link.id}"),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = FiveHrPalette.Brand,
                                    contentColor = FiveHrPalette.Surface,
                                ),
                            ) {
                                Text(
                                    text = stringResource(R.string.hir_link_open),
                                    style = textStyles.buttonLabelDense,
                                )
                            }
                            OutlinedButton(
                                onClick = { onCopyUrl(link.url) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = spacing.MinTouchTarget)
                                    .testTag("hir_link_copy_${link.id}"),
                                shape = RoundedCornerShape(10.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.hir_link_copy),
                                    style = textStyles.buttonLabelDense,
                                    color = FiveHrPalette.Brand,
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
private fun ArchiveTabContent(
    candidates: List<HiringCandidateItem>,
    isBusy: Boolean,
    onRestoreCandidate: (HiringCandidateItem) -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles

    if (candidates.isEmpty()) {
        HiringEmptyCard(
            title = stringResource(R.string.hir_archive_empty_title),
            body = stringResource(R.string.hir_archive_empty_body),
        )
        return
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("hir_archive_list"),
        shape = RoundedCornerShape(16.dp),
        color = FiveHrPalette.Surface,
        shadowElevation = FiveHrTheme.elevation.Card,
        border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            candidates.forEachIndexed { index, candidate ->
                if (index > 0) {
                    HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = spacing.RowMinHeight)
                        .padding(horizontal = spacing.RowPaddingHorizontal, vertical = spacing.RowPaddingVertical)
                        .testTag("hir_archived_${candidate.id}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.Space3),
                ) {
                    FiveHrAvatar(name = candidate.name.ifBlank { candidate.id })
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = candidate.name.ifBlank { candidate.id },
                            style = textStyles.itemTitle,
                            color = FiveHrPalette.Ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val subtitle = candidate.roleTitle?.takeIf { it.isNotBlank() }
                            ?: candidate.headline?.takeIf { it.isNotBlank() }
                        if (subtitle != null) {
                            Text(
                                text = subtitle,
                                style = textStyles.small,
                                color = FiveHrPalette.TextQuiet,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (!candidate.inPool) {
                        OutlinedButton(
                            onClick = { onRestoreCandidate(candidate) },
                            enabled = !isBusy,
                            modifier = Modifier
                                .heightIn(min = spacing.MinTouchTarget)
                                .testTag("hir_restore_${candidate.id}"),
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.hir_restore_cta),
                                style = textStyles.buttonLabelDense,
                                color = FiveHrPalette.Brand,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CandidateDetailDialog(
    candidate: HiringCandidateItem,
    stages: List<HiringStageItem>,
    availableTargets: List<HiringStageItem>,
    teamNotes: List<HiringCandidateNoteItem> = emptyList(),
    offerStatusText: String? = null,
    isSavingNote: Boolean = false,
    isOpeningCv: Boolean = false,
    pendingSharedCv: SharedCvAttachment? = null,
    isUploadingCv: Boolean = false,
    isCheckingCvRights: Boolean = false,
    canUploadCv: Boolean = false,
    cvRightsChecked: Boolean = false,
    showMoveStageSheet: Boolean,
    moveNote: String,
    actionErrorText: String?,
    isBusy: Boolean,
    isArabic: Boolean,
    onDismiss: () -> Unit,
    onOpenMoveStageSheet: () -> Unit,
    onDismissMoveStageSheet: () -> Unit,
    onMoveNoteChanged: (String) -> Unit,
    onMoveToStage: (String) -> Unit,
    onRequestArchive: () -> Unit,
    onAddNote: (String) -> Unit = {},
    onOpenCv: () -> Unit = {},
    onAttachSharedCv: () -> Unit = {},
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    val stageText = resolveCandidateStageBadge(candidate, stages, isArabic)
    var noteDraft by remember(candidate.id) { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        containerColor = FiveHrPalette.Surface,
        modifier = Modifier.testTag("hir_candidate_dialog"),
        title = {
            FiveHrModalContent {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = candidate.name.ifBlank { candidate.id },
                        style = textStyles.sectionTitle,
                        color = FiveHrPalette.Ink,
                    )
                    if (!candidate.headline.isNullOrBlank()) {
                        Text(
                            text = candidate.headline,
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
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(spacing.Space3),
                ) {
                    if (!actionErrorText.isNullOrBlank()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(FiveHrPalette.FailedTint)
                                .padding(spacing.Space2)
                                .testTag("hir_candidate_action_error"),
                        ) {
                            Text(
                                text = actionErrorText,
                                style = textStyles.smallBold,
                                color = FiveHrPalette.DangerInk,
                            )
                        }
                    }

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
                            if (stageText.isNotBlank()) {
                                CandidateDetailField(
                                    label = stringResource(R.string.hir_candidate_stage_label),
                                    value = stageText,
                                )
                            }
                            candidate.roleTitle?.takeIf { it.isNotBlank() }?.let { role ->
                                CandidateDetailField(
                                    label = stringResource(R.string.hir_candidate_role_label),
                                    value = role,
                                )
                            }
                            candidate.source?.takeIf { it.isNotBlank() }?.let { source ->
                                CandidateDetailField(
                                    label = stringResource(R.string.hir_candidate_source_label),
                                    value = source,
                                )
                            }
                            candidate.email?.takeIf { it.isNotBlank() }?.let { email ->
                                CandidateDetailField(
                                    label = stringResource(R.string.hir_candidate_email_label),
                                    value = email,
                                    ltrValue = true,
                                )
                            }
                            candidate.phone?.takeIf { it.isNotBlank() }?.let { phone ->
                                CandidateDetailField(
                                    label = stringResource(R.string.hir_candidate_phone_label),
                                    value = phone,
                                    ltrValue = true,
                                )
                            }
                            candidate.notes?.takeIf { it.isNotBlank() }?.let { notes ->
                                CandidateDetailField(
                                    label = stringResource(R.string.hir_candidate_notes_label),
                                    value = notes,
                                )
                            }
                            offerStatusText?.takeIf { it.isNotBlank() }?.let { offer ->
                                CandidateDetailField(
                                    label = stringResource(R.string.v13_hir_offer_status),
                                    value = offer,
                                )
                            }
                        }
                    }

                    if (!candidate.inPool) {
                        if (!showMoveStageSheet && availableTargets.isNotEmpty()) {
                            Button(
                                onClick = onOpenMoveStageSheet,
                                enabled = !isBusy,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = spacing.MinTouchTarget)
                                    .testTag("hir_move_stage_cta"),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = FiveHrPalette.Brand,
                                    contentColor = FiveHrPalette.Surface,
                                ),
                            ) {
                                Text(
                                    text = stringResource(R.string.hir_move_stage_cta),
                                    style = textStyles.buttonLabelDense,
                                )
                            }
                        }

                        if (showMoveStageSheet && availableTargets.isNotEmpty()) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("hir_move_stage_sheet"),
                                shape = RoundedCornerShape(12.dp),
                                color = FiveHrPalette.Group,
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(spacing.Space3),
                                    verticalArrangement = Arrangement.spacedBy(spacing.Space2),
                                ) {
                                    Text(
                                        text = stringResource(R.string.hir_move_stage_title),
                                        style = textStyles.smallBold,
                                        color = FiveHrPalette.Ink,
                                    )
                                    OutlinedTextField(
                                        value = moveNote,
                                        onValueChange = onMoveNoteChanged,
                                        enabled = !isBusy,
                                        singleLine = true,
                                        label = {
                                            Text(
                                                text = stringResource(R.string.hir_move_note_label),
                                                style = textStyles.small,
                                            )
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("hir_move_note_input"),
                                        shape = RoundedCornerShape(10.dp),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = FiveHrPalette.Brand,
                                            unfocusedBorderColor = FiveHrPalette.LineStrong,
                                            focusedContainerColor = FiveHrPalette.Surface,
                                            unfocusedContainerColor = FiveHrPalette.Surface,
                                        ),
                                    )
                                    availableTargets.forEach { target ->
                                        OutlinedButton(
                                            onClick = { onMoveToStage(target.key) },
                                            enabled = !isBusy,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = spacing.MinTouchTarget)
                                                .testTag("hir_move_stage_option_${target.key}"),
                                            shape = RoundedCornerShape(10.dp),
                                        ) {
                                            Text(
                                                text = localizedStageLabel(target, isArabic),
                                                style = textStyles.buttonLabelDense,
                                                color = FiveHrPalette.Brand,
                                            )
                                        }
                                    }
                                    TextButton(
                                        onClick = onDismissMoveStageSheet,
                                        enabled = !isBusy,
                                        modifier = Modifier
                                            .align(Alignment.End)
                                            .heightIn(min = spacing.MinTouchTarget)
                                            .testTag("hir_move_stage_cancel"),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.hir_cancel),
                                            style = textStyles.buttonLabelDense,
                                            color = FiveHrPalette.TextQuiet,
                                        )
                                    }
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = onRequestArchive,
                            enabled = !isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = spacing.MinTouchTarget)
                                .testTag("hir_archive_cta"),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, FiveHrPalette.Failed),
                        ) {
                            Text(
                                text = stringResource(R.string.hir_archive_cta),
                                style = textStyles.buttonLabelDense,
                                color = FiveHrPalette.Failed,
                            )
                        }
                    }

                    if (pendingSharedCv != null) {
                        val attachEnabled = cvRightsChecked && canUploadCv && !isCheckingCvRights && !isUploadingCv && !isBusy
                        Button(
                            onClick = onAttachSharedCv,
                            enabled = attachEnabled,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = spacing.MinTouchTarget)
                                .testTag("hir_attach_shared_cv_cta"),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = FiveHrPalette.Brand,
                                contentColor = FiveHrPalette.Surface,
                            ),
                        ) {
                            Text(
                                text = when {
                                    isUploadingCv -> stringResource(R.string.v13_hir_cv_uploading)
                                    isCheckingCvRights -> stringResource(R.string.v13_hir_cv_checking_permission)
                                    else -> stringResource(R.string.v13_hir_attach_shared_cv, pendingSharedCv.fileName)
                                },
                                style = textStyles.buttonLabelDense,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (!isCheckingCvRights && (!cvRightsChecked || !canUploadCv)) {
                            Text(
                                text = stringResource(
                                    if (cvRightsChecked) {
                                        R.string.v13_hir_cv_upload_denied
                                    } else {
                                        R.string.v13_hir_cv_permission_unconfirmed
                                    },
                                ),
                                style = textStyles.small,
                                color = FiveHrPalette.TextQuiet,
                                modifier = Modifier.testTag("hir_attach_cv_disabled_reason"),
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = onOpenCv,
                        enabled = !isOpeningCv && !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = spacing.MinTouchTarget)
                            .testTag("hir_open_cv_cta"),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.v13_hir_open_cv),
                            style = textStyles.buttonLabelDense,
                            color = FiveHrPalette.Brand,
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = stringResource(R.string.v13_hir_notes_heading),
                            style = textStyles.smallBold,
                            color = FiveHrPalette.Ink,
                        )
                        teamNotes.forEach { n ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = FiveHrPalette.Page,
                            ) {
                                Text(
                                    text = n.body,
                                    style = textStyles.small,
                                    color = FiveHrPalette.Ink,
                                    modifier = Modifier.padding(8.dp),
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OutlinedTextField(
                                value = noteDraft,
                                onValueChange = { noteDraft = it },
                                singleLine = true,
                                placeholder = {
                                    Text(
                                        text = stringResource(R.string.v13_hir_add_note_placeholder),
                                        style = textStyles.small,
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("hir_note_input"),
                                shape = RoundedCornerShape(10.dp),
                            )
                            TextButton(
                                onClick = {
                                    val t = noteDraft.trim()
                                    if (t.isNotEmpty()) {
                                        onAddNote(t)
                                        noteDraft = ""
                                    }
                                },
                                enabled = !isSavingNote && noteDraft.isNotBlank(),
                                modifier = Modifier.testTag("hir_note_submit"),
                            ) {
                                Text(
                                    text = stringResource(R.string.v13_hir_add_note_cta),
                                    style = textStyles.smallBold,
                                    color = FiveHrPalette.Brand,
                                )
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
                        .testTag("hir_candidate_close"),
                ) {
                    Text(
                        text = stringResource(R.string.hir_close),
                        style = textStyles.buttonLabelDense,
                        color = FiveHrPalette.Brand,
                    )
                }
            }
        },
    )
}

@Composable
private fun ArchiveConfirmDialog(
    candidate: HiringCandidateItem,
    reason: String,
    actionErrorText: String?,
    isBusy: Boolean,
    onReasonChanged: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        containerColor = FiveHrPalette.Surface,
        modifier = Modifier.testTag("hir_archive_confirm_dialog"),
        title = {
            FiveHrModalContent {
                Text(
                    text = stringResource(R.string.hir_archive_confirm_title),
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
                    Text(
                        text = stringResource(
                            R.string.hir_archive_confirm_body,
                            candidate.name.ifBlank { candidate.id },
                        ),
                        style = textStyles.body,
                        color = FiveHrPalette.Text,
                    )
                    OutlinedTextField(
                        value = reason,
                        onValueChange = onReasonChanged,
                        enabled = !isBusy,
                        singleLine = true,
                        label = {
                            Text(
                                text = stringResource(R.string.hir_archive_reason_label),
                                style = textStyles.small,
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("hir_archive_reason_input"),
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = FiveHrPalette.Brand,
                            unfocusedBorderColor = FiveHrPalette.LineStrong,
                            focusedContainerColor = FiveHrPalette.Surface,
                            unfocusedContainerColor = FiveHrPalette.Surface,
                        ),
                    )
                    if (!actionErrorText.isNullOrBlank()) {
                        Text(
                            text = actionErrorText,
                            style = textStyles.smallBold,
                            color = FiveHrPalette.Failed,
                        )
                    }
                }
            }
        },
        confirmButton = {
            FiveHrModalContent {
                Button(
                    onClick = onConfirm,
                    enabled = !isBusy,
                    modifier = Modifier
                        .heightIn(min = spacing.MinTouchTarget)
                        .testTag("hir_archive_confirm_yes"),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = FiveHrPalette.Failed,
                        contentColor = FiveHrPalette.Surface,
                    ),
                ) {
                    Text(
                        text = stringResource(R.string.hir_archive_confirm_yes),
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
                        .testTag("hir_archive_confirm_no"),
                ) {
                    Text(
                        text = stringResource(R.string.hir_cancel),
                        style = textStyles.buttonLabelDense,
                        color = FiveHrPalette.TextQuiet,
                    )
                }
            }
        },
    )
}

@Composable
private fun CandidateDetailField(
    label: String,
    value: String,
    ltrValue: Boolean = false,
) {
    val textStyles = FiveHrTheme.textStyles
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            style = textStyles.small,
            color = FiveHrPalette.TextQuiet,
            modifier = Modifier.padding(end = FiveHrTheme.spacing.Space2),
        )
        Text(
            text = value,
            style = textStyles.smallBold.copy(
                textDirection = if (ltrValue) TextDirection.Ltr else TextDirection.Unspecified,
            ),
            color = FiveHrPalette.Ink,
        )
    }
}

@Composable
private fun RoleStatusPill(status: String) {
    val (bg, fg, labelRes) = when (status.trim().lowercase(Locale.US)) {
        "open", "published" -> Triple(FiveHrPalette.DoneTint, FiveHrPalette.OkInk, R.string.hir_role_status_open)
        "paused" -> Triple(FiveHrPalette.AttentionTint, FiveHrPalette.AttentionInk, R.string.hir_role_status_paused)
        "closed" -> Triple(FiveHrPalette.OffFill, FiveHrPalette.OffText, R.string.hir_role_status_closed)
        else -> Triple(FiveHrPalette.OffFill, FiveHrPalette.OffText, R.string.hir_role_status_draft)
    }
    HiringStatusPill(label = stringResource(labelRes), bg = bg, fg = fg)
}

@Composable
private fun InterviewStatusPill(status: String) {
    val (bg, fg, labelRes) = when (status.trim().lowercase(Locale.US)) {
        "completed" -> Triple(FiveHrPalette.DoneTint, FiveHrPalette.OkInk, R.string.hir_interview_status_completed)
        "cancelled" -> Triple(FiveHrPalette.FailedTint, FiveHrPalette.DangerInk, R.string.hir_interview_status_cancelled)
        else -> Triple(FiveHrPalette.AttentionTint, FiveHrPalette.AttentionInk, R.string.hir_interview_status_scheduled)
    }
    HiringStatusPill(label = stringResource(labelRes), bg = bg, fg = fg)
}

@Composable
private fun interviewModeLabel(mode: String): String = when (mode.trim().lowercase(Locale.US)) {
    "onsite", "on-site", "in_person" -> stringResource(R.string.hir_interview_mode_onsite)
    "phone" -> stringResource(R.string.hir_interview_mode_phone)
    else -> stringResource(R.string.hir_interview_mode_video)
}

@Composable
private fun HiringStatusPill(
    label: String,
    bg: Color,
    fg: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .padding(horizontal = FiveHrTheme.spacing.Space2, vertical = 4.dp),
    ) {
        Text(
            text = label,
            style = FiveHrTheme.textStyles.smallBold,
            color = fg,
            maxLines = 1,
        )
    }
}

@Composable
private fun HiringMetricChip(text: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(FiveHrPalette.Group)
            .padding(horizontal = FiveHrTheme.spacing.Space2, vertical = 4.dp),
    ) {
        Text(
            text = text,
            style = FiveHrTheme.textStyles.small.copy(textDirection = TextDirection.Ltr),
            color = FiveHrPalette.Ink,
            maxLines = 1,
        )
    }
}

@Composable
private fun HiringInlineErrorBanner(message: String) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Polite }
            .testTag("hir_inline_error"),
        shape = RoundedCornerShape(12.dp),
        color = FiveHrPalette.FailedTint,
        border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Failed),
    ) {
        Text(
            text = message,
            style = FiveHrTheme.textStyles.smallBold,
            color = FiveHrPalette.DangerInk,
            modifier = Modifier.padding(FiveHrTheme.spacing.Space3),
        )
    }
}

@Composable
private fun HiringLoadingCard() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("hir_loading"),
        verticalArrangement = Arrangement.spacedBy(FiveHrTheme.spacing.Space3),
    ) {
        Text(
            text = stringResource(R.string.hir_loading),
            style = FiveHrTheme.textStyles.small,
            color = FiveHrPalette.TextQuiet,
        )
        FiveHrSkeleton()
    }
}

@Composable
private fun HiringErrorCard(
    message: String,
    onRetry: () -> Unit,
) {
    HiringCard(modifier = Modifier.testTag("hir_error")) {
        Column(verticalArrangement = Arrangement.spacedBy(FiveHrTheme.spacing.Space3)) {
            Text(
                text = stringResource(R.string.hir_error_title),
                style = FiveHrTheme.textStyles.sectionTitle,
                color = FiveHrPalette.Failed,
            )
            Text(
                text = message.ifBlank { stringResource(R.string.hir_error_generic) },
                style = FiveHrTheme.textStyles.body,
                color = FiveHrPalette.TextQuiet,
            )
            Button(
                onClick = onRetry,
                modifier = Modifier
                    .heightIn(min = FiveHrTheme.spacing.MinTouchTarget)
                    .testTag("hir_retry_button"),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = FiveHrPalette.Brand,
                    contentColor = FiveHrPalette.Surface,
                ),
            ) {
                Text(
                    text = stringResource(R.string.hir_retry),
                    style = FiveHrTheme.textStyles.buttonLabelDense,
                )
            }
        }
    }
}

@Composable
private fun HiringEmptyCard(
    title: String,
    body: String,
) {
    HiringCard(modifier = Modifier.testTag("hir_empty")) {
        Column(verticalArrangement = Arrangement.spacedBy(FiveHrTheme.spacing.Space2)) {
            Text(
                text = title,
                style = FiveHrTheme.textStyles.sectionTitle,
                color = FiveHrPalette.Ink,
            )
            Text(
                text = body,
                style = FiveHrTheme.textStyles.body,
                color = FiveHrPalette.TextQuiet,
            )
        }
    }
}

@Composable
private fun HiringDeniedCard(onRequestAccess: () -> Unit) {
    HiringCard(modifier = Modifier.testTag("hir_denied_card")) {
        Column(verticalArrangement = Arrangement.spacedBy(FiveHrTheme.spacing.Space3)) {
            Text(
                text = stringResource(R.string.hir_denied_title),
                style = FiveHrTheme.textStyles.sectionTitle,
                color = FiveHrPalette.Ink,
            )
            Text(
                text = stringResource(R.string.hir_denied_body),
                style = FiveHrTheme.textStyles.body,
                color = FiveHrPalette.TextQuiet,
            )
            Button(
                onClick = onRequestAccess,
                modifier = Modifier
                    .heightIn(min = FiveHrTheme.spacing.MinTouchTarget)
                    .testTag("hir_request_access_cta"),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = FiveHrPalette.Brand,
                    contentColor = FiveHrPalette.Surface,
                ),
            ) {
                Text(
                    text = stringResource(R.string.hir_request_access_cta),
                    style = FiveHrTheme.textStyles.buttonLabelDense,
                )
            }
        }
    }
}

@Composable
private fun HiringCard(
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

private fun localizedStageLabel(stage: HiringStageItem, isArabic: Boolean): String =
    if (isArabic && !stage.labelAr.isNullOrBlank()) {
        stage.labelAr
    } else {
        stage.label.ifBlank { stage.key }
    }

@Composable
private fun resolveCandidateStageBadge(
    candidate: HiringCandidateItem,
    stages: List<HiringStageItem>,
    isArabic: Boolean,
): String {
    if (candidate.inPool) {
        return stringResource(R.string.hir_pool_badge)
    }
    val matchedStage = candidate.stageKey?.let { key -> stages.firstOrNull { it.key == key } }
    if (matchedStage != null) {
        return localizedStageLabel(matchedStage, isArabic)
    }
    return candidate.stageLabel.ifBlank { candidate.stageKey.orEmpty() }
}

private fun formatLatinInt(value: Int): String = String.format(Locale.US, "%d", value)

@Composable
private fun resolveHiringErrorText(markerOrMessage: String): String = when (markerOrMessage) {
    HiringUiState.ERROR_CONFLICT -> stringResource(R.string.hir_error_conflict)
    HiringUiState.ERROR_NETWORK -> stringResource(R.string.hir_error_network)
    HiringUiState.ERROR_GENERIC -> stringResource(R.string.hir_error_generic)
    HiringUiState.ERROR_CANNOT_MOVE_POOL -> stringResource(R.string.hir_error_cannot_move_pool)
    else -> markerOrMessage
}

@Composable
private fun AddCandidateDialog(
    isSaving: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onSubmit: (name: String, headline: String?, source: String?) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var headline by remember { mutableStateOf("") }
    var source by remember { mutableStateOf("") }
    val textStyles = FiveHrTheme.textStyles
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = FiveHrPalette.Surface,
        modifier = Modifier.testTag("hir_add_candidate_dialog"),
        title = {
            FiveHrModalContent {
                Text(
                    text = stringResource(R.string.v13_hir_add_candidate),
                    style = textStyles.sectionTitle,
                    color = FiveHrPalette.Ink,
                )
            }
        },
        text = {
            FiveHrModalContent {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        singleLine = true,
                        label = { Text(stringResource(R.string.v13_hir_candidate_name)) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("hir_add_name"),
                    )
                    OutlinedTextField(
                        value = headline,
                        onValueChange = { headline = it },
                        singleLine = true,
                        label = { Text(stringResource(R.string.v13_hir_candidate_headline)) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("hir_add_headline"),
                    )
                    OutlinedTextField(
                        value = source,
                        onValueChange = { source = it },
                        singleLine = true,
                        label = { Text(stringResource(R.string.v13_hir_candidate_source)) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("hir_add_source"),
                    )
                    if (!errorMessage.isNullOrBlank()) {
                        Text(
                            text = errorMessage,
                            style = textStyles.small,
                            color = FiveHrPalette.Failed,
                        )
                    }
                }
            }
        },
        confirmButton = {
            FiveHrModalContent {
                Button(
                    onClick = { onSubmit(name, headline.ifBlank { null }, source.ifBlank { null }) },
                    enabled = !isSaving && name.isNotBlank(),
                    modifier = Modifier
                        .heightIn(min = FiveHrTheme.spacing.MinTouchTarget)
                        .testTag("hir_add_submit"),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = FiveHrPalette.Brand,
                        contentColor = FiveHrPalette.Surface,
                    ),
                ) {
                    Text(
                        text = stringResource(R.string.v13_hir_save_candidate),
                        style = textStyles.buttonLabelDense,
                    )
                }
            }
        },
        dismissButton = {
            FiveHrModalContent {
                TextButton(onClick = onDismiss) {
                    Text(
                        text = stringResource(R.string.hir_cancel),
                        style = textStyles.buttonLabelDense,
                        color = FiveHrPalette.TextQuiet,
                    )
                }
            }
        },
    )
}
