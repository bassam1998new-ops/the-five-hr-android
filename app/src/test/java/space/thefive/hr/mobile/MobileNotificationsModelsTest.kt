package space.thefive.hr.mobile

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class MobileNotificationsModelsTest {
    private val org = "org-1"
    private val zone = ZoneId.of("UTC")
    private val now = Instant.parse("2026-12-19T12:00:00Z")

    private fun row(id: String, createdAt: String, read: Boolean = false, body: String? = "\"text\"", link: String? = "\"/payslips-mine/2026-11\"") =
        """{"id":"$id","title":"Title $id","body":${body ?: "null"},"link":${link ?: "null"},""" +
            """"tone":"brand","tier":"info","createdAt":"$createdAt","read":$read}"""

    @Test fun keepsTheServerOrderAndUnreadCount() {
        val body = """{"orgId":"$org","unread":2,"rows":[""" +
            row("a", "2026-12-19T11:00:00Z") + "," + row("b", "2026-12-18T09:00:00Z", read = true) + "]}"
        val list = NotificationList.parse(body, org)
        assertEquals(2, list.unread)
        assertEquals(listOf("a", "b"), list.rows.map { it.id })
        assertFalse(list.rows[0].read)
        assertTrue(list.rows[1].read)
        assertEquals("/payslips-mine/2026-11", list.rows[0].link)
    }

    @Test fun refusesAnotherWorkspaceAndAShuffledList() {
        assertThrows(IllegalArgumentException::class.java) {
            NotificationList.parse("""{"orgId":"other","unread":0,"rows":[]}""", org)
        }
        assertThrows(IllegalArgumentException::class.java) {
            NotificationList.parse("""{"orgId":"$org","unread":0,"rows":[""" +
                row("old", "2026-12-01T09:00:00Z") + "," + row("new", "2026-12-18T09:00:00Z") + "]}", org)
        }
    }

    @Test fun emptyBodyAndLinkStayNull() {
        val body = """{"orgId":"$org","unread":1,"rows":[""" + row("a", "2026-12-19T11:00:00Z", body = null, link = null) + "]}"
        val list = NotificationList.parse(body, org)
        assertNull(list.rows[0].body)
        assertNull(list.rows[0].link)
    }

    @Test fun ageIsRelativeThenADate() {
        assertEquals("now", notificationAge("2026-12-19T11:59:40Z", now, zone))
        assertEquals("5 min", notificationAge("2026-12-19T11:55:00Z", now, zone))
        assertEquals("2 h", notificationAge("2026-12-19T10:00:00Z", now, zone))
        assertEquals("3 d", notificationAge("2026-12-16T12:00:00Z", now, zone))
        assertEquals("17 Oct", notificationAge("2026-10-17T09:00:00Z", now, zone))
    }

    @Test fun todayComesFromTheLocalDay() {
        val today = LocalDate.of(2026, 12, 19)
        assertTrue(notificationIsToday("2026-12-19T00:30:00Z", today, zone))
        assertFalse(notificationIsToday("2026-12-18T23:30:00Z", today, zone))
        assertFalse(notificationIsToday("not a date", today, zone))
    }

    @Test fun aLinkOpensOnlyTheScreenThisBuildHas() {
        assertEquals(HomeSection.Payroll, notificationTarget("/payslips-mine/2026-11"))
        assertEquals(HomeSection.Leave, notificationTarget("leaves?request=1"))
        assertEquals(HomeSection.Approvals, notificationTarget("/ai/approvals"))
        assertEquals(HomeSection.Attendance, notificationTarget("attendance"))
        assertEquals(HomeSection.People, notificationTarget("/people/abc"))
        assertEquals(HomeSection.Documents, notificationTarget("documents"))
        assertNull(notificationTarget(null))
        assertNull(notificationTarget(""))
        assertNull(notificationTarget("billing/invoices"))
    }
}
