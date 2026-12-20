package space.thefive.hr.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** A 200 is not proof the write happened: a locked screen refuses in the body. */
class MobilePayrollRefusalTest {
    @Test fun aLockedSessionRefusalIsReadable() {
        assertEquals("Unlock your session and try again.",
            payrollWriteRefusal("""{"ok":false,"error":"Unlock your session and try again."}"""))
    }

    @Test fun aSuccessfulWriteIsNotARefusal() {
        assertNull(payrollWriteRefusal("""{"ok":true,"run":{"status":"draft"}}"""))
    }

    @Test fun aBodyWithoutOkIsNotTreatedAsRefusal() {
        assertNull(payrollWriteRefusal("""{"run":{"status":"draft"}}"""))
    }

    @Test fun aRefusalWithoutWordsFallsBack() {
        assertNull(payrollWriteRefusal("""{"ok":false,"error":""}"""))
        assertNull(payrollWriteRefusal("not json"))
    }
}
