package space.thefive.hr.ui

import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale
import org.junit.Assert.*
import org.junit.Test
import space.thefive.hr.ui.components.formatPickerDate

class PickerDateTest {
    @Test fun datesUseUtcCalendarDaysAndLatinDigits() {
        val date=LocalDate.of(2027,10,17).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        assertEquals("17 Oct",formatPickerDate(date,Locale.ENGLISH))
        assertEquals("17 Oct 2027",formatPickerDate(date,Locale.ENGLISH,true))
        val arabic=formatPickerDate(date,Locale.forLanguageTag("ar-EG"),true)
        assertTrue(arabic.startsWith("17 "))
        assertTrue(arabic.endsWith(" 2027"))
        assertTrue(arabic.any{it in '\u0600'..'\u06ff'})
        assertFalse(arabic.any{it in '\u0660'..'\u0669' || it in '\u06f0'..'\u06f9'})
    }
}
