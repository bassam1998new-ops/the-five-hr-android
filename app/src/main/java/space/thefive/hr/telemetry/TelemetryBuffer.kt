package space.thefive.hr.telemetry

import java.io.File

/**
 * The offline queue. Events are one JSON object per line on the app's own disk, so a batch
 * survives a process death, a lost network and a restart. The queue has a hard ceiling: when
 * it is full the OLDEST event is dropped, because a fresh failure explains more than a stale
 * one. Nothing here throws: a broken disk turns reporting off, never the app.
 */
internal class TelemetryBuffer(
    directory: File,
    private val maxEvents: Int = 300,
    private val maxBytes: Long = 256 * 1024,
) {
    private val file = File(directory, "events.jsonl")
    private val temporary = File(directory, "events.jsonl.tmp")
    private val lock = Any()
    private var counted: Int? = null

    /** Adds one event line. False when the line was refused or the disk refused it. */
    fun append(line: String): Boolean = synchronized(lock) {
        runCatching {
            if (line.isBlank() || line.length > MAX_LINE) return false
            file.parentFile?.mkdirs()
            val size = count()
            val bytes = bytes()
            if (size >= maxEvents || bytes + line.length > maxBytes) {
                // Full: the oldest goes so the newest fits. One rewrite, not one per event.
                val kept = readLines().takeLast(maxEvents - 1).toMutableList()
                kept.add(line)
                write(kept)
            } else {
                file.appendText(line + "\n", Charsets.UTF_8)
                counted = size + 1
            }
            true
        }.getOrDefault(false)
    }

    /** The oldest events that fit one batch. Never mutates the queue. */
    fun peek(maxBatchEvents: Int, maxBatchBytes: Int): List<String> = synchronized(lock) {
        runCatching {
            val lines = readLines()
            val taken = ArrayList<String>(minOf(maxBatchEvents, lines.size))
            var bytes = 0
            for (line in lines) {
                if (taken.size >= maxBatchEvents) break
                if (bytes + line.length > maxBatchBytes && taken.isNotEmpty()) break
                taken.add(line)
                bytes += line.length
            }
            taken
        }.getOrDefault(emptyList())
    }

    /** Removes the events a batch just delivered, keeping everything newer. */
    fun drop(count: Int): Int = synchronized(lock) {
        runCatching {
            if (count <= 0) return 0
            val lines = readLines()
            if (count >= lines.size) {
                file.delete()
                counted = 0
                return lines.size
            }
            write(lines.drop(count))
            count
        }.getOrDefault(0)
    }

    fun count(): Int = synchronized(lock) {
        counted ?: runCatching {
            if (!file.exists()) 0 else file.readLines(Charsets.UTF_8).count { it.isNotBlank() }
        }.getOrDefault(0).also { counted = it }
    }

    fun bytes(): Long = synchronized(lock) { runCatching { if (file.exists()) file.length() else 0L }.getOrDefault(0L) }

    /** Empties the queue. Used when reporting is switched off, so nothing is left to send. */
    fun clear() = synchronized(lock) {
        runCatching {
            file.delete()
            temporary.delete()
            counted = 0
        }
    }

    /** Compacts the file: drops the oldest events and any line that is no longer a valid event. */
    fun compact() = synchronized(lock) {
        runCatching {
            val lines = readLines()
            val kept = if (lines.size > maxEvents) lines.takeLast(maxEvents) else lines
            write(kept)
        }
    }

    /** Valid events in order. A line that no longer parses is dropped, and the drop is persisted. */
    private fun readLines(): MutableList<String> {
        if (!file.exists()) {
            counted = 0
            return ArrayList()
        }
        val raw = runCatching { file.readLines(Charsets.UTF_8).map { it.trim() }.filter { it.isNotEmpty() } }
            .getOrDefault(ArrayList())
        val valid = raw.filterTo(ArrayList()) { TelemetryRecord.fromJson(it) != null }
        if (valid.size != raw.size) write(valid)
        counted = valid.size
        return valid
    }

    private fun write(lines: List<String>) {
        file.parentFile?.mkdirs()
        val body = if (lines.isEmpty()) "" else lines.joinToString("\n", postfix = "\n")
        temporary.writeText(body, Charsets.UTF_8)
        if (!temporary.renameTo(file)) {
            file.writeText(body, Charsets.UTF_8)
            temporary.delete()
        }
        counted = lines.size
    }

    companion object {
        const val MAX_LINE = 4_096
    }
}
