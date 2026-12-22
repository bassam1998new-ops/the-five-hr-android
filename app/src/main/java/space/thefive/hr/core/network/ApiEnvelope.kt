package space.thefive.hr.core.network

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Standard `/v1` API envelope decoded across all standalone API calls.
 * Supports both `request_id` (snake_case top-level) and `meta.requestId` / `error.requestId`.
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

@Serializable
data class ApiError(
    val code: String = "unknown_error",
    val message: String = "",
    @SerialName("request_id")
    val requestId: String? = null,
    @SerialName("field_errors")
    val fieldErrors: Map<String, String> = emptyMap(),
)

@Serializable
data class ApiMeta(
    @SerialName("request_id")
    val requestId: String? = null,
    @SerialName("server_time")
    val serverTime: String? = null,
)

@Serializable
data class HealthLiveData(
    val status: String = "ok",
    val service: String? = null,
    val version: String? = null,
)

@Serializable
data class SessionInfoData(
    val authenticated: Boolean = false,
    @SerialName("user_id")
    val userId: String? = null,
    @SerialName("workplace_id")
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
    ) : ApiResult<Nothing>

    data class NetworkError(
        val message: String,
        val requestId: String,
        val cause: Throwable? = null,
    ) : ApiResult<Nothing>
}
