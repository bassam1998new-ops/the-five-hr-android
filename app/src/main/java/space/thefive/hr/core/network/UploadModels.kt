package space.thefive.hr.core.network

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNames

/**
 * Request body for `POST /v1/uploads/sign` to obtain a short-lived signed storage upload URL.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class SignUploadRequest(
    val purpose: String,
    @SerialName("filename")
    @JsonNames("fileName", "file_name")
    val fileName: String,
    @SerialName("contentType")
    @JsonNames("content_type", "mimeType", "mime_type")
    val contentType: String,
    @SerialName("byteSize")
    @JsonNames("sizeBytes", "size_bytes")
    val sizeBytes: Long,
    @SerialName("candidateId")
    @JsonNames("candidate_id")
    val candidateId: String? = null,
    @SerialName("employeeId")
    @JsonNames("employee_id")
    val employeeId: String? = null,
    @SerialName("requestKey")
    @JsonNames("request_key")
    val requestKey: String? = null,
)

/**
 * Response payload from `POST /v1/uploads/sign` describing the direct storage PUT target.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class SignUploadResponse(
    @SerialName("uploadUrl")
    @JsonNames("upload_url", "signedUrl", "signed_url")
    val uploadUrl: String,
    @SerialName("storagePath")
    @JsonNames("storage_path", "storageKey", "storage_key")
    val storagePath: String,
    val headers: Map<String, String> = emptyMap(),
    @SerialName("expiresAt")
    @JsonNames("expires_at")
    val expiresAt: String? = null,
)

/**
 * Result returned after bytes have been successfully uploaded directly to storage.
 */
@Serializable
data class CompletedUpload(
    val storagePath: String,
    val requestId: String,
)
