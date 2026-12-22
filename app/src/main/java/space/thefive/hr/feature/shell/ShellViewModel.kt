package space.thefive.hr.feature.shell

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import space.thefive.hr.core.network.ApiResult
import space.thefive.hr.core.network.ApiV1Client
import space.thefive.hr.core.settings.LocalePreferencesStore

sealed interface ShellApiStatus {
    data object Checking : ShellApiStatus
    data class Live(val requestId: String) : ShellApiStatus
    data class Offline(val reason: String, val requestId: String) : ShellApiStatus
    data class Refused(val code: String, val message: String, val requestId: String) : ShellApiStatus
}

data class ShellUiState(
    val isArabic: Boolean = false,
    val isStagingBuild: Boolean = true,
    val apiV1Url: String = "",
    val apiStatus: ShellApiStatus = ShellApiStatus.Checking,
)

/**
 * State holder for the Slice 0.5 clean Android shell landing screen.
 * Survives rotation via [ViewModel] and persists language selection in DataStore.
 */
class ShellViewModel(
    private val localePreferences: LocalePreferencesStore,
    private val apiClient: ApiV1Client,
    isStagingBuild: Boolean,
    apiV1Url: String,
    autoCheckApiOnStart: Boolean = true,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        ShellUiState(
            isArabic = false,
            isStagingBuild = isStagingBuild,
            apiV1Url = apiV1Url,
            apiStatus = ShellApiStatus.Checking,
        ),
    )
    val uiState: StateFlow<ShellUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            localePreferences.isArabic.collect { arabic ->
                _uiState.update { it.copy(isArabic = arabic) }
            }
        }
        if (autoCheckApiOnStart) {
            checkApiStatus()
        }
    }

    fun toggleLanguage() {
        val nextArabic = !_uiState.value.isArabic
        _uiState.update { it.copy(isArabic = nextArabic) }
        viewModelScope.launch {
            localePreferences.setArabic(nextArabic)
        }
    }

    fun checkApiStatus() {
        _uiState.update { it.copy(apiStatus = ShellApiStatus.Checking) }
        viewModelScope.launch {
            val status = when (val result = apiClient.fetchHealthLive()) {
                is ApiResult.Success -> ShellApiStatus.Live(requestId = result.requestId)
                is ApiResult.Failure -> ShellApiStatus.Refused(
                    code = result.code,
                    message = result.message,
                    requestId = result.requestId,
                )
                is ApiResult.NetworkError -> ShellApiStatus.Offline(
                    reason = result.message,
                    requestId = result.requestId,
                )
            }
            _uiState.update { it.copy(apiStatus = status) }
        }
    }
}
