package space.thefive.hr.mobile

import org.json.JSONObject
import java.time.Instant

/* The approvals the server sends, kept when lane 9 removed the duplicate approvals SCREEN.
 * Dina's approvals page still reads this shape, so the model stays where the screen used to be. */

internal data class ApprovalSummary(val id: String, val action: String, val risk: String,
    val requestedAt: String, val status: String, val check: String?)
internal data class ApprovalLists(val buckets: List<List<ApprovalSummary>>) {
    companion object {
        fun parse(body: String, org: String, user: String): ApprovalLists {
            val json = JSONObject(body)
            require(json.getString("orgId") == org && json.getString("userId") == user)
            require(json.getInt("limit") == 15)
            val buckets = listOf("waiting", "toCheck", "history").map { bucket ->
                val rows = json.getJSONArray(bucket)
                require(rows.length() <= 15)
                (0 until rows.length()).map { i ->
                    val r = rows.getJSONObject(i)
                    val id = r.getString("id")
                    val action = r.getString("action")
                    val risk = r.getString("risk")
                    val date = r.getString("requestedAt")
                    require(id.isNotBlank() && action.matches(Regex("[a-zA-Z0-9_.-]{1,100}")))
                    require(risk in listOf("standard", "high_impact", "critical"))
                    Instant.parse(date)
                    val status = when(bucket) {
                        "waiting" -> "waiting"
                        "toCheck" -> r.getString("reason").also { require(it in listOf("result_unknown","needs_review")) }
                        else -> r.getString("outcome").also { require(it in listOf("approved","declined","expired","cancelled")) }
                    }
                    val check = if(bucket == "history" && !r.isNull("check")) r.getString("check") else null
                    require(check == null || (status == "approved" && check in listOf("verified","in_progress","unknown","checked_by_hand")))
                    ApprovalSummary(id, action, risk, date, status, check)
                }
            }
            val ids = buckets.flatten().map { it.id }
            require(ids.distinct().size == ids.size)
            return ApprovalLists(buckets)
        }
    }
}
