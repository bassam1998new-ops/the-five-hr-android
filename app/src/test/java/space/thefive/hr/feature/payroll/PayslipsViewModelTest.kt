package space.thefive.hr.feature.payroll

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
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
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
import space.thefive.hr.core.network.PayslipItem
import space.thefive.hr.core.network.formatMinorUnits
import space.thefive.hr.core.network.isSafePdfUrl
import space.thefive.hr.core.network.sanitizePayslipNotes

@OptIn(ExperimentalCoroutinesApi::class)
class PayslipsViewModelTest {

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
    fun loadsPayslipsAndSwitchesYearFilter() = runTest(testDispatcher) {
        val client = buildClient { request ->
            val year = request.url.parameters["year"]
            val body = when (year) {
                "2025" -> """{"ok":true,"data":{"year":2025,"years":[2026,2025],"items":[{"id":"ps-2025","period":"2025-12","currency":"SAR","gross_minor":1000000,"deductions_minor":100000,"net_minor":900000,"status":"paid","has_pdf":false}]}}"""
                else -> """{"ok":true,"data":{"year":2026,"years":[2026,2025],"items":[{"id":"ps-2026","period":"2026-11","currency":"SAR","gross_minor":1200000,"deductions_minor":150000,"net_minor":1050000,"status":"approved","has_pdf":true}]}}"""
            }
            respond(body, HttpStatusCode.OK, jsonHeaders())
        }

        val vm = PayslipsViewModel(client)
        vm.loadPayslips(year = 2026)
        advanceUntilIdle()

        assertFalse(vm.uiState.value.isLoading)
        assertEquals(2026, vm.uiState.value.selectedYear)
        assertEquals("ps-2026", vm.uiState.value.payslips.first().id)
        assertEquals(1050000L, vm.uiState.value.payslips.first().netMinor)

        vm.selectYear(2025)
        advanceUntilIdle()

        assertEquals(2025, vm.uiState.value.selectedYear)
        assertEquals("ps-2025", vm.uiState.value.payslips.first().id)
        client.close()
    }

    @Test
    fun opensDetailBreakdownAndFetchesSignedPdfUrl() = runTest(testDispatcher) {
        val client = buildClient { request ->
            when (request.url.encodedPath) {
                "/v1/payslips/me/ps-1" -> respond(
                    """{"ok":true,"data":{"id":"ps-1","period":"2026-11","currency":"SAR","gross_minor":1500000,"deductions_minor":250050,"net_minor":1249950,"status":"paid","has_pdf":true,"notes":"Includes annual bonus","earnings":[{"code":"basic","label":"Basic Salary","amount_minor":1500000}],"deductions":[{"code":"tax","label":"Insurance","amount_minor":250050}]}}""",
                    HttpStatusCode.OK,
                    jsonHeaders(),
                )
                "/v1/payslips/me/ps-1/pdf" -> respond(
                    """{"ok":true,"data":{"url":"https://files.example.test/short-lived.pdf","expires_in_seconds":60}}""",
                    HttpStatusCode.OK,
                    jsonHeaders(),
                )
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }

        val vm = PayslipsViewModel(client)
        vm.openPayslipDetail(
            PayslipItem(
                id = "ps-1",
                period = "2026-11",
                currency = "SAR",
                grossMinor = 1500000L,
                deductionsMinor = 250050L,
                netMinor = 1249950L,
                status = "paid",
                hasPdf = true,
            ),
        )
        advanceUntilIdle()

        val detail = vm.uiState.value.selectedPayslip
        assertTrue(vm.uiState.value.showDetailDialog)
        assertNotNull(detail)
        assertEquals(1, detail?.earnings?.size)
        assertEquals(1, detail?.deductions?.size)

        vm.requestPdfUrl("ps-1")
        advanceUntilIdle()

        assertEquals("https://files.example.test/short-lived.pdf", vm.uiState.value.pendingPdfUrl)
        assertNull(vm.uiState.value.pdfError)

        vm.consumePendingPdfUrl()
        assertNull(vm.uiState.value.pendingPdfUrl)
        client.close()
    }

    @Test
    fun handles404MissingPdfGracefully() = runTest(testDispatcher) {
        val client = buildClient { request ->
            when (request.url.encodedPath) {
                "/v1/payslips/me/ps-1/pdf" -> respond(
                    """{"ok":false,"error":{"code":"pdf_not_found","message":"No PDF"}}""",
                    HttpStatusCode.NotFound,
                    jsonHeaders(),
                )
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }

        val vm = PayslipsViewModel(client)
        vm.requestPdfUrl("ps-1")
        advanceUntilIdle()

        assertEquals(PayslipsUiState.PDF_NOT_AVAILABLE, vm.uiState.value.pdfError)
        assertNull(vm.uiState.value.pendingPdfUrl)
        client.close()
    }

    @Test
    fun handles403NoLinkedEmployeeWithAccessRequestDialog() = runTest(testDispatcher) {
        val client = buildClient { request ->
            when (request.url.encodedPath) {
                "/v1/payslips/me" -> respond(
                    """{"ok":false,"error":{"code":"no_linked_employee","message":"Link employee first"}}""",
                    HttpStatusCode.Forbidden,
                    jsonHeaders(),
                )
                "/v1/access-requests" -> respond(
                    """{"ok":true,"data":{"id":"ar-1","status":"pending"}}""",
                    HttpStatusCode.OK,
                    jsonHeaders(),
                )
                else -> respond("{}", HttpStatusCode.NotFound, jsonHeaders())
            }
        }

        val vm = PayslipsViewModel(client)
        vm.loadPayslips(year = 2026)
        advanceUntilIdle()

        assertTrue(vm.uiState.value.accessDenied)
        assertTrue(vm.uiState.value.showRequestAccessDialog)
        assertTrue(vm.uiState.value.payslips.isEmpty())

        vm.submitAccessRequest("Please link my employee record")
        advanceUntilIdle()

        assertTrue(vm.uiState.value.accessRequestPending)
        client.close()
    }

    @Test
    fun formatsMinorUnitsAndSanitizesLinks() {
        assertEquals("SAR 12,499.50", formatMinorUnits(1249950L, "SAR"))
        assertEquals("-SAR 250.05", formatMinorUnits(-25005L, "SAR"))
        assertEquals("EGP 0.00", formatMinorUnits(0L, "egp"))
        assertEquals(
            "Approved bonus included",
            sanitizePayslipNotes("Approved bonus included https://checkout.example.test/pay"),
        )
        assertNull(sanitizePayslipNotes("https://pay.example.test"))
        assertTrue(isSafePdfUrl("https://files.example.test/slip.pdf"))
        assertFalse(isSafePdfUrl("http://insecure.example.test/slip.pdf"))
        assertFalse(isSafePdfUrl("file:///sdcard/slip.pdf"))
    }
}
