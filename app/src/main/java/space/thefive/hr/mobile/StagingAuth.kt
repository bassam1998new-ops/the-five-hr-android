package space.thefive.hr.mobile

import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.SignOutScope
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.user.UserSession
import kotlinx.serialization.json.Json
import org.json.JSONObject
import io.github.jan.supabase.auth.providers.builtin.Email
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import space.thefive.hr.telemetry.Telemetry

/** Four million characters is far past any page this app asks for, and still a ceiling. */
internal const val MAX_RESPONSE_CHARS = 4 * 1024 * 1024

internal class StagingAuth(private val config: MobileConfig) : NativeAuth {
    private val client = createSupabaseClient(config.auth, config.publicKey) {
        install(Auth) {
            autoLoadFromStorage = false
            autoSaveToStorage = false
            alwaysAutoRefresh = false
            enableLifecycleCallbacks = false
        }
    }

    override suspend fun signIn(email: String, password: String): SessionTokens {
        client.auth.signInWith(Email) { this.email = email; this.password = password }
        val session = checkNotNull(client.auth.currentSessionOrNull())
        // A verified second factor leaves the password session at aal1, and every
        // mobile route refuses that. Ask for the code before the session is used.
        if (verifiedFactorId(session.accessToken) != null) throw MfaRequired()
        return SessionTokens(session.accessToken, session.refreshToken)
    }

    override suspend fun verifyMfa(code: String): SessionTokens {
        val current = checkNotNull(client.auth.currentSessionOrNull()) { "signed_out" }
        val factorId = verifiedFactorId(current.accessToken) ?: throw IllegalStateException("mfa_factor_missing")
        val challenge = authCall("POST", "/factors/" + factorId + "/challenge", current.accessToken, "{}")
        require(challenge.first == 200) { "mfa_challenge_failed" }
        val challengeId = runCatching { JSONObject(challenge.second).optString("id") }.getOrDefault("")
        require(challengeId.isNotBlank()) { "mfa_challenge_failed" }
        val verified = authCall("POST", "/factors/" + factorId + "/verify", current.accessToken,
            JSONObject().put("challenge_id", challengeId).put("code", code).toString())
        if (verified.first == 400 || verified.first == 401 || verified.first == 422) {
            throw IllegalArgumentException("mfa_code_invalid")
        }
        require(verified.first == 200) { "mfa_verify_failed" }
        val session = runCatching { Json { ignoreUnknownKeys = true }.decodeFromString<UserSession>(verified.second) }
            .getOrElse { throw IllegalStateException("mfa_verify_failed") }
        client.auth.importSession(session, autoRefresh = false)
        return SessionTokens(session.accessToken, session.refreshToken)
    }

    /** The id of a verified authenticator factor on this session, if the account has one. */
    private suspend fun verifiedFactorId(access: String): String? = withContext(Dispatchers.IO) {
        val (status, body) = authCall("GET", "/user", access, null)
        if (status != 200) return@withContext null
        val factors = runCatching { JSONObject(body).optJSONArray("factors") }.getOrNull() ?: return@withContext null
        (0 until factors.length()).mapNotNull { factors.optJSONObject(it) }
            .firstOrNull { it.optString("status") == "verified" && it.optString("factor_type") == "totp" }
            ?.optString("id")?.takeIf { it.isNotBlank() }
    }

    private suspend fun authCall(method: String, path: String, access: String, body: String?): Pair<Int, String> =
        Telemetry.trace<Pair<Int, String>>("/auth/v1" + path, method, { it.first }) {
            Telemetry.noteSession(access, null)
            authCallUntraced(method, path, access, body)
        }

    private suspend fun authCallUntraced(method: String, path: String, access: String, body: String?): Pair<Int, String> =
        withContext(Dispatchers.IO) {
            val connection = URL(config.auth + "/auth/v1" + path).openConnection() as HttpURLConnection
            try {
                connection.instanceFollowRedirects = false
                // Every request names the build that made it, so errors group by build.
                connection.setRequestProperty("X-App-Version", AppVersion.header)
                connection.connectTimeout = 12000
                connection.readTimeout = 15000
                connection.requestMethod = method
                connection.setRequestProperty("apikey", config.publicKey)
                connection.setRequestProperty("Authorization", "Bearer " + access)
                connection.setRequestProperty("Accept", "application/json")
                if (body != null) {
                    connection.doOutput = true
                    connection.setRequestProperty("Content-Type", "application/json")
                    connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                }
                val status = connection.responseCode
                val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
                status to text.take(200_000)
            } finally { connection.disconnect() }
        }

    override suspend fun refresh(refresh: String): SessionTokens {
        val session = client.auth.refreshSession(refresh)
        client.auth.importSession(session, autoRefresh = false)
        return SessionTokens(session.accessToken, session.refreshToken)
    }

    override suspend fun revoke(tokens: SessionTokens) {
        client.auth.signOut(SignOutScope.LOCAL)
    }

    override suspend fun clearLocal() {
        client.auth.clearSession()
    }
}

internal class StagingMeTransport(private val config: MobileConfig) : MeTransport {
    override suspend fun get(access: String, workplace: String?): MobileHttpResult =
        read("/api/mobile/v1/me", access, workplace)

    override suspend fun home(access: String, workplace: String): MobileHttpResult =
        read("/api/mobile/v1/home", access, workplace)

    override suspend fun teams(access: String, workplace: String): MobileHttpResult =
        read("/api/mobile/v1/teams", access, workplace)

    override suspend fun teamMessages(access: String, workplace: String, id: String, before: String?): MobileHttpResult =
        read("/api/mobile/v1/teams/" + id + "/messages" + (before?.let { "?before=" + it } ?: ""), access, workplace)

    override suspend fun payrollOverview(access: String, workplace: String): MobileHttpResult =
        read("/api/mobile/v1/payroll/overview", access, workplace)

    override suspend fun hiring(access: String, workplace: String): MobileHttpResult =
        read("/api/mobile/v1/hiring", access, workplace)

    override suspend fun workplace(access: String, workplace: String): MobileHttpResult =
        read("/api/mobile/v1/workplace", access, workplace)

    override suspend fun sendTeamMessage(access: String, workplace: String, id: String,
        body: String): MobileHttpResult =
        request("/api/mobile/v1/teams/" + id + "/messages", access, workplace, method = "POST",
            body = JSONObject().put("body", body).toString(), idempotencyKey = null)

    override suspend fun uploadDocument(access: String, workplace: String, docType: String, expiresAt: String?,
        filename: String, mime: String, bytes: ByteArray): MobileHttpResult =
        upload("/api/mobile/v1/documents/upload", access, workplace, docType, expiresAt, filename, mime, bytes)

    override suspend fun leave(access: String, workplace: String): MobileHttpResult =
        read("/api/mobile/v1/leave", access, workplace)

    override suspend fun approvals(access: String, workplace: String): MobileHttpResult =
        read("/api/mobile/v1/approvals", access, workplace)

    override suspend fun profile(access: String, workplace: String): MobileHttpResult =
        read("/api/mobile/v1/profile", access, workplace)

    override suspend fun docs(access: String, workplace: String, page: Int): MobileHttpResult {
        require(page in 1..99999)
        return read("/api/mobile/v1/documents?page=" + page, access, workplace)
    }
    override suspend fun people(access: String, workplace: String, page: Int): MobileHttpResult {
        require(page in 1..MOBILE_PEOPLE_MAX_PAGE)
        return read("/api/mobile/v1/people?page=" + page, access, workplace)
    }
    override suspend fun person(access: String, workplace: String, id: String): MobileHttpResult {
        require(mobilePeopleId.matches(id))
        return read("/api/mobile/v1/people/" + id, access, workplace)
    }

    override suspend fun attendance(access: String, workplace: String, month: String): MobileHttpResult {
        require(mobileMonthPattern.matches(month))
        return request("/api/mobile/v1/attendance?month=" + month, access, workplace)
    }

    override suspend fun notifications(access: String, workplace: String, filter: String): MobileHttpResult =
        request("/api/mobile/v1/notifications" + if (filter == "unread") "?filter=unread" else "", access, workplace)

    override suspend fun markNotificationRead(access: String, workplace: String, id: String): MobileHttpResult =
        request("/api/mobile/v1/notifications/read", access, workplace, method = "POST",
            body = JSONObject().put("id", id).toString(), idempotencyKey = null)

    override suspend fun markAllNotificationsRead(access: String, workplace: String): MobileHttpResult =
        request("/api/mobile/v1/notifications/read", access, workplace, method = "POST",
            body = JSONObject().put("all", true).toString(), idempotencyKey = null)

    /** The chat answer is a `text/event-stream` of `data:` JSON frames. */
    override suspend fun updateProfileContact(access: String, workplace: String, body: String): MobileHttpResult =
        request("/api/mobile/v1/profile/contact", access, workplace, method = "POST", body = body,
            idempotencyKey = null)

    override suspend fun call(access: String, workplace: String, path: String, method: String,
        body: String?, idempotencyKey: String?): MobileHttpResult =
        request(path, access, workplace, method = method, body = body ?: "{}", idempotencyKey = idempotencyKey)

    /**
     * A mobile route that answers before sign-in: no token and no workplace, only the headers the
     * caller passes. Signup is the only caller, and the guard lives in MobileSession.publicCall.
     */
    override suspend fun publicCall(path: String, method: String, body: String?,
        headers: Map<String, String>): MobileHttpResult = withContext(Dispatchers.IO) {
        val connection = URL(config.api + path).openConnection() as HttpURLConnection
        try {
            connection.instanceFollowRedirects = false
            // Every request names the build that made it, so errors group by build.
            connection.setRequestProperty("X-App-Version", AppVersion.header)
            connection.connectTimeout = 12000
            connection.readTimeout = 15000
            connection.requestMethod = method
            // Our defaults first, the caller's headers last, so a caller that asks for something
            // specific gets it and our defaults only fill the gaps.
            if (method != "GET") connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("Accept", "application/json")
            for ((name, value) in headers) connection.setRequestProperty(name, value)
            if (method != "GET") {
                connection.doOutput = true
                connection.outputStream.use { it.write((body ?: "{}").toByteArray(Charsets.UTF_8)) }
            }
            val status = connection.responseCode
            val text = if (status == 200) connection.inputStream.bufferedReader().use { reader ->
                readResponseBody(reader)
            } else {
                runCatching { connection.errorStream?.use { it.readBytes() } }
                ""
            }
            MobileHttpResult(status, text)
        } finally { connection.disconnect() }
    }

    /** Any file the mobile API serves for a document: a PDF or an image, so no PDF-only assumption. */
    override suspend fun callBytes(access: String, workplace: String, path: String): MobileBytesResult =
        Telemetry.trace<MobileBytesResult>(path, "GET", { it.status }) {
            Telemetry.noteSession(access, workplace)
            callBytesUntraced(path, access, workplace)
        }

    private suspend fun callBytesUntraced(path: String, access: String, workplace: String): MobileBytesResult =
        withContext(Dispatchers.IO) {
            val connection = URL(config.api + path).openConnection() as HttpURLConnection
            try {
                connection.instanceFollowRedirects = false
                // Every request names the build that made it, so errors group by build.
                connection.setRequestProperty("X-App-Version", AppVersion.header)
                connection.connectTimeout = 12000
                connection.readTimeout = 30000
                connection.requestMethod = "GET"
                connection.setRequestProperty("Authorization", "Bearer " + access)
                connection.setRequestProperty("X-Workplace-Id", workplace)
                connection.setRequestProperty("Accept", "*/*")
                val status = connection.responseCode
                if (status != 200) {
                    connection.errorStream?.close()
                    return@withContext MobileBytesResult(status, ByteArray(0))
                }
                val bytes = connection.inputStream.use { it.readBytes() }
                require(bytes.size in 1..20_000_000)
                MobileBytesResult(status, bytes)
            } finally { connection.disconnect() }
        }

    override suspend fun dinaStream(access: String, workplace: String, body: String,
        onEvent: (DinaEvent) -> Unit): Int =
        Telemetry.trace<Int>("/api/ai/stream", "POST", { it }) {
            Telemetry.noteSession(access, workplace)
            dinaStreamUntraced(access, workplace, body, onEvent)
        }

    private suspend fun dinaStreamUntraced(access: String, workplace: String, body: String,
        onEvent: (DinaEvent) -> Unit): Int = runInterruptible(Dispatchers.IO) {
        val connection = URL(config.api + "/api/ai/stream").openConnection() as HttpURLConnection
        try {
            connection.instanceFollowRedirects = false
            // Every request names the build that made it, so errors group by build.
            connection.setRequestProperty("X-App-Version", AppVersion.header)
            connection.connectTimeout = 12000
            connection.readTimeout = 180000
            connection.requestMethod = "POST"
            connection.setRequestProperty("Authorization", "Bearer " + access)
            connection.setRequestProperty("X-Workplace-Id", workplace)
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("Accept", "text/event-stream")
            connection.doOutput = true
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            if (status != 200) {
                connection.errorStream?.close()
                return@runInterruptible status
            }
            connection.inputStream.bufferedReader().use { reader ->
                val frame = StringBuilder()
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.isEmpty()) {
                        if (frame.isNotEmpty()) { parseDinaFrame(frame.toString())?.let(onEvent); frame.setLength(0) }
                        continue
                    }
                    if (line.startsWith("data:")) frame.append(line.removePrefix("data:").trim())
                }
                if (frame.isNotEmpty()) parseDinaFrame(frame.toString())?.let(onEvent)
            }
            status
        } finally { connection.disconnect() }
    }

    override suspend fun payslips(access: String, workplace: String): MobileHttpResult =
        request("/api/mobile/v1/payslips", access, workplace)

    override suspend fun payslipDetail(access: String, workplace: String, period: String): MobileHttpResult =
        request("/api/mobile/v1/payslips/" + period, access, workplace)

    override suspend fun payslipPdf(access: String, workplace: String, period: String): MobileBytesResult =
        requestBytes("/api/mobile/v1/payslips/" + period + "/pdf", access, workplace)

    override suspend fun checkinLocation(access: String, workplace: String, body: String): MobileHttpResult =
        request("/api/mobile/v1/attendance/location", access, workplace, method = "POST", body = body)

    override suspend fun officeCode(access: String, workplace: String, body: String): MobileHttpResult =
        request("/api/mobile/v1/attendance/office-qr", access, workplace, method = "POST", body = body)

    override suspend fun startAttempt(access: String, workplace: String, body: String): MobileHttpResult =
        request("/api/mobile/v1/attendance/attempt", access, workplace, method = "POST", body = body)

    override suspend fun confirmAttempt(access: String, workplace: String, id: String): MobileHttpResult =
        request("/api/mobile/v1/attendance/attempt/" + id + "/confirm", access, workplace, method = "POST")

    override suspend fun commitAttempt(access: String, workplace: String, id: String): MobileHttpResult =
        request("/api/mobile/v1/attendance/attempt/" + id + "/commit", access, workplace, method = "POST")

    override suspend fun requestLeave(access: String, workplace: String, body: String,
        key: String): MobileHttpResult {
        require(mobilePunchKey.matches(key))
        return request("/api/mobile/v1/leave", access, workplace, method = "POST", body = body, idempotencyKey = key)
    }

    override suspend fun leaveTypes(access: String, workplace: String): MobileHttpResult =
        request("/api/mobile/v1/leave/types", access, workplace)

    override suspend fun leaveWorkdays(access: String, workplace: String, body: String): MobileHttpResult =
        request("/api/mobile/v1/leave/workdays", access, workplace, method = "POST", body = body,
            idempotencyKey = null)

    override suspend fun decideLeave(access: String, workplace: String, id: String, body: String,
        key: String): MobileHttpResult {
        require(mobilePunchKey.matches(key))
        return request("/api/mobile/v1/leave/" + id + "/decision", access, workplace, method = "POST",
            body = body, idempotencyKey = key)
    }

    /** A payslip PDF is bytes, not JSON. Nothing is parsed and nothing is logged. */
    /** One multipart POST. The boundary is ours, the fields are fixed, and nothing about the
     * person, the organisation or the storage path travels from here. */
    private suspend fun upload(path: String, access: String, workplace: String, docType: String,
        expiresAt: String?, filename: String, mime: String, bytes: ByteArray): MobileHttpResult =
        Telemetry.trace<MobileHttpResult>(path, "POST", { it.status }) {
            Telemetry.noteSession(access, workplace)
            uploadDocumentUntraced(path, access, workplace, docType, expiresAt, filename, mime, bytes)
        }

    private suspend fun uploadDocumentUntraced(path: String, access: String, workplace: String, docType: String,
        expiresAt: String?, filename: String, mime: String, bytes: ByteArray): MobileHttpResult =
        withContext(Dispatchers.IO) {
            val boundary = "fivehr-" + java.util.UUID.randomUUID().toString()
            val connection = URL(config.api + path).openConnection() as HttpURLConnection
            try {
                connection.instanceFollowRedirects = false
                // Every request names the build that made it, so errors group by build.
                connection.setRequestProperty("X-App-Version", AppVersion.header)
                connection.connectTimeout = 15000
                connection.readTimeout = 60000
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.setRequestProperty("Authorization", "Bearer " + access)
                connection.setRequestProperty("X-Workplace-Id", workplace)
                connection.setRequestProperty("Accept", "application/json")
                connection.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary)
                connection.outputStream.use { out ->
                    fun field(name: String, value: String) {
                        out.write(("--" + boundary + "\r\n").toByteArray())
                        out.write(("Content-Disposition: form-data; name=\"" + name + "\"\r\n\r\n").toByteArray())
                        out.write(value.toByteArray(Charsets.UTF_8))
                        out.write("\r\n".toByteArray())
                    }
                    field("docType", docType)
                    if (expiresAt != null) field("expiresAt", expiresAt)
                    out.write(("--" + boundary + "\r\n").toByteArray())
                    out.write(("Content-Disposition: form-data; name=\"file\"; filename=\"" +
                        filename.replace("\"", "") + "\"\r\n").toByteArray())
                    out.write(("Content-Type: " + mime + "\r\n\r\n").toByteArray())
                    out.write(bytes)
                    out.write("\r\n".toByteArray())
                    out.write(("--" + boundary + "--\r\n").toByteArray())
                }
                val status = connection.responseCode
                val body = if (status == 200) connection.inputStream.bufferedReader().use { it.readText() } else ""
                MobileHttpResult(status, body)
            } finally {
                connection.disconnect()
            }
        }

    /** One file into a mobile route, with the route's fields beside it. */
    override suspend fun upload(access: String, workplace: String, path: String, fields: Map<String, String>,
        filename: String, mime: String, bytes: ByteArray): MobileHttpResult =
        Telemetry.trace<MobileHttpResult>(path, "POST", { it.status }) {
            Telemetry.noteSession(access, workplace)
            uploadFileUntraced(path, access, workplace, fields, filename, mime, bytes)
        }

    private suspend fun uploadFileUntraced(path: String, access: String, workplace: String, fields: Map<String, String>,
        filename: String, mime: String, bytes: ByteArray): MobileHttpResult =
        withContext(Dispatchers.IO) {
            val boundary = "fivehr-" + java.util.UUID.randomUUID().toString()
            val connection = URL(config.api + path).openConnection() as HttpURLConnection
            try {
                connection.instanceFollowRedirects = false
                // Every request names the build that made it, so errors group by build.
                connection.setRequestProperty("X-App-Version", AppVersion.header)
                connection.connectTimeout = 15000
                connection.readTimeout = 60000
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.setRequestProperty("Authorization", "Bearer " + access)
                connection.setRequestProperty("X-Workplace-Id", workplace)
                connection.setRequestProperty("Accept", "application/json")
                connection.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary)
                connection.outputStream.use { out ->
                    fun field(name: String, value: String) {
                        out.write(("--" + boundary + "\r\n").toByteArray())
                        out.write(("Content-Disposition: form-data; name=\"" + name + "\"\r\n\r\n").toByteArray())
                        out.write(value.toByteArray(Charsets.UTF_8))
                        out.write("\r\n".toByteArray())
                    }
                    fields.forEach { (name, value) -> field(name, value) }
                    out.write(("--" + boundary + "\r\n").toByteArray())
                    out.write(("Content-Disposition: form-data; name=\"file\"; filename=\"" +
                        filename.replace("\"", "") + "\"\r\n").toByteArray())
                    out.write(("Content-Type: " + mime + "\r\n\r\n").toByteArray())
                    out.write(bytes)
                    out.write("\r\n".toByteArray())
                    out.write(("--" + boundary + "--\r\n").toByteArray())
                }
                val status = connection.responseCode
                val body = if (status == 200) connection.inputStream.bufferedReader().use { it.readText() } else ""
                MobileHttpResult(status, body)
            } finally {
                connection.disconnect()
            }
        }

    private suspend fun requestBytes(path: String, access: String, workplace: String?): MobileBytesResult =
        Telemetry.trace<MobileBytesResult>(path, "GET", { it.status }) {
            Telemetry.noteSession(access, workplace)
            requestBytesUntraced(path, access, workplace)
        }

    private suspend fun requestBytesUntraced(path: String, access: String, workplace: String?): MobileBytesResult =
        withContext(Dispatchers.IO) {
            val connection = URL(config.api + path).openConnection() as HttpURLConnection
            try {
                connection.instanceFollowRedirects = false
                // Every request names the build that made it, so errors group by build.
                connection.setRequestProperty("X-App-Version", AppVersion.header)
                connection.connectTimeout = 12000
                connection.readTimeout = 30000
                connection.requestMethod = "GET"
                connection.setRequestProperty("Authorization", "Bearer " + access)
                if (workplace != null) connection.setRequestProperty("X-Workplace-Id", workplace)
                connection.setRequestProperty("Accept", "application/pdf")
                val status = connection.responseCode
                if (status != 200) {
                    connection.errorStream?.close()
                    return@withContext MobileBytesResult(status, ByteArray(0))
                }
                val bytes = connection.inputStream.use { it.readBytes() }
                require(bytes.size in 5..20_000_000)
                require(bytes[0] == 0x25.toByte() && bytes[1] == 0x50.toByte())
                MobileBytesResult(status, bytes)
            } finally { connection.disconnect() }
        }

    private suspend fun read(path: String, access: String, workplace: String?): MobileHttpResult =
        request(path, access, workplace)

    private suspend fun request(path: String, access: String, workplace: String?, method: String = "GET",
        body: String = "{}", idempotencyKey: String? = null): MobileHttpResult =
        Telemetry.trace<MobileHttpResult>(path, method, { it.status }) {
            Telemetry.noteSession(access, workplace)
            requestUntraced(path, access, workplace, method, body, idempotencyKey)
        }

    private suspend fun requestUntraced(path: String, access: String, workplace: String?, method: String = "GET",
        body: String = "{}", idempotencyKey: String? = null): MobileHttpResult = withContext(Dispatchers.IO) {
        val connection = URL(config.api + path).openConnection() as HttpURLConnection
        run {
            connection.instanceFollowRedirects = false
            // Every request names the build that made it, so errors group by build.
            connection.setRequestProperty("X-App-Version", AppVersion.header)
            connection.connectTimeout = 12000
            connection.readTimeout = 15000
            connection.requestMethod = method
            connection.setRequestProperty("Authorization", "Bearer " + access)
            if (method != "GET") {
                // Writes are never retried by the client; the key lets the server
                // recognise a repeat of the same punch instead of recording a second one.
                if (idempotencyKey != null) connection.setRequestProperty("Idempotency-Key", idempotencyKey)
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
            }
            if (workplace != null) connection.setRequestProperty("X-Workplace-Id", workplace)
            connection.setRequestProperty("Accept", "application/json")
            if (method != "GET") connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            // Never render arbitrary HTTP body or log it, particularly on errors. Read the whole
            // body into a growable buffer: a page of chat or a hiring board is far past the old
            // fixed 16 KB, and cutting it off there failed a perfectly good response.
            val body = if (status == 200) connection.inputStream.bufferedReader().use { reader ->
                readResponseBody(reader)
            } else {
                // Drain the error body so the socket can go back to the pool instead of being
                // dropped on the floor.
                runCatching { connection.errorStream?.use { it.readBytes() } }
                ""
            }
            MobileHttpResult(status, body)
        }
        // No disconnect(): closing the streams above returns the connection to the JVM's pool, and
        // every request on the phone was paying for a fresh TCP and TLS handshake without it.
        // Redirects are not followed, so a 307 reaches the caller as a 307 instead of a mystery.
    }
}

/** Reads a whole response body, however long, up to a ceiling that no real page reaches. */
internal fun readResponseBody(reader: java.io.Reader): String {
    val text = StringBuilder()
    val chunk = CharArray(8192)
    while (true) {
        val n = reader.read(chunk)
        if (n < 0) break
        text.append(chunk, 0, n)
        require(text.length <= MAX_RESPONSE_CHARS) { "response_too_large" }
    }
    return text.toString()
}
