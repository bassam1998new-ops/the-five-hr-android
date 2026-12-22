package space.thefive.hr.core.push

/**
 * Typed destination resolved from a data-only push payload (`id`, `type`).
 * Unknown or blank payloads always fall back safely to [Notifications].
 */
sealed interface PushTarget {
    data object Notifications : PushTarget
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
            "approval", "approvals", "access_request", "request", "requests" ->
                PushTarget.Legacy(section = "requests")
            "leave", "leaves" ->
                PushTarget.Legacy(section = "leave")
            "attendance", "check_in", "check_out", "shift" ->
                PushTarget.Legacy(section = "attendance")
            "payslip", "payslips", "payroll" ->
                PushTarget.Legacy(section = "payslips")
            "notification", "notifications", "announcement" ->
                PushTarget.Notifications
            else -> PushTarget.Notifications
        }
    }
}
