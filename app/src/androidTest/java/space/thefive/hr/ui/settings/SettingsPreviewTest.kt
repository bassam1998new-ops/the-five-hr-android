package space.thefive.hr.ui.settings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Rule
import org.junit.Test
import space.thefive.hr.ui.theme.TheFiveHrTheme
class SettingsPreviewTest {
    @get:Rule val compose=createComposeRule()
    @Test fun employeeCannotSeeCompanySettings(){
        compose.setContent { TheFiveHrTheme {
            Column(Modifier.verticalScroll(rememberScrollState())){SettingsPreview(true,false,{}, {}, {}, {})}
        } }
        compose.onNodeWithText("Billing and plans").assertDoesNotExist()
        compose.onNodeWithText("Sign out").performScrollTo().performClick()
        compose.onNodeWithText("Exit the local preview?").assertIsDisplayed()
        compose.onNodeWithText("Cancel").performClick()
    }
}
