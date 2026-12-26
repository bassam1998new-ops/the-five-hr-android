package space.thefive.hr.core.push

import org.junit.Assert.assertEquals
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
    }

    @Test
    fun fallsBackToNotificationsForUnknownOrBlankTypes() {
        assertEquals(PushTarget.Notifications, DeepLinkRouter.route(null, null))
        assertEquals(PushTarget.Notifications, DeepLinkRouter.route("", ""))
        assertEquals(PushTarget.Notifications, DeepLinkRouter.route("42", "   "))
        assertEquals(PushTarget.Notifications, DeepLinkRouter.route("42", "unknown_event_type"))
    }
}
