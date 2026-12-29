package space.thefive.hr

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.Test
import space.thefive.hr.core.network.ActivityItem
import space.thefive.hr.core.network.ApprovalQueueItem
import space.thefive.hr.core.network.AttendanceCorrectionItem
import space.thefive.hr.core.network.AttendanceDayItem
import space.thefive.hr.core.network.AttendanceSummary
import space.thefive.hr.core.network.BillingInvoiceItem
import space.thefive.hr.core.network.BillingOverviewResponse
import space.thefive.hr.core.network.CompanySettingsOverview
import space.thefive.hr.core.network.DinaProposal
import space.thefive.hr.core.network.EmergencyContact
import space.thefive.hr.core.network.HiringCandidateItem
import space.thefive.hr.core.network.HiringStageItem
import space.thefive.hr.core.network.HomeDashboardData
import space.thefive.hr.core.network.HomeViewer
import space.thefive.hr.core.network.LeaveBalanceItem
import space.thefive.hr.core.network.LeaveRequestItem
import space.thefive.hr.core.network.LeaveTypeItem
import space.thefive.hr.core.network.NotificationItem
import space.thefive.hr.core.network.PayrollBlocker
import space.thefive.hr.core.network.PayrollRunDetailResponse
import space.thefive.hr.core.network.PayrollRunEmployeeItem
import space.thefive.hr.core.network.PayrollRunSummary
import space.thefive.hr.core.network.PayslipItem
import space.thefive.hr.core.network.PersonSummary
import space.thefive.hr.core.network.ProfileData
import space.thefive.hr.core.network.SessionEntry
import space.thefive.hr.core.network.TodayAttendance
import space.thefive.hr.core.network.WeekSummary
import space.thefive.hr.feature.approvals.ApprovalsScreen
import space.thefive.hr.feature.approvals.ApprovalsUiState
import space.thefive.hr.feature.attendance.AttendanceScreen
import space.thefive.hr.feature.attendance.AttendanceUiState
import space.thefive.hr.feature.billing.BillingScreen
import space.thefive.hr.feature.billing.BillingUiState
import space.thefive.hr.feature.company.CompanyScreen
import space.thefive.hr.feature.company.CompanySectionTab
import space.thefive.hr.feature.company.CompanyUiState
import space.thefive.hr.feature.dina.DinaChatTurn
import space.thefive.hr.feature.dina.DinaScreen
import space.thefive.hr.feature.dina.DinaUiState
import space.thefive.hr.feature.hiring.HiringScreen
import space.thefive.hr.feature.hiring.HiringUiState
import space.thefive.hr.feature.home.HomeScreen
import space.thefive.hr.feature.home.HomeUiState
import space.thefive.hr.feature.leave.LeaveScreen
import space.thefive.hr.feature.leave.LeaveUiState
import space.thefive.hr.feature.notifications.NotificationsScreen
import space.thefive.hr.feature.notifications.NotificationsUiState
import space.thefive.hr.feature.payroll.PayrollHubScreen
import space.thefive.hr.feature.payroll.PayrollHubUiState
import space.thefive.hr.feature.payroll.PayslipsScreen
import space.thefive.hr.feature.payroll.PayslipsUiState
import space.thefive.hr.feature.people.PeopleDocumentsScreen
import space.thefive.hr.feature.people.PeopleDocumentsTab
import space.thefive.hr.feature.people.PeopleDocumentsUiState
import space.thefive.hr.feature.profile.ProfileScreen
import space.thefive.hr.feature.profile.ProfileUiState
import space.thefive.hr.feature.security.SessionsScreen
import space.thefive.hr.feature.security.SessionsUiState
import space.thefive.hr.ui.TestLocaleTheme
import space.thefive.hr.ui.captureEmulatorScreenshot
import space.thefive.hr.ui.setReadyContent
import space.thefive.hr.ui.testLocale
import space.thefive.hr.ui.testText
import space.thefive.hr.ui.theme.FiveHrPalette

/**
 * Populated emulator visual screenshot suite for all 14 core feature screens in EN (LTR) and AR (RTL).
 * Run on the Android 14 emulator via `-e uiLocale en` or `-e uiLocale ar`.
 */
class ScreenGalleryEmulatorTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun capture03Home() {
        val state = HomeUiState.Loaded(
            data = HomeDashboardData(
                viewer = HomeViewer(
                    displayName = "Nadia Hassan",
                    role = "HR Manager",
                    companyName = "Acme Demo",
                ),
                todayAttendance = TodayAttendance(
                    status = "Checked in",
                    checkInTime = "09:04",
                    workedMinutes = 245,
                ),
                weekSummary = WeekSummary(
                    daysPresent = 4,
                    daysExpected = 5,
                    totalMinutes = 1920,
                    lateCount = 0,
                ),
                pendingApprovalsCount = 3,
                unreadNotificationsCount = 2,
                recentActivity = listOf(
                    ActivityItem(
                        id = "act-1",
                        title = "Annual leave request submitted",
                        subtitle = "2026-12-28 – 2026-12-29",
                        timestamp = "09:30",
                        status = "pending",
                    ),
                    ActivityItem(
                        id = "act-2",
                        title = "Morning check-in recorded",
                        subtitle = "Acme Demo HQ",
                        timestamp = "09:04",
                        status = "done",
                    ),
                    ActivityItem(
                        id = "act-3",
                        title = "December payslip published",
                        subtitle = "2026-12",
                        timestamp = "Yesterday",
                        status = "done",
                    ),
                ),
            ),
        )

        compose.setReadyContent {
            TestLocaleTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = FiveHrPalette.Page) {
                    HomeScreen(
                        state = state,
                        onRetry = {},
                        onOpenProfile = {},
                        onOpenSessions = {},
                        onOpenAttendance = {},
                        onOpenRequests = {},
                        onToggleLanguage = {},
                    )
                }
            }
        }

        compose.onNodeWithTag("home_title").assertIsDisplayed()
        compose.onNodeWithTag("home_bottom_bar").assertIsDisplayed()
        compose.onNodeWithText(testText(R.string.home_today_attendance_title)).assertIsDisplayed()
        compose.onNodeWithText(testText(R.string.home_activity_heading)).assertExists()
        captureEmulatorScreenshot(compose, "03_home")
    }

    @Test
    fun capture04Attendance() {
        val state = AttendanceUiState(
            isLoading = false,
            month = "2026-12",
            checkinAction = AttendanceUiState.ACTION_CHECK_OUT,
            summary = AttendanceSummary(
                presentDays = 18,
                lateDays = 1,
                absentDays = 0,
                leaveDays = 2,
                totalMinutes = 8640,
            ),
            days = listOf(
                AttendanceDayItem(
                    date = "2026-12-24",
                    status = "present",
                    checkInTime = "09:02",
                    checkOutTime = "17:15",
                    workedMinutes = 493,
                ),
                AttendanceDayItem(
                    date = "2026-12-23",
                    status = "late",
                    checkInTime = "09:24",
                    checkOutTime = "17:30",
                    workedMinutes = 486,
                    lateMinutes = 24,
                ),
                AttendanceDayItem(
                    date = "2026-12-22",
                    status = "present",
                    checkInTime = "08:58",
                    checkOutTime = "17:05",
                    workedMinutes = 487,
                    correctionPending = true,
                ),
            ),
            corrections = listOf(
                AttendanceCorrectionItem(
                    id = "cor-1",
                    date = "2026-12-22",
                    correctionType = AttendanceUiState.CORRECTION_CHECK_IN,
                    requestedTime = "09:00",
                    reason = "Gate scanner delay",
                    status = "pending",
                ),
            ),
        )

        compose.setReadyContent {
            TestLocaleTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = FiveHrPalette.Page) {
                    AttendanceScreen(
                        state = state,
                        onBack = {},
                        onRetry = {},
                        onStartCheckin = {},
                        onCommitCheckin = {},
                        onRefuseBiometricConsent = {},
                        onCancelAttempt = {},
                        onDayClick = {},
                        onDismissDayDetail = {},
                        onOpenCorrectionDialog = {},
                        onDismissCorrectionDialog = {},
                        onCorrectionDateChanged = {},
                        onCorrectionTypeChanged = {},
                        onCorrectionTimeChanged = {},
                        onCorrectionReasonChanged = {},
                        onSubmitCorrection = {},
                    )
                }
            }
        }

        compose.onNodeWithTag("att_title")
            .assertIsDisplayed()
            .assertTextEquals(testText(R.string.att_title))
        compose.onNodeWithText(testText(R.string.att_daily_log_heading)).assertIsDisplayed()
        captureEmulatorScreenshot(compose, "04_attendance")
    }

    @Test
    fun capture05Leave() {
        val state = LeaveUiState(
            isLoading = false,
            types = listOf(
                LeaveTypeItem(
                    id = "lt-annual",
                    code = "annual",
                    name = "Annual Leave",
                    nameAr = "إجازة سنوية",
                ),
                LeaveTypeItem(
                    id = "lt-sick",
                    code = "sick",
                    name = "Sick Leave",
                    nameAr = "إجازة مرضية",
                ),
            ),
            balances = listOf(
                LeaveBalanceItem(
                    leaveTypeId = "lt-annual",
                    leaveTypeCode = "annual",
                    leaveTypeName = "Annual Leave",
                    leaveTypeNameAr = "إجازة سنوية",
                    entitledDays = 21.0,
                    usedDays = 6.0,
                    pendingDays = 2.0,
                    remainingDays = 13.0,
                ),
                LeaveBalanceItem(
                    leaveTypeId = "lt-sick",
                    leaveTypeCode = "sick",
                    leaveTypeName = "Sick Leave",
                    leaveTypeNameAr = "إجازة مرضية",
                    entitledDays = 10.0,
                    usedDays = 1.0,
                    pendingDays = 0.0,
                    remainingDays = 9.0,
                ),
            ),
            requests = listOf(
                LeaveRequestItem(
                    id = "lr-1",
                    leaveTypeId = "lt-annual",
                    leaveTypeCode = "annual",
                    leaveTypeName = "Annual Leave",
                    leaveTypeNameAr = "إجازة سنوية",
                    employeeName = "Nadia Hassan",
                    fromDate = "2026-12-28",
                    toDate = "2026-12-29",
                    workdays = 2.0,
                    reason = "Family travel",
                    status = "pending",
                    isOwn = true,
                ),
                LeaveRequestItem(
                    id = "lr-2",
                    leaveTypeId = "lt-annual",
                    leaveTypeCode = "annual",
                    leaveTypeName = "Annual Leave",
                    leaveTypeNameAr = "إجازة سنوية",
                    employeeName = "Nadia Hassan",
                    fromDate = "2026-11-10",
                    toDate = "2026-11-12",
                    workdays = 3.0,
                    reason = "Personal rest",
                    status = "approved",
                    isOwn = true,
                ),
            ),
        )

        compose.setReadyContent {
            TestLocaleTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = FiveHrPalette.Page) {
                    LeaveScreen(
                        state = state,
                        onBack = {},
                        onRetry = {},
                        onSelectScope = {},
                        onSelectStatusFilter = {},
                        onOpenRequestDialog = {},
                        onDismissRequestDialog = {},
                        onFormTypeChanged = {},
                        onFormFromDateChanged = {},
                        onFormToDateChanged = {},
                        onFormReasonChanged = {},
                        onSubmitLeaveRequest = {},
                        onRequestClick = {},
                        onDismissRequestDetail = {},
                        onCancelLeaveRequest = {},
                        onOpenDecisionSheet = {},
                        onDismissDecisionSheet = {},
                        onDecisionNoteChanged = {},
                        onSubmitDecision = { _, _ -> },
                        onOpenRequestAccessDialog = {},
                        onDismissRequestAccessDialog = {},
                        onSubmitAccessRequest = {},
                    )
                }
            }
        }

        compose.onNodeWithTag("lv_title")
            .assertIsDisplayed()
            .assertTextEquals(testText(R.string.lv_title))
        compose.onNodeWithText(testText(R.string.lv_balances_heading)).assertIsDisplayed()
        captureEmulatorScreenshot(compose, "05_leave")
    }

    @Test
    fun capture06Payslips() {
        val state = PayslipsUiState(
            isLoading = false,
            selectedYear = 2026,
            availableYears = listOf(2026, 2025, 2024),
            payslips = listOf(
                PayslipItem(
                    id = "ps-2026-12",
                    period = "2026-12",
                    currency = "SAR",
                    grossMinor = 1500000L,
                    deductionsMinor = 150000L,
                    netMinor = 1350000L,
                    status = "paid",
                    paidAt = "2026-12-25",
                    hasPdf = true,
                ),
                PayslipItem(
                    id = "ps-2026-11",
                    period = "2026-11",
                    currency = "SAR",
                    grossMinor = 1500000L,
                    deductionsMinor = 150000L,
                    netMinor = 1350000L,
                    status = "approved",
                    hasPdf = true,
                ),
                PayslipItem(
                    id = "ps-2026-10",
                    period = "2026-10",
                    currency = "SAR",
                    grossMinor = 1450000L,
                    deductionsMinor = 145000L,
                    netMinor = 1305000L,
                    status = "paid",
                    paidAt = "2026-10-28",
                    hasPdf = true,
                ),
            ),
        )

        compose.setReadyContent {
            TestLocaleTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = FiveHrPalette.Page) {
                    PayslipsScreen(
                        state = state,
                        onBack = {},
                        onRetry = {},
                        onSelectYear = {},
                        onPayslipClick = {},
                        onDismissDetail = {},
                        onRequestPdf = {},
                        onOpenPdfUrl = {},
                        onPdfUrlConsumed = {},
                        onOpenRequestAccessDialog = {},
                        onDismissRequestAccessDialog = {},
                        onSubmitAccessRequest = {},
                    )
                }
            }
        }

        compose.onNodeWithTag("ps_title")
            .assertIsDisplayed()
            .assertTextEquals(testText(R.string.ps_title))
        compose.onNodeWithTag("ps_list").assertIsDisplayed()
        captureEmulatorScreenshot(compose, "06_payslips")
    }

    @Test
    fun capture07PayrollHub() {
        val runSummary = PayrollRunSummary(
            id = "run-2026-12",
            period = "2026-12",
            status = PayrollHubUiState.STATUS_REVIEWED,
            headcount = 14,
            grossMinor = 18500000L,
            deductionsMinor = 1850000L,
            netMinor = 16650000L,
            adjustmentsCount = 2,
            currency = "SAR",
            payday = "2026-12-28",
            version = 3,
        )
        val state = PayrollHubUiState(
            isLoading = false,
            runs = listOf(runSummary),
            selectedRunId = runSummary.id,
            runDetail = PayrollRunDetailResponse(
                run = runSummary,
                blockers = listOf(
                    PayrollBlocker(
                        id = "blk-1",
                        title = "Pending overtime review",
                        description = "1 attendance exception awaiting HR confirmation",
                        blocking = false,
                        draftOnly = true,
                        affectedCount = 1,
                    ),
                ),
                employees = listOf(
                    PayrollRunEmployeeItem(
                        id = "emp-item-1",
                        employeeId = "emp-1",
                        name = "Nadia Hassan",
                        role = "HR Manager",
                        baseMinor = 1400000L,
                        bonusesMinor = 100000L,
                        deductionsMinor = 150000L,
                        netMinor = 1350000L,
                        currency = "SAR",
                        status = "ready",
                        deliveryStatus = "pending",
                    ),
                    PayrollRunEmployeeItem(
                        id = "emp-item-2",
                        employeeId = "emp-2",
                        name = "Omar Farouk",
                        role = "Product Engineer",
                        baseMinor = 1600000L,
                        bonusesMinor = 0L,
                        deductionsMinor = 160000L,
                        netMinor = 1440000L,
                        currency = "SAR",
                        status = "ready",
                        deliveryStatus = "pending",
                    ),
                ),
            ),
        )

        compose.setReadyContent {
            TestLocaleTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = FiveHrPalette.Page) {
                    PayrollHubScreen(
                        state = state,
                        onBack = {},
                        onRetry = {},
                        onOpenPeriodPicker = {},
                        onDismissPeriodPicker = {},
                        onSelectRun = {},
                        onOpenSettings = {},
                        onDismissSettings = {},
                        onToggleAutoEmailPayslips = {},
                        onToggleRequireAttendanceSync = {},
                        onUpdatePaydayOfMonth = {},
                        onRequestCriticalAction = {},
                        onDismissCriticalAction = {},
                        onConfirmCriticalAction = {},
                        onSelectEmployee = {},
                        onDismissEmployee = {},
                        onOpenAdjustmentDialog = {},
                        onDismissAdjustmentDialog = {},
                        onAdjustmentKindChanged = {},
                        onAdjustmentLabelChanged = {},
                        onAdjustmentAmountChanged = {},
                        onSubmitAdjustment = {},
                        onRemoveSelectedEmployee = {},
                        onOpenRequestAccessDialog = {},
                        onDismissRequestAccessDialog = {},
                        onSubmitAccessRequest = {},
                    )
                }
            }
        }

        compose.onNodeWithTag("phr_title")
            .assertIsDisplayed()
            .assertTextEquals(testText(R.string.phr_title))
        compose.onNodeWithTag("phr_totals_card").assertIsDisplayed()
        captureEmulatorScreenshot(compose, "07_payroll_hub")
    }

    @Test
    fun capture08People() {
        val state = PeopleDocumentsUiState(
            activeTab = PeopleDocumentsTab.Directory,
            isLoading = false,
            totalPeopleCount = 3,
            people = listOf(
                PersonSummary(
                    id = "p-1",
                    fullName = "Nadia Hassan",
                    fullNameAr = "نادية حسن",
                    jobTitle = "HR Manager",
                    department = "People Operations",
                    status = "active",
                    email = "nadia@acmedemo.example",
                    employeeCode = "EMP-001",
                ),
                PersonSummary(
                    id = "p-2",
                    fullName = "Omar Farouk",
                    fullNameAr = "عمر فاروق",
                    jobTitle = "Product Engineer",
                    department = "Engineering",
                    status = "active",
                    email = "omar@acmedemo.example",
                    employeeCode = "EMP-002",
                ),
                PersonSummary(
                    id = "p-3",
                    fullName = "Layla Mansour",
                    fullNameAr = "ليلى منصور",
                    jobTitle = "Payroll Specialist",
                    department = "Finance",
                    status = "active",
                    email = "layla@acmedemo.example",
                    employeeCode = "EMP-003",
                ),
            ),
        )

        compose.setReadyContent {
            TestLocaleTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = FiveHrPalette.Page) {
                    PeopleDocumentsScreen(
                        state = state,
                        onBack = {},
                        onRetry = {},
                        onSelectTab = {},
                        onSearchQueryChanged = {},
                        onSubmitSearch = {},
                        onPersonClick = {},
                        onDismissDetail = {},
                        onOpenEditSheet = {},
                        onDismissEditSheet = {},
                        onEditFullNameChanged = {},
                        onEditJobTitleChanged = {},
                        onEditDepartmentChanged = {},
                        onEditPhoneChanged = {},
                        onSavePersonEdits = {},
                        onRequestDownload = {},
                        onOpenDownloadUrl = {},
                        onDownloadUrlConsumed = {},
                        onOpenRequestAccessDialog = {},
                        onDismissRequestAccessDialog = {},
                        onSubmitAccessRequest = {},
                    )
                }
            }
        }

        compose.onNodeWithTag("ppl_title")
            .assertIsDisplayed()
            .assertTextEquals(testText(R.string.ppl_title))
        compose.onNodeWithTag("ppl_directory_list").assertIsDisplayed()
        captureEmulatorScreenshot(compose, "08_people")
    }

    @Test
    fun capture09Approvals() {
        val state = ApprovalsUiState(
            isLoading = false,
            side = "hr",
            pendingCount = 2,
            items = listOf(
                ApprovalQueueItem(
                    id = "ap-1",
                    kind = "leave",
                    status = "pending",
                    bucket = "needs_you",
                    title = "Annual Leave · 2 days",
                    detail = "2026-12-28 – 2026-12-29",
                    reason = "Family travel",
                    requesterName = "Nadia Hassan",
                    number = "LV-104",
                    raisedAt = "2026-12-24",
                    canDecide = true,
                ),
                ApprovalQueueItem(
                    id = "ap-2",
                    kind = "attendance",
                    status = "pending",
                    bucket = "needs_you",
                    title = "Check-in correction · 09:00",
                    detail = "2026-12-22",
                    reason = "Gate scanner delay",
                    requesterName = "Omar Farouk",
                    number = "AT-209",
                    raisedAt = "2026-12-23",
                    canDecide = true,
                ),
            ),
        )

        compose.setReadyContent {
            TestLocaleTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = FiveHrPalette.Page) {
                    ApprovalsScreen(
                        state = state,
                        onBack = {},
                        onRetry = {},
                        onSelectBucket = {},
                        onSelectKind = {},
                        onItemClick = {},
                        onDismissDetail = {},
                        onDecisionNoteChanged = {},
                        onSubmitDecision = {},
                        onMarkReceiptChecked = {},
                        onOpenRequestAccessDialog = {},
                        onDismissRequestAccessDialog = {},
                        onSubmitAccessRequest = {},
                    )
                }
            }
        }

        compose.onNodeWithTag("appr_title")
            .assertIsDisplayed()
            .assertTextEquals(testText(R.string.appr_title))
        compose.onNodeWithTag("appr_list").assertIsDisplayed()
        captureEmulatorScreenshot(compose, "09_approvals")
    }

    @Test
    fun capture10Dina() {
        val state = DinaUiState(
            chatId = "chat-demo-1",
            turns = listOf(
                DinaChatTurn(
                    id = "t-1",
                    isUser = true,
                    text = "Summarize December payroll readiness for Acme Demo.",
                ),
                DinaChatTurn(
                    id = "t-2",
                    isUser = false,
                    text = "14 employees are ready for the 2026-12 payroll run. One non-blocking overtime review item remains in draft.",
                    proposal = DinaProposal(
                        id = "prop-1",
                        kind = "dina",
                        title = "Approve leave carry-over for Omar Farouk",
                        beforeSummary = "Remaining balance: 4 days",
                        afterSummary = "Carry-over to 2027: 4 days",
                    ),
                    suggestions = listOf(
                        "Check attendance exceptions",
                        "Review open approvals",
                    ),
                ),
            ),
        )

        compose.setReadyContent {
            TestLocaleTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = FiveHrPalette.Page) {
                    DinaScreen(
                        state = state,
                        onBack = {},
                        onInputChanged = {},
                        onSendMessage = {},
                        onStopStreaming = {},
                        onConfirmProposal = {},
                        onDeclineProposal = {},
                        onOpenHistory = {},
                        onDismissHistory = {},
                        onSelectThread = {},
                        onNewChat = {},
                        onOpenSettings = {},
                        onDismissSettings = {},
                        onUpdateLanguage = {},
                        onToggleTypingSound = {},
                        onToggleSendVibration = {},
                        onToggleMemoryEnabled = {},
                        onDeleteMemory = {},
                        onRequestResetPreferences = {},
                        onDismissResetPreferences = {},
                        onConfirmResetPreferences = {},
                        onOpenRequestAccessDialog = {},
                        onDismissRequestAccessDialog = {},
                        onSubmitAccessRequest = {},
                    )
                }
            }
        }

        compose.onNodeWithTag("dina_title")
            .assertIsDisplayed()
            .assertTextEquals(testText(R.string.dina_chat_title))
        compose.onNodeWithTag("dina_message_list").assertIsDisplayed()
        captureEmulatorScreenshot(compose, "10_dina")
    }

    @Test
    fun capture11Hiring() {
        val state = HiringUiState(
            isLoading = false,
            stages = listOf(
                HiringStageItem(key = "screening", label = "Screening", labelAr = "الفرز"),
                HiringStageItem(key = "interview", label = "Interview", labelAr = "المقابلة"),
                HiringStageItem(key = "offer", label = "Offer", labelAr = "العرض"),
            ),
            candidates = listOf(
                HiringCandidateItem(
                    id = "c-1",
                    applicationId = "app-1",
                    name = "Salma Karim",
                    headline = "Senior Android Engineer",
                    stageKey = "interview",
                    stageLabel = "Interview",
                    roleTitle = "Mobile Engineer",
                    source = "Referral",
                    daysInStage = 3,
                    matchScore = 92,
                    warm = true,
                ),
                HiringCandidateItem(
                    id = "c-2",
                    applicationId = "app-2",
                    name = "Tariq Zayd",
                    headline = "People Operations Partner",
                    stageKey = "screening",
                    stageLabel = "Screening",
                    roleTitle = "HR Specialist",
                    source = "Careers page",
                    daysInStage = 2,
                    matchScore = 85,
                ),
            ),
        )

        compose.setReadyContent {
            TestLocaleTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = FiveHrPalette.Page) {
                    HiringScreen(
                        state = state,
                        onBack = {},
                        onRetry = {},
                        onSelectTab = {},
                        onSearchQueryChanged = {},
                        onSelectStage = {},
                        onCandidateClick = {},
                        onDismissCandidate = {},
                        onOpenMoveStageSheet = {},
                        onDismissMoveStageSheet = {},
                        onMoveNoteChanged = {},
                        onMoveCandidateToStage = { _, _, _ -> },
                        onRequestArchiveCandidate = {},
                        onDismissArchiveCandidate = {},
                        onArchiveReasonChanged = {},
                        onConfirmArchiveCandidate = {},
                        onRestoreCandidate = { _, _ -> },
                        onOpenRequestAccessDialog = {},
                        onDismissRequestAccessDialog = {},
                        onSubmitAccessRequest = {},
                    )
                }
            }
        }

        compose.onNodeWithTag("hir_title")
            .assertIsDisplayed()
            .assertTextEquals(testText(R.string.hir_title))
        compose.onNodeWithText("Salma Karim").assertIsDisplayed()
        captureEmulatorScreenshot(compose, "11_hiring")
    }

    @Test
    fun capture12Company() {
        val state = CompanyUiState(
            isLoading = false,
            activeTab = CompanySectionTab.Settings,
            settings = CompanySettingsOverview(
                companyName = "Acme Demo",
                country = "SA",
                timezone = "Asia/Riyadh",
                workweekDays = listOf("Sun", "Mon", "Tue", "Wed", "Thu"),
                pushApprovalsEnabled = true,
                pushPayrollEnabled = true,
                pushAnnouncementsEnabled = false,
                version = 1,
            ),
        )

        compose.setReadyContent {
            TestLocaleTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = FiveHrPalette.Page) {
                    CompanyScreen(
                        state = state,
                        onBack = {},
                        onRetry = {},
                        onSelectTab = {},
                        onSearchQueryChanged = {},
                        onSubmitSearch = {},
                        onClearSearch = {},
                        onTogglePushApprovals = {},
                        onTogglePushPayroll = {},
                        onTogglePushAnnouncements = {},
                        onSelectOperationsCategory = {},
                        onToggleTaskStatus = { _, _ -> },
                        onSupportSubjectChanged = {},
                        onSupportMessageChanged = {},
                        onSubmitSupportTicket = {},
                        onOpenBilling = {},
                        onOpenSessions = {},
                        onToggleLanguage = {},
                        onOpenRequestAccessDialog = {},
                        onDismissRequestAccessDialog = {},
                        onSubmitAccessRequest = {},
                    )
                }
            }
        }

        compose.onNodeWithTag("cmp_title")
            .assertIsDisplayed()
            .assertTextEquals(testText(R.string.cmp_title))
        compose.onNodeWithTag("cmp_company_name")
            .assertIsDisplayed()
            .assertTextEquals("Acme Demo")
        captureEmulatorScreenshot(compose, "12_company")
    }

    @Test
    fun capture13Billing() {
        val state = BillingUiState(
            isLoading = false,
            overview = BillingOverviewResponse(
                planName = "Growth",
                planStatus = "active",
                activeSeats = 14,
                seatLimit = 25,
                dinaCreditsUsed = 180,
                dinaCreditsLimit = 500,
                renewalDate = "2027-01-15",
                invoices = listOf(
                    BillingInvoiceItem(
                        id = "inv-1",
                        number = "INV-2026-12",
                        period = "2026-12",
                        amountMinor = 29900L,
                        currency = "USD",
                        status = "paid",
                        issuedAt = "2026-12-01",
                        hasPdf = true,
                    ),
                    BillingInvoiceItem(
                        id = "inv-2",
                        number = "INV-2026-11",
                        period = "2026-11",
                        amountMinor = 29900L,
                        currency = "USD",
                        status = "paid",
                        issuedAt = "2026-11-01",
                        hasPdf = true,
                    ),
                ),
            ),
        )

        compose.setReadyContent {
            TestLocaleTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = FiveHrPalette.Page) {
                    BillingScreen(
                        state = state,
                        onBack = {},
                        onRetry = {},
                        onRequestInvoicePdf = {},
                        onOpenPdfUrl = {},
                        onPdfUrlConsumed = {},
                        onOpenRequestAccessDialog = {},
                        onDismissRequestAccessDialog = {},
                        onSubmitAccessRequest = {},
                    )
                }
            }
        }

        compose.onNodeWithTag("bil_title")
            .assertIsDisplayed()
            .assertTextEquals(testText(R.string.bil_title))
        compose.onNodeWithTag("bil_plan_card").assertIsDisplayed()
        compose.onNodeWithText(testText(R.string.bil_play_safe_note)).assertIsDisplayed()
        captureEmulatorScreenshot(compose, "13_billing")
    }

    @Test
    fun capture14Notifications() {
        val state = NotificationsUiState(
            isLoading = false,
            unreadCount = 2,
            items = listOf(
                NotificationItem(
                    id = "n-1",
                    type = "leave",
                    title = "Leave request awaiting review",
                    body = "Nadia Hassan requested 2 days of annual leave.",
                    readAt = null,
                    createdAt = "2026-12-26 09:15",
                ),
                NotificationItem(
                    id = "n-2",
                    type = "payroll",
                    title = "December payroll ready",
                    body = "14 employees included in the 2026-12 run.",
                    readAt = null,
                    createdAt = "2026-12-25 16:40",
                ),
                NotificationItem(
                    id = "n-3",
                    type = "attendance",
                    title = "Check-in confirmed",
                    body = "Recorded at 09:04.",
                    readAt = "2026-12-25 09:05",
                    createdAt = "2026-12-25 09:04",
                ),
            ),
        )

        compose.setReadyContent {
            TestLocaleTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = FiveHrPalette.Page) {
                    NotificationsScreen(
                        state = state,
                        onBack = {},
                        onRetry = {},
                        onSelectFilter = {},
                        onNotificationClick = {},
                        onMarkAllRead = {},
                    )
                }
            }
        }

        compose.onNodeWithTag("notif_title")
            .assertIsDisplayed()
            .assertTextEquals(testText(R.string.notif_title))
        compose.onNodeWithTag("notif_list").assertIsDisplayed()
        captureEmulatorScreenshot(compose, "14_notifications")
    }

    @Test
    fun capture15Profile() {
        val lang = testLocale().language
        val state = ProfileUiState(
            isLoading = false,
            isArabic = lang == "ar",
            profile = ProfileData(
                id = "u-1",
                displayName = "Nadia Hassan",
                email = "nadia@acmedemo.example",
                role = "HR Manager",
                jobTitle = "HR Manager",
                department = "People Operations",
                employeeCode = "EMP-001",
                phone = "+966 50 000 0101",
                emergencyContact = EmergencyContact(
                    name = "Omar Farouk",
                    phone = "+966 50 000 0102",
                ),
                locale = lang,
            ),
            phoneInput = "+966 50 000 0101",
            emergencyNameInput = "Omar Farouk",
            emergencyPhoneInput = "+966 50 000 0102",
        )

        compose.setReadyContent {
            TestLocaleTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = FiveHrPalette.Page) {
                    ProfileScreen(
                        state = state,
                        onBack = {},
                        onRetry = {},
                        onPhoneChanged = {},
                        onEmergencyNameChanged = {},
                        onEmergencyPhoneChanged = {},
                        onSave = {},
                        onToggleLanguage = {},
                    )
                }
            }
        }

        compose.onNodeWithTag("profile_title")
            .assertIsDisplayed()
            .assertTextEquals(testText(R.string.s2_profile_title))
        compose.onNodeWithTag("profile_name").assertIsDisplayed()
        captureEmulatorScreenshot(compose, "15_profile")
    }

    @Test
    fun capture16Sessions() {
        val state = SessionsUiState(
            isLoading = false,
            sessions = listOf(
                SessionEntry(
                    id = "s-1",
                    current = true,
                    updatedAt = "2026-12-26 10:00",
                    userAgent = "Pixel 8 · Android 14",
                    ip = "192.0.2.10",
                ),
                SessionEntry(
                    id = "s-2",
                    current = false,
                    updatedAt = "2026-12-24 18:20",
                    userAgent = "Chrome on macOS",
                    ip = "192.0.2.24",
                ),
            ),
        )

        compose.setReadyContent {
            TestLocaleTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = FiveHrPalette.Page) {
                    SessionsScreen(
                        state = state,
                        onBack = {},
                        onRetry = {},
                        onRevokeSession = {},
                        onRequestSignOutAll = {},
                        onDismissSignOutAll = {},
                        onConfirmSignOutAll = {},
                    )
                }
            }
        }

        compose.onNodeWithTag("sessions_title")
            .assertIsDisplayed()
            .assertTextEquals(testText(R.string.sessions_title))
        compose.onNodeWithTag("session_current_badge_s-1").assertIsDisplayed()
        captureEmulatorScreenshot(compose, "16_sessions")
    }
}
