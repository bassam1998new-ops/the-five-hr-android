package space.thefive.hr.feature.leave

import android.content.res.Configuration
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import space.thefive.hr.core.network.LeaveBalanceItem
import space.thefive.hr.core.network.LeaveRequestItem
import space.thefive.hr.core.network.LeaveTypeItem
import space.thefive.hr.core.network.LeaveWorkdaysPreviewResponse
import space.thefive.hr.ui.components.LocalFiveHrDirection
import space.thefive.hr.ui.components.LocalFiveHrResources
import space.thefive.hr.ui.theme.TheFiveHrTheme
import java.util.Locale

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class LeaveScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleState(
        showRequestDialog: Boolean = false,
        showDecisionSheet: Boolean = false,
    ): LeaveUiState {
        val req = LeaveRequestItem(
            id = "lr-1",
            leaveTypeId = "lt-1",
            leaveTypeCode = "annual",
            leaveTypeName = "Annual Leave",
            leaveTypeNameAr = "إجازة سنوية",
            employeeName = "Sara",
            fromDate = "2026-12-20",
            toDate = "2026-12-24",
            workdays = 5.0,
            status = "pending",
            isOwn = false,
        )
        return LeaveUiState(
            isLoading = false,
            activeScope = LeaveUiState.SCOPE_TEAM,
            canReviewTeam = true,
            types = listOf(
                LeaveTypeItem(id = "lt-1", code = "annual", name = "Annual Leave", nameAr = "إجازة سنوية"),
            ),
            balances = listOf(
                LeaveBalanceItem(
                    leaveTypeId = "lt-1",
                    leaveTypeCode = "annual",
                    leaveTypeName = "Annual Leave",
                    leaveTypeNameAr = "إجازة سنوية",
                    entitledDays = 21.0,
                    usedDays = 4.0,
                    pendingDays = 2.0,
                    remainingDays = 15.0,
                ),
            ),
            requests = listOf(req),
            selectedRequest = if (showDecisionSheet) req else null,
            showRequestDialog = showRequestDialog,
            showDecisionSheet = showDecisionSheet,
            formTypeId = "lt-1",
            formFromDate = "2026-12-20",
            formToDate = "2026-12-24",
            workdaysPreview = if (showRequestDialog) {
                LeaveWorkdaysPreviewResponse(from = "2026-12-20", to = "2026-12-24", workdays = 5.0)
            } else {
                null
            },
        )
    }

    @Test
    fun rendersEnglishLeaveBalancesAndTriggersNewRequest() {
        var openedNewRequest = false
        composeRule.setContent {
            TheFiveHrTheme(isRtlOverride = false) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    LeaveScreen(
                        state = sampleState(),
                        onBack = {},
                        onRetry = {},
                        onSelectScope = {},
                        onSelectStatusFilter = {},
                        onOpenRequestDialog = { openedNewRequest = true },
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

        composeRule.onNodeWithTag("lv_title").assertIsDisplayed()
        composeRule.onNodeWithTag("lv_balances_section").assertIsDisplayed()
        composeRule.onNodeWithTag("lv_request_lr-1").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("lv_status_lr-1", useUnmergedTree = true).performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("lv_new_request_cta").performScrollTo().performClick()
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()
        assertTrue(openedNewRequest)
    }

    @Test
    fun rendersArabicRtlRequestFormWithWorkdaysPreview() {
        composeRule.setContent {
            val context = LocalContext.current
            val config = LocalConfiguration.current
            val localized = remember(context, config) {
                val locale = Locale.forLanguageTag("ar")
                context.createConfigurationContext(
                    Configuration(config).apply {
                        setLocale(locale)
                        setLayoutDirection(locale)
                    },
                )
            }
            CompositionLocalProvider(
                LocalContext provides localized,
                LocalConfiguration provides localized.resources.configuration,
                LocalFiveHrResources provides localized.resources,
                LocalFiveHrDirection provides LayoutDirection.Rtl,
                LocalLayoutDirection provides LayoutDirection.Rtl,
            ) {
                TheFiveHrTheme(isRtlOverride = true) {
                    Surface(modifier = Modifier.fillMaxSize()) {
                        LeaveScreen(
                            state = sampleState(showRequestDialog = true),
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
        }

        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("lv_request_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("lv_workdays_preview").assertIsDisplayed()
        composeRule.onNodeWithTag("lv_submit_request_cta").assertIsDisplayed()
    }

    @Test
    fun rendersDecisionDialogWithApproveAndRejectActions() {
        composeRule.setContent {
            TheFiveHrTheme(isRtlOverride = false) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    LeaveScreen(
                        state = sampleState(showDecisionSheet = true),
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

        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("lv_decision_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("lv_approve_cta").assertIsDisplayed()
        composeRule.onNodeWithTag("lv_reject_cta").assertIsDisplayed()
    }
}
