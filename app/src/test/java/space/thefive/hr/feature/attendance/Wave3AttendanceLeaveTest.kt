package space.thefive.hr.feature.attendance

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import space.thefive.hr.core.network.AttendanceDayItem
import space.thefive.hr.core.network.AttendanceSummary
import space.thefive.hr.core.network.LeaveBalanceItem
import space.thefive.hr.core.network.LeaveRequestItem
import space.thefive.hr.core.network.LeaveTeamBalanceRow
import space.thefive.hr.core.network.LeaveTypeItem
import space.thefive.hr.core.network.LeaveWorkdaysPreviewResponse
import space.thefive.hr.feature.leave.LeaveScreen
import space.thefive.hr.feature.leave.LeaveUiState
import space.thefive.hr.ui.theme.TheFiveHrTheme

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class Wave3AttendanceLeaveTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun attendanceHidesTeamTabsForEmployeeAndSwitchesMonthAndShowsCalendarAndHelp() {
        var selectedMonth = ""
        var clickedDay = ""

        composeRule.setContent {
            TheFiveHrTheme {
                AttendanceScreen(
                    state = AttendanceUiState(
                        isLoading = false,
                        month = "2026-12",
                        summary = AttendanceSummary(presentDays = 10, lateDays = 1, absentDays = 0, totalMinutes = 4800),
                        days = listOf(
                            AttendanceDayItem(date = "2026-12-15", status = "present"),
                        ),
                        geofenceBlocked = true,
                    ),
                    showTeamTabs = false,
                    onSelectMonth = { selectedMonth = it },
                    onBack = {},
                    onRetry = {},
                    onStartCheckin = {},
                    onCommitCheckin = {},
                    onRefuseBiometricConsent = {},
                    onCancelAttempt = {},
                    onDayClick = { clickedDay = it },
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

        // Team tabs hidden for Employee
        composeRule.onNodeWithTag("att_mode_bar").assertDoesNotExist()
        // Recovery guide shown on geofence block
        composeRule.onNodeWithTag("att_recovery_guide_card").assertIsDisplayed()
        // Interactive month switcher works
        composeRule.onNodeWithTag("att_month_prev").performClick()
        assertEquals("2026-11", selectedMonth)
        // Month calendar renders and clicking day 15 fires onDayClick
        composeRule.onNodeWithTag("att_month_calendar").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("att_cal_day_15").performClick()
        assertEquals("2026-12-15", clickedDay)
    }

    @Test
    fun attendanceShowsTwoTimeInputsWhenCorrectionTypeIsBoth() {
        composeRule.setContent {
            TheFiveHrTheme {
                AttendanceScreen(
                    state = AttendanceUiState(
                        isLoading = false,
                        showCorrectionDialog = true,
                        correctionType = AttendanceUiState.CORRECTION_BOTH,
                    ),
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

        composeRule.onNodeWithTag("att_correction_time_input").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("att_correction_time_out_input").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun leaveScreenShowsNeedsReplyCancelledFiltersTeamGanttAndTeamBalances() {
        var selectedFilter = ""

        composeRule.setContent {
            TheFiveHrTheme {
                LeaveScreen(
                    state = LeaveUiState(
                        isLoading = false,
                        activeScope = LeaveUiState.SCOPE_TEAM,
                        canReviewTeam = true,
                        teamBalances = listOf(
                            LeaveTeamBalanceRow(
                                employeeId = "emp-1",
                                employeeName = "Mona Hassan",
                                balances = listOf(
                                    LeaveBalanceItem(
                                        leaveTypeId = "annual",
                                        leaveTypeName = "Annual",
                                        entitledDays = 21.0,
                                        remainingDays = 14.0,
                                    ),
                                ),
                            ),
                        ),
                        requests = listOf(
                            LeaveRequestItem(
                                id = "lr-1",
                                employeeName = "Mona Hassan",
                                leaveTypeName = "Annual",
                                fromDate = "2026-12-29",
                                toDate = "2026-12-31",
                                workdays = 3.0,
                                status = "approved",
                            ),
                        ),
                    ),
                    onBack = {},
                    onRetry = {},
                    onSelectScope = {},
                    onSelectStatusFilter = { selectedFilter = it },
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

        // Needs reply & Cancelled filters exist
        composeRule.onNodeWithTag("lv_filter_more_info").performScrollTo().performClick()
        assertEquals(LeaveUiState.FILTER_MORE_INFO, selectedFilter)
        composeRule.onNodeWithTag("lv_filter_cancelled").performScrollTo().performClick()
        assertEquals(LeaveUiState.FILTER_CANCELLED, selectedFilter)

        // Switch to Who is away Gantt
        composeRule.onNodeWithTag("lv_team_view_gantt").performScrollTo().performClick()
        composeRule.onNodeWithTag("lv_who_is_away_gantt").assertIsDisplayed()

        // Switch to Days left balance rings
        composeRule.onNodeWithTag("lv_team_view_balances").performClick()
        composeRule.onNodeWithTag("lv_team_balances_card").assertIsDisplayed()
    }

    @Test
    fun leaveRequestDialogShowsRangeCalendarSmartWarningsAndAttachButton() {
        var pickedRange: Pair<String, String>? = null
        composeRule.setContent {
            TheFiveHrTheme {
                LeaveScreen(
                    state = LeaveUiState(
                        isLoading = false,
                        showRequestDialog = true,
                        formTypeId = "annual",
                        formFromDate = "2026-12-25",
                        formToDate = "2026-12-26",
                        types = listOf(LeaveTypeItem(id = "annual", code = "annual", name = "Annual")),
                        balances = listOf(LeaveBalanceItem(leaveTypeId = "annual", leaveTypeName = "Annual", entitledDays = 21.0, remainingDays = 2.0)),
                        workdaysPreview = LeaveWorkdaysPreviewResponse(workdays = 0.0),
                    ),
                    onBack = {},
                    onRetry = {},
                    onSelectScope = {},
                    onSelectStatusFilter = {},
                    onOpenRequestDialog = {},
                    onDismissRequestDialog = {},
                    onFormTypeChanged = {},
                    onFormFromDateChanged = {},
                    onFormToDateChanged = {},
                    onFormDateRangeSelected = { f, t -> pickedRange = f to t },
                    onFormReasonChanged = {},
                    onUploadAttachment = { _, _, _ -> },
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

        composeRule.onNodeWithTag("lv_warn_weekend").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("lv_range_calendar").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("lv_attach_file_cta").performScrollTo().assertIsDisplayed()
        assertTrue(pickedRange == null)
    }
}
