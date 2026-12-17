package space.thefive.hr.ui.attendance

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Rule
import org.junit.Test
import space.thefive.hr.ui.theme.TheFiveHrTheme

class AttendancePreviewTest {
    @get:Rule val compose = createComposeRule()
    @Test fun previewNeverRecordsAttendance() {
        compose.setContent {
            TheFiveHrTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) { AttendancePreview() }
            }
        }
        compose.onNodeWithText("Attendance").performClick()
        compose.onNodeWithText("Check in").performScrollTo().performClick()
        compose.onNodeWithText("Workplace QR").performScrollTo().performClick()
        compose.onNodeWithText("No attendance has been recorded.").performScrollTo().assertIsDisplayed()
    }
}
