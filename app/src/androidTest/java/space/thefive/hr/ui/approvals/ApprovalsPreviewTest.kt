package space.thefive.hr.ui.approvals

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Rule
import org.junit.Test
import space.thefive.hr.ui.theme.TheFiveHrTheme

class ApprovalsPreviewTest {
    @get:Rule val compose = createComposeRule()

    @Test fun unvalidatedDinaProposalCannotBeConfirmed() {
        compose.setContent {
            TheFiveHrTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) { ApprovalsPreview(employeeRole=false) }
            }
        }
        compose.onNodeWithText("Dina action proposal").performScrollTo().performClick()
        compose.onNodeWithText("This sample proposal is not live-validated and cannot be confirmed.").assertIsDisplayed()
        compose.onNodeWithText("Confirm").assertDoesNotExist()
    }
}
