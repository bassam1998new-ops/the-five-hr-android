package space.thefive.hr.core.telemetry

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TelemetryPiiScrubberTest {

    @Test
    fun normalizePathTemplateStripsQueryAndReplacesUuidNumericAndLongIds() {
        assertEquals(
            "/v1/people/{id}",
            TelemetryPiiScrubber.normalizePathTemplate(
                "/v1/people/550e8400-e29b-41d4-a716-446655440000?foo=bar#frag",
            ),
        )
        assertEquals(
            "/v1/payslips/me/{id}/pdf",
            TelemetryPiiScrubber.normalizePathTemplate("/v1/payslips/me/987654/pdf"),
        )
        assertEquals(
            "/v1/dina/threads/{id}",
            TelemetryPiiScrubber.normalizePathTemplate(
                "https://api.thefive.space/v1/dina/threads/thread_1234567890abcdef",
            ),
        )
        assertEquals(
            "/v1/attendance/month",
            TelemetryPiiScrubber.normalizePathTemplate("/v1/attendance/month?month=2026-12"),
        )
    }

    @Test
    fun scrubTextRedactsTokensJwtsEmailsPhonesNationalIdsAndSensitiveKvPairs() {
        assertNull(TelemetryPiiScrubber.scrubText(null))

        val raw = "Failed auth Bearer eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxMjMifQ.sig " +
            "for user@example.com phone +966 50 123 4567 id 1029384756 " +
            "password=supersecret salary=18500 biometric=base64face token=abc123"
        val scrubbed = TelemetryPiiScrubber.scrubText(raw).orEmpty()

        assertFalse(scrubbed.contains("eyJhbGciOiJIUzI1NiJ9"))
        assertFalse(scrubbed.contains("user@example.com"))
        assertFalse(scrubbed.contains("50 123 4567"))
        assertFalse(scrubbed.contains("1029384756"))
        assertFalse(scrubbed.contains("supersecret"))
        assertFalse(scrubbed.contains("18500"))
        assertFalse(scrubbed.contains("base64face"))
        assertFalse(scrubbed.contains("abc123"))
        assertTrue(scrubbed.contains("[REDACTED]"))
        assertTrue(scrubbed.contains("[REDACTED_EMAIL]"))
    }

    @Test
    fun scrubAttributesFailsClosedDropsUnknownOrSensitiveKeysAndBoundsStrings() {
        val longOutcome = "a".repeat(200)
        val input = mapOf(
            "method" to "post",
            "path_template" to "/v1/people/550e8400-e29b-41d4-a716-446655440000?secret=1",
            "status_code" to 200,
            "request_id" to "550e8400-e29b-41d4-a716-446655440000",
            "duration_ms" to 42L,
            "screen" to "PeopleScreen",
            "outcome" to longOutcome,
            "error_code" to "email user@example.com leaked",
            "app_version" to "1.0.0+1",
            "environment" to "staging",
            "locale" to "ar",
            // Sensitive / unknown keys that MUST be dropped fail-closed
            "email" to "hr@company.com",
            "phone" to "+966501234567",
            "salary" to 12000,
            "national_id" to "1020304050",
            "biometric" to "template-bytes",
            "authorization" to "Bearer secret",
            "token" to "refresh-secret",
            "password" to "hunter2",
            "unknown_extra" to "should-not-pass",
        )

        val scrubbed = TelemetryPiiScrubber.scrubAttributes(input)

        assertEquals("POST", scrubbed["method"])
        assertEquals("/v1/people/{id}", scrubbed["path_template"])
        assertEquals(200, scrubbed["status_code"])
        assertEquals("550e8400-e29b-41d4-a716-446655440000", scrubbed["request_id"])
        assertEquals(42L, scrubbed["duration_ms"])
        assertEquals("PeopleScreen", scrubbed["screen"])
        assertEquals(TelemetryPiiScrubber.MAX_ATTRIBUTE_STRING_LENGTH, (scrubbed["outcome"] as String).length)
        assertFalse((scrubbed["error_code"] as String).contains("user@example.com"))
        assertTrue((scrubbed["error_code"] as String).contains("[REDACTED_EMAIL]"))

        for (forbiddenKey in listOf(
            "email",
            "phone",
            "salary",
            "national_id",
            "biometric",
            "authorization",
            "token",
            "password",
            "unknown_extra",
        )) {
            assertFalse("Key $forbiddenKey must be dropped", scrubbed.containsKey(forbiddenKey))
        }
    }
}
