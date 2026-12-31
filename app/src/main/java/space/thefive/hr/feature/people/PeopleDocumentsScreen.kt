package space.thefive.hr.feature.people

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import space.thefive.hr.R
import space.thefive.hr.core.network.DetailsRequestItem
import space.thefive.hr.core.network.DocumentItem
import space.thefive.hr.core.network.PersonDetail
import space.thefive.hr.core.network.PersonSignInStatusResponse
import space.thefive.hr.core.network.documentBelongsToEmployee
import space.thefive.hr.core.network.PersonSummary
import space.thefive.hr.core.network.ServiceRequestItem
import space.thefive.hr.core.ui.RequestAccessDialog
import space.thefive.hr.ui.components.FiveGlyph
import space.thefive.hr.ui.components.FiveHrAvatar
import space.thefive.hr.ui.components.FiveHrBlueRingMedallion
import space.thefive.hr.ui.components.FiveHrBottomSheet
import space.thefive.hr.ui.components.FiveHrIconBackButton
import space.thefive.hr.ui.components.FiveHrIconButton
import space.thefive.hr.ui.components.FiveProtoButtonVariant
import space.thefive.hr.ui.components.FiveProtoField
import space.thefive.hr.ui.components.FiveProtoGroupedCard
import space.thefive.hr.ui.components.FiveProtoPillButton
import space.thefive.hr.ui.components.FiveProtoSearchBar
import space.thefive.hr.ui.components.FiveTextRules
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrPalette
import space.thefive.hr.ui.theme.FiveHrTheme
import java.util.Locale

/**
 * Slice 6 People & Documents screen: segmented Directory / Documents toggle,
 * search field, clickable person row cards opening detail + HR edit sheet,
 * document rows with safe HTTPS signed download trigger, and shared `RequestAccessDialog`
 * on 403 responses. Follows Settings V85 light-only tokens, 48dp minimum touch targets,
 * 560dp max width, and EN LTR / AR RTL mirroring.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PeopleDocumentsScreen(
    state: PeopleDocumentsUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onSelectTab: (PeopleDocumentsTab) -> Unit,
    onSearchQueryChanged: (String) -> Unit,
    onSubmitSearch: () -> Unit,
    onPersonClick: (PersonSummary) -> Unit,
    onDismissDetail: () -> Unit,
    onOpenEditSheet: () -> Unit,
    onDismissEditSheet: () -> Unit,
    onEditFullNameChanged: (String) -> Unit,
    onEditJobTitleChanged: (String) -> Unit,
    onEditDepartmentChanged: (String) -> Unit,
    onEditPhoneChanged: (String) -> Unit,
    onSavePersonEdits: () -> Unit,
    onRequestDownload: (String) -> Unit,
    onOpenDownloadUrl: (String) -> Unit,
    onDownloadUrlConsumed: () -> Unit,
    onOpenRequestAccessDialog: () -> Unit,
    onDismissRequestAccessDialog: () -> Unit,
    onSubmitAccessRequest: (String) -> Unit,
    onToggleViewMode: () -> Unit = {},
    onOpenAddPerson: () -> Unit = {},
    onDismissAddPerson: () -> Unit = {},
    onAddDraftChanged: ((AddPersonDraft) -> AddPersonDraft) -> Unit = {},
    onSubmitAddPerson: () -> Unit = {},
    onInvitePerson: () -> Unit = {},
    onResetPersonSignIn: () -> Unit = {},
    onRemovePersonAccess: () -> Unit = {},
    onValidateInviteLink: (String) -> String? = { null },
    onOpenPersonDocuments: () -> Unit = {},
    onDecideDetailsRequest: (String, String) -> Unit = { _, _ -> },
    onDecideServiceRequest: (String, String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    var localStatusFilter by remember { mutableStateOf("all") }
    var sortDescending by remember { mutableStateOf(false) }
    var selectedLetter by remember { mutableStateOf<String?>(null) }
    var docsSearchQuery by remember { mutableStateOf("") }

    LaunchedEffect(state.pendingDownloadUrl) {
        val url = state.pendingDownloadUrl ?: return@LaunchedEffect
        onOpenDownloadUrl(url)
        onDownloadUrlConsumed()
    }

    PullToRefreshBox(
        isRefreshing = false,
        onRefresh = onRetry,
        modifier = modifier
            .fillMaxSize()
            .background(FiveHrPalette.Page)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("ppl_pull_refresh"),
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
                    description = stringResource(R.string.ppl_back),
                    modifier = Modifier.testTag("ppl_back"),
                )
                Text(
                    text = stringResource(R.string.ppl_title),
                    style = textStyles.sectionTitle,
                    color = FiveHrPalette.Ink,
                    modifier = Modifier.testTag("ppl_title"),
                )
                if (state.canAddPeople && !state.accessDenied) {
                    FiveHrIconButton(
                        glyph = "plus",
                        description = stringResource(R.string.v13_ppl_add_person),
                        onClick = onOpenAddPerson,
                        enabled = true,
                        modifier = Modifier.testTag("ppl_add_button"),
                    )
                } else {
                    Spacer(modifier = Modifier.size(spacing.MinTouchTarget))
                }
            }

            // Prototype v13 Frozen Five Expanding Icon-Doors Bar
            // (Everyone / Teams / Join, leave / Requests / Documents)
            // Unselected doors stay compact icon buttons; the active door expands to show its full label.
            // Only canonical server-supplied counts are displayed — never guessed or invented.
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ppl_tab_bar"),
                shape = RoundedCornerShape(16.dp),
                color = FiveHrPalette.Surface,
                border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(spacing.Space1),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val everyoneSelected = state.activeTab == PeopleDocumentsTab.Directory
                    PeopleDoorTabButton(
                        glyph = "users",
                        label = stringResource(R.string.v13_ppl_door_everyone),
                        count = state.totalPeopleCount?.takeIf { it > 0 },
                        accentBadge = false,
                        selected = everyoneSelected,
                        testTag = "ppl_tab_directory",
                        onClick = { onSelectTab(PeopleDocumentsTab.Directory) },
                        modifier = if (everyoneSelected) Modifier.weight(1f) else Modifier,
                    )
                    val teamsSelected = state.activeTab == PeopleDocumentsTab.Teams
                    PeopleDoorTabButton(
                        glyph = "network",
                        label = stringResource(R.string.v13_ppl_door_teams),
                        count = null,
                        accentBadge = false,
                        selected = teamsSelected,
                        testTag = "ppl_tab_teams",
                        onClick = { onSelectTab(PeopleDocumentsTab.Teams) },
                        modifier = if (teamsSelected) Modifier.weight(1f) else Modifier,
                    )
                    val movesSelected = state.activeTab == PeopleDocumentsTab.JoiningLeaving
                    PeopleDoorTabButton(
                        glyph = "moves",
                        label = stringResource(R.string.v13_ppl_door_moves),
                        count = null,
                        accentBadge = false,
                        selected = movesSelected,
                        testTag = "ppl_tab_moves",
                        onClick = { onSelectTab(PeopleDocumentsTab.JoiningLeaving) },
                        modifier = if (movesSelected) Modifier.weight(1f) else Modifier,
                    )
                    val requestsSelected = state.activeTab == PeopleDocumentsTab.Requests
                    PeopleDoorTabButton(
                        glyph = "inbox",
                        label = stringResource(R.string.v13_ppl_door_requests),
                        count = state.waitingRequestsCount.takeIf { it > 0 },
                        accentBadge = true,
                        selected = requestsSelected,
                        testTag = "ppl_tab_requests",
                        onClick = { onSelectTab(PeopleDocumentsTab.Requests) },
                        modifier = if (requestsSelected) Modifier.weight(1f) else Modifier,
                    )
                    val docsSelected = state.activeTab == PeopleDocumentsTab.Documents
                    PeopleDoorTabButton(
                        glyph = "file",
                        label = stringResource(R.string.v13_ppl_door_documents),
                        count = state.documents.size.takeIf { it > 0 },
                        accentBadge = false,
                        selected = docsSelected,
                        testTag = "ppl_tab_documents",
                        onClick = { onSelectTab(PeopleDocumentsTab.Documents) },
                        modifier = if (docsSelected) Modifier.weight(1f) else Modifier,
                    )
                }
            }

            if (state.activeTab == PeopleDocumentsTab.Directory && !state.accessDenied) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FiveProtoSearchBar(
                        query = state.searchQuery,
                        onQueryChange = onSearchQueryChanged,
                        placeholder = stringResource(R.string.ppl_search_placeholder),
                        clearDescription = stringResource(R.string.ppl_cancel),
                        onSubmit = onSubmitSearch,
                        inputTestTag = "ppl_search_input",
                        modifier = Modifier.weight(1f),
                    )
                    FiveHrIconButton(
                        glyph = if (state.viewMode == PeopleViewMode.List) "grid" else "list",
                        description = stringResource(
                            if (state.viewMode == PeopleViewMode.List) {
                                R.string.v13_ppl_view_faces
                            } else {
                                R.string.v13_ppl_view_list
                            },
                        ),
                        onClick = onToggleViewMode,
                        enabled = true,
                        modifier = Modifier.testTag("ppl_view_toggle"),
                    )
                    FiveProtoPillButton(
                        label = stringResource(R.string.ppl_search_cta),
                        onClick = onSubmitSearch,
                        variant = FiveProtoButtonVariant.BrandBlue,
                        modifier = Modifier.testTag("ppl_search_submit"),
                    )
                }
            }

            when {
                state.isLoading -> PeopleLoadingCard(
                    isDocuments = state.activeTab == PeopleDocumentsTab.Documents,
                )
                state.errorMessage != null -> PeopleErrorCard(
                    message = peopleErrorMessage(state.errorMessage).orEmpty(),
                    onRetry = onRetry,
                )
                state.accessDenied -> PeopleDeniedCard(
                    onRequestAccess = onOpenRequestAccessDialog,
                )
                state.activeTab == PeopleDocumentsTab.Directory -> {
                    val availableLetters = remember(state.people, isRtl) {
                        state.people
                            .mapNotNull { p ->
                                val n = if (isRtl && !p.fullNameAr.isNullOrBlank()) p.fullNameAr else p.fullName
                                n.trim().firstOrNull()?.uppercaseChar()?.toString()
                            }
                            .distinct()
                            .sorted()
                    }
                    val displayedPeople = remember(state.people, localStatusFilter, sortDescending, selectedLetter, isRtl) {
                        val filtered = state.people.filter { p ->
                            val statusOk = when (localStatusFilter) {
                                "all" -> true
                                "active" -> p.status.equals("active", ignoreCase = true)
                                "on_leave" -> p.status.contains("leave", ignoreCase = true)
                                "inactive" -> p.status.equals("inactive", ignoreCase = true) || p.status.equals("terminated", ignoreCase = true) || p.status.equals("left", ignoreCase = true)
                                else -> true
                            }
                            val name = if (isRtl && !p.fullNameAr.isNullOrBlank()) p.fullNameAr else p.fullName
                            val letterOk = selectedLetter == null || name.trim().startsWith(selectedLetter!!, ignoreCase = true)
                            statusOk && letterOk
                        }
                        if (sortDescending) {
                            filtered.sortedByDescending { (if (isRtl && !it.fullNameAr.isNullOrBlank()) it.fullNameAr else it.fullName).lowercase(Locale.US) }
                        } else {
                            filtered.sortedBy { (if (isRtl && !it.fullNameAr.isNullOrBlank()) it.fullNameAr else it.fullName).lowercase(Locale.US) }
                        }
                    }

                    if (state.people.isNotEmpty()) {
                        PeopleFilterSortBar(
                            selectedStatus = localStatusFilter,
                            sortDescending = sortDescending,
                            selectedLetter = selectedLetter,
                            availableLetters = availableLetters,
                            onSelectStatus = { localStatusFilter = it },
                            onToggleSort = { sortDescending = !sortDescending },
                            onSelectLetter = { selectedLetter = it },
                        )
                    }

                    if (displayedPeople.isEmpty()) {
                        PeopleEmptyCard(
                            title = stringResource(R.string.ppl_empty_directory_title),
                            body = stringResource(R.string.ppl_empty_directory_body),
                        )
                    } else if (state.viewMode == PeopleViewMode.Faces) {
                        PeopleFaceWall(
                            people = displayedPeople,
                            isRtl = isRtl,
                            onPersonClick = onPersonClick,
                        )
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ppl_directory_list"),
                            verticalArrangement = Arrangement.spacedBy(spacing.Space2),
                        ) {
                            displayedPeople.forEach { person ->
                                PersonRowCard(
                                    person = person,
                                    isRtl = isRtl,
                                    onClick = { onPersonClick(person) },
                                )
                            }
                        }
                    }
                }
                state.activeTab == PeopleDocumentsTab.Teams -> {
                    PeoplePendingBackendCard(
                        glyph = "network",
                        title = stringResource(R.string.v13_ppl_teams_web_title),
                        body = stringResource(R.string.v13_ppl_teams_web_body),
                        testTag = "ppl_teams_unavailable",
                    )
                }
                state.activeTab == PeopleDocumentsTab.JoiningLeaving -> {
                    PeoplePendingBackendCard(
                        glyph = "moves",
                        title = stringResource(R.string.v13_ppl_moves_web_title),
                        body = stringResource(R.string.v13_ppl_moves_web_body),
                        testTag = "ppl_moves_unavailable",
                    )
                }
                state.activeTab == PeopleDocumentsTab.Requests -> {
                    PeopleRequestsDoorContent(
                        detailsRequests = state.waitingDetailsRequests,
                        serviceRequests = state.waitingServiceRequests,
                        busyId = state.isDecidingRequestId,
                        onDecideDetails = onDecideDetailsRequest,
                        onDecideService = onDecideServiceRequest,
                    )
                }
                else -> {
                    if (state.documents.isNotEmpty()) {
                        FiveProtoSearchBar(
                            query = docsSearchQuery,
                            onQueryChange = { docsSearchQuery = it },
                            placeholder = stringResource(R.string.v13_ppl_docs_search_placeholder),
                            clearDescription = stringResource(R.string.ppl_close),
                            inputTestTag = "ppl_docs_search",
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (!state.downloadError.isNullOrBlank()) {
                        val errText = when (state.downloadError) {
                            PeopleDocumentsUiState.DOWNLOAD_NOT_AVAILABLE ->
                                stringResource(R.string.ppl_doc_download_unavailable)
                            PeopleDocumentsUiState.DOWNLOAD_INVALID_URL ->
                                stringResource(R.string.ppl_doc_download_error)
                            else -> state.downloadError
                        }
                        Text(
                            text = errText,
                            style = textStyles.small,
                            color = FiveHrPalette.Failed,
                            modifier = Modifier.testTag("ppl_doc_download_error"),
                        )
                    }
                    if (state.documentsLimited) {
                        Text(stringResource(R.string.ppl_docs_latest_limit), style = textStyles.small,
                            color = FiveHrPalette.TextQuiet, modifier = Modifier.testTag("ppl_docs_limit"))
                    }
                    val filteredDocs = remember(state.documents, docsSearchQuery) {
                        val q = docsSearchQuery.trim().lowercase(Locale.US)
                        if (q.isEmpty()) state.documents else state.documents.filter { doc ->
                            doc.title.lowercase(Locale.US).contains(q) ||
                                doc.category.lowercase(Locale.US).contains(q) ||
                                doc.employeeName.orEmpty().lowercase(Locale.US).contains(q)
                        }
                    }
                    if (filteredDocs.isEmpty()) {
                        PeopleEmptyCard(
                            title = stringResource(R.string.ppl_empty_docs_title),
                            body = stringResource(R.string.ppl_empty_docs_body),
                        )
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ppl_documents_list"),
                            verticalArrangement = Arrangement.spacedBy(spacing.Space2),
                        ) {
                            filteredDocs.forEach { doc ->
                                DocumentRowCard(
                                    doc = doc,
                                    isDownloading = state.isDownloadingDocumentId == doc.id,
                                    onDownload = { onRequestDownload(doc.id) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (state.showDetailDialog && state.selectedPerson != null) {
        PersonDetailDialog(
            person = state.selectedPerson,
            presentationId = state.personPresentationId,
            documents = state.personDocuments,
            documentsStatus = state.personDocumentsStatus,
            documentsLimited = state.personDocumentsLimited,
            downloadingDocumentId = state.isDownloadingDocumentId,
            downloadError = state.downloadError,
            signInStatus = state.selectedPersonSignIn,
            signInCapabilityEpoch = state.signInCapabilityEpoch,
            isSignInBusy = state.isSignInActionBusy,
            signInPendingAction = state.signInPendingAction,
            generatedInviteLink = state.generatedInviteLink,
            signInMessage = state.signInActionMessage,
            isLoading = state.isDetailLoading,
            isRtl = isRtl,
            onOpenEdit = onOpenEditSheet,
            onInvite = onInvitePerson,
            onResetSignIn = onResetPersonSignIn,
            onRemoveAccess = onRemovePersonAccess,
            onValidateInviteLink = onValidateInviteLink,
            onOpenPersonDocuments = onOpenPersonDocuments,
            onDownloadDocument = onRequestDownload,
            onSelectPrevColleague = run {
                val idx = state.people.indexOfFirst { it.id == state.selectedPerson.id }
                if (idx > 0) {
                    { onPersonClick(state.people[idx - 1]) }
                } else {
                    null
                }
            },
            onSelectNextColleague = run {
                val idx = state.people.indexOfFirst { it.id == state.selectedPerson.id }
                if (idx >= 0 && idx < state.people.lastIndex) {
                    { onPersonClick(state.people[idx + 1]) }
                } else {
                    null
                }
            },
            onDismiss = onDismissDetail,
        )
    }

    if (state.showAddSheet) {
        AddPersonDialog(
            draft = state.addDraft,
            isSaving = state.isAddingPerson,
            isRetry = state.addSaveUnknown,
            errorMessage = peopleErrorMessage(state.addError),
            onDraftChanged = onAddDraftChanged,
            onSave = onSubmitAddPerson,
            onDismiss = onDismissAddPerson,
        )
    }

    if (state.showEditSheet) {
        PersonEditDialog(
            draft = state.editDraft,
            isSaving = state.isSavingPerson,
            isRetry = state.editSaveUnknown,
            errorMessage = peopleErrorMessage(state.editError),
            onFullNameChanged = onEditFullNameChanged,
            onJobTitleChanged = onEditJobTitleChanged,
            onDepartmentChanged = onEditDepartmentChanged,
            onPhoneChanged = onEditPhoneChanged,
            onSave = onSavePersonEdits,
            onDismiss = onDismissEditSheet,
        )
    }

    if (state.showRequestAccessDialog) {
        RequestAccessDialog(
            sectionTitle = stringResource(R.string.ppl_title),
            grantorCount = state.grantorCount,
            onDismiss = onDismissRequestAccessDialog,
            onSubmit = onSubmitAccessRequest,
            isPending = state.accessRequestPending,
            isSubmitting = state.isSubmittingAccessRequest,
        )
    }
}

@Composable
private fun PeopleDoorTabButton(
    glyph: String,
    label: String,
    count: Int?,
    accentBadge: Boolean,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val a11yLabel = if (count != null && count > 0) "$label ($count)" else label
    Row(
        modifier = modifier
            .heightIn(min = FiveHrTheme.spacing.MinTouchTarget)
            .widthIn(min = FiveHrTheme.spacing.MinTouchTarget)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) FiveHrPalette.Brand else FiveHrPalette.Surface)
            .clickable(onClick = onClick)
            .padding(horizontal = if (selected) 10.dp else 8.dp, vertical = 8.dp)
            .semantics { contentDescription = a11yLabel }
            .testTag(testTag),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FiveGlyph(
            name = glyph,
            modifier = Modifier.size(18.dp),
            tint = if (selected) FiveHrPalette.Surface else FiveHrPalette.Ink,
        )
        if (selected) {
            Text(
                text = label,
                modifier = Modifier.weight(1f, fill = false),
                style = FiveHrTheme.textStyles.smallBold,
                color = FiveHrPalette.Surface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (count != null && count > 0) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(
                        when {
                            selected -> FiveHrPalette.Surface.copy(alpha = 0.22f)
                            accentBadge -> FiveHrPalette.Attention
                            else -> FiveHrPalette.ProtoMutedSurface
                        },
                    )
                    .padding(horizontal = 5.dp, vertical = 1.dp),
            ) {
                Text(
                    text = count.toString(),
                    style = FiveHrTheme.textStyles.smallBold,
                    color = when {
                        selected -> FiveHrPalette.Surface
                        accentBadge -> FiveHrPalette.Surface
                        else -> FiveHrPalette.TextQuiet
                    },
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@Composable
private fun PeoplePendingBackendCard(
    glyph: String,
    title: String,
    body: String,
    testTag: String,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
        shape = RoundedCornerShape(18.dp),
        color = FiveHrPalette.Surface,
        shadowElevation = FiveHrTheme.elevation.Card,
        border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(FiveHrTheme.spacing.CardPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(FiveHrPalette.BrandTint),
                contentAlignment = Alignment.Center,
            ) {
                FiveGlyph(
                    name = glyph,
                    modifier = Modifier.size(26.dp),
                    tint = FiveHrPalette.Brand,
                )
            }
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
private fun PeopleFaceWall(
    people: List<PersonSummary>,
    isRtl: Boolean,
    onPersonClick: (PersonSummary) -> Unit,
) {
    val grouped = people.groupBy { it.department?.takeIf { d -> d.isNotBlank() } ?: "—" }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ppl_faces_grid"),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        grouped.forEach { (dept, members) ->
            Text(
                text = "$dept (${members.size})",
                style = FiveHrTheme.textStyles.smallBold,
                color = FiveHrPalette.TextQuiet,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            members.chunked(3).forEach { rowMembers ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    rowMembers.forEach { person ->
                        val displayName = if (isRtl && !person.fullNameAr.isNullOrBlank()) {
                            person.fullNameAr
                        } else {
                            person.fullName.ifBlank { person.id }
                        }
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onPersonClick(person) }
                                .testTag("ppl_person_${person.id}"),
                            shape = RoundedCornerShape(16.dp),
                            color = FiveHrPalette.Surface,
                            border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                FiveHrAvatar(name = displayName, size = 48.dp)
                                Text(
                                    text = displayName.substringBefore(" "),
                                    style = FiveHrTheme.textStyles.smallBold,
                                    color = FiveHrPalette.Ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                )
                                person.jobTitle?.takeIf { it.isNotBlank() }?.let { job ->
                                    Text(
                                        text = job,
                                        style = FiveHrTheme.textStyles.small,
                                        color = FiveHrPalette.TextQuiet,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                        }
                    }
                    repeat(3 - rowMembers.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun PeopleRequestsDoorContent(
    detailsRequests: List<DetailsRequestItem>,
    serviceRequests: List<ServiceRequestItem>,
    busyId: String?,
    onDecideDetails: (String, String) -> Unit,
    onDecideService: (String, String) -> Unit,
) {
    if (detailsRequests.isEmpty() && serviceRequests.isEmpty()) {
        PeopleEmptyCard(
            title = stringResource(R.string.v13_ppl_requests_empty_title),
            body = stringResource(R.string.v13_ppl_requests_empty_body),
        )
        return
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ppl_requests_list"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        detailsRequests.forEach { req ->
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ppl_detail_req_${req.id}"),
                shape = RoundedCornerShape(16.dp),
                color = FiveHrPalette.Surface,
                shadowElevation = FiveHrTheme.elevation.Card,
                border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
            ) {
                Column(
                    modifier = Modifier.padding(FiveHrTheme.spacing.CardPadding),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = req.employeeName.ifBlank { req.field },
                            style = FiveHrTheme.textStyles.itemTitle,
                            color = FiveHrPalette.Ink,
                        )
                        Text(
                            text = FiveTextRules.formatShortWhen(req.createdAt),
                            style = FiveHrTheme.textStyles.small,
                            color = FiveHrPalette.TextQuiet,
                        )
                    }
                    Text(
                        text = "${req.field.replace('_', ' ')}: ${req.value}",
                        style = FiveHrTheme.textStyles.body,
                        color = FiveHrPalette.Ink,
                    )
                    req.reason?.takeIf { it.isNotBlank() }?.let { reason ->
                        Text(
                            text = reason,
                            style = FiveHrTheme.textStyles.small,
                            color = FiveHrPalette.TextQuiet,
                        )
                    }
                    if (req.canDecide) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = { onDecideDetails(req.id, "declined") },
                                enabled = busyId == null,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = FiveHrTheme.spacing.MinTouchTarget)
                                    .testTag("ppl_req_decline_${req.id}"),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.v13_ppl_req_decline),
                                    style = FiveHrTheme.textStyles.buttonLabelDense,
                                    color = FiveHrPalette.Failed,
                                )
                            }
                            Button(
                                onClick = { onDecideDetails(req.id, "done") },
                                enabled = busyId == null,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = FiveHrTheme.spacing.MinTouchTarget)
                                    .testTag("ppl_req_approve_${req.id}"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = FiveHrPalette.Brand,
                                    contentColor = FiveHrPalette.Surface,
                                ),
                            ) {
                                Text(
                                    text = stringResource(R.string.v13_ppl_req_mark_done),
                                    style = FiveHrTheme.textStyles.buttonLabelDense,
                                )
                            }
                        }
                    }
                }
            }
        }
        serviceRequests.forEach { req ->
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ppl_service_req_${req.id}"),
                shape = RoundedCornerShape(16.dp),
                color = FiveHrPalette.Surface,
                shadowElevation = FiveHrTheme.elevation.Card,
                border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
            ) {
                Column(
                    modifier = Modifier.padding(FiveHrTheme.spacing.CardPadding),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = req.employeeName.ifBlank { req.kind },
                            style = FiveHrTheme.textStyles.itemTitle,
                            color = FiveHrPalette.Ink,
                        )
                        Text(
                            text = FiveTextRules.formatDateRange(req.startDate, req.endDate),
                            style = FiveHrTheme.textStyles.small,
                            color = FiveHrPalette.TextQuiet,
                        )
                    }
                    Text(
                        text = req.kind.replaceFirstChar { it.uppercase(Locale.US) },
                        style = FiveHrTheme.textStyles.smallBold,
                        color = FiveHrPalette.Brand,
                    )
                    if (req.canDecide) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = { onDecideService(req.id, "rejected") },
                                enabled = busyId == null,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = FiveHrTheme.spacing.MinTouchTarget),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.v13_ppl_req_decline),
                                    style = FiveHrTheme.textStyles.buttonLabelDense,
                                    color = FiveHrPalette.Failed,
                                )
                            }
                            Button(
                                onClick = { onDecideService(req.id, "approved") },
                                enabled = busyId == null,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = FiveHrTheme.spacing.MinTouchTarget),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = FiveHrPalette.Brand,
                                    contentColor = FiveHrPalette.Surface,
                                ),
                            ) {
                                Text(
                                    text = stringResource(R.string.v13_ppl_req_approve),
                                    style = FiveHrTheme.textStyles.buttonLabelDense,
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
private fun PersonRowCard(
    person: PersonSummary,
    isRtl: Boolean,
    onClick: () -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    val displayName = if (isRtl && !person.fullNameAr.isNullOrBlank()) {
        person.fullNameAr
    } else {
        person.fullName.ifBlank { person.id }
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("ppl_person_${person.id}"),
        shape = RoundedCornerShape(14.dp),
        color = FiveHrPalette.Surface,
        shadowElevation = FiveHrTheme.elevation.Card,
        border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = spacing.RowMinHeight)
                .padding(horizontal = spacing.RowPaddingHorizontal, vertical = spacing.RowPaddingVertical),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FiveHrAvatar(name = displayName, size = 40.dp)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = displayName,
                    style = textStyles.itemTitle,
                    color = FiveHrPalette.Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("ppl_person_name_${person.id}"),
                )
                val subtitle = FiveTextRules.formatJobAndTeam(person.jobTitle, person.department)
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        style = textStyles.small,
                        color = FiveHrPalette.TextQuiet,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            PersonStatusPill(status = person.status)
        }
    }
}

@Composable
private fun PersonStatusPill(status: String) {
    val normalized = status.trim().lowercase(Locale.US)
    val (bg, fg, labelRes) = when (normalized) {
        "active" -> Triple(FiveHrPalette.DoneTint, FiveHrPalette.OkInk, R.string.ppl_status_active)
        "on_leave", "onleave" -> Triple(FiveHrPalette.AttentionTint, FiveHrPalette.AttentionInk, R.string.ppl_status_on_leave)
        else -> Triple(FiveHrPalette.OffFill, FiveHrPalette.OffText, R.string.ppl_status_inactive)
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .padding(horizontal = FiveHrTheme.spacing.Space2, vertical = 2.dp),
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
private fun DocumentRowCard(
    doc: DocumentItem,
    isDownloading: Boolean,
    onDownload: () -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ppl_doc_${doc.id}"),
        shape = RoundedCornerShape(14.dp),
        color = FiveHrPalette.Surface,
        shadowElevation = FiveHrTheme.elevation.Card,
        border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = spacing.RowMinHeight)
                .padding(horizontal = spacing.RowPaddingHorizontal, vertical = spacing.RowPaddingVertical),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(spacing.Space1),
            ) {
                Text(
                    text = doc.title.ifBlank { doc.fileName.ifBlank { doc.id } },
                    style = textStyles.itemTitle,
                    color = FiveHrPalette.Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("ppl_doc_title_${doc.id}"),
                )
                val formattedDate = doc.uploadedAt?.takeIf { it.isNotBlank() }?.let { raw ->
                    FiveTextRules.formatShortWhen(raw).ifBlank { raw.take(10) }
                }
                val meta = listOfNotNull(
                    doc.category.takeIf { it.isNotBlank() },
                    formattedDate,
                ).joinToString(" · ")
                if (meta.isNotBlank()) {
                    Text(
                        text = meta,
                        style = textStyles.small,
                        color = FiveHrPalette.TextQuiet,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(modifier = Modifier.size(spacing.Space2))
            Button(
                onClick = onDownload,
                enabled = !isDownloading,
                modifier = Modifier
                    .heightIn(min = spacing.MinTouchTarget)
                    .testTag("ppl_doc_download_${doc.id}"),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = FiveHrPalette.BrandTint,
                    contentColor = FiveHrPalette.BrandInk,
                ),
            ) {
                Text(
                    text = if (isDownloading) {
                        stringResource(R.string.ppl_doc_downloading)
                    } else {
                        stringResource(R.string.ppl_doc_download_cta)
                    },
                    style = textStyles.buttonLabelDense,
                )
            }
        }
    }
}

@Composable
private fun PersonDetailDialog(
    person: PersonDetail,
    presentationId: Long?,
    documents: List<DocumentItem>,
    documentsStatus: PersonDocumentsStatus,
    documentsLimited: Boolean,
    downloadingDocumentId: String?,
    downloadError: String?,
    signInStatus: PersonSignInStatusResponse?,
    signInCapabilityEpoch: Long?,
    isSignInBusy: Boolean,
    signInPendingAction: String?,
    generatedInviteLink: String?,
    signInMessage: String?,
    isLoading: Boolean,
    isRtl: Boolean,
    onOpenEdit: () -> Unit,
    onInvite: () -> Unit,
    onResetSignIn: () -> Unit,
    onRemoveAccess: () -> Unit,
    onValidateInviteLink: (String) -> String?,
    onOpenPersonDocuments: () -> Unit,
    onDownloadDocument: (String) -> Unit = {},
    onSelectPrevColleague: (() -> Unit)? = null,
    onSelectNextColleague: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    val displayName = if (isRtl && !person.fullNameAr.isNullOrBlank()) {
        person.fullNameAr
    } else {
        person.fullName.ifBlank { person.id }
    }
    var detailTab by remember(person.id, presentationId) { mutableStateOf("about") }
    var inviteCopied by remember(presentationId, signInCapabilityEpoch, generatedInviteLink) { mutableStateOf(false) }
    var showConfirmReset by remember(person.id, presentationId, signInCapabilityEpoch) { mutableStateOf(false) }
    var showConfirmRemove by remember(person.id, presentationId, signInCapabilityEpoch) { mutableStateOf(false) }
    LaunchedEffect(detailTab, presentationId, isLoading) {
        if (detailTab == "docs" && !isLoading) onOpenPersonDocuments()
    }

    val personDocs = remember(documents, person.id) {
        documents.filter { documentBelongsToEmployee(it, person.id) }
    }

    FiveHrBottomSheet(
        title = displayName,
        onDismiss = onDismiss,
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
            ) {
                if (person.canEdit) {
                    FiveProtoPillButton(
                        label = stringResource(R.string.ppl_edit_cta),
                        onClick = onOpenEdit,
                        variant = FiveProtoButtonVariant.PrimaryBlack,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ppl_edit_cta"),
                    )
                }
                FiveProtoPillButton(
                    label = stringResource(R.string.ppl_close),
                    onClick = onDismiss,
                    variant = FiveProtoButtonVariant.MutedGrey,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ppl_detail_close"),
                )
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ppl_detail_dialog"),
            verticalArrangement = Arrangement.spacedBy(spacing.Space3),
        ) {
            // Hero row: avatar + status + prev/next colleague switcher + quick Call / Email buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    FiveHrAvatar(name = displayName, size = 46.dp)
                    PersonStatusPill(status = person.status)
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (onSelectPrevColleague != null || onSelectNextColleague != null) {
                        FiveHrIconButton(
                            glyph = "back",
                            description = stringResource(R.string.v13_ppl_prev_colleague),
                            onClick = { onSelectPrevColleague?.invoke() },
                            enabled = onSelectPrevColleague != null && !isLoading,
                            modifier = Modifier.testTag("ppl_prev_colleague"),
                        )
                        FiveHrIconButton(
                            glyph = "chevron",
                            description = stringResource(R.string.v13_ppl_next_colleague),
                            onClick = { onSelectNextColleague?.invoke() },
                            enabled = onSelectNextColleague != null && !isLoading,
                            modifier = Modifier.testTag("ppl_next_colleague"),
                        )
                    }
                    person.phone?.takeIf { it.isNotBlank() }?.let { phone ->
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone"))
                                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                        )
                                    }
                                }
                                .testTag("ppl_quick_call"),
                            shape = RoundedCornerShape(10.dp),
                            color = FiveHrPalette.BrandTint,
                        ) {
                            Text(
                                text = stringResource(R.string.v13_ppl_action_call),
                                style = textStyles.smallBold,
                                color = FiveHrPalette.Brand,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }
                    person.email?.takeIf { it.isNotBlank() }?.let { email ->
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$email"))
                                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                        )
                                    }
                                }
                                .testTag("ppl_quick_email"),
                            shape = RoundedCornerShape(10.dp),
                            color = FiveHrPalette.ProtoMutedSurface,
                        ) {
                            Text(
                                text = stringResource(R.string.v13_ppl_action_email),
                                style = textStyles.smallBold,
                                color = FiveHrPalette.Ink,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }

            if (isLoading) {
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
                        text = stringResource(R.string.ppl_loading_directory),
                        style = textStyles.small,
                        color = FiveHrPalette.TextQuiet,
                    )
                }
            }

            // Person Profile Tabs: About | Documents (Access controls stay visible on About when signInStatus != null)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ppl_detail_tabs"),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(
                    "about" to R.string.v13_ppl_tab_about,
                    "docs" to R.string.v13_ppl_tab_docs,
                ).forEach { (key, labelRes) ->
                    val on = detailTab == key
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { detailTab = key }
                            .testTag("ppl_detail_tab_$key"),
                        shape = RoundedCornerShape(10.dp),
                        color = if (on) FiveHrPalette.Brand else FiveHrPalette.ProtoMutedSurface,
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 8.dp)) {
                            Text(
                                text = stringResource(labelRes),
                                style = textStyles.smallBold,
                                color = if (on) FiveHrPalette.Surface else FiveHrPalette.Ink,
                            )
                        }
                    }
                }
            }

            if (detailTab == "docs") {
                if (documentsStatus == PersonDocumentsStatus.Loading || documentsStatus == PersonDocumentsStatus.NotLoaded) {
                    Text(stringResource(R.string.ppl_loading_documents), style = textStyles.body,
                        color = FiveHrPalette.TextQuiet, modifier = Modifier.testTag("ppl_person_docs_loading"))
                } else if (documentsStatus != PersonDocumentsStatus.Ready) {
                    Text(stringResource(R.string.ppl_person_docs_unavailable), style = textStyles.body,
                        color = FiveHrPalette.TextQuiet, modifier = Modifier.testTag("ppl_person_docs_unavailable"))
                    FiveProtoPillButton(label = stringResource(R.string.ppl_retry), onClick = onOpenPersonDocuments,
                        variant = FiveProtoButtonVariant.MutedGrey, modifier = Modifier.testTag("ppl_person_docs_retry"))
                } else if (personDocs.isEmpty()) {
                    Text(
                        text = stringResource(R.string.v13_ppl_person_docs_empty),
                        style = textStyles.body,
                        color = FiveHrPalette.TextQuiet,
                        modifier = Modifier.testTag("ppl_person_docs_empty"),
                    )
                } else {
                    if (documentsLimited) Text(stringResource(R.string.ppl_docs_latest_limit),
                        style = textStyles.small, color = FiveHrPalette.TextQuiet, modifier = Modifier.testTag("ppl_person_docs_limit"))
                    if (!downloadError.isNullOrBlank()) Text(
                        text = when (downloadError) {
                            PeopleDocumentsUiState.DOWNLOAD_NOT_AVAILABLE -> stringResource(R.string.ppl_doc_download_unavailable)
                            PeopleDocumentsUiState.DOWNLOAD_INVALID_URL -> stringResource(R.string.ppl_doc_download_error)
                            else -> downloadError
                        },
                        style = textStyles.small, color = FiveHrPalette.Failed,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        personDocs.forEach { doc ->
                            DocumentRowCard(
                                doc = doc,
                                isDownloading = downloadingDocumentId == doc.id,
                                onDownload = { onDownloadDocument(doc.id) },
                            )
                        }
                    }
                }
            } else {
                FiveProtoGroupedCard {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(spacing.Space2),
                    ) {
                        person.jobTitle?.takeIf { it.isNotBlank() }?.let {
                            DetailRow(label = stringResource(R.string.ppl_field_job_title), value = it)
                        }
                        person.department?.takeIf { it.isNotBlank() }?.let {
                            DetailRow(label = stringResource(R.string.ppl_field_department), value = it)
                        }
                        person.email?.takeIf { it.isNotBlank() }?.let {
                            DetailRow(label = stringResource(R.string.ppl_field_email), value = it)
                        }
                        person.phone?.takeIf { it.isNotBlank() }?.let {
                            DetailRow(label = stringResource(R.string.ppl_field_phone), value = it)
                        }
                        person.managerName?.takeIf { it.isNotBlank() }?.let {
                            DetailRow(label = stringResource(R.string.ppl_field_manager), value = it)
                        }
                        person.hireDate?.takeIf { it.isNotBlank() }?.let {
                            DetailRow(label = stringResource(R.string.ppl_field_hire_date), value = it)
                        }
                    }
                }
                if (signInStatus == null) {
                    val statusText = when {
                        isSignInBusy -> stringResource(R.string.ppl_signin_checking)
                        signInMessage == PeopleDocumentsUiState.INVITE_UNKNOWN -> stringResource(R.string.ppl_invite_unknown)
                        signInMessage == PeopleDocumentsUiState.SIGN_IN_UNKNOWN -> stringResource(R.string.ppl_signin_unknown)
                        signInMessage == PeopleDocumentsUiState.SIGN_IN_UNAVAILABLE -> stringResource(R.string.ppl_signin_unavailable)
                        signInMessage == PeopleDocumentsUiState.RESET_SENT -> stringResource(R.string.ppl_reset_sent) + " " + stringResource(R.string.ppl_signin_unavailable)
                        signInMessage == PeopleDocumentsUiState.ACCESS_REMOVED -> stringResource(R.string.ppl_access_removed) + " " + stringResource(R.string.ppl_signin_unavailable)
                        else -> signInMessage?.let { it + " " + stringResource(R.string.ppl_signin_unavailable) }
                    }
                    if (statusText != null) Text(statusText, style = textStyles.small, color = FiveHrPalette.TextQuiet)
                }
                if (signInStatus != null) {
                    val statusLabel = when (signInStatus.status) {
                        "connected" -> stringResource(R.string.v13_ppl_signin_connected)
                        "invited_pending" -> stringResource(R.string.v13_ppl_signin_pending)
                        "revoked" -> stringResource(R.string.v13_ppl_signin_revoked)
                        else -> stringResource(R.string.v13_ppl_signin_not_invited)
                    }
                    DetailRow(
                        label = stringResource(R.string.v13_ppl_signin_heading),
                        value = statusLabel,
                    )
                    if (!generatedInviteLink.isNullOrBlank()) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ppl_invite_link_box"),
                            shape = RoundedCornerShape(14.dp),
                            color = FiveHrPalette.BrandTint,
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.v13_ppl_invite_link_ready),
                                    style = textStyles.smallBold,
                                    color = FiveHrPalette.BrandInk,
                                )
                                Text(
                                    text = generatedInviteLink,
                                    style = textStyles.small,
                                    color = FiveHrPalette.Ink,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    FiveProtoPillButton(
                                        label = stringResource(
                                            if (inviteCopied) R.string.v13_ppl_copied else R.string.v13_ppl_copy_link,
                                        ),
                                        onClick = {
                                            onValidateInviteLink(generatedInviteLink)?.let { currentLink ->
                                                clipboard.setText(AnnotatedString(currentLink))
                                                inviteCopied = true
                                            }
                                        },
                                        variant = FiveProtoButtonVariant.PrimaryBlack,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("ppl_invite_copy_cta"),
                                    )
                                    FiveProtoPillButton(
                                        label = stringResource(R.string.v13_ppl_share_link),
                                        onClick = {
                                            onValidateInviteLink(generatedInviteLink)?.let { currentLink ->
                                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                    type = "text/plain"
                                                    putExtra(Intent.EXTRA_TEXT, currentLink)
                                                }
                                                runCatching {
                                                    context.startActivity(
                                                        Intent.createChooser(shareIntent, null)
                                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                                    )
                                                }
                                            }
                                        },
                                        variant = FiveProtoButtonVariant.MutedGrey,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("ppl_invite_share_cta"),
                                    )
                                }
                            }
                        }
                    } else if (!signInMessage.isNullOrBlank()) {
                        Text(
                            text = when (signInMessage) {
                                PeopleDocumentsUiState.INVITE_UNKNOWN -> stringResource(R.string.ppl_invite_unknown)
                                PeopleDocumentsUiState.SIGN_IN_UNKNOWN -> stringResource(R.string.ppl_signin_unknown)
                                PeopleDocumentsUiState.RESET_SENT -> stringResource(R.string.ppl_reset_sent)
                                PeopleDocumentsUiState.ACCESS_REMOVED -> stringResource(R.string.ppl_access_removed)
                                else -> signInMessage
                            },
                            style = textStyles.small,
                            color = FiveHrPalette.TextQuiet,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (signInStatus.can.invite) {
                            FiveProtoPillButton(
                                label = stringResource(R.string.v13_ppl_invite_link_cta),
                                onClick = onInvite,
                                enabled = !isSignInBusy && signInPendingAction == null,
                                variant = FiveProtoButtonVariant.BrandBlue,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("ppl_invite_cta"),
                            )
                        }
                        if (signInStatus.can.resetSignIn) {
                            FiveProtoPillButton(
                                label = stringResource(R.string.v13_ppl_reset_signin_cta),
                                onClick = { showConfirmReset = true },
                                enabled = !isSignInBusy && (signInPendingAction == null || signInPendingAction == "Reset"),
                                variant = FiveProtoButtonVariant.MutedGrey,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("ppl_reset_signin_cta"),
                            )
                        }
                        if (signInStatus.can.removeAccess) {
                            FiveProtoPillButton(
                                label = stringResource(R.string.v13_ppl_remove_access_cta),
                                onClick = { showConfirmRemove = true },
                                enabled = !isSignInBusy && (signInPendingAction == null || signInPendingAction == "Remove"),
                                variant = FiveProtoButtonVariant.Danger,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("ppl_remove_access_cta"),
                            )
                        }
                    }
                }
            }
        }
    }

    if (showConfirmReset) {
        AlertDialog(
            onDismissRequest = { showConfirmReset = false },
            containerColor = FiveHrPalette.Surface,
            modifier = Modifier.testTag("ppl_confirm_reset_dialog"),
            title = { Text(stringResource(R.string.v13_ppl_confirm_reset_title), style = textStyles.sectionTitle, color = FiveHrPalette.Ink) },
            text = { Text(stringResource(R.string.v13_ppl_confirm_reset_body), style = textStyles.body, color = FiveHrPalette.TextQuiet) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showConfirmReset = false
                        onResetSignIn()
                    },
                    modifier = Modifier.testTag("ppl_confirm_reset_yes"),
                ) {
                    Text(stringResource(R.string.v13_ppl_reset_signin_cta), color = FiveHrPalette.Brand)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmReset = false }) {
                    Text(stringResource(R.string.v13_cancel), color = FiveHrPalette.TextQuiet)
                }
            },
        )
    }

    if (showConfirmRemove) {
        AlertDialog(
            onDismissRequest = { showConfirmRemove = false },
            containerColor = FiveHrPalette.Surface,
            modifier = Modifier.testTag("ppl_confirm_remove_dialog"),
            title = { Text(stringResource(R.string.v13_ppl_confirm_remove_title), style = textStyles.sectionTitle, color = FiveHrPalette.Ink) },
            text = { Text(stringResource(R.string.v13_ppl_confirm_remove_body), style = textStyles.body, color = FiveHrPalette.TextQuiet) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showConfirmRemove = false
                        onRemoveAccess()
                    },
                    modifier = Modifier.testTag("ppl_confirm_remove_yes"),
                ) {
                    Text(stringResource(R.string.v13_ppl_remove_access_cta), color = FiveHrPalette.Failed)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmRemove = false }) {
                    Text(stringResource(R.string.v13_cancel), color = FiveHrPalette.TextQuiet)
                }
            },
        )
    }
}

@Composable
private fun PersonEditDialog(
    draft: PersonEditDraft,
    isSaving: Boolean,
    isRetry: Boolean,
    errorMessage: String?,
    onFullNameChanged: (String) -> Unit,
    onJobTitleChanged: (String) -> Unit,
    onDepartmentChanged: (String) -> Unit,
    onPhoneChanged: (String) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    FiveHrBottomSheet(
        title = stringResource(R.string.ppl_edit_title),
        onDismiss = onDismiss,
        canDismiss = { !isSaving },
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
            ) {
                FiveProtoPillButton(
                    label = stringResource(R.string.ppl_cancel),
                    onClick = onDismiss,
                    enabled = !isSaving,
                    variant = FiveProtoButtonVariant.MutedGrey,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ppl_edit_cancel"),
                )
                FiveProtoPillButton(
                    label = if (isSaving) {
                        stringResource(R.string.ppl_saving)
                    } else if (isRetry) {
                        stringResource(R.string.ppl_retry)
                    } else {
                        stringResource(R.string.ppl_save)
                    },
                    onClick = onSave,
                    enabled = !isSaving,
                    variant = FiveProtoButtonVariant.PrimaryBlack,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ppl_edit_save"),
                )
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ppl_edit_dialog"),
            verticalArrangement = Arrangement.spacedBy(spacing.Space3),
        ) {
            FiveProtoField(
                value = draft.fullName,
                onValueChange = onFullNameChanged,
                label = stringResource(R.string.ppl_field_full_name),
                enabled = !isSaving && !isRetry,
                inputTestTag = "ppl_edit_name",
            )
            FiveProtoField(
                value = draft.jobTitle,
                onValueChange = onJobTitleChanged,
                label = stringResource(R.string.ppl_field_job_title),
                enabled = !isSaving && !isRetry,
                inputTestTag = "ppl_edit_job_title",
            )
            FiveProtoField(
                value = draft.department,
                onValueChange = onDepartmentChanged,
                label = stringResource(R.string.ppl_field_department),
                enabled = !isSaving && !isRetry,
                inputTestTag = "ppl_edit_department",
            )
            FiveProtoField(
                value = draft.phone,
                onValueChange = onPhoneChanged,
                label = stringResource(R.string.ppl_field_phone),
                keyboardType = KeyboardType.Phone,
                enabled = !isSaving && !isRetry,
                inputTestTag = "ppl_edit_phone",
            )
            if (!errorMessage.isNullOrBlank()) {
                Text(
                    text = errorMessage,
                    style = textStyles.smallBold,
                    color = FiveHrPalette.Failed,
                    modifier = Modifier.testTag("ppl_edit_error"),
                )
            }
        }
    }
}

@Composable
private fun DetailRow(
    label: String,
    value: String,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = FiveHrTheme.textStyles.smallBold,
            color = FiveHrPalette.TextQuiet,
        )
        Text(
            text = value,
            style = FiveHrTheme.textStyles.body,
            color = FiveHrPalette.Ink,
        )
        HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
    }
}

@Composable
private fun PeopleLoadingCard(isDocuments: Boolean) {
    PeopleCard(modifier = Modifier.testTag("ppl_loading")) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = FiveHrTheme.spacing.Space4),
            horizontalArrangement = Arrangement.spacedBy(FiveHrTheme.spacing.Space3, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
                color = FiveHrPalette.Brand,
            )
            Text(
                text = if (isDocuments) {
                    stringResource(R.string.ppl_loading_documents)
                } else {
                    stringResource(R.string.ppl_loading_directory)
                },
                style = FiveHrTheme.textStyles.body,
                color = FiveHrPalette.TextQuiet,
            )
        }
    }
}

@Composable
private fun AddPersonDialog(
    draft: AddPersonDraft,
    isSaving: Boolean,
    isRetry: Boolean,
    errorMessage: String?,
    onDraftChanged: ((AddPersonDraft) -> AddPersonDraft) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    FiveHrBottomSheet(
        title = stringResource(R.string.v13_ppl_add_person),
        onDismiss = onDismiss,
        canDismiss = { !isSaving },
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
            ) {
                FiveProtoPillButton(
                    label = stringResource(R.string.ppl_cancel),
                    onClick = onDismiss,
                    enabled = !isSaving,
                    variant = FiveProtoButtonVariant.MutedGrey,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ppl_add_cancel"),
                )
                FiveProtoPillButton(
                    label = if (isSaving) {
                        stringResource(R.string.ppl_saving)
                    } else if (isRetry) {
                        stringResource(R.string.ppl_retry)
                    } else {
                        stringResource(R.string.v13_ppl_add_submit)
                    },
                    onClick = onSave,
                    enabled = !isSaving && draft.fullName.isNotBlank(),
                    variant = FiveProtoButtonVariant.PrimaryBlack,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ppl_add_submit"),
                )
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ppl_add_dialog"),
            verticalArrangement = Arrangement.spacedBy(spacing.Space3),
        ) {
            FiveProtoField(
                value = draft.fullName,
                onValueChange = { v -> onDraftChanged { it.copy(fullName = v) } },
                label = stringResource(R.string.ppl_field_full_name),
                enabled = !isSaving && !isRetry,
                inputTestTag = "ppl_add_name",
            )
            FiveProtoField(
                value = draft.email,
                onValueChange = { v -> onDraftChanged { it.copy(email = v) } },
                label = stringResource(R.string.v13_ppl_email_label),
                keyboardType = KeyboardType.Email,
                enabled = !isSaving && !isRetry,
                inputTestTag = "ppl_add_email",
            )
            FiveProtoField(
                value = draft.phone,
                onValueChange = { v -> onDraftChanged { it.copy(phone = v) } },
                label = stringResource(R.string.ppl_field_phone),
                keyboardType = KeyboardType.Phone,
                enabled = !isSaving && !isRetry,
                inputTestTag = "ppl_add_phone",
            )
            FiveProtoField(
                value = draft.jobTitle,
                onValueChange = { v -> onDraftChanged { it.copy(jobTitle = v) } },
                label = stringResource(R.string.ppl_field_job_title),
                enabled = !isSaving && !isRetry,
                inputTestTag = "ppl_add_job_title",
            )
            FiveProtoField(
                value = draft.department,
                onValueChange = { v -> onDraftChanged { it.copy(department = v) } },
                label = stringResource(R.string.ppl_field_department),
                enabled = !isSaving && !isRetry,
                inputTestTag = "ppl_add_department",
            )
            FiveProtoField(
                value = draft.code,
                onValueChange = { v -> onDraftChanged { it.copy(code = v) } },
                label = stringResource(R.string.v13_ppl_code_label),
                enabled = !isSaving && !isRetry,
                inputTestTag = "ppl_add_code",
            )
            if (!errorMessage.isNullOrBlank()) {
                Text(
                    text = errorMessage,
                    style = textStyles.smallBold,
                    color = FiveHrPalette.Failed,
                    modifier = Modifier.testTag("ppl_add_error"),
                )
            }
        }
    }
}

@Composable
private fun peopleErrorMessage(message: String?): String? = when (message) {
    PeopleDocumentsUiState.EDIT_NOT_CONFIRMED -> stringResource(R.string.ppl_edit_not_confirmed)
    PeopleDocumentsUiState.EDIT_RELOAD_REQUIRED -> stringResource(R.string.ppl_edit_reload_required)
    PeopleDocumentsUiState.PEOPLE_SCOPE_RETIRED -> stringResource(R.string.ppl_scope_retired)
    PeopleDocumentsUiState.PEOPLE_EDIT_CONFLICT -> stringResource(R.string.ppl_edit_conflict)
    PeopleDocumentsUiState.PEOPLE_SAVE_UNKNOWN -> stringResource(R.string.ppl_save_unknown)
    PeopleDocumentsUiState.PEOPLE_BAD_DETAIL -> stringResource(R.string.ppl_bad_detail)
    else -> message
}

@Composable
private fun PeopleErrorCard(
    message: String,
    onRetry: () -> Unit,
) {
    PeopleCard(modifier = Modifier.testTag("ppl_error")) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(FiveHrTheme.spacing.Space3),
        ) {
            FiveHrBlueRingMedallion(glyph = "alert", isError = true, size = 76.dp)
            Text(
                text = stringResource(R.string.ppl_error_title),
                style = FiveHrTheme.textStyles.sectionTitle,
                color = FiveHrPalette.Failed,
                textAlign = TextAlign.Center,
            )
            Text(
                text = message.ifBlank { stringResource(R.string.auth_error_generic) },
                style = FiveHrTheme.textStyles.body,
                color = FiveHrPalette.TextQuiet,
                textAlign = TextAlign.Center,
            )
            Button(
                onClick = onRetry,
                modifier = Modifier
                    .heightIn(min = FiveHrTheme.spacing.MinTouchTarget)
                    .testTag("ppl_retry_button"),
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = FiveHrPalette.Brand,
                    contentColor = FiveHrPalette.Surface,
                ),
            ) {
                Text(
                    text = stringResource(R.string.ppl_retry),
                    style = FiveHrTheme.textStyles.buttonLabelDense,
                )
            }
        }
    }
}

@Composable
private fun PeopleDeniedCard(
    onRequestAccess: () -> Unit,
) {
    PeopleCard(modifier = Modifier.testTag("ppl_denied_card")) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(FiveHrTheme.spacing.Space3),
        ) {
            FiveHrBlueRingMedallion(glyph = "lock", size = 76.dp)
            Text(
                text = stringResource(R.string.ppl_denied_title),
                style = FiveHrTheme.textStyles.sectionTitle,
                color = FiveHrPalette.Ink,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.ppl_denied_body),
                style = FiveHrTheme.textStyles.body,
                color = FiveHrPalette.TextQuiet,
                textAlign = TextAlign.Center,
            )
            Button(
                onClick = onRequestAccess,
                modifier = Modifier
                    .heightIn(min = FiveHrTheme.spacing.MinTouchTarget)
                    .testTag("ppl_request_access_cta"),
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = FiveHrPalette.Brand,
                    contentColor = FiveHrPalette.Surface,
                ),
            ) {
                Text(
                    text = stringResource(R.string.ppl_request_access_cta),
                    style = FiveHrTheme.textStyles.buttonLabelDense,
                )
            }
        }
    }
}

@Composable
private fun PeopleEmptyCard(
    title: String,
    body: String,
) {
    PeopleCard(modifier = Modifier.testTag("ppl_empty")) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(FiveHrTheme.spacing.Space2),
        ) {
            Image(
                painter = painterResource(R.drawable.proto_illu_nothing),
                contentDescription = null,
                modifier = Modifier.size(116.dp),
            )
            Text(
                text = title,
                style = FiveHrTheme.textStyles.sectionTitle,
                color = FiveHrPalette.Ink,
                textAlign = TextAlign.Center,
            )
            Text(
                text = body,
                style = FiveHrTheme.textStyles.body,
                color = FiveHrPalette.TextQuiet,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun PeopleCard(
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
