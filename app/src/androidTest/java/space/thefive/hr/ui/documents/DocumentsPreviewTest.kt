package space.thefive.hr.ui.documents
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Rule
import org.junit.Test
import space.thefive.hr.ui.theme.TheFiveHrTheme
class DocumentsPreviewTest {
    @get:Rule val compose=createComposeRule()
    @Test fun employeeCannotUploadOrDelete(){
        compose.setContent { TheFiveHrTheme {
            Column(Modifier.verticalScroll(rememberScrollState())){DocumentsPreview(true)}
        } }
        compose.onNodeWithText("Upload document").assertDoesNotExist()
        compose.onNodeWithText("Identity document").performScrollTo().performClick()
        compose.onNodeWithText("Open file").assertIsNotEnabled()
        compose.onNodeWithText("Delete document").assertDoesNotExist()
    }
}
