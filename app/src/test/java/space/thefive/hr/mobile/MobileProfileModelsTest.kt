package space.thefive.hr.mobile

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class MobileProfileModelsTest {
    private val org = "org-1"

    @Test fun readsTheProfileWithAndWithoutAPhone() {
        val withPhone = """{"orgId":"$org","item":{"name":"Employee","position":"Engineer","department":"Tech",""" +
            """"branch":"Cairo","startDate":"2026-01-02","workEmail":"e@example.test","phone":"+201012345678"}}"""
        val item = MobileProfileItem.parse(withPhone, org)
        assertEquals("Employee", item.name)
        assertEquals(LocalDate.of(2026, 1, 2), item.startDate)
        assertEquals("+201012345678", item.phone)

        val withoutPhone = """{"orgId":"$org","item":{"name":"Employee","position":null,"department":null,""" +
            """"branch":null,"startDate":null,"workEmail":null}}"""
        val bare = MobileProfileItem.parse(withoutPhone, org)
        assertNull(bare.phone)
        assertNull(bare.position)
    }

    @Test fun refusesAnotherWorkspace() {
        assertThrows(IllegalArgumentException::class.java) {
            MobileProfileItem.parse("""{"orgId":"other","item":{"name":"x"}}""", org)
        }
    }

    @Test fun buildsOneChangeAtATime() {
        assertNull(profileContactBody("", "", ""))
        assertNull(profileContactBody("   ", "  ", " "))
        val phone = profileContactBody("+201012345678", "", "")
        assertNotNull(phone)
        assertTrue(phone!!.contains("\"phone\":\"+201012345678\""))
        val emergency = profileContactBody("", "Mona", "+201099999999")
        assertNotNull(emergency)
        assertTrue(emergency!!.contains("\"emergency\""))
        assertTrue(emergency.contains("\"name\":\"Mona\""))
    }

    @Test fun refusesHalfAnEmergencyContactOrAShortNumber() {
        assertThrows(IllegalArgumentException::class.java) { profileContactBody("", "Mona", "") }
        assertThrows(IllegalArgumentException::class.java) { profileContactBody("", "", "+2010") }
        assertThrows(IllegalArgumentException::class.java) { profileContactBody("123", "", "") }
    }
}
