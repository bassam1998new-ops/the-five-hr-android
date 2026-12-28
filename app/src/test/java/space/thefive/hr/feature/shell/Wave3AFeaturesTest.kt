package space.thefive.hr.feature.shell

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
import space.thefive.hr.core.network.DinaArtifactItem
import space.thefive.hr.core.network.DinaAutomationItem
import space.thefive.hr.core.network.DinaLimitsData
import space.thefive.hr.core.network.HiringCandidateItem
import space.thefive.hr.core.network.HiringCandidateNoteItem
import space.thefive.hr.core.network.HiringStageItem
import space.thefive.hr.feature.dina.DinaScreen
import space.thefive.hr.feature.dina.DinaUiState
import space.thefive.hr.feature.hiring.HiringScreen
import space.thefive.hr.feature.hiring.HiringUiState
import space.thefive.hr.ui.components.LocalFiveHrDirection
import space.thefive.hr.ui.components.LocalFiveHrResources
import space.thefive.hr.ui.theme.TheFiveHrTheme
import java.util.Locale

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class Wave3AFeaturesTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun render(
        arabic: Boolean = false,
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

    @Test
    fun hiringHidesForbiddenAiMatchScoreAndSupportsAddCandidateAndCvNotes() {
        var addedName: String? = null
        var openedCv = false
        val candidate = HiringCandidateItem(
            id = "c-10",
            applicationId = "app-10",
            name = "Salma Adel",
            headline = "Backend Engineer",
            stageKey = "interview",
            stageLabel = "Interview",
            matchScore = 96,
        )
        val state = HiringUiState(
            isLoading = false,
            stages = listOf(HiringStageItem(key = "interview", label = "Interview")),
            candidates = listOf(candidate),
            selectedCandidate = candidate,
            candidateNotes = listOf(HiringCandidateNoteItem(id = "n1", body = "Strong SQL skills")),
            offerStatusText = "Draft",
            showAddCandidateDialog = false,
        )
        render {
            HiringScreen(
                state = state,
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
                onSubmitAddCandidate = { n, _, _ -> addedName = n },
                onOpenCandidateCv = { openedCv = true },
            )
        }

        // Strict prototype rule: No AI % match score ever rendered
        composeRule.onNodeWithText("96% match").assertDoesNotExist()
        composeRule.onNodeWithTag("hir_open_cv_cta").performScrollTo().performClick()
        assertTrue(openedCv)
        composeRule.onNodeWithText("Strong SQL skills").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun hiringAddCandidateDialogSubmitsNewCandidate() {
        var addedName: String? = null
        val state = HiringUiState(
            isLoading = false,
            showAddCandidateDialog = true,
        )
        render {
            HiringScreen(
                state = state,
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
                onSubmitAddCandidate = { n, _, _ -> addedName = n },
            )
        }

        composeRule.onNodeWithTag("hir_add_name").performTextInput("Tariq Mansour")
        composeRule.onNodeWithTag("hir_add_submit").performClick()
        assertEquals("Tariq Mansour", addedName)
    }

    @Test
    fun dinaShowsSlashPickerLimitsBannerAndAutomationsArtifactsTools() {
        var pickedPrefix: String? = null
        var ranAutoId: String? = null
        var ranAction: String? = null
        var openedArtifactId: String? = null
        val state = DinaUiState(
            limits = DinaLimitsData(dailyUsed = 18, dailyLimit = 20, dailyRemaining = 2),
            showToolsSheet = true,
            automations = listOf(
                DinaAutomationItem(id = "au-1", name = "Weekly attendance digest", state = "active", triggerKind = "schedule", canPause = true),
            ),
            canManageAutomations = true,
            artifacts = listOf(
                DinaArtifactItem(id = "ar-1", name = "December_Payroll_Summary.pdf", mediaKind = "pdf"),
            ),
        )
        render {
            DinaScreen(
                state = state,
                onBack = {},
                onInputChanged = {},
                onSendMessage = {},
                onStopStreaming = {},
                onConfirmProposal = {},
                onDeclineProposal = {},
                onOpenHistory = {},
                onDismissHistory = {},
                onSelectThread = {},
                onNewChat = {},
                onOpenSettings = {},
                onDismissSettings = {},
                onUpdateLanguage = {},
                onToggleTypingSound = {},
                onToggleSendVibration = {},
                onToggleMemoryEnabled = {},
                onDeleteMemory = {},
                onRequestResetPreferences = {},
                onDismissResetPreferences = {},
                onConfirmResetPreferences = {},
                onOpenRequestAccessDialog = {},
                onDismissRequestAccessDialog = {},
                onSubmitAccessRequest = {},
                onApplyQuickPrefix = { pickedPrefix = it },
                onRunAutomationAction = { id, act ->
                    ranAutoId = id
                    ranAction = act
                },
                onDownloadArtifact = { openedArtifactId = it },
            )
        }

        composeRule.onNodeWithTag("dina_limits_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("dina_tools_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("dina_auto_toggle_au-1").performClick()
        assertEquals("au-1", ranAutoId)
        assertEquals("pause", ranAction)
        composeRule.onNodeWithTag("dina_art_open_ar-1").performClick()
        assertEquals("ar-1", openedArtifactId)
    }
}
