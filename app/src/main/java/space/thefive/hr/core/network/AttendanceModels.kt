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
    @JsonNames("check_in_time", "checkInAt", "check_in_at")
    val checkInTime: String? = null,
    @SerialName("checkOutTime")
    @JsonNames("check_out_time", "checkOutAt", "check_out_at")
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
    @SerialName("placeName")
    @JsonNames("place_name")
    val placeName: String? = null,
)

/**
 * Response payload for `/v1/attendance/me`.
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
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class AttendanceEventItem(
    val id: String = "",
    @SerialName("type")
    @JsonNames("kind")
    val type: String = "check_in",
    @SerialName("timestamp")
    @JsonNames("recordedAt", "recorded_at")
    val timestamp: String = "",
    val source: String? = null,
    val status: String? = null,
    val verified: Boolean = false,
    @SerialName("placeName")
    @JsonNames("place_name")
    val placeName: String? = null,
)

/**
 * Detailed attendance view for a single calendar date from `/v1/attendance/me/day`.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class AttendanceDayDetailResponse(
    val date: String = "",
    val status: String = "",
    @SerialName("checkInTime")
    @JsonNames("check_in_time", "checkInAt", "check_in_at")
    val checkInTime: String? = null,
    @SerialName("checkOutTime")
    @JsonNames("check_out_time", "checkOutAt", "check_out_at")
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
    @JsonNames("correction_type", "kind")
    val correctionType: String = "check_in",
    @SerialName("requestedTime")
    @JsonNames("requested_time", "time")
    val requestedTime: String = "",
    val reason: String = "",
    val status: String = "pending",
    @SerialName("createdAt")
    @JsonNames("created_at")
    val createdAt: String? = null,
)

/**
 * Response payload for `/v1/attendance/corrections/me`.
 */
@Serializable
data class AttendanceCorrectionsResponse(
    val items: List<AttendanceCorrectionItem> = emptyList(),
)

/** Canonical strict `POST /v1/attendance/corrections` wire body (`CreateAttendanceCorrectionSchema`). */
@Serializable
internal data class CreateCorrectionWireRequest(
    val date: String,
    val kind: String,
    val time: String,
    val reason: String,
)

/** Canonical strict `POST /v1/checkin/office-qr` request & response. */
@Serializable
internal data class RedeemCheckinOfficeCodeWireRequest(
    val code: String,
    val kind: String,
)

@Serializable
internal data class RedeemCheckinOfficeCodeWireResponse(
    val redemptionId: String = "",
    val placeId: String = "",
    val attendanceCounted: Boolean = false,
)

/** Canonical strict `POST /v1/checkin/attempts` wire request (`CreateCheckinAttemptRequestSchema`). */
@Serializable
internal data class CheckinGpsFixWire(
    val lat: Double,
    val lng: Double,
    val accuracyM: Double,
    val fixAt: String,
)

@Serializable
internal data class CreateCheckinAttemptWireRequest(
    val kind: String,
    val clientReportedAt: String,
    val gps: CheckinGpsFixWire? = null,
    val officeQrRedemptionId: String? = null,
)

@Serializable
internal data class CheckinLivenessCredentialsWire(
    val accessKeyId: String = "",
    val secretAccessKey: String = "",
    val sessionToken: String = "",
    val expiration: String = "",
)

@Serializable
internal data class CheckinLivenessWire(
    val sessionId: String = "",
    val region: String = "",
    val credentials: CheckinLivenessCredentialsWire? = null,
    val expiresAt: String? = null,
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
internal data class CreateCheckinAttemptWireResponse(
    @SerialName("attemptId")
    @JsonNames("attempt_id")
    val attemptId: String = "",
    val action: String? = null,
    val status: String? = null,
    val liveness: CheckinLivenessWire? = null,
    val processingReason: String? = null,
    @SerialName("requiresLiveness")
    @JsonNames("requires_liveness")
    val requiresLiveness: Boolean? = null,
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
) {
    fun toAttemptResponse(requestedAction: String): CreateCheckinAttemptResponse =
        CreateCheckinAttemptResponse(
            attemptId = attemptId,
            action = action?.takeIf { it.isNotBlank() } ?: requestedAction,
            status = status ?: if (liveness != null) "requires_liveness" else "pending",
            requiresLiveness = requiresLiveness ?: (liveness != null),
            requiresConsent = requiresConsent,
            geofenceStatus = geofenceStatus,
            message = message,
            expiresAt = liveness?.expiresAt ?: expiresAt,
            livenessRegion = liveness?.region?.takeIf { it.isNotBlank() } ?: livenessRegion,
            livenessAccessKeyId = liveness?.credentials?.accessKeyId?.takeIf { it.isNotBlank() } ?: livenessAccessKeyId,
            livenessSecretAccessKey = liveness?.credentials?.secretAccessKey?.takeIf { it.isNotBlank() } ?: livenessSecretAccessKey,
            livenessSessionToken = liveness?.credentials?.sessionToken?.takeIf { it.isNotBlank() } ?: livenessSessionToken,
            livenessExpiration = liveness?.credentials?.expiration?.takeIf { it.isNotBlank() } ?: livenessExpiration,
            livenessSessionId = liveness?.sessionId?.takeIf { it.isNotBlank() } ?: livenessSessionId,
        )
}

@Serializable
data class ConfirmCheckinAttemptResponse(
    val live: Boolean = true,
)

@Serializable
internal data class CheckinOutcomeWire(
    val attemptId: String = "",
    val status: String = "saved",
    val reason: String? = null,
    val message: String? = null,
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
internal data class CommitCheckinAttemptWireResponse(
    val outcome: CheckinOutcomeWire? = null,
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
) {
    fun toCommitResponse(): CommitCheckinAttemptResponse {
        val o = outcome ?: return CommitCheckinAttemptResponse(
            attemptId = attemptId,
            eventId = eventId,
            action = action,
            status = status,
            recordedAt = recordedAt,
            counted = counted,
            message = message,
        )
        val normStatus = o.status.trim().lowercase()
        return CommitCheckinAttemptResponse(
            attemptId = o.attemptId.ifBlank { attemptId },
            eventId = eventId,
            action = action,
            status = o.status,
            recordedAt = recordedAt,
            counted = normStatus in setOf("saved", "approved", "accepted", "recorded"),
            message = o.message ?: o.reason ?: message,
        )
    }
}

@Serializable
internal class EmptyJsonBody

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

/** Staging `GET /v1/attendance/team/day` (`packages/contracts/src/attendance-team.ts`). */
@Serializable
data class AttendanceTeamDayNumbers(
    val present: Int = 0,
    val late: Int = 0,
    val missing: Int = 0,
    val pending: Int = 0,
    val onLeave: Int = 0,
)

@Serializable
data class AttendanceTeamDayPerson(
    val employeeId: String = "",
    val name: String = "",
    val state: String = "",
    val firstIn: String? = null,
    val lastOut: String? = null,
    val lateMin: Double? = null,
)

@Serializable
data class AttendanceTeamDayResponse(
    val date: String = "",
    val evaluatedForCairoDate: String = "",
    val numbers: AttendanceTeamDayNumbers? = null,
    val people: List<AttendanceTeamDayPerson> = emptyList(),
)

/** Staging `GET /v1/attendance/team/people`. */
@Serializable
data class AttendanceTeamPersonSummary(
    val employeeId: String = "",
    val name: String = "",
    val position: String? = null,
)

@Serializable
data class AttendanceTeamPeopleResponse(
    val people: List<AttendanceTeamPersonSummary> = emptyList(),
)

/** Staging `GET /v1/attendance/team/people/:id/month`. */
@Serializable
data class AttendancePersonMonthIdentity(
    val employeeId: String = "",
    val name: String = "",
)

@Serializable
data class AttendancePersonMonthSummary(
    val hours: String = "",
)

@Serializable
data class AttendancePersonMonthDay(
    val date: String = "",
    val state: String = "",
    val firstIn: String? = null,
    val lastOut: String? = null,
    val minutes: Int? = null,
    val lateMin: Double? = null,
)

@Serializable
data class AttendancePersonMonthResponse(
    val month: String = "",
    val person: AttendancePersonMonthIdentity = AttendancePersonMonthIdentity(),
    val summary: AttendancePersonMonthSummary = AttendancePersonMonthSummary(),
    val days: List<AttendancePersonMonthDay> = emptyList(),
)

/** Staging `GET /v1/attendance/places/setup` (`packages/contracts/src/attendance-setup.ts`). */
@Serializable
data class AttendancePlaceCheckpoint(
    val id: String = "",
    val name: String = "",
    val lat: Double = 0.0,
    val lng: Double = 0.0,
    val radiusM: Double = 100.0,
)

@Serializable
data class AttendancePlaceSpot(
    val photos: Int = 0,
    val ready: Boolean = false,
)

@Serializable
data class AttendancePlaceSetupItem(
    val id: String = "",
    val name: String = "",
    val checkpoints: List<AttendancePlaceCheckpoint> = emptyList(),
    val spot: AttendancePlaceSpot = AttendancePlaceSpot(),
)

@Serializable
data class AttendancePlacesSetupResponse(
    val places: List<AttendancePlaceSetupItem> = emptyList(),
)

@Serializable
data class CreateAttendancePlaceRequest(
    val name: String,
    val lat: Double,
    val lng: Double,
    val radiusMeters: Double,
    val active: Boolean = true,
)

@Serializable
data class AttendancePlaceItem(
    val id: String = "",
    val name: String = "",
    val lat: Double = 0.0,
    val lng: Double = 0.0,
    val radiusMeters: Double = 100.0,
    val active: Boolean = true,
)

/** Staging `GET /v1/attendance/shifts` (`packages/contracts/src/attendance-shifts.ts`). */
@Serializable
data class AttendanceShiftItem(
    val id: String = "",
    val name: String = "",
    val start: String? = null,
    val end: String? = null,
    val days: List<String> = emptyList(),
    val assigned: Int = 0,
)

@Serializable
data class AttendanceShiftsResponse(
    val shifts: List<AttendanceShiftItem> = emptyList(),
)

/** Staging `GET /v1/attendance/working-days`. */
@Serializable
data class WorkingDayPreviewItem(
    val date: String = "",
    val state: String = "",
    val working: Int = 0,
    val off: Int = 0,
    val onLeave: Int = 0,
)

@Serializable
data class WorkingDaysResponse(
    val week: Map<String, String> = emptyMap(),
    val preview: List<WorkingDayPreviewItem> = emptyList(),
)
