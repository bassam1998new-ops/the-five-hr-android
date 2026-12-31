package space.thefive.hr.feature.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import space.thefive.hr.R
import space.thefive.hr.core.config.AppGateDecision
import space.thefive.hr.core.network.ActivityItem
import space.thefive.hr.core.network.ApprovalQueueItem
import space.thefive.hr.core.network.HomeDashboardData
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import space.thefive.hr.feature.gate.RecommendedUpdateBanner
import space.thefive.hr.feature.shell.FiveAppProduct
import space.thefive.hr.feature.shell.FiveAppSpaceLogic
import space.thefive.hr.feature.shell.FiveHrRole
import space.thefive.hr.feature.shell.FiveRootTab
import space.thefive.hr.ui.components.FiveAppSwitcherSheet
import space.thefive.hr.ui.components.FiveGlobalSearchSheet
import space.thefive.hr.ui.components.FiveGlyph
import space.thefive.hr.ui.components.FiveHrBlueRingMedallion
import space.thefive.hr.ui.components.FiveHrPrototypeTopBar
import space.thefive.hr.ui.components.FiveHrRoleBottomBar
import space.thefive.hr.ui.components.FiveTextRules
import space.thefive.hr.ui.components.QuickSearchShortcut
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrPalette
import space.thefive.hr.ui.theme.FiveHrTheme

/**
 * Main mobile shell Home screen following Prototype v13 (`START-HERE.md` v4/v7/v12 + `TEXTS.md`).
 * Uses light-only tokens, mirrors automatically in RTL, renders the icons-only 5-tab role-adaptive
 * bottom bar (with long-press global search on More/Me), and hosts the blue `HR v` App Switcher.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: HomeUiState,
    onRetry: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenSessions: () -> Unit,
    onOpenAttendance: () -> Unit,
    onOpenRequests: () -> Unit,
    onToggleLanguage: () -> Unit,
    onOpenNotifications: () -> Unit = {},
    onOpenLeave: () -> Unit = {},
    onOpenPayslips: () -> Unit = {},
    onOpenPayrollHub: () -> Unit = {},
    onOpenPeople: () -> Unit = {},
    onOpenDina: () -> Unit = {},
    onOpenHiring: () -> Unit = {},
    onOpenCompany: () -> Unit = {},
    onOpenBilling: () -> Unit = {},
    onOpenAccountDeletion: () -> Unit = {},
    onSignOut: () -> Unit = {},
    onOpenDiagnostics: (() -> Unit)? = null,
    activeSpace: FiveAppProduct = FiveAppProduct.HR,
    workplaceEnabled: Boolean = false,
    onSelectSpace: (FiveAppProduct) -> Unit = {},
    roleOverride: FiveHrRole? = null,
    showBottomBar: Boolean = true,
    recommendedUpdate: AppGateDecision.RecommendedUpdate? = null,
    onOpenUpdateUrl: (String) -> Unit = {},
    onDismissUpdate: (Int) -> Unit = {},
    persistedNotifiedSoon: Set<String> = emptySet(),
    onNotifySoon: (FiveAppProduct) -> Unit = {},
    onOpenMoreHub: (() -> Unit)? = null,
    onOpenHiringCandidates: () -> Unit = onOpenHiring,
    onOpenHiringInterviews: () -> Unit = onOpenHiring,
    onOpenReports: () -> Unit = onOpenCompany,
    onOpenWorkspaceSearchWithQuery: ((String) -> Unit)? = null,
    onAskDinaWithQuery: ((String) -> Unit)? = null,
    isRefreshing: Boolean = false,
    onRefresh: (() -> Unit)? = null,
    waitingItems: List<ApprovalQueueItem> = emptyList(),
    onOpenApprovalItem: ((ApprovalQueueItem) -> Unit)? = null,
    savedShortcutsCsv: String? = null,
    onSaveShortcutsCsv: (String) -> Unit = {},
    personalReminders: List<HomePersonalReminder> = emptyList(),
    onAddPersonalReminder: (HomePersonalReminder) -> Unit = {},
    onDeletePersonalReminder: (HomePersonalReminder) -> Unit = {},
    onOpenDocuments: () -> Unit = onOpenPeople,
    modifier: Modifier = Modifier,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    val isArabic = LocalLayoutDirection.current == LayoutDirection.Rtl
    var showMoreSheet by remember { mutableStateOf(false) }
    var showSwitcherSheet by remember { mutableStateOf(false) }
    var showGlobalSearchSheet by remember { mutableStateOf(false) }
    var showShortcutPicker by remember { mutableStateOf(false) }
    var reminderDateTarget by remember { mutableStateOf<LocalDate?>(null) }
    var selectedActorItem by remember { mutableStateOf<ActivityItem?>(null) }
    var localSpace by remember(activeSpace) { mutableStateOf(activeSpace) }
    var localShortcutsCsv by remember(savedShortcutsCsv) { mutableStateOf(savedShortcutsCsv) }
    var localReminders by remember(personalReminders) { mutableStateOf(personalReminders) }

    val loadedData = (state as? HomeUiState.Loaded)?.data
    val rawRole = when (state) {
        is HomeUiState.Loaded -> state.data.viewer?.role
        is HomeUiState.Empty -> state.role
        else -> null
    }
    val baseRole = roleOverride ?: rawRole?.let { FiveHrRole.fromApiRole(it) } ?: FiveHrRole.HR
    val effectiveRole = FiveAppSpaceLogic.effectiveRole(baseRole = baseRole, activeSpace = localSpace)
    val availableSpaces = FiveAppSpaceLogic.availableSpaces(
        baseRole = baseRole,
        workplaceEnabled = workplaceEnabled,
    )
    val tabs = FiveAppSpaceLogic.tabsForRole(effectiveRole)
    val viewerName = (state as? HomeUiState.Loaded)?.resolvedViewerName?.takeIf { it.isNotBlank() }
        ?: loadedData?.viewer?.displayName
        ?: (state as? HomeUiState.Empty)?.displayName
        ?: ""
    val companyName = loadedData?.viewer?.companyName
        ?: (state as? HomeUiState.Empty)?.companyName
        ?: ""
    val pendingApprovals = loadedData?.pendingApprovalsCount ?: 0
    val unreadCount = loadedData?.unreadNotificationsCount ?: 0

    val tabBadges = buildMap {
        if (pendingApprovals > 0) {
            put(FiveRootTab.HOME, pendingApprovals)
            put(FiveRootTab.MORE, pendingApprovals)
        }
    }

    val openTab: (FiveRootTab) -> Unit = { tab ->
        when (tab) {
            FiveRootTab.HOME -> Unit
            FiveRootTab.PEOPLE, FiveRootTab.TEAM -> onOpenPeople()
            FiveRootTab.HIRING -> onOpenHiring()
            FiveRootTab.CANDIDATES -> onOpenHiringCandidates()
            FiveRootTab.INTERVIEWS -> onOpenHiringInterviews()
            FiveRootTab.PAYROLL -> onOpenPayrollHub()
            FiveRootTab.PAY -> onOpenPayslips()
            FiveRootTab.ATTENDANCE -> onOpenAttendance()
            FiveRootTab.LEAVE -> onOpenLeave()
            FiveRootTab.REPORTS -> onOpenReports()
            FiveRootTab.MORE, FiveRootTab.ME -> {
                if (onOpenMoreHub != null) onOpenMoreHub() else showMoreSheet = true
            }
        }
    }

    val activeShortcutIds = remember(effectiveRole, localShortcutsCsv) {
        HomeShortcutCatalog.resolveIds(effectiveRole, localShortcutsCsv)
    }

    val invokeShortcut: (String) -> Unit = { id ->
        when (id) {
            "people" -> onOpenPeople()
            "leave" -> onOpenLeave()
            "attendance" -> onOpenAttendance()
            "hiring" -> onOpenHiring()
            "payroll" -> onOpenPayrollHub()
            "payslips" -> onOpenPayslips()
            "approvals" -> onOpenRequests()
            "reports" -> onOpenReports()
            "dina" -> onOpenDina()
            "documents" -> onOpenDocuments()
            "profile" -> onOpenProfile()
        }
    }

    val openActivityItem: (ActivityItem) -> Unit = { item ->
        val haystack = "${item.title} ${item.subtitle.orEmpty()} ${item.status.orEmpty()}".lowercase(Locale.US)
        when {
            haystack.contains("leave") || haystack.contains("vacation") || haystack.contains("sick") || haystack.contains("إجاز") -> onOpenLeave()
            haystack.contains("check") || haystack.contains("attend") || haystack.contains("late") || haystack.contains("حضور") -> onOpenAttendance()
            haystack.contains("pay") || haystack.contains("salary") || haystack.contains("راتب") -> {
                if (effectiveRole == FiveHrRole.EMPLOYEE || effectiveRole == FiveHrRole.MANAGER) onOpenPayslips() else onOpenPayrollHub()
            }
            haystack.contains("interview") || haystack.contains("candidat") || haystack.contains("hire") || haystack.contains("توظيف") -> onOpenHiring()
            haystack.contains("approv") || haystack.contains("request") || haystack.contains("طلب") -> onOpenRequests()
            else -> onOpenNotifications()
        }
    }

    // Full-bleed `#F9F9F9` canvas with single status-bar inset (no double top whitespace!)
    // and Prototype v13 floating frosted-glass bottom bar overlaid cleanly at the bottom.
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(FiveHrPalette.Page),
    ) {
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = { onRefresh?.invoke() ?: onRetry() },
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .testTag("home_pull_refresh"),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(
                        start = spacing.PageEdgePhone,
                        end = spacing.PageEdgePhone,
                        top = 6.dp,
                        bottom = if (showBottomBar) 114.dp else 32.dp,
                    ),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                FiveHrPrototypeTopBar(
                    activeSpace = localSpace,
                    showSwitcher = availableSpaces.isNotEmpty(),
                    viewerName = viewerName,
                    unreadAlertsCount = unreadCount,
                    onOpenSwitcher = { showSwitcherSheet = true },
                    onOpenDina = onOpenDina,
                    onOpenAlerts = onOpenNotifications,
                    onOpenProfile = onOpenProfile,
                )

                if (recommendedUpdate != null) {
                    RecommendedUpdateBanner(
                        latestName = recommendedUpdate.latestName,
                        isStagingBuild = recommendedUpdate.isStagingBuild,
                        onOpenUpdate = { onOpenUpdateUrl(recommendedUpdate.updateUrl) },
                        onDismiss = { onDismissUpdate(recommendedUpdate.latestCode) },
                    )
                }

                when (state) {
                    HomeUiState.Loading -> HomeLoadingCard()
                    is HomeUiState.Empty -> HomeEmptyCard(
                        displayName = state.displayName,
                        onOpenProfile = onOpenProfile,
                        onOpenAttendance = onOpenAttendance,
                        onOpenLeave = onOpenLeave,
                        onOpenPayslips = onOpenPayslips,
                        onOpenDina = onOpenDina,
                    )
                    is HomeUiState.Error -> HomeErrorCard(
                        message = state.message,
                        onRetry = onRetry,
                    )
                    is HomeUiState.Loaded -> HomeLoadedContent(
                        data = state.data,
                        resolvedViewerName = state.resolvedViewerName,
                        teamDay = state.teamDay,
                        payrollRun = state.payrollRun,
                        role = effectiveRole,
                        isArabic = isArabic,
                        waitingItems = waitingItems.ifEmpty { state.waitingItems },
                        activeShortcutIds = activeShortcutIds,
                        reminders = localReminders,
                        onOpenRequests = onOpenRequests,
                        onOpenApprovalItem = { item ->
                            onOpenApprovalItem?.invoke(item) ?: onOpenRequests()
                        },
                        onOpenAttendance = onOpenAttendance,
                        onOpenLeave = onOpenLeave,
                        onOpenPeople = onOpenPeople,
                        onOpenHiring = onOpenHiring,
                        onOpenHiringInterviews = onOpenHiringInterviews,
                        onOpenPayrollHub = onOpenPayrollHub,
                        onOpenPayslips = onOpenPayslips,
                        onOpenDina = onOpenDina,
                        onOpenCompany = onOpenCompany,
                        onOpenReports = onOpenReports,
                        onInvokeShortcut = invokeShortcut,
                        onOpenCustomizeShortcuts = { showShortcutPicker = true },
                        onOpenAddReminder = { reminderDateTarget = it },
                        onDeleteReminder = { rem ->
                            localReminders = localReminders - rem
                            onDeletePersonalReminder(rem)
                        },
                        onSelectActor = { selectedActorItem = it },
                        onClickActivity = openActivityItem,
                    )
                }
            }
        }

        if (showBottomBar) {
            FiveHrRoleBottomBar(
                tabs = tabs,
                activeTab = FiveRootTab.HOME,
                badges = tabBadges,
                onSelectTab = openTab,
                onLongPressMoreOrMe = { showGlobalSearchSheet = true },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }

    if (showShortcutPicker) {
        HomeShortcutPickerSheet(
            role = effectiveRole,
            selectedIds = activeShortcutIds,
            onToggleShortcut = { toggledId ->
                val current = activeShortcutIds.toMutableList()
                if (toggledId in current) {
                    if (current.size > 2) {
                        current.remove(toggledId)
                    }
                } else if (current.size < 4) {
                    current.add(toggledId)
                }
                val csv = current.joinToString(",")
                localShortcutsCsv = csv
                onSaveShortcutsCsv(csv)
            },
            onDismiss = { showShortcutPicker = false },
        )
    }

    val pendingReminderDate = reminderDateTarget
    if (pendingReminderDate != null) {
        AddPersonalReminderSheet(
            targetDate = pendingReminderDate,
            onSave = { reminder ->
                localReminders = localReminders + reminder
                onAddPersonalReminder(reminder)
                reminderDateTarget = null
            },
            onDismiss = { reminderDateTarget = null },
        )
    }

    val actorForSheet = selectedActorItem
    if (actorForSheet != null) {
        HomeActorQuickSheet(
            item = actorForSheet,
            onOpenAttendance = onOpenAttendance,
            onOpenPeople = onOpenPeople,
            onOpenNotifications = onOpenNotifications,
            onDismiss = { selectedActorItem = null },
        )
    }

    if (showMoreSheet) {
        ModalBottomSheet(
            onDismissRequest = { showMoreSheet = false },
            containerColor = FiveHrPalette.Surface,
            modifier = Modifier.testTag("home_more_sheet"),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = spacing.PageEdgePhone, vertical = spacing.Space2),
                verticalArrangement = Arrangement.spacedBy(spacing.Space1),
            ) {
                Text(
                    text = stringResource(R.string.home_more_title),
                    style = textStyles.sectionTitle,
                    color = FiveHrPalette.Ink,
                    modifier = Modifier.padding(bottom = spacing.Space2),
                )
                MoreSheetRow(
                    label = stringResource(R.string.home_more_profile),
                    testTag = "more_open_profile",
                    onClick = {
                        showMoreSheet = false
                        onOpenProfile()
                    },
                )
                HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                MoreSheetRow(
                    label = stringResource(R.string.home_more_sessions),
                    testTag = "more_open_sessions",
                    onClick = {
                        showMoreSheet = false
                        onOpenSessions()
                    },
                )
                HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                MoreSheetRow(
                    label = stringResource(R.string.notif_more_row),
                    testTag = "more_open_notifications",
                    onClick = {
                        showMoreSheet = false
                        onOpenNotifications()
                    },
                )
                HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                MoreSheetRow(
                    label = stringResource(R.string.lv_more_row),
                    testTag = "more_open_leave",
                    onClick = {
                        showMoreSheet = false
                        onOpenLeave()
                    },
                )
                HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                MoreSheetRow(
                    label = stringResource(R.string.ps_more_row),
                    testTag = "more_open_payslips",
                    onClick = {
                        showMoreSheet = false
                        onOpenPayslips()
                    },
                )
                val isEmployeeRole = effectiveRole == FiveHrRole.EMPLOYEE
                val isManagerRole = effectiveRole == FiveHrRole.MANAGER
                if (!isEmployeeRole && !isManagerRole) {
                    HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                    MoreSheetRow(
                        label = stringResource(R.string.phr_more_row),
                        testTag = "more_open_payroll_hub",
                        onClick = {
                            showMoreSheet = false
                            onOpenPayrollHub()
                        },
                    )
                }
                if (!isEmployeeRole) {
                    HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                    MoreSheetRow(
                        label = stringResource(R.string.ppl_more_row),
                        testTag = "more_open_people",
                        onClick = {
                            showMoreSheet = false
                            onOpenPeople()
                        },
                    )
                }
                HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                MoreSheetRow(
                    label = stringResource(R.string.dina_more_row),
                    testTag = "more_open_dina",
                    onClick = {
                        showMoreSheet = false
                        onOpenDina()
                    },
                )
                if (!isEmployeeRole && !isManagerRole) {
                    HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                    MoreSheetRow(
                        label = stringResource(R.string.hir_more_row),
                        testTag = "more_open_hiring",
                        onClick = {
                            showMoreSheet = false
                            onOpenHiring()
                        },
                    )
                    HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                    MoreSheetRow(
                        label = stringResource(R.string.cmp_more_row),
                        testTag = "more_open_company",
                        onClick = {
                            showMoreSheet = false
                            onOpenCompany()
                        },
                    )
                    HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                    MoreSheetRow(
                        label = stringResource(R.string.bil_more_row),
                        testTag = "more_open_billing",
                        onClick = {
                            showMoreSheet = false
                            onOpenBilling()
                        },
                    )
                }
                HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                MoreSheetRow(
                    label = stringResource(R.string.home_more_language),
                    testTag = "more_toggle_language",
                    onClick = {
                        showMoreSheet = false
                        onToggleLanguage()
                    },
                )
                if (onOpenDiagnostics != null) {
                    HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                    MoreSheetRow(
                        label = stringResource(R.string.home_more_diagnostics),
                        testTag = "more_open_diagnostics",
                        onClick = {
                            showMoreSheet = false
                            onOpenDiagnostics()
                        },
                    )
                }
                HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                MoreSheetRow(
                    label = stringResource(R.string.home_more_account_deletion),
                    testTag = "more_open_account_deletion",
                    onClick = {
                        showMoreSheet = false
                        onOpenAccountDeletion()
                    },
                )
                HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                MoreSheetRow(
                    label = stringResource(R.string.home_more_sign_out),
                    testTag = "more_sign_out",
                    textColor = FiveHrPalette.Failed,
                    onClick = {
                        showMoreSheet = false
                        onSignOut()
                    },
                )
                Spacer(modifier = Modifier.height(spacing.Space2))
                // Bottom Search bar inside More / Me (TEXTS.md rule: search lives at bottom of More/Me)
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = spacing.MinTouchTarget)
                        .clip(RoundedCornerShape(24.dp))
                        .clickable {
                            showMoreSheet = false
                            showGlobalSearchSheet = true
                        }
                        .testTag("more_bottom_search"),
                    shape = RoundedCornerShape(24.dp),
                    color = FiveHrPalette.ProtoMutedSurface,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        FiveGlyph("search", Modifier.size(18.dp), FiveHrPalette.ProtoMuted)
                        Text(
                            text = stringResource(R.string.v13_global_search_placeholder),
                            style = textStyles.body,
                            color = FiveHrPalette.TextQuiet,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(spacing.Space3))
            }
        }
    }

    if (showSwitcherSheet && availableSpaces.isNotEmpty()) {
        FiveAppSwitcherSheet(
            companyName = companyName,
            activeSpace = localSpace,
            availableSpaces = availableSpaces,
            waitingCount = pendingApprovals,
            checkedInTime = loadedData?.todayAttendance?.checkInTime,
            workplaceEnabled = workplaceEnabled,
            persistedNotifiedSoon = persistedNotifiedSoon,
            onNotifySoon = onNotifySoon,
            onSelectSpace = { target ->
                if (target == FiveAppProduct.HR || target == FiveAppProduct.MY_SPACE) {
                    localSpace = target
                    onSelectSpace(target)
                } else if (target == FiveAppProduct.WORKPLACE) {
                    onSelectSpace(target)
                    onOpenCompany()
                }
            },
            onDismiss = { showSwitcherSheet = false },
        )
    }

    if (showGlobalSearchSheet) {
        val isEmployee = effectiveRole == FiveHrRole.EMPLOYEE
        val shortcuts = buildList {
            add(QuickSearchShortcut("attendance", stringResource(R.string.home_tab_attendance), "clock", onOpenAttendance))
            add(QuickSearchShortcut("leave", stringResource(R.string.v13_tab_leave), "palmtree", onOpenLeave))
            if (!isEmployee) {
                add(QuickSearchShortcut("people", stringResource(R.string.v13_tab_people), "people", onOpenPeople))
                add(QuickSearchShortcut("approvals", stringResource(R.string.home_tab_requests), "check", onOpenRequests))
            }
            if (!isEmployee && effectiveRole != FiveHrRole.MANAGER) {
                add(QuickSearchShortcut("hiring", stringResource(R.string.v13_tab_hiring), "briefcase", onOpenHiring))
                add(QuickSearchShortcut("payroll", stringResource(R.string.v13_tab_payroll), "payroll", onOpenPayrollHub))
                add(QuickSearchShortcut("billing", stringResource(R.string.bil_more_row), "document", onOpenBilling))
            }
            add(QuickSearchShortcut("payslips", stringResource(R.string.v13_tab_pay), "payroll", onOpenPayslips))
            add(QuickSearchShortcut("dina", stringResource(R.string.dina_more_row), "bell_ring", onOpenDina))
            add(QuickSearchShortcut("profile", stringResource(R.string.home_more_profile), "user", onOpenProfile))
        }
        FiveGlobalSearchSheet(
            shortcuts = shortcuts,
            onOpenWorkspaceSearch = onOpenCompany,
            onOpenWorkspaceSearchWithQuery = onOpenWorkspaceSearchWithQuery,
            onAskDinaWithQuery = onAskDinaWithQuery,
            onDismiss = { showGlobalSearchSheet = false },
        )
    }
}

@Composable
private fun HomeLoadedContent(
    data: HomeDashboardData,
    resolvedViewerName: String?,
    teamDay: space.thefive.hr.core.network.AttendanceTeamDayResponse?,
    payrollRun: space.thefive.hr.core.network.PayrollRunSummary?,
    role: FiveHrRole,
    isArabic: Boolean,
    waitingItems: List<ApprovalQueueItem>,
    activeShortcutIds: List<String>,
    reminders: List<HomePersonalReminder>,
    onOpenRequests: () -> Unit,
    onOpenApprovalItem: (ApprovalQueueItem) -> Unit,
    onOpenAttendance: () -> Unit,
    onOpenLeave: () -> Unit,
    onOpenPeople: () -> Unit,
    onOpenHiring: () -> Unit,
    onOpenHiringInterviews: () -> Unit,
    onOpenPayrollHub: () -> Unit,
    onOpenPayslips: () -> Unit,
    onOpenDina: () -> Unit,
    onOpenCompany: () -> Unit,
    onOpenReports: () -> Unit,
    onInvokeShortcut: (String) -> Unit,
    onOpenCustomizeShortcuts: () -> Unit,
    onOpenAddReminder: (LocalDate) -> Unit,
    onDeleteReminder: (HomePersonalReminder) -> Unit,
    onSelectActor: (ActivityItem) -> Unit,
    onClickActivity: (ActivityItem) -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    val todayDate = remember { LocalDate.now() }
    val currentHour = remember { LocalTime.now().hour }
    val isDayOffToday = todayDate.dayOfWeek == DayOfWeek.FRIDAY || todayDate.dayOfWeek == DayOfWeek.SATURDAY
    val dateSubtitle = remember(todayDate, isArabic) {
        val loc = if (isArabic) Locale.forLanguageTag("ar") else Locale.US
        todayDate.format(DateTimeFormatter.ofPattern("EEEE d MMMM", loc))
    }

    // Time-of-day Greeting + Date subtitle (`home.js` `GREET()` + `HEAD()`)
    val greetingName = (resolvedViewerName?.takeIf { it.isNotBlank() } ?: data.viewer?.displayName)
        ?.trim()
        ?.takeIf { it.isNotBlank() }
        ?.substringBefore(" ")
    Column(
        modifier = Modifier.padding(horizontal = 4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = if (greetingName != null) {
                val resId = when {
                    currentHour < 12 -> R.string.v13_home_greeting_morning
                    currentHour < 17 -> R.string.v13_home_greeting_afternoon
                    else -> R.string.v13_home_greeting_evening
                }
                stringResource(resId, greetingName)
            } else {
                stringResource(R.string.home_greeting_default)
            },
            style = textStyles.screenTitle,
            color = FiveHrPalette.Ink,
            modifier = Modifier.testTag("home_title"),
        )
        Text(
            text = dateSubtitle,
            style = textStyles.small.copy(fontWeight = FontWeight.SemiBold),
            color = FiveHrPalette.TextQuiet,
        )
    }

    // Role-specific hero stack (`#2894` / prototype `home.js` `HOME[role]`)
    val today = data.todayAttendance
    val normTodayStatus = today?.status?.trim()?.lowercase(Locale.US).orEmpty()
    val isStatusDayOff = normTodayStatus == "day_off" || normTodayStatus == "holiday" || normTodayStatus == "on_leave"
    val isCheckedIn = !today?.checkInTime.isNullOrBlank() && today?.checkOutTime.isNullOrBlank()
    val isPersonalHero = role == FiveHrRole.EMPLOYEE || role == FiveHrRole.MANAGER

    if ((isDayOffToday || isStatusDayOff) && !isCheckedIn) {
        HomeDayOffBanner()
    }

    if (isPersonalHero) {
        // Dark-blue personal slide-to-check-in / check-out hero card (`emp:home`, `mgr:home`)
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("home_role_hero"),
            shape = RoundedCornerShape(30.dp),
            color = FiveHrPalette.Brand,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(spacing.CardPadding),
                verticalArrangement = Arrangement.spacedBy(spacing.Space3),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.home_today_attendance_title),
                        style = textStyles.smallBold,
                        color = FiveHrPalette.Surface.copy(alpha = 0.82f),
                    )
                    if (!today?.checkInTime.isNullOrBlank()) {
                        Text(
                            text = stringResource(R.string.home_checked_in_at, today?.checkInTime.orEmpty()),
                            style = textStyles.smallBold,
                            color = FiveHrPalette.Surface.copy(alpha = 0.88f),
                        )
                    }
                }
                Text(
                    text = today?.workedMinutes?.takeIf { it > 0 }?.let { mins ->
                        stringResource(
                            R.string.v13_home_worked_duration,
                            FiveTextRules.formatDuration(mins, isArabic = isArabic),
                        )
                    } ?: (today?.status ?: stringResource(R.string.home_not_checked_in)),
                    style = textStyles.screenTitle,
                    color = FiveHrPalette.Surface,
                    modifier = Modifier.testTag("home_today_status"),
                )
                SlideToCheckInBar(
                    isCheckedIn = isCheckedIn,
                    onTriggered = onOpenAttendance,
                )
            }
        }
    } else {
        // 1. Prototype `inStrip()`: Live attendance ring + team face circles right under greeting
        val hasAttendanceStripData = teamDay != null ||
            data.weekSummary != null ||
            data.recentActivity.any { !it.actorName.isNullOrBlank() }
        if ((role == FiveHrRole.OWNER || role == FiveHrRole.HR) && hasAttendanceStripData) {
            HomeAttendanceStrip(
                weekSummary = data.weekSummary,
                recentActivity = data.recentActivity,
                teamDay = teamDay,
                onOpenAttendance = onOpenAttendance,
                onSelectActor = onSelectActor,
            )
        }

        // 2. Prototype `payLive()`: Signature `#0011A8` hero Payroll card (or setup card when 0 runs)
        if (role == FiveHrRole.OWNER || role == FiveHrRole.HR || role == FiveHrRole.FINANCE) {
            HomePayrollLiveCard(
                payrollRun = payrollRun,
                onOpenPayrollHub = onOpenPayrollHub,
            )
        }

        // Role hero banner for Finance (before pay) or Recruiter (next interview)
        if (role == FiveHrRole.FINANCE) {
            HomeRoleHeroCard(
                title = stringResource(R.string.v13_home_finance_before_pay),
                subtitle = stringResource(R.string.v13_home_finance_before_pay_sub),
                cta = stringResource(R.string.v13_home_payroll_open_cta),
                onClick = onOpenPayrollHub,
            )
        } else if (role == FiveHrRole.RECRUITER) {
            HomeRoleHeroCard(
                title = stringResource(R.string.v13_home_recruiter_next_title),
                subtitle = stringResource(R.string.v13_home_recruiter_next_sub),
                cta = stringResource(R.string.v13_home_hiring_open_cta),
                onClick = onOpenHiringInterviews,
            )
        }
    }

    // 3. Prototype `deck()`: Peeking horizontal Waiting-for-You cards with 5-day calendar strip
    if ((data.pendingApprovalsCount > 0 || waitingItems.isNotEmpty()) && role != FiveHrRole.EMPLOYEE) {
        HomeWaitingDeck(
            pendingCount = maxOf(data.pendingApprovalsCount, waitingItems.size),
            waitingItems = waitingItems,
            onOpenRequests = onOpenRequests,
            onOpenItem = onOpenApprovalItem,
        )
    }

    // 4. Prototype `scuts()`: 4 crisp white circular shortcut tiles
    HomeCustomizableShortcuts(
        role = role,
        activeIds = activeShortcutIds,
        onInvokeShortcut = onInvokeShortcut,
        onOpenCustomize = onOpenCustomizeShortcuts,
    )

    // Personal check-in status card for Owner/HR/Finance/Recruiter tucked cleanly below shortcuts
    if (!isPersonalHero) {
        HomeCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.Space3),
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(spacing.Space1),
                ) {
                    Text(
                        text = stringResource(R.string.home_today_attendance_title),
                        style = textStyles.smallBold,
                        color = FiveHrPalette.TextQuiet,
                    )
                    Text(
                        text = today?.status ?: stringResource(R.string.home_not_checked_in),
                        style = textStyles.itemTitle,
                        color = FiveHrPalette.Ink,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("home_today_status"),
                    )
                    if (!today?.checkInTime.isNullOrBlank()) {
                        Text(
                            text = stringResource(R.string.home_checked_in_at, today?.checkInTime.orEmpty()),
                            style = textStyles.small,
                            color = FiveHrPalette.TextQuiet,
                        )
                    }
                }
                Button(
                    onClick = onOpenAttendance,
                    modifier = Modifier.heightIn(min = 44.dp),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = FiveHrPalette.Brand,
                        contentColor = FiveHrPalette.Surface,
                    ),
                ) {
                    Text(
                        text = stringResource(
                            if (isCheckedIn) R.string.home_check_out_cta else R.string.home_check_in_cta,
                        ),
                        style = textStyles.buttonLabelDense,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }

    // Week summary metric strip
    val week = data.weekSummary
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(spacing.Space3),
    ) {
        HomeMetricTile(
            label = stringResource(R.string.home_week_days_label),
            value = if (week != null) "${week.daysPresent}/${week.daysExpected}" else "—",
            modifier = Modifier
                .weight(1f)
                .clickable(onClick = onOpenAttendance)
                .testTag("home_metric_week_days"),
        )
        HomeMetricTile(
            label = stringResource(R.string.home_pending_approvals_label),
            value = data.pendingApprovalsCount.toString(),
            highlighted = data.pendingApprovalsCount > 0,
            modifier = Modifier
                .weight(1f)
                .clickable(onClick = onOpenRequests)
                .testTag("home_metric_approvals"),
        )
    }

    // Interactive "The next days" 7-day strip + personal reminders (`home.js` `daysCard()`)
    HomeNextDaysCard(
        isArabic = isArabic,
        reminders = reminders,
        onOpenAddReminder = onOpenAddReminder,
        onDeleteReminder = onDeleteReminder,
    )

    // Recent activity list (clickable deep-links!)
    Text(
        text = stringResource(R.string.home_activity_heading),
        style = textStyles.sectionTitle,
        color = FiveHrPalette.Ink,
    )
    if (data.recentActivity.isEmpty()) {
        HomeCard {
            Text(
                text = stringResource(R.string.home_activity_empty),
                style = textStyles.body,
                color = FiveHrPalette.TextQuiet,
            )
        }
    } else {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = FiveHrPalette.Surface,
            shadowElevation = FiveHrTheme.elevation.Card,
            border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                data.recentActivity.forEachIndexed { index, item ->
                    if (index > 0) {
                        HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                    }
                    ActivityRow(
                        item = item,
                        isArabic = isArabic,
                        onClick = { onClickActivity(item) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ActivityRow(
    item: ActivityItem,
    isArabic: Boolean,
    onClick: () -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = spacing.RowMinHeight)
            .clickable(onClick = onClick)
            .padding(horizontal = spacing.RowPaddingHorizontal, vertical = spacing.RowPaddingVertical)
            .testTag("home_activity_row_${item.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.Space3),
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(
                    when (item.status?.lowercase()) {
                        "done", "approved", "present" -> FiveHrPalette.Done
                        "pending", "attention" -> FiveHrPalette.Attention
                        "failed", "rejected" -> FiveHrPalette.Failed
                        else -> FiveHrPalette.Brand
                    },
                ),
        )
        Column(modifier = Modifier.weight(1f)) {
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
        if (!item.timestamp.isNullOrBlank()) {
            Text(
                text = FiveTextRules.formatShortWhen(item.timestamp, isArabic = isArabic),
                style = textStyles.small,
                color = FiveHrPalette.TextQuiet,
                maxLines = 1,
                softWrap = false,
            )
        }
        FiveGlyph("chevron", Modifier.size(16.dp), FiveHrPalette.TextQuiet)
    }
}

@Composable
private fun HomeMetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = if (highlighted) FiveHrPalette.AttentionTint else FiveHrPalette.Surface,
        shadowElevation = FiveHrTheme.elevation.Card,
        border = BorderStroke(
            FiveHrTheme.elevation.Hairline,
            if (highlighted) FiveHrPalette.Attention else FiveHrPalette.Line,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(spacing.Space4),
            verticalArrangement = Arrangement.spacedBy(spacing.Space1),
        ) {
            Text(
                text = value,
                style = textStyles.screenTitle,
                color = if (highlighted) FiveHrPalette.AttentionInk else FiveHrPalette.Ink,
            )
            Text(
                text = label,
                style = textStyles.small,
                color = if (highlighted) FiveHrPalette.AttentionInk else FiveHrPalette.TextQuiet,
            )
        }
    }
}

@Composable
private fun HomeLoadingCard() {
    HomeCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = FiveHrTheme.spacing.Space4)
                .testTag("home_loading"),
            horizontalArrangement = Arrangement.spacedBy(FiveHrTheme.spacing.Space3, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
                color = FiveHrPalette.Brand,
            )
            Text(
                text = stringResource(R.string.home_loading),
                style = FiveHrTheme.textStyles.body,
                color = FiveHrPalette.TextQuiet,
            )
        }
    }
}

@Composable
private fun HomeEmptyCard(
    displayName: String?,
    onOpenProfile: () -> Unit,
    onOpenAttendance: () -> Unit,
    onOpenLeave: () -> Unit,
    onOpenPayslips: () -> Unit,
    onOpenDina: () -> Unit,
) {
    Text(
        text = if (!displayName.isNullOrBlank()) {
            stringResource(R.string.v13_home_greeting_welcome, displayName.substringBefore(" "))
        } else {
            stringResource(R.string.home_greeting_default)
        },
        style = FiveHrTheme.textStyles.screenTitle,
        color = FiveHrPalette.Ink,
        modifier = Modifier.testTag("home_title"),
    )
    HomeCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("home_empty"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(FiveHrTheme.spacing.Space3),
        ) {
            FiveHrBlueRingMedallion(glyph = "home", size = 76.dp)
            Text(
                text = stringResource(R.string.home_empty_title),
                style = FiveHrTheme.textStyles.sectionTitle,
                color = FiveHrPalette.Ink,
            )
            Text(
                text = stringResource(R.string.home_empty_body),
                style = FiveHrTheme.textStyles.body,
                color = FiveHrPalette.TextQuiet,
            )
            Button(
                onClick = onOpenAttendance,
                modifier = Modifier.heightIn(min = FiveHrTheme.spacing.MinTouchTarget),
                shape = RoundedCornerShape(24.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = FiveHrPalette.ProtoBlack,
                    contentColor = FiveHrPalette.Surface,
                ),
            ) {
                Text(
                    text = stringResource(R.string.home_check_in_cta),
                    style = FiveHrTheme.textStyles.buttonLabelDense,
                )
            }
        }
    }
    HomeDayOneChecklistCard(
        onOpenProfile = onOpenProfile,
        onOpenAttendance = onOpenAttendance,
        onOpenLeave = onOpenLeave,
        onOpenPayslips = onOpenPayslips,
        onOpenDina = onOpenDina,
    )
}

@Composable
private fun HomeErrorCard(
    message: String,
    onRetry: () -> Unit,
) {
    HomeCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("home_error"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(FiveHrTheme.spacing.Space3),
        ) {
            FiveHrBlueRingMedallion(glyph = "alert", isError = true, size = 76.dp)
            Text(
                text = stringResource(R.string.home_error_title),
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
                    .testTag("home_retry_button"),
                shape = RoundedCornerShape(24.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = FiveHrPalette.ProtoBlack,
                    contentColor = FiveHrPalette.Surface,
                ),
            ) {
                Text(
                    text = stringResource(R.string.gate_retry_button),
                    style = FiveHrTheme.textStyles.buttonLabelDense,
                )
            }
        }
    }
}

@Composable
private fun HomeRoleHeroCard(
    title: String,
    subtitle: String,
    cta: String,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("home_role_hero"),
        shape = RoundedCornerShape(22.dp),
        color = FiveHrPalette.Brand,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(FiveHrTheme.spacing.CardPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = title,
                    style = FiveHrTheme.textStyles.sectionTitle,
                    color = FiveHrPalette.Surface,
                )
                Text(
                    text = subtitle,
                    style = FiveHrTheme.textStyles.small,
                    color = FiveHrPalette.Surface.copy(alpha = 0.85f),
                )
            }
            Button(
                onClick = onClick,
                shape = RoundedCornerShape(20.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = FiveHrPalette.Surface,
                    contentColor = FiveHrPalette.Brand,
                ),
            ) {
                Text(
                    text = cta,
                    style = FiveHrTheme.textStyles.buttonLabelDense,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@Composable
private fun HomeCard(content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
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
private fun MoreSheetRow(
    label: String,
    testTag: String,
    textColor: androidx.compose.ui.graphics.Color = FiveHrPalette.Ink,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = FiveHrTheme.spacing.RowMinHeight)
            .clickable(onClick = onClick)
            .padding(horizontal = FiveHrTheme.spacing.Space2, vertical = FiveHrTheme.spacing.Space3)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = FiveHrTheme.textStyles.itemTitle,
            color = textColor,
        )
    }
}
