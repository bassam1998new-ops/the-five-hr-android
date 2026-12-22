package space.thefive.hr.feature.attendance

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
class AttendanceViewModelTest {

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
    fun loadsMonthSummaryAndDays() = runTest(testDispatcher) {
        val client = buildClient { request ->
            if (request.method == HttpMethod.Get && request.url.encodedPath == "/v1/attendance/month") {
                respond(
                    content = """
                        {
                          "ok": true,
                          "data": {
                            "month": "2026-12",
                            "summary": {
                              "present_days": 14,
                              "late_days": 2,
                              "absent_days": 1,
                              "leave_days": 1,
                              "total_minutes": 6720
                            },
                            "days": [
                              {
                                "date": "2026-12-22",
                                "status": "present",
                                "check_in_time": "09:04",
                                "check_out_time": "17:30",
                                "worked_minutes": 506,
                                "correction_pending": true
                              }
                            ]
                          }
                        }
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = jsonHeaders(),
                )
            } else {
                respond(
                    content = """{"ok":true,"data":{"items":[]}}""",
                    status = HttpStatusCode.OK,
                    headers = jsonHeaders(),
                )
            }
        }

        val vm = AttendanceViewModel(client)
        vm.loadMonth("2026-12")
        advanceUntilIdle()

        val state = vm.uiState.value
        assertFalse(state.isLoading)
        assertEquals("2026-12", state.month)
        assertEquals(14, state.summary?.presentDays)
        assertEquals(2, state.summary?.lateDays)
        assertEquals(1, state.summary?.absentDays)
        assertEquals(1, state.summary?.leaveDays)
        assertEquals(6720, state.summary?.totalMinutes)
        assertEquals(1, state.days.size)
        assertTrue(state.days.first().correctionPending)
        client.close()
    }

    @Test
    fun loadsDayDetailWithEvents() = runTest(testDispatcher) {
        val client = buildClient { request ->
            if (request.url.encodedPath == "/v1/attendance/day") {
                assertEquals("2026-12-22", request.url.parameters["date"])
                respond(
                    content = """
                        {
                          "ok": true,
                          "data": {
                            "date": "2026-12-22",
                            "status": "present",
                            "check_in_time": "09:02",
                            "check_out_time": "17:15",
                            "worked_minutes": 493,
                            "correction_pending": false,
                            "events": [
                              { "id": "e-1", "type": "check_in", "timestamp": "09:02", "verified": true }
                            ]
                          }
                        }
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = jsonHeaders(),
                )
            } else {
                respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }

        val vm = AttendanceViewModel(client)
        vm.loadDayDetail("2026-12-22")
        advanceUntilIdle()

        val detail = vm.uiState.value.selectedDay
        assertNotNull(detail)
        assertEquals("2026-12-22", detail?.date)
        assertEquals(1, detail?.events?.size)
        assertTrue(detail?.events?.first()?.verified == true)
        client.close()
    }

    @Test
    fun createsAndCommitsCheckinAttemptWithIdempotencyKey() = runTest(testDispatcher) {
        val capturedKeys = mutableMapOf<String, String?>()
        val client = buildClient { request ->
            when {
                request.method == HttpMethod.Post && request.url.encodedPath == "/v1/attendance/check-in/attempts" -> {
                    capturedKeys["create"] = request.headers[ApiV1Client.HEADER_IDEMPOTENCY_KEY]
                    respond(
                        content = """
                            {
                              "ok": true,
                              "data": {
                                "attempt_id": "att-42",
                                "action": "check_in",
                                "status": "requires_liveness",
                                "requires_liveness": true,
                                "requires_consent": false,
                                "geofence_status": "inside"
                              }
                            }
                        """.trimIndent(),
                        status = HttpStatusCode.OK,
                        headers = jsonHeaders(),
                    )
                }
                request.method == HttpMethod.Post && request.url.encodedPath == "/v1/attendance/check-in/attempts/att-42/commit" -> {
                    capturedKeys["commit"] = request.headers[ApiV1Client.HEADER_IDEMPOTENCY_KEY]
                    respond(
                        content = """
                            {
                              "ok": true,
                              "data": {
                                "attempt_id": "att-42",
                                "event_id": "ev-9",
                                "action": "check_in",
                                "status": "recorded",
                                "recorded_at": "09:05",
                                "counted": true
                              }
                            }
                        """.trimIndent(),
                        status = HttpStatusCode.OK,
                        headers = jsonHeaders(),
                    )
                }
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }

        val undoController = UndoController()
        val vm = AttendanceViewModel(client, undoController)
        vm.startCheckinAttempt(action = AttendanceUiState.ACTION_CHECK_IN, idempotencyKey = "idem-create-1")
        advanceUntilIdle()

        assertEquals("att-42", vm.uiState.value.activeAttempt?.attemptId)
        assertTrue(vm.uiState.value.activeAttempt?.requiresLiveness == true)
        assertEquals("idem-create-1", capturedKeys["create"])

        vm.commitCheckinAttempt(
            livenessPassed = true,
            consentGranted = true,
            toastMessage = "Checked in",
            idempotencyKey = "idem-commit-1",
        )
        advanceUntilIdle()

        assertNull(vm.uiState.value.activeAttempt)
        assertEquals("ev-9", vm.uiState.value.lastCommit?.eventId)
        assertEquals(AttendanceUiState.ACTION_CHECK_OUT, vm.uiState.value.checkinAction)
        assertEquals("idem-commit-1", capturedKeys["commit"])
        assertEquals(UndoClass.IRREVERSIBLE, undoController.currentEvent.value?.undoClass)
        client.close()
    }

    @Test
    fun handlesBiometricConsentRefusal() = runTest(testDispatcher) {
        val client = buildClient { request ->
            if (request.method == HttpMethod.Post && request.url.encodedPath == "/v1/attendance/check-in/attempts") {
                respond(
                    content = """
                        {
                          "ok": false,
                          "error": {
                            "code": "biometric_consent_required",
                            "message": "Biometric consent is required before check-in."
                          }
                        }
                    """.trimIndent(),
                    status = HttpStatusCode.Forbidden,
                    headers = jsonHeaders(),
                )
            } else {
                respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }

        val vm = AttendanceViewModel(client)
        vm.startCheckinAttempt(idempotencyKey = "idem-consent-1")
        advanceUntilIdle()

        val state = vm.uiState.value
        assertTrue(state.biometricConsentRequired)
        assertEquals("biometric_consent_required", state.checkinErrorCode)
        assertNotNull(state.checkinErrorMessage)
        assertNull(state.activeAttempt)
        client.close()
    }

    @Test
    fun submitsCorrectionRequestWithIdempotencyKey() = runTest(testDispatcher) {
        var capturedKey: String? = null
        val client = buildClient { request ->
            if (request.method == HttpMethod.Post && request.url.encodedPath == "/v1/attendance/corrections") {
                capturedKey = request.headers[ApiV1Client.HEADER_IDEMPOTENCY_KEY]
                respond(
                    content = """
                        {
                          "ok": true,
                          "data": {
                            "id": "cor-7",
                            "status": "pending",
                            "date": "2026-12-21",
                            "correction_type": "check_in",
                            "requested_time": "09:00",
                            "reason": "Badge reader offline"
                          }
                        }
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = jsonHeaders(),
                )
            } else {
                respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }

        val vm = AttendanceViewModel(client)
        vm.openCorrectionDialog("2026-12-21")
        vm.onCorrectionTypeChanged(AttendanceUiState.CORRECTION_CHECK_IN)
        vm.onCorrectionTimeChanged("09:00")
        vm.onCorrectionReasonChanged("Badge reader offline")
        vm.submitCorrection(idempotencyKey = "idem-cor-1")
        advanceUntilIdle()

        val state = vm.uiState.value
        assertEquals("idem-cor-1", capturedKey)
        assertFalse(state.showCorrectionDialog)
        assertTrue(state.correctionSubmittedSuccess)
        assertEquals(1, state.corrections.size)
        assertEquals("cor-7", state.corrections.first().id)
        client.close()
    }
}
