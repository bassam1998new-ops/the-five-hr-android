package space.thefive.hr.feature.payroll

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
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import space.thefive.hr.core.network.PayrollBlocker
import space.thefive.hr.core.network.PayrollRunDetailResponse
import space.thefive.hr.core.network.PayrollRunEmployeeItem
import space.thefive.hr.core.network.PayrollRunSummary
import space.thefive.hr.core.network.PayrollSettingsData
import space.thefive.hr.ui.components.LocalFiveHrDirection
import space.thefive.hr.ui.components.LocalFiveHrResources
import space.thefive.hr.ui.theme.TheFiveHrTheme
import java.util.Locale

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class PayrollHubScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun renderLocalized(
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

    private fun sampleEmployee(id: String = "emp-1") = PayrollRunEmployeeItem(
        id = id,
        employeeId = "e-10",
        name = "Nadia Hassan",
        role = "Product Designer",
        baseMinor = 1500000L,
        bonusesMinor = 200000L,
        deductionsMinor = 100000L,
        loansMinor = 50000L,
        netMinor = 1550000L,
        currency = "SAR",
        status = "ready",
        deliveryStatus = "pending",
        notes = "Approved overtime https://blocked.example.test/pay",
    )

    private fun renderScreen(
        state: PayrollHubUiState,
        arabic: Boolean = false,
        onRequestCriticalAction: (PayrollCriticalAction) -> Unit = {},
        onConfirmCriticalAction: (String) -> Unit = {},
        onSelectEmployee: (PayrollRunEmployeeItem) -> Unit = {},
        onOpenAdjustmentDialog: () -> Unit = {},
        onAdjustmentKindChanged: (String) -> Unit = {},
        onAdjustmentLabelChanged: (String) -> Unit = {},
        onAdjustmentAmountChanged: (String) -> Unit = {},
        onSubmitAdjustment: (String) -> Unit = {},
        onRemoveSelectedEmployee: (String) -> Unit = {},
        onToggleAutoEmailPayslips: (Boolean) -> Unit = {},
        onToggleRequireAttendanceSync: (Boolean) -> Unit = {},
        onUpdatePaydayOfMonth: (Int) -> Unit = {},
        onOpenRequestAccessDialog: () -> Unit = {},
    ) {
        renderLocalized(arabic = arabic) {
            PayrollHubScreen(
                state = state,
                onBack = {},
                onRetry = {},
                onOpenPeriodPicker = {},
                onDismissPeriodPicker = {},
                onSelectRun = {},
                onOpenSettings = {},
                onDismissSettings = {},
                onToggleAutoEmailPayslips = onToggleAutoEmailPayslips,
                onToggleRequireAttendanceSync = onToggleRequireAttendanceSync,
                onUpdatePaydayOfMonth = onUpdatePaydayOfMonth,
                onRequestCriticalAction = onRequestCriticalAction,
                onDismissCriticalAction = {},
                onConfirmCriticalAction = onConfirmCriticalAction,
                onSelectEmployee = onSelectEmployee,
                onDismissEmployee = {},
                onOpenAdjustmentDialog = onOpenAdjustmentDialog,
                onDismissAdjustmentDialog = {},
                onAdjustmentKindChanged = onAdjustmentKindChanged,
                onAdjustmentLabelChanged = onAdjustmentLabelChanged,
                onAdjustmentAmountChanged = onAdjustmentAmountChanged,
                onSubmitAdjustment = onSubmitAdjustment,
                onRemoveSelectedEmployee = onRemoveSelectedEmployee,
                onOpenRequestAccessDialog = onOpenRequestAccessDialog,
                onDismissRequestAccessDialog = {},
                onSubmitAccessRequest = {},
            )
        }
    }

    @Test
    fun rendersTotalsWithNullDashPartialNoticeBlockerDisablingApproveAndReopenCta() {
        var requestedAction: PayrollCriticalAction? = null
        val run = PayrollRunSummary(
            id = "run-1",
            period = "2026-12",
            status = "reviewed",
            headcount = 12,
            netMinor = 24000000L,
            adjustmentsCount = null,
            currency = "SAR",
            payday = null,
        )
        val state = PayrollHubUiState(
            isLoading = false,
            runs = listOf(run),
            selectedRunId = run.id,
            runDetail = PayrollRunDetailResponse(
                run = run,
                blockers = listOf(
                    PayrollBlocker(
                        id = "b-att",
                        title = "Unresolved attendance hours",
                        description = "Review before approving",
                        blocking = true,
                        draftOnly = true,
                        affectedCount = 2,
                    ),
                ),
                employees = listOf(sampleEmployee()),
                partialNotice = "Attendance sync incomplete",
            ),
        )

        renderScreen(
            state = state,
            arabic = false,
            onRequestCriticalAction = { requestedAction = it },
        )

        composeRule.onNodeWithTag("phr_title").assertIsDisplayed()
        composeRule.onNodeWithTag("phr_partial_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("phr_totals_card").assertIsDisplayed()
        composeRule.onNodeWithTag("phr_tile_net_pay").assertTextContains("SAR 240,000.00", substring = true)
        composeRule.onNodeWithTag("phr_tile_headcount").assertTextContains("12", substring = true)
        composeRule.onNodeWithTag("phr_tile_adjustments").assertTextContains("—", substring = true)
        composeRule.onNodeWithTag("phr_tile_payday").assertTextContains("—", substring = true)
        composeRule.onNodeWithTag("phr_blocker_b-att").performScrollTo().assertIsDisplayed()

        // Primary Approve CTA is disabled with blocker reason
        composeRule.onNodeWithTag("phr_primary_action_cta").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Approve payroll").assertIsNotEnabled()
        composeRule.onNodeWithText("Resolve all blocking checks above before approving.").assertIsDisplayed()

        // Reopen to draft CTA triggers critical reopen request
        composeRule.onNodeWithTag("phr_reopen_cta").performScrollTo().performClick()
        assertEquals(PayrollCriticalAction.Reopen, requestedAction)
    }

    @Test
    fun criticalConfirmDialogShowsHeadcountAndNetPayInArabicRtlAndConfirms() {
        var confirmedMessage: String? = null
        val run = PayrollRunSummary(
            id = "run-ar",
            period = "2026-12",
            status = "draft",
            headcount = 24,
            netMinor = 34280000L,
            currency = "SAR",
        )
        val state = PayrollHubUiState(
            isLoading = false,
            runs = listOf(run),
            selectedRunId = run.id,
            runDetail = PayrollRunDetailResponse(run = run),
            pendingCriticalAction = PayrollCriticalAction.Approve,
        )

        renderScreen(
            state = state,
            arabic = true,
            onConfirmCriticalAction = { confirmedMessage = it },
        )

        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("phr_critical_confirm_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("phr_critical_body")
            .assertTextContains("24", substring = true)
            .assertTextContains("SAR 342,800.00", substring = true)
            .assertTextContains("لا يمكن التراجع", substring = true)

        composeRule.onNodeWithTag("phr_critical_confirm").performClick()
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()
        assertEquals("تم اعتماد الرواتب", confirmedMessage)
    }

    @Test
    fun employeeBreakdownShowsAddAdjustmentAndInlineRemoveConfirm() {
        var openedAdj = false
        var removedMsg: String? = null
        val emp = sampleEmployee()
        val run = PayrollRunSummary(id = "run-1", period = "2026-12", status = "draft", headcount = 1, netMinor = 1550000L)
        val state = PayrollHubUiState(
            isLoading = false,
            runs = listOf(run),
            selectedRunId = run.id,
            runDetail = PayrollRunDetailResponse(run = run, employees = listOf(emp)),
            selectedEmployee = emp,
        )

        renderScreen(
            state = state,
            arabic = false,
            onOpenAdjustmentDialog = { openedAdj = true },
            onRemoveSelectedEmployee = { removedMsg = it },
        )

        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("phr_employee_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("phr_add_adjustment_cta").performScrollTo().performClick()
        assertTrue(openedAdj)

        composeRule.onNodeWithTag("phr_remove_employee_cta").performScrollTo().performClick()
        composeRule.onNodeWithTag("phr_remove_inline_confirm").assertIsDisplayed()
        composeRule.onNodeWithTag("phr_remove_confirm_yes").performScrollTo().performClick()
        assertEquals("Employee removed from run", removedMsg)
    }

    @Test
    fun adjustmentDialogCapturesKindLabelAmountAndSubmits() {
        var capturedKind: String? = null
        var capturedLabel: String? = null
        var capturedAmount: String? = null
        var submittedMsg: String? = null
        val emp = sampleEmployee()
        val run = PayrollRunSummary(id = "run-1", period = "2026-12", status = "draft", headcount = 1, netMinor = 1550000L)
        val state = PayrollHubUiState(
            isLoading = false,
            runs = listOf(run),
            selectedRunId = run.id,
            runDetail = PayrollRunDetailResponse(run = run, employees = listOf(emp)),
            selectedEmployee = emp,
            showAdjustmentDialog = true,
        )

        renderScreen(
            state = state,
            arabic = false,
            onAdjustmentKindChanged = { capturedKind = it },
            onAdjustmentLabelChanged = { capturedLabel = it },
            onAdjustmentAmountChanged = { capturedAmount = it },
            onSubmitAdjustment = { submittedMsg = it },
        )

        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("phr_adjustment_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("phr_adj_kind_deduction").performClick()
        assertEquals("deduction", capturedKind)

        composeRule.onNodeWithTag("phr_adj_label_input").performTextInput("Late penalty")
        assertEquals("Late penalty", capturedLabel)

        composeRule.onNodeWithTag("phr_adj_amount_input").performTextInput("75.50")
        assertEquals("75.50", capturedAmount)

        composeRule.onNodeWithTag("phr_adj_submit").performClick()
        assertEquals("Adjustment added", submittedMsg)
    }

    @Test
    fun settingsDialogTogglesAndPaydayStepperTriggerCallbacks() {
        var toggledAutoEmail: Boolean? = null
        var toggledSync: Boolean? = null
        var updatedPayday: Int? = null
        val state = PayrollHubUiState(
            isLoading = false,
            showSettingsSheet = true,
            settings = PayrollSettingsData(
                defaultCurrency = "SAR",
                paydayOfMonth = 28,
                autoEmailPayslips = false,
                requireAttendanceSync = true,
                version = 2,
            ),
        )

        renderScreen(
            state = state,
            arabic = false,
            onToggleAutoEmailPayslips = { toggledAutoEmail = it },
            onToggleRequireAttendanceSync = { toggledSync = it },
            onUpdatePaydayOfMonth = { updatedPayday = it },
        )

        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("phr_settings_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("phr_settings_payday_value").assertTextContains("28", substring = true)
        composeRule.onNodeWithTag("phr_settings_payday_dec").performClick()
        assertEquals(27, updatedPayday)

        composeRule.onNodeWithTag("phr_settings_auto_email").performClick()
        assertEquals(true, toggledAutoEmail)

        composeRule.onNodeWithTag("phr_settings_attendance_sync").performClick()
        assertEquals(false, toggledSync)
    }

    @Test
    fun deniedStateShowsDeniedCardAndRequestAccessDialog() {
        val state = PayrollHubUiState(
            isLoading = false,
            isDenied = true,
            showRequestAccessDialog = true,
            grantorCount = 2,
        )

        renderScreen(state = state, arabic = false)

        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("phr_denied_card").assertIsDisplayed()
        composeRule.onNodeWithTag("request_access_dialog").assertIsDisplayed()
    }
}
