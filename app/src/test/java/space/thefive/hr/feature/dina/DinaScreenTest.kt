package space.thefive.hr.feature.dina

import android.content.res.Configuration
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import space.thefive.hr.core.network.DinaMemoryItem
import space.thefive.hr.core.network.DinaPreferencesData
import space.thefive.hr.core.network.DinaProposal
import space.thefive.hr.core.network.DinaThreadSummary
import space.thefive.hr.ui.components.LocalFiveHrDirection
import space.thefive.hr.ui.components.LocalFiveHrResources
import space.thefive.hr.ui.theme.TheFiveHrTheme
import java.util.Locale

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class DinaScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun renderDinaContent(
        arabic: Boolean = false,
        content: @androidx.compose.runtime.Composable () -> Unit,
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
    fun rendersWelcomeStarterChipsAndSendsStarterOnTap() {
        var sentPrompt: String? = null
        renderDinaContent(arabic = false) {
            DinaScreen(
                state = DinaUiState(),
                onBack = {},
                onInputChanged = {},
                onSendMessage = { sentPrompt = it },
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
            )
        }

        composeRule.onNodeWithTag("dina_title").assertIsDisplayed()
        composeRule.onNodeWithTag("dina_portrait_badge").assertIsDisplayed()
        composeRule.onNodeWithTag("dina_welcome_state").assertIsDisplayed()
        composeRule.onNodeWithTag("dina_starter_chip_0").assertIsDisplayed().performClick()
        assertEquals("Who is on leave this week?", sentPrompt)
        composeRule.onNodeWithTag("dina_send_button").assertIsDisplayed()
    }

    @Test
    fun rendersStreamingThinkingIndicatorAndStopButton() {
        var stopped = false
        val state = DinaUiState(
            isStreaming = true,
            activeRunId = "r-1",
            turns = listOf(
                DinaChatTurn(id = "u-1", isUser = true, text = "Who is late?"),
                DinaChatTurn(id = "a-1", isUser = false, text = "", streaming = true),
            ),
        )
        renderDinaContent(arabic = false) {
            DinaScreen(
                state = state,
                onBack = {},
                onInputChanged = {},
                onSendMessage = {},
                onStopStreaming = { stopped = true },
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
            )
        }

        composeRule.onNodeWithTag("dina_turn_user_u-1").assertIsDisplayed()
        composeRule.onNodeWithTag("dina_thinking_indicator").assertIsDisplayed()
        composeRule.onNodeWithTag("dina_stop_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("dina_send_button").assertDoesNotExist()
        assertTrue(stopped)
    }

    @Test
    fun rendersProposalCardSavedStateAndStaleStateHidingConfirm() {
        val liveProposal = DinaProposal(
            id = "p-live",
            kind = "dina",
            title = "Adjust shift start",
            beforeSummary = "09:00",
            afterSummary = "10:00",
            isStale = false,
        )
        val savedProposal = DinaProposal(
            id = "p-saved",
            kind = "dina",
            title = "Approved leave sync",
            isStale = false,
        )
        val staleProposal = DinaProposal(
            id = "p-stale",
            kind = "dina",
            title = "Outdated payroll adjustment",
            isStale = true,
        )

        var confirmedId: String? = null
        val state = DinaUiState(
            savedProposalIds = setOf("p-saved"),
            turns = listOf(
                DinaChatTurn(id = "u-1", isUser = true, text = "Check proposals"),
                DinaChatTurn(id = "a-1", isUser = false, text = "Live one", proposal = liveProposal),
                DinaChatTurn(id = "a-2", isUser = false, text = "Saved one", proposal = savedProposal),
                DinaChatTurn(
                    id = "a-3",
                    isUser = false,
                    text = "Stale one",
                    proposal = staleProposal,
                    suggestions = listOf("Show latest"),
                ),
            ),
        )

        renderDinaContent(arabic = false) {
            DinaScreen(
                state = state,
                onBack = {},
                onInputChanged = {},
                onSendMessage = {},
                onStopStreaming = {},
                onConfirmProposal = { confirmedId = it.id },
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
            )
        }

        composeRule.onNodeWithTag("dina_message_list").performScrollToNode(hasTestTag("dina_turn_assistant_a-1"))
        composeRule.onNodeWithTag("dina_proposal_card_p-live").assertIsDisplayed()
        composeRule.onNodeWithTag("dina_proposal_confirm_p-live").assertIsDisplayed().performClick()
        assertEquals("p-live", confirmedId)

        composeRule.onNodeWithTag("dina_message_list").performScrollToNode(hasTestTag("dina_turn_assistant_a-2"))
        composeRule.onNodeWithTag("dina_proposal_saved_p-saved").assertIsDisplayed()
        composeRule.onNodeWithTag("dina_proposal_confirm_p-saved").assertDoesNotExist()

        composeRule.onNodeWithTag("dina_message_list").performScrollToNode(hasTestTag("dina_turn_assistant_a-3"))
        composeRule.onNodeWithTag("dina_proposal_stale_p-stale").assertIsDisplayed()
        composeRule.onNodeWithTag("dina_proposal_confirm_p-stale").assertDoesNotExist()
        composeRule.onNodeWithTag("dina_proposal_decline_p-stale").assertDoesNotExist()
        composeRule.onNodeWithTag("dina_reply_chip_0").assertIsDisplayed()
    }

    @Test
    fun rendersHistoryModalInArabicRtl() {
        var selectedThread: String? = null
        val historyState = DinaUiState(
            showHistorySheet = true,
            threads = listOf(
                DinaThreadSummary(id = "th-1", title = "ملخص الإجازات", updatedAt = "2026-12-26", messageCount = 4),
            ),
        )
        renderDinaContent(arabic = true) {
            DinaScreen(
                state = historyState,
                onBack = {},
                onInputChanged = {},
                onSendMessage = {},
                onStopStreaming = {},
                onConfirmProposal = {},
                onDeclineProposal = {},
                onOpenHistory = {},
                onDismissHistory = {},
                onSelectThread = { selectedThread = it },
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
            )
        }
        composeRule.mainClock.advanceTimeBy(500)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dina_history_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("dina_thread_row_th-1").assertIsDisplayed().performClick()
        assertEquals("th-1", selectedThread)
    }

    @Test
    fun rendersSettingsAndResetConfirmModalsInArabicRtlWithLatinDigits() {
        var deletedMemory: String? = null
        var toggledTyping: Boolean? = null

        renderDinaContent(arabic = true) {
            var state by remember {
                mutableStateOf(
                    DinaUiState(
                        showSettingsSheet = true,
                        showResetConfirm = true,
                        preferences = DinaPreferencesData(
                            language = "ar",
                            typingSound = false,
                            sendVibration = true,
                            memoryEnabled = true,
                            creditsUsed = 120,
                            creditsLimit = 500,
                            memories = listOf(DinaMemoryItem(id = "m-1", content = "تفضيل العمل الصباحي")),
                            permissions = listOf("leave.read"),
                            version = 2,
                        ),
                    ),
                )
            }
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
                onToggleTypingSound = { toggledTyping = it },
                onToggleSendVibration = {},
                onToggleMemoryEnabled = {},
                onDeleteMemory = { deletedMemory = it },
                onRequestResetPreferences = { state = state.copy(showResetConfirm = true) },
                onDismissResetPreferences = { state = state.copy(showResetConfirm = false) },
                onConfirmResetPreferences = {},
                onOpenRequestAccessDialog = {},
                onDismissRequestAccessDialog = {},
                onSubmitAccessRequest = {},
            )
        }

        composeRule.mainClock.advanceTimeBy(500)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dina_reset_confirm_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("dina_reset_cancel").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("dina_settings_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("dina_settings_typing_sound").performScrollTo().performClick()
        assertEquals(true, toggledTyping)
        composeRule.onNodeWithTag("dina_memory_delete_m-1").performScrollTo().performClick()
        assertEquals(null, deletedMemory)
        composeRule.onNodeWithTag("dina_memory_delete_confirm").assertIsDisplayed().performClick()
        assertEquals("m-1", deletedMemory)
        composeRule.onNodeWithTag("dina_usage_text").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("dina_usage_text").assertTextEquals("120 / 500 رصيد")
    }
}
