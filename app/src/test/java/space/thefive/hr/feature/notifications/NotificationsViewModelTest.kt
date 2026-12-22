package space.thefive.hr.feature.notifications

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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import space.thefive.hr.core.auth.AuthTokenOwner
import space.thefive.hr.core.auth.InMemoryRefreshTokenStore
import space.thefive.hr.core.network.ApiV1Client
import space.thefive.hr.core.push.PushTarget
import space.thefive.hr.core.ui.UndoClass
import space.thefive.hr.core.ui.UndoController

@OptIn(ExperimentalCoroutinesApi::class)
class NotificationsViewModelTest {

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
    fun filtersBetweenAllAndUnread() = runTest(testDispatcher) {
        val requestedFilters = mutableListOf<String?>()
        val client = buildClient { request ->
            val filter = request.url.parameters["filter"]
            requestedFilters.add(filter)
            if (filter == "unread") {
                respond(
                    content = """
                        {
                          "ok": true,
                          "data": {
                            "items": [
                              { "id": "n-1", "type": "approval", "title": "Leave approval", "body": "Pending" }
                            ],
                            "unreadCount": 1
                          }
                        }
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = jsonHeaders(),
                )
            } else {
                respond(
                    content = """
                        {
                          "ok": true,
                          "data": {
                            "items": [
                              { "id": "n-1", "type": "approval", "title": "Leave approval", "body": "Pending" },
                              { "id": "n-2", "type": "attendance", "title": "Checked in", "body": "09:00", "readAt": "2026-12-22T09:00:00Z" }
                            ],
                            "unreadCount": 1
                          }
                        }
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = jsonHeaders(),
                )
            }
        }

        val vm = NotificationsViewModel(client)
        vm.loadNotifications(NotificationsFilter.ALL)
        advanceUntilIdle()
        assertEquals(2, vm.uiState.value.items.size)
        assertEquals(1, vm.uiState.value.unreadCount)

        vm.selectFilter(NotificationsFilter.UNREAD)
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.items.size)
        assertEquals(NotificationsFilter.UNREAD, vm.uiState.value.filter)
        assertEquals(listOf("all", "unread"), requestedFilters)
        client.close()
    }

    @Test
    fun markOneReadDecrementsUnreadAndRoutesTarget() = runTest(testDispatcher) {
        val client = buildClient { request ->
            when {
                request.method == HttpMethod.Get -> respond(
                    content = """
                        {
                          "ok": true,
                          "data": {
                            "items": [
                              { "id": "n-1", "type": "leave", "title": "Leave update", "body": "Approved" },
                              { "id": "n-2", "type": "payslip", "title": "Payslip ready", "body": "December" }
                            ],
                            "unreadCount": 2
                          }
                        }
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = jsonHeaders(),
                )
                request.method == HttpMethod.Post && request.url.encodedPath == "/v1/notifications/read" -> respond(
                    content = """{"ok":true,"data":{"updatedCount":1,"unreadCount":1}}""",
                    status = HttpStatusCode.OK,
                    headers = jsonHeaders(),
                )
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }

        val vm = NotificationsViewModel(client)
        vm.loadNotifications()
        advanceUntilIdle()

        val targetItem = vm.uiState.value.items.first()
        vm.onNotificationClicked(targetItem, idempotencyKey = "idem-read-1")
        advanceUntilIdle()

        assertEquals(1, vm.uiState.value.unreadCount)
        assertTrue(!vm.uiState.value.items.first().isUnread)
        assertEquals(PushTarget.Legacy("leave"), vm.uiState.value.pendingTarget)

        vm.consumeTarget()
        assertNull(vm.uiState.value.pendingTarget)
        client.close()
    }

    @Test
    fun markAllReadEmitsServerCompensatingUndoToast() = runTest(testDispatcher) {
        val client = buildClient { request ->
            when {
                request.method == HttpMethod.Get -> respond(
                    content = """
                        {
                          "ok": true,
                          "data": {
                            "items": [
                              { "id": "n-1", "type": "notification", "title": "Welcome", "body": "Hello" }
                            ],
                            "unreadCount": 1
                          }
                        }
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = jsonHeaders(),
                )
                request.method == HttpMethod.Post && request.url.encodedPath == "/v1/notifications/read" -> respond(
                    content = """{"ok":true,"data":{"updatedCount":1,"unreadCount":0}}""",
                    status = HttpStatusCode.OK,
                    headers = jsonHeaders(),
                )
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }

        val undoController = UndoController()
        val vm = NotificationsViewModel(client, undoController)
        vm.loadNotifications()
        advanceUntilIdle()

        vm.markAllRead(toastMessage = "Marked all read", idempotencyKey = "idem-all-1")
        advanceUntilIdle()

        assertEquals(0, vm.uiState.value.unreadCount)
        val toast = undoController.currentEvent.value
        assertNotNull(toast)
        assertEquals(UndoClass.SERVER_COMPENSATING, toast?.undoClass)
        assertEquals("Marked all read", toast?.message)
        client.close()
    }

    @Test
    fun errorStateRecoversOnRetry() = runTest(testDispatcher) {
        var fail = true
        val client = buildClient {
            if (fail) {
                respond(
                    content = """{"ok":false,"error":{"code":"server_error","message":"Temporarily unavailable"}}""",
                    status = HttpStatusCode.InternalServerError,
                    headers = jsonHeaders(),
                )
            } else {
                respond(
                    content = """{"ok":true,"data":{"items":[],"unreadCount":0}}""",
                    status = HttpStatusCode.OK,
                    headers = jsonHeaders(),
                )
            }
        }

        val vm = NotificationsViewModel(client)
        vm.loadNotifications()
        advanceUntilIdle()
        assertNotNull(vm.uiState.value.errorMessage)

        fail = false
        vm.loadNotifications()
        advanceUntilIdle()
        assertNull(vm.uiState.value.errorMessage)
        assertTrue(vm.uiState.value.items.isEmpty())
        client.close()
    }
}
