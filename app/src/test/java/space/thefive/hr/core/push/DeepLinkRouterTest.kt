package space.thefive.hr.core.push

import org.junit.Assert.assertEquals
import org.junit.Test

class DeepLinkRouterTest {

    @Test
    fun routesKnownTypesToExpectedDestinations() {
        assertEquals(PushTarget.Legacy("requests"), DeepLinkRouter.route("1", "approval"))
        assertEquals(PushTarget.Legacy("requests"), DeepLinkRouter.route("2", "APPROVALS"))
        assertEquals(PushTarget.Legacy("requests"), DeepLinkRouter.route("3", "access_request"))
        assertEquals(PushTarget.Legacy("leave"), DeepLinkRouter.route("4", "leave"))
        assertEquals(PushTarget.Legacy("leave"), DeepLinkRouter.route("5", "leaves"))
        assertEquals(PushTarget.Legacy("attendance"), DeepLinkRouter.route("6", "attendance"))
        assertEquals(PushTarget.Legacy("attendance"), DeepLinkRouter.route("7", "check_in"))
        assertEquals(PushTarget.Legacy("attendance"), DeepLinkRouter.route("8", "shift"))
        assertEquals(PushTarget.Legacy("payslips"), DeepLinkRouter.route("9", "payslip"))
        assertEquals(PushTarget.Legacy("payslips"), DeepLinkRouter.route("10", "payroll"))
        assertEquals(PushTarget.Notifications, DeepLinkRouter.route("11", "notification"))
        assertEquals(PushTarget.Notifications, DeepLinkRouter.route("12", "announcement"))
    }

    @Test
    fun fallsBackToNotificationsForUnknownOrBlankTypes() {
        assertEquals(PushTarget.Notifications, DeepLinkRouter.route(null, null))
        assertEquals(PushTarget.Notifications, DeepLinkRouter.route("", ""))
        assertEquals(PushTarget.Notifications, DeepLinkRouter.route("42", "   "))
        assertEquals(PushTarget.Notifications, DeepLinkRouter.route("42", "unknown_event_type"))
    }
}
