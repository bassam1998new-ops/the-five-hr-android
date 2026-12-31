package space.thefive.hr.core.network

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNames

/**
 * Request body for `POST /v1/dina/stream` SSE chat streaming.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class DinaStreamRequest(
    val text: String,
    @SerialName("chatId")
    @JsonNames("chat_id")
    val chatId: String? = null,
    @SerialName("requestKey")
    @JsonNames("request_key")
    val requestKey: String,
    val locale: String,
)

/**
 * Proposed HR/payroll write returned by Dina, requiring explicit human confirmation (AI-001).
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class DinaProposal(
    val id: String,
    val kind: String = "dina",
    val title: String,
    @SerialName("beforeSummary")
    @JsonNames("before_summary")
    val beforeSummary: String? = null,
    @SerialName("afterSummary")
    @JsonNames("after_summary")
    val afterSummary: String? = null,
    @SerialName("isStale")
    @JsonNames("is_stale", "stale")
    val isStale: Boolean = false,
)

/**
 * Canonical strict wire body for `POST /v1/dina/stream` (`DinaStreamRequestSchema`).
 */
@Serializable
internal data class DinaStreamWireRequest(
    val prompt: String,
    val conversationId: String? = null,
    val locale: String? = null,
)

/**
 * JSON payload carried by individual SSE `data:` frames from `/v1/dina/stream`.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class DinaSseFrame(
    val type: String = "",
    val text: String? = null,
    @SerialName("chatId")
    @JsonNames("chat_id", "conversationId", "conversation_id")
    val chatId: String? = null,
    @SerialName("runId")
    @JsonNames("run_id")
    val runId: String? = null,
    val code: String? = null,
    val message: String? = null,
    val suggestions: List<String> = emptyList(),
    val proposal: DinaProposal? = null,
)

/**
 * Summary item in `GET /v1/dina/conversations`.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class DinaThreadSummary(
    val id: String,
    val title: String,
    @SerialName("updatedAt")
    @JsonNames("updated_at")
    val updatedAt: String = "",
    @SerialName("messageCount")
    @JsonNames("message_count")
    val messageCount: Int = 0,
)

/**
 * Response payload for `GET /v1/dina/conversations`.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class DinaThreadsResponse(
    @SerialName("threads")
    @JsonNames("items", "conversations")
    val threads: List<DinaThreadSummary> = emptyList(),
)

/**
 * Single persisted message inside `GET /v1/dina/conversations/{chatId}`.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class DinaThreadMessage(
    val id: String = "",
    val role: String,
    @SerialName("text")
    @JsonNames("content")
    val text: String = "",
    @SerialName("createdAt")
    @JsonNames("created_at")
    val createdAt: String = "",
    val proposal: DinaProposal? = null,
    val suggestions: List<String> = emptyList(),
)

/**
 * Thread detail payload for `GET /v1/dina/conversations/{chatId}`.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class DinaThreadDetailResponse(
    @SerialName("chatId")
    @JsonNames("chat_id", "id")
    val chatId: String,
    val title: String = "",
    val messages: List<DinaThreadMessage> = emptyList(),
)

/** Canonical wire wrapper for `GET /v1/dina/conversations/{id}` (`{ conversation, messages }`). */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
internal data class DinaConversationDetailWireResponse(
    val conversation: DinaThreadSummary? = null,
    @SerialName("chatId")
    @JsonNames("chat_id", "id")
    val chatId: String = "",
    val title: String = "",
    val messages: List<DinaThreadMessage> = emptyList(),
) {
    fun toThreadDetail(fallbackChatId: String): DinaThreadDetailResponse =
        DinaThreadDetailResponse(
            chatId = conversation?.id?.takeIf { it.isNotBlank() } ?: chatId.ifBlank { fallbackChatId },
            title = conversation?.title?.takeIf { it.isNotBlank() } ?: title,
            messages = messages,
        )
}

/** Canonical wire wrapper for `GET /v1/dina/memories`. */
@Serializable
internal data class DinaMemoriesListWireResponse(
    val memories: List<DinaMemoryItem> = emptyList(),
)

/**
 * Response payload for `POST /v1/dina/runs/{runId}/cancel` and `DELETE /v1/dina/memories/{memoryId}`.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class DinaCancelResponse(
    @JsonNames("canceled", "deleted", "ok")
    val cancelled: Boolean = true,
    @SerialName("runId")
    @JsonNames("run_id")
    val runId: String? = null,
)

/**
 * Single saved user memory returned inside [DinaPreferencesData].
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class DinaMemoryItem(
    val id: String,
    val content: String,
    @SerialName("updatedAt")
    @JsonNames("updated_at", "created_at", "createdAt")
    val updatedAt: String = "",
)

/**
 * Response payload for `GET /v1/dina/preferences`, `PATCH /v1/dina/preferences`,
 * and `POST /v1/dina/preferences/reset`.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class DinaPreferencesData(
    val language: String = "auto",
    @SerialName("typingSound")
    @JsonNames("typing_sound")
    val typingSound: Boolean = false,
    @SerialName("sendVibration")
    @JsonNames("send_vibration")
    val sendVibration: Boolean = false,
    @SerialName("memoryEnabled")
    @JsonNames("memory_enabled")
    val memoryEnabled: Boolean = true,
    @SerialName("creditsUsed")
    @JsonNames("credits_used")
    val creditsUsed: Int = 0,
    @SerialName("creditsLimit")
    @JsonNames("credits_limit")
    val creditsLimit: Int = 0,
    val memories: List<DinaMemoryItem> = emptyList(),
    val permissions: List<String> = emptyList(),
    val version: Int = 1,
)

/**
 * Request body for `PATCH /v1/dina/preferences` with compare-and-set [expectedVersion].
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class UpdateDinaPreferencesRequest(
    val language: String? = null,
    @SerialName("typingSound")
    @JsonNames("typing_sound")
    val typingSound: Boolean? = null,
    @SerialName("sendVibration")
    @JsonNames("send_vibration")
    val sendVibration: Boolean? = null,
    @SerialName("memoryEnabled")
    @JsonNames("memory_enabled")
    val memoryEnabled: Boolean? = null,
    @SerialName("expectedVersion")
    @JsonNames("expected_version")
    val expectedVersion: Int? = null,
)

/** Staging `GET /v1/dina/limits` (`packages/contracts/src/dina.ts`). */
@Serializable
data class DinaLimitsData(
    val day: String = "",
    val period: String = "",
    val dailyUsed: Int = 0,
    val dailyLimit: Int? = null,
    val dailyRemaining: Int? = null,
    val monthlyCreditsUsed: Int = 0,
    val monthlyCreditsLimit: Int? = null,
    val monthlyCreditsRemaining: Int? = null,
    val isDailyLimitReached: Boolean = false,
    val isMonthlyLimitReached: Boolean = false,
)

/** Staging `GET /v1/dina/automations`. */
@Serializable
data class DinaAutomationItem(
    val id: String = "",
    val name: String = "",
    val workflowKey: String = "",
    val state: String = "active",
    val triggerKind: String = "",
    val lastRunAt: String? = null,
    val lastRunStatus: String? = null,
    val nextRunAt: String? = null,
    val canPause: Boolean = false,
)

@Serializable
data class DinaAutomationsResponse(
    val automations: List<DinaAutomationItem> = emptyList(),
    val canManage: Boolean = false,
)

@Serializable
data class DinaAutomationActionRequest(
    val action: String,
)

@Serializable
data class DinaAutomationActionResponse(
    val id: String = "",
    val action: String = "",
    val state: String = "",
    val runId: String? = null,
)

/** Staging `GET /v1/dina/artifacts`. */
@Serializable
data class DinaArtifactItem(
    val id: String = "",
    val name: String = "",
    val mimeType: String = "",
    val byteSize: Long = 0L,
    val mediaKind: String = "",
    val state: String = "",
    val createdAt: String = "",
)

@Serializable
data class DinaArtifactsResponse(
    val artifacts: List<DinaArtifactItem> = emptyList(),
)

@Serializable
data class DinaArtifactDownloadResponse(
    val id: String = "",
    val downloadUrl: String = "",
    val expiresInSeconds: Int = 60,
    val name: String = "",
    val mimeType: String = "",
)
