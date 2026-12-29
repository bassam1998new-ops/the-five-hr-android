package space.thefive.hr.core.network

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNames
import java.net.URI

/**
 * Pipeline stage metadata returned by `GET /v1/hiring/board`.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class HiringStageItem(
    val key: String = "",
    val label: String = "",
    @SerialName("labelAr")
    @JsonNames("label_ar")
    val labelAr: String? = null,
)

/**
 * Candidate row on the hiring pipeline, talent pool, or archive returned by `GET /v1/hiring/board`.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class HiringCandidateItem(
    val id: String = "",
    @SerialName("applicationId")
    @JsonNames("application_id")
    val applicationId: String? = null,
    val name: String = "",
    @SerialName("headline")
    @JsonNames("title")
    val headline: String? = null,
    @SerialName("stageKey")
    @JsonNames("stage_key")
    val stageKey: String? = null,
    @SerialName("stageLabel")
    @JsonNames("stage_label")
    val stageLabel: String = "",
    @SerialName("roleId")
    @JsonNames("role_id")
    val roleId: String? = null,
    @SerialName("roleTitle")
    @JsonNames("role_title")
    val roleTitle: String? = null,
    val source: String? = null,
    @SerialName("daysInStage")
    @JsonNames("days_in_stage")
    val daysInStage: Int? = null,
    @SerialName("matchScore")
    @JsonNames("match_score", "match")
    val matchScore: Int? = null,
    @SerialName("applicationVersion")
    @JsonNames("application_version")
    val applicationVersion: String? = null,
    val warm: Boolean = false,
    val archived: Boolean = false,
    val email: String? = null,
    val phone: String? = null,
    val notes: String? = null,
) {
    val inPool: Boolean get() = applicationId.isNullOrBlank()
}

/**
 * Response payload for `GET /v1/hiring/board` and `GET /v1/hiring/board?archived=true`.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class HiringBoardResponse(
    val stages: List<HiringStageItem> = emptyList(),
    val candidates: List<HiringCandidateItem> = emptyList(),
    @SerialName("grantorCount")
    @JsonNames("grantor_count")
    val grantorCount: Int? = null,
)

/**
 * Open, paused, closed, or draft hiring role returned by `GET /v1/hiring/roles`.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class HiringRoleItem(
    val id: String = "",
    val title: String = "",
    @SerialName("status")
    @JsonNames("state")
    val status: String = "open",
    val department: String? = null,
    val city: String? = null,
    val seniority: String? = null,
    val vacancies: Int = 1,
    @SerialName("applicantsCount")
    @JsonNames("applicants_count", "applicationCount", "application_count")
    val applicantsCount: Int = 0,
    @SerialName("inOfferCount")
    @JsonNames("in_offer_count")
    val inOfferCount: Int = 0,
    @SerialName("filledCount")
    @JsonNames("filled_count")
    val filledCount: Int = 0,
    val deadline: String? = null,
    @SerialName("publicApplyUrl")
    @JsonNames("public_apply_url")
    val publicApplyUrl: String? = null,
    val version: Int = 1,
)

/**
 * Response payload for `GET /v1/hiring/roles`.
 */
@Serializable
data class HiringRolesResponse(
    val roles: List<HiringRoleItem> = emptyList(),
)

/**
 * Scheduled, completed, or cancelled interview returned by `GET /v1/hiring/interviews`.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class HiringInterviewItem(
    val id: String = "",
    @SerialName("candidateId")
    @JsonNames("candidate_id")
    val candidateId: String = "",
    @SerialName("candidateName")
    @JsonNames("candidate_name")
    val candidateName: String = "",
    @SerialName("roleTitle")
    @JsonNames("role_title")
    val roleTitle: String? = null,
    @SerialName("scheduledAt")
    @JsonNames("scheduled_at", "starts_at", "startsAt")
    val scheduledAt: String = "",
    @SerialName("durationMinutes")
    @JsonNames("duration_minutes", "minutes")
    val durationMinutes: Int? = null,
    val mode: String = "video",
    val status: String = "scheduled",
    @SerialName("interviewerName")
    @JsonNames("interviewer_name")
    val interviewerName: String? = null,
    @SerialName("meetingUrl")
    @JsonNames("meeting_url")
    val meetingUrl: String? = null,
    val notes: String? = null,
)

/**
 * Response payload for `GET /v1/hiring/interviews`.
 */
@Serializable
data class HiringInterviewsResponse(
    val interviews: List<HiringInterviewItem> = emptyList(),
)

/**
 * Shareable hiring/careers link returned by `GET /v1/hiring/links`.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class HiringLinkItem(
    val id: String = "",
    @SerialName("roleId")
    @JsonNames("role_id")
    val roleId: String? = null,
    @SerialName("roleTitle")
    @JsonNames("role_title")
    val roleTitle: String? = null,
    val label: String = "",
    val url: String = "",
    val active: Boolean = true,
    @SerialName("viewsCount")
    @JsonNames("views_count")
    val viewsCount: Int = 0,
    @SerialName("applicationsCount")
    @JsonNames("applications_count", "total_applications", "totalApplications")
    val applicationsCount: Int = 0,
    @SerialName("expiresAt")
    @JsonNames("expires_at")
    val expiresAt: String? = null,
)

/**
 * Response payload for `GET /v1/hiring/links`.
 */
@Serializable
data class HiringLinksResponse(
    val links: List<HiringLinkItem> = emptyList(),
)

/**
 * Request body for `POST /v1/hiring/applications/{applicationId}/stage`.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class MoveCandidateStageRequest(
    @SerialName("stageKey")
    @JsonNames("stage_key")
    val stageKey: String,
    @SerialName("expectedVersion")
    @JsonNames("expected_version")
    val expectedVersion: String? = null,
    val note: String? = null,
)

/**
 * Request body for `POST /v1/hiring/applications/{applicationId}/archive`.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class ArchiveCandidateRequest(
    val reason: String? = null,
    @SerialName("expectedVersion")
    @JsonNames("expected_version")
    val expectedVersion: String? = null,
)

/**
 * Mutation response for hiring application stage move, archive, and restore endpoints.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class HiringMutationResponse(
    val id: String = "",
    val status: String = "ok",
    @SerialName("stageKey")
    @JsonNames("stage_key")
    val stageKey: String? = null,
    @SerialName("applicationVersion")
    @JsonNames("application_version")
    val applicationVersion: String? = null,
)

/**
 * Strictly allows only HTTPS URLs with a non-blank host for hiring links, apply URLs, and meeting links.
 */
fun isSafeHiringLinkUrl(url: String?): Boolean {
    val trimmed = url?.trim() ?: return false
    if (!trimmed.startsWith("https://", ignoreCase = true)) return false
    val uri = runCatching { URI(trimmed) }.getOrNull() ?: return false
    return uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()
}

/** Staging `POST /v1/hiring/candidates` (`packages/contracts/src/hiring-candidates.ts`). */
@Serializable
data class CreateHiringCandidateRequest(
    val name: String,
    val title: String? = null,
    val company: String? = null,
    val city: String? = null,
    val email: String? = null,
    val phone: String? = null,
    val source: String? = null,
    val roleId: String? = null,
)

@Serializable
data class CreateHiringCandidateResponse(
    val id: String = "",
    val application: String = "not_requested",
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class HiringCandidateNoteItem(
    val id: String = "",
    @SerialName("body")
    @JsonNames("note", "text", "content")
    val body: String = "",
    @SerialName("authorName")
    @JsonNames("author_name")
    val authorName: String? = null,
    @SerialName("createdAt")
    @JsonNames("created_at")
    val createdAt: String = "",
)

@Serializable
data class HiringCandidateNotesResponse(
    val notes: List<HiringCandidateNoteItem> = emptyList(),
)

@Serializable
data class CreateCandidateNoteRequest(
    val body: String,
)

@Serializable
data class HiringCandidateCvRightsResponse(
    val canUpload: Boolean = false,
    val canOpen: Boolean = false,
)

@Serializable
data class AttachHiringCandidateCvRequest(
    val storagePath: String,
)

@Serializable
data class AttachHiringCandidateCvResponse(
    val id: String = "",
)

@Serializable
data class HiringCandidateCvLinkResponse(
    val url: String = "",
    val kind: String = "pdf",
    val expiresInSeconds: Int = 60,
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class HiringOfferStatusResponse(
    val status: String = "",
    @SerialName("updatedAt")
    @JsonNames("updated_at")
    val updatedAt: String? = null,
    val summary: String? = null,
)
