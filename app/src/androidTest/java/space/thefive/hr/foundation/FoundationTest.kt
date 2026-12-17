package space.thefive.hr.foundation

import space.thefive.hr.ui.testLocale
import space.thefive.hr.ui.testText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import space.thefive.hr.ui.awaitContentReady
import org.junit.Rule
import org.junit.Test

class FoundationTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun rendersLocalFoundationNotice() {
        compose.awaitContentReady()
        val arabic = compose.activity.resources.configuration.locales[0].language == "ar"
        if (arabic != (testLocale().language == "ar")) compose.onNodeWithText(if(arabic) "EN" else "\u0627\u0644\u0639\u0631\u0628\u064a\u0629").performClick()
        compose.onNodeWithText(testText(R.string.app_name)).assertIsDisplayed()
        compose.onNodeWithText(testText(R.string.foundation_description)).assertIsDisplayed()
    }
}
