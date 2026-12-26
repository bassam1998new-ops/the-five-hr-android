package space.thefive.hr.core.network

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNames

/**
 * Standard `/v1` API envelope decoded across all standalone API calls.
 * Supports both canonical camelCase (`meta.requestId`, `error.requestId`,
 * `error.fieldErrors`, `meta.serverTime`) and snake_case fallback fields.
 */
@Serializable
data class ApiEnvelope<T>(
    val ok: Boolean,
    val data: T? = null,
    val error: ApiError? = null,
    val meta: ApiMeta? = null,
    @SerialName("request_id")
    val requestId: String? = null,
) {
    fun resolvedRequestId(fallback: String): String =
        requestId ?: meta?.requestId ?: error?.requestId ?: fallback
}

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class ApiError(
    val code: String = "unknown_error",
    val message: String = "",
    @SerialName("requestId")
    @JsonNames("request_id")
    val requestId: String? = null,
    @SerialName("fieldErrors")
    @JsonNames("field_errors")
    val fieldErrors: Map<String, String> = emptyMap(),
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class ApiMeta(
    @SerialName("requestId")
    @JsonNames("request_id")
    val requestId: String? = null,
    @SerialName("serverTime")
    @JsonNames("server_time")
    val serverTime: String? = null,
)

@Serializable
data class HealthLiveData(
    val status: String = "ok",
    val service: String? = null,
    val version: String? = null,
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class SessionInfoData(
    val authenticated: Boolean = false,
    @SerialName("user_id")
    @JsonNames("userId")
    val userId: String? = null,
    val email: String? = null,
    @SerialName("session_id")
    @JsonNames("sessionId")
    val sessionId: String? = null,
    val aal: String? = null,
    @SerialName("org_id")
    @JsonNames("orgId")
    val orgId: String? = null,
    @SerialName("org_name")
    @JsonNames("orgName")
    val orgName: String? = null,
    val lifecycle: String? = null,
    @SerialName("person_id")
    @JsonNames("personId")
    val personId: String? = null,
    @SerialName("workplace_id")
    @JsonNames("workplaceId")
    val workplaceId: String? = null,
    val locale: String? = null,
)

sealed interface ApiResult<out T> {
    data class Success<T>(
        val data: T,
        val requestId: String,
        val statusCode: Int,
    ) : ApiResult<T>

    data class Failure(
        val code: String,
        val message: String,
        val requestId: String,
        val statusCode: Int,
        val fieldErrors: Map<String, String> = emptyMap(),
        val retryAfterSeconds: Int? = null,
    ) : ApiResult<Nothing>

    data class NetworkError(
        val message: String,
        val requestId: String,
        val cause: Throwable? = null,
    ) : ApiResult<Nothing>
}
