package space.thefive.hr.core.network

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNames

/**
 * Single employee payslip summary item returned by `/v1/payslips/me`.
 * All monetary amounts are represented as integer minor units (e.g. halalas / cents)
 * to avoid floating-point rounding drift.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class PayslipItem(
    val id: String = "",
    @SerialName("period")
    @JsonNames("period_label", "periodLabel")
    val period: String = "",
    val currency: String = "SAR",
    @SerialName("grossMinor")
    @JsonNames("gross_minor")
    val grossMinor: Long = 0L,
    @SerialName("deductionsMinor")
    @JsonNames("deductions_minor")
    val deductionsMinor: Long = 0L,
    @SerialName("netMinor")
    @JsonNames("net_minor")
    val netMinor: Long = 0L,
    val status: String = "approved",
    @SerialName("paidAt")
    @JsonNames("paid_at")
    val paidAt: String? = null,
    @SerialName("hasPdf")
    @JsonNames("has_pdf")
    val hasPdf: Boolean = false,
    val notes: String? = null,
)

/**
 * Response payload for `GET /v1/payslips/me?year=...`.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class PayslipsListResponse(
    val year: Int? = null,
    val years: List<Int> = emptyList(),
    val items: List<PayslipItem> = emptyList(),
    @SerialName("accessDenied")
    @JsonNames("access_denied")
    val accessDenied: Boolean? = null,
    @SerialName("grantorCount")
    @JsonNames("grantor_count")
    val grantorCount: Int? = null,
)

/**
 * Single earnings or deductions line inside a payslip breakdown.
 * `amountMinor` is an integer minor-unit amount (no floating-point values).
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class PayslipLineItem(
    val code: String = "",
    val label: String = "",
    @SerialName("labelAr")
    @JsonNames("label_ar")
    val labelAr: String? = null,
    val kind: String = "earning",
    @SerialName("amountMinor")
    @JsonNames("amount_minor")
    val amountMinor: Long = 0L,
)

/**
 * Full employee payslip detail returned by `GET /v1/payslips/me/{id}`.
 * Contains zero payment or checkout URLs for Google Play compliance.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class PayslipDetailResponse(
    val id: String = "",
    @SerialName("period")
    @JsonNames("period_label", "periodLabel")
    val period: String = "",
    val currency: String = "SAR",
    @SerialName("grossMinor")
    @JsonNames("gross_minor")
    val grossMinor: Long = 0L,
    @SerialName("deductionsMinor")
    @JsonNames("deductions_minor")
    val deductionsMinor: Long = 0L,
    @SerialName("netMinor")
    @JsonNames("net_minor")
    val netMinor: Long = 0L,
    val status: String = "approved",
    @SerialName("paidAt")
    @JsonNames("paid_at")
    val paidAt: String? = null,
    @SerialName("hasPdf")
    @JsonNames("has_pdf")
    val hasPdf: Boolean = false,
    val notes: String? = null,
    val earnings: List<PayslipLineItem> = emptyList(),
    val deductions: List<PayslipLineItem> = emptyList(),
)

/**
 * Short-lived signed URL response for `GET /v1/payslips/me/{id}/pdf`.
 * Never persisted to disk or shared storage.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class PayslipPdfUrlResponse(
    @SerialName("url")
    @JsonNames("signed_url", "signedUrl")
    val url: String = "",
    @SerialName("expiresInSeconds")
    @JsonNames("expires_in_seconds", "expiresIn")
    val expiresInSeconds: Int? = null,
)

/**
 * Formats integer minor units (1/100th of currency unit) with thousands separators
 * and an ISO currency code without any floating-point arithmetic.
 */
fun formatMinorUnits(amountMinor: Long, currency: String): String {
    val isNegative = amountMinor < 0L
    val absValue = if (amountMinor == Long.MIN_VALUE) {
        Long.MAX_VALUE
    } else if (isNegative) {
        -amountMinor
    } else {
        amountMinor
    }
    val whole = absValue / 100L
    val fraction = absValue % 100L
    val wholeStr = whole.toString()
    val grouped = buildString {
        wholeStr.forEachIndexed { index, ch ->
            if (index > 0 && (wholeStr.length - index) % 3 == 0) {
                append(',')
            }
            append(ch)
        }
    }
    val fracStr = if (fraction < 10L) "0$fraction" else fraction.toString()
    val safeCurrency = currency.trim().uppercase().ifBlank { "SAR" }
    val prefix = if (isNegative) "-$safeCurrency " else "$safeCurrency "
    return "$prefix$grouped.$fracStr"
}

private val urlPattern = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)

/**
 * Strips any external URLs or links from server-provided payslip notes
 * so no payment or checkout link can ever be displayed or tapped.
 */
fun sanitizePayslipNotes(raw: String?): String? {
    if (raw.isNullOrBlank()) return null
    val cleaned = urlPattern.replace(raw, "").replace(Regex("""\s{2,}"""), " ").trim()
    return cleaned.takeIf { it.isNotEmpty() }
}

/**
 * Allows only HTTPS URLs for short-lived signed payslip PDF handoff.
 */
fun isSafePdfUrl(url: String?): Boolean {
    val trimmed = url?.trim().orEmpty()
    return trimmed.startsWith("https://", ignoreCase = true) && trimmed.length > "https://".length
}

/** Staging "Ask about pay" (`GET/POST /v1/payslips/me/:id/problem`, `packages/contracts/src/payslips.ts`). */
@Serializable
data class PayslipProblemMessage(
    val id: String = "",
    val action: String = "ask",
    val message: String = "",
    val at: String = "",
)

@Serializable
data class PayslipProblemResponse(
    val requestId: String? = null,
    val status: String? = null,
    val category: String? = null,
    val canAsk: Boolean = true,
    val messages: List<PayslipProblemMessage> = emptyList(),
)

@Serializable
data class CreatePayslipProblemRequest(
    val category: String,
    val message: String,
)

@Serializable
data class CreatePayslipProblemResponse(
    val requestId: String = "",
)
