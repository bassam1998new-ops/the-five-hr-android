package space.thefive.hr.core.network

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNames

/**
 * Summary of an HR payroll run returned by `GET /v1/payroll/runs` and inside `PayrollRunDetailResponse`.
 * All monetary amounts are represented strictly as integer minor units (`Long`) with zero floats.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class PayrollRunSummary(
    val id: String = "",
    @SerialName("period")
    @JsonNames("period_label", "periodLabel")
    val period: String = "",
    val status: String = "draft",
    @SerialName("headcount")
    @JsonNames("employees_count", "employee_count", "employeesCount", "itemCount", "item_count")
    val headcount: Int? = null,
    @SerialName("grossMinor")
    @JsonNames("gross_minor")
    val grossMinor: Long? = null,
    @SerialName("deductionsMinor")
    @JsonNames("deductions_minor", "totalDeductionsMinor", "total_deductions_minor")
    val deductionsMinor: Long? = null,
    @SerialName("netMinor")
    @JsonNames("net_minor")
    val netMinor: Long? = null,
    @SerialName("adjustmentsCount")
    @JsonNames("adjustments_count")
    val adjustmentsCount: Int? = null,
    val currency: String = "SAR",
    @SerialName("payday")
    @JsonNames("pay_day")
    val payday: String? = null,
    @SerialName("paidAt")
    @JsonNames("paid_at")
    val paidAt: String? = null,
    val version: Int = 1,
    val inputVersion: Int? = null,
    val calculationVersion: Int? = null,
)

/**
 * Readiness checklist item or blocker inside a payroll run.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class PayrollBlocker(
    val id: String = "",
    val title: String = "",
    val description: String? = null,
    val blocking: Boolean = true,
    @SerialName("draftOnly")
    @JsonNames("draft_only")
    val draftOnly: Boolean = false,
    @SerialName("affectedCount")
    @JsonNames("affected_count")
    val affectedCount: Int = 0,
)

/**
 * Single employee payroll line item inside a payroll run.
 * All monetary fields are nullable integer minor units (`Long?`); `null` renders as `"—"` (never `0`).
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class PayrollRunEmployeeItem(
    val id: String = "",
    @SerialName("employeeId")
    @JsonNames("employee_id")
    val employeeId: String = "",
    @SerialName("name")
    @JsonNames("employeeName", "employee_name")
    val name: String = "",
    @SerialName("role")
    @JsonNames("jobTitle", "job_title")
    val role: String? = null,
    @SerialName("baseMinor")
    @JsonNames("base_minor", "grossMinor", "gross_minor")
    val baseMinor: Long? = null,
    @SerialName("bonusesMinor")
    @JsonNames("bonuses_minor")
    val bonusesMinor: Long? = null,
    @SerialName("deductionsMinor")
    @JsonNames("deductions_minor", "totalDeductionsMinor", "total_deductions_minor")
    val deductionsMinor: Long? = null,
    @SerialName("loansMinor")
    @JsonNames("loans_minor")
    val loansMinor: Long? = null,
    @SerialName("netMinor")
    @JsonNames("net_minor")
    val netMinor: Long? = null,
    val currency: String = "SAR",
    val status: String = "ready",
    @SerialName("deliveryStatus")
    @JsonNames("delivery_status", "emailStatus", "email_status")
    val deliveryStatus: String = "pending",
    @SerialName("notes")
    @JsonNames("note")
    val notes: String? = null,
)

/**
 * Response payload for `GET /v1/payroll/runs`.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class PayrollRunsResponse(
    val runs: List<PayrollRunSummary> = emptyList(),
    @SerialName("grantorCount")
    @JsonNames("grantor_count")
    val grantorCount: Int? = null,
)

/**
 * Response payload for `GET /v1/payroll/runs/{runId}` and run mutation endpoints.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class PayrollRunDetailResponse(
    val run: PayrollRunSummary = PayrollRunSummary(),
    val blockers: List<PayrollBlocker> = emptyList(),
    val employees: List<PayrollRunEmployeeItem> = emptyList(),
    @SerialName("partialNotice")
    @JsonNames("partial_notice")
    val partialNotice: String? = null,
)

/**
 * Request body for `POST /v1/payroll/runs/{runId}/items/{itemId}/adjustments`.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class PayrollAdjustmentRequest(
    val kind: String,
    val label: String,
    @SerialName("amountMinor")
    @JsonNames("amount_minor")
    val amountMinor: Long,
    @SerialName("expectedVersion")
    @JsonNames("expected_version")
    val expectedVersion: Int? = null,
)

/**
 * Request body for `POST /v1/payroll/runs/{runId}/approve`, `/pay`, and `/reopen`.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class PayrollTransitionRequest(
    @SerialName("expectedVersion")
    @JsonNames("expected_version")
    val expectedVersion: Int? = null,
    val note: String? = null,
)

/**
 * Workspace payroll settings returned by `GET /v1/payroll/settings`.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class PayrollSettingsData(
    @SerialName("defaultCurrency")
    @JsonNames("default_currency")
    val defaultCurrency: String = "SAR",
    @SerialName("paydayOfMonth")
    @JsonNames("payday_of_month", "payDay", "pay_day")
    val paydayOfMonth: Int = 28,
    @SerialName("autoEmailPayslips")
    @JsonNames("auto_email_payslips")
    val autoEmailPayslips: Boolean = false,
    @SerialName("requireAttendanceSync")
    @JsonNames("require_attendance_sync")
    val requireAttendanceSync: Boolean = true,
    val version: Int = 1,
)

/**
 * Request body for `PATCH /v1/payroll/settings` with compare-and-set version.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class UpdatePayrollSettingsRequest(
    @SerialName("paydayOfMonth")
    @JsonNames("payday_of_month")
    val paydayOfMonth: Int? = null,
    @SerialName("autoEmailPayslips")
    @JsonNames("auto_email_payslips")
    val autoEmailPayslips: Boolean? = null,
    @SerialName("requireAttendanceSync")
    @JsonNames("require_attendance_sync")
    val requireAttendanceSync: Boolean? = null,
    @SerialName("expectedVersion")
    @JsonNames("expected_version")
    val expectedVersion: Int? = null,
)

/**
 * Parses a positive decimal monetary string into integer minor units (`Long`) using pure
 * integer string arithmetic (zero floating-point operations).
 *
 * Returns `null` for blank, non-numeric, negative, zero, dangling decimal, or > 2-decimal inputs.
 */
fun parseDecimalToMinorUnits(raw: String): Long? {
    val trimmed = raw.trim().replace(",", "")
    if (trimmed.isEmpty()) return null
    val parts = trimmed.split('.')
    if (parts.size > 2) return null

    val wholePart = parts[0]
    val fracPart = if (parts.size == 2) parts[1] else ""

    if (wholePart.isEmpty() && fracPart.isEmpty()) return null
    if (parts.size == 2 && fracPart.isEmpty()) return null
    if (wholePart.isNotEmpty() && !wholePart.all { it in '0'..'9' }) return null
    if (!fracPart.all { it in '0'..'9' }) return null
    if (fracPart.length > 2) return null

    val whole = if (wholePart.isEmpty()) 0L else wholePart.toLongOrNull() ?: return null
    val frac = when (fracPart.length) {
        0 -> 0L
        1 -> (fracPart[0] - '0') * 10L
        2 -> fracPart.toLongOrNull() ?: return null
        else -> return null
    }
    if (whole > (Long.MAX_VALUE - frac) / 100L) return null
    val minor = whole * 100L + frac
    return minor.takeIf { it > 0L }
}

/** Staging `POST /v1/payroll/runs/:id/calculate`. */
@Serializable
data class CalculatePayrollRunResponse(
    val id: String = "",
    val status: String = "draft",
    val calculationState: String? = null,
)

/** Canonical server `GET /v1/payroll/runs/:id` money summary. */
@Serializable
internal data class PayrollMoneySummaryWire(
    val itemCount: Int? = null,
    val grossMinor: Long? = null,
    val totalDeductionsMinor: Long? = null,
    val netMinor: Long? = null,
    val employerCostMinor: Long? = null,
)

/** Canonical server `GET /v1/payroll/runs/:id` wire payload (supports both flat canonical and nested test shapes). */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
internal data class PayrollRunDetailWireResponse(
    val run: PayrollRunSummary? = null,
    val blockers: List<PayrollBlocker> = emptyList(),
    val employees: List<PayrollRunEmployeeItem> = emptyList(),
    @SerialName("partialNotice")
    @JsonNames("partial_notice")
    val partialNotice: String? = null,
    // Canonical flat HrPayrollRunDetailDataSchema fields
    val id: String? = null,
    val period: String? = null,
    val status: String? = null,
    val currency: String? = null,
    val paidAt: String? = null,
    val inputVersion: Int? = null,
    val calculationVersion: Int? = null,
    val totals: PayrollMoneySummaryWire? = null,
    val items: List<PayrollRunEmployeeItem> = emptyList(),
) {
    fun toDetailResponse(): PayrollRunDetailResponse {
        if (run != null) {
            return PayrollRunDetailResponse(
                run = run,
                blockers = blockers,
                employees = employees,
                partialNotice = partialNotice,
            )
        }
        val runCurrency = currency ?: "EGP"
        val resolvedRun = PayrollRunSummary(
            id = id.orEmpty(),
            period = period.orEmpty(),
            status = status ?: "draft",
            headcount = totals?.itemCount ?: items.size,
            grossMinor = totals?.grossMinor,
            deductionsMinor = totals?.totalDeductionsMinor,
            netMinor = totals?.netMinor,
            currency = runCurrency,
            paidAt = paidAt,
            version = calculationVersion ?: inputVersion ?: 1,
            inputVersion = inputVersion,
            calculationVersion = calculationVersion,
        )
        val mappedEmployees = items.map { item ->
            if (item.currency == "SAR" && runCurrency != "SAR") item.copy(currency = runCurrency) else item
        }
        return PayrollRunDetailResponse(
            run = resolvedRun,
            blockers = blockers,
            employees = mappedEmployees,
            partialNotice = partialNotice,
        )
    }
}

/** Canonical server `POST /v1/payroll/runs/:id/actions` request body. */
@Serializable
internal data class PayrollRunActionWireRequest(
    val action: String,
    val calculationVersion: Int? = null,
    val note: String? = null,
)

/** Canonical server `POST /v1/payroll/runs/:id/people/:employeeId/pay-items` request body. */
@Serializable
internal data class AddPayItemWireRequest(
    val type: String,
    val label: String,
    val amountMinor: Long,
    val inputVersion: Int,
)
