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
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import space.thefive.hr.core.network.HomeDashboardData
import space.thefive.hr.core.network.HomeViewer
import space.thefive.hr.core.network.TodayAttendance
import space.thefive.hr.feature.home.HomeScreen
import space.thefive.hr.feature.home.HomeUiState
import space.thefive.hr.ui.components.LocalFiveHrDirection
import space.thefive.hr.ui.components.LocalFiveHrResources
import space.thefive.hr.ui.theme.TheFiveHrTheme
import java.util.Locale

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp")
class Wave0ChromeScreenTest {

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
    fun hrRoleShowsSwitcherSwitchesToMySpaceEmployeeTabsAndHidesActiveHomeBadge() {
        var selectedSpace: FiveAppProduct? = null
        val state = HomeUiState.Loaded(
            HomeDashboardData(
                viewer = HomeViewer(displayName = "Mona Rady", role = "HR Manager", companyName = "Nile Foods"),
                todayAttendance = TodayAttendance(status = "Checked in", checkInTime = "08:31"),
                pendingApprovalsCount = 6,
                unreadNotificationsCount = 3,
            ),
        )
        render {
            HomeScreen(
                state = state,
                onRetry = {},
                onOpenProfile = {},
                onOpenSessions = {},
                onOpenAttendance = {},
                onOpenRequests = {},
                onToggleLanguage = {},
                onSelectSpace = { selectedSpace = it },
            )
        }

        // Top bar has switcher, Dina star, unread bell badge, profile avatar
        composeRule.onNodeWithTag("home_space_switcher").assertIsDisplayed()
        composeRule.onNodeWithTag("home_dina_button").assertIsDisplayed()
        composeRule.onNodeWithTag("home_unread_badge").assertIsDisplayed()
        composeRule.onNodeWithTag("home_profile_button").assertIsDisplayed()

        // Active Home tab suppresses its own badge; inactive More tab displays badge
        composeRule.onNodeWithTag("tab_home_badge").assertDoesNotExist()
        composeRule.onNodeWithTag("tab_more_badge").assertIsDisplayed()

        // Checked-in attendance card shows Check out CTA (bug fix)
        composeRule.onNodeWithText("Check out").assertIsDisplayed()

        // Switch from HR to My space -> tabs switch to Employee 5-tab bar
        composeRule.onNodeWithTag("home_space_switcher").performClick()
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("app_switcher_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("switch_card_me").performClick()
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()

        assertEquals(FiveAppProduct.MY_SPACE, selectedSpace)
        composeRule.onNodeWithTag("tab_attendance").assertIsDisplayed()
        composeRule.onNodeWithTag("tab_leave").assertIsDisplayed()
        composeRule.onNodeWithTag("tab_pay").assertIsDisplayed()
        composeRule.onNodeWithTag("tab_me").assertIsDisplayed()
    }

    @Test
    fun employeeRoleHidesAppSwitcherAndLongPressMeOpensGlobalSearch() {
        var openedWorkspaceSearch = false
        val state = HomeUiState.Loaded(
            HomeDashboardData(
                viewer = HomeViewer(displayName = "Karim Adel", role = "Employee", companyName = "Nile Foods"),
                todayAttendance = TodayAttendance(status = "Not checked in"),
            ),
        )
        render {
            HomeScreen(
                state = state,
                onRetry = {},
                onOpenProfile = {},
                onOpenSessions = {},
                onOpenAttendance = {},
                onOpenRequests = {},
                onToggleLanguage = {},
                onOpenCompany = { openedWorkspaceSearch = true },
            )
        }

        composeRule.onNodeWithTag("home_space_switcher").assertDoesNotExist()
        composeRule.onNodeWithTag("tab_me").assertIsDisplayed().performTouchInput { longClick() }
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("global_search_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("global_search_open_workspace").performClick()
        assertTrue(openedWorkspaceSearch)
    }

    @Test
    fun arabicRtlTopBarSwitcherAndIconsOnlyBottomBarRenderCleanly() {
        val state = HomeUiState.Loaded(
            HomeDashboardData(
                viewer = HomeViewer(displayName = "منى راضي", role = "HR Manager", companyName = "نيل فودز"),
                unreadNotificationsCount = 4,
            ),
        )
        render(arabic = true) {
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

        composeRule.onNodeWithTag("home_space_switcher").assertIsDisplayed()
        composeRule.onNodeWithTag("home_dina_button").assertIsDisplayed()
        composeRule.onNodeWithTag("home_unread_badge").assertIsDisplayed()
        composeRule.onNodeWithTag("tab_home").assertIsDisplayed()
        composeRule.onNodeWithTag("tab_people").assertIsDisplayed()
        composeRule.onNodeWithTag("tab_hiring").assertIsDisplayed()
        composeRule.onNodeWithTag("tab_payroll").assertIsDisplayed()
        composeRule.onNodeWithTag("tab_more").assertIsDisplayed()
    }
}
