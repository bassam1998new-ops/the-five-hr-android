package space.thefive.hr.feature.dina

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import android.view.SoundEffectConstants
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalView
import space.thefive.hr.ui.components.FiveTextRules
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import space.thefive.hr.ui.components.FiveProtoSearchBar
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import space.thefive.hr.R
import space.thefive.hr.core.network.DinaArtifactItem
import space.thefive.hr.core.network.DinaAutomationItem
import space.thefive.hr.core.network.DinaMemoryItem
import space.thefive.hr.core.network.DinaPreferencesData
import space.thefive.hr.core.network.DinaProposal
import space.thefive.hr.core.network.DinaThreadSummary
import space.thefive.hr.core.ui.RequestAccessDialog
import space.thefive.hr.ui.components.FiveGlyph
import space.thefive.hr.ui.components.FiveHrBottomSheet
import space.thefive.hr.ui.components.FiveHrDinaMark
import space.thefive.hr.ui.components.FiveHrIconButton
import space.thefive.hr.ui.components.FiveHrModalContent
import space.thefive.hr.ui.components.FiveProtoButtonVariant
import space.thefive.hr.ui.components.FiveProtoPillButton
import space.thefive.hr.ui.components.fiveHrLatinDigits
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrPalette
import space.thefive.hr.ui.theme.FiveHrSpacing
import space.thefive.hr.ui.theme.FiveHrTheme

/**
 * Slice 8 Dina AI Live SSE Chat, Cancel, History, Memory & Settings screen.
 *
 * Strictly uses Settings V85 light-only tokens (`FiveHrPalette`, `FiveHrTheme`),
 * `fiveHrStringResource` for EN LTR & AR RTL parity with Latin digits `0-9`,
 * no bubble on Dina assistant messages, single grouped composer border,
 * and strict AI-001 human-in-the-loop proposal confirmation protection.
 */
@Composable
fun DinaScreen(
    state: DinaUiState,
    onBack: () -> Unit,
    onInputChanged: (String) -> Unit,
    onSendMessage: (String?) -> Unit,
    onStopStreaming: () -> Unit,
    onConfirmProposal: (DinaProposal) -> Unit,
    onDeclineProposal: (DinaProposal) -> Unit,
    onOpenHistory: () -> Unit,
    onDismissHistory: () -> Unit,
    onSelectThread: (String) -> Unit,
    onNewChat: () -> Unit,
    onOpenSettings: () -> Unit,
    onDismissSettings: () -> Unit,
    onUpdateLanguage: (String) -> Unit,
    onToggleTypingSound: (Boolean) -> Unit,
    onToggleSendVibration: (Boolean) -> Unit,
    onToggleMemoryEnabled: (Boolean) -> Unit,
    onDeleteMemory: (String) -> Unit,
    onRequestResetPreferences: () -> Unit,
    onDismissResetPreferences: () -> Unit,
    onConfirmResetPreferences: () -> Unit,
    onOpenRequestAccessDialog: () -> Unit,
    onDismissRequestAccessDialog: () -> Unit,
    onSubmitAccessRequest: (String) -> Unit,
    onOpenTools: () -> Unit = {},
    onDismissTools: () -> Unit = {},
    onRunAutomationAction: (String, String) -> Unit = { _, _ -> },
    onDownloadArtifact: (String) -> Unit = {},
    onOpenArtifactUrl: (String) -> Unit = {},
    onArtifactUrlConsumed: () -> Unit = {},
    onApplyQuickPrefix: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    val haptics = LocalHapticFeedback.current
    val hostView = LocalView.current
    val listState = rememberLazyListState()

    LaunchedEffect(state.pendingArtifactUrl) {
        val url = state.pendingArtifactUrl ?: return@LaunchedEffect
        onOpenArtifactUrl(url)
        onArtifactUrlConsumed()
    }

    val lastTurnTextLen = state.turns.lastOrNull()?.text?.length ?: 0
    LaunchedEffect(state.turns.size, lastTurnTextLen) {
        if (state.turns.isNotEmpty()) {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            if (!listState.canScrollForward || lastVisible >= state.turns.lastIndex - 1) {
                listState.animateScrollToItem(state.turns.lastIndex)
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(FiveHrPalette.Page)
            .statusBarsPadding(),
    ) {
        // Top bar
        DinaTopBar(
            onBack = onBack,
            onOpenHistory = onOpenHistory,
            onOpenTools = onOpenTools,
            onNewChat = onNewChat,
            onOpenSettings = onOpenSettings,
        )

        // Message canvas or Welcome empty state
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 640.dp),
            ) {
                when {
                    state.isLoadingThread -> {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .testTag("dina_thread_loading"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(spacing.Space2),
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(24.dp),
                                    strokeWidth = 2.dp,
                                    color = FiveHrPalette.Brand,
                                )
                                Text(
                                    text = stringResource(R.string.dina_chat_loading_thread),
                                    style = textStyles.small,
                                    color = FiveHrPalette.TextQuiet,
                                )
                            }
                        }
                    }
                    state.turns.isEmpty() -> {
                        DinaWelcomeState(
                            onSelectStarter = { prompt -> onSendMessage(prompt) },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                        )
                    }
                    else -> {
                        val lastAssistantIndex = state.turns.indexOfLast { !it.isUser }
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .testTag("dina_message_list"),
                            contentPadding = PaddingValues(
                                horizontal = spacing.PageEdgePhone,
                                vertical = spacing.Space4,
                            ),
                            verticalArrangement = Arrangement.spacedBy(spacing.Space4),
                        ) {
                            itemsIndexed(
                                items = state.turns,
                                key = { _, turn -> turn.id },
                            ) { index, turn ->
                                if (turn.isUser) {
                                    DinaUserBubble(turn = turn)
                                } else {
                                    DinaAssistantTurn(
                                        turn = turn,
                                        showSuggestions = index == lastAssistantIndex &&
                                            turn.suggestions.isNotEmpty() &&
                                            !turn.streaming,
                                        confirmingProposalId = state.confirmingProposalId,
                                        savedProposalIds = state.savedProposalIds,
                                        onConfirmProposal = onConfirmProposal,
                                        onDeclineProposal = onDeclineProposal,
                                        onSelectSuggestion = { suggestion -> onSendMessage(suggestion) },
                                    )
                                }
                            }
                        }
                    }
                }

                // Inline denied banner
                if (state.isDenied) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = spacing.PageEdgePhone, vertical = spacing.Space1)
                            .testTag("dina_denied_banner"),
                        shape = RoundedCornerShape(12.dp),
                        color = FiveHrPalette.AttentionTint,
                        border = BorderStroke(1.dp, FiveHrPalette.AttentionInk.copy(alpha = 0.25f)),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = spacing.Space3, vertical = spacing.Space2),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
                        ) {
                            Text(
                                text = stringResource(R.string.dina_chat_denied_banner),
                                style = textStyles.smallBold,
                                color = FiveHrPalette.AttentionInk,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                onClick = onOpenRequestAccessDialog,
                                modifier = Modifier
                                    .heightIn(min = spacing.MinTouchTarget)
                                    .testTag("dina_request_access_cta"),
                            ) {
                                Text(
                                    text = stringResource(R.string.dina_chat_request_access),
                                    style = textStyles.buttonLabelDense,
                                    color = FiveHrPalette.Brand,
                                )
                            }
                        }
                    }
                }

                // Inline error banner
                val errorText = state.errorMessage
                if (!errorText.isNullOrBlank()) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = spacing.PageEdgePhone, vertical = spacing.Space1)
                            .semantics { liveRegion = LiveRegionMode.Polite }
                            .testTag("dina_error_banner"),
                        shape = RoundedCornerShape(12.dp),
                        color = FiveHrPalette.FailedTint,
                        border = BorderStroke(1.dp, FiveHrPalette.Failed.copy(alpha = 0.25f)),
                    ) {
                        Text(
                            text = errorText,
                            style = textStyles.smallBold,
                            color = FiveHrPalette.Failed,
                            modifier = Modifier.padding(horizontal = spacing.Space3, vertical = spacing.Space2),
                        )
                    }
                }
            }
        }

        // Limits banner when Dina credits/daily limit is reached or low
        val limits = state.limits
        if (limits != null && (limits.isDailyLimitReached || limits.isMonthlyLimitReached || (limits.dailyLimit != null && (limits.dailyRemaining ?: Int.MAX_VALUE) <= 5))) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = spacing.PageEdgePhone, vertical = 4.dp)
                    .testTag("dina_limits_banner"),
                shape = RoundedCornerShape(12.dp),
                color = if (limits.isDailyLimitReached || limits.isMonthlyLimitReached) {
                    FiveHrPalette.FailedTint
                } else {
                    FiveHrPalette.AttentionTint
                },
            ) {
                Text(
                    text = if (limits.isDailyLimitReached || limits.isMonthlyLimitReached) {
                        stringResource(R.string.v13_dina_limit_reached)
                    } else {
                        stringResource(
                            R.string.v13_dina_limit_remaining,
                            limits.dailyRemaining ?: 0,
                            limits.dailyLimit ?: 0,
                        )
                    },
                    style = textStyles.smallBold,
                    color = if (limits.isDailyLimitReached || limits.isMonthlyLimitReached) {
                        FiveHrPalette.Failed
                    } else {
                        FiveHrPalette.AttentionInk
                    },
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }

        // Prototype v13 `/` slash commands, `@` mention & Tools quick picker strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = spacing.PageEdgePhone, vertical = 4.dp)
                .testTag("dina_slash_picker"),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(onClick = onOpenTools)
                    .testTag("dina_tools_button"),
                shape = RoundedCornerShape(999.dp),
                color = FiveHrPalette.BrandTint,
                border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Brand.copy(alpha = 0.25f)),
            ) {
                Text(
                    text = stringResource(R.string.v13_dina_tools_title),
                    style = textStyles.smallBold,
                    color = FiveHrPalette.Brand,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
            val quickTokens = listOf(
                R.string.v13_dina_slash_leave to "slash_leave",
                R.string.v13_dina_slash_attendance to "slash_attendance",
                R.string.v13_dina_slash_payroll to "slash_payroll",
                R.string.v13_dina_slash_hiring to "slash_hiring",
                R.string.v13_dina_at_people to "at_people",
            )
            quickTokens.forEach { (labelRes, tag) ->
                val tokenText = stringResource(labelRes)
                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { onApplyQuickPrefix(tokenText) }
                        .testTag("dina_quick_$tag"),
                    shape = RoundedCornerShape(999.dp),
                    color = FiveHrPalette.Surface,
                    border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
                ) {
                    Text(
                        text = tokenText,
                        style = textStyles.smallBold,
                        color = FiveHrPalette.Brand,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }
        }

        // Pinned bottom composer
        DinaComposer(
            inputText = state.inputText,
            isStreaming = state.isStreaming,
            onInputChanged = onInputChanged,
            onSend = {
                if (state.preferences?.typingSound == true) {
                    hostView.playSoundEffect(SoundEffectConstants.CLICK)
                }
                if (state.preferences?.sendVibration == true) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                onSendMessage(null)
            },
            onStop = onStopStreaming,
        )
    }

    // History modal dialog
    if (state.showHistorySheet) {
        DinaHistoryDialog(
            threads = state.threads,
            isLoading = state.isLoadingHistory,
            errorMessage = state.historyError,
            onDismiss = onDismissHistory,
            onRetry = onOpenHistory,
            onSelectThread = onSelectThread,
            onNewChat = onNewChat,
        )
    }

    // Dina settings modal dialog
    if (state.showSettingsSheet) {
        DinaSettingsDialog(
            preferences = state.preferences,
            isLoading = state.isLoadingPreferences,
            isSaving = state.isSavingPreferences,
            errorMessage = state.preferencesError,
            onDismiss = onDismissSettings,
            onRetry = onOpenSettings,
            onUpdateLanguage = onUpdateLanguage,
            onToggleTypingSound = onToggleTypingSound,
            onToggleSendVibration = onToggleSendVibration,
            onToggleMemoryEnabled = onToggleMemoryEnabled,
            onDeleteMemory = onDeleteMemory,
            onRequestReset = onRequestResetPreferences,
        )
    }

    // Reset preferences confirmation dialog
    if (state.showResetConfirm) {
        AlertDialog(
            onDismissRequest = onDismissResetPreferences,
            containerColor = FiveHrPalette.Surface,
            modifier = Modifier.testTag("dina_reset_confirm_dialog"),
            title = {
                FiveHrModalContent {
                    Text(
                        text = stringResource(R.string.dina_chat_reset_confirm_title),
                        style = textStyles.sectionTitle,
                        color = FiveHrPalette.Ink,
                    )
                }
            },
            text = {
                FiveHrModalContent {
                    Text(
                        text = stringResource(R.string.dina_chat_reset_confirm_body),
                        style = textStyles.body,
                        color = FiveHrPalette.Text,
                    )
                }
            },
            confirmButton = {
                FiveHrModalContent {
                    TextButton(
                        onClick = onConfirmResetPreferences,
                        modifier = Modifier
                            .heightIn(min = spacing.MinTouchTarget)
                            .testTag("dina_reset_confirm"),
                    ) {
                        Text(
                            text = stringResource(R.string.dina_chat_reset_confirm_cta),
                            style = textStyles.buttonLabelDense,
                            color = FiveHrPalette.Failed,
                        )
                    }
                }
            },
            dismissButton = {
                FiveHrModalContent {
                    val cancelFocus = remember { FocusRequester() }
                    LaunchedEffect(cancelFocus) {
                        withFrameNanos { }
                        cancelFocus.requestFocus()
                    }
                    TextButton(
                        onClick = onDismissResetPreferences,
                        modifier = Modifier
                            .focusRequester(cancelFocus)
                            .heightIn(min = spacing.MinTouchTarget)
                            .testTag("dina_reset_cancel"),
                    ) {
                        Text(
                            text = stringResource(R.string.dina_chat_cancel),
                            style = textStyles.buttonLabelDense,
                            color = FiveHrPalette.Ink,
                        )
                    }
                }
            },
        )
    }

    // Automations & Artifacts modal dialog
    if (state.showToolsSheet) {
        DinaToolsDialog(
            isLoading = state.isLoadingTools,
            automations = state.automations,
            canManageAutomations = state.canManageAutomations,
            busyAutomationId = state.busyAutomationId,
            artifacts = state.artifacts,
            onRunAutomationAction = onRunAutomationAction,
            onDownloadArtifact = onDownloadArtifact,
            onDismiss = onDismissTools,
        )
    }

    // Shared RequestAccessDialog on 403
    if (state.showRequestAccessDialog) {
        RequestAccessDialog(
            sectionTitle = stringResource(R.string.dina_chat_title),
            grantorCount = state.grantorCount,
            isPending = state.accessRequestPending,
            isSubmitting = state.isSubmittingAccessRequest,
            onDismiss = onDismissRequestAccessDialog,
            onSubmit = onSubmitAccessRequest,
        )
    }
}

@Composable
private fun DinaTopBar(
    onBack: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenTools: () -> Unit = {},
    onNewChat: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    val historyCd = stringResource(R.string.dina_chat_history_cd)
    val toolsCd = stringResource(R.string.v13_dina_tools_cd)
    val newCd = stringResource(R.string.dina_chat_new_cd)
    val settingsCd = stringResource(R.string.dina_chat_settings_cd)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(FiveHrPalette.Surface),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = FiveHrSpacing.TopBarHeight)
                .padding(horizontal = spacing.Space2),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.Space1),
        ) {
            FiveHrIconButton(
                glyph = "back",
                description = stringResource(R.string.dina_chat_back),
                onClick = onBack,
                enabled = true,
                modifier = Modifier.testTag("dina_back"),
            )
            FiveHrDinaMark(
                size = FiveHrSpacing.DinaChat,
                modifier = Modifier.testTag("dina_portrait_badge"),
            )
            Text(
                text = stringResource(R.string.dina_chat_title),
                style = textStyles.itemTitle,
                color = FiveHrPalette.Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = spacing.Space2)
                    .testTag("dina_title"),
            )
            IconButton(
                onClick = onOpenHistory,
                modifier = Modifier
                    .size(spacing.MinTouchTarget)
                    .semantics { contentDescription = historyCd }
                    .testTag("dina_history_button"),
            ) {
                FiveGlyph("clock", Modifier.size(22.dp), FiveHrPalette.Ink)
            }
            IconButton(
                onClick = onNewChat,
                modifier = Modifier
                    .size(spacing.MinTouchTarget)
                    .semantics { contentDescription = newCd }
                    .testTag("dina_new_chat_button"),
            ) {
                DinaPlusGlyph(modifier = Modifier.size(22.dp), tint = FiveHrPalette.Ink)
            }
            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier
                    .size(spacing.MinTouchTarget)
                    .semantics { contentDescription = settingsCd }
                    .testTag("dina_settings_button"),
            ) {
                FiveGlyph("settings", Modifier.size(22.dp), FiveHrPalette.Ink)
            }
        }
        HorizontalDivider(color = FiveHrPalette.Line)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DinaWelcomeState(
    onSelectStarter: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    val starters = listOf(
        stringResource(R.string.dina_chat_starter_1),
        stringResource(R.string.dina_chat_starter_2),
        stringResource(R.string.dina_chat_starter_3),
    )

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = spacing.PageEdgePhone, vertical = spacing.Space6)
            .testTag("dina_welcome_state"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(spacing.Space4),
    ) {
        Spacer(modifier = Modifier.height(spacing.Space4))
        FiveHrDinaMark(
            size = 96.dp,
        )
        Text(
            text = stringResource(R.string.dina_chat_welcome_title),
            style = textStyles.sectionTitle,
            color = FiveHrPalette.Ink,
        )
        Text(
            text = stringResource(R.string.dina_chat_welcome_body),
            style = textStyles.body,
            color = FiveHrPalette.TextQuiet,
        )
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("dina_starter_chips"),
            horizontalArrangement = Arrangement.spacedBy(spacing.Space2, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(spacing.Space2),
        ) {
            starters.forEachIndexed { index, starter ->
                DinaSuggestionChip(
                    label = starter,
                    testTag = "dina_starter_chip_$index",
                    onClick = { onSelectStarter(starter) },
                )
            }
        }
    }
}

@Composable
private fun DinaUserBubble(turn: DinaChatTurn) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val bubbleMaxWidth = maxWidth * 0.75f
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.CenterEnd,
        ) {
            Surface(
                modifier = Modifier
                    .widthIn(max = bubbleMaxWidth)
                    .testTag("dina_turn_user_${turn.id}"),
                shape = FiveHrTheme.shapes.chatUserBubble,
                color = FiveHrPalette.BrandTint,
            ) {
                Text(
                    text = turn.text,
                    style = textStyles.body.copy(textDirection = TextDirection.Content),
                    color = FiveHrPalette.Ink,
                    modifier = Modifier.padding(
                        horizontal = spacing.Space4,
                        vertical = spacing.Space3,
                    ),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DinaAssistantTurn(
    turn: DinaChatTurn,
    showSuggestions: Boolean,
    confirmingProposalId: String?,
    savedProposalIds: Set<String>,
    onConfirmProposal: (DinaProposal) -> Unit,
    onDeclineProposal: (DinaProposal) -> Unit,
    onSelectSuggestion: (String) -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles

    // Dina answers sit directly on the page canvas without a bubble container.
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dina_turn_assistant_${turn.id}"),
        horizontalArrangement = Arrangement.spacedBy(spacing.Space3),
        verticalAlignment = Alignment.Top,
    ) {
        FiveHrDinaMark(
            size = FiveHrSpacing.DinaChat,
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(spacing.Space2),
        ) {
            if (turn.streaming && turn.text.isEmpty()) {
                Row(
                    modifier = Modifier
                        .padding(vertical = spacing.Space1)
                        .testTag("dina_thinking_indicator"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
                ) {
                    repeat(3) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(FiveHrPalette.Blue400),
                        )
                    }
                    Text(
                        text = stringResource(R.string.dina_chat_thinking),
                        style = textStyles.small,
                        color = FiveHrPalette.TextQuiet,
                    )
                }
            }

            if (turn.text.isNotEmpty()) {
                val clipboard = LocalClipboardManager.current
                var copied by remember(turn.id) { mutableStateOf(false) }
                var feedbackVote by remember(turn.id) { mutableStateOf<String?>(null) }
                val baseModifier = if (!turn.streaming) {
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                } else {
                    Modifier
                }
                Text(
                    text = formatDinaMarkdown(turn.text),
                    style = textStyles.body.copy(textDirection = TextDirection.Content),
                    color = FiveHrPalette.Ink,
                    modifier = baseModifier.testTag("dina_turn_text_${turn.id}"),
                )
                if (!turn.streaming) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dina_turn_actions_${turn.id}"),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(if (copied) R.string.v13_dina_copied else R.string.v13_dina_copy),
                            style = textStyles.smallBold,
                            color = FiveHrPalette.Brand,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    clipboard.setText(AnnotatedString(turn.text))
                                    copied = true
                                }
                                .padding(horizontal = 6.dp, vertical = 3.dp)
                                .testTag("dina_copy_${turn.id}"),
                        )
                        if (feedbackVote == null) {
                            Text(
                                text = stringResource(R.string.v13_dina_helpful),
                                style = textStyles.small,
                                color = FiveHrPalette.TextQuiet,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { feedbackVote = "up" }
                                    .padding(horizontal = 6.dp, vertical = 3.dp)
                                    .testTag("dina_vote_up_${turn.id}"),
                            )
                            Text(
                                text = stringResource(R.string.v13_dina_not_helpful),
                                style = textStyles.small,
                                color = FiveHrPalette.TextQuiet,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { feedbackVote = "down" }
                                    .padding(horizontal = 6.dp, vertical = 3.dp)
                                    .testTag("dina_vote_down_${turn.id}"),
                            )
                        } else {
                            Text(
                                text = stringResource(R.string.v13_dina_feedback_thanks),
                                style = textStyles.small,
                                color = FiveHrPalette.Done,
                                modifier = Modifier.testTag("dina_vote_done_${turn.id}"),
                            )
                        }
                    }
                }
            }

            val proposal = turn.proposal
            if (proposal != null) {
                DinaProposalCard(
                    proposal = proposal,
                    isConfirming = confirmingProposalId == proposal.id,
                    isSaved = proposal.id in savedProposalIds,
                    onConfirm = { onConfirmProposal(proposal) },
                    onDecline = { onDeclineProposal(proposal) },
                )
            }

            if (showSuggestions) {
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dina_reply_chips"),
                    horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
                    verticalArrangement = Arrangement.spacedBy(spacing.Space2),
                ) {
                    turn.suggestions.forEachIndexed { index, suggestion ->
                        DinaSuggestionChip(
                            label = suggestion,
                            testTag = "dina_reply_chip_$index",
                            onClick = { onSelectSuggestion(suggestion) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DinaProposalCard(
    proposal: DinaProposal,
    isConfirming: Boolean,
    isSaved: Boolean,
    onConfirm: () -> Unit,
    onDecline: () -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dina_proposal_card_${proposal.id}"),
        shape = RoundedCornerShape(16.dp),
        color = FiveHrPalette.Surface,
        shadowElevation = FiveHrTheme.elevation.Card,
        border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(spacing.Space4),
            verticalArrangement = Arrangement.spacedBy(spacing.Space3),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.dina_chat_proposal_heading),
                    style = textStyles.smallBold,
                    color = FiveHrPalette.TextQuiet,
                )
                if (isSaved) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(FiveHrPalette.DoneTint)
                            .padding(horizontal = spacing.Space2, vertical = 2.dp)
                            .testTag("dina_proposal_saved_${proposal.id}"),
                    ) {
                        Text(
                            text = stringResource(R.string.dina_chat_saved_badge),
                            style = textStyles.smallBold,
                            color = FiveHrPalette.OkInk,
                        )
                    }
                }
            }

            Text(
                text = proposal.title,
                style = textStyles.itemTitle,
                color = FiveHrPalette.Ink,
            )

            if (!proposal.beforeSummary.isNullOrBlank() || !proposal.afterSummary.isNullOrBlank()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = FiveHrPalette.Group,
                    border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(spacing.Space3),
                        verticalArrangement = Arrangement.spacedBy(spacing.Space2),
                    ) {
                        proposal.beforeSummary?.takeIf { it.isNotBlank() }?.let { before ->
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = stringResource(R.string.dina_chat_before),
                                    style = textStyles.smallBold,
                                    color = FiveHrPalette.TextQuiet,
                                )
                                Text(
                                    text = before,
                                    style = textStyles.small,
                                    color = FiveHrPalette.Ink,
                                )
                            }
                        }
                        proposal.afterSummary?.takeIf { it.isNotBlank() }?.let { after ->
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = stringResource(R.string.dina_chat_after),
                                    style = textStyles.smallBold,
                                    color = FiveHrPalette.Brand,
                                )
                                Text(
                                    text = after,
                                    style = textStyles.smallBold,
                                    color = FiveHrPalette.Ink,
                                )
                            }
                        }
                    }
                }
            }

            when {
                isSaved -> Unit
                proposal.isStale -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(FiveHrPalette.AttentionTint)
                            .padding(spacing.Space3)
                            .semantics { liveRegion = LiveRegionMode.Polite }
                            .testTag("dina_proposal_stale_${proposal.id}"),
                    ) {
                        Text(
                            text = stringResource(R.string.dina_chat_stale_notice),
                            style = textStyles.smallBold,
                            color = FiveHrPalette.AttentionInk,
                        )
                    }
                }
                else -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(spacing.Space2, Alignment.End),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedButton(
                            onClick = onDecline,
                            enabled = !isConfirming,
                            modifier = Modifier
                                .heightIn(min = spacing.MinTouchTarget)
                                .testTag("dina_proposal_decline_${proposal.id}"),
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.dina_chat_decline),
                                style = textStyles.buttonLabelDense,
                                color = FiveHrPalette.Failed,
                            )
                        }
                        Button(
                            onClick = onConfirm,
                            enabled = !isConfirming,
                            modifier = Modifier
                                .heightIn(min = spacing.MinTouchTarget)
                                .testTag("dina_proposal_confirm_${proposal.id}"),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = FiveHrPalette.Brand,
                                contentColor = FiveHrPalette.Surface,
                            ),
                        ) {
                            Text(
                                text = stringResource(R.string.dina_chat_confirm),
                                style = textStyles.buttonLabelDense,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DinaSuggestionChip(
    label: String,
    testTag: String,
    onClick: () -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    Surface(
        modifier = Modifier
            .heightIn(min = spacing.MinTouchTarget)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .testTag(testTag),
        shape = CircleShape,
        color = FiveHrPalette.Surface,
        border = BorderStroke(1.dp, FiveHrPalette.LineStrong),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = spacing.Space4, vertical = spacing.Space2),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = textStyles.buttonLabelDense,
                color = FiveHrPalette.Brand,
            )
        }
    }
}

@Composable
private fun DinaComposer(
    inputText: String,
    isStreaming: Boolean,
    onInputChanged: (String) -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    val sendCd = stringResource(R.string.dina_chat_send_cd)
    val stopCd = stringResource(R.string.dina_chat_stop_cd)
    val voicePrompt = stringResource(R.string.v13_dina_voice_prompt)
    val canSend = inputText.isNotBlank()
    val hasRegistry = LocalActivityResultRegistryOwner.current != null
    val voiceLauncher = if (hasRegistry) {
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.StartActivityForResult(),
        ) { result ->
            if (result.resultCode == Activity.RESULT_OK) {
                val spoken = result.data
                    ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                    ?.firstOrNull()
                    ?.trim()
                if (!spoken.isNullOrEmpty()) {
                    onInputChanged(if (inputText.isBlank()) spoken else "$inputText $spoken")
                }
            }
        }
    } else {
        null
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .imePadding()
            .navigationBarsPadding(),
        color = FiveHrPalette.Page,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.PageEdgePhone, vertical = spacing.Space2),
            contentAlignment = Alignment.Center,
        ) {
            // Single grouped outer border; inner TextField stays borderless.
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp)
                    .testTag("dina_composer_frame"),
                shape = RoundedCornerShape(16.dp),
                color = FiveHrPalette.Surface,
                border = BorderStroke(1.dp, FiveHrPalette.LineStrong),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = spacing.Space2,
                            end = spacing.Space1,
                            top = spacing.Space1,
                            bottom = spacing.Space1,
                        ),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
                ) {
                    TextField(
                        value = inputText,
                        onValueChange = onInputChanged,
                        placeholder = {
                            Text(
                                text = stringResource(R.string.dina_chat_input_hint),
                                style = textStyles.body,
                                color = FiveHrPalette.TextQuiet,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        minLines = 1,
                        maxLines = 6,
                        textStyle = textStyles.body.copy(
                            color = FiveHrPalette.Ink,
                            textDirection = TextDirection.Content,
                        ),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            disabledContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            disabledIndicatorColor = Color.Transparent,
                            cursorColor = FiveHrPalette.Brand,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dina_input_field"),
                    )

                    if (!isStreaming && inputText.isBlank() && voiceLauncher != null) {
                        IconButton(
                            onClick = {
                                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                    putExtra(RecognizerIntent.EXTRA_PROMPT, voicePrompt)
                                }
                                runCatching { voiceLauncher.launch(intent) }
                            },
                            modifier = Modifier
                                .size(spacing.MinTouchTarget)
                                .clip(CircleShape)
                                .testTag("dina_voice_button"),
                        ) {
                            FiveGlyph("mic", Modifier.size(18.dp), FiveHrPalette.Brand)
                        }
                    }

                    if (isStreaming) {
                        IconButton(
                            onClick = onStop,
                            modifier = Modifier
                                .size(spacing.MinTouchTarget)
                                .clip(CircleShape)
                                .background(FiveHrPalette.Ink)
                                .semantics { contentDescription = stopCd }
                                .testTag("dina_stop_button"),
                        ) {
                            DinaStopGlyph(
                                modifier = Modifier.size(18.dp),
                                tint = FiveHrPalette.Surface,
                            )
                        }
                    } else {
                        IconButton(
                            onClick = { if (canSend) onSend() },
                            enabled = canSend,
                            modifier = Modifier
                                .size(spacing.MinTouchTarget)
                                .clip(CircleShape)
                                .background(if (canSend) FiveHrPalette.Brand else FiveHrPalette.OffFill)
                                .semantics { contentDescription = sendCd }
                                .testTag("dina_send_button"),
                        ) {
                            DinaSendGlyph(
                                modifier = Modifier.size(20.dp),
                                tint = if (canSend) FiveHrPalette.Surface else FiveHrPalette.OffText,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DinaHistoryDialog(
    threads: List<DinaThreadSummary>,
    isLoading: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
    onSelectThread: (String) -> Unit,
    onNewChat: () -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    var historyQuery by remember { mutableStateOf("") }
    val filteredThreads = remember(threads, historyQuery) {
        val q = historyQuery.trim().lowercase()
        if (q.isEmpty()) threads else threads.filter { t ->
            t.title.lowercase().contains(q)
        }
    }

    FiveHrBottomSheet(
        title = stringResource(R.string.dina_chat_history_title),
        onDismiss = onDismiss,
        modifier = Modifier.testTag("dina_history_sheet"),
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
            ) {
                FiveProtoPillButton(
                    label = stringResource(R.string.dina_chat_close),
                    onClick = onDismiss,
                    variant = FiveProtoButtonVariant.MutedGrey,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("dina_history_close"),
                )
                FiveProtoPillButton(
                    label = stringResource(R.string.dina_chat_new_cd),
                    onClick = onNewChat,
                    variant = FiveProtoButtonVariant.PrimaryBlack,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("dina_history_new_chat"),
                )
            }
        },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(spacing.Space2),
        ) {
            when {
                isLoading -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = spacing.Space3)
                            .testTag("dina_history_loading"),
                        horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = FiveHrPalette.Brand,
                        )
                        Text(
                            text = stringResource(R.string.dina_chat_history_loading),
                            style = textStyles.body,
                            color = FiveHrPalette.TextQuiet,
                        )
                    }
                }
                errorMessage != null -> {
                    Column(
                        modifier = Modifier.testTag("dina_history_error"),
                        verticalArrangement = Arrangement.spacedBy(spacing.Space2),
                    ) {
                        Text(
                            text = errorMessage,
                            style = textStyles.smallBold,
                            color = FiveHrPalette.Failed,
                        )
                        FiveProtoPillButton(
                            label = stringResource(R.string.dina_chat_retry),
                            onClick = onRetry,
                            variant = FiveProtoButtonVariant.BrandBlue,
                        )
                    }
                }
                threads.isEmpty() -> {
                    Text(
                        text = stringResource(R.string.dina_chat_history_empty),
                        style = textStyles.body,
                        color = FiveHrPalette.TextQuiet,
                        modifier = Modifier.testTag("dina_history_empty"),
                    )
                }
                else -> {
                    if (threads.size > 2) {
                        FiveProtoSearchBar(
                            query = historyQuery,
                            onQueryChange = { historyQuery = it },
                            placeholder = stringResource(R.string.v13_dina_history_search),
                            clearDescription = stringResource(R.string.dina_chat_close),
                            inputTestTag = "dina_history_search",
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    filteredThreads.forEachIndexed { index, thread ->
                        if (index > 0) {
                            HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = spacing.RowMinHeight)
                                .clickable(role = Role.Button) { onSelectThread(thread.id) }
                                .padding(vertical = spacing.Space2)
                                .testTag("dina_thread_row_${thread.id}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = thread.title,
                                    style = textStyles.itemTitle,
                                    color = FiveHrPalette.Ink,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val isArabic = LocalLayoutDirection.current == LayoutDirection.Rtl
                                val metaParts = buildList {
                                    if (thread.messageCount > 0) {
                                        add(stringResource(R.string.dina_chat_thread_messages, thread.messageCount))
                                    }
                                    if (thread.updatedAt.isNotBlank()) {
                                        val friendly = FiveTextRules.formatShortWhen(
                                            raw = thread.updatedAt,
                                            isArabic = isArabic,
                                        )
                                        if (friendly.isNotBlank()) {
                                            add(fiveHrLatinDigits(friendly))
                                        }
                                    }
                                }
                                if (metaParts.isNotEmpty()) {
                                    Text(
                                        text = metaParts.joinToString(" • "),
                                        style = textStyles.small.copy(textDirection = TextDirection.Content),
                                        color = FiveHrPalette.TextQuiet,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            FiveGlyph("chevron", Modifier.size(18.dp), FiveHrPalette.TextQuiet)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DinaSettingsDialog(
    preferences: DinaPreferencesData?,
    isLoading: Boolean,
    isSaving: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
    onUpdateLanguage: (String) -> Unit,
    onToggleTypingSound: (Boolean) -> Unit,
    onToggleSendVibration: (Boolean) -> Unit,
    onToggleMemoryEnabled: (Boolean) -> Unit,
    onDeleteMemory: (String) -> Unit,
    onRequestReset: () -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    var pendingDeleteMemoryId by remember { mutableStateOf<String?>(null) }

    FiveHrBottomSheet(
        title = stringResource(R.string.dina_chat_settings_title),
        onDismiss = onDismiss,
        modifier = Modifier.testTag("dina_settings_sheet"),
        footer = {
            FiveProtoPillButton(
                label = stringResource(R.string.dina_chat_close),
                onClick = onDismiss,
                variant = FiveProtoButtonVariant.MutedGrey,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dina_settings_close"),
            )
        },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(spacing.Space3),
        ) {
            if (errorMessage != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(FiveHrPalette.FailedTint)
                        .padding(spacing.Space2)
                        .testTag("dina_settings_error"),
                ) {
                    Text(
                        text = errorMessage,
                        style = textStyles.smallBold,
                        color = FiveHrPalette.Failed,
                    )
                }
            }

            when {
                isLoading && preferences == null -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = spacing.Space3)
                            .testTag("dina_settings_loading"),
                        horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = FiveHrPalette.Brand,
                        )
                        Text(
                            text = stringResource(R.string.dina_chat_settings_loading),
                            style = textStyles.body,
                            color = FiveHrPalette.TextQuiet,
                        )
                    }
                }
                preferences == null -> {
                    FiveProtoPillButton(
                        label = stringResource(R.string.dina_chat_retry),
                        onClick = onRetry,
                        variant = FiveProtoButtonVariant.BrandBlue,
                    )
                }
                else -> {
                    // Preferences section
                    Text(
                        text = stringResource(R.string.dina_chat_pref_section),
                        style = textStyles.smallBold,
                        color = FiveHrPalette.TextQuiet,
                    )
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = FiveHrPalette.Group,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(spacing.Space3),
                            verticalArrangement = Arrangement.spacedBy(spacing.Space2),
                        ) {
                            Text(
                                text = stringResource(R.string.dina_chat_pref_language),
                                style = textStyles.smallBold,
                                color = FiveHrPalette.Ink,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(spacing.Space1),
                            ) {
                                LanguageOptionPill(
                                    label = stringResource(R.string.dina_chat_lang_auto),
                                    selected = preferences.language == "auto",
                                    enabled = !isSaving,
                                    testTag = "dina_settings_lang_auto",
                                    onClick = { onUpdateLanguage("auto") },
                                    modifier = Modifier.weight(1f),
                                )
                                LanguageOptionPill(
                                    label = stringResource(R.string.dina_chat_lang_en),
                                    selected = preferences.language == "en",
                                    enabled = !isSaving,
                                    testTag = "dina_settings_lang_en",
                                    onClick = { onUpdateLanguage("en") },
                                    modifier = Modifier.weight(1f),
                                )
                                LanguageOptionPill(
                                    label = stringResource(R.string.dina_chat_lang_ar),
                                    selected = preferences.language == "ar",
                                    enabled = !isSaving,
                                    testTag = "dina_settings_lang_ar",
                                    onClick = { onUpdateLanguage("ar") },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                            DinaSettingSwitchRow(
                                label = stringResource(R.string.dina_chat_pref_typing_sound),
                                checked = preferences.typingSound,
                                enabled = !isSaving,
                                testTag = "dina_settings_typing_sound",
                                onCheckedChange = onToggleTypingSound,
                            )
                            HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                            DinaSettingSwitchRow(
                                label = stringResource(R.string.dina_chat_pref_send_vibration),
                                checked = preferences.sendVibration,
                                enabled = !isSaving,
                                testTag = "dina_settings_send_vibration",
                                onCheckedChange = onToggleSendVibration,
                            )
                            HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                            DinaSettingSwitchRow(
                                label = stringResource(R.string.dina_chat_pref_memory_enabled),
                                checked = preferences.memoryEnabled,
                                enabled = !isSaving,
                                testTag = "dina_settings_memory_enabled",
                                onCheckedChange = onToggleMemoryEnabled,
                            )
                        }
                    }

                    // Permissions section
                    Text(
                        text = stringResource(R.string.dina_chat_perm_section),
                        style = textStyles.smallBold,
                        color = FiveHrPalette.TextQuiet,
                    )
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = FiveHrPalette.Group,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(spacing.Space3),
                            verticalArrangement = Arrangement.spacedBy(spacing.Space1),
                        ) {
                            Text(
                                text = stringResource(R.string.dina_chat_perm_note),
                                style = textStyles.small,
                                color = FiveHrPalette.Ink,
                            )
                            if (preferences.permissions.isNotEmpty()) {
                                Text(
                                    text = preferences.permissions.joinToString(" • "),
                                    style = textStyles.smallBold,
                                    color = FiveHrPalette.BrandInk,
                                )
                            }
                        }
                    }

                    // Saved memories section
                    Text(
                        text = stringResource(R.string.dina_chat_memories_section),
                        style = textStyles.smallBold,
                        color = FiveHrPalette.TextQuiet,
                    )
                    if (preferences.memories.isEmpty()) {
                        Text(
                            text = stringResource(R.string.dina_chat_memories_empty),
                            style = textStyles.small,
                            color = FiveHrPalette.TextQuiet,
                            modifier = Modifier.testTag("dina_memories_empty"),
                        )
                    } else {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = FiveHrPalette.Group,
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                preferences.memories.forEachIndexed { index, memory ->
                                    if (index > 0) {
                                        HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)
                                    }
                                    DinaMemoryRow(
                                        memory = memory,
                                        enabled = !isSaving,
                                        onDelete = { pendingDeleteMemoryId = memory.id },
                                    )
                                }
                            }
                        }
                    }

                    // Usage bar with Latin digits 0-9
                    Text(
                        text = stringResource(R.string.dina_chat_usage_section),
                        style = textStyles.smallBold,
                        color = FiveHrPalette.TextQuiet,
                    )
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dina_usage_card"),
                        shape = RoundedCornerShape(12.dp),
                        color = FiveHrPalette.Group,
                    ) {
                        val hasLimit = preferences.creditsLimit > 0
                        val ratio = if (hasLimit) {
                            (preferences.creditsUsed.toFloat() / preferences.creditsLimit.toFloat()).coerceIn(0f, 1f)
                        } else {
                            0f
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(spacing.Space3),
                            verticalArrangement = Arrangement.spacedBy(spacing.Space2),
                        ) {
                            Text(
                                text = if (hasLimit) {
                                    stringResource(
                                        R.string.dina_chat_usage_count,
                                        preferences.creditsUsed,
                                        preferences.creditsLimit,
                                    )
                                } else {
                                    stringResource(
                                        R.string.dina_chat_usage_count_no_limit,
                                        preferences.creditsUsed,
                                    )
                                },
                                style = textStyles.smallBold,
                                color = FiveHrPalette.Ink,
                                modifier = Modifier.testTag("dina_usage_text"),
                            )
                            if (hasLimit) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(CircleShape)
                                        .background(FiveHrPalette.BrandTint),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(ratio)
                                            .fillMaxHeight()
                                            .clip(CircleShape)
                                            .background(FiveHrPalette.Brand),
                                    )
                                }
                            }
                        }
                    }

                    // Quiet reset button
                    TextButton(
                        onClick = onRequestReset,
                        enabled = !isSaving,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = spacing.MinTouchTarget)
                            .testTag("dina_settings_reset_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.dina_chat_reset_button),
                            style = textStyles.buttonLabelDense,
                            color = FiveHrPalette.Failed,
                        )
                    }
                }
            }
        }
    }

    val targetMemoryId = pendingDeleteMemoryId
    if (targetMemoryId != null) {
        AlertDialog(
            onDismissRequest = { pendingDeleteMemoryId = null },
            containerColor = FiveHrPalette.Surface,
            modifier = Modifier.testTag("dina_memory_delete_dialog"),
            title = {
                Text(
                    text = stringResource(R.string.v13_dina_confirm_del_mem_title),
                    style = textStyles.sectionTitle,
                    color = FiveHrPalette.Ink,
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.v13_dina_confirm_del_mem_body),
                    style = textStyles.body,
                    color = FiveHrPalette.TextQuiet,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDeleteMemoryId = null
                        onDeleteMemory(targetMemoryId)
                    },
                    modifier = Modifier
                        .heightIn(min = spacing.MinTouchTarget)
                        .testTag("dina_memory_delete_confirm"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = FiveHrPalette.Failed,
                        contentColor = FiveHrPalette.Surface,
                    ),
                ) {
                    Text(
                        text = stringResource(R.string.dina_chat_memory_delete_cd),
                        style = textStyles.buttonLabelDense,
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingDeleteMemoryId = null },
                    modifier = Modifier.heightIn(min = spacing.MinTouchTarget),
                ) {
                    Text(
                        text = stringResource(R.string.dina_chat_close),
                        style = textStyles.buttonLabelDense,
                        color = FiveHrPalette.TextQuiet,
                    )
                }
            },
        )
    }
}

@Composable
private fun LanguageOptionPill(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    Box(
        modifier = modifier
            .heightIn(min = spacing.MinTouchTarget)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) FiveHrPalette.Brand else FiveHrPalette.Surface)
            .clickable(enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = spacing.Space2, vertical = spacing.Space1)
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = textStyles.smallBold,
            color = if (selected) FiveHrPalette.Surface else FiveHrPalette.Ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun DinaSettingSwitchRow(
    label: String,
    checked: Boolean,
    enabled: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = spacing.MinTouchTarget)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .padding(vertical = spacing.Space1)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
    ) {
        Text(
            text = label,
            style = textStyles.body,
            color = FiveHrPalette.Ink,
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
        )
    }
}

@Composable
private fun DinaMemoryRow(
    memory: DinaMemoryItem,
    enabled: Boolean,
    onDelete: () -> Unit,
) {
    val spacing = FiveHrTheme.spacing
    val textStyles = FiveHrTheme.textStyles
    val deleteCd = stringResource(R.string.dina_chat_memory_delete_cd)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = spacing.MinTouchTarget)
            .padding(horizontal = spacing.Space3, vertical = spacing.Space1)
            .testTag("dina_memory_row_${memory.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.Space2),
    ) {
        Text(
            text = memory.content,
            style = textStyles.small,
            color = FiveHrPalette.Ink,
            modifier = Modifier.weight(1f),
        )
        IconButton(
            onClick = onDelete,
            enabled = enabled,
            modifier = Modifier
                .size(spacing.MinTouchTarget)
                .semantics { contentDescription = deleteCd }
                .testTag("dina_memory_delete_${memory.id}"),
        ) {
            DinaCloseGlyph(
                modifier = Modifier.size(18.dp),
                tint = FiveHrPalette.Failed,
            )
        }
    }
}

@Composable
private fun DinaPlusGlyph(modifier: Modifier = Modifier, tint: Color) {
    Canvas(modifier) {
        val u = size.minDimension / 24f
        drawLine(tint, Offset(12f * u, 5f * u), Offset(12f * u, 19f * u), 2f * u, StrokeCap.Round)
        drawLine(tint, Offset(5f * u, 12f * u), Offset(19f * u, 12f * u), 2f * u, StrokeCap.Round)
    }
}

@Composable
private fun DinaCloseGlyph(modifier: Modifier = Modifier, tint: Color) {
    Canvas(modifier) {
        val u = size.minDimension / 24f
        drawLine(tint, Offset(6f * u, 6f * u), Offset(18f * u, 18f * u), 2f * u, StrokeCap.Round)
        drawLine(tint, Offset(18f * u, 6f * u), Offset(6f * u, 18f * u), 2f * u, StrokeCap.Round)
    }
}

@Composable
private fun DinaSendGlyph(modifier: Modifier = Modifier, tint: Color) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Canvas(modifier) {
        val u = size.minDimension / 24f
        scale(if (rtl) -1f else 1f, 1f) {
            drawLine(tint, Offset(5f * u, 12f * u), Offset(19f * u, 12f * u), 2.2f * u, StrokeCap.Round)
            drawLine(tint, Offset(13f * u, 6f * u), Offset(19f * u, 12f * u), 2.2f * u, StrokeCap.Round)
            drawLine(tint, Offset(13f * u, 18f * u), Offset(19f * u, 12f * u), 2.2f * u, StrokeCap.Round)
        }
    }
}

@Composable
private fun DinaStopGlyph(modifier: Modifier = Modifier, tint: Color) {
    Canvas(modifier) {
        val pad = size.minDimension * 0.22f
        val side = size.minDimension - pad * 2f
        drawRoundRect(
            color = tint,
            topLeft = Offset(pad, pad),
            size = Size(side, side),
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
        )
    }
}

@Composable
private fun DinaToolsDialog(
    isLoading: Boolean,
    automations: List<DinaAutomationItem>,
    canManageAutomations: Boolean,
    busyAutomationId: String?,
    artifacts: List<DinaArtifactItem>,
    onRunAutomationAction: (String, String) -> Unit,
    onDownloadArtifact: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val textStyles = FiveHrTheme.textStyles
    FiveHrBottomSheet(
        title = stringResource(R.string.v13_dina_tools_title),
        onDismiss = onDismiss,
        modifier = Modifier.testTag("dina_tools_dialog"),
        footer = {
            FiveProtoPillButton(
                label = stringResource(R.string.ppl_close),
                onClick = onDismiss,
                variant = FiveProtoButtonVariant.MutedGrey,
                modifier = Modifier.fillMaxWidth(),
            )
        },
    ) {
        if (isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = FiveHrPalette.Brand)
            }
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.v13_dina_automations_heading),
                    style = textStyles.smallBold,
                    color = FiveHrPalette.TextQuiet,
                )
                if (automations.isEmpty()) {
                    Text(
                        text = stringResource(R.string.v13_dina_automations_empty),
                        style = textStyles.small,
                        color = FiveHrPalette.TextQuiet,
                    )
                } else {
                    automations.forEach { auto ->
                        val isPaused = auto.state.equals("paused", ignoreCase = true)
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("dina_auto_${auto.id}"),
                            shape = RoundedCornerShape(12.dp),
                            color = FiveHrPalette.Page,
                            border = BorderStroke(FiveHrTheme.elevation.Hairline, FiveHrPalette.Line),
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = auto.name,
                                    style = textStyles.itemTitle,
                                    color = FiveHrPalette.Ink,
                                )
                                Text(
                                    text = "${auto.triggerKind} · ${auto.state}",
                                    style = textStyles.small,
                                    color = FiveHrPalette.TextQuiet,
                                )
                                if (canManageAutomations || auto.canPause) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = {
                                                onRunAutomationAction(
                                                    auto.id,
                                                    if (isPaused) "resume" else "pause",
                                                )
                                            },
                                            enabled = busyAutomationId == null,
                                            modifier = Modifier.testTag("dina_auto_toggle_${auto.id}"),
                                            shape = RoundedCornerShape(10.dp),
                                        ) {
                                            Text(
                                                text = stringResource(
                                                    if (isPaused) R.string.v13_dina_action_resume else R.string.v13_dina_action_pause,
                                                ),
                                                style = textStyles.smallBold,
                                                color = FiveHrPalette.Brand,
                                            )
                                        }
                                        OutlinedButton(
                                            onClick = { onRunAutomationAction(auto.id, "run_now") },
                                            enabled = busyAutomationId == null,
                                            modifier = Modifier.testTag("dina_auto_run_${auto.id}"),
                                            shape = RoundedCornerShape(10.dp),
                                        ) {
                                            Text(
                                                text = stringResource(R.string.v13_dina_action_run),
                                                style = textStyles.smallBold,
                                                color = FiveHrPalette.Ink,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = FiveHrPalette.LineRow, thickness = 1.dp)

                Text(
                    text = stringResource(R.string.v13_dina_artifacts_heading),
                    style = textStyles.smallBold,
                    color = FiveHrPalette.TextQuiet,
                )
                if (artifacts.isEmpty()) {
                    Text(
                        text = stringResource(R.string.v13_dina_artifacts_empty),
                        style = textStyles.small,
                        color = FiveHrPalette.TextQuiet,
                    )
                } else {
                    artifacts.forEach { art ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("dina_art_${art.id}"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = art.name,
                                    style = textStyles.smallBold,
                                    color = FiveHrPalette.Ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = art.mediaKind.ifBlank { art.mimeType },
                                    style = textStyles.small,
                                    color = FiveHrPalette.TextQuiet,
                                )
                            }
                            TextButton(
                                onClick = { onDownloadArtifact(art.id) },
                                modifier = Modifier.testTag("dina_art_open_${art.id}"),
                            ) {
                                Text(
                                    text = stringResource(R.string.v13_dina_download_artifact),
                                    style = textStyles.smallBold,
                                    color = FiveHrPalette.Brand,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Lightweight Compose Markdown renderer for Dina replies:
 * renders `###` headings, `- ` / `* ` bullet points, `**bold**`, `*italic*`, and `` `code` ``.
 */
internal fun formatDinaMarkdown(raw: String): AnnotatedString = buildAnnotatedString {
    val lines = raw.lines()
    lines.forEachIndexed { lineIdx, rawLine ->
        if (lineIdx > 0) append('\n')
        val trimmed = rawLine.trimStart()
        val isHeading = trimmed.startsWith("#")
        val content = when {
            trimmed.startsWith("### ") -> trimmed.removePrefix("### ")
            trimmed.startsWith("## ") -> trimmed.removePrefix("## ")
            trimmed.startsWith("# ") -> trimmed.removePrefix("# ")
            trimmed.startsWith("- ") -> "• " + trimmed.removePrefix("- ")
            trimmed.startsWith("* ") -> "• " + trimmed.removePrefix("* ")
            else -> rawLine
        }
        if (isHeading) {
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                appendInlineMarkdown(content)
            }
        } else {
            appendInlineMarkdown(content)
        }
    }
}

private fun AnnotatedString.Builder.appendInlineMarkdown(text: String) {
    var i = 0
    while (i < text.length) {
        when {
            text.startsWith("**", i) -> {
                val end = text.indexOf("**", i + 2)
                if (end > i + 2) {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                        append(text.substring(i + 2, end))
                    }
                    i = end + 2
                } else {
                    append(text[i])
                    i++
                }
            }
            text[i] == '`' -> {
                val end = text.indexOf('`', i + 1)
                if (end > i + 1) {
                    withStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            background = FiveHrPalette.ProtoMutedSurface,
                        ),
                    ) {
                        append(text.substring(i + 1, end))
                    }
                    i = end + 1
                } else {
                    append(text[i])
                    i++
                }
            }
            text[i] == '*' && !text.startsWith("**", i) -> {
                val end = text.indexOf('*', i + 1)
                if (end > i + 1) {
                    withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                        append(text.substring(i + 1, end))
                    }
                    i = end + 1
                } else {
                    append(text[i])
                    i++
                }
            }
            else -> {
                append(text[i])
                i++
            }
        }
    }
}
