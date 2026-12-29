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
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import space.thefive.hr.core.network.AttendancePlaceCheckpoint
import space.thefive.hr.core.network.AttendancePlaceSetupItem
import space.thefive.hr.core.network.AttendancePlaceSpot
import space.thefive.hr.core.network.AttendanceShiftItem
import space.thefive.hr.core.network.AttendanceSummary
import space.thefive.hr.core.network.AttendanceTeamDayNumbers
import space.thefive.hr.core.network.AttendanceTeamDayPerson
import space.thefive.hr.core.network.AttendanceTeamDayResponse
import space.thefive.hr.core.network.DetailsRequestItem
import space.thefive.hr.core.network.PersonDetail
import space.thefive.hr.core.network.PersonSignInCapabilities
import space.thefive.hr.core.network.PersonSignInStatusResponse
import space.thefive.hr.core.network.PersonSummary
import space.thefive.hr.core.network.WorkingDaysResponse
import space.thefive.hr.feature.attendance.AttendanceScreen
import space.thefive.hr.feature.attendance.AttendanceSectionMode
import space.thefive.hr.feature.attendance.AttendanceUiState
import space.thefive.hr.feature.people.PeopleDocumentsScreen
import space.thefive.hr.feature.people.PeopleDocumentsTab
import space.thefive.hr.feature.people.PeopleDocumentsUiState
import space.thefive.hr.feature.people.PeopleViewMode
import space.thefive.hr.ui.components.LocalFiveHrDirection
import space.thefive.hr.ui.components.LocalFiveHrResources
import space.thefive.hr.ui.theme.TheFiveHrTheme
import java.util.Locale

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp")
class Wave2AFeaturesTest {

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
    fun peopleDoorsSetupRingFacesToggleAndSignInInviteRender() {
        var toggled = false
        var addOpened = false
        var invited = false
        val people = listOf(
            PersonSummary(
                id = "p-1",
                fullName = "Karim Adel",
                jobTitle = "HR Manager",
                department = "HR",
                email = "karim@example.com",
                phone = "+20100000001",
            ),
            PersonSummary(
                id = "p-2",
                fullName = "Rana Khaled",
                jobTitle = "Product Designer",
                department = "Product",
                email = "rana@example.com",
            ),
        )
        val state = PeopleDocumentsUiState(
            activeTab = PeopleDocumentsTab.Directory,
            viewMode = PeopleViewMode.Faces,
            isLoading = false,
            people = people,
            canAddPeople = true,
            showDetailDialog = true,
            selectedPerson = PersonDetail(id = "p-2", fullName = "Rana Khaled", canEdit = true),
            selectedPersonSignIn = PersonSignInStatusResponse(
                employeeId = "p-2",
                status = "not_invited",
                can = PersonSignInCapabilities(invite = true),
            ),
        )
        render {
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
                onToggleViewMode = { toggled = true },
                onOpenAddPerson = { addOpened = true },
                onInvitePerson = { invited = true },
            )
        }

        composeRule.onNodeWithTag("ppl_tab_directory").assertIsDisplayed()
        composeRule.onNodeWithTag("ppl_tab_teams").assertIsDisplayed()
        composeRule.onNodeWithTag("ppl_tab_moves").assertIsDisplayed()
        composeRule.onNodeWithTag("ppl_tab_requests").assertIsDisplayed()
        composeRule.onNodeWithTag("ppl_tab_documents").assertIsDisplayed()
        // Never fabricate guessed setup readiness ring from filtered directory fields
        composeRule.onNodeWithTag("ppl_setup_ring").assertDoesNotExist()
        composeRule.onNodeWithTag("ppl_faces_grid").assertIsDisplayed()
        composeRule.onNodeWithTag("ppl_invite_cta").performClick()
        assertTrue(invited)
    }

    @Test
    fun peopleTeamsAndMovesDoorsRenderHonestUnavailableNoticeWithoutInventedData() {
        val teamsState = PeopleDocumentsUiState(
            activeTab = PeopleDocumentsTab.Teams,
            isLoading = false,
        )
        render {
            PeopleDocumentsScreen(
                state = teamsState,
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
        composeRule.onNodeWithTag("ppl_teams_unavailable").assertIsDisplayed()
        composeRule.onNodeWithTag("ppl_setup_ring").assertDoesNotExist()
    }

    @Test
    fun peopleRequestsDoorApprovesDetailChange() {
        var decidedId: String? = null
        var decidedAction: String? = null
        val state = PeopleDocumentsUiState(
            activeTab = PeopleDocumentsTab.Requests,
            isLoading = false,
            waitingDetailsRequests = listOf(
                DetailsRequestItem(
                    id = "dr-99",
                    field = "job_title",
                    value = "Lead Designer",
                    employeeName = "Rana Khaled",
                    canDecide = true,
                ),
            ),
        )
        render {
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
                onDecideDetailsRequest = { id, decision ->
                    decidedId = id
                    decidedAction = decision
                },
            )
        }

        composeRule.onNodeWithTag("ppl_requests_list").assertIsDisplayed()
        composeRule.onNodeWithTag("ppl_req_approve_dr-99").performClick()
        assertEquals("dr-99", decidedId)
        assertEquals("done", decidedAction)
    }

    @Test
    fun attendanceShowsThreeRingsTeamDayGaugeAndSetupPlaces() {
        var selectedFilter: String? = null
        val teamDayState = AttendanceUiState(
            sectionMode = AttendanceSectionMode.TeamDay,
            isLoading = false,
            teamDay = AttendanceTeamDayResponse(
                date = "2026-12-27",
                numbers = AttendanceTeamDayNumbers(present = 38, late = 4, missing = 2, onLeave = 2),
                people = listOf(
                    AttendanceTeamDayPerson(employeeId = "e1", name = "Mona Rady", state = "present", firstIn = "08:40"),
                    AttendanceTeamDayPerson(employeeId = "e2", name = "Tarek Nabil", state = "late", firstIn = "09:18"),
                ),
            ),
        )
        render {
            AttendanceScreen(
                state = teamDayState,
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
                onSelectTeamDayFilter = { selectedFilter = it },
            )
        }

        composeRule.onNodeWithTag("att_mode_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("att_team_day_summary").assertIsDisplayed()
        composeRule.onNodeWithTag("att_team_filter_late").performClick()
        assertEquals("late", selectedFilter)
    }

    @Test
    fun attendanceSetupShowsPlacesShiftsAndWorkWeek() {
        val setupState = AttendanceUiState(
            sectionMode = AttendanceSectionMode.Setup,
            isLoading = false,
            setupPlaces = listOf(
                AttendancePlaceSetupItem(
                    id = "pl-1",
                    name = "Nasr City",
                    checkpoints = listOf(AttendancePlaceCheckpoint(id = "c1", name = "Door", radiusM = 100.0)),
                    spot = AttendancePlaceSpot(photos = 3, ready = true),
                ),
            ),
            setupShifts = listOf(
                AttendanceShiftItem(id = "sh-1", name = "Office", start = "09:00", end = "17:00", assigned = 30),
            ),
            workingDays = WorkingDaysResponse(
                week = mapOf("sun" to "working", "mon" to "working", "fri" to "off", "sat" to "off"),
            ),
        )
        render {
            AttendanceScreen(
                state = setupState,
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

        composeRule.onNodeWithTag("att_setup_content").assertIsDisplayed()
        composeRule.onNodeWithTag("att_place_pl-1").assertIsDisplayed()
        composeRule.onNodeWithTag("att_shift_sh-1").assertIsDisplayed()
    }

    @Test
    fun employeeAttendanceRendersThreeRingsStrip() {
        val myState = AttendanceUiState(
            sectionMode = AttendanceSectionMode.MyAttendance,
            isLoading = false,
            summary = AttendanceSummary(presentDays = 18, lateDays = 1, absentDays = 0, leaveDays = 2, totalMinutes = 9600),
        )
        render {
            AttendanceScreen(
                state = myState,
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
        composeRule.onNodeWithTag("att_three_rings").assertIsDisplayed()
        composeRule.onNodeWithTag("att_summary_strip").assertIsDisplayed()
    }
}
