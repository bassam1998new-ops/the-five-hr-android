package space.thefive.hr.feature.shell

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FiveAppSpaceLogicTest {

    @Test
    fun mapsBackendRoleStringsToSixPhoneRoles() {
        assertEquals(FiveHrRole.OWNER, FiveHrRole.fromApiRole("Owner"))
        assertEquals(FiveHrRole.HR, FiveHrRole.fromApiRole("HR Manager"))
        assertEquals(FiveHrRole.MANAGER, FiveHrRole.fromApiRole("Team Lead"))
        assertEquals(FiveHrRole.RECRUITER, FiveHrRole.fromApiRole("Recruiter"))
        assertEquals(FiveHrRole.FINANCE, FiveHrRole.fromApiRole("Finance Admin"))
        assertEquals(FiveHrRole.EMPLOYEE, FiveHrRole.fromApiRole("employee"))
        assertEquals(FiveHrRole.EMPLOYEE, FiveHrRole.fromApiRole(null))
    }

    @Test
    fun returnsExactFiveTabsPerRole() {
        assertEquals(
            listOf(FiveRootTab.HOME, FiveRootTab.PEOPLE, FiveRootTab.HIRING, FiveRootTab.PAYROLL, FiveRootTab.MORE),
            FiveAppSpaceLogic.tabsForRole(FiveHrRole.OWNER),
        )
        assertEquals(
            listOf(FiveRootTab.HOME, FiveRootTab.PEOPLE, FiveRootTab.HIRING, FiveRootTab.PAYROLL, FiveRootTab.MORE),
            FiveAppSpaceLogic.tabsForRole(FiveHrRole.HR),
        )
        assertEquals(
            listOf(FiveRootTab.HOME, FiveRootTab.HIRING, FiveRootTab.CANDIDATES, FiveRootTab.INTERVIEWS, FiveRootTab.MORE),
            FiveAppSpaceLogic.tabsForRole(FiveHrRole.RECRUITER),
        )
        assertEquals(
            listOf(FiveRootTab.HOME, FiveRootTab.PAYROLL, FiveRootTab.PEOPLE, FiveRootTab.REPORTS, FiveRootTab.MORE),
            FiveAppSpaceLogic.tabsForRole(FiveHrRole.FINANCE),
        )
        assertEquals(
            listOf(FiveRootTab.HOME, FiveRootTab.TEAM, FiveRootTab.LEAVE, FiveRootTab.PAY, FiveRootTab.ME),
            FiveAppSpaceLogic.tabsForRole(FiveHrRole.MANAGER),
        )
        assertEquals(
            listOf(FiveRootTab.HOME, FiveRootTab.ATTENDANCE, FiveRootTab.LEAVE, FiveRootTab.PAY, FiveRootTab.ME),
            FiveAppSpaceLogic.tabsForRole(FiveHrRole.EMPLOYEE),
        )
    }

    @Test
    fun switcherVisibilityFollowsSwitchJsRules() {
        assertTrue(FiveAppSpaceLogic.availableSpaces(FiveHrRole.EMPLOYEE).isEmpty())
        assertTrue(FiveAppSpaceLogic.availableSpaces(FiveHrRole.MANAGER).isEmpty())

        assertEquals(
            listOf(FiveAppProduct.HR, FiveAppProduct.WORKPLACE, FiveAppProduct.FINANCE, FiveAppProduct.SALES),
            FiveAppSpaceLogic.availableSpaces(FiveHrRole.OWNER, workplaceEnabled = false),
        )
        assertEquals(
            listOf(FiveAppProduct.HR, FiveAppProduct.MY_SPACE, FiveAppProduct.WORKPLACE, FiveAppProduct.FINANCE, FiveAppProduct.SALES),
            FiveAppSpaceLogic.availableSpaces(FiveHrRole.HR, workplaceEnabled = false),
        )
        assertEquals(
            listOf(FiveAppProduct.HR, FiveAppProduct.WORKPLACE, FiveAppProduct.FINANCE, FiveAppProduct.SALES),
            FiveAppSpaceLogic.availableSpaces(FiveHrRole.HR, workplaceEnabled = true),
        )
        assertEquals(
            listOf(FiveAppProduct.HR, FiveAppProduct.MY_SPACE, FiveAppProduct.FINANCE),
            FiveAppSpaceLogic.availableSpaces(FiveHrRole.FINANCE, workplaceEnabled = false),
        )
        assertEquals(
            listOf(FiveAppProduct.HR, FiveAppProduct.MY_SPACE),
            FiveAppSpaceLogic.availableSpaces(FiveHrRole.RECRUITER, workplaceEnabled = false),
        )
    }

    @Test
    fun switchingToMySpaceTemporarilyActivatesEmployeeRoleAndSuppressesActiveTabBadge() {
        assertEquals(FiveHrRole.EMPLOYEE, FiveAppSpaceLogic.effectiveRole(FiveHrRole.HR, FiveAppProduct.MY_SPACE))
        assertEquals(FiveHrRole.HR, FiveAppSpaceLogic.effectiveRole(FiveHrRole.HR, FiveAppProduct.HR))

        assertEquals(0, FiveAppSpaceLogic.visibleBadgeCount(FiveRootTab.HOME, FiveRootTab.HOME, 18))
        assertEquals(5, FiveAppSpaceLogic.visibleBadgeCount(FiveRootTab.PAYROLL, FiveRootTab.HOME, 5))
        assertEquals(0, FiveAppSpaceLogic.visibleBadgeCount(FiveRootTab.PAYROLL, FiveRootTab.HOME, 0))
    }
}
