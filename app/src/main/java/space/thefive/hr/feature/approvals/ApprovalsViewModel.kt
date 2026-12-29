package space.thefive.hr.feature.approvals

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import space.thefive.hr.core.network.ApiResult
import space.thefive.hr.core.network.ApiV1Client
import space.thefive.hr.core.network.ApprovalDecisionRequest
import space.thefive.hr.core.network.ApprovalQueueItem
import space.thefive.hr.core.network.CreateAccessRequestBody
import space.thefive.hr.core.network.ReceiptCheckRequest
import space.thefive.hr.core.ui.UndoClass
import space.thefive.hr.core.ui.UndoController
import java.util.UUID

/**
 * Bucket tabs for the unified approvals & requests queue.
 */
enum class ApprovalsBucket(val apiValue: String) {
    NeedsYou("needs_you"),
    Waiting("waiting"),
    Resolved("resolved"),
}

/**
 * Category filter chips for the approvals inbox.
 */
enum class ApprovalsKindFilter(val apiValue: String?) {
    All(null),
    Leave("leave"),
    Attendance("attendance"),
    Dina("dina"),
    Access("access"),
    Payroll("payroll"),
}

/**
 * Immutable UI state for Slice 7 Unified Approvals Inbox & My Requests.
 */
data class ApprovalsUiState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val isBusy: Boolean = false,
    val side: String = "employee",
    val selectedBucket: ApprovalsBucket = ApprovalsBucket.NeedsYou,
    val selectedKind: ApprovalsKindFilter = ApprovalsKindFilter.All,
    val items: List<ApprovalQueueItem> = emptyList(),
    val notices: List<String> = emptyList(),
    val pendingCount: Int = 0,
    val selectedDetail: ApprovalQueueItem? = null,
    val isDetailLoading: Boolean = false,
    val isDetailValidated: Boolean = true,
    val detailError: String? = null,
    val decisionNote: String = "",
    val errorMessage: String? = null,
    val isDenied: Boolean = false,
    val showRequestAccessDialog: Boolean = false,
    val grantorCount: Int = 0,
    val accessRequestPending: Boolean = false,
    val isSubmittingAccessRequest: Boolean = false,
    val isBatchMode: Boolean = false,
    val selectedBatchIds: Set<String> = emptySet(),
) {
    /** Items filtered by the active bucket tab and category filter chip. */
    val filteredItems: List<ApprovalQueueItem>
        get() = items.filter { item ->
            val bucketMatches = item.bucket.equals(selectedBucket.apiValue, ignoreCase = true)
            val kindMatches = selectedKind.apiValue == null ||
                item.kind.equals(selectedKind.apiValue, ignoreCase = true)
            bucketMatches && kindMatches
        }

    /** Safe items eligible for Prototype v13 batch approval (excludes payroll, Dina, manual checks, stale). */
    val batchEligibleItems: List<ApprovalQueueItem>
        get() = filteredItems.filter { isBatchEligible(it) }

    companion object {
        const val MAX_NOTE_LENGTH = 500
        const val CONFLICT_MARKER = "conflict_stale"

        fun isBatchEligible(item: ApprovalQueueItem): Boolean {
            val normalizedKind = item.kind.trim().lowercase()
            return item.bucket.equals(ApprovalsBucket.NeedsYou.apiValue, ignoreCase = true) &&
                !item.isStale &&
                item.canDecide &&
                !item.requiresManualCheck &&
                normalizedKind != "payroll" &&
                normalizedKind != "dina"
        }
    }
}

/**
 * State holder for Slice 7 Unified Approvals Inbox & My Requests.
 *
 * Enforces Hard Rule AI-001:
 * - Re-validates live before -> after detail on open (`GET /v1/approvals/{kind}/{id}`).
 * - Refuses any mutation if `selectedDetail` is null, `isStale`, `!canDecide`, or resolved.
 * - Handles `409 Conflict` by refreshing live detail and queue while keeping inline error visible.
 * - Emits `UndoClass.IRREVERSIBLE` only after real server writes succeed.
 */
class ApprovalsViewModel(
    private val apiClient: ApiV1Client,
    private val undoController: UndoController? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ApprovalsUiState())
    val uiState: StateFlow<ApprovalsUiState> = _uiState.asStateFlow()

    /** Loads the unified approvals queue from `GET /v1/approvals`. */
    fun loadQueue(isRefresh: Boolean = false) {
        viewModelScope.launch {
            val keepExisting = isRefresh && !_uiState.value.isLoading && _uiState.value.errorMessage == null
            _uiState.update {
                it.copy(
                    isLoading = !keepExisting,
                    isRefreshing = keepExisting,
                    errorMessage = null,
                )
            }
            refreshQueueInternal()
        }
    }

    /** Switches the active bucket tab (`Needs you` | `Waiting` | `History`). */
    fun selectBucket(bucket: ApprovalsBucket) {
        _uiState.update {
            it.copy(
                selectedBucket = bucket,
                isBatchMode = false,
                selectedBatchIds = emptySet(),
            )
        }
    }

    /** Toggles Prototype v13 batch-select mode (`Approve together`). */
    fun toggleBatchMode() {
        _uiState.update { state ->
            if (state.isBatchMode) {
                state.copy(isBatchMode = false, selectedBatchIds = emptySet())
            } else {
                val eligibleIds = state.batchEligibleItems.map { it.id }.toSet()
                state.copy(isBatchMode = true, selectedBatchIds = eligibleIds)
            }
        }
    }

    /** Toggles a single eligible item inside batch-select mode. */
    fun toggleBatchItem(itemId: String) {
        _uiState.update { state ->
            val eligibleIds = state.batchEligibleItems.map { it.id }.toSet()
            if (itemId !in eligibleIds) return@update state
            val next = if (itemId in state.selectedBatchIds) {
                state.selectedBatchIds - itemId
            } else {
                state.selectedBatchIds + itemId
            }
            state.copy(selectedBatchIds = next)
        }
    }

    /**
     * Approves selected safe batch items sequentially, re-validating each live detail first
     * (`GET /v1/approvals/{kind}/{id}`) per Hard Rule AI-001 so stale or changed items are skipped.
     */
    fun approveSelectedBatch(
        resultFormatter: (approvedCount: Int, skippedCount: Int) -> String = { ok, skipped ->
            if (skipped == 0) "$ok approved" else "$ok approved, $skipped need individual review"
        },
    ) {
        val current = _uiState.value
        if (current.isBusy || current.selectedBatchIds.isEmpty()) return
        val targets = current.batchEligibleItems.filter { it.id in current.selectedBatchIds }
        if (targets.isEmpty()) return

        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            var approvedCount = 0
            var skippedCount = 0
            for (item in targets) {
                val live = apiClient.fetchApprovalDetail(kind = item.kind, id = item.id)
                val fresh = (live as? ApiResult.Success)?.data
                if (fresh == null || !ApprovalsUiState.isBatchEligible(fresh)) {
                    skippedCount += 1
                    continue
                }
                val res = apiClient.decideApproval(
                    kind = fresh.kind,
                    id = fresh.id,
                    request = ApprovalDecisionRequest(decision = "approved", note = null),
                    idempotencyKey = UUID.randomUUID().toString(),
                )
                if (res is ApiResult.Success) {
                    approvedCount += 1
                } else {
                    skippedCount += 1
                }
            }
            _uiState.update {
                it.copy(
                    isBusy = false,
                    isBatchMode = false,
                    selectedBatchIds = emptySet(),
                )
            }
            if (approvedCount > 0 || skippedCount > 0) {
                undoController?.show(
                    message = resultFormatter(approvedCount, skippedCount),
                    undoClass = UndoClass.IRREVERSIBLE,
                )
            }
            refreshQueueInternal()
        }
    }

    /** Switches the active category filter chip. */
    fun selectKind(kind: ApprovalsKindFilter) {
        _uiState.update { it.copy(selectedKind = kind) }
    }

    /**
     * Opens the detail sheet for [item] and immediately re-validates live state
     * via `GET /v1/approvals/{kind}/{id}` (AI-001).
     */
    fun openDetail(item: ApprovalQueueItem) {
        _uiState.update {
            it.copy(
                selectedDetail = item,
                isDetailLoading = true,
                isDetailValidated = false,
                detailError = null,
                decisionNote = "",
            )
        }
        viewModelScope.launch {
            refreshDetailInternal(item.kind, item.id)
        }
    }

    /** Closes the detail dialog/sheet and clears transient detail state. */
    fun dismissDetail() {
        _uiState.update {
            it.copy(
                selectedDetail = null,
                isDetailLoading = false,
                isDetailValidated = true,
                detailError = null,
                decisionNote = "",
            )
        }
    }

    /** Updates the optional decision note, capped at [ApprovalsUiState.MAX_NOTE_LENGTH]. */
    fun onDecisionNoteChanged(note: String) {
        val capped = note.take(ApprovalsUiState.MAX_NOTE_LENGTH)
        _uiState.update { it.copy(decisionNote = capped, detailError = null) }
    }

    /**
     * Submits a human decision (`"approved"`, `"declined"`, `"confirmed"`) with `Idempotency-Key`.
     * Refuses immediately when the item is missing, stale, cannot be decided, or already resolved.
     */
    fun submitDecision(
        decision: String,
        savedMessage: String = "Saved",
        idempotencyKey: String = UUID.randomUUID().toString(),
    ) {
        val current = _uiState.value
        if (current.isBusy || current.isDetailLoading || !current.isDetailValidated) return
        val detail = current.selectedDetail ?: return
        if (!isActionable(detail)) return

        val note = current.decisionNote.trim().takeIf { it.isNotEmpty() }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, detailError = null) }
            val result = apiClient.decideApproval(
                kind = detail.kind,
                id = detail.id,
                request = ApprovalDecisionRequest(decision = decision, note = note),
                idempotencyKey = idempotencyKey,
            )
            handleMutationResult(
                result = result,
                detail = detail,
                savedMessage = savedMessage,
            )
        }
    }

    /**
     * Marks a manual-check item (`requiresManualCheck == true` and `!isStale`) as checked
     * via `POST /v1/approvals/{kind}/{id}/check` with `Idempotency-Key`.
     */
    fun markReceiptChecked(
        savedMessage: String = "Saved",
        idempotencyKey: String = UUID.randomUUID().toString(),
    ) {
        val current = _uiState.value
        if (current.isBusy || current.isDetailLoading || !current.isDetailValidated) return
        val detail = current.selectedDetail ?: return
        if (!detail.requiresManualCheck || !isActionable(detail)) return

        val note = current.decisionNote.trim().takeIf { it.isNotEmpty() }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, detailError = null) }
            val result = apiClient.markApprovalChecked(
                kind = detail.kind,
                id = detail.id,
                request = ReceiptCheckRequest(note = note),
                idempotencyKey = idempotencyKey,
            )
            handleMutationResult(
                result = result,
                detail = detail,
                savedMessage = savedMessage,
            )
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
                    sectionKey = "approvals",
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

    private suspend fun handleMutationResult(
        result: ApiResult<*>,
        detail: ApprovalQueueItem,
        savedMessage: String,
    ) {
        when (result) {
            is ApiResult.Success -> {
                undoController?.show(
                    message = savedMessage,
                    undoClass = UndoClass.IRREVERSIBLE,
                )
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        selectedDetail = null,
                        isDetailLoading = false,
                        detailError = null,
                        decisionNote = "",
                    )
                }
                refreshQueueInternal()
            }
            is ApiResult.Failure -> {
                when (result.statusCode) {
                    409 -> {
                        refreshDetailInternal(detail.kind, detail.id)
                        refreshQueueInternal()
                        _uiState.update {
                            it.copy(
                                isBusy = false,
                                detailError = result.message.ifBlank { ApprovalsUiState.CONFLICT_MARKER },
                            )
                        }
                    }
                    403 -> {
                        _uiState.update {
                            it.copy(
                                isBusy = false,
                                selectedDetail = null,
                                isDetailLoading = false,
                                detailError = null,
                                isDenied = true,
                                showRequestAccessDialog = true,
                            )
                        }
                    }
                    else -> {
                        _uiState.update {
                            it.copy(
                                isBusy = false,
                                detailError = result.message,
                            )
                        }
                    }
                }
            }
            is ApiResult.NetworkError -> {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        detailError = result.message,
                    )
                }
            }
        }
    }

    private suspend fun refreshQueueInternal() {
        when (val result = apiClient.fetchApprovalsQueue()) {
            is ApiResult.Success -> {
                val data = result.data
                _uiState.update { state ->
                    state.copy(
                        isLoading = false,
                        isRefreshing = false,
                        side = data.side,
                        items = data.items,
                        notices = data.notices,
                        pendingCount = data.pendingCount,
                        errorMessage = null,
                        isDenied = false,
                    )
                }
            }
            is ApiResult.Failure -> {
                if (result.statusCode == 403) {
                    _uiState.update { state ->
                        state.copy(
                            isLoading = false,
                            isRefreshing = false,
                            items = emptyList(),
                            notices = emptyList(),
                            pendingCount = 0,
                            isDenied = true,
                            showRequestAccessDialog = true,
                            errorMessage = null,
                        )
                    }
                } else {
                    _uiState.update { state ->
                        state.copy(
                            isLoading = false,
                            isRefreshing = false,
                            errorMessage = result.message,
                        )
                    }
                }
            }
            is ApiResult.NetworkError -> {
                _uiState.update { state ->
                    state.copy(
                        isLoading = false,
                        isRefreshing = false,
                        errorMessage = result.message,
                    )
                }
            }
        }
    }

    private suspend fun refreshDetailInternal(kind: String, id: String) {
        when (val result = apiClient.fetchApprovalDetail(kind = kind, id = id)) {
            is ApiResult.Success -> {
                val fresh = result.data
                _uiState.update { state ->
                    val updatedItems = state.items.map { existing ->
                        if (existing.id == fresh.id && existing.kind == fresh.kind) fresh else existing
                    }
                    if (state.selectedDetail?.id == id && state.selectedDetail?.kind == kind) {
                        state.copy(
                            isDetailLoading = false,
                            isDetailValidated = true,
                            selectedDetail = fresh,
                            detailError = null,
                            items = updatedItems,
                        )
                    } else {
                        state.copy(items = updatedItems)
                    }
                }
            }
            is ApiResult.Failure -> {
                _uiState.update { state ->
                    if (state.selectedDetail?.id != id || state.selectedDetail?.kind != kind) {
                        state
                    } else if (result.statusCode == 403) {
                        state.copy(
                            isDetailLoading = false,
                            isDetailValidated = false,
                            selectedDetail = null,
                            isDenied = true,
                            showRequestAccessDialog = true,
                        )
                    } else {
                        state.copy(
                            isDetailLoading = false,
                            isDetailValidated = false,
                            detailError = result.message,
                        )
                    }
                }
            }
            is ApiResult.NetworkError -> {
                _uiState.update { state ->
                    if (state.selectedDetail?.id != id || state.selectedDetail?.kind != kind) {
                        state
                    } else {
                        state.copy(
                            isDetailLoading = false,
                            isDetailValidated = false,
                            detailError = result.message,
                        )
                    }
                }
            }
        }
    }

    private fun isActionable(item: ApprovalQueueItem): Boolean =
        !item.isStale &&
            item.canDecide &&
            !item.bucket.equals(ApprovalsBucket.Resolved.apiValue, ignoreCase = true)
}
