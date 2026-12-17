package space.thefive.hr.ui.documents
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
class DocumentsPreviewTest {
    @get:Rule val compose=createComposeRule()
    @Test fun employeeCannotUploadOrDelete(){
        compose.setReadyContent { TestLocaleTheme {
            Column(Modifier.verticalScroll(rememberScrollState())){DocumentsPreview(true)}
        } }
        compose.onNodeWithText(testText(R.string.doc_upload)).assertDoesNotExist()
        compose.onNodeWithText(testText(R.string.doc_id)).performScrollTo().performClick()
        compose.awaitNode(testText(R.string.doc_open)).performScrollTo().assertIsNotEnabled()
        compose.awaitVisible(testText(R.string.doc_open)).assertIsDisplayed()
        compose.onNodeWithText(testText(R.string.doc_delete)).assertDoesNotExist()
    }

    @Test fun dirtyUploadRequiresExplicitDiscard() {
        compose.setReadyContent { TestLocaleTheme {
            Column(Modifier.verticalScroll(rememberScrollState())) { DocumentsPreview(false) }
        } }
        compose.onNode(hasText(testText(R.string.doc_upload)) and hasClickAction()).performClick()
        val expiry = compose.onNodeWithContentDescription(testText(R.string.doc_expiry))
        expiry.performScrollTo().performTextReplacement("2030-01-01")
        compose.awaitNode(testText(R.string.att_cancel)).performScrollTo().performClick()
        compose.awaitVisible(testText(R.string.leave_keep_editing)).performClick()
        expiry.performScrollTo().assertTextContains("2030-01-01")
        compose.awaitNode(testText(R.string.att_cancel)).performScrollTo().performClick()
        compose.awaitVisible(testText(R.string.leave_discard_action)).performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithContentDescription(testText(R.string.doc_expiry)).fetchSemanticsNodes().isEmpty() }
        compose.onNode(hasText(testText(R.string.doc_upload)) and hasClickAction()).performScrollTo().performClick()
        compose.onNodeWithContentDescription(testText(R.string.doc_expiry)).assert(hasText("2030-01-01", substring = true).not())
    }
}
