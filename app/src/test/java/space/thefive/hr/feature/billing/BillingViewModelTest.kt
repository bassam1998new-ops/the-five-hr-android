package space.thefive.hr.feature.billing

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

@OptIn(ExperimentalCoroutinesApi::class)
class BillingViewModelTest {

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
            retryDelayMillis = 0L,
        )
    }

    @Test
    fun loadBillingPopulatesPlanUsageAndInvoices() = runTest(testDispatcher) {
        val client = buildClient { request ->
            when {
                request.method == HttpMethod.Get && request.url.encodedPath == "/v1/billing/summary" -> respond(
                    """
                    {
                      "ok": true,
                      "data": {
                        "planId": "enterprise",
                        "planName": "Enterprise",
                        "status": "active",
                        "seatCount": 42,
                        "seatLimit": 50,
                        "dinaUsage": 640,
                        "dinaLimit": 2000,
                        "renewalDate": "2027-02-01",
                        "grantorCount": 1
                      }
                    }
                    """.trimIndent(),
                    HttpStatusCode.OK,
                    jsonHeaders(),
                )
                request.method == HttpMethod.Get && request.url.encodedPath == "/v1/billing/invoices" -> respond(
                    """
                    {
                      "ok": true,
                      "data": {
                        "invoices": [
                          {
                            "id": "inv-1",
                            "invoiceNumber": "INV-2026-12",
                            "periodStart": "2026-12-01",
                            "periodEnd": "2026-12-31",
                            "totalMinor": 129900,
                            "currency": "USD",
                            "status": "paid",
                            "issuedAt": "2026-12-01",
                            "memo": "Auto-settled",
                            "hasPdf": true
                          }
                        ],
                        "limit": 25,
                        "offset": 0,
                        "hasMore": false
                      }
                    }
                    """.trimIndent(),
                    HttpStatusCode.OK,
                    jsonHeaders(),
                )
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }

        val vm = BillingViewModel(client)
        vm.loadBilling()
        advanceUntilIdle()

        val state = vm.uiState.value
        assertFalse(state.isLoading)
        assertFalse(state.isDenied)
        assertNull(state.errorMessage)
        assertEquals("Enterprise", state.overview?.planName)
        assertEquals(42, state.overview?.activeSeats)
        assertEquals(50, state.overview?.seatLimit)
        assertEquals(640, state.overview?.dinaCreditsUsed)
        assertEquals(2000, state.overview?.dinaCreditsLimit)
        assertEquals(129900L, state.overview?.invoices?.first()?.amountMinor)
        assertEquals(1, state.grantorCount)
        client.close()
    }

    @Test
    fun requestInvoicePdfAllowsSafeUrlAndBlocksPaymentOrCheckoutUrls() = runTest(testDispatcher) {
        var returnedUrl = "https://files.thefive.space/invoices/inv-1.pdf?sig=safe"
        val client = buildClient { request ->
            when {
                request.method == HttpMethod.Get && request.url.encodedPath == "/v1/billing/summary" -> respond(
                    """{"ok":true,"data":{"planName":"Growth","status":"active","seatCount":10}}""",
                    HttpStatusCode.OK,
                    jsonHeaders(),
                )
                request.method == HttpMethod.Get && request.url.encodedPath == "/v1/billing/invoices" -> respond(
                    """
                    {
                      "ok": true,
                      "data": {
                        "invoices": [
                          {"id": "inv-1", "invoiceNumber": "INV-1", "periodStart": "2026-12-01", "periodEnd": "2026-12-31", "totalMinor": 50000, "currency": "USD", "status": "paid", "issuedAt": "2026-12-01", "hasPdf": true},
                          {"id": "inv-2", "invoiceNumber": "INV-2", "periodStart": "2026-11-01", "periodEnd": "2026-11-30", "totalMinor": 50000, "currency": "USD", "status": "paid", "issuedAt": "2026-11-01", "hasPdf": false}
                        ],
                        "limit": 25,
                        "offset": 0,
                        "hasMore": false
                      }
                    }
                    """.trimIndent(),
                    HttpStatusCode.OK,
                    jsonHeaders(),
                )
                request.method == HttpMethod.Get && request.url.encodedPath == "/v1/billing/invoices/inv-1/pdf" -> respond(
                    """{"ok":true,"data":{"url":"$returnedUrl","expires_in_seconds":60}}""",
                    HttpStatusCode.OK,
                    jsonHeaders(),
                )
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }

        val vm = BillingViewModel(client)
        vm.loadBilling()
        advanceUntilIdle()

        // Safe URL succeeds
        vm.requestInvoicePdf("inv-1")
        advanceUntilIdle()
        assertEquals("https://files.thefive.space/invoices/inv-1.pdf?sig=safe", vm.uiState.value.pendingPdfUrl)
        assertNull(vm.uiState.value.errorMessage)

        vm.consumePendingPdfUrl()
        assertNull(vm.uiState.value.pendingPdfUrl)

        // Payment / checkout / stripe / subscribe URLs are strictly blocked
        val unsafeUrls = listOf(
            "https://checkout.stripe.com/c/pay/cs_123",
            "https://cdn.thefive.space/pay/inv-1.pdf",
            "https://cdn.thefive.space/invoices/inv-1.pdf?checkout=1",
            "https://cdn.thefive.space/billing-portal/abc",
            "https://cdn.thefive.space/subscribe?plan=pro",
            "http://files.thefive.space/invoices/inv-1.pdf",
        )
        for (unsafe in unsafeUrls) {
            returnedUrl = unsafe
            vm.requestInvoicePdf("inv-1")
            advanceUntilIdle()
            assertNull("Expected blocked URL: $unsafe", vm.uiState.value.pendingPdfUrl)
            assertEquals(BillingUiState.ERROR_UNSAFE_PDF_URL, vm.uiState.value.errorMessage)
        }

        // Invoice without PDF sets unavailable error marker without network call
        vm.requestInvoicePdf("inv-2")
        advanceUntilIdle()
        assertEquals(BillingUiState.ERROR_PDF_UNAVAILABLE, vm.uiState.value.errorMessage)

        client.close()
    }

    @Test
    fun loadBilling403OpensRequestAccessDialogAndSubmitsForBillingSection() = runTest(testDispatcher) {
        var capturedSection: String? = null
        val client = buildClient { request ->
            when {
                request.method == HttpMethod.Get && request.url.encodedPath == "/v1/billing/summary" -> respond(
                    """{"ok":false,"error":{"code":"forbidden","message":"Forbidden"}}""",
                    HttpStatusCode.Forbidden,
                    jsonHeaders(),
                )
                request.method == HttpMethod.Post && request.url.encodedPath == "/v1/access-requests" -> {
                    capturedSection = request.body.toString()
                    respond(
                        """{"ok":true,"data":{"id":"req-bil-1","status":"pending"}}""",
                        HttpStatusCode.OK,
                        jsonHeaders(),
                    )
                }
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }

        val vm = BillingViewModel(client)
        vm.loadBilling()
        advanceUntilIdle()

        assertFalse(vm.uiState.value.isLoading)
        assertTrue(vm.uiState.value.isDenied)
        assertTrue(vm.uiState.value.showRequestAccessDialog)

        vm.submitAccessRequest("Need invoice copies for audit")
        advanceUntilIdle()

        assertTrue(vm.uiState.value.accessRequestPending)
        assertTrue(capturedSection?.contains(BillingViewModel.SECTION_KEY_BILLING) == true)
        client.close()
    }

    @Test
    fun requestInvoicePdfHandlesCanonicalBinaryPdfBytes() = runTest(testDispatcher) {
        val samplePdf = "%PDF-1.4\n1 0 obj\n<<>>\nendobj\n%%EOF".toByteArray(Charsets.ISO_8859_1)
        val client = buildClient { request ->
            when {
                request.method == HttpMethod.Get && request.url.encodedPath == "/v1/billing/summary" -> respond(
                    """{"ok":true,"data":{"planName":"Scale","status":"active","seatCount":8}}""",
                    HttpStatusCode.OK,
                    jsonHeaders(),
                )
                request.method == HttpMethod.Get && request.url.encodedPath == "/v1/billing/invoices" -> respond(
                    """{"ok":true,"data":{"invoices":[{"id":"inv-pdf-1","invoiceNumber":"INV-42","totalMinor":10000,"currency":"USD","status":"paid","issuedAt":"2026-12-01","hasPdf":true}],"limit":25,"offset":0,"hasMore":false}}""",
                    HttpStatusCode.OK,
                    jsonHeaders(),
                )
                request.method == HttpMethod.Get && request.url.encodedPath == "/v1/billing/invoices/inv-pdf-1/pdf" -> respond(
                    content = samplePdf,
                    status = HttpStatusCode.OK,
                    headers = headersOf(
                        HttpHeaders.ContentType to listOf("application/pdf"),
                        HttpHeaders.ContentDisposition to listOf("""attachment; filename="invoice-INV-42.pdf""""),
                    ),
                )
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }

        val vm = BillingViewModel(client)
        vm.loadBilling()
        advanceUntilIdle()

        vm.requestInvoicePdf("inv-pdf-1")
        advanceUntilIdle()

        val doc = vm.uiState.value.pendingPdfDocument
        assertEquals("invoice-INV-42.pdf", doc?.fileName)
        assertTrue(doc?.bytes?.contentEquals(samplePdf) == true)
        assertNull(vm.uiState.value.errorMessage)

        vm.consumePendingPdfUrl()
        assertNull(vm.uiState.value.pendingPdfDocument)
        client.close()
    }
}
