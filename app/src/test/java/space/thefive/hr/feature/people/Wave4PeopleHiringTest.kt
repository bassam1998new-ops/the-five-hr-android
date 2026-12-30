package space.thefive.hr.feature.people

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import space.thefive.hr.core.network.HiringCandidateItem
import space.thefive.hr.core.network.HiringRoleItem
import space.thefive.hr.core.network.HiringStageItem
import space.thefive.hr.core.network.PersonDetail
import space.thefive.hr.core.network.PersonSignInCapabilities
import space.thefive.hr.core.network.PersonSignInStatusResponse
import space.thefive.hr.core.network.PersonSummary
import space.thefive.hr.feature.hiring.HiringScreen
import space.thefive.hr.feature.hiring.HiringSectionTab
import space.thefive.hr.feature.hiring.HiringUiState
import space.thefive.hr.ui.theme.TheFiveHrTheme

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class Wave4PeopleHiringTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun peopleDetailRequiresConfirmationBeforeRemoveAccessAndShowsCopyInvite() {
        var removed = false
        var checkedInvite: String? = null
        val person = PersonDetail(
            id = "p1",
            fullName = "Mona Hassan",
            email = "mona@example.com",
            phone = "+201001234567",
            status = "active",
            canEdit = true,
        )
        composeRule.setContent {
            TheFiveHrTheme {
                PeopleDocumentsScreen(
                    state = PeopleDocumentsUiState(
                        isLoading = false,
                        people = listOf(
                            PersonSummary(id = "p1", fullName = "Mona Hassan", status = "active"),
                            PersonSummary(id = "p2", fullName = "Ahmed Ali", status = "active"),
                            PersonSummary(id = "p3", fullName = "Ziad Omar", status = "on_leave"),
                        ),
                        selectedPerson = person,
                        selectedPersonSignIn = PersonSignInStatusResponse(
                            status = "connected",
                            can = PersonSignInCapabilities(invite = true, resetSignIn = true, removeAccess = true),
                        ),
                        generatedInviteLink = "https://hr.thefive.space/invite/demo-token",
                        showDetailDialog = true,
                    ),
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
                    onSavePersonEdits = {},
                    onRequestDownload = {},
                    onOpenDownloadUrl = {},
                    onDownloadUrlConsumed = {},
                    onOpenRequestAccessDialog = {},
                    onDismissRequestAccessDialog = {},
                    onSubmitAccessRequest = {},
                    onRemovePersonAccess = { removed = true },
                    onValidateInviteLink = { checkedInvite = it; it },
                )
            }
        }

        // Copy & Share invite link buttons visible
        composeRule.onNodeWithTag("ppl_invite_copy_cta").performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("ppl_invite_share_cta").assertIsDisplayed()
        assertTrue(checkedInvite == "https://hr.thefive.space/invite/demo-token")

        // Remove access requires explicit confirmation dialog
        composeRule.onNodeWithTag("ppl_remove_access_cta").performScrollTo().performClick()
        assertFalse(removed)
        composeRule.onNodeWithTag("ppl_confirm_remove_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("ppl_confirm_remove_yes").performClick()
        assertTrue(removed)
    }

    @Test
    fun hiringOpensRoleDetailAndBlindCompareSheet() {
        val role = HiringRoleItem(
            id = "r1",
            title = "Senior Android Engineer",
            status = "open",
            vacancies = 2,
            applicantsCount = 12,
            inOfferCount = 1,
            filledCount = 0,
        )
        val c1 = HiringCandidateItem(id = "c1", name = "Karim Adel", roleId = "r1", roleTitle = role.title, stageKey = "screen")
        val c2 = HiringCandidateItem(id = "c2", name = "Nadia Samir", roleId = "r1", roleTitle = role.title, stageKey = "interview")
        val stages = listOf(
            HiringStageItem(key = "screen", label = "Screen"),
            HiringStageItem(key = "interview", label = "Interview"),
        )

        composeRule.setContent {
            TheFiveHrTheme {
                HiringScreen(
                    state = HiringUiState(
                        isLoading = false,
                        activeTab = HiringSectionTab.Roles,
                        roles = listOf(role),
                        rolesLoaded = true,
                        candidates = listOf(c1, c2),
                        stages = stages,
                    ),
                    onBack = {},
                    onRetry = {},
                    onSelectTab = {},
                    onSearchQueryChanged = {},
                    onSelectStage = {},
                    onCandidateClick = {},
                    onDismissCandidate = {},
                    onOpenMoveStageSheet = {},
                    onDismissMoveStageSheet = {},
                    onMoveNoteChanged = {},
                    onMoveCandidateToStage = { _, _, _ -> },
                    onRequestArchiveCandidate = {},
                    onDismissArchiveCandidate = {},
                    onArchiveReasonChanged = {},
                    onConfirmArchiveCandidate = {},
                    onRestoreCandidate = { _, _ -> },
                    onOpenRequestAccessDialog = {},
                    onDismissRequestAccessDialog = {},
                    onSubmitAccessRequest = {},
                )
            }
        }

        // Open Single Role Detail sheet -> switch to Numbers -> back to People -> open Compare 2
        composeRule.onNodeWithTag("hir_role_r1").performClick()
        composeRule.onNodeWithTag("hir_role_detail_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("hir_role_tab_numbers").performClick()
        composeRule.onNodeWithTag("hir_role_numbers_panel").assertIsDisplayed()
        composeRule.onNodeWithTag("hir_role_tab_people").performClick()
        composeRule.onNodeWithTag("hir_role_compare_cta").performClick()

        // Blind Compare sheet opens and blind toggle works
        composeRule.onNodeWithTag("hir_compare_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("hir_compare_blind_switch").performClick()
        composeRule.onNodeWithTag("hir_compare_col_a").assertIsDisplayed()
        composeRule.onNodeWithTag("hir_compare_col_b").assertIsDisplayed()
    }
}
