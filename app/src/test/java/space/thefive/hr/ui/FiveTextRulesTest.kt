package space.thefive.hr.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import space.thefive.hr.ui.components.FiveTextRules
import java.time.LocalDate
import java.time.ZoneOffset

class FiveTextRulesTest {

    private val sunday = LocalDate.of(2026, 12, 27)

    @Test
    fun formatShortWhenUsesFourCanonicalFormsInEnglish() {
        assertEquals("09:30", FiveTextRules.formatShortWhen("2026-12-27 09:30", today = sunday))
        assertEquals("09:15", FiveTextRules.formatShortWhen("2026-12-27T09:15:00Z", today = sunday, zoneId = ZoneOffset.UTC))
        assertEquals("Yesterday", FiveTextRules.formatShortWhen("2026-12-26 16:40", today = sunday))
        assertEquals("Thu", FiveTextRules.formatShortWhen("2026-12-24 08:20", today = sunday))
        assertEquals("20 Dec", FiveTextRules.formatShortWhen("2026-12-20", today = sunday))
        assertEquals("10:10", FiveTextRules.formatShortWhen("Today, 10:10", today = sunday))
        assertEquals("Yesterday", FiveTextRules.formatShortWhen("Yesterday", today = sunday))
    }

    @Test
    fun formatShortWhenUsesCanonicalFormsInArabic() {
        assertEquals("09:30", FiveTextRules.formatShortWhen("2026-12-27 09:30", today = sunday, isArabic = true))
        assertEquals("أمس", FiveTextRules.formatShortWhen("2026-12-26 16:40", today = sunday, isArabic = true))
        assertEquals("الخميس", FiveTextRules.formatShortWhen("2026-12-24 08:20", today = sunday, isArabic = true))
        assertEquals("20 ديسمبر", FiveTextRules.formatShortWhen("2026-12-20", today = sunday, isArabic = true))
    }

    @Test
    fun formatDateRangeFormatsSameMonthCrossMonthAndSingleDay() {
        assertEquals("29–30 Dec", FiveTextRules.formatDateRange("2026-12-29", "2026-12-30"))
        assertEquals("28 Dec – 2 Jan", FiveTextRules.formatDateRange("2026-12-28", "2027-01-02"))
        assertEquals("29 Dec", FiveTextRules.formatDateRange("2026-12-29", "2026-12-29"))
        assertEquals("29–30 ديسمبر", FiveTextRules.formatDateRange("2026-12-29", "2026-12-30", isArabic = true))
    }

    @Test
    fun formatDurationMatchesPrototypeCompactStyle() {
        assertEquals("48 min", FiveTextRules.formatDuration(48))
        assertEquals("2 h", FiveTextRules.formatDuration(120))
        assertEquals("2 h 11 min", FiveTextRules.formatDuration(131))
        assertEquals("2 س 11 د", FiveTextRules.formatDuration(131, isArabic = true))
    }

    @Test
    fun formatJobAndTeamNeverRepeatsSameWord() {
        assertEquals("HR Manager", FiveTextRules.formatJobAndTeam("HR Manager", "HR"))
        assertEquals("Account manager, Sales", FiveTextRules.formatJobAndTeam("Account manager", "Sales"))
        assertEquals("Product designer", FiveTextRules.formatJobAndTeam("Product designer", null))
        assertEquals("Finance", FiveTextRules.formatJobAndTeam("", "Finance"))
    }

    @Test
    fun formatActionCountEmbedsPositiveCountsOnly() {
        assertEquals("Fix 5", FiveTextRules.formatActionCount("Fix", 5))
        assertEquals("Finish 12", FiveTextRules.formatActionCount("Finish", 12))
        assertEquals("Review", FiveTextRules.formatActionCount("Review", 0))
    }
}
