package space.thefive.hr.feature.hiring

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import space.thefive.hr.core.network.ApiResult
import space.thefive.hr.core.network.ApiV1Client
import space.thefive.hr.core.network.ArchiveCandidateRequest
import space.thefive.hr.core.network.CreateAccessRequestBody
import space.thefive.hr.core.network.CreateHiringCandidateRequest
import space.thefive.hr.core.network.HiringCandidateItem
import space.thefive.hr.core.network.HiringCandidateNoteItem
import space.thefive.hr.core.network.HiringInterviewItem
import space.thefive.hr.core.network.HiringLinkItem
import space.thefive.hr.core.network.HiringRoleItem
import space.thefive.hr.core.network.HiringStageItem
import space.thefive.hr.core.network.MoveCandidateStageRequest
import space.thefive.hr.core.network.SignedUploadClient
import space.thefive.hr.core.network.isSafeHiringLinkUrl
import space.thefive.hr.core.ui.UndoClass
import space.thefive.hr.core.ui.UndoController
import java.util.UUID

/**
 * Sections within Slice 9 Hiring screen.
 */
enum class HiringSectionTab {
    Pipeline,
    Roles,
    Interviews,
    Links,
    Archive,
}

/**
 * Immutable UI state for Slice 9 Hiring.
 */
data class HiringUiState(
    val isLoading: Boolean = true,
    val isBusy: Boolean = false,
    val activeTab: HiringSectionTab = HiringSectionTab.Pipeline,
    val searchQuery: String = "",
    val selectedStageKey: String? = null,
    val stages: List<HiringStageItem> = emptyList(),
    val candidates: List<HiringCandidateItem> = emptyList(),
    val archivedCandidates: List<HiringCandidateItem> = emptyList(),
    val roles: List<HiringRoleItem> = emptyList(),
    val interviews: List<HiringInterviewItem> = emptyList(),
    val links: List<HiringLinkItem> = emptyList(),
    val selectedCandidate: HiringCandidateItem? = null,
    val showMoveStageSheet: Boolean = false,
    val moveNote: String = "",
    val pendingArchiveCandidate: HiringCandidateItem? = null,
    val archiveReason: String = "",
    val errorMessage: String? = null,
    val actionErrorMessage: String? = null,
    val isDenied: Boolean = false,
    val showRequestAccessDialog: Boolean = false,
    val grantorCount: Int = 0,
    val accessRequestPending: Boolean = false,
    val isSubmittingAccessRequest: Boolean = false,
    val isTabLoading: Boolean = false,
    val rolesLoaded: Boolean = false,
    val interviewsLoaded: Boolean = false,
    val linksLoaded: Boolean = false,
    val archiveLoaded: Boolean = false,
    // Wave 3A: Add Candidate, Candidate Notes, CV open, Offer status
    val showAddCandidateDialog: Boolean = false,
    val isCreatingCandidate: Boolean = false,
    val addCandidateError: String? = null,
    val candidateNotes: List<HiringCandidateNoteItem> = emptyList(),
    val offerStatusText: String? = null,
    val isSavingNote: Boolean = false,
    val isOpeningCv: Boolean = false,
    val pendingCvUrl: String? = null,
    // Share CV (`ACTION_SEND`) preserved attachment & fail-closed canonical upload state
    val pendingSharedCv: SharedCvAttachment? = null,
    val isUploadingCv: Boolean = false,
    val isCheckingCvRights: Boolean = false,
    val selectedCandidateCanUploadCv: Boolean = false,
    val selectedCandidateCvRightsChecked: Boolean = false,
) {
    /** True only after server permission (`GET /v1/hiring/candidates/{id}/cv`) explicitly confirms `canUpload == true`. */
    val canAttachSharedCvNow: Boolean
        get() = pendingSharedCv != null &&
            selectedCandidateCvRightsChecked &&
            selectedCandidateCanUploadCv &&
            !isCheckingCvRights &&
            !isUploadingCv &&
            !isBusy
    val filteredCandidates: List<HiringCandidateItem>
        get() {
            val needle = searchQuery.trim()
            return candidates.filter { candidate ->
                !candidate.archived &&
                    (selectedStageKey == null || candidate.stageKey == selectedStageKey) &&
                    matchesSearch(candidate, needle)
            }
        }

    val filteredArchivedCandidates: List<HiringCandidateItem>
        get() {
            val needle = searchQuery.trim()
            return archivedCandidates.filter { candidate ->
                matchesSearch(candidate, needle)
            }
        }

    fun availableMoveTargets(candidate: HiringCandidateItem): List<HiringStageItem> {
        if (candidate.inPool) return emptyList()
        return stages.filter { it.key != candidate.stageKey }
    }

    private fun matchesSearch(candidate: HiringCandidateItem, needle: String): Boolean {
        if (needle.isEmpty()) return true
        return listOfNotNull(
            candidate.name,
            candidate.headline,
            candidate.roleTitle,
            candidate.source,
        ).any { it.contains(needle, ignoreCase = true) }
    }

    companion object {
        const val ERROR_CONFLICT = "hir_error_conflict"
        const val ERROR_NETWORK = "hir_error_network"
        const val ERROR_GENERIC = "hir_error_generic"
        const val ERROR_CANNOT_MOVE_POOL = "hir_error_cannot_move_pool"
        const val ACTION_SAVED_MARKER = "hir_action_saved"
        const val MAX_NOTE_LENGTH = 300
    }
}

/**
 * State holder for Slice 9 Hiring:
 * loads the hiring pipeline board, filters by stage & search query, lazily loads Roles / Interviews /
 * Links / Archive tabs, executes stage moves and archive/restore with `expectedVersion`,
 * `Idempotency-Key`, `UndoClass.SERVER_COMPENSATING`, `409` conflict refresh, and `403` Request Access.
 */
class HiringViewModel(
    private val apiClient: ApiV1Client,
    private val undoController: UndoController? = null,
    private val signedUploadClient: SignedUploadClient? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow(HiringUiState())
    val uiState: StateFlow<HiringUiState> = _uiState.asStateFlow()

    fun loadBoard() {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    errorMessage = null,
                    actionErrorMessage = null,
                    isDenied = false,
                )
            }
            when (val result = apiClient.fetchHiringBoard(includeArchived = false)) {
                is ApiResult.Success -> {
                    val data = result.data
                    _uiState.update { state ->
                        val activeCandidates = data.candidates.filter { !it.archived }
                        val preservedStageKey = state.selectedStageKey?.takeIf { key ->
                            data.stages.any { it.key == key }
                        }
                        state.copy(
                            isLoading = false,
                            stages = data.stages,
                            candidates = activeCandidates,
                            selectedStageKey = preservedStageKey,
                            grantorCount = data.grantorCount ?: state.grantorCount,
                            isDenied = false,
                            errorMessage = null,
                        )
                    }
                }
                is ApiResult.Failure -> handleLoadFailure(result, isPrimaryBoard = true)
                is ApiResult.NetworkError -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = HiringUiState.ERROR_NETWORK,
                        )
                    }
                }
            }
        }
    }

    fun selectTab(tab: HiringSectionTab) {
        val current = _uiState.value
        _uiState.update {
            it.copy(
                activeTab = tab,
                actionErrorMessage = null,
                errorMessage = if (tab != current.activeTab) null else it.errorMessage,
            )
        }
        when (tab) {
            HiringSectionTab.Pipeline -> {
                if (!current.isLoading && current.stages.isEmpty() && current.candidates.isEmpty() && !current.isDenied) {
                    loadBoard()
                }
            }
            HiringSectionTab.Roles -> {
                if (!current.rolesLoaded) loadRoles()
            }
            HiringSectionTab.Interviews -> {
                if (!current.interviewsLoaded) loadInterviews()
            }
            HiringSectionTab.Links -> {
                if (!current.linksLoaded) loadLinks()
            }
            HiringSectionTab.Archive -> {
                if (!current.archiveLoaded) loadArchive()
            }
        }
    }

    fun retryCurrentTab() {
        val current = _uiState.value
        if (current.isDenied) {
            loadBoard()
            return
        }
        when (current.activeTab) {
            HiringSectionTab.Pipeline -> loadBoard()
            HiringSectionTab.Roles -> loadRoles()
            HiringSectionTab.Interviews -> loadInterviews()
            HiringSectionTab.Links -> loadLinks()
            HiringSectionTab.Archive -> loadArchive()
        }
    }

    fun onSearchQueryChanged(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun selectStage(stageKey: String?) {
        _uiState.update { it.copy(selectedStageKey = stageKey) }
    }

    fun openCandidateDetail(candidate: HiringCandidateItem) {
        val hasSharedCv = _uiState.value.pendingSharedCv != null
        _uiState.update {
            it.copy(
                selectedCandidate = candidate,
                showMoveStageSheet = false,
                moveNote = "",
                actionErrorMessage = null,
                isCheckingCvRights = hasSharedCv,
                selectedCandidateCanUploadCv = false,
                selectedCandidateCvRightsChecked = false,
            )
        }
        if (hasSharedCv) {
            loadCandidateCvRightsSilently(candidate.id)
        }
        if (candidate.applicationId.isNullOrBlank()) {
            hydrateCandidateDetailSilently(candidate.id)
        }
    }

    private fun hydrateCandidateDetailSilently(candidateId: String) {
        viewModelScope.launch {
            when (val res = apiClient.fetchHiringCandidateDetail(candidateId)) {
                is ApiResult.Success -> {
                    val activeApp = res.data.applications.firstOrNull { it.archivedAt.isNullOrBlank() }
                        ?: res.data.applications.firstOrNull()
                        ?: return@launch
                    _uiState.update { state ->
                        val stageLabel = state.stages.firstOrNull { it.key == activeApp.stageKey }?.label
                            ?: activeApp.stageKey
                        fun enrich(item: HiringCandidateItem): HiringCandidateItem =
                            if (item.id == candidateId) {
                                item.copy(
                                    applicationId = activeApp.id.takeIf { it.isNotBlank() } ?: item.applicationId,
                                    roleId = activeApp.roleId.takeIf { it.isNotBlank() } ?: item.roleId,
                                    stageKey = activeApp.stageKey.takeIf { it.isNotBlank() } ?: item.stageKey,
                                    stageLabel = stageLabel.ifBlank { item.stageLabel },
                                    matchScore = activeApp.matchScore?.toInt() ?: item.matchScore,
                                )
                            } else {
                                item
                            }
                        state.copy(
                            candidates = state.candidates.map(::enrich),
                            selectedCandidate = state.selectedCandidate?.let(::enrich),
                        )
                    }
                }
                else -> Unit
            }
        }
    }

    private fun loadCandidateCvRightsSilently(candidateId: String) {
        viewModelScope.launch {
            when (val res = apiClient.fetchCandidateCvRights(candidateId)) {
                is ApiResult.Success -> {
                    _uiState.update { state ->
                        if (state.selectedCandidate?.id == candidateId) {
                            state.copy(
                                isCheckingCvRights = false,
                                selectedCandidateCanUploadCv = res.data.canUpload,
                                selectedCandidateCvRightsChecked = true,
                            )
                        } else {
                            state
                        }
                    }
                }
                is ApiResult.Failure -> {
                    // Fail closed: never allow CV upload unless server explicitly confirms `canUpload == true`.
                    _uiState.update { state ->
                        if (state.selectedCandidate?.id == candidateId) {
                            state.copy(
                                isCheckingCvRights = false,
                                selectedCandidateCanUploadCv = false,
                                selectedCandidateCvRightsChecked = res.statusCode == HTTP_FORBIDDEN,
                            )
                        } else {
                            state
                        }
                    }
                }
                is ApiResult.NetworkError -> {
                    // Fail closed on network failure until permission is confirmed.
                    _uiState.update { state ->
                        if (state.selectedCandidate?.id == candidateId) {
                            state.copy(
                                isCheckingCvRights = false,
                                selectedCandidateCanUploadCv = false,
                                selectedCandidateCvRightsChecked = false,
                            )
                        } else {
                            state
                        }
                    }
                }
            }
        }
    }

    /** Preserves an incoming shared PDF/DOCX CV URI until attached to a candidate or dismissed. */
    fun setPendingSharedCv(attachment: SharedCvAttachment) {
        val selected = _uiState.value.selectedCandidate
        _uiState.update {
            it.copy(
                pendingSharedCv = attachment,
                actionErrorMessage = null,
                isCheckingCvRights = selected != null,
                selectedCandidateCanUploadCv = false,
                selectedCandidateCvRightsChecked = false,
            )
        }
        if (selected != null) {
            loadCandidateCvRightsSilently(selected.id)
        }
    }

    /** Clears the preserved shared CV attachment when the user explicitly dismisses it. */
    fun dismissPendingSharedCv() {
        _uiState.update {
            it.copy(
                pendingSharedCv = null,
                isUploadingCv = false,
                isCheckingCvRights = false,
                selectedCandidateCanUploadCv = false,
                selectedCandidateCvRightsChecked = false,
                actionErrorMessage = null,
            )
        }
    }

    /**
     * Attaches the preserved shared CV URI to the currently selected candidate via the real
     * deployed canonical 3-step pipeline:
     * 1. Require confirmed server upload permission (`selectedCandidateCvRightsChecked && selectedCandidateCanUploadCv`).
     * 2. Read bounded file bytes from the preserved URI (never fakes bytes).
     * 3. `POST /v1/uploads/sign` (`purpose = "candidate_cv"`, `candidateId`) + HTTPS `PUT` bytes.
     * 4. `POST /v1/hiring/candidates/{id}/cv` (`{ storagePath }`).
     * Preserves `pendingSharedCv` and surfaces truthful error on any failure.
     */
    fun attachPendingCvToSelectedCandidate(
        readBytes: suspend (String) -> Result<ByteArray>,
        attachedMessage: String = "CV attached",
        idempotencyKey: String = UUID.randomUUID().toString(),
    ) {
        val current = _uiState.value
        val candidate = current.selectedCandidate ?: return
        val attachment = current.pendingSharedCv ?: return
        if (current.isUploadingCv || current.isCheckingCvRights) return

        if (!current.selectedCandidateCvRightsChecked || !current.selectedCandidateCanUploadCv) {
            _uiState.update {
                it.copy(
                    actionErrorMessage = if (current.selectedCandidateCvRightsChecked) {
                        "You do not have permission to upload a CV for this candidate."
                    } else {
                        "CV upload permission could not be confirmed."
                    },
                )
            }
            return
        }

        val uploader = signedUploadClient
        if (uploader == null) {
            _uiState.update {
                it.copy(actionErrorMessage = "CV upload service is not available.")
            }
            return
        }

        if (!SharedCvAttachmentResolver.isSupportedCvMime(attachment.mimeType)) {
            _uiState.update {
                it.copy(actionErrorMessage = "Upload a PDF or DOCX CV file.")
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isUploadingCv = true, actionErrorMessage = null) }

            val bytesResult = readBytes(attachment.uriString)
            val bytes = bytesResult.getOrElse { err ->
                _uiState.update {
                    it.copy(
                        isUploadingCv = false,
                        actionErrorMessage = err.message ?: "The shared CV file could not be read.",
                    )
                }
                return@launch
            }

            if (bytes.isEmpty() || bytes.size > SharedCvAttachmentResolver.MAX_CV_BYTES) {
                _uiState.update {
                    it.copy(
                        isUploadingCv = false,
                        actionErrorMessage = "CV file must be non-empty and under 10 MB.",
                    )
                }
                return@launch
            }

            val uploadRes = uploader.upload(
                purpose = "candidate_cv",
                fileName = attachment.fileName,
                contentType = attachment.mimeType,
                bytes = bytes,
                idempotencyKey = idempotencyKey,
                candidateId = candidate.id,
            )
            val completed = when (uploadRes) {
                is ApiResult.Success -> uploadRes.data
                is ApiResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isUploadingCv = false,
                            actionErrorMessage = uploadRes.message,
                        )
                    }
                    return@launch
                }
                is ApiResult.NetworkError -> {
                    _uiState.update {
                        it.copy(
                            isUploadingCv = false,
                            actionErrorMessage = uploadRes.message,
                        )
                    }
                    return@launch
                }
            }

            when (
                val attachRes = apiClient.attachCandidateCv(
                    candidateId = candidate.id,
                    storagePath = completed.storagePath,
                    idempotencyKey = UUID.randomUUID().toString(),
                )
            ) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isUploadingCv = false,
                            pendingSharedCv = null,
                            actionErrorMessage = null,
                        )
                    }
                    undoController?.show(
                        message = attachedMessage,
                        undoClass = UndoClass.IRREVERSIBLE,
                    )
                }
                is ApiResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isUploadingCv = false,
                            actionErrorMessage = attachRes.message,
                        )
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update {
                        it.copy(
                            isUploadingCv = false,
                            actionErrorMessage = attachRes.message,
                        )
                    }
                }
            }
        }
    }

    fun dismissCandidateDetail() {
        _uiState.update {
            it.copy(
                selectedCandidate = null,
                showMoveStageSheet = false,
                moveNote = "",
                actionErrorMessage = null,
            )
        }
    }

    fun openMoveStageSheet() {
        val candidate = _uiState.value.selectedCandidate ?: return
        if (candidate.inPool) {
            _uiState.update { it.copy(actionErrorMessage = HiringUiState.ERROR_CANNOT_MOVE_POOL) }
            return
        }
        _uiState.update {
            it.copy(
                showMoveStageSheet = true,
                moveNote = "",
                actionErrorMessage = null,
            )
        }
    }

    fun dismissMoveStageSheet() {
        _uiState.update {
            it.copy(
                showMoveStageSheet = false,
                moveNote = "",
                actionErrorMessage = null,
            )
        }
    }

    fun onMoveNoteChanged(note: String) {
        _uiState.update {
            it.copy(moveNote = note.take(HiringUiState.MAX_NOTE_LENGTH))
        }
    }

    /**
     * Moves a candidate's application to [targetStageKey] with `expectedVersion` and `Idempotency-Key`.
     * Refuses pool-only candidates (no `applicationId`). Fires `UndoClass.SERVER_COMPENSATING` on success
     * and refreshes the board on `409 Conflict`.
     */
    fun moveCandidateToStage(
        candidate: HiringCandidateItem,
        targetStageKey: String,
        savedMessage: String = "",
        idempotencyKey: String = UUID.randomUUID().toString(),
    ) {
        val current = _uiState.value
        if (current.isBusy) return
        if (candidate.inPool) {
            _uiState.update { it.copy(actionErrorMessage = HiringUiState.ERROR_CANNOT_MOVE_POOL) }
            return
        }
        val applicationId = candidate.applicationId?.takeIf { it.isNotBlank() } ?: return
        if (targetStageKey.isBlank() || targetStageKey == candidate.stageKey) return

        val previousStageKey = candidate.stageKey
        val previousStageLabel = candidate.stageLabel
        val note = current.moveNote.trim().takeIf { it.isNotEmpty() }

        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, actionErrorMessage = null, errorMessage = null) }
            val result = apiClient.moveHiringCandidateStage(
                applicationId = applicationId,
                request = MoveCandidateStageRequest(
                    stageKey = targetStageKey,
                    expectedVersion = candidate.applicationVersion,
                    note = note,
                ),
                idempotencyKey = idempotencyKey,
                candidateId = candidate.id,
            )
            when (result) {
                is ApiResult.Success -> {
                    val resolvedStageKey = result.data.stageKey?.takeIf { it.isNotBlank() } ?: targetStageKey
                    val resolvedStageLabel = _uiState.value.stages
                        .firstOrNull { it.key == resolvedStageKey }
                        ?.label
                        ?: resolvedStageKey
                    val updatedVersion = result.data.applicationVersion ?: candidate.applicationVersion
                    val updatedCandidate = candidate.copy(
                        stageKey = resolvedStageKey,
                        stageLabel = resolvedStageLabel,
                        daysInStage = 0,
                        applicationVersion = updatedVersion,
                    )
                    _uiState.update { state ->
                        state.copy(
                            isBusy = false,
                            candidates = state.candidates.map { item ->
                                if (item.id == candidate.id) updatedCandidate else item
                            },
                            selectedCandidate = if (state.selectedCandidate?.id == candidate.id) {
                                updatedCandidate
                            } else {
                                state.selectedCandidate
                            },
                            showMoveStageSheet = false,
                            moveNote = "",
                            actionErrorMessage = null,
                        )
                    }
                    undoController?.show(
                        message = savedMessage.ifBlank { HiringUiState.ACTION_SAVED_MARKER },
                        undoClass = UndoClass.SERVER_COMPENSATING,
                        onUndo = {
                            if (!previousStageKey.isNullOrBlank()) {
                                undoMoveCandidateStage(
                                    candidateId = candidate.id,
                                    applicationId = applicationId,
                                    previousStageKey = previousStageKey,
                                    previousStageLabel = previousStageLabel,
                                    expectedVersion = updatedVersion,
                                )
                            }
                        },
                    )
                }
                is ApiResult.Failure -> {
                    when (result.statusCode) {
                        HTTP_CONFLICT -> handleConflictRefresh()
                        HTTP_FORBIDDEN -> handleForbiddenMutation()
                        else -> _uiState.update {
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
                            actionErrorMessage = HiringUiState.ERROR_NETWORK,
                        )
                    }
                }
            }
        }
    }

    fun requestArchiveCandidate(candidate: HiringCandidateItem) {
        if (_uiState.value.isBusy) return
        if (candidate.inPool) {
            _uiState.update { it.copy(actionErrorMessage = HiringUiState.ERROR_CANNOT_MOVE_POOL) }
            return
        }
        _uiState.update {
            it.copy(
                pendingArchiveCandidate = candidate,
                archiveReason = "",
                actionErrorMessage = null,
            )
        }
    }

    fun dismissArchiveCandidate() {
        _uiState.update {
            it.copy(
                pendingArchiveCandidate = null,
                archiveReason = "",
                actionErrorMessage = null,
            )
        }
    }

    fun onArchiveReasonChanged(reason: String) {
        _uiState.update {
            it.copy(archiveReason = reason.take(HiringUiState.MAX_NOTE_LENGTH))
        }
    }

    /**
     * Archives the [HiringUiState.pendingArchiveCandidate] after explicit confirmation.
     * Moves the candidate out of active list, refreshes archive, and fires `UndoClass.SERVER_COMPENSATING`
     * whose `onUndo` calls `restoreHiringCandidate`.
     */
    fun confirmArchiveCandidate(
        savedMessage: String = "",
        idempotencyKey: String = UUID.randomUUID().toString(),
    ) {
        val current = _uiState.value
        if (current.isBusy) return
        val candidate = current.pendingArchiveCandidate ?: return
        val applicationId = candidate.applicationId?.takeIf { it.isNotBlank() }
        if (applicationId == null) {
            _uiState.update {
                it.copy(
                    pendingArchiveCandidate = null,
                    actionErrorMessage = HiringUiState.ERROR_CANNOT_MOVE_POOL,
                )
            }
            return
        }
        val reason = current.archiveReason.trim().takeIf { it.isNotEmpty() }

        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, actionErrorMessage = null, errorMessage = null) }
            val result = apiClient.archiveHiringCandidate(
                applicationId = applicationId,
                request = ArchiveCandidateRequest(
                    reason = reason,
                    expectedVersion = candidate.applicationVersion,
                ),
                idempotencyKey = idempotencyKey,
            )
            when (result) {
                is ApiResult.Success -> {
                    val archivedCopy = candidate.copy(
                        archived = true,
                        applicationVersion = result.data.applicationVersion ?: candidate.applicationVersion,
                    )
                    _uiState.update { state ->
                        state.copy(
                            isBusy = false,
                            candidates = state.candidates.filterNot { it.id == candidate.id },
                            archivedCandidates = listOf(archivedCopy) + state.archivedCandidates.filterNot { it.id == candidate.id },
                            pendingArchiveCandidate = null,
                            archiveReason = "",
                            selectedCandidate = null,
                            showMoveStageSheet = false,
                            actionErrorMessage = null,
                        )
                    }
                    refreshArchiveQuietly()
                    undoController?.show(
                        message = savedMessage.ifBlank { HiringUiState.ACTION_SAVED_MARKER },
                        undoClass = UndoClass.SERVER_COMPENSATING,
                        onUndo = {
                            undoRestoreCandidate(
                                candidateId = candidate.id,
                                applicationId = applicationId,
                            )
                        },
                    )
                }
                is ApiResult.Failure -> {
                    when (result.statusCode) {
                        HTTP_CONFLICT -> handleConflictRefresh()
                        HTTP_FORBIDDEN -> handleForbiddenMutation()
                        else -> _uiState.update {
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
                            actionErrorMessage = HiringUiState.ERROR_NETWORK,
                        )
                    }
                }
            }
        }
    }

    /**
     * Restores an archived candidate application via `POST /v1/hiring/applications/{applicationId}/restore`.
     */
    fun restoreCandidate(
        candidate: HiringCandidateItem,
        savedMessage: String = "",
        idempotencyKey: String = UUID.randomUUID().toString(),
    ) {
        val current = _uiState.value
        if (current.isBusy) return
        val applicationId = candidate.applicationId?.takeIf { it.isNotBlank() } ?: return

        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, actionErrorMessage = null, errorMessage = null) }
            when (val result = apiClient.restoreHiringCandidate(applicationId, idempotencyKey)) {
                is ApiResult.Success -> {
                    val restoredCopy = candidate.copy(
                        archived = false,
                        applicationVersion = result.data.applicationVersion ?: candidate.applicationVersion,
                    )
                    _uiState.update { state ->
                        state.copy(
                            isBusy = false,
                            archivedCandidates = state.archivedCandidates.filterNot { it.id == candidate.id },
                            candidates = listOf(restoredCopy) + state.candidates.filterNot { it.id == candidate.id },
                            actionErrorMessage = null,
                        )
                    }
                    refreshBoardQuietly()
                    undoController?.show(
                        message = savedMessage.ifBlank { HiringUiState.ACTION_SAVED_MARKER },
                        undoClass = UndoClass.IRREVERSIBLE,
                    )
                }
                is ApiResult.Failure -> {
                    when (result.statusCode) {
                        HTTP_CONFLICT -> handleConflictRefresh()
                        HTTP_FORBIDDEN -> handleForbiddenMutation()
                        else -> _uiState.update {
                            it.copy(
                                isBusy = false,
                                errorMessage = resolveFailureMarker(result),
                            )
                        }
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            errorMessage = HiringUiState.ERROR_NETWORK,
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
                    sectionKey = SECTION_KEY_HIRING,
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

    private fun loadRoles() {
        viewModelScope.launch {
            _uiState.update { it.copy(isTabLoading = true, errorMessage = null) }
            when (val result = apiClient.fetchHiringRoles()) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isTabLoading = false,
                            roles = result.data.roles,
                            rolesLoaded = true,
                            errorMessage = null,
                        )
                    }
                }
                is ApiResult.Failure -> handleLoadFailure(result, isPrimaryBoard = false)
                is ApiResult.NetworkError -> {
                    _uiState.update {
                        it.copy(
                            isTabLoading = false,
                            errorMessage = HiringUiState.ERROR_NETWORK,
                        )
                    }
                }
            }
        }
    }

    private fun loadInterviews() {
        viewModelScope.launch {
            _uiState.update { it.copy(isTabLoading = true, errorMessage = null) }
            when (val result = apiClient.fetchHiringInterviews()) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isTabLoading = false,
                            interviews = result.data.interviews,
                            interviewsLoaded = true,
                            errorMessage = null,
                        )
                    }
                }
                is ApiResult.Failure -> handleLoadFailure(result, isPrimaryBoard = false)
                is ApiResult.NetworkError -> {
                    _uiState.update {
                        it.copy(
                            isTabLoading = false,
                            errorMessage = HiringUiState.ERROR_NETWORK,
                        )
                    }
                }
            }
        }
    }

    private fun loadLinks() {
        viewModelScope.launch {
            _uiState.update { it.copy(isTabLoading = true, errorMessage = null) }
            when (val result = apiClient.fetchHiringLinks()) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isTabLoading = false,
                            links = result.data.links,
                            linksLoaded = true,
                            errorMessage = null,
                        )
                    }
                }
                is ApiResult.Failure -> handleLoadFailure(result, isPrimaryBoard = false)
                is ApiResult.NetworkError -> {
                    _uiState.update {
                        it.copy(
                            isTabLoading = false,
                            errorMessage = HiringUiState.ERROR_NETWORK,
                        )
                    }
                }
            }
        }
    }

    private fun loadArchive() {
        viewModelScope.launch {
            _uiState.update { it.copy(isTabLoading = true, errorMessage = null) }
            when (val result = apiClient.fetchHiringBoard(includeArchived = true)) {
                is ApiResult.Success -> {
                    val archived = result.data.candidates.filter { it.archived }
                    _uiState.update {
                        it.copy(
                            isTabLoading = false,
                            archivedCandidates = archived,
                            archiveLoaded = true,
                            errorMessage = null,
                        )
                    }
                }
                is ApiResult.Failure -> handleLoadFailure(result, isPrimaryBoard = false)
                is ApiResult.NetworkError -> {
                    _uiState.update {
                        it.copy(
                            isTabLoading = false,
                            errorMessage = HiringUiState.ERROR_NETWORK,
                        )
                    }
                }
            }
        }
    }

    private fun undoMoveCandidateStage(
        candidateId: String,
        applicationId: String,
        previousStageKey: String,
        previousStageLabel: String,
        expectedVersion: String?,
    ) {
        viewModelScope.launch {
            val result = apiClient.moveHiringCandidateStage(
                applicationId = applicationId,
                request = MoveCandidateStageRequest(
                    stageKey = previousStageKey,
                    expectedVersion = expectedVersion,
                ),
                idempotencyKey = UUID.randomUUID().toString(),
                candidateId = candidateId,
            )
            when (result) {
                is ApiResult.Success -> {
                    val restoredStageKey = result.data.stageKey?.takeIf { it.isNotBlank() } ?: previousStageKey
                    val restoredStageLabel = _uiState.value.stages
                        .firstOrNull { it.key == restoredStageKey }
                        ?.label
                        ?: previousStageLabel
                    val restoredVersion = result.data.applicationVersion ?: expectedVersion
                    _uiState.update { state ->
                        val updatedList = state.candidates.map { item ->
                            if (item.id == candidateId) {
                                item.copy(
                                    stageKey = restoredStageKey,
                                    stageLabel = restoredStageLabel,
                                    applicationVersion = restoredVersion,
                                )
                            } else {
                                item
                            }
                        }
                        val updatedSelected = state.selectedCandidate?.let { sel ->
                            if (sel.id == candidateId) {
                                sel.copy(
                                    stageKey = restoredStageKey,
                                    stageLabel = restoredStageLabel,
                                    applicationVersion = restoredVersion,
                                )
                            } else {
                                sel
                            }
                        }
                        state.copy(
                            candidates = updatedList,
                            selectedCandidate = updatedSelected,
                        )
                    }
                }
                is ApiResult.Failure -> {
                    if (result.statusCode == HTTP_CONFLICT) {
                        handleConflictRefresh()
                    } else if (result.statusCode == HTTP_FORBIDDEN) {
                        handleForbiddenMutation()
                    }
                }
                is ApiResult.NetworkError -> Unit
            }
        }
    }

    private fun undoRestoreCandidate(
        candidateId: String,
        applicationId: String,
    ) {
        viewModelScope.launch {
            when (val result = apiClient.restoreHiringCandidate(applicationId, UUID.randomUUID().toString())) {
                is ApiResult.Success -> {
                    _uiState.update { state ->
                        val restored = state.archivedCandidates.firstOrNull { it.id == candidateId }
                            ?.copy(
                                archived = false,
                                applicationVersion = result.data.applicationVersion,
                            )
                        state.copy(
                            archivedCandidates = state.archivedCandidates.filterNot { it.id == candidateId },
                            candidates = if (restored != null) {
                                listOf(restored) + state.candidates.filterNot { it.id == candidateId }
                            } else {
                                state.candidates
                            },
                        )
                    }
                    refreshBoardQuietly()
                }
                is ApiResult.Failure -> {
                    if (result.statusCode == HTTP_CONFLICT) {
                        handleConflictRefresh()
                    } else if (result.statusCode == HTTP_FORBIDDEN) {
                        handleForbiddenMutation()
                    }
                }
                is ApiResult.NetworkError -> Unit
            }
        }
    }

    private suspend fun refreshArchiveQuietly() {
        when (val result = apiClient.fetchHiringBoard(includeArchived = true)) {
            is ApiResult.Success -> {
                val archived = result.data.candidates.filter { it.archived }
                if (archived.isNotEmpty() || _uiState.value.archiveLoaded) {
                    _uiState.update { state ->
                        state.copy(
                            archivedCandidates = if (archived.isNotEmpty()) archived else state.archivedCandidates,
                            archiveLoaded = true,
                        )
                    }
                }
            }
            is ApiResult.Failure,
            is ApiResult.NetworkError,
            -> Unit
        }
    }

    private suspend fun refreshBoardQuietly() {
        when (val result = apiClient.fetchHiringBoard(includeArchived = false)) {
            is ApiResult.Success -> {
                _uiState.update { state ->
                    state.copy(
                        stages = result.data.stages,
                        candidates = result.data.candidates.filter { !it.archived },
                    )
                }
            }
            is ApiResult.Failure,
            is ApiResult.NetworkError,
            -> Unit
        }
    }

    private suspend fun handleConflictRefresh() {
        when (val refreshResult = apiClient.fetchHiringBoard(includeArchived = false)) {
            is ApiResult.Success -> {
                _uiState.update { state ->
                    state.copy(
                        isBusy = false,
                        stages = refreshResult.data.stages,
                        candidates = refreshResult.data.candidates.filter { !it.archived },
                        selectedCandidate = null,
                        showMoveStageSheet = false,
                        pendingArchiveCandidate = null,
                        moveNote = "",
                        archiveReason = "",
                        actionErrorMessage = null,
                        errorMessage = HiringUiState.ERROR_CONFLICT,
                    )
                }
            }
            is ApiResult.Failure -> {
                if (refreshResult.statusCode == HTTP_FORBIDDEN) {
                    handleForbiddenMutation()
                } else {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            selectedCandidate = null,
                            showMoveStageSheet = false,
                            pendingArchiveCandidate = null,
                            errorMessage = HiringUiState.ERROR_CONFLICT,
                        )
                    }
                }
            }
            is ApiResult.NetworkError -> {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        selectedCandidate = null,
                        showMoveStageSheet = false,
                        pendingArchiveCandidate = null,
                        errorMessage = HiringUiState.ERROR_CONFLICT,
                    )
                }
            }
        }
    }

    private fun handleLoadFailure(failure: ApiResult.Failure, isPrimaryBoard: Boolean) {
        if (failure.statusCode == HTTP_FORBIDDEN) {
            _uiState.update {
                it.copy(
                    isLoading = false,
                    isTabLoading = false,
                    isDenied = true,
                    showRequestAccessDialog = true,
                    errorMessage = null,
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    isLoading = if (isPrimaryBoard) false else it.isLoading,
                    isTabLoading = if (!isPrimaryBoard) false else it.isTabLoading,
                    errorMessage = resolveFailureMarker(failure),
                )
            }
        }
    }

    private fun handleForbiddenMutation() {
        _uiState.update {
            it.copy(
                isBusy = false,
                selectedCandidate = null,
                showMoveStageSheet = false,
                pendingArchiveCandidate = null,
                moveNote = "",
                archiveReason = "",
                isDenied = true,
                showRequestAccessDialog = true,
                errorMessage = null,
                actionErrorMessage = null,
            )
        }
    }

    private fun resolveFailureMarker(failure: ApiResult.Failure): String {
        if (failure.statusCode == HTTP_CONFLICT) {
            return HiringUiState.ERROR_CONFLICT
        }
        val msg = failure.message.trim()
        if (msg.isEmpty() ||
            msg == "invalid_envelope" ||
            msg.startsWith("Request failed (")
        ) {
            return HiringUiState.ERROR_GENERIC
        }
        return msg
    }

    companion object {
        private const val HTTP_FORBIDDEN = 403
        private const val HTTP_CONFLICT = 409
        const val SECTION_KEY_HIRING = "hiring"
    }

    // ---- Wave 3A: Add Candidate, Notes, CV Open, Offer Status ----

    fun openAddCandidateDialog() {
        _uiState.update { it.copy(showAddCandidateDialog = true, addCandidateError = null) }
    }

    fun dismissAddCandidateDialog() {
        _uiState.update { it.copy(showAddCandidateDialog = false, isCreatingCandidate = false, addCandidateError = null) }
    }

    fun submitAddCandidate(name: String, headline: String?, source: String?) {
        val trimmedName = name.trim()
        if (trimmedName.isEmpty() || _uiState.value.isCreatingCandidate) return
        viewModelScope.launch {
            _uiState.update { it.copy(isCreatingCandidate = true, addCandidateError = null) }
            val res = apiClient.createHiringCandidate(
                request = CreateHiringCandidateRequest(
                    name = trimmedName,
                    title = headline?.trim()?.ifBlank { null },
                    source = source?.trim()?.ifBlank { null },
                ),
                idempotencyKey = UUID.randomUUID().toString(),
            )
            when (res) {
                is ApiResult.Success -> {
                    _uiState.update { it.copy(isCreatingCandidate = false, showAddCandidateDialog = false) }
                    loadBoard()
                }
                is ApiResult.Failure -> {
                    _uiState.update { it.copy(isCreatingCandidate = false, addCandidateError = res.message) }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update { it.copy(isCreatingCandidate = false, addCandidateError = res.message) }
                }
            }
        }
    }

    fun addNoteForSelectedCandidate(body: String) {
        val candidate = _uiState.value.selectedCandidate ?: return
        val trimmed = body.trim()
        if (trimmed.isEmpty() || _uiState.value.isSavingNote) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSavingNote = true, actionErrorMessage = null) }
            when (
                val res = apiClient.addCandidateNote(
                    candidateId = candidate.id,
                    body = trimmed,
                    idempotencyKey = UUID.randomUUID().toString(),
                )
            ) {
                is ApiResult.Success -> {
                    _uiState.update { state ->
                        state.copy(
                            isSavingNote = false,
                            candidateNotes = listOf(res.data) + state.candidateNotes,
                        )
                    }
                }
                is ApiResult.Failure -> {
                    _uiState.update { it.copy(isSavingNote = false, actionErrorMessage = res.message) }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update { it.copy(isSavingNote = false, actionErrorMessage = res.message) }
                }
            }
        }
    }

    fun openSelectedCandidateCv() {
        val candidate = _uiState.value.selectedCandidate ?: return
        if (_uiState.value.isOpeningCv) return
        viewModelScope.launch {
            _uiState.update { it.copy(isOpeningCv = true, actionErrorMessage = null) }
            when (val res = apiClient.openCandidateCv(candidate.id)) {
                is ApiResult.Success -> {
                    val url = res.data.url.trim()
                    if (isSafeHiringLinkUrl(url)) {
                        _uiState.update { it.copy(isOpeningCv = false, pendingCvUrl = url) }
                    } else {
                        _uiState.update { it.copy(isOpeningCv = false, actionErrorMessage = HiringUiState.ERROR_GENERIC) }
                    }
                }
                is ApiResult.Failure -> {
                    _uiState.update { it.copy(isOpeningCv = false, actionErrorMessage = res.message) }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update { it.copy(isOpeningCv = false, actionErrorMessage = res.message) }
                }
            }
        }
    }

    fun consumePendingCvUrl() {
        _uiState.update { it.copy(pendingCvUrl = null) }
    }
}
