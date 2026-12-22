package space.thefive.hr.core.network

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import space.thefive.hr.BuildConfig
import space.thefive.hr.core.auth.AuthTokenOwner
import space.thefive.hr.core.config.RemoteAppConfig
import java.io.Closeable
import java.util.UUID

/**
 * Typed Ktor + kotlinx.serialization client for the standalone `/v1` API.
 *
 * Standard headers attached per request:
 * - `X-Request-Id` (fresh UUID per call)
 * - `X-App-Version` (`<versionName>+<versionCode>`)
 * - `X-App-Version-Code` (`<versionCode>`)
 * - `Accept-Language` (`ar` or `en`)
 * - `Authorization: Bearer <token>` when authenticated and endpoint requires auth
 */
class ApiV1Client(
    private val baseUrl: String = BuildConfig.FIVEHR_API_V1_URL,
    private val tokenOwner: AuthTokenOwner,
    private val languageProvider: suspend () -> String = { "en" },
    private val appVersion: String = "${BuildConfig.VERSION_NAME}+${BuildConfig.VERSION_CODE}",
    private val appVersionCode: Int = BuildConfig.VERSION_CODE,
    private val requestIdProvider: () -> String = { UUID.randomUUID().toString() },
    engine: HttpClientEngine = OkHttp.create(),
) : Closeable {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = false
    }

    private val normalizedBaseUrl: String = baseUrl.trimEnd('/')

    private val httpClient = HttpClient(engine) {
        install(ContentNegotiation) {
            json(this@ApiV1Client.json)
        }
        install(HttpTimeout) {
            connectTimeoutMillis = 8_000
            requestTimeoutMillis = 12_000
            socketTimeoutMillis = 12_000
        }
    }

    /** Public liveness probe; omits `Authorization`. */
    suspend fun fetchHealthLive(): ApiResult<HealthLiveData> =
        getEnvelope(
            path = "/health/live",
            serializer = HealthLiveData.serializer(),
            includeAuth = false,
        )

    /** Public app gate and maintenance config; omits `Authorization`. */
    suspend fun fetchAppConfig(platform: String = "android"): ApiResult<RemoteAppConfig> =
        getEnvelope(
            path = "/v1/config?platform=$platform",
            serializer = RemoteAppConfig.serializer(),
            includeAuth = false,
        )

    /** Authenticated session summary probe against `/v1/session`. */
    suspend fun fetchSession(): ApiResult<SessionInfoData> =
        getEnvelope(
            path = "/v1/session",
            serializer = SessionInfoData.serializer(),
            includeAuth = true,
        )

    /** Public email + password sign-in against `/v1/auth/sign-in`. */
    suspend fun signIn(request: SignInRequest): ApiResult<SignInResponse> =
        postEnvelope(
            path = "/v1/auth/sign-in",
            requestBody = request,
            requestSerializer = SignInRequest.serializer(),
            responseSerializer = SignInResponse.serializer(),
            includeAuth = false,
        )

    /** Public rotating refresh-token exchange against `/v1/auth/refresh`. */
    suspend fun refreshToken(request: RefreshRequest): ApiResult<RefreshResponse> =
        postEnvelope(
            path = "/v1/auth/refresh",
            requestBody = request,
            requestSerializer = RefreshRequest.serializer(),
            responseSerializer = RefreshResponse.serializer(),
            includeAuth = false,
        )

    /** Authenticated sign-out against `/v1/auth/sign-out`. */
    suspend fun signOut(): ApiResult<SignOutResponse> =
        postEnvelope(
            path = "/v1/auth/sign-out",
            requestBody = null,
            requestSerializer = null,
            responseSerializer = SignOutResponse.serializer(),
            includeAuth = true,
        )

    /** Public company account creation against `/v1/auth/sign-up`. */
    suspend fun signUp(
        request: SignUpRequest,
        idempotencyKey: String? = null,
    ): ApiResult<SignUpResponse> =
        postEnvelope(
            path = "/v1/auth/sign-up",
            requestBody = request,
            requestSerializer = SignUpRequest.serializer(),
            responseSerializer = SignUpResponse.serializer(),
            includeAuth = false,
            idempotencyKey = idempotencyKey,
        )

    /** Public password reset request against `/v1/auth/password-reset`. */
    suspend fun requestPasswordReset(
        request: PasswordResetRequest,
    ): ApiResult<PasswordResetResponse> =
        postEnvelope(
            path = "/v1/auth/password-reset",
            requestBody = request,
            requestSerializer = PasswordResetRequest.serializer(),
            responseSerializer = PasswordResetResponse.serializer(),
            includeAuth = false,
        )

    /** Authenticated list of enrolled MFA factors against `/v1/auth/mfa/factors`. */
    suspend fun listMfaFactors(): ApiResult<MfaFactorsResponse> =
        getEnvelope(
            path = "/v1/auth/mfa/factors",
            serializer = MfaFactorsResponse.serializer(),
            includeAuth = true,
        )

    /** Authenticated 6-digit MFA verification against `/v1/auth/mfa/verify`. */
    suspend fun verifyMfa(request: MfaVerifyRequest): ApiResult<MfaVerifyResponse> =
        postEnvelope(
            path = "/v1/auth/mfa/verify",
            requestBody = request,
            requestSerializer = MfaVerifyRequest.serializer(),
            responseSerializer = MfaVerifyResponse.serializer(),
            includeAuth = true,
        )

    /** Authenticated acceptance of updated Terms against `/v1/terms/accept`. */
    suspend fun acceptTerms(request: TermsAcceptRequest): ApiResult<TermsAcceptResponse> =
        postEnvelope(
            path = "/v1/terms/accept",
            requestBody = request,
            requestSerializer = TermsAcceptRequest.serializer(),
            responseSerializer = TermsAcceptResponse.serializer(),
            includeAuth = true,
        )

    /** Authenticated account deletion eligibility and disclosure against `/v1/account/deletion`. */
    suspend fun fetchAccountDeletionState(): ApiResult<AccountDeletionState> =
        getEnvelope(
            path = "/v1/account/deletion",
            serializer = AccountDeletionState.serializer(),
            includeAuth = true,
        )

    /** Authenticated irreversible account deletion confirmation against `/v1/account/deletion/confirm`. */
    suspend fun confirmAccountDeletion(
        request: AccountDeletionConfirmRequest,
        idempotencyKey: String? = null,
    ): ApiResult<AccountDeletionConfirmResponse> =
        postEnvelope(
            path = "/v1/account/deletion/confirm",
            requestBody = request,
            requestSerializer = AccountDeletionConfirmRequest.serializer(),
            responseSerializer = AccountDeletionConfirmResponse.serializer(),
            includeAuth = true,
            idempotencyKey = idempotencyKey,
        )

    private suspend fun <T> getEnvelope(
        path: String,
        serializer: KSerializer<T>,
        includeAuth: Boolean,
    ): ApiResult<T> {
        val requestId = requestIdProvider()
        val language = resolveLanguage()
        val bearer = if (includeAuth) tokenOwner.accessToken() else null

        val response: HttpResponse = try {
            httpClient.get("$normalizedBaseUrl$path") {
                header(HEADER_REQUEST_ID, requestId)
                header(HEADER_APP_VERSION, appVersion)
                header(HEADER_APP_VERSION_CODE, appVersionCode.toString())
                header(HttpHeaders.AcceptLanguage, language)
                header(HttpHeaders.Accept, "application/json")
                if (!bearer.isNullOrBlank()) {
                    header(HttpHeaders.Authorization, "Bearer $bearer")
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            return ApiResult.NetworkError(
                message = t.message ?: "network_error",
                requestId = requestId,
                cause = t,
            )
        }

        return decodeEnvelope(response, serializer, requestId)
    }

    private suspend fun <Req, Res> postEnvelope(
        path: String,
        requestBody: Req?,
        requestSerializer: KSerializer<Req>?,
        responseSerializer: KSerializer<Res>,
        includeAuth: Boolean,
        idempotencyKey: String? = null,
    ): ApiResult<Res> {
        val requestId = requestIdProvider()
        val language = resolveLanguage()
        val bearer = if (includeAuth) tokenOwner.accessToken() else null

        val response: HttpResponse = try {
            httpClient.post("$normalizedBaseUrl$path") {
                header(HEADER_REQUEST_ID, requestId)
                header(HEADER_APP_VERSION, appVersion)
                header(HEADER_APP_VERSION_CODE, appVersionCode.toString())
                header(HttpHeaders.AcceptLanguage, language)
                header(HttpHeaders.Accept, "application/json")
                if (!bearer.isNullOrBlank()) {
                    header(HttpHeaders.Authorization, "Bearer $bearer")
                }
                if (!idempotencyKey.isNullOrBlank()) {
                    header(HEADER_IDEMPOTENCY_KEY, idempotencyKey)
                }
                if (requestBody != null && requestSerializer != null) {
                    contentType(ContentType.Application.Json)
                    setBody(json.encodeToString(requestSerializer, requestBody))
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            return ApiResult.NetworkError(
                message = t.message ?: "network_error",
                requestId = requestId,
                cause = t,
            )
        }

        return decodeEnvelope(response, responseSerializer, requestId)
    }

    private suspend fun resolveLanguage(): String =
        runCatching { languageProvider() }.getOrDefault("en")
            .takeIf { it == "ar" || it == "en" } ?: "en"

    private suspend fun <T> decodeEnvelope(
        response: HttpResponse,
        serializer: KSerializer<T>,
        requestId: String,
    ): ApiResult<T> {
        val statusCode = response.status.value
        val bodyText = runCatching { response.bodyAsText() }.getOrDefault("")
        val envelopeSerializer = ApiEnvelope.serializer(serializer)

        val envelope = runCatching {
            json.decodeFromString(envelopeSerializer, bodyText)
        }.getOrNull()

        if (envelope != null) {
            val resolvedRequestId = envelope.resolvedRequestId(requestId)
            return if (envelope.ok && statusCode in 200..299 && envelope.data != null) {
                ApiResult.Success(
                    data = envelope.data,
                    requestId = resolvedRequestId,
                    statusCode = statusCode,
                )
            } else {
                val err = envelope.error
                ApiResult.Failure(
                    code = err?.code ?: "http_$statusCode",
                    message = err?.message ?: "Request failed ($statusCode)",
                    requestId = resolvedRequestId,
                    statusCode = statusCode,
                    fieldErrors = err?.fieldErrors ?: emptyMap(),
                )
            }
        }

        return ApiResult.Failure(
            code = "http_$statusCode",
            message = if (statusCode in 200..299) "invalid_envelope" else "Request failed ($statusCode)",
            requestId = requestId,
            statusCode = statusCode,
        )
    }

    override fun close() {
        httpClient.close()
    }

    companion object {
        const val HEADER_REQUEST_ID = "X-Request-Id"
        const val HEADER_APP_VERSION = "X-App-Version"
        const val HEADER_APP_VERSION_CODE = "X-App-Version-Code"
        const val HEADER_IDEMPOTENCY_KEY = "Idempotency-Key"
    }
}
