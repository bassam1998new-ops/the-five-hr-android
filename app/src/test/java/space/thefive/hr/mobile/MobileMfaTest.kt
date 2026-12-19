package space.thefive.hr.mobile

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class MobileMfaTest {
    private class FakeAuth : NativeAuth {
        var requiresMfa = true
        var verifyCalls = 0
        override suspend fun signIn(email: String, password: String): SessionTokens {
            if (requiresMfa) throw MfaRequired()
            return SessionTokens("aal1-access", "aal1-refresh")
        }
        override suspend fun verifyMfa(code: String): SessionTokens {
            verifyCalls++
            require(code == "123456") { "invalid_code" }
            return SessionTokens("aal2-access", "aal2-refresh")
        }
        override suspend fun refresh(refresh: String) = SessionTokens("refreshed-access", refresh)
        override suspend fun revoke(tokens: SessionTokens) = Unit
        override suspend fun clearLocal() = Unit
    }

    private class MemoryStore : TokenStore {
        var saved: String? = null
        override fun read(): String? = saved
        override fun save(refresh: String) { saved = refresh }
        override fun clear() { saved = null }
    }

    private class CapturingTransport : MeTransport {
        var lastAccess: String? = null
        override suspend fun get(access: String, workplace: String?): MobileHttpResult {
            lastAccess = access
            return MobileHttpResult(200, "{}")
        }
    }

    @Test fun passwordAloneStopsAtTheCodeScreen(): Unit = runBlocking {
        val auth = FakeAuth()
        val session = MobileSession(auth, MemoryStore(), CapturingTransport())
        assertThrows(MfaRequired::class.java) { runBlocking { session.signIn("a@b.test", "secret", true) } }
        assertTrue(session.mfaPending)
        assertEquals(0, auth.verifyCalls)
    }

    @Test fun wrongCodeKeepsThePendingSignIn(): Unit = runBlocking {
        val auth = FakeAuth()
        val session = MobileSession(auth, MemoryStore(), CapturingTransport())
        runCatching { session.signIn("a@b.test", "secret", true) }
        assertThrows(IllegalArgumentException::class.java) { runBlocking { session.submitMfa("000000") } }
        assertTrue(session.mfaPending)
        assertEquals(1, auth.verifyCalls)
    }

    @Test fun onlySixDigitsAreAccepted(): Unit = runBlocking {
        val session = MobileSession(FakeAuth(), MemoryStore(), CapturingTransport())
        assertThrows(IllegalArgumentException::class.java) { runBlocking { session.submitMfa("12345") } }
        assertThrows(IllegalArgumentException::class.java) { runBlocking { session.submitMfa("12345a") } }
        assertThrows(IllegalArgumentException::class.java) { runBlocking { session.submitMfa("") } }
    }

    @Test fun verifiedCodeUsesTheSecondFactorSession(): Unit = runBlocking {
        val store = MemoryStore()
        val transport = CapturingTransport()
        val session = MobileSession(FakeAuth(), store, transport)
        runCatching { session.signIn("a@b.test", "secret", true) }
        session.submitMfa("123456")
        assertFalse(session.mfaPending)
        session.me()
        assertEquals("aal2-access", transport.lastAccess)
        assertEquals("aal2-refresh", store.saved)
    }

    @Test fun forgottenCodeIsNotSaved(): Unit = runBlocking {
        val store = MemoryStore()
        val session = MobileSession(FakeAuth(), store, CapturingTransport())
        runCatching { session.signIn("a@b.test", "secret", false) }
        session.submitMfa("123456")
        assertNull(store.saved)
    }
}
