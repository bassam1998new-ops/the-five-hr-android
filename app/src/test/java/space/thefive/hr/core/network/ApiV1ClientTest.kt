package space.thefive.hr.core.network

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import space.thefive.hr.core.auth.AuthTokenOwner
import space.thefive.hr.core.auth.InMemoryRefreshTokenStore
import space.thefive.hr.core.config.UpgradeRequiredSignal
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger

class ApiV1ClientTest {

    @Test
    fun healthLiveSendsRequestIdAndLanguageWithoutAuthorization() = runTest {
        var captured: HttpRequestData? = null
        val engine = MockEngine { request ->
            captured = request
            respond(
                content = """{"ok":true,"data":{"status":"ok","service":"api"},"request_id":"req-srv-1"}""",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
            )
        }
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore()).apply {
            setSessionTokens("secret-access", "secret-refresh", persistRefresh = false)
        }
        val client = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = owner,
            languageProvider = { "ar" },
            appVersion = "1.0.0+1",
            requestIdProvider = { "req-client-1" },
            engine = engine,
        )

        val result = client.fetchHealthLive()
        client.close()

        assertTrue(result is ApiResult.Success)
        val success = result as ApiResult.Success
        assertEquals("ok", success.data.status)
        assertEquals("req-srv-1", success.requestId)

        val req = checkNotNull(captured)
        assertEquals("https://api.staging.thefive.space/health/live", req.url.toString())
        assertEquals("req-client-1", req.headers[ApiV1Client.HEADER_REQUEST_ID])
        assertEquals("1.0.0+1", req.headers[ApiV1Client.HEADER_APP_VERSION])
        assertEquals("ar", req.headers[HttpHeaders.AcceptLanguage])
        assertNull(req.headers[HttpHeaders.Authorization])
    }

    @Test
    fun appConfigSendsVersionCodeHeaderAndDecodesCamelCaseIgnoringUnknownFields() = runTest {
        var captured: HttpRequestData? = null
        val engine = MockEngine { request ->
            captured = request
            respond(
                content = """
                    {
                      "ok": true,
                      "data": {
                        "platform": "android",
                        "minSupportedCode": 12,
                        "recommendedCode": 18,
                        "latestCode": 20,
                        "latestName": "1.2.0",
                        "updateUrl": "https://staging.example.com/builds/latest.apk",
                        "maintenanceEnabled": false,
                        "maintenanceTitleEn": "Maintenance",
                        "maintenanceTitleAr": "صيانة",
                        "maintenanceBodyEn": "Soon",
                        "maintenanceBodyAr": "قريباً",
                        "featureFlags": { "newShell": true }
                      },
                      "meta": { "requestId": "req-cfg-srv" }
                    }
                """.trimIndent(),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
            )
        }
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore()).apply {
            setSessionTokens("secret-access", "secret-refresh", persistRefresh = false)
        }
        val client = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = owner,
            languageProvider = { "en" },
            appVersion = "1.0.0+7",
            appVersionCode = 7,
            requestIdProvider = { "req-cfg-client" },
            engine = engine,
        )

        val result = client.fetchAppConfig()
        client.close()

        assertTrue(result is ApiResult.Success)
        val success = result as ApiResult.Success
        assertEquals("req-cfg-srv", success.requestId)
        assertEquals("android", success.data.platform)
        assertEquals(12, success.data.minSupportedCode)
        assertEquals(18, success.data.recommendedCode)
        assertEquals(20, success.data.latestCode)
        assertEquals("1.2.0", success.data.latestName)
        assertEquals("https://staging.example.com/builds/latest.apk", success.data.updateUrl)
        assertEquals(false, success.data.maintenanceEnabled)

        val req = checkNotNull(captured)
        assertEquals("https://api.staging.thefive.space/v1/config?platform=android", req.url.toString())
        assertEquals("7", req.headers[ApiV1Client.HEADER_APP_VERSION_CODE])
        assertNull(req.headers[HttpHeaders.Authorization])
    }

    @Test
    fun sessionSendsBearerTokenAndDecodesSuccessEnvelope() = runTest {
        var captured: HttpRequestData? = null
        val engine = MockEngine { request ->
            captured = request
            respond(
                content = """{"ok":true,"data":{"authenticated":true,"user_id":"u-1","workplace_id":"org-1","locale":"en"},"request_id":"req-2"}""",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
            )
        }
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore()).apply {
            setSessionTokens("access-token-abc", "refresh-token-xyz", persistRefresh = false)
        }
        val client = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = owner,
            languageProvider = { "en" },
            requestIdProvider = { "req-2" },
            engine = engine,
        )

        val result = client.fetchSession()
        client.close()

        assertTrue(result is ApiResult.Success)
        val success = result as ApiResult.Success
        assertTrue(success.data.authenticated)
        assertEquals("u-1", success.data.userId)
        assertEquals("org-1", success.data.workplaceId)

        val req = checkNotNull(captured)
        assertEquals("Bearer access-token-abc", req.headers[HttpHeaders.Authorization])
        assertEquals("en", req.headers[HttpHeaders.AcceptLanguage])
        assertEquals("req-2", req.headers[ApiV1Client.HEADER_REQUEST_ID])
    }

    @Test
    fun decodesRefusalEnvelopeCleanly() = runTest {
        val engine = MockEngine {
            respond(
                content = """{"ok":false,"error":{"code":"upgrade_required","message":"Please update the app"},"request_id":"req-426"}""",
                status = HttpStatusCode.UpgradeRequired,
                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
            )
        }
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore())
        val client = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = owner,
            requestIdProvider = { "req-client-426" },
            engine = engine,
        )

        val result = client.fetchHealthLive()
        client.close()

        assertTrue(result is ApiResult.Failure)
        val failure = result as ApiResult.Failure
        assertEquals("upgrade_required", failure.code)
        assertEquals("Please update the app", failure.message)
        assertEquals("req-426", failure.requestId)
        assertEquals(426, failure.statusCode)
    }

    @Test
    fun signInPostsJsonWithoutAuthorizationAndDecodesTokens() = runTest {
        var captured: HttpRequestData? = null
        val engine = MockEngine { request ->
            captured = request
            respond(
                content = """{"ok":true,"data":{"accessToken":"acc-1","refreshToken":"ref-1","expiresIn":3600,"userId":"u-1","email":"owner@example.com"},"meta":{"requestId":"req-signin"}}""",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
            )
        }
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore())
        val client = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = owner,
            languageProvider = { "en" },
            requestIdProvider = { "req-signin-client" },
            engine = engine,
        )

        val result = client.signIn(SignInRequest(email = "owner@example.com", password = "Password123!"))
        client.close()

        assertTrue(result is ApiResult.Success)
        val success = result as ApiResult.Success
        assertEquals("acc-1", success.data.accessToken)
        assertEquals("ref-1", success.data.refreshToken)
        assertEquals("req-signin", success.requestId)

        val req = checkNotNull(captured)
        assertEquals(HttpMethod.Post, req.method)
        assertEquals("https://api.staging.thefive.space/v1/auth/sign-in", req.url.toString())
        assertNull(req.headers[HttpHeaders.Authorization])
    }

    @Test
    fun confirmAccountDeletionSendsBearerAndIdempotencyKeyHeader() = runTest {
        var captured: HttpRequestData? = null
        val engine = MockEngine { request ->
            captured = request
            respond(
                content = """{"ok":true,"data":{"deleted":true,"removes":["login"],"keeps":["payroll"]},"meta":{"requestId":"req-del"}}""",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
            )
        }
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore()).apply {
            setSessionTokens("acc-del", "ref-del", persistRefresh = false)
        }
        val client = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = owner,
            requestIdProvider = { "req-del-client" },
            engine = engine,
        )

        val result = client.confirmAccountDeletion(
            request = AccountDeletionConfirmRequest(confirm = "DELETE"),
            idempotencyKey = "idem-delete-1",
        )
        client.close()

        assertTrue(result is ApiResult.Success)
        val success = result as ApiResult.Success
        assertTrue(success.data.deleted)

        val req = checkNotNull(captured)
        assertEquals(HttpMethod.Post, req.method)
        assertEquals("https://api.staging.thefive.space/v1/account/deletion", req.url.toString())
        assertEquals("Bearer acc-del", req.headers[HttpHeaders.Authorization])
        assertEquals("idem-delete-1", req.headers[ApiV1Client.HEADER_IDEMPOTENCY_KEY])
    }

    @Test
    fun fetchHomeSendsBearerAndDecodesDashboardCamelCaseAndSnakeCase() = runTest {
        var captured: HttpRequestData? = null
        val engine = MockEngine { request ->
            captured = request
            respond(
                content = """
                    {
                      "ok": true,
                      "data": {
                        "today_attendance": { "status": "checked_in", "check_in_time": "09:02" },
                        "weekSummary": { "daysPresent": 3, "daysExpected": 5, "totalMinutes": 1440 },
                        "pendingApprovalsCount": 2,
                        "unread_notifications_count": 4,
                        "recentActivity": [
                          { "id": "a-1", "title": "Checked in", "status": "present" }
                        ],
                        "viewer": { "displayName": "Nadia" }
                      },
                      "meta": { "requestId": "req-home-1" }
                    }
                """.trimIndent(),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
            )
        }
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore()).apply {
            setSessionTokens("acc-home", "ref-home", persistRefresh = false)
        }
        val client = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = owner,
            languageProvider = { "en" },
            requestIdProvider = { "req-home-client" },
            engine = engine,
        )

        val result = client.fetchHome()
        client.close()

        assertTrue(result is ApiResult.Success)
        val data = (result as ApiResult.Success).data
        assertEquals("checked_in", data.todayAttendance?.status)
        assertEquals("09:02", data.todayAttendance?.checkInTime)
        assertEquals(3, data.weekSummary?.daysPresent)
        assertEquals(5, data.weekSummary?.daysExpected)
        assertEquals(2, data.pendingApprovalsCount)
        assertEquals(4, data.unreadNotificationsCount)
        assertEquals(1, data.recentActivity.size)
        assertEquals("Nadia", data.viewer?.displayName)

        val req = checkNotNull(captured)
        assertEquals(HttpMethod.Get, req.method)
        assertEquals("https://api.staging.thefive.space/v1/home", req.url.toString())
        assertEquals("Bearer acc-home", req.headers[HttpHeaders.Authorization])
    }

    @Test
    fun revokeSessionUsesDeleteMethodWithBearerToken() = runTest {
        var captured: HttpRequestData? = null
        val engine = MockEngine { request ->
            captured = request
            respond(
                content = """{"ok":true,"data":{"revoked":true,"sessionId":"sess-99"},"meta":{"requestId":"req-rev-1"}}""",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
            )
        }
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore()).apply {
            setSessionTokens("acc-sess", "ref-sess", persistRefresh = false)
        }
        val client = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = owner,
            languageProvider = { "en" },
            requestIdProvider = { "req-rev-client" },
            engine = engine,
        )

        val result = client.revokeSession("sess-99")
        client.close()

        assertTrue(result is ApiResult.Success)
        val success = result as ApiResult.Success
        assertTrue(success.data.revoked)
        assertEquals("sess-99", success.data.sessionId)

        val req = checkNotNull(captured)
        assertEquals(HttpMethod.Delete, req.method)
        assertEquals("https://api.staging.thefive.space/v1/account/sessions/sess-99", req.url.toString())
        assertEquals("Bearer acc-sess", req.headers[HttpHeaders.Authorization])
    }

    @Test
    fun fetchNotificationsSendsFilterQueryAndDecodesSnakeAndCamelCase() = runTest {
        var captured: HttpRequestData? = null
        val engine = MockEngine { request ->
            captured = request
            respond(
                content = """
                    {
                      "ok": true,
                      "data": {
                        "items": [
                          {
                            "id": "n-1",
                            "type": "approval",
                            "title": "New request",
                            "body": "Waiting",
                            "read_at": null,
                            "created_at": "2026-12-22T09:00:00Z",
                            "target_id": "req-9",
                            "target_section": "requests"
                          }
                        ],
                        "unread_count": 3
                      },
                      "meta": { "requestId": "req-notif-1" }
                    }
                """.trimIndent(),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
            )
        }
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore()).apply {
            setSessionTokens("acc-notif", "ref-notif", persistRefresh = false)
        }
        val client = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = owner,
            languageProvider = { "en" },
            requestIdProvider = { "req-notif-client" },
            engine = engine,
        )

        val result = client.fetchNotifications(filter = "unread")
        client.close()

        assertTrue(result is ApiResult.Success)
        val data = (result as ApiResult.Success).data
        assertEquals(3, data.unreadCount)
        assertEquals(1, data.items.size)
        assertEquals("req-9", data.items.first().targetId)
        assertEquals("requests", data.items.first().targetSection)
        assertTrue(data.items.first().isUnread)

        val req = checkNotNull(captured)
        assertEquals(HttpMethod.Get, req.method)
        assertEquals("https://api.staging.thefive.space/v1/notifications?filter=unread", req.url.toString())
        assertEquals("Bearer acc-notif", req.headers[HttpHeaders.Authorization])
    }

    @Test
    fun registerPushTokenUsesPutEnvelopeWithBearerAndIdempotencyKey() = runTest {
        var captured: HttpRequestData? = null
        val engine = MockEngine { request ->
            captured = request
            respond(
                content = """{"ok":true,"data":{"registered":true,"device_id":"dev-1"},"meta":{"requestId":"req-push-1"}}""",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
            )
        }
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore()).apply {
            setSessionTokens("acc-push", "ref-push", persistRefresh = false)
        }
        val client = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = owner,
            languageProvider = { "ar" },
            requestIdProvider = { "req-push-client" },
            engine = engine,
        )

        val result = client.registerPushToken(
            request = RegisterPushTokenRequest(
                deviceId = "dev-1",
                platform = "android",
                appId = "space.thefive.hr",
                fcmToken = "fcm-token-test",
                appVersionCode = 12,
                locale = "ar",
            ),
            idempotencyKey = "idem-push-1",
        )
        client.close()

        assertTrue(result is ApiResult.Success)
        val success = result as ApiResult.Success
        assertTrue(success.data.registered)
        assertEquals("dev-1", success.data.deviceId)

        val req = checkNotNull(captured)
        assertEquals(HttpMethod.Put, req.method)
        assertEquals("https://api.staging.thefive.space/v1/push/tokens", req.url.toString())
        assertEquals("Bearer acc-push", req.headers[HttpHeaders.Authorization])
        assertEquals("idem-push-1", req.headers[ApiV1Client.HEADER_IDEMPOTENCY_KEY])
    }

    @Test
    fun fetchAttendanceMonthSendsMonthQueryAndDecodesSnakeAndCamelCase() = runTest {
        var captured: HttpRequestData? = null
        val engine = MockEngine { request ->
            captured = request
            respond(
                content = """
                    {
                      "ok": true,
                      "data": {
                        "month": "2026-12",
                        "summary": {
                          "present_days": 10,
                          "lateDays": 1,
                          "absent_days": 0,
                          "leave_days": 2,
                          "total_minutes": 4800
                        },
                        "days": [
                          {
                            "date": "2026-12-22",
                            "status": "present",
                            "check_in_time": "09:04",
                            "checkOutTime": "17:30",
                            "worked_minutes": 506,
                            "correction_pending": true
                          }
                        ]
                      },
                      "meta": { "requestId": "req-att-month" }
                    }
                """.trimIndent(),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
            )
        }
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore()).apply {
            setSessionTokens("acc-att", "ref-att", persistRefresh = false)
        }
        val client = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = owner,
            languageProvider = { "en" },
            requestIdProvider = { "req-att-client" },
            engine = engine,
        )

        val result = client.fetchAttendanceMonth("2026-12")
        client.close()

        assertTrue(result is ApiResult.Success)
        val data = (result as ApiResult.Success).data
        assertEquals("2026-12", data.month)
        assertEquals(10, data.summary.presentDays)
        assertEquals(1, data.summary.lateDays)
        assertEquals(4800, data.summary.totalMinutes)
        assertEquals(1, data.days.size)
        assertTrue(data.days.first().correctionPending)

        val req = checkNotNull(captured)
        assertEquals(HttpMethod.Get, req.method)
        assertEquals("https://api.staging.thefive.space/v1/attendance/me?month=2026-12", req.url.toString())
        assertEquals("Bearer acc-att", req.headers[HttpHeaders.Authorization])
    }

    @Test
    fun commitCheckinAttemptSendsBearerAndIdempotencyKeyHeader() = runTest {
        var captured: HttpRequestData? = null
        val engine = MockEngine { request ->
            captured = request
            respond(
                content = """
                    {
                      "ok": true,
                      "data": {
                        "attempt_id": "att-100",
                        "event_id": "ev-200",
                        "action": "check_in",
                        "status": "recorded",
                        "recorded_at": "09:01",
                        "counted": true
                      },
                      "meta": { "requestId": "req-att-commit" }
                    }
                """.trimIndent(),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
            )
        }
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore()).apply {
            setSessionTokens("acc-att", "ref-att", persistRefresh = false)
        }
        val client = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = owner,
            languageProvider = { "ar" },
            requestIdProvider = { "req-att-commit-client" },
            engine = engine,
        )

        val result = client.commitCheckinAttempt(
            attemptId = "att-100",
            request = CommitCheckinAttemptRequest(
                livenessPassed = true,
                consentGranted = true,
            ),
            idempotencyKey = "idem-commit-100",
        )
        client.close()

        assertTrue(result is ApiResult.Success)
        val data = (result as ApiResult.Success).data
        assertEquals("att-100", data.attemptId)
        assertEquals("ev-200", data.eventId)
        assertTrue(data.counted)

        val req = checkNotNull(captured)
        assertEquals(HttpMethod.Post, req.method)
        assertEquals("https://api.staging.thefive.space/v1/checkin/attempts/att-100/commit", req.url.toString())
        assertEquals("Bearer acc-att", req.headers[HttpHeaders.Authorization])
        assertEquals("idem-commit-100", req.headers[ApiV1Client.HEADER_IDEMPOTENCY_KEY])
    }

    @Test
    fun leaveEndpointsDecodeSnakeCaseAndSendIdempotencyKey() = runTest {
        val capturedPaths = mutableListOf<String>()
        val capturedIdempotency = mutableMapOf<String, String?>()
        val engine = MockEngine { request ->
            val path = request.url.encodedPath
            capturedPaths += "${request.method.value} $path"
            capturedIdempotency["${request.method.value} $path"] = request.headers[ApiV1Client.HEADER_IDEMPOTENCY_KEY]
            val body = when {
                request.method == HttpMethod.Get && path == "/v1/leave/types" ->
                    """{"ok":true,"data":{"items":[{"id":"lt-1","code":"annual","name":"Annual Leave","name_ar":"إجازة سنوية","paid":true}]}}"""
                request.method == HttpMethod.Get && path == "/v1/leave/balances" ->
                    """{"ok":true,"data":{"year":2026,"items":[{"leave_type_id":"lt-1","leave_type_code":"annual","leave_type_name":"Annual Leave","entitled_days":21,"used_days":4,"pending_days":2,"remaining_days":15}]}}"""
                request.method == HttpMethod.Get && path == "/v1/leave/workdays" ->
                    """{"ok":true,"data":{"from":"2026-12-20","to":"2026-12-24","workdays":5,"calendar_days":5,"weekend_days":0,"holiday_days":0}}"""
                request.method == HttpMethod.Get && path == "/v1/leave/requests" ->
                    """{"ok":true,"data":{"scope":"team","can_review_team":true,"items":[{"id":"lr-1","leave_type_id":"lt-1","leave_type_name":"Annual Leave","employee_name":"Sara","from_date":"2026-12-20","to_date":"2026-12-22","workdays":3,"status":"pending","is_own":false}]}}"""
                request.method == HttpMethod.Post && path == "/v1/leave/requests" ->
                    """{"ok":true,"data":{"id":"lr-2","status":"pending","leave_type_id":"lt-1","from_date":"2026-12-27","to_date":"2026-12-28","workdays":2}}"""
                request.method == HttpMethod.Post && path == "/v1/leave/requests/lr-2/cancel" ->
                    """{"ok":true,"data":{"id":"lr-2","status":"cancelled"}}"""
                request.method == HttpMethod.Post && path == "/v1/leave/requests/lr-1/decision" ->
                    """{"ok":true,"data":{"id":"lr-1","status":"approved","decision":"approve","decision_note":"Enjoy"}}"""
                else -> """{"ok":false,"error":{"code":"not_found","message":"nope"}}"""
            }
            respond(
                content = body,
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
            )
        }
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore()).apply {
            setSessionTokens("acc-lv", "ref-lv", persistRefresh = false)
        }
        val client = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = owner,
            languageProvider = { "en" },
            engine = engine,
        )

        val types = client.fetchLeaveTypes()
        val balances = client.fetchLeaveBalances()
        val workdays = client.fetchLeaveWorkdays("2026-12-20", "2026-12-24")
        val requests = client.fetchLeaveRequests(scope = "team")
        val created = client.createLeaveRequest(
            request = CreateLeaveRequestBody(
                leaveTypeId = "lt-1",
                fromDate = "2026-12-27",
                toDate = "2026-12-28",
                reason = "Family",
            ),
            idempotencyKey = "idem-lv-create",
        )
        val cancelled = client.cancelLeaveRequest("lr-2", idempotencyKey = "idem-lv-cancel")
        val decided = client.decideLeaveRequest(
            requestId = "lr-1",
            request = LeaveDecisionBody(decision = "approve", note = "Enjoy"),
            idempotencyKey = "idem-lv-decide",
        )
        client.close()

        assertTrue(types is ApiResult.Success && types.data.items.first().nameAr == "إجازة سنوية")
        assertTrue(balances is ApiResult.Success && balances.data.items.first().remainingDays == 15.0)
        assertTrue(workdays is ApiResult.Success && workdays.data.workdays == 5.0)
        assertTrue(requests is ApiResult.Success && requests.data.canReviewTeam == true)
        assertTrue(created is ApiResult.Success && created.data.id == "lr-2")
        assertTrue(cancelled is ApiResult.Success && cancelled.data.status == "cancelled")
        assertTrue(decided is ApiResult.Success && decided.data.status == "approved")

        assertEquals("idem-lv-create", capturedIdempotency["POST /v1/leave/requests"])
        assertEquals("idem-lv-cancel", capturedIdempotency["POST /v1/leave/requests/lr-2/cancel"])
        assertEquals("idem-lv-decide", capturedIdempotency["POST /v1/leave/requests/lr-1/decision"])
    }

    @Test
    fun payslipsEndpointsUseExpectedPathsAndDecodeMinorUnits() = runTest {
        val seenPaths = mutableListOf<String>()
        val engine = MockEngine { request ->
            val pathWithQuery = request.url.encodedPath + if (request.url.encodedQuery.isNotBlank()) {
                "?${request.url.encodedQuery}"
            } else {
                ""
            }
            seenPaths += pathWithQuery
            val (status, body) = when (pathWithQuery) {
                "/v1/payslips/me?year=2026" -> HttpStatusCode.OK to
                    """{"ok":true,"data":{"year":2026,"years":[2026,2025],"items":[{"id":"ps-1","period":"2026-11","currency":"SAR","gross_minor":1500000,"deductions_minor":250050,"net_minor":1249950,"status":"paid","paid_at":"2026-11-28","has_pdf":true}]}}"""
                "/v1/payslips/me/ps-1" -> HttpStatusCode.OK to
                    """{"ok":true,"data":{"id":"ps-1","period":"2026-11","currency":"SAR","gross_minor":1500000,"deductions_minor":250050,"net_minor":1249950,"status":"paid","has_pdf":true,"earnings":[{"code":"basic","label":"Basic Salary","label_ar":"الراتب الأساسي","amount_minor":1500000}],"deductions":[{"code":"gosi","label":"Social Insurance","label_ar":"التأمينات الاجتماعية","amount_minor":250050}]}}"""
                "/v1/payslips/me/ps-1/pdf" -> HttpStatusCode.OK to
                    """{"ok":true,"data":{"signed_url":"https://storage.example.test/signed/ps-1.pdf","expires_in_seconds":120}}"""
                "/v1/payslips/me/ps-nopdf/pdf" -> HttpStatusCode.NotFound to
                    """{"ok":false,"error":{"code":"pdf_not_found","message":"No PDF attached"}}"""
                else -> HttpStatusCode.NotFound to """{"ok":false,"error":{"code":"not_found","message":"nope"}}"""
            }
            respond(
                content = body,
                status = status,
                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
            )
        }
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore()).apply {
            setSessionTokens("acc-ps", "ref-ps", persistRefresh = false)
        }
        val client = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = owner,
            languageProvider = { "en" },
            engine = engine,
        )

        val list = client.fetchMyPayslips(year = 2026)
        val detail = client.fetchMyPayslipDetail("ps-1")
        val pdf = client.fetchMyPayslipPdfUrl("ps-1")
        val pdfMissing = client.fetchMyPayslipPdfUrl("ps-nopdf")
        client.close()

        assertTrue(list is ApiResult.Success)
        val firstItem = (list as ApiResult.Success).data.items.first()
        assertEquals(1249950L, firstItem.netMinor)
        assertEquals("SAR 12,499.50", formatMinorUnits(firstItem.netMinor, firstItem.currency))
        assertTrue(firstItem.hasPdf)

        assertTrue(detail is ApiResult.Success)
        val detailData = (detail as ApiResult.Success).data
        assertEquals(1, detailData.earnings.size)
        assertEquals(1, detailData.deductions.size)
        assertEquals("الراتب الأساسي", detailData.earnings.first().labelAr)

        assertTrue(pdf is ApiResult.Success && pdf.data.url.startsWith("https://"))
        assertTrue(pdfMissing is ApiResult.Failure && pdfMissing.statusCode == 404)
        assertEquals(
            listOf(
                "/v1/payslips/me?year=2026",
                "/v1/payslips/me/ps-1",
                "/v1/payslips/me/ps-1/pdf",
                "/v1/payslips/me/ps-nopdf/pdf",
            ),
            seenPaths,
        )
    }

    @Test
    fun peopleAndDocumentsEndpointsSendIdempotencyAndDecodeResponses() = runTest {
        val org = "a5c92008-b6de-4f72-b313-71d8a2347db3"
        val employee = "a3c92008-b6de-4f72-b313-71d8a2347db3"
        val document = "a2c92008-b6de-4f72-b313-71d8a2347db3"
        val registeredId = "a0c92008-b6de-4f72-b313-71d8a2347db3"
        val registerKey = "a8c92008-b6de-4f72-b313-71d8a2347db3"
        val seenRequests = mutableListOf<String>()
        val capturedIdempotency = mutableMapOf<String, String?>()
        val engine = MockEngine { request ->
            val pathWithQuery = request.url.encodedPath + if (request.url.encodedQuery.isNotBlank()) {
                "?${request.url.encodedQuery}"
            } else {
                ""
            }
            val key = "${request.method.value} $pathWithQuery"
            seenRequests += key
            capturedIdempotency[key] = request.headers[ApiV1Client.HEADER_IDEMPOTENCY_KEY]
            assertEquals("Bearer acc-ppl", request.headers[HttpHeaders.Authorization])
            assertEquals(org, request.headers[ApiV1Client.HEADER_WORKPLACE_ID])
            if (key == "POST /v1/documents") {
                val json = kotlinx.serialization.json.Json.parseToJsonElement((request.body as io.ktor.http.content.TextContent).text)
                val payload = json as kotlinx.serialization.json.JsonObject
                assertEquals(setOf("employeeId", "title", "category", "storagePath", "contentType", "byteSize"), payload.keys)
                assertEquals(kotlinx.serialization.json.JsonPrimitive(employee), payload["employeeId"])
            }
            val (status, body) = when (key) {
                "GET /v1/session" -> HttpStatusCode.OK to
                    """{"ok":true,"data":{"user_id":"$employee","session_id":"$registerKey","org_id":"$org","person_id":"$employee","email":"fake@example.invalid","aal":"aal2","lifecycle":"active","org_name":"Fake","authority":{}}}"""
                "GET /v1/people?q=Sara&status=active" -> HttpStatusCode.OK to
                    """{"ok":true,"data":{"items":[{"id":"emp-1","full_name":"Sara Ali","full_name_ar":"سارة علي","job_title":"Product Lead","department":"Product","status":"active"}],"can_edit":true,"total_count":1}}"""
                "GET /v1/people/emp-1" -> HttpStatusCode.OK to
                    """{"ok":true,"data":{"id":"emp-1","full_name":"Sara Ali","job_title":"Product Lead","department":"Product","status":"active","email":"sara@example.test","can_edit":true}}"""
                "PATCH /v1/people/emp-1" -> HttpStatusCode.OK to
                    """{"ok":true,"data":{"id":"emp-1","updated":true}}"""
                "GET /v1/documents?employeeId=$employee" -> HttpStatusCode.OK to
                    """{"ok":true,"data":{"items":[{"id":"$document","employeeId":"$employee","title":"Handbook","category":"policy","issuedAt":null,"expiresAt":null,"createdAt":"2026-11-01"}]}}"""
                "POST /v1/documents" -> HttpStatusCode.OK to
                    """{"ok":true,"data":{"id":"$registeredId","title":"Contract","category":"contract","employeeId":"$employee"}}"""
                "GET /v1/documents/$document/download" -> HttpStatusCode.OK to
                    """{"ok":true,"data":{"signedUrl":"https://files.example.invalid/signed/doc.pdf","expiresInSeconds":60,"filename":"doc.pdf"}}"""
                else -> HttpStatusCode.NotFound to """{"ok":false,"error":{"code":"not_found","message":"nope"}}"""
            }
            respond(
                content = body,
                status = status,
                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
            )
        }
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore()).apply {
            setSessionTokens("acc-ppl", "ref-ppl", persistRefresh = false)
            setWorkplaceId(org)
        }
        val client = ApiV1Client(
            baseUrl = "https://mock.people.invalid",
            tokenOwner = owner,
            languageProvider = { "en" },
            engine = engine,
        )

        val people = client.fetchPeople(query = "Sara", status = "active")
        val detail = client.fetchPersonDetail("emp-1")
        val updated = client.updatePerson(
            personId = "emp-1",
            request = UpdatePersonRequest(jobTitle = "VP Product"),
            idempotencyKey = "idem-ppl-patch",
        )
        val verified = client.verifyPeopleScope { true }
        assertTrue(verified is ApiResult.Success)
        val scope = (verified as ApiResult.Success<PeopleActorScope>).data
        val docs = client.fetchDocumentsScoped(scope, employee) { true }
        val registered = client.registerDocumentScoped(
            scope,
            RegisterDocumentRequest(
                employeeId = employee, title = "Contract", category = "contract",
                storagePath = "$org/$employee/contract.pdf", contentType = "application/pdf", byteSize = 4096L,
            ),
            registerKey,
        ) { true }
        val download = client.fetchDocumentDownloadScoped(scope, document) { true }
        client.close()

        assertTrue(people is ApiResult.Success && people.data.items.first().fullName == "Sara Ali")
        assertTrue(detail is ApiResult.Success && detail.data.canEdit)
        assertTrue(updated is ApiResult.Success && updated.data.id == "emp-1" && updated.data.updated)
        assertTrue(docs is ApiResult.Success && docs.data.items.first().id == document)
        assertTrue(registered is ApiResult.Success && registered.data.id == registeredId && registered.data.employeeId == employee)
        assertTrue(download is ApiResult.Success && isPeopleSecretHttps(download.data.signedUrl) && download.data.filename == "doc.pdf")
        assertEquals("idem-ppl-patch", capturedIdempotency["PATCH /v1/people/emp-1"])
        assertEquals(registerKey, capturedIdempotency["POST /v1/documents"])
    }

    @Test
    fun concurrent401ResponsesTriggerSingleFlightRefreshAndAllCallsSucceedOnRetry() = runTest {
        val refreshCalls = AtomicInteger(0)
        val homeCalls = AtomicInteger(0)
        val capturedRequestIds = mutableListOf<String?>()
        val engine = MockEngine { request ->
            when (request.url.encodedPath) {
                "/v1/auth/refresh" -> {
                    val count = refreshCalls.incrementAndGet()
                    delay(30)
                    respond(
                        content = """{"ok":true,"data":{"accessToken":"acc-fresh-$count","refreshToken":"ref-fresh-$count","expiresIn":3600}}""",
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                    )
                }
                "/v1/home" -> {
                    homeCalls.incrementAndGet()
                    capturedRequestIds += request.headers[ApiV1Client.HEADER_REQUEST_ID]
                    val auth = request.headers[HttpHeaders.Authorization]
                    if (auth == "Bearer acc-fresh-1") {
                        respond(
                            content = """{"ok":true,"data":{"pendingApprovalsCount":1}}""",
                            status = HttpStatusCode.OK,
                            headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                        )
                    } else {
                        respond(
                            content = """{"ok":false,"error":{"code":"token_expired","message":"Expired"}}""",
                            status = HttpStatusCode.Unauthorized,
                            headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                        )
                    }
                }
                else -> respond("{}", HttpStatusCode.NotFound, headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()))
            }
        }
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore()).apply {
            setSessionTokens("acc-stale", "ref-1", persistRefresh = true)
        }
        val reqCounter = AtomicInteger(0)
        val client = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = owner,
            requestIdProvider = { "req-${reqCounter.incrementAndGet()}" },
            engine = engine,
            retryDelayMillis = 0L,
        )

        val results = (1..3).map {
            async { client.fetchHome() }
        }.awaitAll()
        client.close()

        assertTrue(results.all { it is ApiResult.Success })
        assertEquals(1, refreshCalls.get())
        assertEquals(6, homeCalls.get())
        assertEquals("acc-fresh-1", owner.accessToken())
        assertEquals("ref-fresh-1", owner.readRefreshToken())
        assertEquals(6, capturedRequestIds.distinct().size)
    }

    @Test
    fun mutationRetryAfter401PreservesIdempotencyKeyAndUsesFreshRequestId() = runTest {
        val capturedRequestIds = mutableListOf<String?>()
        val capturedIdempotencyKeys = mutableListOf<String?>()
        val engine = MockEngine { request ->
            when (request.url.encodedPath) {
                "/v1/auth/refresh" -> respond(
                    content = """{"ok":true,"data":{"accessToken":"acc-new","refreshToken":"ref-new"}}""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                )
                "/v1/leave/requests" -> {
                    capturedRequestIds += request.headers[ApiV1Client.HEADER_REQUEST_ID]
                    capturedIdempotencyKeys += request.headers[ApiV1Client.HEADER_IDEMPOTENCY_KEY]
                    if (request.headers[HttpHeaders.Authorization] == "Bearer acc-new") {
                        respond(
                            content = """{"ok":true,"data":{"id":"lr-9","status":"pending","leave_type_id":"lt-1","from_date":"2026-12-27","to_date":"2026-12-28","workdays":2}}""",
                            status = HttpStatusCode.OK,
                            headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                        )
                    } else {
                        respond(
                            content = """{"ok":false,"error":{"code":"unauthorized","message":"Expired"}}""",
                            status = HttpStatusCode.Unauthorized,
                            headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                        )
                    }
                }
                else -> respond("{}", HttpStatusCode.NotFound)
            }
        }
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore()).apply {
            setSessionTokens("acc-old", "ref-old", persistRefresh = true)
        }
        val reqCounter = AtomicInteger(0)
        val client = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = owner,
            requestIdProvider = { "req-${reqCounter.incrementAndGet()}" },
            engine = engine,
            retryDelayMillis = 0L,
        )

        val res = client.createLeaveRequest(
            request = CreateLeaveRequestBody(
                leaveTypeId = "lt-1",
                fromDate = "2026-12-27",
                toDate = "2026-12-28",
            ),
            idempotencyKey = "idem-stay-same",
        )
        client.close()

        assertTrue(res is ApiResult.Success)
        assertEquals(2, capturedRequestIds.size)
        assertNotEquals(capturedRequestIds[0], capturedRequestIds[1])
        assertEquals(listOf("idem-stay-same", "idem-stay-same"), capturedIdempotencyKeys)
    }

    @Test
    fun failed401RefreshClearsTokensAndWorkplaceIdAndEmitsSessionExpired() = runTest {
        val refreshCalls = AtomicInteger(0)
        val engine = MockEngine { request ->
            when (request.url.encodedPath) {
                "/v1/auth/refresh" -> {
                    refreshCalls.incrementAndGet()
                    respond(
                        content = """{"ok":false,"error":{"code":"refresh_revoked","message":"Revoked"}}""",
                        status = HttpStatusCode.Unauthorized,
                        headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                    )
                }
                else -> respond(
                    content = """{"ok":false,"error":{"code":"unauthorized","message":"Expired"}}""",
                    status = HttpStatusCode.Unauthorized,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                )
            }
        }
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore()).apply {
            setSessionTokens("acc-old", "ref-old", persistRefresh = true)
            setWorkplaceId("wp-123")
        }
        var expiredSignalReceived = false
        val collectorJob = launch(start = CoroutineStart.UNDISPATCHED) {
            owner.sessionExpiredEvents.first()
            expiredSignalReceived = true
        }
        val client = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = owner,
            engine = engine,
            retryDelayMillis = 0L,
        )

        val result = client.fetchHome()
        client.close()
        collectorJob.join()

        assertTrue(result is ApiResult.Failure && result.statusCode == 401)
        assertEquals(1, refreshCalls.get())
        assertNull(owner.accessToken())
        assertNull(owner.readRefreshToken())
        assertNull(owner.workplaceId())
        assertTrue(expiredSignalReceived)
    }

    @Test
    fun workplaceIdHeaderAttachedOnlyOnAuthenticatedRequestsAndClearedOnLogout() = runTest {
        val capturedHeaders = mutableMapOf<String, String?>()
        val engine = MockEngine { request ->
            capturedHeaders[request.url.encodedPath] = request.headers[ApiV1Client.HEADER_WORKPLACE_ID]
            val body = when (request.url.encodedPath) {
                "/health/live" -> """{"ok":true,"data":{"status":"ok"}}"""
                "/v1/config" -> """{"ok":true,"data":{"platform":"android"}}"""
                "/v1/auth/sign-in" -> """{"ok":true,"data":{"accessToken":"a","refreshToken":"r"}}"""
                else -> """{"ok":true,"data":{"pendingApprovalsCount":0}}"""
            }
            respond(
                content = body,
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
            )
        }
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore()).apply {
            setSessionTokens("acc-1", "ref-1", persistRefresh = false)
            setWorkplaceId("  wp-abc  ")
        }
        val client = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = owner,
            engine = engine,
        )

        client.fetchHealthLive()
        client.fetchAppConfig()
        client.signIn(SignInRequest("user@example.com", "Pass123!"))
        client.fetchHome()

        assertNull(capturedHeaders["/health/live"])
        assertNull(capturedHeaders["/v1/config"])
        assertNull(capturedHeaders["/v1/auth/sign-in"])
        assertEquals("wp-abc", capturedHeaders["/v1/home"])

        owner.clearSessionTokens()
        client.fetchHome()
        client.close()

        assertNull(capturedHeaders["/v1/home"])
    }

    @Test
    fun http426MarksUpgradeRequiredSignal() = runTest {
        val signal = UpgradeRequiredSignal()
        val engine = MockEngine {
            respond(
                content = """{"ok":false,"error":{"code":"upgrade_required","message":"Update app"}}""",
                status = HttpStatusCode.UpgradeRequired,
                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
            )
        }
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore()).apply {
            setSessionTokens("acc-1", "ref-1", persistRefresh = false)
        }
        val client = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = owner,
            engine = engine,
            upgradeRequiredSignal = signal,
        )

        assertFalse(signal.required.value)
        val result = client.fetchHome()
        client.close()

        assertTrue(result is ApiResult.Failure && result.statusCode == 426)
        assertTrue(signal.required.value)
    }

    @Test
    fun http429ParsesRetryAfterHeaderAndDoesNotRetry() = runTest {
        val calls = AtomicInteger(0)
        val engine = MockEngine {
            calls.incrementAndGet()
            respond(
                content = """{"ok":false,"error":{"code":"rate_limited","message":"Slow down"}}""",
                status = HttpStatusCode.TooManyRequests,
                headers = headersOf(
                    HttpHeaders.ContentType to listOf(ContentType.Application.Json.toString()),
                    HttpHeaders.RetryAfter to listOf("45"),
                ),
            )
        }
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore()).apply {
            setSessionTokens("acc-1", "ref-1", persistRefresh = false)
        }
        val client = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = owner,
            engine = engine,
            retryDelayMillis = 0L,
        )

        val result = client.fetchHome()
        client.close()

        assertEquals(1, calls.get())
        assertTrue(result is ApiResult.Failure)
        val failure = result as ApiResult.Failure
        assertEquals(429, failure.statusCode)
        assertEquals(45, failure.retryAfterSeconds)
    }

    @Test
    fun get503RetriesOnceAndSucceedsWhilePost503DoesNotRetry() = runTest {
        val getCalls = AtomicInteger(0)
        val postCalls = AtomicInteger(0)
        val delays = mutableListOf<Long>()
        val engine = MockEngine { request ->
            when {
                request.method == HttpMethod.Get && request.url.encodedPath == "/v1/home" -> {
                    if (getCalls.incrementAndGet() == 1) {
                        respond(
                            content = """{"ok":false,"error":{"code":"unavailable","message":"Retry"}}""",
                            status = HttpStatusCode.ServiceUnavailable,
                            headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                        )
                    } else {
                        respond(
                            content = """{"ok":true,"data":{"pendingApprovalsCount":3}}""",
                            status = HttpStatusCode.OK,
                            headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                        )
                    }
                }
                request.method == HttpMethod.Post && request.url.encodedPath == "/v1/leave/requests" -> {
                    postCalls.incrementAndGet()
                    respond(
                        content = """{"ok":false,"error":{"code":"unavailable","message":"Busy"}}""",
                        status = HttpStatusCode.ServiceUnavailable,
                        headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                    )
                }
                else -> respond("{}", HttpStatusCode.NotFound)
            }
        }
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore()).apply {
            setSessionTokens("acc-1", "ref-1", persistRefresh = false)
        }
        val client = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = owner,
            engine = engine,
            retryDelayMillis = 250L,
            delayFn = { delays += it },
        )

        val getResult = client.fetchHome()
        val postResult = client.createLeaveRequest(
            CreateLeaveRequestBody(leaveTypeId = "lt-1", fromDate = "2026-12-27", toDate = "2026-12-28"),
        )
        client.close()

        assertTrue(getResult is ApiResult.Success && getResult.data.pendingApprovalsCount == 3)
        assertEquals(2, getCalls.get())
        assertEquals(listOf(250L), delays)

        assertTrue(postResult is ApiResult.Failure && postResult.statusCode == 503)
        assertEquals(1, postCalls.get())
    }

    @Test
    fun getNetworkErrorRetriesOnceAndSucceeds() = runTest {
        val calls = AtomicInteger(0)
        val engine = MockEngine {
            if (calls.incrementAndGet() == 1) {
                throw IOException("transient reset")
            }
            respond(
                content = """{"ok":true,"data":{"status":"ok"}}""",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
            )
        }
        val client = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = AuthTokenOwner(InMemoryRefreshTokenStore()),
            engine = engine,
            retryDelayMillis = 0L,
        )

        val result = client.fetchHealthLive()
        client.close()

        assertTrue(result is ApiResult.Success)
        assertEquals(2, calls.get())
    }

    @Test
    fun nonHttpsBaseUrlIsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            ApiV1Client(
                baseUrl = "http://api.staging.thefive.space",
                tokenOwner = AuthTokenOwner(InMemoryRefreshTokenStore()),
                engine = MockEngine { respond("{}", HttpStatusCode.OK) },
            )
        }
    }

    @Test
    fun transientNetworkErrorAnd503DuringRefreshPreserveTokensAndDoNotEmitSessionExpired() = runTest {
        var refreshMode = "network"
        val engine = MockEngine { request ->
            when (request.url.encodedPath) {
                "/v1/auth/refresh" -> {
                    if (refreshMode == "network") {
                        throw IOException("offline during refresh")
                    } else {
                        respond(
                            content = """{"ok":false,"error":{"code":"unavailable","message":"Try again"}}""",
                            status = HttpStatusCode.ServiceUnavailable,
                            headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                        )
                    }
                }
                else -> respond(
                    content = """{"ok":false,"error":{"code":"unauthorized","message":"Expired"}}""",
                    status = HttpStatusCode.Unauthorized,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                )
            }
        }
        val store = InMemoryRefreshTokenStore()
        val owner = AuthTokenOwner(store).apply {
            setSessionTokens("acc-live", "ref-keep-me", persistRefresh = true)
            setWorkplaceId("wp-keep-me")
        }
        var expiredEmitted = false
        val collectorJob = launch(start = CoroutineStart.UNDISPATCHED) {
            owner.sessionExpiredEvents.first()
            expiredEmitted = true
        }
        val client = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = owner,
            engine = engine,
            retryDelayMillis = 0L,
        )

        val netResult = client.fetchHome()
        assertTrue(netResult is ApiResult.NetworkError)
        assertEquals("ref-keep-me", store.read())
        assertEquals("ref-keep-me", owner.readRefreshToken())
        assertEquals("wp-keep-me", owner.workplaceId())
        assertFalse(expiredEmitted)

        refreshMode = "503"
        val serverResult = client.fetchHome()
        assertTrue(serverResult is ApiResult.Failure && serverResult.statusCode == 503)
        assertEquals("ref-keep-me", store.read())
        assertEquals("ref-keep-me", owner.readRefreshToken())
        assertEquals("wp-keep-me", owner.workplaceId())
        assertFalse(expiredEmitted)

        collectorJob.cancel()
        client.close()
    }

    @Test
    fun approvalsEndpointsEncodeSegmentsAndSendIdempotencyKey() = runTest {
        val seenRequests = mutableListOf<String>()
        val capturedIdempotency = mutableMapOf<String, String?>()
        val engine = MockEngine { request ->
            val pathWithQuery = request.url.encodedPath + if (request.url.encodedQuery.isNotBlank()) {
                "?${request.url.encodedQuery}"
            } else {
                ""
            }
            val key = "${request.method.value} $pathWithQuery"
            seenRequests += key
            capturedIdempotency[key] = request.headers[ApiV1Client.HEADER_IDEMPOTENCY_KEY]
            val (status, body) = when (key) {
                "GET /v1/approvals?bucket=needs_you&kind=dina" -> HttpStatusCode.OK to
                    """{"ok":true,"data":{"side":"hr","pending_count":2,"has_more":false,"notices":["attendance_partial"],"items":[{"id":"prop 1","kind":"dina","status":"pending","bucket":"needs_you","title":"Update shift","requester_name":"Dina","raised_at":"2026-12-26T08:00:00Z","before_summary":"09:00","after_summary":"10:00","is_stale":false,"can_decide":true}]}}"""
                "GET /v1/approvals/dina/prop%201" -> HttpStatusCode.OK to
                    """{"ok":true,"data":{"id":"prop 1","kind":"dina","status":"pending","bucket":"needs_you","title":"Update shift","before_summary":"09:00","after_summary":"10:30","is_stale":false,"can_decide":true}}"""
                "POST /v1/approvals/dina/prop%201/decision" -> HttpStatusCode.OK to
                    """{"ok":true,"data":{"id":"prop 1","status":"confirmed","decided_at":"2026-12-26T08:05:00Z"}}"""
                "POST /v1/approvals/payroll/pay-9/check" -> HttpStatusCode.OK to
                    """{"ok":true,"data":{"id":"pay-9","status":"checked","decided_at":"2026-12-26T08:06:00Z"}}"""
                else -> HttpStatusCode.NotFound to """{"ok":false,"error":{"code":"not_found","message":"nope"}}"""
            }
            respond(
                content = body,
                status = status,
                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
            )
        }
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore()).apply {
            setSessionTokens("acc-appr", "ref-appr", persistRefresh = false)
        }
        val client = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = owner,
            languageProvider = { "en" },
            engine = engine,
        )

        val queue = client.fetchApprovalsQueue(bucket = "needs_you", kind = "dina")
        val detail = client.fetchApprovalDetail(kind = "dina", id = "prop 1")
        val decided = client.decideApproval(
            kind = "dina",
            id = "prop 1",
            request = ApprovalDecisionRequest(decision = "confirmed", note = "Verified"),
            idempotencyKey = "idem-appr-decide",
        )
        val checked = client.markApprovalChecked(
            kind = "payroll",
            id = "pay-9",
            request = ReceiptCheckRequest(note = "Checked bank slip"),
            idempotencyKey = "idem-appr-check",
        )

        assertThrows(IllegalArgumentException::class.java) {
            kotlinx.coroutines.runBlocking {
                client.fetchApprovalDetail(kind = "leave", id = "../secret")
            }
        }
        assertThrows(IllegalArgumentException::class.java) {
            kotlinx.coroutines.runBlocking {
                client.decideApproval(
                    kind = "   ",
                    id = "id-1",
                    request = ApprovalDecisionRequest(decision = "approved"),
                )
            }
        }
        assertThrows(IllegalArgumentException::class.java) {
            kotlinx.coroutines.runBlocking {
                client.markApprovalChecked(kind = "leave/sub", id = "id-1")
            }
        }
        client.close()

        assertTrue(queue is ApiResult.Success)
        val queueData = (queue as ApiResult.Success).data
        assertEquals("hr", queueData.side)
        assertEquals(2, queueData.pendingCount)
        assertEquals(listOf("attendance_partial"), queueData.notices)
        assertEquals("prop 1", queueData.items.first().id)

        assertTrue(detail is ApiResult.Success && detail.data.afterSummary == "10:30")
        assertTrue(decided is ApiResult.Success && decided.data.status == "confirmed")
        assertTrue(checked is ApiResult.Success && checked.data.status == "checked")

        assertEquals("idem-appr-decide", capturedIdempotency["POST /v1/approvals/dina/prop%201/decision"])
        assertEquals("idem-appr-check", capturedIdempotency["POST /v1/approvals/payroll/pay-9/check"])
    }

    @Test
    fun dinaEndpointsEncodeSegmentsAndSendIdempotencyKey() = runTest {
        val capturedIdempotency = mutableMapOf<String, String?>()
        val engine = MockEngine { request ->
            val key = "${request.method.value} ${request.url.encodedPath}"
            capturedIdempotency[key] = request.headers[ApiV1Client.HEADER_IDEMPOTENCY_KEY]
            val (status, body) = when (key) {
                "GET /v1/dina/conversations" -> HttpStatusCode.OK to
                    """{"ok":true,"data":{"conversations":[{"id":"chat 1","title":"Leave check","updatedAt":"Today"}]}}"""
                "GET /v1/dina/conversations/chat%201" -> HttpStatusCode.OK to
                    """{"ok":true,"data":{"conversation":{"id":"chat 1","title":"Leave check"},"messages":[{"id":"m-1","role":"user","content":"Hi"}]}}"""
                "POST /v1/dina/runs/run%201/cancel" -> HttpStatusCode.OK to
                    """{"ok":true,"data":{"cancelled":true,"run_id":"run 1"}}"""
                "GET /v1/dina/memories" -> HttpStatusCode.OK to
                    """{"ok":true,"data":{"memories":[{"id":"mem 1","content":"Prefers EN"}]}}"""
                "GET /v1/dina/limits" -> HttpStatusCode.OK to
                    """{"ok":true,"data":{"day":"2026-12-28","period":"2026-12","dailyUsed":1,"monthlyCreditsUsed":10,"monthlyCreditsLimit":200}}"""
                "PATCH /v1/dina/preferences" -> HttpStatusCode.OK to
                    """{"ok":true,"data":{"language":"ar","typing_sound":true,"send_vibration":true,"memory_enabled":true,"credits_used":10,"credits_limit":200,"memories":[],"permissions":[],"version":5}}"""
                "DELETE /v1/dina/memories/mem%201" -> HttpStatusCode.OK to
                    """{"ok":true,"data":{"cancelled":true}}"""
                "POST /v1/dina/preferences/reset" -> HttpStatusCode.OK to
                    """{"ok":true,"data":{"language":"auto","typing_sound":false,"send_vibration":false,"memory_enabled":true,"credits_used":10,"credits_limit":200,"memories":[],"permissions":[],"version":6}}"""
                else -> HttpStatusCode.NotFound to """{"ok":false,"error":{"code":"not_found","message":"nope"}}"""
            }
            respond(
                content = body,
                status = status,
                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
            )
        }
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore()).apply {
            setSessionTokens("acc-dina", "ref-dina", persistRefresh = false)
        }
        val client = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = owner,
            languageProvider = { "en" },
            engine = engine,
        )

        val threads = client.fetchDinaThreads()
        val detail = client.fetchDinaThread("chat 1")
        val cancelled = client.cancelDinaRun("run 1", idempotencyKey = "idem-dina-cancel")
        val prefs = client.fetchDinaPreferences()
        val updated = client.updateDinaPreferences(
            request = UpdateDinaPreferencesRequest(language = "ar", sendVibration = true, expectedVersion = 4),
            idempotencyKey = "idem-dina-patch",
        )
        val deletedMem = client.deleteDinaMemory("mem 1")
        val reset = client.resetDinaPreferences(idempotencyKey = "idem-dina-reset")

        assertThrows(IllegalArgumentException::class.java) {
            kotlinx.coroutines.runBlocking {
                client.fetchDinaThread("../bad")
            }
        }
        assertThrows(IllegalArgumentException::class.java) {
            kotlinx.coroutines.runBlocking {
                client.cancelDinaRun("   ")
            }
        }
        assertThrows(IllegalArgumentException::class.java) {
            kotlinx.coroutines.runBlocking {
                client.deleteDinaMemory("mem/1")
            }
        }
        client.close()

        assertTrue(threads is ApiResult.Success && threads.data.threads.first().id == "chat 1")
        assertTrue(detail is ApiResult.Success && detail.data.chatId == "chat 1")
        assertTrue(cancelled is ApiResult.Success && cancelled.data.cancelled)
        assertTrue(prefs is ApiResult.Success && prefs.data.creditsUsed == 10 && prefs.data.creditsLimit == 200 && prefs.data.memories.size == 1)
        assertTrue(updated is ApiResult.Success && updated.data.version == 5)
        assertTrue(deletedMem is ApiResult.Success && deletedMem.data.cancelled)
        assertTrue(reset is ApiResult.Success && reset.data.version == 6)

        assertEquals("idem-dina-cancel", capturedIdempotency["POST /v1/dina/runs/run%201/cancel"])
        assertEquals("idem-dina-patch", capturedIdempotency["PATCH /v1/dina/preferences"])
        assertEquals("idem-dina-reset", capturedIdempotency["POST /v1/dina/preferences/reset"])
    }

    @Test
    fun payrollHubEndpointsEncodeSegmentsAndSendIdempotencyKey() = runTest {
        val capturedIdempotency = mutableMapOf<String, String?>()
        val capturedBodies = mutableMapOf<String, String>()
        val engine = MockEngine { request ->
            val key = "${request.method.value} ${request.url.encodedPath}"
            capturedIdempotency[key] = request.headers[ApiV1Client.HEADER_IDEMPOTENCY_KEY]
            capturedBodies[key] = when (val b = request.body) {
                is OutgoingContent.ByteArrayContent -> b.bytes().decodeToString()
                is TextContent -> b.text
                else -> b.toString()
            }
            val runJson =
                """{"id":"run 1","period":"2026-12","status":"draft","employees_count":3,"gross_minor":3000000,"deductions_minor":200000,"net_minor":2800000,"adjustments_count":1,"currency":"SAR","pay_day":"2026-12-28","version":2}"""
            val empJson =
                """{"id":"emp 1","employee_id":"e-1","name":"Nadia Ali","role":"Engineer","base_minor":1000000,"bonuses_minor":50000,"deductions_minor":25000,"loans_minor":0,"net_minor":1025000,"currency":"SAR","status":"ready","delivery_status":"pending"}"""
            val (status, body) = when (key) {
                "GET /v1/payroll/runs" -> HttpStatusCode.OK to
                    """{"ok":true,"data":{"runs":[$runJson],"grantor_count":2}}"""
                "GET /v1/payroll/runs/run%201" -> HttpStatusCode.OK to
                    """{"ok":true,"data":{"run":$runJson,"blockers":[{"id":"b-1","title":"Review hours","blocking":false,"draft_only":true,"affected_count":1}],"employees":[$empJson],"partial_notice":"Attendance sync partial"}}"""
                "POST /v1/payroll/runs/run%201/actions" -> HttpStatusCode.OK to (
                    if (capturedBodies[key]?.contains("\"action\":\"mark_paid\"") == true) {
                        """{"ok":true,"data":{"run":{"id":"run 1","period":"2026-12","status":"paid","headcount":3,"net_minor":2800000,"currency":"SAR","paid_at":"2026-12-28","version":4},"blockers":[],"employees":[$empJson]}}"""
                    } else {
                        """{"ok":true,"data":{"run":{"id":"run 1","period":"2026-12","status":"approved","headcount":3,"net_minor":2800000,"currency":"SAR","version":3},"blockers":[],"employees":[$empJson]}}"""
                    }
                )
                "POST /v1/payroll/runs/run%201/reopen" -> HttpStatusCode.OK to
                    """{"ok":true,"data":{"run":{"id":"run 1","period":"2026-12","status":"draft","headcount":3,"net_minor":2800000,"currency":"SAR","version":5},"blockers":[],"employees":[$empJson]}}"""
                "POST /v1/payroll/runs/run%201/people/emp%201/pay-items" -> HttpStatusCode.OK to
                    """{"ok":true,"data":{"run":$runJson,"blockers":[],"employees":[$empJson]}}"""
                "DELETE /v1/payroll/runs/run%201/items/emp%201" -> HttpStatusCode.OK to
                    """{"ok":true,"data":{"run":$runJson,"blockers":[],"employees":[]}}"""
                "GET /v1/payroll/settings" -> HttpStatusCode.OK to
                    """{"ok":true,"data":{"default_currency":"SAR","payday_of_month":28,"auto_email_payslips":true,"require_attendance_sync":true,"version":7}}"""
                "PATCH /v1/payroll/settings" -> HttpStatusCode.OK to
                    """{"ok":true,"data":{"default_currency":"SAR","payday_of_month":25,"auto_email_payslips":false,"require_attendance_sync":true,"version":8}}"""
                else -> HttpStatusCode.NotFound to """{"ok":false,"error":{"code":"not_found","message":"nope"}}"""
            }
            respond(
                content = body,
                status = status,
                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
            )
        }
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore()).apply {
            setSessionTokens("acc-phr", "ref-phr", persistRefresh = false)
        }
        val client = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = owner,
            languageProvider = { "en" },
            engine = engine,
        )

        val runs = client.fetchPayrollRuns()
        val detail = client.fetchPayrollRunDetail("run 1")
        val approved = client.approvePayrollRun(
            runId = "run 1",
            request = PayrollTransitionRequest(expectedVersion = 2),
            idempotencyKey = "idem-phr-approve",
        )
        val paid = client.markPayrollRunPaid(
            runId = "run 1",
            request = PayrollTransitionRequest(expectedVersion = 3),
            idempotencyKey = "idem-phr-pay",
        )
        val reopened = client.reopenPayrollRun(
            runId = "run 1",
            request = PayrollTransitionRequest(expectedVersion = 4),
            idempotencyKey = "idem-phr-reopen",
        )
        val adjusted = client.addPayrollAdjustment(
            runId = "run 1",
            itemId = "emp 1",
            request = PayrollAdjustmentRequest(
                kind = "bonus",
                label = "Overtime",
                amountMinor = 15050L,
                expectedVersion = 2,
            ),
            idempotencyKey = "idem-phr-adj",
        )
        val removed = client.removePayrollEmployee(
            runId = "run 1",
            itemId = "emp 1",
            idempotencyKey = "idem-phr-remove",
        )
        val settings = client.fetchPayrollSettings()
        val updatedSettings = client.updatePayrollSettings(
            request = UpdatePayrollSettingsRequest(
                paydayOfMonth = 25,
                autoEmailPayslips = false,
                expectedVersion = 7,
            ),
            idempotencyKey = "idem-phr-settings",
        )

        assertThrows(IllegalArgumentException::class.java) {
            kotlinx.coroutines.runBlocking {
                client.fetchPayrollRunDetail("../bad")
            }
        }
        assertThrows(IllegalArgumentException::class.java) {
            kotlinx.coroutines.runBlocking {
                client.addPayrollAdjustment(
                    runId = "run-1",
                    itemId = "item/bad",
                    request = PayrollAdjustmentRequest(kind = "bonus", label = "X", amountMinor = 100L),
                )
            }
        }
        assertThrows(IllegalArgumentException::class.java) {
            kotlinx.coroutines.runBlocking {
                client.removePayrollEmployee(runId = "   ", itemId = "emp-1")
            }
        }
        client.close()

        assertTrue(runs is ApiResult.Success)
        val runsData = (runs as ApiResult.Success).data
        assertEquals(2, runsData.grantorCount)
        assertEquals(3, runsData.runs.first().headcount)
        assertEquals(2800000L, runsData.runs.first().netMinor)

        assertTrue(detail is ApiResult.Success)
        val detailData = (detail as ApiResult.Success).data
        assertEquals("Attendance sync partial", detailData.partialNotice)
        assertTrue(detailData.blockers.first().draftOnly)
        assertEquals(1025000L, detailData.employees.first().netMinor)

        assertTrue(approved is ApiResult.Success && approved.data.run.status == "approved")
        assertTrue(paid is ApiResult.Success && paid.data.run.status == "paid")
        assertTrue(reopened is ApiResult.Success && reopened.data.run.status == "draft")
        assertTrue(adjusted is ApiResult.Success)
        assertTrue(removed is ApiResult.Success && removed.data.employees.isEmpty())
        assertTrue(settings is ApiResult.Success && settings.data.paydayOfMonth == 28 && settings.data.autoEmailPayslips)
        assertTrue(updatedSettings is ApiResult.Success && updatedSettings.data.paydayOfMonth == 25 && !updatedSettings.data.autoEmailPayslips)

        assertEquals("idem-phr-pay", capturedIdempotency["POST /v1/payroll/runs/run%201/actions"])
        assertEquals("idem-phr-reopen", capturedIdempotency["POST /v1/payroll/runs/run%201/reopen"])
        assertEquals("idem-phr-adj", capturedIdempotency["POST /v1/payroll/runs/run%201/people/emp%201/pay-items"])
        assertEquals("idem-phr-remove", capturedIdempotency["DELETE /v1/payroll/runs/run%201/items/emp%201"])
        assertEquals("idem-phr-settings", capturedIdempotency["PATCH /v1/payroll/settings"])
        assertTrue(capturedBodies["POST /v1/payroll/runs/run%201/people/emp%201/pay-items"]?.contains("15050") == true)
    }

    @Test
    fun parseDecimalToMinorUnitsHandlesValidAndInvalidInputs() {
        assertEquals(10000L, parseDecimalToMinorUnits("100"))
        assertEquals(12550L, parseDecimalToMinorUnits("125.5"))
        assertEquals(12505L, parseDecimalToMinorUnits("125.05"))
        assertEquals(150075L, parseDecimalToMinorUnits(" 1,500.75 "))
        assertEquals(50L, parseDecimalToMinorUnits(".50"))
        assertNull(parseDecimalToMinorUnits(""))
        assertNull(parseDecimalToMinorUnits("0"))
        assertNull(parseDecimalToMinorUnits("0.00"))
        assertNull(parseDecimalToMinorUnits("-50"))
        assertNull(parseDecimalToMinorUnits("12.345"))
        assertNull(parseDecimalToMinorUnits("12."))
        assertNull(parseDecimalToMinorUnits("."))
        assertNull(parseDecimalToMinorUnits("abc"))
    }

    @Test
    fun hiringEndpointsEncodeSegmentsAndSendIdempotencyKey() = runTest {
        val capturedIdempotency = mutableMapOf<String, String?>()
        val capturedBodies = mutableMapOf<String, String>()
        val engine = MockEngine { request ->
            val pathWithQuery = request.url.encodedPath + if (request.url.encodedQuery.isNotBlank()) {
                "?${request.url.encodedQuery}"
            } else {
                ""
            }
            val key = "${request.method.value} $pathWithQuery"
            capturedIdempotency[key] = request.headers[ApiV1Client.HEADER_IDEMPOTENCY_KEY]
            capturedBodies[key] = when (val b = request.body) {
                is OutgoingContent.ByteArrayContent -> b.bytes().decodeToString()
                is TextContent -> b.text
                else -> b.toString()
            }
            val (status, body) = when (key) {
                "GET /v1/hiring/candidates" -> HttpStatusCode.OK to
                    """{"ok":true,"data":{"stages":[{"key":"applied","label":"Applied","label_ar":"تم التقديم"},{"key":"interview","label":"Interview","label_ar":"مقابلة"}],"candidates":[{"id":"c-1","application_id":"app 1","name":"Nadia Ali","headline":"Android Eng","stage_key":"applied","stage_label":"Applied","role_id":"r-1","role_title":"Mobile Engineer","source":"LinkedIn","days_in_stage":3,"match_score":92,"application_version":"v1","warm":true,"archived":false}],"grantor_count":2}}"""
                "GET /v1/hiring/candidates?archived=true" -> HttpStatusCode.OK to
                    """{"ok":true,"data":{"stages":[],"candidates":[{"id":"c-arch","application_id":"app-arch","name":"Omar Tariq","stage_key":"applied","stage_label":"Applied","archived":true}]}}"""
                "GET /v1/hiring/roles" -> HttpStatusCode.OK to
                    """{"ok":true,"data":{"roles":[{"id":"r-1","title":"Mobile Engineer","state":"open","department":"Engineering","city":"Cairo","seniority":"Senior","vacancies":2,"applicants_count":14,"in_offer_count":1,"filled_count":0,"deadline":"2027-01-15","public_apply_url":"https://thefive.space/apply/r-1","version":3}]}}"""
                "GET /v1/hiring/interviews" -> HttpStatusCode.OK to
                    """{"ok":true,"data":{"interviews":[{"id":"int-1","candidate_id":"c-1","candidate_name":"Nadia Ali","role_title":"Mobile Engineer","scheduled_at":"2026-12-28 11:00","duration_minutes":45,"mode":"video","status":"scheduled","interviewer_name":"Hana","meeting_url":"https://meet.thefive.space/room-1"}]}}"""
                "GET /v1/hiring/links" -> HttpStatusCode.OK to
                    """{"ok":true,"data":{"links":[{"id":"lnk-1","role_id":"r-1","role_title":"Mobile Engineer","label":"LinkedIn Campaign","url":"https://thefive.space/jobs/r-1","active":true,"views_count":120,"applications_count":14,"expires_at":"2027-02-01"}]}}"""
                "POST /v1/hiring/candidates/app%201/stage" -> HttpStatusCode.OK to
                    """{"ok":true,"data":{"candidateId":"app 1","applicationId":"app 1","toStage":"interview","application_version":"v2"}}"""
                "POST /v1/hiring/applications/app%201/archive" -> HttpStatusCode.OK to
                    """{"ok":true,"data":{"id":"app 1","status":"archived","application_version":"v3"}}"""
                "POST /v1/hiring/applications/app%201/restore" -> HttpStatusCode.OK to
                    """{"ok":true,"data":{"id":"app 1","status":"restored","application_version":"v4"}}"""
                else -> HttpStatusCode.NotFound to """{"ok":false,"error":{"code":"not_found","message":"nope"}}"""
            }
            respond(
                content = body,
                status = status,
                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
            )
        }
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore()).apply {
            setSessionTokens("acc-hir", "ref-hir", persistRefresh = false)
        }
        val client = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = owner,
            languageProvider = { "en" },
            engine = engine,
        )

        val board = client.fetchHiringBoard()
        val archived = client.fetchHiringBoard(includeArchived = true)
        val roles = client.fetchHiringRoles()
        val interviews = client.fetchHiringInterviews()
        val links = client.fetchHiringLinks()
        val moved = client.moveHiringCandidateStage(
            applicationId = "app 1",
            request = MoveCandidateStageRequest(stageKey = "interview", expectedVersion = "v1", note = "Strong portfolio"),
            idempotencyKey = "idem-hir-move",
        )
        val archRes = client.archiveHiringCandidate(
            applicationId = "app 1",
            request = ArchiveCandidateRequest(reason = "Withdrew", expectedVersion = "v2"),
            idempotencyKey = "idem-hir-archive",
        )
        val restoreRes = client.restoreHiringCandidate(
            applicationId = "app 1",
            idempotencyKey = "idem-hir-restore",
        )

        assertThrows(IllegalArgumentException::class.java) {
            kotlinx.coroutines.runBlocking {
                client.moveHiringCandidateStage("../bad", MoveCandidateStageRequest(stageKey = "interview"))
            }
        }
        assertThrows(IllegalArgumentException::class.java) {
            kotlinx.coroutines.runBlocking {
                client.archiveHiringCandidate("app/bad")
            }
        }
        assertThrows(IllegalArgumentException::class.java) {
            kotlinx.coroutines.runBlocking {
                client.restoreHiringCandidate("   ")
            }
        }
        client.close()

        assertTrue(board is ApiResult.Success)
        val boardData = (board as ApiResult.Success).data
        assertEquals(2, boardData.stages.size)
        assertEquals("تم التقديم", boardData.stages.first().labelAr)
        assertEquals(2, boardData.grantorCount)
        assertEquals("app 1", boardData.candidates.first().applicationId)
        assertFalse(boardData.candidates.first().inPool)
        assertEquals(92, boardData.candidates.first().matchScore)

        assertTrue(archived is ApiResult.Success && archived.data.candidates.first().archived)
        assertTrue(roles is ApiResult.Success && roles.data.roles.first().applicantsCount == 14)
        assertTrue(interviews is ApiResult.Success && interviews.data.interviews.first().durationMinutes == 45)
        assertTrue(links is ApiResult.Success && links.data.links.first().viewsCount == 120)
        assertTrue(moved is ApiResult.Success && moved.data.stageKey == "interview" && moved.data.applicationVersion == "v2")
        assertTrue(archRes is ApiResult.Success && archRes.data.status == "archived")
        assertTrue(restoreRes is ApiResult.Success && restoreRes.data.status == "restored")

        assertEquals("idem-hir-move", capturedIdempotency["POST /v1/hiring/candidates/app%201/stage"])
        assertEquals("idem-hir-archive", capturedIdempotency["POST /v1/hiring/applications/app%201/archive"])
        assertEquals("idem-hir-restore", capturedIdempotency["POST /v1/hiring/applications/app%201/restore"])
        assertTrue(capturedBodies["POST /v1/hiring/candidates/app%201/stage"]?.contains("\"toStage\":\"interview\"") == true)
    }

    @Test
    fun isSafeHiringLinkUrlEnforcesHttpsWithHost() {
        assertTrue(isSafeHiringLinkUrl("https://thefive.space/jobs/eng"))
        assertTrue(isSafeHiringLinkUrl("  https://meet.google.com/abc-defg-hij  "))
        assertFalse(isSafeHiringLinkUrl(null))
        assertFalse(isSafeHiringLinkUrl(""))
        assertFalse(isSafeHiringLinkUrl("http://thefive.space/jobs/eng"))
        assertFalse(isSafeHiringLinkUrl("javascript:alert(1)"))
        assertFalse(isSafeHiringLinkUrl("https://"))
        assertFalse(isSafeHiringLinkUrl("https:///path"))
        assertFalse(isSafeHiringLinkUrl("https://user@"))
    }

    @Test
    fun billingEndpointsAndPlaySafeHelpersEnforceCompliance() = runTest {
        val engine = MockEngine { request ->
            val key = "${request.method.value} ${request.url.encodedPath}"
            val (status, body) = when (key) {
                "GET /v1/billing/summary" -> HttpStatusCode.OK to
                    """{"ok":true,"data":{"planName":"Growth","status":"active","seatCount":14,"seatLimit":25,"dinaUsage":320,"dinaLimit":1000,"renewalDate":"2027-01-01","grantorCount":2}}"""
                "GET /v1/billing/invoices" -> HttpStatusCode.OK to
                    """{"ok":true,"data":{"invoices":[{"id":"inv 1","invoiceNumber":"INV-2026-12","periodStart":"2026-12-01","periodEnd":"2026-12-31","totalMinor":49900,"currency":"USD","status":"paid","issuedAt":"2026-12-01","memo":"Paid by card. Visit https://pay.example.com/123 or www.example.com/pay","hasPdf":true}],"limit":25,"offset":0,"hasMore":false}}"""
                "GET /v1/billing/invoices/inv%201/pdf" -> HttpStatusCode.OK to
                    """{"ok":true,"data":{"signed_url":"https://files.thefive.space/invoices/inv-1.pdf?sig=abc","expires_in_seconds":60}}"""
                else -> HttpStatusCode.NotFound to """{"ok":false,"error":{"code":"not_found","message":"nope"}}"""
            }
            respond(
                content = body,
                status = status,
                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
            )
        }
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore()).apply {
            setSessionTokens("acc-bil", "ref-bil", persistRefresh = false)
        }
        val client = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = owner,
            languageProvider = { "en" },
            engine = engine,
        )

        val overview = client.fetchBillingOverview()
        val pdf = client.fetchBillingInvoicePdfUrl("inv 1")
        assertThrows(IllegalArgumentException::class.java) {
            kotlinx.coroutines.runBlocking {
                client.fetchBillingInvoicePdfUrl("../bad")
            }
        }
        client.close()

        assertTrue(overview is ApiResult.Success)
        val data = (overview as ApiResult.Success).data
        assertEquals("Growth", data.planName)
        assertEquals(14, data.activeSeats)
        assertEquals(25, data.seatLimit)
        assertEquals(320, data.dinaCreditsUsed)
        assertEquals(1000, data.dinaCreditsLimit)
        assertEquals(49900L, data.invoices.first().amountMinor)
        assertEquals(
            "Paid by card. Visit or",
            sanitizeBillingCopy(data.invoices.first().notes),
        )
        assertTrue(pdf is ApiResult.Success && isPlaySafeInvoicePdfUrl(pdf.data.url))

        assertNull(sanitizeBillingCopy("   https://checkout.stripe.com/pay  "))
        assertTrue(isPlaySafeInvoicePdfUrl("https://cdn.thefive.space/invoices/inv-100.pdf?token=xyz"))
        assertFalse(isPlaySafeInvoicePdfUrl("http://cdn.thefive.space/invoices/inv-100.pdf"))
        assertFalse(isPlaySafeInvoicePdfUrl("https://cdn.thefive.space/pay/inv-100.pdf"))
        assertFalse(isPlaySafeInvoicePdfUrl("https://cdn.thefive.space/invoices/inv-100.pdf?checkout=true"))
        assertFalse(isPlaySafeInvoicePdfUrl("https://billing.stripe.com/invoices/inv-100.pdf"))
        assertFalse(isPlaySafeInvoicePdfUrl("https://cdn.thefive.space/billing-portal/session"))
        assertFalse(isPlaySafeInvoicePdfUrl("https://cdn.thefive.space/subscribe?plan=pro"))
    }

    @Test
    fun companyHubEndpointsEncodeSegmentsAndSendIdempotencyKey() = runTest {
        val capturedIdempotency = mutableMapOf<String, String?>()
        val capturedBodies = mutableMapOf<String, String>()
        val engine = MockEngine { request ->
            val pathWithQuery = request.url.encodedPath + if (request.url.encodedQuery.isNotBlank()) {
                "?${request.url.encodedQuery}"
            } else {
                ""
            }
            val key = "${request.method.value} $pathWithQuery"
            capturedIdempotency[key] = request.headers[ApiV1Client.HEADER_IDEMPOTENCY_KEY]
            capturedBodies[key] = when (val b = request.body) {
                is OutgoingContent.ByteArrayContent -> b.bytes().decodeToString()
                is TextContent -> b.text
                else -> b.toString()
            }
            val (status, body) = when (key) {
                "GET /v1/company/settings" -> HttpStatusCode.OK to
                    """{"ok":true,"data":{"name":"The Five Co","country":"EG","timezone":"Africa/Cairo","workweek_days":["Sun","Mon","Tue","Wed","Thu"],"push_approvals_enabled":true,"push_payroll_enabled":true,"push_announcements_enabled":false,"version":3,"grantor_count":1}}"""
                "GET /v1/tasks" -> HttpStatusCode.OK to
                    """{"ok":true,"data":{"tasks":[{"id":"task 1","title":"Review policy","assignee_name":"Nadia","dueLocalDate":"2026-12-30","doneAt":null,"priority":"high"}]}}"""
                "GET /v1/calendar/events" -> HttpStatusCode.OK to
                    """{"ok":true,"data":{"events":[{"id":"ev-1","title":"New Year Holiday","startsAt":"2027-01-01T00:00:00Z","kind":"holiday"}]}}"""
                "GET /v1/finance/summary" -> HttpStatusCode.OK to
                    """{"ok":true,"data":{"period":"2026-12","totals":[{"currency":"SAR","payslips":5,"netTotalMinor":250000}]}}"""
                "PATCH /v1/company/preferences" -> HttpStatusCode.OK to
                    """{"ok":true,"data":{"company_name":"The Five Co","push_approvals_enabled":false,"push_payroll_enabled":true,"push_announcements_enabled":false,"version":4}}"""
                "PATCH /v1/tasks/task%201" -> HttpStatusCode.OK to
                    """{"ok":true,"data":{"id":"task 1","title":"Review policy","doneAt":"2026-12-28T10:00:00Z","priority":"high"}}"""
                "GET /v1/search?q=policy+update" -> HttpStatusCode.OK to
                    """{"ok":true,"data":{"results":[{"id":"sr-1","kind":"task","title":"Review policy","subtitle":"Due Dec 30"}]}}"""
                "POST /v1/support/tickets" -> HttpStatusCode.OK to
                    """{"ok":true,"data":{"id":"sup-1","status":"received"}}"""
                else -> HttpStatusCode.NotFound to """{"ok":false,"error":{"code":"not_found","message":"nope"}}"""
            }
            respond(
                content = body,
                status = status,
                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
            )
        }
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore()).apply {
            setSessionTokens("acc-cmp", "ref-cmp", persistRefresh = false)
        }
        val client = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = owner,
            languageProvider = { "en" },
            engine = engine,
        )

        val hub = client.fetchCompanyHub()
        val prefs = client.updateCompanyNotificationPrefs(
            request = UpdateCompanyNotificationPrefsRequest(pushApprovalsEnabled = false, expectedVersion = 3),
            idempotencyKey = "idem-cmp-prefs",
        )
        val task = client.updateCompanyTaskStatus(
            taskId = "task 1",
            request = UpdateCompanyTaskStatusRequest(status = "done"),
            idempotencyKey = "idem-cmp-task",
        )
        val search = client.searchCompany("policy update")
        val support = client.createSupportTicket(
            request = CreateSupportTicketRequest(subject = "Payroll question", message = "Need export help"),
            idempotencyKey = "idem-cmp-support",
        )

        assertThrows(IllegalArgumentException::class.java) {
            kotlinx.coroutines.runBlocking {
                client.updateCompanyTaskStatus("../bad", UpdateCompanyTaskStatusRequest("done"))
            }
        }
        client.close()

        assertTrue(hub is ApiResult.Success)
        val hubData = (hub as ApiResult.Success).data
        assertEquals("The Five Co", hubData.settings.companyName)
        assertEquals(3, hubData.settings.version)
        assertEquals(250000L, hubData.operations.first().amountMinor)

        assertTrue(prefs is ApiResult.Success && !prefs.data.pushApprovalsEnabled && prefs.data.version == 4)
        assertTrue(task is ApiResult.Success && task.data.status == "done")
        assertTrue(search is ApiResult.Success && search.data.results.first().id == "sr-1")
        assertTrue(support is ApiResult.Success && support.data.id == "sup-1")

        assertEquals("idem-cmp-prefs", capturedIdempotency["PATCH /v1/company/preferences"])
        assertEquals("idem-cmp-task", capturedIdempotency["PATCH /v1/tasks/task%201"])
        assertEquals("idem-cmp-support", capturedIdempotency["POST /v1/support/tickets"])
        assertTrue(capturedBodies["POST /v1/support/tickets"]?.contains("Payroll question") == true)
        assertTrue(capturedBodies["POST /v1/support/tickets"]?.contains("\"body\":\"Need export help\"") == true)
    }
}
