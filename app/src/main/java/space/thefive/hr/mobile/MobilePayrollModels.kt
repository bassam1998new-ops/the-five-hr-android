package space.thefive.hr.mobile

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

internal data class PayslipMonth(val period: String, val net: Double, val currency: String, val paidAt: String?) {
    companion object {
        fun parse(row: JSONObject): PayslipMonth {
            val period = row.getString("period")
            require(mobileMonthPattern.matches(period))
            val net = row.getDouble("net")
            require(net.isFinite() && net >= 0)
            val currency = row.getString("currency")
            require(currency.length in 1..8)
            val paidAt = if(row.isNull("paidAt")) null else row.getString("paidAt").also {
                require(it.length <= 40)
            }
            return PayslipMonth(period, net, currency, paidAt)
        }
    }
}

internal data class PayslipList(val paid: List<PayslipMonth>, val preparing: String?, val payDay: Int?) {
    companion object {
        fun parse(body: String, workplace: String): PayslipList {
            val json = JSONObject(body)
            require(json.getString("orgId") == workplace)
            val rows = json.getJSONArray("paid")
            require(rows.length() <= 120)
            val paid = (0 until rows.length()).map { PayslipMonth.parse(rows.getJSONObject(it)) }
            require(paid.map { it.period }.distinct().size == paid.size)
            require(paid.zipWithNext().all { (a, b) -> a.period > b.period })
            val preparing = if(json.isNull("preparing")) null
                else json.getJSONObject("preparing").getString("period").also { require(mobileMonthPattern.matches(it)) }
            val payDay = if(json.isNull("payDay")) null else json.getInt("payDay").also { require(it in 1..31) }
            return PayslipList(paid, preparing, payDay)
        }
    }
}

internal data class PayslipLine(val label: String, val amount: String, val kind: String?)

internal data class PayslipDetail(val period: String, val employeeName: String?, val net: Double, val currency: String,
    val paidAt: String?, val issuer: String?, val paymentMethod: String?, val lines: List<PayslipLine>) {
    val earnings: List<PayslipLine> get() = lines.filter { it.kind == "earning" }
    val deductions: List<PayslipLine> get() = lines.filter { it.kind == "deduction" }
    companion object {
        fun parse(body: String, workplace: String, expected: String): PayslipDetail {
            val json = JSONObject(body)
            require(json.getString("orgId") == workplace)
            val period = json.getString("period")
            require(period == expected && mobileMonthPattern.matches(period))
            val net = json.getDouble("net")
            require(net.isFinite() && net >= 0)
            val currency = json.getString("currency")
            require(currency.length in 1..8)
            fun optional(key: String): String? = if(json.isNull(key)) null else json.getString(key)
            val breakdown = json.optJSONArray("breakdown")
            return PayslipDetail(period, optional("employeeName"), net, currency, optional("paidAt"),
                optional("issuer"), optional("paymentMethod"), lines(breakdown))
        }
        /** Only what the server sends, as label, amount and which side it falls on. Nothing is computed here. */
        private fun lines(rows: JSONArray?): List<PayslipLine> {
            if(rows == null) return emptyList()
            require(rows.length() <= 80)
            return (0 until rows.length()).mapNotNull { index ->
                val row = rows.optJSONObject(index) ?: return@mapNotNull null
                val label = row.optString("label").ifBlank { row.optString("name") }
                val amount = if(row.has("amount") && !row.isNull("amount")) row.opt("amount").toString() else ""
                val kind = if(row.isNull("kind")) null else row.optString("kind")
                if(label.isBlank()) null else PayslipLine(label.take(60), amount.take(24),
                    kind?.takeIf { it == "earning" || it == "deduction" })
            }
        }
    }
}

/** "2026-08" reads as "August 2026", the same words the web uses. */
internal fun payslipMonthLabel(period: String, locale: java.util.Locale = java.util.Locale.ENGLISH): String =
    runCatching {
        java.time.YearMonth.parse(period).format(
            java.time.format.DateTimeFormatter.ofPattern("MMMM yyyy", locale))
    }.getOrDefault(period)
