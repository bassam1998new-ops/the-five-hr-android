package space.thefive.hr.feature.auth

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import space.thefive.hr.R
import space.thefive.hr.core.auth.AuthRepository
import space.thefive.hr.core.auth.AuthTokenOwner
import space.thefive.hr.core.auth.InMemoryRefreshTokenStore
import space.thefive.hr.core.network.ApiV1Client
import space.thefive.hr.core.push.DeviceIdStore
import space.thefive.hr.core.push.PushTokenRegistrar
import space.thefive.hr.core.settings.LocalePreferencesStore
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class AuthViewModelTest {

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
        owner: AuthTokenOwner,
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
            tokenOwner = owner,
            languageProvider = { "en" },
            engine = engine,
        )
    }

    @Test
    fun signInSuccessRoutesToHomeAndStoresTokens() = runTest(testDispatcher) {
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore())
        val client = buildClient(owner) { request ->
            when (request.url.encodedPath) {
                "/v1/auth/sign-in" -> respond(
                    content = """{"ok":true,"data":{"accessToken":"acc-1","refreshToken":"ref-1","expiresIn":3600}}""",
                    status = HttpStatusCode.OK,
                    headers = jsonHeaders(),
                )
                "/v1/session" -> respond(
                    content = """{"ok":true,"data":{"authenticated":true,"user_id":"u-1"}}""",
                    status = HttpStatusCode.OK,
                    headers = jsonHeaders(),
                )
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }
        val vm = AuthViewModel(AuthRepository(client, owner))

        vm.onSignInEmailChanged("owner@example.com")
        vm.onSignInPasswordChanged("Secret1234")
        vm.submitSignIn()
        advanceUntilIdle()

        assertEquals(AuthDestination.Home, vm.uiState.value.nextDestination)
        assertEquals("acc-1", owner.accessToken())
        assertEquals("ref-1", owner.readRefreshToken())
        client.close()
    }

    @Test
    fun signInMfaRequiredRoutesToMfaChallengeAndLoadsFactors() = runTest(testDispatcher) {
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore())
        val client = buildClient(owner) { request ->
            when (request.url.encodedPath) {
                "/v1/auth/sign-in" -> respond(
                    content = """{"ok":true,"data":{"accessToken":"acc-aal1","refreshToken":"ref-1"}}""",
                    status = HttpStatusCode.OK,
                    headers = jsonHeaders(),
                )
                "/v1/session" -> respond(
                    content = """{"ok":false,"error":{"code":"mfa_required","message":"MFA required"}}""",
                    status = HttpStatusCode.Forbidden,
                    headers = jsonHeaders(),
                )
                "/v1/auth/mfa/factors" -> respond(
                    content = """{"ok":true,"data":{"factors":[{"id":"fac-1","friendlyName":"Authenticator","factorType":"totp","status":"verified"}]}}""",
                    status = HttpStatusCode.OK,
                    headers = jsonHeaders(),
                )
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }
        val vm = AuthViewModel(AuthRepository(client, owner))

        vm.onSignInEmailChanged("owner@example.com")
        vm.onSignInPasswordChanged("Secret1234")
        vm.submitSignIn()
        advanceUntilIdle()

        assertEquals(AuthDestination.MfaChallenge, vm.uiState.value.nextDestination)
        assertEquals(1, vm.uiState.value.mfa.factors.size)
        assertEquals("fac-1", vm.uiState.value.mfa.selectedFactorId)
        client.close()
    }

    @Test
    fun signInTermsRequiredRoutesToTermsAccept() = runTest(testDispatcher) {
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore())
        val client = buildClient(owner) { request ->
            when (request.url.encodedPath) {
                "/v1/auth/sign-in" -> respond(
                    content = """{"ok":true,"data":{"accessToken":"acc-1","refreshToken":"ref-1"}}""",
                    status = HttpStatusCode.OK,
                    headers = jsonHeaders(),
                )
                "/v1/session" -> respond(
                    content = """{"ok":false,"error":{"code":"terms_required","message":"Terms required"}}""",
                    status = HttpStatusCode.Forbidden,
                    headers = jsonHeaders(),
                )
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }
        val vm = AuthViewModel(AuthRepository(client, owner))

        vm.onSignInEmailChanged("owner@example.com")
        vm.onSignInPasswordChanged("Secret1234")
        vm.submitSignIn()
        advanceUntilIdle()

        assertEquals(AuthDestination.TermsAccept, vm.uiState.value.nextDestination)
        client.close()
    }

    @Test
    fun signInWorkspaceSuspendedRoutesToAccountDeletion() = runTest(testDispatcher) {
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore())
        val client = buildClient(owner) { request ->
            when (request.url.encodedPath) {
                "/v1/auth/sign-in" -> respond(
                    content = """{"ok":true,"data":{"accessToken":"acc-1","refreshToken":"ref-1"}}""",
                    status = HttpStatusCode.OK,
                    headers = jsonHeaders(),
                )
                "/v1/session" -> respond(
                    content = """{"ok":false,"error":{"code":"workspace_suspended","message":"Suspended"}}""",
                    status = HttpStatusCode.Forbidden,
                    headers = jsonHeaders(),
                )
                "/v1/account/deletion" -> respond(
                    content = """{"ok":true,"data":{"lifecycle":"suspended","canDelete":true,"confirmation":"DELETE","removes":["Login access"],"keeps":["Payroll history"]}}""",
                    status = HttpStatusCode.OK,
                    headers = jsonHeaders(),
                )
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }
        val vm = AuthViewModel(AuthRepository(client, owner))

        vm.onSignInEmailChanged("owner@example.com")
        vm.onSignInPasswordChanged("Secret1234")
        vm.submitSignIn()
        advanceUntilIdle()

        assertEquals(AuthDestination.AccountDeletion, vm.uiState.value.nextDestination)
        assertEquals("suspended", vm.uiState.value.accountDeletion.state?.lifecycle)
        assertTrue(vm.uiState.value.accountDeletion.state?.canDelete == true)
        client.close()
    }

    @Test
    fun signInInvalidCredentialsShowsCalmError() = runTest(testDispatcher) {
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore())
        val client = buildClient(owner) {
            respond(
                content = """{"ok":false,"error":{"code":"invalid_credentials","message":"Bad password"}}""",
                status = HttpStatusCode.Unauthorized,
                headers = jsonHeaders(),
            )
        }
        val vm = AuthViewModel(AuthRepository(client, owner))

        vm.onSignInEmailChanged("owner@example.com")
        vm.onSignInPasswordChanged("wrong")
        vm.submitSignIn()
        advanceUntilIdle()

        assertEquals(R.string.auth_error_invalid_credentials, vm.uiState.value.signIn.errorResId)
        assertNull(vm.uiState.value.nextDestination)
        assertNull(owner.accessToken())
        client.close()
    }

    @Test
    fun signUpShowsVerificationConfirmation() = runTest(testDispatcher) {
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore())
        val client = buildClient(owner) {
            respond(
                content = """{"ok":true,"data":{"status":"verification_sent","email":"new@example.com"}}""",
                status = HttpStatusCode.OK,
                headers = jsonHeaders(),
            )
        }
        val vm = AuthViewModel(AuthRepository(client, owner))

        vm.onSignUpFullNameChanged("Sara Ali")
        vm.onSignUpCompanyNameChanged("Acme Co")
        vm.onSignUpEmailChanged("new@example.com")
        vm.onSignUpPasswordChanged("StrongPass1")
        vm.onSignUpTermsAcceptedChanged(true)
        vm.submitSignUp()
        advanceUntilIdle()

        assertTrue(vm.uiState.value.signUp.verificationSent)
        assertNull(vm.uiState.value.signUp.errorResId)
        client.close()
    }

    @Test
    fun passwordResetSetsResetSentFlag() = runTest(testDispatcher) {
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore())
        val client = buildClient(owner) {
            respond(
                content = """{"ok":true,"data":{"sent":true}}""",
                status = HttpStatusCode.OK,
                headers = jsonHeaders(),
            )
        }
        val vm = AuthViewModel(AuthRepository(client, owner))

        vm.openForgotPasswordSheet()
        vm.onResetEmailChanged("owner@example.com")
        vm.submitPasswordReset()
        advanceUntilIdle()

        assertTrue(vm.uiState.value.signIn.resetSent)
        assertNull(vm.uiState.value.signIn.resetErrorResId)
        client.close()
    }

    @Test
    fun verifyMfaStoresUpgradedTokensAndRoutesToShellHome() = runTest(testDispatcher) {
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore())
        val client = buildClient(owner) { request ->
            when (request.url.encodedPath) {
                "/v1/auth/mfa/factors" -> respond(
                    content = """{"ok":true,"data":{"factors":[{"id":"fac-1","factorType":"totp","status":"verified"}]}}""",
                    status = HttpStatusCode.OK,
                    headers = jsonHeaders(),
                )
                "/v1/auth/mfa/verify" -> respond(
                    content = """{"ok":true,"data":{"accessToken":"acc-aal2","refreshToken":"ref-2","aal":"aal2"}}""",
                    status = HttpStatusCode.OK,
                    headers = jsonHeaders(),
                )
                "/v1/session" -> respond(
                    content = """{"ok":true,"data":{"authenticated":true,"aal":"aal2"}}""",
                    status = HttpStatusCode.OK,
                    headers = jsonHeaders(),
                )
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }
        val vm = AuthViewModel(AuthRepository(client, owner))

        vm.loadMfaFactors()
        advanceUntilIdle()
        vm.onMfaCodeChanged("12ab345678")
        assertEquals("123456", vm.uiState.value.mfa.code)

        vm.submitMfaCode()
        advanceUntilIdle()

        assertEquals("acc-aal2", owner.accessToken())
        assertEquals(AuthDestination.Home, vm.uiState.value.nextDestination)
        client.close()
    }

    @Test
    fun acceptTermsRoutesToHome() = runTest(testDispatcher) {
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore())
        val client = buildClient(owner) { request ->
            when (request.url.encodedPath) {
                "/v1/auth/terms/accept" -> respond(
                    content = """{"ok":true,"data":{"accepted":true,"version":"2026-11"}}""",
                    status = HttpStatusCode.OK,
                    headers = jsonHeaders(),
                )
                "/v1/session" -> respond(
                    content = """{"ok":true,"data":{"authenticated":true}}""",
                    status = HttpStatusCode.OK,
                    headers = jsonHeaders(),
                )
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }
        val vm = AuthViewModel(AuthRepository(client, owner))

        vm.submitTermsAcceptance()
        advanceUntilIdle()

        assertEquals(AuthDestination.Home, vm.uiState.value.nextDestination)
        client.close()
    }

    @Test
    fun accountDeletionBlockedDoesNotDeleteAndConfirmedClearsTokens() = runTest(testDispatcher) {
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore()).apply {
            setSessionTokens("acc-live", "ref-live", persistRefresh = true)
        }
        var allowDelete = false
        val client = buildClient(owner) { request ->
            when {
                request.url.encodedPath == "/v1/account/deletion" && request.method == io.ktor.http.HttpMethod.Get -> {
                    val body = if (allowDelete) {
                        """{"ok":true,"data":{"lifecycle":"suspended","canDelete":true,"confirmation":"DELETE","removes":["Login"],"keeps":["Payroll"]}}"""
                    } else {
                        """{"ok":true,"data":{"lifecycle":"active","canDelete":false,"blocked":"founder","confirmation":"DELETE","removes":["Login"],"keeps":["Payroll"]}}"""
                    }
                    respond(body, HttpStatusCode.OK, jsonHeaders())
                }
                request.url.encodedPath == "/v1/account/deletion" && request.method == io.ktor.http.HttpMethod.Post -> respond(
                    content = """{"ok":true,"data":{"deleted":true,"removes":["Login"],"keeps":["Payroll"]}}""",
                    status = HttpStatusCode.OK,
                    headers = jsonHeaders(),
                )
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }
        val vm = AuthViewModel(AuthRepository(client, owner))

        // Blocked case: founder cannot confirm deletion
        vm.loadAccountDeletionState()
        advanceUntilIdle()
        assertFalse(vm.uiState.value.accountDeletion.state?.canDelete == true)
        assertEquals("founder", vm.uiState.value.accountDeletion.state?.blocked)
        vm.onAccountDeletionConfirmChanged("DELETE")
        vm.confirmAccountDeletion()
        advanceUntilIdle()
        assertEquals("acc-live", owner.accessToken())
        assertFalse(vm.uiState.value.accountDeletion.deleted)

        // Allowed case: typing DELETE confirms deletion and clears tokens
        allowDelete = true
        vm.loadAccountDeletionState()
        advanceUntilIdle()
        vm.onAccountDeletionConfirmChanged("DELETE")
        vm.confirmAccountDeletion()
        advanceUntilIdle()

        assertTrue(vm.uiState.value.accountDeletion.deleted)
        assertNull(owner.accessToken())
        assertNull(owner.readRefreshToken())
        assertEquals(AuthDestination.SignIn, vm.uiState.value.nextDestination)
        client.close()
    }

    @Test
    fun bootstrapSessionWithNoTokensRoutesToSignIn() = runTest(testDispatcher) {
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore())
        val client = buildClient(owner) {
            respond("{}", HttpStatusCode.NotFound, jsonHeaders())
        }
        val vm = AuthViewModel(AuthRepository(client, owner))

        vm.bootstrapSession()
        advanceUntilIdle()

        assertEquals(AuthDestination.SignIn, vm.uiState.value.nextDestination)
        client.close()
    }

    @Test
    fun bootstrapSessionWithPersistedRefreshTokenRefreshesRegistersPushAndRoutesHome() = runTest(testDispatcher) {
        val store = InMemoryRefreshTokenStore().apply { save("ref-persisted") }
        val owner = AuthTokenOwner(store)
        var pushRegistered = false
        val client = buildClient(owner) { request ->
            when (request.url.encodedPath) {
                "/v1/auth/refresh" -> respond(
                    content = """{"ok":true,"data":{"accessToken":"acc-fresh","refreshToken":"ref-rotated"}}""",
                    status = HttpStatusCode.OK,
                    headers = jsonHeaders(),
                )
                "/v1/session" -> respond(
                    content = """{"ok":true,"data":{"authenticated":true,"workplace_id":"wp-1"}}""",
                    status = HttpStatusCode.OK,
                    headers = jsonHeaders(),
                )
                "/v1/push/tokens" -> {
                    pushRegistered = true
                    respond(
                        content = """{"ok":true,"data":{"registered":true}}""",
                        status = HttpStatusCode.OK,
                        headers = jsonHeaders(),
                    )
                }
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }
        val registrar = PushTokenRegistrar(
            apiClient = client,
            deviceIdStore = object : DeviceIdStore {
                override suspend fun getOrCreateDeviceId(): String = "dev-1"
            },
            localePreferences = object : LocalePreferencesStore {
                override val isArabic: Flow<Boolean> = MutableStateFlow(false)
                override suspend fun setArabic(arabic: Boolean) {}
                override suspend fun clear() {}
            },
        )
        val repo = AuthRepository(
            apiClient = client,
            tokenOwner = owner,
            pushTokenRegistrar = registrar,
            fcmTokenProvider = { "fcm-token-1" },
        )
        val vm = AuthViewModel(repo)

        vm.bootstrapSession()
        advanceUntilIdle()

        assertEquals(AuthDestination.Home, vm.uiState.value.nextDestination)
        assertEquals("acc-fresh", owner.accessToken())
        assertEquals("ref-rotated", owner.readRefreshToken())
        assertEquals("wp-1", owner.workplaceId())
        assertTrue(pushRegistered)
        client.close()
    }

    @Test
    fun bootstrapSessionTransientOfflineRefreshPreservesRefreshTokenAndRoutesSignIn() = runTest(testDispatcher) {
        val store = InMemoryRefreshTokenStore().apply { save("ref-keep") }
        val owner = AuthTokenOwner(store)
        val client = buildClient(owner) {
            throw IOException("offline")
        }
        val vm = AuthViewModel(AuthRepository(client, owner))

        vm.bootstrapSession()
        advanceUntilIdle()

        assertEquals(AuthDestination.SignIn, vm.uiState.value.nextDestination)
        assertEquals("ref-keep", owner.readRefreshToken())
        assertNull(owner.accessToken())
        client.close()
    }

    @Test
    fun bootstrapSessionRejectedRefreshClearsTokensAndRoutesSignIn() = runTest(testDispatcher) {
        val store = InMemoryRefreshTokenStore().apply { save("ref-revoked") }
        val owner = AuthTokenOwner(store)
        val client = buildClient(owner) {
            respond(
                content = """{"ok":false,"error":{"code":"invalid_grant","message":"Expired"}}""",
                status = HttpStatusCode.Unauthorized,
                headers = jsonHeaders(),
            )
        }
        val vm = AuthViewModel(AuthRepository(client, owner))

        vm.bootstrapSession()
        advanceUntilIdle()

        assertEquals(AuthDestination.SignIn, vm.uiState.value.nextDestination)
        assertNull(owner.readRefreshToken())
        assertNull(owner.accessToken())
        client.close()
    }

    @Test
    fun signOutUnregistersPushClearsTokensAndUserPreferencesAndRoutesSignIn() = runTest(testDispatcher) {
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore()).apply {
            setSessionTokens("acc-live", "ref-live", persistRefresh = true)
            setWorkplaceId("wp-9")
        }
        var pushUnregistered = false
        var signedOutRemote = false
        var clearedUserPrefs = false
        val client = buildClient(owner) { request ->
            when {
                request.url.encodedPath.startsWith("/v1/push/tokens") -> {
                    pushUnregistered = true
                    respond(
                        content = """{"ok":true,"data":{"deleted":true}}""",
                        status = HttpStatusCode.OK,
                        headers = jsonHeaders(),
                    )
                }
                request.url.encodedPath == "/v1/auth/sign-out" -> {
                    signedOutRemote = true
                    respond(
                        content = """{"ok":true,"data":{"signedOut":true}}""",
                        status = HttpStatusCode.OK,
                        headers = jsonHeaders(),
                    )
                }
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }
        val registrar = PushTokenRegistrar(
            apiClient = client,
            deviceIdStore = object : DeviceIdStore {
                override suspend fun getOrCreateDeviceId(): String = "dev-1"
            },
            localePreferences = object : LocalePreferencesStore {
                override val isArabic: Flow<Boolean> = MutableStateFlow(false)
                override suspend fun setArabic(arabic: Boolean) {}
                override suspend fun clear() {}
            },
        )
        val repo = AuthRepository(
            apiClient = client,
            tokenOwner = owner,
            pushTokenRegistrar = registrar,
            onClearUserPreferences = { clearedUserPrefs = true },
        )
        val vm = AuthViewModel(repo)

        vm.signOut()
        advanceUntilIdle()

        assertTrue(pushUnregistered)
        assertTrue(signedOutRemote)
        assertTrue(clearedUserPrefs)
        assertNull(owner.accessToken())
        assertNull(owner.readRefreshToken())
        assertNull(owner.workplaceId())
        assertEquals(AuthDestination.SignIn, vm.uiState.value.nextDestination)
        client.close()
    }

    @Test
    fun stalledFcmTokenProviderTimesOutCleanlyWithoutBlockingSignIn() = runTest(testDispatcher) {
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore())
        var pushRegisterCalled = false
        val client = buildClient(owner) { request ->
            when (request.url.encodedPath) {
                "/v1/auth/sign-in" -> respond(
                    content = """{"ok":true,"data":{"accessToken":"acc-1","refreshToken":"ref-1"}}""",
                    status = HttpStatusCode.OK,
                    headers = jsonHeaders(),
                )
                "/v1/session" -> respond(
                    content = """{"ok":true,"data":{"authenticated":true,"user_id":"u-1"}}""",
                    status = HttpStatusCode.OK,
                    headers = jsonHeaders(),
                )
                "/v1/push/tokens" -> {
                    pushRegisterCalled = true
                    respond(
                        content = """{"ok":true,"data":{"registered":true}}""",
                        status = HttpStatusCode.OK,
                        headers = jsonHeaders(),
                    )
                }
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }
        val registrar = PushTokenRegistrar(
            apiClient = client,
            deviceIdStore = object : DeviceIdStore {
                override suspend fun getOrCreateDeviceId(): String = "dev-1"
            },
            localePreferences = object : LocalePreferencesStore {
                override val isArabic: Flow<Boolean> = MutableStateFlow(false)
                override suspend fun setArabic(arabic: Boolean) {}
                override suspend fun clear() {}
            },
        )
        val repo = AuthRepository(
            apiClient = client,
            tokenOwner = owner,
            pushTokenRegistrar = registrar,
            fcmTokenProvider = { awaitCancellation() },
            pushSyncTimeoutMillis = 50L,
        )
        val vm = AuthViewModel(repo)

        vm.onSignInEmailChanged("owner@example.com")
        vm.onSignInPasswordChanged("Secret1234")
        vm.submitSignIn()
        advanceUntilIdle()

        assertEquals(AuthDestination.Home, vm.uiState.value.nextDestination)
        assertEquals("acc-1", owner.accessToken())
        assertFalse(pushRegisterCalled)
        client.close()
    }

    @Test
    fun onSessionExpiredClearsAuthStateUserPreferencesAndAllowsNextSessionPushSync() = runTest(testDispatcher) {
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore())
        var pushRegistrations = 0
        var clearedPrefs = 0
        val client = buildClient(owner) { request ->
            when (request.url.encodedPath) {
                "/v1/auth/sign-in" -> respond(
                    content = """{"ok":true,"data":{"accessToken":"acc-1","refreshToken":"ref-1"}}""",
                    status = HttpStatusCode.OK,
                    headers = jsonHeaders(),
                )
                "/v1/session" -> respond(
                    content = """{"ok":true,"data":{"authenticated":true,"user_id":"u-1"}}""",
                    status = HttpStatusCode.OK,
                    headers = jsonHeaders(),
                )
                "/v1/push/tokens" -> {
                    pushRegistrations += 1
                    respond(
                        content = """{"ok":true,"data":{"registered":true}}""",
                        status = HttpStatusCode.OK,
                        headers = jsonHeaders(),
                    )
                }
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }
        val registrar = PushTokenRegistrar(
            apiClient = client,
            deviceIdStore = object : DeviceIdStore {
                override suspend fun getOrCreateDeviceId(): String = "dev-1"
            },
            localePreferences = object : LocalePreferencesStore {
                override val isArabic: Flow<Boolean> = MutableStateFlow(false)
                override suspend fun setArabic(arabic: Boolean) {}
                override suspend fun clear() {}
            },
        )
        val repo = AuthRepository(
            apiClient = client,
            tokenOwner = owner,
            pushTokenRegistrar = registrar,
            fcmTokenProvider = { "fcm-token" },
            onClearUserPreferences = { clearedPrefs += 1 },
        )
        val vm = AuthViewModel(repo)

        vm.onSignInEmailChanged("owner@example.com")
        vm.onSignInPasswordChanged("Secret1234")
        vm.submitSignIn()
        advanceUntilIdle()
        assertEquals(1, pushRegistrations)

        // Second fetchSession in same session does not duplicate push registration
        repo.fetchSession()
        assertEquals(1, pushRegistrations)

        // Session expiry clears prefs + resets pushRegisteredForCurrentSession + clears form state
        vm.onSessionExpired()
        advanceUntilIdle()
        assertEquals(1, clearedPrefs)
        assertEquals("", vm.uiState.value.signIn.email)

        // Subsequent verified session re-registers push token
        repo.fetchSession()
        assertEquals(2, pushRegistrations)
        client.close()
    }
}
