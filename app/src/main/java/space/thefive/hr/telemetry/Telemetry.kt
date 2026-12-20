package space.thefive.hr.telemetry

import android.content.Context
import android.os.Build
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import space.thefive.hr.BuildConfig

/**
 * First-party error reporting for the phone.
 *
 * It sends a small, fixed vocabulary of events to this product's own API. There is no third
 * party account behind it and nothing about a person in it: see [TelemetryScrubber]. Reporting
 * is off the main thread, buffered on disk, batched, retried with backoff, and it never changes
 * what a screen does. Switching it off leaves the app fully working.
 */
internal object Telemetry {

    const val ENDPOINT = "/api/mobile/v1/telemetry"
    private const val FLUSH_INTERVAL_MS = 60_000L
    private const val SLOW_MS = 3_000

    @Volatile private var enabled: Boolean = BuildConfig.FIVEHR_TELEMETRY_ENABLED
    @Volatile private var installed = false
    @Volatile private var buffer: TelemetryBuffer? = null
    @Volatile private var uploader: TelemetryUploader? = null
    @Volatile private var sender: TelemetryHttpSender? = null
    @Volatile private var device: TelemetryDevice? = null
    @Volatile private var scope: CoroutineScope? = null
    @Volatile private var correlation: String = UUID.randomUUID().toString()
    @Volatile private var access: String? = null
    @Volatile private var workplace: String? = null

    private val pending = Channel<TelemetryRecord>(capacity = 256)

    val isEnabled: Boolean get() = enabled

    /** Called once, from the activity that owns the process. */
    fun install(context: Context) {
        if (installed) return
        installed = true
        if (!enabled) return
        val application = context.applicationContext
        val facts = TelemetryDevice(
            installId = installId(application),
            appVersion = TelemetryScrubber.appVersion(BuildConfig.VERSION_NAME),
            versionCode = BuildConfig.VERSION_CODE,
            deviceModel = TelemetryScrubber.deviceModel(Build.MODEL),
            androidRelease = TelemetryScrubber.appVersion(Build.VERSION.RELEASE),
            sdkInt = Build.VERSION.SDK_INT,
            locale = TelemetryScrubber.localeOf(Locale.getDefault().toLanguageTag()),
            debug = BuildConfig.DEBUG,
        )
        device = facts
        val queue = TelemetryBuffer(java.io.File(application.filesDir, "telemetry"))
        buffer = queue
        val http = TelemetryHttpSender(
            base = BuildConfig.FIVEHR_API_BASE_URL,
            access = { access },
            workplace = { workplace },
        )
        sender = http
        uploader = TelemetryUploader(queue, http, { records -> TelemetryWire.batch(records, facts, null) })
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler(TelemetryCrashHandler(previous))
        val job = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope = job
        job.launch {
            // Everything recorded goes to disk quickly, so a process death loses nothing.
            while (isActive) {
                drain()
                delay(1_000)
            }
        }
        job.launch {
            delay(3_000)
            while (isActive) {
                flush()
                delay(FLUSH_INTERVAL_MS)
            }
        }
        record(TelemetryNames.APP_START, TelemetryLevel.INFO, "app",
            mapOf("stage" to "app_start", "queue_depth" to queue.count()))
    }

    /** One switch. Off means nothing is recorded, nothing is sent, and the queue is emptied. */
    fun setEnabled(value: Boolean) {
        enabled = value
        if (!value) {
            buffer?.clear()
            uploader?.resetDrops()
        }
    }

    /** Records one event. Unknown names and unknown screens are dropped, never sent. */
    fun record(
        name: String,
        level: TelemetryLevel = TelemetryLevel.INFO,
        screen: String? = null,
        attributes: Map<String, Any?> = emptyMap(),
    ) {
        if (!enabled || !installed) return
        if (name !in TelemetryNames.all) return
        val safeScreen = screen?.takeIf { it in TelemetryScreens.all }
        val safeAttributes = TelemetryScrubber.attributes(attributes)
        val record = TelemetryRecord(
            id = UUID.randomUUID().toString(),
            name = name,
            level = level,
            screen = safeScreen,
            occurredAt = System.currentTimeMillis(),
            correlationId = correlation,
            attributes = safeAttributes,
        )
        if (level == TelemetryLevel.FATAL) {
            buffer?.append(record.toJson().toString())
            return
        }
        pending.trySend(record)
    }

    /** A thrown error, with the fixed words the server counts and a hash of its own message. */
    fun error(
        error: Throwable,
        name: String = TelemetryNames.CRASH,
        screen: String? = null,
        attributes: Map<String, Any?> = emptyMap(),
    ) {
        if (!enabled || !installed) return
        val type = TelemetryScrubber.errorType(error)
        val facts = LinkedHashMap<String, Any?>()
        facts["error_type"] = type
        facts["message_hash"] = TelemetryScrubber.messageHash(type, error.message)
        TelemetryScrubber.errorClass(error)?.let { facts["error_class"] = it }
        facts.putAll(attributes)
        record(name, TelemetryLevel.ERROR, screen, facts)
    }

    /**
     * Runs one parse and reports a failure before rethrowing it. The screen keeps its own
     * error handling; this only makes sure the failure is counted somewhere.
     */
    fun <T> parse(route: String, block: () -> T): T {
        if (!enabled || !installed) return block()
        return try {
            block()
        } catch (failure: Throwable) {
            error(failure, TelemetryNames.PARSE_FAILED, null,
                mapOf("route" to TelemetryScrubber.routeOf(route)))
            throw failure
        }
    }

    /**
     * One network call, measured. A 4xx/5xx answer and a transport failure are counted, and a
     * call slower than three seconds is counted separately. The path is normalised so no
     * person's id travels.
     */
    suspend fun <T> trace(
        route: String,
        method: String,
        status: (T) -> Int,
        block: suspend () -> T,
    ): T {
        if (!enabled || !installed) return block()
        val path = TelemetryScrubber.routeOf(route)
        val started = System.currentTimeMillis()
        return try {
            val result = block()
            val code = runCatching { status(result) }.getOrDefault(0)
            val elapsed = (System.currentTimeMillis() - started).toInt().coerceIn(0, 600_000)
            if (code >= 500) {
                record(TelemetryNames.NETWORK_FAILED, TelemetryLevel.ERROR, null, mapOf(
                    "route" to path, "method" to method, "status" to code,
                    "duration_ms" to elapsed, "error_type" to "http_5xx",
                ))
            } else if (code >= 400) {
                record(TelemetryNames.NETWORK_FAILED, TelemetryLevel.WARN, null, mapOf(
                    "route" to path, "method" to method, "status" to code,
                    "duration_ms" to elapsed, "error_type" to "http_4xx",
                ))
            }
            if (elapsed > SLOW_MS) {
                record(TelemetryNames.NETWORK_SLOW, TelemetryLevel.WARN, null, mapOf(
                    "route" to path, "method" to method, "status" to code, "duration_ms" to elapsed,
                ))
            }
            result
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Throwable) {
            val elapsed = (System.currentTimeMillis() - started).toInt().coerceIn(0, 600_000)
            error(failure, TelemetryNames.NETWORK_FAILED, null, mapOf(
                "route" to path, "method" to method, "duration_ms" to elapsed,
            ))
            throw failure
        }
    }

    /** Asks for a send now. Called after a successful sign-in and by the periodic loop. */
    fun flush() {
        if (!enabled || !installed) return
        scope?.launch {
            drain()
            val active = uploader ?: return@launch
            active.flush()
            val dropped = active.droppedSinceLastReport()
            if (dropped > 0) {
                active.resetDrops()
                record(TelemetryNames.QUEUE_DROPPED, TelemetryLevel.WARN, null,
                    mapOf("dropped" to dropped, "stage" to "buffer"))
            }
        }
    }

    /**
     * The last transport call's session, so a crash can still be sent. It is the same bearer
     * token the request already carried; it is never written to the queue or to the batch.
     */
    fun noteSession(accessToken: String?, workplaceId: String?) {
        access = accessToken
        workplace = workplaceId
    }

    /** True when the crash was written to disk; the caller still lets the process die. */
    internal fun recordCrashNow(failure: Throwable): Boolean {
        if (!enabled || !installed) return false
        val type = TelemetryScrubber.errorType(failure)
        val facts = LinkedHashMap<String, Any?>()
        facts["error_type"] = type
        facts["message_hash"] = TelemetryScrubber.messageHash(type, failure.message)
        TelemetryScrubber.errorClass(failure)?.let { facts["error_class"] = it }
        val record = TelemetryRecord(
            id = UUID.randomUUID().toString(), name = TelemetryNames.CRASH, level = TelemetryLevel.FATAL,
            screen = null, occurredAt = System.currentTimeMillis(), correlationId = correlation,
            attributes = TelemetryScrubber.attributes(facts),
        )
        val queue = buffer ?: return false
        if (!queue.append(record.toJson().toString())) return false
        // Best effort inside the crash window: a couple of seconds, then the process goes.
        val http = sender ?: return true
        val factsForWire = device ?: return true
        val lines = queue.peek(10, 20_000)
        val records = lines.mapNotNull { TelemetryRecord.fromJson(it) }
        if (records.isEmpty()) return true
        val status = http.sendBlocking(TelemetryWire.batch(records, factsForWire, null))
        if (status in 200..299) queue.drop(lines.size)
        return true
    }

    private fun drain() {
        val queue = buffer ?: return
        while (true) {
            val next = pending.tryReceive().getOrNull() ?: return
            queue.append(next.toJson().toString())
        }
    }

    private fun installId(context: Context): String {
        val preferences = context.getSharedPreferences("fivehr.telemetry", Context.MODE_PRIVATE)
        val saved = TelemetryScrubber.installId(preferences.getString("install_id", null))
        if (saved != null) return saved
        val fresh = UUID.randomUUID().toString()
        preferences.edit().putString("install_id", fresh).apply()
        return fresh
    }

    internal fun deviceFacts(): TelemetryDevice? = device
}

/** The one HTTP call this feature makes. Bearer session, no cookies, no redirects. */
internal class TelemetryHttpSender(
    private val base: String,
    private val access: () -> String?,
    private val workplace: () -> String?,
) : TelemetrySender {

    override suspend fun send(body: String): Int = withContext(Dispatchers.IO) {
        post(body, connectTimeout = 10_000, readTimeout = 15_000)
    }

    fun sendBlocking(body: String): Int = post(body, connectTimeout = 1_000, readTimeout = 1_500)

    private fun post(body: String, connectTimeout: Int, readTimeout: Int): Int {
        if (base.isBlank()) return 0
        val token = access() ?: return 0
        return runCatching {
            val connection = java.net.URL(base.trimEnd('/') + Telemetry.ENDPOINT)
                .openConnection() as java.net.HttpURLConnection
            try {
                connection.instanceFollowRedirects = false
                connection.connectTimeout = connectTimeout
                connection.readTimeout = readTimeout
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.setRequestProperty("Authorization", "Bearer " + token)
                connection.setRequestProperty("Content-Type", "application/json")
                connection.setRequestProperty("Accept", "application/json")
                workplace()?.let { connection.setRequestProperty("X-Workplace-Id", it) }
                connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                val status = connection.responseCode
                connection.errorStream?.close()
                status
            } finally {
                connection.disconnect()
            }
        }.getOrDefault(0)
    }
}
