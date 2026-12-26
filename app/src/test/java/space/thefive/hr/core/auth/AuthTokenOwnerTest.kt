package space.thefive.hr.core.auth

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import space.thefive.hr.core.network.ApiResult
import space.thefive.hr.core.network.ApiV1Client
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
    fun clearSessionTokensWipesMemoryStoreAndWorkplaceId() = runTest {
        val store = InMemoryRefreshTokenStore()
        val owner = AuthTokenOwner(store)
        owner.setSessionTokens(access = "access-1", refresh = "refresh-1", persistRefresh = true)
        owner.setWorkplaceId("  wp-100  ")
        assertEquals("wp-100", owner.workplaceId())

        owner.clearSessionTokens()

        assertNull(owner.accessToken())
        assertNull(owner.readRefreshToken())
        assertNull(owner.workplaceId())
    }

    @Test
    fun setWorkplaceIdTrimsAndConvertsBlankToNull() {
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore())
        owner.setWorkplaceId("   ")
        assertNull(owner.workplaceId())

        owner.setWorkplaceId(" org-42 ")
        assertEquals("org-42", owner.workplaceId())

        owner.setWorkplaceId(null)
        assertNull(owner.workplaceId())
    }

    @Test
    fun notifySessionExpiredEmitsEventToCollectors() = runTest {
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore())
        var received = false
        val collector = launch(start = CoroutineStart.UNDISPATCHED) {
            owner.sessionExpiredEvents.first()
            received = true
        }
        owner.notifySessionExpired()
        collector.join()
        assertTrue(received)
    }

    @Test
    fun authRepositoryPersistsWorkplaceIdOnFetchSession() = runTest {
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore()).apply {
            setSessionTokens("acc-1", "ref-1", persistRefresh = false)
        }
        val engine = MockEngine {
            respond(
                content = """{"ok":true,"data":{"authenticated":true,"user_id":"u-1","workplace_id":"wp-verified","org_id":"org-fallback"}}""",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
            )
        }
        val client = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = owner,
            engine = engine,
        )
        val repo = AuthRepository(client, owner)

        val result = repo.fetchSession()
        client.close()

        assertTrue(result is ApiResult.Success)
        assertEquals("wp-verified", owner.workplaceId())
    }

    @Test
    fun persistRefreshFalseRefreshesInMemoryWhileLeavingStoreEmpty() = runTest {
        val store = InMemoryRefreshTokenStore().apply { save("stale-persisted") }
        val owner = AuthTokenOwner(store)
        owner.setSessionTokens(access = "acc-1", refresh = "ref-mem-1", persistRefresh = false)
        assertNull(store.read())

        val refreshedAccess = owner.refreshSingleFlight(staleAccessToken = "acc-1") { currentRefresh ->
            assertEquals("ref-mem-1", currentRefresh)
            "acc-2" to "ref-mem-2"
        }

        assertEquals("acc-2", refreshedAccess)
        assertEquals("acc-2", owner.accessToken())
        assertNull(store.read())
        assertNull(owner.readRefreshToken())

        // Second rotation uses the updated in-memory refresh token while store stays empty.
        val refreshedAgain = owner.refreshSingleFlight(staleAccessToken = "acc-2") { currentRefresh ->
            assertEquals("ref-mem-2", currentRefresh)
            "acc-3" to "ref-mem-3"
        }
        assertEquals("acc-3", refreshedAgain)
        assertNull(store.read())
    }
}
