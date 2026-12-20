package space.thefive.hr.telemetry

/**
 * Where a batch goes. Returning 0 means the phone could not reach the server at all; any
 * other number is the HTTP status the route answered.
 */
internal fun interface TelemetrySender {
    suspend fun send(body: String): Int
}

/**
 * Drains the queue in batches, one batch per attempt, and decides what the answer means.
 *
 * The rules are deliberately boring: a delivered batch leaves the queue; a refused batch is
 * dropped so it cannot wedge every later send; anything else keeps the queue and waits. A
 * failure is never surfaced to the person using the app.
 */
internal class TelemetryUploader(
    private val buffer: TelemetryBuffer,
    private val sender: TelemetrySender,
    private val build: (List<TelemetryRecord>) -> String,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private var nextAttemptAt = 0L
    private var backoffStep = 0
    private var droppedEvents = 0

    /** Events dropped because the server refused their batch since the last report. */
    fun droppedSinceLastReport(): Int = droppedEvents

    fun resetDrops() {
        droppedEvents = 0
    }

    /** Sends at most one batch. Returns how many events the server accepted. */
    suspend fun flush(): Int {
        val now = clock()
        if (now < nextAttemptAt) return 0
        val lines = buffer.peek(TelemetryWire.MAX_BATCH_EVENTS, TelemetryWire.MAX_BATCH_BYTES)
        if (lines.isEmpty()) {
            backoffStep = 0
            nextAttemptAt = 0
            return 0
        }
        val records = lines.mapNotNull { TelemetryRecord.fromJson(it) }
        if (records.isEmpty()) {
            buffer.drop(lines.size)
            return 0
        }
        val status = runCatching { sender.send(build(records)) }.getOrDefault(0)
        return when {
            status in 200..299 -> {
                buffer.drop(lines.size)
                backoffStep = 0
                nextAttemptAt = 0
                records.size
            }
            // The route looked at the batch and refused its content: sending it again would
            // fail identically, so it goes. The count is reported once as its own event.
            status == 400 || status == 413 || status == 415 || status == 422 -> {
                buffer.drop(lines.size)
                droppedEvents += records.size
                backoffStep = 0
                nextAttemptAt = 0
                0
            }
            // A missing or expired session is worth keeping: the next signed-in flush sends it.
            else -> {
                val wait = BACKOFF_MS[minOf(backoffStep, BACKOFF_MS.lastIndex)]
                backoffStep += 1
                nextAttemptAt = clock() + wait
                0
            }
        }
    }

    companion object {
        /** Five seconds at first, then a quarter hour at the ceiling. */
        val BACKOFF_MS = longArrayOf(5_000, 15_000, 60_000, 300_000, 900_000)
    }
}
