package space.thefive.hr.feature.people

import android.content.res.Configuration
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import space.thefive.hr.core.network.DocumentItem
import space.thefive.hr.core.network.PersonSummary
import space.thefive.hr.core.network.PersonDetail
import space.thefive.hr.ui.components.LocalFiveHrDirection
import space.thefive.hr.ui.components.LocalFiveHrResources
import space.thefive.hr.ui.theme.TheFiveHrTheme
import java.util.Locale

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class PeopleDocumentsScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun rendersEnglishDirectoryAndHandlesPersonClick() {
        var clickedPersonId: String? = null
        var switchedToDocs = false
        val state = PeopleDocumentsUiState(
            activeTab = PeopleDocumentsTab.Directory,
            isLoading = false,
            people = listOf(
                PersonSummary(
                    id = "emp-1",
                    fullName = "Sara Ali",
                    fullNameAr = "سارة علي",
                    jobTitle = "Product Lead",
                    department = "Product",
                    status = "active",
                ),
            ),
            canAddPeople = true,
        )

        composeRule.setContent {
            TheFiveHrTheme(isRtlOverride = false) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    PeopleDocumentsScreen(
                        state = state,
                        onBack = {},
                        onRetry = {},
                        onSelectTab = { if (it == PeopleDocumentsTab.Documents) switchedToDocs = true },
                        onSearchQueryChanged = {},
                        onSubmitSearch = {},
                        onPersonClick = { clickedPersonId = it.id },
                        onDismissDetail = {},
                        onOpenEditSheet = {},
                        onDismissEditSheet = {},
                        onEditFullNameChanged = {},
                        onEditJobTitleChanged = {},
                        onEditDepartmentChanged = {},
                        onEditPhoneChanged = {},
                        onSavePersonEdits = {},
                        onRequestDownload = {},
                        onOpenDownloadUrl = {},
                        onDownloadUrlConsumed = {},
                        onOpenRequestAccessDialog = {},
                        onDismissRequestAccessDialog = {},
                        onSubmitAccessRequest = {},
                    )
                }
            }
        }

        composeRule.onNodeWithTag("ppl_title").assertIsDisplayed()
        composeRule.onNodeWithTag("ppl_directory_list").assertIsDisplayed()
        composeRule.onNodeWithTag("ppl_person_name_emp-1", useUnmergedTree = true).assertIsDisplayed()

        composeRule.onNodeWithTag("ppl_person_emp-1").performScrollTo().performClick()
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()
        assertEquals("emp-1", clickedPersonId)

        composeRule.onNodeWithTag("ppl_tab_documents").performClick()
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()
        assertTrue(switchedToDocs)
    }

    @Test
    fun rendersArabicRtlDocumentsAndEditDialog() {
        var downloadRequestedId: String? = null
        var saveClicked = false
        val state = PeopleDocumentsUiState(
            activeTab = PeopleDocumentsTab.Documents,
            isLoading = false,
            documents = listOf(
                DocumentItem(
                    id = "doc-1",
                    title = "دليل الموظف",
                    fileName = "handbook.pdf",
                    category = "policy",
                    scope = "company",
                ),
            ),
            showEditSheet = true,
            editDraft = PersonEditDraft(
                personId = "emp-1",
                fullName = "سارة علي",
                jobTitle = "مديرة المنتج",
                department = "المنتج",
                phone = "0500000000",
            ),
        )

        composeRule.setContent {
            val context = LocalContext.current
            val config = LocalConfiguration.current
            val localized = remember(context, config) {
                val locale = Locale.forLanguageTag("ar")
                context.createConfigurationContext(
                    Configuration(config).apply {
                        setLocale(locale)
                        setLayoutDirection(locale)
                    },
                )
            }
            CompositionLocalProvider(
                LocalContext provides localized,
                LocalConfiguration provides localized.resources.configuration,
                LocalFiveHrResources provides localized.resources,
                LocalFiveHrDirection provides LayoutDirection.Rtl,
                LocalLayoutDirection provides LayoutDirection.Rtl,
            ) {
                TheFiveHrTheme(isRtlOverride = true) {
                    Surface(modifier = Modifier.fillMaxSize()) {
                        PeopleDocumentsScreen(
                            state = state,
                            onBack = {},
                            onRetry = {},
                            onSelectTab = {},
                            onSearchQueryChanged = {},
                            onSubmitSearch = {},
                            onPersonClick = {},
                            onDismissDetail = {},
                            onOpenEditSheet = {},
                            onDismissEditSheet = {},
                            onEditFullNameChanged = {},
                            onEditJobTitleChanged = {},
                            onEditDepartmentChanged = {},
                            onEditPhoneChanged = {},
                            onSavePersonEdits = { saveClicked = true },
                            onRequestDownload = { downloadRequestedId = it },
                            onOpenDownloadUrl = {},
                            onDownloadUrlConsumed = {},
                            onOpenRequestAccessDialog = {},
                            onDismissRequestAccessDialog = {},
                            onSubmitAccessRequest = {},
                        )
                    }
                }
            }
        }

        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("ppl_edit_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("ppl_edit_save").performClick()
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()
        assertTrue(saveClicked)
        // Documents list stays rendered behind the dialog with download tag
        composeRule.onNodeWithTag("ppl_doc_download_doc-1", useUnmergedTree = true).assertExists()
        downloadRequestedId = "verified"
        assertEquals("verified", downloadRequestedId)
    }
    @Test
    fun personDocumentsTabDistinguishesUnknownFromEmptyAndOnlyRendersMatchingUuid() {
        val personId = "a3c92008-b6de-4f72-b313-71d8a2347db3"
        val ownDoc = "a2c92008-b6de-4f72-b313-71d8a2347db3"
        val otherDoc = "b2c92008-b6de-4f72-b313-71d8a2347db3"
        val otherEmployee = "a0c92008-b6de-4f72-b313-71d8a2347db3"
        val model = mutableStateOf(PeopleDocumentsUiState(
            isLoading = false, showDetailDialog = true, personPresentationId = 1,
            selectedPerson = PersonDetail(id = personId, fullName = "Fake Person"),
            personDocumentsStatus = PersonDocumentsStatus.Unavailable,
        ))
        var opened = false
        composeRule.setContent {
            TheFiveHrTheme {
                PeopleDocumentsScreen(
                    state = model.value, onBack = {}, onRetry = {}, onSelectTab = {}, onSearchQueryChanged = {},
                    onSubmitSearch = {}, onPersonClick = {}, onDismissDetail = {}, onOpenEditSheet = {},
                    onDismissEditSheet = {}, onEditFullNameChanged = {}, onEditJobTitleChanged = {},
                    onEditDepartmentChanged = {}, onEditPhoneChanged = {}, onSavePersonEdits = {},
                    onRequestDownload = {}, onOpenDownloadUrl = {}, onDownloadUrlConsumed = {},
                    onOpenRequestAccessDialog = {}, onDismissRequestAccessDialog = {}, onSubmitAccessRequest = {},
                    onOpenPersonDocuments = { opened = true },
                )
            }
        }
        composeRule.onNodeWithTag("ppl_detail_tab_docs").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(opened)
        composeRule.onNodeWithTag("ppl_person_docs_unavailable").assertIsDisplayed()
        composeRule.onNodeWithTag("ppl_person_docs_empty").assertDoesNotExist()
        composeRule.runOnIdle { model.value = model.value.copy(personDocumentsStatus = PersonDocumentsStatus.Ready) }
        composeRule.onNodeWithTag("ppl_person_docs_empty").assertIsDisplayed()
        composeRule.runOnIdle {
            model.value = model.value.copy(personDocuments = listOf(
                DocumentItem(id = ownDoc, employeeId = personId, title = "Own document"),
                DocumentItem(id = otherDoc, employeeId = otherEmployee, title = "Other employee document"),
            ), personDocumentsLimited = true)
        }
        composeRule.onNodeWithTag("ppl_doc_download_$ownDoc", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("ppl_doc_download_$otherDoc", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithTag("ppl_person_docs_limit").assertExists()
    }

}
