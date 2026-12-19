package space.thefive.hr.mobile

import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import space.thefive.hr.R

class MobileLeaveWriteTest {
    private val today = LocalDate.parse("2026-12-19")
    private val typeId = "11111111-2222-3333-4444-555555555555"

    @Test fun acceptsATodayRequestAndTrimsTheNote() {
        val request = LeaveRequest.of(typeId, today, today.plusDays(2), "  family  ", today)
        assertNotNull(request)
        assertEquals("family", request!!.note)
        assertNull(LeaveRequest.of(typeId, today, today, "   ", today)!!.note)
        assertEquals(0, LeaveRequest.validate(typeId, today, today, "", today))
    }

    @Test fun rejectsBadRangesAndTypes() {
        assertEquals(R.string.mobile_leave_end_before_start,
            LeaveRequest.validate(typeId, today, today.minusDays(1), "", today))
        assertEquals(R.string.mobile_leave_too_long,
            LeaveRequest.validate(typeId, today, today.plusDays(366), "", today))
        assertEquals(R.string.mobile_leave_too_old,
            LeaveRequest.validate(typeId, today.minusDays(91), today, "", today))
        assertEquals(R.string.mobile_leave_too_far,
            LeaveRequest.validate(typeId, today.plusDays(366), today.plusDays(367), "", today))
        assertEquals(R.string.mobile_leave_reason_long,
            LeaveRequest.validate(typeId, today, today, "x".repeat(501), today))
        assertEquals(R.string.mobile_leave_type_required,
            LeaveRequest.validate("annual", today, today, "", today))
        assertNull(LeaveRequest.of("annual", today, today, "", today))
    }

    @Test fun bodyMatchesTheServerContract() {
        val json = JSONObject(LeaveRequest.of(typeId, today, today.plusDays(1), "flu", today)!!.toJson())
        assertEquals(typeId, json.getString("leaveTypeId"))
        assertEquals("2026-12-19", json.getString("startDate"))
        assertEquals("2026-12-20", json.getString("endDate"))
        assertEquals("flu", json.getString("note"))
        assertFalse(json.has("workdays"))
        assertFalse(json.has("type"))
    }

    @Test fun acknowledgedWorkdaysTravelWithTheSameKey() {
        val quote = LeaveWorkdays(4, "rev-1")
        val request = LeaveRequest.of(typeId, today, today.plusDays(5), "", today)!!.withWorkdays(quote)
        val json = JSONObject(request.toJson())
        assertEquals(4, json.getJSONObject("workdays").getInt("days"))
        assertEquals("rev-1", json.getJSONObject("workdays").getString("revision"))
        val range = JSONObject(request.rangeJson())
        assertEquals(2, range.length())
        assertEquals("2026-12-19", range.getString("startDate"))
        assertEquals("2026-12-24", range.getString("endDate"))
        assertEquals(quote, LeaveWorkdays.of("{\"code\":\"schedule-changed\",\"workdays\":{\"days\":4,\"revision\":\"rev-1\"}}"))
        assertNull(LeaveWorkdays.of("{\"code\":\"overlap\"}"))
    }

    @Test fun typesListIsStrict() {
        val body = "{\"orgId\":\"org-1\",\"items\":[{\"id\":\"$typeId\",\"name\":\"Annual\"}]}"
        assertEquals(listOf(LeaveType(typeId, "Annual")), LeaveType.parse(body, "org-1"))
        assertThrows(IllegalArgumentException::class.java) {
            LeaveType.parse(body, "org-2")
        }
        assertThrows(IllegalArgumentException::class.java) {
            LeaveType.parse("{\"orgId\":\"org-1\",\"items\":[{\"id\":\"annual\",\"name\":\"Annual\"}]}", "org-1")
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

    @Test fun requestResendsTheSameKeyAfterRefresh() = runTest {
        val keys = mutableListOf<String>()
        val bodies = mutableListOf<String>()
        val transport = object : MeTransport {
            override suspend fun get(access: String, workplace: String?) = MobileHttpResult(200, "{}")
            override suspend fun requestLeave(access: String, workplace: String, body: String,
                key: String): MobileHttpResult {
                keys += key
                bodies += body
                return if(access == "old") MobileHttpResult(401, "") else MobileHttpResult(200, "{}")
            }
        }
        val session = MobileSession(Auth(), Store(), transport)
        session.signIn("fake@example.invalid", "fake", true)
        session.selectWorkspace("org-1")
        val key = "11111111-2222-3333-4444-555555555555"
        val request = LeaveRequest.of(typeId, today, today.plusDays(1), "trip", today)!!
        assertEquals(200, session.requestLeave(request, key).status)
        assertEquals(listOf(key, key), keys)
        assertEquals(bodies[0], bodies[1])
    }

    @Test fun decisionPostsTheChosenAnswer() = runTest {
        var seenId: String? = null
        var seenBody: String? = null
        val transport = object : MeTransport {
            override suspend fun get(access: String, workplace: String?) = MobileHttpResult(200, "{}")
            override suspend fun decideLeave(access: String, workplace: String, id: String, body: String,
                key: String): MobileHttpResult {
                seenId = id
                seenBody = body
                return MobileHttpResult(200, "{}")
            }
        }
        val session = MobileSession(Auth(), Store(), transport)
        session.signIn("fake@example.invalid", "fake", true)
        session.selectWorkspace("org-1")
        val key = "11111111-2222-3333-4444-555555555555"
        assertEquals(200, session.decideLeave("leave-1", LeaveDecision.Approve, key).status)
        assertEquals("leave-1", seenId)
        assertEquals("{\"decision\":\"approve\"}", seenBody)
    }
}
