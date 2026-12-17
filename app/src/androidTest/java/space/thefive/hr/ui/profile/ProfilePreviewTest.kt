package space.thefive.hr.ui.profile

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Rule
import org.junit.Test
import space.thefive.hr.ui.theme.TheFiveHrTheme

class ProfilePreviewTest {
    @get:Rule val compose=createComposeRule()
    @Test fun dirtyEditRequiresDiscardConfirmation(){
        compose.setContent { TheFiveHrTheme {
            Column(Modifier.verticalScroll(rememberScrollState())){ProfilePreview{}}
        } }
        compose.onNodeWithText("Edit").performClick()
        compose.onNodeWithContentDescription("Preferred name").performTextReplacement("Sample edit")
        compose.onNodeWithText("Save changes").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText("Cancel").performScrollTo().performClick()
        compose.onNodeWithText("Discard unsaved changes?").assertIsDisplayed()
        compose.onNodeWithText("Discard").performClick()
        compose.onNodeWithText("Edit").assertIsDisplayed()
    }
}
