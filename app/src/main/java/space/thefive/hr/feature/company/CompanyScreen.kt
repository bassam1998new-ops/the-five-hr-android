package space.thefive.hr.feature.company

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import space.thefive.hr.R
import space.thefive.hr.core.network.CompanyCalendarEvent
import space.thefive.hr.core.network.CompanyOperationsItem
import space.thefive.hr.core.network.CompanySearchResult
import space.thefive.hr.core.network.CompanySettingsOverview
import space.thefive.hr.core.network.CompanyTaskItem
import space.thefive.hr.core.network.ReportsChartsResponse
import space.thefive.hr.core.network.formatMinorUnits
import space.thefive.hr.core.ui.RequestAccessDialog
import space.thefive.hr.ui.components.FiveHrGroupRow
import space.thefive.hr.ui.components.FiveHrGroupedList
import space.thefive.hr.ui.components.FiveHrSkeleton
import space.thefive.hr.ui.components.FiveHrIconBackButton
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrPalette
import space.thefive.hr.ui.theme.FiveHrTheme
import java.util.Locale

/**
 * Slice 10 Company Hub screen (`feature/company`):
 * Settings (company overview, optimistic notification toggles, direct navigation rows to
 * Billing, Security & Sessions, and Language), Tasks & Calendar, Operations (filtered across
 * projects, assets, finance, reports, audit, updates), Workspace Search, Support ticket form,
 * and shared `RequestAccessDialog` on HTTP 403.
 *
 * Uses Settings V85 light-only tokens, tabular Latin digits (`0-9`), >= 48.dp touch targets,
 * and EN (LTR) + AR (RTL) parity.
 */
@Composable
fun CompanyScreen(
    state: CompanyUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onSelectTab: (CompanySectionTab) -> Unit,
    onSearchQueryChanged: (String) -> Unit,
    onSubmitSearch: () -> Unit,
    onClearSearch: () -> Unit,
    onTogglePushApprovals: (Boolean) -> Unit,
    onTogglePushPayroll: (Boolean) -> Unit,
    onTogglePushAnnouncements: (Boolean) -> Unit,
    onSelectOperationsCategory: (String) -> Unit,
    onToggleTaskStatus: (CompanyTaskItem, String) -> Unit,
    onSupportSubjectChanged: (String) -> Unit,
    onSupportMessageChanged: (String) -> Unit,
    onSubmitSupportTicket: (String) -> Unit,
    onOpenBilling: () -> Unit,
    onOpenSessions: () -> Unit,
    onToggleLanguage: () -> Unit,
    onOpenRequestAccessDialog: () -> Unit,
    onDismissRequestAccessDialog: () -> Unit,
    onSubmitAccessRequest: (String) -> Unit,
    onOpenDina: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    val toastTaskUpdated = stringResource(R.string.cmp_toast_task_updated)
    val toastSupportSent = stringResource(R.string.cmp_toast_support_sent)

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
                    .heightIn(min = spacing.MinTouchTarget)
                    .padding(end = spacing.Space2),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.Space1),
            ) {
                FiveHrIconBackButton(
                    onClick = onBack,
                    description = stringResource(R.string.cmp_back),
                    modifier = Modifier.testTag("cmp_back"),
                )
                Text(
                    text = stringResource(R.string.cmp_title),
                    style = textStyles.sectionTitle.copy(fontSize = 20.sp, lineHeight = 26.sp),
                    color = FiveHrPalette.Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("cmp_title"),
                )
            }

            // Workspace search bar
            if (!state.isDenied) {
                CompanySearchBar(
                    query = state.searchQuery,
                    isSearching = state.isSearching,
                    onQueryChanged = onSearchQueryChanged,
                    onSubmitSearch = onSubmitSearch,
                    onClearSearch = onClearSearch,
                )
            }

            if (state.hasSearched || state.isSearching || state.searchResults.isNotEmpty()) {
                CompanySearchResultsCard(
                    results = state.searchResults,
                    isSearching = state.isSearching,
                )
            }

            // Section tabs
            if (!state.isDenied) {
                CompanySectionTabBar(
                    activeTab = state.activeTab,
                    onSelectTab = onSelectTab,
                )
            }

            if (!state.actionErrorMessage.isNullOrBlank() && !state.isDenied) {
                CompanyInlineErrorBanner(
                    message = resolveCompanyErrorText(state.actionErrorMessage),
                )
            }

            when {
                state.isLoading -> CompanyLoadingCard()
                state.isDenied -> CompanyDeniedCard(onRequestAccess = onOpenRequestAccessDialog)
                state.errorMessage != null && state.settings == null -> CompanyErrorCard(
                    message = resolveCompanyErrorText(state.errorMessage),
                    onRetry = onRetry,
                )
                else -> when (state.activeTab) {
                    CompanySectionTab.Settings -> SettingsTabContent(
                        settings = state.settings,
                        isBusy = state.isBusy,
                        onTogglePushApprovals = onTogglePushApprovals,
                        onTogglePushPayroll = onTogglePushPayroll,
                        onTogglePushAnnouncements = onTogglePushAnnouncements,
                        onOpenBilling = onOpenBilling,
                        onOpenSessions = onOpenSessions,
                        onToggleLanguage = onToggleLanguage,
                    )
                    CompanySectionTab.Tasks -> TasksAndCalendarTabContent(
                        tasks = state.tasks,
                        events = state.events,
                        isBusy = state.isBusy,
                        onToggleTaskStatus = { task ->
                            onToggleTaskStatus(task, toastTaskUpdated)
                        },
                    )
                    CompanySectionTab.Operations -> OperationsTabContent(
                        operations = state.filteredOperations,
                        selectedCategory = state.selectedOperationsCategory,
                        reportsCharts = state.reportsCharts,
                        isLoadingCharts = state.isLoadingCharts,
                        onSelectCategory = onSelectOperationsCategory,
                        onOpenDina = onOpenDina,
                    )
                    CompanySectionTab.Support -> SupportTabContent(
                        subject = state.supportSubject,
                        message = state.supportMessage,
                        validationError = state.supportValidationError,
                        submitted = state.supportSubmitted,
                        isBusy = state.isBusy,
                        onSubjectChanged = onSupportSubjectChanged,
                        onMessageChanged = onSupportMessageChanged,
                        onSubmit = { onSubmitSupportTicket(toastSupportSent) },
                    )
                }
            }

            Spacer(modifier = Modifier.height(spacing.Space4))
        }
    }

    if (state.showRequestAccessDialog) {
        RequestAccessDialog(
            sectionTitle = stringResource(R.string.cmp_title),
            grantorCount = state.grantorCount,
            onDismiss = onDismissRequestAccessDialog,
            onSubmit = onSubmitAccessRequest,
            isPending = state.accessRequestPending,
            isSubmitting = state.isSubmittingAccessRequest,
        )
    }
}

@Composable
private fun CompanySearchBar(
    query: String,
    isSearching: Boolean,
    onQueryChanged: (String) -> Unit,
    onSubmitSearch: () -> Unit,
    onClearSearch: () -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChanged,
            singleLine = true,
            placeholder = {
                Text(
                    text = stringResource(R.string.cmp_search_placeholder),
                    style = textStyles.small,
                    color = FiveHrPalette.TextQuiet,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSubmitSearch() }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = FiveHrPalette.Brand,
                unfocusedBorderColor = FiveHrPalette.LineStrong,
                focusedContainerColor = FiveHrPalette.Surface,
                unfocusedContainerColor = FiveHrPalette.Surface,
            ),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .weight(1f)
                .heightIn(min = spacing.FieldHeight)
                .testTag("cmp_search_input"),
        )
        if (query.isNotBlank()) {
            TextButton(
                onClick = onClearSearch,
                modifier = Modifier
                    .heightIn(min = spacing.MinTouchTarget)
                    .testTag("cmp_search_clear"),
            ) {
                Text(
                    text = stringResource(R.string.cmp_search_clear),
                    style = textStyles.buttonLabelDense,
                    color = FiveHrPalette.TextQuiet,
                )
            }
        }
        Button(
            onClick = onSubmitSearch,
            enabled = !isSearching && query.isNotBlank(),
            modifier = Modifier
                .heightIn(min = spacing.MinTouchTarget)
                .testTag("cmp_search_button"),
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = FiveHrPalette.Brand,
                contentColor = FiveHrPalette.Surface,
            ),
        ) {
            if (isSearching) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = FiveHrPalette.Surface,
                )
            } else {
                Text(
                    text = stringResource(R.string.cmp_search_button),
                    style = textStyles.buttonLabelDense,
                )
            }
        }
    }
}

@Composable
private fun CompanySearchResultsCard(
    results: List<CompanySearchResult>,
    isSearching: Boolean,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    CompanyCard(modifier = Modifier.testTag("cmp_search_results")) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(spacing.Space2),
        ) {
            Text(
                text = stringResource(R.string.cmp_search_results_heading),
                style = textStyles.smallBold,
                color = FiveHrPalette.TextQuiet,
            )
            when {
                isSearching -> {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = FiveHrPalette.Brand,
                    )
                }
                results.isEmpty() -> {
                    Text(
                        text = stringResource(R.string.cmp_search_empty),
                        style = textStyles.small,
                        color = FiveHrPalette.TextQuiet,
                        modifier = Modifier.testTag("cmp_search_empty"),
                    )
                }
                else -> {
                    results.forEachIndexed { index, item ->
                        if (index > 0) {
                            HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = spacing.Space1)
                                .testTag("cmp_search_result_${item.id}"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = item.title,
                                    style = textStyles.itemTitle,
                                    color = FiveHrPalette.Ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (!item.subtitle.isNullOrBlank()) {
                                    Text(
                                        text = item.subtitle,
                                        style = textStyles.small,
                                        color = FiveHrPalette.TextQuiet,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            if (item.kind.isNotBlank()) {
                                CompanyStatusPill(
                                    label = item.kind,
                                    bg = FiveHrPalette.BrandTint,
                                    fg = FiveHrPalette.BrandInk,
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
private fun CompanySectionTabBar(
    activeTab: CompanySectionTab,
    onSelectTab: (CompanySectionTab) -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    val tabs = listOf(
        Triple(CompanySectionTab.Settings, R.string.cmp_tab_settings, "cmp_tab_settings"),
        Triple(CompanySectionTab.Tasks, R.string.cmp_tab_tasks, "cmp_tab_tasks"),
        Triple(CompanySectionTab.Operations, R.string.cmp_tab_operations, "cmp_tab_operations"),
        Triple(CompanySectionTab.Support, R.string.cmp_tab_support, "cmp_tab_support"),
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("cmp_tab_bar"),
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
private fun SettingsTabContent(
    settings: CompanySettingsOverview?,
    isBusy: Boolean,
    onTogglePushApprovals: (Boolean) -> Unit,
    onTogglePushPayroll: (Boolean) -> Unit,
    onTogglePushAnnouncements: (Boolean) -> Unit,
    onOpenBilling: () -> Unit,
    onOpenSessions: () -> Unit,
    onToggleLanguage: () -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles

    if (settings != null) {
        CompanyCard(modifier = Modifier.testTag("cmp_company_info")) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(spacing.Space1),
            ) {
                Text(
                    text = stringResource(R.string.cmp_company_info_heading),
                    style = textStyles.smallBold,
                    color = FiveHrPalette.TextQuiet,
                )
                Text(
                    text = settings.companyName.ifBlank { "—" },
                    style = textStyles.screenTitle,
                    color = FiveHrPalette.Ink,
                    modifier = Modifier.testTag("cmp_company_name"),
                )
                val meta = listOfNotNull(
                    settings.country?.takeIf { it.isNotBlank() },
                    settings.timezone?.takeIf { it.isNotBlank() },
                ).joinToString(" · ")
                if (meta.isNotEmpty()) {
                    Text(
                        text = meta,
                        style = textStyles.small,
                        color = FiveHrPalette.TextQuiet,
                    )
                }
                if (settings.workweekDays.isNotEmpty()) {
                    Text(
                        text = stringResource(
                            R.string.cmp_workweek_label,
                            settings.workweekDays.joinToString(", "),
                        ),
                        style = textStyles.small,
                        color = FiveHrPalette.TextQuiet,
                    )
                }
            }
        }

        FiveHrGroupedList(title = stringResource(R.string.cmp_notif_heading)) {
            CompanyToggleRow(
                label = stringResource(R.string.cmp_notif_approvals),
                checked = settings.pushApprovalsEnabled,
                enabled = !isBusy,
                tag = "cmp_toggle_approvals",
                onCheckedChange = onTogglePushApprovals,
            )
            CompanyToggleRow(
                label = stringResource(R.string.cmp_notif_payroll),
                checked = settings.pushPayrollEnabled,
                enabled = !isBusy,
                tag = "cmp_toggle_payroll",
                onCheckedChange = onTogglePushPayroll,
            )
            CompanyToggleRow(
                label = stringResource(R.string.cmp_notif_announcements),
                checked = settings.pushAnnouncementsEnabled,
                enabled = !isBusy,
                tag = "cmp_toggle_announcements",
                onCheckedChange = onTogglePushAnnouncements,
                showDivider = false,
            )
        }
    }

    FiveHrGroupedList(title = stringResource(R.string.cmp_shortcuts_heading)) {
        FiveHrGroupRow(
            title = stringResource(R.string.cmp_nav_billing),
            subtitle = stringResource(R.string.cmp_nav_billing_sub),
            onClick = onOpenBilling,
            modifier = Modifier.testTag("cmp_nav_billing"),
        )
        FiveHrGroupRow(
            title = stringResource(R.string.cmp_nav_sessions),
            subtitle = stringResource(R.string.cmp_nav_sessions_sub),
            onClick = onOpenSessions,
            modifier = Modifier.testTag("cmp_nav_sessions"),
        )
        FiveHrGroupRow(
            title = stringResource(R.string.cmp_nav_language),
            subtitle = stringResource(R.string.cmp_nav_language_sub),
            onClick = onToggleLanguage,
            modifier = Modifier.testTag("cmp_nav_language"),
        )
    }
}

@Composable
private fun CompanyToggleRow(
    label: String,
    checked: Boolean,
    enabled: Boolean,
    tag: String,
    onCheckedChange: (Boolean) -> Unit,
    showDivider: Boolean = true,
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
            .padding(horizontal = spacing.RowPaddingHorizontal, vertical = spacing.Space2)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.Space3),
    ) {
        Text(
            text = label,
            style = textStyles.itemTitle,
            color = FiveHrPalette.Ink,
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
        )
    }
    if (showDivider) {
        HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
    }
}

@Composable
private fun TasksAndCalendarTabContent(
    tasks: List<CompanyTaskItem>,
    events: List<CompanyCalendarEvent>,
    isBusy: Boolean,
    onToggleTaskStatus: (CompanyTaskItem) -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles

    Text(
        text = stringResource(R.string.cmp_tasks_heading),
        style = textStyles.sectionTitle,
        color = FiveHrPalette.Ink,
    )

    if (tasks.isEmpty()) {
        CompanyEmptyCard(
            title = stringResource(R.string.cmp_tasks_empty_title),
            body = stringResource(R.string.cmp_tasks_empty_body),
        )
    } else {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("cmp_tasks_list"),
            shape = RoundedCornerShape(16.dp),
            color = FiveHrPalette.Surface,
            shadowElevation = FiveHrTheme.elevation.Card,
            border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                tasks.forEachIndexed { index, task ->
                    if (index > 0) {
                        HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                    }
                    CompanyTaskRow(
                        task = task,
                        isBusy = isBusy,
                        onToggle = { onToggleTaskStatus(task) },
                    )
                }
            }
        }
    }

    Text(
        text = stringResource(R.string.cmp_events_heading),
        style = textStyles.sectionTitle,
        color = FiveHrPalette.Ink,
    )

    if (events.isEmpty()) {
        CompanyCard(modifier = Modifier.testTag("cmp_events_empty")) {
            Text(
                text = stringResource(R.string.cmp_events_empty),
                style = textStyles.body,
                color = FiveHrPalette.TextQuiet,
            )
        }
    } else {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("cmp_events_list"),
            shape = RoundedCornerShape(16.dp),
            color = FiveHrPalette.Surface,
            shadowElevation = FiveHrTheme.elevation.Card,
            border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                events.forEachIndexed { index, event ->
                    if (index > 0) {
                        HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                    }
                    CompanyEventRow(event = event)
                }
            }
        }
    }
}

@Composable
private fun CompanyTaskRow(
    task: CompanyTaskItem,
    isBusy: Boolean,
    onToggle: () -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    val isDone = task.status.equals("done", ignoreCase = true)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = spacing.RowMinHeight)
            .padding(horizontal = spacing.RowPaddingHorizontal, vertical = spacing.RowPaddingVertical)
            .testTag("cmp_task_${task.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = task.title,
                style = textStyles.itemTitle,
                color = FiveHrPalette.Ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = listOfNotNull(
                task.assigneeName?.takeIf { it.isNotBlank() },
                task.dueDate?.takeIf { it.isNotBlank() }?.let { stringResource(R.string.cmp_task_due, it) },
            ).joinToString(" · ")
            if (meta.isNotEmpty()) {
                Text(
                    text = meta,
                    style = textStyles.small.copy(textDirection = TextDirection.Content),
                    color = FiveHrPalette.TextQuiet,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.Space1)) {
                CompanyStatusPill(
                    label = if (isDone) {
                        stringResource(R.string.cmp_task_status_done)
                    } else {
                        stringResource(R.string.cmp_task_status_open)
                    },
                    bg = if (isDone) FiveHrPalette.DoneTint else FiveHrPalette.AttentionTint,
                    fg = if (isDone) FiveHrPalette.Done else FiveHrPalette.AttentionInk,
                )
                if (task.priority.isNotBlank()) {
                    CompanyStatusPill(
                        label = task.priority,
                        bg = FiveHrPalette.OffFill,
                        fg = FiveHrPalette.OffText,
                    )
                }
            }
        }
        OutlinedButton(
            onClick = onToggle,
            enabled = !isBusy,
            modifier = Modifier
                .heightIn(min = spacing.MinTouchTarget)
                .testTag("cmp_task_toggle_${task.id}"),
            shape = RoundedCornerShape(10.dp),
        ) {
            Text(
                text = if (isDone) {
                    stringResource(R.string.cmp_task_reopen)
                } else {
                    stringResource(R.string.cmp_task_mark_done)
                },
                style = textStyles.buttonLabelDense,
                color = FiveHrPalette.Brand,
            )
        }
    }
}

@Composable
private fun CompanyEventRow(event: CompanyCalendarEvent) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = spacing.RowMinHeight)
            .padding(horizontal = spacing.RowPaddingHorizontal, vertical = spacing.RowPaddingVertical)
            .testTag("cmp_event_${event.id}"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = event.title,
                style = textStyles.itemTitle,
                color = FiveHrPalette.Ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = event.date,
                style = textStyles.small.copy(
                    textDirection = TextDirection.Ltr,
                    fontFeatureSettings = "tnum, lnum",
                ),
                color = FiveHrPalette.TextQuiet,
            )
        }
        if (event.kind.isNotBlank()) {
            CompanyStatusPill(
                label = event.kind,
                bg = FiveHrPalette.BrandTint,
                fg = FiveHrPalette.BrandInk,
            )
        }
    }
}

@Composable
private fun OperationsTabContent(
    operations: List<CompanyOperationsItem>,
    selectedCategory: String,
    reportsCharts: ReportsChartsResponse? = null,
    isLoadingCharts: Boolean = false,
    onSelectCategory: (String) -> Unit,
    onOpenDina: (() -> Unit)? = null,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .testTag("cmp_ops_filter_strip"),
        horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
    ) {
        CompanyUiState.OPERATIONS_CATEGORIES.forEach { category ->
            val selected = selectedCategory.equals(category, ignoreCase = true)
            FilterChip(
                selected = selected,
                onClick = { onSelectCategory(category) },
                label = {
                    Text(
                        text = operationsCategoryLabel(category),
                        style = textStyles.smallBold,
                    )
                },
                modifier = Modifier
                    .heightIn(min = spacing.MinTouchTarget)
                    .testTag("cmp_ops_cat_${category.lowercase(Locale.US)}"),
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

    if (selectedCategory.equals("reports", ignoreCase = true) || reportsCharts != null) {
        VisualReportsCard(
            charts = reportsCharts,
            isLoading = isLoadingCharts,
            onOpenDina = onOpenDina,
        )
    }

    if (operations.isEmpty()) {
        if (reportsCharts == null) {
            CompanyEmptyCard(
                title = stringResource(R.string.cmp_ops_empty_title),
                body = stringResource(R.string.cmp_ops_empty_body),
            )
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("cmp_operations_list"),
            verticalArrangement = Arrangement.spacedBy(spacing.Space2),
        ) {
            operations.forEach { item ->
                CompanyCard(modifier = Modifier.testTag("cmp_op_${item.id}")) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(spacing.Space1),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CompanyStatusPill(
                                label = operationsCategoryLabel(item.category),
                                bg = FiveHrPalette.BrandTint,
                                fg = FiveHrPalette.BrandInk,
                            )
                            if (item.status.isNotBlank()) {
                                CompanyStatusPill(
                                    label = item.status,
                                    bg = FiveHrPalette.OffFill,
                                    fg = FiveHrPalette.OffText,
                                )
                            }
                        }
                        Text(
                            text = item.title,
                            style = textStyles.itemTitle,
                            color = FiveHrPalette.Ink,
                        )
                        if (!item.subtitle.isNullOrBlank()) {
                            Text(
                                text = item.subtitle,
                                style = textStyles.small,
                                color = FiveHrPalette.TextQuiet,
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            item.amountMinor?.let { amount ->
                                Text(
                                    text = formatMinorUnits(amount, item.currency ?: "SAR"),
                                    style = textStyles.smallBold.copy(
                                        textDirection = TextDirection.Ltr,
                                        fontFeatureSettings = "tnum, lnum",
                                    ),
                                    color = FiveHrPalette.Ink,
                                )
                            }
                            if (!item.timestamp.isNullOrBlank()) {
                                Text(
                                    text = item.timestamp,
                                    style = textStyles.small.copy(
                                        textDirection = TextDirection.Ltr,
                                        fontFeatureSettings = "tnum, lnum",
                                    ),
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

@Composable
private fun SupportTabContent(
    subject: String,
    message: String,
    validationError: String?,
    submitted: Boolean,
    isBusy: Boolean,
    onSubjectChanged: (String) -> Unit,
    onMessageChanged: (String) -> Unit,
    onSubmit: () -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles

    CompanyCard(modifier = Modifier.testTag("cmp_support_form")) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(spacing.Space3),
        ) {
            Text(
                text = stringResource(R.string.cmp_support_heading),
                style = textStyles.sectionTitle,
                color = FiveHrPalette.Ink,
            )
            Text(
                text = stringResource(R.string.cmp_support_body),
                style = textStyles.small,
                color = FiveHrPalette.TextQuiet,
            )

            if (submitted) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cmp_support_submitted_banner"),
                    shape = RoundedCornerShape(10.dp),
                    color = FiveHrPalette.DoneTint,
                ) {
                    Text(
                        text = stringResource(R.string.cmp_support_submitted_banner),
                        style = textStyles.smallBold,
                        color = FiveHrPalette.Done,
                        modifier = Modifier.padding(spacing.Space3),
                    )
                }
            }

            OutlinedTextField(
                value = subject,
                onValueChange = onSubjectChanged,
                enabled = !isBusy,
                singleLine = true,
                label = {
                    Text(
                        text = stringResource(R.string.cmp_support_subject_label),
                        style = textStyles.small,
                    )
                },
                placeholder = {
                    Text(
                        text = stringResource(R.string.cmp_support_subject_placeholder),
                        style = textStyles.body,
                        color = FiveHrPalette.TextQuiet,
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = spacing.FieldHeight)
                    .testTag("cmp_support_subject"),
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = FiveHrPalette.Brand,
                    unfocusedBorderColor = FiveHrPalette.LineStrong,
                    focusedContainerColor = FiveHrPalette.Surface,
                    unfocusedContainerColor = FiveHrPalette.Surface,
                ),
            )

            OutlinedTextField(
                value = message,
                onValueChange = onMessageChanged,
                enabled = !isBusy,
                singleLine = false,
                minLines = 3,
                maxLines = 6,
                label = {
                    Text(
                        text = stringResource(R.string.cmp_support_message_label),
                        style = textStyles.small,
                    )
                },
                placeholder = {
                    Text(
                        text = stringResource(R.string.cmp_support_message_placeholder),
                        style = textStyles.body,
                        color = FiveHrPalette.TextQuiet,
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cmp_support_message"),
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
                    text = resolveCompanyErrorText(validationError),
                    style = textStyles.smallBold,
                    color = FiveHrPalette.Failed,
                    modifier = Modifier.testTag("cmp_support_validation_error"),
                )
            }

            Button(
                onClick = onSubmit,
                enabled = !isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = spacing.ButtonHeightPhone)
                    .testTag("cmp_support_submit"),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = FiveHrPalette.Brand,
                    contentColor = FiveHrPalette.Surface,
                ),
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = FiveHrPalette.Surface,
                    )
                } else {
                    Text(
                        text = stringResource(R.string.cmp_support_submit),
                        style = textStyles.buttonLabelDense,
                    )
                }
            }
        }
    }
}

@Composable
private fun operationsCategoryLabel(category: String): String = when (category.trim().lowercase(Locale.US)) {
    "all" -> stringResource(R.string.cmp_ops_cat_all)
    "projects" -> stringResource(R.string.cmp_ops_cat_projects)
    "assets" -> stringResource(R.string.cmp_ops_cat_assets)
    "finance" -> stringResource(R.string.cmp_ops_cat_finance)
    "reports" -> stringResource(R.string.cmp_ops_cat_reports)
    "audit" -> stringResource(R.string.cmp_ops_cat_audit)
    "updates" -> stringResource(R.string.cmp_ops_cat_updates)
    else -> category
}

@Composable
private fun CompanyStatusPill(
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
private fun CompanyInlineErrorBanner(message: String) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Polite }
            .testTag("cmp_inline_error"),
        shape = RoundedCornerShape(12.dp),
        color = FiveHrPalette.FailedTint,
        border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Failed),
    ) {
        Text(
            text = message,
            style = FiveHrTheme.textStyles.smallBold,
            color = FiveHrPalette.Failed,
            modifier = Modifier.padding(FiveHrTheme.spacing.Space3),
        )
    }
}

@Composable
private fun CompanyLoadingCard() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("cmp_loading"),
        verticalArrangement = Arrangement.spacedBy(FiveHrTheme.spacing.Space3),
    ) {
        Text(
            text = stringResource(R.string.cmp_loading),
            style = FiveHrTheme.textStyles.small,
            color = FiveHrPalette.TextQuiet,
        )
        FiveHrSkeleton()
    }
}

@Composable
private fun CompanyErrorCard(
    message: String,
    onRetry: () -> Unit,
) {
    CompanyCard(modifier = Modifier.testTag("cmp_error")) {
        Column(verticalArrangement = Arrangement.spacedBy(FiveHrTheme.spacing.Space3)) {
            Text(
                text = stringResource(R.string.cmp_error_title),
                style = FiveHrTheme.textStyles.sectionTitle,
                color = FiveHrPalette.Failed,
            )
            Text(
                text = message.ifBlank { stringResource(R.string.cmp_error_generic) },
                style = FiveHrTheme.textStyles.body,
                color = FiveHrPalette.TextQuiet,
            )
            Button(
                onClick = onRetry,
                modifier = Modifier
                    .heightIn(min = FiveHrTheme.spacing.MinTouchTarget)
                    .testTag("cmp_retry_button"),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = FiveHrPalette.Brand,
                    contentColor = FiveHrPalette.Surface,
                ),
            ) {
                Text(
                    text = stringResource(R.string.cmp_retry),
                    style = FiveHrTheme.textStyles.buttonLabelDense,
                )
            }
        }
    }
}

@Composable
private fun CompanyEmptyCard(
    title: String,
    body: String,
) {
    CompanyCard(modifier = Modifier.testTag("cmp_empty")) {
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
private fun CompanyDeniedCard(onRequestAccess: () -> Unit) {
    CompanyCard(modifier = Modifier.testTag("cmp_denied_card")) {
        Column(verticalArrangement = Arrangement.spacedBy(FiveHrTheme.spacing.Space3)) {
            Text(
                text = stringResource(R.string.cmp_denied_title),
                style = FiveHrTheme.textStyles.sectionTitle,
                color = FiveHrPalette.Ink,
            )
            Text(
                text = stringResource(R.string.cmp_denied_body),
                style = FiveHrTheme.textStyles.body,
                color = FiveHrPalette.TextQuiet,
            )
            Button(
                onClick = onRequestAccess,
                modifier = Modifier
                    .heightIn(min = FiveHrTheme.spacing.MinTouchTarget)
                    .testTag("cmp_request_access_cta"),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = FiveHrPalette.Brand,
                    contentColor = FiveHrPalette.Surface,
                ),
            ) {
                Text(
                    text = stringResource(R.string.cmp_request_access_cta),
                    style = textStylesButtonLabelDense(),
                )
            }
        }
    }
}

@Composable
private fun textStylesButtonLabelDense() = FiveHrTheme.textStyles.buttonLabelDense

@Composable
private fun CompanyCard(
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
private fun resolveCompanyErrorText(markerOrMessage: String): String = when (markerOrMessage) {
    CompanyUiState.ERROR_CONFLICT -> stringResource(R.string.cmp_error_conflict)
    CompanyUiState.ERROR_NETWORK -> stringResource(R.string.cmp_error_network)
    CompanyUiState.ERROR_GENERIC -> stringResource(R.string.cmp_error_generic)
    CompanyUiState.VALIDATION_SUBJECT_REQUIRED -> stringResource(R.string.cmp_support_validation_subject)
    CompanyUiState.VALIDATION_MESSAGE_REQUIRED -> stringResource(R.string.cmp_support_validation_message)
    else -> markerOrMessage
}

@Composable
private fun VisualReportsCard(
    charts: ReportsChartsResponse?,
    isLoading: Boolean,
    onOpenDina: (() -> Unit)?,
) {
    val textStyles = FiveHrTheme.textStyles
    if (isLoading) {
        CompanyCard(modifier = Modifier.testTag("cmp_reports_loading")) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = FiveHrPalette.Brand)
                Text(text = stringResource(R.string.v13_rep_heading), style = textStyles.small, color = FiveHrPalette.TextQuiet)
            }
        }
        return
    }
    if (charts == null) return

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("cmp_visual_reports_card"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Blue Prototype Summary Header with Ask Dina CTA
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = FiveHrPalette.Brand,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.v13_rep_heading),
                        style = textStyles.sectionTitle,
                        color = FiveHrPalette.Surface,
                    )
                    charts.openRoles?.let { roles ->
                        Text(
                            text = "${stringResource(R.string.v13_rep_open_roles)}: ${roles.total}",
                            style = textStyles.small,
                            color = FiveHrPalette.Surface.copy(alpha = 0.88f),
                        )
                    }
                }
                if (onOpenDina != null) {
                    Button(
                        onClick = onOpenDina,
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .testTag("cmp_reports_ask_dina"),
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = FiveHrPalette.Surface,
                            contentColor = FiveHrPalette.Brand,
                        ),
                    ) {
                        Text(
                            text = stringResource(R.string.v13_rep_ask_dina),
                            style = textStyles.smallBold,
                        )
                    }
                }
            }
        }

        // Hiring funnel bar chart
        charts.hiringFunnel?.stages?.takeIf { it.isNotEmpty() }?.let { stages ->
            val maxCount = stages.maxOf { it.count }.coerceAtLeast(1)
            CompanyCard(modifier = Modifier.testTag("cmp_chart_hiring_funnel")) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.v13_rep_hiring_funnel),
                        style = textStyles.itemTitle,
                        color = FiveHrPalette.Ink,
                    )
                    stages.forEach { st ->
                        val ratio = (st.count.toFloat() / maxCount.toFloat()).coerceIn(0.06f, 1f)
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(text = st.label, style = textStyles.small, color = FiveHrPalette.Ink)
                                Text(text = st.count.toString(), style = textStyles.smallBold, color = FiveHrPalette.Brand)
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(FiveHrPalette.ProtoMutedSurface),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(ratio)
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(FiveHrPalette.Brand),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Paid payroll monthly bar chart
        charts.paidPayroll?.currencies?.firstOrNull()?.let { series ->
            if (series.months.isNotEmpty()) {
                val maxNet = series.months.maxOf { it.netMinor }.coerceAtLeast(1L)
                CompanyCard(modifier = Modifier.testTag("cmp_chart_payroll")) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "${stringResource(R.string.v13_rep_paid_payroll)} (${series.currency})",
                            style = textStyles.itemTitle,
                            color = FiveHrPalette.Ink,
                        )
                        series.months.takeLast(6).forEach { pt ->
                            val ratio = (pt.netMinor.toFloat() / maxNet.toFloat()).coerceIn(0.08f, 1f)
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(text = pt.period, style = textStyles.small, color = FiveHrPalette.TextQuiet)
                                    Text(
                                        text = formatMinorUnits(pt.netMinor, series.currency),
                                        style = textStyles.smallBold.copy(textDirection = TextDirection.Ltr),
                                        color = FiveHrPalette.Ink,
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(FiveHrPalette.ProtoMutedSurface),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(ratio)
                                            .height(8.dp)
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(FiveHrPalette.Done),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Attendance summary
        charts.attendance?.let { att ->
            if (att.days.isNotEmpty()) {
                val totalPresent = att.days.sumOf { it.present }
                val totalLate = att.days.sumOf { it.late }
                val totalLeave = att.days.sumOf { it.onLeave }
                CompanyCard(modifier = Modifier.testTag("cmp_chart_attendance")) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "${stringResource(R.string.v13_rep_attendance_days)} · ${att.month}",
                            style = textStyles.itemTitle,
                            color = FiveHrPalette.Ink,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(text = "${stringResource(R.string.att_summary_present)}: $totalPresent", style = textStyles.smallBold, color = FiveHrPalette.Brand)
                            Text(text = "${stringResource(R.string.att_summary_late)}: $totalLate", style = textStyles.smallBold, color = FiveHrPalette.AttentionInk)
                            Text(text = "${stringResource(R.string.att_summary_leave)}: $totalLeave", style = textStyles.smallBold, color = FiveHrPalette.Done)
                        }
                    }
                }
            }
        }

        if (charts.unavailable.isNotEmpty()) {
            Text(
                text = stringResource(R.string.v13_rep_unavailable),
                style = textStyles.small,
                color = FiveHrPalette.TextQuiet,
                modifier = Modifier.testTag("cmp_reports_unavailable"),
            )
        }
    }
}
