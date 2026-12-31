package space.thefive.hr.feature.dina

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.utils.io.ByteChannel
import io.ktor.utils.io.close
import io.ktor.utils.io.writeStringUtf8
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import space.thefive.hr.core.auth.AuthTokenOwner
import space.thefive.hr.core.auth.InMemoryRefreshTokenStore
import space.thefive.hr.core.network.ApiV1Client
import space.thefive.hr.core.network.DinaProposal
import space.thefive.hr.core.network.DinaSseClient
import space.thefive.hr.core.ui.UndoClass
import space.thefive.hr.core.ui.UndoController

@OptIn(ExperimentalCoroutinesApi::class)
class DinaViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun jsonHeaders() =
        headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())

    private fun sseHeaders() =
        headersOf(HttpHeaders.ContentType, ContentType.Text.EventStream.toString())

    private fun buildClient(
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
    ): ApiV1Client {
        val engine = MockEngine(
            MockEngineConfig().apply {
                dispatcher = testDispatcher
                addHandler(handler)
            },
        )
        return ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = AuthTokenOwner(InMemoryRefreshTokenStore()),
            languageProvider = { "en" },
            engine = engine,
            retryDelayMillis = 0L,
        )
    }

    private fun buildSseClient(
        apiClient: ApiV1Client,
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
    ): DinaSseClient {
        val engine = MockEngine(
            MockEngineConfig().apply {
                dispatcher = testDispatcher
                addHandler(handler)
            },
        )
        return DinaSseClient(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = AuthTokenOwner(InMemoryRefreshTokenStore()),
            apiClient = apiClient,
            languageProvider = { "en" },
            engine = engine,
        )
    }

    @Test
    fun sendMessageAccumulatesDeltasAppliesRetractAndEnforcesMessageMaxLength() = runTest(testDispatcher) {
        val apiClient = buildClient { respond("{}", HttpStatusCode.NotFound, jsonHeaders()) }
        val sseClient = buildSseClient(apiClient) {
            val ssePayload = listOf(
                """data: {"type":"started","chatId":"chat-1","runId":"run-1"}""",
                """data: {"type":"delta","text":"Draft "}""",
                """data: {"type":"delta","text":"answer"}""",
                """data: {"type":"retract","text":"Verified answer"}""",
                """data: {"type":"suggestions","suggestions":["Details","Export"]}""",
                """data: {"type":"done","chatId":"chat-1","runId":"run-1"}""",
            ).joinToString("\n\n", postfix = "\n\n")
            respond(content = ssePayload, status = HttpStatusCode.OK, headers = sseHeaders())
        }

        val vm = DinaViewModel(apiClient, sseClient)
        vm.onInputChanged("x".repeat(DinaUiState.DINA_MESSAGE_MAX + 250))
        assertEquals(DinaUiState.DINA_MESSAGE_MAX, vm.uiState.value.inputText.length)

        vm.onInputChanged("Who is off today?")
        vm.sendMessage()
        advanceUntilIdle()

        val state = vm.uiState.value
        assertEquals("chat-1", state.chatId)
        assertFalse(state.isStreaming)
        assertNull(state.activeRunId)
        assertEquals("", state.inputText)
        assertEquals(2, state.turns.size)
        assertTrue(state.turns[0].isUser)
        assertEquals("Who is off today?", state.turns[0].text)
        assertFalse(state.turns[1].isUser)
        assertFalse(state.turns[1].streaming)
        assertEquals("Verified answer", state.turns[1].text)
        assertEquals(listOf("Details", "Export"), state.turns[1].suggestions)

        sseClient.close()
        apiClient.close()
    }

    @Test
    fun stopStreamingCancelsStreamAndPostsRunCancellation() = runTest(testDispatcher) {
        var cancelCalledPath: String? = null
        val apiClient = buildClient { request ->
            if (request.method == HttpMethod.Post && request.url.encodedPath == "/v1/dina/runs/run-99/cancel") {
                cancelCalledPath = request.url.encodedPath
                respond("""{"ok":true,"data":{"cancelled":true,"runId":"run-99"}}""", HttpStatusCode.OK, jsonHeaders())
            } else {
                respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }
        val channel = ByteChannel(autoFlush = true)
        val sseClient = buildSseClient(apiClient) {
            respond(content = channel, status = HttpStatusCode.OK, headers = sseHeaders())
        }

        val vm = DinaViewModel(apiClient, sseClient)
        vm.sendMessage("Summarize payroll")
        channel.writeStringUtf8("data: {\"type\":\"started\",\"chatId\":\"chat-9\",\"runId\":\"run-99\"}\n\n")
        channel.writeStringUtf8("data: {\"type\":\"delta\",\"text\":\"Working...\"}\n\n")
        advanceUntilIdle()

        assertTrue(vm.uiState.value.isStreaming)
        assertEquals("run-99", vm.uiState.value.activeRunId)

        vm.stopStreaming()
        advanceUntilIdle()
        channel.close()

        assertFalse(vm.uiState.value.isStreaming)
        assertNull(vm.uiState.value.activeRunId)
        assertFalse(vm.uiState.value.turns.last().streaming)
        assertEquals("/v1/dina/runs/run-99/cancel", cancelCalledPath)

        sseClient.close()
        apiClient.close()
    }

    @Test
    fun proposalConfirmationEnforcesAi001StaleRefusalSuccessToastAnd409StaleMarking() = runTest(testDispatcher) {
        var decisionCalls = 0
        var mode = "ok"
        val apiClient = buildClient { request ->
            if (request.method == HttpMethod.Post && request.url.encodedPath.endsWith("/decision")) {
                decisionCalls += 1
                if (mode == "409") {
                    respond(
                        """{"ok":false,"error":{"code":"conflict","message":"Proposal changed on server"}}""",
                        HttpStatusCode.Conflict,
                        jsonHeaders(),
                    )
                } else {
                    respond(
                        """{"ok":true,"data":{"id":"prop-valid","status":"confirmed"}}""",
                        HttpStatusCode.OK,
                        jsonHeaders(),
                    )
                }
            } else {
                respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }
        val sseClient = buildSseClient(apiClient) {
            val payload = listOf(
                """data: {"type":"proposal","proposal":{"id":"prop-valid","kind":"dina","title":"Approve shift","before_summary":"09:00","after_summary":"10:00","is_stale":false}}""",
                """data: {"type":"done","chatId":"c-1","runId":"r-1"}""",
            ).joinToString("\n\n", postfix = "\n\n")
            respond(content = payload, status = HttpStatusCode.OK, headers = sseHeaders())
        }

        val undoController = UndoController()
        val vm = DinaViewModel(apiClient, sseClient, undoController = undoController)

        // Stale proposal must refuse immediately without calling backend
        val staleProposal = DinaProposal(id = "prop-stale", kind = "dina", title = "Old shift", isStale = true)
        vm.confirmProposal(staleProposal, savedMessage = "Saved")
        advanceUntilIdle()
        assertEquals(0, decisionCalls)
        assertNull(undoController.currentEvent.value)

        // Stream a live proposal and confirm it
        vm.sendMessage("Shift Omar to 10:00")
        advanceUntilIdle()
        val liveProposal = vm.uiState.value.turns.last().proposal!!
        assertFalse(liveProposal.isStale)

        vm.confirmProposal(liveProposal, savedMessage = "Saved")
        advanceUntilIdle()
        assertEquals(1, decisionCalls)
        assertTrue("prop-valid" in vm.uiState.value.savedProposalIds)
        assertEquals(UndoClass.IRREVERSIBLE, undoController.currentEvent.value?.undoClass)
        assertEquals("Saved", undoController.currentEvent.value?.message)

        // Re-confirming already saved proposal is refused
        vm.confirmProposal(liveProposal, savedMessage = "Saved")
        advanceUntilIdle()
        assertEquals(1, decisionCalls)

        // 409 Conflict marks proposal stale inline
        val conflictSse = buildSseClient(apiClient) {
            val payload = listOf(
                """data: {"type":"proposal","proposal":{"id":"prop-409","kind":"dina","title":"Update salary","is_stale":false}}""",
                """data: {"type":"done","chatId":"c-2","runId":"r-2"}""",
            ).joinToString("\n\n", postfix = "\n\n")
            respond(content = payload, status = HttpStatusCode.OK, headers = sseHeaders())
        }
        val vm2 = DinaViewModel(apiClient, conflictSse, undoController = UndoController())
        vm2.sendMessage("Adjust salary")
        advanceUntilIdle()
        mode = "409"
        val p409 = vm2.uiState.value.turns.last().proposal!!
        vm2.confirmProposal(p409)
        advanceUntilIdle()
        assertTrue(vm2.uiState.value.turns.last().proposal!!.isStale)
        assertFalse("prop-409" in vm2.uiState.value.savedProposalIds)
        assertEquals("Proposal changed on server", vm2.uiState.value.errorMessage)

        conflictSse.close()
        sseClient.close()
        apiClient.close()
    }

    @Test
    fun selectingHistoryThreadCancelsActiveStreamAndLoadsMessages() = runTest(testDispatcher) {
        val channel = ByteChannel(autoFlush = true)
        val apiClient = buildClient { request ->
            when {
                request.method == HttpMethod.Get && request.url.encodedPath == "/v1/dina/conversations" -> respond(
                    """{"ok":true,"data":{"conversations":[{"id":"t-7","title":"Leave inquiry","createdAt":"2026-12-28T08:00:00Z","updatedAt":"Today"}]}}""",
                    HttpStatusCode.OK,
                    jsonHeaders(),
                )
                request.method == HttpMethod.Get && request.url.encodedPath == "/v1/dina/conversations/t-7" -> respond(
                    """{"ok":true,"data":{"conversation":{"id":"t-7","title":"Leave inquiry","createdAt":"2026-12-28T08:00:00Z","updatedAt":"Today"},"messages":[{"id":"m1","role":"user","content":"Balance?","createdAt":"2026-12-28T08:00:00Z"},{"id":"m2","role":"assistant","content":"14 days remaining","createdAt":"2026-12-28T08:00:01Z"}]}}""",
                    HttpStatusCode.OK,
                    jsonHeaders(),
                )
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }
        val sseClient = buildSseClient(apiClient) {
            respond(content = channel, status = HttpStatusCode.OK, headers = sseHeaders())
        }

        val vm = DinaViewModel(apiClient, sseClient)
        vm.sendMessage("Streaming question")
        channel.writeStringUtf8("data: {\"type\":\"started\",\"chatId\":\"c-active\",\"runId\":\"r-active\"}\n\n")
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isStreaming)

        vm.openHistory()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.showHistorySheet)
        assertEquals(1, vm.uiState.value.threads.size)

        vm.selectThread("t-7")
        advanceUntilIdle()
        channel.close()

        val state = vm.uiState.value
        assertFalse(state.isStreaming)
        assertFalse(state.showHistorySheet)
        assertEquals("t-7", state.chatId)
        assertEquals(2, state.turns.size)
        assertEquals("Balance?", state.turns[0].text)
        assertEquals("14 days remaining", state.turns[1].text)

        sseClient.close()
        apiClient.close()
    }

    @Test
    fun settingsOptimisticTogglesRevertOnFailureAnd409AndResetRestoresDefaults() = runTest(testDispatcher) {
        var patchMode = "ok"
        val apiClient = buildClient { request ->
            when {
                request.method == HttpMethod.Get && request.url.encodedPath == "/v1/dina/memories" -> respond(
                    """{"ok":true,"data":{"memories":[{"id":"mem-1","scope":"personal","kind":"context","content":"Prefers morning shifts","sensitivity":"summary","expiresAt":"2027-12-28T00:00:00Z","createdAt":"2026-12-28T00:00:00Z","updatedAt":"2026-12-28T00:00:00Z"}]}}""",
                    HttpStatusCode.OK,
                    jsonHeaders(),
                )
                request.method == HttpMethod.Get && request.url.encodedPath == "/v1/dina/limits" -> respond(
                    """{"ok":true,"data":{"day":"2026-12-28","period":"2026-12","dailyUsed":2,"dailyLimit":50,"dailyRemaining":48,"monthlyCreditsUsed":12,"monthlyCreditsLimit":100,"monthlyCreditsRemaining":88,"isDailyLimitReached":false,"isMonthlyLimitReached":false}}""",
                    HttpStatusCode.OK,
                    jsonHeaders(),
                )
                request.method == HttpMethod.Patch && request.url.encodedPath == "/v1/dina/preferences" -> {
                    when (patchMode) {
                        "409" -> respond(
                            """{"ok":false,"error":{"code":"conflict","message":"Version conflict"}}""",
                            HttpStatusCode.Conflict,
                            jsonHeaders(),
                        )
                        "500" -> respond(
                            """{"ok":false,"error":{"code":"server_error","message":"Save failed"}}""",
                            HttpStatusCode.InternalServerError,
                            jsonHeaders(),
                        )
                        else -> respond(
                            """{"ok":true,"data":{"language":"ar","typing_sound":true,"send_vibration":false,"memory_enabled":true,"credits_used":12,"credits_limit":100,"memories":[{"id":"mem-1","content":"Prefers morning shifts"}],"permissions":["read_leave"],"version":2}}""",
                            HttpStatusCode.OK,
                            jsonHeaders(),
                        )
                    }
                }
                request.method == HttpMethod.Delete && request.url.encodedPath == "/v1/dina/memories/mem-1" -> respond(
                    """{"ok":true,"data":{"cancelled":true}}""",
                    HttpStatusCode.OK,
                    jsonHeaders(),
                )
                request.method == HttpMethod.Post && request.url.encodedPath == "/v1/dina/preferences/reset" -> respond(
                    """{"ok":true,"data":{"language":"auto","typing_sound":false,"send_vibration":false,"memory_enabled":true,"credits_used":12,"credits_limit":100,"memories":[],"permissions":["read_leave"],"version":3}}""",
                    HttpStatusCode.OK,
                    jsonHeaders(),
                )
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }
        val sseClient = buildSseClient(apiClient) { respond("", HttpStatusCode.OK, sseHeaders()) }

        val undoController = UndoController()
        val vm = DinaViewModel(apiClient, sseClient, undoController = undoController)
        vm.openSettings()
        advanceUntilIdle()

        assertTrue(vm.uiState.value.showSettingsSheet)
        assertNotNull(vm.uiState.value.preferences)
        assertEquals(1, vm.uiState.value.preferences!!.version)

        // Successful toggle updates version
        vm.toggleTypingSound(true)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.preferences!!.typingSound)
        assertEquals(2, vm.uiState.value.preferences!!.version)

        // 409 reverts optimistic toggle cleanly
        patchMode = "409"
        vm.toggleSendVibration(true)
        advanceUntilIdle()
        assertFalse(vm.uiState.value.preferences!!.sendVibration)
        assertEquals("Version conflict", vm.uiState.value.preferencesError)

        // Delete memory removes item
        vm.deleteMemory("mem-1")
        advanceUntilIdle()
        assertTrue(vm.uiState.value.preferences!!.memories.isEmpty())

        // Reset preferences
        vm.requestResetPreferences()
        assertTrue(vm.uiState.value.showResetConfirm)
        vm.confirmResetPreferences(savedMessage = "Preferences reset")
        advanceUntilIdle()
        assertFalse(vm.uiState.value.showResetConfirm)
        assertEquals("auto", vm.uiState.value.preferences!!.language)
        assertFalse(vm.uiState.value.preferences!!.typingSound)
        assertEquals("Preferences reset", undoController.currentEvent.value?.message)

        sseClient.close()
        apiClient.close()
    }

    @Test
    fun forbidden403FromStreamOpensRequestAccessDialogAndSubmitsAccessRequest() = runTest(testDispatcher) {
        var requestedSection: String? = null
        val apiClient = buildClient { request ->
            if (request.method == HttpMethod.Post && request.url.encodedPath == "/v1/access-requests") {
                requestedSection = "dina"
                respond("""{"ok":true,"data":{"id":"ar-dina","status":"pending"}}""", HttpStatusCode.OK, jsonHeaders())
            } else {
                respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }
        val sseClient = buildSseClient(apiClient) {
            respond(
                """{"ok":false,"error":{"code":"forbidden","message":"Dina disabled"}}""",
                HttpStatusCode.Forbidden,
                jsonHeaders(),
            )
        }

        val vm = DinaViewModel(apiClient, sseClient)
        vm.sendMessage("Show payroll")
        advanceUntilIdle()

        assertTrue(vm.uiState.value.isDenied)
        assertTrue(vm.uiState.value.showRequestAccessDialog)
        assertFalse(vm.uiState.value.isStreaming)

        vm.submitAccessRequest("Need Dina AI access")
        advanceUntilIdle()
        assertEquals("dina", requestedSection)
        assertTrue(vm.uiState.value.accessRequestPending)

        sseClient.close()
        apiClient.close()
    }
}
