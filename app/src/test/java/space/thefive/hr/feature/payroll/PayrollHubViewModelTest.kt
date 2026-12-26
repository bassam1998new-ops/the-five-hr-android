package space.thefive.hr.feature.payroll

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
import io.ktor.http.content.OutgoingContent
import io.ktor.http.content.TextContent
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import space.thefive.hr.core.auth.AuthTokenOwner
import space.thefive.hr.core.auth.InMemoryRefreshTokenStore
import space.thefive.hr.core.network.ApiV1Client
import space.thefive.hr.core.ui.UndoClass
import space.thefive.hr.core.ui.UndoController

@OptIn(ExperimentalCoroutinesApi::class)
class PayrollHubViewModelTest {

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

    private fun readBodyText(body: OutgoingContent): String = when (body) {
        is OutgoingContent.ByteArrayContent -> body.bytes().decodeToString()
        is TextContent -> body.text
        else -> body.toString()
    }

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
    fun loadsRunsAndDetailAndBlocksApproveWhenBlockingBlockerExists() = runTest(testDispatcher) {
        var approveCalls = 0
        val client = buildClient { request ->
            when {
                request.method == HttpMethod.Get && request.url.encodedPath == "/v1/payroll/runs" -> respond(
                    """
                    {
                      "ok": true,
                      "data": {
                        "runs": [
                          {"id":"run-dec","period":"2026-12","status":"draft","headcount":4,"net_minor":4000000,"version":1},
                          {"id":"run-nov","period":"2026-11","status":"paid","headcount":4,"net_minor":3900000,"version":3}
                        ],
                        "grantor_count": 2
                      }
                    }
                    """.trimIndent(),
                    HttpStatusCode.OK,
                    jsonHeaders(),
                )
                request.method == HttpMethod.Get && request.url.encodedPath == "/v1/payroll/runs/run-dec" -> respond(
                    """
                    {
                      "ok": true,
                      "data": {
                        "run": {"id":"run-dec","period":"2026-12","status":"draft","headcount":4,"net_minor":4000000,"adjustments_count":1,"payday":"2026-12-28","version":1},
                        "blockers": [
                          {"id":"b-att","title":"Unresolved attendance hours","blocking":true,"draft_only":false,"affected_count":2}
                        ],
                        "employees": [
                          {"id":"item-1","employee_id":"emp-1","name":"Sara Ali","role":"Engineer","base_minor":1000000,"net_minor":1000000,"status":"ready"}
                        ],
                        "partial_notice": "Attendance sync incomplete"
                      }
                    }
                    """.trimIndent(),
                    HttpStatusCode.OK,
                    jsonHeaders(),
                )
                request.method == HttpMethod.Post && request.url.encodedPath.endsWith("/approve") -> {
                    approveCalls += 1
                    respond("{}", HttpStatusCode.OK, jsonHeaders())
                }
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }

        val vm = PayrollHubViewModel(client, UndoController())
        vm.loadRuns()
        advanceUntilIdle()

        val state = vm.uiState.value
        assertFalse(state.isLoading)
        assertEquals(2, state.runs.size)
        assertEquals("run-dec", state.selectedRunId)
        assertEquals("2026-12", state.runDetail?.run?.period)
        assertEquals("Attendance sync incomplete", state.runDetail?.partialNotice)
        assertTrue(state.hasBlockingBlockers)
        assertFalse(state.canApprove)
        assertFalse(state.canMarkPaid)
        assertTrue(state.canEditDraftItems)

        vm.requestCriticalAction(PayrollCriticalAction.Approve)
        assertNull(state.pendingCriticalAction)
        vm.confirmCriticalAction(savedMessage = "Approved")
        advanceUntilIdle()

        assertEquals(0, approveCalls)
        client.close()
    }

    @Test
    fun criticalConfirmApprovesPaysAndReopensWithIdempotencyKeyExpectedVersionAndIrreversibleToast() =
        runTest(testDispatcher) {
            val capturedBodies = mutableListOf<String>()
            val capturedIdempotency = mutableListOf<String?>()
            val client = buildClient { request ->
                val body = readBodyText(request.body)
                when {
                    request.method == HttpMethod.Get && request.url.encodedPath == "/v1/payroll/runs" -> respond(
                        """{"ok":true,"data":{"runs":[{"id":"run-1","period":"2026-12","status":"draft","headcount":2,"net_minor":2000000,"version":3}]}}""",
                        HttpStatusCode.OK,
                        jsonHeaders(),
                    )
                    request.method == HttpMethod.Get && request.url.encodedPath == "/v1/payroll/runs/run-1" -> respond(
                        """{"ok":true,"data":{"run":{"id":"run-1","period":"2026-12","status":"draft","headcount":2,"net_minor":2000000,"version":3},"blockers":[],"employees":[]}}""",
                        HttpStatusCode.OK,
                        jsonHeaders(),
                    )
                    request.method == HttpMethod.Post && request.url.encodedPath == "/v1/payroll/runs/run-1/approve" -> {
                        capturedBodies += body
                        capturedIdempotency += request.headers[ApiV1Client.HEADER_IDEMPOTENCY_KEY]
                        respond(
                            """{"ok":true,"data":{"run":{"id":"run-1","period":"2026-12","status":"approved","headcount":2,"net_minor":2000000,"version":4},"blockers":[{"id":"b-late","title":"Late timesheet","blocking":false,"draft_only":true,"affected_count":1}],"employees":[]}}""",
                            HttpStatusCode.OK,
                            jsonHeaders(),
                        )
                    }
                    request.method == HttpMethod.Post && request.url.encodedPath == "/v1/payroll/runs/run-1/pay" -> {
                        capturedBodies += body
                        capturedIdempotency += request.headers[ApiV1Client.HEADER_IDEMPOTENCY_KEY]
                        respond(
                            """{"ok":true,"data":{"run":{"id":"run-1","period":"2026-12","status":"paid","headcount":2,"net_minor":2000000,"paid_at":"2026-12-28","version":5},"blockers":[],"employees":[]}}""",
                            HttpStatusCode.OK,
                            jsonHeaders(),
                        )
                    }
                    request.method == HttpMethod.Post && request.url.encodedPath == "/v1/payroll/runs/run-1/reopen" -> {
                        capturedBodies += body
                        capturedIdempotency += request.headers[ApiV1Client.HEADER_IDEMPOTENCY_KEY]
                        respond(
                            """{"ok":true,"data":{"run":{"id":"run-1","period":"2026-12","status":"draft","headcount":2,"net_minor":2000000,"version":5},"blockers":[],"employees":[]}}""",
                            HttpStatusCode.OK,
                            jsonHeaders(),
                        )
                    }
                    else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
                }
            }

            val undoController = UndoController()
            val vm = PayrollHubViewModel(client, undoController)
            vm.loadRuns()
            advanceUntilIdle()

            // Approve (two-step confirm)
            vm.requestCriticalAction(PayrollCriticalAction.Approve)
            assertEquals(PayrollCriticalAction.Approve, vm.uiState.value.pendingCriticalAction)
            vm.confirmCriticalAction(savedMessage = "Payroll approved", idempotencyKey = "idem-app")
            advanceUntilIdle()

            assertNull(vm.uiState.value.pendingCriticalAction)
            assertEquals("approved", vm.uiState.value.runDetail?.run?.status)
            assertEquals("approved", vm.uiState.value.runs.first().status)
            assertTrue(vm.uiState.value.canMarkPaid)
            assertTrue(vm.uiState.value.canReopen)
            assertTrue(vm.uiState.value.hasDraftOnlyBlockers)
            assertEquals(UndoClass.IRREVERSIBLE, undoController.currentEvent.value?.undoClass)
            assertEquals("Payroll approved", undoController.currentEvent.value?.message)

            // Reopen to draft (from approved)
            vm.requestCriticalAction(PayrollCriticalAction.Reopen)
            assertEquals(PayrollCriticalAction.Reopen, vm.uiState.value.pendingCriticalAction)
            vm.confirmCriticalAction(savedMessage = "Reopened", idempotencyKey = "idem-reopen")
            advanceUntilIdle()
            assertEquals("draft", vm.uiState.value.runDetail?.run?.status)

            // Approve again then mark paid
            vm.requestCriticalAction(PayrollCriticalAction.Approve)
            vm.confirmCriticalAction(savedMessage = "Approved 2", idempotencyKey = "idem-app-2")
            advanceUntilIdle()

            vm.requestCriticalAction(PayrollCriticalAction.MarkPaid)
            vm.confirmCriticalAction(savedMessage = "Marked paid", idempotencyKey = "idem-pay")
            advanceUntilIdle()

            assertEquals("paid", vm.uiState.value.runDetail?.run?.status)
            assertEquals("2026-12-28", vm.uiState.value.runDetail?.run?.paidAt)
            assertEquals(UndoClass.IRREVERSIBLE, undoController.currentEvent.value?.undoClass)
            assertEquals("Marked paid", undoController.currentEvent.value?.message)
            assertEquals(listOf("idem-app", "idem-reopen", "idem-app-2", "idem-pay"), capturedIdempotency)
            assertTrue(capturedBodies[0].contains("\"expectedVersion\":3"))
            assertTrue(capturedBodies[1].contains("\"expectedVersion\":4"))
            assertTrue(capturedBodies[3].contains("\"expectedVersion\":4"))
            client.close()
        }

    @Test
    fun conflict409OnCriticalActionRefreshesLiveDetailAndSetsConflictMarker() = runTest(testDispatcher) {
        var detailCalls = 0
        val client = buildClient { request ->
            when {
                request.method == HttpMethod.Get && request.url.encodedPath == "/v1/payroll/runs" -> respond(
                    """{"ok":true,"data":{"runs":[{"id":"run-1","period":"2026-12","status":"draft","headcount":2,"net_minor":2000000,"version":1}]}}""",
                    HttpStatusCode.OK,
                    jsonHeaders(),
                )
                request.method == HttpMethod.Get && request.url.encodedPath == "/v1/payroll/runs/run-1" -> {
                    detailCalls += 1
                    val version = if (detailCalls == 1) 1 else 2
                    val net = if (detailCalls == 1) 2000000L else 2200000L
                    respond(
                        """{"ok":true,"data":{"run":{"id":"run-1","period":"2026-12","status":"draft","headcount":2,"net_minor":$net,"version":$version},"blockers":[],"employees":[]}}""",
                        HttpStatusCode.OK,
                        jsonHeaders(),
                    )
                }
                request.method == HttpMethod.Post && request.url.encodedPath == "/v1/payroll/runs/run-1/approve" -> respond(
                    """{"ok":false,"error":{"code":"conflict","message":"Run modified"}}""",
                    HttpStatusCode.Conflict,
                    jsonHeaders(),
                )
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }

        val vm = PayrollHubViewModel(client, UndoController())
        vm.loadRuns()
        advanceUntilIdle()

        vm.requestCriticalAction(PayrollCriticalAction.Approve)
        vm.confirmCriticalAction(savedMessage = "Approved")
        advanceUntilIdle()

        val state = vm.uiState.value
        assertFalse(state.isBusy)
        assertNull(state.pendingCriticalAction)
        assertEquals(PayrollHubUiState.ERROR_CONFLICT, state.errorMessage)
        assertEquals(2, detailCalls)
        assertEquals(2, state.runDetail?.run?.version)
        assertEquals(2200000L, state.runDetail?.run?.netMinor)
        client.close()
    }

    @Test
    fun adjustmentValidationRejectsInvalidInputsAndSubmitsIntegerMinorUnits() = runTest(testDispatcher) {
        var capturedAdjBody: String? = null
        var capturedIdem: String? = null
        val client = buildClient { request ->
            when {
                request.method == HttpMethod.Get && request.url.encodedPath == "/v1/payroll/runs" -> respond(
                    """{"ok":true,"data":{"runs":[{"id":"run-1","period":"2026-12","status":"draft","version":4}]}}""",
                    HttpStatusCode.OK,
                    jsonHeaders(),
                )
                request.method == HttpMethod.Get && request.url.encodedPath == "/v1/payroll/runs/run-1" -> respond(
                    """{"ok":true,"data":{"run":{"id":"run-1","period":"2026-12","status":"draft","version":4},"blockers":[],"employees":[{"id":"item-1","employee_id":"e-1","name":"Nadia","base_minor":1000000,"bonuses_minor":0,"net_minor":1000000,"currency":"SAR"}]}}""",
                    HttpStatusCode.OK,
                    jsonHeaders(),
                )
                request.method == HttpMethod.Post && request.url.encodedPath == "/v1/payroll/runs/run-1/items/item-1/adjustments" -> {
                    capturedAdjBody = readBodyText(request.body)
                    capturedIdem = request.headers[ApiV1Client.HEADER_IDEMPOTENCY_KEY]
                    respond(
                        """{"ok":true,"data":{"run":{"id":"run-1","period":"2026-12","status":"draft","adjustments_count":1,"net_minor":1012550,"version":5},"blockers":[],"employees":[{"id":"item-1","employee_id":"e-1","name":"Nadia","base_minor":1000000,"bonuses_minor":12550,"net_minor":1012550,"currency":"SAR"}]}}""",
                        HttpStatusCode.OK,
                        jsonHeaders(),
                    )
                }
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }

        val undoController = UndoController()
        val vm = PayrollHubViewModel(client, undoController)
        vm.loadRuns()
        advanceUntilIdle()

        vm.selectEmployee(vm.uiState.value.runDetail!!.employees.first())
        vm.openAdjustmentDialog()

        // Blank label rejected
        vm.onAdjustmentAmountChanged("125.50")
        vm.submitAdjustment(savedMessage = "Adjustment saved")
        assertEquals(PayrollHubUiState.ERROR_ADJUSTMENT_LABEL_REQUIRED, vm.uiState.value.adjustmentValidationError)
        assertNull(capturedAdjBody)

        // Invalid amounts rejected (zero, negative, >2 decimals, non-numeric)
        vm.onAdjustmentLabelChanged("Overtime")
        listOf("", "0", "0.00", "-25", "12.345", "abc").forEach { invalid ->
            vm.onAdjustmentAmountChanged(invalid)
            vm.submitAdjustment(savedMessage = "Adjustment saved")
            assertEquals(PayrollHubUiState.ERROR_ADJUSTMENT_AMOUNT_INVALID, vm.uiState.value.adjustmentValidationError)
        }
        assertNull(capturedAdjBody)

        // Valid decimal parsed strictly to integer minor units
        vm.onAdjustmentAmountChanged("125.50")
        vm.submitAdjustment(savedMessage = "Adjustment saved", idempotencyKey = "idem-adj-1")
        advanceUntilIdle()

        assertNotNull(capturedAdjBody)
        assertTrue(capturedAdjBody!!.contains("\"amountMinor\":12550"))
        assertTrue(capturedAdjBody!!.contains("\"expectedVersion\":4"))
        assertEquals("idem-adj-1", capturedIdem)
        assertFalse(vm.uiState.value.showAdjustmentDialog)
        assertEquals(1012550L, vm.uiState.value.selectedEmployee?.netMinor)
        assertEquals(UndoClass.IRREVERSIBLE, undoController.currentEvent.value?.undoClass)
        client.close()
    }

    @Test
    fun removeSelectedEmployeeUpdatesRunDetailAndEmitsToast() = runTest(testDispatcher) {
        var deleteCalled = false
        val client = buildClient { request ->
            when {
                request.method == HttpMethod.Get && request.url.encodedPath == "/v1/payroll/runs" -> respond(
                    """{"ok":true,"data":{"runs":[{"id":"run-1","period":"2026-12","status":"draft","headcount":1,"version":1}]}}""",
                    HttpStatusCode.OK,
                    jsonHeaders(),
                )
                request.method == HttpMethod.Get && request.url.encodedPath == "/v1/payroll/runs/run-1" -> respond(
                    """{"ok":true,"data":{"run":{"id":"run-1","period":"2026-12","status":"draft","headcount":1,"version":1},"blockers":[],"employees":[{"id":"item-1","employee_id":"e-1","name":"Omar","net_minor":900000}]}}""",
                    HttpStatusCode.OK,
                    jsonHeaders(),
                )
                request.method == HttpMethod.Delete && request.url.encodedPath == "/v1/payroll/runs/run-1/items/item-1" -> {
                    deleteCalled = true
                    respond(
                        """{"ok":true,"data":{"run":{"id":"run-1","period":"2026-12","status":"draft","headcount":0,"net_minor":0,"version":2},"blockers":[],"employees":[]}}""",
                        HttpStatusCode.OK,
                        jsonHeaders(),
                    )
                }
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }

        val undoController = UndoController()
        val vm = PayrollHubViewModel(client, undoController)
        vm.loadRuns()
        advanceUntilIdle()

        vm.selectEmployee(vm.uiState.value.runDetail!!.employees.first())
        vm.removeSelectedEmployee(savedMessage = "Removed")
        advanceUntilIdle()

        assertTrue(deleteCalled)
        assertNull(vm.uiState.value.selectedEmployee)
        assertTrue(vm.uiState.value.runDetail?.employees?.isEmpty() == true)
        assertEquals("Removed", undoController.currentEvent.value?.message)
        client.close()
    }

    @Test
    fun settingsTogglesRevertOptimisticallyOnFailureAnd409() = runTest(testDispatcher) {
        var patchMode = "409"
        val client = buildClient { request ->
            when {
                request.method == HttpMethod.Get && request.url.encodedPath == "/v1/payroll/settings" -> respond(
                    """{"ok":true,"data":{"default_currency":"SAR","payday_of_month":28,"auto_email_payslips":false,"require_attendance_sync":true,"version":3}}""",
                    HttpStatusCode.OK,
                    jsonHeaders(),
                )
                request.method == HttpMethod.Patch && request.url.encodedPath == "/v1/payroll/settings" -> {
                    if (patchMode == "409") {
                        respond(
                            """{"ok":false,"error":{"code":"conflict","message":"Changed"}}""",
                            HttpStatusCode.Conflict,
                            jsonHeaders(),
                        )
                    } else {
                        respond(
                            """{"ok":true,"data":{"default_currency":"SAR","payday_of_month":25,"auto_email_payslips":true,"require_attendance_sync":true,"version":4}}""",
                            HttpStatusCode.OK,
                            jsonHeaders(),
                        )
                    }
                }
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }

        val vm = PayrollHubViewModel(client)
        vm.openSettings()
        advanceUntilIdle()

        assertEquals(28, vm.uiState.value.settings?.paydayOfMonth)
        assertFalse(vm.uiState.value.settings?.autoEmailPayslips == true)

        vm.toggleAutoEmailPayslips(true)
        advanceUntilIdle()

        // Reverted on 409 conflict
        assertFalse(vm.uiState.value.settings?.autoEmailPayslips == true)
        assertEquals(PayrollHubUiState.ERROR_CONFLICT, vm.uiState.value.settingsError)

        // Invalid payday rejected locally
        vm.updatePaydayOfMonth(0)
        assertEquals(PayrollHubUiState.ERROR_PAYDAY_INVALID, vm.uiState.value.settingsError)

        // Valid save succeeds
        patchMode = "ok"
        vm.updatePaydayOfMonth(25)
        advanceUntilIdle()
        assertEquals(25, vm.uiState.value.settings?.paydayOfMonth)
        assertEquals(4, vm.uiState.value.settings?.version)
        assertNull(vm.uiState.value.settingsError)
        client.close()
    }

    @Test
    fun forbidden403OpensRequestAccessDialogForPayrollManageSection() = runTest(testDispatcher) {
        var capturedSection: String? = null
        val client = buildClient { request ->
            when {
                request.method == HttpMethod.Get && request.url.encodedPath == "/v1/payroll/runs" -> respond(
                    """{"ok":false,"error":{"code":"forbidden","message":"Access denied"}}""",
                    HttpStatusCode.Forbidden,
                    jsonHeaders(),
                )
                request.method == HttpMethod.Post && request.url.encodedPath == "/v1/access-requests" -> {
                    val body = readBodyText(request.body)
                    if (body.contains("payroll:manage")) {
                        capturedSection = "payroll:manage"
                    }
                    respond(
                        """{"ok":true,"data":{"id":"ar-1","status":"pending"}}""",
                        HttpStatusCode.OK,
                        jsonHeaders(),
                    )
                }
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }

        val vm = PayrollHubViewModel(client)
        vm.loadRuns()
        advanceUntilIdle()

        assertTrue(vm.uiState.value.isDenied)
        assertTrue(vm.uiState.value.showRequestAccessDialog)

        vm.submitAccessRequest("Need HR payroll access")
        advanceUntilIdle()

        assertEquals("payroll:manage", capturedSection)
        assertTrue(vm.uiState.value.accessRequestPending)
        client.close()
    }
}
