package space.thefive.hr.ui.leave

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Rule
import org.junit.Test
import space.thefive.hr.ui.theme.TheFiveHrTheme

class LeavePreviewTest {
    @get:Rule val compose = createComposeRule()

    @Test fun requestFormCannotSendWithoutStaging() {
        compose.setContent {
            TheFiveHrTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) { LeavePreview(employeeRole=true) }
            }
        }
        compose.onNodeWithText("Request leave").performClick()
        compose.onNodeWithText("Send request").assertIsNotEnabled()
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText("Request leave").assertIsDisplayed()
    }
}
