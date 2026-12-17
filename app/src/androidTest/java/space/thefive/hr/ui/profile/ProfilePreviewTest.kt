package space.thefive.hr.ui.profile

import space.thefive.hr.foundation.R
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Rule
import org.junit.Test
import space.thefive.hr.ui.TestLocaleTheme
import space.thefive.hr.ui.testText
import space.thefive.hr.ui.awaitVisible
import space.thefive.hr.ui.awaitNode

class ProfilePreviewTest {
    @get:Rule val compose=createComposeRule()
    @Test fun dirtyEditRequiresDiscardConfirmation(){
        compose.setContent { TestLocaleTheme {
            Column(Modifier.verticalScroll(rememberScrollState())){ProfilePreview{}}
        } }
        compose.onNodeWithText(testText(R.string.profile_edit)).performClick()
        compose.onNodeWithContentDescription(testText(R.string.profile_name)).performTextReplacement("Sample edit")
        compose.onNodeWithText(testText(R.string.profile_save)).performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText(testText(R.string.att_cancel)).performScrollTo().performClick()
        compose.awaitVisible(testText(R.string.leave_discard)).assertIsDisplayed()
        compose.onNodeWithText(testText(R.string.leave_discard_action)).performClick()
        compose.onNodeWithText(testText(R.string.profile_edit)).assertIsDisplayed()
    }
}
