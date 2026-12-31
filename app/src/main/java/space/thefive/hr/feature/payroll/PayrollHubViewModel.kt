package space.thefive.hr.feature.payroll

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import space.thefive.hr.core.network.ApiResult
import space.thefive.hr.core.network.ApiV1Client
import space.thefive.hr.core.network.CreateAccessRequestBody
import space.thefive.hr.core.network.PayrollAdjustmentRequest
import space.thefive.hr.core.network.PayrollRunDetailResponse
import space.thefive.hr.core.network.PayrollRunEmployeeItem
import space.thefive.hr.core.network.PayrollRunSummary
import space.thefive.hr.core.network.PayrollSettingsData
import space.thefive.hr.core.network.PayrollTransitionRequest
import space.thefive.hr.core.network.UpdatePayrollSettingsRequest
import space.thefive.hr.core.network.parseDecimalToMinorUnits
import space.thefive.hr.core.ui.UndoClass
import space.thefive.hr.core.ui.UndoController
import java.util.Locale
import java.util.UUID

/**
 * Critical state-transition actions on a payroll run that always require
 * explicit user confirmation via `phr_critical_confirm_dialog` before calling the server.
 */
enum class PayrollCriticalAction {
    Approve,
    MarkPaid,
    Reopen,
}

/**
 * Immutable UI state for Slice 5B HR Payroll Hub.
 */
data class PayrollHubUiState(
    val isLoading: Boolean = true,
    val isBusy: Boolean = false,
    val isCalculating: Boolean = false,
    val runs: List<PayrollRunSummary> = emptyList(),
    val selectedRunId: String? = null,
    val runDetail: PayrollRunDetailResponse? = null,
    val selectedEmployee: PayrollRunEmployeeItem? = null,
    val showPeriodPicker: Boolean = false,
    val pendingCriticalAction: PayrollCriticalAction? = null,
    val showAdjustmentDialog: Boolean = false,
    val adjustmentKind: String = KIND_BONUS,
    val adjustmentLabel: String = "",
    val adjustmentAmountInput: String = "",
    val adjustmentValidationError: String? = null,
    val showSettingsSheet: Boolean = false,
    val settings: PayrollSettingsData? = null,
    val isLoadingSettings: Boolean = false,
    val isSavingSettings: Boolean = false,
    val settingsError: String? = null,
    val errorMessage: String? = null,
    val isDenied: Boolean = false,
    val showRequestAccessDialog: Boolean = false,
    val grantorCount: Int = 0,
    val accessRequestPending: Boolean = false,
    val isSubmittingAccessRequest: Boolean = false,
) {
    private val normalizedStatus: String
        get() = runDetail?.run?.status?.trim()?.lowercase(Locale.US).orEmpty()

    val hasBlockingBlockers: Boolean
        get() = runDetail?.blockers?.any { it.blocking } == true

    val hasDraftOnlyBlockers: Boolean
        get() = runDetail?.blockers?.any { it.draftOnly } == true

    val canApprove: Boolean
        get() = runDetail != null &&
            normalizedStatus in APPROVABLE_STATUSES &&
            !hasBlockingBlockers

    val canMarkPaid: Boolean
        get() = runDetail != null &&
            normalizedStatus == STATUS_APPROVED &&
            !hasBlockingBlockers

    val canReopen: Boolean
        get() = runDetail != null &&
            normalizedStatus in REOPENABLE_STATUSES

    val canEditDraftItems: Boolean
        get() = runDetail != null && normalizedStatus == STATUS_DRAFT

    companion object {
        const val STATUS_DRAFT = "draft"
        const val STATUS_REVIEWED = "reviewed"
        const val STATUS_APPROVED = "approved"
        const val STATUS_PAID = "paid"

        val APPROVABLE_STATUSES = setOf(STATUS_DRAFT, STATUS_REVIEWED)
        val REOPENABLE_STATUSES = setOf(STATUS_REVIEWED, STATUS_APPROVED)

        const val KIND_BONUS = "bonus"
        const val KIND_DEDUCTION = "deduction"

        const val MAX_ADJUSTMENT_LABEL_LENGTH = 80
        const val MIN_PAYDAY_OF_MONTH = 1
        const val MAX_PAYDAY_OF_MONTH = 31

        const val ERROR_CONFLICT = "phr_error_conflict"
        const val ERROR_NETWORK = "phr_error_network"
        const val ERROR_GENERIC = "phr_error_generic"
        const val ERROR_ADJUSTMENT_LABEL_REQUIRED = "phr_error_adj_label_required"
        const val ERROR_ADJUSTMENT_AMOUNT_INVALID = "phr_error_adj_amount_invalid"
        const val ERROR_PAYDAY_INVALID = "phr_error_payday_invalid"
        const val ACTION_SAVED_MARKER = "phr_action_saved"
    }
}

/**
 * State holder for Slice 5B HR Payroll Hub:
 * loads payroll runs and active run detail, enforces two-step confirmation for irreversible
 * approve/pay/reopen transitions with `Idempotency-Key` and `expectedVersion`,
 * handles draft adjustments and employee removal using integer minor units (`Long`),
 * optimistically updates settings with rollback on error/`409`, and wires `403` to `RequestAccessDialog`.
 */
class PayrollHubViewModel(
    private val apiClient: ApiV1Client,
    private val undoController: UndoController? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow(PayrollHubUiState())
    val uiState: StateFlow<PayrollHubUiState> = _uiState.asStateFlow()

    /** Loads all payroll runs and fetches detail for [preferredRunId] or the latest/selected run. */
    fun loadRuns(preferredRunId: String? = null) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    errorMessage = null,
                    isDenied = false,
                )
            }
            when (val runsResult = apiClient.fetchPayrollRuns()) {
                is ApiResult.Success -> {
                    val runs = runsResult.data.runs
                    val grantorCount = runsResult.data.grantorCount ?: _uiState.value.grantorCount
                    val targetRunId = preferredRunId?.takeIf { id -> runs.any { it.id == id } }
                        ?: _uiState.value.selectedRunId?.takeIf { id -> runs.any { it.id == id } }
                        ?: runs.firstOrNull()?.id

                    if (targetRunId == null) {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                runs = emptyList(),
                                selectedRunId = null,
                                runDetail = null,
                                grantorCount = grantorCount,
                                errorMessage = null,
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                runs = runs,
                                selectedRunId = targetRunId,
                                grantorCount = grantorCount,
                            )
                        }
                        loadRunDetailInternal(targetRunId)
                    }
                }
                is ApiResult.Failure -> handleTopLevelFailure(runsResult)
                is ApiResult.NetworkError -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = PayrollHubUiState.ERROR_NETWORK,
                        )
                    }
                }
            }
        }
    }

    fun openPeriodPicker() {
        if (_uiState.value.runs.isEmpty()) return
        _uiState.update { it.copy(showPeriodPicker = true) }
    }

    fun dismissPeriodPicker() {
        _uiState.update { it.copy(showPeriodPicker = false) }
    }

    /** Switches the active payroll run and reloads its detail from the server. */
    fun selectRun(runId: String) {
        val current = _uiState.value
        if (runId == current.selectedRunId &&
            current.runDetail?.run?.id == runId &&
            !current.isLoading &&
            current.errorMessage == null
        ) {
            _uiState.update { it.copy(showPeriodPicker = false) }
            return
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    selectedRunId = runId,
                    showPeriodPicker = false,
                    selectedEmployee = null,
                    pendingCriticalAction = null,
                    showAdjustmentDialog = false,
                    errorMessage = null,
                )
            }
            loadRunDetailInternal(runId)
        }
    }

    /** Opens the explicit critical confirmation dialog; never mutates directly on single tap. */
    fun requestCriticalAction(action: PayrollCriticalAction) {
        val current = _uiState.value
        if (current.isBusy) return
        val allowed = when (action) {
            PayrollCriticalAction.Approve -> current.canApprove
            PayrollCriticalAction.MarkPaid -> current.canMarkPaid
            PayrollCriticalAction.Reopen -> current.canReopen
        }
        if (!allowed) return
        _uiState.update {
            it.copy(
                pendingCriticalAction = action,
                errorMessage = null,
            )
        }
    }

    fun dismissCriticalAction() {
        _uiState.update { it.copy(pendingCriticalAction = null) }
    }

    /** Triggers server-side draft payroll calculation against `POST /v1/payroll/runs/{id}/calculate`. */
    fun calculateCurrentRun() {
        val current = _uiState.value
        val runId = current.runDetail?.run?.id ?: return
        if (current.isBusy || current.isCalculating || !current.canEditDraftItems) return
        viewModelScope.launch {
            _uiState.update { it.copy(isCalculating = true, errorMessage = null) }
            when (
                val res = apiClient.calculatePayrollRun(
                    runId = runId,
                    idempotencyKey = UUID.randomUUID().toString(),
                )
            ) {
                is ApiResult.Success -> {
                    _uiState.update { it.copy(isCalculating = false) }
                    loadRunDetailInternal(runId)
                }
                is ApiResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isCalculating = false,
                            errorMessage = resolveFailureMarker(res),
                        )
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update {
                        it.copy(
                            isCalculating = false,
                            errorMessage = PayrollHubUiState.ERROR_NETWORK,
                        )
                    }
                }
            }
        }
    }

    /**
     * Executes the pending critical transition (`Approve`, `MarkPaid`, or `Reopen`) after explicit
     * user confirmation, attaching `Idempotency-Key` and `expectedVersion`.
     */
    fun confirmCriticalAction(
        savedMessage: String = "",
        idempotencyKey: String = UUID.randomUUID().toString(),
    ) {
        val current = _uiState.value
        if (current.isBusy) return
        val action = current.pendingCriticalAction ?: return
        val detail = current.runDetail ?: return

        val allowed = when (action) {
            PayrollCriticalAction.Approve -> current.canApprove
            PayrollCriticalAction.MarkPaid -> current.canMarkPaid
            PayrollCriticalAction.Reopen -> current.canReopen
        }
        if (!allowed) {
            _uiState.update { it.copy(pendingCriticalAction = null) }
            return
        }

        val request = PayrollTransitionRequest(expectedVersion = detail.run.version)
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            val result = when (action) {
                PayrollCriticalAction.Approve -> apiClient.approvePayrollRun(
                    runId = detail.run.id,
                    request = request,
                    idempotencyKey = idempotencyKey,
                )
                PayrollCriticalAction.MarkPaid -> apiClient.markPayrollRunPaid(
                    runId = detail.run.id,
                    request = request,
                    idempotencyKey = idempotencyKey,
                )
                PayrollCriticalAction.Reopen -> apiClient.reopenPayrollRun(
                    runId = detail.run.id,
                    request = request,
                    idempotencyKey = idempotencyKey,
                )
            }
            handleRunMutationResult(
                result = result,
                runId = detail.run.id,
                savedMessage = savedMessage,
                clearPendingCritical = true,
            )
        }
    }

    fun selectEmployee(employee: PayrollRunEmployeeItem) {
        _uiState.update {
            it.copy(
                selectedEmployee = employee,
                showAdjustmentDialog = false,
                adjustmentValidationError = null,
            )
        }
    }

    fun dismissEmployee() {
        _uiState.update {
            it.copy(
                selectedEmployee = null,
                showAdjustmentDialog = false,
                adjustmentValidationError = null,
            )
        }
    }

    fun openAdjustmentDialog() {
        val current = _uiState.value
        if (current.selectedEmployee == null || !current.canEditDraftItems) return
        _uiState.update {
            it.copy(
                showAdjustmentDialog = true,
                adjustmentKind = PayrollHubUiState.KIND_BONUS,
                adjustmentLabel = "",
                adjustmentAmountInput = "",
                adjustmentValidationError = null,
            )
        }
    }

    fun dismissAdjustmentDialog() {
        _uiState.update {
            it.copy(
                showAdjustmentDialog = false,
                adjustmentValidationError = null,
            )
        }
    }

    fun onAdjustmentKindChanged(kind: String) {
        val normalized = if (kind.equals(PayrollHubUiState.KIND_DEDUCTION, ignoreCase = true)) {
            PayrollHubUiState.KIND_DEDUCTION
        } else {
            PayrollHubUiState.KIND_BONUS
        }
        _uiState.update {
            it.copy(
                adjustmentKind = normalized,
                adjustmentValidationError = null,
            )
        }
    }

    fun onAdjustmentLabelChanged(label: String) {
        _uiState.update {
            it.copy(
                adjustmentLabel = label.take(PayrollHubUiState.MAX_ADJUSTMENT_LABEL_LENGTH),
                adjustmentValidationError = null,
            )
        }
    }

    fun onAdjustmentAmountChanged(amountInput: String) {
        _uiState.update {
            it.copy(
                adjustmentAmountInput = amountInput,
                adjustmentValidationError = null,
            )
        }
    }

    /**
     * Validates and submits a bonus or deduction adjustment on a draft run item using
     * pure integer minor-unit decimal parsing (zero floating-point drift).
     */
    fun submitAdjustment(
        savedMessage: String = "",
        idempotencyKey: String = UUID.randomUUID().toString(),
    ) {
        val current = _uiState.value
        if (current.isBusy) return
        val detail = current.runDetail ?: return
        val employee = current.selectedEmployee ?: return
        if (!current.canEditDraftItems) return

        val label = current.adjustmentLabel.trim()
        if (label.isEmpty()) {
            _uiState.update {
                it.copy(adjustmentValidationError = PayrollHubUiState.ERROR_ADJUSTMENT_LABEL_REQUIRED)
            }
            return
        }

        val amountMinor = parseDecimalToMinorUnits(current.adjustmentAmountInput)
        if (amountMinor == null || amountMinor <= 0L) {
            _uiState.update {
                it.copy(adjustmentValidationError = PayrollHubUiState.ERROR_ADJUSTMENT_AMOUNT_INVALID)
            }
            return
        }

        val request = PayrollAdjustmentRequest(
            kind = current.adjustmentKind,
            label = label,
            amountMinor = amountMinor,
            expectedVersion = detail.run.inputVersion ?: detail.run.version,
        )
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isBusy = true,
                    adjustmentValidationError = null,
                    errorMessage = null,
                )
            }
            when (
                val result = apiClient.addPayrollAdjustment(
                    runId = detail.run.id,
                    itemId = employee.id,
                    request = request,
                    idempotencyKey = idempotencyKey,
                    employeeId = employee.employeeId.takeIf { it.isNotBlank() },
                )
            ) {
                is ApiResult.Success -> {
                    val freshDetail = result.data
                    val refreshedEmployee = freshDetail.employees.firstOrNull { it.id == employee.id }
                    _uiState.update { state ->
                        state.copy(
                            isBusy = false,
                            runDetail = freshDetail,
                            runs = mergeRunIntoList(state.runs, freshDetail.run),
                            selectedEmployee = refreshedEmployee,
                            showAdjustmentDialog = false,
                            adjustmentLabel = "",
                            adjustmentAmountInput = "",
                            adjustmentValidationError = null,
                            errorMessage = null,
                        )
                    }
                    undoController?.show(
                        message = savedMessage.ifBlank { PayrollHubUiState.ACTION_SAVED_MARKER },
                        undoClass = UndoClass.IRREVERSIBLE,
                    )
                }
                is ApiResult.Failure -> {
                    when (result.statusCode) {
                        HTTP_CONFLICT -> {
                            _uiState.update {
                                it.copy(
                                    showAdjustmentDialog = false,
                                    selectedEmployee = null,
                                )
                            }
                            refreshAfterConflict(detail.run.id)
                        }
                        HTTP_FORBIDDEN -> handleForbiddenMutation()
                        else -> {
                            _uiState.update {
                                it.copy(
                                    isBusy = false,
                                    adjustmentValidationError = resolveFailureMarker(result),
                                )
                            }
                        }
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            adjustmentValidationError = PayrollHubUiState.ERROR_NETWORK,
                        )
                    }
                }
            }
        }
    }

    /**
     * Removes the currently selected employee item from a draft payroll run after inline confirmation.
     */
    fun removeSelectedEmployee(
        savedMessage: String = "",
        idempotencyKey: String = UUID.randomUUID().toString(),
    ) {
        val current = _uiState.value
        if (current.isBusy) return
        val detail = current.runDetail ?: return
        val employee = current.selectedEmployee ?: return
        if (!current.canEditDraftItems) return

        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            when (
                val result = apiClient.removePayrollEmployee(
                    runId = detail.run.id,
                    itemId = employee.id,
                    idempotencyKey = idempotencyKey,
                )
            ) {
                is ApiResult.Success -> {
                    val freshDetail = result.data
                    _uiState.update { state ->
                        state.copy(
                            isBusy = false,
                            runDetail = freshDetail,
                            runs = mergeRunIntoList(state.runs, freshDetail.run),
                            selectedEmployee = null,
                            showAdjustmentDialog = false,
                            errorMessage = null,
                        )
                    }
                    undoController?.show(
                        message = savedMessage.ifBlank { PayrollHubUiState.ACTION_SAVED_MARKER },
                        undoClass = UndoClass.IRREVERSIBLE,
                    )
                }
                is ApiResult.Failure -> {
                    when (result.statusCode) {
                        HTTP_CONFLICT -> {
                            _uiState.update { it.copy(selectedEmployee = null, showAdjustmentDialog = false) }
                            refreshAfterConflict(detail.run.id)
                        }
                        HTTP_FORBIDDEN -> handleForbiddenMutation()
                        else -> {
                            _uiState.update {
                                it.copy(
                                    isBusy = false,
                                    selectedEmployee = null,
                                    errorMessage = resolveFailureMarker(result),
                                )
                            }
                        }
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            errorMessage = PayrollHubUiState.ERROR_NETWORK,
                        )
                    }
                }
            }
        }
    }

    /** Opens the workspace Payroll Settings modal and fetches live settings. */
    fun openSettings() {
        _uiState.update {
            it.copy(
                showSettingsSheet = true,
                isLoadingSettings = true,
                settingsError = null,
            )
        }
        viewModelScope.launch {
            when (val result = apiClient.fetchPayrollSettings()) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            settings = result.data,
                            isLoadingSettings = false,
                            settingsError = null,
                        )
                    }
                }
                is ApiResult.Failure -> {
                    if (result.statusCode == HTTP_FORBIDDEN) {
                        _uiState.update {
                            it.copy(
                                showSettingsSheet = false,
                                isLoadingSettings = false,
                                isDenied = true,
                                showRequestAccessDialog = true,
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                isLoadingSettings = false,
                                settingsError = resolveFailureMarker(result),
                            )
                        }
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update {
                        it.copy(
                            isLoadingSettings = false,
                            settingsError = PayrollHubUiState.ERROR_NETWORK,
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
                settingsError = null,
            )
        }
    }

    fun toggleAutoEmailPayslips(enabled: Boolean) {
        applySettingsUpdate(
            transform = { it.copy(autoEmailPayslips = enabled) },
            request = UpdatePayrollSettingsRequest(autoEmailPayslips = enabled),
        )
    }

    fun toggleRequireAttendanceSync(enabled: Boolean) {
        applySettingsUpdate(
            transform = { it.copy(requireAttendanceSync = enabled) },
            request = UpdatePayrollSettingsRequest(requireAttendanceSync = enabled),
        )
    }

    fun updatePaydayOfMonth(day: Int) {
        if (day !in PayrollHubUiState.MIN_PAYDAY_OF_MONTH..PayrollHubUiState.MAX_PAYDAY_OF_MONTH) {
            _uiState.update { it.copy(settingsError = PayrollHubUiState.ERROR_PAYDAY_INVALID) }
            return
        }
        applySettingsUpdate(
            transform = { it.copy(paydayOfMonth = day) },
            request = UpdatePayrollSettingsRequest(paydayOfMonth = day),
        )
    }

    private fun applySettingsUpdate(
        transform: (PayrollSettingsData) -> PayrollSettingsData,
        request: UpdatePayrollSettingsRequest,
    ) {
        val current = _uiState.value
        val previous = current.settings ?: return
        if (current.isSavingSettings) return

        _uiState.update {
            it.copy(
                settings = transform(previous),
                isSavingSettings = true,
                settingsError = null,
            )
        }

        viewModelScope.launch {
            val result = apiClient.updatePayrollSettings(
                request = request.copy(expectedVersion = previous.version),
                idempotencyKey = UUID.randomUUID().toString(),
            )
            when (result) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            settings = result.data,
                            isSavingSettings = false,
                            settingsError = null,
                        )
                    }
                }
                is ApiResult.Failure -> {
                    if (result.statusCode == HTTP_FORBIDDEN) {
                        _uiState.update {
                            it.copy(
                                settings = previous,
                                isSavingSettings = false,
                                showSettingsSheet = false,
                                isDenied = true,
                                showRequestAccessDialog = true,
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                settings = previous,
                                isSavingSettings = false,
                                settingsError = resolveFailureMarker(result),
                            )
                        }
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update {
                        it.copy(
                            settings = previous,
                            isSavingSettings = false,
                            settingsError = PayrollHubUiState.ERROR_NETWORK,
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
                    sectionKey = SECTION_KEY_PAYROLL_MANAGE,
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

    private suspend fun loadRunDetailInternal(runId: String) {
        when (val detailResult = apiClient.fetchPayrollRunDetail(runId)) {
            is ApiResult.Success -> {
                val detail = detailResult.data
                _uiState.update { state ->
                    state.copy(
                        isLoading = false,
                        selectedRunId = detail.run.id,
                        runDetail = detail,
                        runs = mergeRunIntoList(state.runs, detail.run),
                        isDenied = false,
                        errorMessage = null,
                    )
                }
            }
            is ApiResult.Failure -> handleTopLevelFailure(detailResult)
            is ApiResult.NetworkError -> {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = PayrollHubUiState.ERROR_NETWORK,
                    )
                }
            }
        }
    }

    private suspend fun handleRunMutationResult(
        result: ApiResult<PayrollRunDetailResponse>,
        runId: String,
        savedMessage: String,
        clearPendingCritical: Boolean,
    ) {
        when (result) {
            is ApiResult.Success -> {
                val freshDetail = result.data
                _uiState.update { state ->
                    state.copy(
                        isBusy = false,
                        runDetail = freshDetail,
                        selectedRunId = freshDetail.run.id,
                        runs = mergeRunIntoList(state.runs, freshDetail.run),
                        pendingCriticalAction = if (clearPendingCritical) null else state.pendingCriticalAction,
                        errorMessage = null,
                    )
                }
                undoController?.show(
                    message = savedMessage.ifBlank { PayrollHubUiState.ACTION_SAVED_MARKER },
                    undoClass = UndoClass.IRREVERSIBLE,
                )
            }
            is ApiResult.Failure -> {
                when (result.statusCode) {
                    HTTP_CONFLICT -> {
                        if (clearPendingCritical) {
                            _uiState.update { it.copy(pendingCriticalAction = null) }
                        }
                        refreshAfterConflict(runId)
                    }
                    HTTP_FORBIDDEN -> handleForbiddenMutation()
                    else -> {
                        _uiState.update { state ->
                            state.copy(
                                isBusy = false,
                                pendingCriticalAction = if (clearPendingCritical) null else state.pendingCriticalAction,
                                errorMessage = resolveFailureMarker(result),
                            )
                        }
                    }
                }
            }
            is ApiResult.NetworkError -> {
                _uiState.update { state ->
                    state.copy(
                        isBusy = false,
                        pendingCriticalAction = if (clearPendingCritical) null else state.pendingCriticalAction,
                        errorMessage = PayrollHubUiState.ERROR_NETWORK,
                    )
                }
            }
        }
    }

    private suspend fun refreshAfterConflict(runId: String) {
        when (val detailResult = apiClient.fetchPayrollRunDetail(runId)) {
            is ApiResult.Success -> {
                val freshDetail = detailResult.data
                _uiState.update { state ->
                    state.copy(
                        isBusy = false,
                        runDetail = freshDetail,
                        selectedRunId = freshDetail.run.id,
                        runs = mergeRunIntoList(state.runs, freshDetail.run),
                        errorMessage = PayrollHubUiState.ERROR_CONFLICT,
                    )
                }
            }
            is ApiResult.Failure -> {
                if (detailResult.statusCode == HTTP_FORBIDDEN) {
                    handleForbiddenMutation()
                } else {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            errorMessage = PayrollHubUiState.ERROR_CONFLICT,
                        )
                    }
                }
            }
            is ApiResult.NetworkError -> {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        errorMessage = PayrollHubUiState.ERROR_CONFLICT,
                    )
                }
            }
        }
    }

    private fun handleTopLevelFailure(failure: ApiResult.Failure) {
        if (failure.statusCode == HTTP_FORBIDDEN) {
            _uiState.update {
                it.copy(
                    isLoading = false,
                    runs = emptyList(),
                    runDetail = null,
                    isDenied = true,
                    showRequestAccessDialog = true,
                    errorMessage = null,
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    isLoading = false,
                    errorMessage = resolveFailureMarker(failure),
                )
            }
        }
    }

    private fun handleForbiddenMutation() {
        _uiState.update {
            it.copy(
                isBusy = false,
                pendingCriticalAction = null,
                showAdjustmentDialog = false,
                selectedEmployee = null,
                isDenied = true,
                showRequestAccessDialog = true,
                errorMessage = null,
            )
        }
    }

    private fun mergeRunIntoList(
        runs: List<PayrollRunSummary>,
        updated: PayrollRunSummary,
    ): List<PayrollRunSummary> {
        if (runs.isEmpty()) return listOf(updated)
        var replaced = false
        val mapped = runs.map { item ->
            if (item.id == updated.id) {
                replaced = true
                updated
            } else {
                item
            }
        }
        return if (replaced) mapped else listOf(updated) + mapped
    }

    private fun resolveFailureMarker(failure: ApiResult.Failure): String {
        if (failure.statusCode == HTTP_CONFLICT) {
            return PayrollHubUiState.ERROR_CONFLICT
        }
        val msg = failure.message.trim()
        if (msg.isEmpty() ||
            msg == "invalid_envelope" ||
            msg.startsWith("Request failed (")
        ) {
            return PayrollHubUiState.ERROR_GENERIC
        }
        return msg
    }

    companion object {
        private const val HTTP_FORBIDDEN = 403
        private const val HTTP_CONFLICT = 409
        const val SECTION_KEY_PAYROLL_MANAGE = "payroll:manage"
    }
}
