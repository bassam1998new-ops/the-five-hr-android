package space.thefive.hr.feature.leave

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
import space.thefive.hr.core.network.CreateLeaveRequestBody
import space.thefive.hr.core.network.LeaveBalanceItem
import space.thefive.hr.core.network.LeaveDecisionBody
import space.thefive.hr.core.network.LeaveRequestItem
import space.thefive.hr.core.network.LeaveTeamBalanceRow
import space.thefive.hr.core.network.LeaveTypeItem
import space.thefive.hr.core.network.LeaveWorkdaysPreviewResponse
import space.thefive.hr.core.network.SignedUploadClient
import space.thefive.hr.core.ui.UndoClass
import space.thefive.hr.core.ui.UndoController
import java.util.Locale
import java.util.UUID

/**
 * Immutable UI state for the Slice 4 Leave screen (balances, request form,
 * Mine/Team filter, cancel with Undo toast, and HR/manager decision sheet).
 */
data class LeaveUiState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val isBusy: Boolean = false,
    val errorMessage: String? = null,
    val activeScope: String = SCOPE_ME,
    val statusFilter: String = FILTER_ALL,
    val types: List<LeaveTypeItem> = emptyList(),
    val balances: List<LeaveBalanceItem> = emptyList(),
    val teamBalances: List<LeaveTeamBalanceRow> = emptyList(),
    val isTeamBalancesLoading: Boolean = false,
    val requests: List<LeaveRequestItem> = emptyList(),
    val canReviewTeam: Boolean = false,
    val teamAccessDenied: Boolean = false,
    val showRequestAccessDialog: Boolean = false,
    val grantorCount: Int = 0,
    val accessRequestPending: Boolean = false,
    val isSubmittingAccessRequest: Boolean = false,
    val selectedRequest: LeaveRequestItem? = null,
    val showRequestDialog: Boolean = false,
    val formTypeId: String = "",
    val formFromDate: String = "",
    val formToDate: String = "",
    val formReason: String = "",
    val formAttachmentPath: String? = null,
    val formAttachmentName: String? = null,
    val isUploadingAttachment: Boolean = false,
    val formAttachmentError: String? = null,
    val formIdempotencyKey: String = UUID.randomUUID().toString(),
    val workdaysPreview: LeaveWorkdaysPreviewResponse? = null,
    val isWorkdaysLoading: Boolean = false,
    val workdaysError: String? = null,
    val formValidationError: String? = null,
    val formSubmitError: String? = null,
    val showDecisionSheet: Boolean = false,
    val decisionNote: String = "",
    val decisionError: String? = null,
    val selfApprovalBlocked: Boolean = false,
    val currentUserId: String? = null,
) {
    /** Requests filtered by the active status pill. */
    val filteredRequests: List<LeaveRequestItem>
        get() = if (statusFilter == FILTER_ALL) {
            requests
        } else {
            requests.filter { it.status.equals(statusFilter, ignoreCase = true) }
        }

    companion object {
        const val SCOPE_ME = "me"
        const val SCOPE_TEAM = "team"
        const val FILTER_ALL = "all"
        const val FILTER_PENDING = "pending"
        const val FILTER_MORE_INFO = "more_info"
        const val FILTER_APPROVED = "approved"
        const val FILTER_REJECTED = "rejected"
        const val FILTER_CANCELLED = "cancelled"
        const val DECISION_APPROVE = "approve"
        const val DECISION_REJECT = "reject"
    }
}

/**
 * State holder for Slice 4 Leave: balances, leave types, live server workdays preview,
 * idempotent request creation, cancel with Undo toast, HR/manager approve/reject decisions,
 * and shared access-request handling on 403 team scope denial.
 */
class LeaveViewModel(
    private val apiClient: ApiV1Client,
    private val undoController: UndoController? = null,
    private val signedUploadClient: SignedUploadClient? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow(LeaveUiState())
    val uiState: StateFlow<LeaveUiState> = _uiState.asStateFlow()

    private val isoDateRegex = Regex("""^\d{4}-\d{2}-\d{2}$""")

    /** Loads leave types, balances, and requests for the requested scope. */
    fun loadLeave(scope: String = _uiState.value.activeScope, isRefresh: Boolean = false) {
        val safeScope = if (scope.equals(LeaveUiState.SCOPE_TEAM, ignoreCase = true)) {
            LeaveUiState.SCOPE_TEAM
        } else {
            LeaveUiState.SCOPE_ME
        }
        viewModelScope.launch {
            val keepExisting = isRefresh && !_uiState.value.isLoading && _uiState.value.errorMessage == null
            _uiState.update {
                it.copy(
                    isLoading = !keepExisting,
                    isRefreshing = keepExisting,
                    activeScope = safeScope,
                    errorMessage = null,
                )
            }
            val typesResult = apiClient.fetchLeaveTypes()
            val balancesResult = apiClient.fetchLeaveBalances()
            val requestsResult = apiClient.fetchLeaveRequests(scope = safeScope)

            val loadedTypes = (typesResult as? ApiResult.Success)?.data?.items ?: _uiState.value.types
            val loadedBalances = (balancesResult as? ApiResult.Success)?.data?.items ?: _uiState.value.balances

            when (requestsResult) {
                is ApiResult.Success -> {
                    val data = requestsResult.data
                    val denied = data.accessDenied == true
                    val canReview = data.canReviewTeam ?: (safeScope == LeaveUiState.SCOPE_TEAM && !denied)
                    _uiState.update { state ->
                        state.copy(
                            isLoading = false,
                            isRefreshing = false,
                            types = loadedTypes,
                            balances = loadedBalances,
                            requests = data.items,
                            canReviewTeam = canReview,
                            teamAccessDenied = safeScope == LeaveUiState.SCOPE_TEAM && denied,
                            grantorCount = data.grantorCount ?: state.grantorCount,
                            errorMessage = null,
                            formTypeId = state.formTypeId.ifBlank { loadedTypes.firstOrNull()?.id.orEmpty() },
                        )
                    }
                    if (safeScope == LeaveUiState.SCOPE_TEAM && !denied) {
                        loadTeamBalances()
                    }
                }
                is ApiResult.Failure -> {
                    if (requestsResult.statusCode == 403 && safeScope == LeaveUiState.SCOPE_TEAM) {
                        _uiState.update { state ->
                            state.copy(
                                isLoading = false,
                                isRefreshing = false,
                                types = loadedTypes,
                                balances = loadedBalances,
                                requests = emptyList(),
                                canReviewTeam = false,
                                teamAccessDenied = true,
                                showRequestAccessDialog = true,
                                errorMessage = null,
                                formTypeId = state.formTypeId.ifBlank { loadedTypes.firstOrNull()?.id.orEmpty() },
                            )
                        }
                    } else {
                        _uiState.update { state ->
                            state.copy(
                                isLoading = false,
                                isRefreshing = false,
                                types = loadedTypes,
                                balances = loadedBalances,
                                errorMessage = requestsResult.message,
                                formTypeId = state.formTypeId.ifBlank { loadedTypes.firstOrNull()?.id.orEmpty() },
                            )
                        }
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update { state ->
                        state.copy(
                            isLoading = false,
                            isRefreshing = false,
                            types = loadedTypes,
                            balances = loadedBalances,
                            errorMessage = requestsResult.message,
                            formTypeId = state.formTypeId.ifBlank { loadedTypes.firstOrNull()?.id.orEmpty() },
                        )
                    }
                }
            }
        }
    }

    /** Loads team leave balances (`GET /v1/leave/team-balances`) for the HR "Days left" tab. */
    fun loadTeamBalances() {
        viewModelScope.launch {
            _uiState.update { it.copy(isTeamBalancesLoading = true) }
            when (val res = apiClient.fetchTeamLeaveBalances()) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isTeamBalancesLoading = false,
                            teamBalances = res.data.employees,
                        )
                    }
                }
                is ApiResult.Failure,
                is ApiResult.NetworkError,
                -> {
                    _uiState.update { it.copy(isTeamBalancesLoading = false) }
                }
            }
        }
    }

    /** Uploads a doctor's note / supporting file via `SignedUploadClient` (`purpose = "leave_attachment"`). */
    fun uploadLeaveAttachment(
        fileName: String,
        contentType: String,
        bytes: ByteArray,
    ) {
        val uploader = signedUploadClient
        if (uploader == null || bytes.isEmpty()) {
            _uiState.update {
                it.copy(
                    isUploadingAttachment = false,
                    formAttachmentError = "Attachment upload is unavailable right now.",
                )
            }
            return
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isUploadingAttachment = true,
                    formAttachmentError = null,
                )
            }
            when (
                val res = uploader.upload(
                    purpose = "leave_attachment",
                    fileName = fileName,
                    contentType = contentType,
                    bytes = bytes,
                    requestKey = _uiState.value.formIdempotencyKey,
                )
            ) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isUploadingAttachment = false,
                            formAttachmentPath = res.data.storagePath,
                            formAttachmentName = fileName,
                            formAttachmentError = null,
                        )
                    }
                }
                is ApiResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isUploadingAttachment = false,
                            formAttachmentError = res.message,
                        )
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update {
                        it.copy(
                            isUploadingAttachment = false,
                            formAttachmentError = res.message,
                        )
                    }
                }
            }
        }
    }

    fun clearLeaveAttachment() {
        _uiState.update {
            it.copy(
                formAttachmentPath = null,
                formAttachmentName = null,
                formAttachmentError = null,
            )
        }
    }

    fun onFormDateRangeSelected(fromDate: String, toDate: String) {
        val from = fromDate.trim()
        val to = toDate.trim()
        _uiState.update {
            it.copy(
                formFromDate = from,
                formToDate = to,
                formValidationError = null,
                workdaysError = null,
            )
        }
        if (isValidRange(from, to)) {
            refreshWorkdaysPreview(from, to)
        } else {
            _uiState.update { it.copy(workdaysPreview = null) }
        }
    }

    /** Switches between Mine (`me`) and Team (`team`) request scopes. */
    fun selectScope(scope: String) {
        val safeScope = if (scope.equals(LeaveUiState.SCOPE_TEAM, ignoreCase = true)) {
            LeaveUiState.SCOPE_TEAM
        } else {
            LeaveUiState.SCOPE_ME
        }
        if (safeScope == LeaveUiState.SCOPE_TEAM && _uiState.value.teamAccessDenied) {
            _uiState.update {
                it.copy(
                    activeScope = LeaveUiState.SCOPE_TEAM,
                    showRequestAccessDialog = true,
                )
            }
            return
        }
        loadLeave(scope = safeScope)
    }

    fun selectStatusFilter(filter: String) {
        val normalized = filter.trim().lowercase(Locale.US).ifBlank { LeaveUiState.FILTER_ALL }
        _uiState.update { it.copy(statusFilter = normalized) }
    }

    fun openRequestDialog() {
        _uiState.update { state ->
            state.copy(
                showRequestDialog = true,
                formTypeId = state.formTypeId.ifBlank { state.types.firstOrNull()?.id.orEmpty() },
                formFromDate = "",
                formToDate = "",
                formReason = "",
                formAttachmentPath = null,
                formIdempotencyKey = UUID.randomUUID().toString(),
                workdaysPreview = null,
                isWorkdaysLoading = false,
                workdaysError = null,
                formValidationError = null,
                formSubmitError = null,
            )
        }
    }

    fun dismissRequestDialog() {
        _uiState.update {
            it.copy(
                showRequestDialog = false,
                formValidationError = null,
                formSubmitError = null,
            )
        }
    }

    fun onFormTypeChanged(typeId: String) {
        _uiState.update { it.copy(formTypeId = typeId, formValidationError = null) }
    }

    fun onFormFromDateChanged(fromDate: String) {
        val trimmed = fromDate.trim()
        _uiState.update { it.copy(formFromDate = trimmed, formValidationError = null, workdaysError = null) }
        val toDate = _uiState.value.formToDate
        if (isValidRange(trimmed, toDate)) {
            refreshWorkdaysPreview(trimmed, toDate)
        } else {
            _uiState.update { it.copy(workdaysPreview = null) }
        }
    }

    fun onFormToDateChanged(toDate: String) {
        val trimmed = toDate.trim()
        _uiState.update { it.copy(formToDate = trimmed, formValidationError = null, workdaysError = null) }
        val fromDate = _uiState.value.formFromDate
        if (isValidRange(fromDate, trimmed)) {
            refreshWorkdaysPreview(fromDate, trimmed)
        } else {
            _uiState.update { it.copy(workdaysPreview = null) }
        }
    }

    fun onFormReasonChanged(reason: String) {
        _uiState.update { it.copy(formReason = reason, formValidationError = null) }
    }

    fun onFormAttachmentPathChanged(path: String?) {
        _uiState.update { it.copy(formAttachmentPath = path?.takeIf { p -> p.isNotBlank() }) }
    }

    /** Calls `/v1/leave/workdays` for the live server-computed preview. */
    fun refreshWorkdaysPreview(from: String = _uiState.value.formFromDate, to: String = _uiState.value.formToDate) {
        if (!isValidRange(from, to)) {
            _uiState.update { it.copy(workdaysPreview = null, isWorkdaysLoading = false) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isWorkdaysLoading = true, workdaysError = null) }
            when (val result = apiClient.fetchLeaveWorkdays(from = from, to = to)) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isWorkdaysLoading = false,
                            workdaysPreview = result.data,
                            workdaysError = null,
                        )
                    }
                }
                is ApiResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isWorkdaysLoading = false,
                            workdaysPreview = null,
                            workdaysError = result.message,
                        )
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update {
                        it.copy(
                            isWorkdaysLoading = false,
                            workdaysPreview = null,
                            workdaysError = result.message,
                        )
                    }
                }
            }
        }
    }

    /**
     * Submits a new leave request with an `Idempotency-Key`.
     * Guards against duplicate in-flight submissions.
     */
    fun submitLeaveRequest(
        toastMessage: String = "Leave request submitted",
        idempotencyKey: String? = null,
    ) {
        val current = _uiState.value
        if (current.isBusy) return

        val typeId = current.formTypeId.trim()
        val from = current.formFromDate.trim()
        val to = current.formToDate.trim()
        if (typeId.isBlank() || !isValidRange(from, to)) {
            _uiState.update { it.copy(formValidationError = "invalid_range") }
            return
        }

        val resolvedKey = idempotencyKey?.takeIf { it.isNotBlank() } ?: current.formIdempotencyKey
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isBusy = true,
                    formValidationError = null,
                    formSubmitError = null,
                )
            }
            val body = CreateLeaveRequestBody(
                leaveTypeId = typeId,
                fromDate = from,
                toDate = to,
                reason = current.formReason.trim(),
                attachmentStoragePath = current.formAttachmentPath,
            )
            when (val result = apiClient.createLeaveRequest(body, idempotencyKey = resolvedKey)) {
                is ApiResult.Success -> {
                    val created = result.data
                    val matchedType = current.types.firstOrNull { it.id == typeId }
                    val newItem = LeaveRequestItem(
                        id = created.id,
                        leaveTypeId = created.leaveTypeId.ifBlank { typeId },
                        leaveTypeCode = matchedType?.code.orEmpty(),
                        leaveTypeName = created.leaveTypeName.ifBlank { matchedType?.name.orEmpty() },
                        leaveTypeNameAr = matchedType?.nameAr,
                        fromDate = created.fromDate.ifBlank { from },
                        toDate = created.toDate.ifBlank { to },
                        workdays = if (created.workdays > 0.0) created.workdays else current.workdaysPreview?.workdays ?: 0.0,
                        reason = created.reason.ifBlank { current.formReason.trim() },
                        status = created.status.ifBlank { LeaveUiState.FILTER_PENDING },
                        attachmentStoragePath = current.formAttachmentPath,
                        isOwn = true,
                    )
                    _uiState.update { state ->
                        state.copy(
                            isBusy = false,
                            showRequestDialog = false,
                            requests = listOf(newItem) + state.requests,
                            formSubmitError = null,
                            formIdempotencyKey = UUID.randomUUID().toString(),
                        )
                    }
                    undoController?.show(
                        message = toastMessage,
                        undoClass = UndoClass.SERVER_COMPENSATING,
                        onUndo = {
                            if (newItem.id.isNotBlank()) {
                                cancelLeaveRequest(newItem.id)
                            }
                        },
                    )
                }
                is ApiResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            formSubmitError = result.message,
                        )
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            formSubmitError = result.message,
                        )
                    }
                }
            }
        }
    }

    fun openRequestDetail(item: LeaveRequestItem) {
        _uiState.update {
            it.copy(
                selectedRequest = item,
                selfApprovalBlocked = isSelfOwned(item, it.currentUserId),
            )
        }
    }

    fun dismissRequestDetail() {
        _uiState.update { it.copy(selectedRequest = null, selfApprovalBlocked = false) }
    }

    /** Cancels a leave request via `POST /v1/leave/requests/{id}/cancel` with an `Idempotency-Key`. */
    fun cancelLeaveRequest(
        requestId: String,
        toastMessage: String = "Leave request cancelled",
        idempotencyKey: String = UUID.randomUUID().toString(),
    ) {
        if (_uiState.value.isBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            when (val result = apiClient.cancelLeaveRequest(requestId = requestId, idempotencyKey = idempotencyKey)) {
                is ApiResult.Success -> {
                    val updatedStatus = result.data.status.ifBlank { LeaveUiState.FILTER_CANCELLED }
                    _uiState.update { state ->
                        state.copy(
                            isBusy = false,
                            selectedRequest = null,
                            requests = state.requests.map { item ->
                                if (item.id == requestId) item.copy(status = updatedStatus) else item
                            },
                        )
                    }
                    undoController?.show(
                        message = toastMessage,
                        undoClass = UndoClass.SERVER_COMPENSATING,
                        onUndo = { loadLeave() },
                    )
                }
                is ApiResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            errorMessage = result.message,
                        )
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            errorMessage = result.message,
                        )
                    }
                }
            }
        }
    }

    fun openDecisionSheet(item: LeaveRequestItem) {
        val blocked = isSelfOwned(item, _uiState.value.currentUserId)
        _uiState.update {
            it.copy(
                selectedRequest = item,
                showDecisionSheet = true,
                decisionNote = "",
                decisionError = null,
                selfApprovalBlocked = blocked,
            )
        }
    }

    fun dismissDecisionSheet() {
        _uiState.update {
            it.copy(
                showDecisionSheet = false,
                decisionNote = "",
                decisionError = null,
                selfApprovalBlocked = false,
            )
        }
    }

    fun onDecisionNoteChanged(note: String) {
        _uiState.update { it.copy(decisionNote = note, decisionError = null) }
    }

    /** Submits an HR/manager `approve` or `reject` decision with an `Idempotency-Key`. */
    fun submitDecision(
        requestId: String,
        decision: String,
        toastMessage: String? = null,
        idempotencyKey: String = UUID.randomUUID().toString(),
    ) {
        val current = _uiState.value
        if (current.isBusy) return

        val target = current.requests.firstOrNull { it.id == requestId } ?: current.selectedRequest
        if (target != null && isSelfOwned(target, current.currentUserId)) {
            _uiState.update {
                it.copy(
                    selfApprovalBlocked = true,
                    decisionError = "self_approval_blocked",
                )
            }
            return
        }

        val normalizedDecision = if (decision.equals(LeaveUiState.DECISION_REJECT, ignoreCase = true)) {
            LeaveUiState.DECISION_REJECT
        } else {
            LeaveUiState.DECISION_APPROVE
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, decisionError = null) }
            val body = LeaveDecisionBody(
                decision = normalizedDecision,
                note = current.decisionNote.trim().takeIf { it.isNotBlank() },
            )
            when (val result = apiClient.decideLeaveRequest(requestId, body, idempotencyKey = idempotencyKey)) {
                is ApiResult.Success -> {
                    val data = result.data
                    val resolvedStatus = data.status.ifBlank {
                        if (normalizedDecision == LeaveUiState.DECISION_APPROVE) {
                            LeaveUiState.FILTER_APPROVED
                        } else {
                            LeaveUiState.FILTER_REJECTED
                        }
                    }
                    _uiState.update { state ->
                        state.copy(
                            isBusy = false,
                            showDecisionSheet = false,
                            selectedRequest = null,
                            decisionNote = "",
                            decisionError = null,
                            requests = state.requests.map { item ->
                                if (item.id == requestId) {
                                    item.copy(
                                        status = resolvedStatus,
                                        decisionNote = data.decisionNote ?: body.note,
                                        decidedAt = data.decidedAt,
                                    )
                                } else {
                                    item
                                }
                            },
                        )
                    }
                    val defaultToast = if (normalizedDecision == LeaveUiState.DECISION_APPROVE) {
                        "Leave request approved"
                    } else {
                        "Leave request rejected"
                    }
                    undoController?.show(
                        message = toastMessage ?: defaultToast,
                        undoClass = UndoClass.SERVER_COMPENSATING,
                        onUndo = { loadLeave() },
                    )
                }
                is ApiResult.Failure -> {
                    val blocked = result.code.contains("self", ignoreCase = true)
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            selfApprovalBlocked = blocked,
                            decisionError = result.message,
                        )
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            decisionError = result.message,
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

    fun submitTeamAccessRequest(reason: String) {
        if (_uiState.value.isSubmittingAccessRequest) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmittingAccessRequest = true) }
            val result = apiClient.createAccessRequest(
                request = CreateAccessRequestBody(
                    sectionKey = "leave_team",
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

    private fun isValidRange(from: String, to: String): Boolean =
        isoDateRegex.matches(from) && isoDateRegex.matches(to) && from <= to

    private fun isSelfOwned(item: LeaveRequestItem, currentUserId: String?): Boolean =
        item.isOwn || (!currentUserId.isNullOrBlank() && item.employeeId == currentUserId)

    /** HR/manager follow-up question on a leave request (`POST /v1/leave/requests/{id}/question`). */
    fun askQuestionOnRequest(requestId: String, message: String) {
        val text = message.trim()
        if (text.isEmpty() || _uiState.value.isBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, decisionError = null) }
            when (
                val res = apiClient.askLeaveQuestion(
                    requestId = requestId,
                    message = text,
                    idempotencyKey = UUID.randomUUID().toString(),
                )
            ) {
                is ApiResult.Success -> {
                    _uiState.update { it.copy(isBusy = false, selectedRequest = null) }
                    loadLeave()
                }
                is ApiResult.Failure -> {
                    _uiState.update { it.copy(isBusy = false, decisionError = res.message) }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update { it.copy(isBusy = false, decisionError = res.message) }
                }
            }
        }
    }

    /** Employee reply on a leave request (`POST /v1/leave/requests/{id}/reply`). */
    fun replyToQuestion(requestId: String, message: String) {
        val text = message.trim()
        if (text.isEmpty() || _uiState.value.isBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, decisionError = null) }
            when (
                val res = apiClient.replyLeaveQuestion(
                    requestId = requestId,
                    message = text,
                    idempotencyKey = UUID.randomUUID().toString(),
                )
            ) {
                is ApiResult.Success -> {
                    _uiState.update { it.copy(isBusy = false, selectedRequest = null) }
                    loadLeave()
                }
                is ApiResult.Failure -> {
                    _uiState.update { it.copy(isBusy = false, decisionError = res.message) }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update { it.copy(isBusy = false, decisionError = res.message) }
                }
            }
        }
    }

    /** HR/manager unapprove action (`POST /v1/leave/requests/{id}/unapprove`). */
    fun unapproveLeaveRequest(requestId: String) {
        if (_uiState.value.isBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, decisionError = null) }
            when (
                val res = apiClient.unapproveLeaveRequest(
                    requestId = requestId,
                    idempotencyKey = UUID.randomUUID().toString(),
                )
            ) {
                is ApiResult.Success -> {
                    _uiState.update { it.copy(isBusy = false, selectedRequest = null) }
                    loadLeave()
                }
                is ApiResult.Failure -> {
                    _uiState.update { it.copy(isBusy = false, decisionError = res.message) }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update { it.copy(isBusy = false, decisionError = res.message) }
                }
            }
        }
    }
}
