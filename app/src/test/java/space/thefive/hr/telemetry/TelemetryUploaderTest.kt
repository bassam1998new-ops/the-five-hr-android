package space.thefive.hr.telemetry

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class TelemetryUploaderTest {

    private val device = TelemetryDevice(
        installId = "00000000-0000-4000-8000-0000000000aa", appVersion = "0.1.0", versionCode = 1,
        deviceModel = "SM-A125F", androidRelease = "14", sdkInt = 34, locale = "en-EG", debug = true,
    )

    private fun line(id: String): String = TelemetryRecord(
        id = id, name = TelemetryNames.NETWORK_FAILED, level = TelemetryLevel.ERROR, screen = "home",
        occurredAt = 1_700_000_000_000, correlationId = "00000000-0000-4000-8000-000000000001",
        attributes = mapOf("route" to "/api/mobile/v1/home", "method" to "GET", "status" to 503),
    ).toJson().toString()

    private fun buffer(count: Int): TelemetryBuffer {
        val directory = Files.createTempDirectory("fivehr-upload").toFile()
        val buffer = TelemetryBuffer(directory)
        repeat(count) { index -> buffer.append(line("00000000-0000-4000-8000-00000000000$index")) }
        return buffer
    }

    private class Sender(var answer: Int) : TelemetrySender {
        val bodies = ArrayList<String>()
        override suspend fun send(body: String): Int {
            bodies.add(body)
            return answer
        }
    }

    private fun uploader(buffer: TelemetryBuffer, sender: TelemetrySender, clock: () -> Long) =
        TelemetryUploader(buffer, sender, { records -> TelemetryWire.batch(records, device, null) }, clock)

    @Test
    fun aDeliveredBatchLeavesTheQueue() = runBlocking {
        val queue = buffer(3)
        val sender = Sender(204)
        val uploader = uploader(queue, sender) { 1_000L }
        assertEquals(3, uploader.flush())
        assertEquals(0, queue.count())
        assertEquals(1, sender.bodies.size)
        assertTrue(sender.bodies.single().contains("\"events\""))
    }

    @Test
    fun aServerFailureKeepsTheQueueAndWaitsBeforeTryingAgain() = runBlocking {
        val queue = buffer(2)
        val sender = Sender(503)
        var now = 1_000L
        val uploader = uploader(queue, sender) { now }
        assertEquals(0, uploader.flush())
        assertEquals(2, queue.count())
        // Inside the backoff window nothing is attempted at all.
        assertEquals(0, uploader.flush())
        assertEquals(1, sender.bodies.size)
        // After the window the same events are offered again, and a recovered server takes them.
        now += TelemetryUploader.BACKOFF_MS[0] + 1
        sender.answer = 204
        assertEquals(2, uploader.flush())
        assertEquals(2, sender.bodies.size)
        assertEquals(0, queue.count())
    }

    @Test
    fun anUnreachableServerKeepsTheQueue() = runBlocking {
        val queue = buffer(2)
        val uploader = uploader(queue, Sender(0)) { 1_000L }
        assertEquals(0, uploader.flush())
        assertEquals(2, queue.count())
    }

    @Test
    fun aRefusedBatchIsDroppedSoItCannotWedgeEveryLaterSend() = runBlocking {
        val queue = buffer(2)
        val sender = Sender(400)
        val uploader = uploader(queue, sender) { 1_000L }
        assertEquals(0, uploader.flush())
        assertEquals(0, queue.count())
        assertEquals(2, uploader.droppedSinceLastReport())
        queue.append(line("00000000-0000-4000-8000-000000000009"))
        sender.answer = 204
        assertEquals(1, uploader.flush())
        assertEquals(0, queue.count())
    }

    @Test
    fun anExpiredSessionKeepsTheQueueForTheNextSignedInFlush() = runBlocking {
        val queue = buffer(2)
        val uploader = uploader(queue, Sender(401)) { 1_000L }
        assertEquals(0, uploader.flush())
        assertEquals(2, queue.count())
    }

    @Test
    fun anEmptyQueueSendsNothing() = runBlocking {
        val queue = buffer(0)
        val sender = Sender(204)
        assertEquals(0, uploader(queue, sender) { 1_000L }.flush())
        assertTrue(sender.bodies.isEmpty())
    }

    @Test
    fun theBatchNeverCarriesMoreThanTheContractAllows() = runBlocking {
        val queue = buffer(60)
        val sender = Sender(204)
        uploader(queue, sender) { 1_000L }.flush()
        val body = org.json.JSONObject(sender.bodies.single())
        assertTrue(body.getJSONArray("events").length() <= TelemetryWire.MAX_BATCH_EVENTS)
        assertTrue(sender.bodies.single().length <= TelemetryWire.MAX_BATCH_BYTES + 4_096)
        assertTrue(queue.count() > 0)
    }

    @Test
    fun aQueueOnDiskThatCannotBeReadIsReportedAsZero() {
        val broken = TelemetryBuffer(File("/proc/definitely-not-writable/telemetry"))
        assertEquals(0, broken.count())
    }
}
