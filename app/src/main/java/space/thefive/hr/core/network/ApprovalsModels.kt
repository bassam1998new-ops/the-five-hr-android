package space.thefive.hr.core.network

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNames

/**
 * Single item in the unified approvals & requests inbox returned by `/v1/approvals`
 * and re-validated live by `/v1/approvals/{kind}/{id}`.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class ApprovalQueueItem(
    val id: String = "",
    val kind: String = "",
    val status: String = "pending",
    val bucket: String = "needs_you",
    @SerialName("title")
    @JsonNames("summary", "subject", "label", "leave_type", "leaveType")
    val title: String = "",
    @SerialName("detail")
    @JsonNames("subtitle", "description", "details")
    val detail: String? = null,
    val reason: String? = null,
    @SerialName("requesterName")
    @JsonNames("requester_name", "employee_name", "employeeName", "person_name", "personName", "actor_name")
    val requesterName: String? = null,
    val number: String? = null,
    @SerialName("raisedAt")
    @JsonNames("raised_at", "created_at", "createdAt")
    val raisedAt: String = "",
    val mine: Boolean = false,
    @SerialName("isStale")
    @JsonNames("is_stale", "stale")
    val isStale: Boolean = false,
    @SerialName("beforeSummary")
    @JsonNames("before_summary")
    val beforeSummary: String? = null,
    @SerialName("afterSummary")
    @JsonNames("after_summary")
    val afterSummary: String? = null,
    @SerialName("requiresManualCheck")
    @JsonNames("requires_manual_check")
    val requiresManualCheck: Boolean = false,
    @SerialName("canDecide")
    @JsonNames("can_decide")
    val canDecide: Boolean = true,
    @SerialName("startDate")
    @JsonNames("start_date")
    val startDate: String? = null,
    @SerialName("endDate")
    @JsonNames("end_date")
    val endDate: String? = null,
    val workdays: Double? = null,
)

/**
 * Response payload for `GET /v1/approvals`.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class ApprovalsQueueResponse(
    val side: String = "employee",
    val items: List<ApprovalQueueItem> = emptyList(),
    val notices: List<String> = emptyList(),
    @SerialName("hasMore")
    @JsonNames("has_more")
    val hasMore: Boolean = false,
    @SerialName("pendingCount")
    @JsonNames("pending_count")
    val pendingCount: Int = 0,
)

/**
 * Canonical server `GET /v1/approvals` nested `request` object (leave or attendance correction).
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
internal data class ApprovalWireRequest(
    val id: String = "",
    @SerialName("employeeId")
    @JsonNames("employee_id")
    val employeeId: String? = null,
    @SerialName("employeeName")
    @JsonNames("employee_name")
    val employeeName: String? = null,
    @SerialName("leaveTypeName")
    @JsonNames("leave_type_name")
    val leaveTypeName: String? = null,
    @SerialName("startDate")
    @JsonNames("start_date")
    val startDate: String? = null,
    @SerialName("endDate")
    @JsonNames("end_date")
    val endDate: String? = null,
    val workdays: Double? = null,
    val date: String? = null,
    val time: String? = null,
    val kind: String? = null,
    val status: String? = null,
    val reason: String? = null,
    val question: String? = null,
    @SerialName("createdAt")
    @JsonNames("created_at")
    val createdAt: String = "",
    @SerialName("canDecide")
    @JsonNames("can_decide")
    val canDecide: Boolean? = null,
    @SerialName("needsWitness")
    @JsonNames("needs_witness")
    val needsWitness: Boolean = false,
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
internal data class ApprovalWireItem(
    val id: String = "",
    val kind: String = "",
    val request: ApprovalWireRequest? = null,
    val status: String = "pending",
    val bucket: String = "needs_you",
    @SerialName("title")
    @JsonNames("summary", "subject", "label", "leave_type", "leaveType")
    val title: String = "",
    @SerialName("detail")
    @JsonNames("subtitle", "description", "details")
    val detail: String? = null,
    val reason: String? = null,
    @SerialName("requesterName")
    @JsonNames("requester_name", "employee_name", "employeeName", "person_name", "personName", "actor_name")
    val requesterName: String? = null,
    val number: String? = null,
    @SerialName("raisedAt")
    @JsonNames("raised_at", "created_at", "createdAt")
    val raisedAt: String = "",
    val mine: Boolean = false,
    @SerialName("isStale")
    @JsonNames("is_stale", "stale")
    val isStale: Boolean = false,
    @SerialName("beforeSummary")
    @JsonNames("before_summary")
    val beforeSummary: String? = null,
    @SerialName("afterSummary")
    @JsonNames("after_summary")
    val afterSummary: String? = null,
    @SerialName("requiresManualCheck")
    @JsonNames("requires_manual_check")
    val requiresManualCheck: Boolean = false,
    @SerialName("canDecide")
    @JsonNames("can_decide")
    val canDecide: Boolean = true,
    @SerialName("startDate")
    @JsonNames("start_date")
    val startDate: String? = null,
    @SerialName("endDate")
    @JsonNames("end_date")
    val endDate: String? = null,
    val workdays: Double? = null,
) {
    fun toQueueItem(): ApprovalQueueItem {
        val nested = request ?: return ApprovalQueueItem(
            id = id,
            kind = kind,
            status = status,
            bucket = bucket,
            title = title,
            detail = detail,
            reason = reason,
            requesterName = requesterName,
            number = number,
            raisedAt = raisedAt,
            mine = mine,
            isStale = isStale,
            beforeSummary = beforeSummary,
            afterSummary = afterSummary,
            requiresManualCheck = requiresManualCheck,
            canDecide = canDecide,
        )

        val normalizedStatus = nested.status?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: "pending"
        val resolvedBucket = when (normalizedStatus) {
            "approved", "rejected", "declined", "cancelled", "canceled", "resolved" -> "resolved"
            else -> "needs_you"
        }

        val derivedTitle: String
        val derivedDetail: String?
        if (kind.equals("leave", ignoreCase = true)) {
            derivedTitle = nested.leaveTypeName?.trim()?.takeIf { it.isNotEmpty() } ?: "Leave"
            val range = when {
                !nested.startDate.isNullOrBlank() && !nested.endDate.isNullOrBlank() ->
                    if (nested.startDate == nested.endDate) nested.startDate else "${nested.startDate} – ${nested.endDate}"
                !nested.startDate.isNullOrBlank() -> nested.startDate
                else -> null
            }
            val daysText = nested.workdays?.let { w ->
                val formatted = if (w % 1.0 == 0.0) w.toInt().toString() else w.toString()
                "$formatted d"
            }
            derivedDetail = listOfNotNull(range, daysText).joinToString(" • ").ifBlank { null }
        } else if (kind.equals("attendance", ignoreCase = true)) {
            derivedTitle = when (nested.kind?.trim()?.lowercase()) {
                "in" -> "Check-in correction"
                "out" -> "Check-out correction"
                else -> "Attendance correction"
            }
            val dateTime = listOfNotNull(
                nested.date?.trim()?.takeIf { it.isNotEmpty() },
                nested.time?.trim()?.takeIf { it.isNotEmpty() },
            ).joinToString(" • ").ifBlank { null }
            derivedDetail = dateTime
        } else {
            derivedTitle = title
            derivedDetail = detail
        }

        return ApprovalQueueItem(
            id = nested.id.ifBlank { id },
            kind = kind,
            status = normalizedStatus,
            bucket = resolvedBucket,
            title = derivedTitle,
            detail = derivedDetail,
            reason = nested.reason?.trim()?.takeIf { it.isNotEmpty() } ?: reason,
            requesterName = nested.employeeName?.trim()?.takeIf { it.isNotEmpty() } ?: requesterName,
            number = number,
            raisedAt = nested.createdAt.ifBlank { raisedAt },
            mine = mine,
            isStale = isStale,
            beforeSummary = beforeSummary,
            afterSummary = afterSummary,
            requiresManualCheck = requiresManualCheck,
            canDecide = nested.canDecide ?: canDecide,
            startDate = nested.startDate ?: nested.date,
            endDate = nested.endDate ?: nested.startDate ?: nested.date,
            workdays = nested.workdays,
        )
    }
}

@Serializable
internal data class ApprovalsWireCounts(
    val total: Int = 0,
    val leave: Int = 0,
    val attendance: Int = 0,
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
internal data class ApprovalsWireResponse(
    val side: String? = null,
    val items: List<ApprovalWireItem> = emptyList(),
    val notices: List<String> = emptyList(),
    val counts: ApprovalsWireCounts? = null,
    @SerialName("hasMore")
    @JsonNames("has_more")
    val hasMore: Boolean = false,
    @SerialName("pendingCount")
    @JsonNames("pending_count")
    val pendingCount: Int? = null,
) {
    fun toQueueResponse(): ApprovalsQueueResponse {
        val mapped = items.map { it.toQueueItem() }
        val resolvedPending = counts?.total
            ?: pendingCount
            ?: mapped.count { it.bucket.equals("needs_you", ignoreCase = true) }
        val resolvedSide = side?.takeIf { it.isNotBlank() }
            ?: if (mapped.any { it.canDecide }) "hr" else "employee"
        return ApprovalsQueueResponse(
            side = resolvedSide,
            items = mapped,
            notices = notices,
            hasMore = hasMore,
            pendingCount = resolvedPending,
        )
    }
}

/**
 * Request body for `POST /v1/approvals/{kind}/{id}/decision`.
 */
@Serializable
data class ApprovalDecisionRequest(
    val decision: String,
    val note: String? = null,
)

/**
 * Response payload for `POST /v1/approvals/{kind}/{id}/decision`
 * and `POST /v1/approvals/{kind}/{id}/check`.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class ApprovalDecisionResponse(
    val id: String = "",
    val status: String = "",
    @SerialName("decidedAt")
    @JsonNames("decided_at")
    val decidedAt: String? = null,
)

/**
 * Request body for `POST /v1/approvals/{kind}/{id}/check`.
 */
@Serializable
data class ReceiptCheckRequest(
    val note: String? = null,
)
