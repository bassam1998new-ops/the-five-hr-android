package space.thefive.hr.ui.entry

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import org.junit.Rule
import org.junit.Test
import space.thefive.hr.foundation.MainActivity
import space.thefive.hr.foundation.R

class EntryHomeTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun localEntryRejectsMissingDataThenOpensHome() {
        fun text(id: Int) = compose.activity.getString(id)
        compose.onNodeWithText(text(R.string.preview_enter)).performClick()
        compose.onNodeWithText(text(R.string.preview_email_error)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.preview_email)).performTextInput("demo@example.test")
        compose.onNodeWithText(text(R.string.preview_password)).performTextInput("fictional")
        compose.onNodeWithText(text(R.string.preview_enter)).performClick()
        compose.onNodeWithText(text(R.string.preview_home_empty)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.preview_exit)).performClick()
        compose.onNodeWithText(text(R.string.preview_sign_in)).assertIsDisplayed()
    }
}
