package space.thefive.hr.mobile

import org.junit.Assert.*
import org.junit.Test
import space.thefive.hr.foundation.R

class VerifiedHomeTest {
    private fun home(role: String, caps: Map<String, Boolean>) =
        VerifiedHome("fixture-user", "fixture@example.invalid", "fixture-org", "Fixture", role, "aal1", caps)

    @Test fun employeeSeesOnlyExplicitCapabilities() {
        val value = home("employee", mapOf("home" to true, "fingerprint" to true,
            "leaves" to true, "people" to false, "payroll" to false))
        assertTrue(value.homeAllowed)
        assertEquals(listOf(HomeSection.Attendance, HomeSection.Leave), value.sections)
        assertEquals(R.string.mobile_role_employee, value.roleLabel)
    }

    @Test fun personalLeaveFlagDoesNotGrantOtherSections() {
        val value = home("employee", mapOf("home" to true, "leave-mine" to true, "leaves" to false))
        assertEquals(listOf(HomeSection.Leave), value.sections)
    }

    @Test fun approvalsRequireTheirOwnExplicitCapability() {
        assertFalse(HomeSection.Approvals in home("owner", mapOf("home" to true, "ai" to true)).sections)
        assertEquals(listOf(HomeSection.Approvals),
            home("hr", mapOf("home" to true, "approvals" to true)).sections)
    }

    @Test fun ownerLabelNeverGrantsSections() {
        val value = home("owner", mapOf("home" to true, "people" to false, "unknown" to true))
        assertTrue(value.sections.isEmpty())
        assertEquals(R.string.mobile_role_owner, value.roleLabel)
    }

    @Test fun hrCannotInferPayrollOrSettingsFromRole() {
        val value = home("hr", mapOf("home" to true, "people" to true))
        assertEquals(listOf(HomeSection.People), value.sections)
    }

    @Test fun deniedHomeAndUnknownRoleFailClosed() {
        val value = home("unknown", emptyMap())
        assertFalse(value.homeAllowed)
        assertTrue(value.sections.isEmpty())
        assertEquals(R.string.mobile_role_unknown, value.roleLabel)
    }
}
