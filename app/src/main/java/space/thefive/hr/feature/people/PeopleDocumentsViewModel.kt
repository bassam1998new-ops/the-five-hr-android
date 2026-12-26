package space.thefive.hr.feature.people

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
import space.thefive.hr.core.network.DocumentItem
import space.thefive.hr.core.network.PersonDetail
import space.thefive.hr.core.network.PersonSummary
import space.thefive.hr.core.network.UpdatePersonRequest
import space.thefive.hr.core.network.isSafeDownloadUrl
import space.thefive.hr.core.ui.UndoClass
import space.thefive.hr.core.ui.UndoController
import java.util.UUID

/**
 * Active section tab inside the Slice 6 People & Documents screen.
 */
enum class PeopleDocumentsTab {
    Directory,
    Documents,
}

/**
 * Editable HR form draft inside the person edit sheet.
 */
data class PersonEditDraft(
    val personId: String = "",
    val fullName: String = "",
    val jobTitle: String = "",
    val department: String = "",
    val phone: String = "",
    val status: String = "active",
)

/**
 * Immutable UI state for Slice 6 People & Documents.
 * Holds directory records, search query, selected person detail, HR edit draft,
 * documents list, one-shot signed HTTPS download trigger, and 403 access-request state.
 */
data class PeopleDocumentsUiState(
    val activeTab: PeopleDocumentsTab = PeopleDocumentsTab.Directory,
    val isLoading: Boolean = true,
    val isDetailLoading: Boolean = false,
    val isSavingPerson: Boolean = false,
    val isDownloadingDocumentId: String? = null,
    val searchQuery: String = "",
    val statusFilter: String = "all",
    val people: List<PersonSummary> = emptyList(),
    val canEditPeople: Boolean = false,
    val selectedPerson: PersonDetail? = null,
    val showDetailDialog: Boolean = false,
    val showEditSheet: Boolean = false,
    val editDraft: PersonEditDraft = PersonEditDraft(),
    val editError: String? = null,
    val saveSuccessMessage: String? = null,
    val documents: List<DocumentItem> = emptyList(),
    val documentsScope: String = "all",
    val canUploadDocuments: Boolean = false,
    val pendingDownloadUrl: String? = null,
    val downloadError: String? = null,
    val errorMessage: String? = null,
    val accessDenied: Boolean = false,
    val showRequestAccessDialog: Boolean = false,
    val grantorCount: Int = 0,
    val accessRequestPending: Boolean = false,
    val isSubmittingAccessRequest: Boolean = false,
) {
    companion object {
        const val DOWNLOAD_INVALID_URL = "download_invalid_url"
        const val DOWNLOAD_NOT_AVAILABLE = "download_not_available"
    }
}

/**
 * State holder for Slice 6 People & Documents:
 * loads and searches the employee directory, opens person detail and HR edit sheet
 * with idempotent `PATCH /v1/people/{id}` saves, lists documents, requests short-lived
 * signed HTTPS download URLs with zero persistent caching, and opens the shared
 * access-request dialog on `403`.
 */
class PeopleDocumentsViewModel(
    private val apiClient: ApiV1Client,
    private val undoController: UndoController? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow(PeopleDocumentsUiState())
    val uiState: StateFlow<PeopleDocumentsUiState> = _uiState.asStateFlow()

    /** Switches between Directory and Documents tabs and loads data for the target tab. */
    fun selectTab(tab: PeopleDocumentsTab) {
        _uiState.update {
            it.copy(
                activeTab = tab,
                errorMessage = null,
                downloadError = null,
            )
        }
        when (tab) {
            PeopleDocumentsTab.Directory -> loadPeople()
            PeopleDocumentsTab.Documents -> loadDocuments()
        }
    }

    /** Updates the search query and reloads the directory when on the Directory tab. */
    fun onSearchQueryChanged(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    /** Executes a directory search with the current query and status filter. */
    fun submitSearch() {
        loadPeople(
            query = _uiState.value.searchQuery.trim().takeIf { it.isNotEmpty() },
            status = _uiState.value.statusFilter.takeIf { it != "all" },
        )
    }

    /** Loads the employee directory from `GET /v1/people`. */
    fun loadPeople(
        query: String? = _uiState.value.searchQuery.trim().takeIf { it.isNotEmpty() },
        status: String? = _uiState.value.statusFilter.takeIf { it != "all" },
    ) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    errorMessage = null,
                )
            }
            when (val result = apiClient.fetchPeople(query = query, status = status)) {
                is ApiResult.Success -> {
                    val data = result.data
                    val denied = data.accessDenied == true
                    _uiState.update { state ->
                        state.copy(
                            isLoading = false,
                            people = if (denied) emptyList() else data.items,
                            canEditPeople = !denied && data.canEdit,
                            accessDenied = denied,
                            grantorCount = data.grantorCount ?: state.grantorCount,
                            errorMessage = null,
                        )
                    }
                }
                is ApiResult.Failure -> {
                    if (result.statusCode == 403) {
                        _uiState.update { state ->
                            state.copy(
                                isLoading = false,
                                people = emptyList(),
                                accessDenied = true,
                                showRequestAccessDialog = true,
                                errorMessage = null,
                            )
                        }
                    } else {
                        _uiState.update { state ->
                            state.copy(
                                isLoading = false,
                                errorMessage = result.message,
                            )
                        }
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update { state ->
                        state.copy(
                            isLoading = false,
                            errorMessage = result.message,
                        )
                    }
                }
            }
        }
    }

    /** Opens the detail dialog for [person] and fetches full data from `GET /v1/people/{id}`. */
    fun openPersonDetail(person: PersonSummary) {
        val fallbackDetail = PersonDetail(
            id = person.id,
            fullName = person.fullName,
            fullNameAr = person.fullNameAr,
            jobTitle = person.jobTitle,
            department = person.department,
            status = person.status,
            email = person.email,
            phone = person.phone,
            employeeCode = person.employeeCode,
            canEdit = _uiState.value.canEditPeople,
        )
        _uiState.update {
            it.copy(
                showDetailDialog = true,
                isDetailLoading = true,
                selectedPerson = fallbackDetail,
                editError = null,
            )
        }
        viewModelScope.launch {
            when (val result = apiClient.fetchPersonDetail(person.id)) {
                is ApiResult.Success -> {
                    val data = result.data
                    _uiState.update { state ->
                        state.copy(
                            isDetailLoading = false,
                            selectedPerson = data.copy(
                                canEdit = data.canEdit || state.canEditPeople,
                            ),
                        )
                    }
                }
                is ApiResult.Failure -> {
                    if (result.statusCode == 403) {
                        _uiState.update { state ->
                            state.copy(
                                isDetailLoading = false,
                                showDetailDialog = false,
                                accessDenied = true,
                                showRequestAccessDialog = true,
                            )
                        }
                    } else {
                        _uiState.update { it.copy(isDetailLoading = false) }
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update { it.copy(isDetailLoading = false) }
                }
            }
        }
    }

    /** Closes the person detail dialog. */
    fun dismissPersonDetail() {
        _uiState.update {
            it.copy(
                showDetailDialog = false,
                isDetailLoading = false,
                selectedPerson = null,
            )
        }
    }

    /** Opens the HR edit sheet initialized from the currently selected person. */
    fun openEditSheet() {
        val person = _uiState.value.selectedPerson ?: return
        _uiState.update {
            it.copy(
                showDetailDialog = false,
                showEditSheet = true,
                editError = null,
                saveSuccessMessage = null,
                editDraft = PersonEditDraft(
                    personId = person.id,
                    fullName = person.fullName,
                    jobTitle = person.jobTitle.orEmpty(),
                    department = person.department.orEmpty(),
                    phone = person.phone.orEmpty(),
                    status = person.status,
                ),
            )
        }
    }

    /** Closes the HR edit sheet without saving. */
    fun dismissEditSheet() {
        _uiState.update {
            it.copy(
                showEditSheet = false,
                isSavingPerson = false,
                editError = null,
            )
        }
    }

    fun onEditFullNameChanged(value: String) {
        _uiState.update { it.copy(editDraft = it.editDraft.copy(fullName = value), editError = null) }
    }

    fun onEditJobTitleChanged(value: String) {
        _uiState.update { it.copy(editDraft = it.editDraft.copy(jobTitle = value), editError = null) }
    }

    fun onEditDepartmentChanged(value: String) {
        _uiState.update { it.copy(editDraft = it.editDraft.copy(department = value), editError = null) }
    }

    fun onEditPhoneChanged(value: String) {
        _uiState.update { it.copy(editDraft = it.editDraft.copy(phone = value), editError = null) }
    }

    /**
     * Persists HR edits via idempotent `PATCH /v1/people/{id}`.
     * Guards against duplicate in-flight submits and updates the directory list in memory.
     */
    fun savePersonEdits() {
        val current = _uiState.value
        if (current.isSavingPerson) return
        val draft = current.editDraft
        if (draft.personId.isBlank() || draft.fullName.isBlank()) {
            _uiState.update { it.copy(editError = "Name is required.") }
            return
        }
        val previousPerson = current.selectedPerson
        viewModelScope.launch {
            _uiState.update { it.copy(isSavingPerson = true, editError = null) }
            val result = apiClient.updatePerson(
                personId = draft.personId,
                request = UpdatePersonRequest(
                    fullName = draft.fullName.trim(),
                    jobTitle = draft.jobTitle.trim().takeIf { it.isNotEmpty() },
                    department = draft.department.trim().takeIf { it.isNotEmpty() },
                    phone = draft.phone.trim().takeIf { it.isNotEmpty() },
                    status = draft.status.takeIf { it.isNotBlank() },
                ),
                idempotencyKey = UUID.randomUUID().toString(),
            )
            when (result) {
                is ApiResult.Success -> {
                    val updated = result.data
                    _uiState.update { state ->
                        val updatedList = state.people.map { item ->
                            if (item.id == updated.id) {
                                item.copy(
                                    fullName = updated.fullName,
                                    jobTitle = updated.jobTitle,
                                    department = updated.department,
                                    phone = updated.phone,
                                    status = updated.status,
                                )
                            } else {
                                item
                            }
                        }
                        state.copy(
                            isSavingPerson = false,
                            showEditSheet = false,
                            selectedPerson = updated,
                            people = updatedList,
                            editError = null,
                            saveSuccessMessage = updated.fullName,
                        )
                    }
                    undoController?.show(
                        message = updated.fullName,
                        undoClass = if (previousPerson != null) {
                            UndoClass.SERVER_COMPENSATING
                        } else {
                            UndoClass.IRREVERSIBLE
                        },
                    )
                }
                is ApiResult.Failure -> {
                    if (result.statusCode == 403) {
                        _uiState.update { state ->
                            state.copy(
                                isSavingPerson = false,
                                showEditSheet = false,
                                accessDenied = true,
                                showRequestAccessDialog = true,
                            )
                        }
                    } else {
                        _uiState.update { state ->
                            state.copy(
                                isSavingPerson = false,
                                editError = result.message,
                            )
                        }
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update { state ->
                        state.copy(
                            isSavingPerson = false,
                            editError = result.message,
                        )
                    }
                }
            }
        }
    }

    /** Loads documents list from `GET /v1/documents`. */
    fun loadDocuments(
        scope: String? = _uiState.value.documentsScope.takeIf { it != "all" },
        employeeId: String? = null,
    ) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    errorMessage = null,
                    downloadError = null,
                )
            }
            when (val result = apiClient.fetchDocuments(scope = scope, employeeId = employeeId)) {
                is ApiResult.Success -> {
                    val data = result.data
                    val denied = data.accessDenied == true
                    _uiState.update { state ->
                        state.copy(
                            isLoading = false,
                            documents = if (denied) emptyList() else data.items,
                            canUploadDocuments = !denied && data.canUpload,
                            accessDenied = denied,
                            grantorCount = data.grantorCount ?: state.grantorCount,
                            errorMessage = null,
                        )
                    }
                }
                is ApiResult.Failure -> {
                    if (result.statusCode == 403) {
                        _uiState.update { state ->
                            state.copy(
                                isLoading = false,
                                documents = emptyList(),
                                accessDenied = true,
                                showRequestAccessDialog = true,
                                errorMessage = null,
                            )
                        }
                    } else {
                        _uiState.update { state ->
                            state.copy(
                                isLoading = false,
                                errorMessage = result.message,
                            )
                        }
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update { state ->
                        state.copy(
                            isLoading = false,
                            errorMessage = result.message,
                        )
                    }
                }
            }
        }
    }

    /**
     * Fetches a short-lived signed HTTPS download URL for [documentId] and exposes it via
     * [PeopleDocumentsUiState.pendingDownloadUrl]. Never caches file bytes on disk.
     */
    fun requestDocumentDownload(documentId: String) {
        if (_uiState.value.isDownloadingDocumentId != null) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isDownloadingDocumentId = documentId,
                    downloadError = null,
                    pendingDownloadUrl = null,
                )
            }
            when (val result = apiClient.fetchDocumentDownloadUrl(documentId)) {
                is ApiResult.Success -> {
                    val url = result.data.url.trim()
                    if (isSafeDownloadUrl(url)) {
                        _uiState.update {
                            it.copy(
                                isDownloadingDocumentId = null,
                                pendingDownloadUrl = url,
                                downloadError = null,
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                isDownloadingDocumentId = null,
                                pendingDownloadUrl = null,
                                downloadError = PeopleDocumentsUiState.DOWNLOAD_INVALID_URL,
                            )
                        }
                    }
                }
                is ApiResult.Failure -> {
                    val err = if (result.statusCode == 404) {
                        PeopleDocumentsUiState.DOWNLOAD_NOT_AVAILABLE
                    } else {
                        result.message
                    }
                    _uiState.update {
                        it.copy(
                            isDownloadingDocumentId = null,
                            pendingDownloadUrl = null,
                            downloadError = err,
                        )
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update {
                        it.copy(
                            isDownloadingDocumentId = null,
                            pendingDownloadUrl = null,
                            downloadError = result.message,
                        )
                    }
                }
            }
        }
    }

    /** Clears the one-shot signed HTTPS download URL after the UI opens it via `ACTION_VIEW`. */
    fun consumePendingDownloadUrl() {
        _uiState.update { it.copy(pendingDownloadUrl = null) }
    }

    /** Reloads the currently active tab. */
    fun retry() {
        when (_uiState.value.activeTab) {
            PeopleDocumentsTab.Directory -> loadPeople()
            PeopleDocumentsTab.Documents -> loadDocuments()
        }
    }

    fun openRequestAccessDialog() {
        _uiState.update { it.copy(showRequestAccessDialog = true) }
    }

    fun dismissRequestAccessDialog() {
        _uiState.update { it.copy(showRequestAccessDialog = false) }
    }

    /** Submits an access request for `sectionKey = "people"` via `POST /v1/access-requests`. */
    fun submitAccessRequest(reason: String) {
        if (_uiState.value.isSubmittingAccessRequest) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmittingAccessRequest = true) }
            val result = apiClient.createAccessRequest(
                request = CreateAccessRequestBody(
                    sectionKey = "people",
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
}
