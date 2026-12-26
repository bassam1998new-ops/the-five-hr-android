package space.thefive.hr.feature.shell

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import space.thefive.hr.BuildConfig
import space.thefive.hr.core.config.AppGateDecision
import space.thefive.hr.core.config.RemoteAppConfig
import space.thefive.hr.core.config.UpgradeRequiredSignal
import space.thefive.hr.core.config.evaluateAppGate
import space.thefive.hr.core.config.sanitizeUpdateUrl
import space.thefive.hr.core.network.ApiResult
import space.thefive.hr.core.network.ApiV1Client
import space.thefive.hr.core.settings.LocalePreferencesStore
import space.thefive.hr.core.settings.UpdateBannerPreferencesStore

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
    val gateDecision: AppGateDecision = AppGateDecision.Allowed,
    val remoteConfig: RemoteAppConfig? = null,
)

/**
 * State holder for the Slice 0.5 clean Android shell landing screen.
 * Survives rotation via [ViewModel], persists language selection in DataStore,
 * and evaluates `/v1/config` update/maintenance gates.
 */
class ShellViewModel(
    private val localePreferences: LocalePreferencesStore,
    private val apiClient: ApiV1Client,
    isStagingBuild: Boolean,
    apiV1Url: String,
    autoCheckApiOnStart: Boolean = true,
    private val updateBannerPreferences: UpdateBannerPreferencesStore? = null,
    private val currentVersionCode: Int = BuildConfig.VERSION_CODE,
    private val upgradeRequiredSignal: UpgradeRequiredSignal? = null,
) : ViewModel() {

    private var dismissedRecommendedCode: Int? = null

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
                _uiState.update { state ->
                    val next = state.copy(isArabic = arabic)
                    next.copy(gateDecision = recomputeGateDecision(next))
                }
            }
        }
        if (updateBannerPreferences != null) {
            viewModelScope.launch {
                updateBannerPreferences.dismissedRecommendedCode.collect { code ->
                    dismissedRecommendedCode = code
                    _uiState.update { state ->
                        state.copy(gateDecision = recomputeGateDecision(state))
                    }
                }
            }
        }
        if (upgradeRequiredSignal != null) {
            viewModelScope.launch {
                upgradeRequiredSignal.required.collect {
                    _uiState.update { state ->
                        state.copy(gateDecision = recomputeGateDecision(state))
                    }
                }
            }
        }
        if (autoCheckApiOnStart) {
            checkApiStatus()
        }
    }

    fun toggleLanguage() {
        val nextArabic = !_uiState.value.isArabic
        _uiState.update { state ->
            val next = state.copy(isArabic = nextArabic)
            next.copy(gateDecision = recomputeGateDecision(next))
        }
        viewModelScope.launch {
            localePreferences.setArabic(nextArabic)
        }
    }

    fun dismissRecommendedUpdate(code: Int) {
        dismissedRecommendedCode = code
        _uiState.update { state ->
            state.copy(gateDecision = recomputeGateDecision(state))
        }
        viewModelScope.launch {
            updateBannerPreferences?.dismissRecommendedCode(code)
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
        viewModelScope.launch {
            when (val configResult = apiClient.fetchAppConfig()) {
                is ApiResult.Success -> {
                    _uiState.update { state ->
                        val next = state.copy(remoteConfig = configResult.data)
                        next.copy(gateDecision = recomputeGateDecision(next))
                    }
                }
                is ApiResult.Failure,
                is ApiResult.NetworkError,
                -> {
                    // Fail-open so staging stays usable when /v1/config is offline or not deployed,
                    // while still honoring any active 426 Upgrade Required signal.
                    _uiState.update { state ->
                        val next = state.copy(remoteConfig = null)
                        next.copy(gateDecision = recomputeGateDecision(next))
                    }
                }
            }
        }
    }

    private fun recomputeGateDecision(state: ShellUiState): AppGateDecision {
        val config = state.remoteConfig
        val configDecision = if (config != null) {
            evaluateAppGate(
                currentVersionCode = currentVersionCode,
                config = config,
                isArabic = state.isArabic,
                isStagingBuild = state.isStagingBuild,
                dismissedRecommendedCode = dismissedRecommendedCode,
            )
        } else {
            AppGateDecision.Allowed
        }
        if (configDecision is AppGateDecision.Maintenance) {
            return configDecision
        }
        if (upgradeRequiredSignal?.required?.value == true) {
            return AppGateDecision.ForceUpdate(
                latestName = config?.latestName.orEmpty(),
                updateUrl = config?.let { sanitizeUpdateUrl(it.updateUrl) }.orEmpty(),
                isStagingBuild = state.isStagingBuild,
            )
        }
        return configDecision
    }
}
