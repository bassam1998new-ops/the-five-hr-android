package space.thefive.hr.telemetry

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TelemetryContractTest {

    private val device = TelemetryDevice(
        installId = "00000000-0000-4000-8000-0000000000aa", appVersion = "0.1.0", versionCode = 7,
        deviceModel = "SM-A125F", androidRelease = "14", sdkInt = 34, locale = "ar-EG", debug = false,
    )

    private fun record(name: String = TelemetryNames.CRASH): TelemetryRecord = TelemetryRecord(
        id = "00000000-0000-4000-8000-000000000001", name = name, level = TelemetryLevel.FATAL,
        screen = "people", occurredAt = 1_700_000_000_000,
        correlationId = "00000000-0000-4000-8000-000000000002",
        attributes = mapOf("error_type" to "parse_json", "message_hash" to "0123456789abcdef"),
    )

    @Test
    fun theBatchCarriesTheEnvelopeTheRouteExpects() {
        val body = JSONObject(TelemetryWire.batch(listOf(record()), device, null))
        assertEquals(1, body.getInt("schema"))
        assertEquals("00000000-0000-4000-8000-0000000000aa", body.getString("installId"))
        assertEquals("0.1.0", body.getString("appVersion"))
        assertEquals(7, body.getInt("versionCode"))
        assertEquals("SM-A125F", body.getString("deviceModel"))
        assertEquals("14", body.getString("androidRelease"))
        assertEquals(34, body.getInt("sdkInt"))
        assertEquals("ar-EG", body.getString("locale"))
        assertEquals(false, body.getBoolean("debug"))
        assertTrue(body.isNull("sessionId"))
        val events = body.getJSONArray("events")
        assertEquals(1, events.length())
        val event = events.getJSONObject(0)
        assertEquals("crash", event.getString("name"))
        assertEquals("fatal", event.getString("level"))
        assertEquals("people", event.getString("screen"))
        assertEquals("2023-11-14T22:13:20.000Z", event.getString("at"))
        assertEquals("parse_json", event.getJSONObject("attributes").getString("error_type"))
    }

    @Test
    fun aStoredEventReadsBackIdentically() {
        val original = record()
        val parsed = TelemetryRecord.fromJson(original.toJson().toString())!!
        assertEquals(original.id, parsed.id)
        assertEquals(original.name, parsed.name)
        assertEquals(original.level, parsed.level)
        assertEquals(original.screen, parsed.screen)
        assertEquals(original.occurredAt, parsed.occurredAt)
        assertEquals(original.correlationId, parsed.correlationId)
        assertEquals(original.attributes, parsed.attributes)
    }

    @Test
    fun anEventOutsideTheVocabularyIsNotReadBack() {
        val line = record().toJson().put("name", "screen_text_dump").toString()
        assertNull(TelemetryRecord.fromJson(line))
        assertNull(TelemetryRecord.fromJson("{broken"))
    }

    @Test
    fun anEventFromTheQueueCannotSmuggleAnUnknownAttribute() {
        val line = JSONObject(record().toJson().toString())
            .put("attributes", JSONObject().put("email", "ali@example.com").put("status", 500))
            .toString()
        val parsed = TelemetryRecord.fromJson(line)!!
        assertEquals(setOf("status"), parsed.attributes.keys)
    }

    @Test
    fun aNullScreenIsSentAsNullAndNotAsTheWordNull() {
        val body = JSONObject(TelemetryWire.batch(listOf(record().copy(screen = null)), device, null))
        assertTrue(body.getJSONArray("events").getJSONObject(0).isNull("screen"))
    }
}
