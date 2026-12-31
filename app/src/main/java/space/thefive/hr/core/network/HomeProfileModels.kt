package space.thefive.hr.core.network

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNames

/**
 * Request and response models for Slice 2 standalone `/v1` endpoints:
 * home dashboard, profile read/edit, active sessions/security, and access requests.
 */

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class HomeDashboardData(
    @SerialName("todayAttendance")
    @JsonNames("today_attendance")
    val todayAttendance: TodayAttendance? = null,
    @SerialName("weekSummary")
    @JsonNames("week_summary")
    val weekSummary: WeekSummary? = null,
    @SerialName("pendingApprovalsCount")
    @JsonNames("pending_approvals_count")
    val pendingApprovalsCount: Int = 0,
    @SerialName("unreadNotificationsCount")
    @JsonNames("unread_notifications_count")
    val unreadNotificationsCount: Int = 0,
    @SerialName("recentActivity")
    @JsonNames("recent_activity")
    val recentActivity: List<ActivityItem> = emptyList(),
    val viewer: HomeViewer? = null,
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class TodayAttendance(
    val status: String? = null,
    @SerialName("checkInTime")
    @JsonNames("check_in_time")
    val checkInTime: String? = null,
    @SerialName("checkOutTime")
    @JsonNames("check_out_time")
    val checkOutTime: String? = null,
    @SerialName("workedMinutes")
    @JsonNames("worked_minutes")
    val workedMinutes: Int? = null,
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class WeekSummary(
    @SerialName("daysPresent")
    @JsonNames("days_present")
    val daysPresent: Int = 0,
    @SerialName("daysExpected")
    @JsonNames("days_expected")
    val daysExpected: Int = 0,
    @SerialName("totalMinutes")
    @JsonNames("total_minutes")
    val totalMinutes: Int = 0,
    @SerialName("lateCount")
    @JsonNames("late_count")
    val lateCount: Int = 0,
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class ActivityItem(
    val id: String,
    val title: String,
    val subtitle: String? = null,
    val timestamp: String? = null,
    val status: String? = null,
    @SerialName("actorName")
    @JsonNames("actor_name")
    val actorName: String? = null,
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class HomeViewer(
    @SerialName("displayName")
    @JsonNames("display_name")
    val displayName: String? = null,
    val role: String? = null,
    @SerialName("companyName")
    @JsonNames("company_name")
    val companyName: String? = null,
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class EmergencyContact(
    val name: String = "",
    val phone: String = "",
    val relationship: String? = null,
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class ProfileData(
    val id: String? = null,
    @SerialName("displayName")
    @JsonNames("display_name", "full_name", "fullName", "name")
    val displayName: String = "",
    val email: String = "",
    val role: String = "",
    @SerialName("jobTitle")
    @JsonNames("job_title", "position")
    val jobTitle: String? = null,
    val department: String? = null,
    @SerialName("employeeCode")
    @JsonNames("employee_code", "code")
    val employeeCode: String? = null,
    @SerialName("managerName")
    @JsonNames("manager_name")
    val managerName: String? = null,
    @SerialName("startDate")
    @JsonNames("start_date")
    val startDate: String? = null,
    val phone: String? = null,
    @SerialName("preferredName")
    @JsonNames("preferred_name")
    val preferredName: String? = null,
    @SerialName("homeAddress")
    @JsonNames("home_address")
    val homeAddress: String? = null,
    @SerialName("emergencyRelationship")
    @JsonNames("emergency_relationship")
    val emergencyRelationship: String? = null,
    @SerialName("paymentMethod")
    @JsonNames("payment_method")
    val paymentMethod: String? = null,
    @SerialName("account")
    @JsonNames("masked_account")
    val maskedAccount: String? = null,
    @SerialName("emergencyContact")
    @JsonNames("emergency_contact")
    val emergencyContact: EmergencyContact? = null,
    val locale: String = "en",
    @SerialName("avatarStoragePath")
    @JsonNames("avatar_storage_path")
    val avatarStoragePath: String? = null,
    @SerialName("avatarUrl")
    @JsonNames("avatar_url")
    val avatarUrl: String? = null,
)

/**
 * Strict deployed `PATCH /v1/profile` union branch 1 (`packages/contracts/src/profile.ts`):
 * `{ "phone": "..." }` — one change at a time, no unsupported keys.
 */
@Serializable
data class ProfilePhoneUpdateRequest(
    val phone: String,
)

/** Strict `{ "name": "...", "phone": "..." }` payload inside branch 2 (`emergencyContact`). */
@Serializable
data class ProfileEmergencyContactPair(
    val name: String,
    val phone: String,
)

/**
 * Strict deployed `PATCH /v1/profile` union branch 2 (`packages/contracts/src/profile.ts`):
 * `{ "emergencyContact": { "name": "...", "phone": "..." } }`.
 */
@Serializable
data class ProfileEmergencyContactUpdateRequest(
    @SerialName("emergencyContact")
    val emergencyContact: ProfileEmergencyContactPair,
)

/**
 * Strict deployed `PATCH /v1/profile` union branch 3 (`packages/contracts/src/profile.ts`):
 * one or more of `{ preferredName?, homeAddress?, emergencyRelationship? }`.
 * Unchanged fields must be left `null` (omitted via `explicitNulls = false`); empty string clears.
 */
@Serializable
data class ProfileOwnDetailsUpdateRequest(
    val preferredName: String? = null,
    val homeAddress: String? = null,
    val emergencyRelationship: String? = null,
)

/** Deployed `PATCH /v1/profile` success envelope data (`{ "changed": boolean }`). */
@Serializable
data class ProfileUpdateOutcome(
    val changed: Boolean = false,
)

/** Single exported check-in attempt from deployed `GET /v1/profile/checkin-record`. */
@Serializable
data class OwnCheckinAttemptRecord(
    val id: String = "",
    val kind: String = "",
    val status: String = "",
    val reason: String? = null,
    val receivedAt: String = "",
    val localDate: String = "",
    val distanceM: Double? = null,
    val accuracyM: Double? = null,
    val decidedAt: String? = null,
    val decisionReason: String? = null,
)

/** Single exported biometric consent entry from deployed `GET /v1/profile/checkin-record`. */
@Serializable
data class OwnCheckinConsentRecord(
    val id: String = "",
    val noticeVersion: String = "",
    val localeShown: String = "",
    val createdAt: String = "",
    val withdrawnAt: String? = null,
    val withdrawalReason: String? = null,
)

/** Deployed `GET /v1/profile/checkin-record` response data (`packages/contracts/src/profile.ts`). */
@Serializable
data class OwnCheckinRecordData(
    val attempts: List<OwnCheckinAttemptRecord> = emptyList(),
    val consents: List<OwnCheckinConsentRecord> = emptyList(),
    val truncated: Boolean = false,
)

/** Matches staging `GET /v1/requests/details` & `POST /v1/requests/details` (`packages/contracts/src/requests.ts`). */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class DetailsRequestItem(
    val id: String,
    val field: String,
    val value: String = "",
    val reason: String? = null,
    val status: String = "pending",
    val note: String? = null,
    @SerialName("createdAt")
    @JsonNames("created_at")
    val createdAt: String = "",
    @SerialName("decidedAt")
    @JsonNames("decided_at")
    val decidedAt: String? = null,
    @SerialName("employeeName")
    @JsonNames("employee_name")
    val employeeName: String = "",
    @SerialName("canCancel")
    @JsonNames("can_cancel")
    val canCancel: Boolean = false,
    @SerialName("canDecide")
    @JsonNames("can_decide")
    val canDecide: Boolean = false,
)

@Serializable
data class DetailsRequestsResponse(
    val requests: List<DetailsRequestItem> = emptyList(),
)

@Serializable
data class CreateDetailsRequestBody(
    val field: String,
    val value: String,
    val reason: String? = null,
)

@Serializable
data class RequestIdResponse(
    val id: String = "",
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class SessionEntry(
    val id: String,
    val current: Boolean = false,
    @SerialName("createdAt")
    @JsonNames("created_at")
    val createdAt: String? = null,
    @SerialName("updatedAt")
    @JsonNames("updated_at")
    val updatedAt: String? = null,
    @SerialName("userAgent")
    @JsonNames("user_agent")
    val userAgent: String? = null,
    val ip: String? = null,
)

@Serializable
data class SessionsListResponse(
    val sessions: List<SessionEntry> = emptyList(),
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class RevokeSessionResponse(
    val revoked: Boolean = true,
    @SerialName("sessionId")
    @JsonNames("session_id")
    val sessionId: String? = null,
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class SignOutAllResponse(
    @SerialName("revokedCount")
    @JsonNames("revoked_count", "signedOutCount", "signed_out_count")
    val revokedCount: Int = 0,
    @SerialName("signedOutOthers")
    @JsonNames("signed_out_others", "keptCurrent", "kept_current")
    val signedOutOthers: Boolean = true,
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class PendingAccessRequest(
    val id: String,
    @SerialName("sectionKey")
    @JsonNames("section_key")
    val sectionKey: String,
    val reason: String? = null,
    val status: String = "pending",
    @SerialName("createdAt")
    @JsonNames("created_at")
    val createdAt: String? = null,
)

@Serializable
data class AccessRequestsPendingResponse(
    val requests: List<PendingAccessRequest> = emptyList(),
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class CreateAccessRequestBody(
    @SerialName("sectionKey")
    @JsonNames("section_key")
    val sectionKey: String,
    val reason: String? = null,
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class CreateAccessRequestResponse(
    val id: String? = null,
    val status: String = "pending",
    @SerialName("sectionKey")
    @JsonNames("section_key")
    val sectionKey: String? = null,
)
