package space.thefive.hr.feature.company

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
import io.ktor.http.content.OutgoingContent
import io.ktor.http.content.TextContent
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import space.thefive.hr.core.auth.AuthTokenOwner
import space.thefive.hr.core.auth.InMemoryRefreshTokenStore
import space.thefive.hr.core.network.ApiV1Client
import space.thefive.hr.core.ui.UndoClass
import space.thefive.hr.core.ui.UndoController

@OptIn(ExperimentalCoroutinesApi::class)
class CompanyViewModelTest {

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

    private fun readBodyText(body: OutgoingContent): String = when (body) {
        is OutgoingContent.ByteArrayContent -> body.bytes().decodeToString()
        is TextContent -> body.text
        else -> body.toString()
    }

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
            retryDelayMillis = 0L,
        )
    }

    private val sampleSettingsJson = """
        {
          "ok": true,
          "data": {
            "company_name": "The Five HR Co",
            "country": "EG",
            "timezone": "Africa/Cairo",
            "workweek_days": ["Sun", "Mon", "Tue", "Wed", "Thu"],
            "push_approvals_enabled": true,
            "push_payroll_enabled": true,
            "push_announcements_enabled": false,
            "version": 3,
            "grantor_count": 2
          }
        }
    """.trimIndent()

    private val sampleTasksJson = """
        {
          "ok": true,
          "data": {
            "tasks": [
              {"id": "t-1", "title": "Update Ramadan schedule", "assignee_name": "Nadia", "dueLocalDate": "2027-01-10", "doneAt": null, "priority": "high"}
            ]
          }
        }
    """.trimIndent()

    private val sampleEventsJson = """
        {
          "ok": true,
          "data": {
            "events": [
              {"id": "ev-1", "title": "New Year Holiday", "startsAt": "2027-01-01T00:00:00Z", "kind": "holiday"}
            ]
          }
        }
    """.trimIndent()

    private val sampleProjectsJson = """
        {
          "ok": true,
          "data": {
            "projects": [
              {"id": "op-1", "name": "Mobile Rebuild", "description": "Q4", "status": "active"}
            ]
          }
        }
    """.trimIndent()

    private val sampleFinanceJson = """
        {
          "ok": true,
          "data": {
            "period": "2026-12",
            "totals": [
              {"currency": "SAR", "payslips": 5, "netTotalMinor": 500000}
            ]
          }
        }
    """.trimIndent()

    @Test
    fun loadsHubAndRollsBackOptimisticNotificationToggleOn409Conflict() = runTest(testDispatcher) {
        var patchCount = 0
        val capturedBodies = mutableListOf<String>()
        val client = buildClient { request ->
            when {
                request.method == HttpMethod.Get && request.url.encodedPath == "/v1/company/settings" -> respond(
                    sampleSettingsJson,
                    HttpStatusCode.OK,
                    jsonHeaders(),
                )
                request.method == HttpMethod.Get && request.url.encodedPath == "/v1/tasks" -> respond(
                    sampleTasksJson,
                    HttpStatusCode.OK,
                    jsonHeaders(),
                )
                request.method == HttpMethod.Get && request.url.encodedPath == "/v1/calendar/events" -> respond(
                    sampleEventsJson,
                    HttpStatusCode.OK,
                    jsonHeaders(),
                )
                request.method == HttpMethod.Get && request.url.encodedPath == "/v1/projects" -> respond(
                    sampleProjectsJson,
                    HttpStatusCode.OK,
                    jsonHeaders(),
                )
                request.method == HttpMethod.Get && request.url.encodedPath == "/v1/finance/summary" -> respond(
                    sampleFinanceJson,
                    HttpStatusCode.OK,
                    jsonHeaders(),
                )
                request.method == HttpMethod.Patch && request.url.encodedPath == "/v1/company/preferences" -> {
                    patchCount += 1
                    capturedBodies += readBodyText(request.body)
                    if (patchCount == 1) {
                        respond(
                            """{"ok":false,"error":{"code":"conflict","message":"Version mismatch"}}""",
                            HttpStatusCode.Conflict,
                            jsonHeaders(),
                        )
                    } else {
                        respond(
                            """{"ok":true,"data":{"company_name":"The Five HR Co","push_approvals_enabled":false,"push_payroll_enabled":true,"push_announcements_enabled":false,"version":4}}""",
                            HttpStatusCode.OK,
                            jsonHeaders(),
                        )
                    }
                }
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }

        val vm = CompanyViewModel(client, UndoController())
        vm.loadHub()
        advanceUntilIdle()

        assertFalse(vm.uiState.value.isLoading)
        assertEquals("The Five HR Co", vm.uiState.value.settings?.companyName)
        assertTrue(vm.uiState.value.settings?.pushApprovalsEnabled == true)
        assertEquals(2, vm.uiState.value.operations.size)

        // Category filtering on Operations tab
        vm.selectTab(CompanySectionTab.Operations)
        vm.selectOperationsCategory("finance")
        assertEquals(listOf("finance-2026-12-SAR"), vm.uiState.value.filteredOperations.map { it.id })

        // First toggle gets 409 Conflict -> rolls back to true and sets conflict error marker
        vm.selectTab(CompanySectionTab.Settings)
        vm.togglePushApprovals(false)
        advanceUntilIdle()

        assertTrue(vm.uiState.value.settings?.pushApprovalsEnabled == true)
        assertEquals(CompanyUiState.ERROR_CONFLICT, vm.uiState.value.actionErrorMessage)
        assertTrue(capturedBodies.first().contains("3"))

        // Second toggle succeeds
        vm.togglePushApprovals(false)
        advanceUntilIdle()
        assertFalse(vm.uiState.value.settings?.pushApprovalsEnabled ?: true)
        assertEquals(4, vm.uiState.value.settings?.version)
        assertNull(vm.uiState.value.actionErrorMessage)
        client.close()
    }

    @Test
    fun taskStatusToggleSendsIdempotencyKeyAndServerCompensatingUndoReverts() = runTest(testDispatcher) {
        val capturedStatuses = mutableListOf<String>()
        val capturedIdempotency = mutableListOf<String?>()
        val client = buildClient { request ->
            when {
                request.method == HttpMethod.Get && request.url.encodedPath == "/v1/company/settings" -> respond(
                    sampleSettingsJson,
                    HttpStatusCode.OK,
                    jsonHeaders(),
                )
                request.method == HttpMethod.Get && request.url.encodedPath == "/v1/tasks" -> respond(
                    sampleTasksJson,
                    HttpStatusCode.OK,
                    jsonHeaders(),
                )
                request.method == HttpMethod.Patch && request.url.encodedPath == "/v1/tasks/t-1" -> {
                    val body = readBodyText(request.body)
                    capturedStatuses += body
                    capturedIdempotency += request.headers[ApiV1Client.HEADER_IDEMPOTENCY_KEY]
                    val doneAt = if (body.contains("\"done\":true")) "\"2026-12-28T10:00:00Z\"" else "null"
                    respond(
                        """{"ok":true,"data":{"id":"t-1","title":"Update Ramadan schedule","doneAt":$doneAt,"priority":"high"}}""",
                        HttpStatusCode.OK,
                        jsonHeaders(),
                    )
                }
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }

        val undoController = UndoController()
        val vm = CompanyViewModel(client, undoController)
        vm.loadHub()
        advanceUntilIdle()

        val task = vm.uiState.value.tasks.first()
        vm.toggleTaskStatus(task, savedMessage = "Task updated", idempotencyKey = "idem-task-1")
        advanceUntilIdle()

        assertEquals("done", vm.uiState.value.tasks.first().status)
        assertEquals("idem-task-1", capturedIdempotency.first())

        val toast = undoController.currentEvent.value!!
        assertEquals(UndoClass.SERVER_COMPENSATING, toast.undoClass)
        assertEquals("Task updated", toast.message)

        undoController.performUndo()
        advanceUntilIdle()

        assertEquals(2, capturedStatuses.size)
        assertTrue(capturedStatuses[1].contains("\"done\":false"))
        assertEquals("open", vm.uiState.value.tasks.first().status)
        client.close()
    }

    @Test
    fun workspaceSearchAndSupportTicketValidationAndSubmissionWork() = runTest(testDispatcher) {
        val capturedSupportIdempotency = mutableListOf<String?>()
        val capturedSupportBodies = mutableListOf<String>()
        val client = buildClient { request ->
            when {
                request.method == HttpMethod.Get && request.url.encodedPath == "/v1/company/settings" -> respond(
                    sampleSettingsJson,
                    HttpStatusCode.OK,
                    jsonHeaders(),
                )
                request.method == HttpMethod.Get && request.url.encodedPath == "/v1/search" -> respond(
                    """{"ok":true,"data":{"results":[{"id":"sr-1","kind":"asset","title":"MacBook Pro","subtitle":"Assigned to Nadia"}]}}""",
                    HttpStatusCode.OK,
                    jsonHeaders(),
                )
                request.method == HttpMethod.Post && request.url.encodedPath == "/v1/support/tickets" -> {
                    capturedSupportIdempotency += request.headers[ApiV1Client.HEADER_IDEMPOTENCY_KEY]
                    capturedSupportBodies += readBodyText(request.body)
                    respond(
                        """{"ok":true,"data":{"id":"sup-9","status":"ok"}}""",
                        HttpStatusCode.OK,
                        jsonHeaders(),
                    )
                }
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }

        val undoController = UndoController()
        val vm = CompanyViewModel(client, undoController)
        vm.loadHub()
        advanceUntilIdle()

        // Search
        vm.onSearchQueryChanged("MacBook")
        vm.submitSearch()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.hasSearched)
        assertEquals(1, vm.uiState.value.searchResults.size)
        assertEquals("MacBook Pro", vm.uiState.value.searchResults.first().title)

        // Support validation
        vm.submitSupportTicket()
        assertEquals(CompanyUiState.VALIDATION_SUBJECT_REQUIRED, vm.uiState.value.supportValidationError)

        vm.onSupportSubjectChanged("Export issue")
        vm.submitSupportTicket()
        assertEquals(CompanyUiState.VALIDATION_MESSAGE_REQUIRED, vm.uiState.value.supportValidationError)

        // Support submit
        vm.onSupportMessageChanged("Cannot download December summary")
        vm.submitSupportTicket(savedMessage = "Support sent", idempotencyKey = "idem-sup-1")
        advanceUntilIdle()

        assertTrue(vm.uiState.value.supportSubmitted)
        assertEquals("", vm.uiState.value.supportSubject)
        assertEquals("", vm.uiState.value.supportMessage)
        assertEquals("idem-sup-1", capturedSupportIdempotency.first())
        assertTrue(capturedSupportBodies.first().contains("Export issue"))

        val toast = undoController.currentEvent.value!!
        assertEquals(UndoClass.IRREVERSIBLE, toast.undoClass)
        assertEquals("Support sent", toast.message)
        client.close()
    }

    @Test
    fun loadHub403OpensRequestAccessDialogAndSubmitsForCompanySection() = runTest(testDispatcher) {
        var capturedBody: String? = null
        val client = buildClient { request ->
            when {
                request.method == HttpMethod.Get && request.url.encodedPath == "/v1/company/settings" -> respond(
                    """{"ok":false,"error":{"code":"forbidden","message":"Forbidden"}}""",
                    HttpStatusCode.Forbidden,
                    jsonHeaders(),
                )
                request.method == HttpMethod.Post && request.url.encodedPath == "/v1/access-requests" -> {
                    capturedBody = readBodyText(request.body)
                    respond(
                        """{"ok":true,"data":{"id":"req-cmp-1","status":"pending"}}""",
                        HttpStatusCode.OK,
                        jsonHeaders(),
                    )
                }
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }

        val vm = CompanyViewModel(client)
        vm.loadHub()
        advanceUntilIdle()

        assertFalse(vm.uiState.value.isLoading)
        assertTrue(vm.uiState.value.isDenied)
        assertTrue(vm.uiState.value.showRequestAccessDialog)

        vm.submitAccessRequest("Need company settings access")
        advanceUntilIdle()

        assertTrue(vm.uiState.value.accessRequestPending)
        assertTrue(capturedBody?.contains(CompanyViewModel.SECTION_KEY_COMPANY) == true)
        client.close()
    }
}
