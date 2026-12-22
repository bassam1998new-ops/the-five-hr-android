package space.thefive.hr.feature.home

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import space.thefive.hr.core.auth.AuthTokenOwner
import space.thefive.hr.core.auth.InMemoryRefreshTokenStore
import space.thefive.hr.core.network.ApiV1Client

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {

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
    fun loadHomeTransitionsToLoadedWithRealCounts() = runTest(testDispatcher) {
        val client = buildClient {
            respond(
                content = """
                    {
                      "ok": true,
                      "data": {
                        "todayAttendance": { "status": "Present", "checkInTime": "08:55" },
                        "weekSummary": { "daysPresent": 4, "daysExpected": 5, "totalMinutes": 1920 },
                        "pendingApprovalsCount": 3,
                        "unreadNotificationsCount": 2,
                        "recentActivity": [{ "id": "1", "title": "Leave approved", "status": "approved" }],
                        "viewer": { "displayName": "Omar" }
                      }
                    }
                """.trimIndent(),
                status = HttpStatusCode.OK,
                headers = jsonHeaders(),
            )
        }
        val vm = HomeViewModel(client)

        assertTrue(vm.uiState.value is HomeUiState.Loading)
        vm.loadHome()
        advanceUntilIdle()

        val state = vm.uiState.value
        assertTrue(state is HomeUiState.Loaded)
        val data = (state as HomeUiState.Loaded).data
        assertEquals(3, data.pendingApprovalsCount)
        assertEquals(2, data.unreadNotificationsCount)
        assertEquals("Omar", data.viewer?.displayName)
        client.close()
    }

    @Test
    fun loadHomeReturnsEmptyWhenPayloadHasNoActivityOrCounts() = runTest(testDispatcher) {
        val client = buildClient {
            respond(
                content = """{"ok":true,"data":{"pendingApprovalsCount":0,"unreadNotificationsCount":0,"recentActivity":[],"viewer":{"displayName":"Sara"}}}""",
                status = HttpStatusCode.OK,
                headers = jsonHeaders(),
            )
        }
        val vm = HomeViewModel(client)

        vm.loadHome()
        advanceUntilIdle()

        val state = vm.uiState.value
        assertTrue(state is HomeUiState.Empty)
        assertEquals("Sara", (state as HomeUiState.Empty).displayName)
        client.close()
    }

    @Test
    fun loadHomeShowsErrorAndRecoversOnRetry() = runTest(testDispatcher) {
        var fail = true
        val client = buildClient {
            if (fail) {
                respond(
                    content = """{"ok":false,"error":{"code":"server_error","message":"Temporary issue"}}""",
                    status = HttpStatusCode.InternalServerError,
                    headers = jsonHeaders(),
                )
            } else {
                respond(
                    content = """{"ok":true,"data":{"pendingApprovalsCount":1,"unreadNotificationsCount":0,"recentActivity":[]}}""",
                    status = HttpStatusCode.OK,
                    headers = jsonHeaders(),
                )
            }
        }
        val vm = HomeViewModel(client)

        vm.loadHome()
        advanceUntilIdle()
        assertTrue(vm.uiState.value is HomeUiState.Error)

        fail = false
        vm.loadHome()
        advanceUntilIdle()
        val state = vm.uiState.value
        assertTrue(state is HomeUiState.Loaded)
        assertEquals(1, (state as HomeUiState.Loaded).data.pendingApprovalsCount)
        client.close()
    }
}
