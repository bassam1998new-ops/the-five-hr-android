package space.thefive.hr.feature.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import space.thefive.hr.core.network.ApiResult
import space.thefive.hr.core.network.ApiV1Client
import space.thefive.hr.core.network.EmergencyContact
import space.thefive.hr.core.network.ProfileData
import space.thefive.hr.core.network.ProfileUpdateRequest
import space.thefive.hr.core.settings.LocalePreferencesStore
import space.thefive.hr.core.ui.UndoClass
import space.thefive.hr.core.ui.UndoController
import java.util.UUID

data class ProfileUiState(
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val profile: ProfileData? = null,
    val phoneInput: String = "",
    val emergencyNameInput: String = "",
    val emergencyPhoneInput: String = "",
    val isArabic: Boolean = false,
    val errorMessage: String? = null,
    val lastIdempotencyKey: String? = null,
    val avatarUploadHintVisible: Boolean = false,
)

class ProfileViewModel(
    private val apiClient: ApiV1Client,
    private val localePreferences: LocalePreferencesStore,
    private val undoController: UndoController? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ProfileUiState())
    val uiState: StateFlow<ProfileUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            localePreferences.isArabic.collect { arabic ->
                _uiState.update { it.copy(isArabic = arabic) }
            }
        }
    }

    fun loadProfile() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            when (val result = apiClient.fetchProfile()) {
                is ApiResult.Success -> {
                    val profile = result.data
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            profile = profile,
                            phoneInput = profile.phone.orEmpty(),
                            emergencyNameInput = profile.emergencyContact?.name.orEmpty(),
                            emergencyPhoneInput = profile.emergencyContact?.phone.orEmpty(),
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

    fun onPhoneChanged(value: String) {
        _uiState.update { it.copy(phoneInput = value, errorMessage = null) }
    }

    fun onEmergencyNameChanged(value: String) {
        _uiState.update { it.copy(emergencyNameInput = value, errorMessage = null) }
    }

    fun onEmergencyPhoneChanged(value: String) {
        _uiState.update { it.copy(emergencyPhoneInput = value, errorMessage = null) }
    }

    fun onAvatarUploadClicked() {
        _uiState.update { it.copy(avatarUploadHintVisible = true) }
    }

    fun toggleLanguage() {
        val nextArabic = !_uiState.value.isArabic
        viewModelScope.launch {
            localePreferences.setArabic(nextArabic)
            _uiState.update { it.copy(isArabic = nextArabic) }
        }
    }

    fun saveProfile(
        savedMessage: String = "Profile saved",
        idempotencyKey: String = UUID.randomUUID().toString(),
    ) {
        val current = _uiState.value
        val previousProfile = current.profile
        val request = ProfileUpdateRequest(
            phone = current.phoneInput.trim().ifBlank { null },
            emergencyContact = if (current.emergencyNameInput.isNotBlank() || current.emergencyPhoneInput.isNotBlank()) {
                EmergencyContact(
                    name = current.emergencyNameInput.trim(),
                    phone = current.emergencyPhoneInput.trim(),
                )
            } else {
                null
            },
            locale = if (current.isArabic) "ar" else "en",
        )

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSaving = true,
                    errorMessage = null,
                    lastIdempotencyKey = idempotencyKey,
                )
            }
            when (val result = apiClient.updateProfile(request = request, idempotencyKey = idempotencyKey)) {
                is ApiResult.Success -> {
                    val updated = result.data
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            profile = updated,
                            phoneInput = updated.phone.orEmpty(),
                            emergencyNameInput = updated.emergencyContact?.name.orEmpty(),
                            emergencyPhoneInput = updated.emergencyContact?.phone.orEmpty(),
                        )
                    }
                    undoController?.show(
                        message = savedMessage,
                        undoClass = UndoClass.SERVER_COMPENSATING,
                        onUndo = {
                            if (previousProfile != null) {
                                revertProfile(previousProfile)
                            }
                        },
                    )
                }
                is ApiResult.Failure -> {
                    _uiState.update {
                        it.copy(isSaving = false, errorMessage = result.message)
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update {
                        it.copy(isSaving = false, errorMessage = result.message)
                    }
                }
            }
        }
    }

    private fun revertProfile(previous: ProfileData) {
        val revertRequest = ProfileUpdateRequest(
            phone = previous.phone,
            emergencyContact = previous.emergencyContact,
            locale = previous.locale,
            avatarStoragePath = previous.avatarStoragePath,
        )
        viewModelScope.launch {
            when (val result = apiClient.updateProfile(revertRequest, idempotencyKey = UUID.randomUUID().toString())) {
                is ApiResult.Success -> {
                    val restored = result.data
                    _uiState.update {
                        it.copy(
                            profile = restored,
                            phoneInput = restored.phone.orEmpty(),
                            emergencyNameInput = restored.emergencyContact?.name.orEmpty(),
                            emergencyPhoneInput = restored.emergencyContact?.phone.orEmpty(),
                        )
                    }
                }
                else -> Unit
            }
        }
    }
}
