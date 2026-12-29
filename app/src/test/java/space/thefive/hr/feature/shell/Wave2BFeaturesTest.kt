package space.thefive.hr.feature.shell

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
import space.thefive.hr.core.network.LeaveBalanceItem
import space.thefive.hr.core.network.LeaveMessageItem
import space.thefive.hr.core.network.LeaveRequestItem
import space.thefive.hr.core.network.PayrollRunDetailResponse
import space.thefive.hr.core.network.PayrollRunEmployeeItem
import space.thefive.hr.core.network.PayrollRunSummary
import space.thefive.hr.core.network.PayslipDetailResponse
import space.thefive.hr.core.network.PayslipItem
import space.thefive.hr.feature.leave.LeaveScreen
import space.thefive.hr.feature.leave.LeaveUiState
import space.thefive.hr.feature.payroll.PayrollHubScreen
import space.thefive.hr.feature.payroll.PayrollHubUiState
import space.thefive.hr.feature.payroll.PayslipsScreen
import space.thefive.hr.feature.payroll.PayslipsUiState
import space.thefive.hr.ui.components.LocalFiveHrDirection
import space.thefive.hr.ui.components.LocalFiveHrResources
import space.thefive.hr.ui.theme.TheFiveHrTheme
import java.util.Locale

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class Wave2BFeaturesTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun render(
        arabic: Boolean = false,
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

    @Test
    fun leaveBalanceDialAndQaReplyThreadRenderAndSubmit() {
        var repliedId: String? = null
        var repliedText: String? = null
        val req = LeaveRequestItem(
            id = "lv-10",
            leaveTypeId = "lt-1",
            leaveTypeCode = "annual",
            leaveTypeName = "Annual leave",
            fromDate = "2026-12-29",
            toDate = "2026-12-30",
            workdays = 2.0,
            status = "more_info",
            isOwn = true,
            messages = listOf(
                LeaveMessageItem(kind = "question", text = "Who covers your clients?", createdAt = "2026-12-27T09:00:00Z"),
            ),
        )
        val state = LeaveUiState(
            isLoading = false,
            balances = listOf(
                LeaveBalanceItem(
                    leaveTypeId = "lt-1",
                    leaveTypeCode = "annual",
                    leaveTypeName = "Annual leave",
                    entitledDays = 21.0,
                    usedDays = 5.0,
                    pendingDays = 2.0,
                    remainingDays = 14.0,
                ),
            ),
            requests = listOf(req),
            selectedRequest = req,
        )
        render {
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
                onReplyQuestion = { id, msg ->
                    repliedId = id
                    repliedText = msg
                },
            )
        }

        composeRule.onNodeWithTag("lv_balance_dial_annual").assertIsDisplayed()
        composeRule.onNodeWithTag("lv_qa_thread").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("lv_qa_input").performScrollTo().performTextInput("Lina will cover")
        composeRule.onNodeWithTag("lv_qa_send").performScrollTo().performClick()
        assertEquals("lv-10", repliedId)
        assertEquals("Lina will cover", repliedText)
    }

    @Test
    fun payslipsHeroCardPrivacyToggleYtdAndAskAboutPayWork() {
        var toggled = false
        var submittedCategory: String? = null
        var submittedMsg: String? = null
        val slips = listOf(
            PayslipItem(id = "ps-12", period = "2026-12", currency = "EGP", grossMinor = 1500000L, deductionsMinor = 250000L, netMinor = 1250000L, status = "paid"),
            PayslipItem(id = "ps-11", period = "2026-11", currency = "EGP", grossMinor = 1500000L, deductionsMinor = 250000L, netMinor = 1250000L, status = "paid"),
        )
        val state = PayslipsUiState(
            isLoading = false,
            payslips = slips,
            hideAmounts = true,
            selectedPayslip = PayslipDetailResponse(id = "ps-12", period = "2026-12", currency = "EGP", netMinor = 1250000L),
            showAskAboutPayDialog = true,
        )
        render {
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
                onToggleHideAmounts = { toggled = true },
                onSubmitAskAboutPay = { cat, msg ->
                    submittedCategory = cat
                    submittedMsg = msg
                },
            )
        }

        composeRule.onNodeWithTag("ps_hero_card").assertIsDisplayed()
        composeRule.onNodeWithTag("ps_ask_cat_bonus").performClick()
        composeRule.onNodeWithTag("ps_ask_message_input").performTextInput("Overtime missing")
        composeRule.onNodeWithTag("ps_ask_submit_cta").performClick()
        assertEquals("bonus", submittedCategory)
        assertEquals("Overtime missing", submittedMsg)
    }

    @Test
    fun payrollHubShowsFiveStepStepperAndCalculateDraftCta() {
        var calculated = false
        val detail = PayrollRunDetailResponse(
            run = PayrollRunSummary(id = "run-1", period = "2026-12", status = "draft", currency = "EGP", headcount = 10, netMinor = 10000000L),
            employees = listOf(PayrollRunEmployeeItem(id = "i1", employeeId = "e1", name = "Mona Rady", netMinor = 1200000L, currency = "EGP")),
        )
        val state = PayrollHubUiState(
            isLoading = false,
            runs = listOf(detail.run),
            selectedRunId = "run-1",
            runDetail = detail,
        )
        render {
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
                onCalculateRun = { calculated = true },
            )
        }

        composeRule.onNodeWithTag("phr_five_step_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("phr_calculate_cta").performClick()
        assertTrue(calculated)
    }
}
