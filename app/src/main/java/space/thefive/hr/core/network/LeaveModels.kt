package space.thefive.hr.core.network

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNames

/**
 * Single leave type policy returned by `/v1/leave/types`.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class LeaveTypeItem(
    val id: String = "",
    val code: String = "",
    val name: String = "",
    @SerialName("nameAr")
    @JsonNames("name_ar")
    val nameAr: String? = null,
    val paid: Boolean = true,
    @SerialName("requiresAttachment")
    @JsonNames("requires_attachment")
    val requiresAttachment: Boolean = false,
    @SerialName("maxDaysPerRequest")
    @JsonNames("max_days_per_request")
    val maxDaysPerRequest: Int? = null,
    @SerialName("annualAllowanceDays")
    @JsonNames("annual_allowance_days")
    val annualAllowanceDays: Double? = null,
)

/**
 * Response payload for `/v1/leave/types`.
 */
@Serializable
data class LeaveTypesResponse(
    val items: List<LeaveTypeItem> = emptyList(),
)

/**
 * Aggregated leave balance for a single leave type returned by `/v1/leave/balances`.
 * All numbers come directly from the server; the client never fabricates balances.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class LeaveBalanceItem(
    @SerialName("leaveTypeId")
    @JsonNames("leave_type_id")
    val leaveTypeId: String = "",
    @SerialName("leaveTypeCode")
    @JsonNames("leave_type_code", "code")
    val leaveTypeCode: String = "",
    @SerialName("leaveTypeName")
    @JsonNames("leave_type_name", "name")
    val leaveTypeName: String = "",
    @SerialName("leaveTypeNameAr")
    @JsonNames("leave_type_name_ar", "name_ar")
    val leaveTypeNameAr: String? = null,
    @SerialName("entitledDays")
    @JsonNames("entitled_days")
    val entitledDays: Double = 0.0,
    @SerialName("usedDays")
    @JsonNames("used_days")
    val usedDays: Double = 0.0,
    @SerialName("pendingDays")
    @JsonNames("pending_days")
    val pendingDays: Double = 0.0,
    @SerialName("remainingDays")
    @JsonNames("remaining_days")
    val remainingDays: Double = 0.0,
)

/**
 * Response payload for `/v1/leave/balances`.
 */
@Serializable
data class LeaveBalancesResponse(
    val year: Int? = null,
    val items: List<LeaveBalanceItem> = emptyList(),
)

/**
 * Live server-computed workdays preview returned by `/v1/leave/workdays?from=...&to=...`.
 * Uses MENA weekend defaults (Friday/Saturday) and company holidays computed server-side.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class LeaveWorkdaysPreviewResponse(
    val from: String = "",
    val to: String = "",
    val workdays: Double = 0.0,
    @SerialName("calendarDays")
    @JsonNames("calendar_days")
    val calendarDays: Int = 0,
    @SerialName("weekendDays")
    @JsonNames("weekend_days")
    val weekendDays: Int = 0,
    @SerialName("holidayDays")
    @JsonNames("holiday_days")
    val holidayDays: Int = 0,
    val holidays: List<String> = emptyList(),
)

/**
 * Single leave request entry returned by `/v1/leave/requests?scope=me|team`.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class LeaveRequestItem(
    val id: String = "",
    @SerialName("leaveTypeId")
    @JsonNames("leave_type_id")
    val leaveTypeId: String = "",
    @SerialName("leaveTypeCode")
    @JsonNames("leave_type_code")
    val leaveTypeCode: String = "",
    @SerialName("leaveTypeName")
    @JsonNames("leave_type_name")
    val leaveTypeName: String = "",
    @SerialName("leaveTypeNameAr")
    @JsonNames("leave_type_name_ar")
    val leaveTypeNameAr: String? = null,
    @SerialName("employeeId")
    @JsonNames("employee_id")
    val employeeId: String? = null,
    @SerialName("employeeName")
    @JsonNames("employee_name")
    val employeeName: String? = null,
    @SerialName("fromDate")
    @JsonNames("from_date", "start_date", "startDate")
    val fromDate: String = "",
    @SerialName("toDate")
    @JsonNames("to_date", "end_date", "endDate")
    val toDate: String = "",
    val workdays: Double = 0.0,
    val reason: String = "",
    val status: String = "pending",
    @SerialName("attachmentStoragePath")
    @JsonNames("attachment_storage_path")
    val attachmentStoragePath: String? = null,
    @SerialName("decisionNote")
    @JsonNames("decision_note")
    val decisionNote: String? = null,
    @SerialName("decidedBy")
    @JsonNames("decided_by")
    val decidedBy: String? = null,
    @SerialName("decidedAt")
    @JsonNames("decided_at")
    val decidedAt: String? = null,
    @SerialName("createdAt")
    @JsonNames("created_at")
    val createdAt: String? = null,
    @SerialName("isOwn")
    @JsonNames("is_own")
    val isOwn: Boolean = false,
    @SerialName("canDecide")
    @JsonNames("can_decide")
    val canDecide: Boolean = false,
    @SerialName("canUndo")
    @JsonNames("can_undo")
    val canUndo: Boolean = false,
    val messages: List<LeaveMessageItem> = emptyList(),
)

/** Private HR/employee Q&A entry on a leave request (`packages/contracts/src/leave.ts`). */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class LeaveMessageItem(
    val kind: String = "question",
    val text: String = "",
    @SerialName("createdAt")
    @JsonNames("created_at")
    val createdAt: String = "",
)

@Serializable
data class LeaveMessageBody(
    val message: String,
)

@Serializable
data class LeaveTeamBalanceRow(
    val employeeId: String = "",
    val employeeName: String = "",
    val balances: List<LeaveBalanceItem> = emptyList(),
)

@Serializable
data class LeaveTeamBalancesResponse(
    val year: Int? = null,
    val employees: List<LeaveTeamBalanceRow> = emptyList(),
)

/**
 * Response payload for `/v1/leave/requests?scope=me|team`.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class LeaveRequestsResponse(
    val scope: String = "me",
    val items: List<LeaveRequestItem> = emptyList(),
    @SerialName("canReviewTeam")
    @JsonNames("can_review_team")
    val canReviewTeam: Boolean? = null,
    @SerialName("accessDenied")
    @JsonNames("access_denied")
    val accessDenied: Boolean? = null,
    @SerialName("grantorCount")
    @JsonNames("grantor_count")
    val grantorCount: Int? = null,
)

/**
 * Request body for `POST /v1/leave/requests`.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class CreateLeaveRequestBody(
    @SerialName("leaveTypeId")
    @JsonNames("leave_type_id")
    val leaveTypeId: String,
    @SerialName("fromDate")
    @JsonNames("from_date", "start_date", "startDate")
    val fromDate: String,
    @SerialName("toDate")
    @JsonNames("to_date", "end_date", "endDate")
    val toDate: String,
    val reason: String = "",
    @SerialName("attachmentStoragePath")
    @JsonNames("attachment_storage_path")
    val attachmentStoragePath: String? = null,
)

/**
 * Server response after submitting a leave request via `POST /v1/leave/requests`.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class CreateLeaveRequestResponse(
    val id: String = "",
    val status: String = "pending",
    @SerialName("leaveTypeId")
    @JsonNames("leave_type_id")
    val leaveTypeId: String = "",
    @SerialName("leaveTypeName")
    @JsonNames("leave_type_name")
    val leaveTypeName: String = "",
    @SerialName("fromDate")
    @JsonNames("from_date", "start_date", "startDate")
    val fromDate: String = "",
    @SerialName("toDate")
    @JsonNames("to_date", "end_date", "endDate")
    val toDate: String = "",
    val workdays: Double = 0.0,
    val reason: String = "",
    val message: String? = null,
)

/**
 * Server response after cancelling a leave request via `POST /v1/leave/requests/{id}/cancel`.
 */
@Serializable
data class CancelLeaveRequestResponse(
    val id: String = "",
    val status: String = "cancelled",
    val message: String? = null,
)

/**
 * Request body for `POST /v1/leave/requests/{id}/decision`.
 * Valid decisions are `"approve"` and `"reject"`.
 */
@Serializable
data class LeaveDecisionBody(
    val decision: String,
    val note: String? = null,
)

/**
 * Server response after an HR or manager decision on a leave request.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class LeaveDecisionResponse(
    val id: String = "",
    val status: String = "",
    val decision: String = "",
    @SerialName("decisionNote")
    @JsonNames("decision_note")
    val decisionNote: String? = null,
    @SerialName("decidedAt")
    @JsonNames("decided_at")
    val decidedAt: String? = null,
    val message: String? = null,
)
