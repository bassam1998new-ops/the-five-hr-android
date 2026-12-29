package space.thefive.hr.feature

import android.content.res.Configuration
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import space.thefive.hr.core.network.ActivityItem
import space.thefive.hr.core.network.BillingInvoiceItem
import space.thefive.hr.core.network.BillingOverviewResponse
import space.thefive.hr.core.network.CompanySettingsOverview
import space.thefive.hr.core.network.HiringCandidateItem
import space.thefive.hr.core.network.HiringStageItem
import space.thefive.hr.core.network.HomeDashboardData
import space.thefive.hr.core.network.HomeViewer
import space.thefive.hr.core.network.PayrollBlocker
import space.thefive.hr.core.network.PayrollRunDetailResponse
import space.thefive.hr.core.network.PayrollRunEmployeeItem
import space.thefive.hr.core.network.PayrollRunSummary
import space.thefive.hr.core.network.PayslipItem
import space.thefive.hr.core.network.TodayAttendance
import space.thefive.hr.core.network.WeekSummary
import space.thefive.hr.feature.auth.SignInScreen
import space.thefive.hr.feature.auth.SignInUiState
import space.thefive.hr.feature.billing.BillingScreen
import space.thefive.hr.feature.billing.BillingUiState
import space.thefive.hr.feature.company.CompanyScreen
import space.thefive.hr.feature.company.CompanySectionTab
import space.thefive.hr.feature.company.CompanyUiState
import space.thefive.hr.feature.hiring.HiringScreen
import space.thefive.hr.feature.hiring.HiringUiState
import space.thefive.hr.feature.home.HomeScreen
import space.thefive.hr.feature.home.HomeUiState
import space.thefive.hr.feature.payroll.PayrollHubScreen
import space.thefive.hr.feature.payroll.PayrollHubUiState
import space.thefive.hr.feature.payroll.PayslipsScreen
import space.thefive.hr.feature.payroll.PayslipsUiState
import space.thefive.hr.ui.components.LocalFiveHrDirection
import space.thefive.hr.ui.components.LocalFiveHrResources
import space.thefive.hr.ui.theme.TheFiveHrTheme
import java.util.Locale

/**
 * Verifies 360dp phone layout invariants across EN (LTR) and AR (RTL) for all 6 screens
 * polished in the 360dp screenshot review.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp")
class Mobile360dpLayoutTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun renderAt360dp(
        arabic: Boolean,
        content: @Composable () -> Unit,
    ) {
        composeRule.setContent {
            val context = LocalContext.current
            val config = LocalConfiguration.current
            val locale = Locale.forLanguageTag(if (arabic) "ar" else "en")
            val localized = remember(context, config, arabic) {
                context.createConfigurationContext(
                    Configuration(config).apply {
                        setLocale(locale)
                        setLayoutDirection(locale)
                    },
                )
            }
            val direction = if (arabic) LayoutDirection.Rtl else LayoutDirection.Ltr
            CompositionLocalProvider(
                LocalContext provides localized,
                LocalConfiguration provides localized.resources.configuration,
                LocalFiveHrResources provides localized.resources,
                LocalFiveHrDirection provides direction,
                LocalLayoutDirection provides direction,
            ) {
                TheFiveHrTheme(isRtlOverride = arabic) {
                    Surface(modifier = Modifier.fillMaxSize()) {
                        content()
                    }
                }
            }
        }
    }

    private fun SemanticsNodeInteraction.assertSingleLineNoEllipsis(label: String) {
        assertIsDisplayed()
        val results = mutableListOf<TextLayoutResult>()
        val action = fetchSemanticsNode().config.getOrNull(SemanticsActions.GetTextLayoutResult)
        val ok = action?.action?.invoke(results) == true
        assertTrue("$label should expose TextLayoutResult", ok && results.isNotEmpty())
        val layout = results.first()
        val lineWidth = layout.getLineRight(0) - layout.getLineLeft(0)
        assertEquals("$label should render on 1 line", 1, layout.lineCount)
        assertFalse(
            "$label should not ellipsize or clip (sizeW=${layout.size.width}, lineW=$lineWidth, " +
                "ellipsized=${layout.isLineEllipsized(0)})",
            layout.isLineEllipsized(0) || lineWidth > layout.size.width + 0.5f,
        )
    }

    @Test
    fun signInForgotPasswordFitsOnOneLineAt360dpEn() {
        verifySignIn(arabic = false, forgotLabel = "Forgot password?")
    }

    @Test
    fun signInForgotPasswordFitsOnOneLineAt360dpAr() {
        verifySignIn(arabic = true, forgotLabel = "نسيت كلمة المرور؟")
    }

    private fun verifySignIn(arabic: Boolean, forgotLabel: String) {
        renderAt360dp(arabic = arabic) {
            SignInScreen(
                state = SignInUiState(email = "owner@example.com"),
                onEmailChanged = {},
                onPasswordChanged = {},
                onKeepSignedInChanged = {},
                onSubmit = {},
                onToggleLanguage = {},
                onOpenForgotPassword = {},
                onCloseForgotPassword = {},
                onResetEmailChanged = {},
                onSubmitPasswordReset = {},
                onOpenSignUp = {},
            )
        }
        composeRule.onNodeWithText(forgotLabel, useUnmergedTree = true)
            .assertSingleLineNoEllipsis("sign_in_forgot_button(ar=$arabic)")
    }

    @Test
    fun homeUnreadBadgeAndBottomBarFitOnOneLineAt360dpEn() {
        verifyHome(arabic = false, switcherLabel = "HR")
    }

    @Test
    fun homeUnreadBadgeAndBottomBarFitOnOneLineAt360dpAr() {
        verifyHome(arabic = true, switcherLabel = "الموارد البشرية")
    }

    private fun verifyHome(arabic: Boolean, switcherLabel: String) {
        val state = HomeUiState.Loaded(
            HomeDashboardData(
                viewer = HomeViewer(displayName = "Nadia Hassan", role = "HR Manager"),
                todayAttendance = TodayAttendance(status = "Checked in", checkInTime = "09:04"),
                weekSummary = WeekSummary(daysPresent = 4, daysExpected = 5, totalMinutes = 1920),
                pendingApprovalsCount = 3,
                unreadNotificationsCount = 2,
                recentActivity = listOf(ActivityItem(id = "a1", title = "Leave request", status = "pending")),
            ),
        )
        renderAt360dp(arabic = arabic) {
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
        composeRule.onNodeWithText(switcherLabel, useUnmergedTree = true)
            .assertSingleLineNoEllipsis("home_switcher[$switcherLabel](ar=$arabic)")
        composeRule.onNode(
            hasText("2") and hasAnyAncestor(hasTestTag("home_unread_badge")),
            useUnmergedTree = true,
        ).assertSingleLineNoEllipsis("home_unread_badge(ar=$arabic)")
        listOf("tab_home", "tab_people", "tab_hiring", "tab_payroll", "tab_more").forEach { tag ->
            composeRule.onNodeWithTag(tag, useUnmergedTree = true).assertIsDisplayed()
        }
    }

    @Test
    fun payslipsRowShowsFullAmountAndStatusPillsAt360dpEn() {
        verifyPayslips(arabic = false, statuses = listOf("Paid", "Approved"))
    }

    @Test
    fun payslipsRowShowsFullAmountAndStatusPillsAt360dpAr() {
        verifyPayslips(arabic = true, statuses = listOf("مدفوع", "معتمد"))
    }

    private fun verifyPayslips(arabic: Boolean, statuses: List<String>) {
        val state = PayslipsUiState(
            isLoading = false,
            selectedYear = 2026,
            availableYears = listOf(2026, 2025),
            payslips = listOf(
                PayslipItem(
                    id = "ps-1",
                    period = "2026-12",
                    currency = "SAR",
                    grossMinor = 1500000L,
                    deductionsMinor = 150000L,
                    netMinor = 1350000L,
                    status = "paid",
                    hasPdf = true,
                ),
                PayslipItem(
                    id = "ps-2",
                    period = "2026-11",
                    currency = "SAR",
                    grossMinor = 1500000L,
                    deductionsMinor = 150000L,
                    netMinor = 1350000L,
                    status = "approved",
                    hasPdf = true,
                ),
            ),
        )
        renderAt360dp(arabic = arabic) {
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
        composeRule.onNodeWithTag("ps_net_ps-1", useUnmergedTree = true)
            .assertSingleLineNoEllipsis("ps_net_ps-1(ar=$arabic)")
        statuses.forEach { statusText ->
            composeRule.onNodeWithText(statusText, useUnmergedTree = true)
                .assertSingleLineNoEllipsis("ps_status[$statusText](ar=$arabic)")
        }
    }

    @Test
    fun payrollHubTotalsAndEmployeeNamesFitWithoutTruncationAt360dpEn() {
        verifyPayrollHub(arabic = false)
    }

    @Test
    fun payrollHubTotalsAndEmployeeNamesFitWithoutTruncationAt360dpAr() {
        verifyPayrollHub(arabic = true)
    }

    private fun verifyPayrollHub(arabic: Boolean) {
        val run = PayrollRunSummary(
            id = "run-2026-12",
            period = "2026-12",
            status = PayrollHubUiState.STATUS_REVIEWED,
            headcount = 14,
            netMinor = 16650000L,
            adjustmentsCount = 2,
            currency = "SAR",
            payday = "2026-12-28",
        )
        val state = PayrollHubUiState(
            isLoading = false,
            runs = listOf(run),
            selectedRunId = run.id,
            runDetail = PayrollRunDetailResponse(
                run = run,
                blockers = listOf(PayrollBlocker(id = "b1", title = "Overtime", blocking = false)),
                employees = listOf(
                    PayrollRunEmployeeItem(
                        id = "emp-1",
                        employeeId = "e-1",
                        name = "Nadia Hassan",
                        role = "HR Manager",
                        netMinor = 1350000L,
                        currency = "SAR",
                        status = "ready",
                    ),
                ),
            ),
        )
        renderAt360dp(arabic = arabic) {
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
        composeRule.onNodeWithText("SAR 166,500.00", useUnmergedTree = true)
            .assertSingleLineNoEllipsis("phr_net_pay(ar=$arabic)")
        composeRule.onNodeWithText("2026-12-28", useUnmergedTree = true)
            .assertSingleLineNoEllipsis("phr_payday(ar=$arabic)")
        composeRule.onNodeWithText("Nadia Hassan", useUnmergedTree = true)
            .assertSingleLineNoEllipsis("phr_emp_name(ar=$arabic)")
        composeRule.onNodeWithTag("phr_employee_net_emp-1", useUnmergedTree = true)
            .assertSingleLineNoEllipsis("phr_emp_net(ar=$arabic)")
    }

    @Test
    fun hiringCandidateNameWarmAndStageBadgesFitWithoutTruncationAt360dpEn() {
        verifyHiring(arabic = false, warmLabel = "Warm")
    }

    @Test
    fun hiringCandidateNameWarmAndStageBadgesFitWithoutTruncationAt360dpAr() {
        verifyHiring(arabic = true, warmLabel = "مهتم")
    }

    private fun verifyHiring(arabic: Boolean, warmLabel: String) {
        val state = HiringUiState(
            isLoading = false,
            stages = listOf(
                HiringStageItem(key = "interview", label = "Interview", labelAr = "المقابلة"),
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
            ),
        )
        renderAt360dp(arabic = arabic) {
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
        composeRule.onNodeWithText("Salma Karim", useUnmergedTree = true)
            .assertSingleLineNoEllipsis("hir_candidate_name(ar=$arabic)")
        composeRule.onNodeWithTag("hir_candidate_stage_c-1", useUnmergedTree = true)
            .assertIsDisplayed()
        composeRule.onNodeWithText(warmLabel, useUnmergedTree = true)
            .assertSingleLineNoEllipsis("hir_warm(ar=$arabic)")
    }

    @Test
    fun companyTopBarTitleFitsWithoutTruncationAt360dpEn() {
        verifyCompany(arabic = false)
    }

    @Test
    fun companyTopBarTitleFitsWithoutTruncationAt360dpAr() {
        verifyCompany(arabic = true)
    }

    private fun verifyCompany(arabic: Boolean) {
        renderAt360dp(arabic = arabic) {
            CompanyScreen(
                state = CompanyUiState(
                    isLoading = false,
                    activeTab = CompanySectionTab.Settings,
                    settings = CompanySettingsOverview(companyName = "Acme Demo"),
                ),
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
        composeRule.onNodeWithTag("cmp_title", useUnmergedTree = true)
            .assertSingleLineNoEllipsis("cmp_title(ar=$arabic)")
    }

    @Test
    fun billingTopBarTitleFitsWithoutTruncationAt360dpEn() {
        verifyBilling(arabic = false)
    }

    @Test
    fun billingTopBarTitleFitsWithoutTruncationAt360dpAr() {
        verifyBilling(arabic = true)
    }

    private fun verifyBilling(arabic: Boolean) {
        renderAt360dp(arabic = arabic) {
            BillingScreen(
                state = BillingUiState(
                    isLoading = false,
                    overview = BillingOverviewResponse(
                        planName = "Growth",
                        planStatus = "active",
                        activeSeats = 14,
                        seatLimit = 25,
                        dinaCreditsUsed = 180,
                        dinaCreditsLimit = 500,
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
                        ),
                    ),
                ),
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
        composeRule.onNodeWithTag("bil_title", useUnmergedTree = true)
            .assertSingleLineNoEllipsis("bil_title(ar=$arabic)")
    }
}
