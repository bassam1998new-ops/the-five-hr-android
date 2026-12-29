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
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import space.thefive.hr.core.network.DetailsRequestItem
import space.thefive.hr.core.network.HomeDashboardData
import space.thefive.hr.core.network.HomeViewer
import space.thefive.hr.core.network.NotificationItem
import space.thefive.hr.core.network.ProfileData
import space.thefive.hr.core.network.TodayAttendance
import space.thefive.hr.feature.home.HomeScreen
import space.thefive.hr.feature.home.HomeUiState
import space.thefive.hr.feature.notifications.NotificationsScreen
import space.thefive.hr.feature.notifications.NotificationsUiState
import space.thefive.hr.feature.profile.ProfileScreen
import space.thefive.hr.feature.profile.ProfileUiState
import space.thefive.hr.feature.security.AppLockScreen
import space.thefive.hr.ui.components.LocalFiveHrDirection
import space.thefive.hr.ui.components.LocalFiveHrResources
import space.thefive.hr.ui.theme.TheFiveHrTheme
import java.util.Locale

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp")
class Wave1FeaturesTest {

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
    fun appLockPinSubmitsFourDigitsAndSupportsDelete() {
        var submittedPin: String? = null
        render {
            AppLockScreen(
                isSetupMode = true,
                onSubmitPin = { submittedPin = it },
                onCancelSetup = {},
            )
        }

        composeRule.onNodeWithTag("app_lock_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("app_lock_key_1").performClick()
        composeRule.onNodeWithTag("app_lock_key_9").performClick()
        composeRule.onNodeWithTag("app_lock_key_del").performClick()
        composeRule.onNodeWithTag("app_lock_key_2").performClick()
        composeRule.onNodeWithTag("app_lock_key_3").performClick()
        composeRule.onNodeWithTag("app_lock_key_4").performClick()
        // Setup mode requires 2-step confirmation (Prototype v13 mylock)
        composeRule.onNodeWithTag("app_lock_key_1").performClick()
        composeRule.onNodeWithTag("app_lock_key_2").performClick()
        composeRule.onNodeWithTag("app_lock_key_3").performClick()
        composeRule.onNodeWithTag("app_lock_key_4").performClick()

        assertEquals("1234", submittedPin)
    }

    @Test
    fun financeAndRecruiterRolesRenderRoleSpecificHomeHeroCards() {
        val financeState = HomeUiState.Loaded(
            HomeDashboardData(
                viewer = HomeViewer(displayName = "Heba Fathy", role = "finance", companyName = "Nile Foods"),
                pendingApprovalsCount = 3,
            ),
        )
        render {
            HomeScreen(
                state = financeState,
                onRetry = {},
                onOpenProfile = {},
                onOpenSessions = {},
                onOpenAttendance = {},
                onOpenRequests = {},
                onToggleLanguage = {},
            )
        }
        composeRule.onNodeWithTag("home_role_hero").assertIsDisplayed()
        composeRule.onNodeWithText("Open payroll").assertIsDisplayed()
        composeRule.onNodeWithTag("home_quick_actions").assertIsDisplayed()
    }

    @Test
    fun recruiterRoleShowsHiringHeroCard() {
        val recruiterState = HomeUiState.Loaded(
            HomeDashboardData(
                viewer = HomeViewer(displayName = "Nour Tarek", role = "recruiter", companyName = "Nile Foods"),
                pendingApprovalsCount = 2,
            ),
        )
        render {
            HomeScreen(
                state = recruiterState,
                onRetry = {},
                onOpenProfile = {},
                onOpenSessions = {},
                onOpenAttendance = {},
                onOpenRequests = {},
                onToggleLanguage = {},
            )
        }
        composeRule.onNodeWithTag("home_role_hero").assertIsDisplayed()
        composeRule.onNodeWithText("Open hiring").assertIsDisplayed()
    }

    @Test
    fun employeeRoleShowsDarkBlueCheckInHeroCard() {
        val empState = HomeUiState.Loaded(
            HomeDashboardData(
                viewer = HomeViewer(displayName = "Youssef Ali", role = "employee", companyName = "Nile Foods"),
                todayAttendance = TodayAttendance(status = "Checked in", checkInTime = "09:05", workedMinutes = 245),
            ),
        )
        render {
            HomeScreen(
                state = empState,
                onRetry = {},
                onOpenProfile = {},
                onOpenSessions = {},
                onOpenAttendance = {},
                onOpenRequests = {},
                onToggleLanguage = {},
            )
        }
        composeRule.onNodeWithTag("home_role_hero").assertIsDisplayed()
        composeRule.onNodeWithTag("home_slide_checkin_bar").assertIsDisplayed()
        composeRule.onNodeWithText("Slide to check out").assertIsDisplayed()
        composeRule.onNodeWithText("4 h 5 min today").assertIsDisplayed()
    }

    @Test
    fun alertsGroupsPeopleChangeNotesThreePlusNMoreAndExpands() {
        val items = listOf(
            NotificationItem(id = "p1", type = "profile_updated", title = "Phone updated", readAt = null, createdAt = "2026-04-12T08:00:00Z"),
            NotificationItem(id = "p2", type = "people_details_change", title = "Address updated", readAt = "2026-04-11T09:00:00Z", createdAt = "2026-04-11T08:00:00Z"),
            NotificationItem(id = "p3", type = "document_added", title = "Contract added", readAt = "2026-04-10T09:00:00Z", createdAt = "2026-04-10T08:00:00Z"),
            NotificationItem(id = "p4", type = "people_details_change", title = "Emergency updated", readAt = "2026-04-09T09:00:00Z", createdAt = "2026-04-09T08:00:00Z"),
            NotificationItem(id = "p5", type = "profile_updated", title = "Preferred name updated", readAt = "2026-04-08T09:00:00Z", createdAt = "2026-04-08T08:00:00Z"),
            NotificationItem(id = "o1", type = "leave_approved", title = "Leave approved", readAt = null, createdAt = "2026-04-12T09:00:00Z"),
        )
        render {
            NotificationsScreen(
                state = NotificationsUiState(isLoading = false, items = items, unreadCount = 2),
                onBack = {},
                onRetry = {},
                onSelectFilter = {},
                onNotificationClick = {},
                onMarkAllRead = {},
            )
        }

        composeRule.onNodeWithTag("notif_people_group_heading").assertIsDisplayed()
        composeRule.onNodeWithTag("notif_row_p1").assertIsDisplayed()
        composeRule.onNodeWithTag("notif_row_p4").assertDoesNotExist()
        composeRule.onNodeWithTag("notif_people_more_cta").performClick()
        composeRule.onNodeWithTag("notif_row_p4").assertIsDisplayed()
        composeRule.onNodeWithTag("notif_row_p5").assertIsDisplayed()
    }

    @Test
    fun profileBlueIdCardAndAskHrToChangeSheetSubmitRequest() {
        var submittedField: String? = null
        var submittedValue: String? = null
        val profile = ProfileData(
            id = "emp-1",
            displayName = "Laila Hassan",
            email = "laila@example.com",
            role = "employee",
            jobTitle = "Product Designer",
            department = "Product",
            employeeCode = "NF-042",
            managerName = "Mona Rady",
            startDate = "2025-02-01",
            maskedAccount = "EG** 4812",
        )
        val state = ProfileUiState(
            isLoading = false,
            profile = profile,
            detailsRequests = listOf(
                DetailsRequestItem(
                    id = "dr-1",
                    field = "job_title",
                    value = "Senior Product Designer",
                    status = "pending",
                    createdAt = "2026-04-10T10:00:00Z",
                ),
            ),
        )
        render {
            ProfileScreen(
                state = state,
                onBack = {},
                onRetry = {},
                onPhoneChanged = {},
                onEmergencyNameChanged = {},
                onEmergencyPhoneChanged = {},
                onSave = {},
                onToggleLanguage = {},
                onOpenSessions = {},
                isAppLockEnabled = false,
                onOpenAppLockSetup = {},
                onSubmitDetailsRequest = { field, value, _ ->
                    submittedField = field
                    submittedValue = value
                },
                onCancelDetailsRequest = {},
            )
        }

        composeRule.onNodeWithTag("profile_id_card").assertIsDisplayed()
        composeRule.onNodeWithTag("profile_lock_tile").assertIsDisplayed()
        composeRule.onNodeWithTag("profile_ask_hr_button").performScrollTo().performClick()
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ask_hr_field_legal_name").performClick()
        composeRule.onNodeWithTag("ask_hr_new_value").performTextInput("Laila M. Hassan")
        composeRule.onNodeWithTag("ask_hr_submit").performClick()

        assertEquals("legal_name", submittedField)
        assertEquals("Laila M. Hassan", submittedValue)
    }
}
