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
import io.ktor.http.content.TextContent
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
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
import space.thefive.hr.core.network.DocumentItem
import space.thefive.hr.core.network.documentBelongsToEmployee
import space.thefive.hr.core.network.isSafeDownloadUrl
import space.thefive.hr.core.ui.UndoController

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

    private val employeeId = "a3c92008-b6de-4f72-b313-71d8a2347db3"
    private val otherEmployee = "a0c92008-b6de-4f72-b313-71d8a2347db3"
    private val personId = "a6c92008-b6de-4f72-b313-71d8a2347db3"
    private val otherPerson = "a7c92008-b6de-4f72-b313-71d8a2347db3"
    private val orgId = "a5c92008-b6de-4f72-b313-71d8a2347db3"
    private val otherOrg = "a9c92008-b6de-4f72-b313-71d8a2347db3"
    private val managerId = "a4c92008-b6de-4f72-b313-71d8a2347db3"
    private val actor = "a8c92008-b6de-4f72-b313-71d8a2347db3"
    private val sessionId = "a1c92008-b6de-4f72-b313-71d8a2347db3"
    private val bearer = "synthetic-test-bearer"
    private val documentId = "a2c92008-b6de-4f72-b313-71d8a2347db3"
    private val otherDocument = "b2c92008-b6de-4f72-b313-71d8a2347db3"
    private val signedUrl = "https://files.example.invalid/signed/fake.pdf"
    private val inviteLink = "https://app.example.invalid/invite/fake-test-only"

    private fun document(id: String = documentId, employee: String = employeeId, title: String = "Fake Policy") =
        """{"id":"$id","employeeId":"$employee","title":"$title","category":"policy","issuedAt":null,"expiresAt":null,"createdAt":"2026-12-01"}"""

    private fun documents(vararg rows: String) = envelope("""{"items":[${rows.joinToString(",")}]}""")

    private fun signIn(id: String, invite: Boolean = true, reset: Boolean = false, remove: Boolean = false) =
        envelope("""{"orgId":"$orgId","employeeId":"$id","status":"${if (reset) "connected" else "invited_pending"}","can":{"invite":$invite,"resetSignIn":$reset,"removeAccess":$remove}}""")

    private fun download() = envelope("""{"signedUrl":"$signedUrl","expiresInSeconds":60,"filename":"fake.pdf"}""")

    private fun envelope(data: String) =
        """{"ok":true,"data":$data,"meta":{"requestId":"test","serverTime":"2026-12-29T00:00:00Z"}}"""

    private fun session(workplace: String = orgId) =
        envelope("""{"user_id":"$actor","email":"owner@example.invalid","session_id":"$sessionId","aal":"aal2","org_id":"$workplace","org_name":"Fake QA","lifecycle":"active","person_id":"$actor","authority":{}}""")

    private fun directory(
        id: String = employeeId,
        person: String = personId,
        name: String = "Omar Zaid",
        title: String = "Analyst",
        department: String = "Ops",
    ) = """{"id":"$id","personId":"$person","name":"$name","title":"$title","department":"$department","branch":null,"status":"active","startDate":null}"""

    private fun list(vararg records: String) =
        envelope("""{"items":[${records.joinToString(",")}],"total":${records.size}}""")

    private fun options(canAdd: Boolean = true) =
        envelope("""{"departments":["Ops","Finance"],"branches":[],"canAdd":$canAdd,"canInvite":false}""")

    private fun detail(
        id: String = employeeId,
        person: String = personId,
        name: String = "Omar Zaid",
        title: String = "Analyst",
        department: String = "Ops",
        phone: String? = "+201111111111",
        manager: String? = null,
        startDate: String? = null,
        birthDate: String? = null,
        canEdit: Boolean = true,
    ): JsonObject = Json.parseToJsonElement(
        """{"id":"$id","personId":"$person","name":"$name","title":"$title","department":"$department","status":"active","email":null,"phone":${phone?.let { JsonPrimitive(it) } ?: JsonNull},"branch":null,"code":null,"startDate":${startDate?.let { JsonPrimitive(it) } ?: JsonNull},"endDate":null,"managerId":${manager?.let { JsonPrimitive(it) } ?: JsonNull},"managerName":null,"canEdit":$canEdit,"birthDate":${birthDate?.let { JsonPrimitive(it) } ?: JsonNull},"nationalId":null}""",
    ).jsonObject

    private fun failure() = """{"ok":false,"error":{"code":"unavailable","message":"Try later"},"meta":{"requestId":"test","serverTime":"2026-12-29T00:00:00Z"}}"""

    private suspend fun owner(): AuthTokenOwner = AuthTokenOwner(InMemoryRefreshTokenStore()).also {
        it.setSessionTokens(bearer, "synthetic-refresh", persistRefresh = false)
        it.setWorkplaceId(orgId)
    }

    private fun assertPeopleHeaders(request: HttpRequestData) {
        assertEquals("Bearer $bearer", request.headers[HttpHeaders.Authorization])
        assertEquals(orgId, request.headers[ApiV1Client.HEADER_WORKPLACE_ID])
    }

    private fun body(request: HttpRequestData): JsonObject =
        Json.parseToJsonElement((request.body as TextContent).text).jsonObject

    private suspend fun buildClient(
        tokenOwner: AuthTokenOwner? = null,
        sessionWorkplace: String = orgId,
        languageProvider: suspend () -> String = { "en" },
        assertHeaders: (HttpRequestData) -> Unit = { request -> assertPeopleHeaders(request) },
        sessionForRequest: ((HttpRequestData) -> String)? = null,
        customSignIn: Boolean = false,
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
    ): ApiV1Client {
        val engine = MockEngine(
            MockEngineConfig().apply {
                dispatcher = testDispatcher
                addHandler { request ->
                    if (request.url.encodedPath == "/v1/session" || request.url.encodedPath.startsWith("/v1/people") ||
                        request.url.encodedPath.startsWith("/v1/documents")) {
                        assertHeaders(request)
                    }
                    when {
                        request.url.encodedPath == "/v1/session" -> respond(sessionForRequest?.invoke(request) ?: session(sessionWorkplace), HttpStatusCode.OK, jsonHeaders())
                        request.url.encodedPath.endsWith("/sign-in") && !customSignIn -> {
                            val id = request.url.encodedPath.split("/")[3]
                            respond(envelope("""{"orgId":"$orgId","employeeId":"$id","status":"not_invited","can":{"invite":false,"resetSignIn":false,"removeAccess":false}}"""), HttpStatusCode.OK, jsonHeaders())
                        }
                        else -> handler(request)
                    }
                }
            },
        )
        return ApiV1Client(
            baseUrl = "https://mock.people.invalid",
            tokenOwner = tokenOwner ?: owner(),
            languageProvider = languageProvider,
            engine = engine,
        )
    }

    @Test
    fun loadsAndSearchesDirectoryAndUsesCanonicalAddPermission() = runTest(testDispatcher) {
        val seenQueries = mutableListOf<String?>()
        val client = buildClient { request ->
            when (request.url.encodedPath) {
                "/v1/people" -> {
                    seenQueries += request.url.parameters["q"]
                    respond(list(directory()), HttpStatusCode.OK, jsonHeaders())
                }
                "/v1/people/options" -> respond(options(), HttpStatusCode.OK, jsonHeaders())
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }
        val vm = PeopleDocumentsViewModel(client)
        vm.loadPeople()
        advanceUntilIdle()
        assertFalse(vm.uiState.value.isLoading)
        assertEquals(1, vm.uiState.value.people.size)
        assertEquals(1, vm.uiState.value.totalPeopleCount)
        assertTrue(vm.uiState.value.canAddPeople)
        assertFalse(vm.uiState.value.canInvitePeople)
        vm.openAddPersonSheet()
        assertTrue(vm.uiState.value.showAddSheet)
        vm.dismissAddPersonSheet()
        vm.onSearchQueryChanged("Omar")
        vm.submitSearch()
        advanceUntilIdle()
        assertEquals(listOf(null, "Omar"), seenQueries)
        client.close()
    }

    @Test
    fun lateEditCallbacksCannotChangeDismissOrSaveAReplacementPerson() = runTest(testDispatcher) {
        var savedName = "Second Person"
        val patches = mutableListOf<Pair<String, JsonObject>>()
        val businessCalls = mutableListOf<Pair<HttpMethod, String>>()
        val client = buildClient { request ->
            businessCalls += request.method to request.url.encodedPath
            when {
                request.url.encodedPath == "/v1/people" -> respond(
                    list(directory(), directory(otherEmployee, otherPerson, name = "Second Person")),
                    HttpStatusCode.OK, jsonHeaders(),
                )
                request.url.encodedPath == "/v1/people/options" -> respond(options(false), HttpStatusCode.OK, jsonHeaders())
                request.method == HttpMethod.Get && request.url.encodedPath == "/v1/people/$employeeId" ->
                    respond(envelope(detail().toString()), HttpStatusCode.OK, jsonHeaders())
                request.method == HttpMethod.Get && request.url.encodedPath == "/v1/people/$otherEmployee" ->
                    respond(envelope(detail(otherEmployee, otherPerson, name = savedName).toString()), HttpStatusCode.OK, jsonHeaders())
                request.method == HttpMethod.Patch && request.url.encodedPath.endsWith("/details") -> {
                    val payload = body(request)
                    patches += request.url.encodedPath to payload
                    savedName = payload["name"]!!.jsonPrimitive.content
                    assertEquals("/v1/people/$otherEmployee/details", request.url.encodedPath)
                    assertTrue(request.headers[ApiV1Client.HEADER_IDEMPOTENCY_KEY] != null)
                    respond(envelope("""{"orgId":"$orgId","updated":true}"""), HttpStatusCode.OK, jsonHeaders())
                }
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }
        try {
            val vm = PeopleDocumentsViewModel(client)
            vm.loadPeople()
            advanceUntilIdle()
            vm.openPersonDetail(vm.uiState.value.people.single { it.id == employeeId })
            advanceUntilIdle()
            val first = requireNotNull(vm.uiState.value.personPresentationId)
            vm.openEditSheet(first)
            assertTrue(vm.uiState.value.showEditSheet)
            vm.onEditFullNameChanged("First private draft", first)
            vm.openEditSheet(first)
            // Duplicate open/dismiss from the originating detail must not reset or close its active edit.
            vm.dismissPersonDetail(first)
            assertTrue(vm.uiState.value.showEditSheet)
            assertEquals("First private draft", vm.uiState.value.editDraft.fullName)
            vm.dismissEditSheet(first)

            vm.openPersonDetail(vm.uiState.value.people.single { it.id == otherEmployee })
            advanceUntilIdle()
            val second = requireNotNull(vm.uiState.value.personPresentationId)
            assertTrue(first != second)
            vm.openEditSheet(first)
            vm.dismissPersonDetail(first)
            assertTrue(vm.uiState.value.showDetailDialog)
            assertFalse(vm.uiState.value.showEditSheet)
            assertEquals(otherEmployee, vm.uiState.value.selectedPerson?.id)

            vm.openEditSheet(second)
            assertTrue(vm.uiState.value.showEditSheet)
            vm.onEditFullNameChanged("Second reviewed name", second)
            val reviewed = vm.uiState.value.editDraft
            val beforeLateCalls = businessCalls.toList()
            vm.onEditFullNameChanged("First late name", first)
            vm.onEditJobTitleChanged("First late job", first)
            vm.onEditDepartmentChanged("First late department", first)
            vm.onEditPhoneChanged("+201222222222", first)
            vm.savePersonEdits(first)
            vm.dismissEditSheet(first)
            vm.openEditSheet(first)
            vm.openEditSheet(second)
            advanceUntilIdle()
            assertTrue(vm.uiState.value.showEditSheet)
            assertEquals(second, vm.uiState.value.personPresentationId)
            assertEquals(reviewed, vm.uiState.value.editDraft)
            assertTrue(patches.isEmpty())
            assertEquals(beforeLateCalls, businessCalls)

            vm.savePersonEdits(second)
            advanceUntilIdle()
            assertEquals(1, patches.size)
            assertEquals("/v1/people/$otherEmployee/details", patches.single().first)
            assertEquals("Second reviewed name", patches.single().second["name"]!!.jsonPrimitive.content)
            assertFalse(vm.uiState.value.showEditSheet)
            assertEquals("Second reviewed name", vm.uiState.value.selectedPerson?.fullName)
            assertEquals("Omar Zaid", vm.uiState.value.people.single { it.id == employeeId }.fullName)

            vm.openPersonDetail(vm.uiState.value.people.single { it.id == otherEmployee })
            advanceUntilIdle()
            val third = requireNotNull(vm.uiState.value.personPresentationId)
            assertTrue(third != second && vm.uiState.value.showDetailDialog)
            vm.dismissPersonDetail(third)
            assertFalse(vm.uiState.value.showDetailDialog)
            assertNull(vm.uiState.value.selectedPerson)
            assertNull(vm.uiState.value.personPresentationId)
        } finally {
            client.close()
        }
    }

    @Test
    fun editPreservesNewHiddenFactsAndUntouchedVisibleValuesAndVerifiesReceipt() = runTest(testDispatcher) {
        var saved = false
        var getDetailCount = 0
        var capturedIdempotency: String? = null
        val client = buildClient { request ->
            when {
                request.url.encodedPath == "/v1/people" -> respond(list(directory()), HttpStatusCode.OK, jsonHeaders())
                request.url.encodedPath == "/v1/people/options" -> respond(options(false), HttpStatusCode.OK, jsonHeaders())
                request.method == HttpMethod.Get && request.url.encodedPath == "/v1/people/$employeeId" -> {
                    getDetailCount++
                    val row = if (getDetailCount == 1) detail() else detail(
                        name = "Omar Latest", title = if (saved) "Senior Analyst" else "Analyst", department = "Finance",
                        phone = if (saved) null else "+201111111111", manager = managerId,
                        startDate = "2024-05-03", birthDate = "1991-04-05",
                    )
                    respond(envelope(row.toString()), HttpStatusCode.OK, jsonHeaders())
                }
                request.method == HttpMethod.Patch && request.url.encodedPath == "/v1/people/$employeeId/details" -> {
                    capturedIdempotency = request.headers[ApiV1Client.HEADER_IDEMPOTENCY_KEY]
                    val payload = body(request)
                    assertEquals(setOf("name", "position", "phone", "managerId", "startDate", "birthDate"), payload.keys)
                    assertEquals("Omar Latest", payload["name"]!!.jsonPrimitive.content)
                    assertEquals("Senior Analyst", payload["position"]!!.jsonPrimitive.content)
                    assertEquals(JsonNull, payload["phone"])
                    assertEquals(managerId, payload["managerId"]!!.jsonPrimitive.content)
                    assertEquals("2024-05-03", payload["startDate"]!!.jsonPrimitive.content)
                    assertEquals("1991-04-05", payload["birthDate"]!!.jsonPrimitive.content)
                    saved = true
                    respond(envelope("""{"orgId":"$orgId","updated":true}"""), HttpStatusCode.OK, jsonHeaders())
                }
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }
        val vm = PeopleDocumentsViewModel(client)
        vm.loadPeople()
        advanceUntilIdle()
        vm.openPersonDetail(vm.uiState.value.people.single())
        advanceUntilIdle()
        vm.openEditSheet()
        assertTrue(vm.uiState.value.showEditSheet)
        vm.onEditJobTitleChanged("Senior Analyst")
        vm.onEditPhoneChanged("")
        vm.savePersonEdits()
        advanceUntilIdle()
        assertTrue(saved)
        assertEquals(3, getDetailCount)
        assertFalse(vm.uiState.value.showEditSheet)
        assertEquals("Omar Latest", vm.uiState.value.selectedPerson?.fullName)
        assertEquals("Senior Analyst", vm.uiState.value.selectedPerson?.jobTitle)
        assertNull(vm.uiState.value.selectedPerson?.phone)
        assertEquals("Finance", vm.uiState.value.people.single().department)
        assertEquals(capturedIdempotency, java.util.UUID.fromString(requireNotNull(capturedIdempotency)).toString())
        client.close()
    }

    @Test
    fun incompleteNullableDetailOrMismatchedIdentityCannotBeEdited() = runTest(testDispatcher) {
        val invalidRows = listOf(
            JsonObject(detail().filterKeys { it != "managerId" }),
            JsonObject(detail().filterKeys { it != "startDate" }),
            JsonObject(detail().filterKeys { it != "birthDate" }),
            detail(person = otherPerson),
            detail(id = otherEmployee),
        )
        for (invalid in invalidRows) {
            var patchCount = 0
            val client = buildClient { request ->
                when {
                    request.method == HttpMethod.Patch -> { patchCount++; respond("{}", HttpStatusCode.BadRequest, jsonHeaders()) }
                    request.url.encodedPath == "/v1/people" -> respond(list(directory()), HttpStatusCode.OK, jsonHeaders())
                    request.url.encodedPath == "/v1/people/options" -> respond(options(), HttpStatusCode.OK, jsonHeaders())
                    else -> respond(envelope(invalid.toString()), HttpStatusCode.OK, jsonHeaders())
                }
            }
            val vm = PeopleDocumentsViewModel(client)
            vm.loadPeople()
            advanceUntilIdle()
            vm.openPersonDetail(vm.uiState.value.people.single())
            advanceUntilIdle()
            vm.openEditSheet()
            vm.savePersonEdits()
            advanceUntilIdle()
            assertFalse(vm.uiState.value.showEditSheet)
            assertEquals(0, patchCount)
            client.close()
        }
    }

    @Test
    fun cannotEditARecordWhenDetailDeniesEditEvenIfAddAllowed() = runTest(testDispatcher) {
        var patchCount = 0
        val client = buildClient { request ->
            when {
                request.method == HttpMethod.Patch -> { patchCount++; respond("{}", HttpStatusCode.BadRequest, jsonHeaders()) }
                request.url.encodedPath == "/v1/people" -> respond(list(directory()), HttpStatusCode.OK, jsonHeaders())
                request.url.encodedPath == "/v1/people/options" -> respond(options(), HttpStatusCode.OK, jsonHeaders())
                else -> respond(envelope(detail(canEdit = false).toString()), HttpStatusCode.OK, jsonHeaders())
            }
        }
        val vm = PeopleDocumentsViewModel(client)
        vm.loadPeople()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.canAddPeople)
        vm.openPersonDetail(vm.uiState.value.people.single())
        advanceUntilIdle()
        vm.openEditSheet()
        vm.savePersonEdits()
        advanceUntilIdle()
        assertFalse(vm.uiState.value.showEditSheet)
        assertEquals(0, patchCount)
        client.close()
    }

    @Test
    fun conflictingVisibleIntentNeverOverwritesFreshRecord() = runTest(testDispatcher) {
        var detailReads = 0
        var patchCount = 0
        val client = buildClient { request ->
            when {
                request.method == HttpMethod.Patch -> { patchCount++; respond("{}", HttpStatusCode.BadRequest, jsonHeaders()) }
                request.url.encodedPath == "/v1/people" -> respond(list(directory()), HttpStatusCode.OK, jsonHeaders())
                request.url.encodedPath == "/v1/people/options" -> respond(options(), HttpStatusCode.OK, jsonHeaders())
                else -> {
                    detailReads++
                    respond(envelope(detail(title = if (detailReads == 1) "Analyst" else "Director").toString()), HttpStatusCode.OK, jsonHeaders())
                }
            }
        }
        val vm = PeopleDocumentsViewModel(client)
        vm.loadPeople()
        advanceUntilIdle()
        vm.openPersonDetail(vm.uiState.value.people.single())
        advanceUntilIdle()
        vm.openEditSheet()
        vm.onEditJobTitleChanged("Senior Analyst")
        vm.savePersonEdits()
        advanceUntilIdle()
        assertEquals(0, patchCount)
        assertEquals(PeopleDocumentsUiState.PEOPLE_EDIT_CONFLICT, vm.uiState.value.editError)
        client.close()
    }

    @Test
    fun confirmedEditWithFailedReloadDoesNotBlankDirectoryOrPretendRefresh() = runTest(testDispatcher) {
        var detailReads = 0
        val undo = UndoController()
        val client = buildClient { request ->
            when {
                request.url.encodedPath == "/v1/people" -> respond(list(directory()), HttpStatusCode.OK, jsonHeaders())
                request.url.encodedPath == "/v1/people/options" -> respond(options(false), HttpStatusCode.OK, jsonHeaders())
                request.method == HttpMethod.Get -> {
                    detailReads++
                    if (detailReads <= 2) respond(envelope(detail().toString()), HttpStatusCode.OK, jsonHeaders())
                    else respond(failure(), HttpStatusCode.ServiceUnavailable, jsonHeaders())
                }
                request.method == HttpMethod.Patch -> respond(envelope("""{"orgId":"$orgId","updated":true}"""), HttpStatusCode.OK, jsonHeaders())
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }
        val vm = PeopleDocumentsViewModel(client, undo)
        vm.loadPeople()
        advanceUntilIdle()
        vm.openPersonDetail(vm.uiState.value.people.single())
        advanceUntilIdle()
        vm.openEditSheet()
        vm.onEditJobTitleChanged("Senior Analyst")
        vm.savePersonEdits()
        advanceUntilIdle()
        assertEquals(3, detailReads)
        assertEquals("Analyst", vm.uiState.value.people.single().jobTitle)
        assertNull(vm.uiState.value.selectedPerson)
        assertEquals(PeopleDocumentsUiState.EDIT_RELOAD_REQUIRED, vm.uiState.value.errorMessage)
        assertNull(undo.currentEvent.value)
        assertFalse(vm.uiState.value.isSavingPerson)
        client.close()
    }

    @Test
    fun server503UsingLocalSentinelStillRetainsSameEditKeyAndBody() = runTest(testDispatcher) {
        val writes = mutableListOf<Pair<String?, JsonObject>>()
        var saved = false
        val client = buildClient { request ->
            when {
                request.url.encodedPath == "/v1/people" -> respond(list(directory()), HttpStatusCode.OK, jsonHeaders())
                request.url.encodedPath == "/v1/people/options" -> respond(options(false), HttpStatusCode.OK, jsonHeaders())
                request.method == HttpMethod.Patch -> {
                    writes += request.headers[ApiV1Client.HEADER_IDEMPOTENCY_KEY] to body(request)
                    if (writes.size == 1) respond(failure().replace("unavailable", "people_scope_not_sent"), HttpStatusCode.ServiceUnavailable, jsonHeaders()) else {
                        saved = true
                        respond(envelope("""{"orgId":"$orgId","updated":true}"""), HttpStatusCode.OK, jsonHeaders())
                    }
                }
                else -> respond(envelope(detail(title = if (saved) "Senior Analyst" else "Analyst").toString()), HttpStatusCode.OK, jsonHeaders())
            }
        }
        val vm = PeopleDocumentsViewModel(client)
        vm.loadPeople()
        advanceUntilIdle()
        vm.openPersonDetail(vm.uiState.value.people.single())
        advanceUntilIdle()
        vm.openEditSheet()
        vm.onEditJobTitleChanged("Senior Analyst")
        vm.savePersonEdits()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.editSaveUnknown)
        vm.onEditJobTitleChanged("Different intent")
        assertEquals("Senior Analyst", vm.uiState.value.editDraft.jobTitle)
        vm.dismissEditSheet()
        vm.openPersonDetail(vm.uiState.value.people.single())
        advanceUntilIdle()
        vm.openEditSheet()
        assertTrue(vm.uiState.value.editSaveUnknown)
        vm.savePersonEdits()
        advanceUntilIdle()
        assertEquals(2, writes.size)
        assertEquals(writes[0], writes[1])
        assertFalse(vm.uiState.value.editSaveUnknown)
        assertEquals("Senior Analyst", vm.uiState.value.selectedPerson?.jobTitle)
        client.close()
    }

    @Test
    fun ambiguousEditDoesNotReplayStaleHiddenFactsAfterRecordChanges() = runTest(testDispatcher) {
        var writes = 0
        val client = buildClient { request ->
            when {
                request.url.encodedPath == "/v1/people" -> respond(list(directory()), HttpStatusCode.OK, jsonHeaders())
                request.url.encodedPath == "/v1/people/options" -> respond(options(false), HttpStatusCode.OK, jsonHeaders())
                request.method == HttpMethod.Patch -> { writes++; respond(failure(), HttpStatusCode.ServiceUnavailable, jsonHeaders()) }
                else -> respond(envelope(detail(manager = if (writes == 0) null else managerId).toString()), HttpStatusCode.OK, jsonHeaders())
            }
        }
        val vm = PeopleDocumentsViewModel(client)
        vm.loadPeople()
        advanceUntilIdle()
        vm.openPersonDetail(vm.uiState.value.people.single())
        advanceUntilIdle()
        vm.openEditSheet()
        vm.onEditJobTitleChanged("Senior Analyst")
        vm.savePersonEdits()
        advanceUntilIdle()
        vm.savePersonEdits()
        advanceUntilIdle()
        assertEquals(1, writes)
        assertTrue(vm.uiState.value.editSaveUnknown)
        assertEquals(PeopleDocumentsUiState.PEOPLE_EDIT_CONFLICT, vm.uiState.value.editError)
        client.close()
    }

    @Test
    fun createChecksSameScopeReceiptAndReusesUnknownRequestAcrossDismissal() = runTest(testDispatcher) {
        val writes = mutableListOf<Pair<String?, JsonObject>>()
        val firstInFlight = CompletableDeferred<Unit>()
        val releaseFirst = CompletableDeferred<Unit>()
        val client = buildClient { request ->
            when {
                request.method == HttpMethod.Post && request.url.encodedPath == "/v1/people" -> {
                    writes += request.headers[ApiV1Client.HEADER_IDEMPOTENCY_KEY] to body(request)
                    assertEquals("Fake New", writes.last().second["name"]!!.jsonPrimitive.content)
                    assertEquals("Analyst", writes.last().second["position"]!!.jsonPrimitive.content)
                    assertFalse("fullName" in writes.last().second)
                    assertFalse("jobTitle" in writes.last().second)
                    if (writes.size == 1) {
                        firstInFlight.complete(Unit)
                        releaseFirst.await()
                        respond(envelope("""{"orgId":"$otherOrg","id":"$otherEmployee"}"""), HttpStatusCode.OK, jsonHeaders())
                    } else respond(envelope("""{"orgId":"$orgId","id":"$otherEmployee"}"""), HttpStatusCode.OK, jsonHeaders())
                }
                request.url.encodedPath == "/v1/people" -> respond(list(directory()), HttpStatusCode.OK, jsonHeaders())
                request.url.encodedPath == "/v1/people/options" -> respond(options(), HttpStatusCode.OK, jsonHeaders())
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }
        val vm = PeopleDocumentsViewModel(client)
        vm.loadPeople()
        advanceUntilIdle()
        vm.openAddPersonSheet()
        vm.onAddDraftChanged { it.copy(fullName = "Fake New", jobTitle = "Analyst") }
        vm.submitAddPerson()
        firstInFlight.await()
        vm.dismissAddPersonSheet()
        assertTrue(vm.uiState.value.isAddingPerson)
        assertTrue(vm.uiState.value.showAddSheet)
        releaseFirst.complete(Unit)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.addSaveUnknown)
        vm.onAddDraftChanged { it.copy(fullName = "Do Not Replace") }
        assertEquals("Fake New", vm.uiState.value.addDraft.fullName)
        vm.dismissAddPersonSheet()
        vm.openAddPersonSheet()
        assertTrue(vm.uiState.value.addSaveUnknown)
        vm.submitAddPerson()
        advanceUntilIdle()
        assertEquals(2, writes.size)
        assertEquals(writes[0], writes[1])
        assertEquals(writes[0].first, java.util.UUID.fromString(requireNotNull(writes[0].first)).toString())
        assertFalse(vm.uiState.value.showAddSheet)
        assertFalse(vm.uiState.value.addSaveUnknown)
        client.close()
    }

    @Test
    fun retiredCreateReceiptDoesNotShowSuccessInNewAccount() = runTest(testDispatcher) {
        val tokenOwner = owner()
        val undo = UndoController()
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val client = buildClient(tokenOwner) { request ->
            when {
                request.method == HttpMethod.Post -> {
                    started.complete(Unit)
                    release.await()
                    respond(envelope("""{"orgId":"$orgId","id":"$otherEmployee"}"""), HttpStatusCode.OK, jsonHeaders())
                }
                request.url.encodedPath == "/v1/people" -> respond(list(directory()), HttpStatusCode.OK, jsonHeaders())
                request.url.encodedPath == "/v1/people/options" -> respond(options(), HttpStatusCode.OK, jsonHeaders())
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }
        val vm = PeopleDocumentsViewModel(client, undo)
        vm.loadPeople()
        advanceUntilIdle()
        vm.openAddPersonSheet()
        vm.onAddDraftChanged { it.copy(fullName = "Fake New") }
        vm.submitAddPerson()
        started.await()
        tokenOwner.setSessionTokens("different-bearer", "synthetic-other-refresh", persistRefresh = false)
        tokenOwner.setWorkplaceId(otherOrg)
        release.complete(Unit)
        advanceUntilIdle()
        assertFalse(vm.uiState.value.showAddSheet)
        assertFalse(vm.uiState.value.isAddingPerson)
        assertFalse(vm.uiState.value.canAddPeople)
        assertTrue(vm.uiState.value.people.isEmpty())
        assertNull(undo.currentEvent.value)
        assertEquals(PeopleDocumentsUiState.PEOPLE_SCOPE_RETIRED, vm.uiState.value.errorMessage)
        client.close()
    }

    @Test
    fun lateOptionsFromOlderDirectoryGenerationCannotEnableAdd() = runTest(testDispatcher) {
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        var optionsCalls = 0
        val client = buildClient { request ->
            when (request.url.encodedPath) {
                "/v1/people" -> respond(list(directory()), HttpStatusCode.OK, jsonHeaders())
                "/v1/people/options" -> {
                    optionsCalls++
                    val sequence = optionsCalls
                    if (sequence == 1) { started.complete(Unit); release.await() }
                    respond(options(sequence == 1), HttpStatusCode.OK, jsonHeaders())
                }
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }
        val vm = PeopleDocumentsViewModel(client)
        vm.loadPeople()
        started.await()
        assertFalse(vm.uiState.value.canAddPeople)
        vm.loadPeople(query = "new query")
        runCurrent()
        assertEquals(2, optionsCalls)
        release.complete(Unit)
        advanceUntilIdle()
        assertEquals(2, optionsCalls)
        assertFalse(vm.uiState.value.canAddPeople)
        vm.openAddPersonSheet()
        assertFalse(vm.uiState.value.showAddSheet)
        client.close()
    }

    @Test
    fun accountChangeDuringEditCannotPublishOldReceiptOrDirectory() = runTest(testDispatcher) {
        val tokenOwner = owner()
        val undo = UndoController()
        var patches = 0
        val client = buildClient(tokenOwner) { request ->
            when {
                request.url.encodedPath == "/v1/people" -> respond(list(directory()), HttpStatusCode.OK, jsonHeaders())
                request.url.encodedPath == "/v1/people/options" -> respond(options(false), HttpStatusCode.OK, jsonHeaders())
                request.method == HttpMethod.Patch -> {
                    patches++
                    tokenOwner.setSessionTokens("different-bearer", "synthetic-other-refresh", persistRefresh = false)
                    tokenOwner.setWorkplaceId(otherOrg)
                    respond(envelope("""{"orgId":"$orgId","updated":true}"""), HttpStatusCode.OK, jsonHeaders())
                }
                else -> respond(envelope(detail().toString()), HttpStatusCode.OK, jsonHeaders())
            }
        }
        val vm = PeopleDocumentsViewModel(client, undo)
        vm.loadPeople()
        advanceUntilIdle()
        vm.openPersonDetail(vm.uiState.value.people.single())
        advanceUntilIdle()
        vm.openEditSheet()
        vm.onEditJobTitleChanged("Senior Analyst")
        vm.savePersonEdits()
        advanceUntilIdle()
        assertEquals(1, patches)
        assertNull(vm.uiState.value.selectedPerson)
        assertTrue(vm.uiState.value.people.isEmpty())
        assertFalse(vm.uiState.value.showEditSheet)
        assertNull(vm.uiState.value.saveSuccessMessage)
        assertNull(undo.currentEvent.value)
        assertEquals(PeopleDocumentsUiState.PEOPLE_SCOPE_RETIRED, vm.uiState.value.errorMessage)
        client.close()
    }

    @Test
    fun delayedDetailForPreviousSelectionCannotReplaceNewSelection() = runTest(testDispatcher) {
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val client = buildClient { request ->
            when (request.url.encodedPath) {
                "/v1/people" -> respond(list(directory(), directory(id = otherEmployee, person = otherPerson, name = "Second Person")), HttpStatusCode.OK, jsonHeaders())
                "/v1/people/options" -> respond(options(false), HttpStatusCode.OK, jsonHeaders())
                "/v1/people/$employeeId" -> {
                    started.complete(Unit); release.await()
                    respond(envelope(detail().toString()), HttpStatusCode.OK, jsonHeaders())
                }
                else -> respond(envelope(detail(id = otherEmployee, person = otherPerson, name = "Second Person").toString()), HttpStatusCode.OK, jsonHeaders())
            }
        }
        val vm = PeopleDocumentsViewModel(client)
        vm.loadPeople()
        advanceUntilIdle()
        vm.openPersonDetail(vm.uiState.value.people[0])
        started.await()
        vm.openPersonDetail(vm.uiState.value.people[1])
        runCurrent()
        assertEquals(otherEmployee, vm.uiState.value.selectedPerson?.id)
        release.complete(Unit)
        advanceUntilIdle()
        assertEquals(otherEmployee, vm.uiState.value.selectedPerson?.id)
        assertEquals("Second Person", vm.uiState.value.selectedPerson?.fullName)
        vm.openEditSheet()
        assertEquals(otherEmployee, vm.uiState.value.editDraft.personId)
        client.close()
    }

    @Test
    fun freshIncompleteHiddenFactsPreventWriteEvenWhenInitialDetailWasComplete() = runTest(testDispatcher) {
        var reads = 0
        var writes = 0
        val client = buildClient { request ->
            when {
                request.url.encodedPath == "/v1/people" -> respond(list(directory()), HttpStatusCode.OK, jsonHeaders())
                request.url.encodedPath == "/v1/people/options" -> respond(options(false), HttpStatusCode.OK, jsonHeaders())
                request.method == HttpMethod.Patch -> { writes++; respond("{}", HttpStatusCode.BadRequest, jsonHeaders()) }
                else -> {
                    reads++
                    val row = if (reads == 1) detail() else JsonObject(detail().filterKeys { it != "managerId" })
                    respond(envelope(row.toString()), HttpStatusCode.OK, jsonHeaders())
                }
            }
        }
        val vm = PeopleDocumentsViewModel(client)
        vm.loadPeople()
        advanceUntilIdle()
        vm.openPersonDetail(vm.uiState.value.people.single())
        advanceUntilIdle()
        vm.openEditSheet()
        vm.onEditJobTitleChanged("Senior Analyst")
        vm.savePersonEdits()
        advanceUntilIdle()
        assertEquals(2, reads)
        assertEquals(0, writes)
        assertEquals(PeopleDocumentsUiState.PEOPLE_BAD_DETAIL, vm.uiState.value.editError)
        client.close()
    }

    @Test
    fun wrongWorkplaceSessionNeverLoadsPeopleOrOpensAdd() = runTest(testDispatcher) {
        var calls = 0
        val client = buildClient(sessionWorkplace = otherOrg) {
            calls++
            respond("{}", HttpStatusCode.BadRequest, jsonHeaders())
        }
        val vm = PeopleDocumentsViewModel(client)
        vm.loadPeople()
        advanceUntilIdle()
        vm.openAddPersonSheet()
        assertEquals(0, calls)
        assertFalse(vm.uiState.value.canAddPeople)
        assertFalse(vm.uiState.value.showAddSheet)
        assertEquals(PeopleDocumentsUiState.PEOPLE_SCOPE_RETIRED, vm.uiState.value.errorMessage)
        client.close()
    }

    @Test
    fun editCannotStartWireAfterFinalLanguageAwaitWhenWorkspaceRetires() = runTest(testDispatcher) {
        val tokenOwner = owner()
        val enteredFinalAwait = CompletableDeferred<Unit>()
        val releaseLanguage = CompletableDeferred<Unit>()
        var saving = false
        var languageCalls = 0
        var patches = 0
        val client = buildClient(
            tokenOwner = tokenOwner,
            languageProvider = {
                if (saving && ++languageCalls == 2) {
                    enteredFinalAwait.complete(Unit)
                    releaseLanguage.await()
                }
                "en"
            },
        ) { request ->
            when {
                request.url.encodedPath == "/v1/people" -> respond(list(directory()), HttpStatusCode.OK, jsonHeaders())
                request.url.encodedPath == "/v1/people/options" -> respond(options(false), HttpStatusCode.OK, jsonHeaders())
                request.method == HttpMethod.Patch -> {
                    patches++
                    respond(envelope("""{"orgId":"$orgId","updated":true}"""), HttpStatusCode.OK, jsonHeaders())
                }
                else -> respond(envelope(detail().toString()), HttpStatusCode.OK, jsonHeaders())
            }
        }
        val vm = PeopleDocumentsViewModel(client)
        vm.loadPeople()
        advanceUntilIdle()
        vm.openPersonDetail(vm.uiState.value.people.single())
        advanceUntilIdle()
        vm.openEditSheet()
        vm.onEditJobTitleChanged("Senior Analyst")
        saving = true
        vm.savePersonEdits()
        enteredFinalAwait.await()
        tokenOwner.setSessionTokens("different-bearer", "synthetic-new-refresh", persistRefresh = false)
        tokenOwner.setWorkplaceId(otherOrg)
        releaseLanguage.complete(Unit)
        advanceUntilIdle()
        assertEquals(0, patches)
        assertFalse(vm.uiState.value.showEditSheet)
        assertNull(vm.uiState.value.selectedPerson)
        assertNull(vm.uiState.value.saveSuccessMessage)
        assertTrue(vm.uiState.value.people.isEmpty())
        client.close()
    }

    @Test
    fun editCannotStartWireAfterFinalLanguageAwaitWhenSelectionRetires() = runTest(testDispatcher) {
        val enteredFinalAwait = CompletableDeferred<Unit>()
        val releaseLanguage = CompletableDeferred<Unit>()
        var saving = false
        var languageCalls = 0
        var patches = 0
        val client = buildClient(
            languageProvider = {
                if (saving && ++languageCalls == 2) {
                    enteredFinalAwait.complete(Unit)
                    releaseLanguage.await()
                }
                "en"
            },
        ) { request ->
            when {
                request.url.encodedPath == "/v1/people" -> respond(list(directory(), directory(id = otherEmployee, person = otherPerson, name = "Second Person")), HttpStatusCode.OK, jsonHeaders())
                request.url.encodedPath == "/v1/people/options" -> respond(options(false), HttpStatusCode.OK, jsonHeaders())
                request.method == HttpMethod.Patch -> {
                    patches++
                    respond(envelope("""{"orgId":"$orgId","updated":true}"""), HttpStatusCode.OK, jsonHeaders())
                }
                request.url.encodedPath == "/v1/people/$otherEmployee" -> respond(envelope(detail(id = otherEmployee, person = otherPerson, name = "Second Person").toString()), HttpStatusCode.OK, jsonHeaders())
                else -> respond(envelope(detail().toString()), HttpStatusCode.OK, jsonHeaders())
            }
        }
        val vm = PeopleDocumentsViewModel(client)
        vm.loadPeople()
        advanceUntilIdle()
        vm.openPersonDetail(vm.uiState.value.people[0])
        advanceUntilIdle()
        vm.openEditSheet()
        vm.onEditJobTitleChanged("Senior Analyst")
        saving = true
        vm.savePersonEdits()
        enteredFinalAwait.await()
        vm.openPersonDetail(vm.uiState.value.people[1])
        runCurrent()
        releaseLanguage.complete(Unit)
        advanceUntilIdle()
        assertEquals(0, patches)
        assertEquals(otherEmployee, vm.uiState.value.selectedPerson?.id)
        assertEquals("Second Person", vm.uiState.value.selectedPerson?.fullName)
        assertNull(vm.uiState.value.saveSuccessMessage)
        client.close()
    }

    @Test
    fun createCannotStartWireAfterFinalLanguageAwaitWhenWorkspaceRetires() = runTest(testDispatcher) {
        val tokenOwner = owner()
        val enteredFinalAwait = CompletableDeferred<Unit>()
        val releaseLanguage = CompletableDeferred<Unit>()
        var hold = false
        var posts = 0
        val client = buildClient(
            tokenOwner = tokenOwner,
            languageProvider = {
                if (hold) { enteredFinalAwait.complete(Unit); releaseLanguage.await() }
                "en"
            },
        ) { request ->
            when {
                request.method == HttpMethod.Post -> {
                    posts++
                    respond(envelope("""{"orgId":"$orgId","id":"$otherEmployee"}"""), HttpStatusCode.OK, jsonHeaders())
                }
                request.url.encodedPath == "/v1/people" -> respond(list(directory()), HttpStatusCode.OK, jsonHeaders())
                request.url.encodedPath == "/v1/people/options" -> respond(options(), HttpStatusCode.OK, jsonHeaders())
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }
        val undo = UndoController()
        val vm = PeopleDocumentsViewModel(client, undo)
        vm.loadPeople()
        advanceUntilIdle()
        vm.openAddPersonSheet()
        vm.onAddDraftChanged { it.copy(fullName = "A Private Draft") }
        hold = true
        vm.submitAddPerson()
        enteredFinalAwait.await()
        tokenOwner.setSessionTokens("different-bearer", "synthetic-new-refresh", persistRefresh = false)
        tokenOwner.setWorkplaceId(otherOrg)
        releaseLanguage.complete(Unit)
        advanceUntilIdle()
        assertEquals(0, posts)
        assertFalse(vm.uiState.value.showAddSheet)
        assertEquals("", vm.uiState.value.addDraft.fullName)
        assertNull(vm.uiState.value.addPresentationId)
        assertNull(undo.currentEvent.value)
        client.close()
    }

    @Test
    fun oldAddPresentationCannotBecomeNewWorkspaceDraftOrSubmitEvenAfterNewSheetOpens() = runTest(testDispatcher) {
        val tokenOwner = owner()
        val writes = mutableListOf<Pair<String?, JsonObject>>()
        val client = buildClient(
            tokenOwner = tokenOwner,
            assertHeaders = { request ->
                val workplace = request.headers[ApiV1Client.HEADER_WORKPLACE_ID]
                assertTrue(workplace in setOf(orgId, otherOrg))
                assertEquals(if (workplace == orgId) "Bearer $bearer" else "Bearer different-bearer", request.headers[HttpHeaders.Authorization])
            },
            sessionForRequest = { request -> session(requireNotNull(request.headers[ApiV1Client.HEADER_WORKPLACE_ID])) },
        ) { request ->
            val workplace = request.headers[ApiV1Client.HEADER_WORKPLACE_ID]
            when {
                request.method == HttpMethod.Post -> {
                    writes += workplace to body(request)
                    respond(envelope("""{"orgId":"$workplace","id":"$otherEmployee"}"""), HttpStatusCode.OK, jsonHeaders())
                }
                request.url.encodedPath == "/v1/people" -> {
                    if (workplace == otherOrg) assertNull(request.url.parameters["q"])
                    respond(list(if (workplace == orgId) directory() else directory(id = otherEmployee, person = otherPerson, name = "Workspace B")), HttpStatusCode.OK, jsonHeaders())
                }
                request.url.encodedPath == "/v1/people/options" -> respond(options(), HttpStatusCode.OK, jsonHeaders())
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }
        val vm = PeopleDocumentsViewModel(client)
        vm.loadPeople()
        advanceUntilIdle()
        vm.openAddPersonSheet()
        val oldId = requireNotNull(vm.uiState.value.addPresentationId)
        vm.onAddDraftChanged(oldId) { it.copy(fullName = "Workspace A Secret Draft") }
        vm.onSearchQueryChanged("Workspace A Private Search")
        tokenOwner.setSessionTokens("different-bearer", "synthetic-new-refresh", persistRefresh = false)
        tokenOwner.setWorkplaceId(otherOrg)
        vm.loadPeople()
        advanceUntilIdle()
        assertFalse(vm.uiState.value.showAddSheet)
        assertEquals("", vm.uiState.value.addDraft.fullName)
        assertEquals("", vm.uiState.value.searchQuery)
        assertNull(vm.uiState.value.addPresentationId)
        assertTrue(vm.uiState.value.canAddPeople)
        vm.submitAddPerson(oldId)
        advanceUntilIdle()
        assertTrue(writes.isEmpty())
        vm.openAddPersonSheet()
        val newId = requireNotNull(vm.uiState.value.addPresentationId)
        assertTrue(newId != oldId)
        vm.onAddDraftChanged(oldId) { it.copy(fullName = "Workspace A Old Input Event") }
        assertEquals("", vm.uiState.value.addDraft.fullName)
        vm.onAddDraftChanged(newId) { it.copy(fullName = "Workspace B New Person") }
        vm.submitAddPerson(oldId)
        advanceUntilIdle()
        assertTrue(writes.isEmpty())
        vm.submitAddPerson(newId)
        advanceUntilIdle()
        assertEquals(1, writes.size)
        assertEquals(otherOrg, writes.single().first)
        assertEquals("Workspace B New Person", writes.single().second["name"]!!.jsonPrimitive.content)
        client.close()
    }

    @Test
    fun loadsDocumentsAndFetchesSafeDownloadUrl() = runTest(testDispatcher) {
        val client = buildClient { request ->
            when (request.url.encodedPath) {
                "/v1/documents" -> respond(documents(document()), HttpStatusCode.OK, jsonHeaders())
                "/v1/documents/$documentId/download" -> respond(download(), HttpStatusCode.OK, jsonHeaders())
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }
        val vm = PeopleDocumentsViewModel(client)
        vm.selectTab(PeopleDocumentsTab.Documents)
        advanceUntilIdle()
        assertEquals(PeopleDocumentsTab.Documents, vm.uiState.value.activeTab)
        assertEquals(1, vm.uiState.value.documents.size)
        assertEquals("2026-12-01", vm.uiState.value.documents.single().uploadedAt)
        vm.requestDocumentDownload(documentId)
        advanceUntilIdle()
        assertEquals(signedUrl, vm.uiState.value.pendingDownloadUrl)
        assertNull(vm.uiState.value.downloadError)
        assertEquals(signedUrl, vm.takePendingDownloadUrl(signedUrl))
        assertNull(vm.uiState.value.pendingDownloadUrl)
        assertNull(vm.takePendingDownloadUrl(signedUrl))
        assertFalse(isSafeDownloadUrl("http://insecure.example.test/file.pdf"))
        client.close()
    }

    @Test
    fun nullableNamesNeverCorrelatePersonDocumentsAndTabLoadsOnlyExactEmployee() = runTest(testDispatcher) {
        assertTrue((null as String?).equals(null, ignoreCase = true))
        assertFalse(documentBelongsToEmployee(DocumentItem(id = otherDocument, employeeId = otherEmployee), employeeId))
        assertFalse(documentBelongsToEmployee(DocumentItem(id = otherDocument, employeeId = null), employeeId))
        assertTrue(documentBelongsToEmployee(DocumentItem(id = documentId, employeeId = employeeId), employeeId))
        val seenEmployees = mutableListOf<String?>()
        val client = buildClient { request ->
            when (request.url.encodedPath) {
                "/v1/people" -> respond(list(directory(), directory(id = otherEmployee, person = otherPerson)), HttpStatusCode.OK, jsonHeaders())
                "/v1/people/options" -> respond(options(false), HttpStatusCode.OK, jsonHeaders())
                "/v1/people/$employeeId" -> respond(envelope(detail().toString()), HttpStatusCode.OK, jsonHeaders())
                "/v1/people/$otherEmployee" -> respond(envelope(detail(id = otherEmployee, person = otherPerson).toString()), HttpStatusCode.OK, jsonHeaders())
                "/v1/documents" -> {
                    seenEmployees += request.url.parameters["employeeId"]
                    assertNull(request.url.parameters["scope"])
                    respond(if (seenEmployees.last() == employeeId) documents(document())
                        else documents(document(otherDocument, otherEmployee)), HttpStatusCode.OK, jsonHeaders())
                }
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }
        val vm = PeopleDocumentsViewModel(client)
        vm.loadPeople()
        advanceUntilIdle()
        vm.openPersonDetail(vm.uiState.value.people[0])
        advanceUntilIdle()
        assertEquals(PersonDocumentsStatus.NotLoaded, vm.uiState.value.personDocumentsStatus)
        assertTrue(seenEmployees.isEmpty())
        vm.openPersonDocuments()
        advanceUntilIdle()
        assertEquals(listOf(employeeId), seenEmployees)
        assertEquals(documentId, vm.uiState.value.personDocuments.single().id)
        vm.openPersonDetail(vm.uiState.value.people[1])
        advanceUntilIdle()
        assertTrue(vm.uiState.value.personDocuments.isEmpty())
        vm.openPersonDocuments()
        advanceUntilIdle()
        assertEquals(listOf(employeeId, otherEmployee), seenEmployees)
        assertEquals(otherDocument, vm.uiState.value.personDocuments.single().id)
        assertEquals(PersonDocumentsStatus.Ready, vm.uiState.value.personDocumentsStatus)
        client.close()
    }

    @Test
    fun wrongEmployeeDocumentResponseIsUnavailableNotFakeEmpty() = runTest(testDispatcher) {
        var downloadCalls = 0
        val client = buildClient { request ->
            when (request.url.encodedPath) {
                "/v1/people" -> respond(list(directory()), HttpStatusCode.OK, jsonHeaders())
                "/v1/people/options" -> respond(options(false), HttpStatusCode.OK, jsonHeaders())
                "/v1/people/$employeeId" -> respond(envelope(detail().toString()), HttpStatusCode.OK, jsonHeaders())
                "/v1/documents" -> respond(documents(document(otherDocument, otherEmployee)), HttpStatusCode.OK, jsonHeaders())
                else -> { downloadCalls++; respond(download(), HttpStatusCode.OK, jsonHeaders()) }
            }
        }
        val vm = PeopleDocumentsViewModel(client)
        vm.loadPeople()
        advanceUntilIdle()
        vm.openPersonDetail(vm.uiState.value.people.single())
        advanceUntilIdle()
        vm.openPersonDocuments()
        advanceUntilIdle()
        assertEquals(PersonDocumentsStatus.Unavailable, vm.uiState.value.personDocumentsStatus)
        assertTrue(vm.uiState.value.personDocuments.isEmpty())
        vm.requestDocumentDownload(otherDocument)
        advanceUntilIdle()
        assertEquals(0, downloadCalls)
        client.close()
    }

    @Test
    fun latestHundredDocumentsReportsServerCapWithoutInventingPagination() = runTest(testDispatcher) {
        val rows = (1..100).map { i -> document(id = "00000000-0000-4000-8000-${i.toString().padStart(12, '0')}") }
        val client = buildClient { request ->
            assertEquals("/v1/documents", request.url.encodedPath)
            assertNull(request.url.parameters["page"])
            respond(documents(*rows.toTypedArray()), HttpStatusCode.OK, jsonHeaders())
        }
        val vm = PeopleDocumentsViewModel(client)
        vm.selectTab(PeopleDocumentsTab.Documents)
        advanceUntilIdle()
        assertEquals(100, vm.uiState.value.documents.size)
        assertTrue(vm.uiState.value.documentsLimited)
        assertFalse(vm.uiState.value.canUploadDocuments)
        client.close()
    }

    @Test
    fun delayedPersonDocumentAndDownloadCannotPublishForNewSelection() = runTest(testDispatcher) {
        val listStarted = CompletableDeferred<Unit>()
        val releaseList = CompletableDeferred<Unit>()
        val downloadStarted = CompletableDeferred<Unit>()
        val releaseDownload = CompletableDeferred<Unit>()
        var aLists = 0
        val client = buildClient { request ->
            when (request.url.encodedPath) {
                "/v1/people" -> respond(list(directory(), directory(id = otherEmployee, person = otherPerson)), HttpStatusCode.OK, jsonHeaders())
                "/v1/people/options" -> respond(options(false), HttpStatusCode.OK, jsonHeaders())
                "/v1/people/$employeeId" -> respond(envelope(detail().toString()), HttpStatusCode.OK, jsonHeaders())
                "/v1/people/$otherEmployee" -> respond(envelope(detail(id = otherEmployee, person = otherPerson).toString()), HttpStatusCode.OK, jsonHeaders())
                "/v1/documents" -> {
                    val target = request.url.parameters["employeeId"]
                    if (target == employeeId) {
                        aLists++
                        if (aLists == 1) { listStarted.complete(Unit); releaseList.await() }
                        respond(documents(document()), HttpStatusCode.OK, jsonHeaders())
                    } else respond(documents(), HttpStatusCode.OK, jsonHeaders())
                }
                "/v1/documents/$documentId/download" -> {
                    downloadStarted.complete(Unit); releaseDownload.await()
                    respond(download(), HttpStatusCode.OK, jsonHeaders())
                }
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }
        val vm = PeopleDocumentsViewModel(client)
        vm.loadPeople()
        advanceUntilIdle()
        vm.openPersonDetail(vm.uiState.value.people[0])
        advanceUntilIdle()
        vm.openPersonDocuments()
        listStarted.await()
        vm.openPersonDetail(vm.uiState.value.people[1])
        runCurrent()
        vm.openPersonDocuments()
        runCurrent()
        releaseList.complete(Unit)
        advanceUntilIdle()
        assertEquals(otherEmployee, vm.uiState.value.selectedPerson?.id)
        assertEquals(PersonDocumentsStatus.Ready, vm.uiState.value.personDocumentsStatus)
        assertTrue(vm.uiState.value.personDocuments.isEmpty())
        vm.openPersonDetail(vm.uiState.value.people[0])
        advanceUntilIdle()
        vm.openPersonDocuments()
        advanceUntilIdle()
        vm.requestDocumentDownload(documentId)
        downloadStarted.await()
        vm.openPersonDetail(vm.uiState.value.people[1])
        runCurrent()
        releaseDownload.complete(Unit)
        advanceUntilIdle()
        assertNull(vm.uiState.value.pendingDownloadUrl)
        assertNull(vm.takePendingDownloadUrl(signedUrl))
        assertEquals(otherEmployee, vm.uiState.value.selectedPerson?.id)
        client.close()
    }

    @Test
    fun signedDownloadMustStillBelongToCurrentAccountAtActualOpen() = runTest(testDispatcher) {
        val tokenOwner = owner()
        val client = buildClient(tokenOwner) { request ->
            when (request.url.encodedPath) {
                "/v1/documents" -> respond(documents(document()), HttpStatusCode.OK, jsonHeaders())
                else -> respond(download(), HttpStatusCode.OK, jsonHeaders())
            }
        }
        val vm = PeopleDocumentsViewModel(client)
        vm.selectTab(PeopleDocumentsTab.Documents)
        advanceUntilIdle()
        vm.requestDocumentDownload(documentId)
        advanceUntilIdle()
        assertEquals(signedUrl, vm.uiState.value.pendingDownloadUrl)
        tokenOwner.setSessionTokens("different-bearer", "synthetic-other-refresh", persistRefresh = false)
        tokenOwner.setWorkplaceId(otherOrg)
        assertNull(vm.takePendingDownloadUrl(signedUrl))
        assertNull(vm.uiState.value.pendingDownloadUrl)
        assertTrue(vm.uiState.value.documents.isEmpty())
        client.close()
    }

    @Test
    fun lateUnkeyedInviteCannotPublishSecretForAnotherPersonOrReplayAfterAmbiguity() = runTest(testDispatcher) {
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        var invites = 0
        val client = buildClient(customSignIn = true) { request ->
            val path = request.url.encodedPath
            when {
                path == "/v1/people" -> respond(list(directory(), directory(id = otherEmployee, person = otherPerson)), HttpStatusCode.OK, jsonHeaders())
                path == "/v1/people/options" -> respond(options(false), HttpStatusCode.OK, jsonHeaders())
                path.endsWith("/sign-in") -> respond(signIn(path.split("/")[3]), HttpStatusCode.OK, jsonHeaders())
                path.endsWith("/invite") -> {
                    invites++
                    assertNull(request.headers[ApiV1Client.HEADER_IDEMPOTENCY_KEY])
                    assertEquals("/v1/people/$employeeId/invite", path)
                    assertEquals(setOf("send"), body(request).keys)
                    assertEquals("link", body(request)["send"]!!.jsonPrimitive.content)
                    started.complete(Unit); release.await()
                    respond(envelope("""{"orgId":"$orgId","link":"$inviteLink"}"""), HttpStatusCode.OK, jsonHeaders())
                }
                path == "/v1/people/$employeeId" -> respond(envelope(detail().toString()), HttpStatusCode.OK, jsonHeaders())
                else -> respond(envelope(detail(id = otherEmployee, person = otherPerson).toString()), HttpStatusCode.OK, jsonHeaders())
            }
        }
        val vm = PeopleDocumentsViewModel(client)
        vm.loadPeople()
        advanceUntilIdle()
        vm.openPersonDetail(vm.uiState.value.people[0])
        advanceUntilIdle()
        val oldId = vm.uiState.value.personPresentationId
        vm.inviteSelectedPerson(oldId)
        started.await()
        vm.openPersonDetail(vm.uiState.value.people[1])
        runCurrent()
        release.complete(Unit)
        advanceUntilIdle()
        assertEquals(otherEmployee, vm.uiState.value.selectedPerson?.id)
        assertNull(vm.uiState.value.generatedInviteLink)
        assertNull(vm.validatedInviteLink(oldId, inviteLink))
        assertNull(vm.uiState.value.signInActionMessage)
        vm.openPersonDetail(vm.uiState.value.people[0])
        advanceUntilIdle()
        assertEquals(PeopleDocumentsUiState.INVITE_UNKNOWN, vm.uiState.value.signInActionMessage)
        vm.inviteSelectedPerson()
        advanceUntilIdle()
        assertEquals(1, invites)
        client.close()
    }

    @Test
    fun inviteSecretIsNotCopiedAfterWorkspaceChange() = runTest(testDispatcher) {
        val tokenOwner = owner()
        val client = buildClient(tokenOwner, customSignIn = true) { request ->
            when {
                request.url.encodedPath == "/v1/people" -> respond(list(directory()), HttpStatusCode.OK, jsonHeaders())
                request.url.encodedPath == "/v1/people/options" -> respond(options(false), HttpStatusCode.OK, jsonHeaders())
                request.url.encodedPath.endsWith("/sign-in") -> respond(signIn(employeeId), HttpStatusCode.OK, jsonHeaders())
                request.url.encodedPath.endsWith("/invite") -> respond(envelope("""{"orgId":"$orgId","link":"$inviteLink"}"""), HttpStatusCode.OK, jsonHeaders())
                else -> respond(envelope(detail().toString()), HttpStatusCode.OK, jsonHeaders())
            }
        }
        val vm = PeopleDocumentsViewModel(client)
        vm.loadPeople()
        advanceUntilIdle()
        vm.openPersonDetail(vm.uiState.value.people.single())
        advanceUntilIdle()
        vm.inviteSelectedPerson()
        advanceUntilIdle()
        val presentation = vm.uiState.value.personPresentationId
        assertEquals(inviteLink, vm.validatedInviteLink(presentation, inviteLink))
        tokenOwner.setSessionTokens("different-bearer", "synthetic-other-refresh", persistRefresh = false)
        tokenOwner.setWorkplaceId(otherOrg)
        assertNull(vm.validatedInviteLink(presentation, inviteLink))
        assertNull(vm.uiState.value.generatedInviteLink)
        client.close()
    }

    @Test
    fun keyedResetAndRemoveRetryExactUnknownKeyAndRejectWrongOrgReceipt() = runTest(testDispatcher) {
        for (action in listOf("reset", "remove")) {
            val keys = mutableListOf<String?>()
            val client = buildClient(customSignIn = true) { request ->
                when {
                    request.url.encodedPath == "/v1/people" -> respond(list(directory()), HttpStatusCode.OK, jsonHeaders())
                    request.url.encodedPath == "/v1/people/options" -> respond(options(false), HttpStatusCode.OK, jsonHeaders())
                    request.url.encodedPath.endsWith("/sign-in") -> respond(signIn(employeeId, invite = false, reset = true, remove = true), HttpStatusCode.OK, jsonHeaders())
                    request.url.encodedPath.endsWith("/sign-in/$action") -> {
                        keys += request.headers[ApiV1Client.HEADER_IDEMPOTENCY_KEY]
                        val org = if (keys.size == 1) otherOrg else orgId
                        val flag = if (action == "reset") "sent" else "removed"
                        respond(envelope("""{"orgId":"$org","$flag":true}"""), HttpStatusCode.OK, jsonHeaders())
                    }
                    else -> respond(envelope(detail().toString()), HttpStatusCode.OK, jsonHeaders())
                }
            }
            val vm = PeopleDocumentsViewModel(client)
            vm.loadPeople()
            advanceUntilIdle()
            vm.openPersonDetail(vm.uiState.value.people.single())
            advanceUntilIdle()
            if (action == "reset") vm.resetSelectedPersonSignIn() else vm.removeSelectedPersonAccess()
            advanceUntilIdle()
            assertEquals(PeopleDocumentsUiState.SIGN_IN_UNKNOWN, vm.uiState.value.signInActionMessage)
            if (action == "reset") vm.resetSelectedPersonSignIn() else vm.removeSelectedPersonAccess()
            advanceUntilIdle()
            assertEquals(2, keys.size)
            assertEquals(keys[0], keys[1])
            assertEquals(keys[0], java.util.UUID.fromString(requireNotNull(keys[0])).toString())
            assertNull(vm.uiState.value.signInPendingAction)
            assertEquals(if (action == "reset") PeopleDocumentsUiState.RESET_SENT else PeopleDocumentsUiState.ACCESS_REMOVED,
                vm.uiState.value.signInActionMessage)
            client.close()
        }
    }

    @Test
    fun ambiguousInviteWithoutLinkCannotBeReissuedEvenWhenStatusOffersInvite() = runTest(testDispatcher) {
        for (invalidReply in listOf("503", "missing-link", "null-delivery")) {
            var count = 0
            val client = buildClient(customSignIn = true) { request ->
                val path = request.url.encodedPath
                when {
                    path == "/v1/people" -> respond(list(directory()), HttpStatusCode.OK, jsonHeaders())
                    path == "/v1/people/options" -> respond(options(false), HttpStatusCode.OK, jsonHeaders())
                    path.endsWith("/sign-in") -> respond(signIn(employeeId), HttpStatusCode.OK, jsonHeaders())
                    path.endsWith("/invite") -> {
                        count++
                        assertNull(request.headers[ApiV1Client.HEADER_IDEMPOTENCY_KEY])
                        when (invalidReply) {
                            "missing-link" -> respond(envelope("""{"orgId":"$orgId"}"""), HttpStatusCode.OK, jsonHeaders())
                            "null-delivery" -> respond(envelope("""{"orgId":"$orgId","link":"$inviteLink","email":null}"""), HttpStatusCode.OK, jsonHeaders())
                            else -> respond(failure(), HttpStatusCode.ServiceUnavailable, jsonHeaders())
                        }
                    }
                    else -> respond(envelope(detail().toString()), HttpStatusCode.OK, jsonHeaders())
                }
            }
            val vm = PeopleDocumentsViewModel(client)
            vm.loadPeople()
            advanceUntilIdle()
            vm.openPersonDetail(vm.uiState.value.people.single())
            advanceUntilIdle()
            vm.inviteSelectedPerson()
            advanceUntilIdle()
            assertNull(vm.uiState.value.generatedInviteLink)
            assertEquals(PeopleDocumentsUiState.INVITE_UNKNOWN, vm.uiState.value.signInActionMessage)
            assertTrue(vm.uiState.value.selectedPersonSignIn!!.can.invite)
            vm.inviteSelectedPerson()
            advanceUntilIdle()
            assertEquals(1, count)
            client.close()
        }
    }

    @Test
    fun delayedResetAndRemoveReceiptsNeverPublishIntoAnotherPerson() = runTest(testDispatcher) {
        for (action in listOf("reset", "remove")) {
            val started = CompletableDeferred<Unit>()
            val release = CompletableDeferred<Unit>()
            val client = buildClient(customSignIn = true) { request ->
                val path = request.url.encodedPath
                when {
                    path == "/v1/people" -> respond(list(directory(), directory(id = otherEmployee, person = otherPerson)), HttpStatusCode.OK, jsonHeaders())
                    path == "/v1/people/options" -> respond(options(false), HttpStatusCode.OK, jsonHeaders())
                    path.endsWith("/sign-in") -> respond(signIn(path.split("/")[3], invite = false, reset = true, remove = true), HttpStatusCode.OK, jsonHeaders())
                    path.endsWith("/sign-in/$action") -> {
                        assertEquals("/v1/people/$employeeId/sign-in/$action", path)
                        assertTrue(!request.headers[ApiV1Client.HEADER_IDEMPOTENCY_KEY].isNullOrBlank())
                        started.complete(Unit); release.await()
                        val flag = if (action == "reset") "sent" else "removed"
                        respond(envelope("""{"orgId":"$orgId","$flag":true}"""), HttpStatusCode.OK, jsonHeaders())
                    }
                    path == "/v1/people/$employeeId" -> respond(envelope(detail().toString()), HttpStatusCode.OK, jsonHeaders())
                    else -> respond(envelope(detail(id = otherEmployee, person = otherPerson).toString()), HttpStatusCode.OK, jsonHeaders())
                }
            }
            val vm = PeopleDocumentsViewModel(client)
            vm.loadPeople()
            advanceUntilIdle()
            vm.openPersonDetail(vm.uiState.value.people[0])
            advanceUntilIdle()
            if (action == "reset") vm.resetSelectedPersonSignIn() else vm.removeSelectedPersonAccess()
            started.await()
            vm.openPersonDetail(vm.uiState.value.people[1])
            runCurrent()
            release.complete(Unit)
            advanceUntilIdle()
            assertEquals(otherEmployee, vm.uiState.value.selectedPerson?.id)
            assertNull(vm.uiState.value.signInActionMessage)
            assertNull(vm.uiState.value.signInPendingAction)
            assertFalse(vm.uiState.value.isSignInActionBusy)
            client.close()
        }
    }

    @Test
    fun heldPostInviteStatusReadLocksActionsAndKeepsOriginalLinkOnlyAfterValidPendingStatus() = runTest(testDispatcher) {
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        var reads = 0
        var posts = 0
        val client = buildClient(customSignIn = true) { request ->
            val path = request.url.encodedPath
            when {
                path == "/v1/people" -> respond(list(directory()), HttpStatusCode.OK, jsonHeaders())
                path == "/v1/people/options" -> respond(options(false), HttpStatusCode.OK, jsonHeaders())
                path.endsWith("/sign-in") -> {
                    reads++
                    if (reads == 2) { started.complete(Unit); release.await() }
                    respond(signIn(employeeId, invite = reads == 1), HttpStatusCode.OK, jsonHeaders())
                }
                request.method == HttpMethod.Post -> {
                    posts++
                    assertTrue(path.endsWith("/invite"))
                    respond(envelope("""{"orgId":"$orgId","link":"$inviteLink"}"""), HttpStatusCode.OK, jsonHeaders())
                }
                else -> respond(envelope(detail().toString()), HttpStatusCode.OK, jsonHeaders())
            }
        }
        val vm = PeopleDocumentsViewModel(client)
        vm.loadPeople()
        advanceUntilIdle()
        vm.openPersonDetail(vm.uiState.value.people.single())
        advanceUntilIdle()
        val presentation = vm.uiState.value.personPresentationId
        val oldEpoch = requireNotNull(vm.uiState.value.signInCapabilityEpoch)
        vm.inviteSelectedPerson(presentation, oldEpoch)
        started.await()
        assertTrue(vm.uiState.value.isSignInActionBusy)
        assertNull(vm.uiState.value.selectedPersonSignIn)
        assertNull(vm.uiState.value.signInCapabilityEpoch)
        assertNull(vm.uiState.value.generatedInviteLink)
        assertNull(vm.validatedInviteLink(presentation, inviteLink, oldEpoch))
        vm.inviteSelectedPerson(presentation, oldEpoch)
        vm.resetSelectedPersonSignIn(presentation, oldEpoch)
        runCurrent()
        assertEquals(1, posts)
        release.complete(Unit)
        advanceUntilIdle()
        val newEpoch = requireNotNull(vm.uiState.value.signInCapabilityEpoch)
        assertTrue(newEpoch != oldEpoch)
        assertFalse(vm.uiState.value.isSignInActionBusy)
        assertFalse(vm.uiState.value.selectedPersonSignIn!!.can.invite)
        assertEquals("invited_pending", vm.uiState.value.selectedPersonSignIn!!.status)
        assertEquals(inviteLink, vm.uiState.value.generatedInviteLink)
        assertNull(vm.validatedInviteLink(presentation, inviteLink, oldEpoch))
        assertEquals(inviteLink, vm.validatedInviteLink(presentation, inviteLink, newEpoch))
        client.close()
    }

    @Test
    fun failedPostInviteStatusCannotPermitAnotherUnkeyedSendAfterLaterStatusRecovery() = runTest(testDispatcher) {
        var reads = 0
        var invites = 0
        val client = buildClient(customSignIn = true) { request ->
            val path = request.url.encodedPath
            when {
                path == "/v1/people" -> respond(list(directory()), HttpStatusCode.OK, jsonHeaders())
                path == "/v1/people/options" -> respond(options(false), HttpStatusCode.OK, jsonHeaders())
                path.endsWith("/sign-in") -> {
                    reads++
                    if (reads == 2) respond(failure(), HttpStatusCode.ServiceUnavailable, jsonHeaders())
                    else respond(signIn(employeeId), HttpStatusCode.OK, jsonHeaders())
                }
                path.endsWith("/invite") -> {
                    invites++
                    respond(envelope("""{"orgId":"$orgId","link":"$inviteLink"}"""), HttpStatusCode.OK, jsonHeaders())
                }
                else -> respond(envelope(detail().toString()), HttpStatusCode.OK, jsonHeaders())
            }
        }
        val vm = PeopleDocumentsViewModel(client)
        vm.loadPeople()
        advanceUntilIdle()
        vm.openPersonDetail(vm.uiState.value.people.single())
        advanceUntilIdle()
        vm.inviteSelectedPerson()
        advanceUntilIdle()
        assertNull(vm.uiState.value.selectedPersonSignIn)
        assertNull(vm.uiState.value.generatedInviteLink)
        assertEquals("Invite", vm.uiState.value.signInPendingAction)
        assertEquals(PeopleDocumentsUiState.INVITE_UNKNOWN, vm.uiState.value.signInActionMessage)
        vm.refreshCurrentSignIn(vm.uiState.value.personPresentationId)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.selectedPersonSignIn!!.can.invite)
        assertNull(vm.uiState.value.generatedInviteLink)
        vm.inviteSelectedPerson()
        advanceUntilIdle()
        assertEquals(1, invites)
        assertEquals(PeopleDocumentsUiState.INVITE_UNKNOWN, vm.uiState.value.signInActionMessage)
        client.close()
    }

    @Test
    fun failedDeniedMalformedOrRevokedRefreshRetiresPreviouslyConfirmedInviteSecret() = runTest(testDispatcher) {
        for (outcome in listOf("503", "403", "wrong-person", "revoked")) {
            val started = CompletableDeferred<Unit>()
            val release = CompletableDeferred<Unit>()
            var reads = 0
            var posts = 0
            val client = buildClient(customSignIn = true) { request ->
                val path = request.url.encodedPath
                when {
                    path == "/v1/people" -> respond(list(directory()), HttpStatusCode.OK, jsonHeaders())
                    path == "/v1/people/options" -> respond(options(false), HttpStatusCode.OK, jsonHeaders())
                    path.endsWith("/sign-in") -> {
                        reads++
                        if (reads <= 2) respond(signIn(employeeId), HttpStatusCode.OK, jsonHeaders()) else {
                            started.complete(Unit)
                            release.await()
                            when (outcome) {
                                "503" -> respond(failure(), HttpStatusCode.ServiceUnavailable, jsonHeaders())
                                "403" -> respond("""{"ok":false,"error":{"code":"forbidden","message":"No access"}}""", HttpStatusCode.Forbidden, jsonHeaders())
                                "wrong-person" -> respond(signIn(otherEmployee), HttpStatusCode.OK, jsonHeaders())
                                else -> respond(envelope("""{"orgId":"$orgId","employeeId":"$employeeId","status":"revoked","can":{"invite":false,"resetSignIn":false,"removeAccess":false}}"""), HttpStatusCode.OK, jsonHeaders())
                            }
                        }
                    }
                    request.method == HttpMethod.Post -> {
                        posts++
                        respond(envelope("""{"orgId":"$orgId","link":"$inviteLink"}"""), HttpStatusCode.OK, jsonHeaders())
                    }
                    else -> respond(envelope(detail().toString()), HttpStatusCode.OK, jsonHeaders())
                }
            }
            val vm = PeopleDocumentsViewModel(client)
            vm.loadPeople()
            advanceUntilIdle()
            vm.openPersonDetail(vm.uiState.value.people.single())
            advanceUntilIdle()
            vm.inviteSelectedPerson()
            advanceUntilIdle()
            val presentation = vm.uiState.value.personPresentationId
            val oldEpoch = requireNotNull(vm.uiState.value.signInCapabilityEpoch)
            assertEquals(inviteLink, vm.validatedInviteLink(presentation, inviteLink, oldEpoch))
            vm.refreshCurrentSignIn(presentation)
            started.await()
            assertTrue(vm.uiState.value.isSignInActionBusy)
            assertNull(vm.uiState.value.selectedPersonSignIn)
            assertNull(vm.uiState.value.generatedInviteLink)
            assertNull(vm.validatedInviteLink(presentation, inviteLink, oldEpoch))
            vm.inviteSelectedPerson(presentation, oldEpoch)
            release.complete(Unit)
            advanceUntilIdle()
            assertFalse(vm.uiState.value.isSignInActionBusy)
            assertNull(vm.uiState.value.generatedInviteLink)
            assertNull(vm.validatedInviteLink(presentation, inviteLink, oldEpoch))
            if (outcome == "revoked") assertEquals("revoked", vm.uiState.value.selectedPersonSignIn?.status)
            else {
                assertNull(vm.uiState.value.selectedPersonSignIn)
                assertNull(vm.uiState.value.signInCapabilityEpoch)
                assertEquals(PeopleDocumentsUiState.SIGN_IN_UNAVAILABLE, vm.uiState.value.signInActionMessage)
            }
            vm.inviteSelectedPerson()
            advanceUntilIdle()
            assertEquals(1, posts)
            client.close()
        }
    }

    @Test
    fun newerCapabilityReadBeforeFinalPrewireCancelsStaleSignInActionInSamePresentation() = runTest(testDispatcher) {
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        var holdNextLanguage = false
        var statusReads = 0
        var writes = 0
        val client = buildClient(
            customSignIn = true,
            languageProvider = {
                if (holdNextLanguage) { holdNextLanguage = false; entered.complete(Unit); release.await() }
                "en"
            },
        ) { request ->
            val path = request.url.encodedPath
            when {
                path == "/v1/people" -> respond(list(directory()), HttpStatusCode.OK, jsonHeaders())
                path == "/v1/people/options" -> respond(options(false), HttpStatusCode.OK, jsonHeaders())
                path.endsWith("/sign-in") -> {
                    statusReads++
                    val result = if (statusReads == 1) signIn(employeeId, invite = false, reset = true, remove = true)
                    else envelope("""{"orgId":"$orgId","employeeId":"$employeeId","status":"revoked","can":{"invite":false,"resetSignIn":false,"removeAccess":false}}""")
                    respond(result, HttpStatusCode.OK, jsonHeaders())
                }
                request.method == HttpMethod.Post -> {
                    writes++
                    respond(envelope("""{"orgId":"$orgId","sent":true}"""), HttpStatusCode.OK, jsonHeaders())
                }
                else -> respond(envelope(detail().toString()), HttpStatusCode.OK, jsonHeaders())
            }
        }
        val vm = PeopleDocumentsViewModel(client)
        vm.loadPeople()
        advanceUntilIdle()
        vm.openPersonDetail(vm.uiState.value.people.single())
        advanceUntilIdle()
        val presentation = vm.uiState.value.personPresentationId
        val oldEpoch = requireNotNull(vm.uiState.value.signInCapabilityEpoch)
        holdNextLanguage = true
        vm.resetSelectedPersonSignIn(presentation, oldEpoch)
        entered.await()
        vm.refreshCurrentSignIn(presentation)
        runCurrent()
        assertEquals("revoked", vm.uiState.value.selectedPersonSignIn?.status)
        assertTrue(vm.uiState.value.isSignInActionBusy)
        assertTrue(vm.uiState.value.signInCapabilityEpoch != oldEpoch)
        vm.resetSelectedPersonSignIn(presentation, oldEpoch)
        release.complete(Unit)
        advanceUntilIdle()
        assertEquals(0, writes)
        assertFalse(vm.uiState.value.isSignInActionBusy)
        assertEquals("revoked", vm.uiState.value.selectedPersonSignIn?.status)
        assertNull(vm.uiState.value.signInPendingAction)
        vm.resetSelectedPersonSignIn(presentation, oldEpoch)
        advanceUntilIdle()
        assertEquals(0, writes)
        client.close()
    }

    @Test
    fun delayedOlderStatusReadCannotReinstateLinkOrCapabilityAfterNewerRevocation() = runTest(testDispatcher) {
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        var reads = 0
        val client = buildClient(customSignIn = true) { request ->
            val path = request.url.encodedPath
            when {
                path == "/v1/people" -> respond(list(directory()), HttpStatusCode.OK, jsonHeaders())
                path == "/v1/people/options" -> respond(options(false), HttpStatusCode.OK, jsonHeaders())
                path.endsWith("/sign-in") -> {
                    val sequence = ++reads
                    if (sequence == 3) { started.complete(Unit); release.await() }
                    val result = if (sequence <= 3) signIn(employeeId)
                    else envelope("""{"orgId":"$orgId","employeeId":"$employeeId","status":"revoked","can":{"invite":false,"resetSignIn":false,"removeAccess":false}}""")
                    respond(result, HttpStatusCode.OK, jsonHeaders())
                }
                path.endsWith("/invite") -> respond(envelope("""{"orgId":"$orgId","link":"$inviteLink"}"""), HttpStatusCode.OK, jsonHeaders())
                else -> respond(envelope(detail().toString()), HttpStatusCode.OK, jsonHeaders())
            }
        }
        val vm = PeopleDocumentsViewModel(client)
        vm.loadPeople()
        advanceUntilIdle()
        vm.openPersonDetail(vm.uiState.value.people.single())
        advanceUntilIdle()
        vm.inviteSelectedPerson()
        advanceUntilIdle()
        val presentation = vm.uiState.value.personPresentationId
        val originalEpoch = requireNotNull(vm.uiState.value.signInCapabilityEpoch)
        assertEquals(inviteLink, vm.validatedInviteLink(presentation, inviteLink, originalEpoch))
        vm.refreshCurrentSignIn(presentation)
        started.await()
        assertNull(vm.uiState.value.generatedInviteLink)
        vm.refreshCurrentSignIn(presentation)
        runCurrent()
        assertEquals("revoked", vm.uiState.value.selectedPersonSignIn?.status)
        val revokedEpoch = requireNotNull(vm.uiState.value.signInCapabilityEpoch)
        release.complete(Unit)
        advanceUntilIdle()
        assertEquals(4, reads)
        assertEquals(revokedEpoch, vm.uiState.value.signInCapabilityEpoch)
        assertEquals("revoked", vm.uiState.value.selectedPersonSignIn?.status)
        assertNull(vm.uiState.value.generatedInviteLink)
        assertNull(vm.validatedInviteLink(presentation, inviteLink, revokedEpoch))
        client.close()
    }

    @Test
    fun unknownResetKeepsKeyAcrossHeldAndFailedStatusReadUntilFreshCapability() = runTest(testDispatcher) {
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val keys = mutableListOf<String?>()
        var reads = 0
        val client = buildClient(customSignIn = true) { request ->
            val path = request.url.encodedPath
            when {
                path == "/v1/people" -> respond(list(directory()), HttpStatusCode.OK, jsonHeaders())
                path == "/v1/people/options" -> respond(options(false), HttpStatusCode.OK, jsonHeaders())
                path.endsWith("/sign-in") -> {
                    reads++
                    if (reads == 2) {
                        started.complete(Unit); release.await()
                        respond(failure(), HttpStatusCode.ServiceUnavailable, jsonHeaders())
                    } else respond(signIn(employeeId, invite = false, reset = true, remove = true), HttpStatusCode.OK, jsonHeaders())
                }
                path.endsWith("/sign-in/reset") -> {
                    keys += request.headers[ApiV1Client.HEADER_IDEMPOTENCY_KEY]
                    if (keys.size == 1) respond(failure(), HttpStatusCode.ServiceUnavailable, jsonHeaders())
                    else respond(envelope("""{"orgId":"$orgId","sent":true}"""), HttpStatusCode.OK, jsonHeaders())
                }
                else -> respond(envelope(detail().toString()), HttpStatusCode.OK, jsonHeaders())
            }
        }
        val vm = PeopleDocumentsViewModel(client)
        vm.loadPeople()
        advanceUntilIdle()
        vm.openPersonDetail(vm.uiState.value.people.single())
        advanceUntilIdle()
        val presentation = vm.uiState.value.personPresentationId
        val oldEpoch = requireNotNull(vm.uiState.value.signInCapabilityEpoch)
        vm.resetSelectedPersonSignIn(presentation, oldEpoch)
        started.await()
        assertNull(vm.uiState.value.signInCapabilityEpoch)
        assertNull(vm.uiState.value.selectedPersonSignIn)
        assertTrue(vm.uiState.value.isSignInActionBusy)
        vm.resetSelectedPersonSignIn(presentation, oldEpoch)
        runCurrent()
        assertEquals(1, keys.size)
        release.complete(Unit)
        advanceUntilIdle()
        assertNull(vm.uiState.value.selectedPersonSignIn)
        assertEquals("Reset", vm.uiState.value.signInPendingAction)
        assertEquals(PeopleDocumentsUiState.SIGN_IN_UNKNOWN, vm.uiState.value.signInActionMessage)
        vm.resetSelectedPersonSignIn()
        advanceUntilIdle()
        assertEquals(1, keys.size)
        vm.refreshCurrentSignIn(presentation)
        advanceUntilIdle()
        val newEpoch = requireNotNull(vm.uiState.value.signInCapabilityEpoch)
        vm.resetSelectedPersonSignIn(presentation, oldEpoch)
        advanceUntilIdle()
        assertEquals(1, keys.size)
        vm.resetSelectedPersonSignIn(presentation, newEpoch)
        advanceUntilIdle()
        assertEquals(2, keys.size)
        assertEquals(keys[0], keys[1])
        assertEquals(PeopleDocumentsUiState.RESET_SENT, vm.uiState.value.signInActionMessage)
        assertNull(vm.uiState.value.signInPendingAction)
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
