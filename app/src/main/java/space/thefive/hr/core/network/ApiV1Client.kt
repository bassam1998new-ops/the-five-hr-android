package space.thefive.hr.core.network

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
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

    private suspend fun <T> getEnvelope(
        path: String,
        serializer: KSerializer<T>,
        includeAuth: Boolean,
    ): ApiResult<T> {
        val requestId = requestIdProvider()
        val language = runCatching { languageProvider() }.getOrDefault("en")
            .takeIf { it == "ar" || it == "en" } ?: "en"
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
    }
}
