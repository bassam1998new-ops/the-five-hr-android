package space.thefive.hr.ui.dina
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Rule
import org.junit.Test
import space.thefive.hr.ui.theme.TheFiveHrTheme
class DinaPreviewTest {
    @get:Rule val compose=createComposeRule()
    @Test fun localChatCannotSend(){
        compose.setContent { TheFiveHrTheme {
            Column(Modifier.verticalScroll(rememberScrollState())){DinaPreview(false,{}, {})}
        } }
        compose.onNodeWithText("Show employees").performScrollTo().performClick()
        compose.onNodeWithText("Send message").performScrollTo().assertIsNotEnabled()
    }
    @Test fun settingsResetNeedsConfirmation(){
        compose.setContent { TheFiveHrTheme {
            Column(Modifier.verticalScroll(rememberScrollState())){DinaSettingsPreview(false)}
        } }
        compose.onNodeWithText("Reset my Dina preferences").performScrollTo().performClick()
        compose.onNodeWithText("Reset the local preview preferences only?").assertIsDisplayed()
        compose.onNodeWithText("Reset").performClick()
    }
}
