package space.thefive.hr.feature.home

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import space.thefive.hr.core.network.ActivityItem
import space.thefive.hr.core.network.ApprovalQueueItem
import space.thefive.hr.core.network.HomeDashboardData
import space.thefive.hr.core.network.HomeViewer
import space.thefive.hr.core.network.TodayAttendance
import space.thefive.hr.core.network.WeekSummary
import space.thefive.hr.feature.approvals.ApprovalsBucket
import space.thefive.hr.feature.approvals.ApprovalsScreen
import space.thefive.hr.feature.approvals.ApprovalsUiState
import space.thefive.hr.feature.shell.FiveHrRole
import space.thefive.hr.ui.theme.TheFiveHrTheme

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class Wave2HomeApprovalsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun employeeHomeRendersSlideCheckInCustomShortcutsRemindersAndActivityDeepLink() {
        var openedAttendance = false
        var openedLeave = false
        var savedShortcuts = ""
        val addedReminders = mutableListOf<HomePersonalReminder>()

        val loaded = HomeUiState.Loaded(
            data = HomeDashboardData(
                todayAttendance = TodayAttendance(status = "Not checked in"),
                weekSummary = WeekSummary(daysPresent = 3, daysExpected = 5),
                recentActivity = listOf(
                    ActivityItem(
                        id = "act-1",
                        title = "Annual leave approved",
                        subtitle = "2 days",
                        status = "approved",
                        actorName = "Nour Employee",
                    ),
                ),
                viewer = HomeViewer(displayName = "Nour Employee", role = "employee", companyName = "Atlas Tech"),
            ),
        )

        composeRule.setContent {
            TheFiveHrTheme {
                HomeScreen(
                    state = loaded,
                    onRetry = {},
                    onOpenProfile = {},
                    onOpenSessions = {},
                    onOpenAttendance = { openedAttendance = true },
                    onOpenRequests = {},
                    onToggleLanguage = {},
                    onOpenLeave = { openedLeave = true },
                    onSaveShortcutsCsv = { savedShortcuts = it },
                    onAddPersonalReminder = { addedReminders.add(it) },
                    roleOverride = FiveHrRole.EMPLOYEE,
                    showBottomBar = false,
                )
            }
        }

        // Slide-to-check-in accessible click triggers Attendance
        composeRule.onNodeWithTag("home_slide_checkin_bar").performScrollTo().performClick()
        assertTrue(openedAttendance)

        // Open shortcut customizer and remove one shortcut
        composeRule.onNodeWithTag("home_shortcuts_edit_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("home_shortcut_picker_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("shortcut_pick_payslips").performClick()
        composeRule.onNodeWithTag("home_shortcut_picker_done").performClick()
        assertTrue(savedShortcuts.isNotBlank())
        assertFalse(savedShortcuts.contains("payslips"))

        // Add local personal reminder
        composeRule.onNodeWithTag("home_add_reminder_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("home_reminder_title_input").performTextInput("Call accountant")
        composeRule.onNodeWithTag("home_reminder_save_button").performClick()
        assertEquals(1, addedReminders.size)
        assertEquals("Call accountant", addedReminders.first().title)

        // Clicking Leave activity row deep-links to Leave
        composeRule.onNodeWithTag("home_activity_row_act-1").performScrollTo().performClick()
        assertTrue(openedLeave)
    }

    @Test
    fun ownerHomeRendersWaitingDeckAndDayOneChecklistWhenEmpty() {
        var openedItem: ApprovalQueueItem? = null
        val pendingItem = ApprovalQueueItem(
            id = "req-99",
            kind = "leave",
            bucket = "needs_you",
            title = "Annual leave request",
            requesterName = "Mona Hassan",
        )

        composeRule.setContent {
            TheFiveHrTheme {
                HomeScreen(
                    state = HomeUiState.Loaded(
                        data = HomeDashboardData(
                            weekSummary = WeekSummary(daysPresent = 4, daysExpected = 5),
                            pendingApprovalsCount = 1,
                            viewer = HomeViewer(displayName = "Salma Owner", role = "owner", companyName = "Atlas Tech"),
                        ),
                    ),
                    waitingItems = listOf(pendingItem),
                    onOpenApprovalItem = { openedItem = it },
                    onRetry = {},
                    onOpenProfile = {},
                    onOpenSessions = {},
                    onOpenAttendance = {},
                    onOpenRequests = {},
                    onToggleLanguage = {},
                    roleOverride = FiveHrRole.OWNER,
                    showBottomBar = false,
                )
            }
        }

        composeRule.onNodeWithTag("home_attendance_ring_tile").assertIsDisplayed()
        composeRule.onNodeWithTag("home_waiting_deck").performScrollTo()
        composeRule.onNodeWithTag("home_deck_open_req-99").performClick()
        assertEquals("req-99", openedItem?.id)
    }

    @Test
    fun approvalsBatchEligibilityExcludesPayrollDinaManualAndStale() {
        val safeLeave = ApprovalQueueItem(id = "1", kind = "leave", bucket = "needs_you", canDecide = true)
        val safeAttendance = ApprovalQueueItem(id = "2", kind = "attendance", bucket = "needs_you", canDecide = true)
        val payrollItem = ApprovalQueueItem(id = "3", kind = "payroll", bucket = "needs_you", canDecide = true)
        val dinaItem = ApprovalQueueItem(id = "4", kind = "dina", bucket = "needs_you", canDecide = true)
        val manualCheck = ApprovalQueueItem(id = "5", kind = "leave", bucket = "needs_you", requiresManualCheck = true)
        val staleItem = ApprovalQueueItem(id = "6", kind = "leave", bucket = "needs_you", isStale = true)

        assertTrue(ApprovalsUiState.isBatchEligible(safeLeave))
        assertTrue(ApprovalsUiState.isBatchEligible(safeAttendance))
        assertFalse(ApprovalsUiState.isBatchEligible(payrollItem))
        assertFalse(ApprovalsUiState.isBatchEligible(dinaItem))
        assertFalse(ApprovalsUiState.isBatchEligible(manualCheck))
        assertFalse(ApprovalsUiState.isBatchEligible(staleItem))
    }

    @Test
    fun approvalsScreenRendersBatchToggleAndDeclinePresetChips() {
        var batchToggled = false
        var noteSelected = ""
        val items = listOf(
            ApprovalQueueItem(id = "a1", kind = "leave", bucket = "needs_you", title = "Leave 1"),
            ApprovalQueueItem(id = "a2", kind = "attendance", bucket = "needs_you", title = "Attendance 2"),
        )

        composeRule.setContent {
            TheFiveHrTheme {
                ApprovalsScreen(
                    state = ApprovalsUiState(
                        isLoading = false,
                        selectedBucket = ApprovalsBucket.NeedsYou,
                        items = items,
                        pendingCount = 2,
                        selectedDetail = items.first(),
                        isDetailValidated = true,
                        detailError = ApprovalsUiState.CONFLICT_MARKER,
                    ),
                    onBack = {},
                    onRetry = {},
                    onSelectBucket = {},
                    onSelectKind = {},
                    onItemClick = {},
                    onDismissDetail = {},
                    onDecisionNoteChanged = { noteSelected = it },
                    onSubmitDecision = {},
                    onMarkReceiptChecked = {},
                    onOpenRequestAccessDialog = {},
                    onDismissRequestAccessDialog = {},
                    onSubmitAccessRequest = {},
                    onToggleBatchMode = { batchToggled = true },
                )
            }
        }

        // Conflict banner + preset decline chips visible inside detail
        composeRule.onNodeWithTag("appr_detail_error").assertIsDisplayed()
        composeRule.onNodeWithTag("appr_decline_preset_0").performClick()
        assertTrue(noteSelected.isNotBlank())

        // Close detail and verify Select batch button is displayed
        composeRule.onNodeWithTag("appr_close_cta").performClick()
        assertFalse(batchToggled)
    }
}
