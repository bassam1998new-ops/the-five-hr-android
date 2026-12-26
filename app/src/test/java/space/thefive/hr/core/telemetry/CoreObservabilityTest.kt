package space.thefive.hr.core.telemetry

import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import space.thefive.hr.core.auth.AuthTokenOwner
import space.thefive.hr.core.auth.InMemoryRefreshTokenStore
import space.thefive.hr.core.network.ApiV1Client
import space.thefive.hr.core.network.DinaSseClient
import space.thefive.hr.core.network.DinaStreamEvent
import space.thefive.hr.core.network.DinaStreamRequest

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class CoreObservabilityTest {

    @Test
    fun setEnabledFalseStopsRecordingImmediatelyAndRespectsBuildDisabled() {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        val breadcrumbs = mutableListOf<Map<String, Any>>()
        val events = mutableListOf<Pair<String, Map<String, Any>>>()
        val nonFatals = mutableListOf<Pair<String, String?>>()

        val observability = CoreObservability(
            context = context,
            buildEnabled = true,
            sentryDsn = "",
            postHogApiKey = "",
            releaseName = "1.0.0+1",
            environment = "staging",
            onRecordedBreadcrumb = { breadcrumbs.add(it) },
            onRecordedEvent = { name, attrs -> events.add(name to attrs) },
            onRecordedNonFatal = { tag, reqId -> nonFatals.add(tag to reqId) },
        )

        assertTrue(observability.isEnabled())
        observability.recordApiBreadcrumb("GET", "/v1/home", 200, "req-1", 12L)
        observability.recordScreenView("HomeScreen")
        observability.recordEvent("leave_submit", mapOf("outcome" to "ok", "salary" to 9999))
        observability.recordNonFatal("parse_error", IllegalStateException("boom"), "req-2")

        assertEquals(1, breadcrumbs.size)
        assertEquals(2, events.size)
        assertFalse(events[1].second.containsKey("salary"))
        assertEquals(1, nonFatals.size)

        observability.setEnabled(false)
        assertFalse(observability.isEnabled())

        observability.recordApiBreadcrumb("POST", "/v1/leave/requests", 201, "req-3", 25L)
        observability.recordScreenView("LeaveScreen")
        observability.recordEvent("check_in", mapOf("outcome" to "ok"))
        observability.recordNonFatal("net_error", IllegalStateException("ignored"), "req-4")

        // Counts must remain unchanged after opt-out
        assertEquals(1, breadcrumbs.size)
        assertEquals(2, events.size)
        assertEquals(1, nonFatals.size)

        // Build-time disabled build never activates even if setEnabled(true) is called
        val buildDisabled = CoreObservability(
            context = context,
            buildEnabled = false,
            sentryDsn = "",
            postHogApiKey = "",
            releaseName = "1.0.0+1",
            environment = "production",
            onRecordedBreadcrumb = { breadcrumbs.add(it) },
        )
        assertFalse(buildDisabled.isEnabled())
        buildDisabled.setEnabled(true)
        assertFalse(buildDisabled.isEnabled())
        buildDisabled.recordApiBreadcrumb("GET", "/v1/home", 200, "req-5", 10L)
        assertEquals(1, breadcrumbs.size)
    }

    @Test
    fun apiV1ClientAndDinaSseClientRecordNormalizedRequestIdBreadcrumbs() = runTest {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        val breadcrumbs = mutableListOf<Map<String, Any>>()
        val observability = CoreObservability(
            context = context,
            buildEnabled = true,
            sentryDsn = "",
            postHogApiKey = "",
            releaseName = "1.0.0+5",
            environment = "staging",
            onRecordedBreadcrumb = { breadcrumbs.add(it) },
        )

        val tokenOwner = AuthTokenOwner(InMemoryRefreshTokenStore()).apply {
            setSessionTokens("acc-1", "ref-1", persistRefresh = false)
        }
        val personUuid = "550e8400-e29b-41d4-a716-446655440000"
        val apiClient = ApiV1Client(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = tokenOwner,
            languageProvider = { "en" },
            requestIdProvider = { "req-client-xyz" },
            engine = MockEngine { request ->
                when (request.url.encodedPath) {
                    "/v1/people/$personUuid" -> respond(
                        content = """{"ok":true,"data":{"id":"$personUuid","fullName":"Sara Ali"},"meta":{"requestId":"req-srv-people-1"}}""",
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                    )
                    else -> respond(
                        content = "{}",
                        status = HttpStatusCode.NotFound,
                        headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                    )
                }
            },
            observability = observability,
        )

        apiClient.fetchPersonDetail(personUuid)

        val sseClient = DinaSseClient(
            baseUrl = "https://api.staging.thefive.space",
            tokenOwner = tokenOwner,
            apiClient = apiClient,
            requestIdProvider = { "req-dina-stream-1" },
            engine = MockEngine {
                respond(
                    content = "data: {\"type\":\"done\"}\n\n",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "text/event-stream"),
                )
            },
            observability = observability,
        )
        val streamEvents = sseClient.streamChat(
            DinaStreamRequest(text = "Hi", requestKey = "rk-1", locale = "en"),
        ).toList()

        sseClient.close()
        apiClient.close()

        assertTrue(streamEvents.any { it is DinaStreamEvent.Finished })
        assertEquals(2, breadcrumbs.size)

        val apiCrumb = breadcrumbs[0]
        assertEquals("GET", apiCrumb["method"])
        assertEquals("/v1/people/{id}", apiCrumb["path_template"])
        assertEquals(200, apiCrumb["status_code"])
        assertEquals("req-srv-people-1", apiCrumb["request_id"])
        assertTrue((apiCrumb["duration_ms"] as Long) >= 0L)

        val sseCrumb = breadcrumbs[1]
        assertEquals("POST", sseCrumb["method"])
        assertEquals("/v1/dina/stream", sseCrumb["path_template"])
        assertEquals(200, sseCrumb["status_code"])
        assertEquals("req-dina-stream-1", sseCrumb["request_id"])
    }

    @Test
    fun manifestDisablesSentryAutoInitProvider() {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        val appInfo = context.packageManager.getApplicationInfo(
            context.packageName,
            PackageManager.GET_META_DATA,
        )
        val metaData = appInfo.metaData
        assertTrue(
            "AndroidManifest.xml must declare io.sentry.auto-init=false so SentryInitProvider does not crash on cold start",
            metaData != null && metaData.containsKey("io.sentry.auto-init"),
        )
        assertFalse(
            "io.sentry.auto-init must be false because CoreObservability initializes Sentry manually",
            metaData!!.getBoolean("io.sentry.auto-init", true),
        )
    }
}
