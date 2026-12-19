package space.thefive.hr.mobile

import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.SignOutScope
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

internal class StagingAuth(config: MobileConfig) : NativeAuth {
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
        return SessionTokens(session.accessToken, session.refreshToken)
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

    private suspend fun read(path: String, access: String, workplace: String?): MobileHttpResult =
        request(path, access, workplace)

    private suspend fun request(path: String, access: String, workplace: String?, method: String = "GET",
        body: String = "{}", idempotencyKey: String? = null): MobileHttpResult = withContext(Dispatchers.IO) {
        val connection = URL(config.api + path).openConnection() as HttpURLConnection
        try {
            connection.instanceFollowRedirects = false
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
            // Never render arbitrary HTTP body or log it, particularly on errors.
            val body = if (status == 200) connection.inputStream.bufferedReader().use { reader ->
                val buffer = CharArray(16385)
                var count = 0
                while (count < buffer.size) {
                    val n = reader.read(buffer, count, buffer.size - count)
                    if (n < 0) break
                    count += n
                }
                require(count < buffer.size)
                String(buffer, 0, count)
            } else ""
            MobileHttpResult(status, body)
        } finally { connection.disconnect() }
    }
}
