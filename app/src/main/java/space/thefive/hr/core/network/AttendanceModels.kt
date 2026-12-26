package space.thefive.hr.core.network

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNames

/**
 * Aggregated monthly attendance totals returned by `/v1/attendance/month`.
 * All counts come directly from the server; the client never fabricates totals.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class AttendanceSummary(
    @SerialName("presentDays")
    @JsonNames("present_days")
    val presentDays: Int = 0,
    @SerialName("lateDays")
    @JsonNames("late_days")
    val lateDays: Int = 0,
    @SerialName("absentDays")
    @JsonNames("absent_days")
    val absentDays: Int = 0,
    @SerialName("leaveDays")
    @JsonNames("leave_days")
    val leaveDays: Int = 0,
    @SerialName("totalMinutes")
    @JsonNames("total_minutes")
    val totalMinutes: Int = 0,
)

/**
 * Single day entry in the employee monthly attendance log.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class AttendanceDayItem(
    val date: String,
    val status: String = "absent",
    @SerialName("checkInTime")
    @JsonNames("check_in_time")
    val checkInTime: String? = null,
    @SerialName("checkOutTime")
    @JsonNames("check_out_time")
    val checkOutTime: String? = null,
    @SerialName("workedMinutes")
    @JsonNames("worked_minutes")
    val workedMinutes: Int = 0,
    @SerialName("lateMinutes")
    @JsonNames("late_minutes")
    val lateMinutes: Int = 0,
    @SerialName("correctionPending")
    @JsonNames("correction_pending")
    val correctionPending: Boolean = false,
    @SerialName("pendingReview")
    @JsonNames("pending_review")
    val pendingReview: Boolean = false,
)

/**
 * Response payload for `/v1/attendance/month`.
 */
@Serializable
data class AttendanceMonthResponse(
    val month: String = "",
    val summary: AttendanceSummary = AttendanceSummary(),
    val days: List<AttendanceDayItem> = emptyList(),
)

/**
 * Individual punch or verification event within a day detail payload.
 */
@Serializable
data class AttendanceEventItem(
    val id: String = "",
    val type: String = "check_in",
    val timestamp: String = "",
    val source: String? = null,
    val status: String? = null,
    val verified: Boolean = false,
)

/**
 * Detailed attendance view for a single calendar date from `/v1/attendance/day`.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class AttendanceDayDetailResponse(
    val date: String = "",
    val status: String = "",
    @SerialName("checkInTime")
    @JsonNames("check_in_time")
    val checkInTime: String? = null,
    @SerialName("checkOutTime")
    @JsonNames("check_out_time")
    val checkOutTime: String? = null,
    @SerialName("workedMinutes")
    @JsonNames("worked_minutes")
    val workedMinutes: Int = 0,
    @SerialName("correctionPending")
    @JsonNames("correction_pending")
    val correctionPending: Boolean = false,
    val events: List<AttendanceEventItem> = emptyList(),
)

/**
 * Request body to open a check-in or check-out attempt against `/v1/attendance/check-in/attempts`.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class CreateCheckinAttemptRequest(
    val action: String = "check_in",
    val latitude: Double? = null,
    val longitude: Double? = null,
    @SerialName("accuracyMeters")
    @JsonNames("accuracy_meters")
    val accuracyMeters: Double? = null,
    @SerialName("qrToken")
    @JsonNames("qr_token")
    val qrToken: String? = null,
)

/**
 * Server response describing verification requirements for an open check-in attempt.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class CreateCheckinAttemptResponse(
    @SerialName("attemptId")
    @JsonNames("attempt_id")
    val attemptId: String = "",
    val action: String = "check_in",
    val status: String = "pending",
    @SerialName("requiresLiveness")
    @JsonNames("requires_liveness")
    val requiresLiveness: Boolean = false,
    @SerialName("requiresConsent")
    @JsonNames("requires_consent")
    val requiresConsent: Boolean = false,
    @SerialName("geofenceStatus")
    @JsonNames("geofence_status")
    val geofenceStatus: String? = null,
    val message: String? = null,
    @SerialName("expiresAt")
    @JsonNames("expires_at")
    val expiresAt: String? = null,
    @SerialName("livenessRegion")
    @JsonNames("liveness_region")
    val livenessRegion: String? = null,
    @SerialName("livenessAccessKeyId")
    @JsonNames("liveness_access_key_id")
    val livenessAccessKeyId: String? = null,
    @SerialName("livenessSecretAccessKey")
    @JsonNames("liveness_secret_access_key")
    val livenessSecretAccessKey: String? = null,
    @SerialName("livenessSessionToken")
    @JsonNames("liveness_session_token")
    val livenessSessionToken: String? = null,
    @SerialName("livenessExpiration")
    @JsonNames("liveness_expiration")
    val livenessExpiration: String? = null,
    @SerialName("livenessSessionId")
    @JsonNames("liveness_session_id")
    val livenessSessionId: String? = null,
)

/**
 * Request body to finalize an open check-in attempt against
 * `/v1/attendance/check-in/attempts/{attemptId}/commit`.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class CommitCheckinAttemptRequest(
    @SerialName("livenessPassed")
    @JsonNames("liveness_passed")
    val livenessPassed: Boolean = false,
    @SerialName("consentGranted")
    @JsonNames("consent_granted")
    val consentGranted: Boolean = false,
    @SerialName("proofToken")
    @JsonNames("proof_token")
    val proofToken: String? = null,
    val note: String? = null,
)

/**
 * Server response after committing a check-in or check-out attempt.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class CommitCheckinAttemptResponse(
    @SerialName("attemptId")
    @JsonNames("attempt_id")
    val attemptId: String = "",
    @SerialName("eventId")
    @JsonNames("event_id")
    val eventId: String? = null,
    val action: String = "check_in",
    val status: String = "recorded",
    @SerialName("recordedAt")
    @JsonNames("recorded_at")
    val recordedAt: String? = null,
    val counted: Boolean = false,
    val message: String? = null,
)

/**
 * Single employee attendance correction request item.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class AttendanceCorrectionItem(
    val id: String = "",
    val date: String = "",
    @SerialName("correctionType")
    @JsonNames("correction_type")
    val correctionType: String = "check_in",
    @SerialName("requestedTime")
    @JsonNames("requested_time")
    val requestedTime: String = "",
    val reason: String = "",
    val status: String = "pending",
    @SerialName("createdAt")
    @JsonNames("created_at")
    val createdAt: String? = null,
)

/**
 * Response payload for `/v1/attendance/corrections/mine`.
 */
@Serializable
data class AttendanceCorrectionsResponse(
    val items: List<AttendanceCorrectionItem> = emptyList(),
)

/**
 * Request body to submit an employee attendance correction request.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class CreateCorrectionRequest(
    val date: String,
    @SerialName("correctionType")
    @JsonNames("correction_type")
    val correctionType: String,
    @SerialName("requestedTime")
    @JsonNames("requested_time")
    val requestedTime: String,
    val reason: String,
)

/**
 * Server response after creating a correction request.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class CreateCorrectionResponse(
    val id: String = "",
    val status: String = "pending",
    val date: String = "",
    @SerialName("correctionType")
    @JsonNames("correction_type")
    val correctionType: String = "check_in",
    @SerialName("requestedTime")
    @JsonNames("requested_time")
    val requestedTime: String = "",
    val reason: String = "",
    val message: String? = null,
)
