package space.thefive.hr.feature.attendance

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import space.thefive.hr.core.network.ApiResult
import space.thefive.hr.core.network.ApiV1Client
import space.thefive.hr.core.network.AttendanceCorrectionItem
import space.thefive.hr.core.network.AttendanceDayDetailResponse
import space.thefive.hr.core.network.AttendanceDayItem
import space.thefive.hr.core.network.AttendancePersonMonthResponse
import space.thefive.hr.core.network.AttendancePlaceSetupItem
import space.thefive.hr.core.network.AttendanceShiftItem
import space.thefive.hr.core.network.AttendanceSummary
import space.thefive.hr.core.network.AttendanceTeamDayResponse
import space.thefive.hr.core.network.AttendanceTeamPersonSummary
import space.thefive.hr.core.network.CommitCheckinAttemptRequest
import space.thefive.hr.core.network.CommitCheckinAttemptResponse
import space.thefive.hr.core.network.CreateAccessRequestBody
import space.thefive.hr.core.network.CreateCheckinAttemptRequest
import space.thefive.hr.core.network.CreateCheckinAttemptResponse
import space.thefive.hr.core.network.CreateCorrectionRequest
import space.thefive.hr.core.network.WorkingDaysResponse
import space.thefive.hr.core.ui.UndoClass
import space.thefive.hr.core.ui.UndoController
import java.util.Calendar
import java.util.Locale
import java.util.UUID

enum class LocationErrorKind {
    PermissionDenied,
    CoarseOnly,
    Unavailable,
}

enum class CameraCheckinStep {
    QrScan,
    FaceLiveness,
}

/** Attendance screen mode (`#2897`): Employee self-service vs HR/Manager Team & Setup. */
enum class AttendanceSectionMode {
    MyAttendance,
    TeamDay,
    ByPerson,
    Setup,
}

/**
 * Immutable UI state for the employee attendance and check-in screen.
 * Summary totals remain null until returned by the server (never fabricated).
 */
data class AttendanceUiState(
    val sectionMode: AttendanceSectionMode = AttendanceSectionMode.MyAttendance,
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val isBusy: Boolean = false,
    val month: String = defaultCurrentMonth(),
    val summary: AttendanceSummary? = null,
    val days: List<AttendanceDayItem> = emptyList(),
    val selectedDay: AttendanceDayDetailResponse? = null,
    val isDayDetailLoading: Boolean = false,
    val dayDetailError: String? = null,
    val errorMessage: String? = null,
    val checkinAction: String = ACTION_CHECK_IN,
    val activeAttempt: CreateCheckinAttemptResponse? = null,
    val biometricConsentRequired: Boolean = false,
    val geofenceBlocked: Boolean = false,
    val checkinErrorCode: String? = null,
    val checkinErrorMessage: String? = null,
    val lastCommit: CommitCheckinAttemptResponse? = null,
    val corrections: List<AttendanceCorrectionItem> = emptyList(),
    val showCorrectionDialog: Boolean = false,
    val correctionDate: String = "",
    val correctionType: String = CORRECTION_CHECK_IN,
    val correctionRequestedTime: String = "",
    val correctionRequestedOutTime: String = "",
    val correctionReason: String = "",
    val correctionValidationError: String? = null,
    val correctionSubmitError: String? = null,
    val correctionSubmittedSuccess: Boolean = false,
    val showRequestAccessDialog: Boolean = false,
    val accessRequestPending: Boolean = false,
    val isSubmittingAccessRequest: Boolean = false,
    val isReadingLocation: Boolean = false,
    val lastLocationFix: LocationFix? = null,
    val locationError: LocationErrorKind? = null,
    val showLocationRationale: Boolean = false,
    val showCameraRationale: Boolean = false,
    val pendingCameraStep: CameraCheckinStep? = null,
    val pendingCheckinAction: String = ACTION_CHECK_IN,
    val activeQrScanner: Boolean = false,
    val activeFaceLiveness: Boolean = false,
    val livenessErrorMessage: String? = null,
    // Wave 2A HR/Manager Team & Setup states (loaded lazily on mode switch)
    val teamDayLoading: Boolean = false,
    val teamDayDenied: Boolean = false,
    val teamDayError: String? = null,
    val teamDay: AttendanceTeamDayResponse? = null,
    val teamDayFilter: String = "all",
    val teamPeopleLoading: Boolean = false,
    val teamPeopleDenied: Boolean = false,
    val teamPeopleError: String? = null,
    val teamPeople: List<AttendanceTeamPersonSummary> = emptyList(),
    val teamPeopleQuery: String = "",
    val selectedPersonMonth: AttendancePersonMonthResponse? = null,
    val isPersonMonthLoading: Boolean = false,
    val setupLoading: Boolean = false,
    val setupDenied: Boolean = false,
    val setupError: String? = null,
    val setupPlaces: List<AttendancePlaceSetupItem> = emptyList(),
    val setupShifts: List<AttendanceShiftItem> = emptyList(),
    val workingDays: WorkingDaysResponse? = null,
) {
    companion object {
        const val ACTION_CHECK_IN = "check_in"
        const val ACTION_CHECK_OUT = "check_out"
        const val CORRECTION_CHECK_IN = "check_in"
        const val CORRECTION_CHECK_OUT = "check_out"
        const val CORRECTION_BOTH = "both"
        const val ERROR_CAMERA_PERMISSION_DENIED = "camera_permission_denied"
        const val ERROR_INVALID_QR = "invalid_qr_token"
        const val ERROR_LIVENESS_FAILED = "liveness_failed"

        fun defaultCurrentMonth(): String {
            val cal = Calendar.getInstance()
            val year = cal.get(Calendar.YEAR)
            val month = cal.get(Calendar.MONTH) + 1
            return String.format(Locale.US, "%04d-%02d", year, month)
        }
    }
}

/**
 * State holder for employee self-service attendance: monthly summary, day detail,
 * check-in attempt + commit (with GPS, Office QR, Face Liveness, consent, and geofence states),
 * and correction requests.
 */
class AttendanceViewModel(
    private val apiClient: ApiV1Client,
    private val undoController: UndoController? = null,
    private val locationProvider: CheckinLocationProvider? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AttendanceUiState())
    val uiState: StateFlow<AttendanceUiState> = _uiState.asStateFlow()

    /** Loads the monthly attendance log and the employee's pending corrections. */
    fun loadAttendance(month: String = _uiState.value.month, isRefresh: Boolean = false) {
        loadMonth(month, isRefresh = isRefresh)
        loadCorrections()
    }

    /** Loads `/v1/attendance/month` for the requested `YYYY-MM` period. */
    fun loadMonth(month: String = _uiState.value.month, isRefresh: Boolean = false) {
        viewModelScope.launch {
            val keepExisting = isRefresh && !_uiState.value.isLoading && _uiState.value.errorMessage == null
            _uiState.update {
                it.copy(
                    isLoading = !keepExisting,
                    isRefreshing = keepExisting,
                    month = month,
                    errorMessage = null,
                )
            }
            when (val result = apiClient.fetchAttendanceMonth(month = month)) {
                is ApiResult.Success -> {
                    val data = result.data
                    _uiState.update { state ->
                        state.copy(
                            isLoading = false,
                            isRefreshing = false,
                            month = data.month.ifBlank { month },
                            summary = data.summary,
                            days = data.days,
                            errorMessage = null,
                        )
                    }
                }
                is ApiResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            errorMessage = result.message,
                        )
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            errorMessage = result.message,
                        )
                    }
                }
            }
        }
    }

    /** Loads `/v1/attendance/day` for the selected calendar date. */
    fun loadDayDetail(date: String) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isDayDetailLoading = true,
                    dayDetailError = null,
                )
            }
            when (val result = apiClient.fetchAttendanceDay(date = date)) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isDayDetailLoading = false,
                            selectedDay = result.data,
                            dayDetailError = null,
                        )
                    }
                }
                is ApiResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isDayDetailLoading = false,
                            dayDetailError = result.message,
                        )
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update {
                        it.copy(
                            isDayDetailLoading = false,
                            dayDetailError = result.message,
                        )
                    }
                }
            }
        }
    }

    fun dismissDayDetail() {
        _uiState.update {
            it.copy(
                selectedDay = null,
                isDayDetailLoading = false,
                dayDetailError = null,
            )
        }
    }

    /**
     * Initiates a foreground GPS-backed check-in / check-out attempt.
     * Falls back directly to [startCheckinAttempt] if no [CheckinLocationProvider] is bound.
     */
    fun requestGpsCheckin(action: String = _uiState.value.checkinAction) {
        _uiState.update {
            it.copy(
                pendingCheckinAction = action,
                locationError = null,
                showLocationRationale = false,
                livenessErrorMessage = null,
                checkinErrorCode = null,
                checkinErrorMessage = null,
                biometricConsentRequired = false,
                geofenceBlocked = false,
            )
        }
        val provider = locationProvider
        if (provider == null) {
            startCheckinAttempt(action = action)
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isReadingLocation = true) }
            val result = try {
                provider.readCurrentFix()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                LocationReadResult.Unavailable
            }
            when (result) {
                is LocationReadResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isReadingLocation = false,
                            lastLocationFix = result.fix,
                            locationError = null,
                        )
                    }
                    startCheckinAttempt(
                        action = action,
                        latitude = result.fix.latitude,
                        longitude = result.fix.longitude,
                        accuracyMeters = result.fix.accuracyMeters,
                    )
                }
                LocationReadResult.PermissionMissing -> {
                    _uiState.update {
                        it.copy(
                            isReadingLocation = false,
                            showLocationRationale = true,
                        )
                    }
                }
                LocationReadResult.CoarseOnly -> {
                    _uiState.update {
                        it.copy(
                            isReadingLocation = false,
                            locationError = LocationErrorKind.CoarseOnly,
                        )
                    }
                }
                LocationReadResult.Unavailable -> {
                    _uiState.update {
                        it.copy(
                            isReadingLocation = false,
                            locationError = LocationErrorKind.Unavailable,
                        )
                    }
                }
            }
        }
    }

    /** Handles the OS location permission result after rationale confirmation. */
    fun onLocationPermissionResult(fineGranted: Boolean, coarseGranted: Boolean) {
        _uiState.update { it.copy(showLocationRationale = false) }
        if (fineGranted) {
            requestGpsCheckin(_uiState.value.pendingCheckinAction)
        } else {
            _uiState.update {
                it.copy(
                    locationError = if (coarseGranted) {
                        LocationErrorKind.CoarseOnly
                    } else {
                        LocationErrorKind.PermissionDenied
                    },
                )
            }
        }
    }

    fun dismissLocationRationale() {
        _uiState.update { it.copy(showLocationRationale = false) }
    }

    fun dismissLocationError() {
        _uiState.update { it.copy(locationError = null) }
    }

    /** Opens the office QR scanner or displays the camera rationale dialog first. */
    fun requestOfficeQrScan(
        action: String = _uiState.value.pendingCheckinAction,
        cameraGranted: Boolean,
    ) {
        _uiState.update {
            it.copy(
                pendingCheckinAction = action,
                locationError = null,
                geofenceBlocked = false,
                livenessErrorMessage = null,
                checkinErrorCode = null,
                checkinErrorMessage = null,
            )
        }
        if (cameraGranted) {
            _uiState.update {
                it.copy(
                    activeQrScanner = true,
                    showCameraRationale = false,
                    pendingCameraStep = null,
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    pendingCameraStep = CameraCheckinStep.QrScan,
                    showCameraRationale = true,
                )
            }
        }
    }

    /** Handles the OS camera permission result and continues into QR or Face Liveness. */
    fun onCameraPermissionResult(granted: Boolean) {
        val step = _uiState.value.pendingCameraStep
        _uiState.update {
            it.copy(
                showCameraRationale = false,
                pendingCameraStep = null,
            )
        }
        if (granted) {
            when (step) {
                CameraCheckinStep.QrScan -> {
                    _uiState.update {
                        it.copy(
                            activeQrScanner = true,
                            checkinErrorCode = null,
                            checkinErrorMessage = null,
                        )
                    }
                }
                CameraCheckinStep.FaceLiveness -> {
                    _uiState.update {
                        it.copy(
                            activeFaceLiveness = true,
                            livenessErrorMessage = null,
                            checkinErrorCode = null,
                            checkinErrorMessage = null,
                        )
                    }
                }
                null -> Unit
            }
        } else {
            _uiState.update {
                it.copy(
                    checkinErrorCode = AttendanceUiState.ERROR_CAMERA_PERMISSION_DENIED,
                    checkinErrorMessage = AttendanceUiState.ERROR_CAMERA_PERMISSION_DENIED,
                    livenessErrorMessage = if (step == CameraCheckinStep.FaceLiveness) {
                        AttendanceUiState.ERROR_CAMERA_PERMISSION_DENIED
                    } else {
                        it.livenessErrorMessage
                    },
                )
            }
        }
    }

    fun dismissCameraRationale() {
        _uiState.update {
            it.copy(
                showCameraRationale = false,
                pendingCameraStep = null,
            )
        }
    }

    /** Accepts a scanned office QR payload and opens a check-in attempt using `qrToken`. */
    fun onQrCodeScanned(rawToken: String) {
        val token = rawToken.trim()
        _uiState.update { it.copy(activeQrScanner = false) }
        if (token.isBlank()) {
            _uiState.update {
                it.copy(
                    checkinErrorCode = AttendanceUiState.ERROR_INVALID_QR,
                    checkinErrorMessage = AttendanceUiState.ERROR_INVALID_QR,
                )
            }
            return
        }
        startCheckinAttempt(
            action = _uiState.value.pendingCheckinAction,
            qrToken = token,
        )
    }

    fun cancelQrScanner() {
        _uiState.update { it.copy(activeQrScanner = false) }
    }

    /** Opens the Face Liveness overlay or displays the camera rationale dialog first. */
    fun openFaceLiveness(cameraGranted: Boolean) {
        if (_uiState.value.activeAttempt == null) return
        _uiState.update { it.copy(livenessErrorMessage = null) }
        if (cameraGranted) {
            _uiState.update {
                it.copy(
                    activeFaceLiveness = true,
                    showCameraRationale = false,
                    pendingCameraStep = null,
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    pendingCameraStep = CameraCheckinStep.FaceLiveness,
                    showCameraRationale = true,
                )
            }
        }
    }

    /** Closes the Face Liveness overlay, confirms liveness when a session exists, and commits the attempt. */
    fun onFaceLivenessCompleted() {
        val attempt = _uiState.value.activeAttempt
        _uiState.update {
            it.copy(
                activeFaceLiveness = false,
                livenessErrorMessage = null,
            )
        }
        if (attempt != null && !attempt.livenessSessionId.isNullOrBlank()) {
            viewModelScope.launch {
                _uiState.update { it.copy(isBusy = true, checkinErrorCode = null, checkinErrorMessage = null) }
                when (val confirmRes = apiClient.confirmCheckinAttempt(attempt.attemptId)) {
                    is ApiResult.Success -> commitCheckinAttempt(livenessPassed = true, consentGranted = true)
                    is ApiResult.Failure -> _uiState.update {
                        it.copy(
                            isBusy = false,
                            livenessErrorMessage = confirmRes.message.ifBlank { AttendanceUiState.ERROR_LIVENESS_FAILED },
                            checkinErrorCode = confirmRes.code,
                            checkinErrorMessage = confirmRes.message,
                        )
                    }
                    is ApiResult.NetworkError -> _uiState.update {
                        it.copy(
                            isBusy = false,
                            livenessErrorMessage = confirmRes.message,
                            checkinErrorCode = "network_error",
                            checkinErrorMessage = confirmRes.message,
                        )
                    }
                }
            }
        } else {
            commitCheckinAttempt(livenessPassed = true, consentGranted = true)
        }
    }

    /** Closes the Face Liveness overlay while keeping the active attempt for Retry or Cancel. */
    fun onFaceLivenessFailed(message: String?) {
        _uiState.update {
            it.copy(
                activeFaceLiveness = false,
                livenessErrorMessage = message?.takeIf { msg -> msg.isNotBlank() }
                    ?: AttendanceUiState.ERROR_LIVENESS_FAILED,
            )
        }
    }

    fun cancelFaceLiveness() {
        _uiState.update { it.copy(activeFaceLiveness = false) }
    }

    /** Opens a check-in or check-out attempt and evaluates liveness/consent/geofence gates. */
    fun startCheckinAttempt(
        action: String = _uiState.value.checkinAction,
        latitude: Double? = null,
        longitude: Double? = null,
        accuracyMeters: Double? = null,
        qrToken: String? = null,
        idempotencyKey: String = UUID.randomUUID().toString(),
    ) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isBusy = true,
                    checkinAction = action,
                    locationError = null,
                    showLocationRationale = false,
                    activeFaceLiveness = false,
                    livenessErrorMessage = null,
                    checkinErrorCode = null,
                    checkinErrorMessage = null,
                    biometricConsentRequired = false,
                    geofenceBlocked = false,
                    lastCommit = null,
                )
            }
            val req = CreateCheckinAttemptRequest(
                action = action,
                latitude = latitude,
                longitude = longitude,
                accuracyMeters = accuracyMeters,
                qrToken = qrToken,
            )
            when (val result = apiClient.createCheckinAttempt(req, idempotencyKey = idempotencyKey)) {
                is ApiResult.Success -> {
                    val data = result.data
                    val geoBlocked = data.geofenceStatus.equals("outside", ignoreCase = true) ||
                        data.geofenceStatus.equals("outside_area", ignoreCase = true)
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            activeAttempt = data,
                            biometricConsentRequired = data.requiresConsent,
                            geofenceBlocked = geoBlocked,
                            checkinErrorCode = when {
                                data.requiresConsent -> "biometric_consent_required"
                                geoBlocked -> "geofence_outside_area"
                                else -> null
                            },
                            checkinErrorMessage = if (data.requiresConsent || geoBlocked) {
                                data.message
                            } else {
                                null
                            },
                        )
                    }
                }
                is ApiResult.Failure -> {
                    val code = result.code.lowercase(Locale.US)
                    val consentRefused = code.contains("consent")
                    val geoBlocked = code.contains("geofence") || code.contains("outside") || code.contains("location")
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            activeAttempt = null,
                            biometricConsentRequired = consentRefused,
                            geofenceBlocked = geoBlocked,
                            checkinErrorCode = result.code,
                            checkinErrorMessage = result.message,
                        )
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            activeAttempt = null,
                            checkinErrorCode = "network_error",
                            checkinErrorMessage = result.message,
                        )
                    }
                }
            }
        }
    }

    /** Commits the currently open check-in attempt using the provided `Idempotency-Key`. */
    fun commitCheckinAttempt(
        livenessPassed: Boolean = true,
        consentGranted: Boolean = true,
        proofToken: String? = null,
        note: String? = null,
        toastMessage: String = "Attendance recorded",
        idempotencyKey: String = UUID.randomUUID().toString(),
    ) {
        val attempt = _uiState.value.activeAttempt ?: return
        if (!consentGranted) {
            recordBiometricConsentRefusal()
            return
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isBusy = true,
                    checkinErrorCode = null,
                    checkinErrorMessage = null,
                    biometricConsentRequired = false,
                )
            }
            val req = CommitCheckinAttemptRequest(
                livenessPassed = livenessPassed,
                consentGranted = consentGranted,
                proofToken = proofToken,
                note = note,
            )
            when (
                val result = apiClient.commitCheckinAttempt(
                    attemptId = attempt.attemptId,
                    request = req,
                    idempotencyKey = idempotencyKey,
                )
            ) {
                is ApiResult.Success -> {
                    val commit = result.data
                    val nextAction = if (commit.action == AttendanceUiState.ACTION_CHECK_IN) {
                        AttendanceUiState.ACTION_CHECK_OUT
                    } else {
                        AttendanceUiState.ACTION_CHECK_IN
                    }
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            activeAttempt = null,
                            lastCommit = commit,
                            checkinAction = nextAction,
                            biometricConsentRequired = false,
                            geofenceBlocked = false,
                            checkinErrorCode = null,
                            checkinErrorMessage = null,
                        )
                    }
                    undoController?.show(
                        message = toastMessage,
                        undoClass = UndoClass.IRREVERSIBLE,
                    )
                }
                is ApiResult.Failure -> {
                    val code = result.code.lowercase(Locale.US)
                    val consentRefused = code.contains("consent")
                    val geoBlocked = code.contains("geofence") || code.contains("outside")
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            biometricConsentRequired = consentRefused,
                            geofenceBlocked = geoBlocked,
                            checkinErrorCode = result.code,
                            checkinErrorMessage = result.message,
                        )
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            checkinErrorCode = "network_error",
                            checkinErrorMessage = result.message,
                        )
                    }
                }
            }
        }
    }

    /** Records an explicit biometric consent refusal without committing any punch. */
    fun recordBiometricConsentRefusal(
        message: String = "Biometric consent is required before completing check-in.",
    ) {
        _uiState.update {
            it.copy(
                isBusy = false,
                activeAttempt = null,
                biometricConsentRequired = true,
                checkinErrorCode = "biometric_consent_refused",
                checkinErrorMessage = message,
            )
        }
    }

    fun cancelActiveAttempt() {
        _uiState.update {
            it.copy(
                activeAttempt = null,
                activeFaceLiveness = false,
                livenessErrorMessage = null,
                checkinErrorCode = null,
                checkinErrorMessage = null,
                biometricConsentRequired = false,
                geofenceBlocked = false,
            )
        }
    }

    /** Loads the employee's own attendance correction requests. */
    fun loadCorrections() {
        viewModelScope.launch {
            when (val result = apiClient.fetchMyCorrections()) {
                is ApiResult.Success -> {
                    _uiState.update { it.copy(corrections = result.data.items) }
                }
                is ApiResult.Failure,
                is ApiResult.NetworkError,
                -> Unit
            }
        }
    }

    fun openCorrectionDialog(defaultDate: String = "") {
        _uiState.update {
            it.copy(
                showCorrectionDialog = true,
                correctionDate = defaultDate.ifBlank { it.selectedDay?.date.orEmpty() },
                correctionType = AttendanceUiState.CORRECTION_CHECK_IN,
                correctionRequestedTime = "",
                correctionRequestedOutTime = "",
                correctionReason = "",
                correctionValidationError = null,
                correctionSubmitError = null,
                correctionSubmittedSuccess = false,
            )
        }
    }

    fun dismissCorrectionDialog() {
        _uiState.update {
            it.copy(
                showCorrectionDialog = false,
                correctionValidationError = null,
                correctionSubmitError = null,
            )
        }
    }

    fun onCorrectionDateChanged(value: String) {
        _uiState.update { it.copy(correctionDate = value, correctionValidationError = null) }
    }

    fun onCorrectionTypeChanged(value: String) {
        _uiState.update { it.copy(correctionType = value, correctionValidationError = null) }
    }

    fun onCorrectionTimeChanged(value: String) {
        _uiState.update { it.copy(correctionRequestedTime = value, correctionValidationError = null) }
    }

    fun onCorrectionOutTimeChanged(value: String) {
        _uiState.update { it.copy(correctionRequestedOutTime = value, correctionValidationError = null) }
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
                    sectionKey = "attendance",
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

    fun onCorrectionReasonChanged(value: String) {
        _uiState.update { it.copy(correctionReason = value, correctionValidationError = null) }
    }

    /** Validates and submits a correction request with an `Idempotency-Key`. */
    fun submitCorrection(
        toastMessage: String = "Correction request submitted",
        idempotencyKey: String = UUID.randomUUID().toString(),
    ) {
        val current = _uiState.value
        val date = current.correctionDate.trim()
        val timeIn = current.correctionRequestedTime.trim()
        val timeOut = current.correctionRequestedOutTime.trim()
        val time = if (current.correctionType == AttendanceUiState.CORRECTION_BOTH && timeOut.isNotBlank()) {
            "$timeIn - $timeOut"
        } else {
            timeIn
        }
        val reason = current.correctionReason.trim()
        if (date.isBlank() || timeIn.isBlank() || reason.isBlank()) {
            _uiState.update {
                it.copy(correctionValidationError = "required")
            }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isBusy = true,
                    correctionValidationError = null,
                    correctionSubmitError = null,
                )
            }
            val req = CreateCorrectionRequest(
                date = date,
                correctionType = current.correctionType,
                requestedTime = time,
                reason = reason,
            )
            when (val result = apiClient.createCorrection(req, idempotencyKey = idempotencyKey)) {
                is ApiResult.Success -> {
                    val created = result.data
                    val item = AttendanceCorrectionItem(
                        id = created.id,
                        date = created.date.ifBlank { date },
                        correctionType = created.correctionType.ifBlank { current.correctionType },
                        requestedTime = created.requestedTime.ifBlank { time },
                        reason = created.reason.ifBlank { reason },
                        status = created.status.ifBlank { "pending" },
                    )
                    _uiState.update { state ->
                        state.copy(
                            isBusy = false,
                            showCorrectionDialog = false,
                            correctionSubmittedSuccess = true,
                            corrections = listOf(item) + state.corrections,
                            correctionSubmitError = null,
                        )
                    }
                    undoController?.show(
                        message = toastMessage,
                        undoClass = UndoClass.SERVER_COMPENSATING,
                        onUndo = {
                            loadCorrections()
                        },
                    )
                }
                is ApiResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            correctionSubmitError = result.message,
                        )
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            correctionSubmitError = result.message,
                        )
                    }
                }
            }
        }
    }

    // ---- Wave 2A HR / Manager Team Day, By Person, and Check-in Setup ----

    fun selectSectionMode(mode: AttendanceSectionMode) {
        _uiState.update { it.copy(sectionMode = mode) }
        when (mode) {
            AttendanceSectionMode.MyAttendance -> {
                if (_uiState.value.summary == null && !_uiState.value.isLoading) {
                    loadAttendance()
                }
            }
            AttendanceSectionMode.TeamDay -> loadTeamDay()
            AttendanceSectionMode.ByPerson -> loadTeamPeople()
            AttendanceSectionMode.Setup -> loadAttendanceSetup()
        }
    }

    fun selectTeamDayFilter(filter: String) {
        _uiState.update { it.copy(teamDayFilter = filter) }
    }

    fun onTeamPeopleQueryChanged(query: String) {
        _uiState.update { it.copy(teamPeopleQuery = query) }
    }

    fun loadTeamDay(date: String? = null) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(teamDayLoading = true, teamDayDenied = false, teamDayError = null)
            }
            when (val res = apiClient.fetchAttendanceTeamDay(date = date)) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(teamDayLoading = false, teamDay = res.data, teamDayError = null)
                    }
                }
                is ApiResult.Failure -> {
                    if (res.statusCode == 403) {
                        _uiState.update { it.copy(teamDayLoading = false, teamDayDenied = true) }
                    } else {
                        _uiState.update { it.copy(teamDayLoading = false, teamDayError = res.message) }
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update { it.copy(teamDayLoading = false, teamDayError = res.message) }
                }
            }
        }
    }

    fun loadTeamPeople() {
        viewModelScope.launch {
            _uiState.update {
                it.copy(teamPeopleLoading = true, teamPeopleDenied = false, teamPeopleError = null)
            }
            when (val res = apiClient.fetchAttendanceTeamPeople()) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(teamPeopleLoading = false, teamPeople = res.data.people)
                    }
                }
                is ApiResult.Failure -> {
                    if (res.statusCode == 403) {
                        _uiState.update { it.copy(teamPeopleLoading = false, teamPeopleDenied = true) }
                    } else {
                        _uiState.update { it.copy(teamPeopleLoading = false, teamPeopleError = res.message) }
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update { it.copy(teamPeopleLoading = false, teamPeopleError = res.message) }
                }
            }
        }
    }

    fun openPersonMonth(employeeId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isPersonMonthLoading = true, selectedPersonMonth = null) }
            val res = apiClient.fetchAttendancePersonMonth(employeeId = employeeId, month = _uiState.value.month)
            if (res is ApiResult.Success) {
                _uiState.update { it.copy(isPersonMonthLoading = false, selectedPersonMonth = res.data) }
            } else {
                _uiState.update { it.copy(isPersonMonthLoading = false) }
            }
        }
    }

    fun dismissPersonMonth() {
        _uiState.update { it.copy(selectedPersonMonth = null, isPersonMonthLoading = false) }
    }

    fun loadAttendanceSetup() {
        viewModelScope.launch {
            _uiState.update {
                it.copy(setupLoading = true, setupDenied = false, setupError = null)
            }
            val placesRes = apiClient.fetchAttendancePlacesSetup()
            val shiftsRes = apiClient.fetchAttendanceShifts()
            val weekRes = apiClient.fetchAttendanceWorkingDays()
            val allDenied = (placesRes is ApiResult.Failure && placesRes.statusCode == 403) &&
                (shiftsRes is ApiResult.Failure && shiftsRes.statusCode == 403)
            if (allDenied) {
                _uiState.update { it.copy(setupLoading = false, setupDenied = true) }
                return@launch
            }
            val places = (placesRes as? ApiResult.Success)?.data?.places.orEmpty()
            val shifts = (shiftsRes as? ApiResult.Success)?.data?.shifts.orEmpty()
            val week = (weekRes as? ApiResult.Success)?.data
            val err = when {
                placesRes is ApiResult.Success || shiftsRes is ApiResult.Success || weekRes is ApiResult.Success -> null
                placesRes is ApiResult.Failure -> placesRes.message
                placesRes is ApiResult.NetworkError -> placesRes.message
                else -> null
            }
            _uiState.update {
                it.copy(
                    setupLoading = false,
                    setupPlaces = places,
                    setupShifts = shifts,
                    workingDays = week,
                    setupError = err,
                )
            }
        }
    }
}
