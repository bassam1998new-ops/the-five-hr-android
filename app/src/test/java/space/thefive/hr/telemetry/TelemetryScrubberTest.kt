package space.thefive.hr.telemetry

import org.json.JSONException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/** The scrubber is the boundary that decides what may leave the phone. These are its rules. */
class TelemetryScrubberTest {

    @Test
    fun keepsTheFixedAttributesItUnderstands() {
        val kept = TelemetryScrubber.attributes(
            mapOf(
                "route" to "/api/mobile/v1/people",
                "method" to "GET",
                "status" to 500,
                "duration_ms" to 1200,
                "error_type" to "http_5xx",
                "error_class" to "java.net.SocketTimeoutException",
                "message_hash" to "0123456789abcdef",
                "screen" to "people",
                "stage" to "flush",
                "attempt" to 2,
            ),
        )
        assertEquals("/api/mobile/v1/people", kept["route"])
        assertEquals("GET", kept["method"])
        assertEquals(500, kept["status"])
        assertEquals(1200, kept["duration_ms"])
        assertEquals("http_5xx", kept["error_type"])
        assertEquals("java.net.SocketTimeoutException", kept["error_class"])
        assertEquals("0123456789abcdef", kept["message_hash"])
        assertEquals("people", kept["screen"])
        assertEquals("flush", kept["stage"])
        assertEquals(2, kept["attempt"])
    }

    @Test
    fun dropsEveryKeyItWasNotTaught() {
        val kept = TelemetryScrubber.attributes(
            mapOf(
                "email" to "someone@example.com",
                "employee_name" to "Ali Hassan",
                "salary" to 12000,
                "token" to "eyJhbGciOi",
                "note" to "called about the payslip",
            ),
        )
        assertTrue(kept.isEmpty())
    }

    @Test
    fun dropsAValueThatCarriesAPersonEvenUnderAGoodKey() {
        val kept = TelemetryScrubber.attributes(
            mapOf(
                "error_class" to "com.example.Bob.ali@example.com",
                "route" to "/api/mobile/v1/people/+201034901149",
                "method" to "GET",
                "screen" to "people",
                "status" to 999,
                "duration_ms" to -1,
                "message_hash" to "NOTAHASH",
            ),
        )
        // Everything that could carry a person, a number or an amount is gone; the route
        // survives only with its identifier replaced, and the rest with it.
        assertEquals(setOf("route", "method", "screen"), kept.keys)
        assertEquals("/api/mobile/v1/people/{id}", kept["route"])
    }

    @Test
    fun dropsAFreeTextValueEvenWhenTheKeyLooksHarmless() {
        assertFalse(TelemetryScrubber.carriesNothing("Ali Hassan 01034901149"))
        assertFalse(TelemetryScrubber.carriesNothing("ali@example.com"))
        assertFalse(TelemetryScrubber.carriesNothing("salary 12000"))
        assertTrue(TelemetryScrubber.carriesNothing("payroll"))
        assertTrue(TelemetryScrubber.carriesNothing("http_5xx"))
    }

    @Test
    fun aRouteLosesItsIdentifiersAndItsQuery() {
        assertEquals("/api/mobile/v1/people/{id}",
            TelemetryScrubber.routeOf("/api/mobile/v1/people/6f1c2b9e-1111-4222-8333-444455556666"))
        assertEquals("/api/mobile/v1/attendance",
            TelemetryScrubber.routeOf("/api/mobile/v1/attendance?month=2026-12"))
        assertEquals("/api/mobile/v1/leave/{id}/decision",
            TelemetryScrubber.routeOf("/api/mobile/v1/leave/01J8ZQ4M8Q7W2S5T9V0X3Y6B1C/decision"))
        // "v1" is a version, not an identifier: it stays.
        assertEquals("/auth/v1/user", TelemetryScrubber.routeOf("/auth/v1/user"))
        assertEquals("/api/mobile/v1/documents", TelemetryScrubber.routeOf("/api/mobile/v1/documents?page=2"))
    }

    @Test
    fun aRouteThatCannotBeNormalisedIsReportedAsOther() {
        assertEquals("/other", TelemetryScrubber.routeOf("https://elsewhere.example/x?y=1"))
    }

    @Test
    fun anErrorBecomesAFixedWord() {
        assertEquals("timeout", TelemetryScrubber.errorType(SocketTimeoutException("read timed out")))
        assertEquals("unreachable", TelemetryScrubber.errorType(UnknownHostException("staging.thefive.space")))
        assertEquals("parse_json", TelemetryScrubber.errorType(JSONException("bad token at 12")))
        assertEquals("invalid_shape", TelemetryScrubber.errorType(IllegalArgumentException("mobile_path")))
        assertEquals("illegal_state", TelemetryScrubber.errorType(IllegalStateException("signed_out")))
        assertEquals("null_pointer", TelemetryScrubber.errorType(NullPointerException()))
        assertEquals("unknown", TelemetryScrubber.errorType(RuntimeException("who knows")))
    }

    @Test
    fun aMessageIsHashedNeverSent() {
        val first = TelemetryScrubber.messageHash("parse_json", "Unexpected character at 'ali@example.com'")
        val second = TelemetryScrubber.messageHash("parse_json", "Unexpected character at 'ali@example.com'")
        val other = TelemetryScrubber.messageHash("parse_json", "Unexpected end of input")
        assertEquals(first, second)
        assertNotEquals(first, other)
        assertEquals(16, first.length)
        assertTrue(first.matches(Regex("[0-9a-f]{16}")))
        assertFalse(first.contains("ali"))
    }

    @Test
    fun aDeviceModelIsBounded() {
        assertEquals("SM-A125F", TelemetryScrubber.deviceModel("SM-A125F"))
        assertEquals("unknown", TelemetryScrubber.deviceModel("ali@example.com"))
        assertNull(TelemetryScrubber.installId("not-a-uuid"))
        assertEquals("0.1.0", TelemetryScrubber.appVersion("0.1.0"))
        assertEquals("ar-EG", TelemetryScrubber.localeOf("ar_EG"))
    }
}
