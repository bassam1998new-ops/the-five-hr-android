package space.thefive.hr.ui.approvals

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

class ApprovalsPreviewTest {
    @get:Rule val compose = createComposeRule()

    @Test fun unvalidatedDinaProposalCannotBeConfirmed() {
        compose.setReadyContent {
            TestLocaleTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) { ApprovalsPreview(employeeRole=false) }
            }
        }
        val row = compose.onNodeWithTag("approval-row-DEMO-A3")
        row.assertHasClickAction().assert(hasText(testText(R.string.approval_dina))).performScrollTo()
        row.assertIsDisplayed().performClick()
        compose.awaitNode(testText(R.string.approval_stale)).performScrollTo()
        compose.awaitVisible(testText(R.string.approval_stale)).assertIsDisplayed()
        compose.onNodeWithText(if(space.thefive.hr.ui.testLocale().language=="ar") "\u062a\u0623\u0643\u064a\u062f" else "Confirm").assertDoesNotExist()
    }
}
