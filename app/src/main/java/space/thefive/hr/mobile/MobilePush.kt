package space.thefive.hr.mobile

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONObject
import space.thefive.hr.BuildConfig
import space.thefive.hr.MainActivity
import space.thefive.hr.R
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import kotlin.coroutines.resume

/**
 * Push notifications: the device's registration, the channels a person can mute one at a time, and
 * the notification itself.
 *
 * Two rules shape this file. A notification says that something happened and which part of the app to
 * open — the server picks the words, and it never sends money, a national ID or a document's contents
 * (see lib/mobile/push/notify.ts on the server). And a person is asked once, after they have signed in
 * and seen the app, never on first launch: a permission dialog before someone knows what the app is
 * gets denied, and Android does not offer it a second time.
 */
internal object MobilePush {
    /** The part of the app a tap opens. Firebase copies data keys into the launch intent, so the same
     *  key works whether the system drew the notification or this app did. */
    const val EXTRA_AREA = "area"

    private const val PREFS = "mobile_push"
    private const val KEY_ASKED = "asked"
    private const val KEY_TOKEN = "token"

    /** One channel per kind, so a payroll approver can mute chat and keep payroll. The ids must match
     *  the channel_id the server puts on the message. */
    private val CHANNELS = listOf(
        Channel("approvals", R.string.push_channel_approvals, R.string.push_channel_approvals_detail),
        Channel("payroll", R.string.push_channel_payroll, R.string.push_channel_payroll_detail),
        Channel("documents", R.string.push_channel_documents, R.string.push_channel_documents_detail),
        Channel("attendance", R.string.push_channel_attendance, R.string.push_channel_attendance_detail),
        Channel("general", R.string.push_channel_general, R.string.push_channel_general_detail),
    )
    private class Channel(val id: String, val name: Int, val detail: Int)

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Channels are created on app start: a message that arrives before they exist is dropped by the
     *  system, and a channel's name cannot be changed after it is created. */
    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        CHANNELS.forEach { channel ->
            val existing = manager.getNotificationChannel(channel.id)
            if (existing == null) {
                manager.createNotificationChannel(
                    NotificationChannel(channel.id, context.getString(channel.name), NotificationManager.IMPORTANCE_DEFAULT).apply {
                        description = context.getString(channel.detail)
                        enableVibration(true)
                    })
            }
        }
    }

    fun granted(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun askedBefore(context: Context): Boolean = prefs(context).getBoolean(KEY_ASKED, false)

    fun markAsked(context: Context) = prefs(context).edit().putBoolean(KEY_ASKED, true).apply()

    fun rememberToken(context: Context, token: String) = prefs(context).edit().putString(KEY_TOKEN, token).apply()

    /** Register this device against the signed-in session. Called on sign-in, on app start and after a
     *  workspace switch: the server keys the row to the verified session, so a stale registration is
     *  corrected the next time the app opens rather than after a missed notification. */
    suspend fun sync(context: Context, session: MobileSession) {
        ensureChannels(context)
        val token = currentToken() ?: return
        val body = JSONObject()
            .put("token", token)
            .put("platform", "android")
            .put("appVersion", BuildConfig.VERSION_NAME)
            .put("appBuild", BuildConfig.VERSION_CODE.toString())
            .put("deviceLabel", (Build.MANUFACTURER + " " + Build.MODEL).take(80))
            .toString()
        val result = runCatching { session.call("/api/mobile/v1/push/token", "POST", body) }.getOrNull() ?: return
        if (result.status == 200) rememberToken(context, token)
    }

    /** Signing out stops this handset hearing about the person who just left. Best effort: a failed
     *  call leaves the row until the next sign-in on this device reassigns it. */
    suspend fun forget(context: Context, session: MobileSession) {
        val token = prefs(context).getString(KEY_TOKEN, null) ?: currentToken() ?: return
        runCatching { session.call("/api/mobile/v1/push/token", "DELETE", JSONObject().put("token", token).toString()) }
        prefs(context).edit().remove(KEY_TOKEN).apply()
    }

    /** The current FCM registration token, or null when Firebase could not be reached (no Play
     *  services, no network). Never throws into a caller's screen. */
    suspend fun currentToken(): String? = suspendCancellableCoroutine { continuation ->
        FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
            if (continuation.isActive) continuation.resume(if (task.isSuccessful) task.result else null)
        }
    }

    /** Draw the notification for a message that arrived while the app was in front. In the background
     *  the system draws it from the same payload, using the channel id the server sent. */
    fun show(context: Context, title: String, body: String, area: String, tag: String?) {
        if (!granted(context)) return
        ensureChannels(context)
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_AREA, area)
        }
        val requestCode = (tag ?: area).hashCode()
        val pending = PendingIntent.getActivity(context, requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val channel = if (CHANNELS.any { it.id == area }) area else "general"
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_push)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return
        try {
            NotificationManagerCompat.from(context).notify(requestCode, notification)
        } catch (_: SecurityException) {
            // Permission revoked between check and notify.
        }
    }
}

/**
 * The one ask. Shown after the first successful sign-in, with the reason in plain words, and only
 * once: a second ask is a nag, and the system dialog cannot be shown twice anyway.
 */
@Composable
internal fun MobilePushPrompt(visible: Boolean, onDone: () -> Unit) {
    if (!visible) return
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { onDone() }
    AlertDialog(
        onDismissRequest = { MobilePush.markAsked(context); onDone() },
        title = { Text(stringResource(R.string.push_prompt_title)) },
        text = { Text(stringResource(R.string.push_prompt_detail)) },
        confirmButton = {
            TextButton(onClick = {
                MobilePush.markAsked(context)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else onDone()
            }) { Text(stringResource(R.string.push_prompt_allow)) }
        },
        dismissButton = {
            TextButton(onClick = { MobilePush.markAsked(context); onDone() }) {
                Text(stringResource(R.string.push_prompt_not_now))
            }
        },
    )
}
