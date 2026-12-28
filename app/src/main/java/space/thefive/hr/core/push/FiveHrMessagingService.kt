package space.thefive.hr.core.push

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import androidx.annotation.StringRes
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.core.context.GlobalContext
import space.thefive.hr.MainActivity
import space.thefive.hr.R
import space.thefive.hr.core.auth.AuthTokenOwner
import space.thefive.hr.core.settings.LocalePreferencesStore
import java.util.Locale

/**
 * Privacy-safe representation of an incoming data-only push payload.
 * Carries strictly [id] and [type] — never names, salaries, or leave reasons.
 */
data class PushPayload(
    val id: String?,
    val type: String?,
)

/**
 * Pure parser and channel/copy mapper for incoming FCM data payloads.
 * Drops all unexpected keys so PII never reaches the notification shade.
 */
object PushPayloadParser {
    private const val KEY_ID = "id"
    private const val KEY_TYPE = "type"

    const val CHANNEL_APPROVALS = "approvals"
    const val CHANNEL_PAYROLL = "payroll"
    const val CHANNEL_DOCUMENTS = "documents"
    const val CHANNEL_ATTENDANCE = "attendance"
    const val CHANNEL_GENERAL = "general"

    fun parse(data: Map<String, String>): PushPayload {
        val id = data[KEY_ID]?.trim()?.takeIf { it.isNotEmpty() }
        val type = data[KEY_TYPE]?.trim()?.takeIf { it.isNotEmpty() }
        return PushPayload(id = id, type = type)
    }

    fun channelAndBodyRes(type: String?): Pair<String, Int> {
        return when (type?.trim()?.lowercase().orEmpty()) {
            "leave", "leaves" -> CHANNEL_APPROVALS to R.string.push_body_leave
            "approval", "approvals", "access_request", "request", "requests" ->
                CHANNEL_APPROVALS to R.string.push_body_approvals
            "payslip", "payslips", "payroll" ->
                CHANNEL_PAYROLL to R.string.push_body_payroll
            "document", "documents" ->
                CHANNEL_DOCUMENTS to R.string.push_body_documents
            "attendance", "check_in", "check_out", "shift" ->
                CHANNEL_ATTENDANCE to R.string.push_body_attendance
            else -> CHANNEL_GENERAL to R.string.push_default_body
        }
    }
}

/**
 * Clean Firebase Cloud Messaging service.
 *
 * Enforces the privacy invariant: parses only `id` and `type`, ignores any notification block or
 * extra fields, and displays only generic localized copy on EN/AR notification channels.
 */
class FiveHrMessagingService : FirebaseMessagingService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        val normalized = token.trim()
        if (normalized.isEmpty()) return
        val koin = GlobalContext.getOrNull() ?: return
        val tokenOwner = koin.getOrNull<AuthTokenOwner>() ?: return
        if (tokenOwner.accessToken().isNullOrBlank()) return
        val registrar = koin.getOrNull<PushTokenRegistrar>() ?: return

        serviceScope.launch {
            withTimeoutOrNull(TOKEN_SYNC_TIMEOUT_MS) {
                runCatching { registrar.register(normalized) }
            }
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val payload = PushPayloadParser.parse(message.data)
        val (channelId, bodyRes) = PushPayloadParser.channelAndBodyRes(payload.type)
        showPrivacySafeNotification(
            payload = payload,
            channelId = channelId,
            bodyRes = bodyRes,
        )
    }

    private fun showPrivacySafeNotification(
        payload: PushPayload,
        channelId: String,
        @StringRes bodyRes: Int,
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val localizedContext = resolveLocalizedContext()
        ensureNotificationChannels(localizedContext)

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (payload.id != null) {
                putExtra(MainActivity.EXTRA_PUSH_ID, payload.id)
            }
            if (payload.type != null) {
                putExtra(MainActivity.EXTRA_PUSH_TYPE, payload.type)
            }
        }
        val requestCode = "${payload.type.orEmpty()}:${payload.id.orEmpty()}".hashCode()
        val pendingIntent = PendingIntent.getActivity(
            this,
            requestCode,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val title = localizedContext.getString(R.string.push_default_title)
        val body = localizedContext.getString(bodyRes)

        val notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_push)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setGroup(GROUP_KEY_FIVE_HR)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        val summaryNotification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_push)
            .setContentTitle(title)
            .setContentText(localizedContext.getString(R.string.v13_push_group_summary))
            .setGroup(GROUP_KEY_FIVE_HR)
            .setGroupSummary(true)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        try {
            val nm = NotificationManagerCompat.from(this)
            nm.notify(requestCode, notification)
            nm.notify(GROUP_SUMMARY_ID, summaryNotification)
        } catch (_: SecurityException) {
            // Permission revoked between check and notify.
        }
    }

    private fun resolveLocalizedContext(): Context {
        val localePrefs = GlobalContext.getOrNull()?.getOrNull<LocalePreferencesStore>() ?: return this
        val tag = runCatching {
            kotlinx.coroutines.runBlocking {
                withTimeoutOrNull(LOCALE_READ_TIMEOUT_MS) {
                    localePrefs.currentLanguageTag()
                }
            }
        }.getOrNull() ?: return this
        val locale = Locale.forLanguageTag(tag)
        val config = Configuration(resources.configuration).apply {
            setLocale(locale)
            setLayoutDirection(locale)
        }
        return createConfigurationContext(config)
    }

    private fun ensureNotificationChannels(localizedContext: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java) ?: return
        CHANNELS.forEach { channel ->
            if (manager.getNotificationChannel(channel.id) == null) {
                manager.createNotificationChannel(
                    NotificationChannel(
                        channel.id,
                        localizedContext.getString(channel.nameRes),
                        NotificationManager.IMPORTANCE_DEFAULT,
                    ).apply {
                        description = localizedContext.getString(channel.detailRes)
                        enableVibration(true)
                    },
                )
            }
        }
    }

    private class ChannelSpec(
        val id: String,
        @StringRes val nameRes: Int,
        @StringRes val detailRes: Int,
    )

    private companion object {
        const val TOKEN_SYNC_TIMEOUT_MS = 10_000L
        const val LOCALE_READ_TIMEOUT_MS = 1_000L
        const val GROUP_KEY_FIVE_HR = "space.thefive.hr.NOTIFICATIONS"
        const val GROUP_SUMMARY_ID = 9001

        val CHANNELS = listOf(
            ChannelSpec(
                PushPayloadParser.CHANNEL_APPROVALS,
                R.string.push_channel_approvals,
                R.string.push_channel_approvals_detail,
            ),
            ChannelSpec(
                PushPayloadParser.CHANNEL_PAYROLL,
                R.string.push_channel_payroll,
                R.string.push_channel_payroll_detail,
            ),
            ChannelSpec(
                PushPayloadParser.CHANNEL_DOCUMENTS,
                R.string.push_channel_documents,
                R.string.push_channel_documents_detail,
            ),
            ChannelSpec(
                PushPayloadParser.CHANNEL_ATTENDANCE,
                R.string.push_channel_attendance,
                R.string.push_channel_attendance_detail,
            ),
            ChannelSpec(
                PushPayloadParser.CHANNEL_GENERAL,
                R.string.push_channel_general,
                R.string.push_channel_general_detail,
            ),
        )
    }
}
