package space.thefive.hr.core.network

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.header
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.client.statement.readRawBytes
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import java.security.MessageDigest
import space.thefive.hr.BuildConfig
import space.thefive.hr.core.auth.AuthTokenOwner
import space.thefive.hr.core.config.RemoteAppConfig
import space.thefive.hr.core.config.UpgradeRequiredSignal
import space.thefive.hr.core.telemetry.NoOpObservabilityTracker
import space.thefive.hr.core.telemetry.ObservabilityTracker
import java.io.Closeable
import java.util.UUID

/**
 * Typed Ktor + kotlinx.serialization client for the standalone `/v1` API.
 *
 * Standard headers attached per request:
 * - `X-Request-Id` (fresh UUID per call)
 * - `X-App-Version` (`<versionCode>`, whole number required by `/v1` API)
 * - `X-App-Version-Code` (`<versionCode>`)
 * - `Accept-Language` (`ar` or `en`)
 * - `Authorization: Bearer <token>` when authenticated and endpoint requires auth
 * - `X-Workplace-Id` when authenticated and a verified workplace ID is present
 */
class ApiV1Client(
    private val baseUrl: String = BuildConfig.FIVEHR_API_V1_URL,
    private val tokenOwner: AuthTokenOwner,
    private val languageProvider: suspend () -> String = { "en" },
    private val appVersion: String = BuildConfig.VERSION_CODE.toString(),
    private val appVersionCode: Int = BuildConfig.VERSION_CODE,
    private val requestIdProvider: () -> String = { UUID.randomUUID().toString() },
    engine: HttpClientEngine = OkHttp.create(),
    private val upgradeRequiredSignal: UpgradeRequiredSignal? = null,
    private val retryDelayMillis: Long = DEFAULT_RETRY_DELAY_MILLIS,
    private val delayFn: suspend (Long) -> Unit = { kotlinx.coroutines.delay(it) },
    private val observability: ObservabilityTracker = NoOpObservabilityTracker,
) : Closeable {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = false
        coerceInputValues = true
    }

    private val normalizedBaseUrl: String = baseUrl.trim().trimEnd('/').also { url ->
        require(url.startsWith("https://", ignoreCase = true) && url.length > "https://".length) {
            "api_v1_base_url_must_be_https"
        }
    }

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

    /** Public email + password sign-in against `/v1/auth/sign-in`. */
    suspend fun signIn(request: SignInRequest): ApiResult<SignInResponse> =
        postEnvelope(
            path = "/v1/auth/sign-in",
            requestBody = request,
            requestSerializer = SignInRequest.serializer(),
            responseSerializer = SignInResponse.serializer(),
            includeAuth = false,
        )

    /** Public rotating refresh-token exchange against `/v1/auth/refresh`. */
    suspend fun refreshToken(request: RefreshRequest): ApiResult<RefreshResponse> =
        postEnvelope(
            path = "/v1/auth/refresh",
            requestBody = request,
            requestSerializer = RefreshRequest.serializer(),
            responseSerializer = RefreshResponse.serializer(),
            includeAuth = false,
        )

    /** Authenticated sign-out against `/v1/auth/sign-out`. */
    suspend fun signOut(): ApiResult<SignOutResponse> =
        postEnvelope(
            path = "/v1/auth/sign-out",
            requestBody = null,
            requestSerializer = null,
            responseSerializer = SignOutResponse.serializer(),
            includeAuth = true,
        )

    /** Public company account creation against `/v1/auth/sign-up`. */
    suspend fun signUp(
        request: SignUpRequest,
        idempotencyKey: String? = null,
    ): ApiResult<SignUpResponse> =
        postEnvelope(
            path = "/v1/auth/sign-up",
            requestBody = request,
            requestSerializer = SignUpRequest.serializer(),
            responseSerializer = SignUpResponse.serializer(),
            includeAuth = false,
            idempotencyKey = idempotencyKey,
        )

    /** Public password reset request against `/v1/auth/password-reset`. */
    suspend fun requestPasswordReset(
        request: PasswordResetRequest,
    ): ApiResult<PasswordResetResponse> =
        postEnvelope(
            path = "/v1/auth/password-reset",
            requestBody = request,
            requestSerializer = PasswordResetRequest.serializer(),
            responseSerializer = PasswordResetResponse.serializer(),
            includeAuth = false,
        )

    /** Authenticated list of enrolled MFA factors against `/v1/auth/mfa/factors`. */
    suspend fun listMfaFactors(): ApiResult<MfaFactorsResponse> =
        getEnvelope(
            path = "/v1/auth/mfa/factors",
            serializer = MfaFactorsResponse.serializer(),
            includeAuth = true,
        )

    /** Authenticated 6-digit MFA verification against `/v1/auth/mfa/verify`. */
    suspend fun verifyMfa(request: MfaVerifyRequest): ApiResult<MfaVerifyResponse> =
        postEnvelope(
            path = "/v1/auth/mfa/verify",
            requestBody = request,
            requestSerializer = MfaVerifyRequest.serializer(),
            responseSerializer = MfaVerifyResponse.serializer(),
            includeAuth = true,
        )

    /** Authenticated acceptance of updated Terms against `/v1/auth/terms/accept`. */
    suspend fun acceptTerms(request: TermsAcceptRequest): ApiResult<TermsAcceptResponse> =
        postEnvelope(
            path = "/v1/auth/terms/accept",
            requestBody = request,
            requestSerializer = TermsAcceptRequest.serializer(),
            responseSerializer = TermsAcceptResponse.serializer(),
            includeAuth = true,
        )

    /** Authenticated account deletion eligibility and disclosure against `/v1/account/deletion`. */
    suspend fun fetchAccountDeletionState(): ApiResult<AccountDeletionState> =
        getEnvelope(
            path = "/v1/account/deletion",
            serializer = AccountDeletionState.serializer(),
            includeAuth = true,
        )

    /** Authenticated irreversible account deletion confirmation against `POST /v1/account/deletion`. */
    suspend fun confirmAccountDeletion(
        request: AccountDeletionConfirmRequest,
        idempotencyKey: String? = null,
    ): ApiResult<AccountDeletionConfirmResponse> =
        postEnvelope(
            path = "/v1/account/deletion",
            requestBody = request,
            requestSerializer = AccountDeletionConfirmRequest.serializer(),
            responseSerializer = AccountDeletionConfirmResponse.serializer(),
            includeAuth = true,
            idempotencyKey = idempotencyKey,
        )

    /** Authenticated home dashboard summary against `/v1/home`. */
    suspend fun fetchHome(): ApiResult<HomeDashboardData> =
        getEnvelope(
            path = "/v1/home",
            serializer = HomeDashboardData.serializer(),
            includeAuth = true,
        )

    /** Authenticated user profile read against `/v1/profile`. */
    suspend fun fetchProfile(): ApiResult<ProfileData> =
        getEnvelope(
            path = "/v1/profile",
            serializer = ProfileData.serializer(),
            includeAuth = true,
        )

    /** Authenticated own check-in & biometric consent export against `GET /v1/profile/checkin-record`. */
    suspend fun fetchOwnCheckinRecord(): ApiResult<OwnCheckinRecordData> =
        getEnvelope(
            path = "/v1/profile/checkin-record",
            serializer = OwnCheckinRecordData.serializer(),
            includeAuth = true,
        )

    /** Authenticated phone update (strict branch 1) against `PATCH /v1/profile` returning `{ changed }`. */
    suspend fun updateProfilePhone(
        request: ProfilePhoneUpdateRequest,
        idempotencyKey: String? = null,
    ): ApiResult<ProfileUpdateOutcome> =
        patchEnvelope(
            path = "/v1/profile",
            requestBody = request,
            requestSerializer = ProfilePhoneUpdateRequest.serializer(),
            responseSerializer = ProfileUpdateOutcome.serializer(),
            includeAuth = true,
            idempotencyKey = idempotencyKey,
        )

    /** Authenticated emergency contact pair update (strict branch 2) against `PATCH /v1/profile` returning `{ changed }`. */
    suspend fun updateProfileEmergencyContact(
        request: ProfileEmergencyContactUpdateRequest,
        idempotencyKey: String? = null,
    ): ApiResult<ProfileUpdateOutcome> =
        patchEnvelope(
            path = "/v1/profile",
            requestBody = request,
            requestSerializer = ProfileEmergencyContactUpdateRequest.serializer(),
            responseSerializer = ProfileUpdateOutcome.serializer(),
            includeAuth = true,
            idempotencyKey = idempotencyKey,
        )

    /** Authenticated own personal details edit (strict branch 3: preferredName, homeAddress, emergencyRelationship) against `PATCH /v1/profile` returning `{ changed }`. */
    suspend fun updateProfileOwnDetails(
        request: ProfileOwnDetailsUpdateRequest,
        idempotencyKey: String? = null,
    ): ApiResult<ProfileUpdateOutcome> =
        patchEnvelope(
            path = "/v1/profile",
            requestBody = request,
            requestSerializer = ProfileOwnDetailsUpdateRequest.serializer(),
            responseSerializer = ProfileUpdateOutcome.serializer(),
            includeAuth = true,
            idempotencyKey = idempotencyKey,
        )

    /** Authenticated list of caller's own HR details-change requests against `/v1/requests/details`. */
    suspend fun fetchMyDetailsRequests(): ApiResult<DetailsRequestsResponse> =
        getEnvelope(
            path = "/v1/requests/details",
            serializer = DetailsRequestsResponse.serializer(),
            includeAuth = true,
        )

    /** Authenticated HR details-change request submission ("Ask HR to change") against `/v1/requests/details`. */
    suspend fun createDetailsRequest(
        request: CreateDetailsRequestBody,
        idempotencyKey: String? = null,
    ): ApiResult<RequestIdResponse> =
        postEnvelope(
            path = "/v1/requests/details",
            requestBody = request,
            requestSerializer = CreateDetailsRequestBody.serializer(),
            responseSerializer = RequestIdResponse.serializer(),
            includeAuth = true,
            idempotencyKey = idempotencyKey,
        )

    /** Authenticated cancel of caller's own pending details-change request against `/v1/requests/details/{id}/cancel`. */
    suspend fun cancelDetailsRequest(
        requestId: String,
        idempotencyKey: String? = null,
    ): ApiResult<RequestIdResponse> =
        postEnvelope(
            path = "/v1/requests/details/${encodePathSegment(requestId, "requestId")}/cancel",
            requestBody = null,
            requestSerializer = null,
            responseSerializer = RequestIdResponse.serializer(),
            includeAuth = true,
            idempotencyKey = idempotencyKey,
        )

    /** Authenticated active sessions list against `/v1/account/sessions`. */
    suspend fun fetchSessions(): ApiResult<SessionsListResponse> =
        getEnvelope(
            path = "/v1/account/sessions",
            serializer = SessionsListResponse.serializer(),
            includeAuth = true,
        )

    /** Authenticated revoke of a non-current session against `/v1/account/sessions/{sessionId}`. */
    suspend fun revokeSession(sessionId: String): ApiResult<RevokeSessionResponse> =
        deleteEnvelope(
            path = "/v1/account/sessions/${encodePathSegment(sessionId, "sessionId")}",
            responseSerializer = RevokeSessionResponse.serializer(),
            includeAuth = true,
        )

    /** Authenticated revoke of all other active sessions against `/v1/account/sessions/sign-out-all`. */
    suspend fun signOutAllOtherSessions(
        idempotencyKey: String? = null,
    ): ApiResult<SignOutAllResponse> =
        postEnvelope(
            path = "/v1/account/sessions/sign-out-all",
            requestBody = null,
            requestSerializer = null,
            responseSerializer = SignOutAllResponse.serializer(),
            includeAuth = true,
            idempotencyKey = idempotencyKey,
        )

    /** Authenticated list of pending access requests against `/v1/access-requests/pending`. */
    suspend fun fetchPendingAccessRequests(): ApiResult<AccessRequestsPendingResponse> =
        getEnvelope(
            path = "/v1/access-requests/pending",
            serializer = AccessRequestsPendingResponse.serializer(),
            includeAuth = true,
        )

    /** Authenticated access request submission against `/v1/access-requests`. */
    suspend fun createAccessRequest(
        request: CreateAccessRequestBody,
        idempotencyKey: String? = null,
    ): ApiResult<CreateAccessRequestResponse> =
        postEnvelope(
            path = "/v1/access-requests",
            requestBody = request,
            requestSerializer = CreateAccessRequestBody.serializer(),
            responseSerializer = CreateAccessRequestResponse.serializer(),
            includeAuth = true,
            idempotencyKey = idempotencyKey,
        )

    /** Authenticated notifications inbox query against `/v1/notifications`. */
    suspend fun fetchNotifications(filter: String = "all"): ApiResult<NotificationsResponse> {
        val safeFilter = if (filter.equals("unread", ignoreCase = true)) "unread" else "all"
        return getEnvelope(
            path = "/v1/notifications?filter=$safeFilter",
            serializer = NotificationsResponse.serializer(),
            includeAuth = true,
        )
    }

    /** Authenticated mark-one notification read against `/v1/notifications/read`. */
    suspend fun markNotificationRead(
        id: String,
        idempotencyKey: String? = null,
    ): ApiResult<MarkNotificationReadResponse> =
        postEnvelope(
            path = "/v1/notifications/read",
            requestBody = MarkNotificationReadRequest(id = id),
            requestSerializer = MarkNotificationReadRequest.serializer(),
            responseSerializer = MarkNotificationReadResponse.serializer(),
            includeAuth = true,
            idempotencyKey = idempotencyKey,
        )

    /** Authenticated mark-all notifications read against `/v1/notifications/read`. */
    suspend fun markAllNotificationsRead(
        idempotencyKey: String? = null,
    ): ApiResult<MarkNotificationReadResponse> =
        postEnvelope(
            path = "/v1/notifications/read",
            requestBody = MarkNotificationReadRequest(all = true),
            requestSerializer = MarkNotificationReadRequest.serializer(),
            responseSerializer = MarkNotificationReadResponse.serializer(),
            includeAuth = true,
            idempotencyKey = idempotencyKey,
        )

    /** Authenticated FCM push token registration against `/v1/push/tokens`. */
    suspend fun registerPushToken(
        request: RegisterPushTokenRequest,
        idempotencyKey: String? = null,
    ): ApiResult<RegisterPushTokenResponse> =
        putEnvelope(
            path = "/v1/push/tokens",
            requestBody = request,
            requestSerializer = RegisterPushTokenRequest.serializer(),
            responseSerializer = RegisterPushTokenResponse.serializer(),
            includeAuth = true,
            idempotencyKey = idempotencyKey,
        )

    /** Authenticated removal of a registered device push token against `/v1/push/tokens/{deviceId}`. */
    suspend fun deletePushToken(deviceId: String): ApiResult<DeletePushTokenResponse> =
        deleteEnvelope(
            path = "/v1/push/tokens/$deviceId",
            responseSerializer = DeletePushTokenResponse.serializer(),
            includeAuth = true,
        )

    /** Authenticated employee monthly attendance summary and day log against `/v1/attendance/me`. */
    suspend fun fetchAttendanceMonth(month: String): ApiResult<AttendanceMonthResponse> =
        getEnvelope(
            path = "/v1/attendance/me?month=$month",
            serializer = AttendanceMonthResponse.serializer(),
            includeAuth = true,
        )

    /** Authenticated employee single-day attendance detail against `/v1/attendance/me/day`. */
    suspend fun fetchAttendanceDay(date: String): ApiResult<AttendanceDayDetailResponse> =
        getEnvelope(
            path = "/v1/attendance/me/day?date=$date",
            serializer = AttendanceDayDetailResponse.serializer(),
            includeAuth = true,
        )

    /**
     * Authenticated check-in or check-out attempt creation against canonical `/v1/checkin/attempts`
     * (redeeming an office QR via `POST /v1/checkin/office-qr` first when [CreateCheckinAttemptRequest.qrToken] is set).
     */
    suspend fun createCheckinAttempt(
        request: CreateCheckinAttemptRequest,
        idempotencyKey: String? = null,
    ): ApiResult<CreateCheckinAttemptResponse> {
        val kind = if (request.action.equals("check_out", ignoreCase = true) || request.action.equals("out", ignoreCase = true)) {
            "out"
        } else {
            "in"
        }
        val nowIso = java.time.Instant.now().toString()
        val qrCode = request.qrToken?.trim()?.takeIf { it.isNotEmpty() }
        val redemptionId = if (qrCode != null) {
            when (
                val redeem = postEnvelope(
                    path = "/v1/checkin/office-qr",
                    requestBody = RedeemCheckinOfficeCodeWireRequest(code = qrCode, kind = kind),
                    requestSerializer = RedeemCheckinOfficeCodeWireRequest.serializer(),
                    responseSerializer = RedeemCheckinOfficeCodeWireResponse.serializer(),
                    includeAuth = true,
                )
            ) {
                is ApiResult.Success -> redeem.data.redemptionId.takeIf { it.isNotBlank() }
                is ApiResult.Failure -> return redeem
                is ApiResult.NetworkError -> return redeem
            }
        } else {
            null
        }
        val gpsFix = if (request.latitude != null && request.longitude != null) {
            CheckinGpsFixWire(
                lat = request.latitude,
                lng = request.longitude,
                accuracyM = (request.accuracyMeters ?: 10.0).coerceAtLeast(0.0),
                fixAt = nowIso,
            )
        } else {
            null
        }
        val wireBody = CreateCheckinAttemptWireRequest(
            kind = kind,
            clientReportedAt = nowIso,
            gps = gpsFix,
            officeQrRedemptionId = redemptionId,
        )
        return when (
            val result = postEnvelope(
                path = "/v1/checkin/attempts",
                requestBody = wireBody,
                requestSerializer = CreateCheckinAttemptWireRequest.serializer(),
                responseSerializer = CreateCheckinAttemptWireResponse.serializer(),
                includeAuth = true,
                idempotencyKey = idempotencyKey ?: UUID.randomUUID().toString(),
            )
        ) {
            is ApiResult.Success -> ApiResult.Success(
                data = result.data.toAttemptResponse(request.action),
                requestId = result.requestId,
                statusCode = result.statusCode,
            )
            is ApiResult.Failure -> result
            is ApiResult.NetworkError -> result
        }
    }

    /** Authenticated liveness confirmation against `POST /v1/checkin/attempts/{attemptId}/confirm`. */
    suspend fun confirmCheckinAttempt(
        attemptId: String,
    ): ApiResult<ConfirmCheckinAttemptResponse> {
        val encodedAttemptId = encodePathSegment(attemptId, "attemptId")
        return postEnvelope(
            path = "/v1/checkin/attempts/$encodedAttemptId/confirm",
            requestBody = EmptyJsonBody(),
            requestSerializer = EmptyJsonBody.serializer(),
            responseSerializer = ConfirmCheckinAttemptResponse.serializer(),
            includeAuth = true,
        )
    }

    /** Authenticated commit of an open check-in attempt against `POST /v1/checkin/attempts/{attemptId}/commit`. */
    suspend fun commitCheckinAttempt(
        attemptId: String,
        request: CommitCheckinAttemptRequest,
        idempotencyKey: String? = null,
    ): ApiResult<CommitCheckinAttemptResponse> {
        val encodedAttemptId = encodePathSegment(attemptId, "attemptId")
        return when (
            val result = postEnvelope(
                path = "/v1/checkin/attempts/$encodedAttemptId/commit",
                requestBody = EmptyJsonBody(),
                requestSerializer = EmptyJsonBody.serializer(),
                responseSerializer = CommitCheckinAttemptWireResponse.serializer(),
                includeAuth = true,
                idempotencyKey = idempotencyKey,
            )
        ) {
            is ApiResult.Success -> ApiResult.Success(
                data = result.data.toCommitResponse(),
                requestId = result.requestId,
                statusCode = result.statusCode,
            )
            is ApiResult.Failure -> result
            is ApiResult.NetworkError -> result
        }
    }

    /** Authenticated list of the employee's own attendance correction requests against `/v1/attendance/corrections/me`. */
    suspend fun fetchMyCorrections(): ApiResult<AttendanceCorrectionsResponse> =
        getEnvelope(
            path = "/v1/attendance/corrections/me",
            serializer = AttendanceCorrectionsResponse.serializer(),
            includeAuth = true,
        )

    /** Authenticated creation of an employee attendance correction request against `POST /v1/attendance/corrections`. */
    suspend fun createCorrection(
        request: CreateCorrectionRequest,
        idempotencyKey: String? = null,
    ): ApiResult<CreateCorrectionResponse> {
        val kind = if (request.correctionType.equals("check_out", ignoreCase = true) ||
            request.correctionType.equals("out", ignoreCase = true)
        ) {
            "out"
        } else {
            "in"
        }
        val wireBody = CreateCorrectionWireRequest(
            date = request.date,
            kind = kind,
            time = request.requestedTime,
            reason = request.reason,
        )
        return postEnvelope(
            path = "/v1/attendance/corrections",
            requestBody = wireBody,
            requestSerializer = CreateCorrectionWireRequest.serializer(),
            responseSerializer = CreateCorrectionResponse.serializer(),
            includeAuth = true,
            idempotencyKey = idempotencyKey,
        )
    }

    /** Authenticated HR/Manager team attendance day view against `/v1/attendance/team/day`. */
    suspend fun fetchAttendanceTeamDay(date: String? = null): ApiResult<AttendanceTeamDayResponse> {
        val path = if (date.isNullOrBlank()) {
            "/v1/attendance/team/day"
        } else {
            "/v1/attendance/team/day?date=${java.net.URLEncoder.encode(date.trim(), Charsets.UTF_8.name())}"
        }
        return getEnvelope(
            path = path,
            serializer = AttendanceTeamDayResponse.serializer(),
            includeAuth = true,
        )
    }

    /** Authenticated HR/Manager attendance people roster against `/v1/attendance/team/people`. */
    suspend fun fetchAttendanceTeamPeople(): ApiResult<AttendanceTeamPeopleResponse> =
        getEnvelope(
            path = "/v1/attendance/team/people",
            serializer = AttendanceTeamPeopleResponse.serializer(),
            includeAuth = true,
        )

    /** Authenticated HR/Manager single-person monthly attendance against `/v1/attendance/team/people/{id}/month`. */
    suspend fun fetchAttendancePersonMonth(
        employeeId: String,
        month: String? = null,
    ): ApiResult<AttendancePersonMonthResponse> {
        val safeId = encodePathSegment(employeeId, "employeeId")
        val path = if (month.isNullOrBlank()) {
            "/v1/attendance/team/people/$safeId/month"
        } else {
            "/v1/attendance/team/people/$safeId/month?month=${java.net.URLEncoder.encode(month.trim(), Charsets.UTF_8.name())}"
        }
        return getEnvelope(
            path = path,
            serializer = AttendancePersonMonthResponse.serializer(),
            includeAuth = true,
        )
    }

    /** Authenticated HR check-in places setup against `/v1/attendance/places/setup`. */
    suspend fun fetchAttendancePlacesSetup(): ApiResult<AttendancePlacesSetupResponse> =
        getEnvelope(
            path = "/v1/attendance/places/setup",
            serializer = AttendancePlacesSetupResponse.serializer(),
            includeAuth = true,
        )

    /** Authenticated HR place creation against `/v1/attendance/places`. */
    suspend fun createAttendancePlace(
        request: CreateAttendancePlaceRequest,
        idempotencyKey: String? = null,
    ): ApiResult<AttendancePlaceItem> =
        postEnvelope(
            path = "/v1/attendance/places",
            requestBody = request,
            requestSerializer = CreateAttendancePlaceRequest.serializer(),
            responseSerializer = AttendancePlaceItem.serializer(),
            includeAuth = true,
            idempotencyKey = idempotencyKey,
        )

    /** Authenticated HR work shifts list against `/v1/attendance/shifts`. */
    suspend fun fetchAttendanceShifts(): ApiResult<AttendanceShiftsResponse> =
        getEnvelope(
            path = "/v1/attendance/shifts",
            serializer = AttendanceShiftsResponse.serializer(),
            includeAuth = true,
        )

    /** Authenticated HR working days week against `/v1/attendance/working-days`. */
    suspend fun fetchAttendanceWorkingDays(): ApiResult<WorkingDaysResponse> =
        getEnvelope(
            path = "/v1/attendance/working-days",
            serializer = WorkingDaysResponse.serializer(),
            includeAuth = true,
        )

    /** Authenticated list of available leave types against `/v1/leave/types`. */
    suspend fun fetchLeaveTypes(): ApiResult<LeaveTypesResponse> =
        getEnvelope(
            path = "/v1/leave/types",
            serializer = LeaveTypesResponse.serializer(),
            includeAuth = true,
        )

    /** Authenticated employee leave balances against `/v1/leave/balances`. */
    suspend fun fetchLeaveBalances(): ApiResult<LeaveBalancesResponse> =
        getEnvelope(
            path = "/v1/leave/balances",
            serializer = LeaveBalancesResponse.serializer(),
            includeAuth = true,
        )

    /** Authenticated live server workdays preview against `/v1/leave/workdays`. */
    suspend fun fetchLeaveWorkdays(from: String, to: String): ApiResult<LeaveWorkdaysPreviewResponse> =
        getEnvelope(
            path = "/v1/leave/workdays?from=$from&to=$to",
            serializer = LeaveWorkdaysPreviewResponse.serializer(),
            includeAuth = true,
        )

    /** Authenticated leave requests query against `/v1/leave/requests?scope=me|team`. */
    suspend fun fetchLeaveRequests(scope: String = "me"): ApiResult<LeaveRequestsResponse> {
        val safeScope = if (scope.equals("team", ignoreCase = true)) "team" else "me"
        return getEnvelope(
            path = "/v1/leave/requests?scope=$safeScope",
            serializer = LeaveRequestsResponse.serializer(),
            includeAuth = true,
        )
    }

    /** Authenticated leave request submission against `/v1/leave/requests`. */
    suspend fun createLeaveRequest(
        request: CreateLeaveRequestBody,
        idempotencyKey: String? = null,
    ): ApiResult<CreateLeaveRequestResponse> =
        postEnvelope(
            path = "/v1/leave/requests",
            requestBody = request,
            requestSerializer = CreateLeaveRequestBody.serializer(),
            responseSerializer = CreateLeaveRequestResponse.serializer(),
            includeAuth = true,
            idempotencyKey = idempotencyKey,
        )

    /** Authenticated leave request cancellation against `/v1/leave/requests/{id}/cancel`. */
    suspend fun cancelLeaveRequest(
        requestId: String,
        idempotencyKey: String? = null,
    ): ApiResult<CancelLeaveRequestResponse> =
        postEnvelope(
            path = "/v1/leave/requests/$requestId/cancel",
            requestBody = null,
            requestSerializer = null,
            responseSerializer = CancelLeaveRequestResponse.serializer(),
            includeAuth = true,
            idempotencyKey = idempotencyKey,
        )

    /** Authenticated HR or manager decision against `/v1/leave/requests/{id}/decision`. */
    suspend fun decideLeaveRequest(
        requestId: String,
        request: LeaveDecisionBody,
        idempotencyKey: String? = null,
    ): ApiResult<LeaveDecisionResponse> =
        postEnvelope(
            path = "/v1/leave/requests/$requestId/decision",
            requestBody = request,
            requestSerializer = LeaveDecisionBody.serializer(),
            responseSerializer = LeaveDecisionResponse.serializer(),
            includeAuth = true,
            idempotencyKey = idempotencyKey,
        )

    /** Authenticated HR follow-up question on a pending leave request against `/v1/leave/requests/{id}/question`. */
    suspend fun askLeaveQuestion(
        requestId: String,
        message: String,
        idempotencyKey: String? = null,
    ): ApiResult<LeaveDecisionResponse> =
        postEnvelope(
            path = "/v1/leave/requests/${encodePathSegment(requestId, "requestId")}/question",
            requestBody = LeaveMessageBody(message = message),
            requestSerializer = LeaveMessageBody.serializer(),
            responseSerializer = LeaveDecisionResponse.serializer(),
            includeAuth = true,
            idempotencyKey = idempotencyKey,
        )

    /** Authenticated employee reply on a leave request against `/v1/leave/requests/{id}/reply`. */
    suspend fun replyLeaveQuestion(
        requestId: String,
        message: String,
        idempotencyKey: String? = null,
    ): ApiResult<LeaveDecisionResponse> =
        postEnvelope(
            path = "/v1/leave/requests/${encodePathSegment(requestId, "requestId")}/reply",
            requestBody = LeaveMessageBody(message = message),
            requestSerializer = LeaveMessageBody.serializer(),
            responseSerializer = LeaveDecisionResponse.serializer(),
            includeAuth = true,
            idempotencyKey = idempotencyKey,
        )

    /** Authenticated HR withdrawal of an approval against `/v1/leave/requests/{id}/unapprove`. */
    suspend fun unapproveLeaveRequest(
        requestId: String,
        idempotencyKey: String? = null,
    ): ApiResult<LeaveDecisionResponse> =
        postEnvelope(
            path = "/v1/leave/requests/${encodePathSegment(requestId, "requestId")}/unapprove",
            requestBody = null,
            requestSerializer = null,
            responseSerializer = LeaveDecisionResponse.serializer(),
            includeAuth = true,
            idempotencyKey = idempotencyKey,
        )

    /** Authenticated HR team leave balances against `/v1/leave/team/balances`. */
    suspend fun fetchTeamLeaveBalances(): ApiResult<LeaveTeamBalancesResponse> =
        getEnvelope(
            path = "/v1/leave/team/balances",
            serializer = LeaveTeamBalancesResponse.serializer(),
            includeAuth = true,
        )

    /** Authenticated employee payslips list against `/v1/payslips/me`. */
    suspend fun fetchMyPayslips(year: Int? = null): ApiResult<PayslipsListResponse> {
        val path = if (year != null) "/v1/payslips/me?year=$year" else "/v1/payslips/me"
        return getEnvelope(
            path = path,
            serializer = PayslipsListResponse.serializer(),
            includeAuth = true,
        )
    }

    /** Authenticated employee payslip breakdown against `/v1/payslips/me/{id}`. */
    suspend fun fetchMyPayslipDetail(payslipId: String): ApiResult<PayslipDetailResponse> =
        getEnvelope(
            path = "/v1/payslips/me/$payslipId",
            serializer = PayslipDetailResponse.serializer(),
            includeAuth = true,
        )

    /** Authenticated short-lived signed PDF URL against `/v1/payslips/me/{id}/pdf`. */
    suspend fun fetchMyPayslipPdfUrl(payslipId: String): ApiResult<PayslipPdfUrlResponse> =
        getEnvelope(
            path = "/v1/payslips/me/$payslipId/pdf",
            serializer = PayslipPdfUrlResponse.serializer(),
            includeAuth = true,
        )

    /** Authenticated payslip question thread against `/v1/payslips/me/{id}/problem`. */
    suspend fun fetchPayslipProblem(payslipId: String): ApiResult<PayslipProblemResponse> =
        getEnvelope(
            path = "/v1/payslips/me/${encodePathSegment(payslipId, "payslipId")}/problem",
            serializer = PayslipProblemResponse.serializer(),
            includeAuth = true,
        )

    /** Authenticated "Ask about pay" submission against `/v1/payslips/me/{id}/problem`. */
    suspend fun submitPayslipProblem(
        payslipId: String,
        request: CreatePayslipProblemRequest,
        idempotencyKey: String? = null,
    ): ApiResult<CreatePayslipProblemResponse> =
        postEnvelope(
            path = "/v1/payslips/me/${encodePathSegment(payslipId, "payslipId")}/problem",
            requestBody = request,
            requestSerializer = CreatePayslipProblemRequest.serializer(),
            responseSerializer = CreatePayslipProblemResponse.serializer(),
            includeAuth = true,
            idempotencyKey = idempotencyKey,
        )

    /** Authenticated list of HR payroll runs against `/v1/payroll/runs`. */
    suspend fun fetchPayrollRuns(): ApiResult<PayrollRunsResponse> =
        getEnvelope(
            path = "/v1/payroll/runs",
            serializer = PayrollRunsResponse.serializer(),
            includeAuth = true,
        )

    /** Authenticated single HR payroll run detail against `/v1/payroll/runs/{runId}`. */
    suspend fun fetchPayrollRunDetail(runId: String): ApiResult<PayrollRunDetailResponse> {
        val encodedRunId = encodePathSegment(runId, "runId")
        return when (
            val wire = getEnvelope(
                path = "/v1/payroll/runs/$encodedRunId",
                serializer = PayrollRunDetailWireResponse.serializer(),
                includeAuth = true,
            )
        ) {
            is ApiResult.Success -> ApiResult.Success(
                data = wire.data.toDetailResponse(),
                requestId = wire.requestId,
                statusCode = wire.statusCode,
            )
            is ApiResult.Failure -> wire
            is ApiResult.NetworkError -> wire
        }
    }

    /** Authenticated draft payroll calculation trigger against `/v1/payroll/runs/{runId}/calculate`. */
    suspend fun calculatePayrollRun(
        runId: String,
        idempotencyKey: String? = null,
    ): ApiResult<CalculatePayrollRunResponse> {
        val encodedRunId = encodePathSegment(runId, "runId")
        return postEnvelope(
            path = "/v1/payroll/runs/$encodedRunId/calculate",
            requestBody = null,
            requestSerializer = null,
            responseSerializer = CalculatePayrollRunResponse.serializer(),
            includeAuth = true,
            idempotencyKey = idempotencyKey,
        )
    }

    /** Authenticated irreversible approval of a payroll run against canonical `POST /v1/payroll/runs/{runId}/actions`. */
    suspend fun approvePayrollRun(
        runId: String,
        request: PayrollTransitionRequest,
        idempotencyKey: String? = null,
    ): ApiResult<PayrollRunDetailResponse> =
        performPayrollRunAction(
            runId = runId,
            action = "approve",
            request = request,
            idempotencyKey = idempotencyKey,
        )

    /** Authenticated irreversible mark-paid transition against canonical `POST /v1/payroll/runs/{runId}/actions`. */
    suspend fun markPayrollRunPaid(
        runId: String,
        request: PayrollTransitionRequest,
        idempotencyKey: String? = null,
    ): ApiResult<PayrollRunDetailResponse> =
        performPayrollRunAction(
            runId = runId,
            action = "mark_paid",
            request = request,
            idempotencyKey = idempotencyKey,
        )

    private suspend fun performPayrollRunAction(
        runId: String,
        action: String,
        request: PayrollTransitionRequest,
        idempotencyKey: String?,
    ): ApiResult<PayrollRunDetailResponse> {
        val encodedRunId = encodePathSegment(runId, "runId")
        val wireReq = PayrollRunActionWireRequest(
            action = action,
            calculationVersion = request.expectedVersion,
            note = request.note,
        )
        return when (
            val res = postEnvelope(
                path = "/v1/payroll/runs/$encodedRunId/actions",
                requestBody = wireReq,
                requestSerializer = PayrollRunActionWireRequest.serializer(),
                responseSerializer = PayrollRunDetailWireResponse.serializer(),
                includeAuth = true,
                idempotencyKey = idempotencyKey,
            )
        ) {
            is ApiResult.Success -> {
                val mapped = res.data.toDetailResponse()
                if (res.data.run != null || res.data.items.isNotEmpty() || res.data.totals != null) {
                    ApiResult.Success(mapped, res.requestId, res.statusCode)
                } else {
                    when (val fresh = fetchPayrollRunDetail(runId)) {
                        is ApiResult.Success -> fresh
                        else -> ApiResult.Success(mapped, res.requestId, res.statusCode)
                    }
                }
            }
            is ApiResult.Failure -> res
            is ApiResult.NetworkError -> res
        }
    }

    /** Authenticated reopen-to-draft transition against `/v1/payroll/runs/{runId}/reopen`. */
    suspend fun reopenPayrollRun(
        runId: String,
        request: PayrollTransitionRequest,
        idempotencyKey: String? = null,
    ): ApiResult<PayrollRunDetailResponse> {
        val encodedRunId = encodePathSegment(runId, "runId")
        return when (
            val res = postEnvelope(
                path = "/v1/payroll/runs/$encodedRunId/reopen",
                requestBody = request,
                requestSerializer = PayrollTransitionRequest.serializer(),
                responseSerializer = PayrollRunDetailWireResponse.serializer(),
                includeAuth = true,
                idempotencyKey = idempotencyKey,
            )
        ) {
            is ApiResult.Success -> ApiResult.Success(res.data.toDetailResponse(), res.requestId, res.statusCode)
            is ApiResult.Failure -> res
            is ApiResult.NetworkError -> res
        }
    }

    /** Authenticated draft payroll adjustment mutation against canonical `POST /v1/payroll/runs/{runId}/people/{employeeId}/pay-items`. */
    suspend fun addPayrollAdjustment(
        runId: String,
        itemId: String,
        request: PayrollAdjustmentRequest,
        idempotencyKey: String? = null,
        employeeId: String? = null,
    ): ApiResult<PayrollRunDetailResponse> {
        val encodedRunId = encodePathSegment(runId, "runId")
        val encodedEmpId = encodePathSegment(employeeId ?: itemId, "employeeId")
        val wireBody = AddPayItemWireRequest(
            type = request.kind.trim().lowercase().takeIf { it in setOf("bonus", "deduction", "advance", "loan") } ?: "bonus",
            label = request.label,
            amountMinor = request.amountMinor,
            inputVersion = (request.expectedVersion ?: 1).coerceAtLeast(1),
        )
        return when (
            val res = postEnvelope(
                path = "/v1/payroll/runs/$encodedRunId/people/$encodedEmpId/pay-items",
                requestBody = wireBody,
                requestSerializer = AddPayItemWireRequest.serializer(),
                responseSerializer = PayrollRunDetailWireResponse.serializer(),
                includeAuth = true,
                idempotencyKey = idempotencyKey,
            )
        ) {
            is ApiResult.Success -> {
                if (res.data.run != null || res.data.totals != null) {
                    ApiResult.Success(res.data.toDetailResponse(), res.requestId, res.statusCode)
                } else {
                    when (val fresh = fetchPayrollRunDetail(runId)) {
                        is ApiResult.Success -> fresh
                        else -> ApiResult.Success(res.data.toDetailResponse(), res.requestId, res.statusCode)
                    }
                }
            }
            is ApiResult.Failure -> res
            is ApiResult.NetworkError -> res
        }
    }

    /** Authenticated removal of an employee item from a draft run against `/v1/payroll/runs/{runId}/items/{itemId}`. */
    suspend fun removePayrollEmployee(
        runId: String,
        itemId: String,
        idempotencyKey: String? = null,
    ): ApiResult<PayrollRunDetailResponse> {
        val encodedRunId = encodePathSegment(runId, "runId")
        val encodedItemId = encodePathSegment(itemId, "itemId")
        return deleteEnvelope(
            path = "/v1/payroll/runs/$encodedRunId/items/$encodedItemId",
            responseSerializer = PayrollRunDetailResponse.serializer(),
            includeAuth = true,
            idempotencyKey = idempotencyKey,
        )
    }

    /** Authenticated workspace payroll settings read against `/v1/payroll/settings`. */
    suspend fun fetchPayrollSettings(): ApiResult<PayrollSettingsData> =
        getEnvelope(
            path = "/v1/payroll/settings",
            serializer = PayrollSettingsData.serializer(),
            includeAuth = true,
        )

    /** Authenticated workspace payroll settings update with compare-and-set version against `/v1/payroll/settings`. */
    suspend fun updatePayrollSettings(
        request: UpdatePayrollSettingsRequest,
        idempotencyKey: String? = null,
    ): ApiResult<PayrollSettingsData> =
        patchEnvelope(
            path = "/v1/payroll/settings",
            requestBody = request,
            requestSerializer = UpdatePayrollSettingsRequest.serializer(),
            responseSerializer = PayrollSettingsData.serializer(),
            includeAuth = true,
            idempotencyKey = idempotencyKey,
        )

    // People edit/create calls pin both bearer and workplace for the entire HTTP
    // attempt. They never use the generic auto-refresh/retry path that could resolve
    // credentials again after a workspace/account transition. Only a verified
    // /v1/session identity may create a scope. No token is returned to the ViewModel.
    private data class PeopleCredentials(val bearer: String, val workplaceId: String) {
        override fun toString(): String = "PeopleCredentials(redacted)"
        fun digest(): String = MessageDigest.getInstance("SHA-256")
            .digest(bearer.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }

    @Volatile
    private var verifiedPeopleScope: PeopleActorScope? = null
    private val strictPeopleJson = Json { explicitNulls = true; ignoreUnknownKeys = false }
    private val peopleSessionJson = Json { explicitNulls = true; ignoreUnknownKeys = true }

    private fun peopleCredentials(): PeopleCredentials? {
        val bearer = tokenOwner.accessToken()?.takeIf { it.isNotBlank() } ?: return null
        val workplace = canonicalPeopleUuid(tokenOwner.workplaceId()) ?: return null
        // Read again to avoid combining credentials across an account/workplace transition.
        if (bearer != tokenOwner.accessToken() || workplace != canonicalPeopleUuid(tokenOwner.workplaceId())) return null
        return PeopleCredentials(bearer, workplace)
    }

    private fun retiredPeopleScope(): ApiResult.Failure =
        ApiResult.Failure("people_scope_retired", "The active account or workspace changed. Reopen People.", requestIdProvider(), 0)

    private fun notSentPeopleScope(): ApiResult.Failure =
        ApiResult.Failure("people_scope_not_sent", "The active account or selection changed.", requestIdProvider(), 0)

    internal fun isPeopleScopeCurrent(scope: PeopleActorScope): Boolean =
        peopleCredentials()?.let {
            it.workplaceId == scope.identity.workplaceId && it.digest() == scope.credentialDigest
        } == true

    internal suspend fun verifyPeopleScope(
        allowTokenRefresh: Boolean = false,
        presentationCurrent: () -> Boolean,
    ): ApiResult<PeopleActorScope> {
        if (!presentationCurrent()) return retiredPeopleScope()
        var credentials = peopleCredentials() ?: return retiredPeopleScope()
        verifiedPeopleScope?.takeIf { isPeopleScopeCurrent(it) }?.let {
            return ApiResult.Success(it, requestIdProvider(), 200)
        }
        var result = executeOnce(
            method = HttpMethod.Get,
            path = "/v1/session",
            requestBody = null as JsonElement?,
            requestSerializer = null,
            responseSerializer = JsonElement.serializer(),
            includeAuth = true,
            idempotencyKey = null,
            bearerOverride = credentials.bearer,
            workplaceOverride = credentials.workplaceId,
            preWireGuard = { presentationCurrent() && peopleCredentials() == credentials },
        ).result
        if (!presentationCurrent() || peopleCredentials() != credentials) return retiredPeopleScope()
        if (allowTokenRefresh && result is ApiResult.Failure && result.statusCode == HTTP_UNAUTHORIZED) {
            val refreshedBearer = try {
                tokenOwner.refreshSingleFlight(
                    staleAccessToken = credentials.bearer,
                    clearOnFailure = true,
                ) { currentRefresh ->
                    when (val refreshResult = refreshToken(RefreshRequest(refreshToken = currentRefresh))) {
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
                return transient.result
            } catch (_: Throwable) {
                tokenOwner.clearSessionTokens()
                tokenOwner.notifySessionExpired()
                return result
            }
            if (!presentationCurrent()) return retiredPeopleScope()
            val refreshedCredentials = peopleCredentials() ?: return retiredPeopleScope()
            if (refreshedCredentials.bearer != refreshedBearer || refreshedCredentials.workplaceId != credentials.workplaceId) {
                return retiredPeopleScope()
            }
            credentials = refreshedCredentials
            result = executeOnce(
                method = HttpMethod.Get,
                path = "/v1/session",
                requestBody = null as JsonElement?,
                requestSerializer = null,
                responseSerializer = JsonElement.serializer(),
                includeAuth = true,
                idempotencyKey = null,
                bearerOverride = credentials.bearer,
                workplaceOverride = credentials.workplaceId,
                preWireGuard = { presentationCurrent() && peopleCredentials() == credentials },
            ).result
            if (!presentationCurrent() || peopleCredentials() != credentials) return retiredPeopleScope()
        }
        return when (result) {
            is ApiResult.Success -> {
                val session = runCatching { peopleSessionJson.decodeFromJsonElement(PeopleSessionIdentity.serializer(), result.data) }.getOrNull()
                    ?: return ApiResult.Failure("people_scope_unverified", "Could not verify the active account.", result.requestId, result.statusCode)
                val actor = canonicalPeopleUuid(session.userId)
                val sessionId = canonicalPeopleUuid(session.sessionId)
                val org = canonicalPeopleUuid(session.orgId) ?: return retiredPeopleScope()
                if (actor == null || sessionId == null || org != credentials.workplaceId) return retiredPeopleScope()
                val scope = PeopleActorScope(PeopleActorIdentity(actor, sessionId, org), credentials.digest())
                if (!isPeopleScopeCurrent(scope)) return retiredPeopleScope()
                verifiedPeopleScope = scope
                ApiResult.Success(scope, result.requestId, result.statusCode)
            }
            is ApiResult.Failure -> result
            is ApiResult.NetworkError -> result
        }
    }

    private suspend fun <T> peopleScopedRequest(
        scope: PeopleActorScope,
        method: HttpMethod,
        path: String,
        serializer: KSerializer<T>,
        presentationCurrent: () -> Boolean,
        requestBody: JsonElement? = null,
        idempotencyKey: String? = null,
    ): ApiResult<T> {
        if (!presentationCurrent()) return notSentPeopleScope()
        val credentials = peopleCredentials() ?: return notSentPeopleScope()
        if (credentials.workplaceId != scope.identity.workplaceId || credentials.digest() != scope.credentialDigest) {
            return notSentPeopleScope()
        }
        val result = executeOnce(
            method = method,
            path = path,
            requestBody = requestBody,
            requestSerializer = JsonElement.serializer(),
            responseSerializer = JsonElement.serializer(),
            includeAuth = true,
            idempotencyKey = idempotencyKey,
            bearerOverride = credentials.bearer,
            workplaceOverride = credentials.workplaceId,
            preWireGuard = { presentationCurrent() && isPeopleScopeCurrent(scope) },
        ).result

        // A refused pre-wire guard has made no HTTP attempt; preserve this fact
        // separately from the ambiguous outcome of an already-sent request.
        if (result is ApiResult.Failure && result.code == "people_scope_not_sent" && result.statusCode == 0) return result
        if (!presentationCurrent() || !isPeopleScopeCurrent(scope)) return retiredPeopleScope()
        if (result is ApiResult.Failure && result.statusCode == HTTP_UNAUTHORIZED) verifiedPeopleScope = null
        return when (result) {
            is ApiResult.Success -> {
                val data = runCatching { strictPeopleJson.decodeFromJsonElement(serializer, result.data) }.getOrNull()
                    ?: return ApiResult.Failure("people_contract_invalid", "The server response was incomplete. Refresh to check.", result.requestId, result.statusCode)
                ApiResult.Success(data, result.requestId, result.statusCode)
            }
            is ApiResult.Failure -> result
            is ApiResult.NetworkError -> result
        }
    }

    internal suspend fun fetchPeopleScoped(scope: PeopleActorScope, query: String?, status: String?, presentationCurrent: () -> Boolean): ApiResult<PeopleDirectorySnapshot> {
        val params = buildList {
            if (!query.isNullOrBlank()) add("q=${java.net.URLEncoder.encode(query.trim(), Charsets.UTF_8.name())}")
            if (!status.isNullOrBlank()) add("status=${java.net.URLEncoder.encode(status.trim(), Charsets.UTF_8.name())}")
        }
        val path = if (params.isEmpty()) "/v1/people" else "/v1/people?${params.joinToString("&")}"
        return peopleScopedRequest(scope, HttpMethod.Get, path, PeopleDirectorySnapshot.serializer(), presentationCurrent)
    }

    internal suspend fun fetchPeopleOptionsScoped(scope: PeopleActorScope, presentationCurrent: () -> Boolean): ApiResult<PeopleOptionsSnapshot> =
        peopleScopedRequest(scope, HttpMethod.Get, "/v1/people/options", PeopleOptionsSnapshot.serializer(), presentationCurrent)

    internal suspend fun fetchPersonEditSource(scope: PeopleActorScope, personId: String, presentationCurrent: () -> Boolean): ApiResult<PersonEditSource> =
        peopleScopedRequest(scope, HttpMethod.Get, "/v1/people/${encodePathSegment(personId, "personId")}", PersonEditSource.serializer(), presentationCurrent)

    internal suspend fun fetchPersonSignInScoped(scope: PeopleActorScope, personId: String, presentationCurrent: () -> Boolean): ApiResult<PeopleSignInSnapshot> =
        peopleScopedRequest(scope, HttpMethod.Get, "/v1/people/${encodePathSegment(personId, "personId")}/sign-in", PeopleSignInSnapshot.serializer(), presentationCurrent)

    internal suspend fun editPersonScoped(scope: PeopleActorScope, personId: String, payload: JsonObject, idempotencyKey: String, presentationCurrent: () -> Boolean): ApiResult<PeopleDetailsReceipt> =
        peopleScopedRequest(scope, HttpMethod.Patch, "/v1/people/${encodePathSegment(personId, "personId")}/details", PeopleDetailsReceipt.serializer(), presentationCurrent, payload, idempotencyKey)

    internal suspend fun createPersonScoped(scope: PeopleActorScope, request: CreatePersonRequest, idempotencyKey: String, presentationCurrent: () -> Boolean): ApiResult<PeopleCreateReceipt> =
        peopleScopedRequest(scope, HttpMethod.Post, "/v1/people", PeopleCreateReceipt.serializer(), presentationCurrent, json.encodeToJsonElement(CreatePersonRequest.serializer(), request), idempotencyKey)

    /** Canonical document listing, scoped to the verified caller and optional employee UUID. */
    internal suspend fun fetchDocumentsScoped(
        scope: PeopleActorScope,
        employeeId: String?,
        presentationCurrent: () -> Boolean,
    ): ApiResult<PeopleDocumentSnapshot> {
        val canonical = employeeId?.let { canonicalPeopleUuid(it) ?: return notSentPeopleScope() }
        val path = if (canonical == null) "/v1/documents" else "/v1/documents?employeeId=$canonical"
        return peopleScopedRequest(scope, HttpMethod.Get, path, PeopleDocumentSnapshot.serializer(), presentationCurrent)
    }

    internal suspend fun fetchDocumentDownloadScoped(
        scope: PeopleActorScope,
        documentId: String,
        presentationCurrent: () -> Boolean,
    ): ApiResult<PeopleDocumentDownloadReceipt> {
        val id = canonicalPeopleUuid(documentId) ?: return notSentPeopleScope()
        return peopleScopedRequest(scope, HttpMethod.Get, "/v1/documents/$id/download", PeopleDocumentDownloadReceipt.serializer(), presentationCurrent)
    }

    /** The existing invite bridge is intentionally NOT idempotent. Never replay automatically. */
    internal suspend fun invitePersonScoped(
        scope: PeopleActorScope, personId: String, presentationCurrent: () -> Boolean,
    ): ApiResult<PeopleInviteReceipt> {
        val id = canonicalPeopleUuid(personId) ?: return notSentPeopleScope()
        val result = peopleScopedRequest(scope, HttpMethod.Post, "/v1/people/$id/invite",
            JsonObject.serializer(), presentationCurrent, json.encodeToJsonElement(InvitePersonRequest.serializer(), InvitePersonRequest(send = "link")))
        return when (result) {
            is ApiResult.Success -> {
                // Optional in the wire contract means absent, not explicit null.
                // The link and delivery enum are validated without retaining any raw response.
                fun string(field: String): String? = (result.data[field] as? kotlinx.serialization.json.JsonPrimitive)
                    ?.takeIf { it.isString }?.content
                val valid = result.data.keys.all { it in setOf("orgId", "link", "email") } &&
                    canonicalPeopleUuid(string("orgId")) != null &&
                    ("link" !in result.data || isPeopleSecretHttps(string("link"))) &&
                    ("email" !in result.data || string("email")?.let { it in setOf("sent", "not_sent", "unknown") } == true)
                val receipt = if (valid) runCatching {
                    strictPeopleJson.decodeFromJsonElement(PeopleInviteReceipt.serializer(), result.data)
                }.getOrNull() else null
                if (receipt == null) ApiResult.Failure("people_contract_invalid", "Invitation result could not be verified.", result.requestId, result.statusCode)
                else ApiResult.Success(receipt, result.requestId, result.statusCode)
            }
            is ApiResult.Failure -> result
            is ApiResult.NetworkError -> result
        }
    }

    internal suspend fun resetPersonSignInScoped(
        scope: PeopleActorScope, personId: String, key: String, presentationCurrent: () -> Boolean,
    ): ApiResult<PeopleResetReceipt> =
        peopleScopedRequest(scope, HttpMethod.Post, "/v1/people/${encodePathSegment(personId, "personId")}/sign-in/reset",
            PeopleResetReceipt.serializer(), presentationCurrent, idempotencyKey = key)

    internal suspend fun removePersonAccessScoped(
        scope: PeopleActorScope, personId: String, key: String, presentationCurrent: () -> Boolean,
    ): ApiResult<PeopleRemoveReceipt> =
        peopleScopedRequest(scope, HttpMethod.Post, "/v1/people/${encodePathSegment(personId, "personId")}/sign-in/remove",
            PeopleRemoveReceipt.serializer(), presentationCurrent, idempotencyKey = key)

    /** Dormant exact registration wire, after a real scoped storage upload; never enables upload UI. */
    internal suspend fun registerDocumentScoped(
        scope: PeopleActorScope, request: RegisterDocumentRequest, key: String, presentationCurrent: () -> Boolean,
    ): ApiResult<RegisterDocumentReceipt> {
        if (canonicalPeopleUuid(request.employeeId) == null || canonicalPeopleUuid(key) == null) return notSentPeopleScope()
        val result = peopleScopedRequest(scope, HttpMethod.Post, "/v1/documents", RegisterDocumentReceipt.serializer(),
            presentationCurrent, json.encodeToJsonElement(RegisterDocumentRequest.serializer(), request), key)
        if (result is ApiResult.Success && (canonicalPeopleUuid(result.data.id) == null ||
                canonicalPeopleUuid(result.data.employeeId) != canonicalPeopleUuid(request.employeeId) ||
                result.data.title != request.title || result.data.category != request.category)) {
            return ApiResult.Failure("people_contract_invalid", "Document registration receipt did not match.", result.requestId, result.statusCode)
        }
        return result
    }

    /** Authenticated employee directory query against `/v1/people`. */
    suspend fun fetchPeople(
        query: String? = null,
        status: String? = null,
    ): ApiResult<PeopleListResponse> {
        val params = buildList {
            if (!query.isNullOrBlank()) {
                add("q=${java.net.URLEncoder.encode(query.trim(), Charsets.UTF_8.name())}")
            }
            if (!status.isNullOrBlank()) {
                add("status=${java.net.URLEncoder.encode(status.trim(), Charsets.UTF_8.name())}")
            }
        }
        val path = if (params.isEmpty()) "/v1/people" else "/v1/people?${params.joinToString("&")}"
        return getEnvelope(
            path = path,
            serializer = PeopleListResponse.serializer(),
            includeAuth = true,
        )
    }

    /** Authenticated employee record detail against `/v1/people/{id}`. */
    suspend fun fetchPersonDetail(personId: String): ApiResult<PersonDetail> =
        getEnvelope(
            path = "/v1/people/$personId",
            serializer = PersonDetail.serializer(),
            includeAuth = true,
        )

    /** Authenticated HR employee update against `/v1/people/{id}` with idempotency key. */
    suspend fun updatePerson(
        personId: String,
        request: UpdatePersonRequest,
        idempotencyKey: String? = null,
    ): ApiResult<UpdatePersonReceipt> =
        patchEnvelope(
            path = "/v1/people/$personId",
            requestBody = request,
            requestSerializer = UpdatePersonRequest.serializer(),
            responseSerializer = UpdatePersonReceipt.serializer(),
            includeAuth = true,
            idempotencyKey = idempotencyKey,
        )

    /** Authenticated HR options & capabilities against `/v1/people/options`. */
    suspend fun fetchPeopleOptions(): ApiResult<PeopleOptionsResponse> =
        getEnvelope(
            path = "/v1/people/options",
            serializer = PeopleOptionsResponse.serializer(),
            includeAuth = true,
        )

    /** Authenticated HR add person against `/v1/people`. */
    suspend fun createPerson(
        request: CreatePersonRequest,
        idempotencyKey: String? = null,
    ): ApiResult<CreatePersonResponse> =
        postEnvelope(
            path = "/v1/people",
            requestBody = request,
            requestSerializer = CreatePersonRequest.serializer(),
            responseSerializer = CreatePersonResponse.serializer(),
            includeAuth = true,
            idempotencyKey = idempotencyKey,
        )

    /** Authenticated HR sign-in access state for a person against `/v1/people/{id}/sign-in`. */
    suspend fun fetchPersonSignIn(personId: String): ApiResult<PersonSignInStatusResponse> =
        getEnvelope(
            path = "/v1/people/${encodePathSegment(personId, "personId")}/sign-in",
            serializer = PersonSignInStatusResponse.serializer(),
            includeAuth = true,
        )

    /** Authenticated waiting HR details-change requests against `/v1/requests/details/waiting`. */
    suspend fun fetchWaitingDetailsRequests(): ApiResult<DetailsRequestsResponse> =
        getEnvelope(
            path = "/v1/requests/details/waiting",
            serializer = DetailsRequestsResponse.serializer(),
            includeAuth = true,
        )

    /** Authenticated HR decision on a details-change request against `/v1/requests/details/{id}/decision`. */
    suspend fun decideDetailsRequest(
        requestId: String,
        request: DecideDetailsRequestBody,
        idempotencyKey: String? = null,
    ): ApiResult<RequestIdResponse> =
        postEnvelope(
            path = "/v1/requests/details/${encodePathSegment(requestId, "requestId")}/decision",
            requestBody = request,
            requestSerializer = DecideDetailsRequestBody.serializer(),
            responseSerializer = RequestIdResponse.serializer(),
            includeAuth = true,
            idempotencyKey = idempotencyKey,
        )

    /** Authenticated waiting HR service requests against `/v1/requests/services/waiting`. */
    suspend fun fetchWaitingServiceRequests(): ApiResult<ServiceRequestsResponse> =
        getEnvelope(
            path = "/v1/requests/services/waiting",
            serializer = ServiceRequestsResponse.serializer(),
            includeAuth = true,
        )

    /** Authenticated HR decision on a service request against `/v1/requests/services/{id}/decision`. */
    suspend fun decideServiceRequest(
        requestId: String,
        request: DecideServiceRequestBody,
        idempotencyKey: String? = null,
    ): ApiResult<RequestIdResponse> =
        postEnvelope(
            path = "/v1/requests/services/${encodePathSegment(requestId, "requestId")}/decision",
            requestBody = request,
            requestSerializer = DecideServiceRequestBody.serializer(),
            responseSerializer = RequestIdResponse.serializer(),
            includeAuth = true,
            idempotencyKey = idempotencyKey,
        )

    /** Authenticated signed upload URL request against `/v1/uploads/sign`. */
    suspend fun requestSignedUpload(
        request: SignUploadRequest,
        idempotencyKey: String? = null,
    ): ApiResult<SignUploadResponse> =
        postEnvelope(
            path = "/v1/uploads/sign",
            requestBody = request,
            requestSerializer = SignUploadRequest.serializer(),
            responseSerializer = SignUploadResponse.serializer(),
            includeAuth = true,
            idempotencyKey = idempotencyKey,
        )

    /** Authenticated unified approvals & requests queue against `/v1/approvals`. */
    suspend fun fetchApprovalsQueue(
        bucket: String? = null,
        kind: String? = null,
    ): ApiResult<ApprovalsQueueResponse> {
        val params = buildList {
            if (!bucket.isNullOrBlank()) {
                add("bucket=${java.net.URLEncoder.encode(bucket.trim(), Charsets.UTF_8.name())}")
            }
            if (!kind.isNullOrBlank()) {
                add("kind=${java.net.URLEncoder.encode(kind.trim(), Charsets.UTF_8.name())}")
            }
        }
        val path = if (params.isEmpty()) "/v1/approvals" else "/v1/approvals?${params.joinToString("&")}"
        return when (
            val wire = getEnvelope(
                path = path,
                serializer = ApprovalsWireResponse.serializer(),
                includeAuth = true,
            )
        ) {
            is ApiResult.Success -> ApiResult.Success(
                data = wire.data.toQueueResponse(),
                requestId = wire.requestId,
                statusCode = wire.statusCode,
            )
            is ApiResult.Failure -> wire
            is ApiResult.NetworkError -> wire
        }
    }

    /**
     * Authenticated live detail re-validation (Hard Rule AI-001).
     * Queries `GET /v1/approvals/{kind}/{id}` first; when the canonical server does not mount a
     * per-item route (HTTP 404), performs real live re-validation against `GET /v1/approvals`
     * and returns the matching item or fails closed if the item is no longer pending.
     */
    suspend fun fetchApprovalDetail(
        kind: String,
        id: String,
    ): ApiResult<ApprovalQueueItem> {
        val encodedKind = encodePathSegment(kind, "kind")
        val encodedId = encodePathSegment(id, "id")
        val direct = getEnvelope(
            path = "/v1/approvals/$encodedKind/$encodedId",
            serializer = ApprovalWireItem.serializer(),
            includeAuth = true,
        )
        return when (direct) {
            is ApiResult.Success -> ApiResult.Success(
                data = direct.data.toQueueItem(),
                requestId = direct.requestId,
                statusCode = direct.statusCode,
            )
            is ApiResult.Failure -> {
                if (direct.statusCode != 404) {
                    direct
                } else {
                    when (val liveQueue = fetchApprovalsQueue()) {
                        is ApiResult.Success -> {
                            val matched = liveQueue.data.items.firstOrNull {
                                it.id == id && it.kind.equals(kind, ignoreCase = true)
                            }
                            if (matched != null) {
                                ApiResult.Success(
                                    data = matched,
                                    requestId = liveQueue.requestId,
                                    statusCode = liveQueue.statusCode,
                                )
                            } else {
                                ApiResult.Failure(
                                    code = "not_found",
                                    message = "This request is no longer waiting for approval.",
                                    requestId = liveQueue.requestId,
                                    statusCode = 404,
                                )
                            }
                        }
                        is ApiResult.Failure -> liveQueue
                        is ApiResult.NetworkError -> liveQueue
                    }
                }
            }
            is ApiResult.NetworkError -> direct
        }
    }

    /** Authenticated approval decision mutation against `/v1/approvals/{kind}/{id}/decision`. */
    suspend fun decideApproval(
        kind: String,
        id: String,
        request: ApprovalDecisionRequest,
        idempotencyKey: String? = null,
    ): ApiResult<ApprovalDecisionResponse> {
        val encodedKind = encodePathSegment(kind, "kind")
        val encodedId = encodePathSegment(id, "id")
        val normalizedDecision = if (
            kind.equals("leave", ignoreCase = true) ||
            kind.equals("attendance", ignoreCase = true)
        ) {
            when (request.decision.trim().lowercase()) {
                "approved", "approve" -> "approve"
                "declined", "rejected", "reject" -> "reject"
                else -> request.decision
            }
        } else {
            request.decision
        }
        return postEnvelope(
            path = "/v1/approvals/$encodedKind/$encodedId/decision",
            requestBody = request.copy(decision = normalizedDecision),
            requestSerializer = ApprovalDecisionRequest.serializer(),
            responseSerializer = ApprovalDecisionResponse.serializer(),
            includeAuth = true,
            idempotencyKey = idempotencyKey,
        )
    }

    /** Authenticated manual receipt check mutation against `/v1/approvals/{kind}/{id}/check`. */
    suspend fun markApprovalChecked(
        kind: String,
        id: String,
        request: ReceiptCheckRequest = ReceiptCheckRequest(),
        idempotencyKey: String? = null,
    ): ApiResult<ApprovalDecisionResponse> {
        val encodedKind = encodePathSegment(kind, "kind")
        val encodedId = encodePathSegment(id, "id")
        return postEnvelope(
            path = "/v1/approvals/$encodedKind/$encodedId/check",
            requestBody = request,
            requestSerializer = ReceiptCheckRequest.serializer(),
            responseSerializer = ApprovalDecisionResponse.serializer(),
            includeAuth = true,
            idempotencyKey = idempotencyKey,
        )
    }

    /** Authenticated list of Dina conversations against `/v1/dina/conversations`. */
    suspend fun fetchDinaThreads(): ApiResult<DinaThreadsResponse> =
        getEnvelope(
            path = "/v1/dina/conversations",
            serializer = DinaThreadsResponse.serializer(),
            includeAuth = true,
        )

    /** Authenticated single Dina conversation detail against `/v1/dina/conversations/{chatId}`. */
    suspend fun fetchDinaThread(chatId: String): ApiResult<DinaThreadDetailResponse> {
        val encodedChatId = encodePathSegment(chatId, "chatId")
        return when (
            val wire = getEnvelope(
                path = "/v1/dina/conversations/$encodedChatId",
                serializer = DinaConversationDetailWireResponse.serializer(),
                includeAuth = true,
            )
        ) {
            is ApiResult.Success -> ApiResult.Success(
                data = wire.data.toThreadDetail(chatId),
                requestId = wire.requestId,
                statusCode = wire.statusCode,
            )
            is ApiResult.Failure -> wire
            is ApiResult.NetworkError -> wire
        }
    }

    /** Authenticated best-effort cancellation of an active Dina run against `/v1/dina/runs/{runId}/cancel`. */
    suspend fun cancelDinaRun(
        runId: String,
        idempotencyKey: String? = null,
    ): ApiResult<DinaCancelResponse> {
        val encodedRunId = encodePathSegment(runId, "runId")
        return postEnvelope(
            path = "/v1/dina/runs/$encodedRunId/cancel",
            requestBody = null as Unit?,
            requestSerializer = null,
            responseSerializer = DinaCancelResponse.serializer(),
            includeAuth = true,
            idempotencyKey = idempotencyKey,
        )
    }

    /**
     * Authenticated Dina saved memories & usage limits composed from canonical
     * `GET /v1/dina/memories` and `GET /v1/dina/limits`.
     */
    suspend fun fetchDinaPreferences(): ApiResult<DinaPreferencesData> {
        val memoriesResult = getEnvelope(
            path = "/v1/dina/memories",
            serializer = DinaMemoriesListWireResponse.serializer(),
            includeAuth = true,
        )
        val memories = when (memoriesResult) {
            is ApiResult.Success -> memoriesResult
            is ApiResult.Failure -> return memoriesResult
            is ApiResult.NetworkError -> return memoriesResult
        }
        val limits = when (val limitsRes = fetchDinaLimits()) {
            is ApiResult.Success -> limitsRes.data
            else -> null
        }
        return ApiResult.Success(
            data = DinaPreferencesData(
                creditsUsed = limits?.monthlyCreditsUsed ?: 0,
                creditsLimit = limits?.monthlyCreditsLimit ?: 0,
                memories = memories.data.memories,
            ),
            requestId = memories.requestId,
            statusCode = memories.statusCode,
        )
    }

    /** Authenticated Dina preferences update with compare-and-set version against `/v1/dina/preferences`. */
    suspend fun updateDinaPreferences(
        request: UpdateDinaPreferencesRequest,
        idempotencyKey: String? = null,
    ): ApiResult<DinaPreferencesData> =
        patchEnvelope(
            path = "/v1/dina/preferences",
            requestBody = request,
            requestSerializer = UpdateDinaPreferencesRequest.serializer(),
            responseSerializer = DinaPreferencesData.serializer(),
            includeAuth = true,
            idempotencyKey = idempotencyKey,
        )

    /** Authenticated deletion of a saved Dina memory against `/v1/dina/memories/{memoryId}`. */
    suspend fun deleteDinaMemory(memoryId: String): ApiResult<DinaCancelResponse> {
        val encodedMemoryId = encodePathSegment(memoryId, "memoryId")
        return deleteEnvelope(
            path = "/v1/dina/memories/$encodedMemoryId",
            responseSerializer = DinaCancelResponse.serializer(),
            includeAuth = true,
        )
    }

    /** Authenticated reset of Dina user preferences to defaults against `/v1/dina/preferences/reset`. */
    suspend fun resetDinaPreferences(
        idempotencyKey: String? = null,
    ): ApiResult<DinaPreferencesData> =
        postEnvelope(
            path = "/v1/dina/preferences/reset",
            requestBody = null as Unit?,
            requestSerializer = null,
            responseSerializer = DinaPreferencesData.serializer(),
            includeAuth = true,
            idempotencyKey = idempotencyKey,
        )

    /** Authenticated Dina daily/monthly limits against `/v1/dina/limits`. */
    suspend fun fetchDinaLimits(): ApiResult<DinaLimitsData> =
        getEnvelope(
            path = "/v1/dina/limits",
            serializer = DinaLimitsData.serializer(),
            includeAuth = true,
        )

    /** Authenticated Dina automations list against `/v1/dina/automations`. */
    suspend fun fetchDinaAutomations(): ApiResult<DinaAutomationsResponse> =
        getEnvelope(
            path = "/v1/dina/automations",
            serializer = DinaAutomationsResponse.serializer(),
            includeAuth = true,
        )

    /** Authenticated Dina automation action against `/v1/dina/automations/{id}/actions`. */
    suspend fun runDinaAutomationAction(
        automationId: String,
        action: String,
        idempotencyKey: String? = null,
    ): ApiResult<DinaAutomationActionResponse> =
        postEnvelope(
            path = "/v1/dina/automations/${encodePathSegment(automationId, "automationId")}/actions",
            requestBody = DinaAutomationActionRequest(action = action),
            requestSerializer = DinaAutomationActionRequest.serializer(),
            responseSerializer = DinaAutomationActionResponse.serializer(),
            includeAuth = true,
            idempotencyKey = idempotencyKey,
        )

    /** Authenticated Dina artifacts list against `/v1/dina/artifacts`. */
    suspend fun fetchDinaArtifacts(): ApiResult<DinaArtifactsResponse> =
        getEnvelope(
            path = "/v1/dina/artifacts",
            serializer = DinaArtifactsResponse.serializer(),
            includeAuth = true,
        )

    /** Authenticated short-lived Dina artifact download URL against `/v1/dina/artifacts/{id}/download`. */
    suspend fun fetchDinaArtifactDownloadUrl(artifactId: String): ApiResult<DinaArtifactDownloadResponse> =
        getEnvelope(
            path = "/v1/dina/artifacts/${encodePathSegment(artifactId, "artifactId")}/download",
            serializer = DinaArtifactDownloadResponse.serializer(),
            includeAuth = true,
        )

    /** Authenticated hiring candidates read against canonical `/v1/hiring/candidates` (or `?archived=true`). */
    suspend fun fetchHiringBoard(includeArchived: Boolean = false): ApiResult<HiringBoardResponse> {
        val path = if (includeArchived) "/v1/hiring/candidates?archived=true" else "/v1/hiring/candidates"
        return when (
            val result = getEnvelope(
                path = path,
                serializer = HiringBoardResponse.serializer(),
                includeAuth = true,
            )
        ) {
            is ApiResult.Success -> {
                val data = result.data
                val stages = if (data.stages.isNotEmpty() || includeArchived) {
                    data.stages
                } else {
                    HiringBoardResponse.DEFAULT_CANONICAL_STAGES
                }
                val normalizedCandidates = data.candidates.map { candidate ->
                    if (candidate.isArchived && !candidate.archived) {
                        candidate.copy(archived = true)
                    } else {
                        candidate
                    }
                }
                ApiResult.Success(
                    data = data.copy(stages = stages, candidates = normalizedCandidates),
                    requestId = result.requestId,
                    statusCode = result.statusCode,
                )
            }
            is ApiResult.Failure -> result
            is ApiResult.NetworkError -> result
        }
    }

    /** Authenticated hiring candidate detail + applications against `GET /v1/hiring/candidates/{candidateId}`. */
    suspend fun fetchHiringCandidateDetail(candidateId: String): ApiResult<HiringCandidateDetailResponse> {
        val encodedCandidateId = encodePathSegment(candidateId, "candidateId")
        return getEnvelope(
            path = "/v1/hiring/candidates/$encodedCandidateId",
            serializer = HiringCandidateDetailResponse.serializer(),
            includeAuth = true,
        )
    }

    /** Authenticated hiring roles list against `/v1/hiring/roles`. */
    suspend fun fetchHiringRoles(): ApiResult<HiringRolesResponse> =
        getEnvelope(
            path = "/v1/hiring/roles",
            serializer = HiringRolesResponse.serializer(),
            includeAuth = true,
        )

    /** Authenticated hiring interviews list against `/v1/hiring/interviews`. */
    suspend fun fetchHiringInterviews(): ApiResult<HiringInterviewsResponse> =
        getEnvelope(
            path = "/v1/hiring/interviews",
            serializer = HiringInterviewsResponse.serializer(),
            includeAuth = true,
        )

    /** Authenticated hiring shareable links list against `/v1/hiring/links`. */
    suspend fun fetchHiringLinks(): ApiResult<HiringLinksResponse> =
        getEnvelope(
            path = "/v1/hiring/links",
            serializer = HiringLinksResponse.serializer(),
            includeAuth = true,
        )

    /**
     * Authenticated candidate stage transition against canonical `POST /v1/hiring/candidates/{candidateId}/stage`.
     */
    suspend fun moveHiringCandidateStage(
        applicationId: String,
        request: MoveCandidateStageRequest,
        idempotencyKey: String? = null,
        candidateId: String? = null,
    ): ApiResult<HiringMutationResponse> {
        val targetId = encodePathSegment(candidateId ?: applicationId, "candidateId")
        val wireBody = TransitionCandidateStageWireRequest(
            toStage = request.stageKey,
            applicationId = if (!candidateId.isNullOrBlank()) applicationId.takeIf { it.isNotBlank() } else null,
        )
        return when (
            val result = postEnvelope(
                path = "/v1/hiring/candidates/$targetId/stage",
                requestBody = wireBody,
                requestSerializer = TransitionCandidateStageWireRequest.serializer(),
                responseSerializer = TransitionCandidateStageWireResponse.serializer(),
                includeAuth = true,
                idempotencyKey = idempotencyKey,
            )
        ) {
            is ApiResult.Success -> ApiResult.Success(
                data = result.data.toMutationResponse(),
                requestId = result.requestId,
                statusCode = result.statusCode,
            )
            is ApiResult.Failure -> result
            is ApiResult.NetworkError -> result
        }
    }

    /** Authenticated candidate application archive against `/v1/hiring/applications/{applicationId}/archive`. */
    suspend fun archiveHiringCandidate(
        applicationId: String,
        request: ArchiveCandidateRequest = ArchiveCandidateRequest(),
        idempotencyKey: String? = null,
    ): ApiResult<HiringMutationResponse> {
        val encodedAppId = encodePathSegment(applicationId, "applicationId")
        return postEnvelope(
            path = "/v1/hiring/applications/$encodedAppId/archive",
            requestBody = request,
            requestSerializer = ArchiveCandidateRequest.serializer(),
            responseSerializer = HiringMutationResponse.serializer(),
            includeAuth = true,
            idempotencyKey = idempotencyKey,
        )
    }

    /** Authenticated archived candidate application restore against `/v1/hiring/applications/{applicationId}/restore`. */
    suspend fun restoreHiringCandidate(
        applicationId: String,
        idempotencyKey: String? = null,
    ): ApiResult<HiringMutationResponse> {
        val encodedAppId = encodePathSegment(applicationId, "applicationId")
        return postEnvelope(
            path = "/v1/hiring/applications/$encodedAppId/restore",
            requestBody = null as Unit?,
            requestSerializer = null,
            responseSerializer = HiringMutationResponse.serializer(),
            includeAuth = true,
            idempotencyKey = idempotencyKey,
        )
    }

    /** Authenticated candidate creation against `/v1/hiring/candidates`. */
    suspend fun createHiringCandidate(
        request: CreateHiringCandidateRequest,
        idempotencyKey: String? = null,
    ): ApiResult<CreateHiringCandidateResponse> =
        postEnvelope(
            path = "/v1/hiring/candidates",
            requestBody = request,
            requestSerializer = CreateHiringCandidateRequest.serializer(),
            responseSerializer = CreateHiringCandidateResponse.serializer(),
            includeAuth = true,
            idempotencyKey = idempotencyKey,
        )

    /** Authenticated candidate notes list against `/v1/hiring/candidates/{id}/notes`. */
    suspend fun fetchCandidateNotes(candidateId: String): ApiResult<HiringCandidateNotesResponse> =
        getEnvelope(
            path = "/v1/hiring/candidates/${encodePathSegment(candidateId, "candidateId")}/notes",
            serializer = HiringCandidateNotesResponse.serializer(),
            includeAuth = true,
        )

    /** Authenticated candidate note creation against `/v1/hiring/candidates/{id}/notes`. */
    suspend fun addCandidateNote(
        candidateId: String,
        body: String,
        idempotencyKey: String? = null,
    ): ApiResult<HiringCandidateNoteItem> =
        postEnvelope(
            path = "/v1/hiring/candidates/${encodePathSegment(candidateId, "candidateId")}/notes",
            requestBody = CreateCandidateNoteRequest(body = body),
            requestSerializer = CreateCandidateNoteRequest.serializer(),
            responseSerializer = HiringCandidateNoteItem.serializer(),
            includeAuth = true,
            idempotencyKey = idempotencyKey,
        )

    /** Authenticated candidate CV upload/open rights against `GET /v1/hiring/candidates/{id}/cv`. */
    suspend fun fetchCandidateCvRights(candidateId: String): ApiResult<HiringCandidateCvRightsResponse> =
        getEnvelope(
            path = "/v1/hiring/candidates/${encodePathSegment(candidateId, "candidateId")}/cv",
            serializer = HiringCandidateCvRightsResponse.serializer(),
            includeAuth = true,
        )

    /** Authenticated attach of a previously signed-and-uploaded CV against `POST /v1/hiring/candidates/{id}/cv`. */
    suspend fun attachCandidateCv(
        candidateId: String,
        storagePath: String,
        idempotencyKey: String? = null,
    ): ApiResult<AttachHiringCandidateCvResponse> =
        postEnvelope(
            path = "/v1/hiring/candidates/${encodePathSegment(candidateId, "candidateId")}/cv",
            requestBody = AttachHiringCandidateCvRequest(storagePath = storagePath),
            requestSerializer = AttachHiringCandidateCvRequest.serializer(),
            responseSerializer = AttachHiringCandidateCvResponse.serializer(),
            includeAuth = true,
            idempotencyKey = idempotencyKey,
        )

    /** Authenticated short-lived CV signed URL against `/v1/hiring/candidates/{id}/cv/open`. */
    suspend fun openCandidateCv(candidateId: String): ApiResult<HiringCandidateCvLinkResponse> =
        postEnvelope(
            path = "/v1/hiring/candidates/${encodePathSegment(candidateId, "candidateId")}/cv/open",
            requestBody = null as Unit?,
            requestSerializer = null,
            responseSerializer = HiringCandidateCvLinkResponse.serializer(),
            includeAuth = true,
        )

    /** Authenticated offer status against `/v1/hiring/applications/{id}/offer-status`. */
    suspend fun fetchApplicationOfferStatus(applicationId: String): ApiResult<HiringOfferStatusResponse> =
        getEnvelope(
            path = "/v1/hiring/applications/${encodePathSegment(applicationId, "applicationId")}/offer-status",
            serializer = HiringOfferStatusResponse.serializer(),
            includeAuth = true,
        )

    /**
     * Authenticated view-only billing overview (`ANDROID-PLAY-001`, strictly GET-only).
     * Composes canonical `GET /v1/billing/summary` and `GET /v1/billing/invoices`.
     */
    suspend fun fetchBillingOverview(): ApiResult<BillingOverviewResponse> {
        val summaryResult = getEnvelope(
            path = "/v1/billing/summary",
            serializer = BillingSummaryWireResponse.serializer(),
            includeAuth = true,
        )
        val summary = when (summaryResult) {
            is ApiResult.Success -> summaryResult
            is ApiResult.Failure -> return summaryResult
            is ApiResult.NetworkError -> return summaryResult
        }
        val invoices = when (
            val invoicesResult = getEnvelope(
                path = "/v1/billing/invoices",
                serializer = BillingInvoicesWireResponse.serializer(),
                includeAuth = true,
            )
        ) {
            is ApiResult.Success -> invoicesResult.data.invoices.map { it.toBillingInvoiceItem() }
            is ApiResult.Failure -> if (invoicesResult.statusCode == 404) emptyList() else return invoicesResult
            is ApiResult.NetworkError -> return invoicesResult
        }
        val s = summary.data
        return ApiResult.Success(
            data = BillingOverviewResponse(
                planName = s.planName,
                planStatus = s.status,
                activeSeats = s.seatCount,
                seatLimit = s.seatLimit,
                dinaCreditsUsed = s.dinaUsage,
                dinaCreditsLimit = s.dinaLimit,
                renewalDate = s.renewalDate,
                invoices = invoices,
                grantorCount = s.grantorCount,
            ),
            requestId = summary.requestId,
            statusCode = summary.statusCode,
        )
    }

    /**
     * Authenticated view-only invoice PDF fetch against `GET /v1/billing/invoices/{invoiceId}/pdf`.
     * Supports canonical server raw `application/pdf` bytes as well as Play-safe signed URL JSON.
     */
    suspend fun fetchBillingInvoicePdfUrl(invoiceId: String): ApiResult<InvoicePdfUrlResponse> {
        val encodedInvoiceId = encodePathSegment(invoiceId, "invoiceId")
        val path = "/v1/billing/invoices/$encodedInvoiceId/pdf"
        return executeBinaryOrEnvelope(
            path = path,
            expectedMimePrefix = "application/pdf",
            defaultFileName = "invoice-${invoiceId.replace(Regex("[^a-zA-Z0-9._-]"), "-")}.pdf",
            responseSerializer = InvoicePdfUrlResponse.serializer(),
            mapBinary = { bytes, fileName ->
                InvoicePdfUrlResponse(
                    url = "",
                    pdfBytes = bytes,
                    fileName = fileName,
                )
            },
        )
    }

    /**
     * Authenticated company hub overview composed from canonical `/v1` routes:
     * `GET /v1/company/settings`, `GET /v1/tasks`, `GET /v1/calendar/events`,
     * `GET /v1/projects`, `GET /v1/assets`, `GET /v1/finance/summary`, `GET /v1/reports`, `GET /v1/audit`.
     */
    suspend fun fetchCompanyHub(): ApiResult<CompanyHubResponse> {
        val settingsResult = getEnvelope(
            path = "/v1/company/settings",
            serializer = CompanySettingsOverview.serializer(),
            includeAuth = true,
        )
        val settingsSuccess = when (settingsResult) {
            is ApiResult.Success -> settingsResult
            is ApiResult.Failure -> return settingsResult
            is ApiResult.NetworkError -> return settingsResult
        }

        val tasks = when (
            val res = getEnvelope(
                path = "/v1/tasks",
                serializer = TasksListWireResponse.serializer(),
                includeAuth = true,
            )
        ) {
            is ApiResult.Success -> res.data.tasks.map { it.toCompanyTaskItem() }
            else -> emptyList()
        }

        val events = when (
            val res = getEnvelope(
                path = "/v1/calendar/events",
                serializer = CalendarEventsListWireResponse.serializer(),
                includeAuth = true,
            )
        ) {
            is ApiResult.Success -> res.data.events.map { it.toCalendarEvent() }
            else -> emptyList()
        }

        val operations = buildList {
            when (val res = getEnvelope("/v1/projects", ProjectsListWireResponse.serializer(), true)) {
                is ApiResult.Success -> res.data.projects.forEach { p ->
                    add(
                        CompanyOperationsItem(
                            id = p.id,
                            category = "projects",
                            title = p.name,
                            subtitle = p.description,
                            status = p.status,
                            timestamp = p.updatedAt,
                        ),
                    )
                }
                else -> Unit
            }
            when (val res = getEnvelope("/v1/assets", AssetsListWireResponse.serializer(), true)) {
                is ApiResult.Success -> res.data.assets.forEach { a ->
                    add(
                        CompanyOperationsItem(
                            id = a.id,
                            category = "assets",
                            title = a.name,
                            subtitle = a.category ?: a.description,
                            status = a.status,
                            timestamp = a.updatedAt,
                        ),
                    )
                }
                else -> Unit
            }
            when (val res = getEnvelope("/v1/finance/summary", FinanceSummaryWireResponse.serializer(), true)) {
                is ApiResult.Success -> res.data.totals.forEach { t ->
                    add(
                        CompanyOperationsItem(
                            id = "finance-${res.data.period}-${t.currency}",
                            category = "finance",
                            title = "Payroll ${res.data.period}",
                            subtitle = "${t.payslips} payslips",
                            status = "paid",
                            amountMinor = t.netTotalMinor,
                            currency = t.currency,
                            timestamp = res.data.period,
                        ),
                    )
                }
                else -> Unit
            }
            when (val res = getEnvelope("/v1/reports", ReportsListWireResponse.serializer(), true)) {
                is ApiResult.Success -> res.data.reports.forEach { r ->
                    add(
                        CompanyOperationsItem(
                            id = r.id,
                            category = "reports",
                            title = r.title,
                            subtitle = r.recordCount?.let { "$it records" } ?: r.category,
                            status = if (r.available) "ready" else "unavailable",
                        ),
                    )
                }
                else -> Unit
            }
            when (val res = getEnvelope("/v1/audit", AuditTrailWireResponse.serializer(), true)) {
                is ApiResult.Success -> res.data.items.forEach { a ->
                    add(
                        CompanyOperationsItem(
                            id = a.id,
                            category = "audit",
                            title = a.summary?.takeIf { it.isNotBlank() } ?: a.action,
                            subtitle = a.entity,
                            status = a.action,
                            timestamp = a.at,
                        ),
                    )
                }
                else -> Unit
            }
        }

        return ApiResult.Success(
            data = CompanyHubResponse(
                settings = settingsSuccess.data,
                tasks = tasks,
                events = events,
                operations = operations,
            ),
            requestId = settingsSuccess.requestId,
            statusCode = settingsSuccess.statusCode,
        )
    }

    /** Authenticated visual reports charts against `/v1/reports/charts`. */
    suspend fun fetchReportsCharts(): ApiResult<ReportsChartsResponse> =
        getEnvelope(
            path = "/v1/reports/charts",
            serializer = ReportsChartsResponse.serializer(),
            includeAuth = true,
        )

    /** Authenticated company notification preferences update against `/v1/company/preferences`. */
    suspend fun updateCompanyNotificationPrefs(
        request: UpdateCompanyNotificationPrefsRequest,
        idempotencyKey: String? = null,
    ): ApiResult<CompanySettingsOverview> =
        patchEnvelope(
            path = "/v1/company/preferences",
            requestBody = request,
            requestSerializer = UpdateCompanyNotificationPrefsRequest.serializer(),
            responseSerializer = CompanySettingsOverview.serializer(),
            includeAuth = true,
            idempotencyKey = idempotencyKey,
        )

    /** Authenticated company task status update against canonical `PATCH /v1/tasks/{taskId}`. */
    suspend fun updateCompanyTaskStatus(
        taskId: String,
        request: UpdateCompanyTaskStatusRequest,
        idempotencyKey: String? = null,
    ): ApiResult<CompanyTaskItem> {
        val encodedTaskId = encodePathSegment(taskId, "taskId")
        val wireBody = PatchTaskWireRequest(done = request.status.equals("done", ignoreCase = true))
        return when (
            val res = patchEnvelope(
                path = "/v1/tasks/$encodedTaskId",
                requestBody = wireBody,
                requestSerializer = PatchTaskWireRequest.serializer(),
                responseSerializer = TaskWireItem.serializer(),
                includeAuth = true,
                idempotencyKey = idempotencyKey,
            )
        ) {
            is ApiResult.Success -> ApiResult.Success(res.data.toCompanyTaskItem(), res.requestId, res.statusCode)
            is ApiResult.Failure -> res
            is ApiResult.NetworkError -> res
        }
    }

    /** Authenticated workspace search against canonical `GET /v1/search?q=...`. */
    suspend fun searchCompany(query: String): ApiResult<CompanySearchResponse> {
        val trimmed = query.trim()
        val path = if (trimmed.isEmpty()) {
            "/v1/search"
        } else {
            val encodedQuery = java.net.URLEncoder.encode(trimmed, Charsets.UTF_8.name())
            "/v1/search?q=$encodedQuery"
        }
        return getEnvelope(
            path = path,
            serializer = CompanySearchResponse.serializer(),
            includeAuth = true,
        )
    }

    /** Authenticated support ticket creation against canonical `POST /v1/support/tickets`. */
    suspend fun createSupportTicket(
        request: CreateSupportTicketRequest,
        idempotencyKey: String? = null,
    ): ApiResult<CompanyActionResponse> =
        postEnvelope(
            path = "/v1/support/tickets",
            requestBody = CreateSupportTicketWireRequest(
                subject = request.subject,
                body = request.message,
            ),
            requestSerializer = CreateSupportTicketWireRequest.serializer(),
            responseSerializer = CompanyActionResponse.serializer(),
            includeAuth = true,
            idempotencyKey = idempotencyKey,
        )

    private fun encodePathSegment(raw: String, fieldName: String): String {
        val trimmed = raw.trim()
        require(
            trimmed.isNotEmpty() &&
                !trimmed.contains('/') &&
                !trimmed.contains('\\') &&
                trimmed != "." &&
                !trimmed.contains(".."),
        ) {
            "invalid_path_segment_$fieldName"
        }
        return java.net.URLEncoder.encode(trimmed, Charsets.UTF_8.name()).replace("+", "%20")
    }

    private suspend fun <T> getEnvelope(
        path: String,
        serializer: KSerializer<T>,
        includeAuth: Boolean,
    ): ApiResult<T> = executeEnvelope(
        method = HttpMethod.Get,
        path = path,
        requestBody = null as Unit?,
        requestSerializer = null,
        responseSerializer = serializer,
        includeAuth = includeAuth,
        idempotencyKey = null,
    )

    private suspend fun <Req, Res> postEnvelope(
        path: String,
        requestBody: Req?,
        requestSerializer: KSerializer<Req>?,
        responseSerializer: KSerializer<Res>,
        includeAuth: Boolean,
        idempotencyKey: String? = null,
    ): ApiResult<Res> = executeEnvelope(
        method = HttpMethod.Post,
        path = path,
        requestBody = requestBody,
        requestSerializer = requestSerializer,
        responseSerializer = responseSerializer,
        includeAuth = includeAuth,
        idempotencyKey = idempotencyKey,
    )

    private suspend fun <Req, Res> patchEnvelope(
        path: String,
        requestBody: Req,
        requestSerializer: KSerializer<Req>,
        responseSerializer: KSerializer<Res>,
        includeAuth: Boolean,
        idempotencyKey: String? = null,
    ): ApiResult<Res> = executeEnvelope(
        method = HttpMethod.Patch,
        path = path,
        requestBody = requestBody,
        requestSerializer = requestSerializer,
        responseSerializer = responseSerializer,
        includeAuth = includeAuth,
        idempotencyKey = idempotencyKey,
    )

    private suspend fun <Req, Res> putEnvelope(
        path: String,
        requestBody: Req,
        requestSerializer: KSerializer<Req>,
        responseSerializer: KSerializer<Res>,
        includeAuth: Boolean,
        idempotencyKey: String? = null,
    ): ApiResult<Res> = executeEnvelope(
        method = HttpMethod.Put,
        path = path,
        requestBody = requestBody,
        requestSerializer = requestSerializer,
        responseSerializer = responseSerializer,
        includeAuth = includeAuth,
        idempotencyKey = idempotencyKey,
    )

    private suspend fun <Res> deleteEnvelope(
        path: String,
        responseSerializer: KSerializer<Res>,
        includeAuth: Boolean,
        idempotencyKey: String? = null,
    ): ApiResult<Res> = executeEnvelope(
        method = HttpMethod.Delete,
        path = path,
        requestBody = null as Unit?,
        requestSerializer = null,
        responseSerializer = responseSerializer,
        includeAuth = includeAuth,
        idempotencyKey = idempotencyKey,
    )

    private data class AttemptResult<T>(
        val result: ApiResult<T>,
        val usedBearer: String?,
    )

    private suspend fun <Req, Res> executeEnvelope(
        method: HttpMethod,
        path: String,
        requestBody: Req?,
        requestSerializer: KSerializer<Req>?,
        responseSerializer: KSerializer<Res>,
        includeAuth: Boolean,
        idempotencyKey: String?,
    ): ApiResult<Res> {
        var attempt = executeOnce(
            method = method,
            path = path,
            requestBody = requestBody,
            requestSerializer = requestSerializer,
            responseSerializer = responseSerializer,
            includeAuth = includeAuth,
            idempotencyKey = idempotencyKey,
        )

        if (method == HttpMethod.Get && isTransientReadFailure(attempt.result)) {
            if (retryDelayMillis > 0L) {
                delayFn(retryDelayMillis)
            }
            attempt = executeOnce(
                method = method,
                path = path,
                requestBody = requestBody,
                requestSerializer = requestSerializer,
                responseSerializer = responseSerializer,
                includeAuth = includeAuth,
                idempotencyKey = idempotencyKey,
            )
        }

        val currentResult = attempt.result
        val pathOnly = path.substringBefore('?')
        val eligibleForRefresh = includeAuth &&
            pathOnly != PATH_AUTH_REFRESH &&
            pathOnly != PATH_AUTH_SIGN_OUT &&
            currentResult is ApiResult.Failure &&
            currentResult.statusCode == HTTP_UNAUTHORIZED

        if (!eligibleForRefresh) {
            return currentResult
        }

        val newAccessToken = try {
            tokenOwner.refreshSingleFlight(
                staleAccessToken = attempt.usedBearer,
                clearOnFailure = true,
            ) { currentRefresh ->
                when (val refreshResult = refreshToken(RefreshRequest(refreshToken = currentRefresh))) {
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
            return transient.result
        } catch (_: Throwable) {
            tokenOwner.clearSessionTokens()
            tokenOwner.notifySessionExpired()
            return currentResult
        }

        return executeOnce(
            method = method,
            path = path,
            requestBody = requestBody,
            requestSerializer = requestSerializer,
            responseSerializer = responseSerializer,
            includeAuth = includeAuth,
            idempotencyKey = idempotencyKey,
            bearerOverride = newAccessToken,
        ).result
    }

    private suspend fun <Req, Res> executeOnce(
        method: HttpMethod,
        path: String,
        requestBody: Req?,
        requestSerializer: KSerializer<Req>?,
        responseSerializer: KSerializer<Res>,
        includeAuth: Boolean,
        idempotencyKey: String?,
        bearerOverride: String? = null,
        workplaceOverride: String? = null,
        preWireGuard: (() -> Boolean)? = null,
    ): AttemptResult<Res> {
        val requestId = requestIdProvider()
        val language = resolveLanguage()
        val bearer = if (includeAuth) (bearerOverride ?: tokenOwner.accessToken()) else null
        val workplaceId = if (includeAuth) (workplaceOverride ?: tokenOwner.workplaceId()) else null
        val startedAtNs = System.nanoTime()

        // The language provider above can suspend. Scope-specific callers must
        // check their exact credential and presentation after that final await,
        // immediately before beginning the HTTP attempt.
        if (preWireGuard != null && !preWireGuard()) {
            return AttemptResult(
                result = ApiResult.Failure("people_scope_not_sent", "The active account or selection changed.", requestId, 0),
                usedBearer = bearer,
            )
        }
        val response: HttpResponse = try {
            httpClient.request("$normalizedBaseUrl$path") {
                this.method = method
                header(HEADER_REQUEST_ID, requestId)
                header(HEADER_APP_VERSION, appVersion)
                header(HEADER_APP_VERSION_CODE, appVersionCode.toString())
                header(HttpHeaders.AcceptLanguage, language)
                header(HttpHeaders.Accept, "application/json")
                if (!bearer.isNullOrBlank()) {
                    header(HttpHeaders.Authorization, "Bearer $bearer")
                }
                if (!workplaceId.isNullOrBlank()) {
                    header(HEADER_WORKPLACE_ID, workplaceId)
                }
                if (!idempotencyKey.isNullOrBlank()) {
                    header(HEADER_IDEMPOTENCY_KEY, idempotencyKey)
                }
                if (requestBody != null && requestSerializer != null) {
                    contentType(ContentType.Application.Json)
                    setBody(json.encodeToString(requestSerializer, requestBody))
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            val durationMs = ((System.nanoTime() - startedAtNs) / 1_000_000L).coerceAtLeast(0L)
            observability.recordApiBreadcrumb(
                method = method.value,
                path = path,
                statusCode = 0,
                requestId = requestId,
                durationMs = durationMs,
            )
            return AttemptResult(
                result = ApiResult.NetworkError(
                    message = t.message ?: "network_error",
                    requestId = requestId,
                    cause = t,
                ),
                usedBearer = bearer,
            )
        }

        val decoded = decodeEnvelope(response, responseSerializer, requestId)
        val durationMs = ((System.nanoTime() - startedAtNs) / 1_000_000L).coerceAtLeast(0L)
        val resolvedRequestId = when (decoded) {
            is ApiResult.Success -> decoded.requestId
            is ApiResult.Failure -> decoded.requestId
            is ApiResult.NetworkError -> decoded.requestId
        }
        observability.recordApiBreadcrumb(
            method = method.value,
            path = path,
            statusCode = response.status.value,
            requestId = resolvedRequestId,
            durationMs = durationMs,
        )
        return AttemptResult(
            result = decoded,
            usedBearer = bearer,
        )
    }

    private suspend fun <T> executeBinaryOrEnvelope(
        path: String,
        expectedMimePrefix: String,
        defaultFileName: String,
        responseSerializer: KSerializer<T>,
        mapBinary: (ByteArray, String) -> T,
    ): ApiResult<T> {
        var attempt = executeBinaryOnce(
            path = path,
            expectedMimePrefix = expectedMimePrefix,
            defaultFileName = defaultFileName,
            responseSerializer = responseSerializer,
            mapBinary = mapBinary,
        )
        if (isTransientReadFailure(attempt.result)) {
            if (retryDelayMillis > 0L) delayFn(retryDelayMillis)
            attempt = executeBinaryOnce(
                path = path,
                expectedMimePrefix = expectedMimePrefix,
                defaultFileName = defaultFileName,
                responseSerializer = responseSerializer,
                mapBinary = mapBinary,
            )
        }
        val currentResult = attempt.result
        if (currentResult !is ApiResult.Failure || currentResult.statusCode != HTTP_UNAUTHORIZED) {
            return currentResult
        }
        val newAccessToken = try {
            tokenOwner.refreshSingleFlight(
                staleAccessToken = attempt.usedBearer,
                clearOnFailure = true,
            ) { currentRefresh ->
                when (val refreshResult = refreshToken(RefreshRequest(refreshToken = currentRefresh))) {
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
            return transient.result
        } catch (_: Throwable) {
            tokenOwner.clearSessionTokens()
            tokenOwner.notifySessionExpired()
            return currentResult
        }
        return executeBinaryOnce(
            path = path,
            expectedMimePrefix = expectedMimePrefix,
            defaultFileName = defaultFileName,
            responseSerializer = responseSerializer,
            mapBinary = mapBinary,
            bearerOverride = newAccessToken,
        ).result
    }

    private suspend fun <T> executeBinaryOnce(
        path: String,
        expectedMimePrefix: String,
        defaultFileName: String,
        responseSerializer: KSerializer<T>,
        mapBinary: (ByteArray, String) -> T,
        bearerOverride: String? = null,
    ): AttemptResult<T> {
        val requestId = requestIdProvider()
        val language = resolveLanguage()
        val bearer = bearerOverride ?: tokenOwner.accessToken()
        val workplaceId = tokenOwner.workplaceId()
        val startedAtNs = System.nanoTime()
        val response: HttpResponse = try {
            httpClient.request("$normalizedBaseUrl$path") {
                this.method = HttpMethod.Get
                header(HEADER_REQUEST_ID, requestId)
                header(HEADER_APP_VERSION, appVersion)
                header(HEADER_APP_VERSION_CODE, appVersionCode.toString())
                header(HttpHeaders.AcceptLanguage, language)
                header(HttpHeaders.Accept, "$expectedMimePrefix, application/json")
                if (!bearer.isNullOrBlank()) {
                    header(HttpHeaders.Authorization, "Bearer $bearer")
                }
                if (!workplaceId.isNullOrBlank()) {
                    header(HEADER_WORKPLACE_ID, workplaceId)
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            val durationMs = ((System.nanoTime() - startedAtNs) / 1_000_000L).coerceAtLeast(0L)
            observability.recordApiBreadcrumb("GET", path, 0, requestId, durationMs)
            return AttemptResult(
                result = ApiResult.NetworkError(t.message ?: "network_error", requestId, t),
                usedBearer = bearer,
            )
        }
        val statusCode = response.status.value
        val contentType = response.headers[HttpHeaders.ContentType]?.lowercase().orEmpty()
        val decoded = if (statusCode in 200..299 && contentType.startsWith(expectedMimePrefix)) {
            val bytes = runCatching { response.readRawBytes() }.getOrNull()
            if (bytes != null && bytes.isNotEmpty()) {
                val headerName = response.headers[HttpHeaders.ContentDisposition]
                    ?.let { Regex("""filename="?([^";]+)"?""", RegexOption.IGNORE_CASE).find(it)?.groupValues?.getOrNull(1) }
                    ?.replace(Regex("""[^a-zA-Z0-9._-]"""), "-")
                    ?.takeIf { it.isNotBlank() }
                    ?: defaultFileName
                ApiResult.Success(mapBinary(bytes, headerName), requestId, statusCode)
            } else {
                ApiResult.Failure("empty_pdf", "Invoice PDF is unavailable.", requestId, statusCode)
            }
        } else {
            decodeEnvelope(response, responseSerializer, requestId)
        }
        val durationMs = ((System.nanoTime() - startedAtNs) / 1_000_000L).coerceAtLeast(0L)
        observability.recordApiBreadcrumb("GET", path, statusCode, requestId, durationMs)
        return AttemptResult(result = decoded, usedBearer = bearer)
    }

    private fun isTransientReadFailure(result: ApiResult<*>): Boolean = when (result) {
        is ApiResult.NetworkError -> true
        is ApiResult.Failure -> result.statusCode in TRANSIENT_READ_STATUS_CODES
        is ApiResult.Success -> false
    }

    private suspend fun resolveLanguage(): String =
        runCatching { languageProvider() }.getOrDefault("en")
            .takeIf { it == "ar" || it == "en" } ?: "en"

    private suspend fun <T> decodeEnvelope(
        response: HttpResponse,
        serializer: KSerializer<T>,
        requestId: String,
    ): ApiResult<T> {
        val statusCode = response.status.value
        if (statusCode == HTTP_UPGRADE_REQUIRED) {
            upgradeRequiredSignal?.markUpgradeRequired()
        }
        val retryAfterSeconds = if (statusCode == HTTP_TOO_MANY_REQUESTS) {
            parseRetryAfterSeconds(response)
        } else {
            null
        }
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
                    retryAfterSeconds = retryAfterSeconds,
                )
            }
        }

        return ApiResult.Failure(
            code = "http_$statusCode",
            message = if (statusCode in 200..299) "invalid_envelope" else "Request failed ($statusCode)",
            requestId = requestId,
            statusCode = statusCode,
            retryAfterSeconds = retryAfterSeconds,
        )
    }

    private fun parseRetryAfterSeconds(response: HttpResponse): Int? {
        val raw = response.headers[HttpHeaders.RetryAfter]?.trim() ?: return null
        val parsed = raw.toIntOrNull() ?: return null
        return parsed.takeIf { it >= 0 }
    }

    override fun close() {
        httpClient.close()
    }

    private class RefreshRejectedException(
        val failure: ApiResult.Failure,
    ) : RuntimeException(failure.code)

    private class RefreshTransientOutcomeException(
        val result: ApiResult<Nothing>,
    ) : AuthTokenOwner.TransientRefreshException()

    companion object {
        const val HEADER_REQUEST_ID = "X-Request-Id"
        const val HEADER_APP_VERSION = "X-App-Version"
        const val HEADER_APP_VERSION_CODE = "X-App-Version-Code"
        const val HEADER_IDEMPOTENCY_KEY = "Idempotency-Key"
        const val HEADER_WORKPLACE_ID = "X-Workplace-Id"
        const val DEFAULT_RETRY_DELAY_MILLIS = 250L

        private const val PATH_AUTH_REFRESH = "/v1/auth/refresh"
        private const val PATH_AUTH_SIGN_OUT = "/v1/auth/sign-out"
        private const val HTTP_UNAUTHORIZED = 401
        private const val HTTP_UPGRADE_REQUIRED = 426
        private const val HTTP_TOO_MANY_REQUESTS = 429
        private val AUTH_REJECTION_STATUS_CODES = setOf(400, 401, 403)
        private val TRANSIENT_READ_STATUS_CODES = setOf(502, 503, 504)
    }
}
