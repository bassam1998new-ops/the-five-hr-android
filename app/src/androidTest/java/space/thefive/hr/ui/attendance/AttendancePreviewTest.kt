package space.thefive.hr.ui.attendance

import space.thefive.hr.foundation.R
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.onAllNodesWithText
import space.thefive.hr.ui.setReadyContent
import org.junit.Rule
import org.junit.Test
import space.thefive.hr.ui.TestLocaleTheme
import space.thefive.hr.ui.testText

class AttendancePreviewTest {
    @get:Rule val compose = createComposeRule()
    @Test fun previewNeverRecordsAttendance() {
        compose.setReadyContent {
            TestLocaleTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) { AttendancePreview(embedded=true) }
            }
        }
        compose.onNodeWithText(testText(R.string.attendance_checkin)).performScrollTo().performClick()
        compose.waitUntil(15000) { runCatching { compose.onAllNodesWithText(testText(R.string.attendance_qr)).fetchSemanticsNodes().isNotEmpty() }.getOrDefault(false) }
        compose.onNode(hasText(testText(R.string.attendance_qr)) and hasClickAction()).performScrollTo().performClick()
        compose.onNodeWithText(testText(R.string.attendance_not_recorded)).performScrollTo().assertIsDisplayed()
    }
}
