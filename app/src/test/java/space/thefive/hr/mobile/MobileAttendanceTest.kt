package space.thefive.hr.mobile

import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class MobileAttendanceTest {
    private val org = "org-1"
    private fun body(month: String = "2026-12", status: String = "checked_in",
        inAt: String? = "09:04", outAt: String? = null, days: String =
        """[{"date":"2026-12-18","status":"present","in":"09:04","out":"17:30","minutes":506},""" +
        """{"date":"2026-12-17","status":"absent","in":null,"out":null,"minutes":null}]"""): String =
        """{"orgId":"$org","month":"$month",""" +
        """"today":{"status":"$status","checkedInAt":${inAt?.let { "\"$it\"" } ?: "null"},""" +
        """"checkedOutAt":${outAt?.let { "\"$it\"" } ?: "null"}},""" +
        """"summary":{"present":12,"absent":0,"leave":2,"unverified":0,"hours":"96h 20m"},"days":$days}"""

    @Test fun readsTodaySummaryAndDays() {
        val month = AttendanceMonth.parse(body(), org, "2026-12")
        assertEquals("checked_in", month.today.status)
        assertEquals("09:04", month.today.checkedInAt)
        assertEquals(PunchKind.Out, month.today.nextPunch)
        assertEquals(12, month.summary.present)
        assertEquals(2, month.summary.leave)
        assertEquals("96h 20m", month.summary.hours)
        assertEquals(2, month.days.size)
        assertEquals("present", month.days[0].status)
        assertNull(month.days[1].clockIn)
    }

    @Test fun nextPunchFollowsStatus() {
        val open = AttendanceMonth.parse(body(status = "not_started", inAt = null), org, "2026-12")
        assertEquals(PunchKind.In, open.today.nextPunch)
        val done = AttendanceMonth.parse(body(status = "checked_out", outAt = "17:30"), org, "2026-12")
        assertNull(done.today.nextPunch)
        val pending = AttendanceMonth.parse(body(status = "pending"), org, "2026-12")
        assertNull(pending.today.nextPunch)
    }

    @Test fun rejectsOtherWorkspaceOrMonth() {
        assertThrows(IllegalArgumentException::class.java) {
            AttendanceMonth.parse(body(), "org-2", "2026-12")
        }
        assertThrows(IllegalArgumentException::class.java) {
            AttendanceMonth.parse(body(), org, "2026-11")
        }
        assertThrows(IllegalArgumentException::class.java) {
            AttendanceMonth.parse(body(days = """[{"date":"2026-12-18","status":"present","in":"9:04","out":null,"minutes":null}]"""),
                org, "2026-12")
        }
    }

    private class Auth : NativeAuth {
        var refreshes = 0
        override suspend fun signIn(email: String, password: String) = SessionTokens("old", "initial")
        override suspend fun refresh(refresh: String): SessionTokens {
            refreshes++
            return SessionTokens("new", "rotated")
        }
        override suspend fun revoke(tokens: SessionTokens) {}
        override suspend fun clearLocal() {}
    }
    private class Store : TokenStore {
        var value: String? = null
        override fun read() = value
        override fun save(refresh: String) { value = refresh }
        override fun clear() { value = null }
    }
}
