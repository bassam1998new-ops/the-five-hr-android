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
