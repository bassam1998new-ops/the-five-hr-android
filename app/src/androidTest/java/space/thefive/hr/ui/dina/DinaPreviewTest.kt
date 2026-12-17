package space.thefive.hr.ui.dina
import space.thefive.hr.foundation.R
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import space.thefive.hr.ui.setReadyContent
import org.junit.Rule
import org.junit.Test
import space.thefive.hr.ui.TestLocaleTheme
import space.thefive.hr.ui.testText
import space.thefive.hr.ui.awaitVisible
import space.thefive.hr.ui.awaitNode
class DinaPreviewTest {
    @get:Rule val compose=createComposeRule()
    @Test fun localChatCannotSend(){
        compose.setReadyContent { TestLocaleTheme {
            Column(Modifier.verticalScroll(rememberScrollState())){DinaPreview(false,{}, {})}
        } }
        compose.onNodeWithText(testText(R.string.dina_suggest_people)).performScrollTo().performClick()
        compose.onNodeWithText(testText(R.string.dina_send)).performScrollTo().assertIsNotEnabled()
    }
    @Test fun settingsResetNeedsConfirmation(){
        compose.setReadyContent { TestLocaleTheme {
            Column(Modifier.verticalScroll(rememberScrollState())){DinaSettingsPreview(false)}
        } }
        compose.onNodeWithText(testText(R.string.dina_reset)).performScrollTo().performClick()
        compose.awaitVisible(testText(R.string.dina_reset_local)).assertIsDisplayed()
        compose.onNodeWithText(testText(R.string.dina_reset_action)).performClick()
    }
}
