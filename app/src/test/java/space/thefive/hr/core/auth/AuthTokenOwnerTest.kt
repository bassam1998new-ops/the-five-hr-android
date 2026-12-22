package space.thefive.hr.core.auth

import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class AuthTokenOwnerTest {

    @Test
    fun concurrentRefreshesSerializeThroughMutexAndRunOnce() = runTest {
        val store = InMemoryRefreshTokenStore().apply { save("refresh-1") }
        val owner = AuthTokenOwner(store)
        owner.setSessionTokens(access = "access-old", refresh = "refresh-1", persistRefresh = true)

        val refreshCalls = AtomicInteger(0)

        val first = async {
            owner.refreshSingleFlight(staleAccessToken = "access-old") { currentRefresh ->
                assertEquals("refresh-1", currentRefresh)
                refreshCalls.incrementAndGet()
                delay(50)
                "access-new" to "refresh-2"
            }
        }
        val second = async {
            owner.refreshSingleFlight(staleAccessToken = "access-old") { currentRefresh ->
                refreshCalls.incrementAndGet()
                "access-should-not-happen" to "refresh-bad"
            }
        }

        assertEquals("access-new", first.await())
        assertEquals("access-new", second.await())
        assertEquals(1, refreshCalls.get())
        assertEquals("access-new", owner.accessToken())
        assertEquals("refresh-2", owner.readRefreshToken())
    }

    @Test
    fun setSessionTokensWithPersistFalseClearsStoredRefreshToken() = runTest {
        val store = InMemoryRefreshTokenStore().apply { save("refresh-old") }
        val owner = AuthTokenOwner(store)

        owner.setSessionTokens(access = "access-mem", refresh = "refresh-temp", persistRefresh = false)

        assertEquals("access-mem", owner.accessToken())
        assertNull(owner.readRefreshToken())
    }

    @Test
    fun clearSessionTokensWipesMemoryAndStore() = runTest {
        val store = InMemoryRefreshTokenStore()
        val owner = AuthTokenOwner(store)
        owner.setSessionTokens(access = "access-1", refresh = "refresh-1", persistRefresh = true)

        owner.clearSessionTokens()

        assertNull(owner.accessToken())
        assertNull(owner.readRefreshToken())
    }
}
