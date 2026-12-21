package space.thefive.hr.mobile

import java.net.URI
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import space.thefive.hr.BuildConfig

/** The one API host and the one auth host a build may talk to, fixed at compile time.
 *
 * The product flavor picks the pair, so a staging build can never be pointed at production
 * and a production build can never be pointed at staging by a stray environment variable.
 */
data class MobileHosts(val apiHost: String, val authHost: String) {
    companion object {
        val current = MobileHosts(BuildConfig.FIVEHR_API_HOST, BuildConfig.FIVEHR_AUTH_HOST)
    }
}

class MobileConfig private constructor(
    val api: String,
    val auth: String,
    val publicKey: String,
    /** The lowest versionCode the API still accepts; 0 when the server did not say. */
    val minSupportedVersion: Int,
    /** Where to send a too-old build; null means the store listing for this package. */
    val updateUrl: String?,
) {
    companion object {
        fun parse(api: String, auth: String, publicKey: String, hosts: MobileHosts = MobileHosts.current,
            minSupportedVersion: Int = 0, updateUrl: String? = null): MobileConfig {
            fun verified(value: String, expected: String): String {
                val uri = URI(value.trim())
                require(uri.scheme == "https" && uri.host == expected && uri.port == -1 &&
                    uri.userInfo == null && uri.query == null && uri.fragment == null &&
                    (uri.path.isEmpty() || uri.path == "/"))
                return "https://" + expected
            }
            require(publicKey.isNotBlank() && publicKey.none { it.isWhitespace() })
            // Accept only a publishable key or a legacy JWT whose declared role is anon.
            // This is a local config sanity check, not a credential verification boundary.
            require(publicKey.startsWith("sb_publishable_") || legacyAnon(publicKey))
            val link = updateUrl?.trim()?.takeIf { it.isNotEmpty() }?.also {
                require(URI(it).scheme == "https") { "update_url" }
            }
            return MobileConfig(verified(api, hosts.apiHost), verified(auth, hosts.authHost), publicKey,
                minSupportedVersion.coerceAtLeast(0), link)
        }
        private fun legacyAnon(key: String): Boolean = runCatching {
            val parts = key.split(".")
            require(parts.size == 3)
            val body = String(java.util.Base64.getUrlDecoder().decode(parts[1]), Charsets.UTF_8)
            Regex(""""role"\s*:\s*"anon"""").containsMatchIn(body)
        }.getOrDefault(false)
    }
}

internal class SessionTokens(val access: String, val refresh: String)

/** The password was accepted but the account still owes a second factor.
 * A two-step account reaches aal1 only; the app must ask for the code. */
internal class MfaRequired : Exception("mfa_required")

internal val mfaCodePattern = Regex("[0-9]{6}")
internal interface TokenStore {
    fun read(): String?
    fun save(refresh: String)
    fun clear()
}
internal interface NativeAuth {
    /** Throws [MfaRequired] when a verified second factor is enrolled. */
    suspend fun signIn(email: String, password: String): SessionTokens
    suspend fun verifyMfa(code: String): SessionTokens = error("mfa_unavailable")
    suspend fun refresh(refresh: String): SessionTokens
    suspend fun revoke(tokens: SessionTokens)
    suspend fun clearLocal()
}
internal class MobileHttpResult(val status: Int, val body: String)
internal class MobileBytesResult(val status: Int, val bytes: ByteArray)
internal interface MeTransport {
    suspend fun get(access: String, workplace: String?): MobileHttpResult
    suspend fun home(access: String, workplace: String): MobileHttpResult = error("home_unavailable")
  suspend fun teams(access: String, workplace: String): MobileHttpResult = error("teams_unavailable")
  suspend fun teamMessages(access: String, workplace: String, id: String, before: String?): MobileHttpResult =
    error("teams_unavailable")
  suspend fun sendTeamMessage(access: String, workplace: String, id: String, body: String): MobileHttpResult =
    error("teams_unavailable")
  suspend fun workplace(access: String, workplace: String): MobileHttpResult = error("workplace_unavailable")
  suspend fun hiring(access: String, workplace: String): MobileHttpResult = error("hiring_unavailable")
  suspend fun payrollOverview(access: String, workplace: String): MobileHttpResult = error("payroll_unavailable")
  suspend fun uploadDocument(access: String, workplace: String, docType: String, expiresAt: String?,
    filename: String, mime: String, bytes: ByteArray): MobileHttpResult = error("document_upload_unavailable")
  suspend fun leave(access: String, workplace: String): MobileHttpResult = error("leave_unavailable")
    suspend fun approvals(access: String, workplace: String): MobileHttpResult = error("approvals_unavailable")
    suspend fun profile(access: String, workplace: String): MobileHttpResult = error("profile_unavailable")
    suspend fun docs(access: String, workplace: String, page: Int): MobileHttpResult = error("documents_unavailable")
    suspend fun people(access: String, workplace: String, page: Int): MobileHttpResult = error("people_unavailable")
    suspend fun person(access: String, workplace: String, id: String): MobileHttpResult = error("person_unavailable")
    suspend fun attendance(access: String, workplace: String, month: String): MobileHttpResult =
        error("attendance_unavailable")
    suspend fun requestLeave(access: String, workplace: String, body: String, key: String): MobileHttpResult =
        error("leave_write_unavailable")
    suspend fun payslips(access: String, workplace: String): MobileHttpResult = error("payslips_unavailable")
    suspend fun payslipDetail(access: String, workplace: String, period: String): MobileHttpResult =
        error("payslip_detail_unavailable")
    suspend fun payslipPdf(access: String, workplace: String, period: String): MobileBytesResult =
        error("payslip_pdf_unavailable")
    suspend fun checkinLocation(access: String, workplace: String, body: String): MobileHttpResult =
        error("checkin_location_unavailable")
    suspend fun officeCode(access: String, workplace: String, body: String): MobileHttpResult =
        error("office_code_unavailable")
    suspend fun startAttempt(access: String, workplace: String, body: String): MobileHttpResult =
        error("attempt_unavailable")
    suspend fun confirmAttempt(access: String, workplace: String, id: String): MobileHttpResult =
        error("confirm_unavailable")
    suspend fun commitAttempt(access: String, workplace: String, id: String): MobileHttpResult =
        error("commit_unavailable")
    suspend fun leaveTypes(access: String, workplace: String): MobileHttpResult = error("leave_types_unavailable")
    suspend fun leaveWorkdays(access: String, workplace: String, body: String): MobileHttpResult =
        error("leave_workdays_unavailable")
    suspend fun decideLeave(access: String, workplace: String, id: String, body: String, key: String): MobileHttpResult =
        error("leave_decision_unavailable")
    suspend fun notifications(access: String, workplace: String, filter: String): MobileHttpResult =
        error("notifications_unavailable")
    suspend fun markNotificationRead(access: String, workplace: String, id: String): MobileHttpResult =
        error("notification_read_unavailable")
    suspend fun markAllNotificationsRead(access: String, workplace: String): MobileHttpResult =
        error("notification_read_unavailable")
    suspend fun dinaStream(access: String, workplace: String, body: String, onEvent: (DinaEvent) -> Unit): Int =
        error("dina_unavailable")
    suspend fun updateProfileContact(access: String, workplace: String, body: String): MobileHttpResult =
        error("profile_write_unavailable")
    /** A mobile route that has no named method yet, so a new screen can ship without
     * editing this shared transport. The path is checked in [MobileSession.call]. */
    suspend fun call(access: String, workplace: String, path: String, method: String, body: String?,
        idempotencyKey: String?): MobileHttpResult = error("call_unavailable")
    suspend fun callBytes(access: String, workplace: String, path: String): MobileBytesResult =
        error("call_bytes_unavailable")
    /** A multipart POST to one mobile route: the route's own fields, then one file. */
    suspend fun upload(access: String, workplace: String, path: String, fields: Map<String, String>,
        filename: String, mime: String, bytes: ByteArray): MobileHttpResult = error("upload_unavailable")
    /** One mobile route that must answer before anyone is signed in, so it carries no token
     * and no workplace. Signup is the only caller. */
    suspend fun publicCall(path: String, method: String, body: String?,
        headers: Map<String, String>): MobileHttpResult = error("public_call_unavailable")
}

/** One mutex owns SDK refresh and persistent token rotation. A stale 401 can
 * reuse a newer session, but never restart a signed-out or switched identity. */
internal class MobileSession(
    private val auth: NativeAuth,
    private val store: TokenStore,
    private val transport: MeTransport,
) {
    private val lock = Mutex()
    private var tokens: SessionTokens? = null
    private var epoch = 0L
    private var persistent = false
    private var workplace: String? = null
    private var awaitingMfa = false

    suspend fun signIn(email: String, password: String, remember: Boolean) = lock.withLock {
        clearLocked()
        persistent = remember
        val next = try { auth.signIn(email, password) }
        catch (e: MfaRequired) { awaitingMfa = true; throw e }
        try { install(next) } catch (e: Exception) { clearLocked(); throw e }
    }

    /** Finish a two-step sign-in. A wrong code throws and keeps the pending state. */
    suspend fun submitMfa(code: String) = lock.withLock {
        require(mfaCodePattern.matches(code)) { "mfa_code_invalid" }
        val next = auth.verifyMfa(code)
        try { install(next); awaitingMfa = false }
        catch (e: Exception) { clearLocked(); throw e }
    }

    val mfaPending: Boolean get() = awaitingMfa

    suspend fun restore(): Boolean = lock.withLock {
        val saved = store.read() ?: return@withLock false
        persistent = true
        try { install(auth.refresh(saved)); true }
        catch (e: Exception) { clearLocked(); throw e }
    }

    private fun install(next: SessionTokens) {
        require(next.access.isNotBlank() && next.refresh.isNotBlank())
        if (persistent) store.save(next.refresh) else store.clear()
        tokens = next
    }

    suspend fun selectWorkspace(id: String) = lock.withLock {
        if (workplace != id) {
            epoch++
            workplace = id
        }
    }

    suspend fun me(): MobileHttpResult = read { token, org -> transport.get(token, org) }

    suspend fun teams(): MobileHttpResult = read { token, org -> transport.teams(token, checkNotNull(org)) }

    suspend fun teamMessages(id: String, before: String? = null): MobileHttpResult {
        require(mobilePunchKey.matches(id))
        return read { token, org -> transport.teamMessages(token, checkNotNull(org), id, before) }
    }

    suspend fun workplace(): MobileHttpResult = read { token, org -> transport.workplace(token, checkNotNull(org)) }

    suspend fun hiring(): MobileHttpResult = read { token, org -> transport.hiring(token, checkNotNull(org)) }

    suspend fun payrollOverview(): MobileHttpResult =
        read { token, org -> transport.payrollOverview(token, checkNotNull(org)) }

    /** One message into a conversation the caller is already a member of. */
    suspend fun sendTeamMessage(id: String, body: String): MobileHttpResult {
        require(mobilePunchKey.matches(id))
        require(body.isNotBlank() && body.length <= 4000)
        return read { token, org -> transport.sendTeamMessage(token, checkNotNull(org), id, body) }
    }

    suspend fun home(): MobileHttpResult = read { token, org ->
        transport.home(token, checkNotNull(org))
    }

    /** One document, as the web's upload sheet sends it: type, optional expiry, the file. */
    suspend fun uploadDocument(docType: String, expiresAt: String?, filename: String, mime: String,
        bytes: ByteArray): MobileHttpResult {
        require(docType in setOf("national_id", "passport", "visa", "certificate", "other"))
        require(filename.isNotBlank() && bytes.isNotEmpty())
        return read { token, org -> transport.uploadDocument(token, checkNotNull(org), docType, expiresAt, filename, mime, bytes) }
    }

    suspend fun leave(): MobileHttpResult = read { token, org ->
        transport.leave(token, checkNotNull(org))
    }

    suspend fun approvals(): MobileHttpResult = read { token, org ->
        transport.approvals(token, checkNotNull(org))
    }

    suspend fun profile(): MobileHttpResult = read { token, org ->
        transport.profile(token, checkNotNull(org))
    }

    suspend fun docs(page: Int): MobileHttpResult {
        require(page in 1..99999)
        return read { token, org -> transport.docs(token, checkNotNull(org), page) }
    }
    suspend fun people(page: Int): MobileHttpResult {
        require(page in 1..MOBILE_PEOPLE_MAX_PAGE)
        return read { token, org -> transport.people(token, checkNotNull(org), page) }
    }
    suspend fun person(id: String): MobileHttpResult {
        require(mobilePeopleId.matches(id))
        return read { token, org -> transport.person(token, checkNotNull(org), id) }
    }

    suspend fun attendance(month: String): MobileHttpResult {
        require(mobileMonthPattern.matches(month))
        return read { token, org -> transport.attendance(token, checkNotNull(org), month) }
    }

    suspend fun requestLeave(request: LeaveRequest, key: String): MobileHttpResult {
        require(mobilePunchKey.matches(key))
        return read { token, org -> transport.requestLeave(token, checkNotNull(org), request.toJson(), key) }
    }

    /** One Dina turn. The answer arrives as events; a cancelled job stops the read. */
    suspend fun dinaStream(text: String, chatId: String?, requestKey: String, locale: String,
        onEvent: (DinaEvent) -> Unit): Int {
        val body = dinaRequestBody(text, chatId, requestKey, locale)
        val start = lock.withLock { Triple(tokens ?: error("signed_out"), epoch, workplace) }
        val status = transport.dinaStream(start.first.access, checkNotNull(start.third), body, onEvent)
        lock.withLock {
            if (status == 426) UpdateGate.required = true
            if (status == 401) clearLocked()
        }
        return status
    }

    suspend fun updateProfileContact(body: String): MobileHttpResult =
        read { token, org -> transport.updateProfileContact(token, checkNotNull(org), body) }

    suspend fun notifications(filter: String = "all"): MobileHttpResult {
        require(filter == "all" || filter == "unread") { "notification_filter_invalid" }
        return read { token, org -> transport.notifications(token, checkNotNull(org), filter) }
    }

    suspend fun markNotificationRead(id: String): MobileHttpResult {
        require(mobilePunchKey.matches(id)) { "notification_id_invalid" }
        return read { token, org -> transport.markNotificationRead(token, checkNotNull(org), id) }
    }

    suspend fun markAllNotificationsRead(): MobileHttpResult =
        read { token, org -> transport.markAllNotificationsRead(token, checkNotNull(org)) }

    suspend fun payslips(): MobileHttpResult = read { token, org -> transport.payslips(token, checkNotNull(org)) }

    suspend fun payslipDetail(period: String): MobileHttpResult {
        require(mobileMonthPattern.matches(period))
        return read { token, org -> transport.payslipDetail(token, checkNotNull(org), period) }
    }

    suspend fun payslipPdf(period: String): MobileBytesResult {
        require(mobileMonthPattern.matches(period))
        return readBytes { token, org -> transport.payslipPdf(token, checkNotNull(org), period) }
    }

    suspend fun checkinLocation(fix: CheckinFix): MobileHttpResult =
        read { token, org -> transport.checkinLocation(token, checkNotNull(org), fix.toJson()) }

    suspend fun officeCode(code: String, kind: PunchKind): MobileHttpResult {
        require(code.isNotBlank() && code.length == 43 && code.all { it.isLetterOrDigit() || it == '_' || it == '-' })
        return read { token, org -> transport.officeCode(token, checkNotNull(org), OfficeCodeRequest(code, kind).toJson()) }
    }

    suspend fun startAttempt(request: AttemptStart): MobileHttpResult =
        read { token, org -> transport.startAttempt(token, checkNotNull(org), request.toJson()) }

    suspend fun confirmAttempt(id: String): MobileHttpResult {
        require(mobilePunchKey.matches(id))
        return read { token, org -> transport.confirmAttempt(token, checkNotNull(org), id) }
    }

    suspend fun commitAttempt(id: String): MobileHttpResult {
        require(mobilePunchKey.matches(id))
        return read { token, org -> transport.commitAttempt(token, checkNotNull(org), id) }
    }

    suspend fun leaveTypes(): MobileHttpResult = read { token, org -> transport.leaveTypes(token, checkNotNull(org)) }

    suspend fun leaveWorkdays(request: LeaveRequest): MobileHttpResult =
        read { token, org -> transport.leaveWorkdays(token, checkNotNull(org), request.rangeJson()) }

    suspend fun decideLeave(id: String, decision: LeaveDecision, key: String): MobileHttpResult {
        require(id.isNotBlank() && id.length <= 64 && id.none { it.isWhitespace() })
        require(mobilePunchKey.matches(key))
        return read { token, org -> transport.decideLeave(token, checkNotNull(org), id, decision.toJson(), key) }
    }




    /**
     * One mobile API route, for a screen whose route has no named method. The path must
     * stay under /api/mobile/v1/, so nothing here can reach another service or escape
     * the versioned surface.
     */
    suspend fun call(path: String, method: String = "GET", body: String? = null,
        idempotencyKey: String? = null): MobileHttpResult {
        require(path.startsWith("/api/mobile/v1/") && !path.contains("..") && path.length <= 512) { "mobile_path" }
        require(method in setOf("GET", "POST", "PATCH", "PUT", "DELETE")) { "mobile_method" }
        require(method == "GET" || body != null) { "mobile_body" }
        require(idempotencyKey == null || method != "GET") { "mobile_idempotency" }
        return read { token, org ->
            transport.call(token, checkNotNull(org), path, method, body, idempotencyKey)
        }
    }

    /**
     * One mobile route that answers before anyone has signed in, so it carries no token and no
     * workplace: signup is the only flow that needs it. The path guard is [call]'s, the verbs are
     * GET (the challenge read that starts signup) and POST (the steps that follow), and the caller
     * may not name the two headers the session owns, so this cannot be used to send someone
     * else's identity or workplace.
     */
    suspend fun publicCall(path: String, method: String, body: String?,
        headers: Map<String, String>): MobileHttpResult {
        require(path.startsWith("/api/mobile/v1/") && !path.contains("..") && path.length <= 512) { "mobile_path" }
        // The signup routes refuse a query string with a 400, so a "?" here is a bug worth
        // catching on the phone rather than reading in a server response.
        require(!path.contains("?")) { "mobile_query" }
        require(method == "GET" || method == "POST") { "mobile_method" }
        require(method == "GET" || body != null) { "mobile_body" }
        require(headers.size <= 8) { "mobile_headers" }
        require(headers.keys.all { it.matches(Regex("[A-Za-z][A-Za-z0-9-]{0,40}")) }) { "mobile_headers" }
        require(headers.values.all { it.length <= 2000 }) { "mobile_headers" }
        require(headers.keys.none { it.equals("Authorization", true) || it.equals("X-Workplace-Id", true) }) {
            "mobile_headers"
        }
        return transport.publicCall(path, method, body, headers)
    }

    /**
     * One file into a mobile route, with the route's fields beside it. The answer to a document
     * request and the photo of a check-in spot both travel this way: multipart, not base64 in JSON.
     */
    suspend fun upload(path: String, fields: Map<String, String>, filename: String, mime: String,
        bytes: ByteArray): MobileHttpResult {
        require(path.startsWith("/api/mobile/v1/") && !path.contains("..") && path.length <= 512) { "mobile_path" }
        require(filename.isNotBlank() && filename.length <= 200) { "mobile_filename" }
        require(bytes.isNotEmpty() && bytes.size <= 20_000_000) { "mobile_upload" }
        require(fields.keys.all { it.matches(Regex("[A-Za-z][A-Za-z0-9_]{0,40}")) }) { "mobile_fields" }
        require(fields.values.all { it.length <= 2000 }) { "mobile_fields" }
        return read { token, org ->
            transport.upload(token, checkNotNull(org), path, fields, filename, mime, bytes)
        }
    }

    /** The bytes behind a mobile route, for a document or an export. */
    suspend fun callBytes(path: String): MobileBytesResult {
        require(path.startsWith("/api/mobile/v1/") && !path.contains("..") && path.length <= 512) { "mobile_path" }
        return readBytes { token, org -> transport.callBytes(token, checkNotNull(org), path) }
    }

    private suspend fun readBytes(fetch: suspend (String, String?) -> MobileBytesResult): MobileBytesResult {
        val start = lock.withLock { Triple(tokens ?: error("signed_out"), epoch, workplace) }
        val result = fetch(start.first.access, start.third)
        val final = if (result.status == 401) {
            val fresh = lock.withLock {
                check(epoch == start.second && workplace == start.third)
                val current = tokens ?: error("signed_out")
                if (current !== start.first) current
                else try { auth.refresh(current.refresh).also { install(it) } }
                catch (e: Exception) { clearLocked(); throw e }
            }
            fetch(fresh.access, start.third)
        } else result
        return lock.withLock {
            check(epoch == start.second && workplace == start.third)
            // The server refused this build, not this person: stop at the update screen.
            if (final.status == 426) UpdateGate.required = true
            if (final.status == 401) clearLocked()
            final
        }
    }

    private suspend fun read(fetch: suspend (String, String?) -> MobileHttpResult): MobileHttpResult {
        val start = lock.withLock { Triple(tokens ?: error("signed_out"), epoch, workplace) }
        val result = fetch(start.first.access, start.third)
        val final = if (result.status == 401) {
            val fresh = lock.withLock {
                check(epoch == start.second && workplace == start.third)
                val current = tokens ?: error("signed_out")
                if (current !== start.first) current
                else try { auth.refresh(current.refresh).also { install(it) } }
                catch (e: Exception) { clearLocked(); throw e }
            }
            fetch(fresh.access, start.third)
        } else result
        return lock.withLock {
            check(epoch == start.second && workplace == start.third)
            // The server refused this build, not this person: stop at the update screen.
            if (final.status == 426) UpdateGate.required = true
            if (final.status == 401) clearLocked()
            final
        }
    }

    suspend fun signOut(): Boolean = lock.withLock {
        awaitingMfa = false
        val previous = tokens
        // Invalidate outstanding responses and remove persisted secrets BEFORE
        // waiting for remote revocation. Always clear the SDK session.
        epoch++
        tokens = null
        workplace = null
        persistent = false
        withContext(NonCancellable) {
            try {
                store.clear()
                if (previous != null) auth.revoke(previous)
                true
            } catch (_: Exception) {
                false
            } finally { auth.clearLocal() }
        }
    }

    private suspend fun clearLocked() {
        awaitingMfa = false
        epoch++
        tokens = null
        workplace = null
        persistent = false
        try { store.clear() } finally { auth.clearLocal() }
    }
}
