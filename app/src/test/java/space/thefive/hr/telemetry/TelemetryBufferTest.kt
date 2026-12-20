package space.thefive.hr.telemetry

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class TelemetryBufferTest {

    private fun directory(): File = Files.createTempDirectory("fivehr-telemetry").toFile()

    private fun line(id: String, name: String = TelemetryNames.NETWORK_FAILED): String = TelemetryRecord(
        id = id, name = name, level = TelemetryLevel.ERROR, screen = "home",
        occurredAt = 1_700_000_000_000, correlationId = "00000000-0000-4000-8000-000000000001",
        attributes = mapOf("route" to "/api/mobile/v1/home", "method" to "GET", "status" to 500),
    ).toJson().toString()

    @Test
    fun keepsTheOrderItWasGiven() {
        val buffer = TelemetryBuffer(directory())
        assertTrue(buffer.append(line("00000000-0000-4000-8000-000000000001")))
        assertTrue(buffer.append(line("00000000-0000-4000-8000-000000000002")))
        val peeked = buffer.peek(10, 100_000)
        assertEquals(2, peeked.size)
        assertEquals("00000000-0000-4000-8000-000000000001", TelemetryRecord.fromJson(peeked[0])!!.id)
        assertEquals("00000000-0000-4000-8000-000000000002", TelemetryRecord.fromJson(peeked[1])!!.id)
    }

    @Test
    fun whenFullTheOldestGoes() {
        val buffer = TelemetryBuffer(directory(), maxEvents = 3)
        repeat(5) { index -> buffer.append(line("00000000-0000-4000-8000-00000000000$index")) }
        val ids = buffer.peek(10, 100_000).map { TelemetryRecord.fromJson(it)!!.id }
        assertEquals(
            listOf(
                "00000000-0000-4000-8000-000000000002",
                "00000000-0000-4000-8000-000000000003",
                "00000000-0000-4000-8000-000000000004",
            ),
            ids,
        )
        assertEquals(3, buffer.count())
    }

    @Test
    fun aDeliveredBatchLeavesTheQueue() {
        val buffer = TelemetryBuffer(directory())
        repeat(3) { index -> buffer.append(line("00000000-0000-4000-8000-00000000000$index")) }
        assertEquals(2, buffer.drop(2))
        assertEquals(1, buffer.count())
        assertEquals("00000000-0000-4000-8000-000000000002",
            TelemetryRecord.fromJson(buffer.peek(10, 100_000).single())!!.id)
    }

    @Test
    fun aBatchIsBoundedByCountAndByBytes() {
        val buffer = TelemetryBuffer(directory())
        repeat(6) { index -> buffer.append(line("00000000-0000-4000-8000-00000000000$index")) }
        assertEquals(2, buffer.peek(2, 100_000).size)
        val bytes = buffer.peek(10, 300)
        assertTrue(bytes.size < 6)
        assertTrue(bytes.sumOf { it.length } <= 300 + TelemetryBuffer.MAX_LINE)
    }

    @Test
    fun aBrokenLineIsDroppedInsteadOfSent() {
        val directory = directory()
        val buffer = TelemetryBuffer(directory)
        buffer.append(line("00000000-0000-4000-8000-000000000001"))
        File(directory, "events.jsonl").appendText("{not json at all\n", Charsets.UTF_8)
        buffer.append(line("00000000-0000-4000-8000-000000000002"))
        val peeked = buffer.peek(10, 100_000)
        assertEquals(2, peeked.size)
        assertTrue(peeked.none { it.startsWith("{not") })
    }

    @Test
    fun theQueueSurvivesANewInstance() {
        val directory = directory()
        TelemetryBuffer(directory).append(line("00000000-0000-4000-8000-000000000001"))
        val reopened = TelemetryBuffer(directory)
        assertEquals(1, reopened.count())
        assertEquals(1, reopened.peek(10, 100_000).size)
    }

    @Test
    fun anEmptyQueueAnswersNothingAndNeverThrows() {
        val buffer = TelemetryBuffer(File("/proc/definitely-not-writable/telemetry"))
        assertFalse(buffer.append(line("00000000-0000-4000-8000-000000000001")))
        assertTrue(buffer.peek(10, 100_000).isEmpty())
        assertEquals(0, buffer.count())
        buffer.clear()
    }

    @Test
    fun anOversizedLineIsRefused() {
        val buffer = TelemetryBuffer(directory())
        assertFalse(buffer.append("x".repeat(TelemetryBuffer.MAX_LINE + 1)))
        assertEquals(0, buffer.count())
    }
}
