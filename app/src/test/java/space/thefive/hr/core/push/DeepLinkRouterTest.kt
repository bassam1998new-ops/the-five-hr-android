package space.thefive.hr.core.push

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DeepLinkRouterTest {

    @Test
    fun routesNativeSlicesToDirectPushTargets() {
        assertEquals(PushTarget.Attendance, DeepLinkRouter.route("6", "attendance"))
        assertEquals(PushTarget.Attendance, DeepLinkRouter.route("7", "check_in"))
        assertEquals(PushTarget.Attendance, DeepLinkRouter.route("8", "check_out"))
        assertEquals(PushTarget.Attendance, DeepLinkRouter.route("9", "shift"))
        assertEquals(PushTarget.Leave, DeepLinkRouter.route("4", "leave"))
        assertEquals(PushTarget.Leave, DeepLinkRouter.route("5", "leaves"))
        assertEquals(PushTarget.Payslips, DeepLinkRouter.route("10", "payslip"))
        assertEquals(PushTarget.Payslips, DeepLinkRouter.route("11", "payslips"))
        assertEquals(PushTarget.Payslips, DeepLinkRouter.route("12", "payroll"))
        assertEquals(PushTarget.PayrollHub, DeepLinkRouter.route("12b", "payroll_hub"))
        assertEquals(PushTarget.People, DeepLinkRouter.route("13", "people"))
        assertEquals(PushTarget.People, DeepLinkRouter.route("14", "directory"))
        assertEquals(PushTarget.Documents, DeepLinkRouter.route("15", "document"))
        assertEquals(PushTarget.Documents, DeepLinkRouter.route("16", "documents"))
        assertEquals(PushTarget.Notifications, DeepLinkRouter.route("17", "notification"))
        assertEquals(PushTarget.Notifications, DeepLinkRouter.route("18", "announcement"))
        assertEquals(PushTarget.Approvals, DeepLinkRouter.route("1", "approval"))
        assertEquals(PushTarget.Approvals, DeepLinkRouter.route("2", "APPROVALS"))
        assertEquals(PushTarget.Approvals, DeepLinkRouter.route("3", "access_request"))
        assertEquals(PushTarget.Approvals, DeepLinkRouter.route("23", "request"))
        assertEquals(PushTarget.Approvals, DeepLinkRouter.route("24", "requests"))
        assertEquals(PushTarget.Dina, DeepLinkRouter.route("19", "dina"))
        assertEquals(PushTarget.Dina, DeepLinkRouter.route("25", "assistant"))
        assertEquals(PushTarget.Hiring, DeepLinkRouter.route("20", "hiring"))
        assertEquals(PushTarget.Hiring, DeepLinkRouter.route("26", "candidate"))
        assertEquals(PushTarget.Hiring, DeepLinkRouter.route("27", "candidates"))
        assertEquals(PushTarget.Hiring, DeepLinkRouter.route("21", "interview"))
        assertEquals(PushTarget.Hiring, DeepLinkRouter.route("28", "interviews"))
        assertEquals(PushTarget.Company, DeepLinkRouter.route("22", "company"))
        assertEquals(PushTarget.Company, DeepLinkRouter.route("29", "settings"))
        assertEquals(PushTarget.Company, DeepLinkRouter.route("30", "tasks"))
        assertEquals(PushTarget.Company, DeepLinkRouter.route("31", "calendar"))
        assertEquals(PushTarget.Company, DeepLinkRouter.route("32", "projects"))
        assertEquals(PushTarget.Company, DeepLinkRouter.route("33", "assets"))
        assertEquals(PushTarget.Company, DeepLinkRouter.route("34", "audit"))
        assertEquals(PushTarget.Company, DeepLinkRouter.route("35", "support"))
        assertEquals(PushTarget.Billing, DeepLinkRouter.route("36", "billing"))
        assertEquals(PushTarget.Billing, DeepLinkRouter.route("37", "plan"))
        assertEquals(PushTarget.Billing, DeepLinkRouter.route("38", "invoice"))
        assertEquals(PushTarget.Billing, DeepLinkRouter.route("39", "invoices"))
        assertEquals(PushTarget.AccountDeletion, DeepLinkRouter.route("40", "account_deletion"))
    }

    @Test
    fun fallsBackToNotificationsForUnknownOrBlankTypes() {
        assertEquals(PushTarget.Notifications, DeepLinkRouter.route(null, null))
        assertEquals(PushTarget.Notifications, DeepLinkRouter.route("", ""))
        assertEquals(PushTarget.Notifications, DeepLinkRouter.route("42", "   "))
        assertEquals(PushTarget.Notifications, DeepLinkRouter.route("42", "unknown_event_type"))
    }

    @Test
    fun routesTrustedHttpsAppLinksAcrossProductionAndStagingHosts() {
        assertEquals(PushTarget.Attendance, DeepLinkRouter.routeUri("https://hr.thefive.space/attendance"))
        assertEquals(PushTarget.Leave, DeepLinkRouter.routeUri("https://HR.THEFIVE.SPACE/leave/123?tab=mine"))
        assertEquals(PushTarget.Payslips, DeepLinkRouter.routeUri("https://hr.thefive.space/payslips/2026"))
        assertEquals(PushTarget.PayrollHub, DeepLinkRouter.routeUri("https://staging.thefive.space/payroll/runs"))
        assertEquals(PushTarget.People, DeepLinkRouter.routeUri("https://hr.thefive.space/people/42"))
        assertEquals(PushTarget.Documents, DeepLinkRouter.routeUri("https://staging.thefive.space/documents"))
        assertEquals(PushTarget.Approvals, DeepLinkRouter.routeUri("https://hr.thefive.space/approvals"))
        assertEquals(PushTarget.Approvals, DeepLinkRouter.routeUri("https://staging.thefive.space/requests/req-1"))
        assertEquals(PushTarget.Dina, DeepLinkRouter.routeUri("https://hr.thefive.space/dina"))
        assertEquals(PushTarget.Dina, DeepLinkRouter.routeUri("https://staging.thefive.space/ai/chat"))
        assertEquals(PushTarget.Hiring, DeepLinkRouter.routeUri("https://hr.thefive.space/hiring/candidates"))
        assertEquals(PushTarget.Notifications, DeepLinkRouter.routeUri("https://hr.thefive.space/notifications"))
        assertEquals(PushTarget.Company, DeepLinkRouter.routeUri("https://hr.thefive.space/company"))
        assertEquals(PushTarget.Company, DeepLinkRouter.routeUri("https://staging.thefive.space/settings"))
        assertEquals(PushTarget.Billing, DeepLinkRouter.routeUri("https://hr.thefive.space/billing"))
        assertEquals(PushTarget.AccountDeletion, DeepLinkRouter.routeUri("https://hr.thefive.space/account/delete"))
        assertEquals(PushTarget.Home, DeepLinkRouter.routeUri("https://hr.thefive.space/home"))
        assertEquals(PushTarget.Home, DeepLinkRouter.routeUri("https://staging.thefive.space/"))
    }

    @Test
    fun rejectsInsecureSchemesAndUntrustedHostsInAppLinks() {
        assertNull(DeepLinkRouter.routeUri(null))
        assertNull(DeepLinkRouter.routeUri("   "))
        assertNull(DeepLinkRouter.routeUri("http://hr.thefive.space/leave"))
        assertNull(DeepLinkRouter.routeUri("http://staging.thefive.space/attendance"))
        assertNull(DeepLinkRouter.routeUri("https://evil.example.com/leave"))
        assertNull(DeepLinkRouter.routeUri("https://hr.thefive.space.evil.example.com/leave"))
        assertNull(DeepLinkRouter.routeUri("https://hr.thefive.space@evil.example.com/leave"))
        assertNull(DeepLinkRouter.routeUri("https://hr.thefive.space:8443/leave"))
        assertNull(DeepLinkRouter.routeUri("javascript:alert(1)"))
        assertNull(DeepLinkRouter.routeUri("fivehr://leave"))
    }
}
