package space.thefive.hr.ui.entry

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performScrollTo
import org.junit.Rule
import org.junit.Test
import space.thefive.hr.foundation.MainActivity
import space.thefive.hr.foundation.R

class EntryHomeTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun localEntryRejectsMissingDataThenOpensHome() {
        fun text(id: Int) = compose.activity.getString(id)
        compose.onNode(hasText(text(R.string.review_sign_in)) and hasClickAction()).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.preview_email_error)).assertIsDisplayed()
        compose.onNodeWithContentDescription(text(R.string.preview_email)).performTextInput("demo@example.test")
        compose.onNodeWithContentDescription(text(R.string.review_password)).performTextInput("fictional")
        compose.onNode(hasText(text(R.string.review_sign_in)) and hasClickAction()).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.review_greeting)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.review_more)).performClick()
        compose.onNodeWithText(text(R.string.review_settings)).performClick()
        compose.onNodeWithText(text(R.string.settings_signout)).performScrollTo().performClick()
        compose.onNode(hasText(text(R.string.settings_signout)) and hasClickAction()).performClick()
        compose.onNode(hasText(text(R.string.review_sign_in)) and hasClickAction()).performScrollTo().assertIsDisplayed()
    }
}
