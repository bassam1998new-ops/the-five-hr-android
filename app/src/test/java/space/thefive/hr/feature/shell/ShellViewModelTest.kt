package space.thefive.hr.feature.shell

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import space.thefive.hr.core.auth.AuthTokenOwner
import space.thefive.hr.core.auth.InMemoryRefreshTokenStore
import space.thefive.hr.core.network.ApiV1Client
import space.thefive.hr.core.settings.LocalePreferencesStore
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class ShellViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    private class FakeLocalePreferences(initialArabic: Boolean = false) : LocalePreferencesStore {
        private val flow = MutableStateFlow(initialArabic)
        override val isArabic: Flow<Boolean> = flow
        override suspend fun setArabic(arabic: Boolean) {
            flow.value = arabic
        }
        override suspend fun clear() {
            flow.value = false
        }
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun togglesLanguageAndPersistsToStore() = runTest(testDispatcher) {
        val prefs = FakeLocalePreferences(initialArabic = false)
        val engine = MockEngine(
            MockEngineConfig().apply {
                dispatcher = testDispatcher
                addHandler {
                    respond(
                        content = """{"ok":true,"data":{"status":"ok"},"request_id":"req-1"}""",
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                    )
                }
            },
        )
        val client = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = AuthTokenOwner(InMemoryRefreshTokenStore()),
            languageProvider = { prefs.currentLanguageTag() },
            engine = engine,
        )

        val vm = ShellViewModel(
            localePreferences = prefs,
            apiClient = client,
            isStagingBuild = true,
            apiV1Url = "https://api.staging.thefive.space",
        )

        advanceUntilIdle()
        assertFalse(vm.uiState.value.isArabic)
        assertTrue(vm.uiState.value.apiStatus is ShellApiStatus.Live)

        vm.toggleLanguage()
        advanceUntilIdle()

        assertTrue(vm.uiState.value.isArabic)
        assertEquals("ar", prefs.currentLanguageTag())
        client.close()
    }

    @Test
    fun handlesNetworkFailureGracefullyAsOffline() = runTest(testDispatcher) {
        val prefs = FakeLocalePreferences()
        val engine = MockEngine(
            MockEngineConfig().apply {
                dispatcher = testDispatcher
                addHandler {
                    throw IOException("offline")
                }
            },
        )
        val client = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = AuthTokenOwner(InMemoryRefreshTokenStore()),
            requestIdProvider = { "req-off" },
            engine = engine,
        )

        val vm = ShellViewModel(
            localePreferences = prefs,
            apiClient = client,
            isStagingBuild = true,
            apiV1Url = "https://api.staging.thefive.space",
        )

        advanceUntilIdle()
        val status = vm.uiState.value.apiStatus
        assertTrue(status is ShellApiStatus.Offline)
        assertEquals("req-off", (status as ShellApiStatus.Offline).requestId)
        client.close()
    }
}
