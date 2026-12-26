package space.thefive.hr.core.network

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNames

/**
 * Summary row for an employee returned by `GET /v1/people`.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class PersonSummary(
    val id: String = "",
    @SerialName("fullName")
    @JsonNames("full_name", "name")
    val fullName: String = "",
    @SerialName("fullNameAr")
    @JsonNames("full_name_ar", "name_ar")
    val fullNameAr: String? = null,
    @SerialName("jobTitle")
    @JsonNames("job_title", "title")
    val jobTitle: String? = null,
    val department: String? = null,
    val status: String = "active",
    val email: String? = null,
    val phone: String? = null,
    @SerialName("employeeCode")
    @JsonNames("employee_code", "code")
    val employeeCode: String? = null,
)

/**
 * Response payload for `GET /v1/people?q=...&status=...`.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class PeopleListResponse(
    val items: List<PersonSummary> = emptyList(),
    @SerialName("totalCount")
    @JsonNames("total_count", "total")
    val totalCount: Int? = null,
    @SerialName("canEdit")
    @JsonNames("can_edit")
    val canEdit: Boolean = false,
    @SerialName("accessDenied")
    @JsonNames("access_denied")
    val accessDenied: Boolean? = null,
    @SerialName("grantorCount")
    @JsonNames("grantor_count")
    val grantorCount: Int? = null,
)

/**
 * Detailed employee record returned by `GET /v1/people/{id}` and `PATCH /v1/people/{id}`.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class PersonDetail(
    val id: String = "",
    @SerialName("fullName")
    @JsonNames("full_name", "name")
    val fullName: String = "",
    @SerialName("fullNameAr")
    @JsonNames("full_name_ar", "name_ar")
    val fullNameAr: String? = null,
    @SerialName("jobTitle")
    @JsonNames("job_title", "title")
    val jobTitle: String? = null,
    val department: String? = null,
    val status: String = "active",
    val email: String? = null,
    val phone: String? = null,
    @SerialName("employeeCode")
    @JsonNames("employee_code", "code")
    val employeeCode: String? = null,
    @SerialName("managerName")
    @JsonNames("manager_name")
    val managerName: String? = null,
    @SerialName("hireDate")
    @JsonNames("hire_date", "start_date")
    val hireDate: String? = null,
    @SerialName("canEdit")
    @JsonNames("can_edit")
    val canEdit: Boolean = false,
)

/**
 * Request body for HR profile updates via `PATCH /v1/people/{id}`.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class UpdatePersonRequest(
    @SerialName("fullName")
    @JsonNames("full_name")
    val fullName: String? = null,
    @SerialName("jobTitle")
    @JsonNames("job_title")
    val jobTitle: String? = null,
    val department: String? = null,
    val phone: String? = null,
    val status: String? = null,
)

/**
 * Single document record returned by `GET /v1/documents`.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class DocumentItem(
    val id: String = "",
    val title: String = "",
    @SerialName("fileName")
    @JsonNames("file_name")
    val fileName: String = "",
    val category: String = "general",
    val scope: String = "company",
    @SerialName("employeeId")
    @JsonNames("employee_id")
    val employeeId: String? = null,
    @SerialName("employeeName")
    @JsonNames("employee_name")
    val employeeName: String? = null,
    @SerialName("mimeType")
    @JsonNames("mime_type")
    val mimeType: String? = null,
    @SerialName("sizeBytes")
    @JsonNames("size_bytes")
    val sizeBytes: Long = 0L,
    @SerialName("uploadedAt")
    @JsonNames("uploaded_at", "created_at")
    val uploadedAt: String? = null,
)

/**
 * Response payload for `GET /v1/documents?scope=...&employeeId=...`.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class DocumentsListResponse(
    val items: List<DocumentItem> = emptyList(),
    @SerialName("canUpload")
    @JsonNames("can_upload")
    val canUpload: Boolean = false,
    @SerialName("accessDenied")
    @JsonNames("access_denied")
    val accessDenied: Boolean? = null,
    @SerialName("grantorCount")
    @JsonNames("grantor_count")
    val grantorCount: Int? = null,
)

/**
 * Request payload to register a document metadata record after signed upload
 * via `POST /v1/documents`.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class RegisterDocumentRequest(
    val title: String,
    @SerialName("fileName")
    @JsonNames("file_name")
    val fileName: String,
    val category: String = "general",
    val scope: String = "company",
    @SerialName("employeeId")
    @JsonNames("employee_id")
    val employeeId: String? = null,
    @SerialName("storageKey")
    @JsonNames("storage_key")
    val storageKey: String,
    @SerialName("mimeType")
    @JsonNames("mime_type")
    val mimeType: String? = null,
    @SerialName("sizeBytes")
    @JsonNames("size_bytes")
    val sizeBytes: Long = 0L,
)

/**
 * Short-lived signed URL response for `GET /v1/documents/{id}/download`.
 * Never persisted to disk or shared cache.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class DocumentDownloadResponse(
    @SerialName("url")
    @JsonNames("signed_url", "signedUrl", "download_url", "downloadUrl")
    val url: String = "",
    @SerialName("expiresInSeconds")
    @JsonNames("expires_in_seconds", "expiresIn")
    val expiresInSeconds: Int? = null,
)

/**
 * Allows only HTTPS URLs for short-lived signed document downloads.
 */
fun isSafeDownloadUrl(url: String?): Boolean {
    val trimmed = url?.trim().orEmpty()
    return trimmed.startsWith("https://", ignoreCase = true) && trimmed.length > "https://".length
}
