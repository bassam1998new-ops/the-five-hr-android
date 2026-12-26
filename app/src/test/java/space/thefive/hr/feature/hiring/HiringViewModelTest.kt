package space.thefive.hr.feature.hiring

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
class HiringViewModelTest {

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

    @Test
    fun loadsBoardFiltersByStageAndSearchQueryAndRefusesPoolMove() = runTest(testDispatcher) {
        var moveCalls = 0
        val client = buildClient { request ->
            when {
                request.method == HttpMethod.Get && request.url.encodedPath == "/v1/hiring/board" -> respond(
                    """
                    {
                      "ok": true,
                      "data": {
                        "stages": [
                          {"key":"applied","label":"Applied","label_ar":"تم التقديم"},
                          {"key":"screen","label":"Screen","label_ar":"فرز"}
                        ],
                        "candidates": [
                          {"id":"c-1","application_id":"app-1","name":"Nadia Ali","headline":"Android Engineer","stage_key":"applied","stage_label":"Applied","role_title":"Mobile Dev","source":"LinkedIn","days_in_stage":4,"match_score":91,"application_version":"v1","warm":true},
                          {"id":"c-2","application_id":"app-2","name":"Omar Zayed","headline":"Product Designer","stage_key":"screen","stage_label":"Screen","role_title":"Designer","source":"Referral","days_in_stage":2,"match_score":84,"application_version":"v1"},
                          {"id":"c-pool","application_id":null,"name":"Mona Adel","headline":"QA Specialist","stage_key":null,"stage_label":"","source":"Careers"}
                        ],
                        "grantor_count": 3
                      }
                    }
                    """.trimIndent(),
                    HttpStatusCode.OK,
                    jsonHeaders(),
                )
                request.method == HttpMethod.Post && request.url.encodedPath.endsWith("/stage") -> {
                    moveCalls += 1
                    respond("{}", HttpStatusCode.OK, jsonHeaders())
                }
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }

        val vm = HiringViewModel(client, UndoController())
        vm.loadBoard()
        advanceUntilIdle()

        val initial = vm.uiState.value
        assertFalse(initial.isLoading)
        assertEquals(2, initial.stages.size)
        assertEquals(3, initial.candidates.size)
        assertEquals(3, initial.grantorCount)
        assertEquals(3, initial.filteredCandidates.size)

        // Stage filter
        vm.selectStage("screen")
        assertEquals(listOf("c-2"), vm.uiState.value.filteredCandidates.map { it.id })

        // Search query across name/headline/role/source
        vm.selectStage(null)
        vm.onSearchQueryChanged("linkedin")
        assertEquals(listOf("c-1"), vm.uiState.value.filteredCandidates.map { it.id })

        vm.onSearchQueryChanged("Product Designer")
        assertEquals(listOf("c-2"), vm.uiState.value.filteredCandidates.map { it.id })

        // Pool candidate cannot be moved
        val poolCandidate = initial.candidates.first { it.id == "c-pool" }
        assertTrue(poolCandidate.inPool)
        assertTrue(initial.availableMoveTargets(poolCandidate).isEmpty())

        vm.openCandidateDetail(poolCandidate)
        vm.openMoveStageSheet()
        assertFalse(vm.uiState.value.showMoveStageSheet)
        assertEquals(HiringUiState.ERROR_CANNOT_MOVE_POOL, vm.uiState.value.actionErrorMessage)

        vm.moveCandidateToStage(poolCandidate, "screen", savedMessage = "Moved")
        advanceUntilIdle()
        assertEquals(0, moveCalls)
        assertEquals(HiringUiState.ERROR_CANNOT_MOVE_POOL, vm.uiState.value.actionErrorMessage)
        client.close()
    }

    @Test
    fun moveStageSendsExpectedVersionIdempotencyKeyAndServerCompensatingUndoReverts() = runTest(testDispatcher) {
        val capturedBodies = mutableListOf<String>()
        val capturedIdempotency = mutableListOf<String?>()
        val client = buildClient { request ->
            val body = readBodyText(request.body)
            when {
                request.method == HttpMethod.Get && request.url.encodedPath == "/v1/hiring/board" -> respond(
                    """
                    {
                      "ok": true,
                      "data": {
                        "stages": [
                          {"key":"applied","label":"Applied"},
                          {"key":"interview","label":"Interview"}
                        ],
                        "candidates": [
                          {"id":"c-1","application_id":"app-1","name":"Nadia Ali","stage_key":"applied","stage_label":"Applied","application_version":"v1"}
                        ]
                      }
                    }
                    """.trimIndent(),
                    HttpStatusCode.OK,
                    jsonHeaders(),
                )
                request.method == HttpMethod.Post && request.url.encodedPath == "/v1/hiring/applications/app-1/stage" -> {
                    capturedBodies += body
                    capturedIdempotency += request.headers[ApiV1Client.HEADER_IDEMPOTENCY_KEY]
                    val toStage = if (capturedBodies.size == 1) "interview" else "applied"
                    val nextVer = if (capturedBodies.size == 1) "v2" else "v3"
                    respond(
                        """{"ok":true,"data":{"id":"app-1","status":"ok","stage_key":"$toStage","application_version":"$nextVer"}}""",
                        HttpStatusCode.OK,
                        jsonHeaders(),
                    )
                }
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }

        val undoController = UndoController()
        val vm = HiringViewModel(client, undoController)
        vm.loadBoard()
        advanceUntilIdle()

        val candidate = vm.uiState.value.candidates.first()
        vm.openCandidateDetail(candidate)
        vm.openMoveStageSheet()
        vm.onMoveNoteChanged("Great screening call")
        vm.moveCandidateToStage(candidate, "interview", savedMessage = "Moved to Interview", idempotencyKey = "idem-move-1")
        advanceUntilIdle()

        val afterMove = vm.uiState.value
        assertFalse(afterMove.showMoveStageSheet)
        assertEquals("interview", afterMove.candidates.first().stageKey)
        assertEquals("v2", afterMove.candidates.first().applicationVersion)
        assertEquals(UndoClass.SERVER_COMPENSATING, undoController.currentEvent.value?.undoClass)
        assertEquals("Moved to Interview", undoController.currentEvent.value?.message)
        assertTrue(capturedBodies[0].contains("\"stageKey\":\"interview\""))
        assertTrue(capturedBodies[0].contains("\"expectedVersion\":\"v1\""))
        assertTrue(capturedBodies[0].contains("\"note\":\"Great screening call\""))
        assertEquals("idem-move-1", capturedIdempotency[0])

        // Trigger Undo -> moves back to "applied" with expectedVersion "v2"
        undoController.performUndo()
        advanceUntilIdle()

        assertEquals(2, capturedBodies.size)
        assertTrue(capturedBodies[1].contains("\"stageKey\":\"applied\""))
        assertTrue(capturedBodies[1].contains("\"expectedVersion\":\"v2\""))
        assertEquals("applied", vm.uiState.value.candidates.first().stageKey)
        assertEquals("v3", vm.uiState.value.candidates.first().applicationVersion)
        client.close()
    }

    @Test
    fun conflict409OnStageMoveRefreshesBoardAndSetsConflictMarker() = runTest(testDispatcher) {
        var boardCalls = 0
        val client = buildClient { request ->
            when {
                request.method == HttpMethod.Get && request.url.encodedPath == "/v1/hiring/board" -> {
                    boardCalls += 1
                    val stage = if (boardCalls == 1) "applied" else "offer"
                    val ver = if (boardCalls == 1) "v1" else "v9"
                    respond(
                        """{"ok":true,"data":{"stages":[{"key":"applied","label":"Applied"},{"key":"interview","label":"Interview"},{"key":"offer","label":"Offer"}],"candidates":[{"id":"c-1","application_id":"app-1","name":"Nadia Ali","stage_key":"$stage","stage_label":"$stage","application_version":"$ver"}]}}""",
                        HttpStatusCode.OK,
                        jsonHeaders(),
                    )
                }
                request.method == HttpMethod.Post && request.url.encodedPath == "/v1/hiring/applications/app-1/stage" -> respond(
                    """{"ok":false,"error":{"code":"conflict","message":"Changed by colleague"}}""",
                    HttpStatusCode.Conflict,
                    jsonHeaders(),
                )
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }

        val vm = HiringViewModel(client, UndoController())
        vm.loadBoard()
        advanceUntilIdle()

        val candidate = vm.uiState.value.candidates.first()
        vm.openCandidateDetail(candidate)
        vm.openMoveStageSheet()
        vm.moveCandidateToStage(candidate, "interview", savedMessage = "Moved")
        advanceUntilIdle()

        val state = vm.uiState.value
        assertEquals(2, boardCalls)
        assertEquals(HiringUiState.ERROR_CONFLICT, state.errorMessage)
        assertEquals("offer", state.candidates.first().stageKey)
        assertEquals("v9", state.candidates.first().applicationVersion)
        assertNull(state.selectedCandidate)
        assertFalse(state.showMoveStageSheet)
        client.close()
    }

    @Test
    fun archiveRequiresConfirmRefreshesArchiveFiresUndoRestoreAndDirectRestoreWorks() = runTest(testDispatcher) {
        val capturedActions = mutableListOf<String>()
        var archivedOnServer = false
        val client = buildClient { request ->
            val pathWithQuery = request.url.encodedPath + if (request.url.encodedQuery.isNotBlank()) {
                "?${request.url.encodedQuery}"
            } else {
                ""
            }
            when {
                request.method == HttpMethod.Get && pathWithQuery == "/v1/hiring/board" -> respond(
                    """{"ok":true,"data":{"stages":[{"key":"applied","label":"Applied"}],"candidates":${if (archivedOnServer) "[]" else """[{"id":"c-1","application_id":"app-1","name":"Nadia Ali","stage_key":"applied","stage_label":"Applied","application_version":"v1"}]"""}}}""",
                    HttpStatusCode.OK,
                    jsonHeaders(),
                )
                request.method == HttpMethod.Get && pathWithQuery == "/v1/hiring/board?archived=true" -> respond(
                    """{"ok":true,"data":{"stages":[],"candidates":${if (archivedOnServer) """[{"id":"c-1","application_id":"app-1","name":"Nadia Ali","stage_key":"applied","stage_label":"Applied","archived":true,"application_version":"v2"}]""" else "[]"}}}""",
                    HttpStatusCode.OK,
                    jsonHeaders(),
                )
                request.method == HttpMethod.Post && request.url.encodedPath == "/v1/hiring/applications/app-1/archive" -> {
                    capturedActions += "archive:${request.headers[ApiV1Client.HEADER_IDEMPOTENCY_KEY]}:${readBodyText(request.body)}"
                    archivedOnServer = true
                    respond(
                        """{"ok":true,"data":{"id":"app-1","status":"archived","application_version":"v2"}}""",
                        HttpStatusCode.OK,
                        jsonHeaders(),
                    )
                }
                request.method == HttpMethod.Post && request.url.encodedPath == "/v1/hiring/applications/app-1/restore" -> {
                    capturedActions += "restore:${request.headers[ApiV1Client.HEADER_IDEMPOTENCY_KEY]}"
                    archivedOnServer = false
                    respond(
                        """{"ok":true,"data":{"id":"app-1","status":"restored","application_version":"v3"}}""",
                        HttpStatusCode.OK,
                        jsonHeaders(),
                    )
                }
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }

        val undoController = UndoController()
        val vm = HiringViewModel(client, undoController)
        vm.loadBoard()
        advanceUntilIdle()

        val candidate = vm.uiState.value.candidates.first()

        // Confirm without pending candidate is a no-op
        vm.confirmArchiveCandidate(savedMessage = "Archived")
        advanceUntilIdle()
        assertTrue(capturedActions.isEmpty())

        // Request archive opens confirm dialog
        vm.requestArchiveCandidate(candidate)
        assertEquals("c-1", vm.uiState.value.pendingArchiveCandidate?.id)
        vm.onArchiveReasonChanged("Withdrew")
        vm.confirmArchiveCandidate(savedMessage = "Archived candidate", idempotencyKey = "idem-arch-1")
        advanceUntilIdle()

        assertNull(vm.uiState.value.pendingArchiveCandidate)
        assertTrue(vm.uiState.value.candidates.isEmpty())
        assertEquals(listOf("c-1"), vm.uiState.value.archivedCandidates.map { it.id })
        assertEquals(UndoClass.SERVER_COMPENSATING, undoController.currentEvent.value?.undoClass)
        assertTrue(capturedActions[0].startsWith("archive:idem-arch-1:"))
        assertTrue(capturedActions[0].contains("Withdrew"))

        // Undo archive calls restore
        undoController.performUndo()
        advanceUntilIdle()
        assertTrue(capturedActions[1].startsWith("restore:"))
        assertEquals(listOf("c-1"), vm.uiState.value.candidates.map { it.id })
        assertTrue(vm.uiState.value.archivedCandidates.isEmpty())

        // Archive again then direct restore
        vm.requestArchiveCandidate(vm.uiState.value.candidates.first())
        vm.confirmArchiveCandidate(savedMessage = "Archived again", idempotencyKey = "idem-arch-2")
        advanceUntilIdle()
        assertEquals(listOf("c-1"), vm.uiState.value.archivedCandidates.map { it.id })

        vm.restoreCandidate(vm.uiState.value.archivedCandidates.first(), savedMessage = "Restored", idempotencyKey = "idem-rest-2")
        advanceUntilIdle()
        assertEquals("restore:idem-rest-2", capturedActions.last())
        assertTrue(vm.uiState.value.archivedCandidates.isEmpty())
        assertEquals(listOf("c-1"), vm.uiState.value.candidates.map { it.id })
        client.close()
    }

    @Test
    fun lazilyLoadsRolesInterviewsLinksAndArchiveTabsOnce() = runTest(testDispatcher) {
        val hitCounts = mutableMapOf<String, Int>()
        val client = buildClient { request ->
            val pathWithQuery = request.url.encodedPath + if (request.url.encodedQuery.isNotBlank()) {
                "?${request.url.encodedQuery}"
            } else {
                ""
            }
            hitCounts[pathWithQuery] = (hitCounts[pathWithQuery] ?: 0) + 1
            when (pathWithQuery) {
                "/v1/hiring/board" -> respond(
                    """{"ok":true,"data":{"stages":[{"key":"applied","label":"Applied"}],"candidates":[]}}""",
                    HttpStatusCode.OK,
                    jsonHeaders(),
                )
                "/v1/hiring/roles" -> respond(
                    """{"ok":true,"data":{"roles":[{"id":"r-1","title":"Backend Engineer","status":"open","vacancies":2,"applicants_count":10}]}}""",
                    HttpStatusCode.OK,
                    jsonHeaders(),
                )
                "/v1/hiring/interviews" -> respond(
                    """{"ok":true,"data":{"interviews":[{"id":"int-1","candidate_id":"c-1","candidate_name":"Laila","scheduled_at":"2026-12-30 14:00","mode":"video","status":"scheduled"}]}}""",
                    HttpStatusCode.OK,
                    jsonHeaders(),
                )
                "/v1/hiring/links" -> respond(
                    """{"ok":true,"data":{"links":[{"id":"lnk-1","label":"Careers","url":"https://thefive.space/jobs","active":true,"views_count":50,"applications_count":5}]}}""",
                    HttpStatusCode.OK,
                    jsonHeaders(),
                )
                "/v1/hiring/board?archived=true" -> respond(
                    """{"ok":true,"data":{"stages":[],"candidates":[{"id":"c-9","application_id":"app-9","name":"Sami","archived":true}]}}""",
                    HttpStatusCode.OK,
                    jsonHeaders(),
                )
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }

        val vm = HiringViewModel(client)
        vm.loadBoard()
        advanceUntilIdle()

        assertEquals(1, hitCounts["/v1/hiring/board"])
        assertNull(hitCounts["/v1/hiring/roles"])

        vm.selectTab(HiringSectionTab.Roles)
        advanceUntilIdle()
        vm.selectTab(HiringSectionTab.Roles)
        advanceUntilIdle()
        assertEquals(1, hitCounts["/v1/hiring/roles"])
        assertEquals("Backend Engineer", vm.uiState.value.roles.first().title)

        vm.selectTab(HiringSectionTab.Interviews)
        advanceUntilIdle()
        assertEquals(1, hitCounts["/v1/hiring/interviews"])
        assertEquals("Laila", vm.uiState.value.interviews.first().candidateName)

        vm.selectTab(HiringSectionTab.Links)
        advanceUntilIdle()
        assertEquals(1, hitCounts["/v1/hiring/links"])
        assertEquals("Careers", vm.uiState.value.links.first().label)

        vm.selectTab(HiringSectionTab.Archive)
        advanceUntilIdle()
        assertEquals(1, hitCounts["/v1/hiring/board?archived=true"])
        assertEquals("Sami", vm.uiState.value.archivedCandidates.first().name)
        client.close()
    }

    @Test
    fun forbidden403OpensRequestAccessDialogForHiringSection() = runTest(testDispatcher) {
        var capturedSection: String? = null
        val client = buildClient { request ->
            when {
                request.method == HttpMethod.Get && request.url.encodedPath == "/v1/hiring/board" -> respond(
                    """{"ok":false,"error":{"code":"forbidden","message":"Access denied"}}""",
                    HttpStatusCode.Forbidden,
                    jsonHeaders(),
                )
                request.method == HttpMethod.Post && request.url.encodedPath == "/v1/access-requests" -> {
                    val body = readBodyText(request.body)
                    if (body.contains("\"sectionKey\":\"hiring\"")) {
                        capturedSection = "hiring"
                    }
                    respond(
                        """{"ok":true,"data":{"id":"ar-hir-1","status":"pending"}}""",
                        HttpStatusCode.OK,
                        jsonHeaders(),
                    )
                }
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }

        val vm = HiringViewModel(client)
        vm.loadBoard()
        advanceUntilIdle()

        assertTrue(vm.uiState.value.isDenied)
        assertTrue(vm.uiState.value.showRequestAccessDialog)

        vm.submitAccessRequest("Recruiting coordinator access")
        advanceUntilIdle()

        assertEquals("hiring", capturedSection)
        assertTrue(vm.uiState.value.accessRequestPending)
        client.close()
    }
}
