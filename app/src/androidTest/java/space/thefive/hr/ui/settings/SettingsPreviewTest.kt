package space.thefive.hr.ui.settings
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
class SettingsPreviewTest {
    @get:Rule val compose=createComposeRule()
    @Test fun employeeCannotSeeCompanySettings(){
        compose.setReadyContent { TestLocaleTheme {
            Column(Modifier.verticalScroll(rememberScrollState())){SettingsPreview(true,false,{}, {}, {}, {})}
        } }
        compose.onNodeWithText(testText(R.string.settings_billing)).assertDoesNotExist()
        compose.onNodeWithText(testText(R.string.settings_signout)).performScrollTo().performClick()
        compose.awaitVisible(testText(R.string.settings_signout_question)).assertIsDisplayed()
        compose.onNodeWithText(testText(R.string.att_cancel)).performClick()
    }

    @Test fun noMatchingSettingsCanBeCleared() {
        compose.setReadyContent { TestLocaleTheme {
            Column(Modifier.verticalScroll(rememberScrollState())) { SettingsPreview(true,false,{}, {}, {}, {}) }
        } }
        compose.onNodeWithContentDescription(testText(R.string.review_search)).performTextReplacement("not-a-setting-987")
        compose.onNodeWithText(testText(R.string.detail_settings_no_match)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(testText(R.string.settings_preferences)).assertDoesNotExist()
        compose.onNodeWithText(testText(R.string.people_clear)).performScrollTo().performClick()
        compose.onNodeWithText(testText(R.string.settings_preferences)).assertExists()
        compose.onNodeWithText(testText(R.string.settings_billing)).assertDoesNotExist()
    }
}
