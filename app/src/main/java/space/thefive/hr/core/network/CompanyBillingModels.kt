package space.thefive.hr.core.network

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.json.JsonNames
import java.net.URI
import java.util.Locale

/**
 * Single invoice record returned inside `GET /v1/billing/invoices`.
 * Monetary amounts use integer minor units (`Long`) with zero floating-point values.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class BillingInvoiceItem(
    val id: String = "",
    @SerialName("number")
    @JsonNames("invoiceNumber", "invoice_number")
    val number: String = "",
    val period: String = "",
    @SerialName("amountMinor")
    @JsonNames("amount_minor", "totalMinor", "total_minor")
    val amountMinor: Long = 0L,
    val currency: String = "USD",
    val status: String = "paid",
    @SerialName("issuedAt")
    @JsonNames("issued_at")
    val issuedAt: String = "",
    @SerialName("notes")
    @JsonNames("memo")
    val notes: String? = null,
    @SerialName("hasPdf")
    @JsonNames("has_pdf")
    val hasPdf: Boolean = false,
)

/**
 * View-only billing overview composed from `GET /v1/billing/summary` and `GET /v1/billing/invoices`.
 * Contains no checkout, upgrade, or payment URLs (`ANDROID-PLAY-001`).
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class BillingOverviewResponse(
    @SerialName("planName")
    @JsonNames("plan_name")
    val planName: String = "",
    @SerialName("planStatus")
    @JsonNames("plan_status", "status")
    val planStatus: String = "active",
    @SerialName("activeSeats")
    @JsonNames("active_seats", "seatCount", "seat_count")
    val activeSeats: Int = 0,
    @SerialName("seatLimit")
    @JsonNames("seat_limit")
    val seatLimit: Int? = null,
    @SerialName("dinaCreditsUsed")
    @JsonNames("dina_credits_used", "dinaUsage", "dina_usage")
    val dinaCreditsUsed: Int = 0,
    @SerialName("dinaCreditsLimit")
    @JsonNames("dina_credits_limit", "dinaLimit", "dina_limit")
    val dinaCreditsLimit: Int? = null,
    @SerialName("renewalDate")
    @JsonNames("renewal_date")
    val renewalDate: String? = null,
    val invoices: List<BillingInvoiceItem> = emptyList(),
    @SerialName("grantorCount")
    @JsonNames("grantor_count")
    val grantorCount: Int? = null,
)

/** Canonical server `GET /v1/billing/summary` payload (`services/api/src/billing-routes.ts`). */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
internal data class BillingSummaryWireResponse(
    @SerialName("planId")
    @JsonNames("plan_id")
    val planId: String? = null,
    @SerialName("planName")
    @JsonNames("plan_name")
    val planName: String = "",
    @SerialName("status")
    @JsonNames("planStatus", "plan_status")
    val status: String = "inactive",
    @SerialName("billingInterval")
    @JsonNames("billing_interval")
    val billingInterval: String? = null,
    val currency: String? = null,
    @SerialName("amountMinor")
    @JsonNames("amount_minor")
    val amountMinor: Long? = null,
    @SerialName("seatCount")
    @JsonNames("seat_count", "activeSeats", "active_seats")
    val seatCount: Int = 0,
    @SerialName("seatLimit")
    @JsonNames("seat_limit")
    val seatLimit: Int? = null,
    @SerialName("dinaUsage")
    @JsonNames("dina_usage", "dinaCreditsUsed", "dina_credits_used")
    val dinaUsage: Int = 0,
    @SerialName("dinaLimit")
    @JsonNames("dina_limit", "dinaCreditsLimit", "dina_credits_limit")
    val dinaLimit: Int? = null,
    @SerialName("renewalDate")
    @JsonNames("renewal_date")
    val renewalDate: String? = null,
    @SerialName("cancelAtPeriodEnd")
    @JsonNames("cancel_at_period_end")
    val cancelAtPeriodEnd: Boolean = false,
    @SerialName("grantorCount")
    @JsonNames("grantor_count")
    val grantorCount: Int? = null,
)

/** Canonical server `GET /v1/billing/invoices` invoice entry. */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
internal data class BillingInvoiceWireItem(
    val id: String = "",
    @SerialName("invoiceNumber")
    @JsonNames("invoice_number", "number")
    val invoiceNumber: String? = null,
    val period: String? = null,
    @SerialName("periodStart")
    @JsonNames("period_start")
    val periodStart: String? = null,
    @SerialName("periodEnd")
    @JsonNames("period_end")
    val periodEnd: String? = null,
    @SerialName("totalMinor")
    @JsonNames("total_minor", "amountMinor", "amount_minor")
    val totalMinor: Long = 0L,
    val currency: String = "USD",
    val status: String = "paid",
    @SerialName("issuedAt")
    @JsonNames("issued_at")
    val issuedAt: String = "",
    @SerialName("memo")
    @JsonNames("notes")
    val memo: String? = null,
    @SerialName("hasPdf")
    @JsonNames("has_pdf")
    val hasPdf: Boolean = false,
) {
    fun toBillingInvoiceItem(): BillingInvoiceItem {
        val start = periodStart?.trim()?.take(10)?.takeIf { it.isNotEmpty() }
        val end = periodEnd?.trim()?.take(10)?.takeIf { it.isNotEmpty() }
        val formattedPeriod = period?.trim()?.takeIf { it.isNotEmpty() } ?: when {
            start != null && end != null -> if (start == end) start else "$start – $end"
            start != null -> start
            end != null -> end
            else -> ""
        }
        return BillingInvoiceItem(
            id = id,
            number = invoiceNumber?.trim().orEmpty(),
            period = formattedPeriod,
            amountMinor = totalMinor,
            currency = currency,
            status = status,
            issuedAt = issuedAt,
            notes = sanitizeBillingCopy(memo),
            hasPdf = hasPdf,
        )
    }
}

/** Canonical server `GET /v1/billing/invoices` response payload. */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
internal data class BillingInvoicesWireResponse(
    val invoices: List<BillingInvoiceWireItem> = emptyList(),
    val limit: Int = 25,
    val offset: Int = 0,
    @SerialName("hasMore")
    @JsonNames("has_more")
    val hasMore: Boolean = false,
)

/**
 * Response for `GET /v1/billing/invoices/{invoiceId}/pdf`.
 * Canonical `/v1` server returns raw sanitized `application/pdf` bytes ([pdfBytes]);
 * also retains Play-safe short-lived HTTPS [url] compatibility.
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
    @Transient
    val pdfBytes: ByteArray? = null,
    @Transient
    val fileName: String? = null,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is InvoicePdfUrlResponse) return false
        return url == other.url &&
            expiresInSeconds == other.expiresInSeconds &&
            pdfBytes.contentEquals(other.pdfBytes) &&
            fileName == other.fileName
    }

    override fun hashCode(): Int {
        var result = url.hashCode()
        result = 31 * result + (expiresInSeconds ?: 0)
        result = 31 * result + (pdfBytes?.contentHashCode() ?: 0)
        result = 31 * result + (fileName?.hashCode() ?: 0)
        return result
    }
}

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
    @JsonNames("company_name", "name")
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
 * Generic mutation confirmation returned by `POST /v1/support/tickets`.
 */
@Serializable
data class CompanyActionResponse(
    val id: String = "",
    val status: String = "ok",
)

/** Canonical wire DTOs for Company / Work Tools / Search / Support endpoints. */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
internal data class TaskWireItem(
    val id: String = "",
    val title: String = "",
    @SerialName("assigneeName")
    @JsonNames("assignee_name")
    val assigneeName: String? = null,
    @SerialName("dueLocalDate")
    @JsonNames("due_local_date", "dueDate", "due_date", "dueAt", "due_at")
    val dueDate: String? = null,
    @SerialName("doneAt")
    @JsonNames("done_at")
    val doneAt: String? = null,
    val status: String? = null,
    val priority: String = "normal",
) {
    fun toCompanyTaskItem(): CompanyTaskItem = CompanyTaskItem(
        id = id,
        title = title,
        assigneeName = assigneeName,
        dueDate = dueDate?.take(10),
        status = status?.takeIf { it.isNotBlank() } ?: if (!doneAt.isNullOrBlank()) "done" else "open",
        priority = priority,
    )
}

@Serializable
internal data class TasksListWireResponse(
    val tasks: List<TaskWireItem> = emptyList(),
)

@Serializable
internal data class PatchTaskWireRequest(
    val done: Boolean,
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
internal data class CalendarEventWireItem(
    val id: String = "",
    val title: String = "",
    @SerialName("startsAt")
    @JsonNames("starts_at", "date", "bookedSlot")
    val date: String? = null,
    val kind: String = "event",
) {
    fun toCalendarEvent(): CompanyCalendarEvent = CompanyCalendarEvent(
        id = id,
        title = title,
        date = date?.take(10).orEmpty(),
        kind = kind,
    )
}

@Serializable
internal data class CalendarEventsListWireResponse(
    val events: List<CalendarEventWireItem> = emptyList(),
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
internal data class SimpleNamedStatusItem(
    val id: String = "",
    @SerialName("name")
    @JsonNames("title")
    val name: String = "",
    val status: String = "active",
    @SerialName("updatedAt")
    @JsonNames("updated_at", "createdAt", "created_at")
    val updatedAt: String? = null,
    val description: String? = null,
    val category: String? = null,
)

@Serializable
internal data class ProjectsListWireResponse(
    val projects: List<SimpleNamedStatusItem> = emptyList(),
)

@Serializable
internal data class AssetsListWireResponse(
    val assets: List<SimpleNamedStatusItem> = emptyList(),
)

@Serializable
internal data class FinanceTotalWire(
    val currency: String = "EGP",
    val payslips: Int = 0,
    val netTotalMinor: Long = 0L,
)

@Serializable
internal data class FinanceSummaryWireResponse(
    val period: String = "",
    val totals: List<FinanceTotalWire> = emptyList(),
)

@Serializable
internal data class ReportDefinitionWire(
    val id: String = "",
    val key: String = "",
    val title: String = "",
    val category: String = "operations",
    val recordCount: Int? = null,
    val available: Boolean = true,
)

@Serializable
internal data class ReportsListWireResponse(
    val reports: List<ReportDefinitionWire> = emptyList(),
)

@Serializable
internal data class AuditTrailWireItem(
    val id: String = "",
    val action: String = "",
    val entity: String? = null,
    val summary: String? = null,
    val at: String = "",
)

@Serializable
internal data class AuditTrailWireResponse(
    val items: List<AuditTrailWireItem> = emptyList(),
)

@Serializable
internal data class CreateSupportTicketWireRequest(
    val subject: String,
    val body: String,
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
