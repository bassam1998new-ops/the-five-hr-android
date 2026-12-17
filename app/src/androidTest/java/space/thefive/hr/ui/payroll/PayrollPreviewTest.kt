package space.thefive.hr.ui.payroll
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
class PayrollPreviewTest {
    @get:Rule val compose=createComposeRule()
    @Test fun employeeSeesOwnSamplePayslip(){
        compose.setContent { TestLocaleTheme {
            Column(Modifier.verticalScroll(rememberScrollState())){PayrollPreview(true)}
        } }
        compose.onNodeWithText(testText(R.string.pay_breakdown)).performScrollTo().performClick()
        compose.onNodeWithText(testText(R.string.people_sample_one)).assertIsDisplayed()
        compose.onNodeWithText(testText(R.string.people_sample_two)).assertDoesNotExist()
        compose.onNodeWithText(testText(R.string.pay_download)).performScrollTo().assertIsNotEnabled()
    }
}
