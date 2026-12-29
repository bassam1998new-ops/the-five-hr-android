package space.thefive.hr.feature.company

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import space.thefive.hr.core.network.ApiResult
import space.thefive.hr.core.network.ApiV1Client
import space.thefive.hr.core.network.CompanyCalendarEvent
import space.thefive.hr.core.network.CompanyOperationsItem
import space.thefive.hr.core.network.CompanySearchResult
import space.thefive.hr.core.network.CompanySettingsOverview
import space.thefive.hr.core.network.CompanyTaskItem
import space.thefive.hr.core.network.CreateAccessRequestBody
import space.thefive.hr.core.network.CreateSupportTicketRequest
import space.thefive.hr.core.network.ReportsChartsResponse
import space.thefive.hr.core.network.UpdateCompanyNotificationPrefsRequest
import space.thefive.hr.core.network.UpdateCompanyTaskStatusRequest
import space.thefive.hr.core.ui.UndoClass
import space.thefive.hr.core.ui.UndoController
import java.util.UUID

/**
 * Sections within Slice 10 Company Hub (`feature/company`).
 */
enum class CompanySectionTab {
    Settings,
    Tasks,
    Operations,
    Support,
}

/**
 * Immutable UI state for Slice 10 Company Hub.
 */
data class CompanyUiState(
    val isLoading: Boolean = true,
    val isBusy: Boolean = false,
    val activeTab: CompanySectionTab = CompanySectionTab.Settings,
    val settings: CompanySettingsOverview? = null,
    val tasks: List<CompanyTaskItem> = emptyList(),
    val events: List<CompanyCalendarEvent> = emptyList(),
    val operations: List<CompanyOperationsItem> = emptyList(),
    val selectedOperationsCategory: String = CATEGORY_ALL,
    val searchQuery: String = "",
    val searchResults: List<CompanySearchResult> = emptyList(),
    val isSearching: Boolean = false,
    val hasSearched: Boolean = false,
    val supportSubject: String = "",
    val supportMessage: String = "",
    val supportValidationError: String? = null,
    val supportSubmitted: Boolean = false,
    val errorMessage: String? = null,
    val actionErrorMessage: String? = null,
    val isDenied: Boolean = false,
    val showRequestAccessDialog: Boolean = false,
    val grantorCount: Int = 0,
    val accessRequestPending: Boolean = false,
    val isSubmittingAccessRequest: Boolean = false,
    val reportsCharts: ReportsChartsResponse? = null,
    val isLoadingCharts: Boolean = false,
) {
    val filteredOperations: List<CompanyOperationsItem>
        get() = if (selectedOperationsCategory.equals(CATEGORY_ALL, ignoreCase = true)) {
            operations
        } else {
            operations.filter { it.category.equals(selectedOperationsCategory, ignoreCase = true) }
        }

    companion object {
        const val CATEGORY_ALL = "All"
        val OPERATIONS_CATEGORIES = listOf(
            CATEGORY_ALL,
            "projects",
            "assets",
            "finance",
            "reports",
            "audit",
            "updates",
        )
        const val ERROR_CONFLICT = "cmp_error_conflict"
        const val ERROR_NETWORK = "cmp_error_network"
        const val ERROR_GENERIC = "cmp_error_generic"
        const val VALIDATION_SUBJECT_REQUIRED = "cmp_support_validation_subject"
        const val VALIDATION_MESSAGE_REQUIRED = "cmp_support_validation_message"
        const val ACTION_TASK_UPDATED_MARKER = "cmp_toast_task_updated"
        const val ACTION_SUPPORT_SENT_MARKER = "cmp_toast_support_sent"
        const val MAX_SUBJECT_LENGTH = 120
        const val MAX_MESSAGE_LENGTH = 1000
    }
}

/**
 * State holder for Slice 10 Company Hub:
 * loads workspace settings, tasks, calendar events, and operations via `GET /v1/company/hub`,
 * applies optimistic notification toggles with rollback on error/`409`, toggles task status
 * with `UndoClass.SERVER_COMPENSATING`, executes workspace search, submits support tickets
 * with `Idempotency-Key` + `UndoClass.IRREVERSIBLE`, and triggers `RequestAccessDialog(sectionKey = "company")`
 * on HTTP `403`.
 */
class CompanyViewModel(
    private val apiClient: ApiV1Client,
    private val undoController: UndoController? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow(CompanyUiState())
    val uiState: StateFlow<CompanyUiState> = _uiState.asStateFlow()

    /** Loads the company hub overview (settings, tasks, events, operations). */
    fun loadHub() {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    errorMessage = null,
                    actionErrorMessage = null,
                    isDenied = false,
                )
            }
            when (val result = apiClient.fetchCompanyHub()) {
                is ApiResult.Success -> {
                    val data = result.data
                    _uiState.update { state ->
                        state.copy(
                            isLoading = false,
                            settings = data.settings,
                            tasks = data.tasks,
                            events = data.events,
                            operations = data.operations,
                            grantorCount = data.settings.grantorCount ?: state.grantorCount,
                            isDenied = false,
                            errorMessage = null,
                        )
                    }
                }
                is ApiResult.Failure -> {
                    if (result.statusCode == HTTP_FORBIDDEN) {
                        _uiState.update { state ->
                            state.copy(
                                isLoading = false,
                                isDenied = true,
                                showRequestAccessDialog = true,
                                errorMessage = null,
                            )
                        }
                    } else {
                        _uiState.update { state ->
                            state.copy(
                                isLoading = false,
                                errorMessage = resolveFailureMarker(result),
                            )
                        }
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update { state ->
                        state.copy(
                            isLoading = false,
                            errorMessage = CompanyUiState.ERROR_NETWORK,
                        )
                    }
                }
            }
        }
    }

    fun selectTab(tab: CompanySectionTab) {
        _uiState.update {
            it.copy(
                activeTab = tab,
                actionErrorMessage = null,
                supportValidationError = null,
                supportSubmitted = false,
            )
        }
    }

    fun selectOperationsCategory(category: String) {
        _uiState.update { it.copy(selectedOperationsCategory = category) }
        if (category.equals("reports", ignoreCase = true) && _uiState.value.reportsCharts == null) {
            loadReportsCharts()
        }
    }

    /** Loads visual reports charts lazily from `GET /v1/reports/charts`. */
    fun loadReportsCharts() {
        if (_uiState.value.isLoadingCharts) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingCharts = true) }
            val res = apiClient.fetchReportsCharts()
            if (res is ApiResult.Success) {
                _uiState.update { it.copy(isLoadingCharts = false, reportsCharts = res.data) }
            } else {
                _uiState.update { it.copy(isLoadingCharts = false) }
            }
        }
    }

    fun togglePushApprovals(
        enabled: Boolean,
        idempotencyKey: String = UUID.randomUUID().toString(),
    ) {
        applyNotificationPrefsUpdate(
            transform = { it.copy(pushApprovalsEnabled = enabled) },
            request = UpdateCompanyNotificationPrefsRequest(pushApprovalsEnabled = enabled),
            idempotencyKey = idempotencyKey,
        )
    }

    fun togglePushPayroll(
        enabled: Boolean,
        idempotencyKey: String = UUID.randomUUID().toString(),
    ) {
        applyNotificationPrefsUpdate(
            transform = { it.copy(pushPayrollEnabled = enabled) },
            request = UpdateCompanyNotificationPrefsRequest(pushPayrollEnabled = enabled),
            idempotencyKey = idempotencyKey,
        )
    }

    fun togglePushAnnouncements(
        enabled: Boolean,
        idempotencyKey: String = UUID.randomUUID().toString(),
    ) {
        applyNotificationPrefsUpdate(
            transform = { it.copy(pushAnnouncementsEnabled = enabled) },
            request = UpdateCompanyNotificationPrefsRequest(pushAnnouncementsEnabled = enabled),
            idempotencyKey = idempotencyKey,
        )
    }

    private fun applyNotificationPrefsUpdate(
        transform: (CompanySettingsOverview) -> CompanySettingsOverview,
        request: UpdateCompanyNotificationPrefsRequest,
        idempotencyKey: String,
    ) {
        val current = _uiState.value
        val previous = current.settings ?: return
        if (current.isBusy) return

        _uiState.update {
            it.copy(
                settings = transform(previous),
                isBusy = true,
                actionErrorMessage = null,
            )
        }

        viewModelScope.launch {
            val result = apiClient.updateCompanyNotificationPrefs(
                request = request.copy(expectedVersion = previous.version),
                idempotencyKey = idempotencyKey,
            )
            when (result) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            settings = result.data,
                            isBusy = false,
                            actionErrorMessage = null,
                        )
                    }
                }
                is ApiResult.Failure -> {
                    if (result.statusCode == HTTP_FORBIDDEN) {
                        _uiState.update {
                            it.copy(
                                settings = previous,
                                isBusy = false,
                                isDenied = true,
                                showRequestAccessDialog = true,
                                actionErrorMessage = null,
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                settings = previous,
                                isBusy = false,
                                actionErrorMessage = resolveFailureMarker(result),
                            )
                        }
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update {
                        it.copy(
                            settings = previous,
                            isBusy = false,
                            actionErrorMessage = CompanyUiState.ERROR_NETWORK,
                        )
                    }
                }
            }
        }
    }

    /**
     * Toggles a company task between `open` and `done` with `Idempotency-Key`
     * and fires `UndoClass.SERVER_COMPENSATING` whose Undo restores the previous status.
     */
    fun toggleTaskStatus(
        task: CompanyTaskItem,
        savedMessage: String = "",
        idempotencyKey: String = UUID.randomUUID().toString(),
    ) {
        val current = _uiState.value
        if (current.isBusy) return
        val previousTasks = current.tasks
        val previousStatus = task.status
        val nextStatus = if (task.status.equals("done", ignoreCase = true)) "open" else "done"

        _uiState.update { state ->
            state.copy(
                isBusy = true,
                actionErrorMessage = null,
                tasks = state.tasks.map { item ->
                    if (item.id == task.id) item.copy(status = nextStatus) else item
                },
            )
        }

        viewModelScope.launch {
            val result = apiClient.updateCompanyTaskStatus(
                taskId = task.id,
                request = UpdateCompanyTaskStatusRequest(status = nextStatus),
                idempotencyKey = idempotencyKey,
            )
            when (result) {
                is ApiResult.Success -> {
                    val updated = result.data
                    _uiState.update { state ->
                        state.copy(
                            isBusy = false,
                            tasks = state.tasks.map { item ->
                                if (item.id == task.id) updated else item
                            },
                            actionErrorMessage = null,
                        )
                    }
                    undoController?.show(
                        message = savedMessage.ifBlank { CompanyUiState.ACTION_TASK_UPDATED_MARKER },
                        undoClass = UndoClass.SERVER_COMPENSATING,
                        onUndo = {
                            revertTaskStatus(taskId = task.id, previousStatus = previousStatus)
                        },
                    )
                }
                is ApiResult.Failure -> {
                    if (result.statusCode == HTTP_FORBIDDEN) {
                        _uiState.update {
                            it.copy(
                                isBusy = false,
                                tasks = previousTasks,
                                isDenied = true,
                                showRequestAccessDialog = true,
                                actionErrorMessage = null,
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                isBusy = false,
                                tasks = previousTasks,
                                actionErrorMessage = resolveFailureMarker(result),
                            )
                        }
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            tasks = previousTasks,
                            actionErrorMessage = CompanyUiState.ERROR_NETWORK,
                        )
                    }
                }
            }
        }
    }

    private fun revertTaskStatus(taskId: String, previousStatus: String) {
        viewModelScope.launch {
            when (
                val result = apiClient.updateCompanyTaskStatus(
                    taskId = taskId,
                    request = UpdateCompanyTaskStatusRequest(status = previousStatus),
                    idempotencyKey = UUID.randomUUID().toString(),
                )
            ) {
                is ApiResult.Success -> {
                    _uiState.update { state ->
                        state.copy(
                            tasks = state.tasks.map { item ->
                                if (item.id == taskId) result.data else item
                            },
                            actionErrorMessage = null,
                        )
                    }
                }
                is ApiResult.Failure -> {
                    if (result.statusCode == HTTP_FORBIDDEN) {
                        _uiState.update {
                            it.copy(isDenied = true, showRequestAccessDialog = true)
                        }
                    } else {
                        _uiState.update {
                            it.copy(actionErrorMessage = resolveFailureMarker(result))
                        }
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update {
                        it.copy(actionErrorMessage = CompanyUiState.ERROR_NETWORK)
                    }
                }
            }
        }
    }

    fun onSearchQueryChanged(query: String) {
        _uiState.update { state ->
            if (query.isBlank()) {
                state.copy(
                    searchQuery = query,
                    searchResults = emptyList(),
                    isSearching = false,
                    hasSearched = false,
                )
            } else {
                state.copy(searchQuery = query)
            }
        }
    }

    fun clearSearch() {
        _uiState.update {
            it.copy(
                searchQuery = "",
                searchResults = emptyList(),
                isSearching = false,
                hasSearched = false,
                actionErrorMessage = null,
            )
        }
    }

    /** Executes workspace search against `GET /v1/company/search?q=...`. */
    fun submitSearch() {
        val needle = _uiState.value.searchQuery.trim()
        if (needle.isEmpty()) {
            _uiState.update {
                it.copy(
                    searchResults = emptyList(),
                    isSearching = false,
                    hasSearched = false,
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSearching = true,
                    actionErrorMessage = null,
                )
            }
            when (val result = apiClient.searchCompany(needle)) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isSearching = false,
                            searchResults = result.data.results,
                            hasSearched = true,
                            actionErrorMessage = null,
                        )
                    }
                }
                is ApiResult.Failure -> {
                    if (result.statusCode == HTTP_FORBIDDEN) {
                        _uiState.update {
                            it.copy(
                                isSearching = false,
                                isDenied = true,
                                showRequestAccessDialog = true,
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                isSearching = false,
                                hasSearched = true,
                                actionErrorMessage = resolveFailureMarker(result),
                            )
                        }
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update {
                        it.copy(
                            isSearching = false,
                            hasSearched = true,
                            actionErrorMessage = CompanyUiState.ERROR_NETWORK,
                        )
                    }
                }
            }
        }
    }

    fun onSupportSubjectChanged(subject: String) {
        _uiState.update {
            it.copy(
                supportSubject = subject.take(CompanyUiState.MAX_SUBJECT_LENGTH),
                supportValidationError = null,
                supportSubmitted = false,
            )
        }
    }

    fun onSupportMessageChanged(message: String) {
        _uiState.update {
            it.copy(
                supportMessage = message.take(CompanyUiState.MAX_MESSAGE_LENGTH),
                supportValidationError = null,
                supportSubmitted = false,
            )
        }
    }

    /**
     * Validates and submits a support ticket via `POST /v1/company/support` with
     * `Idempotency-Key` and `UndoClass.IRREVERSIBLE`.
     */
    fun submitSupportTicket(
        savedMessage: String = "",
        idempotencyKey: String = UUID.randomUUID().toString(),
    ) {
        val current = _uiState.value
        if (current.isBusy) return
        val subject = current.supportSubject.trim()
        if (subject.isEmpty()) {
            _uiState.update {
                it.copy(
                    supportValidationError = CompanyUiState.VALIDATION_SUBJECT_REQUIRED,
                    supportSubmitted = false,
                )
            }
            return
        }
        val message = current.supportMessage.trim()
        if (message.isEmpty()) {
            _uiState.update {
                it.copy(
                    supportValidationError = CompanyUiState.VALIDATION_MESSAGE_REQUIRED,
                    supportSubmitted = false,
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isBusy = true,
                    supportValidationError = null,
                    actionErrorMessage = null,
                    supportSubmitted = false,
                )
            }
            val result = apiClient.createSupportTicket(
                request = CreateSupportTicketRequest(subject = subject, message = message),
                idempotencyKey = idempotencyKey,
            )
            when (result) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            supportSubject = "",
                            supportMessage = "",
                            supportValidationError = null,
                            supportSubmitted = true,
                            actionErrorMessage = null,
                        )
                    }
                    undoController?.show(
                        message = savedMessage.ifBlank { CompanyUiState.ACTION_SUPPORT_SENT_MARKER },
                        undoClass = UndoClass.IRREVERSIBLE,
                    )
                }
                is ApiResult.Failure -> {
                    if (result.statusCode == HTTP_FORBIDDEN) {
                        _uiState.update {
                            it.copy(
                                isBusy = false,
                                isDenied = true,
                                showRequestAccessDialog = true,
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                isBusy = false,
                                actionErrorMessage = resolveFailureMarker(result),
                            )
                        }
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            actionErrorMessage = CompanyUiState.ERROR_NETWORK,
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
                    sectionKey = SECTION_KEY_COMPANY,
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

    private fun resolveFailureMarker(failure: ApiResult.Failure): String {
        if (failure.statusCode == HTTP_CONFLICT) {
            return CompanyUiState.ERROR_CONFLICT
        }
        val msg = failure.message.trim()
        if (msg.isEmpty() ||
            msg == "invalid_envelope" ||
            msg.startsWith("Request failed (")
        ) {
            return CompanyUiState.ERROR_GENERIC
        }
        return msg
    }

    companion object {
        private const val HTTP_FORBIDDEN = 403
        private const val HTTP_CONFLICT = 409
        const val SECTION_KEY_COMPANY = "company"
    }
}
