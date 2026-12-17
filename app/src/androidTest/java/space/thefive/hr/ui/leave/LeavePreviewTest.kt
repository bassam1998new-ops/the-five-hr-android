package space.thefive.hr.ui.leave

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

class LeavePreviewTest {
    @get:Rule val compose = createComposeRule()

    @Test fun requestFormCannotSendWithoutStaging() {
        compose.setReadyContent {
            TestLocaleTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) { LeavePreview(employeeRole=true) }
            }
        }
        compose.onNodeWithText(testText(R.string.review_request_leave)).performClick()
        compose.awaitNode(testText(R.string.leave_send)).performScrollTo().assertIsNotEnabled()
        compose.awaitVisible(testText(R.string.leave_send)).assertIsDisplayed()
        compose.awaitNode(testText(R.string.att_cancel)).performScrollTo().performClick()
        compose.onNodeWithText(testText(R.string.review_request_leave)).assertIsDisplayed()
    }

    @Test fun historyHidesWaitingFilter() {
        compose.setReadyContent { TestLocaleTheme {
            Column(Modifier.verticalScroll(rememberScrollState())) { LeavePreview(employeeRole=true) }
        } }
        val waitingFilter=compose.onNodeWithTag("leave-filter-waiting")
        waitingFilter.assert(hasText(testText(R.string.leave_waiting))).assertHasClickAction()
        compose.onNode(hasText(testText(R.string.leave_history)) and hasClickAction()).performScrollTo().performClick()
        waitingFilter.assertDoesNotExist()
    }
}
