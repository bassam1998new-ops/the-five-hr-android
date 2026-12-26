package space.thefive.hr.core.telemetry

/**
 * Abstraction for privacy-scrubbed crash tracing, API breadcrumbs, and product analytics.
 */
interface ObservabilityTracker {
    fun isEnabled(): Boolean
    fun setEnabled(enabled: Boolean)
    fun recordApiBreadcrumb(
        method: String,
        path: String,
        statusCode: Int,
        requestId: String,
        durationMs: Long,
    )
    fun recordScreenView(screenName: String)
    fun recordEvent(eventName: String, attributes: Map<String, Any?> = emptyMap())
    fun recordNonFatal(tag: String, throwable: Throwable, requestId: String? = null)
}

/**
 * Safe no-op implementation used in unit tests or when observability is disabled.
 */
object NoOpObservabilityTracker : ObservabilityTracker {
    override fun isEnabled(): Boolean = false

    override fun setEnabled(enabled: Boolean) = Unit

    override fun recordApiBreadcrumb(
        method: String,
        path: String,
        statusCode: Int,
        requestId: String,
        durationMs: Long,
    ) = Unit

    override fun recordScreenView(screenName: String) = Unit

    override fun recordEvent(eventName: String, attributes: Map<String, Any?>) = Unit

    override fun recordNonFatal(tag: String, throwable: Throwable, requestId: String?) = Unit
}
