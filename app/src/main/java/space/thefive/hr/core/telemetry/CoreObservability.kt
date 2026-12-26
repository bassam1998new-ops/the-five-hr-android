package space.thefive.hr.core.telemetry

import android.content.Context
import com.posthog.PostHog
import com.posthog.android.PostHogAndroid
import com.posthog.android.PostHogAndroidConfig
import io.sentry.Breadcrumb
import io.sentry.Sentry
import io.sentry.SentryEvent
import io.sentry.SentryLevel
import io.sentry.SentryOptions
import io.sentry.android.core.SentryAndroid

/**
 * Production observability coordinator backed by Sentry Android (EU) and PostHog Android (EU).
 *
 * - Initializes SDKs only when [buildEnabled] is true, [runtimeEnabled] is true, and the
 *   corresponding credential ([sentryDsn] / [postHogApiKey]) is non-blank.
 * - Enforces fail-closed PII scrubbing via [TelemetryPiiScrubber] in `beforeSend`,
 *   `beforeBreadcrumb`, and all outgoing event/screen/API payloads.
 * - Disables PostHog autocapture and session recording explicitly.
 * - Supports immediate runtime opt-out via [setEnabled].
 */
class CoreObservability(
    context: Context,
    private val buildEnabled: Boolean,
    private val sentryDsn: String,
    private val postHogApiKey: String,
    private val releaseName: String,
    private val environment: String,
    private val proguardUuid: String = "",
    private val onRecordedBreadcrumb: ((Map<String, Any>) -> Unit)? = null,
    private val onRecordedEvent: ((String, Map<String, Any>) -> Unit)? = null,
    private val onRecordedNonFatal: ((String, String?) -> Unit)? = null,
) : ObservabilityTracker {

    private val appContext = context.applicationContext

    @Volatile
    private var runtimeEnabled: Boolean = buildEnabled

    @Volatile
    private var sentryInitialized: Boolean = false

    @Volatile
    private var postHogInitialized: Boolean = false

    init {
        if (isEnabled()) {
            initializeSdksIfConfigured()
        }
    }

    override fun isEnabled(): Boolean = buildEnabled && runtimeEnabled

    override fun setEnabled(enabled: Boolean) {
        if (!buildEnabled) {
            runtimeEnabled = false
            return
        }
        runtimeEnabled = enabled
        if (!enabled) {
            if (postHogInitialized) {
                runCatching {
                    PostHog.optOut()
                    PostHog.reset()
                }
            }
            if (sentryInitialized) {
                runCatching {
                    Sentry.close()
                }
                sentryInitialized = false
            }
        } else {
            initializeSdksIfConfigured()
            if (postHogInitialized) {
                runCatching { PostHog.optIn() }
            }
        }
    }

    override fun recordApiBreadcrumb(
        method: String,
        path: String,
        statusCode: Int,
        requestId: String,
        durationMs: Long,
    ) {
        if (!isEnabled()) return

        val scrubbed = TelemetryPiiScrubber.scrubAttributes(
            mapOf(
                "method" to method,
                "path_template" to path,
                "status_code" to statusCode,
                "request_id" to requestId,
                "duration_ms" to durationMs,
                "app_version" to releaseName,
                "environment" to environment,
            ),
        )
        if (scrubbed.isEmpty()) return

        onRecordedBreadcrumb?.invoke(scrubbed)

        if (sentryInitialized) {
            runCatching {
                val breadcrumb = Breadcrumb().apply {
                    category = "http"
                    type = "http"
                    level = when {
                        statusCode == 0 || statusCode >= 500 -> SentryLevel.ERROR
                        statusCode >= 400 -> SentryLevel.WARNING
                        else -> SentryLevel.INFO
                    }
                    val safeMethod = scrubbed["method"]?.toString().orEmpty()
                    val safePath = scrubbed["path_template"]?.toString().orEmpty()
                    message = "$safeMethod $safePath -> $statusCode"
                    scrubbed.forEach { (k, v) -> setData(k, v) }
                }
                Sentry.addBreadcrumb(breadcrumb)
            }
        }

        if (postHogInitialized) {
            runCatching {
                PostHog.capture(
                    event = "api_latency",
                    properties = scrubbed,
                )
            }
        }
    }

    override fun recordScreenView(screenName: String) {
        if (!isEnabled()) return

        val scrubbed = TelemetryPiiScrubber.scrubAttributes(
            mapOf(
                "screen" to screenName,
                "app_version" to releaseName,
                "environment" to environment,
            ),
        )
        val safeScreen = scrubbed["screen"]?.toString() ?: return

        onRecordedEvent?.invoke("screen_view", scrubbed)

        if (sentryInitialized) {
            runCatching {
                val breadcrumb = Breadcrumb().apply {
                    category = "navigation"
                    type = "navigation"
                    level = SentryLevel.INFO
                    message = safeScreen
                    scrubbed.forEach { (k, v) -> setData(k, v) }
                }
                Sentry.addBreadcrumb(breadcrumb)
            }
        }

        if (postHogInitialized) {
            runCatching {
                PostHog.screen(
                    screenTitle = safeScreen,
                    properties = scrubbed,
                )
            }
        }
    }

    override fun recordEvent(eventName: String, attributes: Map<String, Any?>) {
        if (!isEnabled()) return

        val safeEventName = TelemetryPiiScrubber.scrubText(eventName)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.take(TelemetryPiiScrubber.MAX_ATTRIBUTE_STRING_LENGTH)
            ?: return

        val merged = LinkedHashMap<String, Any?>(attributes.size + 2).apply {
            putAll(attributes)
            put("app_version", releaseName)
            put("environment", environment)
        }
        val scrubbed = TelemetryPiiScrubber.scrubAttributes(merged)

        onRecordedEvent?.invoke(safeEventName, scrubbed)

        if (sentryInitialized) {
            runCatching {
                val breadcrumb = Breadcrumb().apply {
                    category = "app.event"
                    type = "default"
                    level = SentryLevel.INFO
                    message = safeEventName
                    scrubbed.forEach { (k, v) -> setData(k, v) }
                }
                Sentry.addBreadcrumb(breadcrumb)
            }
        }

        if (postHogInitialized) {
            runCatching {
                PostHog.capture(
                    event = safeEventName,
                    properties = scrubbed,
                )
            }
        }
    }

    override fun recordNonFatal(tag: String, throwable: Throwable, requestId: String?) {
        if (!isEnabled()) return

        val safeTag = TelemetryPiiScrubber.scrubText(tag)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.take(TelemetryPiiScrubber.MAX_ATTRIBUTE_STRING_LENGTH)
            ?: "non_fatal"

        val safeRequestId = requestId
            ?.let { TelemetryPiiScrubber.scrubAttributes(mapOf("request_id" to it))["request_id"]?.toString() }

        onRecordedNonFatal?.invoke(safeTag, safeRequestId)

        if (sentryInitialized) {
            runCatching {
                Sentry.captureException(throwable) { scope ->
                    scope.setTag("error_tag", safeTag)
                    if (!safeRequestId.isNullOrBlank()) {
                        scope.setTag("request_id", safeRequestId)
                    }
                }
            }
        }
    }

    private fun initializeSdksIfConfigured() {
        val cleanDsn = sentryDsn.trim()
        if (cleanDsn.isNotBlank() && !sentryInitialized) {
            runCatching {
                SentryAndroid.init(appContext) { options ->
                    options.dsn = cleanDsn
                    options.release = releaseName
                    options.environment = environment
                    options.isSendDefaultPii = false
                    options.sessionReplay.sessionSampleRate = 0.0
                    options.sessionReplay.onErrorSampleRate = 0.0
                    if (proguardUuid.isNotBlank()) {
                        options.proguardUuid = proguardUuid
                    }
                    options.beforeSend = SentryOptions.BeforeSendCallback { event, _ ->
                        if (!isEnabled()) return@BeforeSendCallback null
                        scrubSentryEvent(event)
                    }
                    options.beforeBreadcrumb = SentryOptions.BeforeBreadcrumbCallback { breadcrumb, _ ->
                        if (!isEnabled()) return@BeforeBreadcrumbCallback null
                        scrubSentryBreadcrumb(breadcrumb)
                    }
                }
                sentryInitialized = true
            }
        }

        val cleanPostHogKey = postHogApiKey.trim()
        if (cleanPostHogKey.isNotBlank() && !postHogInitialized) {
            runCatching {
                val config = PostHogAndroidConfig(
                    apiKey = cleanPostHogKey,
                    host = POSTHOG_EU_HOST,
                ).apply {
                    captureApplicationLifecycleEvents = false
                    captureScreenViews = false
                    sessionReplay = false
                    preloadFeatureFlags = false
                }
                PostHogAndroid.setup(appContext, config)
                postHogInitialized = true
            }
        }
    }

    private fun scrubSentryEvent(event: SentryEvent): SentryEvent {
        event.user = null
        event.message?.let { msg ->
            msg.message = TelemetryPiiScrubber.scrubText(msg.message)
            msg.formatted = TelemetryPiiScrubber.scrubText(msg.formatted)
        }
        event.exceptions?.forEach { ex ->
            ex.value = TelemetryPiiScrubber.scrubText(ex.value)
        }
        event.breadcrumbs?.forEach { scrubSentryBreadcrumb(it) }
        val existingExtras = event.extras
        if (existingExtras != null) {
            val safeExtras = TelemetryPiiScrubber.scrubAttributes(existingExtras)
            existingExtras.clear()
            existingExtras.putAll(safeExtras)
        }
        return event
    }

    private fun scrubSentryBreadcrumb(breadcrumb: Breadcrumb): Breadcrumb {
        breadcrumb.message = TelemetryPiiScrubber.scrubText(breadcrumb.message)
        val rawData = HashMap<String, Any?>(breadcrumb.data)
        val scrubbed = TelemetryPiiScrubber.scrubAttributes(rawData)
        breadcrumb.data.keys.toList().forEach { key -> breadcrumb.removeData(key) }
        scrubbed.forEach { (k, v) -> breadcrumb.setData(k, v) }
        return breadcrumb
    }

    companion object {
        const val POSTHOG_EU_HOST = "https://eu.i.posthog.com"
    }
}
