package space.thefive.hr.feature.approvals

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
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import java.io.IOException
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
import space.thefive.hr.core.network.ApprovalQueueItem
import space.thefive.hr.core.ui.UndoClass
import space.thefive.hr.core.ui.UndoController

@OptIn(ExperimentalCoroutinesApi::class)
class ApprovalsViewModelTest {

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
            retryDelayMillis = 0L,
        )
    }

    @Test
    fun loadsQueuePreservesPartialNoticesAndFiltersByBucketAndKind() = runTest(testDispatcher) {
        val client = buildClient { request ->
            if (request.method == HttpMethod.Get && request.url.encodedPath == "/v1/approvals") {
                respond(
                    """
                    {
                      "ok": true,
                      "data": {
                        "side": "hr",
                        "pending_count": 2,
                        "notices": ["Attendance source timed out"],
                        "items": [
                          {"id":"lv-1","kind":"leave","status":"pending","bucket":"needs_you","title":"Annual leave","requester_name":"Sara","raised_at":"2 h ago"},
                          {"id":"dn-1","kind":"dina","status":"pending","bucket":"needs_you","title":"Update shift","before_summary":"09:00","after_summary":"10:00"},
                          {"id":"ac-1","kind":"access","status":"pending","bucket":"waiting","title":"Payslips access","mine":true},
                          {"id":"lv-0","kind":"leave","status":"approved","bucket":"resolved","title":"Sick leave"}
                        ]
                      }
                    }
                    """.trimIndent(),
                    HttpStatusCode.OK,
                    jsonHeaders(),
                )
            } else {
                respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }

        val vm = ApprovalsViewModel(client)
        vm.loadQueue()
        advanceUntilIdle()

        val loaded = vm.uiState.value
        assertFalse(loaded.isLoading)
        assertEquals("hr", loaded.side)
        assertEquals(2, loaded.pendingCount)
        assertEquals(listOf("Attendance source timed out"), loaded.notices)
        assertEquals(listOf("lv-1", "dn-1"), loaded.filteredItems.map { it.id })

        vm.selectKind(ApprovalsKindFilter.Dina)
        assertEquals(listOf("dn-1"), vm.uiState.value.filteredItems.map { it.id })

        vm.selectKind(ApprovalsKindFilter.All)
        vm.selectBucket(ApprovalsBucket.Waiting)
        assertEquals(listOf("ac-1"), vm.uiState.value.filteredItems.map { it.id })

        vm.selectBucket(ApprovalsBucket.Resolved)
        assertEquals(listOf("lv-0"), vm.uiState.value.filteredItems.map { it.id })
        client.close()
    }

    @Test
    fun openDetailRevalidatesLiveStateAndStaleDinaProposalRefusesDecision() = runTest(testDispatcher) {
        var decisionCalled = false
        val client = buildClient { request ->
            when {
                request.method == HttpMethod.Get && request.url.encodedPath == "/v1/approvals/dina/dn-1" -> respond(
                    """
                    {
                      "ok": true,
                      "data": {
                        "id": "dn-1",
                        "kind": "dina",
                        "status": "pending",
                        "bucket": "needs_you",
                        "title": "Adjust shift start",
                        "before_summary": "09:00",
                        "after_summary": "10:00",
                        "is_stale": true,
                        "can_decide": true
                      }
                    }
                    """.trimIndent(),
                    HttpStatusCode.OK,
                    jsonHeaders(),
                )
                request.method == HttpMethod.Post && request.url.encodedPath.endsWith("/decision") -> {
                    decisionCalled = true
                    respond("{}", HttpStatusCode.OK, jsonHeaders())
                }
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }

        val vm = ApprovalsViewModel(client, UndoController())
        val initial = ApprovalQueueItem(
            id = "dn-1",
            kind = "dina",
            status = "pending",
            bucket = "needs_you",
            title = "Adjust shift start",
            isStale = false,
            canDecide = true,
        )
        vm.openDetail(initial)
        advanceUntilIdle()

        val detail = vm.uiState.value.selectedDetail
        assertNotNull(detail)
        assertTrue(detail!!.isStale)
        assertEquals("09:00", detail.beforeSummary)
        assertEquals("10:00", detail.afterSummary)

        vm.submitDecision("confirmed")
        advanceUntilIdle()

        assertFalse(decisionCalled)
        assertFalse(vm.uiState.value.isBusy)
        client.close()
    }

    @Test
    fun submitDecisionEmitsIrreversibleUndoToastAndRefreshesQueue() = runTest(testDispatcher) {
        var queueCalls = 0
        var capturedIdempotency: String? = null
        val client = buildClient { request ->
            when {
                request.method == HttpMethod.Get && request.url.encodedPath == "/v1/approvals" -> {
                    queueCalls += 1
                    val itemsJson = if (queueCalls == 1) {
                        """[{"id":"lv-1","kind":"leave","status":"pending","bucket":"needs_you","title":"Annual leave","can_decide":true}]"""
                    } else {
                        """[{"id":"lv-1","kind":"leave","status":"approved","bucket":"resolved","title":"Annual leave","can_decide":false}]"""
                    }
                    val pending = if (queueCalls == 1) 1 else 0
                    respond(
                        """{"ok":true,"data":{"side":"hr","pending_count":$pending,"items":$itemsJson}}""",
                        HttpStatusCode.OK,
                        jsonHeaders(),
                    )
                }
                request.method == HttpMethod.Get && request.url.encodedPath == "/v1/approvals/leave/lv-1" -> respond(
                    """{"ok":true,"data":{"id":"lv-1","kind":"leave","status":"pending","bucket":"needs_you","title":"Annual leave","can_decide":true}}""",
                    HttpStatusCode.OK,
                    jsonHeaders(),
                )
                request.method == HttpMethod.Post && request.url.encodedPath == "/v1/approvals/leave/lv-1/decision" -> {
                    capturedIdempotency = request.headers[ApiV1Client.HEADER_IDEMPOTENCY_KEY]
                    respond(
                        """{"ok":true,"data":{"id":"lv-1","status":"approved","decided_at":"2026-12-26T09:00:00Z"}}""",
                        HttpStatusCode.OK,
                        jsonHeaders(),
                    )
                }
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }

        val undoController = UndoController()
        val vm = ApprovalsViewModel(client, undoController)
        vm.loadQueue()
        advanceUntilIdle()

        vm.openDetail(vm.uiState.value.items.first())
        advanceUntilIdle()

        vm.onDecisionNoteChanged("a".repeat(600))
        assertEquals(ApprovalsUiState.MAX_NOTE_LENGTH, vm.uiState.value.decisionNote.length)

        vm.submitDecision("approved", savedMessage = "Saved", idempotencyKey = "idem-1")
        advanceUntilIdle()

        assertEquals("idem-1", capturedIdempotency)
        assertNull(vm.uiState.value.selectedDetail)
        assertEquals(0, vm.uiState.value.pendingCount)
        assertEquals("resolved", vm.uiState.value.items.first().bucket)
        assertEquals(UndoClass.IRREVERSIBLE, undoController.currentEvent.value?.undoClass)
        assertEquals("Saved", undoController.currentEvent.value?.message)
        client.close()
    }

    @Test
    fun markReceiptCheckedEmitsIrreversibleUndoToastAndRefreshesQueue() = runTest(testDispatcher) {
        var checkCalls = 0
        val client = buildClient { request ->
            when {
                request.method == HttpMethod.Get && request.url.encodedPath == "/v1/approvals" -> respond(
                    """{"ok":true,"data":{"side":"hr","pending_count":0,"items":[]}}""",
                    HttpStatusCode.OK,
                    jsonHeaders(),
                )
                request.method == HttpMethod.Get && request.url.encodedPath == "/v1/approvals/payroll/rc-1" -> respond(
                    """{"ok":true,"data":{"id":"rc-1","kind":"payroll","status":"pending","bucket":"needs_you","title":"Manual receipt","requires_manual_check":true,"can_decide":true}}""",
                    HttpStatusCode.OK,
                    jsonHeaders(),
                )
                request.method == HttpMethod.Post && request.url.encodedPath == "/v1/approvals/payroll/rc-1/check" -> {
                    checkCalls += 1
                    assertNotNull(request.headers[ApiV1Client.HEADER_IDEMPOTENCY_KEY])
                    respond(
                        """{"ok":true,"data":{"id":"rc-1","status":"checked"}}""",
                        HttpStatusCode.OK,
                        jsonHeaders(),
                    )
                }
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }

        val undoController = UndoController()
        val vm = ApprovalsViewModel(client, undoController)
        vm.openDetail(
            ApprovalQueueItem(
                id = "rc-1",
                kind = "payroll",
                status = "pending",
                bucket = "needs_you",
                title = "Manual receipt",
                requiresManualCheck = true,
            ),
        )
        advanceUntilIdle()

        vm.markReceiptChecked(savedMessage = "Saved")
        advanceUntilIdle()

        assertEquals(1, checkCalls)
        assertNull(vm.uiState.value.selectedDetail)
        assertEquals(UndoClass.IRREVERSIBLE, undoController.currentEvent.value?.undoClass)
        client.close()
    }

    @Test
    fun conflict409RefreshesLiveDetailAndQueueWhileKeepingInlineError() = runTest(testDispatcher) {
        var detailCalls = 0
        var queueCalls = 0
        val client = buildClient { request ->
            when {
                request.method == HttpMethod.Get && request.url.encodedPath == "/v1/approvals" -> {
                    queueCalls += 1
                    respond(
                        """{"ok":true,"data":{"side":"hr","pending_count":0,"items":[{"id":"dn-9","kind":"dina","status":"pending","bucket":"needs_you","title":"Salary update","is_stale":true}]}}""",
                        HttpStatusCode.OK,
                        jsonHeaders(),
                    )
                }
                request.method == HttpMethod.Get && request.url.encodedPath == "/v1/approvals/dina/dn-9" -> {
                    detailCalls += 1
                    val stale = detailCalls > 1
                    respond(
                        """{"ok":true,"data":{"id":"dn-9","kind":"dina","status":"pending","bucket":"needs_you","title":"Salary update","before_summary":"10,000","after_summary":"12,000","is_stale":$stale,"can_decide":true}}""",
                        HttpStatusCode.OK,
                        jsonHeaders(),
                    )
                }
                request.method == HttpMethod.Post && request.url.encodedPath == "/v1/approvals/dina/dn-9/decision" -> respond(
                    """{"ok":false,"error":{"code":"conflict","message":"Proposal changed on server"}}""",
                    HttpStatusCode.Conflict,
                    jsonHeaders(),
                )
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }

        val vm = ApprovalsViewModel(client, UndoController())
        vm.openDetail(
            ApprovalQueueItem(
                id = "dn-9",
                kind = "dina",
                status = "pending",
                bucket = "needs_you",
                title = "Salary update",
            ),
        )
        advanceUntilIdle()

        vm.submitDecision("confirmed")
        advanceUntilIdle()

        val state = vm.uiState.value
        assertNotNull(state.selectedDetail)
        assertTrue(state.selectedDetail!!.isStale)
        assertEquals("Proposal changed on server", state.detailError)
        assertEquals(2, detailCalls)
        assertEquals(1, queueCalls)
        client.close()
    }

    @Test
    fun handles403ByOpeningRequestAccessDialogAndSubmittingAccessRequest() = runTest(testDispatcher) {
        var submittedSection: String? = null
        val client = buildClient { request ->
            when {
                request.method == HttpMethod.Get && request.url.encodedPath == "/v1/approvals" -> respond(
                    """{"ok":false,"error":{"code":"forbidden","message":"Access denied"}}""",
                    HttpStatusCode.Forbidden,
                    jsonHeaders(),
                )
                request.method == HttpMethod.Post && request.url.encodedPath == "/v1/access-requests" -> {
                    submittedSection = "approvals"
                    respond(
                        """{"ok":true,"data":{"id":"ar-1","status":"pending"}}""",
                        HttpStatusCode.OK,
                        jsonHeaders(),
                    )
                }
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }

        val vm = ApprovalsViewModel(client)
        vm.loadQueue()
        advanceUntilIdle()

        assertTrue(vm.uiState.value.isDenied)
        assertTrue(vm.uiState.value.showRequestAccessDialog)

        vm.submitAccessRequest("Need approvals inbox")
        advanceUntilIdle()

        assertEquals("approvals", submittedSection)
        assertTrue(vm.uiState.value.accessRequestPending)
        client.close()
    }

    @Test
    fun detailValidationFailureBlocksDecisionsAndManualChecks() = runTest(testDispatcher) {
        var mutationCalls = 0
        var mode = "500"
        val client = buildClient { request ->
            when {
                request.method == HttpMethod.Get && request.url.encodedPath.startsWith("/v1/approvals/") -> {
                    if (mode == "network") {
                        throw IOException("offline")
                    }
                    respond(
                        """{"ok":false,"error":{"code":"server_error","message":"Validation unavailable"}}""",
                        HttpStatusCode.InternalServerError,
                        jsonHeaders(),
                    )
                }
                request.method == HttpMethod.Post -> {
                    mutationCalls += 1
                    respond("{}", HttpStatusCode.OK, jsonHeaders())
                }
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }

        val vm = ApprovalsViewModel(client, UndoController())
        val item = ApprovalQueueItem(
            id = "dn-err",
            kind = "dina",
            status = "pending",
            bucket = "needs_you",
            title = "Unvalidated Dina proposal",
            isStale = false,
            canDecide = true,
            requiresManualCheck = true,
        )

        vm.openDetail(item)
        advanceUntilIdle()

        assertFalse(vm.uiState.value.isDetailLoading)
        assertFalse(vm.uiState.value.isDetailValidated)
        assertEquals("Validation unavailable", vm.uiState.value.detailError)

        vm.submitDecision("confirmed")
        vm.markReceiptChecked()
        advanceUntilIdle()
        assertEquals(0, mutationCalls)

        mode = "network"
        vm.openDetail(item)
        advanceUntilIdle()

        assertFalse(vm.uiState.value.isDetailLoading)
        assertFalse(vm.uiState.value.isDetailValidated)
        assertNotNull(vm.uiState.value.detailError)

        vm.submitDecision("confirmed")
        vm.markReceiptChecked()
        advanceUntilIdle()
        assertEquals(0, mutationCalls)
        client.close()
    }

    @Test
    fun dismissingDetailBeforeFetchCompletesDoesNotReopenSelectedDetail() = runTest(testDispatcher) {
        val gate = CompletableDeferred<Unit>()
        val client = buildClient { request ->
            if (request.method == HttpMethod.Get && request.url.encodedPath == "/v1/approvals/dina/dn-race") {
                gate.await()
                respond(
                    """{"ok":true,"data":{"id":"dn-race","kind":"dina","status":"pending","bucket":"needs_you","title":"Updated live","is_stale":false,"can_decide":true}}""",
                    HttpStatusCode.OK,
                    jsonHeaders(),
                )
            } else {
                respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }

        val vm = ApprovalsViewModel(client)
        val item = ApprovalQueueItem(
            id = "dn-race",
            kind = "dina",
            status = "pending",
            bucket = "needs_you",
            title = "Initial",
        )
        vm.openDetail(item)
        assertNotNull(vm.uiState.value.selectedDetail)
        assertTrue(vm.uiState.value.isDetailLoading)
        assertFalse(vm.uiState.value.isDetailValidated)

        vm.dismissDetail()
        assertNull(vm.uiState.value.selectedDetail)

        gate.complete(Unit)
        advanceUntilIdle()

        assertNull(vm.uiState.value.selectedDetail)
        assertFalse(vm.uiState.value.isDetailLoading)
        client.close()
    }

    @Test
    fun canonicalNestedApprovalsUnwrapRevalidateLiveOn404AndNormalizeDecisionEnum() = runTest(testDispatcher) {
        var capturedDecisionBody: String? = null
        var queueFetches = 0
        val client = buildClient { request ->
            when {
                request.method == HttpMethod.Get && request.url.encodedPath == "/v1/approvals" -> {
                    queueFetches += 1
                    val itemsJson = if (queueFetches <= 2) {
                        """
                        [
                          {
                            "kind": "leave",
                            "request": {
                              "id": "lv-real-1",
                              "employeeId": "emp-1",
                              "employeeName": "Nadia Mansour",
                              "leaveTypeName": "Annual Leave",
                              "startDate": "2027-01-10",
                              "endDate": "2027-01-12",
                              "workdays": 3,
                              "status": "pending",
                              "reason": "Family trip",
                              "createdAt": "2026-12-28T09:00:00Z",
                              "canDecide": true
                            }
                          },
                          {
                            "kind": "attendance",
                            "request": {
                              "id": "att-real-1",
                              "employeeId": "emp-2",
                              "employeeName": "Omar Hassan",
                              "kind": "out",
                              "date": "2026-12-27",
                              "time": "17:30",
                              "reason": "Forgot checkout",
                              "createdAt": "2026-12-28T08:00:00Z",
                              "needsWitness": false
                            }
                          }
                        ]
                        """.trimIndent()
                    } else {
                        "[]"
                    }
                    respond(
                        """{"ok":true,"data":{"items":$itemsJson,"counts":{"total":${if (queueFetches <= 2) 2 else 0},"leave":1,"attendance":1}}}""",
                        HttpStatusCode.OK,
                        jsonHeaders(),
                    )
                }
                request.method == HttpMethod.Post && request.url.encodedPath == "/v1/approvals/leave/lv-real-1/decision" -> {
                    capturedDecisionBody = (request.body as? io.ktor.http.content.TextContent)?.text
                    respond(
                        """{"ok":true,"data":{"id":"lv-real-1","status":"approved","payrollRevisionPeriods":[]}}""",
                        HttpStatusCode.OK,
                        jsonHeaders(),
                    )
                }
                else -> respond("""{"ok":false,"error":{"code":"not_found","message":"Not found"}}""", HttpStatusCode.NotFound, jsonHeaders())
            }
        }

        val vm = ApprovalsViewModel(client, UndoController())
        vm.loadQueue()
        advanceUntilIdle()

        val items = vm.uiState.value.items
        assertEquals(2, items.size)
        assertEquals(2, vm.uiState.value.pendingCount)
        assertEquals("Annual Leave", items[0].title)
        assertEquals("Nadia Mansour", items[0].requesterName)
        assertEquals("2027-01-10 – 2027-01-12 • 3 d", items[0].detail)
        assertEquals("Check-out correction", items[1].title)
        assertEquals("Omar Hassan", items[1].requesterName)
        assertEquals("2026-12-27 • 17:30", items[1].detail)

        // Opening detail hits 404 on /v1/approvals/leave/lv-real-1, then re-validates live against GET /v1/approvals
        vm.openDetail(items[0])
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isDetailValidated)
        assertEquals("lv-real-1", vm.uiState.value.selectedDetail?.id)
        assertEquals(2, queueFetches)

        // Submitting "approved" normalizes to canonical server enum "approve"
        vm.submitDecision("approved")
        advanceUntilIdle()
        assertTrue("Expected canonical decision=approve, got $capturedDecisionBody", capturedDecisionBody?.contains("\"decision\":\"approve\"") == true)
        assertNull(vm.uiState.value.selectedDetail)
        assertEquals(3, queueFetches)
        client.close()
    }
}
