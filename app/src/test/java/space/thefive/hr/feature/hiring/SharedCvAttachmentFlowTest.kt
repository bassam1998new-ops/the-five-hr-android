package space.thefive.hr.feature.hiring

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.respond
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
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import space.thefive.hr.core.auth.AuthTokenOwner
import space.thefive.hr.core.auth.InMemoryRefreshTokenStore
import space.thefive.hr.core.network.ApiV1Client
import space.thefive.hr.core.network.HiringCandidateItem
import space.thefive.hr.core.network.SignedUploadClient
import space.thefive.hr.core.ui.UndoClass
import space.thefive.hr.core.ui.UndoController

@OptIn(ExperimentalCoroutinesApi::class)
class SharedCvAttachmentFlowTest {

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

    @Test
    fun canonicalShareCvUploadsViaSignedUrlAndAttachesToSelectedCandidate() = runTest(testDispatcher) {
        val candidateId = "11111111-1111-4111-8111-111111111111"
        val userId = "22222222-2222-4222-8222-222222222222"
        val storagePath = "$userId/$candidateId/1735400000_cv.pdf"
        val pdfBytes = "%PDF-1.4\nfake-staging-test-cv".toByteArray()

        var signBodyText: String? = null
        var storagePutBytes: ByteArray? = null
        var storagePutAuthHeader: String? = null
        var attachBodyText: String? = null

        val apiEngine = MockEngine(
            MockEngineConfig().apply {
                dispatcher = testDispatcher
                addHandler { req ->
                    val path = req.url.encodedPath
                    when {
                        req.method == HttpMethod.Get && path == "/v1/hiring/candidates/$candidateId/cv" -> respond(
                            content = """{ "ok": true, "data": { "canUpload": true, "canOpen": false } }""",
                            status = HttpStatusCode.OK,
                            headers = jsonHeaders(),
                        )
                        req.method == HttpMethod.Post && path == "/v1/uploads/sign" -> {
                            signBodyText = (req.body as? TextContent)?.text
                            respond(
                                content = """
                                    {
                                      "ok": true,
                                      "data": {
                                        "uploadUrl": "https://storage.example.test/cv-documents/$storagePath?sig=ok",
                                        "storagePath": "$storagePath",
                                        "bucket": "cv-documents",
                                        "method": "PUT",
                                        "expiresInSeconds": 300,
                                        "maxBytes": 10485760
                                      }
                                    }
                                """.trimIndent(),
                                status = HttpStatusCode.OK,
                                headers = jsonHeaders(),
                            )
                        }
                        req.method == HttpMethod.Post && path == "/v1/hiring/candidates/$candidateId/cv" -> {
                            attachBodyText = (req.body as? TextContent)?.text
                            respond(
                                content = """{ "ok": true, "data": { "id": "$candidateId" } }""",
                                status = HttpStatusCode.OK,
                                headers = jsonHeaders(),
                            )
                        }
                        else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
                    }
                }
            },
        )
        val storageEngine = MockEngine(
            MockEngineConfig().apply {
                dispatcher = testDispatcher
                addHandler { req ->
                    storagePutAuthHeader = req.headers[HttpHeaders.Authorization]
                    storagePutBytes = (req.body as OutgoingContent.ByteArrayContent).bytes()
                    respond("", HttpStatusCode.OK)
                }
            },
        )
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore()).apply {
            setSessionTokens("acc-token", "ref-token", persistRefresh = false)
        }
        val apiClient = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = owner,
            engine = apiEngine,
        )
        val uploader = SignedUploadClient(apiClient = apiClient, engine = storageEngine)
        val undoController = UndoController()
        val vm = HiringViewModel(apiClient, undoController, uploader)

        val shared = SharedCvAttachment(
            uriString = "content://com.example.files/resume.pdf",
            fileName = "Nadia_Resume.pdf",
            mimeType = SharedCvAttachmentResolver.MIME_PDF,
            sizeBytes = pdfBytes.size.toLong(),
        )
        vm.setPendingSharedCv(shared)
        vm.openCandidateDetail(HiringCandidateItem(id = candidateId, name = "Nadia Hassan"))
        advanceUntilIdle()

        assertTrue(vm.uiState.value.selectedCandidateCanUploadCv)
        assertEquals(shared, vm.uiState.value.pendingSharedCv)

        vm.attachPendingCvToSelectedCandidate(
            readBytes = { uri ->
                assertEquals(shared.uriString, uri)
                Result.success(pdfBytes)
            },
            attachedMessage = "CV attached",
            idempotencyKey = "idem-cv-1",
        )
        advanceUntilIdle()

        // Verify deployed 212 `/v1/uploads/sign` schema keys strictly.
        val signObj = Json.parseToJsonElement(checkNotNull(signBodyText)).jsonObject
        assertEquals("candidate_cv", signObj["purpose"]?.jsonPrimitive?.content)
        assertEquals("Nadia_Resume.pdf", signObj["filename"]?.jsonPrimitive?.content)
        assertEquals("application/pdf", signObj["contentType"]?.jsonPrimitive?.content)
        assertEquals(pdfBytes.size.toString(), signObj["byteSize"]?.jsonPrimitive?.content)
        assertEquals(candidateId, signObj["candidateId"]?.jsonPrimitive?.content)

        // Verify direct storage PUT without Authorization leakage.
        assertNull(storagePutAuthHeader)
        assertArrayEquals(pdfBytes, storagePutBytes)

        // Verify canonical attach body.
        val attachObj = Json.parseToJsonElement(checkNotNull(attachBodyText)).jsonObject
        assertEquals(storagePath, attachObj["storagePath"]?.jsonPrimitive?.content)

        // Attachment cleared only after full 3-step success.
        assertNull(vm.uiState.value.pendingSharedCv)
        assertNull(vm.uiState.value.actionErrorMessage)
        assertEquals(UndoClass.IRREVERSIBLE, undoController.currentEvent.value?.undoClass)
        assertEquals("CV attached", undoController.currentEvent.value?.message)

        uploader.close()
        apiClient.close()
    }

    @Test
    fun failedUriReadPreservesAttachmentAndNeverFakesUpload() = runTest(testDispatcher) {
        val candidateId = "11111111-1111-4111-8111-111111111111"
        var networkCalls = 0
        val apiEngine = MockEngine(
            MockEngineConfig().apply {
                dispatcher = testDispatcher
                addHandler { req ->
                    if (req.url.encodedPath.endsWith("/cv") && req.method == HttpMethod.Get) {
                        respond("""{ "ok": true, "data": { "canUpload": true, "canOpen": false } }""", HttpStatusCode.OK, jsonHeaders())
                    } else if (req.url.encodedPath == "/v1/hiring/candidates/$candidateId" && req.method == HttpMethod.Get) {
                        respond("""{ "ok": true, "data": { "candidate": { "id": "$candidateId", "name": "Nadia Hassan" }, "applications": [] } }""", HttpStatusCode.OK, jsonHeaders())
                    } else {
                        networkCalls++
                        respond("{}", HttpStatusCode.InternalServerError, jsonHeaders())
                    }
                }
            },
        )
        val storageEngine = MockEngine(MockEngineConfig().apply { dispatcher = testDispatcher; addHandler { respond("", HttpStatusCode.OK) } })
        val apiClient = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = AuthTokenOwner(InMemoryRefreshTokenStore()),
            engine = apiEngine,
        )
        val uploader = SignedUploadClient(apiClient = apiClient, engine = storageEngine)
        val undoController = UndoController()
        val vm = HiringViewModel(apiClient, undoController, uploader)

        val shared = SharedCvAttachment(
            uriString = "content://com.example.files/missing.pdf",
            fileName = "Missing.pdf",
            mimeType = SharedCvAttachmentResolver.MIME_PDF,
        )
        vm.setPendingSharedCv(shared)
        vm.openCandidateDetail(HiringCandidateItem(id = candidateId, name = "Nadia Hassan"))
        advanceUntilIdle()

        vm.attachPendingCvToSelectedCandidate(
            readBytes = { Result.failure(IllegalStateException("Permission expired for URI")) },
        )
        advanceUntilIdle()

        assertEquals(0, networkCalls)
        assertEquals(shared, vm.uiState.value.pendingSharedCv)
        assertNotNull(vm.uiState.value.actionErrorMessage)
        assertTrue(vm.uiState.value.actionErrorMessage!!.contains("Permission expired"))
        assertNull(undoController.currentEvent.value)

        uploader.close()
        apiClient.close()
    }

    @Test
    fun cvUploadStaysDisabledOnRightsFailureOrNetworkErrorAndNeverCallsSign() = runTest(testDispatcher) {
        val candidateId = "11111111-1111-4111-8111-111111111111"
        var signCalls = 0
        var rightsMode = "network_error"

        val apiEngine = MockEngine(
            MockEngineConfig().apply {
                dispatcher = testDispatcher
                addHandler { req ->
                    val path = req.url.encodedPath
                    when {
                        req.method == HttpMethod.Get && path == "/v1/hiring/candidates/$candidateId/cv" -> when (rightsMode) {
                            "network_error" -> throw java.io.IOException("Offline")
                            "server_500" -> respond(
                                """{ "ok": false, "error": { "code": "unavailable", "message": "Service error" } }""",
                                HttpStatusCode.InternalServerError,
                                jsonHeaders(),
                            )
                            else -> respond(
                                """{ "ok": true, "data": { "canUpload": false, "canOpen": true } }""",
                                HttpStatusCode.OK,
                                jsonHeaders(),
                            )
                        }
                        path == "/v1/uploads/sign" -> {
                            signCalls++
                            respond("{}", HttpStatusCode.InternalServerError, jsonHeaders())
                        }
                        else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
                    }
                }
            },
        )
        val storageEngine = MockEngine(MockEngineConfig().apply { dispatcher = testDispatcher; addHandler { respond("", HttpStatusCode.OK) } })
        val apiClient = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = AuthTokenOwner(InMemoryRefreshTokenStore()),
            engine = apiEngine,
        )
        val uploader = SignedUploadClient(apiClient = apiClient, engine = storageEngine)
        val vm = HiringViewModel(apiClient, null, uploader)
        val shared = SharedCvAttachment(
            uriString = "content://com.example.files/cv.pdf",
            fileName = "CV.pdf",
            mimeType = SharedCvAttachmentResolver.MIME_PDF,
        )

        // Default fail-closed state before any check runs
        assertEquals(false, vm.uiState.value.selectedCandidateCanUploadCv)
        assertEquals(false, vm.uiState.value.canAttachSharedCvNow)

        // 1. Network error on rights check -> fail closed
        vm.setPendingSharedCv(shared)
        vm.openCandidateDetail(HiringCandidateItem(id = candidateId, name = "Nadia Hassan"))
        advanceUntilIdle()
        assertEquals(false, vm.uiState.value.selectedCandidateCanUploadCv)
        assertEquals(false, vm.uiState.value.selectedCandidateCvRightsChecked)
        assertEquals(false, vm.uiState.value.canAttachSharedCvNow)
        vm.attachPendingCvToSelectedCandidate(readBytes = { Result.success("%PDF-1.4".toByteArray()) })
        advanceUntilIdle()
        assertEquals(0, signCalls)

        // 2. HTTP 500 on rights check -> fail closed
        rightsMode = "server_500"
        vm.openCandidateDetail(HiringCandidateItem(id = candidateId, name = "Nadia Hassan"))
        advanceUntilIdle()
        assertEquals(false, vm.uiState.value.selectedCandidateCanUploadCv)
        assertEquals(false, vm.uiState.value.canAttachSharedCvNow)
        vm.attachPendingCvToSelectedCandidate(readBytes = { Result.success("%PDF-1.4".toByteArray()) })
        advanceUntilIdle()
        assertEquals(0, signCalls)

        // 3. Explicit server denial (`canUpload = false`) -> stays disabled
        rightsMode = "denied"
        vm.openCandidateDetail(HiringCandidateItem(id = candidateId, name = "Nadia Hassan"))
        advanceUntilIdle()
        assertEquals(false, vm.uiState.value.selectedCandidateCanUploadCv)
        assertEquals(true, vm.uiState.value.selectedCandidateCvRightsChecked)
        assertEquals(false, vm.uiState.value.canAttachSharedCvNow)
        vm.attachPendingCvToSelectedCandidate(readBytes = { Result.success("%PDF-1.4".toByteArray()) })
        advanceUntilIdle()
        assertEquals(0, signCalls)

        uploader.close()
        apiClient.close()
    }
}
