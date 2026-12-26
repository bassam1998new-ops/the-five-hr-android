package space.thefive.hr

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test
import space.thefive.hr.ui.awaitContentReady
import space.thefive.hr.ui.testLocale
import space.thefive.hr.ui.testText

class FoundationTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun rendersSignInEntryInTargetLocale() {
        compose.awaitContentReady()
        compose.waitUntil(20_000) {
            runCatching {
                compose.onAllNodesWithTag("sign_in_title").fetchSemanticsNodes().isNotEmpty()
            }.getOrDefault(false)
        }
        val expectedTitle = testText(R.string.auth_sign_in_title)
        if (compose.onAllNodesWithText(expectedTitle).fetchSemanticsNodes().isEmpty()) {
            compose.onNodeWithTag("auth_language_toggle").performClick()
            compose.waitUntil(5_000) {
                runCatching {
                    compose.onAllNodesWithText(expectedTitle).fetchSemanticsNodes().isNotEmpty()
                }.getOrDefault(false)
            }
        }
        compose.onNodeWithText(testText(R.string.app_name)).assertIsDisplayed()
        compose.onNodeWithText(expectedTitle).assertIsDisplayed()
    }
}
