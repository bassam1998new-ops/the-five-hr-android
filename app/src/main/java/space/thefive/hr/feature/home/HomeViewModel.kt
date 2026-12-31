package space.thefive.hr.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import space.thefive.hr.core.network.ApiResult
import space.thefive.hr.core.network.ApiV1Client
import space.thefive.hr.core.network.ApprovalQueueItem
import space.thefive.hr.core.network.AttendanceTeamDayResponse
import space.thefive.hr.core.network.HomeDashboardData
import space.thefive.hr.core.network.PayrollRunSummary
import space.thefive.hr.feature.shell.FiveHrRole

/**
 * UI state for the Slice 2 native Home dashboard.
 * Never fabricates numbers when loading, empty, or failing.
 */
sealed interface HomeUiState {
    data object Loading : HomeUiState

    data class Loaded(
        val data: HomeDashboardData,
        val teamDay: AttendanceTeamDayResponse? = null,
        val payrollRun: PayrollRunSummary? = null,
        val resolvedViewerName: String? = null,
        val waitingItems: List<ApprovalQueueItem> = emptyList(),
    ) : HomeUiState

    data class Empty(
        val displayName: String? = null,
        val role: String? = null,
        val companyName: String? = null,
    ) : HomeUiState

    data class Error(
        val code: String,
        val message: String,
    ) : HomeUiState
}

class HomeViewModel(
    private val apiClient: ApiV1Client,
) : ViewModel() {

    private val _uiState = MutableStateFlow<HomeUiState>(HomeUiState.Loading)
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    fun loadHome(isRefresh: Boolean = false) {
        viewModelScope.launch {
            if (isRefresh && _uiState.value is HomeUiState.Loaded) {
                _isRefreshing.value = true
            } else {
                _uiState.value = HomeUiState.Loading
            }
            when (val result = apiClient.fetchHome()) {
                is ApiResult.Success -> {
                    val data = result.data
                    val hasContent = data.todayAttendance != null ||
                        data.weekSummary != null ||
                        data.pendingApprovalsCount > 0 ||
                        data.unreadNotificationsCount > 0 ||
                        data.recentActivity.isNotEmpty()
                    if (hasContent) {
                        val prev = _uiState.value as? HomeUiState.Loaded
                        _uiState.value = HomeUiState.Loaded(
                            data = data,
                            teamDay = prev?.teamDay,
                            payrollRun = prev?.payrollRun,
                            resolvedViewerName = data.viewer?.displayName?.takeIf { it.isNotBlank() }
                                ?: prev?.resolvedViewerName,
                            waitingItems = prev?.waitingItems.orEmpty(),
                        )
                        hydrateLiveWidgets(data)
                    } else {
                        _uiState.value = HomeUiState.Empty(
                            displayName = data.viewer?.displayName,
                            role = data.viewer?.role,
                            companyName = data.viewer?.companyName,
                        )
                    }
                }
                is ApiResult.Failure -> {
                    if (!isRefresh || _uiState.value !is HomeUiState.Loaded) {
                        _uiState.value = HomeUiState.Error(
                            code = result.code,
                            message = result.message,
                        )
                    }
                }
                is ApiResult.NetworkError -> {
                    if (!isRefresh || _uiState.value !is HomeUiState.Loaded) {
                        _uiState.value = HomeUiState.Error(
                            code = "network_error",
                            message = result.message,
                        )
                    }
                }
            }
            _isRefreshing.value = false
        }
    }

    /**
     * Non-blocking canonical read-only hydration for Prototype v13 Home blocks
     * (real viewer display name, team attendance face strip, and active payroll run).
     * Never blocks initial render and never invents data when unauthorized or empty.
     */
    private fun hydrateLiveWidgets(data: HomeDashboardData) {
        viewModelScope.launch {
            val needsProfile = data.viewer?.displayName.isNullOrBlank() || data.viewer?.role.isNullOrBlank()
            val profileData = if (needsProfile) {
                (runCatching { apiClient.fetchProfile() }.getOrNull() as? ApiResult.Success)?.data
            } else {
                null
            }
            val resolvedRoleStr = data.viewer?.role?.takeIf { it.isNotBlank() } ?: profileData?.role
            val role = FiveHrRole.fromApiRole(resolvedRoleStr)
            val profileName = profileData?.let { p ->
                p.preferredName?.takeIf { it.isNotBlank() } ?: p.displayName.takeIf { it.isNotBlank() }
            }

            if (profileName != null) {
                _uiState.update { current ->
                    if (current is HomeUiState.Loaded) current.copy(resolvedViewerName = profileName) else current
                }
            }

            val canReadTeam = role == FiveHrRole.OWNER || role == FiveHrRole.HR || role == FiveHrRole.MANAGER
            val canReadPayroll = role == FiveHrRole.OWNER || role == FiveHrRole.HR || role == FiveHrRole.FINANCE
            val canReadApprovals = role != FiveHrRole.EMPLOYEE && data.pendingApprovalsCount > 0

            val teamDeferred = if (canReadTeam) {
                async { runCatching { apiClient.fetchAttendanceTeamDay() }.getOrNull() }
            } else {
                null
            }
            val payrollDeferred = if (canReadPayroll) {
                async { runCatching { apiClient.fetchPayrollRuns() }.getOrNull() }
            } else {
                null
            }
            val approvalsDeferred = if (canReadApprovals) {
                async { runCatching { apiClient.fetchApprovalsQueue() }.getOrNull() }
            } else {
                null
            }

            val teamDay = (teamDeferred?.await() as? ApiResult.Success)?.data
            val latestRun = (payrollDeferred?.await() as? ApiResult.Success)?.data?.runs?.firstOrNull()
            val liveWaiting = (approvalsDeferred?.await() as? ApiResult.Success)
                ?.data
                ?.items
                ?.filter { it.bucket.equals("needs_you", ignoreCase = true) }
                .orEmpty()

            _uiState.update { current ->
                if (current is HomeUiState.Loaded) {
                    current.copy(
                        teamDay = teamDay ?: current.teamDay,
                        payrollRun = latestRun ?: current.payrollRun,
                        resolvedViewerName = profileName ?: current.resolvedViewerName,
                        waitingItems = if (liveWaiting.isNotEmpty()) liveWaiting else current.waitingItems,
                    )
                } else {
                    current
                }
            }
        }
    }
}
