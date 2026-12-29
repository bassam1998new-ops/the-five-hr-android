package space.thefive.hr.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import space.thefive.hr.core.network.ApiResult
import space.thefive.hr.core.network.ApiV1Client
import space.thefive.hr.core.network.HomeDashboardData

/**
 * UI state for the Slice 2 native Home dashboard.
 * Never fabricates numbers when loading, empty, or failing.
 */
sealed interface HomeUiState {
    data object Loading : HomeUiState

    data class Loaded(
        val data: HomeDashboardData,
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
                    _uiState.value = if (hasContent) {
                        HomeUiState.Loaded(data)
                    } else {
                        HomeUiState.Empty(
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
}
