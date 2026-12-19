package space.thefive.hr.mobile

import java.time.Instant
import org.junit.Assert.*
import org.junit.Test

class MobileCheckinModelsTest {
    private val id = "11111111-2222-3333-4444-555555555555"
    private val fixAt = Instant.parse("2026-12-19T09:00:00Z")

    @Test fun fixRejectsImpossibleReadings() {
        assertNotNull(CheckinFix.of(30.0, 31.0, 12.0, fixAt))
        assertNull(CheckinFix.of(91.0, 31.0, 12.0, fixAt))
        assertNull(CheckinFix.of(30.0, 181.0, 12.0, fixAt))
        assertNull(CheckinFix.of(30.0, 31.0, -1.0, fixAt))
        assertNull(CheckinFix.of(Double.NaN, 31.0, 12.0, fixAt))
    }

    @Test fun attemptBodyCarriesOnePathOnly() {
        val fix = CheckinFix.of(30.0, 31.0, 12.0, fixAt)!!
        val withGps = AttemptStart(PunchKind.In, fix, null, id, fixAt).toJson()
        assertTrue(withGps.contains("\"kind\":\"in\""))
        assertTrue(withGps.contains("\"gps\""))
        assertFalse(withGps.contains("officeQrRedemptionId"))
        val withQr = AttemptStart(PunchKind.Out, null, id, id, fixAt).toJson()
        assertTrue(withQr.contains("\"officeQrRedemptionId\""))
        assertTrue(withQr.contains("\"gps\":null"))
    }

    @Test fun redemptionMustNotCountAttendance() {
        val ok = """{"redemptionId":"$id","placeId":"$id","attendanceCounted":false}"""
        assertEquals(id, OfficeRedemption.parse(ok).redemptionId)
        assertThrows(IllegalArgumentException::class.java) {
            OfficeRedemption.parse("""{"redemptionId":"$id","placeId":"$id","attendanceCounted":true}""")
        }
        assertThrows(IllegalArgumentException::class.java) {
            OfficeRedemption.parse("""{"redemptionId":"nope","placeId":"$id","attendanceCounted":false}""")
        }
    }

    @Test fun startedAttemptReadsTheShortLivedSession() {
        val body = """{"ok":true,"attemptId":"$id","liveness":{"sessionId":"s-1","region":"eu-west-1",""" +
            """"credentials":{"accessKeyId":"a","secretAccessKey":"b","sessionToken":"c",""" +
            """"expiration":"2026-12-19T09:03:00Z"},"expiresAt":"2026-12-19T09:03:00Z"}}"""
        val started = AttemptStarted.parse(body)
        assertEquals(id, started.attemptId)
        assertEquals("eu-west-1", started.liveness!!.region)
        assertEquals(Instant.parse("2026-12-19T09:03:00Z"), started.liveness!!.expiration)
        val processing = AttemptStarted.parse("""{"ok":true,"attemptId":"$id","status":"processing"}""")
        assertNull(processing.liveness)
        assertThrows(IllegalArgumentException::class.java) {
            AttemptStarted.parse("""{"ok":true,"attemptId":"nope"}""")
        }
    }

    @Test fun onlyAVerifiedAttemptIsCounted() {
        assertTrue(AttemptResult(id, "present", null).counted)
        assertFalse(AttemptResult(id, "present", null).pending)
        assertTrue(AttemptResult(id, "pending", "processing").pending)
        assertFalse(AttemptResult(id, "absent", null).counted)
    }
}
