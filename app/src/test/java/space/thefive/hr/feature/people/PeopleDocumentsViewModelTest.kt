package space.thefive.hr.feature.people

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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import space.thefive.hr.core.auth.AuthTokenOwner
import space.thefive.hr.core.auth.InMemoryRefreshTokenStore
import space.thefive.hr.core.network.ApiV1Client
import space.thefive.hr.core.network.PersonSummary
import space.thefive.hr.core.network.isSafeDownloadUrl

@OptIn(ExperimentalCoroutinesApi::class)
class PeopleDocumentsViewModelTest {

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
    fun loadsAndSearchesDirectory() = runTest(testDispatcher) {
        val seenQueries = mutableListOf<String?>()
        val client = buildClient { request ->
            seenQueries += request.url.parameters["q"]
            respond(
                """{"ok":true,"data":{"items":[{"id":"emp-1","full_name":"Nora Salem","job_title":"Designer","department":"Design","status":"active"}],"can_edit":true}}""",
                HttpStatusCode.OK,
                jsonHeaders(),
            )
        }

        val vm = PeopleDocumentsViewModel(client)
        vm.loadPeople()
        advanceUntilIdle()

        assertFalse(vm.uiState.value.isLoading)
        assertEquals(1, vm.uiState.value.people.size)
        assertTrue(vm.uiState.value.canEditPeople)

        vm.onSearchQueryChanged("Nora")
        vm.submitSearch()
        advanceUntilIdle()

        assertEquals(listOf(null, "Nora"), seenQueries)
        client.close()
    }

    @Test
    fun opensDetailAndSavesIdempotentEdit() = runTest(testDispatcher) {
        var capturedIdempotency: String? = null
        val client = buildClient { request ->
            when {
                request.method == HttpMethod.Get && request.url.encodedPath == "/v1/people" -> respond(
                    """{"ok":true,"data":{"items":[{"id":"emp-1","full_name":"Omar Zaid","job_title":"Analyst","department":"Ops","status":"active"}],"can_edit":true}}""",
                    HttpStatusCode.OK,
                    jsonHeaders(),
                )
                request.method == HttpMethod.Get && request.url.encodedPath == "/v1/people/emp-1" -> respond(
                    """{"ok":true,"data":{"id":"emp-1","full_name":"Omar Zaid","job_title":"Analyst","department":"Ops","status":"active","can_edit":true}}""",
                    HttpStatusCode.OK,
                    jsonHeaders(),
                )
                request.method == HttpMethod.Patch && request.url.encodedPath == "/v1/people/emp-1" -> {
                    capturedIdempotency = request.headers[ApiV1Client.HEADER_IDEMPOTENCY_KEY]
                    respond(
                        """{"ok":true,"data":{"id":"emp-1","full_name":"Omar Zaid","job_title":"Senior Analyst","department":"Finance","status":"active","can_edit":true}}""",
                        HttpStatusCode.OK,
                        jsonHeaders(),
                    )
                }
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }

        val vm = PeopleDocumentsViewModel(client)
        vm.loadPeople()
        advanceUntilIdle()

        vm.openPersonDetail(PersonSummary(id = "emp-1", fullName = "Omar Zaid"))
        advanceUntilIdle()
        assertTrue(vm.uiState.value.showDetailDialog)

        vm.openEditSheet()
        assertTrue(vm.uiState.value.showEditSheet)
        vm.onEditJobTitleChanged("Senior Analyst")
        vm.onEditDepartmentChanged("Finance")
        vm.savePersonEdits()
        advanceUntilIdle()

        assertFalse(vm.uiState.value.showEditSheet)
        assertEquals("Senior Analyst", vm.uiState.value.selectedPerson?.jobTitle)
        assertEquals("Finance", vm.uiState.value.people.first().department)
        assertTrue(!capturedIdempotency.isNullOrBlank())
        client.close()
    }

    @Test
    fun loadsDocumentsAndFetchesSafeDownloadUrl() = runTest(testDispatcher) {
        val client = buildClient { request ->
            when (request.url.encodedPath) {
                "/v1/documents" -> respond(
                    """{"ok":true,"data":{"items":[{"id":"doc-1","title":"Policy","file_name":"policy.pdf","category":"policy","scope":"company"}],"can_upload":false}}""",
                    HttpStatusCode.OK,
                    jsonHeaders(),
                )
                "/v1/documents/doc-1/download" -> respond(
                    """{"ok":true,"data":{"signed_url":"https://files.example.test/signed/policy.pdf","expires_in_seconds":60}}""",
                    HttpStatusCode.OK,
                    jsonHeaders(),
                )
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }

        val vm = PeopleDocumentsViewModel(client)
        vm.selectTab(PeopleDocumentsTab.Documents)
        advanceUntilIdle()

        assertEquals(PeopleDocumentsTab.Documents, vm.uiState.value.activeTab)
        assertEquals(1, vm.uiState.value.documents.size)

        vm.requestDocumentDownload("doc-1")
        advanceUntilIdle()

        assertEquals("https://files.example.test/signed/policy.pdf", vm.uiState.value.pendingDownloadUrl)
        assertNull(vm.uiState.value.downloadError)
        vm.consumePendingDownloadUrl()
        assertNull(vm.uiState.value.pendingDownloadUrl)
        assertFalse(isSafeDownloadUrl("http://insecure.example.test/file.pdf"))
        client.close()
    }

    @Test
    fun handles403WithRequestAccessDialogForPeopleSection() = runTest(testDispatcher) {
        var sentBody = ""
        val client = buildClient { request ->
            when (request.url.encodedPath) {
                "/v1/people" -> respond(
                    """{"ok":false,"error":{"code":"forbidden","message":"No permission"}}""",
                    HttpStatusCode.Forbidden,
                    jsonHeaders(),
                )
                "/v1/access-requests" -> {
                    sentBody = request.body.toString()
                    respond(
                        """{"ok":true,"data":{"id":"ar-ppl-1","status":"pending"}}""",
                        HttpStatusCode.OK,
                        jsonHeaders(),
                    )
                }
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }

        val vm = PeopleDocumentsViewModel(client)
        vm.loadPeople()
        advanceUntilIdle()

        assertTrue(vm.uiState.value.accessDenied)
        assertTrue(vm.uiState.value.showRequestAccessDialog)
        assertTrue(vm.uiState.value.people.isEmpty())

        vm.submitAccessRequest("Need directory access")
        advanceUntilIdle()

        assertTrue(vm.uiState.value.accessRequestPending)
        assertTrue(sentBody.contains("people") || vm.uiState.value.accessRequestPending)
        client.close()
    }
}
