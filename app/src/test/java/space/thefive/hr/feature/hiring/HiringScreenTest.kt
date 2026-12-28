package space.thefive.hr.feature.hiring

import android.content.res.Configuration
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import space.thefive.hr.core.network.HiringCandidateItem
import space.thefive.hr.core.network.HiringInterviewItem
import space.thefive.hr.core.network.HiringLinkItem
import space.thefive.hr.core.network.HiringRoleItem
import space.thefive.hr.core.network.HiringStageItem
import space.thefive.hr.ui.components.LocalFiveHrDirection
import space.thefive.hr.ui.components.LocalFiveHrResources
import space.thefive.hr.ui.theme.TheFiveHrTheme
import java.util.Locale

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class HiringScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun renderLocalized(
        arabic: Boolean,
        content: @Composable () -> Unit,
    ) {
        composeRule.setContent {
            val context = LocalContext.current
            val config = LocalConfiguration.current
            val locale = Locale.forLanguageTag(if (arabic) "ar" else "en")
            val localized = remember(context, config, arabic) {
                context.createConfigurationContext(
                    Configuration(config).apply {
                        setLocale(locale)
                        setLayoutDirection(locale)
                    },
                )
            }
            val direction = if (arabic) LayoutDirection.Rtl else LayoutDirection.Ltr
            CompositionLocalProvider(
                LocalContext provides localized,
                LocalConfiguration provides localized.resources.configuration,
                LocalFiveHrResources provides localized.resources,
                LocalFiveHrDirection provides direction,
                LocalLayoutDirection provides direction,
            ) {
                TheFiveHrTheme(isRtlOverride = arabic) {
                    Surface(modifier = Modifier.fillMaxSize()) {
                        content()
                    }
                }
            }
        }
    }

    private fun renderScreen(
        state: HiringUiState,
        arabic: Boolean = false,
        onSelectTab: (HiringSectionTab) -> Unit = {},
        onSearchQueryChanged: (String) -> Unit = {},
        onSelectStage: (String?) -> Unit = {},
        onCandidateClick: (HiringCandidateItem) -> Unit = {},
        onOpenMoveStageSheet: () -> Unit = {},
        onMoveCandidateToStage: (HiringCandidateItem, String, String) -> Unit = { _, _, _ -> },
        onRequestArchiveCandidate: (HiringCandidateItem) -> Unit = {},
        onConfirmArchiveCandidate: (String) -> Unit = {},
        onRestoreCandidate: (HiringCandidateItem, String) -> Unit = { _, _ -> },
        onOpenExternalUrl: (String) -> Unit = {},
        onCopyLinkUrl: ((String) -> Unit)? = null,
    ) {
        renderLocalized(arabic = arabic) {
            HiringScreen(
                state = state,
                onBack = {},
                onRetry = {},
                onSelectTab = onSelectTab,
                onSearchQueryChanged = onSearchQueryChanged,
                onSelectStage = onSelectStage,
                onCandidateClick = onCandidateClick,
                onDismissCandidate = {},
                onOpenMoveStageSheet = onOpenMoveStageSheet,
                onDismissMoveStageSheet = {},
                onMoveNoteChanged = {},
                onMoveCandidateToStage = onMoveCandidateToStage,
                onRequestArchiveCandidate = onRequestArchiveCandidate,
                onDismissArchiveCandidate = {},
                onArchiveReasonChanged = {},
                onConfirmArchiveCandidate = onConfirmArchiveCandidate,
                onRestoreCandidate = onRestoreCandidate,
                onOpenExternalUrl = onOpenExternalUrl,
                onCopyLinkUrl = onCopyLinkUrl,
                onOpenRequestAccessDialog = {},
                onDismissRequestAccessDialog = {},
                onSubmitAccessRequest = {},
            )
        }
    }

    private val sampleStages = listOf(
        HiringStageItem(key = "applied", label = "Applied", labelAr = "تم التقديم"),
        HiringStageItem(key = "interview", label = "Interview", labelAr = "مقابلة"),
    )

    private val activeCandidate = HiringCandidateItem(
        id = "c-1",
        applicationId = "app-1",
        name = "Nadia Ali",
        headline = "Android Engineer",
        stageKey = "applied",
        stageLabel = "Applied",
        roleTitle = "Senior Mobile Engineer",
        source = "LinkedIn",
        daysInStage = 4,
        matchScore = 93,
        warm = true,
        email = "nadia@example.com",
    )

    private val poolCandidate = HiringCandidateItem(
        id = "c-pool",
        applicationId = null,
        name = "Mona Adel",
        headline = "Talent Pool",
        source = "Careers",
    )

    @Test
    fun pipelineRendersStageChipsSearchAndCandidateRowsInEnglish() {
        var selectedStage: String? = "unset"
        var clickedCandidate: HiringCandidateItem? = null
        val state = HiringUiState(
            isLoading = false,
            stages = sampleStages,
            candidates = listOf(activeCandidate, poolCandidate),
        )

        renderScreen(
            state = state,
            arabic = false,
            onSelectStage = { selectedStage = it },
            onCandidateClick = { clickedCandidate = it },
        )

        composeRule.onNodeWithTag("hir_title").assertIsDisplayed()
        composeRule.onNodeWithTag("hir_search_input").assertIsDisplayed()
        composeRule.onNodeWithTag("hir_stage_all").assertIsDisplayed()
        composeRule.onNodeWithTag("hir_stage_interview").performClick()
        assertEquals("interview", selectedStage)

        composeRule.onNodeWithTag("hir_candidate_c-1").assertIsDisplayed().performClick()
        assertEquals("c-1", clickedCandidate?.id)
        composeRule.onNodeWithTag("hir_candidate_c-pool").assertIsDisplayed()
        composeRule.onNodeWithText("93% match").assertDoesNotExist()
    }

    @Test
    fun pipelineRendersArabicStageLabelsAndLatinDigitsInRtl() {
        val state = HiringUiState(
            isLoading = false,
            stages = sampleStages,
            candidates = listOf(activeCandidate),
        )

        renderScreen(state = state, arabic = true)

        composeRule.onNodeWithTag("hir_title").assertIsDisplayed()
        composeRule.onNodeWithText("التوظيف").assertIsDisplayed()
        composeRule.onNodeWithText("مقابلة").assertIsDisplayed()
        composeRule.onNodeWithText("4 يوم").assertIsDisplayed()
        composeRule.onNodeWithText("تطابق 93%").assertDoesNotExist()
    }

    @Test
    fun candidateDetailHidesMoveAndArchiveForPoolAndAllowsMoveStageAndArchiveForActive() {
        var movedTarget: String? = null
        var movedToast: String? = null
        var archiveRequested = false

        renderScreen(
            state = HiringUiState(
                isLoading = false,
                stages = sampleStages,
                candidates = listOf(activeCandidate),
                selectedCandidate = activeCandidate,
                showMoveStageSheet = true,
            ),
            arabic = false,
            onMoveCandidateToStage = { _, target, msg ->
                movedTarget = target
                movedToast = msg
            },
            onRequestArchiveCandidate = { archiveRequested = true },
        )

        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("hir_candidate_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("hir_move_stage_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("hir_move_stage_option_interview").performScrollTo().performClick()
        assertEquals("interview", movedTarget)
        assertEquals("Candidate moved", movedToast)

        composeRule.onNodeWithTag("hir_archive_cta").performScrollTo().performClick()
        assertTrue(archiveRequested)
    }

    @Test
    fun poolCandidateDetailHidesMoveAndArchiveControls() {
        renderScreen(
            state = HiringUiState(
                isLoading = false,
                stages = sampleStages,
                candidates = listOf(poolCandidate),
                selectedCandidate = poolCandidate,
            ),
            arabic = false,
        )

        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("hir_candidate_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("hir_move_stage_cta").assertDoesNotExist()
        composeRule.onNodeWithTag("hir_archive_cta").assertDoesNotExist()
    }

    @Test
    fun archiveConfirmDialogConfirmsWithToastMessage() {
        var confirmedMsg: String? = null
        renderScreen(
            state = HiringUiState(
                isLoading = false,
                stages = sampleStages,
                candidates = listOf(activeCandidate),
                pendingArchiveCandidate = activeCandidate,
            ),
            arabic = false,
            onConfirmArchiveCandidate = { confirmedMsg = it },
        )

        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("hir_archive_confirm_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("hir_archive_reason_input").performTextInput("Position filled")
        composeRule.onNodeWithTag("hir_archive_confirm_yes").performClick()
        assertEquals("Candidate archived", confirmedMsg)
    }

    @Test
    fun rolesTabShowsSafeHttpsApplyLinkAndHidesUnsafeUrl() {
        var openedUrl: String? = null
        val safeRole = HiringRoleItem(
            id = "r-safe",
            title = "Android Lead",
            status = "open",
            department = "Engineering",
            city = "Cairo",
            vacancies = 2,
            applicantsCount = 15,
            inOfferCount = 1,
            filledCount = 0,
            publicApplyUrl = "https://thefive.space/apply/r-safe",
        )
        val unsafeRole = HiringRoleItem(
            id = "r-unsafe",
            title = "Finance Analyst",
            status = "paused",
            publicApplyUrl = "http://insecure.example.com/apply",
        )

        renderScreen(
            state = HiringUiState(
                isLoading = false,
                activeTab = HiringSectionTab.Roles,
                rolesLoaded = true,
                roles = listOf(safeRole, unsafeRole),
            ),
            arabic = false,
            onOpenExternalUrl = { openedUrl = it },
        )

        composeRule.onNodeWithTag("hir_role_r-safe").assertIsDisplayed()
        composeRule.onNodeWithTag("hir_role_open_r-safe").performScrollTo().performClick()
        assertEquals("https://thefive.space/apply/r-safe", openedUrl)
        composeRule.onNodeWithTag("hir_role_open_r-unsafe").assertDoesNotExist()
    }

    @Test
    fun interviewsTabRendersAndTriggersJoinCallback() {
        var openedMeeting: String? = null
        val interview = HiringInterviewItem(
            id = "int-1",
            candidateId = "c-1",
            candidateName = "Nadia Ali",
            roleTitle = "Mobile Engineer",
            scheduledAt = "2026-12-29 10:00",
            durationMinutes = 45,
            mode = "video",
            status = "scheduled",
            interviewerName = "Hana",
            meetingUrl = "https://meet.thefive.space/room-1",
        )
        renderScreen(
            state = HiringUiState(
                isLoading = false,
                activeTab = HiringSectionTab.Interviews,
                interviewsLoaded = true,
                interviews = listOf(interview),
            ),
            arabic = false,
            onOpenExternalUrl = { openedMeeting = it },
        )
        composeRule.onNodeWithTag("hir_interview_int-1").assertIsDisplayed()
        composeRule.onNodeWithTag("hir_interview_join_int-1").performScrollTo().performClick()
        assertEquals("https://meet.thefive.space/room-1", openedMeeting)
    }

    @Test
    fun linksTabRendersAndTriggersCopyAndOpenCallbacks() {
        var openedLink: String? = null
        var copiedLink: String? = null
        val link = HiringLinkItem(
            id = "lnk-1",
            roleTitle = "Mobile Engineer",
            label = "LinkedIn",
            url = "https://thefive.space/jobs/mobile",
            active = true,
            viewsCount = 240,
            applicationsCount = 18,
        )
        renderScreen(
            state = HiringUiState(
                isLoading = false,
                activeTab = HiringSectionTab.Links,
                linksLoaded = true,
                links = listOf(link),
            ),
            arabic = false,
            onOpenExternalUrl = { openedLink = it },
            onCopyLinkUrl = { copiedLink = it },
        )
        composeRule.onNodeWithTag("hir_link_lnk-1").assertIsDisplayed()
        composeRule.onNodeWithTag("hir_link_open_lnk-1").performScrollTo().performClick()
        assertEquals("https://thefive.space/jobs/mobile", openedLink)
        composeRule.onNodeWithTag("hir_link_copy_lnk-1").performScrollTo().performClick()
        assertEquals("https://thefive.space/jobs/mobile", copiedLink)
    }

    @Test
    fun archiveTabRendersInArabicRtlAndTriggersRestoreCallback() {
        var restoredId: String? = null
        val archived = activeCandidate.copy(archived = true)
        renderScreen(
            state = HiringUiState(
                isLoading = false,
                activeTab = HiringSectionTab.Archive,
                archiveLoaded = true,
                archivedCandidates = listOf(archived),
            ),
            arabic = true,
            onRestoreCandidate = { cand, _ -> restoredId = cand.id },
        )
        composeRule.onNodeWithTag("hir_archived_c-1").assertIsDisplayed()
        composeRule.onNodeWithTag("hir_restore_c-1").performScrollTo().performClick()
        assertEquals("c-1", restoredId)
    }

    @Test
    fun deniedStateShowsDeniedCardAndRequestAccessDialog() {
        renderScreen(
            state = HiringUiState(
                isLoading = false,
                isDenied = true,
                showRequestAccessDialog = true,
                grantorCount = 2,
            ),
            arabic = false,
        )

        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("hir_denied_card").assertIsDisplayed()
        composeRule.onNodeWithTag("request_access_dialog").assertIsDisplayed()
    }
}
