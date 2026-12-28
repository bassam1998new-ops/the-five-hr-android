package space.thefive.hr.feature.shell

import androidx.annotation.StringRes
import space.thefive.hr.R

/**
 * Six canonical phone personas from Prototype v13 (`data.js` `ROLES` & `FEATURES.md`).
 */
enum class FiveHrRole {
    OWNER,
    HR,
    MANAGER,
    RECRUITER,
    FINANCE,
    EMPLOYEE,
    ;

    companion object {
        /**
         * Maps backend/API role labels (e.g. `"owner"`, `"HR Manager"`, `"team_lead"`, `"recruiter"`,
         * `"finance"`, `"employee"`) into the 6 prototype phone personas.
         */
        fun fromApiRole(raw: String?): FiveHrRole {
            val normalized = raw?.trim()?.lowercase().orEmpty()
            return when {
                normalized.contains("owner") || normalized == "founder" -> OWNER
                normalized.contains("recruiter") || normalized.contains("talent") || normalized.contains("hiring") -> RECRUITER
                normalized.contains("finance") || normalized.contains("payroll") || normalized.contains("accountant") -> FINANCE
                normalized.contains("hr") || normalized.contains("admin") || normalized.contains("people") -> HR
                normalized.contains("manager") || normalized.contains("lead") || normalized.contains("supervisor") -> MANAGER
                else -> EMPLOYEE
            }
        }
    }
}

/**
 * Product spaces in The Five App Switcher (`switch.js` `SWC`).
 */
enum class FiveAppProduct(
    val id: String,
    @param:StringRes val labelRes: Int,
    val isComingSoon: Boolean = false,
) {
    HR(id = "hr", labelRes = R.string.v13_space_hr),
    MY_SPACE(id = "me", labelRes = R.string.v13_space_my_space),
    WORKPLACE(id = "ws", labelRes = R.string.v13_space_workplace),
    FINANCE(id = "fin", labelRes = R.string.v13_space_finance, isComingSoon = true),
    SALES(id = "sale", labelRes = R.string.v13_space_sales, isComingSoon = true),
}

/**
 * Icons-only root bottom navigation tabs (`data.js` `RTABS` & `TBI`).
 */
enum class FiveRootTab(
    val id: String,
    val glyph: String,
    @param:StringRes val labelRes: Int,
    val testTag: String,
    val supportsLongPressSearch: Boolean = false,
) {
    HOME(id = "home", glyph = "home", labelRes = R.string.home_tab_home, testTag = "tab_home"),
    PEOPLE(id = "people", glyph = "people", labelRes = R.string.v13_tab_people, testTag = "tab_people"),
    HIRING(id = "hiring", glyph = "briefcase", labelRes = R.string.v13_tab_hiring, testTag = "tab_hiring"),
    PAYROLL(id = "payroll", glyph = "payroll", labelRes = R.string.v13_tab_payroll, testTag = "tab_payroll"),
    MORE(
        id = "more",
        glyph = "grid",
        labelRes = R.string.home_tab_more,
        testTag = "tab_more",
        supportsLongPressSearch = true,
    ),
    CANDIDATES(id = "cands", glyph = "contact", labelRes = R.string.v13_tab_candidates, testTag = "tab_candidates"),
    INTERVIEWS(id = "calendar", glyph = "calendar", labelRes = R.string.v13_tab_interviews, testTag = "tab_interviews"),
    REPORTS(id = "reports", glyph = "chart", labelRes = R.string.v13_tab_reports, testTag = "tab_reports"),
    TEAM(id = "team", glyph = "people", labelRes = R.string.v13_tab_team, testTag = "tab_team"),
    ATTENDANCE(id = "myatt", glyph = "clock", labelRes = R.string.home_tab_attendance, testTag = "tab_attendance"),
    LEAVE(id = "leave", glyph = "palmtree", labelRes = R.string.v13_tab_leave, testTag = "tab_leave"),
    PAY(id = "mypay", glyph = "payroll", labelRes = R.string.v13_tab_pay, testTag = "tab_pay"),
    ME(
        id = "me",
        glyph = "user",
        labelRes = R.string.v13_tab_me,
        testTag = "tab_me",
        supportsLongPressSearch = true,
    ),
}

/**
 * Pure domain rules matching `switch.js` (`swL`, `swTo`) and `data.js` (`RTABS`).
 */
object FiveAppSpaceLogic {

    /**
     * Returns the ordered product spaces visible in the switcher sheet for [baseRole].
     * Empty list means single-space role (`MANAGER` / `EMPLOYEE`) — switcher pill is hidden.
     * When [workplaceEnabled] is true, personal leave/pay live in Workplace so `MY_SPACE` is hidden.
     */
    fun availableSpaces(
        baseRole: FiveHrRole,
        workplaceEnabled: Boolean = false,
    ): List<FiveAppProduct> {
        if (baseRole == FiveHrRole.MANAGER || baseRole == FiveHrRole.EMPLOYEE) {
            return emptyList()
        }
        return buildList {
            add(FiveAppProduct.HR)
            if (baseRole != FiveHrRole.OWNER && !workplaceEnabled) {
                add(FiveAppProduct.MY_SPACE)
            }
            if (workplaceEnabled || baseRole == FiveHrRole.OWNER || baseRole == FiveHrRole.HR) {
                add(FiveAppProduct.WORKPLACE)
            }
            if (baseRole != FiveHrRole.RECRUITER) {
                add(FiveAppProduct.FINANCE)
            }
            if (baseRole == FiveHrRole.OWNER || baseRole == FiveHrRole.HR) {
                add(FiveAppProduct.SALES)
            }
        }
    }

    /**
     * Effective role driving the bottom tabs & home context.
     * Switching into `MY_SPACE` temporarily puts the user into `EMPLOYEE` tabs while preserving identity.
     */
    fun effectiveRole(
        baseRole: FiveHrRole,
        activeSpace: FiveAppProduct,
    ): FiveHrRole = if (activeSpace == FiveAppProduct.MY_SPACE) FiveHrRole.EMPLOYEE else baseRole

    /**
     * Exact 5 role-adaptive bottom tabs from Prototype v13 (`data.js` `RTABS`).
     */
    fun tabsForRole(role: FiveHrRole): List<FiveRootTab> = when (role) {
        FiveHrRole.OWNER, FiveHrRole.HR -> listOf(
            FiveRootTab.HOME,
            FiveRootTab.PEOPLE,
            FiveRootTab.HIRING,
            FiveRootTab.PAYROLL,
            FiveRootTab.MORE,
        )
        FiveHrRole.RECRUITER -> listOf(
            FiveRootTab.HOME,
            FiveRootTab.HIRING,
            FiveRootTab.CANDIDATES,
            FiveRootTab.INTERVIEWS,
            FiveRootTab.MORE,
        )
        FiveHrRole.FINANCE -> listOf(
            FiveRootTab.HOME,
            FiveRootTab.PAYROLL,
            FiveRootTab.PEOPLE,
            FiveRootTab.REPORTS,
            FiveRootTab.MORE,
        )
        FiveHrRole.MANAGER -> listOf(
            FiveRootTab.HOME,
            FiveRootTab.TEAM,
            FiveRootTab.LEAVE,
            FiveRootTab.PAY,
            FiveRootTab.ME,
        )
        FiveHrRole.EMPLOYEE -> listOf(
            FiveRootTab.HOME,
            FiveRootTab.ATTENDANCE,
            FiveRootTab.LEAVE,
            FiveRootTab.PAY,
            FiveRootTab.ME,
        )
    }

    /**
     * Badge visibility rule (`TEXTS.md` rule 7):
     * Numbers on the bottom bar appear only on non-active tabs; the active tab shows none.
     */
    fun visibleBadgeCount(
        tab: FiveRootTab,
        activeTab: FiveRootTab,
        rawCount: Int,
    ): Int = if (tab == activeTab || rawCount <= 0) 0 else rawCount
}
