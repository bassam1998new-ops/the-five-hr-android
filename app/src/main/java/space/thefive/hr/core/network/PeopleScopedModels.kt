package space.thefive.hr.core.network

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import java.util.UUID
import java.net.URI
import java.time.LocalDate

/** Client correlation only; never an authorization decision. The API still checks every request. */
internal data class PeopleActorIdentity(
    val userId: String,
    val sessionId: String,
    val workplaceId: String,
)

internal class PeopleActorScope(
    val identity: PeopleActorIdentity,
    internal val credentialDigest: String,
)

internal fun canonicalPeopleUuid(value: String?): String? =
    value?.let { raw ->
        runCatching { UUID.fromString(raw) }.getOrNull()?.toString()
            ?.takeIf { it == raw.lowercase() }
    }

@Serializable
internal data class PeopleSessionIdentity(
    @SerialName("user_id") val userId: String,
    @SerialName("session_id") val sessionId: String,
    @SerialName("org_id") val orgId: String,
)

@Serializable
internal data class PeopleDirectoryItem(
    val id: String,
    val personId: String,
    val name: String,
    val title: String?,
    val department: String?,
    val branch: String?,
    val status: String,
    val startDate: String?,
) {
    fun toSummary() = PersonSummary(
        id = id, fullName = name, jobTitle = title, department = department, status = status,
    )
}

@Serializable
internal data class PeopleDirectorySnapshot(val items: List<PeopleDirectoryItem>, val total: Int)

@Serializable
internal data class PeopleOptionsSnapshot(
    val departments: List<String>,
    val branches: List<String>,
    val canAdd: Boolean,
    val canInvite: Boolean,
)

/**
 * Exact, complete endpoint-specific GET /v1/people/{id} source.
 * Every nullable field is required to be present; a missing field cannot become
 * a destructive null in the subsequent details write. Never parse edit facts
 * through the permissive list/presentation DTO.
 */
@Serializable
internal data class PersonEditSource(
    val id: String,
    val personId: String,
    val name: String,
    val email: String?,
    val phone: String?,
    val title: String?,
    val department: String?,
    val branch: String?,
    val code: String?,
    val status: String,
    val startDate: String?,
    val endDate: String?,
    val managerId: String?,
    val managerName: String?,
    val canEdit: Boolean,
    val birthDate: String?,
    val nationalId: String?,
) {
    fun toDetail() = PersonDetail(
        id = id, fullName = name, jobTitle = title, department = department, status = status,
        email = email, phone = phone, employeeCode = code, managerName = managerName,
        hireDate = startDate, nationalId = nationalId, branch = branch,
        birthDate = birthDate, canEdit = canEdit,
    )

    fun visible() = PersonVisibleFields(name, title, department, phone).normalized()

    fun validFor(employeeId: String, expectedPersonId: String): Boolean =
        canonicalPeopleUuid(id) == canonicalPeopleUuid(employeeId) &&
            canonicalPeopleUuid(personId) == canonicalPeopleUuid(expectedPersonId) &&
            canonicalPeopleUuid(id) != null && canonicalPeopleUuid(this.personId) != null &&
            name.isNotBlank() && status.isNotBlank() &&
            (managerId == null || canonicalPeopleUuid(managerId) != null) &&
            listOf(startDate, birthDate).all { it == null || runCatching { LocalDate.parse(it).toString() == it }.getOrDefault(false) }
}

internal data class PersonVisibleFields(
    val name: String,
    val title: String?,
    val department: String?,
    val phone: String?,
) {
    fun normalized() = PersonVisibleFields(
        name.trim(), title?.trim()?.ifEmpty { null }, department?.trim()?.ifEmpty { null },
        phone?.trim()?.ifEmpty { null },
    )
}

/** Changed visible fields are explicit user intent, never copied from a stale form. */
internal data class PersonEditIntent(
    val original: PersonVisibleFields,
    val wanted: PersonVisibleFields,
) {
    private fun conflict(before: String?, desired: String?, latest: String?): Boolean =
        before != desired && latest != before && latest != desired

    fun isConfirmedBy(latest: PersonEditSource): Boolean {
        val after = latest.visible()
        return (original.name == wanted.name || after.name == wanted.name) &&
            (original.title == wanted.title || after.title == wanted.title) &&
            (original.department == wanted.department || after.department == wanted.department) &&
            (original.phone == wanted.phone || after.phone == wanted.phone)
    }

    /** Null: a genuinely conflicting visible edit. Empty: intent already matches the server. */
    fun merge(latest: PersonEditSource): JsonObject? {
        val now = latest.visible()
        if (conflict(original.name, wanted.name, now.name) ||
            conflict(original.title, wanted.title, now.title) ||
            conflict(original.department, wanted.department, now.department) ||
            conflict(original.phone, wanted.phone, now.phone)
        ) return null
        if (isConfirmedBy(latest)) return JsonObject(emptyMap())
        return buildJsonObject {
            put("name", JsonPrimitive(if (original.name != wanted.name) wanted.name else latest.name))
            put("managerId", latest.managerId?.let { JsonPrimitive(it) } ?: JsonNull)
            put("startDate", latest.startDate?.let { JsonPrimitive(it) } ?: JsonNull)
            put("birthDate", latest.birthDate?.let { JsonPrimitive(it) } ?: JsonNull)
            if (original.title != wanted.title && now.title != wanted.title) {
                put("position", wanted.title?.let { JsonPrimitive(it) } ?: JsonNull)
            }
            if (original.department != wanted.department && now.department != wanted.department) {
                put("department", wanted.department?.let { JsonPrimitive(it) } ?: JsonNull)
            }
            if (original.phone != wanted.phone && now.phone != wanted.phone) {
                put("phone", wanted.phone?.let { JsonPrimitive(it) } ?: JsonNull)
            }
        }
    }
}

@Serializable
internal data class PeopleCreateReceipt(val id: String, val orgId: String)

@Serializable
internal data class PeopleDetailsReceipt(val orgId: String, val updated: Boolean)


@Serializable
internal data class PeopleSignInCapabilities(
    val invite: Boolean,
    val resetSignIn: Boolean,
    val removeAccess: Boolean,
)

@Serializable
internal data class PeopleSignInSnapshot(
    val orgId: String,
    val employeeId: String,
    val status: String,
    val can: PeopleSignInCapabilities,
) {
    fun toPresentation() = PersonSignInStatusResponse(
        orgId = orgId, employeeId = employeeId, status = status,
        can = PersonSignInCapabilities(can.invite, can.resetSignIn, can.removeAccess),
    )
}

/** Exact API document row; the server does not return employeeName, scope, or file size. */
@Serializable
internal data class PeopleDocumentRow(
    val id: String,
    val employeeId: String,
    val title: String,
    val category: String,
    val issuedAt: String?,
    val expiresAt: String?,
    val createdAt: String?,
) {
    fun validFor(expectedEmployeeId: String?): Boolean =
        canonicalPeopleUuid(id) != null && canonicalPeopleUuid(employeeId) != null &&
            title.isNotBlank() && category.isNotBlank() &&
            (expectedEmployeeId == null || canonicalPeopleUuid(employeeId) == canonicalPeopleUuid(expectedEmployeeId))

    fun toPresentation() = DocumentItem(
        id = id, employeeId = employeeId, title = title, category = category, uploadedAt = createdAt,
    )
}

@Serializable
internal data class PeopleDocumentSnapshot(val items: List<PeopleDocumentRow>)

@Serializable
internal data class PeopleDocumentDownloadReceipt(
    val signedUrl: String,
    val expiresInSeconds: Long,
    val filename: String,
) {
    override fun toString() = "PeopleDocumentDownloadReceipt(redacted)"
}

@Serializable
internal data class PeopleInviteReceipt(val orgId: String, val link: String? = null, val email: String? = null) {
    override fun toString() = "PeopleInviteReceipt(redacted)"
}

@Serializable
internal data class PeopleResetReceipt(val orgId: String, val sent: Boolean)

@Serializable
internal data class PeopleRemoveReceipt(val orgId: String, val removed: Boolean)

internal fun isPeopleSecretHttps(value: String?): Boolean {
    if (value.isNullOrBlank()) return false
    val uri = runCatching { URI(value) }.getOrNull() ?: return false
    return uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank() && uri.userInfo == null
}

/** Never infer identity from names (including nullable localized names). */
internal fun documentBelongsToEmployee(document: DocumentItem, employeeId: String): Boolean =
    canonicalPeopleUuid(employeeId)?.let { it == canonicalPeopleUuid(document.employeeId) } == true
