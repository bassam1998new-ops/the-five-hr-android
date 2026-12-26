package space.thefive.hr

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Rule
import org.junit.Test
import space.thefive.hr.ui.awaitContentReady
import space.thefive.hr.ui.captureEmulatorScreenshot
import space.thefive.hr.ui.testText

class FoundationTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun rendersSignInAndSignUpEntryInTargetLocale() {
        compose.awaitContentReady()
        compose.waitUntil(20_000) {
            runCatching {
                compose.onAllNodesWithTag("sign_in_title").fetchSemanticsNodes().isNotEmpty()
            }.getOrDefault(false)
        }
        val expectedSignInTitle = testText(R.string.auth_sign_in_title)
        if (compose.onAllNodesWithText(expectedSignInTitle).fetchSemanticsNodes().isEmpty()) {
            compose.onNodeWithTag("auth_language_toggle").performClick()
            compose.waitUntil(5_000) {
                runCatching {
                    compose.onAllNodesWithText(expectedSignInTitle).fetchSemanticsNodes().isNotEmpty()
                }.getOrDefault(false)
            }
        }
        compose.onNodeWithText(testText(R.string.app_name)).assertIsDisplayed()
        compose.onNodeWithTag("sign_in_title")
            .assertIsDisplayed()
            .assertTextEquals(expectedSignInTitle)
        compose.onNodeWithText(testText(R.string.auth_sign_in_subtitle)).assertIsDisplayed()
        captureEmulatorScreenshot(compose, "01_sign_in_live_boot")

        compose.onNodeWithTag("sign_in_open_sign_up")
            .performScrollTo()
            .performClick()

        val expectedSignUpTitle = testText(R.string.auth_sign_up_title)
        compose.waitUntil(10_000) {
            runCatching {
                compose.onAllNodesWithTag("sign_up_title").fetchSemanticsNodes().isNotEmpty()
            }.getOrDefault(false)
        }
        compose.onNodeWithTag("sign_up_title")
            .assertIsDisplayed()
            .assertTextEquals(expectedSignUpTitle)
        compose.onNodeWithText(testText(R.string.auth_sign_up_subtitle)).assertIsDisplayed()
        captureEmulatorScreenshot(compose, "02_sign_up_live_boot")
    }
}
