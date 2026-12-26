package space.thefive.hr.feature.company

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
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import space.thefive.hr.core.network.CompanyCalendarEvent
import space.thefive.hr.core.network.CompanyOperationsItem
import space.thefive.hr.core.network.CompanySearchResult
import space.thefive.hr.core.network.CompanySettingsOverview
import space.thefive.hr.core.network.CompanyTaskItem
import space.thefive.hr.ui.components.LocalFiveHrDirection
import space.thefive.hr.ui.components.LocalFiveHrResources
import space.thefive.hr.ui.theme.TheFiveHrTheme
import java.util.Locale

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class CompanyScreenTest {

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

    private fun renderScreen(
        state: CompanyUiState,
        arabic: Boolean = false,
        onSelectTab: (CompanySectionTab) -> Unit = {},
        onSubmitSearch: () -> Unit = {},
        onTogglePushApprovals: (Boolean) -> Unit = {},
        onSelectOperationsCategory: (String) -> Unit = {},
        onToggleTaskStatus: (CompanyTaskItem, String) -> Unit = { _, _ -> },
        onSubmitSupportTicket: (String) -> Unit = {},
        onOpenBilling: () -> Unit = {},
        onOpenSessions: () -> Unit = {},
        onToggleLanguage: () -> Unit = {},
    ) {
        renderLocalized(arabic = arabic) {
            CompanyScreen(
                state = state,
                onBack = {},
                onRetry = {},
                onSelectTab = onSelectTab,
                onSearchQueryChanged = {},
                onSubmitSearch = onSubmitSearch,
                onClearSearch = {},
                onTogglePushApprovals = onTogglePushApprovals,
                onTogglePushPayroll = {},
                onTogglePushAnnouncements = {},
                onSelectOperationsCategory = onSelectOperationsCategory,
                onToggleTaskStatus = onToggleTaskStatus,
                onSupportSubjectChanged = {},
                onSupportMessageChanged = {},
                onSubmitSupportTicket = onSubmitSupportTicket,
                onOpenBilling = onOpenBilling,
                onOpenSessions = onOpenSessions,
                onToggleLanguage = onToggleLanguage,
                onOpenRequestAccessDialog = {},
                onDismissRequestAccessDialog = {},
                onSubmitAccessRequest = {},
            )
        }
    }

    private val sampleSettings = CompanySettingsOverview(
        companyName = "The Five HR Co",
        country = "Egypt",
        timezone = "Africa/Cairo",
        workweekDays = listOf("Sun", "Mon", "Tue", "Wed", "Thu"),
        pushApprovalsEnabled = true,
        pushPayrollEnabled = true,
        pushAnnouncementsEnabled = false,
        version = 1,
        grantorCount = 2,
    )

    private val sampleTasks = listOf(
        CompanyTaskItem(
            id = "t-1",
            title = "Publish holiday calendar",
            assigneeName = "Nadia",
            dueDate = "2026-12-31",
            status = "open",
            priority = "high",
        ),
    )

    private val sampleEvents = listOf(
        CompanyCalendarEvent(
            id = "ev-1",
            title = "New Year Day",
            date = "2027-01-01",
            kind = "holiday",
        ),
    )

    private val sampleOperations = listOf(
        CompanyOperationsItem(
            id = "op-1",
            category = "finance",
            title = "Q4 Payroll Allocation",
            subtitle = "Treasury",
            status = "active",
            amountMinor = 250000L,
            currency = "SAR",
            timestamp = "2026-12-20",
        ),
    )

    @Test
    fun settingsTabRendersNotificationTogglesAndBillingSessionsLanguageNavigationInEnglish() {
        var openedBilling = false
        var openedSessions = false
        var toggledLanguage = false
        var toggledApprovals: Boolean? = null

        renderScreen(
            state = CompanyUiState(
                isLoading = false,
                activeTab = CompanySectionTab.Settings,
                settings = sampleSettings,
            ),
            arabic = false,
            onTogglePushApprovals = { toggledApprovals = it },
            onOpenBilling = { openedBilling = true },
            onOpenSessions = { openedSessions = true },
            onToggleLanguage = { toggledLanguage = true },
        )

        composeRule.onNodeWithTag("cmp_title").assertIsDisplayed()
        composeRule.onNodeWithText("The Five HR Co").assertIsDisplayed()
        composeRule.onNodeWithTag("cmp_toggle_approvals").performScrollTo().performClick()
        assertEquals(false, toggledApprovals)

        composeRule.onNodeWithTag("cmp_nav_billing").performScrollTo().performClick()
        assertTrue(openedBilling)

        composeRule.onNodeWithTag("cmp_nav_sessions").performScrollTo().performClick()
        assertTrue(openedSessions)

        composeRule.onNodeWithTag("cmp_nav_language").performScrollTo().performClick()
        assertTrue(toggledLanguage)
    }

    @Test
    fun tasksAndSearchRenderInEnglish() {
        var toggledTaskId: String? = null
        var taskToast: String? = null

        renderScreen(
            state = CompanyUiState(
                isLoading = false,
                activeTab = CompanySectionTab.Tasks,
                settings = sampleSettings,
                tasks = sampleTasks,
                events = sampleEvents,
                searchQuery = "holiday",
                hasSearched = true,
                searchResults = listOf(
                    CompanySearchResult(id = "sr-1", kind = "task", title = "Publish holiday calendar"),
                ),
            ),
            arabic = false,
            onToggleTaskStatus = { task, msg ->
                toggledTaskId = task.id
                taskToast = msg
            },
        )

        composeRule.onNodeWithTag("cmp_search_results").assertIsDisplayed()
        composeRule.onNodeWithTag("cmp_search_result_sr-1").assertIsDisplayed()
        composeRule.onNodeWithTag("cmp_tasks_list").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("cmp_task_toggle_t-1").performScrollTo().performClick()
        assertEquals("t-1", toggledTaskId)
        assertEquals("Task updated", taskToast)
        composeRule.onNodeWithTag("cmp_events_list").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun operationsTabRendersArabicRtlWithLatinCurrencyDigits() {
        renderScreen(
            state = CompanyUiState(
                isLoading = false,
                activeTab = CompanySectionTab.Operations,
                settings = sampleSettings,
                operations = sampleOperations,
            ),
            arabic = true,
        )

        composeRule.onNodeWithText("الشركة والإعدادات").assertIsDisplayed()
        composeRule.onNodeWithText("العمليات").assertIsDisplayed()
        composeRule.onNodeWithText("SAR 2,500.00").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun supportTabValidationAndConfirmationRenderInArabicRtl() {
        var submittedMsg: String? = null
        renderScreen(
            state = CompanyUiState(
                isLoading = false,
                activeTab = CompanySectionTab.Support,
                settings = sampleSettings,
                supportValidationError = CompanyUiState.VALIDATION_SUBJECT_REQUIRED,
                supportSubmitted = true,
            ),
            arabic = true,
            onSubmitSupportTicket = { submittedMsg = it },
        )

        composeRule.onNodeWithTag("cmp_support_submitted_banner").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("cmp_support_validation_error").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("cmp_support_submit").performScrollTo().performClick()
        assertEquals("تم إرسال طلب الدعم (لا يمكن التراجع)", submittedMsg)
    }

    @Test
    fun rendersDeniedStateWithRequestAccessDialog() {
        renderScreen(
            state = CompanyUiState(
                isLoading = false,
                isDenied = true,
                showRequestAccessDialog = true,
                grantorCount = 2,
            ),
            arabic = false,
        )

        composeRule.onNodeWithTag("cmp_denied_card").assertIsDisplayed()
        composeRule.onNodeWithTag("request_access_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("request_access_submit").assertIsDisplayed()
    }
}
