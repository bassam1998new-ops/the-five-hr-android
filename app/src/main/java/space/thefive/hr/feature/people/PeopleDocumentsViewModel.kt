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
import space.thefive.hr.core.network.CreatePersonRequest
import space.thefive.hr.core.network.DecideDetailsRequestBody
import space.thefive.hr.core.network.DecideServiceRequestBody
import space.thefive.hr.core.network.DetailsRequestItem
import space.thefive.hr.core.network.DocumentItem
import space.thefive.hr.core.network.InvitePersonRequest
import space.thefive.hr.core.network.PersonDetail
import space.thefive.hr.core.network.PersonSignInStatusResponse
import space.thefive.hr.core.network.PersonSummary
import space.thefive.hr.core.network.ServiceRequestItem
import space.thefive.hr.core.network.UpdatePersonRequest
import space.thefive.hr.core.network.isSafeDownloadUrl
import space.thefive.hr.core.ui.UndoClass
import space.thefive.hr.core.ui.UndoController
import java.util.UUID

/**
 * Active section door inside the People & Documents screen (`#2896`).
 * Preserves the frozen Prototype v13 five-door layout (`Everyone`, `Teams`,
 * `Join, leave`, `Requests`, `Documents`). Doors whose backend routes are not
 * yet deployed on the active staging API surface honest canonical notices
 * instead of fabricated data or counts.
 */
enum class PeopleDocumentsTab {
    Directory,
    Teams,
    JoiningLeaving,
    Requests,
    Documents,
}

/** Display mode for the People Everyone door (List rows vs 3-column Face Wall). */
enum class PeopleViewMode {
    List,
    Faces,
}

/** Draft for creating a new employee via `POST /v1/people`. */
data class AddPersonDraft(
    val fullName: String = "",
    val email: String = "",
    val phone: String = "",
    val jobTitle: String = "",
    val department: String = "",
    val code: String = "",
)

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
    val viewMode: PeopleViewMode = PeopleViewMode.List,
    val isLoading: Boolean = true,
    val isDetailLoading: Boolean = false,
    val isSavingPerson: Boolean = false,
    val isDownloadingDocumentId: String? = null,
    val searchQuery: String = "",
    val statusFilter: String = "all",
    val people: List<PersonSummary> = emptyList(),
    /** Canonical server `totalCount` from unfiltered `GET /v1/people`; never guessed from filtered pages. */
    val totalPeopleCount: Int? = null,
    val canEditPeople: Boolean = false,
    val canAddPeople: Boolean = false,
    val canInvitePeople: Boolean = false,
    val departmentOptions: List<String> = emptyList(),
    val selectedPerson: PersonDetail? = null,
    val selectedPersonSignIn: PersonSignInStatusResponse? = null,
    val isSignInActionBusy: Boolean = false,
    val generatedInviteLink: String? = null,
    val signInActionMessage: String? = null,
    val showDetailDialog: Boolean = false,
    val showEditSheet: Boolean = false,
    val showAddSheet: Boolean = false,
    val addDraft: AddPersonDraft = AddPersonDraft(),
    val isAddingPerson: Boolean = false,
    val addError: String? = null,
    val editDraft: PersonEditDraft = PersonEditDraft(),
    val editError: String? = null,
    val saveSuccessMessage: String? = null,
    val waitingDetailsRequests: List<DetailsRequestItem> = emptyList(),
    val waitingServiceRequests: List<ServiceRequestItem> = emptyList(),
    val isDecidingRequestId: String? = null,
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
    val waitingRequestsCount: Int
        get() = waitingDetailsRequests.size + waitingServiceRequests.size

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

    /** Switches across the frozen five People doors and loads canonical data where deployed. */
    fun selectTab(tab: PeopleDocumentsTab) {
        _uiState.update {
            it.copy(
                activeTab = tab,
                isLoading = when (tab) {
                    PeopleDocumentsTab.Teams,
                    PeopleDocumentsTab.JoiningLeaving,
                    -> false
                    else -> it.isLoading
                },
                errorMessage = null,
                downloadError = null,
            )
        }
        when (tab) {
            PeopleDocumentsTab.Directory -> loadPeople()
            PeopleDocumentsTab.Teams,
            PeopleDocumentsTab.JoiningLeaving,
            -> Unit
            PeopleDocumentsTab.Requests -> loadWaitingRequests()
            PeopleDocumentsTab.Documents -> loadDocuments()
        }
    }

    /** Toggles between List rows and Face Wall grid inside the Everyone door. */
    fun toggleViewMode() {
        _uiState.update { state ->
            state.copy(
                viewMode = if (state.viewMode == PeopleViewMode.List) {
                    PeopleViewMode.Faces
                } else {
                    PeopleViewMode.List
                },
            )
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
                    val isUnfiltered = query.isNullOrBlank() && status.isNullOrBlank()
                    _uiState.update { state ->
                        state.copy(
                            isLoading = false,
                            people = if (denied) emptyList() else data.items,
                            totalPeopleCount = when {
                                denied -> null
                                isUnfiltered -> data.totalCount
                                else -> state.totalPeopleCount
                            },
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
                selectedPersonSignIn = null,
                generatedInviteLink = null,
                signInActionMessage = null,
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
                    loadPersonSignInSilently(person.id)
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
                selectedPersonSignIn = null,
                generatedInviteLink = null,
                signInActionMessage = null,
            )
        }
    }

    private fun loadPeopleOptionsSilently() {
        viewModelScope.launch {
            val res = apiClient.fetchPeopleOptions()
            if (res is ApiResult.Success) {
                _uiState.update {
                    it.copy(
                        canAddPeople = res.data.canAdd,
                        canInvitePeople = res.data.canInvite,
                        departmentOptions = res.data.departments,
                    )
                }
            }
        }
    }

    private fun loadPersonSignInSilently(personId: String) {
        viewModelScope.launch {
            val res = apiClient.fetchPersonSignIn(personId)
            if (res is ApiResult.Success) {
                _uiState.update { state ->
                    if (state.selectedPerson?.id == personId) {
                        state.copy(selectedPersonSignIn = res.data)
                    } else {
                        state
                    }
                }
            }
        }
    }

    fun openAddPersonSheet() {
        _uiState.update {
            it.copy(
                showAddSheet = true,
                addDraft = AddPersonDraft(),
                addError = null,
            )
        }
        loadPeopleOptionsSilently()
    }

    fun dismissAddPersonSheet() {
        _uiState.update {
            it.copy(
                showAddSheet = false,
                isAddingPerson = false,
                addError = null,
            )
        }
    }

    fun onAddDraftChanged(update: (AddPersonDraft) -> AddPersonDraft) {
        _uiState.update { it.copy(addDraft = update(it.addDraft), addError = null) }
    }

    /** Creates a new employee via `POST /v1/people`. */
    fun submitAddPerson() {
        val current = _uiState.value
        if (current.isAddingPerson) return
        val draft = current.addDraft
        if (draft.fullName.trim().isEmpty()) {
            _uiState.update { it.copy(addError = "Name is required.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isAddingPerson = true, addError = null) }
            val result = apiClient.createPerson(
                request = CreatePersonRequest(
                    name = draft.fullName.trim(),
                    email = draft.email.trim().ifBlank { null },
                    phone = draft.phone.trim().ifBlank { null },
                    position = draft.jobTitle.trim().ifBlank { null },
                    department = draft.department.trim().ifBlank { null },
                    code = draft.code.trim().ifBlank { null },
                ),
                idempotencyKey = UUID.randomUUID().toString(),
            )
            when (result) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isAddingPerson = false,
                            showAddSheet = false,
                            addDraft = AddPersonDraft(),
                        )
                    }
                    undoController?.show(
                        message = draft.fullName.trim(),
                        undoClass = UndoClass.IRREVERSIBLE,
                    )
                    loadPeople()
                }
                is ApiResult.Failure -> {
                    _uiState.update { it.copy(isAddingPerson = false, addError = result.message) }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update { it.copy(isAddingPerson = false, addError = result.message) }
                }
            }
        }
    }

    /** Generates a one-time invite link (`POST /v1/people/{id}/invite`) without persisting it. */
    fun inviteSelectedPerson() {
        val personId = _uiState.value.selectedPerson?.id ?: return
        if (_uiState.value.isSignInActionBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSignInActionBusy = true, signInActionMessage = null) }
            when (
                val res = apiClient.invitePerson(
                    personId = personId,
                    request = InvitePersonRequest(send = "link"),
                    idempotencyKey = UUID.randomUUID().toString(),
                )
            ) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isSignInActionBusy = false,
                            generatedInviteLink = res.data.link,
                            signInActionMessage = res.data.link ?: "Invite sent",
                        )
                    }
                    loadPersonSignInSilently(personId)
                }
                is ApiResult.Failure -> {
                    _uiState.update { it.copy(isSignInActionBusy = false, signInActionMessage = res.message) }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update { it.copy(isSignInActionBusy = false, signInActionMessage = res.message) }
                }
            }
        }
    }

    fun resetSelectedPersonSignIn() {
        val personId = _uiState.value.selectedPerson?.id ?: return
        if (_uiState.value.isSignInActionBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSignInActionBusy = true, signInActionMessage = null) }
            when (
                val res = apiClient.resetPersonSignIn(
                    personId = personId,
                    idempotencyKey = UUID.randomUUID().toString(),
                )
            ) {
                is ApiResult.Success -> {
                    _uiState.update { it.copy(isSignInActionBusy = false, signInActionMessage = "Reset sent") }
                    loadPersonSignInSilently(personId)
                }
                is ApiResult.Failure -> {
                    _uiState.update { it.copy(isSignInActionBusy = false, signInActionMessage = res.message) }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update { it.copy(isSignInActionBusy = false, signInActionMessage = res.message) }
                }
            }
        }
    }

    fun removeSelectedPersonAccess() {
        val personId = _uiState.value.selectedPerson?.id ?: return
        if (_uiState.value.isSignInActionBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSignInActionBusy = true, signInActionMessage = null) }
            when (
                val res = apiClient.removePersonAccess(
                    personId = personId,
                    idempotencyKey = UUID.randomUUID().toString(),
                )
            ) {
                is ApiResult.Success -> {
                    _uiState.update { it.copy(isSignInActionBusy = false, signInActionMessage = "Access removed") }
                    loadPersonSignInSilently(personId)
                }
                is ApiResult.Failure -> {
                    _uiState.update { it.copy(isSignInActionBusy = false, signInActionMessage = res.message) }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update { it.copy(isSignInActionBusy = false, signInActionMessage = res.message) }
                }
            }
        }
    }

    /** Loads waiting details-change and service requests for the People Requests door. */
    fun loadWaitingRequests() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val detailsRes = apiClient.fetchWaitingDetailsRequests()
            val servicesRes = apiClient.fetchWaitingServiceRequests()
            val denied = (detailsRes is ApiResult.Failure && detailsRes.statusCode == 403) &&
                (servicesRes is ApiResult.Failure && servicesRes.statusCode == 403)
            if (denied) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        waitingDetailsRequests = emptyList(),
                        waitingServiceRequests = emptyList(),
                        accessDenied = true,
                        showRequestAccessDialog = true,
                    )
                }
                return@launch
            }
            val details = (detailsRes as? ApiResult.Success)?.data?.requests.orEmpty()
            val services = (servicesRes as? ApiResult.Success)?.data?.requests.orEmpty()
            val err = when {
                detailsRes is ApiResult.Success || servicesRes is ApiResult.Success -> null
                detailsRes is ApiResult.Failure -> detailsRes.message
                detailsRes is ApiResult.NetworkError -> detailsRes.message
                else -> null
            }
            _uiState.update {
                it.copy(
                    isLoading = false,
                    waitingDetailsRequests = details,
                    waitingServiceRequests = services,
                    errorMessage = err,
                )
            }
        }
    }

    fun decideDetailsRequest(requestId: String, decision: String) {
        if (_uiState.value.isDecidingRequestId != null) return
        viewModelScope.launch {
            _uiState.update { it.copy(isDecidingRequestId = requestId) }
            val res = apiClient.decideDetailsRequest(
                requestId = requestId,
                request = DecideDetailsRequestBody(decision = decision),
                idempotencyKey = UUID.randomUUID().toString(),
            )
            if (res is ApiResult.Success) {
                _uiState.update { state ->
                    state.copy(
                        isDecidingRequestId = null,
                        waitingDetailsRequests = state.waitingDetailsRequests.filterNot { it.id == requestId },
                    )
                }
            } else {
                _uiState.update { it.copy(isDecidingRequestId = null) }
            }
        }
    }

    fun decideServiceRequest(requestId: String, decision: String) {
        if (_uiState.value.isDecidingRequestId != null) return
        viewModelScope.launch {
            _uiState.update { it.copy(isDecidingRequestId = requestId) }
            val res = apiClient.decideServiceRequest(
                requestId = requestId,
                request = DecideServiceRequestBody(decision = decision),
                idempotencyKey = UUID.randomUUID().toString(),
            )
            if (res is ApiResult.Success) {
                _uiState.update { state ->
                    state.copy(
                        isDecidingRequestId = null,
                        waitingServiceRequests = state.waitingServiceRequests.filterNot { it.id == requestId },
                    )
                }
            } else {
                _uiState.update { it.copy(isDecidingRequestId = null) }
            }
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
            PeopleDocumentsTab.Teams,
            PeopleDocumentsTab.JoiningLeaving,
            -> Unit
            PeopleDocumentsTab.Requests -> loadWaitingRequests()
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
