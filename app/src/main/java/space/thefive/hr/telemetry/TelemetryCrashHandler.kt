package space.thefive.hr.telemetry

/**
 * An uncaught exception still ends the process - that is Android's contract and pretending
 * otherwise would hide a broken screen. What changes is that the failure is written to the
 * disk queue, and sent if a session is at hand, before the app goes down. The previous
 * handler (the platform's) then runs exactly as before.
 */
internal class TelemetryCrashHandler(
    private val previous: Thread.UncaughtExceptionHandler?,
) : Thread.UncaughtExceptionHandler {

    override fun uncaughtException(thread: Thread, error: Throwable) {
        try {
            Telemetry.recordCrashNow(error)
        } catch (_: Throwable) {
            // Reporting a crash must never become a second crash.
        }
        previous?.uncaughtException(thread, error)
    }
}
