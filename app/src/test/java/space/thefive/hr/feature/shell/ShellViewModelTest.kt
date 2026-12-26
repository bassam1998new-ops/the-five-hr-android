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
import space.thefive.hr.core.config.AppGateDecision
import space.thefive.hr.core.config.UpgradeRequiredSignal
import space.thefive.hr.core.network.ApiV1Client
import space.thefive.hr.core.settings.LocalePreferencesStore
import space.thefive.hr.core.settings.UpdateBannerPreferencesStore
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

    private class FakeUpdateBannerPreferences(initialCode: Int? = null) : UpdateBannerPreferencesStore {
        private val flow = MutableStateFlow(initialCode)
        override val dismissedRecommendedCode: Flow<Int?> = flow
        override suspend fun dismissRecommendedCode(code: Int) {
            flow.value = code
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
                addHandler { request ->
                    if (request.url.encodedPath == "/v1/config") {
                        respond(
                            content = """{"ok":true,"data":{"platform":"android","minSupportedCode":1,"recommendedCode":1,"latestCode":1,"latestName":"1.0.0","updateUrl":"","maintenanceEnabled":false},"request_id":"req-cfg"}""",
                            status = HttpStatusCode.OK,
                            headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                        )
                    } else {
                        respond(
                            content = """{"ok":true,"data":{"status":"ok"},"request_id":"req-1"}""",
                            status = HttpStatusCode.OK,
                            headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                        )
                    }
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
            currentVersionCode = 1,
        )

        advanceUntilIdle()
        assertFalse(vm.uiState.value.isArabic)
        assertTrue(vm.uiState.value.apiStatus is ShellApiStatus.Live)
        assertEquals(AppGateDecision.Allowed, vm.uiState.value.gateDecision)

        vm.toggleLanguage()
        advanceUntilIdle()

        assertTrue(vm.uiState.value.isArabic)
        assertEquals("ar", prefs.currentLanguageTag())
        client.close()
    }

    @Test
    fun handlesNetworkFailureGracefullyAsOfflineAndFailsOpen() = runTest(testDispatcher) {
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
            currentVersionCode = 1,
        )

        advanceUntilIdle()
        val status = vm.uiState.value.apiStatus
        assertTrue(status is ShellApiStatus.Offline)
        assertEquals("req-off", (status as ShellApiStatus.Offline).requestId)
        assertEquals(AppGateDecision.Allowed, vm.uiState.value.gateDecision)
        client.close()
    }

    @Test
    fun evaluatesForceUpdateGateFromConfig() = runTest(testDispatcher) {
        val prefs = FakeLocalePreferences()
        val engine = MockEngine(
            MockEngineConfig().apply {
                dispatcher = testDispatcher
                addHandler { request ->
                    if (request.url.encodedPath == "/v1/config") {
                        respond(
                            content = """{"ok":true,"data":{"platform":"android","minSupportedCode":10,"recommendedCode":12,"latestCode":12,"latestName":"1.2.0","updateUrl":"https://staging.example.com/app.apk","maintenanceEnabled":false},"request_id":"req-cfg"}""",
                            status = HttpStatusCode.OK,
                            headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                        )
                    } else {
                        respond(
                            content = """{"ok":true,"data":{"status":"ok"},"request_id":"req-live"}""",
                            status = HttpStatusCode.OK,
                            headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                        )
                    }
                }
            },
        )
        val client = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = AuthTokenOwner(InMemoryRefreshTokenStore()),
            engine = engine,
        )

        val vm = ShellViewModel(
            localePreferences = prefs,
            apiClient = client,
            isStagingBuild = true,
            apiV1Url = "https://api.staging.thefive.space",
            currentVersionCode = 5,
        )

        advanceUntilIdle()
        assertEquals(
            AppGateDecision.ForceUpdate(
                latestName = "1.2.0",
                updateUrl = "https://staging.example.com/app.apk",
                isStagingBuild = true,
            ),
            vm.uiState.value.gateDecision,
        )
        client.close()
    }

    @Test
    fun evaluatesMaintenanceAndSwitchesCopyLiveOnLanguageToggle() = runTest(testDispatcher) {
        val prefs = FakeLocalePreferences(initialArabic = false)
        val engine = MockEngine(
            MockEngineConfig().apply {
                dispatcher = testDispatcher
                addHandler { request ->
                    if (request.url.encodedPath == "/v1/config") {
                        respond(
                            content = """{"ok":true,"data":{"platform":"android","maintenanceEnabled":true,"maintenanceTitleEn":"Updating","maintenanceTitleAr":"تحديث","maintenanceBodyEn":"Try soon","maintenanceBodyAr":"حاول قريباً"},"request_id":"req-cfg"}""",
                            status = HttpStatusCode.OK,
                            headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                        )
                    } else {
                        respond(
                            content = """{"ok":true,"data":{"status":"ok"},"request_id":"req-live"}""",
                            status = HttpStatusCode.OK,
                            headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                        )
                    }
                }
            },
        )
        val client = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = AuthTokenOwner(InMemoryRefreshTokenStore()),
            engine = engine,
        )

        val vm = ShellViewModel(
            localePreferences = prefs,
            apiClient = client,
            isStagingBuild = true,
            apiV1Url = "https://api.staging.thefive.space",
            currentVersionCode = 5,
        )

        advanceUntilIdle()
        assertEquals(
            AppGateDecision.Maintenance(title = "Updating", body = "Try soon"),
            vm.uiState.value.gateDecision,
        )

        vm.toggleLanguage()
        advanceUntilIdle()
        assertEquals(
            AppGateDecision.Maintenance(title = "تحديث", body = "حاول قريباً"),
            vm.uiState.value.gateDecision,
        )
        client.close()
    }

    @Test
    fun evaluatesRecommendedUpdateAndPersistsDismissal() = runTest(testDispatcher) {
        val prefs = FakeLocalePreferences()
        val bannerPrefs = FakeUpdateBannerPreferences()
        val engine = MockEngine(
            MockEngineConfig().apply {
                dispatcher = testDispatcher
                addHandler { request ->
                    if (request.url.encodedPath == "/v1/config") {
                        respond(
                            content = """{"ok":true,"data":{"platform":"android","minSupportedCode":3,"recommendedCode":10,"latestCode":12,"latestName":"1.2.0","updateUrl":"https://play.google.com/store/apps/details?id=space.thefive.hr","maintenanceEnabled":false},"request_id":"req-cfg"}""",
                            status = HttpStatusCode.OK,
                            headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                        )
                    } else {
                        respond(
                            content = """{"ok":true,"data":{"status":"ok"},"request_id":"req-live"}""",
                            status = HttpStatusCode.OK,
                            headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                        )
                    }
                }
            },
        )
        val client = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = AuthTokenOwner(InMemoryRefreshTokenStore()),
            engine = engine,
        )

        val vm = ShellViewModel(
            localePreferences = prefs,
            apiClient = client,
            isStagingBuild = false,
            apiV1Url = "https://api.staging.thefive.space",
            updateBannerPreferences = bannerPrefs,
            currentVersionCode = 5,
        )

        advanceUntilIdle()
        assertEquals(
            AppGateDecision.RecommendedUpdate(
                latestCode = 12,
                latestName = "1.2.0",
                updateUrl = "https://play.google.com/store/apps/details?id=space.thefive.hr",
                isStagingBuild = false,
            ),
            vm.uiState.value.gateDecision,
        )

        vm.dismissRecommendedUpdate(12)
        advanceUntilIdle()
        assertEquals(AppGateDecision.Allowed, vm.uiState.value.gateDecision)
        client.close()
    }

    @Test
    fun midSessionUpgradeRequiredSignalFlipsGateToForceUpdate() = runTest(testDispatcher) {
        val prefs = FakeLocalePreferences()
        val signal = UpgradeRequiredSignal()
        val engine = MockEngine(
            MockEngineConfig().apply {
                dispatcher = testDispatcher
                addHandler { request ->
                    if (request.url.encodedPath == "/v1/config") {
                        respond(
                            content = """{"ok":true,"data":{"platform":"android","minSupportedCode":1,"recommendedCode":10,"latestCode":12,"latestName":"1.2.0","updateUrl":"https://staging.example.com/latest.apk","maintenanceEnabled":false},"request_id":"req-cfg"}""",
                            status = HttpStatusCode.OK,
                            headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                        )
                    } else {
                        respond(
                            content = """{"ok":true,"data":{"status":"ok"},"request_id":"req-live"}""",
                            status = HttpStatusCode.OK,
                            headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                        )
                    }
                }
            },
        )
        val client = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = AuthTokenOwner(InMemoryRefreshTokenStore()),
            engine = engine,
            upgradeRequiredSignal = signal,
        )

        val vm = ShellViewModel(
            localePreferences = prefs,
            apiClient = client,
            isStagingBuild = true,
            apiV1Url = "https://api.staging.thefive.space",
            currentVersionCode = 5,
            upgradeRequiredSignal = signal,
        )

        advanceUntilIdle()
        assertTrue(vm.uiState.value.gateDecision is AppGateDecision.RecommendedUpdate)

        signal.markUpgradeRequired()
        advanceUntilIdle()

        assertEquals(
            AppGateDecision.ForceUpdate(
                latestName = "1.2.0",
                updateUrl = "https://staging.example.com/latest.apk",
                isStagingBuild = true,
            ),
            vm.uiState.value.gateDecision,
        )
        client.close()
    }

    @Test
    fun midSessionUpgradeRequiredSignalRespectsMaintenancePrecedenceAndFallbackWithoutConfig() = runTest(testDispatcher) {
        val prefs = FakeLocalePreferences()
        val signal = UpgradeRequiredSignal()
        var maintenanceMode = false
        val engine = MockEngine(
            MockEngineConfig().apply {
                dispatcher = testDispatcher
                addHandler { request ->
                    if (request.url.encodedPath == "/v1/config") {
                        if (maintenanceMode) {
                            respond(
                                content = """{"ok":true,"data":{"platform":"android","maintenanceEnabled":true,"maintenanceTitleEn":"Down","maintenanceBodyEn":"Soon"},"request_id":"req-cfg"}""",
                                status = HttpStatusCode.OK,
                                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                            )
                        } else {
                            respond(
                                content = """{"ok":false,"error":{"code":"offline","message":"No config"}}""",
                                status = HttpStatusCode.ServiceUnavailable,
                                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                            )
                        }
                    } else {
                        respond(
                            content = """{"ok":true,"data":{"status":"ok"},"request_id":"req-live"}""",
                            status = HttpStatusCode.OK,
                            headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                        )
                    }
                }
            },
        )
        val client = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = AuthTokenOwner(InMemoryRefreshTokenStore()),
            engine = engine,
            upgradeRequiredSignal = signal,
            retryDelayMillis = 0L,
        )

        val vm = ShellViewModel(
            localePreferences = prefs,
            apiClient = client,
            isStagingBuild = false,
            apiV1Url = "https://api.staging.thefive.space",
            currentVersionCode = 5,
            upgradeRequiredSignal = signal,
        )

        advanceUntilIdle()
        assertEquals(AppGateDecision.Allowed, vm.uiState.value.gateDecision)

        signal.markUpgradeRequired()
        advanceUntilIdle()
        assertEquals(
            AppGateDecision.ForceUpdate(
                latestName = "",
                updateUrl = "",
                isStagingBuild = false,
            ),
            vm.uiState.value.gateDecision,
        )

        maintenanceMode = true
        vm.checkApiStatus()
        advanceUntilIdle()
        assertEquals(
            AppGateDecision.Maintenance(title = "Down", body = "Soon"),
            vm.uiState.value.gateDecision,
        )
        client.close()
    }
}
