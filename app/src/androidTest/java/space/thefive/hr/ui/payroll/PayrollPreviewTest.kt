package space.thefive.hr.ui.payroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Rule
import org.junit.Test
import space.thefive.hr.ui.theme.TheFiveHrTheme
class PayrollPreviewTest {
    @get:Rule val compose=createComposeRule()
    @Test fun employeeSeesOwnSamplePayslip(){
        compose.setContent { TheFiveHrTheme {
            Column(Modifier.verticalScroll(rememberScrollState())){PayrollPreview(true)}
        } }
        compose.onNodeWithText("View breakdown").performScrollTo().performClick()
        compose.onNodeWithText("Sample employee 1").assertIsDisplayed()
        compose.onNodeWithText("Sample employee 2").assertDoesNotExist()
        compose.onNodeWithText("Download PDF").performScrollTo().assertIsNotEnabled()
    }
}
