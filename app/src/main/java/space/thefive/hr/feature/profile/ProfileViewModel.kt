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
import space.thefive.hr.core.network.CreateDetailsRequestBody
import space.thefive.hr.core.network.DetailsRequestItem
import space.thefive.hr.core.network.OwnCheckinRecordData
import space.thefive.hr.core.network.ProfileData
import space.thefive.hr.core.network.ProfileEmergencyContactPair
import space.thefive.hr.core.network.ProfileEmergencyContactUpdateRequest
import space.thefive.hr.core.network.ProfileOwnDetailsUpdateRequest
import space.thefive.hr.core.network.ProfilePhoneUpdateRequest
import space.thefive.hr.core.network.ProfileUpdateOutcome
import space.thefive.hr.core.settings.LocalePreferencesStore
import space.thefive.hr.core.ui.UndoClass
import space.thefive.hr.core.ui.UndoController
import java.util.UUID

/** Truthful server outcome of a `PATCH /v1/profile` save attempt. */
enum class ProfileSaveOutcome {
    Idle,
    NoChanges,
    Saved,
    ReloadFailed,
    PartialFailure,
    Uncertain,
    Failed,
}

data class ProfileUiState(
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val profile: ProfileData? = null,
    val phoneInput: String = "",
    val preferredNameInput: String = "",
    val homeAddressInput: String = "",
    val emergencyNameInput: String = "",
    val emergencyRelationshipInput: String = "",
    val emergencyPhoneInput: String = "",
    val detailsRequests: List<DetailsRequestItem> = emptyList(),
    val isSubmittingDetailsRequest: Boolean = false,
    val isArabic: Boolean = false,
    val errorMessage: String? = null,
    val saveOutcome: ProfileSaveOutcome = ProfileSaveOutcome.Idle,
    val lastIdempotencyKey: String? = null,
    val avatarUploadHintVisible: Boolean = false,
    // Deployed `GET /v1/profile/checkin-record` own check-in & consent export viewer
    val showCheckinRecordSheet: Boolean = false,
    val isLoadingCheckinRecord: Boolean = false,
    val checkinRecord: OwnCheckinRecordData? = null,
    val checkinRecordError: String? = null,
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
                            preferredNameInput = profile.preferredName.orEmpty(),
                            homeAddressInput = profile.homeAddress.orEmpty(),
                            emergencyNameInput = profile.emergencyContact?.name.orEmpty(),
                            emergencyRelationshipInput = profile.emergencyRelationship
                                ?: profile.emergencyContact?.relationship.orEmpty(),
                            emergencyPhoneInput = profile.emergencyContact?.phone.orEmpty(),
                            errorMessage = null,
                            saveOutcome = ProfileSaveOutcome.Idle,
                        )
                    }
                    loadDetailsRequests()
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

    fun onPreferredNameChanged(value: String) {
        _uiState.update { it.copy(preferredNameInput = value, errorMessage = null) }
    }

    fun onHomeAddressChanged(value: String) {
        _uiState.update { it.copy(homeAddressInput = value, errorMessage = null) }
    }

    fun onEmergencyNameChanged(value: String) {
        _uiState.update { it.copy(emergencyNameInput = value, errorMessage = null) }
    }

    fun onEmergencyRelationshipChanged(value: String) {
        _uiState.update { it.copy(emergencyRelationshipInput = value, errorMessage = null) }
    }

    fun onEmergencyPhoneChanged(value: String) {
        _uiState.update { it.copy(emergencyPhoneInput = value, errorMessage = null) }
    }

    fun loadDetailsRequests() {
        viewModelScope.launch {
            val res = apiClient.fetchMyDetailsRequests()
            if (res is ApiResult.Success) {
                _uiState.update { it.copy(detailsRequests = res.data.requests) }
            }
        }
    }

    fun submitDetailsRequest(
        field: String,
        value: String,
        reason: String?,
        sentMessage: String = "Sent to HR",
    ) {
        val trimmedValue = value.trim()
        if (trimmedValue.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmittingDetailsRequest = true, errorMessage = null) }
            val result = apiClient.createDetailsRequest(
                request = CreateDetailsRequestBody(
                    field = field,
                    value = trimmedValue,
                    reason = reason?.trim()?.ifBlank { null },
                ),
                idempotencyKey = UUID.randomUUID().toString(),
            )
            when (result) {
                is ApiResult.Success -> {
                    _uiState.update { it.copy(isSubmittingDetailsRequest = false) }
                    undoController?.show(
                        message = sentMessage,
                        undoClass = UndoClass.SERVER_COMPENSATING,
                        onUndo = {
                            if (result.data.id.isNotBlank()) {
                                cancelDetailsRequest(result.data.id)
                            }
                        },
                    )
                    loadDetailsRequests()
                }
                is ApiResult.Failure -> _uiState.update {
                    it.copy(isSubmittingDetailsRequest = false, errorMessage = result.message)
                }
                is ApiResult.NetworkError -> _uiState.update {
                    it.copy(isSubmittingDetailsRequest = false, errorMessage = result.message)
                }
            }
        }
    }

    fun cancelDetailsRequest(requestId: String) {
        viewModelScope.launch {
            when (val res = apiClient.cancelDetailsRequest(requestId, idempotencyKey = UUID.randomUUID().toString())) {
                is ApiResult.Success -> loadDetailsRequests()
                is ApiResult.Failure -> _uiState.update { it.copy(errorMessage = res.message) }
                is ApiResult.NetworkError -> _uiState.update { it.copy(errorMessage = res.message) }
            }
        }
    }

    fun onAvatarUploadClicked() {
        _uiState.update { it.copy(avatarUploadHintVisible = true) }
    }

    /** Opens the read-only own check-in & consent export sheet (`GET /v1/profile/checkin-record`). */
    fun openCheckinRecord() {
        _uiState.update {
            it.copy(
                showCheckinRecordSheet = true,
                isLoadingCheckinRecord = true,
                checkinRecordError = null,
            )
        }
        viewModelScope.launch {
            when (val res = apiClient.fetchOwnCheckinRecord()) {
                is ApiResult.Success -> _uiState.update {
                    it.copy(
                        isLoadingCheckinRecord = false,
                        checkinRecord = res.data,
                        checkinRecordError = null,
                    )
                }
                is ApiResult.Failure -> _uiState.update {
                    it.copy(
                        isLoadingCheckinRecord = false,
                        checkinRecordError = res.message,
                    )
                }
                is ApiResult.NetworkError -> _uiState.update {
                    it.copy(
                        isLoadingCheckinRecord = false,
                        checkinRecordError = res.message,
                    )
                }
            }
        }
    }

    fun dismissCheckinRecord() {
        _uiState.update {
            it.copy(
                showCheckinRecordSheet = false,
                isLoadingCheckinRecord = false,
            )
        }
    }

    fun toggleLanguage() {
        val nextArabic = !_uiState.value.isArabic
        viewModelScope.launch {
            localePreferences.setArabic(nextArabic)
            _uiState.update { it.copy(isArabic = nextArabic) }
        }
    }

    private enum class ProfilePatchBranch(val label: String) {
        Phone("phone"),
        EmergencyContact("emergency contact"),
        OwnDetails("personal details"),
    }

    private sealed interface ProfilePatchStep {
        val branch: ProfilePatchBranch

        data class Phone(val request: ProfilePhoneUpdateRequest) : ProfilePatchStep {
            override val branch = ProfilePatchBranch.Phone
        }

        data class Emergency(val request: ProfileEmergencyContactUpdateRequest) : ProfilePatchStep {
            override val branch = ProfilePatchBranch.EmergencyContact
        }

        data class OwnDetails(val request: ProfileOwnDetailsUpdateRequest) : ProfilePatchStep {
            override val branch = ProfilePatchBranch.OwnDetails
        }
    }

    /**
     * Sends only actually changed supported fields sequentially against deployed `PATCH /v1/profile`
     * (strict union: one `phone` OR one `emergencyContact` pair OR changed own-details fields),
     * parses `{ changed }`, then executes an authoritative `GET /v1/profile` reload to reflect
     * true persisted server state. Never fabricates a local saved profile or sends unsupported keys.
     */
    fun saveProfile(
        savedMessage: String = "Profile saved",
        idempotencyKey: String = UUID.randomUUID().toString(),
    ) {
        val current = _uiState.value
        val baseline = current.profile ?: return
        if (current.isSaving) return

        val trimmedPhone = current.phoneInput.trim()
        val trimmedEmergencyName = current.emergencyNameInput.trim()
        val trimmedEmergencyPhone = current.emergencyPhoneInput.trim()
        val trimmedPreferredName = current.preferredNameInput.trim()
        val trimmedHomeAddress = current.homeAddressInput.trim()
        val trimmedEmergencyRel = current.emergencyRelationshipInput.trim()

        val baselinePhone = baseline.phone.orEmpty().trim()
        val baselineEmergencyName = baseline.emergencyContact?.name.orEmpty().trim()
        val baselineEmergencyPhone = baseline.emergencyContact?.phone.orEmpty().trim()
        val baselinePreferredName = baseline.preferredName.orEmpty().trim()
        val baselineHomeAddress = baseline.homeAddress.orEmpty().trim()
        val baselineEmergencyRel = (baseline.emergencyRelationship
            ?: baseline.emergencyContact?.relationship).orEmpty().trim()

        val steps = buildList {
            if (trimmedPhone != baselinePhone) {
                add(ProfilePatchStep.Phone(ProfilePhoneUpdateRequest(phone = trimmedPhone)))
            }
            if (trimmedEmergencyName != baselineEmergencyName || trimmedEmergencyPhone != baselineEmergencyPhone) {
                add(
                    ProfilePatchStep.Emergency(
                        ProfileEmergencyContactUpdateRequest(
                            emergencyContact = ProfileEmergencyContactPair(
                                name = trimmedEmergencyName,
                                phone = trimmedEmergencyPhone,
                            ),
                        ),
                    ),
                )
            }
            val preferredChanged = trimmedPreferredName != baselinePreferredName
            val addressChanged = trimmedHomeAddress != baselineHomeAddress
            val relChanged = trimmedEmergencyRel != baselineEmergencyRel
            if (preferredChanged || addressChanged || relChanged) {
                add(
                    ProfilePatchStep.OwnDetails(
                        ProfileOwnDetailsUpdateRequest(
                            preferredName = if (preferredChanged) trimmedPreferredName else null,
                            homeAddress = if (addressChanged) trimmedHomeAddress else null,
                            emergencyRelationship = if (relChanged) trimmedEmergencyRel else null,
                        ),
                    ),
                )
            }
        }

        if (steps.isEmpty()) {
            _uiState.update {
                it.copy(
                    isSaving = false,
                    errorMessage = null,
                    saveOutcome = ProfileSaveOutcome.NoChanges,
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSaving = true,
                    errorMessage = null,
                    saveOutcome = ProfileSaveOutcome.Idle,
                    lastIdempotencyKey = idempotencyKey,
                )
            }

            val succeededBranches = mutableListOf<ProfilePatchBranch>()
            var anyChanged = false
            var failedBranch: ProfilePatchBranch? = null
            var failureMessage: String? = null
            var uncertainNetworkFailure = false

            for ((index, step) in steps.withIndex()) {
                val stepKey = if (index == 0) idempotencyKey else UUID.randomUUID().toString()
                val outcome: ApiResult<ProfileUpdateOutcome> = when (step) {
                    is ProfilePatchStep.Phone -> apiClient.updateProfilePhone(step.request, stepKey)
                    is ProfilePatchStep.Emergency -> apiClient.updateProfileEmergencyContact(step.request, stepKey)
                    is ProfilePatchStep.OwnDetails -> apiClient.updateProfileOwnDetails(step.request, stepKey)
                }
                when (outcome) {
                    is ApiResult.Success -> {
                        succeededBranches.add(step.branch)
                        if (outcome.data.changed) {
                            anyChanged = true
                        }
                    }
                    is ApiResult.Failure -> {
                        failedBranch = step.branch
                        failureMessage = outcome.message
                        break
                    }
                    is ApiResult.NetworkError -> {
                        failedBranch = step.branch
                        failureMessage = outcome.message
                        uncertainNetworkFailure = true
                        break
                    }
                }
            }

            // Deterministic server refusal before any PATCH succeeded: leave baseline untouched.
            if (succeededBranches.isEmpty() && failedBranch != null && !uncertainNetworkFailure) {
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        saveOutcome = ProfileSaveOutcome.Failed,
                        errorMessage = failureMessage,
                    )
                }
                return@launch
            }

            // At least one PATCH succeeded OR a network failure made commit state uncertain:
            // fetch authoritative profile from server (never fabricate local saved state).
            when (val refreshed = apiClient.fetchProfile()) {
                is ApiResult.Success -> {
                    val authoritative = refreshed.data
                    if (failedBranch == null) {
                        _uiState.update {
                            it.copy(
                                isSaving = false,
                                profile = authoritative,
                                phoneInput = authoritative.phone.orEmpty(),
                                preferredNameInput = authoritative.preferredName.orEmpty(),
                                homeAddressInput = authoritative.homeAddress.orEmpty(),
                                emergencyNameInput = authoritative.emergencyContact?.name.orEmpty(),
                                emergencyRelationshipInput = authoritative.emergencyRelationship
                                    ?: authoritative.emergencyContact?.relationship.orEmpty(),
                                emergencyPhoneInput = authoritative.emergencyContact?.phone.orEmpty(),
                                errorMessage = null,
                                saveOutcome = if (anyChanged) ProfileSaveOutcome.Saved else ProfileSaveOutcome.NoChanges,
                            )
                        }
                        if (anyChanged) {
                            undoController?.show(
                                message = savedMessage,
                                undoClass = UndoClass.IRREVERSIBLE,
                            )
                        }
                    } else {
                        // Reconcile each branch against authoritative server truth:
                        // an uncertain network-dropped PATCH may have actually committed on server.
                        val confirmedBranches = succeededBranches.toMutableSet()
                        if (uncertainNetworkFailure) {
                            val failedStep = steps.firstOrNull { it.branch == failedBranch }
                            val uncertainCommitted = when (failedStep) {
                                is ProfilePatchStep.Phone ->
                                    authoritative.phone.orEmpty().trim() == failedStep.request.phone
                                is ProfilePatchStep.Emergency ->
                                    authoritative.emergencyContact?.name.orEmpty().trim() == failedStep.request.emergencyContact.name &&
                                        authoritative.emergencyContact?.phone.orEmpty().trim() == failedStep.request.emergencyContact.phone
                                is ProfilePatchStep.OwnDetails -> {
                                    val req = failedStep.request
                                    (req.preferredName == null || authoritative.preferredName.orEmpty().trim() == req.preferredName) &&
                                        (req.homeAddress == null || authoritative.homeAddress.orEmpty().trim() == req.homeAddress) &&
                                        (req.emergencyRelationship == null ||
                                            (authoritative.emergencyRelationship
                                                ?: authoritative.emergencyContact?.relationship).orEmpty().trim() == req.emergencyRelationship)
                                }
                                null -> false
                            }
                            if (uncertainCommitted) {
                                confirmedBranches.add(failedBranch)
                            }
                        }

                        val allRequestedConfirmed = steps.all { it.branch in confirmedBranches }
                        if (allRequestedConfirmed) {
                            _uiState.update {
                                it.copy(
                                    isSaving = false,
                                    profile = authoritative,
                                    phoneInput = authoritative.phone.orEmpty(),
                                    preferredNameInput = authoritative.preferredName.orEmpty(),
                                    homeAddressInput = authoritative.homeAddress.orEmpty(),
                                    emergencyNameInput = authoritative.emergencyContact?.name.orEmpty(),
                                    emergencyRelationshipInput = authoritative.emergencyRelationship
                                        ?: authoritative.emergencyContact?.relationship.orEmpty(),
                                    emergencyPhoneInput = authoritative.emergencyContact?.phone.orEmpty(),
                                    errorMessage = null,
                                    saveOutcome = ProfileSaveOutcome.Saved,
                                )
                            }
                            undoController?.show(
                                message = savedMessage,
                                undoClass = UndoClass.IRREVERSIBLE,
                            )
                        } else {
                            val phoneConfirmed = ProfilePatchBranch.Phone in confirmedBranches
                            val emergencyConfirmed = ProfilePatchBranch.EmergencyContact in confirmedBranches
                            val ownConfirmed = ProfilePatchBranch.OwnDetails in confirmedBranches
                            val outcome = if (confirmedBranches.isNotEmpty()) {
                                ProfileSaveOutcome.PartialFailure
                            } else {
                                ProfileSaveOutcome.Uncertain
                            }
                            val msg = if (confirmedBranches.isNotEmpty()) {
                                val savedSummary = confirmedBranches.joinToString(", ") { it.label }
                                if (uncertainNetworkFailure) {
                                    "Saved $savedSummary, but connection dropped while saving ${failedBranch.label}. Reloaded your latest profile; unsaved changes remain in the form."
                                } else {
                                    "Saved $savedSummary, but ${failedBranch.label} could not be saved: ${failureMessage.orEmpty()}"
                                }
                            } else {
                                "Connection dropped while saving ${failedBranch.label}. Checked your latest profile and the change was not saved — you can try again."
                            }
                            _uiState.update { state ->
                                state.copy(
                                    isSaving = false,
                                    profile = authoritative,
                                    phoneInput = if (phoneConfirmed) authoritative.phone.orEmpty() else state.phoneInput,
                                    emergencyNameInput = if (emergencyConfirmed) authoritative.emergencyContact?.name.orEmpty() else state.emergencyNameInput,
                                    emergencyPhoneInput = if (emergencyConfirmed) authoritative.emergencyContact?.phone.orEmpty() else state.emergencyPhoneInput,
                                    preferredNameInput = if (ownConfirmed) authoritative.preferredName.orEmpty() else state.preferredNameInput,
                                    homeAddressInput = if (ownConfirmed) authoritative.homeAddress.orEmpty() else state.homeAddressInput,
                                    emergencyRelationshipInput = if (ownConfirmed) {
                                        authoritative.emergencyRelationship
                                            ?: authoritative.emergencyContact?.relationship.orEmpty()
                                    } else {
                                        state.emergencyRelationshipInput
                                    },
                                    saveOutcome = outcome,
                                    errorMessage = msg,
                                )
                            }
                        }
                    }
                }
                is ApiResult.Failure,
                is ApiResult.NetworkError,
                -> {
                    val reloadErr = when (refreshed) {
                        is ApiResult.Failure -> refreshed.message
                        is ApiResult.NetworkError -> refreshed.message
                        else -> ""
                    }
                    val savedSummary = succeededBranches.joinToString(", ") { it.label }
                    when {
                        failedBranch == null -> {
                            _uiState.update {
                                it.copy(
                                    isSaving = false,
                                    saveOutcome = ProfileSaveOutcome.ReloadFailed,
                                    errorMessage = "Saved $savedSummary, but could not reload latest profile: $reloadErr",
                                )
                            }
                        }
                        uncertainNetworkFailure && succeededBranches.isEmpty() -> {
                            _uiState.update {
                                it.copy(
                                    isSaving = false,
                                    saveOutcome = ProfileSaveOutcome.Uncertain,
                                    errorMessage = "Connection dropped while saving ${failedBranch.label}. We could not confirm whether it was saved — refresh your profile before trying again.",
                                )
                            }
                        }
                        uncertainNetworkFailure -> {
                            _uiState.update {
                                it.copy(
                                    isSaving = false,
                                    saveOutcome = ProfileSaveOutcome.Uncertain,
                                    errorMessage = "Saved $savedSummary, but connection dropped while saving ${failedBranch.label} and your latest profile could not be reloaded. Refresh before trying again.",
                                )
                            }
                        }
                        else -> {
                            _uiState.update {
                                it.copy(
                                    isSaving = false,
                                    saveOutcome = ProfileSaveOutcome.PartialFailure,
                                    errorMessage = "Saved $savedSummary, but ${failedBranch.label} failed (${failureMessage.orEmpty()}) and latest profile could not be reloaded: $reloadErr",
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
