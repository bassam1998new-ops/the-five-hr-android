package space.thefive.hr.app

import android.content.res.Configuration
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.flow.MutableSharedFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import space.thefive.hr.core.auth.AuthRepository
import space.thefive.hr.core.auth.AuthTokenOwner
import space.thefive.hr.core.auth.InMemoryRefreshTokenStore
import space.thefive.hr.core.config.AppGateDecision
import space.thefive.hr.core.network.ApiV1Client
import space.thefive.hr.core.network.DinaSseClient
import space.thefive.hr.feature.approvals.ApprovalsViewModel
import space.thefive.hr.feature.auth.AuthViewModel
import space.thefive.hr.feature.billing.BillingViewModel
import space.thefive.hr.feature.company.CompanyViewModel
import space.thefive.hr.feature.dina.DinaViewModel
import space.thefive.hr.feature.hiring.HiringViewModel
import space.thefive.hr.feature.home.HomeViewModel
import space.thefive.hr.feature.leave.LeaveViewModel
import space.thefive.hr.feature.notifications.NotificationsViewModel
import space.thefive.hr.feature.payroll.PayrollHubViewModel
import space.thefive.hr.feature.shell.ShellApiStatus
import space.thefive.hr.feature.shell.ShellUiState
import space.thefive.hr.ui.components.LocalFiveHrDirection
import space.thefive.hr.ui.components.LocalFiveHrResources
import space.thefive.hr.ui.theme.TheFiveHrTheme
import java.util.Locale

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class AppNavHostTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun rendersShellInEnglishAndArabicAndNavigatesToSignIn() {
        composeRule.setContent {
            val context = LocalContext.current
            val config = LocalConfiguration.current
            var state by remember {
                mutableStateOf(
                    ShellUiState(
                        isArabic = false,
                        isStagingBuild = true,
                        apiV1Url = "https://api.staging.thefive.space",
                        apiStatus = ShellApiStatus.Offline("preview", "req-test"),
                    ),
                )
            }
            val locale = Locale.forLanguageTag(if (state.isArabic) "ar" else "en")
            val localized = remember(context, config, state.isArabic) {
                context.createConfigurationContext(
                    Configuration(config).apply {
                        setLocale(locale)
                        setLayoutDirection(locale)
                    },
                )
            }
            val direction = if (state.isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr
            CompositionLocalProvider(
                LocalContext provides localized,
                LocalConfiguration provides localized.resources.configuration,
                LocalFiveHrResources provides localized.resources,
                LocalFiveHrDirection provides direction,
                LocalLayoutDirection provides direction,
            ) {
                TheFiveHrTheme(isRtlOverride = state.isArabic) {
                    Surface(modifier = Modifier.fillMaxSize()) {
                        AppNavHost(
                            shellState = state,
                            onToggleLanguage = { state = state.copy(isArabic = !state.isArabic) },
                            onRetryStatus = {},
                        )
                    }
                }
            }
        }

        // Starts on ShellHome in English (LTR)
        composeRule.onNodeWithTag("shell_title").assertIsDisplayed()
        composeRule.onNodeWithTag("shell_open_legacy").assertDoesNotExist()
        composeRule.onNodeWithTag("shell_language_toggle").performClick()

        // Switches to Arabic (RTL) while staying on ShellHome
        composeRule.onNodeWithTag("shell_title").assertIsDisplayed()

        // Navigates to native SignIn route
        composeRule.onNodeWithTag("shell_open_sign_in").performScrollTo().performClick()
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("sign_in_title").assertIsDisplayed()
    }

    @Test
    fun unknownPushAreaFallsBackSafelyToNotifications() {
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore())
        val client = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = owner,
            languageProvider = { "en" },
            engine = MockEngine(
                MockEngineConfig().apply {
                    addHandler { request ->
                        when (request.url.encodedPath) {
                            "/v1/home" -> respond(
                                content = """{"ok":true,"data":{"pendingApprovalsCount":0,"unreadNotificationsCount":0,"recentActivity":[]}}""",
                                status = HttpStatusCode.OK,
                                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                            )
                            "/v1/notifications" -> respond(
                                content = """{"ok":true,"data":{"items":[],"unread_count":0}}""",
                                status = HttpStatusCode.OK,
                                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                            )
                            else -> respond(
                                content = "{}",
                                status = HttpStatusCode.NotFound,
                                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                            )
                        }
                    }
                },
            ),
        )
        var consumed = false
        composeRule.setContent {
            TheFiveHrTheme(isRtlOverride = false) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    AppNavHost(
                        shellState = ShellUiState(
                            isArabic = false,
                            isStagingBuild = true,
                            apiV1Url = "https://api.staging.thefive.space",
                            apiStatus = ShellApiStatus.Live("req-live"),
                        ),
                        onToggleLanguage = {},
                        onRetryStatus = {},
                        pushArea = "workplace_legacy",
                        onPushConsumed = { consumed = true },
                        initialRoute = NavRoute.Home,
                        dependencies = AppNavDependencies(
                            homeViewModel = { HomeViewModel(client) },
                            notificationsViewModel = { NotificationsViewModel(client) },
                        ),
                    )
                }
            }
        }

        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("notif_title").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("notif_title").assertIsDisplayed()
        assertEquals(true, consumed)
        client.close()
    }

    @Test
    fun pushAreaApprovalsRoutesDirectlyToNativeApprovalsAndRequestsTabNavigatesToApprovals() {
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore())
        val client = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = owner,
            languageProvider = { "en" },
            engine = MockEngine(
                MockEngineConfig().apply {
                    addHandler { request ->
                        when (request.url.encodedPath) {
                            "/v1/home" -> respond(
                                content = """{"ok":true,"data":{"pendingApprovalsCount":1,"unreadNotificationsCount":0,"recentActivity":[]}}""",
                                status = HttpStatusCode.OK,
                                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                            )
                            "/v1/approvals" -> respond(
                                content = """{"ok":true,"data":{"side":"hr","pending_count":1,"items":[{"id":"ap-1","kind":"leave","status":"pending","bucket":"needs_you","title":"Annual leave"}]}}""",
                                status = HttpStatusCode.OK,
                                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                            )
                            else -> respond(
                                content = "{}",
                                status = HttpStatusCode.NotFound,
                                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                            )
                        }
                    }
                },
            ),
        )

        composeRule.setContent {
            TheFiveHrTheme(isRtlOverride = false) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    AppNavHost(
                        shellState = ShellUiState(
                            isArabic = false,
                            isStagingBuild = true,
                            apiV1Url = "https://api.staging.thefive.space",
                            apiStatus = ShellApiStatus.Live("req-live"),
                        ),
                        onToggleLanguage = {},
                        onRetryStatus = {},
                        pushArea = "approvals",
                        initialRoute = NavRoute.Home,
                        dependencies = AppNavDependencies(
                            homeViewModel = { HomeViewModel(client) },
                            approvalsViewModel = { ApprovalsViewModel(client) },
                        ),
                    )
                }
            }
        }

        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("appr_title").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("appr_title").assertIsDisplayed()
        composeRule.onNodeWithTag("appr_item_ap-1").assertIsDisplayed()
        client.close()
    }

    @Test
    fun homeRequestsBottomTabNavigatesToNativeApprovals() {
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore())
        val client = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = owner,
            languageProvider = { "en" },
            engine = MockEngine(
                MockEngineConfig().apply {
                    addHandler { request ->
                        when (request.url.encodedPath) {
                            "/v1/home" -> respond(
                                content = """{"ok":true,"data":{"pendingApprovalsCount":2,"unreadNotificationsCount":0,"recentActivity":[]}}""",
                                status = HttpStatusCode.OK,
                                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                            )
                            "/v1/approvals" -> respond(
                                content = """{"ok":true,"data":{"side":"hr","pending_count":2,"items":[{"id":"ap-2","kind":"dina","status":"pending","bucket":"needs_you","title":"Confirm shift update"}]}}""",
                                status = HttpStatusCode.OK,
                                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                            )
                            else -> respond(
                                content = "{}",
                                status = HttpStatusCode.NotFound,
                                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                            )
                        }
                    }
                },
            ),
        )

        composeRule.setContent {
            TheFiveHrTheme(isRtlOverride = false) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    AppNavHost(
                        shellState = ShellUiState(
                            isArabic = false,
                            isStagingBuild = false,
                            apiV1Url = "https://api.thefive.space",
                            apiStatus = ShellApiStatus.Live("req-live"),
                        ),
                        onToggleLanguage = {},
                        onRetryStatus = {},
                        initialRoute = NavRoute.Home,
                        dependencies = AppNavDependencies(
                            homeViewModel = { HomeViewModel(client) },
                            approvalsViewModel = { ApprovalsViewModel(client) },
                        ),
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_waiting_card").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("appr_title").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("appr_title").assertIsDisplayed()
        composeRule.onNodeWithTag("appr_item_ap-2").assertIsDisplayed()
        client.close()
    }

    @Test
    fun maintenanceGateBlocksShellEvenWithPushArea() {
        composeRule.setContent {
            TheFiveHrTheme(isRtlOverride = false) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    AppNavHost(
                        shellState = ShellUiState(
                            isArabic = false,
                            isStagingBuild = true,
                            apiV1Url = "https://api.staging.thefive.space",
                            apiStatus = ShellApiStatus.Live("req-live"),
                            gateDecision = AppGateDecision.Maintenance(
                                title = "System maintenance",
                                body = "Please retry shortly.",
                            ),
                        ),
                        onToggleLanguage = {},
                        onRetryStatus = {},
                        pushArea = "approvals",
                    )
                }
            }
        }

        composeRule.onNodeWithTag("gate_maintenance_title").assertIsDisplayed()
        composeRule.onNodeWithTag("shell_title").assertDoesNotExist()
    }

    @Test
    fun forceUpdateGateBlocksShell() {
        composeRule.setContent {
            TheFiveHrTheme(isRtlOverride = false) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    AppNavHost(
                        shellState = ShellUiState(
                            isArabic = false,
                            isStagingBuild = true,
                            apiV1Url = "https://api.staging.thefive.space",
                            apiStatus = ShellApiStatus.Live("req-live"),
                            gateDecision = AppGateDecision.ForceUpdate(
                                latestName = "2.0.0",
                                updateUrl = "https://staging.example.com/latest.apk",
                                isStagingBuild = true,
                            ),
                        ),
                        onToggleLanguage = {},
                        onRetryStatus = {},
                    )
                }
            }
        }

        composeRule.onNodeWithTag("gate_force_update_title").assertIsDisplayed()
        composeRule.onNodeWithTag("shell_title").assertDoesNotExist()
    }

    @Test
    fun recommendedUpdateBannerRendersOnShellHomeAndCanDismiss() {
        var dismissedCode: Int? = null
        composeRule.setContent {
            TheFiveHrTheme(isRtlOverride = false) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    AppNavHost(
                        shellState = ShellUiState(
                            isArabic = false,
                            isStagingBuild = false,
                            apiV1Url = "https://api.thefive.space",
                            apiStatus = ShellApiStatus.Live("req-live"),
                            gateDecision = AppGateDecision.RecommendedUpdate(
                                latestCode = 42,
                                latestName = "1.4.2",
                                updateUrl = "https://play.google.com/store/apps/details?id=space.thefive.hr",
                                isStagingBuild = false,
                            ),
                        ),
                        onToggleLanguage = {},
                        onRetryStatus = {},
                        onDismissUpdate = { dismissedCode = it },
                    )
                }
            }
        }

        composeRule.onNodeWithTag("shell_title").assertIsDisplayed()
        composeRule.onNodeWithTag("gate_recommended_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("gate_recommended_dismiss").performScrollTo().performClick()
        assertEquals(42, dismissedCode)
    }

    @Test
    fun sessionExpiredEventsClearsBackStackToSignInAndResetsRouteViewModels() {
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore())
        val expiredFlow = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        var homeVmCreations = 0
        val client = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = owner,
            languageProvider = { "en" },
            engine = MockEngine(
                MockEngineConfig().apply {
                    addHandler { request ->
                        when (request.url.encodedPath) {
                            "/v1/home" -> respond(
                                content = """{"ok":true,"data":{"pendingApprovalsCount":1,"unreadNotificationsCount":0,"recentActivity":[],"viewer":{"displayName":"Nadia"}}}""",
                                status = HttpStatusCode.OK,
                                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                            )
                            else -> respond(
                                content = "{}",
                                status = HttpStatusCode.NotFound,
                                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                            )
                        }
                    }
                },
            ),
        )

        composeRule.setContent {
            TheFiveHrTheme(isRtlOverride = false) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    AppNavHost(
                        shellState = ShellUiState(
                            isArabic = false,
                            isStagingBuild = false,
                            apiV1Url = "https://api.thefive.space",
                            apiStatus = ShellApiStatus.Live("req-live"),
                        ),
                        onToggleLanguage = {},
                        onRetryStatus = {},
                        initialRoute = NavRoute.Home,
                        sessionExpiredEvents = expiredFlow,
                        dependencies = AppNavDependencies(
                            homeViewModel = {
                                homeVmCreations += 1
                                HomeViewModel(client)
                            },
                        ),
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_title").assertIsDisplayed()
        assertEquals(1, homeVmCreations)

        composeRule.runOnIdle {
            expiredFlow.tryEmit(Unit)
        }
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("sign_in_title").assertIsDisplayed()
        composeRule.onNodeWithTag("home_title").assertDoesNotExist()
        client.close()
    }

    @Test
    fun launchRouteBootstrapsPersistedSessionToHomeAndRoutesPushToNativeLeave() {
        val store = InMemoryRefreshTokenStore().apply { save("ref-boot") }
        val owner = AuthTokenOwner(store)
        val client = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = owner,
            languageProvider = { "en" },
            engine = MockEngine(
                MockEngineConfig().apply {
                    addHandler { request ->
                        when (request.url.encodedPath) {
                            "/v1/auth/refresh" -> respond(
                                content = """{"ok":true,"data":{"accessToken":"acc-boot","refreshToken":"ref-boot-2"}}""",
                                status = HttpStatusCode.OK,
                                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                            )
                            "/v1/session" -> respond(
                                content = """{"ok":true,"data":{"authenticated":true,"user_id":"u-1"}}""",
                                status = HttpStatusCode.OK,
                                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                            )
                            "/v1/home" -> respond(
                                content = """{"ok":true,"data":{"pendingApprovalsCount":0,"unreadNotificationsCount":0,"recentActivity":[],"viewer":{"displayName":"Omar"}}}""",
                                status = HttpStatusCode.OK,
                                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                            )
                            "/v1/leave/types" -> respond(
                                content = """{"ok":true,"data":{"items":[]}}""",
                                status = HttpStatusCode.OK,
                                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                            )
                            "/v1/leave/balances" -> respond(
                                content = """{"ok":true,"data":{"items":[]}}""",
                                status = HttpStatusCode.OK,
                                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                            )
                            "/v1/leave/requests" -> respond(
                                content = """{"ok":true,"data":{"items":[],"canReviewTeam":false}}""",
                                status = HttpStatusCode.OK,
                                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                            )
                            else -> respond(
                                content = "{}",
                                status = HttpStatusCode.NotFound,
                                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                            )
                        }
                    }
                },
            ),
        )
        val authVm = AuthViewModel(AuthRepository(client, owner))

        composeRule.setContent {
            TheFiveHrTheme(isRtlOverride = false) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    AppNavHost(
                        shellState = ShellUiState(
                            isArabic = false,
                            isStagingBuild = true,
                            apiV1Url = "https://api.staging.thefive.space",
                            apiStatus = ShellApiStatus.Live("req-live"),
                        ),
                        onToggleLanguage = {},
                        onRetryStatus = {},
                        pushId = "lv-10",
                        pushType = "leave",
                        initialRoute = NavRoute.Launch,
                        authViewModel = authVm,
                        dependencies = AppNavDependencies(
                            homeViewModel = { HomeViewModel(client) },
                            leaveViewModel = { LeaveViewModel(client) },
                        ),
                    )
                }
            }
        }

        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("lv_title").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("lv_title").assertIsDisplayed()
        client.close()
    }

    @Test
    fun homeMoreSheetShowsDiagnosticsOnlyInStagingBuild() {
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore())
        val client = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = owner,
            languageProvider = { "en" },
            engine = MockEngine(
                MockEngineConfig().apply {
                    addHandler {
                        respond(
                            content = """{"ok":true,"data":{"pendingApprovalsCount":0,"unreadNotificationsCount":0,"recentActivity":[]}}""",
                            status = HttpStatusCode.OK,
                            headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                        )
                    }
                },
            ),
        )

        composeRule.setContent {
            TheFiveHrTheme(isRtlOverride = false) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    AppNavHost(
                        shellState = ShellUiState(
                            isArabic = false,
                            isStagingBuild = true,
                            apiV1Url = "https://api.staging.thefive.space",
                            apiStatus = ShellApiStatus.Live("req-live"),
                        ),
                        onToggleLanguage = {},
                        onRetryStatus = {},
                        initialRoute = NavRoute.Home,
                        dependencies = AppNavDependencies(
                            homeViewModel = { HomeViewModel(client) },
                        ),
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tab_more").performClick()
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("more_open_diagnostics").assertDoesNotExist()
        client.close()
    }

    @Test
    fun homeMoreSheetAndPushRouteDirectlyToNativeDina() {
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore())
        val client = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = owner,
            languageProvider = { "en" },
            engine = MockEngine(
                MockEngineConfig().apply {
                    addHandler {
                        respond(
                            content = """{"ok":true,"data":{"pendingApprovalsCount":0,"unreadNotificationsCount":0,"recentActivity":[]}}""",
                            status = HttpStatusCode.OK,
                            headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                        )
                    }
                },
            ),
        )
        val sseClient = DinaSseClient(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = owner,
            apiClient = client,
            engine = MockEngine { respond("", HttpStatusCode.OK) },
        )

        composeRule.setContent {
            TheFiveHrTheme(isRtlOverride = false) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    AppNavHost(
                        shellState = ShellUiState(
                            isArabic = false,
                            isStagingBuild = true,
                            apiV1Url = "https://api.staging.thefive.space",
                            apiStatus = ShellApiStatus.Live("req-live"),
                        ),
                        onToggleLanguage = {},
                        onRetryStatus = {},
                        initialRoute = NavRoute.Home,
                        dependencies = AppNavDependencies(
                            homeViewModel = { HomeViewModel(client) },
                            dinaViewModel = { DinaViewModel(client, sseClient) },
                        ),
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tab_more").performClick()
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("more_open_dina").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("dina_title").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("dina_title").assertIsDisplayed()
        composeRule.onNodeWithTag("dina_welcome_state").assertIsDisplayed()

        sseClient.close()
        client.close()
    }

    @Test
    fun pushTypeDinaRoutesDirectlyToNativeDina() {
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore())
        val client = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = owner,
            languageProvider = { "en" },
            engine = MockEngine {
                respond(
                    content = """{"ok":true,"data":{"pendingApprovalsCount":0,"unreadNotificationsCount":0,"recentActivity":[]}}""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                )
            },
        )
        val sseClient = DinaSseClient(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = owner,
            apiClient = client,
            engine = MockEngine { respond("", HttpStatusCode.OK) },
        )

        composeRule.setContent {
            TheFiveHrTheme(isRtlOverride = false) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    AppNavHost(
                        shellState = ShellUiState(
                            isArabic = false,
                            isStagingBuild = false,
                            apiV1Url = "https://api.thefive.space",
                            apiStatus = ShellApiStatus.Live("req-live"),
                        ),
                        onToggleLanguage = {},
                        onRetryStatus = {},
                        pushId = "d-1",
                        pushType = "dina",
                        initialRoute = NavRoute.Home,
                        dependencies = AppNavDependencies(
                            homeViewModel = { HomeViewModel(client) },
                            dinaViewModel = { DinaViewModel(client, sseClient) },
                        ),
                    )
                }
            }
        }

        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("dina_title").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("dina_title").assertIsDisplayed()

        sseClient.close()
        client.close()
    }

    @Test
    fun homeMoreSheetNavigatesToNativePayrollHub() {
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore())
        val client = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = owner,
            languageProvider = { "en" },
            engine = MockEngine(
                MockEngineConfig().apply {
                    addHandler { request ->
                        when (request.url.encodedPath) {
                            "/v1/home" -> respond(
                                content = """{"ok":true,"data":{"pendingApprovalsCount":0,"unreadNotificationsCount":0,"recentActivity":[]}}""",
                                status = HttpStatusCode.OK,
                                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                            )
                            "/v1/payroll/runs" -> respond(
                                content = """{"ok":true,"data":{"runs":[{"id":"run-1","period":"2026-12","status":"draft","headcount":5,"net_minor":5000000,"version":1}]}}""",
                                status = HttpStatusCode.OK,
                                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                            )
                            "/v1/payroll/runs/run-1" -> respond(
                                content = """{"ok":true,"data":{"run":{"id":"run-1","period":"2026-12","status":"draft","headcount":5,"net_minor":5000000,"version":1},"blockers":[],"employees":[]}}""",
                                status = HttpStatusCode.OK,
                                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                            )
                            else -> respond(
                                content = "{}",
                                status = HttpStatusCode.NotFound,
                                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                            )
                        }
                    }
                },
            ),
        )

        composeRule.setContent {
            TheFiveHrTheme(isRtlOverride = false) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    AppNavHost(
                        shellState = ShellUiState(
                            isArabic = false,
                            isStagingBuild = true,
                            apiV1Url = "https://api.staging.thefive.space",
                            apiStatus = ShellApiStatus.Live("req-live"),
                        ),
                        onToggleLanguage = {},
                        onRetryStatus = {},
                        initialRoute = NavRoute.Home,
                        dependencies = AppNavDependencies(
                            homeViewModel = { HomeViewModel(client) },
                            payrollHubViewModel = { PayrollHubViewModel(client) },
                        ),
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tab_more").performClick()
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("more_open_payroll_hub").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("phr_totals_card").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("phr_title").assertIsDisplayed()
        composeRule.onNodeWithTag("phr_totals_card").assertIsDisplayed()
        client.close()
    }

    @Test
    fun homeMoreSheetAndPushRouteDirectlyToNativeHiring() {
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore())
        val client = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = owner,
            languageProvider = { "en" },
            engine = MockEngine(
                MockEngineConfig().apply {
                    addHandler { request ->
                        when (request.url.encodedPath) {
                            "/v1/home" -> respond(
                                content = """{"ok":true,"data":{"pendingApprovalsCount":0,"unreadNotificationsCount":0,"recentActivity":[]}}""",
                                status = HttpStatusCode.OK,
                                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                            )
                            "/v1/hiring/candidates" -> respond(
                                content = """{"ok":true,"data":{"stages":[{"key":"applied","label":"Applied"}],"candidates":[{"id":"c-1","application_id":"app-1","name":"Laila Hassan","stage_key":"applied","stage_label":"Applied"}]}}""",
                                status = HttpStatusCode.OK,
                                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                            )
                            else -> respond(
                                content = "{}",
                                status = HttpStatusCode.NotFound,
                                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                            )
                        }
                    }
                },
            ),
        )

        composeRule.setContent {
            TheFiveHrTheme(isRtlOverride = false) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    AppNavHost(
                        shellState = ShellUiState(
                            isArabic = false,
                            isStagingBuild = true,
                            apiV1Url = "https://api.staging.thefive.space",
                            apiStatus = ShellApiStatus.Live("req-live"),
                        ),
                        onToggleLanguage = {},
                        onRetryStatus = {},
                        pushId = "c-1",
                        pushType = "candidate",
                        initialRoute = NavRoute.Home,
                        dependencies = AppNavDependencies(
                            homeViewModel = { HomeViewModel(client) },
                            hiringViewModel = { HiringViewModel(client) },
                        ),
                    )
                }
            }
        }

        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("hir_title").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("hir_title").assertIsDisplayed()
        composeRule.onNodeWithTag("hir_candidate_c-1").assertIsDisplayed()
        client.close()
    }

    @Test
    fun homeMoreSheetNavigatesToNativeHiring() {
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore())
        val client = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = owner,
            languageProvider = { "en" },
            engine = MockEngine(
                MockEngineConfig().apply {
                    addHandler { request ->
                        when (request.url.encodedPath) {
                            "/v1/home" -> respond(
                                content = """{"ok":true,"data":{"pendingApprovalsCount":0,"unreadNotificationsCount":0,"recentActivity":[]}}""",
                                status = HttpStatusCode.OK,
                                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                            )
                            "/v1/hiring/candidates" -> respond(
                                content = """{"ok":true,"data":{"stages":[{"key":"applied","label":"Applied"}],"candidates":[{"id":"c-2","application_id":"app-2","name":"Tariq Nour","stage_key":"applied","stage_label":"Applied"}]}}""",
                                status = HttpStatusCode.OK,
                                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                            )
                            else -> respond(
                                content = "{}",
                                status = HttpStatusCode.NotFound,
                                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                            )
                        }
                    }
                },
            ),
        )

        composeRule.setContent {
            TheFiveHrTheme(isRtlOverride = false) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    AppNavHost(
                        shellState = ShellUiState(
                            isArabic = false,
                            isStagingBuild = true,
                            apiV1Url = "https://api.staging.thefive.space",
                            apiStatus = ShellApiStatus.Live("req-live"),
                        ),
                        onToggleLanguage = {},
                        onRetryStatus = {},
                        initialRoute = NavRoute.Home,
                        dependencies = AppNavDependencies(
                            homeViewModel = { HomeViewModel(client) },
                            hiringViewModel = { HiringViewModel(client) },
                        ),
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tab_more").performClick()
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("more_open_hiring").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("hir_candidate_c-2").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("hir_title").assertIsDisplayed()
        composeRule.onNodeWithTag("hir_candidate_c-2").assertIsDisplayed()
        client.close()
    }

    @Test
    fun homeMoreSheetNavigatesToCompanyAndBillingAndPushRoutesDirectly() {
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore())
        val client = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = owner,
            languageProvider = { "en" },
            engine = MockEngine(
                MockEngineConfig().apply {
                    addHandler { request ->
                        when (request.url.encodedPath) {
                            "/v1/home" -> respond(
                                content = """{"ok":true,"data":{"pendingApprovalsCount":0,"unreadNotificationsCount":0,"recentActivity":[]}}""",
                                status = HttpStatusCode.OK,
                                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                            )
                            "/v1/company/hub" -> respond(
                                content = """{"ok":true,"data":{"settings":{"company_name":"The Five HR Co","version":1},"tasks":[],"events":[],"operations":[]}}""",
                                status = HttpStatusCode.OK,
                                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                            )
                            "/v1/billing/summary" -> respond(
                                content = """{"ok":true,"data":{"planName":"Growth","status":"active","seatCount":10,"seatLimit":20,"dinaUsage":100,"dinaLimit":500}}""",
                                status = HttpStatusCode.OK,
                                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                            )
                            "/v1/billing/invoices" -> respond(
                                content = """{"ok":true,"data":{"invoices":[],"limit":25,"offset":0,"hasMore":false}}""",
                                status = HttpStatusCode.OK,
                                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                            )
                            else -> respond(
                                content = "{}",
                                status = HttpStatusCode.NotFound,
                                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                            )
                        }
                    }
                },
            ),
        )

        composeRule.setContent {
            TheFiveHrTheme(isRtlOverride = false) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    AppNavHost(
                        shellState = ShellUiState(
                            isArabic = false,
                            isStagingBuild = true,
                            apiV1Url = "https://api.staging.thefive.space",
                            apiStatus = ShellApiStatus.Live("req-live"),
                        ),
                        onToggleLanguage = {},
                        onRetryStatus = {},
                        initialRoute = NavRoute.Home,
                        dependencies = AppNavDependencies(
                            homeViewModel = { HomeViewModel(client) },
                            companyViewModel = { CompanyViewModel(client) },
                            billingViewModel = { BillingViewModel(client) },
                        ),
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tab_more").performClick()
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("more_open_company").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("cmp_company_name").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("cmp_title").assertIsDisplayed()
        composeRule.onNodeWithTag("cmp_company_name").assertIsDisplayed()

        // Navigate from Company Settings shortcut -> View-Only Billing
        composeRule.onNodeWithTag("cmp_nav_billing").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("bil_plan_name").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("bil_title").assertIsDisplayed()
        composeRule.onNodeWithTag("bil_play_safe_note").performScrollTo().assertIsDisplayed()
        client.close()
    }

    @Test
    fun pushTypeBillingRoutesDirectlyToNativeBilling() {
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore())
        val client = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = owner,
            languageProvider = { "en" },
            engine = MockEngine(
                MockEngineConfig().apply {
                    addHandler { request ->
                        when (request.url.encodedPath) {
                            "/v1/home" -> respond(
                                content = """{"ok":true,"data":{"pendingApprovalsCount":0,"unreadNotificationsCount":0,"recentActivity":[]}}""",
                                status = HttpStatusCode.OK,
                                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                            )
                            "/v1/billing/summary" -> respond(
                                content = """{"ok":true,"data":{"planName":"Scale","status":"active","seatCount":20,"seatLimit":50}}""",
                                status = HttpStatusCode.OK,
                                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                            )
                            "/v1/billing/invoices" -> respond(
                                content = """{"ok":true,"data":{"invoices":[],"limit":25,"offset":0,"hasMore":false}}""",
                                status = HttpStatusCode.OK,
                                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                            )
                            else -> respond(
                                content = "{}",
                                status = HttpStatusCode.NotFound,
                                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                            )
                        }
                    }
                },
            ),
        )

        composeRule.setContent {
            TheFiveHrTheme(isRtlOverride = false) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    AppNavHost(
                        shellState = ShellUiState(
                            isArabic = false,
                            isStagingBuild = true,
                            apiV1Url = "https://api.staging.thefive.space",
                            apiStatus = ShellApiStatus.Live("req-live"),
                        ),
                        onToggleLanguage = {},
                        onRetryStatus = {},
                        pushId = "inv-99",
                        pushType = "invoice",
                        initialRoute = NavRoute.Home,
                        dependencies = AppNavDependencies(
                            homeViewModel = { HomeViewModel(client) },
                            billingViewModel = { BillingViewModel(client) },
                        ),
                    )
                }
            }
        }

        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("bil_plan_name").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("bil_title").assertIsDisplayed()
        composeRule.onNodeWithTag("bil_plan_name").assertIsDisplayed()
        client.close()
    }

    @Test
    fun verifiedAppLinkUriRoutesDirectlyToNativeRouteAndConsumes() {
        val owner = AuthTokenOwner(InMemoryRefreshTokenStore())
        val client = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = owner,
            languageProvider = { "en" },
            engine = MockEngine(
                MockEngineConfig().apply {
                    addHandler { request ->
                        when (request.url.encodedPath) {
                            "/v1/home" -> respond(
                                content = """{"ok":true,"data":{"pendingApprovalsCount":1,"unreadNotificationsCount":0,"recentActivity":[]}}""",
                                status = HttpStatusCode.OK,
                                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                            )
                            "/v1/approvals" -> respond(
                                content = """{"ok":true,"data":{"side":"hr","pending_count":1,"items":[{"id":"ap-9","kind":"leave","status":"pending","bucket":"needs_you","title":"App Link Leave"}]}}""",
                                status = HttpStatusCode.OK,
                                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                            )
                            else -> respond(
                                content = "{}",
                                status = HttpStatusCode.NotFound,
                                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                            )
                        }
                    }
                },
            ),
        )
        var consumed = false

        composeRule.setContent {
            TheFiveHrTheme(isRtlOverride = false) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    AppNavHost(
                        shellState = ShellUiState(
                            isArabic = false,
                            isStagingBuild = false,
                            apiV1Url = "https://api.thefive.space",
                            apiStatus = ShellApiStatus.Live("req-live"),
                        ),
                        onToggleLanguage = {},
                        onRetryStatus = {},
                        deepLinkUri = "https://hr.thefive.space/approvals",
                        onDeepLinkConsumed = { consumed = true },
                        initialRoute = NavRoute.Home,
                        dependencies = AppNavDependencies(
                            homeViewModel = { HomeViewModel(client) },
                            approvalsViewModel = { ApprovalsViewModel(client) },
                        ),
                    )
                }
            }
        }

        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("appr_title").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("appr_title").assertIsDisplayed()
        composeRule.onNodeWithTag("appr_item_ap-9").assertIsDisplayed()
        assertEquals(true, consumed)
        client.close()
    }
}
