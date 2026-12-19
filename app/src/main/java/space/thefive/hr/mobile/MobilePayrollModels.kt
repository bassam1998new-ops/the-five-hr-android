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

internal data class PayslipDetail(val period: String, val employeeName: String?, val net: Double, val currency: String,
    val paidAt: String?, val issuer: String?, val paymentMethod: String?, val lines: List<Pair<String, String>>) {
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
        /** Only what the server sends, as label and amount. Nothing is computed here. */
        private fun lines(rows: JSONArray?): List<Pair<String, String>> {
            if(rows == null) return emptyList()
            require(rows.length() <= 80)
            return (0 until rows.length()).mapNotNull { index ->
                val row = rows.optJSONObject(index) ?: return@mapNotNull null
                val label = row.optString("label").ifBlank { row.optString("name") }
                val amount = if(row.has("amount") && !row.isNull("amount")) row.opt("amount").toString() else ""
                if(label.isBlank()) null else label.take(60) to amount.take(24)
            }
        }
    }
}

internal fun payslipMonthLabel(period: String): String {
    val month = runCatching { LocalDate.parse(period + "-01").monthValue }.getOrNull() ?: return period
    return period.substring(0, 4) + "-" + month.toString().padStart(2, '0')
}
