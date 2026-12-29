package space.thefive.hr.feature.profile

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
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import space.thefive.hr.core.auth.AuthTokenOwner
import space.thefive.hr.core.auth.InMemoryRefreshTokenStore
import space.thefive.hr.core.network.ApiV1Client
import space.thefive.hr.core.settings.LocalePreferencesStore
import space.thefive.hr.core.ui.UndoClass
import space.thefive.hr.core.ui.UndoController

private class FakeLocalePreferencesStore : LocalePreferencesStore {
    private val state = MutableStateFlow(false)
    override val isArabic: Flow<Boolean> = state
    override suspend fun setArabic(arabic: Boolean) {
        state.value = arabic
    }
    override suspend fun clear() {
        state.value = false
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileViewModelTest {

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

    private fun HttpRequestData.bodyText(): String =
        (body as? TextContent)?.text.orEmpty()

    @Test
    fun sequentialStrictProfilePatchSendsOnlyChangedBranchesParsesChangedAndReloadsAuthoritativeGet() = runTest(testDispatcher) {
        val patchBodies = mutableListOf<String>()
        val patchKeys = mutableListOf<String>()
        var serverPhone = "+201000000001"
        var serverEmergName = "Mona"
        var serverEmergPhone = "+201000000002"
        var serverPreferred = ""
        var serverAddress = "Old Street"
        var getProfileCalls = 0

        val client = buildClient { request ->
            val path = request.url.encodedPath
            when {
                request.method == HttpMethod.Get && path == "/v1/profile" -> {
                    getProfileCalls++
                    respond(
                        content = """
                            {
                              "ok": true,
                              "data": {
                                "name": "Laila Hassan",
                                "email": "laila@example.com",
                                "position": "Designer",
                                "department": "Product",
                                "phone": "$serverPhone",
                                "emergencyContact": { "name": "$serverEmergName", "phone": "$serverEmergPhone" },
                                "preferredName": ${if (serverPreferred.isEmpty()) "null" else "\"$serverPreferred\""},
                                "homeAddress": "$serverAddress",
                                "emergencyRelationship": null
                              }
                            }
                        """.trimIndent(),
                        status = HttpStatusCode.OK,
                        headers = jsonHeaders(),
                    )
                }
                request.method == HttpMethod.Get && path == "/v1/requests/details" -> respond(
                    content = """{ "ok": true, "data": { "requests": [] } }""",
                    status = HttpStatusCode.OK,
                    headers = jsonHeaders(),
                )
                request.method == HttpMethod.Patch && path == "/v1/profile" -> {
                    val body = request.bodyText()
                    patchBodies.add(body)
                    patchKeys.add(request.headers[ApiV1Client.HEADER_IDEMPOTENCY_KEY].orEmpty())
                    val obj = Json.parseToJsonElement(body).jsonObject
                    // Enforce strict deployed contract: no locale, no avatarStoragePath, single union branch only.
                    assertFalse("locale must not be sent", "locale" in obj)
                    assertFalse("avatarStoragePath must not be sent", "avatarStoragePath" in obj)
                    when {
                        "phone" in obj -> {
                            assertEquals(setOf("phone"), obj.keys)
                            serverPhone = obj["phone"]!!.jsonPrimitive.content
                        }
                        "emergencyContact" in obj -> {
                            assertEquals(setOf("emergencyContact"), obj.keys)
                            val pair = obj["emergencyContact"]!!.jsonObject
                            assertEquals(setOf("name", "phone"), pair.keys)
                            serverEmergName = pair["name"]!!.jsonPrimitive.content
                            serverEmergPhone = pair["phone"]!!.jsonPrimitive.content
                        }
                        else -> {
                            assertTrue(obj.keys.all { it in setOf("preferredName", "homeAddress", "emergencyRelationship") })
                            assertTrue(obj.keys.isNotEmpty())
                            obj["preferredName"]?.jsonPrimitive?.content?.let { serverPreferred = it }
                            obj["homeAddress"]?.jsonPrimitive?.content?.let { serverAddress = it }
                        }
                    }
                    respond(
                        content = """{ "ok": true, "data": { "changed": true } }""",
                        status = HttpStatusCode.OK,
                        headers = jsonHeaders(),
                    )
                }
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }
        val undoController = UndoController()
        val vm = ProfileViewModel(client, FakeLocalePreferencesStore(), undoController)

        vm.loadProfile()
        advanceUntilIdle()
        assertEquals(1, getProfileCalls)

        vm.onPhoneChanged("+201099999999")
        vm.onEmergencyNameChanged("Karim")
        vm.onEmergencyPhoneChanged("+201088888888")
        vm.onPreferredNameChanged("Lolo")
        // Leave homeAddress unchanged ("Old Street") and emergencyRelationship unchanged ("")
        vm.saveProfile(idempotencyKey = "idem-profile-1")
        advanceUntilIdle()

        assertEquals(3, patchBodies.size)
        assertEquals("idem-profile-1", patchKeys[0])
        assertEquals(3, patchKeys.toSet().size)
        // Own details branch must only include changed key (`preferredName`), omitting unchanged `homeAddress`.
        val ownObj = Json.parseToJsonElement(patchBodies[2]).jsonObject
        assertEquals(setOf("preferredName"), ownObj.keys)
        // Authoritative GET must have been executed after PATCHes.
        assertEquals(2, getProfileCalls)
        assertEquals(ProfileSaveOutcome.Saved, vm.uiState.value.saveOutcome)
        assertEquals("+201099999999", vm.uiState.value.profile?.phone)
        assertEquals("Karim", vm.uiState.value.profile?.emergencyContact?.name)
        assertEquals("Lolo", vm.uiState.value.profile?.preferredName)
        assertNotNull(undoController.currentEvent.value)
        assertEquals(UndoClass.IRREVERSIBLE, undoController.currentEvent.value?.undoClass)
        assertNull(undoController.currentEvent.value?.onUndo)
        client.close()
    }

    @Test
    fun partialFailureRefreshesAuthoritativeStateAndPreservesUnsavedInputsWithoutFakeSavedToast() = runTest(testDispatcher) {
        var serverPhone = "+201000000001"
        var patchCount = 0
        val client = buildClient { request ->
            val path = request.url.encodedPath
            when {
                request.method == HttpMethod.Get && path == "/v1/profile" -> respond(
                    content = """
                        {
                          "ok": true,
                          "data": {
                            "name": "Laila Hassan",
                            "email": "laila@example.com",
                            "phone": "$serverPhone",
                            "emergencyContact": { "name": "Mona", "phone": "+201000000002" }
                          }
                        }
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = jsonHeaders(),
                )
                request.method == HttpMethod.Get && path == "/v1/requests/details" -> respond(
                    content = """{ "ok": true, "data": { "requests": [] } }""",
                    status = HttpStatusCode.OK,
                    headers = jsonHeaders(),
                )
                request.method == HttpMethod.Patch && path == "/v1/profile" -> {
                    patchCount++
                    val obj = Json.parseToJsonElement(request.bodyText()).jsonObject
                    if ("phone" in obj) {
                        serverPhone = "+201099999999"
                        respond(
                            content = """{ "ok": true, "data": { "changed": true } }""",
                            status = HttpStatusCode.OK,
                            headers = jsonHeaders(),
                        )
                    } else {
                        respond(
                            content = """{ "ok": false, "error": { "code": "validation_error", "message": "Enter a contact number of 7 to 15 digits." } }""",
                            status = HttpStatusCode.BadRequest,
                            headers = jsonHeaders(),
                        )
                    }
                }
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }
        val undoController = UndoController()
        val vm = ProfileViewModel(client, FakeLocalePreferencesStore(), undoController)
        vm.loadProfile()
        advanceUntilIdle()

        vm.onPhoneChanged("+201099999999")
        vm.onEmergencyPhoneChanged("123")
        vm.saveProfile()
        advanceUntilIdle()

        assertEquals(2, patchCount)
        assertEquals(ProfileSaveOutcome.PartialFailure, vm.uiState.value.saveOutcome)
        assertEquals("+201099999999", vm.uiState.value.profile?.phone)
        assertEquals("+201000000002", vm.uiState.value.profile?.emergencyContact?.phone)
        // Keep user's failing input so they can fix it, and surface truthful partial failure.
        assertEquals("123", vm.uiState.value.emergencyPhoneInput)
        assertTrue(vm.uiState.value.errorMessage.orEmpty().contains("phone"))
        assertTrue(vm.uiState.value.errorMessage.orEmpty().contains("7 to 15 digits"))
        assertNull(undoController.currentEvent.value)
        client.close()
    }

    @Test
    fun reloadFailureAfterPatchDoesNotFabricateLocalSavedProfile() = runTest(testDispatcher) {
        var getCalls = 0
        val client = buildClient { request ->
            val path = request.url.encodedPath
            when {
                request.method == HttpMethod.Get && path == "/v1/profile" -> {
                    getCalls++
                    if (getCalls == 1) {
                        respond(
                            content = """{ "ok": true, "data": { "name": "Laila Hassan", "phone": "+201000000001" } }""",
                            status = HttpStatusCode.OK,
                            headers = jsonHeaders(),
                        )
                    } else {
                        respond(
                            content = """{ "ok": false, "error": { "code": "unavailable", "message": "Temporary reload error" } }""",
                            status = HttpStatusCode.ServiceUnavailable,
                            headers = jsonHeaders(),
                        )
                    }
                }
                request.method == HttpMethod.Get && path == "/v1/requests/details" -> respond(
                    content = """{ "ok": true, "data": { "requests": [] } }""",
                    status = HttpStatusCode.OK,
                    headers = jsonHeaders(),
                )
                request.method == HttpMethod.Patch && path == "/v1/profile" -> respond(
                    content = """{ "ok": true, "data": { "changed": true } }""",
                    status = HttpStatusCode.OK,
                    headers = jsonHeaders(),
                )
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }
        val undoController = UndoController()
        val vm = ProfileViewModel(client, FakeLocalePreferencesStore(), undoController)
        vm.loadProfile()
        advanceUntilIdle()

        vm.onPhoneChanged("+201099999999")
        vm.saveProfile()
        advanceUntilIdle()

        assertEquals(ProfileSaveOutcome.ReloadFailed, vm.uiState.value.saveOutcome)
        // Must NOT fabricate local saved profile on GET failure.
        assertEquals("+201000000001", vm.uiState.value.profile?.phone)
        assertNotNull(vm.uiState.value.errorMessage)
        assertNull(undoController.currentEvent.value)
        client.close()
    }

    @Test
    fun noOpSaveSendsZeroPatchRequestsAndNoToast() = runTest(testDispatcher) {
        var patchCalls = 0
        val client = buildClient { request ->
            val path = request.url.encodedPath
            when {
                request.method == HttpMethod.Get && path == "/v1/profile" -> respond(
                    content = """{ "ok": true, "data": { "name": "Laila Hassan", "phone": "+201000000001" } }""",
                    status = HttpStatusCode.OK,
                    headers = jsonHeaders(),
                )
                request.method == HttpMethod.Get && path == "/v1/requests/details" -> respond(
                    content = """{ "ok": true, "data": { "requests": [] } }""",
                    status = HttpStatusCode.OK,
                    headers = jsonHeaders(),
                )
                request.method == HttpMethod.Patch -> {
                    patchCalls++
                    respond("""{ "ok": true, "data": { "changed": false } }""", HttpStatusCode.OK, jsonHeaders())
                }
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }
        val undoController = UndoController()
        val vm = ProfileViewModel(client, FakeLocalePreferencesStore(), undoController)
        vm.loadProfile()
        advanceUntilIdle()

        vm.saveProfile()
        advanceUntilIdle()

        assertEquals(0, patchCalls)
        assertEquals(ProfileSaveOutcome.NoChanges, vm.uiState.value.saveOutcome)
        assertNull(undoController.currentEvent.value)
        client.close()
    }

    @Test
    fun networkFailureDuringSaveThatActuallyCommittedRecoversAuthoritativeSavedState() = runTest(testDispatcher) {
        var getCalls = 0
        val client = buildClient { request ->
            val path = request.url.encodedPath
            when {
                request.method == HttpMethod.Get && path == "/v1/profile" -> {
                    getCalls++
                    val phone = if (getCalls == 1) "+201000000001" else "+201099999999"
                    respond(
                        content = """{ "ok": true, "data": { "name": "Laila Hassan", "phone": "$phone" } }""",
                        status = HttpStatusCode.OK,
                        headers = jsonHeaders(),
                    )
                }
                request.method == HttpMethod.Get && path == "/v1/requests/details" -> respond(
                    content = """{ "ok": true, "data": { "requests": [] } }""",
                    status = HttpStatusCode.OK,
                    headers = jsonHeaders(),
                )
                request.method == HttpMethod.Patch && path == "/v1/profile" -> {
                    throw java.io.IOException("Connection reset after server commit")
                }
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }
        val undoController = UndoController()
        val vm = ProfileViewModel(client, FakeLocalePreferencesStore(), undoController)
        vm.loadProfile()
        advanceUntilIdle()

        vm.onPhoneChanged("+201099999999")
        vm.saveProfile()
        advanceUntilIdle()

        assertEquals(2, getCalls)
        assertEquals(ProfileSaveOutcome.Saved, vm.uiState.value.saveOutcome)
        assertEquals("+201099999999", vm.uiState.value.profile?.phone)
        assertNull(vm.uiState.value.errorMessage)
        assertNotNull(undoController.currentEvent.value)
        client.close()
    }

    @Test
    fun networkFailureDuringSaveWhenReloadAlsoFailsMarksUncertainWithoutFakeSaved() = runTest(testDispatcher) {
        var getCalls = 0
        val client = buildClient { request ->
            val path = request.url.encodedPath
            when {
                request.method == HttpMethod.Get && path == "/v1/profile" -> {
                    getCalls++
                    if (getCalls == 1) {
                        respond(
                            content = """{ "ok": true, "data": { "name": "Laila Hassan", "phone": "+201000000001" } }""",
                            status = HttpStatusCode.OK,
                            headers = jsonHeaders(),
                        )
                    } else {
                        throw java.io.IOException("Still offline")
                    }
                }
                request.method == HttpMethod.Get && path == "/v1/requests/details" -> respond(
                    content = """{ "ok": true, "data": { "requests": [] } }""",
                    status = HttpStatusCode.OK,
                    headers = jsonHeaders(),
                )
                request.method == HttpMethod.Patch && path == "/v1/profile" -> {
                    throw java.io.IOException("Socket timeout")
                }
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }
        val undoController = UndoController()
        val vm = ProfileViewModel(client, FakeLocalePreferencesStore(), undoController)
        vm.loadProfile()
        advanceUntilIdle()

        vm.onPhoneChanged("+201099999999")
        vm.saveProfile()
        advanceUntilIdle()

        assertEquals(ProfileSaveOutcome.Uncertain, vm.uiState.value.saveOutcome)
        assertEquals("+201000000001", vm.uiState.value.profile?.phone)
        assertEquals("+201099999999", vm.uiState.value.phoneInput)
        assertTrue(vm.uiState.value.errorMessage.orEmpty().contains("could not confirm", ignoreCase = true))
        assertNull(undoController.currentEvent.value)
        client.close()
    }

    @Test
    fun networkFailureDuringSaveWhenReloadShowsUncommittedMarksUncertainAndKeepsInput() = runTest(testDispatcher) {
        val client = buildClient { request ->
            val path = request.url.encodedPath
            when {
                request.method == HttpMethod.Get && path == "/v1/profile" -> respond(
                    content = """{ "ok": true, "data": { "name": "Laila Hassan", "phone": "+201000000001" } }""",
                    status = HttpStatusCode.OK,
                    headers = jsonHeaders(),
                )
                request.method == HttpMethod.Get && path == "/v1/requests/details" -> respond(
                    content = """{ "ok": true, "data": { "requests": [] } }""",
                    status = HttpStatusCode.OK,
                    headers = jsonHeaders(),
                )
                request.method == HttpMethod.Patch && path == "/v1/profile" -> {
                    throw java.io.IOException("Connection dropped before commit")
                }
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }
        val undoController = UndoController()
        val vm = ProfileViewModel(client, FakeLocalePreferencesStore(), undoController)
        vm.loadProfile()
        advanceUntilIdle()

        vm.onPhoneChanged("+201099999999")
        vm.saveProfile()
        advanceUntilIdle()

        assertEquals(ProfileSaveOutcome.Uncertain, vm.uiState.value.saveOutcome)
        assertEquals("+201000000001", vm.uiState.value.profile?.phone)
        assertEquals("+201099999999", vm.uiState.value.phoneInput)
        assertTrue(vm.uiState.value.errorMessage.orEmpty().contains("not saved", ignoreCase = true))
        assertNull(undoController.currentEvent.value)
        client.close()
    }

    @Test
    fun openCheckinRecordLoadsDeployedExportAndDismissesCleanly() = runTest(testDispatcher) {
        val client = buildClient { request ->
            if (request.method == HttpMethod.Get && request.url.encodedPath == "/v1/profile/checkin-record") {
                respond(
                    content = """
                        {
                          "ok": true,
                          "data": {
                            "attempts": [
                              {
                                "id": "11111111-1111-4111-8111-111111111111",
                                "kind": "check_in",
                                "status": "accepted",
                                "reason": null,
                                "receivedAt": "2026-12-28T07:04:00Z",
                                "localDate": "2026-12-28",
                                "distanceM": 12.5,
                                "accuracyM": 8.0,
                                "decidedAt": "2026-12-28T07:04:01Z",
                                "decisionReason": null
                              }
                            ],
                            "consents": [
                              {
                                "id": "22222222-2222-4222-8222-222222222222",
                                "noticeVersion": "2.0",
                                "localeShown": "en",
                                "createdAt": "2026-12-01T09:00:00Z",
                                "withdrawnAt": null,
                                "withdrawalReason": null
                              }
                            ],
                            "truncated": false
                          }
                        }
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = jsonHeaders(),
                )
            } else {
                respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }
        val vm = ProfileViewModel(client, FakeLocalePreferencesStore())
        vm.openCheckinRecord()
        advanceUntilIdle()

        assertTrue(vm.uiState.value.showCheckinRecordSheet)
        assertFalse(vm.uiState.value.isLoadingCheckinRecord)
        assertEquals(1, vm.uiState.value.checkinRecord?.attempts?.size)
        assertEquals(1, vm.uiState.value.checkinRecord?.consents?.size)
        assertNull(vm.uiState.value.checkinRecordError)

        vm.dismissCheckinRecord()
        assertFalse(vm.uiState.value.showCheckinRecordSheet)
        client.close()
    }

    @Test
    fun toggleLanguageFlipsArabicPreference() = runTest(testDispatcher) {
        val prefs = FakeLocalePreferencesStore()
        val client = buildClient { respond("{}", HttpStatusCode.NotFound, jsonHeaders()) }
        val vm = ProfileViewModel(client, prefs)

        advanceUntilIdle()
        assertEquals(false, vm.uiState.value.isArabic)

        vm.toggleLanguage()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isArabic)
        client.close()
    }
}
