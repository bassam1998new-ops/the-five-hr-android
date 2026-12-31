package space.thefive.hr.core.network

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.utils.io.ByteChannel
import io.ktor.utils.io.close
import io.ktor.utils.io.writeStringUtf8
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import space.thefive.hr.core.auth.AuthTokenOwner
import space.thefive.hr.core.auth.InMemoryRefreshTokenStore
import space.thefive.hr.core.config.UpgradeRequiredSignal

@OptIn(ExperimentalCoroutinesApi::class)
class DinaSseClientTest {

    private fun jsonHeaders() =
        headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())

    private fun sseHeaders() =
        headersOf(HttpHeaders.ContentType, ContentType.Text.EventStream.toString())

    @Test
    fun parserParsesAllSupportedSseFramesAndIgnoresCommentsAndMetadataLines() {
        assertNull(DinaSseParser.parseDataLine(""))
        assertNull(DinaSseParser.parseDataLine("   "))
        assertNull(DinaSseParser.parseDataLine(": heartbeat comment"))
        assertNull(DinaSseParser.parseDataLine("event: message"))
        assertNull(DinaSseParser.parseDataLine("id: 42"))
        assertNull(DinaSseParser.parseDataLine("retry: 3000"))

        assertEquals(
            DinaStreamEvent.Metadata(chatId = "c-1", runId = "r-1"),
            DinaSseParser.parseDataLine("""data: {"type":"started","chatId":"c-1","runId":"r-1"}"""),
        )
        assertEquals(
            DinaStreamEvent.Delta("Hello "),
            DinaSseParser.parseDataLine("""data: {"type":"delta","text":"Hello "}"""),
        )
        assertEquals(
            DinaStreamEvent.Retract("Corrected text"),
            DinaSseParser.parseDataLine("""data: {"type":"retract","text":"Corrected text"}"""),
        )
        assertEquals(
            DinaStreamEvent.Proposal(
                DinaProposal(
                    id = "p-1",
                    kind = "dina",
                    title = "Update shift",
                    beforeSummary = "09:00",
                    afterSummary = "10:00",
                    isStale = false,
                ),
            ),
            DinaSseParser.parseDataLine(
                """data: {"type":"proposal","proposal":{"id":"p-1","kind":"dina","title":"Update shift","before_summary":"09:00","after_summary":"10:00","is_stale":false}}""",
            ),
        )
        assertEquals(
            DinaStreamEvent.Suggestions(listOf("Show balances", "Check attendance")),
            DinaSseParser.parseDataLine(
                """data: {"type":"suggestions","suggestions":["Show balances","Check attendance"]}""",
            ),
        )
        assertEquals(
            DinaStreamEvent.Finished(chatId = "c-1", runId = "r-1"),
            DinaSseParser.parseDataLine("""data: {"type":"done","chat_id":"c-1","run_id":"r-1"}"""),
        )
        assertEquals(
            DinaStreamEvent.Finished(chatId = null, runId = null),
            DinaSseParser.parseDataLine("data: [DONE]"),
        )
        assertEquals(
            DinaStreamEvent.Failed(code = "quota_exceeded", message = "Monthly limit reached"),
            DinaSseParser.parseDataLine(
                """data: {"type":"error","code":"quota_exceeded","message":"Monthly limit reached"}""",
            ),
        )
    }

    @Test
    fun streamsIncrementalSseEventsAndSendsStandardHeaders() = runTest {
        val channel = ByteChannel(autoFlush = true)
        var capturedAccept: String? = null
        var capturedAuth: String? = null
        var capturedWorkplace: String? = null
        var capturedLang: String? = null
        var capturedIdempotency: String? = null
        var capturedRequestId: String? = null

        val sseEngine = MockEngine(
            MockEngineConfig().apply {
                addHandler { request ->
                    assertEquals(HttpMethod.Post, request.method)
                    assertEquals("/v1/dina/stream", request.url.encodedPath)
                    capturedAccept = request.headers[HttpHeaders.Accept]
                    capturedAuth = request.headers[HttpHeaders.Authorization]
                    capturedWorkplace = request.headers[ApiV1Client.HEADER_WORKPLACE_ID]
                    capturedLang = request.headers[HttpHeaders.AcceptLanguage]
                    capturedIdempotency = request.headers[ApiV1Client.HEADER_IDEMPOTENCY_KEY]
                    capturedRequestId = request.headers[ApiV1Client.HEADER_REQUEST_ID]
                    respond(
                        content = channel,
                        status = HttpStatusCode.OK,
                        headers = sseHeaders(),
                    )
                }
            },
        )

        val owner = AuthTokenOwner(InMemoryRefreshTokenStore()).apply {
            setSessionTokens("acc-live", "ref-live", persistRefresh = false)
            setWorkplaceId("wp-42")
        }
        val apiClient = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = owner,
            engine = MockEngine { respond("{}", HttpStatusCode.OK, jsonHeaders()) },
        )
        val sseClient = DinaSseClient(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = owner,
            apiClient = apiClient,
            languageProvider = { "ar" },
            requestIdProvider = { "req-sse-1" },
            engine = sseEngine,
        )

        val events = mutableListOf<DinaStreamEvent>()
        val firstDeltaSeen = CompletableDeferred<Unit>()
        val collectJob = launch(Dispatchers.Unconfined) {
            sseClient.streamChat(
                request = DinaStreamRequest(
                    text = "Who is on leave?",
                    chatId = null,
                    requestKey = "rk-1",
                    locale = "ar",
                ),
                idempotencyKey = "idem-sse-1",
            ).collect { ev ->
                events += ev
                if (ev is DinaStreamEvent.Delta) {
                    firstDeltaSeen.complete(Unit)
                }
            }
        }

        channel.writeStringUtf8(": keepalive\n")
        channel.writeStringUtf8("data: {\"type\":\"started\",\"chatId\":\"c-99\",\"runId\":\"r-99\"}\n\n")
        channel.writeStringUtf8("data: {\"type\":\"delta\",\"text\":\"Nadia \"}\n\n")
        firstDeltaSeen.await()
        assertTrue(events.any { it == DinaStreamEvent.Delta("Nadia ") })

        channel.writeStringUtf8("data: {\"type\":\"delta\",\"text\":\"is on leave.\"}\n\n")
        channel.writeStringUtf8("data: {\"type\":\"suggestions\",\"suggestions\":[\"Check balances\"]}\n\n")
        channel.writeStringUtf8("data: {\"type\":\"done\",\"chatId\":\"c-99\",\"runId\":\"r-99\"}\n\n")
        channel.writeStringUtf8("data: [DONE]\n\n")
        channel.close()
        collectJob.join()

        assertEquals("text/event-stream", capturedAccept)
        assertEquals("Bearer acc-live", capturedAuth)
        assertEquals("wp-42", capturedWorkplace)
        assertEquals("ar", capturedLang)
        assertEquals("idem-sse-1", capturedIdempotency)
        assertEquals("req-sse-1", capturedRequestId)

        assertEquals(
            listOf(
                DinaStreamEvent.Metadata("c-99", "r-99"),
                DinaStreamEvent.Delta("Nadia "),
                DinaStreamEvent.Delta("is on leave."),
                DinaStreamEvent.Suggestions(listOf("Check balances")),
                DinaStreamEvent.Finished("c-99", "r-99"),
            ),
            events,
        )

        sseClient.close()
        apiClient.close()
    }

    @Test
    fun coroutineCancellationAbortsStreamCleanlyWithoutEmittingFailed() = runTest {
        val channel = ByteChannel(autoFlush = true)
        val sseEngine = MockEngine(
            MockEngineConfig().apply {
                addHandler {
                    respond(content = channel, status = HttpStatusCode.OK, headers = sseHeaders())
                }
            },
        )
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore()).apply {
            setSessionTokens("acc-cancel", "ref-cancel", persistRefresh = false)
        }
        val apiClient = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = owner,
            engine = MockEngine { respond("{}", HttpStatusCode.OK, jsonHeaders()) },
        )
        val sseClient = DinaSseClient(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = owner,
            apiClient = apiClient,
            engine = sseEngine,
        )

        val events = mutableListOf<DinaStreamEvent>()
        val deltaArrived = CompletableDeferred<Unit>()
        val job = launch(UnconfinedTestDispatcher()) {
            sseClient.streamChat(
                request = DinaStreamRequest(text = "Hi", requestKey = "rk-cancel", locale = "en"),
            ).collect { ev ->
                events += ev
                if (ev is DinaStreamEvent.Delta) {
                    deltaArrived.complete(Unit)
                }
            }
        }

        channel.writeStringUtf8("data: {\"type\":\"delta\",\"text\":\"Part 1\"}\n\n")
        deltaArrived.await()
        job.cancel()
        job.join()
        channel.close()

        assertTrue(events.none { it is DinaStreamEvent.Failed })
        assertEquals(listOf(DinaStreamEvent.Delta("Part 1")), events)

        sseClient.close()
        apiClient.close()
    }

    @Test
    fun unauthorized401RefreshesTokenOnceViaSingleFlightAndRetriesStream() = runTest {
        var streamAttempts = 0
        val seenBearers = mutableListOf<String?>()
        val sseEngine = MockEngine { request ->
            streamAttempts += 1
            seenBearers += request.headers[HttpHeaders.Authorization]
            if (streamAttempts == 1) {
                respond(
                    content = """{"ok":false,"error":{"code":"unauthorized","message":"Expired"}}""",
                    status = HttpStatusCode.Unauthorized,
                    headers = jsonHeaders(),
                )
            } else {
                respond(
                    content = "data: {\"type\":\"delta\",\"text\":\"Recovered\"}\n\ndata: [DONE]\n\n",
                    status = HttpStatusCode.OK,
                    headers = sseHeaders(),
                )
            }
        }

        var refreshCalls = 0
        val apiClient = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = AuthTokenOwner(InMemoryRefreshTokenStore()),
            engine = MockEngine { request ->
                if (request.url.encodedPath == "/v1/auth/refresh") {
                    refreshCalls += 1
                    respond(
                        content = """{"ok":true,"data":{"accessToken":"acc-fresh","refreshToken":"ref-fresh"}}""",
                        status = HttpStatusCode.OK,
                        headers = jsonHeaders(),
                    )
                } else {
                    respond("{}", HttpStatusCode.NotFound, jsonHeaders())
                }
            },
        )
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore()).apply {
            setSessionTokens("acc-stale", "ref-old", persistRefresh = false)
        }
        val sseClient = DinaSseClient(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = owner,
            apiClient = apiClient,
            engine = sseEngine,
        )

        val events = sseClient.streamChat(
            request = DinaStreamRequest(text = "Hello", requestKey = "rk-401", locale = "en"),
        ).toList()

        assertEquals(2, streamAttempts)
        assertEquals(1, refreshCalls)
        assertEquals(listOf("Bearer acc-stale", "Bearer acc-fresh"), seenBearers)
        assertEquals("acc-fresh", owner.accessToken())
        assertEquals(
            listOf(
                DinaStreamEvent.Delta("Recovered"),
                DinaStreamEvent.Finished(null, null),
            ),
            events,
        )

        sseClient.close()
        apiClient.close()
    }

    @Test
    fun upgradeRequired426SignalsUpgradeAndEmitsFailedEvent() = runTest {
        val signal = UpgradeRequiredSignal()
        assertFalse(signal.required.value)
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore()).apply {
            setSessionTokens("acc-1", "ref-1", persistRefresh = false)
        }
        val apiClient = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = owner,
            engine = MockEngine { respond("{}", HttpStatusCode.OK, jsonHeaders()) },
        )
        val sseClient = DinaSseClient(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = owner,
            apiClient = apiClient,
            upgradeRequiredSignal = signal,
            engine = MockEngine {
                respond(
                    content = """{"ok":false,"error":{"code":"upgrade_required","message":"Please update app"}}""",
                    status = HttpStatusCode.UpgradeRequired,
                    headers = jsonHeaders(),
                )
            },
        )

        val events = sseClient.streamChat(
            request = DinaStreamRequest(text = "Hi", requestKey = "rk-426", locale = "en"),
        ).toList()

        assertTrue(signal.required.value)
        assertEquals(
            listOf(DinaStreamEvent.Failed(code = "upgrade_required", message = "Please update app", statusCode = 426)),
            events,
        )

        sseClient.close()
        apiClient.close()
    }

    @Test
    fun transientRefreshError503PreservesRefreshTokenAndDoesNotNotifySessionExpired() = runTest {
        val store = InMemoryRefreshTokenStore()
        val owner = AuthTokenOwner(store).apply {
            setSessionTokens("acc-old", "ref-keep", persistRefresh = true)
        }
        var expiredEmitted = false
        val collectExpired = launch(start = CoroutineStart.UNDISPATCHED) {
            owner.sessionExpiredEvents.first()
            expiredEmitted = true
        }
        val apiClient = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = owner,
            engine = MockEngine {
                respond(
                    content = """{"ok":false,"error":{"code":"unavailable","message":"Try later"}}""",
                    status = HttpStatusCode.ServiceUnavailable,
                    headers = jsonHeaders(),
                )
            },
        )
        val sseClient = DinaSseClient(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = owner,
            apiClient = apiClient,
            engine = MockEngine {
                respond(
                    content = """{"ok":false,"error":{"code":"unauthorized","message":"Expired"}}""",
                    status = HttpStatusCode.Unauthorized,
                    headers = jsonHeaders(),
                )
            },
        )

        val events = sseClient.streamChat(
            request = DinaStreamRequest(text = "Hi", requestKey = "rk-503", locale = "en"),
        ).toList()

        assertEquals("ref-keep", store.read())
        assertFalse(expiredEmitted)
        assertTrue(events.single() is DinaStreamEvent.Failed)
        assertEquals(503, (events.single() as DinaStreamEvent.Failed).statusCode)

        collectExpired.cancel()
        sseClient.close()
        apiClient.close()
    }

    @Test
    fun sendsCanonicalStrictPromptPayloadAndParsesNamedSseEvents() = runTest {
        var capturedBody = ""
        val convUuid = "11111111-1111-4111-8111-111111111111"
        val runUuid = "22222222-2222-4222-8222-222222222222"
        val sseEngine = MockEngine { request ->
            capturedBody = (request.body as? io.ktor.http.content.TextContent)?.text.orEmpty()
            val payload = listOf(
                "event: meta",
                """data: {"runId":"$runUuid","conversationId":"$convUuid","model":"gemini-2.0-flash"}""",
                "",
                "event: delta",
                """data: {"runId":"$runUuid","text":"Hello "}""",
                "",
                "event: delta",
                """data: {"runId":"$runUuid","text":"from Dina"}""",
                "",
                "event: done",
                """data: {"runId":"$runUuid","conversationId":"$convUuid","messageId":null,"finishReason":"stop"}""",
                "",
            ).joinToString("\n")
            respond(content = payload, status = HttpStatusCode.OK, headers = sseHeaders())
        }
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore()).apply {
            setSessionTokens("acc-live", "ref-live", persistRefresh = false)
        }
        val apiClient = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = owner,
            engine = MockEngine { respond("{}", HttpStatusCode.OK, jsonHeaders()) },
        )
        val sseClient = DinaSseClient(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = owner,
            apiClient = apiClient,
            engine = sseEngine,
        )

        val events = sseClient.streamChat(
            request = DinaStreamRequest(
                text = "Summarize today",
                chatId = convUuid,
                requestKey = "rk-strict",
                locale = "en",
            ),
        ).toList()

        assertTrue("Expected canonical prompt field, got $capturedBody", capturedBody.contains("\"prompt\":\"Summarize today\""))
        assertTrue("Expected conversationId field, got $capturedBody", capturedBody.contains("\"conversationId\":\"$convUuid\""))
        assertFalse("Must not send legacy requestKey field, got $capturedBody", capturedBody.contains("requestKey"))
        assertEquals(
            listOf(
                DinaStreamEvent.Metadata(chatId = convUuid, runId = runUuid),
                DinaStreamEvent.Delta("Hello "),
                DinaStreamEvent.Delta("from Dina"),
                DinaStreamEvent.Finished(chatId = convUuid, runId = runUuid),
            ),
            events,
        )
        sseClient.close()
        apiClient.close()
    }
}
