package space.thefive.hr.core.push

/**
 * Typed destination resolved from a data-only push payload (`id`, `type`).
 * Unknown or blank payloads always fall back safely to [Notifications].
 */
sealed interface PushTarget {
    data object Notifications : PushTarget
    data object Attendance : PushTarget
    data object Leave : PushTarget
    data object Payslips : PushTarget
    data object People : PushTarget
    data object Documents : PushTarget
    data object Approvals : PushTarget
    data object Dina : PushTarget
    data object Hiring : PushTarget
    data object Company : PushTarget
    data object Billing : PushTarget
    data class Legacy(val section: String) : PushTarget
}

/**
 * Pure mapper converting notification/push payloads into typed destinations.
 */
object DeepLinkRouter {

    fun route(id: String?, type: String?): PushTarget {
        val normalizedType = type?.trim()?.lowercase().orEmpty()
        if (normalizedType.isEmpty()) {
            return PushTarget.Notifications
        }
        return when (normalizedType) {
            "attendance", "check_in", "check_out", "shift" ->
                PushTarget.Attendance
            "leave", "leaves" ->
                PushTarget.Leave
            "payslip", "payslips", "payroll" ->
                PushTarget.Payslips
            "people", "directory", "employee", "employees" ->
                PushTarget.People
            "document", "documents" ->
                PushTarget.Documents
            "approval", "approvals", "access_request", "request", "requests" ->
                PushTarget.Approvals
            "dina", "assistant" ->
                PushTarget.Dina
            "hiring", "candidate", "candidates", "interview", "interviews" ->
                PushTarget.Hiring
            "company", "settings", "tasks", "calendar", "projects", "assets", "audit", "support", "reports" ->
                PushTarget.Company
            "billing", "plan", "invoice", "invoices" ->
                PushTarget.Billing
            "notification", "notifications", "announcement" ->
                PushTarget.Notifications
            else -> PushTarget.Notifications
        }
    }
}
