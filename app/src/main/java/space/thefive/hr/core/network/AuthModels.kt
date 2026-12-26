package space.thefive.hr.core.network

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNames

/**
 * Request/response models for the standalone `/v1` authentication, MFA, terms,
 * and account deletion endpoints.
 */

@Serializable
data class SignInRequest(
    val email: String,
    val password: String,
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class SignInResponse(
    @SerialName("accessToken")
    @JsonNames("access_token")
    val accessToken: String,
    @SerialName("refreshToken")
    @JsonNames("refresh_token")
    val refreshToken: String,
    @SerialName("expiresIn")
    @JsonNames("expires_in")
    val expiresIn: Long = 3600L,
    @SerialName("userId")
    @JsonNames("user_id")
    val userId: String? = null,
    val email: String? = null,
    @SerialName("workplaceId")
    @JsonNames("workplace_id")
    val workplaceId: String? = null,
    @SerialName("orgId")
    @JsonNames("org_id")
    val orgId: String? = null,
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class RefreshRequest(
    @SerialName("refreshToken")
    @JsonNames("refresh_token")
    val refreshToken: String,
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class RefreshResponse(
    @SerialName("accessToken")
    @JsonNames("access_token")
    val accessToken: String,
    @SerialName("refreshToken")
    @JsonNames("refresh_token")
    val refreshToken: String,
    @SerialName("expiresIn")
    @JsonNames("expires_in")
    val expiresIn: Long = 3600L,
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class SignOutResponse(
    @SerialName("signedOut")
    @JsonNames("signed_out")
    val signedOut: Boolean = true,
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class SignUpRequest(
    val email: String,
    val password: String,
    @SerialName("fullName")
    @JsonNames("full_name")
    val fullName: String,
    @SerialName("companyName")
    @JsonNames("company_name")
    val companyName: String,
    @SerialName("acceptTerms")
    @JsonNames("accept_terms")
    val acceptTerms: Boolean,
)

@Serializable
data class SignUpResponse(
    val status: String = "verification_sent",
    val email: String? = null,
)

@Serializable
data class PasswordResetRequest(
    val email: String,
)

@Serializable
data class PasswordResetResponse(
    val sent: Boolean = true,
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class MfaFactorItem(
    val id: String,
    @SerialName("friendlyName")
    @JsonNames("friendly_name")
    val friendlyName: String? = null,
    @SerialName("factorType")
    @JsonNames("factor_type")
    val factorType: String = "totp",
    val status: String = "verified",
)

@Serializable
data class MfaFactorsResponse(
    val factors: List<MfaFactorItem> = emptyList(),
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class MfaVerifyRequest(
    @SerialName("factorId")
    @JsonNames("factor_id")
    val factorId: String,
    val code: String,
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class MfaVerifyResponse(
    @SerialName("accessToken")
    @JsonNames("access_token")
    val accessToken: String,
    @SerialName("refreshToken")
    @JsonNames("refresh_token")
    val refreshToken: String,
    @SerialName("expiresIn")
    @JsonNames("expires_in")
    val expiresIn: Long = 3600L,
    val aal: String? = null,
)

@Serializable
data class TermsAcceptRequest(
    val version: String,
)

@Serializable
data class TermsAcceptResponse(
    val accepted: Boolean = true,
    val version: String? = null,
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class AccountDeletionState(
    @SerialName("orgId")
    @JsonNames("org_id")
    val orgId: String? = null,
    val workspace: String? = null,
    val lifecycle: String? = null,
    @SerialName("canDelete")
    @JsonNames("can_delete")
    val canDelete: Boolean = false,
    val blocked: String? = null,
    val confirmation: String = "DELETE",
    val removes: List<String> = emptyList(),
    val keeps: List<String> = emptyList(),
)

@Serializable
data class AccountDeletionConfirmRequest(
    val confirm: String,
)

@Serializable
data class AccountDeletionConfirmResponse(
    val deleted: Boolean = false,
    val removes: List<String> = emptyList(),
    val keeps: List<String> = emptyList(),
)
