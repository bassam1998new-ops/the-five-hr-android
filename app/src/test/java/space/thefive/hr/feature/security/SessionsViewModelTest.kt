package space.thefive.hr.feature.security

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import space.thefive.hr.core.auth.AuthTokenOwner
import space.thefive.hr.core.auth.InMemoryRefreshTokenStore
import space.thefive.hr.core.network.ApiV1Client

@OptIn(ExperimentalCoroutinesApi::class)
class SessionsViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun jsonHeaders() =
        headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())

    private fun buildClient(
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
    ): ApiV1Client {
        val engine = MockEngine(
            MockEngineConfig().apply {
                dispatcher = testDispatcher
                addHandler(handler)
            },
        )
        return ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = AuthTokenOwner(InMemoryRefreshTokenStore()),
            languageProvider = { "en" },
            engine = engine,
        )
    }

    @Test
    fun revokeOtherSessionSucceedsAndCurrentSessionIsIgnored() = runTest(testDispatcher) {
        val deletedPaths = mutableListOf<String>()
        val client = buildClient { request ->
            when {
                request.method == HttpMethod.Get && request.url.encodedPath == "/v1/account/sessions" -> respond(
                    content = """
                        {
                          "ok": true,
                          "data": {
                            "sessions": [
                              { "id": "curr-1", "current": true, "userAgent": "Pixel 8" },
                              { "id": "other-2", "current": false, "userAgent": "Chrome Desktop" }
                            ]
                          }
                        }
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = jsonHeaders(),
                )
                request.method == HttpMethod.Delete -> {
                    deletedPaths.add(request.url.encodedPath)
                    respond(
                        content = """{"ok":true,"data":{"revoked":true,"sessionId":"other-2"}}""",
                        status = HttpStatusCode.OK,
                        headers = jsonHeaders(),
                    )
                }
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }
        val vm = SessionsViewModel(client)

        vm.loadSessions()
        advanceUntilIdle()
        assertEquals(2, vm.uiState.value.sessions.size)

        // Attempting to revoke the current session must be ignored
        vm.revokeSession("curr-1")
        advanceUntilIdle()
        assertTrue(deletedPaths.isEmpty())
        assertEquals(2, vm.uiState.value.sessions.size)

        // Revoking another device succeeds
        vm.revokeSession("other-2")
        advanceUntilIdle()
        assertEquals(listOf("/v1/account/sessions/other-2"), deletedPaths)
        assertEquals(listOf("curr-1"), vm.uiState.value.sessions.map { it.id })
        client.close()
    }

    @Test
    fun signOutAllOtherSessionsKeepsOnlyCurrentDevice() = runTest(testDispatcher) {
        val client = buildClient { request ->
            when {
                request.method == HttpMethod.Get -> respond(
                    content = """
                        {
                          "ok": true,
                          "data": {
                            "sessions": [
                              { "id": "curr-1", "current": true, "userAgent": "Pixel 8" },
                              { "id": "other-2", "current": false, "userAgent": "iPad" },
                              { "id": "other-3", "current": false, "userAgent": "MacBook" }
                            ]
                          }
                        }
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = jsonHeaders(),
                )
                request.method == HttpMethod.Post && request.url.encodedPath == "/v1/account/sessions/sign-out-all" -> respond(
                    content = """{"ok":true,"data":{"signedOutCount":2,"keptCurrent":true}}""",
                    status = HttpStatusCode.OK,
                    headers = jsonHeaders(),
                )
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }
        val vm = SessionsViewModel(client)

        vm.loadSessions()
        advanceUntilIdle()

        vm.requestSignOutAllConfirmation()
        assertTrue(vm.uiState.value.showSignOutAllConfirm)

        vm.signOutAllOtherSessions(idempotencyKey = "idem-all-1")
        advanceUntilIdle()

        assertFalse(vm.uiState.value.showSignOutAllConfirm)
        assertEquals(2, vm.uiState.value.lastRevokedCount)
        assertEquals(listOf("curr-1"), vm.uiState.value.sessions.map { it.id })
        client.close()
    }
}
