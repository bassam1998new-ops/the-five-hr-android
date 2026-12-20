package space.thefive.hr.mobile

import space.thefive.hr.R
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
        assertEquals(R.string.mobile_profile_nothing_changed, profileContactDraft("", "", "").error)
        assertEquals(R.string.mobile_profile_nothing_changed, profileContactDraft("   ", "  ", " ").error)
        val phone = profileContactDraft("+201012345678", "", "").body
        assertNotNull(phone)
        assertTrue(phone!!.contains("\"phone\":\"+201012345678\""))
        val emergency = profileContactDraft("", "Mona", "+201099999999").body
        assertNotNull(emergency)
        assertTrue(emergency!!.contains("\"emergency\""))
        assertTrue(emergency.contains("\"name\":\"Mona\""))
    }

    /* A typo used to throw out of the Save button's click handler and close the app. */
    @Test fun halfAnEmergencyContactOrAShortNumberIsAFieldErrorNotACrash() {
        assertEquals(R.string.mobile_profile_emergency_incomplete, profileContactDraft("", "Mona", "").error)
        assertEquals(R.string.mobile_profile_phone_invalid, profileContactDraft("", "", "+2010").error)
        assertEquals(R.string.mobile_profile_phone_invalid, profileContactDraft("123", "", "").error)
        assertNull(profileContactDraft("", "Mona", "").body)
        assertNull(profileContactDraft("123", "", "").body)
    }
}
