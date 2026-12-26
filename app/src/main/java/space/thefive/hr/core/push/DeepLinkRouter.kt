package space.thefive.hr.core.push

import java.net.URI

/**
 * Typed destination resolved from a data-only push payload (`id`, `type`) or verified App Link URI.
 * Unknown or blank push payloads always fall back safely to [Notifications].
 */
sealed interface PushTarget {
    data object Home : PushTarget
    data object Notifications : PushTarget
    data object Attendance : PushTarget
    data object Leave : PushTarget
    data object Payslips : PushTarget
    data object PayrollHub : PushTarget
    data object People : PushTarget
    data object Documents : PushTarget
    data object Approvals : PushTarget
    data object Dina : PushTarget
    data object Hiring : PushTarget
    data object Company : PushTarget
    data object Billing : PushTarget
    data object AccountDeletion : PushTarget
}

/**
 * Pure mapper converting notification/push payloads and verified `https://` App Link URIs
 * into typed destinations.
 */
object DeepLinkRouter {

    private val TRUSTED_APP_LINK_HOSTS = setOf(
        "hr.thefive.space",
        "staging.thefive.space",
    )

    fun route(id: String?, type: String?): PushTarget {
        val normalizedType = type?.trim()?.lowercase().orEmpty()
        if (normalizedType.isEmpty()) {
            return PushTarget.Notifications
        }
        return when (normalizedType) {
            "home", "dashboard" ->
                PushTarget.Home
            "attendance", "check_in", "check_out", "shift" ->
                PushTarget.Attendance
            "leave", "leaves" ->
                PushTarget.Leave
            "payslip", "payslips" ->
                PushTarget.Payslips
            "payroll" ->
                PushTarget.Payslips
            "payroll_hub", "payroll_runs" ->
                PushTarget.PayrollHub
            "people", "directory", "employee", "employees" ->
                PushTarget.People
            "document", "documents" ->
                PushTarget.Documents
            "approval", "approvals", "access_request", "request", "requests" ->
                PushTarget.Approvals
            "dina", "assistant", "ai" ->
                PushTarget.Dina
            "hiring", "candidate", "candidates", "interview", "interviews" ->
                PushTarget.Hiring
            "company", "settings", "tasks", "calendar", "projects", "assets", "audit", "support", "reports" ->
                PushTarget.Company
            "billing", "plan", "invoice", "invoices" ->
                PushTarget.Billing
            "account_deletion", "delete_account" ->
                PushTarget.AccountDeletion
            "notification", "notifications", "announcement" ->
                PushTarget.Notifications
            else -> PushTarget.Notifications
        }
    }

    /**
     * Resolves a verified HTTPS App Link URI on `hr.thefive.space` or `staging.thefive.space`.
     * Rejects `http://`, foreign hosts, userinfo spoofing, and malformed URIs with `null`.
     */
    fun routeUri(rawUri: String?): PushTarget? {
        val trimmed = rawUri?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
        if (!uri.scheme.equals("https", ignoreCase = true)) return null
        if (!uri.rawUserInfo.isNullOrEmpty()) return null
        if (uri.port != -1) return null
        val host = uri.host?.lowercase() ?: return null
        if (host !in TRUSTED_APP_LINK_HOSTS) return null

        val rawPath = (uri.path ?: "").trim().lowercase()
        val normalizedPath = if (rawPath.length > 1) rawPath.trimEnd('/') else rawPath

        return when {
            matchesPrefix(normalizedPath, "/account/delete") -> PushTarget.AccountDeletion
            matchesPrefix(normalizedPath, "/attendance") -> PushTarget.Attendance
            matchesPrefix(normalizedPath, "/leave") -> PushTarget.Leave
            matchesPrefix(normalizedPath, "/payslips") -> PushTarget.Payslips
            matchesPrefix(normalizedPath, "/payroll") -> PushTarget.PayrollHub
            matchesPrefix(normalizedPath, "/people") -> PushTarget.People
            matchesPrefix(normalizedPath, "/documents") -> PushTarget.Documents
            matchesPrefix(normalizedPath, "/approvals") ||
                matchesPrefix(normalizedPath, "/requests") -> PushTarget.Approvals
            matchesPrefix(normalizedPath, "/dina") ||
                matchesPrefix(normalizedPath, "/ai") -> PushTarget.Dina
            matchesPrefix(normalizedPath, "/hiring") -> PushTarget.Hiring
            matchesPrefix(normalizedPath, "/notifications") -> PushTarget.Notifications
            matchesPrefix(normalizedPath, "/company") ||
                matchesPrefix(normalizedPath, "/settings") -> PushTarget.Company
            matchesPrefix(normalizedPath, "/billing") -> PushTarget.Billing
            matchesPrefix(normalizedPath, "/home") ||
                normalizedPath.isEmpty() ||
                normalizedPath == "/" -> PushTarget.Home
            else -> PushTarget.Home
        }
    }

    private fun matchesPrefix(path: String, prefix: String): Boolean =
        path == prefix || path.startsWith("$prefix/")
}
