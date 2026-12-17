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
}
