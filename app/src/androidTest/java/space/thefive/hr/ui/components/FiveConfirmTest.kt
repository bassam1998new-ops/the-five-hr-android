package space.thefive.hr.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Rule
import org.junit.Test
import space.thefive.hr.ui.TestLocaleTheme
import space.thefive.hr.ui.setReadyContent
import space.thefive.hr.ui.testText
import space.thefive.hr.foundation.R

class FiveConfirmTest {
    @get:Rule val compose = createComposeRule()

    @Test fun disabledDangerCannotExecuteAndKeepWorks() {
        var kept = 0
        var confirmed = 0
        compose.setReadyContent { TestLocaleTheme {
            Column {
                FiveHrInlineConfirm(testText(R.string.doc_delete_question),
                    testText(R.string.doc_delete), testText(R.string.leave_keep),
                    onKeep={kept++}, onConfirm={confirmed++}, enabled=false,
                    disabledReason=testText(R.string.review_not_connected))
            }
        } }
        compose.onNodeWithText(testText(R.string.doc_delete)).assertIsNotEnabled()
        compose.onNodeWithText(testText(R.string.leave_keep)).assertIsEnabled().performClick()
        compose.runOnIdle {
            check(kept == 1)
            check(confirmed == 0)
        }
    }
}
