package space.thefive.hr.feature.security

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import space.thefive.hr.core.network.ApiResult
import space.thefive.hr.core.network.ApiV1Client
import space.thefive.hr.core.network.SessionEntry
import space.thefive.hr.core.ui.UndoClass
import space.thefive.hr.core.ui.UndoController
import java.util.UUID

data class SessionsUiState(
    val isLoading: Boolean = true,
    val isBusy: Boolean = false,
    val sessions: List<SessionEntry> = emptyList(),
    val errorMessage: String? = null,
    val showSignOutAllConfirm: Boolean = false,
    val lastRevokedCount: Int? = null,
)

class SessionsViewModel(
    private val apiClient: ApiV1Client,
    private val undoController: UndoController? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SessionsUiState())
    val uiState: StateFlow<SessionsUiState> = _uiState.asStateFlow()

    fun loadSessions() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            when (val result = apiClient.fetchSessions()) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            sessions = result.data.sessions,
                            errorMessage = null,
                        )
                    }
                }
                is ApiResult.Failure -> {
                    _uiState.update {
                        it.copy(isLoading = false, errorMessage = result.message)
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update {
                        it.copy(isLoading = false, errorMessage = result.message)
                    }
                }
            }
        }
    }

    /**
     * Revokes a non-current device session. Requests targeting the current session are ignored.
     */
    fun revokeSession(sessionId: String, revokedMessage: String = "Session revoked") {
        val target = _uiState.value.sessions.firstOrNull { it.id == sessionId } ?: return
        if (target.current) return

        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            when (val result = apiClient.revokeSession(sessionId)) {
                is ApiResult.Success -> {
                    _uiState.update { state ->
                        state.copy(
                            isBusy = false,
                            sessions = state.sessions.filterNot { it.id == sessionId },
                        )
                    }
                    undoController?.show(
                        message = revokedMessage,
                        undoClass = UndoClass.IRREVERSIBLE,
                    )
                }
                is ApiResult.Failure -> {
                    _uiState.update {
                        it.copy(isBusy = false, errorMessage = result.message)
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update {
                        it.copy(isBusy = false, errorMessage = result.message)
                    }
                }
            }
        }
    }

    fun requestSignOutAllConfirmation() {
        _uiState.update { it.copy(showSignOutAllConfirm = true) }
    }

    fun dismissSignOutAllConfirmation() {
        _uiState.update { it.copy(showSignOutAllConfirm = false) }
    }

    fun signOutAllOtherSessions(
        completedMessage: String = "Signed out other devices",
        idempotencyKey: String = UUID.randomUUID().toString(),
    ) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(isBusy = true, showSignOutAllConfirm = false, errorMessage = null)
            }
            when (val result = apiClient.signOutAllOtherSessions(idempotencyKey = idempotencyKey)) {
                is ApiResult.Success -> {
                    _uiState.update { state ->
                        state.copy(
                            isBusy = false,
                            sessions = state.sessions.filter { it.current },
                            lastRevokedCount = result.data.revokedCount,
                        )
                    }
                    undoController?.show(
                        message = completedMessage,
                        undoClass = UndoClass.IRREVERSIBLE,
                    )
                }
                is ApiResult.Failure -> {
                    _uiState.update {
                        it.copy(isBusy = false, errorMessage = result.message)
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update {
                        it.copy(isBusy = false, errorMessage = result.message)
                    }
                }
            }
        }
    }
}
