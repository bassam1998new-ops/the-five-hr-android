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
import space.thefive.hr.core.network.PersonDetail
import space.thefive.hr.core.network.PersonSignInStatusResponse
import space.thefive.hr.core.network.PersonSummary
import space.thefive.hr.core.network.ServiceRequestItem
import space.thefive.hr.core.network.PeopleActorIdentity
import space.thefive.hr.core.network.PeopleActorScope
import space.thefive.hr.core.network.PersonEditIntent
import space.thefive.hr.core.network.PersonEditSource
import space.thefive.hr.core.network.PersonVisibleFields
import space.thefive.hr.core.network.canonicalPeopleUuid
import kotlinx.serialization.json.JsonObject
import space.thefive.hr.core.network.PeopleDocumentSnapshot
import space.thefive.hr.core.network.PeopleInviteReceipt
import space.thefive.hr.core.network.PeopleResetReceipt
import space.thefive.hr.core.network.PeopleRemoveReceipt
import space.thefive.hr.core.network.documentBelongsToEmployee
import space.thefive.hr.core.network.isPeopleSecretHttps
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

enum class PersonDocumentsStatus { NotLoaded, Loading, Ready, Unavailable }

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
    val canAddPeople: Boolean = false,
    val canInvitePeople: Boolean = false,
    val departmentOptions: List<String> = emptyList(),
    val selectedPerson: PersonDetail? = null,
    val personPresentationId: Long? = null,
    val personDocuments: List<DocumentItem> = emptyList(),
    val personDocumentsStatus: PersonDocumentsStatus = PersonDocumentsStatus.NotLoaded,
    val personDocumentsLimited: Boolean = false,
    val selectedPersonSignIn: PersonSignInStatusResponse? = null,
    val signInCapabilityEpoch: Long? = null,
    val isSignInActionBusy: Boolean = false,
    val generatedInviteLink: String? = null,
    val signInActionMessage: String? = null,
    val signInPendingAction: String? = null,
    val showDetailDialog: Boolean = false,
    val showEditSheet: Boolean = false,
    val showAddSheet: Boolean = false,
    val addPresentationId: Long? = null,
    val addDraft: AddPersonDraft = AddPersonDraft(),
    val isAddingPerson: Boolean = false,
    val addSaveUnknown: Boolean = false,
    val addError: String? = null,
    val editDraft: PersonEditDraft = PersonEditDraft(),
    val editError: String? = null,
    val editSaveUnknown: Boolean = false,
    val saveSuccessMessage: String? = null,
    val waitingDetailsRequests: List<DetailsRequestItem> = emptyList(),
    val waitingServiceRequests: List<ServiceRequestItem> = emptyList(),
    val isDecidingRequestId: String? = null,
    val documents: List<DocumentItem> = emptyList(),
    val documentsPresentationId: Long? = null,
    val documentsLimited: Boolean = false,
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
        const val EDIT_NOT_CONFIRMED = "people_edit_not_confirmed"
        const val EDIT_RELOAD_REQUIRED = "people_edit_reload_required"
        const val PEOPLE_SCOPE_RETIRED = "people_scope_retired"
        const val PEOPLE_EDIT_CONFLICT = "people_edit_conflict"
        const val PEOPLE_SAVE_UNKNOWN = "people_save_unknown"
        const val PEOPLE_BAD_DETAIL = "people_bad_detail"
        const val INVITE_UNKNOWN = "people_invite_unknown"
        const val SIGN_IN_UNKNOWN = "people_signin_unknown"
        const val RESET_SENT = "people_reset_sent"
        const val ACCESS_REMOVED = "people_access_removed"
        const val SIGN_IN_UNAVAILABLE = "people_signin_unavailable"
    }
}

/**
 * State holder for Slice 6 People & Documents:
 * loads and searches the employee directory, opens person detail and HR edit sheet
 * with idempotent `PATCH /v1/people/{id}/details` saves, lists documents, requests short-lived
 * signed HTTPS download URLs with zero persistent caching, and opens the shared
 * access-request dialog on `403`.
 */
class PeopleDocumentsViewModel(
    private val apiClient: ApiV1Client,
    private val undoController: UndoController? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow(PeopleDocumentsUiState())
    val uiState: StateFlow<PeopleDocumentsUiState> = _uiState.asStateFlow()

    private var directoryGeneration = 0L
    private var directoryScope: PeopleActorScope? = null
    private var directoryIdentity: PeopleActorIdentity? = null
    private var directoryPersonIds = emptyMap<String, String>()
    private var nextAddPresentationId = 0L
    private data class AddPresentation(val id: Long, val generation: Long, val scope: PeopleActorScope)
    private var addPresentation: AddPresentation? = null
    private var createInFlight = false
    private var editInFlight = false
    private var personGeneration = 0L
    private var personScope: PeopleActorScope? = null
    private var editSource: PersonEditSource? = null

    private data class PendingCreate(
        val identity: PeopleActorIdentity,
        val request: CreatePersonRequest,
        val key: String,
        val draft: AddPersonDraft,
    )
    private data class PendingEdit(
        val identity: PeopleActorIdentity,
        val personId: String,
        val expectedPersonId: String,
        val payload: JsonObject,
        val intent: PersonEditIntent,
        val key: String,
        val draft: PersonEditDraft,
    )
    private val pendingCreates = mutableMapOf<PeopleActorIdentity, PendingCreate>()
    private val pendingEdits = mutableMapOf<Pair<PeopleActorIdentity, String>, PendingEdit>()

    private var documentsGeneration = 0L
    private var documentsScope: PeopleActorScope? = null
    private var downloadGeneration = 0L
    private data class DownloadContext(val scope: PeopleActorScope, val sourcePresentation: Long,
        val personId: String?, val documentId: String, val generation: Long)
    private class PendingDownload(val context: DownloadContext, val url: String,
        val receivedAtNanos: Long, val expiresInSeconds: Long)
    private var pendingDownload: PendingDownload? = null
    private enum class SignInAction { Invite, Reset, Remove }
    private data class SignInAttempt(val action: SignInAction, val key: String?)
    private val pendingSignIn = mutableMapOf<Pair<PeopleActorIdentity, String>, SignInAttempt>()
    private val signInInFlight = mutableSetOf<Pair<PeopleActorIdentity, String>>()

    private var signInReadEpoch = 0L
    private class SignInReadTicket(val epoch: Long, val generation: Long, val scope: PeopleActorScope,
        val employeeId: String, val retainedLink: String?, val confirmedInviteAttempt: SignInAttempt?)
    private class SignInCapability(val epoch: Long, val generation: Long, val scope: PeopleActorScope,
        val employeeId: String, val status: PersonSignInStatusResponse)
    private var signInRead: SignInReadTicket? = null
    private var signInCapability: SignInCapability? = null

    private fun invalidateSignInRead() {
        signInReadEpoch++
        signInRead = null
        signInCapability = null
        _uiState.update { it.copy(selectedPersonSignIn = null, signInCapabilityEpoch = null, generatedInviteLink = null) }
    }

    private fun signInTicketCurrent(ticket: SignInReadTicket): Boolean =
        signInRead === ticket && signInReadEpoch == ticket.epoch &&
            detailCurrent(ticket.generation, ticket.scope, ticket.employeeId)

    private fun signInCapabilityCurrent(capability: SignInCapability): Boolean =
        signInRead == null && signInCapability === capability && signInReadEpoch == capability.epoch &&
            detailCurrent(capability.generation, capability.scope, capability.employeeId) &&
            _uiState.value.signInCapabilityEpoch == capability.epoch && _uiState.value.selectedPersonSignIn === capability.status

    private fun retireDownloads() {
        downloadGeneration++
        pendingDownload = null
        _uiState.update { it.copy(isDownloadingDocumentId = null, pendingDownloadUrl = null, downloadError = null) }
    }

    private fun detailCurrent(generation: Long, scope: PeopleActorScope, personId: String): Boolean =
        personCurrent(generation, scope, personId) && _uiState.value.showDetailDialog &&
            _uiState.value.personPresentationId == generation

    private fun globalDocumentsCurrent(generation: Long, scope: PeopleActorScope): Boolean =
        documentsGeneration == generation && _uiState.value.activeTab == PeopleDocumentsTab.Documents &&
            apiClient.isPeopleScopeCurrent(scope)

    private fun documentRows(snapshot: PeopleDocumentSnapshot, employeeId: String?): List<DocumentItem>? {
        if (snapshot.items.size > 100 || snapshot.items.any { !it.validFor(employeeId) } ||
            snapshot.items.map { canonicalPeopleUuid(it.id) }.toSet().size != snapshot.items.size) return null
        return snapshot.items.map { it.toPresentation() }
    }

    private fun directoryPresentationCurrent(generation: Long): Boolean =
        directoryGeneration == generation && _uiState.value.activeTab == PeopleDocumentsTab.Directory

    private fun directoryCurrent(generation: Long, scope: PeopleActorScope): Boolean =
        directoryPresentationCurrent(generation) && apiClient.isPeopleScopeCurrent(scope)

    private fun personPresentationCurrent(generation: Long, personId: String): Boolean =
        personGeneration == generation && _uiState.value.selectedPerson?.id == personId &&
            (_uiState.value.showDetailDialog || _uiState.value.showEditSheet)

    private fun personCurrent(generation: Long, scope: PeopleActorScope, personId: String): Boolean =
        personPresentationCurrent(generation, personId) && apiClient.isPeopleScopeCurrent(scope)

    private fun addCurrent(presentation: AddPresentation): Boolean =
        addPresentation === presentation && _uiState.value.addPresentationId == presentation.id &&
            _uiState.value.showAddSheet && _uiState.value.canAddPeople && !_uiState.value.accessDenied &&
            directoryScope === presentation.scope &&
            directoryCurrent(presentation.generation, presentation.scope)

    private fun clearAddPresentation() {
        addPresentation = null
        _uiState.update { it.copy(showAddSheet = false, addPresentationId = null,
            isAddingPerson = false, addDraft = AddPersonDraft(), addSaveUnknown = false, addError = null) }
    }

    /** Retire data and all mutable UI drafts; unknown operation records stay in their separate per-identity maps. */
    private fun scrubRetiredPeople() {
        directoryScope = null
        directoryPersonIds = emptyMap()
        documentsGeneration++
        documentsScope = null
        retireDownloads()
        invalidateSignInRead()
        personGeneration++
        personScope = null
        editSource = null
        addPresentation = null
        _uiState.update { it.copy(
            people = emptyList(), totalPeopleCount = null, departmentOptions = emptyList(),
            searchQuery = "", statusFilter = "all",
            documents = emptyList(), documentsLimited = false, documentsPresentationId = null,
            personDocuments = emptyList(), personDocumentsStatus = PersonDocumentsStatus.NotLoaded, personDocumentsLimited = false,
            pendingDownloadUrl = null, isDownloadingDocumentId = null, downloadError = null,
            waitingDetailsRequests = emptyList(), waitingServiceRequests = emptyList(), isDecidingRequestId = null,
            canAddPeople = false, canInvitePeople = false, canUploadDocuments = false,
            showAddSheet = false, addPresentationId = null, isAddingPerson = false,
            addDraft = AddPersonDraft(), addSaveUnknown = false, addError = null,
            showDetailDialog = false, showEditSheet = false, isDetailLoading = false, isSavingPerson = false,
            editDraft = PersonEditDraft(), editSaveUnknown = false, editError = null,
            selectedPerson = null, personPresentationId = null, selectedPersonSignIn = null, generatedInviteLink = null,
            isSignInActionBusy = false, signInActionMessage = null, signInPendingAction = null, saveSuccessMessage = null,
            showRequestAccessDialog = false, accessRequestPending = false, accessDenied = false,
            grantorCount = 0, isSubmittingAccessRequest = false,
        ) }
    }

    private fun retireDirectory(generation: Long) {
        if (directoryGeneration != generation || _uiState.value.activeTab != PeopleDocumentsTab.Directory) return
        scrubRetiredPeople()
        _uiState.update { it.copy(isLoading = false, errorMessage = PeopleDocumentsUiState.PEOPLE_SCOPE_RETIRED) }
    }

    private fun keepOnlyIdentity(identity: PeopleActorIdentity) {
        // A user may return to another workplace in the same verified session;
        // keep its unknown request isolated. Never carry forms across sign-in sessions.
        fun sameSignIn(other: PeopleActorIdentity) = other.userId == identity.userId && other.sessionId == identity.sessionId
        pendingCreates.entries.removeAll { !sameSignIn(it.key) }
        pendingEdits.entries.removeAll { !sameSignIn(it.key.first) }
        pendingSignIn.entries.removeAll { !sameSignIn(it.key.first) }
    }

    private fun ambiguous(result: ApiResult<*>): Boolean = when (result) {
        is ApiResult.NetworkError -> true
        is ApiResult.Failure -> !(result.code == "people_scope_not_sent" && result.statusCode == 0) && (result.statusCode == 0 || result.statusCode == 408 ||
            (result.statusCode == 409 && result.code in setOf("idempotency_conflict", "request_in_progress", "outcome_unknown")) ||
            result.statusCode == 429 ||
            result.statusCode in 200..299 || result.statusCode >= 500)
        is ApiResult.Success -> false
    }

    /** Switches across the frozen five People doors and loads canonical data where deployed. */
    fun selectTab(tab: PeopleDocumentsTab) {
        if (directoryScope?.let { !apiClient.isPeopleScopeCurrent(it) } == true ||
            personScope?.let { !apiClient.isPeopleScopeCurrent(it) } == true ||
            documentsScope?.let { !apiClient.isPeopleScopeCurrent(it) } == true) {
            scrubRetiredPeople()
        }
        if (tab != PeopleDocumentsTab.Directory) {
            directoryGeneration++
            directoryScope = null
            directoryPersonIds = emptyMap()
        }
        clearAddPresentation()
        documentsGeneration++
        documentsScope = null
        retireDownloads()
        invalidateSignInRead()
        personGeneration++
        personScope = null
        editSource = null
        _uiState.update {
            it.copy(
                activeTab = tab,
                showAddSheet = false,
                showDetailDialog = false,
                showEditSheet = false,
                isSavingPerson = false,
                isAddingPerson = false,
                isDetailLoading = false,
                selectedPerson = null,
                personPresentationId = null,
                personDocuments = emptyList(),
                personDocumentsStatus = PersonDocumentsStatus.NotLoaded,
                personDocumentsLimited = false,
                documents = emptyList(),
                documentsPresentationId = null,
                documentsLimited = false,
                selectedPersonSignIn = null,
                generatedInviteLink = null,
                isSignInActionBusy = false,
                signInPendingAction = null,
                signInActionMessage = null,
                saveSuccessMessage = null,
                canAddPeople = false,
                canInvitePeople = false,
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

    /** Load directory and Add capability under one verified caller and generation. */
    fun loadPeople(
        query: String? = _uiState.value.searchQuery.trim().takeIf { it.isNotEmpty() },
        status: String? = _uiState.value.statusFilter.takeIf { it != "all" },
    ) {
        val credentialsRetired = directoryScope?.let { !apiClient.isPeopleScopeCurrent(it) } == true ||
            personScope?.let { !apiClient.isPeopleScopeCurrent(it) } == true
        if (credentialsRetired) scrubRetiredPeople()
        // A fresh directory generation cannot inherit an older Add presentation.
        clearAddPresentation()
        val generation = ++directoryGeneration
        directoryScope = null
        directoryPersonIds = emptyMap()
        _uiState.update { it.copy(isLoading = true, canAddPeople = false, canInvitePeople = false, departmentOptions = emptyList(), errorMessage = null) }
        viewModelScope.launch {
            val verified = apiClient.verifyPeopleScope(
                presentationCurrent = { directoryPresentationCurrent(generation) },
                allowTokenRefresh = true,
            )
            val scope = (verified as? ApiResult.Success)?.data
            if (generation != directoryGeneration || _uiState.value.activeTab != PeopleDocumentsTab.Directory) return@launch
            if (scope == null) { retireDirectory(generation); return@launch }
            keepOnlyIdentity(scope.identity)
            val identityRetired = directoryIdentity != null && directoryIdentity != scope.identity
            if (identityRetired) scrubRetiredPeople()
            directoryIdentity = scope.identity
            // Never carry the previous caller's search input to another workspace.
            val scopedQuery = query.takeUnless { credentialsRetired || identityRetired }
            val scopedStatus = status.takeUnless { credentialsRetired || identityRetired }
            when (val result = apiClient.fetchPeopleScoped(scope, scopedQuery, scopedStatus) { directoryCurrent(generation, scope) }) {
                is ApiResult.Success -> {
                    if (!directoryCurrent(generation, scope)) {
                        retireDirectory(generation)
                        return@launch
                    }
                    val data = result.data
                    if (data.total < 0 || data.items.map { canonicalPeopleUuid(it.id) }.toSet().size != data.items.size ||
                        data.items.any { canonicalPeopleUuid(it.id) == null ||
                            canonicalPeopleUuid(it.personId) == null || it.name.isBlank() || it.status.isBlank() }) {
                        _uiState.update { it.copy(isLoading = false, errorMessage = PeopleDocumentsUiState.PEOPLE_BAD_DETAIL) }
                        return@launch
                    }
                    directoryScope = scope
                    directoryPersonIds = data.items.associate { it.id to it.personId }
                    _uiState.update { state ->
                        state.copy(
                            isLoading = false,
                            people = data.items.map { it.toSummary() },
                            totalPeopleCount = if (scopedQuery.isNullOrBlank() && scopedStatus.isNullOrBlank()) data.total else state.totalPeopleCount,
                            accessDenied = false,
                            errorMessage = null,
                        )
                    }
                    val options = apiClient.fetchPeopleOptionsScoped(scope) { directoryCurrent(generation, scope) }
                    if (!directoryCurrent(generation, scope)) {
                        retireDirectory(generation)
                        return@launch
                    }
                    if (options is ApiResult.Success) {
                        directoryScope = scope
                        _uiState.update {
                            it.copy(canAddPeople = options.data.canAdd, canInvitePeople = options.data.canInvite, departmentOptions = options.data.departments)
                        }
                    }
                }
                is ApiResult.Failure -> {
                    if (generation != directoryGeneration) return@launch
                    if (!apiClient.isPeopleScopeCurrent(scope)) {
                        retireDirectory(generation)
                    } else if (result.statusCode == 403) {
                        _uiState.update { it.copy(isLoading = false, people = emptyList(), totalPeopleCount = null, accessDenied = true, showRequestAccessDialog = true) }
                    } else {
                        _uiState.update { it.copy(isLoading = false, errorMessage = result.message) }
                    }
                }
                is ApiResult.NetworkError -> if (directoryCurrent(generation, scope)) {
                    _uiState.update { it.copy(isLoading = false, errorMessage = result.message) }
                } else retireDirectory(generation)
            }
        }
    }

    /** Strict complete nullable detail, pinned to the selected person and current caller. */
    fun openPersonDetail(person: PersonSummary) {
        val selectedDirectoryScope = directoryScope ?: return
        val expectedPersonId = directoryPersonIds[person.id] ?: return
        if (!directoryCurrent(directoryGeneration, selectedDirectoryScope)) {
            retireDirectory(directoryGeneration)
            return
        }
        retireDownloads()
        invalidateSignInRead()
        val generation = ++personGeneration
        personScope = null
        editSource = null
        val fallbackDetail = PersonDetail(
            id = person.id, fullName = person.fullName, fullNameAr = person.fullNameAr,
            jobTitle = person.jobTitle, department = person.department, status = person.status,
            canEdit = false,
        )
        _uiState.update {
            it.copy(showDetailDialog = true, isDetailLoading = true, selectedPerson = fallbackDetail,
                personPresentationId = generation, personDocuments = emptyList(), personDocumentsStatus = PersonDocumentsStatus.NotLoaded,
                personDocumentsLimited = false, isSignInActionBusy = false, signInPendingAction = null,
                showEditSheet = false, isSavingPerson = false, saveSuccessMessage = null, selectedPersonSignIn = null, generatedInviteLink = null, signInActionMessage = null, editError = null, editSaveUnknown = false)
        }
        viewModelScope.launch {
            val verified = apiClient.verifyPeopleScope { personPresentationCurrent(generation, person.id) }
            val scope = (verified as? ApiResult.Success)?.data
            if (generation != personGeneration || _uiState.value.selectedPerson?.id != person.id) return@launch
            if (scope == null || scope.identity != selectedDirectoryScope.identity || canonicalPeopleUuid(person.id) == null) {
                retireDirectory(directoryGeneration)
                return@launch
            }
            keepOnlyIdentity(scope.identity)
            when (val result = apiClient.fetchPersonEditSource(scope, person.id) { personCurrent(generation, scope, person.id) }) {
                is ApiResult.Success -> {
                    if (!personCurrent(generation, scope, person.id)) {
                        retireEdit(generation)
                        return@launch
                    }
                    if (!result.data.validFor(person.id, expectedPersonId)) {
                        _uiState.update { it.copy(isDetailLoading = false, selectedPerson = null, showDetailDialog = false, errorMessage = PeopleDocumentsUiState.PEOPLE_BAD_DETAIL) }
                        return@launch
                    }
                    personScope = scope
                    editSource = result.data
                    _uiState.update { it.copy(isDetailLoading = false, selectedPerson = result.data.toDetail()) }
                    refreshCurrentSignIn(generation)
                }
                is ApiResult.Failure -> {
                    if (generation != personGeneration || _uiState.value.selectedPerson?.id != person.id) return@launch
                    if (!apiClient.isPeopleScopeCurrent(scope)) {
                        retireDirectory(directoryGeneration)
                    } else if (result.statusCode == 403) {
                        _uiState.update { it.copy(isDetailLoading = false, showDetailDialog = false, selectedPerson = null, accessDenied = true, showRequestAccessDialog = true) }
                    } else {
                        _uiState.update { it.copy(isDetailLoading = false, showDetailDialog = false, selectedPerson = null, errorMessage = if (result.code == "people_contract_invalid") PeopleDocumentsUiState.PEOPLE_BAD_DETAIL else result.message) }
                    }
                }
                is ApiResult.NetworkError -> if (personCurrent(generation, scope, person.id)) {
                    _uiState.update { it.copy(isDetailLoading = false, showDetailDialog = false, selectedPerson = null, errorMessage = result.message) }
                } else retireEdit(generation)
            }
        }
    }

    fun dismissPersonDetail(presentationId: Long? = _uiState.value.personPresentationId) {
        if (!personCallbackCurrent(presentationId, editing = false)) return
        retireDownloads()
        invalidateSignInRead()
        personGeneration++
        personScope = null
        editSource = null
        _uiState.update {
            it.copy(showDetailDialog = false, isDetailLoading = false, selectedPerson = null, personPresentationId = null,
                personDocuments = emptyList(), personDocumentsStatus = PersonDocumentsStatus.NotLoaded, personDocumentsLimited = false,
                selectedPersonSignIn = null, generatedInviteLink = null, signInActionMessage = null,
                signInPendingAction = null, isSignInActionBusy = false)
        }
    }

    /** The same refresh entry for the initial detail and later exact current-presentation reads. */
    internal fun refreshCurrentSignIn(presentationId: Long?) {
        if (presentationId != personGeneration) return
        val personId = _uiState.value.selectedPerson?.id ?: return
        loadPersonSignInSilently(personId)
    }

    /**
     * Retires the previous capability and hides any old secret synchronously,
     * before launching a fresh, exact read. Only its current ticket can install
     * authority or reveal a previously confirmed and still-valid invite link.
     */
    private fun loadPersonSignInSilently(
        personId: String,
        confirmedLink: String? = null,
        settledMessage: String? = null,
        confirmedInviteAttempt: SignInAttempt? = null,
    ) {
        val scope = personScope ?: return
        val generation = personGeneration
        if (!detailCurrent(generation, scope, personId)) {
            if (personGeneration == generation && !apiClient.isPeopleScopeCurrent(scope)) {
                scrubRetiredPeople()
                _uiState.update { it.copy(isLoading = false, errorMessage = PeopleDocumentsUiState.PEOPLE_SCOPE_RETIRED) }
            }
            return
        }
        val slot = scope.identity to personId
        val oldCapability = signInCapability
        val previousRead = signInRead
        val retainedLink = confirmedLink?.takeIf(::isPeopleSecretHttps)
            ?: oldCapability?.takeIf { signInCapabilityCurrent(it) && it.status.status == "invited_pending" }
                ?.let { _uiState.value.generatedInviteLink?.takeIf(::isPeopleSecretHttps) }
            ?: previousRead?.takeIf { signInTicketCurrent(it) }?.retainedLink
        val retainedAttempt = confirmedInviteAttempt?.takeIf { pendingSignIn[slot] === it }
            ?: previousRead?.takeIf { signInTicketCurrent(it) }?.confirmedInviteAttempt?.takeIf { pendingSignIn[slot] === it }
        val ticket = SignInReadTicket(++signInReadEpoch, generation, scope, personId, retainedLink, retainedAttempt)
        signInRead = ticket
        signInCapability = null
        val pendingAtStart = pendingSignIn[slot]
        _uiState.update { it.copy(selectedPersonSignIn = null, signInCapabilityEpoch = null, generatedInviteLink = null,
            isSignInActionBusy = true, signInPendingAction = pendingAtStart?.action?.name,
            signInActionMessage = if (pendingAtStart != null && slot !in signInInFlight)
                signInUnknownMessage(pendingAtStart.action) else settledMessage) }

        viewModelScope.launch {
            val res = apiClient.fetchPersonSignInScoped(scope, personId) { signInTicketCurrent(ticket) }
            if (!signInTicketCurrent(ticket)) {
                if (signInRead === ticket && personGeneration == generation && !apiClient.isPeopleScopeCurrent(scope)) {
                    scrubRetiredPeople()
                    _uiState.update { it.copy(isLoading = false, errorMessage = PeopleDocumentsUiState.PEOPLE_SCOPE_RETIRED) }
                }
                return@launch
            }
            val busy = slot in signInInFlight
            val data = (res as? ApiResult.Success)?.data
            val valid = data != null &&
                canonicalPeopleUuid(data.employeeId) == canonicalPeopleUuid(personId) &&
                canonicalPeopleUuid(data.orgId) == scope.identity.workplaceId &&
                data.status in setOf("not_invited", "invited_pending", "connected", "revoked")
            signInRead = null
            if (valid && data != null) {
                val status = data.toPresentation()
                signInCapability = SignInCapability(ticket.epoch, ticket.generation, ticket.scope, ticket.employeeId, status)
                // A legitimately issued link remains usable for an invited-pending
                // record even if the server no longer permits *another* invitation.
                val activeLink = ticket.retainedLink?.takeIf { status.status == "invited_pending" && isPeopleSecretHttps(it) && !busy }
                // A confirmed invite is not available for another unkeyed send
                // until this fresh read corroborates the retained link or confirms
                // that the invite is already superseded by connected/revoked access.
                // After a failed read the secret is intentionally lost and the
                // separate marker remains held for website verification.
                ticket.confirmedInviteAttempt?.let { attempt ->
                    if (pendingSignIn[slot] === attempt &&
                        (activeLink != null || status.status == "connected" || status.status == "revoked")) pendingSignIn.remove(slot)
                }
                val pending = pendingSignIn[slot]
                _uiState.update { it.copy(selectedPersonSignIn = status, signInCapabilityEpoch = ticket.epoch, generatedInviteLink = activeLink,
                    isSignInActionBusy = busy, signInPendingAction = pending?.action?.name,
                    signInActionMessage = if (pending != null && !busy) signInUnknownMessage(pending.action) else settledMessage) }
            } else {
                signInCapability = null
                val pending = pendingSignIn[slot]
                _uiState.update { it.copy(selectedPersonSignIn = null, signInCapabilityEpoch = null, generatedInviteLink = null,
                    isSignInActionBusy = busy, signInPendingAction = pending?.action?.name,
                    signInActionMessage = if (pending != null && !busy) signInUnknownMessage(pending.action)
                        else settledMessage ?: PeopleDocumentsUiState.SIGN_IN_UNAVAILABLE) }
            }
        }
    }

    /** Open the person's Documents tab without prefetching private documents on unrelated About views. */
    fun openPersonDocuments(presentationId: Long? = _uiState.value.personPresentationId) {
        val scope = personScope ?: return
        val employeeId = _uiState.value.selectedPerson?.id ?: return
        val generation = personGeneration
        if (presentationId != generation) return
        if (!apiClient.isPeopleScopeCurrent(scope)) {
            scrubRetiredPeople()
            _uiState.update { it.copy(isLoading = false, errorMessage = PeopleDocumentsUiState.PEOPLE_SCOPE_RETIRED) }
            return
        }
        if (!detailCurrent(generation, scope, employeeId) ||
            _uiState.value.personDocumentsStatus in setOf(PersonDocumentsStatus.Loading, PersonDocumentsStatus.Ready)) return
        _uiState.update { it.copy(personDocumentsStatus = PersonDocumentsStatus.Loading, personDocuments = emptyList(), personDocumentsLimited = false) }
        viewModelScope.launch {
            if (!detailCurrent(generation, scope, employeeId)) return@launch
            val result = apiClient.fetchDocumentsScoped(scope, employeeId) { detailCurrent(generation, scope, employeeId) }
            if (!detailCurrent(generation, scope, employeeId)) {
                if (personGeneration == generation && !apiClient.isPeopleScopeCurrent(scope)) {
                    scrubRetiredPeople()
                    _uiState.update { it.copy(isLoading = false, errorMessage = PeopleDocumentsUiState.PEOPLE_SCOPE_RETIRED) }
                }
                return@launch
            }
            val docs = (result as? ApiResult.Success)?.data?.let { documentRows(it, employeeId) }
            if (docs == null) {
                _uiState.update { it.copy(personDocuments = emptyList(), personDocumentsStatus = PersonDocumentsStatus.Unavailable, personDocumentsLimited = false) }
            } else {
                _uiState.update { it.copy(personDocuments = docs, personDocumentsStatus = PersonDocumentsStatus.Ready, personDocumentsLimited = docs.size == 100) }
            }
        }
    }

    fun openAddPersonSheet() {
        val scope = directoryScope ?: return
        if (createInFlight || !_uiState.value.canAddPeople || _uiState.value.accessDenied) return
        if (!directoryCurrent(directoryGeneration, scope)) { retireDirectory(directoryGeneration); return }
        val prior = pendingCreates[scope.identity]
        val presentation = AddPresentation(++nextAddPresentationId, directoryGeneration, scope)
        addPresentation = presentation
        _uiState.update {
            it.copy(showAddSheet = true, addPresentationId = presentation.id, addDraft = prior?.draft ?: AddPersonDraft(),
                addSaveUnknown = prior != null, addError = if (prior != null) PeopleDocumentsUiState.PEOPLE_SAVE_UNKNOWN else null)
        }
    }

    fun dismissAddPersonSheet(presentationId: Long? = _uiState.value.addPresentationId) {
        val presentation = addPresentation ?: return
        if (presentation.id != presentationId || _uiState.value.isAddingPerson) return
        clearAddPresentation()
    }

    fun onAddDraftChanged(presentationId: Long? = _uiState.value.addPresentationId, update: (AddPersonDraft) -> AddPersonDraft) {
        val presentation = addPresentation ?: return
        if (presentation.id != presentationId) return
        if (!addCurrent(presentation)) { retireDirectory(presentation.generation); return }
        _uiState.update {
            if (it.isAddingPerson || it.addSaveUnknown) it else it.copy(addDraft = update(it.addDraft), addError = null)
        }
    }

    /** One exact immutable request and idempotency key survive ambiguous create outcomes. */
    fun submitAddPerson(presentationId: Long? = _uiState.value.addPresentationId) {
        val current = _uiState.value
        val presentation = addPresentation ?: return
        if (presentation.id != presentationId) return
        val scope = presentation.scope
        val generation = presentation.generation
        if (createInFlight || current.isAddingPerson || !current.showAddSheet || !current.canAddPeople || current.accessDenied) return
        if (!addCurrent(presentation)) { retireDirectory(generation); return }
        val draft = current.addDraft
        if (draft.fullName.trim().isEmpty()) {
            _uiState.update { it.copy(addError = "Name is required.") }
            return
        }
        val prior = pendingCreates[scope.identity]
        val attempt = prior ?: PendingCreate(
            scope.identity,
            CreatePersonRequest(
                name = draft.fullName.trim(), email = draft.email.trim().ifBlank { null },
                phone = draft.phone.trim().ifBlank { null }, position = draft.jobTitle.trim().ifBlank { null },
                department = draft.department.trim().ifBlank { null }, code = draft.code.trim().ifBlank { null },
            ),
            UUID.randomUUID().toString(), draft,
        )
        pendingCreates[scope.identity] = attempt
        createInFlight = true
        _uiState.update { it.copy(isAddingPerson = true, addError = null) }
        viewModelScope.launch {
            val result = try {
                apiClient.createPersonScoped(scope, attempt.request, attempt.key) { addCurrent(presentation) }
            } finally {
                createInFlight = false
            }
            val confirmed = result is ApiResult.Success &&
                canonicalPeopleUuid(result.data.orgId) == scope.identity.workplaceId &&
                canonicalPeopleUuid(result.data.id) != null
            val unknown = !confirmed && (prior != null || result is ApiResult.Success || ambiguous(result))
            if (confirmed || !unknown) {
                if (pendingCreates[scope.identity] === attempt) pendingCreates.remove(scope.identity)
            }
            if (!addCurrent(presentation)) {
                if (generation == directoryGeneration && !apiClient.isPeopleScopeCurrent(scope)) {
                    retireDirectory(generation)
                    _uiState.update { it.copy(isAddingPerson = false) }
                } else if (addPresentation === presentation) {
                    clearAddPresentation()
                }
                return@launch
            }
            if (confirmed) {
                clearAddPresentation()
                undoController?.show(message = attempt.draft.fullName.trim(), undoClass = UndoClass.IRREVERSIBLE)
                loadPeople()
            } else {
                val message = if (unknown) PeopleDocumentsUiState.PEOPLE_SAVE_UNKNOWN else (result as? ApiResult.Failure)?.message.orEmpty()
                _uiState.update { it.copy(isAddingPerson = false, addSaveUnknown = unknown, addError = message) }
            }
        }
    }

    /** A copy/share event must still belong to the exact selected scope and presentation. */
    fun validatedInviteLink(presentationId: Long?, expectedLink: String,
        capabilityEpoch: Long? = _uiState.value.signInCapabilityEpoch): String? {
        val scope = personScope ?: return null
        val personId = _uiState.value.selectedPerson?.id ?: return null
        if (presentationId != personGeneration || !detailCurrent(personGeneration, scope, personId)) {
            if (!apiClient.isPeopleScopeCurrent(scope)) {
                scrubRetiredPeople()
                _uiState.update { it.copy(isLoading = false, errorMessage = PeopleDocumentsUiState.PEOPLE_SCOPE_RETIRED) }
            }
            return null
        }
        val capability = signInCapability ?: return null
        if (capabilityEpoch != capability.epoch || !signInCapabilityCurrent(capability) || _uiState.value.isSignInActionBusy ||
            capability.status.status != "invited_pending") return null
        return expectedLink.takeIf { it == _uiState.value.generatedInviteLink && isPeopleSecretHttps(it) }
    }

    fun inviteSelectedPerson(presentationId: Long? = _uiState.value.personPresentationId,
        capabilityEpoch: Long? = _uiState.value.signInCapabilityEpoch) =
        performSignInAction(SignInAction.Invite, presentationId, capabilityEpoch)

    fun resetSelectedPersonSignIn(presentationId: Long? = _uiState.value.personPresentationId,
        capabilityEpoch: Long? = _uiState.value.signInCapabilityEpoch) =
        performSignInAction(SignInAction.Reset, presentationId, capabilityEpoch)

    fun removeSelectedPersonAccess(presentationId: Long? = _uiState.value.personPresentationId,
        capabilityEpoch: Long? = _uiState.value.signInCapabilityEpoch) =
        performSignInAction(SignInAction.Remove, presentationId, capabilityEpoch)

    private fun signInUnknownMessage(action: SignInAction) =
        if (action == SignInAction.Invite) PeopleDocumentsUiState.INVITE_UNKNOWN else PeopleDocumentsUiState.SIGN_IN_UNKNOWN

    private fun performSignInAction(action: SignInAction, presentationId: Long?, capabilityEpoch: Long?) {
        val state = _uiState.value
        val personId = state.selectedPerson?.id ?: return
        val scope = personScope ?: return
        val generation = personGeneration
        if (presentationId != generation) return
        if (!apiClient.isPeopleScopeCurrent(scope)) {
            scrubRetiredPeople()
            _uiState.update { it.copy(isLoading = false, errorMessage = PeopleDocumentsUiState.PEOPLE_SCOPE_RETIRED) }
            return
        }
        if (!detailCurrent(generation, scope, personId) || state.isSignInActionBusy) return
        val capability = signInCapability ?: return
        if (capabilityEpoch != capability.epoch || !signInCapabilityCurrent(capability)) return
        val status = capability.status
        if (state.selectedPersonSignIn !== status || canonicalPeopleUuid(status.orgId) != scope.identity.workplaceId ||
            canonicalPeopleUuid(status.employeeId) != canonicalPeopleUuid(personId)) return
        val permitted = when (action) {
            SignInAction.Invite -> status.can.invite
            SignInAction.Reset -> status.can.resetSignIn
            SignInAction.Remove -> status.can.removeAccess
        }
        if (!permitted) return
        val slot = scope.identity to personId
        val prior = pendingSignIn[slot]
        // The website invite bridge has no idempotency key. Unknown means
        // stop, even if a later status read still offers an invite button.
        if (prior != null && (prior.action != action || action == SignInAction.Invite)) {
            _uiState.update { it.copy(signInPendingAction = prior.action.name, signInActionMessage = signInUnknownMessage(prior.action)) }
            return
        }
        if (!signInInFlight.add(slot)) return
        val attempt = prior ?: SignInAttempt(action, if (action == SignInAction.Invite) null else UUID.randomUUID().toString())
        pendingSignIn[slot] = attempt
        _uiState.update { it.copy(isSignInActionBusy = true, generatedInviteLink = null, signInActionMessage = null, signInPendingAction = action.name) }
        viewModelScope.launch {
            // A new read ticket, changed capability, pending operation, or
            // selected presentation all invalidate this exact pre-wire action.
            val guard = {
                signInCapabilityCurrent(capability) && pendingSignIn[slot] === attempt &&
                    slot in signInInFlight && _uiState.value.isSignInActionBusy
            }
            val result: ApiResult<*> = try {
                when (action) {
                    SignInAction.Invite -> apiClient.invitePersonScoped(scope, personId, guard)
                    SignInAction.Reset -> apiClient.resetPersonSignInScoped(scope, personId, requireNotNull(attempt.key), guard)
                    SignInAction.Remove -> apiClient.removePersonAccessScoped(scope, personId, requireNotNull(attempt.key), guard)
                }
            } finally {
                signInInFlight.remove(slot)
            }
            val data = (result as? ApiResult.Success<*>)?.data
            val confirmed = when (action) {
                SignInAction.Invite -> data is PeopleInviteReceipt && canonicalPeopleUuid(data.orgId) == scope.identity.workplaceId && isPeopleSecretHttps(data.link)
                SignInAction.Reset -> data is PeopleResetReceipt && canonicalPeopleUuid(data.orgId) == scope.identity.workplaceId && data.sent
                SignInAction.Remove -> data is PeopleRemoveReceipt && canonicalPeopleUuid(data.orgId) == scope.identity.workplaceId && data.removed
            }
            val unknown = !confirmed && (prior != null || result is ApiResult.Success<*> || ambiguous(result))
            val sameCapability = signInCapabilityCurrent(capability) && pendingSignIn[slot] === attempt
            if (!unknown && !(confirmed && action == SignInAction.Invite) && pendingSignIn[slot] === attempt)
                pendingSignIn.remove(slot)
            if (!sameCapability) {
                if (personGeneration == generation && !apiClient.isPeopleScopeCurrent(scope)) {
                    scrubRetiredPeople()
                    _uiState.update { it.copy(isLoading = false, errorMessage = PeopleDocumentsUiState.PEOPLE_SCOPE_RETIRED) }
                    return@launch
                }
                // Do not publish any old secret/message. If the same identity
                // and record was reopened, a new scoped status read may render.
                if (personScope?.identity == scope.identity && _uiState.value.selectedPerson?.id == personId &&
                    _uiState.value.showDetailDialog) refreshCurrentSignIn(personGeneration)
                return@launch
            }
            val settledMessage = when {
                unknown -> signInUnknownMessage(action)
                confirmed && action == SignInAction.Reset -> PeopleDocumentsUiState.RESET_SENT
                confirmed && action == SignInAction.Remove -> PeopleDocumentsUiState.ACCESS_REMOVED
                confirmed -> null
                else -> (result as? ApiResult.Failure)?.message
            }
            // No intervening unlocked UI state: receipt settlement rotates the
            // capability ticket before starting the required status refresh.
            loadPersonSignInSilently(personId,
                confirmedLink = if (confirmed && data is PeopleInviteReceipt) data.link else null,
                settledMessage = settledMessage,
                confirmedInviteAttempt = attempt.takeIf { confirmed && action == SignInAction.Invite })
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

    /** A callback belongs to the exact visible detail or edit that originally presented it. */
    private fun personCallbackCurrent(presentationId: Long?, editing: Boolean): Boolean {
        val state = _uiState.value
        return presentationId != null && presentationId == personGeneration &&
            state.personPresentationId == presentationId &&
            (if (editing) state.showEditSheet else state.showDetailDialog)
    }

    /** The edit form starts only from the strict, current caller-scoped record. */
    fun openEditSheet(presentationId: Long? = _uiState.value.personPresentationId) {
        val generation = presentationId ?: return
        if (!personCallbackCurrent(generation, editing = false)) return
        val current = _uiState.value
        val scope = personScope ?: return
        val source = editSource ?: return
        val person = current.selectedPerson ?: return
        if (editInFlight || !source.canEdit || source.id != person.id || current.isDetailLoading || current.accessDenied) return
        if (!detailCurrent(generation, scope, person.id)) { retireEdit(generation); return }
        val prior = pendingEdits[scope.identity to source.id]
        retireDownloads()
        invalidateSignInRead()
        _uiState.update {
            it.copy(showDetailDialog = false, showEditSheet = true, selectedPersonSignIn = null,
                generatedInviteLink = null, isSignInActionBusy = false, signInPendingAction = null, signInActionMessage = null,
                personDocuments = emptyList(),
                personDocumentsStatus = PersonDocumentsStatus.NotLoaded, personDocumentsLimited = false,
                saveSuccessMessage = null,
                editError = if (prior != null) PeopleDocumentsUiState.PEOPLE_SAVE_UNKNOWN else null,
                editSaveUnknown = prior != null,
                editDraft = prior?.draft ?: PersonEditDraft(
                    personId = source.id, fullName = source.name, jobTitle = source.title.orEmpty(),
                    department = source.department.orEmpty(), phone = source.phone.orEmpty(), status = source.status,
                ),
            )
        }
    }

    fun dismissEditSheet(presentationId: Long? = _uiState.value.personPresentationId) {
        val generation = presentationId ?: return
        if (!personCallbackCurrent(generation, editing = true) || _uiState.value.isSavingPerson) return
        val scope = personScope ?: return
        val person = _uiState.value.selectedPerson ?: return
        if (!personCurrent(generation, scope, person.id)) { retireEdit(generation); return }
        personGeneration++
        personScope = null
        editSource = null
        _uiState.update { it.copy(showEditSheet = false, selectedPerson = null, personPresentationId = null, editError = null, editSaveUnknown = false) }
    }

    private fun changeEditDraft(presentationId: Long?, change: (PersonEditDraft) -> PersonEditDraft) {
        val generation = presentationId ?: return
        if (!personCallbackCurrent(generation, editing = true)) return
        val scope = personScope ?: return
        val source = editSource ?: return
        if (!personCurrent(generation, scope, source.id)) { retireEdit(generation); return }
        _uiState.update {
            if (it.isSavingPerson || it.editSaveUnknown || it.accessDenied || !source.canEdit ||
                it.editDraft.personId != source.id) it else it.copy(editDraft = change(it.editDraft), editError = null)
        }
    }
    fun onEditFullNameChanged(value: String, presentationId: Long? = _uiState.value.personPresentationId) =
        changeEditDraft(presentationId) { it.copy(fullName = value) }

    fun onEditJobTitleChanged(value: String, presentationId: Long? = _uiState.value.personPresentationId) =
        changeEditDraft(presentationId) { it.copy(jobTitle = value) }

    fun onEditDepartmentChanged(value: String, presentationId: Long? = _uiState.value.personPresentationId) =
        changeEditDraft(presentationId) { it.copy(department = value) }

    fun onEditPhoneChanged(value: String, presentationId: Long? = _uiState.value.personPresentationId) =
        changeEditDraft(presentationId) { it.copy(phone = value) }

    private fun retireEdit(generation: Long) {
        if (personGeneration != generation) return
        if (directoryScope?.let { !apiClient.isPeopleScopeCurrent(it) } == true ||
            personScope?.let { !apiClient.isPeopleScopeCurrent(it) } == true) {
            scrubRetiredPeople()
            _uiState.update { it.copy(isLoading = false, errorMessage = PeopleDocumentsUiState.PEOPLE_SCOPE_RETIRED) }
            return
        }
        retireDownloads()
        invalidateSignInRead()
        personGeneration++
        personScope = null
        editSource = null
        _uiState.update { it.copy(isSavingPerson = false, isDetailLoading = false, showDetailDialog = false, showEditSheet = false, selectedPerson = null,
            personPresentationId = null, personDocuments = emptyList(), personDocumentsStatus = PersonDocumentsStatus.NotLoaded,
            selectedPersonSignIn = null, generatedInviteLink = null, saveSuccessMessage = null, editDraft = PersonEditDraft(), editSaveUnknown = false, errorMessage = PeopleDocumentsUiState.PEOPLE_SCOPE_RETIRED) }
    }

    private fun publishVerifiedPerson(source: PersonEditSource, saved: Boolean) {
        editSource = source
        _uiState.update { state ->
            state.copy(
                isSavingPerson = false, showEditSheet = false, editSaveUnknown = false,
                selectedPerson = source.toDetail(),
                people = state.people.map { item -> if (item.id != source.id) item else item.copy(
                    fullName = source.name, jobTitle = source.title, department = source.department, status = source.status,
                ) },
                editError = null, saveSuccessMessage = source.name.takeIf { saved },
            )
        }
        if (saved) undoController?.show(message = source.name, undoClass = UndoClass.IRREVERSIBLE)
    }

    /**
     * Merge only changed visible values onto a fresh strict read. Preserve the
     * current hidden manager/dates and abort any conflicting visible change.
     * There is no server row-version/CAS guarantee; this is a preflight + postflight.
     */
    fun savePersonEdits(presentationId: Long? = _uiState.value.personPresentationId) {
        val generation = presentationId ?: return
        if (!personCallbackCurrent(generation, editing = true)) return
        val current = _uiState.value
        val scope = personScope ?: return
        val baseline = editSource ?: return
        val draft = current.editDraft
        if (editInFlight || current.isSavingPerson || !current.showEditSheet || current.accessDenied ||
            baseline.id != draft.personId || !baseline.canEdit) return
        if (!personCurrent(generation, scope, baseline.id)) { retireEdit(generation); return }
        if (draft.fullName.isBlank()) {
            _uiState.update { it.copy(editError = "Name is required.") }
            return
        }
        val prior = pendingEdits[scope.identity to baseline.id]
        editInFlight = true
        _uiState.update { it.copy(isSavingPerson = true, editError = null) }
        viewModelScope.launch {
            try {
                val result = apiClient.fetchPersonEditSource(scope, baseline.id) { personCurrent(generation, scope, baseline.id) }
                if (!personCurrent(generation, scope, baseline.id)) {
                    retireEdit(generation)
                    return@launch
                }
                val fresh = (result as? ApiResult.Success)?.data
                if (fresh == null || !fresh.validFor(baseline.id, baseline.personId) || !fresh.canEdit) {
                    _uiState.update { it.copy(isSavingPerson = false, editError = PeopleDocumentsUiState.PEOPLE_BAD_DETAIL) }
                    return@launch
                }
                val intent = prior?.intent ?: PersonEditIntent(baseline.visible(),
                    PersonVisibleFields(draft.fullName, draft.jobTitle, draft.department, draft.phone).normalized())
                val payload = intent.merge(fresh)
                if (payload == null) {
                    _uiState.update { it.copy(isSavingPerson = false, editError = PeopleDocumentsUiState.PEOPLE_EDIT_CONFLICT) }
                    return@launch
                }
                if (payload.isEmpty()) {
                    // The desired values are observed; do not claim an unreceived mutation receipt.
                    pendingEdits.remove(scope.identity to baseline.id)
                    publishVerifiedPerson(fresh, false)
                    return@launch
                }
                if (prior != null && (prior.payload != payload || prior.expectedPersonId != fresh.personId)) {
                    _uiState.update { it.copy(isSavingPerson = false, editSaveUnknown = true,
                        editError = PeopleDocumentsUiState.PEOPLE_EDIT_CONFLICT) }
                    return@launch
                }
                val attempt = prior ?: PendingEdit(scope.identity, baseline.id, baseline.personId, payload, intent, UUID.randomUUID().toString(), draft).also {
                    pendingEdits[scope.identity to baseline.id] = it
                }
                val writeResult = apiClient.editPersonScoped(scope, attempt.personId, attempt.payload, attempt.key) { personCurrent(generation, scope, attempt.personId) }
                val confirmed = writeResult is ApiResult.Success && writeResult.data.updated &&
                    canonicalPeopleUuid(writeResult.data.orgId) == scope.identity.workplaceId
                val unknown = !confirmed && (prior != null || writeResult is ApiResult.Success || ambiguous(writeResult))
                if (confirmed || !unknown) {
                    if (pendingEdits[scope.identity to attempt.personId] === attempt) pendingEdits.remove(scope.identity to attempt.personId)
                }
                if (!personCurrent(generation, scope, attempt.personId)) {
                    retireEdit(generation)
                    return@launch
                }
                if (!confirmed) {
                    if (writeResult is ApiResult.Failure && writeResult.statusCode == 403) {
                        _uiState.update { it.copy(isSavingPerson = false, showEditSheet = false, selectedPerson = null,
                            canAddPeople = false, canInvitePeople = false, accessDenied = true, showRequestAccessDialog = true) }
                    } else {
                        _uiState.update { it.copy(isSavingPerson = false, editSaveUnknown = unknown,
                            editError = if (unknown) PeopleDocumentsUiState.PEOPLE_SAVE_UNKNOWN else (writeResult as? ApiResult.Failure)?.message.orEmpty()) }
                    }
                    return@launch
                }
                val refreshed = apiClient.fetchPersonEditSource(scope, attempt.personId) { personCurrent(generation, scope, attempt.personId) }
                if (!personCurrent(generation, scope, attempt.personId)) {
                    retireEdit(generation)
                    return@launch
                }
                val updated = (refreshed as? ApiResult.Success)?.data
                if (updated == null || !updated.validFor(attempt.personId, attempt.expectedPersonId) || !attempt.intent.isConfirmedBy(updated)) {
                    _uiState.update { it.copy(isSavingPerson = false, showEditSheet = false, selectedPerson = null,
                        editSaveUnknown = false, errorMessage = PeopleDocumentsUiState.EDIT_RELOAD_REQUIRED) }
                    return@launch
                }
                publishVerifiedPerson(updated, true)
            } finally {
                editInFlight = false
            }
        }
    }

    /** Load the latest server-authorized documents; the server has a fixed 100-row limit and no pagination. */
    fun loadDocuments() {
        if (_uiState.value.activeTab != PeopleDocumentsTab.Documents) return
        if (documentsScope?.let { !apiClient.isPeopleScopeCurrent(it) } == true) scrubRetiredPeople()
        retireDownloads()
        var generation = ++documentsGeneration
        documentsScope = null
        _uiState.update { it.copy(isLoading = true, documents = emptyList(), documentsPresentationId = null,
            documentsLimited = false, canUploadDocuments = false, errorMessage = null, downloadError = null) }
        viewModelScope.launch {
            val scope = (apiClient.verifyPeopleScope(
                presentationCurrent = {
                    documentsGeneration == generation && _uiState.value.activeTab == PeopleDocumentsTab.Documents
                },
                allowTokenRefresh = true,
            ) as? ApiResult.Success)?.data
            if (documentsGeneration != generation || _uiState.value.activeTab != PeopleDocumentsTab.Documents) return@launch
            if (scope == null) {
                scrubRetiredPeople()
                _uiState.update { it.copy(isLoading = false, errorMessage = PeopleDocumentsUiState.PEOPLE_SCOPE_RETIRED) }
                return@launch
            }
            keepOnlyIdentity(scope.identity)
            if (directoryIdentity != null && directoryIdentity != scope.identity) {
                // Scrub other old-scope views before loading any new records.
                scrubRetiredPeople()
                generation = documentsGeneration
                _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            }
            directoryIdentity = scope.identity
            val result = apiClient.fetchDocumentsScoped(scope, null) { globalDocumentsCurrent(generation, scope) }
            if (!globalDocumentsCurrent(generation, scope)) {
                if (generation == documentsGeneration && !apiClient.isPeopleScopeCurrent(scope)) {
                    scrubRetiredPeople()
                    _uiState.update { it.copy(isLoading = false, errorMessage = PeopleDocumentsUiState.PEOPLE_SCOPE_RETIRED) }
                }
                return@launch
            }
            val docs = (result as? ApiResult.Success)?.data?.let { documentRows(it, null) }
            if (docs != null) {
                documentsScope = scope
                _uiState.update { it.copy(isLoading = false, documents = docs, documentsPresentationId = generation,
                    documentsLimited = docs.size == 100, accessDenied = false, errorMessage = null) }
            } else if (result is ApiResult.Failure && result.statusCode == 403) {
                _uiState.update { it.copy(isLoading = false, accessDenied = true, showRequestAccessDialog = true) }
            } else {
                _uiState.update { it.copy(isLoading = false, errorMessage = PeopleDocumentsUiState.PEOPLE_BAD_DETAIL) }
            }
        }
    }

    private fun downloadCurrent(context: DownloadContext): Boolean {
        if (downloadGeneration != context.generation || !apiClient.isPeopleScopeCurrent(context.scope)) return false
        val state = _uiState.value
        val employeeId = context.personId
        return if (employeeId != null) {
            detailCurrent(context.sourcePresentation, context.scope, employeeId) &&
                state.personDocumentsStatus == PersonDocumentsStatus.Ready &&
                state.personDocuments.any { it.id == context.documentId && documentBelongsToEmployee(it, employeeId) }
        } else {
            globalDocumentsCurrent(context.sourcePresentation, context.scope) &&
                documentsScope === context.scope && state.documentsPresentationId == context.sourcePresentation &&
                state.documents.any { it.id == context.documentId }
        }
    }

    /** Only a document in the exact currently presented scoped list can open. */
    fun requestDocumentDownload(
        documentId: String,
        personPresentationId: Long? = _uiState.value.personPresentationId,
        documentsPresentationId: Long? = _uiState.value.documentsPresentationId,
    ) {
        val state = _uiState.value
        if (state.isDownloadingDocumentId != null || canonicalPeopleUuid(documentId) == null) return
        val generation = downloadGeneration + 1
        val context = if (personPresentationId != null) {
            val scope = personScope ?: return
            val personId = state.selectedPerson?.id ?: return
            if (!detailCurrent(personPresentationId, scope, personId) || state.personDocumentsStatus != PersonDocumentsStatus.Ready ||
                state.personDocuments.none { it.id == documentId && documentBelongsToEmployee(it, personId) }) return
            DownloadContext(scope, personPresentationId, personId, documentId, generation)
        } else {
            val scope = documentsScope ?: return
            val presentation = documentsPresentationId ?: return
            if (!globalDocumentsCurrent(presentation, scope) || state.documentsPresentationId != presentation ||
                state.documents.none { it.id == documentId }) return
            DownloadContext(scope, presentation, null, documentId, generation)
        }
        downloadGeneration = generation
        pendingDownload = null
        _uiState.update { it.copy(isDownloadingDocumentId = documentId, downloadError = null, pendingDownloadUrl = null) }
        viewModelScope.launch {
            val startedAtNanos = System.nanoTime()
            val result = apiClient.fetchDocumentDownloadScoped(context.scope, documentId) { downloadCurrent(context) }
            if (!downloadCurrent(context)) {
                if (downloadGeneration == generation) {
                    if (!apiClient.isPeopleScopeCurrent(context.scope)) {
                        scrubRetiredPeople()
                        _uiState.update { it.copy(isLoading = false, errorMessage = PeopleDocumentsUiState.PEOPLE_SCOPE_RETIRED) }
                    } else retireDownloads()
                }
                return@launch
            }
            val data = (result as? ApiResult.Success)?.data
            if (data != null && isPeopleSecretHttps(data.signedUrl) && data.filename.isNotBlank() && data.expiresInSeconds > 0) {
                pendingDownload = PendingDownload(context, data.signedUrl, startedAtNanos, data.expiresInSeconds)
                _uiState.update { it.copy(isDownloadingDocumentId = null, pendingDownloadUrl = data.signedUrl, downloadError = null) }
            } else {
                val error = if (result is ApiResult.Failure && result.statusCode == 404)
                    PeopleDocumentsUiState.DOWNLOAD_NOT_AVAILABLE else PeopleDocumentsUiState.DOWNLOAD_INVALID_URL
                _uiState.update { it.copy(isDownloadingDocumentId = null, pendingDownloadUrl = null, downloadError = error) }
            }
        }
    }

    /** Verify again directly before the UI opens the sensitive signed URL. */
    fun takePendingDownloadUrl(expectedUrl: String): String? {
        val pending = pendingDownload ?: return null
        if (pending.url != expectedUrl) return null
        val ageSeconds = (System.nanoTime() - pending.receivedAtNanos).coerceAtLeast(0L) / 1_000_000_000L
        val allowed = downloadCurrent(pending.context) && ageSeconds < pending.expiresInSeconds
        consumePendingDownloadUrl()
        if (!allowed && !apiClient.isPeopleScopeCurrent(pending.context.scope)) {
            scrubRetiredPeople()
            _uiState.update { it.copy(isLoading = false, errorMessage = PeopleDocumentsUiState.PEOPLE_SCOPE_RETIRED) }
        }
        return pending.url.takeIf { allowed }
    }

    fun consumePendingDownloadUrl() {
        pendingDownload = null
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
