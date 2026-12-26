package space.thefive.hr.core.auth

import space.thefive.hr.core.network.AccountDeletionConfirmRequest
import space.thefive.hr.core.network.AccountDeletionConfirmResponse
import space.thefive.hr.core.network.AccountDeletionState
import space.thefive.hr.core.network.ApiResult
import space.thefive.hr.core.network.ApiV1Client
import space.thefive.hr.core.network.MfaFactorsResponse
import space.thefive.hr.core.network.MfaVerifyRequest
import space.thefive.hr.core.network.MfaVerifyResponse
import space.thefive.hr.core.network.PasswordResetRequest
import space.thefive.hr.core.network.PasswordResetResponse
import space.thefive.hr.core.network.RefreshRequest
import space.thefive.hr.core.network.SessionInfoData
import space.thefive.hr.core.network.SignInRequest
import space.thefive.hr.core.network.SignInResponse
import space.thefive.hr.core.network.SignOutResponse
import space.thefive.hr.core.network.SignUpRequest
import space.thefive.hr.core.network.SignUpResponse
import space.thefive.hr.core.network.TermsAcceptRequest
import space.thefive.hr.core.network.TermsAcceptResponse
import java.util.UUID

/**
 * Single repository owning `/v1` authentication, MFA, Terms acceptance, and account deletion flows.
 *
 * All token storage and rotation delegates strictly to [AuthTokenOwner] so there is never a
 * second token store or refresh Mutex competing with the legacy session bridge.
 */
class AuthRepository(
    private val apiClient: ApiV1Client,
    private val tokenOwner: AuthTokenOwner,
    private val idempotencyKeyProvider: () -> String = { UUID.randomUUID().toString() },
) {
    /** Returns the current in-memory access token without blocking. */
    fun hasActiveAccessToken(): Boolean = !tokenOwner.accessToken().isNullOrBlank()

    suspend fun signIn(
        email: String,
        password: String,
        persistRefresh: Boolean = true,
    ): ApiResult<SignInResponse> {
        val result = apiClient.signIn(
            SignInRequest(email = email.trim(), password = password),
        )
        if (result is ApiResult.Success) {
            tokenOwner.setSessionTokens(
                access = result.data.accessToken,
                refresh = result.data.refreshToken,
                persistRefresh = persistRefresh,
            )
            val verifiedWorkplaceId = firstNonBlank(result.data.workplaceId, result.data.orgId)
            if (verifiedWorkplaceId != null) {
                tokenOwner.setWorkplaceId(verifiedWorkplaceId)
            }
        }
        return result
    }

    suspend fun fetchSession(): ApiResult<SessionInfoData> {
        val result = apiClient.fetchSession()
        if (result is ApiResult.Success) {
            val verifiedWorkplaceId = firstNonBlank(result.data.workplaceId, result.data.orgId)
            if (verifiedWorkplaceId != null) {
                tokenOwner.setWorkplaceId(verifiedWorkplaceId)
            }
        }
        return result
    }

    private fun firstNonBlank(vararg values: String?): String? =
        values.firstNotNullOfOrNull { it?.trim()?.takeIf { s -> s.isNotEmpty() } }

    suspend fun refreshSession(persistRefresh: Boolean = true): String =
        tokenOwner.refreshSingleFlight(
            staleAccessToken = tokenOwner.accessToken(),
            persistRefresh = persistRefresh,
        ) { currentRefresh ->
            when (val result = apiClient.refreshToken(RefreshRequest(refreshToken = currentRefresh))) {
                is ApiResult.Success -> result.data.accessToken to result.data.refreshToken
                is ApiResult.Failure -> error("refresh_failed:${result.code}")
                is ApiResult.NetworkError -> error("refresh_network_error")
            }
        }

    suspend fun signOut(): ApiResult<SignOutResponse> {
        val result = if (hasActiveAccessToken()) {
            apiClient.signOut()
        } else {
            ApiResult.Success(
                data = SignOutResponse(signedOut = true),
                requestId = "local",
                statusCode = 200,
            )
        }
        tokenOwner.clearSessionTokens()
        return result
    }

    suspend fun signUp(
        fullName: String,
        companyName: String,
        email: String,
        password: String,
        acceptTerms: Boolean,
        idempotencyKey: String? = null,
    ): ApiResult<SignUpResponse> = apiClient.signUp(
        request = SignUpRequest(
            email = email.trim(),
            password = password,
            fullName = fullName.trim(),
            companyName = companyName.trim(),
            acceptTerms = acceptTerms,
        ),
        idempotencyKey = idempotencyKey ?: idempotencyKeyProvider(),
    )

    suspend fun requestPasswordReset(email: String): ApiResult<PasswordResetResponse> =
        apiClient.requestPasswordReset(PasswordResetRequest(email = email.trim()))

    suspend fun listMfaFactors(): ApiResult<MfaFactorsResponse> = apiClient.listMfaFactors()

    suspend fun verifyMfa(
        factorId: String,
        code: String,
        persistRefresh: Boolean = true,
    ): ApiResult<MfaVerifyResponse> {
        val result = apiClient.verifyMfa(
            MfaVerifyRequest(factorId = factorId, code = code),
        )
        if (result is ApiResult.Success) {
            tokenOwner.setSessionTokens(
                access = result.data.accessToken,
                refresh = result.data.refreshToken,
                persistRefresh = persistRefresh,
            )
        }
        return result
    }

    suspend fun acceptTerms(version: String): ApiResult<TermsAcceptResponse> =
        apiClient.acceptTerms(TermsAcceptRequest(version = version))

    suspend fun fetchAccountDeletionState(): ApiResult<AccountDeletionState> =
        apiClient.fetchAccountDeletionState()

    suspend fun confirmAccountDeletion(
        confirmText: String,
        idempotencyKey: String? = null,
    ): ApiResult<AccountDeletionConfirmResponse> {
        val result = apiClient.confirmAccountDeletion(
            request = AccountDeletionConfirmRequest(confirm = confirmText.trim()),
            idempotencyKey = idempotencyKey ?: idempotencyKeyProvider(),
        )
        if (result is ApiResult.Success && result.data.deleted) {
            tokenOwner.clearSessionTokens()
        }
        return result
    }
}
