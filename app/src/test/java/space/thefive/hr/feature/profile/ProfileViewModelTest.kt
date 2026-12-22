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
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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

    @Test
    fun fetchEditAndSaveProfileSendsIdempotencyKeyAndShowsUndoToast() = runTest(testDispatcher) {
        var capturedPatch: HttpRequestData? = null
        val client = buildClient { request ->
            when (request.method) {
                HttpMethod.Get -> respond(
                    content = """
                        {
                          "ok": true,
                          "data": {
                            "id": "p-1",
                            "displayName": "Laila Hassan",
                            "email": "laila@example.com",
                            "role": "employee",
                            "phone": "+201000000001",
                            "emergencyContact": { "name": "Mona", "phone": "+201000000002" },
                            "locale": "en"
                          }
                        }
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = jsonHeaders(),
                )
                HttpMethod.Patch -> {
                    capturedPatch = request
                    respond(
                        content = """
                            {
                              "ok": true,
                              "data": {
                                "id": "p-1",
                                "displayName": "Laila Hassan",
                                "email": "laila@example.com",
                                "role": "employee",
                                "phone": "+201099999999",
                                "emergencyContact": { "name": "Karim", "phone": "+201088888888" },
                                "locale": "en"
                              }
                            }
                        """.trimIndent(),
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
        assertEquals("+201000000001", vm.uiState.value.phoneInput)

        vm.onPhoneChanged("+201099999999")
        vm.onEmergencyNameChanged("Karim")
        vm.onEmergencyPhoneChanged("+201088888888")
        vm.saveProfile(idempotencyKey = "idem-profile-1")
        advanceUntilIdle()

        val req = checkNotNull(capturedPatch)
        assertEquals(HttpMethod.Patch, req.method)
        assertEquals("idem-profile-1", req.headers[ApiV1Client.HEADER_IDEMPOTENCY_KEY])
        assertEquals("+201099999999", vm.uiState.value.profile?.phone)
        assertNotNull(undoController.currentEvent.value)
        assertEquals(UndoClass.SERVER_COMPENSATING, undoController.currentEvent.value?.undoClass)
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
