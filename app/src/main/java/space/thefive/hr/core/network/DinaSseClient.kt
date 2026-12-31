package space.thefive.hr.core.network

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.HttpTimeoutConfig
import io.ktor.client.request.header
import io.ktor.client.request.preparePost
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.utils.io.readUTF8Line
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import space.thefive.hr.BuildConfig
import space.thefive.hr.core.auth.AuthTokenOwner
import space.thefive.hr.core.config.UpgradeRequiredSignal
import space.thefive.hr.core.telemetry.NoOpObservabilityTracker
import space.thefive.hr.core.telemetry.ObservabilityTracker
import java.io.Closeable
import java.util.UUID

/**
 * Typed streaming events emitted by [DinaSseClient.streamChat].
 */
sealed interface DinaStreamEvent {
    data class Metadata(val chatId: String?, val runId: String?) : DinaStreamEvent
    data class Delta(val text: String) : DinaStreamEvent
    data class Retract(val text: String) : DinaStreamEvent
    data class Proposal(val proposal: DinaProposal) : DinaStreamEvent
    data class Suggestions(val items: List<String>) : DinaStreamEvent
    data class Finished(val chatId: String?, val runId: String?) : DinaStreamEvent
    data class Failed(
        val code: String,
        val message: String?,
        val statusCode: Int = 0,
    ) : DinaStreamEvent
}

/**
 * Pure line-by-line parser for Server-Sent Events (`text/event-stream`) from `/v1/dina/stream`.
 */
object DinaSseParser {

    val defaultJson: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = false
    }

    fun parseDataLine(
        line: String,
        json: Json = defaultJson,
        eventTypeHint: String? = null,
    ): DinaStreamEvent? {
        val trimmed = line.trimStart()
        if (trimmed.isEmpty()) return null
        if (trimmed.startsWith(":")) return null
        if (
            trimmed.startsWith("event:", ignoreCase = true) ||
            trimmed.startsWith("id:", ignoreCase = true) ||
            trimmed.startsWith("retry:", ignoreCase = true)
        ) {
            return null
        }
        if (!trimmed.startsWith("data:", ignoreCase = true)) {
            return null
        }

        val payload = trimmed.substringAfter(":").trim()
        if (payload.isEmpty()) return null
        if (payload == "[DONE]") {
            return DinaStreamEvent.Finished(chatId = null, runId = null)
        }

        val frame = runCatching {
            json.decodeFromString(DinaSseFrame.serializer(), payload)
        }.getOrNull() ?: return null

        val resolvedType = frame.type.trim().ifEmpty { eventTypeHint?.trim().orEmpty() }.lowercase()
        return when (resolvedType) {
            "delta" -> {
                val deltaText = frame.text
                if (deltaText.isNullOrEmpty()) null else DinaStreamEvent.Delta(deltaText)
            }
            "retract" -> DinaStreamEvent.Retract(frame.text.orEmpty())
            "proposal" -> frame.proposal?.let { DinaStreamEvent.Proposal(it) }
            "suggestions" -> DinaStreamEvent.Suggestions(frame.suggestions)
            "done", "succeeded", "cancelled" -> DinaStreamEvent.Finished(
                chatId = frame.chatId,
                runId = frame.runId,
            )
            "error", "failed" -> DinaStreamEvent.Failed(
                code = frame.code?.takeIf { it.isNotBlank() } ?: "stream_error",
                message = frame.message ?: frame.text,
            )
            "meta",
            "started",
            "run_started",
            "reserved",
            "tool_started",
            "tool_done",
            "tool_progress",
            "heartbeat",
            -> DinaStreamEvent.Metadata(
                chatId = frame.chatId,
                runId = frame.runId,
            )
            else -> null
        }
    }
}

/**
 * Native Ktor SSE streaming client for `POST /v1/dina/stream`.
 *
 * - Attaches standard `/v1` headers (`X-Request-Id`, `X-App-Version`, `X-App-Version-Code`,
 *   `Accept-Language`, `Authorization`, `X-Workplace-Id`, `Idempotency-Key`, `Accept: text/event-stream`).
 * - Handles `401 Unauthorized` with single-flight refresh via [AuthTokenOwner] and retries once.
 * - Signals [UpgradeRequiredSignal] on `426 Upgrade Required`.
 * - Reads incremental UTF-8 SSE lines from the response channel and aborts cleanly on coroutine cancellation.
 */
class DinaSseClient(
    baseUrl: String = BuildConfig.FIVEHR_API_V1_URL,
    private val tokenOwner: AuthTokenOwner,
    private val apiClient: ApiV1Client,
    private val languageProvider: suspend () -> String = { "en" },
    private val upgradeRequiredSignal: UpgradeRequiredSignal? = null,
    private val appVersion: String = BuildConfig.VERSION_CODE.toString(),
    private val appVersionCode: Int = BuildConfig.VERSION_CODE,
    private val requestIdProvider: () -> String = { UUID.randomUUID().toString() },
    engine: HttpClientEngine = OkHttp.create(),
    private val observability: ObservabilityTracker = NoOpObservabilityTracker,
) : Closeable {

    private val json: Json = DinaSseParser.defaultJson

    private val normalizedBaseUrl: String = baseUrl.trim().trimEnd('/').also { url ->
        require(url.startsWith("https://", ignoreCase = true) && url.length > "https://".length) {
            "api_v1_base_url_must_be_https"
        }
    }

    private val httpClient = HttpClient(engine) {
        install(HttpTimeout) {
            connectTimeoutMillis = 10_000
            requestTimeoutMillis = HttpTimeoutConfig.INFINITE_TIMEOUT_MS
            socketTimeoutMillis = 60_000
        }
    }

    fun streamChat(
        request: DinaStreamRequest,
        idempotencyKey: String = UUID.randomUUID().toString(),
    ): Flow<DinaStreamEvent> = flow {
        val firstAttempt = executeStreamAttempt(
            request = request,
            idempotencyKey = idempotencyKey,
            bearerOverride = null,
        )
        if (firstAttempt !is StreamAttemptOutcome.Unauthorized) {
            return@flow
        }

        val newAccessToken = try {
            tokenOwner.refreshSingleFlight(
                staleAccessToken = firstAttempt.usedBearer,
                clearOnFailure = true,
            ) { currentRefresh ->
                when (val refreshResult = apiClient.refreshToken(RefreshRequest(refreshToken = currentRefresh))) {
                    is ApiResult.Success -> refreshResult.data.accessToken to refreshResult.data.refreshToken
                    is ApiResult.Failure -> {
                        if (refreshResult.statusCode in AUTH_REJECTION_STATUS_CODES) {
                            throw RefreshRejectedException(refreshResult)
                        } else {
                            throw RefreshTransientOutcomeException(refreshResult)
                        }
                    }
                    is ApiResult.NetworkError -> throw RefreshTransientOutcomeException(refreshResult)
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (transient: RefreshTransientOutcomeException) {
            when (val result = transient.result) {
                is ApiResult.Failure -> emit(
                    DinaStreamEvent.Failed(
                        code = result.code,
                        message = result.message,
                        statusCode = result.statusCode,
                    ),
                )
                is ApiResult.NetworkError -> emit(
                    DinaStreamEvent.Failed(
                        code = "network_error",
                        message = result.message,
                        statusCode = 0,
                    ),
                )
                is ApiResult.Success -> Unit
            }
            return@flow
        } catch (_: Throwable) {
            tokenOwner.clearSessionTokens()
            tokenOwner.notifySessionExpired()
            emit(
                DinaStreamEvent.Failed(
                    code = "unauthorized",
                    message = "Session expired",
                    statusCode = HTTP_UNAUTHORIZED,
                ),
            )
            return@flow
        }

        val retryAttempt = executeStreamAttempt(
            request = request,
            idempotencyKey = idempotencyKey,
            bearerOverride = newAccessToken,
        )
        if (retryAttempt is StreamAttemptOutcome.Unauthorized) {
            emit(
                DinaStreamEvent.Failed(
                    code = "unauthorized",
                    message = "Unauthorized",
                    statusCode = HTTP_UNAUTHORIZED,
                ),
            )
        }
    }

    private suspend fun FlowCollector<DinaStreamEvent>.executeStreamAttempt(
        request: DinaStreamRequest,
        idempotencyKey: String,
        bearerOverride: String?,
    ): StreamAttemptOutcome {
        val requestId = requestIdProvider()
        val language = resolveLanguage()
        val bearer = bearerOverride ?: tokenOwner.accessToken()
        val workplaceId = tokenOwner.workplaceId()
        val startedAtNs = System.nanoTime()

        return try {
            val statement = httpClient.preparePost("$normalizedBaseUrl/v1/dina/stream") {
                header(ApiV1Client.HEADER_REQUEST_ID, requestId)
                header(ApiV1Client.HEADER_APP_VERSION, appVersion)
                header(ApiV1Client.HEADER_APP_VERSION_CODE, appVersionCode.toString())
                header(HttpHeaders.AcceptLanguage, language)
                header(HttpHeaders.Accept, "text/event-stream")
                if (!bearer.isNullOrBlank()) {
                    header(HttpHeaders.Authorization, "Bearer $bearer")
                }
                if (!workplaceId.isNullOrBlank()) {
                    header(ApiV1Client.HEADER_WORKPLACE_ID, workplaceId)
                }
                if (idempotencyKey.isNotBlank()) {
                    header(ApiV1Client.HEADER_IDEMPOTENCY_KEY, idempotencyKey)
                }
                contentType(ContentType.Application.Json)
                val wireRequest = DinaStreamWireRequest(
                    prompt = request.text.trim(),
                    conversationId = request.chatId?.trim()?.takeIf { UUID_REGEX.matches(it) },
                    locale = request.locale.takeIf { it == "en" || it == "ar" },
                )
                setBody(json.encodeToString(DinaStreamWireRequest.serializer(), wireRequest))
            }

            statement.execute { response ->
                val statusCode = response.status.value
                when {
                    statusCode == HTTP_UNAUTHORIZED -> {
                        observability.recordApiBreadcrumb(
                            method = "POST",
                            path = "/v1/dina/stream",
                            statusCode = statusCode,
                            requestId = requestId,
                            durationMs = ((System.nanoTime() - startedAtNs) / 1_000_000L).coerceAtLeast(0L),
                        )
                        StreamAttemptOutcome.Unauthorized(usedBearer = bearer)
                    }
                    statusCode == HTTP_UPGRADE_REQUIRED -> {
                        upgradeRequiredSignal?.markUpgradeRequired()
                        observability.recordApiBreadcrumb(
                            method = "POST",
                            path = "/v1/dina/stream",
                            statusCode = statusCode,
                            requestId = requestId,
                            durationMs = ((System.nanoTime() - startedAtNs) / 1_000_000L).coerceAtLeast(0L),
                        )
                        emit(
                            DinaStreamEvent.Failed(
                                code = "upgrade_required",
                                message = decodeErrorMessage(response) ?: "App update required",
                                statusCode = HTTP_UPGRADE_REQUIRED,
                            ),
                        )
                        StreamAttemptOutcome.Completed
                    }
                    statusCode == HTTP_FORBIDDEN -> {
                        observability.recordApiBreadcrumb(
                            method = "POST",
                            path = "/v1/dina/stream",
                            statusCode = statusCode,
                            requestId = requestId,
                            durationMs = ((System.nanoTime() - startedAtNs) / 1_000_000L).coerceAtLeast(0L),
                        )
                        emit(
                            DinaStreamEvent.Failed(
                                code = "forbidden",
                                message = decodeErrorMessage(response) ?: "Access denied",
                                statusCode = HTTP_FORBIDDEN,
                            ),
                        )
                        StreamAttemptOutcome.Completed
                    }
                    statusCode !in 200..299 -> {
                        val (errCode, errMsg) = decodeErrorPair(response, statusCode)
                        observability.recordApiBreadcrumb(
                            method = "POST",
                            path = "/v1/dina/stream",
                            statusCode = statusCode,
                            requestId = requestId,
                            durationMs = ((System.nanoTime() - startedAtNs) / 1_000_000L).coerceAtLeast(0L),
                        )
                        emit(
                            DinaStreamEvent.Failed(
                                code = errCode,
                                message = errMsg,
                                statusCode = statusCode,
                            ),
                        )
                        StreamAttemptOutcome.Completed
                    }
                    else -> {
                        val channel = response.bodyAsChannel()
                        var sawFinished = false
                        var currentEventType: String? = null
                        while (!channel.isClosedForRead) {
                            currentCoroutineContext().ensureActive()
                            val line = channel.readUTF8Line() ?: break
                            val trimmedLine = line.trimStart()
                            if (trimmedLine.isEmpty()) {
                                currentEventType = null
                                continue
                            }
                            if (trimmedLine.startsWith("event:", ignoreCase = true)) {
                                currentEventType = trimmedLine.substringAfter(":").trim().ifEmpty { null }
                                continue
                            }
                            val event = DinaSseParser.parseDataLine(line, json, currentEventType) ?: continue
                            if (event is DinaStreamEvent.Finished) {
                                if (sawFinished && event.chatId == null && event.runId == null) {
                                    continue
                                }
                                sawFinished = true
                            }
                            emit(event)
                        }
                        observability.recordApiBreadcrumb(
                            method = "POST",
                            path = "/v1/dina/stream",
                            statusCode = statusCode,
                            requestId = requestId,
                            durationMs = ((System.nanoTime() - startedAtNs) / 1_000_000L).coerceAtLeast(0L),
                        )
                        StreamAttemptOutcome.Completed
                    }
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            observability.recordApiBreadcrumb(
                method = "POST",
                path = "/v1/dina/stream",
                statusCode = 0,
                requestId = requestId,
                durationMs = ((System.nanoTime() - startedAtNs) / 1_000_000L).coerceAtLeast(0L),
            )
            emit(
                DinaStreamEvent.Failed(
                    code = "network_error",
                    message = t.message ?: "network_error",
                    statusCode = 0,
                ),
            )
            StreamAttemptOutcome.Completed
        }
    }

    private suspend fun decodeErrorMessage(response: HttpResponse): String? =
        decodeErrorPair(response, response.status.value).second

    private suspend fun decodeErrorPair(response: HttpResponse, statusCode: Int): Pair<String, String?> {
        val bodyText = runCatching { response.bodyAsText() }.getOrDefault("")
        val envelope = runCatching {
            json.decodeFromString(ApiEnvelope.serializer(JsonElement.serializer()), bodyText)
        }.getOrNull()
        val err = envelope?.error
        val code = err?.code?.takeIf { it.isNotBlank() } ?: "http_$statusCode"
        val message = err?.message?.takeIf { it.isNotBlank() }
        return code to message
    }

    private suspend fun resolveLanguage(): String =
        runCatching { languageProvider() }.getOrDefault("en")
            .takeIf { it == "ar" || it == "en" } ?: "en"

    override fun close() {
        httpClient.close()
    }

    private sealed interface StreamAttemptOutcome {
        data class Unauthorized(val usedBearer: String?) : StreamAttemptOutcome
        data object Completed : StreamAttemptOutcome
    }

    private class RefreshRejectedException(
        val failure: ApiResult.Failure,
    ) : RuntimeException(failure.code)

    private class RefreshTransientOutcomeException(
        val result: ApiResult<Nothing>,
    ) : AuthTokenOwner.TransientRefreshException()

    companion object {
        private const val HTTP_UNAUTHORIZED = 401
        private const val HTTP_FORBIDDEN = 403
        private const val HTTP_UPGRADE_REQUIRED = 426
        private val AUTH_REJECTION_STATUS_CODES = setOf(400, 401, 403)
        private val UUID_REGEX = Regex(
            "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$",
        )
    }
}
