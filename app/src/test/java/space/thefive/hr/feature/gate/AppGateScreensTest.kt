package space.thefive.hr.feature.gate

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import space.thefive.hr.ui.theme.TheFiveHrTheme

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class AppGateScreensTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun maintenanceScreenRendersArabicCopyAndTriggersRetry() {
        var retries = 0
        var toggled = 0
        composeRule.setContent {
            TheFiveHrTheme(isRtlOverride = true) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    MaintenanceGateScreen(
                        title = "صيانة النظام",
                        body = "نعود خلال دقائق",
                        onRetry = { retries++ },
                        onToggleLanguage = { toggled++ },
                    )
                }
            }
        }

        composeRule.onNodeWithTag("gate_maintenance_title")
            .assertIsDisplayed()
            .assertTextEquals("صيانة النظام")
        composeRule.onNodeWithTag("gate_maintenance_body")
            .assertIsDisplayed()
            .assertTextEquals("نعود خلال دقائق")
        composeRule.onNodeWithTag("gate_language_toggle").performClick()
        composeRule.onNodeWithTag("gate_retry_button").performScrollTo().performClick()

        assertEquals(1, toggled)
        assertEquals(1, retries)
    }

    @Test
    fun forceUpdateScreenInvokesUpdateCallback() {
        var updates = 0
        composeRule.setContent {
            TheFiveHrTheme(isRtlOverride = false) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    ForceUpdateGateScreen(
                        latestName = "2.0.0",
                        isStagingBuild = true,
                        onOpenUpdate = { updates++ },
                        onToggleLanguage = {},
                    )
                }
            }
        }

        composeRule.onNodeWithTag("gate_force_update_title").assertIsDisplayed()
        composeRule.onNodeWithTag("gate_update_button").performScrollTo().performClick()

        assertEquals(1, updates)
    }

    @Test
    fun recommendedUpdateBannerTriggersUpdateAndDismiss() {
        var updates = 0
        var dismissals = 0
        composeRule.setContent {
            TheFiveHrTheme(isRtlOverride = false) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    RecommendedUpdateBanner(
                        latestName = "1.4.0",
                        isStagingBuild = false,
                        onOpenUpdate = { updates++ },
                        onDismiss = { dismissals++ },
                    )
                }
            }
        }

        composeRule.onNodeWithTag("gate_recommended_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("gate_recommended_update").performClick()
        composeRule.onNodeWithTag("gate_recommended_dismiss").performClick()

        assertEquals(1, updates)
        assertEquals(1, dismissals)
    }
}
