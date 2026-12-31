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
        )
    }

    @Test
    fun loadsMonthSummaryAndDays() = runTest(testDispatcher) {
        val client = buildClient { request ->
            if (request.method == HttpMethod.Get && request.url.encodedPath == "/v1/attendance/me") {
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
            if (request.url.encodedPath == "/v1/attendance/me/day") {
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
                request.method == HttpMethod.Post && request.url.encodedPath == "/v1/checkin/attempts" -> {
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
                request.method == HttpMethod.Post && request.url.encodedPath == "/v1/checkin/attempts/att-42/commit" -> {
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
            if (request.method == HttpMethod.Post && request.url.encodedPath == "/v1/checkin/attempts") {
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

    @Test
    fun gpsSuccessForwardsCoordinatesAndDecodesLivenessCredentials() = runTest(testDispatcher) {
        var capturedBody = ""
        val client = buildClient { request ->
            if (request.method == HttpMethod.Post && request.url.encodedPath == "/v1/checkin/attempts") {
                capturedBody = readBodyText(request.body)
                respond(
                    content = """
                        {
                          "ok": true,
                          "data": {
                            "attempt_id": "att-gps-1",
                            "action": "check_in",
                            "status": "requires_liveness",
                            "requires_liveness": true,
                            "requires_consent": false,
                            "geofence_status": "inside",
                            "liveness_region": "eu-west-1",
                            "liveness_access_key_id": "AKIA_TEST",
                            "liveness_secret_access_key": "SECRET_TEST",
                            "liveness_session_token": "TOKEN_TEST",
                            "liveness_expiration": "2026-12-26T12:00:00Z",
                            "liveness_session_id": "liveness-sess-1"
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

        val provider = object : CheckinLocationProvider {
            override suspend fun readCurrentFix(): LocationReadResult =
                LocationReadResult.Success(LocationFix(latitude = 30.0444, longitude = 31.2357, accuracyMeters = 8.5))
        }
        val vm = AttendanceViewModel(client, locationProvider = provider)
        vm.requestGpsCheckin(action = AttendanceUiState.ACTION_CHECK_IN)
        advanceUntilIdle()

        assertTrue(capturedBody.contains("30.0444"))
        assertTrue(capturedBody.contains("31.2357"))
        assertTrue(capturedBody.contains("8.5"))

        val state = vm.uiState.value
        assertFalse(state.isReadingLocation)
        assertNull(state.locationError)
        assertEquals(30.0444, state.lastLocationFix?.latitude)
        assertEquals("att-gps-1", state.activeAttempt?.attemptId)
        assertEquals("eu-west-1", state.activeAttempt?.livenessRegion)
        assertEquals("AKIA_TEST", state.activeAttempt?.livenessAccessKeyId)
        assertEquals("SECRET_TEST", state.activeAttempt?.livenessSecretAccessKey)
        assertEquals("TOKEN_TEST", state.activeAttempt?.livenessSessionToken)
        assertEquals("2026-12-26T12:00:00Z", state.activeAttempt?.livenessExpiration)
        assertEquals("liveness-sess-1", state.activeAttempt?.livenessSessionId)
        client.close()
    }

    @Test
    fun gpsPermissionMissingOpensLocationRationaleWithoutCallingApi() = runTest(testDispatcher) {
        var apiCalled = false
        val client = buildClient {
            apiCalled = true
            respond("{}", HttpStatusCode.OK, jsonHeaders())
        }
        val provider = object : CheckinLocationProvider {
            override suspend fun readCurrentFix(): LocationReadResult = LocationReadResult.PermissionMissing
        }
        val vm = AttendanceViewModel(client, locationProvider = provider)
        vm.requestGpsCheckin(action = AttendanceUiState.ACTION_CHECK_IN)
        advanceUntilIdle()

        assertFalse(apiCalled)
        assertTrue(vm.uiState.value.showLocationRationale)
        assertNull(vm.uiState.value.locationError)
        client.close()
    }

    @Test
    fun gpsCoarseOnlyAndUnavailableEnterRecoveryWithoutCallingApi() = runTest(testDispatcher) {
        var apiCalled = false
        val client = buildClient {
            apiCalled = true
            respond("{}", HttpStatusCode.OK, jsonHeaders())
        }

        val coarseProvider = object : CheckinLocationProvider {
            override suspend fun readCurrentFix(): LocationReadResult = LocationReadResult.CoarseOnly
        }
        val vmCoarse = AttendanceViewModel(client, locationProvider = coarseProvider)
        vmCoarse.requestGpsCheckin()
        advanceUntilIdle()
        assertFalse(apiCalled)
        assertEquals(LocationErrorKind.CoarseOnly, vmCoarse.uiState.value.locationError)
        assertFalse(vmCoarse.uiState.value.showLocationRationale)

        val unavailableProvider = object : CheckinLocationProvider {
            override suspend fun readCurrentFix(): LocationReadResult = LocationReadResult.Unavailable
        }
        val vmUnavailable = AttendanceViewModel(client, locationProvider = unavailableProvider)
        vmUnavailable.requestGpsCheckin()
        advanceUntilIdle()
        assertFalse(apiCalled)
        assertEquals(LocationErrorKind.Unavailable, vmUnavailable.uiState.value.locationError)

        vmUnavailable.onLocationPermissionResult(fineGranted = false, coarseGranted = false)
        assertEquals(LocationErrorKind.PermissionDenied, vmUnavailable.uiState.value.locationError)
        client.close()
    }

    @Test
    fun qrCodeScannedClosesScannerAndPostsQrToken() = runTest(testDispatcher) {
        var capturedBody = ""
        val client = buildClient { request ->
            when {
                request.method == HttpMethod.Post && request.url.encodedPath == "/v1/checkin/office-qr" -> {
                    capturedBody = readBodyText(request.body)
                    respond(
                        content = """{"ok":true,"data":{"redemptionId":"red-1","placeId":"pl-1","attendanceCounted":false}}""",
                        status = HttpStatusCode.OK,
                        headers = jsonHeaders(),
                    )
                }
                request.method == HttpMethod.Post && request.url.encodedPath == "/v1/checkin/attempts" -> {
                    capturedBody += "|" + readBodyText(request.body)
                    respond(
                        content = """
                            {
                              "ok": true,
                              "data": {
                                "attemptId": "att-qr-1",
                                "liveness": {
                                  "sessionId": "liv-1",
                                  "region": "eu-west-1",
                                  "expiresAt": "2026-12-26T12:00:00Z",
                                  "credentials": {
                                    "accessKeyId": "AKIA_CAMEL",
                                    "secretAccessKey": "SECRET_CAMEL",
                                    "sessionToken": "TOKEN_CAMEL",
                                    "expiration": "2026-12-26T12:00:00Z"
                                  }
                                }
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

        val vm = AttendanceViewModel(client)
        vm.requestOfficeQrScan(action = AttendanceUiState.ACTION_CHECK_IN, cameraGranted = false)
        assertTrue(vm.uiState.value.showCameraRationale)
        assertEquals(CameraCheckinStep.QrScan, vm.uiState.value.pendingCameraStep)

        vm.onCameraPermissionResult(granted = true)
        assertFalse(vm.uiState.value.showCameraRationale)
        assertTrue(vm.uiState.value.activeQrScanner)

        vm.onQrCodeScanned("  office-qr-123  ")
        advanceUntilIdle()

        assertFalse(vm.uiState.value.activeQrScanner)
        assertTrue(capturedBody.contains("office-qr-123"))
        assertEquals("att-qr-1", vm.uiState.value.activeAttempt?.attemptId)
        assertEquals("AKIA_CAMEL", vm.uiState.value.activeAttempt?.livenessAccessKeyId)
        client.close()
    }

    @Test
    fun faceLivenessCompletionCommitsAndFailureKeepsAttemptForRetry() = runTest(testDispatcher) {
        var commitCalled = false
        val client = buildClient { request ->
            when {
                request.method == HttpMethod.Post && request.url.encodedPath == "/v1/checkin/attempts" -> {
                    respond(
                        content = """
                            {
                              "ok": true,
                              "data": {
                                "attempt_id": "att-face-1",
                                "action": "check_in",
                                "status": "requires_liveness",
                                "requires_liveness": true
                              }
                            }
                        """.trimIndent(),
                        status = HttpStatusCode.OK,
                        headers = jsonHeaders(),
                    )
                }
                request.method == HttpMethod.Post && request.url.encodedPath == "/v1/checkin/attempts/att-face-1/commit" -> {
                    commitCalled = true
                    respond(
                        content = """
                            {
                              "ok": true,
                              "data": {
                                "attempt_id": "att-face-1",
                                "event_id": "ev-face-9",
                                "action": "check_in",
                                "status": "recorded",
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

        val vm = AttendanceViewModel(client)
        vm.startCheckinAttempt()
        advanceUntilIdle()

        vm.openFaceLiveness(cameraGranted = true)
        assertTrue(vm.uiState.value.activeFaceLiveness)

        vm.onFaceLivenessFailed(null)
        assertFalse(vm.uiState.value.activeFaceLiveness)
        assertEquals(AttendanceUiState.ERROR_LIVENESS_FAILED, vm.uiState.value.livenessErrorMessage)

        vm.onFaceLivenessFailed("Lighting too dim")
        assertFalse(vm.uiState.value.activeFaceLiveness)
        assertEquals("Lighting too dim", vm.uiState.value.livenessErrorMessage)
        assertNotNull(vm.uiState.value.activeAttempt)
        assertFalse(commitCalled)

        vm.openFaceLiveness(cameraGranted = false)
        assertTrue(vm.uiState.value.showCameraRationale)
        vm.onCameraPermissionResult(granted = false)
        assertEquals(AttendanceUiState.ERROR_CAMERA_PERMISSION_DENIED, vm.uiState.value.checkinErrorCode)
        assertEquals(AttendanceUiState.ERROR_CAMERA_PERMISSION_DENIED, vm.uiState.value.checkinErrorMessage)
        assertEquals(AttendanceUiState.ERROR_CAMERA_PERMISSION_DENIED, vm.uiState.value.livenessErrorMessage)

        vm.onQrCodeScanned("   ")
        assertEquals(AttendanceUiState.ERROR_INVALID_QR, vm.uiState.value.checkinErrorCode)
        assertEquals(AttendanceUiState.ERROR_INVALID_QR, vm.uiState.value.checkinErrorMessage)

        vm.openFaceLiveness(cameraGranted = true)
        assertTrue(vm.uiState.value.activeFaceLiveness)
        assertNull(vm.uiState.value.livenessErrorMessage)

        vm.onFaceLivenessCompleted()
        advanceUntilIdle()

        assertTrue(commitCalled)
        assertFalse(vm.uiState.value.activeFaceLiveness)
        assertNull(vm.uiState.value.activeAttempt)
        assertEquals("ev-face-9", vm.uiState.value.lastCommit?.eventId)
        client.close()
    }
}
