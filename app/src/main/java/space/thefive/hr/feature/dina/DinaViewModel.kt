package space.thefive.hr.feature.dina

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import space.thefive.hr.core.network.ApiResult
import space.thefive.hr.core.network.ApiV1Client
import space.thefive.hr.core.network.ApprovalDecisionRequest
import space.thefive.hr.core.network.CreateAccessRequestBody
import space.thefive.hr.core.network.DinaArtifactItem
import space.thefive.hr.core.network.DinaAutomationItem
import space.thefive.hr.core.network.DinaLimitsData
import space.thefive.hr.core.network.DinaPreferencesData
import space.thefive.hr.core.network.DinaProposal
import space.thefive.hr.core.network.DinaSseClient
import space.thefive.hr.core.network.DinaStreamEvent
import space.thefive.hr.core.network.DinaStreamRequest
import space.thefive.hr.core.network.DinaThreadSummary
import space.thefive.hr.core.network.UpdateDinaPreferencesRequest
import space.thefive.hr.core.network.isSafeDownloadUrl
import space.thefive.hr.core.settings.LocalePreferencesStore
import space.thefive.hr.core.ui.UndoClass
import space.thefive.hr.core.ui.UndoController
import java.util.UUID

/**
 * Single rendered chat turn in [DinaScreen].
 */
data class DinaChatTurn(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val streaming: Boolean = false,
    val proposal: DinaProposal? = null,
    val suggestions: List<String> = emptyList(),
)

/**
 * Immutable UI state for Slice 8 Dina AI Live SSE Chat, History, Memory & Settings.
 */
data class DinaUiState(
    // Active chat
    val chatId: String? = null,
    val activeRunId: String? = null,
    val turns: List<DinaChatTurn> = emptyList(),
    val inputText: String = "",
    val isStreaming: Boolean = false,
    val isLoadingThread: Boolean = false,
    val errorMessage: String? = null,
    val errorCode: String? = null,
    val isDenied: Boolean = false,
    val showRequestAccessDialog: Boolean = false,
    val grantorCount: Int = 0,
    val accessRequestPending: Boolean = false,
    val isSubmittingAccessRequest: Boolean = false,
    // History
    val showHistorySheet: Boolean = false,
    val threads: List<DinaThreadSummary> = emptyList(),
    val isLoadingHistory: Boolean = false,
    val historyError: String? = null,
    // Settings
    val showSettingsSheet: Boolean = false,
    val preferences: DinaPreferencesData? = null,
    val isLoadingPreferences: Boolean = false,
    val isSavingPreferences: Boolean = false,
    val preferencesError: String? = null,
    val showResetConfirm: Boolean = false,
    // Proposal confirmations
    val confirmingProposalId: String? = null,
    val savedProposalIds: Set<String> = emptySet(),
    // Wave 3A: Limits, Automations, Artifacts
    val limits: DinaLimitsData? = null,
    val showToolsSheet: Boolean = false,
    val isLoadingTools: Boolean = false,
    val automations: List<DinaAutomationItem> = emptyList(),
    val canManageAutomations: Boolean = false,
    val busyAutomationId: String? = null,
    val artifacts: List<DinaArtifactItem> = emptyList(),
    val pendingArtifactUrl: String? = null,
) {
    companion object {
        const val DINA_MESSAGE_MAX = 4000
    }
}

/**
 * State holder for Slice 8 Dina AI chat, SSE streaming, cancellation, thread history,
 * memory management, settings preferences, and human-in-the-loop proposal confirmations.
 */
class DinaViewModel(
    private val apiClient: ApiV1Client,
    private val dinaSseClient: DinaSseClient,
    private val localePreferences: LocalePreferencesStore? = null,
    private val undoController: UndoController? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow(DinaUiState())
    val uiState: StateFlow<DinaUiState> = _uiState.asStateFlow()

    private var streamJob: Job? = null
    private var threadLoadJob: Job? = null

    fun onInputChanged(value: String) {
        val capped = value.take(DinaUiState.DINA_MESSAGE_MAX)
        _uiState.update { it.copy(inputText = capped) }
    }

    fun sendMessage(overrideText: String? = null) {
        val current = _uiState.value
        if (current.isStreaming) return
        val trimmed = (overrideText ?: current.inputText).trim()
        if (trimmed.isEmpty()) return

        val text = trimmed.take(DinaUiState.DINA_MESSAGE_MAX)
        val userTurnId = "user-${UUID.randomUUID()}"
        val assistantTurnId = "dina-${UUID.randomUUID()}"
        val requestKey = UUID.randomUUID().toString()
        val activeChatId = current.chatId

        streamJob?.cancel()
        streamJob = null

        _uiState.update { state ->
            state.copy(
                turns = state.turns +
                    DinaChatTurn(id = userTurnId, isUser = true, text = text) +
                    DinaChatTurn(id = assistantTurnId, isUser = false, text = "", streaming = true),
                inputText = if (overrideText == null) "" else state.inputText,
                isStreaming = true,
                activeRunId = null,
                errorMessage = null,
                errorCode = null,
                isDenied = false,
            )
        }

        streamJob = viewModelScope.launch {
            val locale = resolveLocale()
            val request = DinaStreamRequest(
                text = text,
                chatId = activeChatId,
                requestKey = requestKey,
                locale = locale,
            )
            try {
                dinaSseClient.streamChat(
                    request = request,
                    idempotencyKey = requestKey,
                ).collect { event ->
                    handleStreamEvent(assistantTurnId = assistantTurnId, event = event)
                }
                finalizeTurnIfStillStreaming(assistantTurnId)
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _uiState.update { state ->
                    state.copy(
                        isStreaming = false,
                        activeRunId = null,
                        errorCode = "stream_error",
                        errorMessage = t.message ?: "stream_error",
                        turns = state.turns.map { turn ->
                            if (turn.id == assistantTurnId) turn.copy(streaming = false) else turn
                        },
                    )
                }
            }
        }
    }

    private fun handleStreamEvent(assistantTurnId: String, event: DinaStreamEvent) {
        when (event) {
            is DinaStreamEvent.Metadata -> {
                _uiState.update { state ->
                    state.copy(
                        chatId = event.chatId?.takeIf { it.isNotBlank() } ?: state.chatId,
                        activeRunId = event.runId?.takeIf { it.isNotBlank() } ?: state.activeRunId,
                    )
                }
            }
            is DinaStreamEvent.Delta -> {
                _uiState.update { state ->
                    state.copy(
                        turns = state.turns.map { turn ->
                            if (turn.id == assistantTurnId) {
                                turn.copy(text = turn.text + event.text)
                            } else {
                                turn
                            }
                        },
                    )
                }
            }
            is DinaStreamEvent.Retract -> {
                _uiState.update { state ->
                    state.copy(
                        turns = state.turns.map { turn ->
                            if (turn.id == assistantTurnId) {
                                turn.copy(text = event.text)
                            } else {
                                turn
                            }
                        },
                    )
                }
            }
            is DinaStreamEvent.Proposal -> {
                _uiState.update { state ->
                    state.copy(
                        turns = state.turns.map { turn ->
                            if (turn.id == assistantTurnId) {
                                turn.copy(proposal = event.proposal)
                            } else {
                                turn
                            }
                        },
                    )
                }
            }
            is DinaStreamEvent.Suggestions -> {
                _uiState.update { state ->
                    state.copy(
                        turns = state.turns.map { turn ->
                            if (turn.id == assistantTurnId) {
                                turn.copy(suggestions = event.items)
                            } else {
                                turn
                            }
                        },
                    )
                }
            }
            is DinaStreamEvent.Finished -> {
                _uiState.update { state ->
                    state.copy(
                        chatId = event.chatId?.takeIf { it.isNotBlank() } ?: state.chatId,
                        activeRunId = null,
                        isStreaming = false,
                        turns = state.turns.map { turn ->
                            if (turn.id == assistantTurnId) turn.copy(streaming = false) else turn
                        },
                    )
                }
            }
            is DinaStreamEvent.Failed -> {
                val denied = event.statusCode == HTTP_FORBIDDEN ||
                    event.code.equals("forbidden", ignoreCase = true)
                _uiState.update { state ->
                    state.copy(
                        activeRunId = null,
                        isStreaming = false,
                        isDenied = if (denied) true else state.isDenied,
                        showRequestAccessDialog = if (denied) true else state.showRequestAccessDialog,
                        errorCode = event.code,
                        errorMessage = event.message ?: event.code,
                        turns = state.turns.map { turn ->
                            if (turn.id == assistantTurnId) turn.copy(streaming = false) else turn
                        },
                    )
                }
            }
        }
    }

    private fun finalizeTurnIfStillStreaming(assistantTurnId: String) {
        _uiState.update { state ->
            val targetStillStreaming = state.turns.any { it.id == assistantTurnId && it.streaming }
            if (!state.isStreaming && !targetStillStreaming) {
                state
            } else {
                state.copy(
                    isStreaming = false,
                    activeRunId = null,
                    turns = state.turns.map { turn ->
                        if (turn.id == assistantTurnId) turn.copy(streaming = false) else turn
                    },
                )
            }
        }
    }

    fun stopStreaming() {
        val runId = _uiState.value.activeRunId
        streamJob?.cancel()
        streamJob = null
        _uiState.update { state ->
            state.copy(
                isStreaming = false,
                activeRunId = null,
                turns = state.turns.map { turn ->
                    if (turn.streaming) turn.copy(streaming = false) else turn
                },
            )
        }
        if (!runId.isNullOrBlank()) {
            viewModelScope.launch {
                withTimeoutOrNull(CANCEL_TIMEOUT_MS) {
                    apiClient.cancelDinaRun(
                        runId = runId,
                        idempotencyKey = UUID.randomUUID().toString(),
                    )
                }
            }
        }
    }

    fun confirmProposal(
        proposal: DinaProposal,
        savedMessage: String = "Saved",
        idempotencyKey: String = UUID.randomUUID().toString(),
    ) {
        decideProposal(
            proposal = proposal,
            decision = "confirmed",
            savedMessage = savedMessage,
            idempotencyKey = idempotencyKey,
        )
    }

    fun declineProposal(
        proposal: DinaProposal,
        savedMessage: String = "Saved",
        idempotencyKey: String = UUID.randomUUID().toString(),
    ) {
        decideProposal(
            proposal = proposal,
            decision = "declined",
            savedMessage = savedMessage,
            idempotencyKey = idempotencyKey,
        )
    }

    private fun decideProposal(
        proposal: DinaProposal,
        decision: String,
        savedMessage: String,
        idempotencyKey: String,
    ) {
        val current = _uiState.value
        if (proposal.isStale) return
        if (proposal.id in current.savedProposalIds) return
        if (current.confirmingProposalId != null) return

        _uiState.update {
            it.copy(
                confirmingProposalId = proposal.id,
                errorMessage = null,
                errorCode = null,
            )
        }

        viewModelScope.launch {
            val result = apiClient.decideApproval(
                kind = proposal.kind,
                id = proposal.id,
                request = ApprovalDecisionRequest(decision = decision),
                idempotencyKey = idempotencyKey,
            )
            when (result) {
                is ApiResult.Success -> {
                    _uiState.update { state ->
                        state.copy(
                            confirmingProposalId = null,
                            savedProposalIds = state.savedProposalIds + proposal.id,
                            errorMessage = null,
                            errorCode = null,
                        )
                    }
                    undoController?.show(
                        message = savedMessage,
                        undoClass = UndoClass.IRREVERSIBLE,
                    )
                }
                is ApiResult.Failure -> {
                    when (result.statusCode) {
                        HTTP_CONFLICT -> {
                            _uiState.update { state ->
                                state.copy(
                                    confirmingProposalId = null,
                                    errorCode = result.code,
                                    errorMessage = result.message,
                                    turns = state.turns.map { turn ->
                                        val existing = turn.proposal
                                        if (existing != null && existing.id == proposal.id) {
                                            turn.copy(proposal = existing.copy(isStale = true))
                                        } else {
                                            turn
                                        }
                                    },
                                )
                            }
                        }
                        HTTP_FORBIDDEN -> {
                            _uiState.update { state ->
                                state.copy(
                                    confirmingProposalId = null,
                                    isDenied = true,
                                    showRequestAccessDialog = true,
                                    errorCode = result.code,
                                    errorMessage = result.message,
                                )
                            }
                        }
                        else -> {
                            _uiState.update { state ->
                                state.copy(
                                    confirmingProposalId = null,
                                    errorCode = result.code,
                                    errorMessage = result.message,
                                )
                            }
                        }
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update { state ->
                        state.copy(
                            confirmingProposalId = null,
                            errorCode = "network_error",
                            errorMessage = result.message,
                        )
                    }
                }
            }
        }
    }

    fun openHistory() {
        _uiState.update {
            it.copy(
                showHistorySheet = true,
                isLoadingHistory = true,
                historyError = null,
            )
        }
        viewModelScope.launch {
            when (val result = apiClient.fetchDinaThreads()) {
                is ApiResult.Success -> {
                    _uiState.update { state ->
                        state.copy(
                            threads = result.data.threads,
                            isLoadingHistory = false,
                            historyError = null,
                        )
                    }
                }
                is ApiResult.Failure -> {
                    if (result.statusCode == HTTP_FORBIDDEN) {
                        _uiState.update { state ->
                            state.copy(
                                showHistorySheet = false,
                                isLoadingHistory = false,
                                isDenied = true,
                                showRequestAccessDialog = true,
                            )
                        }
                    } else {
                        _uiState.update { state ->
                            state.copy(
                                isLoadingHistory = false,
                                historyError = result.message,
                            )
                        }
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update { state ->
                        state.copy(
                            isLoadingHistory = false,
                            historyError = result.message,
                        )
                    }
                }
            }
        }
    }

    fun dismissHistory() {
        _uiState.update { it.copy(showHistorySheet = false) }
    }

    fun selectThread(threadId: String) {
        streamJob?.cancel()
        streamJob = null
        threadLoadJob?.cancel()

        _uiState.update { state ->
            state.copy(
                showHistorySheet = false,
                isStreaming = false,
                activeRunId = null,
                isLoadingThread = true,
                errorMessage = null,
                errorCode = null,
                turns = state.turns.map { turn ->
                    if (turn.streaming) turn.copy(streaming = false) else turn
                },
            )
        }

        threadLoadJob = viewModelScope.launch {
            when (val result = apiClient.fetchDinaThread(threadId)) {
                is ApiResult.Success -> {
                    val detail = result.data
                    val mappedTurns = detail.messages.mapIndexed { index, msg ->
                        DinaChatTurn(
                            id = msg.id.ifBlank { "msg-$index" },
                            isUser = msg.role.equals("user", ignoreCase = true),
                            text = msg.text,
                            streaming = false,
                            proposal = msg.proposal,
                            suggestions = msg.suggestions,
                        )
                    }
                    _uiState.update { state ->
                        state.copy(
                            chatId = detail.chatId,
                            turns = mappedTurns,
                            isLoadingThread = false,
                            errorMessage = null,
                            errorCode = null,
                        )
                    }
                }
                is ApiResult.Failure -> {
                    if (result.statusCode == HTTP_FORBIDDEN) {
                        _uiState.update { state ->
                            state.copy(
                                isLoadingThread = false,
                                isDenied = true,
                                showRequestAccessDialog = true,
                            )
                        }
                    } else {
                        _uiState.update { state ->
                            state.copy(
                                isLoadingThread = false,
                                errorCode = result.code,
                                errorMessage = result.message,
                            )
                        }
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update { state ->
                        state.copy(
                            isLoadingThread = false,
                            errorCode = "network_error",
                            errorMessage = result.message,
                        )
                    }
                }
            }
        }
    }

    fun startNewChat() {
        streamJob?.cancel()
        streamJob = null
        threadLoadJob?.cancel()
        threadLoadJob = null
        _uiState.update { state ->
            state.copy(
                chatId = null,
                activeRunId = null,
                turns = emptyList(),
                isStreaming = false,
                isLoadingThread = false,
                errorMessage = null,
                errorCode = null,
                showHistorySheet = false,
            )
        }
    }

    fun openSettings() {
        _uiState.update {
            it.copy(
                showSettingsSheet = true,
                isLoadingPreferences = true,
                preferencesError = null,
            )
        }
        viewModelScope.launch {
            when (val result = apiClient.fetchDinaPreferences()) {
                is ApiResult.Success -> {
                    _uiState.update { state ->
                        state.copy(
                            preferences = result.data,
                            isLoadingPreferences = false,
                            preferencesError = null,
                        )
                    }
                }
                is ApiResult.Failure -> {
                    if (result.statusCode == HTTP_FORBIDDEN) {
                        _uiState.update { state ->
                            state.copy(
                                showSettingsSheet = false,
                                isLoadingPreferences = false,
                                isDenied = true,
                                showRequestAccessDialog = true,
                            )
                        }
                    } else {
                        _uiState.update { state ->
                            state.copy(
                                isLoadingPreferences = false,
                                preferencesError = result.message,
                            )
                        }
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update { state ->
                        state.copy(
                            isLoadingPreferences = false,
                            preferencesError = result.message,
                        )
                    }
                }
            }
        }
    }

    fun dismissSettings() {
        _uiState.update {
            it.copy(
                showSettingsSheet = false,
                showResetConfirm = false,
            )
        }
    }

    fun updatePreferenceLanguage(language: String) {
        applyPreferenceUpdate(
            transform = { it.copy(language = language) },
            request = UpdateDinaPreferencesRequest(language = language),
        )
    }

    fun toggleTypingSound(enabled: Boolean) {
        applyPreferenceUpdate(
            transform = { it.copy(typingSound = enabled) },
            request = UpdateDinaPreferencesRequest(typingSound = enabled),
        )
    }

    fun toggleSendVibration(enabled: Boolean) {
        applyPreferenceUpdate(
            transform = { it.copy(sendVibration = enabled) },
            request = UpdateDinaPreferencesRequest(sendVibration = enabled),
        )
    }

    fun toggleMemoryEnabled(enabled: Boolean) {
        applyPreferenceUpdate(
            transform = { it.copy(memoryEnabled = enabled) },
            request = UpdateDinaPreferencesRequest(memoryEnabled = enabled),
        )
    }

    private fun applyPreferenceUpdate(
        transform: (DinaPreferencesData) -> DinaPreferencesData,
        request: UpdateDinaPreferencesRequest,
    ) {
        val currentState = _uiState.value
        val previous = currentState.preferences ?: return
        if (currentState.isSavingPreferences) return

        _uiState.update { state ->
            state.copy(
                preferences = transform(previous),
                isSavingPreferences = true,
                preferencesError = null,
            )
        }

        viewModelScope.launch {
            val result = apiClient.updateDinaPreferences(
                request = request.copy(expectedVersion = previous.version),
                idempotencyKey = UUID.randomUUID().toString(),
            )
            when (result) {
                is ApiResult.Success -> {
                    _uiState.update { state ->
                        state.copy(
                            preferences = result.data,
                            isSavingPreferences = false,
                            preferencesError = null,
                        )
                    }
                }
                is ApiResult.Failure -> {
                    _uiState.update { state ->
                        state.copy(
                            preferences = previous,
                            isSavingPreferences = false,
                            preferencesError = result.message,
                        )
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update { state ->
                        state.copy(
                            preferences = previous,
                            isSavingPreferences = false,
                            preferencesError = result.message,
                        )
                    }
                }
            }
        }
    }

    fun deleteMemory(memoryId: String) {
        val currentState = _uiState.value
        val previous = currentState.preferences ?: return
        if (currentState.isSavingPreferences) return

        _uiState.update { state ->
            state.copy(
                preferences = previous.copy(
                    memories = previous.memories.filterNot { it.id == memoryId },
                ),
                isSavingPreferences = true,
                preferencesError = null,
            )
        }

        viewModelScope.launch {
            when (val result = apiClient.deleteDinaMemory(memoryId)) {
                is ApiResult.Success -> {
                    _uiState.update { state ->
                        state.copy(
                            isSavingPreferences = false,
                            preferencesError = null,
                        )
                    }
                }
                is ApiResult.Failure -> {
                    _uiState.update { state ->
                        state.copy(
                            preferences = previous,
                            isSavingPreferences = false,
                            preferencesError = result.message,
                        )
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update { state ->
                        state.copy(
                            preferences = previous,
                            isSavingPreferences = false,
                            preferencesError = result.message,
                        )
                    }
                }
            }
        }
    }

    fun requestResetPreferences() {
        _uiState.update { it.copy(showResetConfirm = true) }
    }

    fun dismissResetPreferences() {
        _uiState.update { it.copy(showResetConfirm = false) }
    }

    fun confirmResetPreferences(
        savedMessage: String = "Preferences reset",
        idempotencyKey: String = UUID.randomUUID().toString(),
    ) {
        if (_uiState.value.isSavingPreferences) return
        _uiState.update {
            it.copy(
                showResetConfirm = false,
                isSavingPreferences = true,
                preferencesError = null,
            )
        }
        viewModelScope.launch {
            when (val result = apiClient.resetDinaPreferences(idempotencyKey = idempotencyKey)) {
                is ApiResult.Success -> {
                    _uiState.update { state ->
                        state.copy(
                            preferences = result.data,
                            isSavingPreferences = false,
                            preferencesError = null,
                        )
                    }
                    undoController?.show(
                        message = savedMessage,
                        undoClass = UndoClass.IRREVERSIBLE,
                    )
                }
                is ApiResult.Failure -> {
                    _uiState.update { state ->
                        state.copy(
                            isSavingPreferences = false,
                            preferencesError = result.message,
                        )
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update { state ->
                        state.copy(
                            isSavingPreferences = false,
                            preferencesError = result.message,
                        )
                    }
                }
            }
        }
    }

    fun openRequestAccessDialog() {
        _uiState.update { it.copy(showRequestAccessDialog = true) }
    }

    fun dismissRequestAccessDialog() {
        _uiState.update { it.copy(showRequestAccessDialog = false) }
    }

    fun submitAccessRequest(reason: String) {
        if (_uiState.value.isSubmittingAccessRequest) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmittingAccessRequest = true) }
            val result = apiClient.createAccessRequest(
                request = CreateAccessRequestBody(
                    sectionKey = "dina",
                    reason = reason.takeIf { it.isNotBlank() },
                ),
                idempotencyKey = UUID.randomUUID().toString(),
            )
            when (result) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isSubmittingAccessRequest = false,
                            accessRequestPending = true,
                        )
                    }
                }
                is ApiResult.Failure,
                is ApiResult.NetworkError,
                -> {
                    _uiState.update { it.copy(isSubmittingAccessRequest = false) }
                }
            }
        }
    }

    private suspend fun resolveLocale(): String =
        runCatching { localePreferences?.currentLanguageTag() }.getOrNull()
            ?.takeIf { it == "ar" || it == "en" } ?: "en"

    override fun onCleared() {
        streamJob?.cancel()
        streamJob = null
        threadLoadJob?.cancel()
        threadLoadJob = null
    }

    companion object {
        private const val CANCEL_TIMEOUT_MS = 3_000L
        private const val HTTP_FORBIDDEN = 403
        private const val HTTP_CONFLICT = 409
    }

    // ---- Wave 3A: Dina Limits, Automations & Artifacts ----

    fun openToolsSheet() {
        _uiState.update { it.copy(showToolsSheet = true, isLoadingTools = true) }
        viewModelScope.launch {
            val limitsRes = apiClient.fetchDinaLimits()
            val autoRes = apiClient.fetchDinaAutomations()
            val artRes = apiClient.fetchDinaArtifacts()
            _uiState.update { state ->
                state.copy(
                    isLoadingTools = false,
                    limits = (limitsRes as? ApiResult.Success)?.data ?: state.limits,
                    automations = (autoRes as? ApiResult.Success)?.data?.automations ?: state.automations,
                    canManageAutomations = (autoRes as? ApiResult.Success)?.data?.canManage ?: state.canManageAutomations,
                    artifacts = (artRes as? ApiResult.Success)?.data?.artifacts ?: state.artifacts,
                )
            }
        }
    }

    fun dismissToolsSheet() {
        _uiState.update { it.copy(showToolsSheet = false, isLoadingTools = false) }
    }

    fun runAutomationAction(automationId: String, action: String) {
        if (_uiState.value.busyAutomationId != null) return
        viewModelScope.launch {
            _uiState.update { it.copy(busyAutomationId = automationId) }
            val res = apiClient.runDinaAutomationAction(
                automationId = automationId,
                action = action,
                idempotencyKey = UUID.randomUUID().toString(),
            )
            if (res is ApiResult.Success) {
                val updatedState = res.data.state
                _uiState.update { state ->
                    state.copy(
                        busyAutomationId = null,
                        automations = state.automations.map { item ->
                            if (item.id == automationId) item.copy(state = updatedState) else item
                        },
                    )
                }
            } else {
                _uiState.update { it.copy(busyAutomationId = null) }
            }
        }
    }

    fun openArtifactDownload(artifactId: String) {
        viewModelScope.launch {
            val res = apiClient.fetchDinaArtifactDownloadUrl(artifactId)
            if (res is ApiResult.Success && isSafeDownloadUrl(res.data.downloadUrl)) {
                _uiState.update { it.copy(pendingArtifactUrl = res.data.downloadUrl) }
            }
        }
    }

    fun consumePendingArtifactUrl() {
        _uiState.update { it.copy(pendingArtifactUrl = null) }
    }

    fun applyQuickPrefix(prefix: String) {
        val current = _uiState.value.inputText.trimStart()
        val next = if (current.startsWith(prefix)) current else "$prefix $current".trimEnd() + " "
        _uiState.update { it.copy(inputText = next.take(DinaUiState.DINA_MESSAGE_MAX)) }
    }
}
