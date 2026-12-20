package space.thefive.hr.mobile

import org.json.JSONObject
import space.thefive.hr.R

/** Only display server-verified bootstrap information. No local role grants. */
internal data class VerifiedHome(val userId: String, val email: String, val workplace: String,
    val company: String, val role: String, val aal: String, val capabilities: Map<String, Boolean>) {
    companion object {
        fun parse(body: String): VerifiedHome {
            val json = JSONObject(body)
            val user = json.getJSONObject("user")
            val id = json.getString("orgId")
            val workspaces = json.getJSONArray("workspaces")
            require(workspaces.length() == 1 && workspaces.getJSONObject(0).getString("id") == id)
            val caps = json.getJSONObject("capabilities")
            val aal = json.getString("aal")
            require(aal == "aal1" || aal == "aal2")
            val role = json.getString("role")
            return VerifiedHome(user.getString("id"), user.optString("email", ""),
                id, workspaces.getJSONObject(0).getString("name"), role, aal,
                caps.keys().asSequence().associateWith { caps.opt(it) == true })
        }
    }
    val homeAllowed: Boolean get() = capabilities["home"] == true
    val profileAllowed: Boolean get() = capabilities["profile"] == true
    val roleLabel: Int get() = when(role) {
        "owner", "admin" -> R.string.mobile_role_owner
        "hr", "accountant" -> R.string.mobile_role_hr
        "employee", "member" -> R.string.mobile_role_employee
        "manager" -> R.string.mobile_role_manager
        "finance" -> R.string.mobile_role_finance
        "recruiter" -> R.string.mobile_role_recruiter
        else -> R.string.mobile_role_unknown
    }

    // Role names are display labels. Neither owner nor any other role grants sections.
    val sections: List<HomeSection> get() = HomeSection.entries.filter { capabilities[it.key] == true ||
        (it == HomeSection.Leave && capabilities["leave-mine"] == true) }
}
internal enum class HomeSection(val key: String, val label: Int, val glyph: String) {
    Documents("documents", R.string.mobile_documents_title, "document"),
    People("people", R.string.people_title, "people"),
    Attendance("fingerprint", R.string.attendance_title, "clock"),
    Leave("leaves", R.string.review_leave, "calendar"),
    Payroll("payroll", R.string.review_payroll, "payroll"),
    Approvals("approvals", R.string.approval_title, "check"),
    Dina("ai", R.string.review_dina, "more"),
    Teams("teams", R.string.mobile_teams_title, "office"),
    Settings("settings", R.string.review_settings, "settings"),
}
