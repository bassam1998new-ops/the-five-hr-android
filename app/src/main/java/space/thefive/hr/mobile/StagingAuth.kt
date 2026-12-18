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

    private suspend fun read(path: String, access: String, workplace: String?): MobileHttpResult = withContext(Dispatchers.IO) {
        val connection = URL(config.api + path).openConnection() as HttpURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 12000
            connection.readTimeout = 15000
            connection.requestMethod = "GET"
            connection.setRequestProperty("Authorization", "Bearer " + access)
            if (workplace != null) connection.setRequestProperty("X-Workplace-Id", workplace)
            connection.setRequestProperty("Accept", "application/json")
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
