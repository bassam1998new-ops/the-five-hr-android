package space.thefive.hr.core.network

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.header
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import kotlinx.coroutines.CancellationException
import java.io.Closeable
import java.net.URI
import java.util.UUID

/**
 * Shared client for direct-to-storage uploads:
 * 1. Requests a short-lived signed upload URL via `POST /v1/uploads/sign`.
 * 2. Strictly validates that `uploadUrl` is a valid `https://` URI with a host and `storagePath` is non-blank.
 * 3. Streams raw bytes directly via HTTP `PUT` to the storage host with redirects disabled and
 *    without forwarding session `Authorization` or `X-Workplace-Id` headers.
 */
class SignedUploadClient(
    private val apiClient: ApiV1Client,
    engine: HttpClientEngine = OkHttp.create(),
    private val idempotencyKeyProvider: () -> String = { UUID.randomUUID().toString() },
) : Closeable {

    private val storageClient = HttpClient(engine) {
        followRedirects = false
        install(HttpTimeout) {
            connectTimeoutMillis = 10_000
            requestTimeoutMillis = 60_000
            socketTimeoutMillis = 30_000
        }
    }

    suspend fun upload(
        purpose: String,
        fileName: String,
        contentType: String,
        bytes: ByteArray,
        idempotencyKey: String? = null,
        candidateId: String? = null,
        employeeId: String? = null,
        requestKey: String? = null,
    ): ApiResult<CompletedUpload> {
        val resolvedKey = idempotencyKey?.trim()?.takeIf { it.isNotEmpty() }
            ?: idempotencyKeyProvider()
        val signResult = apiClient.requestSignedUpload(
            request = SignUploadRequest(
                purpose = purpose,
                fileName = fileName,
                contentType = contentType,
                sizeBytes = bytes.size.toLong(),
                candidateId = candidateId,
                employeeId = employeeId,
                requestKey = requestKey,
            ),
            idempotencyKey = resolvedKey,
        )
        val signed = when (signResult) {
            is ApiResult.Success -> signResult.data
            is ApiResult.Failure -> return signResult
            is ApiResult.NetworkError -> return signResult
        }
        val signRequestId = signResult.requestId

        val uploadUrl = signed.uploadUrl.trim()
        val parsedUri = runCatching { URI(uploadUrl) }.getOrNull()
        if (parsedUri == null ||
            !parsedUri.scheme.equals("https", ignoreCase = true) ||
            parsedUri.host.isNullOrBlank()
        ) {
            return ApiResult.Failure(
                code = CODE_UNSAFE_UPLOAD_URL,
                message = "Upload URL must be a valid HTTPS URL",
                requestId = signRequestId,
                statusCode = 0,
            )
        }

        val storagePath = signed.storagePath.trim()
        if (storagePath.isEmpty()) {
            return ApiResult.Failure(
                code = CODE_INVALID_UPLOAD_RESPONSE,
                message = "Upload sign response missing storagePath",
                requestId = signRequestId,
                statusCode = signResult.statusCode,
            )
        }

        val parsedContentType = runCatching { ContentType.parse(contentType) }
            .getOrDefault(ContentType.Application.OctetStream)

        val putResponse: HttpResponse = try {
            storageClient.put(uploadUrl) {
                signed.headers.forEach { (rawKey, value) ->
                    val key = rawKey.trim()
                    if (
                        key.isNotEmpty() &&
                        !key.equals(HttpHeaders.Authorization, ignoreCase = true) &&
                        !key.equals(ApiV1Client.HEADER_WORKPLACE_ID, ignoreCase = true) &&
                        !key.equals(HttpHeaders.ContentType, ignoreCase = true)
                    ) {
                        header(key, value)
                    }
                }
                contentType(parsedContentType)
                setBody(bytes)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            return ApiResult.NetworkError(
                message = t.message ?: "storage_upload_network_error",
                requestId = signRequestId,
                cause = t,
            )
        }

        val statusCode = putResponse.status.value
        return if (statusCode in 200..299) {
            ApiResult.Success(
                data = CompletedUpload(
                    storagePath = storagePath,
                    requestId = signRequestId,
                ),
                requestId = signRequestId,
                statusCode = statusCode,
            )
        } else {
            ApiResult.Failure(
                code = CODE_STORAGE_UPLOAD_FAILED,
                message = "Storage upload failed ($statusCode)",
                requestId = signRequestId,
                statusCode = statusCode,
            )
        }
    }

    override fun close() {
        storageClient.close()
    }

    companion object {
        const val CODE_UNSAFE_UPLOAD_URL = "unsafe_upload_url"
        const val CODE_INVALID_UPLOAD_RESPONSE = "invalid_upload_response"
        const val CODE_STORAGE_UPLOAD_FAILED = "storage_upload_failed"
    }
}
