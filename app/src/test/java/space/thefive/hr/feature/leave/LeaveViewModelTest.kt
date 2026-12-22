package space.thefive.hr.feature.leave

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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import space.thefive.hr.core.auth.AuthTokenOwner
import space.thefive.hr.core.auth.InMemoryRefreshTokenStore
import space.thefive.hr.core.network.ApiV1Client
import space.thefive.hr.core.ui.UndoClass
import space.thefive.hr.core.ui.UndoController

@OptIn(ExperimentalCoroutinesApi::class)
class LeaveViewModelTest {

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
        )
    }

    @Test
    fun loadsTypesBalancesAndRequests() = runTest(testDispatcher) {
        val client = buildClient { request ->
            when (request.url.encodedPath) {
                "/v1/leave/types" -> respond(
                    """{"ok":true,"data":{"items":[{"id":"lt-1","code":"annual","name":"Annual Leave","name_ar":"إجازة سنوية","paid":true}]}}""",
                    HttpStatusCode.OK,
                    jsonHeaders(),
                )
                "/v1/leave/balances" -> respond(
                    """{"ok":true,"data":{"year":2026,"items":[{"leave_type_id":"lt-1","leave_type_code":"annual","leave_type_name":"Annual Leave","entitled_days":21,"used_days":3,"pending_days":2,"remaining_days":16}]}}""",
                    HttpStatusCode.OK,
                    jsonHeaders(),
                )
                "/v1/leave/requests" -> respond(
                    """{"ok":true,"data":{"scope":"me","can_review_team":false,"items":[{"id":"lr-1","leave_type_id":"lt-1","leave_type_name":"Annual Leave","from_date":"2026-12-20","to_date":"2026-12-21","workdays":2,"status":"pending","is_own":true}]}}""",
                    HttpStatusCode.OK,
                    jsonHeaders(),
                )
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }

        val vm = LeaveViewModel(client)
        vm.loadLeave()
        advanceUntilIdle()

        val state = vm.uiState.value
        assertFalse(state.isLoading)
        assertEquals(1, state.types.size)
        assertEquals(1, state.balances.size)
        assertEquals(16.0, state.balances.first().remainingDays, 0.0)
        assertEquals(1, state.requests.size)
        assertEquals("lr-1", state.requests.first().id)
        client.close()
    }

    @Test
    fun fetchesWorkdaysPreviewAndSubmitsRequestWithIdempotencyKey() = runTest(testDispatcher) {
        var capturedCreateKey: String? = null
        val client = buildClient { request ->
            when {
                request.method == HttpMethod.Get && request.url.encodedPath == "/v1/leave/workdays" -> {
                    assertEquals("2026-12-20", request.url.parameters["from"])
                    assertEquals("2026-12-24", request.url.parameters["to"])
                    respond(
                        """{"ok":true,"data":{"from":"2026-12-20","to":"2026-12-24","workdays":5,"calendar_days":5,"weekend_days":0,"holiday_days":0}}""",
                        HttpStatusCode.OK,
                        jsonHeaders(),
                    )
                }
                request.method == HttpMethod.Post && request.url.encodedPath == "/v1/leave/requests" -> {
                    capturedCreateKey = request.headers[ApiV1Client.HEADER_IDEMPOTENCY_KEY]
                    respond(
                        """{"ok":true,"data":{"id":"lr-99","status":"pending","leave_type_id":"lt-1","leave_type_name":"Annual Leave","from_date":"2026-12-20","to_date":"2026-12-24","workdays":5,"reason":"Break"}}""",
                        HttpStatusCode.OK,
                        jsonHeaders(),
                    )
                }
                else -> respond("""{"ok":true,"data":{"items":[]}}""", HttpStatusCode.OK, jsonHeaders())
            }
        }

        val undoController = UndoController()
        val vm = LeaveViewModel(client, undoController)
        vm.openRequestDialog()
        vm.onFormTypeChanged("lt-1")
        vm.onFormFromDateChanged("2026-12-20")
        vm.onFormToDateChanged("2026-12-24")
        advanceUntilIdle()

        assertNotNull(vm.uiState.value.workdaysPreview)
        assertEquals(5.0, vm.uiState.value.workdaysPreview?.workdays ?: 0.0, 0.0)

        vm.onFormReasonChanged("Break")
        vm.submitLeaveRequest(idempotencyKey = "idem-submit-99")
        advanceUntilIdle()

        assertEquals("idem-submit-99", capturedCreateKey)
        assertFalse(vm.uiState.value.showRequestDialog)
        assertEquals("lr-99", vm.uiState.value.requests.first().id)
        assertEquals(UndoClass.SERVER_COMPENSATING, undoController.currentEvent.value?.undoClass)
        client.close()
    }

    @Test
    fun cancelsRequestAndShowsUndoToast() = runTest(testDispatcher) {
        var capturedCancelKey: String? = null
        val client = buildClient { request ->
            when {
                request.method == HttpMethod.Get && request.url.encodedPath == "/v1/leave/requests" -> respond(
                    """{"ok":true,"data":{"scope":"me","items":[{"id":"lr-1","leave_type_id":"lt-1","leave_type_name":"Annual Leave","from_date":"2026-12-20","to_date":"2026-12-21","workdays":2,"status":"pending","is_own":true}]}}""",
                    HttpStatusCode.OK,
                    jsonHeaders(),
                )
                request.method == HttpMethod.Post && request.url.encodedPath == "/v1/leave/requests/lr-1/cancel" -> {
                    capturedCancelKey = request.headers[ApiV1Client.HEADER_IDEMPOTENCY_KEY]
                    respond(
                        """{"ok":true,"data":{"id":"lr-1","status":"cancelled"}}""",
                        HttpStatusCode.OK,
                        jsonHeaders(),
                    )
                }
                else -> respond("""{"ok":true,"data":{"items":[]}}""", HttpStatusCode.OK, jsonHeaders())
            }
        }

        val undoController = UndoController()
        val vm = LeaveViewModel(client, undoController)
        vm.loadLeave()
        advanceUntilIdle()

        vm.cancelLeaveRequest("lr-1", idempotencyKey = "idem-cancel-1")
        advanceUntilIdle()

        assertEquals("idem-cancel-1", capturedCancelKey)
        assertEquals("cancelled", vm.uiState.value.requests.first().status)
        assertEquals(UndoClass.SERVER_COMPENSATING, undoController.currentEvent.value?.undoClass)
        client.close()
    }

    @Test
    fun approvesTeamRequestAndBlocksSelfApproval() = runTest(testDispatcher) {
        var capturedDecisionKey: String? = null
        val client = buildClient { request ->
            when {
                request.method == HttpMethod.Get && request.url.encodedPath == "/v1/leave/requests" -> respond(
                    """{"ok":true,"data":{"scope":"team","can_review_team":true,"items":[{"id":"lr-t1","leave_type_id":"lt-1","leave_type_name":"Annual","employee_name":"Mona","from_date":"2026-12-22","to_date":"2026-12-23","workdays":2,"status":"pending","is_own":false},{"id":"lr-own","leave_type_id":"lt-1","leave_type_name":"Annual","employee_name":"Me","from_date":"2026-12-24","to_date":"2026-12-24","workdays":1,"status":"pending","is_own":true}]}}""",
                    HttpStatusCode.OK,
                    jsonHeaders(),
                )
                request.method == HttpMethod.Post && request.url.encodedPath == "/v1/leave/requests/lr-t1/decision" -> {
                    capturedDecisionKey = request.headers[ApiV1Client.HEADER_IDEMPOTENCY_KEY]
                    respond(
                        """{"ok":true,"data":{"id":"lr-t1","status":"approved","decision":"approve","decision_note":"OK"}}""",
                        HttpStatusCode.OK,
                        jsonHeaders(),
                    )
                }
                else -> respond("""{"ok":true,"data":{"items":[]}}""", HttpStatusCode.OK, jsonHeaders())
            }
        }

        val vm = LeaveViewModel(client, UndoController())
        vm.loadLeave(scope = LeaveUiState.SCOPE_TEAM)
        advanceUntilIdle()

        // Self-approval blocked client-side
        vm.submitDecision("lr-own", LeaveUiState.DECISION_APPROVE)
        assertTrue(vm.uiState.value.selfApprovalBlocked)

        // Team approval succeeds with idempotency key
        vm.onDecisionNoteChanged("OK")
        vm.submitDecision("lr-t1", LeaveUiState.DECISION_APPROVE, idempotencyKey = "idem-dec-1")
        advanceUntilIdle()

        assertEquals("idem-dec-1", capturedDecisionKey)
        assertEquals("approved", vm.uiState.value.requests.first { it.id == "lr-t1" }.status)
        client.close()
    }

    @Test
    fun handles403TeamScopeByOpeningRequestAccessDialog() = runTest(testDispatcher) {
        val client = buildClient { request ->
            if (request.url.encodedPath == "/v1/leave/requests" && request.url.parameters["scope"] == "team") {
                respond(
                    """{"ok":false,"error":{"code":"forbidden","message":"Not authorized"}}""",
                    HttpStatusCode.Forbidden,
                    jsonHeaders(),
                )
            } else {
                respond("""{"ok":true,"data":{"items":[]}}""", HttpStatusCode.OK, jsonHeaders())
            }
        }

        val vm = LeaveViewModel(client)
        vm.selectScope(LeaveUiState.SCOPE_TEAM)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertTrue(state.teamAccessDenied)
        assertTrue(state.showRequestAccessDialog)
        assertFalse(state.canReviewTeam)
        client.close()
    }
}
