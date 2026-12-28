package space.thefive.hr.core.network

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNames
import java.net.URI
import java.util.Locale

/**
 * Single invoice record returned inside `GET /v1/billing/overview`.
 * Monetary amounts use integer minor units (`Long`) with zero floating-point values.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class BillingInvoiceItem(
    val id: String = "",
    val number: String = "",
    val period: String = "",
    @SerialName("amountMinor")
    @JsonNames("amount_minor")
    val amountMinor: Long = 0L,
    val currency: String = "USD",
    val status: String = "paid",
    @SerialName("issuedAt")
    @JsonNames("issued_at")
    val issuedAt: String = "",
    val notes: String? = null,
    @SerialName("hasPdf")
    @JsonNames("has_pdf")
    val hasPdf: Boolean = false,
)

/**
 * View-only billing overview returned by `GET /v1/billing/overview`.
 * Contains no checkout, upgrade, or payment URLs (`ANDROID-PLAY-001`).
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class BillingOverviewResponse(
    @SerialName("planName")
    @JsonNames("plan_name")
    val planName: String = "",
    @SerialName("planStatus")
    @JsonNames("plan_status")
    val planStatus: String = "active",
    @SerialName("activeSeats")
    @JsonNames("active_seats")
    val activeSeats: Int = 0,
    @SerialName("seatLimit")
    @JsonNames("seat_limit")
    val seatLimit: Int? = null,
    @SerialName("dinaCreditsUsed")
    @JsonNames("dina_credits_used")
    val dinaCreditsUsed: Int = 0,
    @SerialName("dinaCreditsLimit")
    @JsonNames("dina_credits_limit")
    val dinaCreditsLimit: Int? = null,
    @SerialName("renewalDate")
    @JsonNames("renewal_date")
    val renewalDate: String? = null,
    val invoices: List<BillingInvoiceItem> = emptyList(),
    @SerialName("grantorCount")
    @JsonNames("grantor_count")
    val grantorCount: Int? = null,
)

/**
 * Short-lived signed URL response for `GET /v1/billing/invoices/{invoiceId}/pdf`.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class InvoicePdfUrlResponse(
    @SerialName("url")
    @JsonNames("signed_url", "signedUrl")
    val url: String = "",
    @SerialName("expiresInSeconds")
    @JsonNames("expires_in_seconds", "expiresIn")
    val expiresInSeconds: Int? = null,
)

private val billingUrlPattern = Regex("""(?:https?://|www\.)\S+""", RegexOption.IGNORE_CASE)
private val forbiddenBillingPathTokens = listOf("pay", "checkout", "stripe", "billing-portal", "subscribe")
private val forbiddenBillingHostTokens = listOf("checkout", "stripe", "billing-portal")

/**
 * Strips all `http(s)://` and `www.` links from server-provided billing copy or invoice notes
 * so no payment or external billing link can ever be displayed or inferred (`ANDROID-PLAY-001`).
 */
fun sanitizeBillingCopy(raw: String?): String? {
    if (raw.isNullOrBlank()) return null
    val cleaned = billingUrlPattern.replace(raw, "")
        .replace(Regex("""\s{2,}"""), " ")
        .trim()
    return cleaned.takeIf { it.isNotEmpty() }
}

/**
 * Validates that an invoice PDF URL is strictly HTTPS with a non-blank host and that its
 * path/query/fragment does not contain payment or checkout tokens (`pay`, `checkout`, `stripe`,
 * `billing-portal`, `subscribe`) (`ANDROID-PLAY-001`).
 */
fun isPlaySafeInvoicePdfUrl(url: String?): Boolean {
    val trimmed = url?.trim() ?: return false
    if (!trimmed.startsWith("https://", ignoreCase = true)) return false
    val uri = runCatching { URI(trimmed) }.getOrNull() ?: return false
    val host = uri.host?.trim()?.lowercase(Locale.US)
    if (!uri.scheme.equals("https", ignoreCase = true) || host.isNullOrBlank()) {
        return false
    }
    if (forbiddenBillingHostTokens.any { token -> host.contains(token) }) {
        return false
    }
    val pathAndQuery = buildString {
        uri.rawPath?.let { append(it) }
        uri.rawQuery?.let {
            append('?')
            append(it)
        }
        uri.rawFragment?.let {
            append('#')
            append(it)
        }
    }.lowercase(Locale.US)
    return forbiddenBillingPathTokens.none { token -> pathAndQuery.contains(token) }
}

/**
 * Workspace company overview and notification preference toggles returned inside `GET /v1/company/hub`
 * and `PATCH /v1/company/preferences`.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class CompanySettingsOverview(
    @SerialName("companyName")
    @JsonNames("company_name")
    val companyName: String = "",
    val country: String? = null,
    val timezone: String? = null,
    @SerialName("workweekDays")
    @JsonNames("workweek_days")
    val workweekDays: List<String> = emptyList(),
    @SerialName("pushApprovalsEnabled")
    @JsonNames("push_approvals_enabled")
    val pushApprovalsEnabled: Boolean = true,
    @SerialName("pushPayrollEnabled")
    @JsonNames("push_payroll_enabled")
    val pushPayrollEnabled: Boolean = true,
    @SerialName("pushAnnouncementsEnabled")
    @JsonNames("push_announcements_enabled")
    val pushAnnouncementsEnabled: Boolean = true,
    val version: Int = 1,
    @SerialName("grantorCount")
    @JsonNames("grantor_count")
    val grantorCount: Int? = null,
)

/**
 * Request body for `PATCH /v1/company/preferences`.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class UpdateCompanyNotificationPrefsRequest(
    @SerialName("pushApprovalsEnabled")
    @JsonNames("push_approvals_enabled")
    val pushApprovalsEnabled: Boolean? = null,
    @SerialName("pushPayrollEnabled")
    @JsonNames("push_payroll_enabled")
    val pushPayrollEnabled: Boolean? = null,
    @SerialName("pushAnnouncementsEnabled")
    @JsonNames("push_announcements_enabled")
    val pushAnnouncementsEnabled: Boolean? = null,
    @SerialName("expectedVersion")
    @JsonNames("expected_version")
    val expectedVersion: Int? = null,
)

/**
 * Company task item returned in `GET /v1/company/hub` and `PATCH /v1/company/tasks/{taskId}`.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class CompanyTaskItem(
    val id: String = "",
    val title: String = "",
    @SerialName("assigneeName")
    @JsonNames("assignee_name")
    val assigneeName: String? = null,
    @SerialName("dueDate")
    @JsonNames("due_date")
    val dueDate: String? = null,
    val status: String = "open",
    val priority: String = "normal",
)

/**
 * Company calendar holiday or event returned in `GET /v1/company/hub`.
 */
@Serializable
data class CompanyCalendarEvent(
    val id: String = "",
    val title: String = "",
    val date: String = "",
    val kind: String = "holiday",
)

/**
 * Unified operational entry covering projects, assets, finance summary, reports, audit log,
 * and product updates returned in `GET /v1/company/hub`.
 * Monetary amounts use integer minor units (`Long`) with zero floating-point values.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class CompanyOperationsItem(
    val id: String = "",
    val category: String = "",
    val title: String = "",
    val subtitle: String? = null,
    val status: String = "active",
    @SerialName("amountMinor")
    @JsonNames("amount_minor")
    val amountMinor: Long? = null,
    val currency: String? = null,
    val timestamp: String? = null,
)

/**
 * Workspace search match returned by `GET /v1/company/search?q=...`.
 */
@Serializable
data class CompanySearchResult(
    val id: String = "",
    val kind: String = "",
    val title: String = "",
    val subtitle: String? = null,
)

/**
 * Response payload for `GET /v1/company/hub`.
 */
@Serializable
data class CompanyHubResponse(
    val settings: CompanySettingsOverview = CompanySettingsOverview(),
    val tasks: List<CompanyTaskItem> = emptyList(),
    val events: List<CompanyCalendarEvent> = emptyList(),
    val operations: List<CompanyOperationsItem> = emptyList(),
)

/**
 * Response payload for `GET /v1/company/search?q=...`.
 */
@Serializable
data class CompanySearchResponse(
    val results: List<CompanySearchResult> = emptyList(),
)

/**
 * Request body for `PATCH /v1/company/tasks/{taskId}`.
 */
@Serializable
data class UpdateCompanyTaskStatusRequest(
    val status: String,
)

/**
 * Request body for `POST /v1/company/support`.
 */
@Serializable
data class CreateSupportTicketRequest(
    val subject: String,
    val message: String,
)

/**
 * Generic mutation confirmation returned by `POST /v1/company/support`.
 */
@Serializable
data class CompanyActionResponse(
    val id: String = "",
    val status: String = "ok",
)

/** Staging `GET /v1/reports/charts` (`packages/contracts/src/reports.ts`). */
@Serializable
data class AttendanceReportDay(
    val date: String = "",
    val present: Int = 0,
    val late: Int = 0,
    val missingCheckout: Int = 0,
    val onLeave: Int = 0,
    val expected: Int? = null,
)

@Serializable
data class AttendanceReportData(
    val month: String = "",
    val days: List<AttendanceReportDay> = emptyList(),
)

@Serializable
data class PaidPayrollMonthPoint(
    val period: String = "",
    val netMinor: Long = 0L,
    val employerCostMinor: Long = 0L,
    val payslips: Int = 0,
)

@Serializable
data class PaidPayrollCurrencySeries(
    val currency: String = "EGP",
    val months: List<PaidPayrollMonthPoint> = emptyList(),
)

@Serializable
data class PaidPayrollReportData(
    val periods: List<String> = emptyList(),
    val currencies: List<PaidPayrollCurrencySeries> = emptyList(),
)

@Serializable
data class HiringFunnelStage(
    val key: String = "",
    val label: String = "",
    val count: Int = 0,
)

@Serializable
data class HiringFunnelReportData(
    val stages: List<HiringFunnelStage> = emptyList(),
)

@Serializable
data class OpenRolesRecruiter(
    val id: String = "",
    val name: String = "",
    val openRoles: Int = 0,
)

@Serializable
data class OpenRolesReportData(
    val total: Int = 0,
    val recruiters: List<OpenRolesRecruiter> = emptyList(),
)

@Serializable
data class ReportsChartsResponse(
    val attendance: AttendanceReportData? = null,
    val paidPayroll: PaidPayrollReportData? = null,
    val hiringFunnel: HiringFunnelReportData? = null,
    val openRoles: OpenRolesReportData? = null,
    val unavailable: List<String> = emptyList(),
)
