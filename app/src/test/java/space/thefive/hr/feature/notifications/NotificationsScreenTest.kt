package space.thefive.hr.feature.notifications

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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import space.thefive.hr.core.network.NotificationItem
import space.thefive.hr.ui.components.LocalFiveHrDirection
import space.thefive.hr.ui.components.LocalFiveHrResources
import space.thefive.hr.ui.theme.TheFiveHrTheme
import java.util.Locale

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class NotificationsScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun rendersEnglishInboxFilterChipsAndMarkAllReadAction() {
        var selectedFilter: NotificationsFilter? = null
        var markedAll = false

        val state = NotificationsUiState(
            isLoading = false,
            filter = NotificationsFilter.ALL,
            unreadCount = 2,
            items = listOf(
                NotificationItem(
                    id = "n-1",
                    type = "leave",
                    title = "Leave approved",
                    body = "Your request was approved.",
                    createdAt = "09:15",
                ),
            ),
        )

        composeRule.setContent {
            TheFiveHrTheme(isRtlOverride = false) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    NotificationsScreen(
                        state = state,
                        onBack = {},
                        onRetry = {},
                        onSelectFilter = { selectedFilter = it },
                        onNotificationClick = {},
                        onMarkAllRead = { markedAll = true },
                    )
                }
            }
        }

        composeRule.onNodeWithTag("notif_title").assertIsDisplayed()
        composeRule.onNodeWithTag("notif_unread_badge").assertIsDisplayed()
        composeRule.onNodeWithTag("notif_row_n-1").assertIsDisplayed()

        composeRule.onNodeWithTag("notif_filter_unread").performScrollTo().performClick()
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()
        assertEquals(NotificationsFilter.UNREAD, selectedFilter)

        composeRule.onNodeWithTag("notif_mark_all_read").performScrollTo().performClick()
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()
        assertTrue(markedAll)
    }

    @Test
    fun rendersArabicRtlInboxCorrectly() {
        val state = NotificationsUiState(
            isLoading = false,
            filter = NotificationsFilter.UNREAD,
            unreadCount = 1,
            items = listOf(
                NotificationItem(
                    id = "n-ar-1",
                    type = "approval",
                    title = "طلب إجازة جديد",
                    body = "بانتظار مراجعتك",
                    createdAt = "10:30",
                ),
            ),
        )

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
                        NotificationsScreen(
                            state = state,
                            onBack = {},
                            onRetry = {},
                            onSelectFilter = {},
                            onNotificationClick = {},
                            onMarkAllRead = {},
                        )
                    }
                }
            }
        }

        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("notif_title").assertIsDisplayed()
        composeRule.onNodeWithTag("notif_filter_all").assertIsDisplayed()
        composeRule.onNodeWithTag("notif_filter_unread").assertIsDisplayed()
        composeRule.onNodeWithTag("notif_mark_all_read").assertIsDisplayed()
        composeRule.onNodeWithTag("notif_row_n-ar-1").assertIsDisplayed()
    }
}
