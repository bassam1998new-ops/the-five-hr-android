package space.thefive.hr.mobile

import org.json.JSONArray
import org.json.JSONObject

/** Home's one read, parsed strictly. The server answers null for a part this person may not
 * open, so a missing part is a normal shape and never a parse failure. */
internal data class HomeToday(val status: String, val checkedInAt: String?, val checkedOutAt: String?) {
    companion object {
        fun parse(row: JSONObject): HomeToday {
            val status = row.getString("status")
            require(status in setOf("not_started", "checked_in", "checked_out", "pending"))
            fun clock(key: String): String? = if (row.isNull(key)) null else row.getString(key).also {
                require(mobileClockPattern.matches(it))
            }
            return HomeToday(status, clock("checkedInAt"), clock("checkedOutAt"))
        }
    }
}

internal data class HomeBalance(val name: String, val remaining: Int, val allowance: Int)

internal data class HomePayslip(val period: String, val net: Double, val currency: String, val paidAt: String?)

internal data class HomeDocuments(val count: Int, val expiring: Int)

internal data class HomeRecent(val id: String, val title: String, val body: String?, val tone: String?,
    val createdAt: String?, val read: Boolean)

internal data class MobileHomeData(
    val orgId: String,
    val today: HomeToday?,
    val leaveBalance: HomeBalance?,
    val latestPayslip: HomePayslip?,
    val documents: HomeDocuments?,
    val pendingRequests: Int?,
    val recent: List<HomeRecent>,
) {
    companion object {
        fun parse(body: String, workplace: String): MobileHomeData {
            val json = JSONObject(body)
            require(json.getString("orgId") == workplace)
            val today = json.optJSONObject("today")?.let(HomeToday::parse)
            val balance = json.optJSONObject("leaveBalance")?.let {
                HomeBalance(it.getString("name"), it.getInt("remaining"), it.getInt("allowance"))
            }
            val payslip = json.optJSONObject("latestPayslip")?.let {
                HomePayslip(it.getString("period"), it.getDouble("net"), it.getString("currency"),
                    if (it.isNull("paidAt")) null else it.getString("paidAt"))
            }
            val documents = json.optJSONObject("documents")?.let {
                HomeDocuments(it.getInt("count"), it.getInt("expiring"))
            }
            val requests = json.optJSONObject("requests")?.getInt("pending")
            val recent = json.optJSONArray("recent")?.let { rows: JSONArray ->
                (0 until rows.length()).map { index ->
                    val row = rows.getJSONObject(index)
                    HomeRecent(row.getString("id"), row.getString("title"),
                        if (row.isNull("body")) null else row.getString("body"),
                        if (row.isNull("tone")) null else row.getString("tone"),
                        if (row.isNull("createdAt")) null else row.getString("createdAt"),
                        row.optBoolean("read", true))
                }
            } ?: emptyList()
            return MobileHomeData(workplace, today, balance, payslip, documents, requests, recent)
        }
    }
}
