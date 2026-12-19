package space.thefive.hr.ui.entry

import space.thefive.hr.ui.testLocale
import space.thefive.hr.ui.testText
import space.thefive.hr.ui.awaitVisible
import space.thefive.hr.ui.awaitNode
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performScrollTo
import space.thefive.hr.ui.awaitContentReady
import org.junit.Rule
import org.junit.Test
import space.thefive.hr.MainActivity
import space.thefive.hr.R

class EntryHomeTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun localEntryRejectsMissingDataThenOpensHome() {
        compose.awaitContentReady()
        val arabic = compose.activity.resources.configuration.locales[0].language == "ar"
        if (arabic != (testLocale().language == "ar")) compose.onNodeWithText(if(arabic) "EN" else "\u0627\u0644\u0639\u0631\u0628\u064a\u0629").performClick()
        fun text(id: Int) = testText(id)
        compose.onNode(hasText(text(R.string.review_sign_in)) and hasClickAction()).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.preview_email_error)).assertIsDisplayed()
        compose.onNodeWithContentDescription(text(R.string.preview_email)).performTextInput("demo@example.test")
        compose.onNodeWithContentDescription(text(R.string.review_password)).performTextInput("fictional")
        // The soft keyboard covers the bottom bar on the emulator, and a tap into a covered
        // area fails as "Failed to inject touch input" rather than as a real assertion.
        compose.runOnUiThread {
            val imm = compose.activity.getSystemService(android.content.Context.INPUT_METHOD_SERVICE)
                as android.view.inputmethod.InputMethodManager
            imm.hideSoftInputFromWindow(compose.activity.window.decorView.windowToken, 0)
        }
        compose.waitForIdle()
        compose.onNode(hasText(text(R.string.review_sign_in)) and hasClickAction()).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.review_greeting)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.review_more)).performScrollTo().performClick()
        compose.awaitNode(text(R.string.review_settings)).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.settings_signout)).performScrollTo().performClick()
        compose.onNode(hasText(text(R.string.settings_signout)) and hasClickAction() and hasAnyAncestor(isDialog())).performClick()
        compose.onNode(hasText(text(R.string.review_sign_in)) and hasClickAction()).performScrollTo().assertIsDisplayed()
    }
}
