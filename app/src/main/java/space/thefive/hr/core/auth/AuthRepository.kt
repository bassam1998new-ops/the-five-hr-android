package space.thefive.hr.core.auth

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.withTimeoutOrNull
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
import space.thefive.hr.core.push.PushTokenRegistrar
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
    private val pushTokenRegistrar: PushTokenRegistrar? = null,
    private val fcmTokenProvider: (suspend () -> String?)? = null,
    private val onClearUserPreferences: (suspend () -> Unit)? = null,
    private val pushSyncTimeoutMillis: Long = DEFAULT_PUSH_SYNC_TIMEOUT_MILLIS,
) {
    @Volatile
    private var pushRegisteredForCurrentSession: Boolean = false

    val sessionExpiredEvents: SharedFlow<Unit>
        get() = tokenOwner.sessionExpiredEvents

    /** Returns the current in-memory access token without blocking. */
    fun hasActiveAccessToken(): Boolean = !tokenOwner.accessToken().isNullOrBlank()

    /** Reads the persisted refresh token through [AuthTokenOwner]'s single-flight mutex. */
    suspend fun readRefreshToken(): String? = tokenOwner.readRefreshToken()

    /** Clears local tokens and resets session-scoped push registration state. */
    suspend fun clearSessionTokensLocally() {
        pushRegisteredForCurrentSession = false
        tokenOwner.clearSessionTokens()
    }

    suspend fun signIn(
        email: String,
        password: String,
        persistRefresh: Boolean = true,
    ): ApiResult<SignInResponse> {
        val result = apiClient.signIn(
            SignInRequest(email = email.trim(), password = password),
        )
        if (result is ApiResult.Success) {
            pushRegisteredForCurrentSession = false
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
            if (!pushRegisteredForCurrentSession) {
                registerPushTokenBestEffort()
            }
        }
        return result
    }

    /**
     * Best-effort registration of the current device's FCM token once a verified session exists.
     * Bounded by [pushSyncTimeoutMillis] and never fails authentication when FCM is unavailable.
     */
    suspend fun registerPushTokenBestEffort() {
        val registrar = pushTokenRegistrar ?: return
        val provider = fcmTokenProvider ?: return
        val result = try {
            withTimeoutOrNull(pushSyncTimeoutMillis) {
                val token = provider()?.trim()?.takeIf { it.isNotEmpty() } ?: return@withTimeoutOrNull null
                registrar.register(token)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            null
        }
        if (result is ApiResult.Success) {
            pushRegisteredForCurrentSession = true
        }
    }

    /** Resets session-scoped push/preference state when a session expires unexpectedly. */
    suspend fun onSessionExpiredCleanup() {
        pushRegisteredForCurrentSession = false
        clearUserPreferencesBestEffort()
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
                is ApiResult.Failure -> {
                    if (result.statusCode in AUTH_REJECTION_STATUS_CODES) {
                        error("refresh_rejected:${result.code}")
                    } else {
                        throw AuthTokenOwner.TransientRefreshException("refresh_transient:${result.code}")
                    }
                }
                is ApiResult.NetworkError -> {
                    throw AuthTokenOwner.TransientRefreshException("refresh_network_error", result.cause)
                }
            }
        }

    suspend fun signOut(): ApiResult<SignOutResponse> {
        if (hasActiveAccessToken()) {
            try {
                withTimeoutOrNull(pushSyncTimeoutMillis) {
                    pushTokenRegistrar?.unregister()
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                // Best-effort unregister on sign-out.
            }
        }
        val result = if (hasActiveAccessToken()) {
            apiClient.signOut()
        } else {
            ApiResult.Success(
                data = SignOutResponse(signedOut = true),
                requestId = "local",
                statusCode = 200,
            )
        }
        clearSessionTokensLocally()
        clearUserPreferencesBestEffort()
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
            pushRegisteredForCurrentSession = false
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
            if (hasActiveAccessToken()) {
                try {
                    withTimeoutOrNull(pushSyncTimeoutMillis) {
                        pushTokenRegistrar?.unregister()
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Throwable) {
                    // Best-effort unregister after account deletion.
                }
            }
            clearSessionTokensLocally()
            clearUserPreferencesBestEffort()
        }
        return result
    }

    private suspend fun clearUserPreferencesBestEffort() {
        try {
            onClearUserPreferences?.invoke()
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            // Best-effort local preference cleanup.
        }
    }

    private companion object {
        const val DEFAULT_PUSH_SYNC_TIMEOUT_MILLIS = 3_000L
        val AUTH_REJECTION_STATUS_CODES = setOf(400, 401, 403)
    }
}
