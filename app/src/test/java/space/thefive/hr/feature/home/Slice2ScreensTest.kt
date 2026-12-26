package space.thefive.hr.feature.home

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
import space.thefive.hr.core.network.ActivityItem
import space.thefive.hr.core.network.EmergencyContact
import space.thefive.hr.core.network.HomeDashboardData
import space.thefive.hr.core.network.HomeViewer
import space.thefive.hr.core.network.ProfileData
import space.thefive.hr.core.network.SessionEntry
import space.thefive.hr.core.network.TodayAttendance
import space.thefive.hr.core.network.WeekSummary
import space.thefive.hr.feature.profile.ProfileScreen
import space.thefive.hr.feature.profile.ProfileUiState
import space.thefive.hr.feature.security.SessionsScreen
import space.thefive.hr.feature.security.SessionsUiState
import space.thefive.hr.ui.components.LocalFiveHrDirection
import space.thefive.hr.ui.components.LocalFiveHrResources
import space.thefive.hr.ui.theme.TheFiveHrTheme
import java.util.Locale

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class Slice2ScreensTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun renderLocalized(
        arabic: Boolean,
        content: @androidx.compose.runtime.Composable () -> Unit,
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
    fun homeScreenRendersBottomBarAndOpensMoreSheetInEnglish() {
        var openedProfile = false
        val state = HomeUiState.Loaded(
            HomeDashboardData(
                todayAttendance = TodayAttendance(status = "Checked in", checkInTime = "09:00"),
                weekSummary = WeekSummary(daysPresent = 3, daysExpected = 5, totalMinutes = 1440),
                pendingApprovalsCount = 2,
                unreadNotificationsCount = 3,
                recentActivity = listOf(ActivityItem(id = "a1", title = "Leave approved", status = "approved")),
                viewer = HomeViewer(displayName = "Nadia"),
            ),
        )
        renderLocalized(arabic = false) {
            HomeScreen(
                state = state,
                onRetry = {},
                onOpenProfile = { openedProfile = true },
                onOpenSessions = {},
                onOpenAttendance = {},
                onOpenRequests = {},
                onOpenLegacy = {},
                onToggleLanguage = {},
            )
        }

        composeRule.onNodeWithTag("home_title").assertIsDisplayed()
        composeRule.onNodeWithTag("home_bottom_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("tab_more").performClick()
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("more_open_profile").assertIsDisplayed().performClick()
        assertTrue(openedProfile)
    }

    @Test
    fun homeScreenRendersInArabicRtl() {
        renderLocalized(arabic = true) {
            HomeScreen(
                state = HomeUiState.Empty(displayName = "عمر"),
                onRetry = {},
                onOpenProfile = {},
                onOpenSessions = {},
                onOpenAttendance = {},
                onOpenRequests = {},
                onOpenLegacy = {},
                onToggleLanguage = {},
            )
        }

        composeRule.onNodeWithTag("home_title").assertIsDisplayed()
        composeRule.onNodeWithTag("home_empty").assertIsDisplayed()
        composeRule.onNodeWithTag("home_bottom_bar").assertIsDisplayed()
    }

    @Test
    fun profileScreenRendersAndSavesInArabicRtl() {
        var saved = false
        val state = ProfileUiState(
            isLoading = false,
            profile = ProfileData(
                id = "p-1",
                displayName = "ليلى حسن",
                email = "laila@example.com",
                role = "employee",
                department = "Engineering",
                phone = "+201000000001",
                emergencyContact = EmergencyContact(name = "منى", phone = "+201000000002"),
            ),
            phoneInput = "+201000000001",
            emergencyNameInput = "منى",
            emergencyPhoneInput = "+201000000002",
            isArabic = true,
        )
        renderLocalized(arabic = true) {
            ProfileScreen(
                state = state,
                onBack = {},
                onRetry = {},
                onPhoneChanged = {},
                onEmergencyNameChanged = {},
                onEmergencyPhoneChanged = {},
                onSave = { saved = true },
                onToggleLanguage = {},
            )
        }

        composeRule.onNodeWithTag("profile_title").assertIsDisplayed()
        composeRule.onNodeWithTag("profile_name").assertIsDisplayed()
        composeRule.onNodeWithTag("profile_save_button").performScrollTo().performClick()
        assertTrue(saved)
    }

    @Test
    fun sessionsScreenBadgesCurrentDeviceAndRevokesOtherDevice() {
        var revokedId: String? = null
        val state = SessionsUiState(
            isLoading = false,
            sessions = listOf(
                SessionEntry(id = "curr-1", current = true, userAgent = "Pixel 8"),
                SessionEntry(id = "other-2", current = false, userAgent = "Chrome Desktop"),
            ),
        )
        renderLocalized(arabic = false) {
            SessionsScreen(
                state = state,
                onBack = {},
                onRetry = {},
                onRevokeSession = { revokedId = it },
                onRequestSignOutAll = {},
                onDismissSignOutAll = {},
                onConfirmSignOutAll = {},
            )
        }

        composeRule.onNodeWithTag("sessions_title").assertIsDisplayed()
        composeRule.onNodeWithTag("session_current_badge_curr-1").assertIsDisplayed()
        composeRule.onNodeWithTag("session_revoke_curr-1").assertDoesNotExist()
        composeRule.onNodeWithTag("session_revoke_other-2").performScrollTo().performClick()
        assertTrue(revokedId == "other-2")
    }

    @Test
    fun homeMoreSheetShowsSignOutAndAccountDeletionInEnglishAndArabic() {
        var signedOut = false
        var openedAccountDeletion = false
        renderLocalized(arabic = false) {
            HomeScreen(
                state = HomeUiState.Empty(displayName = "Nadia"),
                onRetry = {},
                onOpenProfile = {},
                onOpenSessions = {},
                onOpenAttendance = {},
                onOpenRequests = {},
                onOpenLegacy = {},
                onToggleLanguage = {},
                onOpenAccountDeletion = { openedAccountDeletion = true },
                onSignOut = { signedOut = true },
                onOpenDiagnostics = null,
            )
        }

        composeRule.onNodeWithTag("tab_more").performClick()
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("more_open_diagnostics").assertDoesNotExist()
        composeRule.onNodeWithTag("more_open_account_deletion").performScrollTo().assertIsDisplayed().performClick()
        assertTrue(openedAccountDeletion)

        composeRule.onNodeWithTag("tab_more").performClick()
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("more_sign_out").performScrollTo().assertIsDisplayed().performClick()
        assertTrue(signedOut)
    }

    @Test
    fun homeMoreSheetShowsSignOutAccountDeletionAndDiagnosticsInArabicRtl() {
        var openedDiagnostics = false
        renderLocalized(arabic = true) {
            HomeScreen(
                state = HomeUiState.Empty(displayName = "عمر"),
                onRetry = {},
                onOpenProfile = {},
                onOpenSessions = {},
                onOpenAttendance = {},
                onOpenRequests = {},
                onOpenLegacy = {},
                onToggleLanguage = {},
                onOpenAccountDeletion = {},
                onSignOut = {},
                onOpenDiagnostics = { openedDiagnostics = true },
            )
        }

        composeRule.onNodeWithTag("tab_more").performClick()
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("more_open_dina").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("more_open_account_deletion").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("more_sign_out").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("more_open_diagnostics").performScrollTo().assertIsDisplayed().performClick()
        assertTrue(openedDiagnostics)
    }

    @Test
    fun homeMoreSheetOpensDinaInEnglish() {
        var openedDina = false
        renderLocalized(arabic = false) {
            HomeScreen(
                state = HomeUiState.Empty(displayName = "Nadia"),
                onRetry = {},
                onOpenProfile = {},
                onOpenSessions = {},
                onOpenAttendance = {},
                onOpenRequests = {},
                onOpenLegacy = {},
                onToggleLanguage = {},
                onOpenDina = { openedDina = true },
            )
        }

        composeRule.onNodeWithTag("tab_more").performClick()
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("more_open_dina").performScrollTo().assertIsDisplayed().performClick()
        assertTrue(openedDina)
    }

    @Test
    fun homeMoreSheetOpensPayrollHubInEnglish() {
        var openedPayrollHub = false
        renderLocalized(arabic = false) {
            HomeScreen(
                state = HomeUiState.Empty(displayName = "Nadia"),
                onRetry = {},
                onOpenProfile = {},
                onOpenSessions = {},
                onOpenAttendance = {},
                onOpenRequests = {},
                onOpenLegacy = {},
                onToggleLanguage = {},
                onOpenPayrollHub = { openedPayrollHub = true },
            )
        }

        composeRule.onNodeWithTag("tab_more").performClick()
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("more_open_payroll_hub").performScrollTo().assertIsDisplayed().performClick()
        assertTrue(openedPayrollHub)
    }

    @Test
    fun homeMoreSheetOpensPayrollHubInArabicRtl() {
        var openedPayrollHubAr = false
        renderLocalized(arabic = true) {
            HomeScreen(
                state = HomeUiState.Empty(displayName = "عمر"),
                onRetry = {},
                onOpenProfile = {},
                onOpenSessions = {},
                onOpenAttendance = {},
                onOpenRequests = {},
                onOpenLegacy = {},
                onToggleLanguage = {},
                onOpenPayrollHub = { openedPayrollHubAr = true },
            )
        }

        composeRule.onNodeWithTag("tab_more").performClick()
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("more_open_payroll_hub").performScrollTo().assertIsDisplayed().performClick()
        assertTrue(openedPayrollHubAr)
    }

    @Test
    fun homeMoreSheetOpensHiringInEnglish() {
        var openedHiring = false
        renderLocalized(arabic = false) {
            HomeScreen(
                state = HomeUiState.Empty(displayName = "Nadia"),
                onRetry = {},
                onOpenProfile = {},
                onOpenSessions = {},
                onOpenAttendance = {},
                onOpenRequests = {},
                onOpenLegacy = {},
                onToggleLanguage = {},
                onOpenHiring = { openedHiring = true },
            )
        }

        composeRule.onNodeWithTag("tab_more").performClick()
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("more_open_hiring").performScrollTo().assertIsDisplayed().performClick()
        assertTrue(openedHiring)
    }

    @Test
    fun homeMoreSheetOpensHiringInArabicRtl() {
        var openedHiringAr = false
        renderLocalized(arabic = true) {
            HomeScreen(
                state = HomeUiState.Empty(displayName = "عمر"),
                onRetry = {},
                onOpenProfile = {},
                onOpenSessions = {},
                onOpenAttendance = {},
                onOpenRequests = {},
                onOpenLegacy = {},
                onToggleLanguage = {},
                onOpenHiring = { openedHiringAr = true },
            )
        }

        composeRule.onNodeWithTag("tab_more").performClick()
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("more_open_hiring").performScrollTo().assertIsDisplayed().performClick()
        assertTrue(openedHiringAr)
    }

    @Test
    fun homeMoreSheetOpensCompanyAndBillingInEnglish() {
        var openedCompany = false
        var openedBilling = false
        renderLocalized(arabic = false) {
            HomeScreen(
                state = HomeUiState.Empty(displayName = "Nadia"),
                onRetry = {},
                onOpenProfile = {},
                onOpenSessions = {},
                onOpenAttendance = {},
                onOpenRequests = {},
                onOpenLegacy = {},
                onToggleLanguage = {},
                onOpenCompany = { openedCompany = true },
                onOpenBilling = { openedBilling = true },
            )
        }

        composeRule.onNodeWithTag("tab_more").performClick()
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("more_open_company").performScrollTo().assertIsDisplayed().performClick()
        assertTrue(openedCompany)

        composeRule.onNodeWithTag("tab_more").performClick()
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("more_open_billing").performScrollTo().assertIsDisplayed().performClick()
        assertTrue(openedBilling)
    }

    @Test
    fun homeMoreSheetOpensCompanyAndBillingInArabicRtl() {
        var openedCompanyAr = false
        var openedBillingAr = false
        renderLocalized(arabic = true) {
            HomeScreen(
                state = HomeUiState.Empty(displayName = "عمر"),
                onRetry = {},
                onOpenProfile = {},
                onOpenSessions = {},
                onOpenAttendance = {},
                onOpenRequests = {},
                onOpenLegacy = {},
                onToggleLanguage = {},
                onOpenCompany = { openedCompanyAr = true },
                onOpenBilling = { openedBillingAr = true },
            )
        }

        composeRule.onNodeWithTag("tab_more").performClick()
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("more_open_company").performScrollTo().assertIsDisplayed().performClick()
        assertTrue(openedCompanyAr)

        composeRule.onNodeWithTag("tab_more").performClick()
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("more_open_billing").performScrollTo().assertIsDisplayed().performClick()
        assertTrue(openedBillingAr)
    }
}
