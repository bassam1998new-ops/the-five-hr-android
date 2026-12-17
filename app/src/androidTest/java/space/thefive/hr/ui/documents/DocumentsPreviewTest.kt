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
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import java.time.LocalDate
import java.time.ZoneOffset
import space.thefive.hr.ui.testLocale
import space.thefive.hr.ui.components.formatPickerDate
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

    @OptIn(ExperimentalMaterial3Api::class)
    @Test fun dirtyUploadRequiresExplicitDiscard() {
        val fixedDate=LocalDate.of(2027,10,20).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        compose.setReadyContent { TestLocaleTheme {
            Column(Modifier.verticalScroll(rememberScrollState())) { DocumentsPreview(false,initialPickerMonthMillis=fixedDate) }
        } }
        compose.onNode(hasText(testText(R.string.doc_upload)) and hasClickAction()).performClick()
        val expiry = compose.onNodeWithTag("document-expiry-date")
        expiry.performScrollTo().performClick()
        val description=requireNotNull(DatePickerDefaults.dateFormatter().formatDate(fixedDate,testLocale(),true))
        val day=hasText(description,substring=true) and hasClickAction()
        try {
            compose.waitUntil(20000) {
                runCatching { compose.onAllNodes(day).fetchSemanticsNodes().size == 1 }.getOrDefault(false)
            }
        } catch (failure: Throwable) {
            runCatching {
                val roots = compose.onAllNodes(isRoot(), useUnmergedTree = true)
                roots.fetchSemanticsNodes().indices.forEach { roots[it].printToLog("FiveHrDatePickerTest") }
            }
            throw failure
        }
        compose.onNode(day).assertIsDisplayed().performClick()
        compose.onNodeWithTag("document-expiry-confirm").assertIsEnabled().performClick()
        compose.waitUntil(20000) { runCatching { expiry.isDisplayed() }.getOrDefault(false) }
        val chosen=formatPickerDate(fixedDate,testLocale(),includeYear=true)
        expiry.assert(hasText(chosen))
        compose.awaitNode(testText(R.string.att_cancel)).performScrollTo().performClick()
        compose.awaitVisible(testText(R.string.leave_keep_editing)).performClick()
        expiry.performScrollTo().assert(hasText(chosen))
        compose.awaitNode(testText(R.string.att_cancel)).performScrollTo().performClick()
        compose.awaitVisible(testText(R.string.leave_discard_action)).performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithTag("document-expiry-date").fetchSemanticsNodes().isEmpty() }
        compose.onNode(hasText(testText(R.string.doc_upload)) and hasClickAction()).performScrollTo().performClick()
        compose.onNodeWithTag("document-expiry-date").assert(hasText(testText(R.string.a11y_choose_expiry)))
    }
}
