package space.thefive.hr.mobile

import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import space.thefive.hr.BuildConfig
import java.net.InetSocketAddress

/** Proves the two build-facing promises against a real socket, not a mock:
 *  every request carries `X-App-Version`, and a 426 stops the app at the update screen.
 */
class MobileAppVersionTest {

    private var server: HttpServer? = null

    @After fun tearDown() {
        server?.stop(0)
        UpdateGate.required = false
    }

    private fun serve(status: Int, handler: (String?) -> Unit): String {
        val http = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        http.createContext("/api/mobile/v1/me") { exchange ->
            handler(exchange.requestHeaders.getFirst("X-App-Version"))
            val body = "{}".toByteArray()
            exchange.sendResponseHeaders(status, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        http.start()
        server = http
        return "http://127.0.0.1:" + http.address.port
    }

    private class Auth : NativeAuth {
        override suspend fun signIn(email: String, password: String) = SessionTokens("access", "refresh")
        override suspend fun refresh(refresh: String) = SessionTokens("access", "refresh")
        override suspend fun revoke(tokens: SessionTokens) {}
        override suspend fun clearLocal() {}
    }

    private class Store : TokenStore {
        private var value: String? = null
        override fun read(): String? = value
        override fun save(refresh: String) { value = refresh }
        override fun clear() { value = null }
    }

    private suspend fun session(api: String): MobileSession =
        MobileSession(Auth(), Store(), StagingMeTransport(config(api))).also { it.signIn("a@b.test", "x", true) }

    /** The transport under test with the host checks bypassed: the socket is plain HTTP. */
    private fun config(api: String): MobileConfig {
        val constructor = MobileConfig::class.java.declaredConstructors.first()
        constructor.isAccessible = true
        return constructor.newInstance(api, api, "sb_publishable_fixture", 0, null) as MobileConfig
    }

    @Test fun theBuildNamesItselfOnEveryRequest() {
        var seen: String? = null
        val api = serve(200) { seen = it }
        runBlocking { session(api).me() }
        assertEquals(BuildConfig.VERSION_NAME + "+" + BuildConfig.VERSION_CODE, seen)
        assertTrue(seen!!.contains("+"))
    }

    @Test fun aRefusedBuildStopsAtTheUpdateScreen() {
        assertFalse(UpdateGate.required)
        val api = serve(426) { }
        val result = runBlocking { session(api).me() }
        assertEquals(426, result.status)
        assertTrue(UpdateGate.required)
    }

    @Test fun anOrdinaryErrorDoesNotBlockTheApp() {
        val api = serve(500) { }
        runBlocking { session(api).me() }
        assertFalse(UpdateGate.required)
    }

    @Test fun aTooOldBuildWithoutAServerLinkFallsBackToTheListing() {
        assertEquals("https://play.google.com/store/apps/details?id=" + BuildConfig.APPLICATION_ID,
            AppVersion.updateUrl(null))
        assertEquals("https://hr.thefive.space/update", AppVersion.updateUrl("https://hr.thefive.space/update"))
    }
}
