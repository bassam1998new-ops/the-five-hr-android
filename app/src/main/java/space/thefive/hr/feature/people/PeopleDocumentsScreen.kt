package space.thefive.hr.feature.people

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import space.thefive.hr.R
import space.thefive.hr.core.network.DocumentItem
import space.thefive.hr.core.network.PersonDetail
import space.thefive.hr.core.network.PersonSummary
import space.thefive.hr.core.ui.RequestAccessDialog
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
    modifier: Modifier = Modifier,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    LaunchedEffect(state.pendingDownloadUrl) {
        val url = state.pendingDownloadUrl ?: return@LaunchedEffect
        onOpenDownloadUrl(url)
        onDownloadUrlConsumed()
    }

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
                        .testTag("ppl_back"),
                ) {
                    Text(
                        text = stringResource(R.string.ppl_back),
                        style = textStyles.buttonLabelDense,
                        color = FiveHrPalette.Brand,
                    )
                }
                Text(
                    text = stringResource(R.string.ppl_title),
                    style = textStyles.sectionTitle,
                    color = FiveHrPalette.Ink,
                    modifier = Modifier.testTag("ppl_title"),
                )
                Spacer(modifier = Modifier.size(spacing.MinTouchTarget))
            }

            // Segmented toggle: Directory / Documents
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ppl_tab_bar"),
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
                    SegmentedTabButton(
                        label = stringResource(R.string.ppl_tab_directory),
                        selected = state.activeTab == PeopleDocumentsTab.Directory,
                        testTag = "ppl_tab_directory",
                        onClick = { onSelectTab(PeopleDocumentsTab.Directory) },
                        modifier = Modifier.weight(1f),
                    )
                    SegmentedTabButton(
                        label = stringResource(R.string.ppl_tab_documents),
                        selected = state.activeTab == PeopleDocumentsTab.Documents,
                        testTag = "ppl_tab_documents",
                        onClick = { onSelectTab(PeopleDocumentsTab.Documents) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            if (state.activeTab == PeopleDocumentsTab.Directory && !state.accessDenied) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = state.searchQuery,
                        onValueChange = onSearchQueryChanged,
                        singleLine = true,
                        placeholder = {
                            Text(
                                text = stringResource(R.string.ppl_search_placeholder),
                                style = textStyles.small,
                                color = FiveHrPalette.TextQuiet,
                            )
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = FiveHrPalette.Brand,
                            unfocusedBorderColor = FiveHrPalette.Line,
                            focusedContainerColor = FiveHrPalette.Surface,
                            unfocusedContainerColor = FiveHrPalette.Surface,
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ppl_search_input"),
                    )
                    Button(
                        onClick = onSubmitSearch,
                        modifier = Modifier
                            .heightIn(min = spacing.MinTouchTarget)
                            .testTag("ppl_search_submit"),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = FiveHrPalette.Brand,
                            contentColor = FiveHrPalette.Surface,
                        ),
                    ) {
                        Text(
                            text = stringResource(R.string.ppl_search_cta),
                            style = textStyles.buttonLabelDense,
                        )
                    }
                }
            }

            when {
                state.isLoading -> PeopleLoadingCard(
                    isDocuments = state.activeTab == PeopleDocumentsTab.Documents,
                )
                state.errorMessage != null -> PeopleErrorCard(
                    message = state.errorMessage,
                    onRetry = onRetry,
                )
                state.accessDenied -> PeopleDeniedCard(
                    onRequestAccess = onOpenRequestAccessDialog,
                )
                state.activeTab == PeopleDocumentsTab.Directory -> {
                    if (state.people.isEmpty()) {
                        PeopleEmptyCard(
                            title = stringResource(R.string.ppl_empty_directory_title),
                            body = stringResource(R.string.ppl_empty_directory_body),
                        )
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ppl_directory_list"),
                            verticalArrangement = Arrangement.spacedBy(spacing.Space2),
                        ) {
                            state.people.forEach { person ->
                                PersonRowCard(
                                    person = person,
                                    isRtl = isRtl,
                                    onClick = { onPersonClick(person) },
                                )
                            }
                        }
                    }
                }
                else -> {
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
                    if (state.documents.isEmpty()) {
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
                            state.documents.forEach { doc ->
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
            isLoading = state.isDetailLoading,
            isRtl = isRtl,
            onOpenEdit = onOpenEditSheet,
            onDismiss = onDismissDetail,
        )
    }

    if (state.showEditSheet) {
        PersonEditDialog(
            draft = state.editDraft,
            isSaving = state.isSavingPerson,
            errorMessage = state.editError,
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
private fun SegmentedTabButton(
    label: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .heightIn(min = FiveHrTheme.spacing.MinTouchTarget)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) FiveHrPalette.Brand else FiveHrPalette.Surface)
            .clickable(onClick = onClick)
            .padding(horizontal = FiveHrTheme.spacing.Space3, vertical = FiveHrTheme.spacing.Space2)
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = FiveHrTheme.textStyles.smallBold,
            color = if (selected) FiveHrPalette.Surface else FiveHrPalette.Ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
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
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(spacing.Space1),
            ) {
                Text(
                    text = displayName,
                    style = textStyles.itemTitle,
                    color = FiveHrPalette.Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("ppl_person_name_${person.id}"),
                )
                val subtitle = listOfNotNull(
                    person.jobTitle?.takeIf { it.isNotBlank() },
                    person.department?.takeIf { it.isNotBlank() },
                ).joinToString(" · ")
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
            Spacer(modifier = Modifier.size(spacing.Space2))
            PersonStatusPill(status = person.status)
        }
    }
}

@Composable
private fun PersonStatusPill(status: String) {
    val normalized = status.trim().lowercase(Locale.US)
    val (bg, fg, labelRes) = when (normalized) {
        "active" -> Triple(FiveHrPalette.DoneTint, FiveHrPalette.DoneInk, R.string.ppl_status_active)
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
                val meta = listOfNotNull(
                    doc.category.takeIf { it.isNotBlank() },
                    doc.uploadedAt?.takeIf { it.isNotBlank() },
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
    isLoading: Boolean,
    isRtl: Boolean,
    onOpenEdit: () -> Unit,
    onDismiss: () -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    val displayName = if (isRtl && !person.fullNameAr.isNullOrBlank()) {
        person.fullNameAr
    } else {
        person.fullName.ifBlank { person.id }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = FiveHrPalette.Surface,
        modifier = Modifier.testTag("ppl_detail_dialog"),
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = displayName,
                    style = textStyles.sectionTitle,
                    color = FiveHrPalette.Ink,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.size(spacing.Space2))
                PersonStatusPill(status = person.status)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(spacing.Space2),
            ) {
                if (isLoading) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(spacing.Space2, Alignment.CenterHorizontally),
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
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.Space2)) {
                if (person.canEdit) {
                    Button(
                        onClick = onOpenEdit,
                        modifier = Modifier
                            .heightIn(min = spacing.MinTouchTarget)
                            .testTag("ppl_edit_cta"),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = FiveHrPalette.Brand,
                            contentColor = FiveHrPalette.Surface,
                        ),
                    ) {
                        Text(
                            text = stringResource(R.string.ppl_edit_cta),
                            style = textStyles.buttonLabelDense,
                        )
                    }
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .heightIn(min = spacing.MinTouchTarget)
                        .testTag("ppl_detail_close"),
                ) {
                    Text(
                        text = stringResource(R.string.ppl_close),
                        style = textStyles.buttonLabelDense,
                        color = FiveHrPalette.Brand,
                    )
                }
            }
        },
    )
}

@Composable
private fun PersonEditDialog(
    draft: PersonEditDraft,
    isSaving: Boolean,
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
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = FiveHrPalette.Surface,
        modifier = Modifier.testTag("ppl_edit_dialog"),
        title = {
            Text(
                text = stringResource(R.string.ppl_edit_title),
                style = textStyles.sectionTitle,
                color = FiveHrPalette.Ink,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(spacing.Space2),
            ) {
                OutlinedTextField(
                    value = draft.fullName,
                    onValueChange = onFullNameChanged,
                    label = { Text(stringResource(R.string.ppl_field_full_name)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ppl_edit_name"),
                )
                OutlinedTextField(
                    value = draft.jobTitle,
                    onValueChange = onJobTitleChanged,
                    label = { Text(stringResource(R.string.ppl_field_job_title)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ppl_edit_job_title"),
                )
                OutlinedTextField(
                    value = draft.department,
                    onValueChange = onDepartmentChanged,
                    label = { Text(stringResource(R.string.ppl_field_department)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ppl_edit_department"),
                )
                OutlinedTextField(
                    value = draft.phone,
                    onValueChange = onPhoneChanged,
                    label = { Text(stringResource(R.string.ppl_field_phone)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ppl_edit_phone"),
                )
                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        style = textStyles.small,
                        color = FiveHrPalette.Failed,
                        modifier = Modifier.testTag("ppl_edit_error"),
                    )
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.Space2)) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .heightIn(min = spacing.MinTouchTarget)
                        .testTag("ppl_edit_cancel"),
                ) {
                    Text(
                        text = stringResource(R.string.ppl_cancel),
                        style = textStyles.buttonLabelDense,
                        color = FiveHrPalette.TextQuiet,
                    )
                }
                Button(
                    onClick = onSave,
                    enabled = !isSaving,
                    modifier = Modifier
                        .heightIn(min = spacing.MinTouchTarget)
                        .testTag("ppl_edit_save"),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = FiveHrPalette.Brand,
                        contentColor = FiveHrPalette.Surface,
                    ),
                ) {
                    Text(
                        text = if (isSaving) {
                            stringResource(R.string.ppl_saving)
                        } else {
                            stringResource(R.string.ppl_save)
                        },
                        style = textStyles.buttonLabelDense,
                    )
                }
            }
        },
    )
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
private fun PeopleErrorCard(
    message: String,
    onRetry: () -> Unit,
) {
    PeopleCard(modifier = Modifier.testTag("ppl_error")) {
        Column(verticalArrangement = Arrangement.spacedBy(FiveHrTheme.spacing.Space3)) {
            Text(
                text = stringResource(R.string.ppl_error_title),
                style = FiveHrTheme.textStyles.sectionTitle,
                color = FiveHrPalette.Failed,
            )
            Text(
                text = message.ifBlank { stringResource(R.string.auth_error_generic) },
                style = FiveHrTheme.textStyles.body,
                color = FiveHrPalette.TextQuiet,
            )
            Button(
                onClick = onRetry,
                modifier = Modifier
                    .heightIn(min = FiveHrTheme.spacing.MinTouchTarget)
                    .testTag("ppl_retry_button"),
                shape = RoundedCornerShape(10.dp),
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
        Column(verticalArrangement = Arrangement.spacedBy(FiveHrTheme.spacing.Space3)) {
            Text(
                text = stringResource(R.string.ppl_denied_title),
                style = FiveHrTheme.textStyles.sectionTitle,
                color = FiveHrPalette.Ink,
            )
            Text(
                text = stringResource(R.string.ppl_denied_body),
                style = FiveHrTheme.textStyles.body,
                color = FiveHrPalette.TextQuiet,
            )
            Button(
                onClick = onRequestAccess,
                modifier = Modifier
                    .heightIn(min = FiveHrTheme.spacing.MinTouchTarget)
                    .testTag("ppl_request_access_cta"),
                shape = RoundedCornerShape(10.dp),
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
        Column(verticalArrangement = Arrangement.spacedBy(FiveHrTheme.spacing.Space1)) {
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
