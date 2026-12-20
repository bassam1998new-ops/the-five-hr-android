package space.thefive.hr.mobile

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import space.thefive.hr.R

/**
 * Receives FCM messages. The server sends both a notification block and data: in the background the
 * system draws the notification itself (using the channel id on the message), and this class is only
 * called when the app is in front, so the person sees the same card either way.
 */
class MobilePushService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        // A rotated token is registered on the next app start or sign-in, which is the next moment a
        // verified session exists. Storing it now is what makes that sync use the current value.
        MobilePush.rememberToken(this, token)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val area = message.data[EXTRA_AREA] ?: "general"
        val title = message.notification?.title ?: getString(R.string.push_default_title)
        val body = message.notification?.body ?: getString(R.string.push_default_body)
        MobilePush.show(this, title, body, area, message.data[EXTRA_ID])
    }

    private companion object {
        const val EXTRA_AREA = "area"
        const val EXTRA_ID = "notificationId"
    }
}
